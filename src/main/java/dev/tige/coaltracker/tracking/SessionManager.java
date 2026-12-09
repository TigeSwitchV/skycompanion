package dev.tige.coaltracker.tracking;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Owns the life of a session: start, stop, reset, automatic end after long idle, and the record
 * that is saved to the session history. The numbers themselves live in {@link Tracker#session}.
 *
 * A session starts when you connect (or with /skycompanion start, or by mining after a stop) and
 * ends when you disconnect, quit, stop it, or start another. Ended sessions with anything in them
 * are saved. While a session runs it is also saved once a minute, marked as in progress, so a
 * crash loses at most a minute.
 */
public final class SessionManager {
	/** Where session records go. The game uses SessionStorage; tests use a list. */
	public interface Sink {
		void save(String id, JsonObject record);

		/** Remove a record saved while in progress, because the session was reset instead of ended. */
		void discard(String id);
	}

	/** One point on the session timeline, used for graphs. */
	/** wallMs (3.6.0): when activeMs last moved, so stretches in wall time (Sky Mall, events) can be cut out of the samples. */
	public record Sample(long activeMs, double coins, long[] units, long wallMs) {}

	static final long SAMPLE_EVERY_ACTIVE_MS = 15_000;
	static final long AUTOSAVE_EVERY_MS = 60_000;
	static final int MAX_SAMPLES = 1_500;
	private static final DateTimeFormatter ID = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private final Tracker tracker;
	private final Sink sink;
	private final String modVersion;
	public java.util.function.Supplier<String> priceMode = () -> "";
	public java.util.function.BooleanSupplier autoStartAfterStop = () -> true;
	public java.util.function.IntSupplier idleEndMinutes = () -> 0;
	/** Blocks mined this session, for the saved record; -1 when not counted. */
	public java.util.function.LongSupplier blocksMined = () -> -1;
	/** Selling method used for a material, saved with each material (format 2). */
	public java.util.function.Function<Material, String> priceSourceOf = m -> "";
	public java.util.function.DoubleSupplier bazaarTaxPercent = () -> 0;
	/** When Bazaar prices were last fetched (epoch ms), 0 if never. */
	public java.util.function.LongSupplier pricesFetchedAt = () -> 0;
	/** NPC coins per base unit (items list first, then the table; M26). Defaults to the table. */
	public java.util.function.ToDoubleFunction<Material> npcPerUnitOf = Material::npcPerUnit;
	/** Name of the route being followed right now, or null. Used as the session's mining method. */
	public java.util.function.Supplier<String> followingRoute = () -> null;
	/** Random ids; replaceable in tests. */
	public java.util.function.Supplier<java.util.UUID> newUuid = java.util.UUID::randomUUID;
	static final int FORMAT_VERSION = 2;
	/** Told when a session begins and ends (wall-clock ms). Used by the efficiency tracker. */
	public java.util.function.LongConsumer onBegin = t -> {};
	public java.util.function.LongConsumer onEnd = t -> {};
	/** The efficiency analyzer's part of the record, or null to leave it out (2.9.0). */
	public java.util.function.Supplier<JsonObject> efficiency = () -> null;
	/** The Fiesta analyzer's part of the record, or null to leave it out (2.10.0). */
	public java.util.function.Supplier<JsonObject> fiesta = () -> null;
	/** Pickaxe ability usage, or null to leave it out (2.18.0). */
	public java.util.function.Supplier<JsonObject> ability = () -> null;
	/** The Coleweight part of the record (2.15.0), or null to leave it out. */
	public java.util.function.Supplier<JsonObject> coleweight = () -> null;
	/** The session's averaged tab-list stats and block types (2.19.0, upgrade calculator). */
	public java.util.function.Supplier<JsonObject> gear = () -> null;
	/** Pet tracker (3.38.0): {"byPet": {name: {ms, xp}}} for any activity, or null when no pet was out. */
	public java.util.function.Supplier<JsonObject> pets = () -> null;
	/** Where the own broken blocks were (2.24.0, route heatmap), or null to leave it out. */
	public java.util.function.Supplier<JsonObject> heatmap = () -> null;
	/** Treasure chests opened and their loot, or null to leave it out (3.5.0). */
	public java.util.function.Supplier<JsonObject> chests = () -> null;
	/** Sky Mall buffs and mining events during the session, or null to leave it out (3.6.0). */
	public java.util.function.Supplier<JsonObject> events = () -> null;
	/**
	 * Told when a finished session is saved (2.17.0, session recap): the saved record and whether the
	 * player is there to see it (stopped by command or by idling, not by disconnecting or quitting).
	 */
	public java.util.function.BiConsumer<JsonObject, Boolean> onFinished = (o, seen) -> {};
	private boolean endSeen = false;
	/** An activity's own part of the session record (e.g. catches for fishing), or null (2.23.0). */
	public java.util.function.Function<dev.tige.coaltracker.data.Activity, JsonObject> activityPart = a -> null;
	/** The SkyBlock profile being played, as the session file's "profile" part, or null if unknown (2.21.0). */
	public java.util.function.Supplier<JsonObject> currentProfile = () -> null;
	private JsonObject profile = null;

	/** The activity of the running session, or of the next one if none is running (2.23.0). */
	private dev.tige.coaltracker.data.Activity activity = dev.tige.coaltracker.data.Activity.MINING;

	private String id = null;
	private String uuid = null;
	private long startedAt = 0;
	private boolean savedInProgress = false;
	private long lastAutosaveAt = 0;
	private long lastSampleActiveMs = 0;
	private long sampleSpacing = SAMPLE_EVERY_ACTIVE_MS;
	private long lastActiveMs = 0, lastActiveChangeAt = 0;
	private final List<Sample> samples = new ArrayList<>();
	private final Set<String> areas = new LinkedHashSet<>();
	private final java.util.Map<String, Long> areaActiveMs = new java.util.LinkedHashMap<>();
	private final Set<String> routes = new LinkedHashSet<>();
	/** Mining method set with /skycompanion method for this session, or null to work it out from the drops. */
	private dev.tige.coaltracker.data.MiningMethod methodOverride = null;
	private long areaLastActiveMs = 0;

	public SessionManager(Tracker tracker, Sink sink, String modVersion) {
		this.tracker = tracker;
		this.sink = sink;
		this.modVersion = modVersion;
		tracker.startOnGain = () -> {
			if (!autoStartAfterStop.getAsBoolean()) return false;
			begin(tracker.clock.getAsLong());
			return true;
		};
	}

	public boolean isStopped() {
		return tracker.stopped;
	}

	/** When the current session started (wall clock), or 0 if there is none. */
	public long startedAt() {
		return id == null ? 0 : startedAt;
	}

	/** The current session's random UUID, or null. */
	public String uuid() {
		return uuid;
	}

	/** The current session's id, or null. */
	/** The session's mining method: the one set by hand, else worked out from what dropped so far. */
	public dev.tige.coaltracker.data.MiningMethod method() {
		if (methodOverride != null) return methodOverride;
		Stats s = tracker.session;
		return dev.tige.coaltracker.data.MiningMethod.classify(s.coinsByMaterial, s.units);
	}

	/** True when the method was set by hand. */
	public boolean methodIsManual() {
		return methodOverride != null;
	}

	/** Sets the method by hand for this session; null goes back to automatic. */
	public void setMethod(dev.tige.coaltracker.data.MiningMethod m) {
		methodOverride = m;
	}

	public String id() {
		return id;
	}

	/** Loadout awareness (idea G35, 3.84.0): the Hypixel loadout known when a session begins, or null. */
	public static volatile java.util.function.Supplier<String> LOADOUT_AT_START = () -> null;
	private dev.tige.coaltracker.loadout.LoadoutTally loadouts = new dev.tige.coaltracker.loadout.LoadoutTally();

	/** The player now wears this loadout (null or "" = not known). Event-driven: only changes split the session. */
	public void wearLoadout(String name) {
		if (id == null) return;
		Stats s = tracker.session;
		loadouts.wear(name, s.activeMs, s.coins);
	}

	/** The loadout the running session is in now ("" when not known). */
	public String loadoutNow() {
		return id == null ? "" : loadouts.current();
	}

	/** The running session's activity (or the next session's, when none is running). */
	public dev.tige.coaltracker.data.Activity activity() {
		return activity;
	}

	/** True when the running session is a mining session; mining-only features check this. */
	public boolean isMining() {
		return activity == dev.tige.coaltracker.data.Activity.MINING;
	}

	/**
	 * The player is now doing {@code next} (2.23.0). A session of another activity that has anything in it
	 * is saved and a new session of {@code next} begins. An empty one just changes activity, so walking
	 * past a fishing spot does not leave empty sessions behind. No effect when it is already that activity.
	 */
	public void switchActivity(dev.tige.coaltracker.data.Activity next, long now) {
		if (next == null || next == activity) return;
		if (id == null || tracker.stopped) { // the next session will start as the new activity
			activity = next;
			tracker.activity = next;
			return;
		}
		if (hasContent()) {
			end(now); // saved as the old activity
			activity = next;
			begin(now);
		} else {
			activity = next;
			tracker.activity = next;
			// Nothing counted yet: keep the session, now as the new activity, and restart the per-activity parts.
			if (savedInProgress) {
				sink.discard(id);
				savedInProgress = false;
			}
			onEnd.accept(now);
			onBegin.accept(now);
		}
	}

	public List<Sample> samples() {
		return samples;
	}

	/** Ends the current session (saving it if it has anything in it) and starts a new one. */
	public void start(long now) {
		end(now);
		begin(now);
	}

	/** Ends the session and saves it. Nothing is counted until a new session starts. */
	public void stop(long now) {
		endSeen = true;
		try {
			end(now);
		} finally {
			endSeen = false;
		}
		tracker.stopped = true;
	}

	/** Throws the current session away without saving it and starts a new one. */
	public void reset(long now) {
		if (savedInProgress && id != null) sink.discard(id);
		begin(now);
	}

	/** Saves the session as finished, if it has anything worth keeping. Safe to call twice. */
	public void end(long now) {
		if (id == null) return;
		onEnd.accept(now);
		if (hasContent()) {
			addSample(now);
			JsonObject finished = record(now, false);
			sink.save(id, finished);
			try {
				onFinished.accept(finished, endSeen);
			} catch (RuntimeException e) {
				org.slf4j.LoggerFactory.getLogger("coaltracker").warn("Session recap failed", e);
			}
		} else if (savedInProgress) {
			sink.discard(id);
		}
		id = null;
	}

	private void begin(long now) {
		tracker.reset();
		tracker.activity = activity;
		tracker.stopped = false;
		uuid = newUuid.get().toString();
		// Time first so files still sort by start time; the short UUID suffix makes the name unique.
		id = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()).format(ID) + "-" + uuid.substring(0, 8);
		startedAt = now;
		savedInProgress = false;
		lastAutosaveAt = now;
		lastSampleActiveMs = 0;
		sampleSpacing = SAMPLE_EVERY_ACTIVE_MS;
		lastActiveMs = 0;
		lastActiveChangeAt = now;
		samples.clear();
		areas.clear();
		areaActiveMs.clear();
		routes.clear();
		methodOverride = null;
		areaLastActiveMs = 0;
		profile = currentProfile.get();
		loadouts = new dev.tige.coaltracker.loadout.LoadoutTally();
		try {
			loadouts.wear(LOADOUT_AT_START.get(), 0, 0);
		} catch (RuntimeException ignored) {
			// unknown loadout: the first reading names it
		}
		onBegin.accept(now);
	}

	/** Called every client tick while tracking is allowed. */
	public void tick(long now, String area) {
		if (id == null || tracker.stopped) return;
		if (area != null) areas.add(area);
		Stats s = tracker.session;
		if (s.activeMs > areaLastActiveMs) {
			if (area != null) areaActiveMs.merge(area, s.activeMs - areaLastActiveMs, Long::sum);
			areaLastActiveMs = s.activeMs;
		}
		String route = followingRoute.get();
		if (route != null && s.activeMs > 0) routes.add(route);

		if (s.activeMs != lastActiveMs) {
			lastActiveMs = s.activeMs;
			lastActiveChangeAt = now;
		}
		if (s.activeMs - lastSampleActiveMs >= sampleSpacing) addSample(now);

		if (now - lastAutosaveAt >= AUTOSAVE_EVERY_MS) {
			lastAutosaveAt = now;
			if (hasContent()) {
				sink.save(id, record(now, true));
				savedInProgress = true;
			}
		}

		int idleEnd = idleEndMinutes.getAsInt();
		if (idleEnd > 0 && hasContent() && now - lastActiveChangeAt >= idleEnd * 60_000L) stop(now);
	}

	private boolean hasContent() {
		Stats s = tracker.session;
		if (s.activeMs >= 10_000) return true;
		for (long u : s.units) if (u > 0) return true;
		return false;
	}

	private void addSample(long now) {
		Stats s = tracker.session;
		if (!samples.isEmpty() && samples.get(samples.size() - 1).activeMs() == s.activeMs) return;
		samples.add(new Sample(s.activeMs, s.coins, s.units.clone(), s.activeMs == lastActiveMs ? lastActiveChangeAt : now));
		lastSampleActiveMs = s.activeMs;
		if (samples.size() > MAX_SAMPLES) {
			// Keep every second point and sample half as often from here on.
			List<Sample> kept = new ArrayList<>();
			for (int i = 1; i < samples.size(); i += 2) kept.add(samples.get(i));
			samples.clear();
			samples.addAll(kept);
			sampleSpacing *= 2;
		}
	}

	/** Profile id of the running session, or null (no session, or no profile known when it began). */
	public String profileId() {
		return id == null || profile == null || !profile.has("id") ? null : profile.get("id").getAsString();
	}

	/** Gives a session that began before any profile was known its profile. No effect if it has one. */
	public void adoptProfile(JsonObject p) {
		if (id != null && profile == null) profile = p;
	}

	/** The session as it is saved to history. */
	JsonObject record(long now, boolean inProgress) {
		Stats s = tracker.session;
		JsonObject o = new JsonObject();
		o.addProperty("formatVersion", FORMAT_VERSION);
		o.addProperty("id", id);
		o.addProperty("uuid", uuid);
		o.addProperty("status", inProgress ? "in_progress" : "completed");
		o.addProperty("modVersion", modVersion);
		// Activity framework (2.23.0). Files without it are mining; older versions ignore it.
		o.addProperty("activity", activity.key);
		boolean mining = isMining();
		if (profile != null) o.add("profile", profile.deepCopy());
		// Loadout awareness (3.84.0): time and coins per loadout worn. Add-only; absent when none was known.
		JsonObject lo = loadouts.toJson(s.activeMs, s.coins);
		if (lo != null) o.add("loadouts", lo);
		o.addProperty("startedAt", Instant.ofEpochMilli(startedAt).toString());
		o.addProperty("endedAt", Instant.ofEpochMilli(now).toString());
		o.addProperty("inProgress", inProgress);
		o.addProperty("durationMs", Math.max(0, now - startedAt));
		o.addProperty("utcOffsetMinutes", ZoneId.systemDefault().getRules().getOffset(Instant.ofEpochMilli(startedAt)).getTotalSeconds() / 60);
		o.addProperty("activeMs", s.activeMs);
		o.addProperty("coins", s.coins);
		o.addProperty("expenses", s.expenses);
		long blocks = mining ? blocksMined.getAsLong() : -1;
		if (blocks >= 0) o.addProperty("blocksMined", blocks);
		o.addProperty("blocksMinedConfidence", blocks >= 0 ? "observed" : mining ? "unavailable" : "not mining");
		o.add("xp", com.google.gson.JsonNull.INSTANCE);
		o.addProperty("xpReason", "not observable (maxed skill shows no XP)");
		o.addProperty("priceMode", priceMode.get());
		JsonObject pricing = new JsonObject();
		pricing.addProperty("mode", priceMode.get());
		pricing.addProperty("bazaarTaxPercent", bazaarTaxPercent.getAsDouble());
		long fetched = pricesFetchedAt.getAsLong();
		if (fetched > 0) pricing.addProperty("pricesFetchedAt", Instant.ofEpochMilli(fetched).toString());
		pricing.addProperty("valuedAt", "collection time");
		o.add("pricing", pricing);
		String primary = null;
		long best = -1;
		for (var e : areaActiveMs.entrySet()) if (e.getValue() > best) { best = e.getValue(); primary = e.getKey(); }
		if (primary == null && !areas.isEmpty()) primary = areas.iterator().next();
		if (primary != null) o.addProperty("primaryArea", primary);
		JsonObject areaTime = new JsonObject();
		for (var e : areaActiveMs.entrySet()) areaTime.addProperty(e.getKey(), e.getValue());
		o.add("areaActiveMs", areaTime);
		o.addProperty("method", routes.size() == 1 ? routes.iterator().next() : routes.isEmpty() ? "untagged" : "mixed");
		o.addProperty("methodSource", routes.isEmpty() ? "none" : "route");
		// Mining method label (2.16.0): Coal, Gemstones, Mithril, Glacite, Other, Mixed or Unlabeled.
		if (mining) {
			o.addProperty("miningMethod", method().label);
			o.addProperty("miningMethodSource", methodOverride != null ? "manual" : "drops");
		}
		o.addProperty("unresolvedStashItems", tracker.unresolvedStashItems());
		JsonArray areaList = new JsonArray();
		for (String a : areas) areaList.add(a);
		o.add("areas", areaList);

		JsonObject materials = new JsonObject();
		for (Material m : MaterialRegistry.ALL) {
			if (s.units[m.index] <= 0) continue;
			JsonObject mo = new JsonObject();
			mo.addProperty("units", s.units[m.index]);
			mo.addProperty("coins", s.coinsByMaterial[m.index]);
			mo.addProperty("inventory", s.bySource[m.index][Events.Source.INVENTORY.ordinal()]);
			mo.addProperty("sacks", s.bySource[m.index][Events.Source.SACKS.ordinal()]);
			mo.addProperty("stash", s.bySource[m.index][Events.Source.MATERIAL_STASH.ordinal()]);
			mo.addProperty("unitsConfirmed", s.units[m.index]);
			mo.addProperty("unitsEstimated", 0);
			mo.addProperty("pricePerUnit", s.coinsByMaterial[m.index] / s.units[m.index]);
			mo.addProperty("priceSource", priceSourceOf.apply(m));
			mo.addProperty("npcValue", s.units[m.index] * npcPerUnitOf.applyAsDouble(m));
			materials.add(m.key, mo);
		}
		o.add("materials", materials);
		// Other drops (3.48.0): untracked items picked up into sacks, valued when picked up. Add-only field.
		if (!s.other.isEmpty()) {
			JsonObject other = new JsonObject();
			for (java.util.Map.Entry<String, double[]> e : s.other.entrySet()) {
				JsonObject d = new JsonObject();
				d.addProperty("count", (long) e.getValue()[0]);
				d.addProperty("coins", e.getValue()[1]);
				other.add(e.getKey(), d);
			}
			o.add("otherDrops", other);
		}
		JsonObject confidence = new JsonObject();
		confidence.addProperty("quantities", "confirmed");
		confidence.addProperty("unresolvedStashItems", tracker.unresolvedStashItems());
		JsonArray notes = new JsonArray();
		if (tracker.unresolvedStashItems() > 0) notes.add("Some Material Stash overflow was not read from the View Stash menu and has no material yet");
		if (mining && blocks < 0) notes.add("Blocks mined unavailable (block hook not active)");
		confidence.add("notes", notes);
		o.add("confidence", confidence);

		// Mining-only parts (2.23.0): left out of other activities' sessions.
		if (mining) {
			JsonObject eff = efficiency.get();
			if (eff != null) o.add("efficiency", eff);
			JsonObject abilityPart = ability.get();
			if (abilityPart != null) o.add("ability", abilityPart);
			JsonObject fiestaPart = fiesta.get();
			if (fiestaPart != null) o.add("fiesta", fiestaPart);
			JsonObject cwPart = coleweight.get();
			if (cwPart != null) o.add("coleweight", cwPart);
			JsonObject gearPart = gear.get();
			if (gearPart != null) o.add("gear", gearPart);
			JsonObject heatPart = heatmap.get();
			if (heatPart != null) o.add("heatmap", heatPart);
			JsonObject chestPart = chests.get();
			if (chestPart != null) o.add("chests", chestPart);
			JsonObject eventPart = events.get();
			if (eventPart != null) o.add("events", eventPart);
		}
		JsonObject petPart = pets.get();
		if (petPart != null) o.add("pets", petPart);
		// Each activity's own part of the record, e.g. "fishing" (2.23.0).
		JsonObject own = activityPart.apply(activity);
		if (own != null) o.add(activity.key, own);

		JsonArray sampleList = new JsonArray();
		for (Sample p : samples) {
			JsonObject po = new JsonObject();
			po.addProperty("t", p.activeMs());
			po.addProperty("coins", p.coins());
			po.addProperty("w", p.wallMs());
			JsonObject units = new JsonObject();
			for (Material m : MaterialRegistry.ALL) if (p.units()[m.index] > 0) units.addProperty(m.key, p.units()[m.index]);
			po.add("units", units);
			sampleList.add(po);
		}
		o.add("samples", sampleList);
		return o;
	}
}
