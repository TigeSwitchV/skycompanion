package dev.tige.coaltracker.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.CollectionMenu;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Hypixel collection totals read from the collection menus, saved to
 * {@code config/coaltracker/collections.json} for the analytics website. Each reading also
 * stores the current session's id and how much of the matching materials that session had
 * counted at that moment, so later gains can be added on top without counting them twice.
 * Separate from the lifetime file, which this class never touches.
 */
public final class CollectionStore {
	public static final String GEMSTONE = "GEMSTONE_COLLECTION";
	private static final Set<String> GEMS = Set.of("RUBY", "AMBER", "SAPPHIRE", "JADE", "AMETHYST", "TOPAZ", "JASPER", "OPAL", "AQUAMARINE", "CITRINE", "ONYX", "PERIDOT");
	static final int HISTORY = 50;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private final Path file;
	private JsonObject data = null;
	/** Current session id and its counted units per material, or nulls when no session runs. */
	public Supplier<String> sessionUuid = () -> null;
	public Supplier<long[]> sessionUnits = () -> null;
	/** The latest reading of each collection and the player's name, kept in memory for goals (2.11.0). */
	private volatile java.util.Map<String, dev.tige.coaltracker.goals.CollectionTotals.Reading> readings = java.util.Map.of();
	private volatile String player = null;
	/** Whose readings are shown and written (2.21.0): the current profile and the legacy profile. */
	private volatile String viewProfile = null, viewLegacy = null;

	/** Shows and records the readings of this profile from now on (game thread). */
	public void setProfile(String profileId, String legacyId) {
		String oldProfile = viewProfile, oldLegacy = viewLegacy;
		JsonObject snap = counterLoaded ? counter.toJson() : null;
		counterLoaded = false;
		viewProfile = profileId;
		viewLegacy = legacyId;
		IoThread.run(() -> {
			if (data == null) data = readNow();
			if (snap != null) {
				dev.tige.coaltracker.profile.ProfileSlots.write(data, oldProfile, oldLegacy).add("counter", snap);
				writeNow();
			}
			refresh();
			JsonObject slot = dev.tige.coaltracker.profile.ProfileSlots.read(data, profileId, legacyId);
			counter.load(slot != null && slot.has("counter") && slot.get("counter").isJsonObject() ? slot.getAsJsonObject("counter") : null);
			counterLoaded = true;
		});
	}

	public java.util.Map<String, dev.tige.coaltracker.goals.CollectionTotals.Reading> readings() {
		return readings;
	}

	public String player() {
		return player;
	}

	/** Reads the saved file on the IO thread so goals know the last readings. Call once at startup. */
	public void loadAsync() {
		IoThread.run(() -> {
			if (data == null) data = readNow();
			refresh();
		});
	}

	/** Rebuilds the in-memory readings from {@link #data}. */
	private void refresh() {
		java.util.Map<String, dev.tige.coaltracker.goals.CollectionTotals.Reading> out = new java.util.HashMap<>();
		String who = null;
		try {
			JsonObject slot = dev.tige.coaltracker.profile.ProfileSlots.read(data, viewProfile, viewLegacy);
			if (slot != null && slot.has("collections")) {
				for (var e : slot.getAsJsonObject("collections").entrySet()) {
					JsonObject c = e.getValue().getAsJsonObject();
					var r = c.has("latest") ? dev.tige.coaltracker.goals.CollectionTotals.Reading.fromJson(c.getAsJsonObject("latest")) : null;
					if (r != null) out.put(e.getKey(), r);
				}
			}
			if (slot != null && slot.has("player")) who = slot.get("player").getAsString();
		} catch (Exception e) {
			Mod.LOG.warn("collections.json has an unexpected shape; goals ignore it", e);
		}
		player = who;
		readings = java.util.Map.copyOf(out);
	}

	public CollectionStore(Path file) {
		this.file = file;
	}

	/** Tracked materials that feed a Hypixel collection: the material whose 1-unit form has that id, or every gemstone. */
	public static List<Material> materialsFor(String collectionId) {
		List<Material> out = new ArrayList<>();
		// 3.16.0: readings are keyed by Hypixel's collection id (Lapis = INK_SACK:4); plain INK_SACK is Ink Sac.
		for (Material m : MaterialRegistry.ALL) {
			if (GEMSTONE.equals(collectionId) ? GEMS.contains(m.key) : m.unitsFor(collectionId) == 1) out.add(m);
		}
		return out;
	}

	/**
	 * Moves readings saved under a menu item id that is not the collection's id (before 3.16.0 Lapis was
	 * saved as INK_SACK) to the collection's id, found by the saved name. Every profile's part of the file.
	 */
	static boolean migrateKeys(JsonObject root) {
		boolean changed = migrateSlot(root);
		if (root.has(dev.tige.coaltracker.profile.ProfileSlots.PROFILES) && root.get(dev.tige.coaltracker.profile.ProfileSlots.PROFILES).isJsonObject()) {
			for (var e : root.getAsJsonObject(dev.tige.coaltracker.profile.ProfileSlots.PROFILES).entrySet()) {
				if (e.getValue().isJsonObject()) changed |= migrateSlot(e.getValue().getAsJsonObject());
			}
		}
		return changed;
	}

	private static boolean migrateSlot(JsonObject slot) {
		if (!slot.has("collections") || !slot.get("collections").isJsonObject()) return false;
		JsonObject all = slot.getAsJsonObject("collections");
		boolean changed = false;
		for (String key : new ArrayList<>(all.keySet())) {
			if (!all.get(key).isJsonObject()) continue;
			JsonObject c = all.getAsJsonObject(key);
			String name = c.has("name") ? c.get("name").getAsString() : null;
			String id = dev.tige.coaltracker.collections.CollectionCatalog.idForMenu(name, key);
			if (id == null || id.equals(key)) continue;
			all.remove(key);
			if (all.has(id) && all.get(id).isJsonObject()) {
				JsonObject keep = all.getAsJsonObject(id);
				if (readAt(c) > readAt(keep)) {
					all.add(id, c);
				}
			} else all.add(id, c);
			changed = true;
		}
		return changed;
	}

	private static long readAt(JsonObject c) {
		try {
			return Instant.parse(c.getAsJsonObject("latest").get("readAt").getAsString()).toEpochMilli();
		} catch (Exception e) {
			return 0;
		}
	}

	/** Pickups of collections the session tracker does not feed (3.16.0), kept per profile in this file under "counter". */
	public final dev.tige.coaltracker.collections.CollectionCounter counter = new dev.tige.coaltracker.collections.CollectionCounter();
	/** False until the counter has been loaded from the file, so an empty one never overwrites saved counts. */
	private volatile boolean counterLoaded = false;

	/** Saves the counter if it changed (call from the client thread now and then). */
	public void saveCounterIfDirty() {
		if (!counterLoaded || !counter.takeDirty()) return;
		JsonObject snap = counter.toJson();
		String profile = viewProfile, legacy = viewLegacy;
		IoThread.run(() -> {
			if (data == null) data = readNow();
			JsonObject slot = dev.tige.coaltracker.profile.ProfileSlots.write(data, profile, legacy);
			slot.add("counter", snap);
			writeNow();
		});
	}

	/**
	 * A reading from a skill's overview menu (3.16.0): only the player's rounded share. Kept only when the
	 * current estimate is outside that rounding (so items arrived that were not counted, such as from minions);
	 * otherwise the exact reading plus counted pickups is better.
	 */
	public void recordApprox(CollectionMenu.Reading r, String player, long now) {
		var g = dev.tige.coaltracker.goals.Goal.collection(r.collectionId(), 1);
		var p = dev.tige.coaltracker.goals.Goals.progress(g, dev.tige.coaltracker.goals.Goals.live());
		if (p.known() && Math.abs(p.have() - r.total()) <= r.band()) return;
		record(r, player, now);
	}

	/** Adds a reading (call on the client thread; the file is written on the IO thread). */
	public void record(CollectionMenu.Reading r, String player, long now) {
		JsonObject reading = new JsonObject();
		reading.addProperty("readAt", Instant.ofEpochMilli(now).toString());
		reading.addProperty("total", r.total());
		JsonObject shares = new JsonObject();
		r.shares().forEach(shares::addProperty);
		reading.add("shares", shares);
		if (player != null && r.shares().containsKey(player)) reading.addProperty("yourShare", r.shares().get(player));
		if (r.approx()) {
			reading.addProperty("approx", true);
			reading.addProperty("band", r.band());
		}
		if (dev.tige.coaltracker.collections.CollectionCounter.counts(r.collectionId())) reading.addProperty("counterAt", counter.units(r.collectionId()));
		List<Material> mats = materialsFor(r.collectionId());
		String uuid = sessionUuid.get();
		long[] units = sessionUnits.get();
		if (uuid != null && units != null) {
			long sum = 0;
			for (Material m : mats) sum += units[m.index];
			reading.addProperty("sessionUuid", uuid);
			reading.addProperty("sessionUnits", sum);
		}
		String profile = viewProfile, legacy = viewLegacy;
		IoThread.run(() -> addNow(r, player, mats, reading, profile, legacy));
	}

	void addNow(CollectionMenu.Reading r, String player, List<Material> mats, JsonObject reading) {
		addNow(r, player, mats, reading, null, null);
	}

	/** Adds a reading to one profile's part of the file (2.21.0; the top level for the legacy profile). */
	void addNow(CollectionMenu.Reading r, String player, List<Material> mats, JsonObject reading, String profile, String legacy) {
		if (data == null) data = readNow();
		data.addProperty("formatVersion", 1);
		JsonObject slot = dev.tige.coaltracker.profile.ProfileSlots.write(data, profile, legacy);
		if (player != null) slot.addProperty("player", player);
		JsonObject all = slot.has("collections") ? slot.getAsJsonObject("collections") : new JsonObject();
		JsonObject c = all.has(r.collectionId()) ? all.getAsJsonObject(r.collectionId()) : new JsonObject();
		c.addProperty("name", r.name());
		JsonArray keys = new JsonArray();
		for (Material m : mats) keys.add(m.key);
		c.add("materials", keys);
		c.add("latest", reading);
		JsonArray history = c.has("history") ? c.getAsJsonArray("history") : new JsonArray();
		history.add(reading);
		while (history.size() > HISTORY) history.remove(0);
		c.add("history", history);
		all.add(r.collectionId(), c);
		slot.add("collections", all);
		refresh();
		writeNow();
	}

	private void writeNow() {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(data));
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (java.nio.file.AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Exception e) {
			Mod.LOG.warn("Could not save collection totals", e);
		}
	}

	JsonObject readNow() {
		try {
			if (Files.exists(file)) {
				JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
				migrateKeys(o);
				return o;
			}
		} catch (Exception e) {
			Mod.LOG.warn("collections.json unreadable; starting a new one");
		}
		return new JsonObject();
	}
}
