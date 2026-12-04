package dev.tige.coaltracker.fishing;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fishing tracker (2.23.0, first activity after mining). Read-only: it looks at whether the player's own
 * bobber is out and at fishing chat lines. It never casts, reels or clicks anything.
 *
 * Detection ("by what you do", Tige's choice of 2026-11-22): fishing starts when a catch happens while
 * the player's bobber was out in the last {@link #CAST_WINDOW_MS}, in any area. It stays on while catches
 * keep coming and the rod keeps being cast, and ends after {@code endMinutes} without either.
 *
 * Catches are kept with their time for a short while before a session starts, so the catch that started
 * fishing (which arrives before the session switches over) still counts in the new fishing session.
 */
public final class FishingTracker {
	/** A catch only counts as fishing if the bobber was out this recently. */
	static final long CAST_WINDOW_MS = 30_000;
	/** Catches this much older than the session start are not carried into it. */
	static final long CARRY_MS = 60_000;
	private static final int MAX_RARE = 200;

	private record Timed(long at, FishingText.Event event) {}

	private long lastHookAt = 0;
	private long lastCatchAt = 0;
	private boolean hookOut = false;
	private long sessionStart = Long.MAX_VALUE;
	private final List<Timed> pending = new ArrayList<>();

	// This session's numbers.
	private long casts = 0;
	private long seaCreatures = 0;
	private long doubleHooks = 0;
	private long otherCatches = 0;
	private final Map<String, Long> byCreature = new LinkedHashMap<>();
	private final Map<String, Map<String, Long>> trophies = new LinkedHashMap<>();
	private final Map<String, Long> treasure = new LinkedHashMap<>();
	private final List<String> rareDrops = new ArrayList<>();

	/** Told about every catch this tracker counts (3.8.0: trophy fish collection and fishing luck). */
	public java.util.function.Consumer<FishingText.Event> onCatch = e -> {};

	/** Minutes without catching or casting after which fishing is over. */
	public java.util.function.IntSupplier endMinutes = () -> 3;

	/** Called every client tick with whether the player's own bobber is in the world. */
	public void tickHook(boolean out, long now) {
		if (out) {
			if (!hookOut && inSession(now)) casts++;
			lastHookAt = now;
		}
		hookOut = out;
	}

	private boolean inSession(long now) {
		return now >= sessionStart;
	}

	/** True if the bobber was out in the last {@link #CAST_WINDOW_MS}. */
	public boolean castRecently(long now) {
		return castRecentlyImpl(now);
	}

	/**
	 * The player warped or changed island (2.23.1): fishing is over at once, so the Fishing HUD goes away
	 * and mining counts straight away. The running session's numbers stay until the session changes.
	 */
	public void stopFishing() {
		lastCatchAt = 0;
		lastHookAt = 0;
		hookOut = false;
		pending.clear();
	}

	/** When the bobber was last out or a catch last came in (3.14.0: picks between fishing and foraging). */
	public long lastActiveAt() {
		return Math.max(lastHookAt, lastCatchAt);
	}

	private boolean castRecentlyImpl(long now) {
		return lastHookAt > 0 && now - lastHookAt <= CAST_WINDOW_MS;
	}

	/** True while the player counts as fishing. */
	public boolean isFishing(long now) {
		long end = Math.max(1, endMinutes.getAsInt()) * 60_000L;
		return lastCatchAt > 0 && now - lastCatchAt <= end && now - lastHookAt <= end;
	}

	/** True if the bobber is out or was a moment ago; used to keep the session clock running. */
	public boolean activeNow(long now) {
		return hookOut || castRecently(now) && now - lastHookAt <= 5_000;
	}

	/**
	 * A chat line. Returns true if it was a fishing catch that counts (the bobber was out recently).
	 * Rare drops count only while already fishing, because they also happen in combat.
	 */
	public boolean onChat(String line, long now) {
		FishingText.Event e = FishingText.parse(line);
		if (e == null) return false;
		dev.tige.coaltracker.health.Health.hit(switch (e) {
			case FishingText.SeaCreature c -> "chat.fish.creature";
			case FishingText.Trophy t -> "chat.fish.trophy";
			case FishingText.Treasure t -> "chat.fish.treasure";
			case FishingText.RareDrop r -> "chat.fish.rare";
		});
		if (e instanceof FishingText.RareDrop) {
			if (!isFishing(now)) return false;
		} else {
			if (!castRecently(now)) return false;
			lastCatchAt = now;
		}
		onCatch.accept(e);
		record(new Timed(now, e));
		return true;
	}

	/** Items only caught by fishing went into the sacks or inventory while the bobber was out (catches with no chat line). */
	public void onFishingItems(long now) {
		if (!castRecently(now)) return;
		lastCatchAt = now;
		if (inSession(now)) otherCatches++;
	}

	private void record(Timed t) {
		if (inSession(t.at())) {
			apply(t.event());
		} else {
			pending.add(t);
			if (pending.size() > 50) pending.remove(0);
		}
	}

	private void apply(FishingText.Event e) {
		switch (e) {
			case FishingText.SeaCreature c -> {
				seaCreatures += c.doubleHook() ? 2 : 1;
				if (c.doubleHook()) doubleHooks++;
				byCreature.merge(c.name(), c.doubleHook() ? 2L : 1L, Long::sum);
			}
			case FishingText.Trophy t -> trophies.computeIfAbsent(t.fish(), k -> new LinkedHashMap<>()).merge(t.tier(), 1L, Long::sum);
			case FishingText.Treasure t -> treasure.merge(t.grade(), 1L, Long::sum);
			case FishingText.RareDrop r -> {
				if (rareDrops.size() < MAX_RARE) rareDrops.add(r.item());
			}
		}
	}

	/** A fishing session began (or the session became a fishing one). Catches of the last minute are carried in. */
	public void startSession(long now) {
		clear();
		sessionStart = now;
		for (Timed t : pending) if (now - t.at() <= CARRY_MS) apply(t.event());
		pending.clear();
	}

	/** The session is no longer a fishing session. */
	public void endSession() {
		clear();
		sessionStart = Long.MAX_VALUE;
	}

	private void clear() {
		casts = seaCreatures = doubleHooks = otherCatches = 0;
		byCreature.clear();
		trophies.clear();
		treasure.clear();
		rareDrops.clear();
	}

	public long casts() { return casts; }
	public long seaCreatures() { return seaCreatures; }
	public long doubleHooks() { return doubleHooks; }
	public Map<String, Long> byCreature() { return byCreature; }
	public long trophyCount() {
		long n = 0;
		for (Map<String, Long> tiers : trophies.values()) for (long v : tiers.values()) n += v;
		return n;
	}
	public long treasureCount() {
		long n = 0;
		for (long v : treasure.values()) n += v;
		return n;
	}
	public List<String> rareDrops() { return rareDrops; }

	/** The session file's "fishing" part. */
	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("version", 1);
		o.addProperty("detection", "bobber out + catches");
		o.addProperty("casts", casts);
		o.addProperty("seaCreatures", seaCreatures);
		o.addProperty("doubleHooks", doubleHooks);
		o.addProperty("catchesWithoutMessage", otherCatches);
		JsonObject c = new JsonObject();
		for (var e : byCreature.entrySet()) c.addProperty(e.getKey(), e.getValue());
		o.add("byCreature", c);
		JsonObject tr = new JsonObject();
		for (var e : trophies.entrySet()) {
			JsonObject tiers = new JsonObject();
			for (var t : e.getValue().entrySet()) tiers.addProperty(t.getKey(), t.getValue());
			tr.add(e.getKey(), tiers);
		}
		o.add("trophyFish", tr);
		JsonObject ts = new JsonObject();
		for (var e : treasure.entrySet()) ts.addProperty(e.getKey(), e.getValue());
		o.add("treasure", ts);
		JsonArray rd = new JsonArray();
		for (String r : rareDrops) rd.add(r);
		o.add("rareDrops", rd);
		return o;
	}
}
