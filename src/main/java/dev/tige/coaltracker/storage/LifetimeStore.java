package dev.tige.coaltracker.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.Stats;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Lifetime save file: {@code <minecraft folder>/coaltracker-lifetime.json}.
 *
 * Every version of the mod uses this same file name and format. It is only ever created when it
 * doesn't exist; otherwise it is read and added to. Fields this version doesn't know about are
 * kept as-is, so newer and older versions can share the file. Delete it to reset lifetime totals.
 *
 * Loading happens once at startup. Saving happens on the background IO thread.
 */
public final class LifetimeStore {
	public static final String FILE_NAME = "coaltracker-lifetime.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** A copy of the totals taken on the game thread, written later on the IO thread. */
	public record Totals(long[] units, long[][] bySource, double[] coinsByMaterial, double coins, double expenses, long activeMs, int generation,
			String profileId, String profileName, Totals profile, java.util.Map<String, Totals> byActivity) {
		public Totals(long[] units, long[][] bySource, double[] coinsByMaterial, double coins, double expenses, long activeMs, int generation) {
			this(units, bySource, coinsByMaterial, coins, expenses, activeMs, generation, null, null, null, null);
		}

		public Totals(long[] units, long[][] bySource, double[] coinsByMaterial, double coins, double expenses, long activeMs, int generation,
				String profileId, String profileName, Totals profile) {
			this(units, bySource, coinsByMaterial, coins, expenses, activeMs, generation, profileId, profileName, profile, null);
		}

		public Totals withActivities(java.util.Map<String, Totals> a) {
			return new Totals(units, bySource, coinsByMaterial, coins, expenses, activeMs, generation, profileId, profileName, profile, a);
		}
	}

	/**
	 * Key of the per-activity totals (2.23.0): {"byActivity": {"fishing": {units, bySource, coinsByMaterial, coins, expenses, activeMs}}}.
	 * The top-level totals (and "byProfile") stay mining only, so their meaning never changes; other
	 * activities live here, all profiles together. Older versions ignore and keep this block.
	 */
	public static final String BY_ACTIVITY = "byActivity";

	/** Key of the per-profile totals (2.21.0): {"byProfile": {profileId: {name, units, bySource, coinsByMaterial, coins, expenses, activeMs}}}. */
	public static final String BY_PROFILE = "byProfile";

	private final Path path;
	private JsonObject raw = new JsonObject();
	private boolean fileExisted = false;
	/** Goes up each time the file is found deleted; older snapshots are then discarded. */
	private volatile int generation = 0;
	private volatile boolean resetPending = false;
	/** The newest per-profile totals handed to {@link #saveAsync}, by profile id, so a switch back reads them before the write lands. */
	private final java.util.Map<String, Totals> pendingProfiles = new java.util.HashMap<>();

	public LifetimeStore(Path path) {
		this.path = path;
	}

	public static Path defaultPath() {
		return FabricLoader.getInstance().getGameDir().resolve(FILE_NAME);
	}

	public Path path() {
		return path;
	}

	/** Load lifetime totals into {@code into}. Creates the file only if there isn't one. */
	public synchronized void load(Stats into) {
		into.clear();
		if (Files.exists(path)) {
			try {
				raw = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
				JsonObject units = raw.has("units") ? raw.getAsJsonObject("units") : new JsonObject();
				for (Material m : MaterialRegistry.ALL) {
					if (units.has(m.key)) into.units[m.index] = units.get(m.key).getAsLong();
				}
				// Added in 1.5.0. Older files don't have it; older versions keep it untouched.
				JsonObject bySource = raw.has("bySource") ? raw.getAsJsonObject("bySource") : new JsonObject();
				for (Material m : MaterialRegistry.ALL) {
					if (!bySource.has(m.key)) continue;
					JsonObject o = bySource.getAsJsonObject(m.key);
					for (Events.Source s : Events.Source.values()) {
						if (o.has(s.name())) into.bySource[m.index][s.ordinal()] = o.get(s.name()).getAsLong();
					}
				}
				// Added in 1.6.0.
				JsonObject coinsBy = raw.has("coinsByMaterial") ? raw.getAsJsonObject("coinsByMaterial") : new JsonObject();
				for (Material m : MaterialRegistry.ALL) {
					if (coinsBy.has(m.key)) into.coinsByMaterial[m.index] = coinsBy.get(m.key).getAsDouble();
				}
				if (raw.has("expenses")) into.expenses = raw.get("expenses").getAsDouble();
				if (raw.has("coins")) into.coins = raw.get("coins").getAsDouble();
				if (raw.has("activeMs")) into.activeMs = raw.get("activeMs").getAsLong();
				fileExisted = true;
				Mod.LOG.info("Loaded lifetime totals from {}", path);
				return;
			} catch (Exception e) {
				// Don't destroy a file we can't read: keep a copy, then start a new one.
				try {
					Path backup = path.resolveSibling(FILE_NAME + ".unreadable-" + System.currentTimeMillis());
					Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
					Mod.LOG.warn("Lifetime save unreadable; copied it to {} and started fresh", backup, e);
				} catch (Exception ignored) {}
			}
		}
		raw = new JsonObject();
		raw.addProperty("createdAt", java.time.Instant.now().toString());
		write(snapshot(into));
	}

	/** Copies the totals so they can be written on another thread. */
	public Totals snapshot(Stats from) {
		long[][] by = new long[from.bySource.length][];
		for (int i = 0; i < by.length; i++) by[i] = from.bySource[i].clone();
		return new Totals(from.units.clone(), by, from.coinsByMaterial.clone(), from.coins, from.expenses, from.activeMs, generation);
	}

	/** Copies the totals plus one profile's totals (2.21.0). {@code profileId} null = no profile known yet. */
	public Totals snapshot(Stats from, String profileId, String profileName, Stats profile) {
		Totals all = snapshot(from);
		if (profileId == null || profile == null) return all;
		return new Totals(all.units(), all.bySource(), all.coinsByMaterial(), all.coins(), all.expenses(), all.activeMs(), all.generation(),
				profileId, profileName, snapshot(profile));
	}

	/** Queues a save. Safe to call from the game thread. */
	public void saveAsync(Stats from) {
		saveAsync(from, null, null);
	}

	/** Queues a save of the totals and the current profile's totals. Safe to call from the game thread. */
	public void saveAsync(Stats from, dev.tige.coaltracker.profile.ProfileInfo profile, Stats profileStats) {
		saveAsync(from, profile, profileStats, null);
	}

	/** Also saves the all-time totals of the other activities (2.23.0); null or empty leaves "byActivity" as it is. */
	public void saveAsync(Stats from, dev.tige.coaltracker.profile.ProfileInfo profile, Stats profileStats,
			java.util.Map<dev.tige.coaltracker.data.Activity, Stats> activities) {
		Totals t0 = profile == null ? snapshot(from) : snapshot(from, profile.id, profile.name, profileStats);
		java.util.Map<String, Totals> acts = null;
		if (activities != null && !activities.isEmpty()) {
			acts = new java.util.LinkedHashMap<>();
			for (var e : activities.entrySet()) if (e.getKey() != dev.tige.coaltracker.data.Activity.MINING) acts.put(e.getKey().key, snapshot(e.getValue()));
		}
		Totals t = acts == null ? t0 : t0.withActivities(acts);
		if (t.profile() != null) synchronized (this) {
			pendingProfiles.put(t.profileId(), t.profile());
		}
		IoThread.run(() -> {
			if (write(t)) resetPending = true;
		});
	}

	/** Writes units, sources, coins and time of {@code t} into {@code into}, keeping fields it does not know. */
	private static void writeBlock(JsonObject into, Totals t) {
		writeBlock(into, t, dev.tige.coaltracker.data.Activity.MINING);
	}

	/** As above, for the materials of one activity only (mining for the top level and the profiles). */
	private static void writeBlock(JsonObject into, Totals t, dev.tige.coaltracker.data.Activity activity) {
		JsonObject units = into.has("units") ? into.getAsJsonObject("units") : new JsonObject();
		for (Material m : MaterialRegistry.ALL) if (m.countsIn(activity)) units.addProperty(m.key, t.units()[m.index]);
		into.add("units", units);
		JsonObject bySource = into.has("bySource") ? into.getAsJsonObject("bySource") : new JsonObject();
		for (Material m : MaterialRegistry.ALL) {
			if (!m.countsIn(activity)) continue;
			JsonObject o = bySource.has(m.key) ? bySource.getAsJsonObject(m.key) : new JsonObject();
			for (Events.Source s : Events.Source.values()) o.addProperty(s.name(), t.bySource()[m.index][s.ordinal()]);
			bySource.add(m.key, o);
		}
		into.add("bySource", bySource);
		JsonObject coinsBy = into.has("coinsByMaterial") ? into.getAsJsonObject("coinsByMaterial") : new JsonObject();
		for (Material m : MaterialRegistry.ALL) if (m.countsIn(activity)) coinsBy.addProperty(m.key, t.coinsByMaterial()[m.index]);
		into.add("coinsByMaterial", coinsBy);
		into.addProperty("coins", t.coins());
		into.addProperty("expenses", t.expenses());
		into.addProperty("activeMs", t.activeMs());
	}

	/** Reads units, sources, coins and time from {@code o} into {@code into} (missing fields stay 0). */
	private static void readBlock(JsonObject o, Stats into) {
		JsonObject units = o.has("units") ? o.getAsJsonObject("units") : new JsonObject();
		for (Material m : MaterialRegistry.ALL) if (units.has(m.key)) into.units[m.index] = units.get(m.key).getAsLong();
		JsonObject bySource = o.has("bySource") ? o.getAsJsonObject("bySource") : new JsonObject();
		for (Material m : MaterialRegistry.ALL) {
			if (!bySource.has(m.key)) continue;
			JsonObject b = bySource.getAsJsonObject(m.key);
			for (Events.Source s : Events.Source.values()) if (b.has(s.name())) into.bySource[m.index][s.ordinal()] = b.get(s.name()).getAsLong();
		}
		JsonObject coinsBy = o.has("coinsByMaterial") ? o.getAsJsonObject("coinsByMaterial") : new JsonObject();
		for (Material m : MaterialRegistry.ALL) if (coinsBy.has(m.key)) into.coinsByMaterial[m.index] = coinsBy.get(m.key).getAsDouble();
		if (o.has("expenses")) into.expenses = o.get("expenses").getAsDouble();
		if (o.has("coins")) into.coins = o.get("coins").getAsDouble();
		if (o.has("activeMs")) into.activeMs = o.get("activeMs").getAsLong();
	}

	/**
	 * Loads one profile's lifetime totals into {@code into} (2.21.0). A profile with no saved totals
	 * starts at zero, except the legacy profile ({@code seedFromAll}), which starts from the all-profile
	 * totals because everything saved before 2.21.0 was mined on it.
	 */
	public synchronized void loadProfile(String profileId, Stats into, boolean seedFromAll, Stats all) {
		into.clear();
		if (profileId == null) return;
		Totals pending = pendingProfiles.get(profileId);
		if (pending != null && pending.generation() == generation) {
			System.arraycopy(pending.units(), 0, into.units, 0, into.units.length);
			for (int i = 0; i < into.bySource.length; i++) System.arraycopy(pending.bySource()[i], 0, into.bySource[i], 0, into.bySource[i].length);
			System.arraycopy(pending.coinsByMaterial(), 0, into.coinsByMaterial, 0, into.coinsByMaterial.length);
			into.coins = pending.coins();
			into.expenses = pending.expenses();
			into.activeMs = pending.activeMs();
			return;
		}
		try {
			if (raw.has(BY_PROFILE) && raw.get(BY_PROFILE).isJsonObject() && raw.getAsJsonObject(BY_PROFILE).has(profileId)) {
				readBlock(raw.getAsJsonObject(BY_PROFILE).getAsJsonObject(profileId), into);
				return;
			}
		} catch (Exception e) {
			Mod.LOG.warn("Per-profile lifetime totals unreadable for {}; starting that profile at zero", profileId, e);
			into.clear();
			return;
		}
		if (seedFromAll && all != null) {
			System.arraycopy(all.units, 0, into.units, 0, into.units.length);
			for (int i = 0; i < into.bySource.length; i++) System.arraycopy(all.bySource[i], 0, into.bySource[i], 0, into.bySource[i].length);
			System.arraycopy(all.coinsByMaterial, 0, into.coinsByMaterial, 0, into.coinsByMaterial.length);
			into.coins = all.coins;
			into.expenses = all.expenses;
			into.activeMs = all.activeMs;
		}
	}

	/** Loads the all-time totals of the activities other than mining (2.23.0). Missing ones stay empty. */
	public synchronized void loadActivities(java.util.Map<dev.tige.coaltracker.data.Activity, Stats> into) {
		for (Stats st : into.values()) st.clear();
		if (!raw.has(BY_ACTIVITY) || !raw.get(BY_ACTIVITY).isJsonObject()) return;
		JsonObject all = raw.getAsJsonObject(BY_ACTIVITY);
		for (dev.tige.coaltracker.data.Activity a : dev.tige.coaltracker.data.Activity.values()) {
			if (a == dev.tige.coaltracker.data.Activity.MINING || !all.has(a.key) || !all.get(a.key).isJsonObject()) continue;
			Stats st = into.computeIfAbsent(a, k -> new Stats());
			try {
				readBlock(all.getAsJsonObject(a.key), st);
			} catch (Exception e) {
				Mod.LOG.warn("Lifetime totals for {} unreadable; starting it at zero", a.key, e);
				st.clear();
			}
		}
	}

	/**
	 * True once after the file was found deleted while the game was running. The caller then
	 * clears its lifetime totals: deleting the file is how lifetime totals are reset.
	 */
	public boolean consumeReset() {
		if (!resetPending) return false;
		resetPending = false;
		return true;
	}

	/**
	 * Writes the totals. If the file was deleted while the game is running, that counts as a
	 * reset: a fresh file with zero totals is written instead and true is returned.
	 */
	public synchronized boolean write(Totals t) {
		if (t.generation() != generation) return false; // taken before a reset; no longer valid
		boolean reset = false;
		if (fileExisted && !Files.exists(path)) {
			reset = true;
			generation++;
			t = new Totals(new long[MaterialRegistry.size()],
					new long[MaterialRegistry.size()][Events.Source.values().length],
					new double[MaterialRegistry.size()], 0, 0, 0, generation);
			raw = new JsonObject();
			raw.addProperty("createdAt", java.time.Instant.now().toString());
			pendingProfiles.clear();
			Mod.LOG.info("Lifetime save was deleted; lifetime totals reset");
		}
		try {
			writeBlock(raw, t);
			raw.addProperty("formatVersion", 1);
			if (!reset && t.profileId() != null && t.profile() != null) {
				JsonObject all = raw.has(BY_PROFILE) && raw.get(BY_PROFILE).isJsonObject() ? raw.getAsJsonObject(BY_PROFILE) : new JsonObject();
				JsonObject p = all.has(t.profileId()) && all.get(t.profileId()).isJsonObject() ? all.getAsJsonObject(t.profileId()) : new JsonObject();
				if (t.profileName() != null) p.addProperty("name", t.profileName());
				writeBlock(p, t.profile());
				all.add(t.profileId(), p);
				raw.add(BY_PROFILE, all);
			}
			if (!reset && t.byActivity() != null) {
				JsonObject all = raw.has(BY_ACTIVITY) && raw.get(BY_ACTIVITY).isJsonObject() ? raw.getAsJsonObject(BY_ACTIVITY) : new JsonObject();
				for (var e : t.byActivity().entrySet()) {
					JsonObject a = all.has(e.getKey()) && all.get(e.getKey()).isJsonObject() ? all.getAsJsonObject(e.getKey()) : new JsonObject();
					writeBlock(a, e.getValue(), dev.tige.coaltracker.data.Activity.of(e.getKey()));
					all.add(e.getKey(), a);
				}
				raw.add(BY_ACTIVITY, all);
			}
			Path tmp = path.resolveSibling(FILE_NAME + ".tmp");
			Files.writeString(tmp, GSON.toJson(raw));
			try {
				Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (java.nio.file.AtomicMoveNotSupportedException e) {
				Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
			}
			fileExisted = true;
		} catch (Exception e) {
			Mod.LOG.warn("Could not save lifetime totals", e);
		}
		return reset;
	}
}
