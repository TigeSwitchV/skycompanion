package dev.tige.coaltracker.pets;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pet tracker (3.38.0, Tige's pick of idea G7 on 2026-11-29, parts PT1 to PT3): the pet out now with its
 * XP per hour and time to the next level and to max (PT1), how long each pet was out per session and per
 * skill (PT2), and every level-up (PT3). Fed from the tab list every 2 s and the level-up chat line.
 * Pure (no game classes), unit tested. Saved per SkyBlock profile in pets.json.
 */
public final class PetTracker {
	public static final int FORMAT = 1;
	/** A reading more than this after the last one does not add time (game paused, menus, lag). */
	static final long MAX_STEP_MS = 10_000;
	/** XP per hour is worked out over this window. */
	static final long RATE_WINDOW_MS = 10 * 60_000L;
	static final long MIN_RATE_SPAN_MS = 60_000L;
	/** A jump bigger than this between two readings is not real XP (pet swapped, misread). */
	static final double MAX_XP_STEP = 20_000_000;
	static final int MAX_LEVEL_UPS = 500;
	/** Key for time with no tracked session running. */
	public static final String OTHER = "other";

	public static final class PetStat {
		public final Map<String, Long> msBy = new LinkedHashMap<>();
		public double xp;
		public int level;
		public String rarity = "";
		public long lastSeen;

		public long totalMs() {
			long t = 0;
			for (long v : msBy.values()) t += v;
			return t;
		}
	}

	public record LevelUpEntry(long at, String pet, int level) {}

	static final class ProfileData {
		final Map<String, PetStat> pets = new LinkedHashMap<>();
		final List<LevelUpEntry> levelUps = new ArrayList<>();
	}

	/** This session's time and XP for one pet. */
	public static final class SessionStat {
		public long ms;
		public double xp;
	}

	private final Map<String, ProfileData> profiles = new LinkedHashMap<>();

	// ---- live state, not saved
	private PetText.Reading current;
	private PetLevels.Rarity rarity;
	private double lastTotal = -1;
	private long lastAt;
	private final Deque<double[]> samples = new ArrayDeque<>();
	private final Map<String, SessionStat> session = new LinkedHashMap<>();

	private ProfileData data(String profile) {
		return profiles.computeIfAbsent(profile == null || profile.isBlank() ? "unknown" : profile, k -> new ProfileData());
	}

	/**
	 * A tab list reading. {@code activity} is the running session's activity key, or null for none.
	 * Returns true when something worth saving changed.
	 */
	public synchronized boolean onTab(long now, PetText.Reading r, String activity, String profile) {
		long dt = lastAt == 0 ? 0 : now - lastAt;
		if (dt < 0 || dt > MAX_STEP_MS) dt = 0;
		lastAt = now;
		if (r == null) {
			current = null;
			rarity = null;
			lastTotal = -1;
			samples.clear();
			return false;
		}
		ProfileData d = data(profile);
		PetStat st = d.pets.computeIfAbsent(r.name(), k -> new PetStat());
		PetLevels.Rarity found = r.hasXp() ? PetLevels.rarityFromNeed(r.name(), r.level(), r.shownNeed()) : null;
		boolean same = current != null && current.name().equals(r.name()) && !swapped(r, found);
		if (!same) {
			samples.clear();
			lastTotal = -1;
			rarity = null;
		}
		if (found != null) rarity = found;
		else if (rarity == null && !st.rarity.isEmpty() && st.level == r.level()) { // the same pet as last time
			try {
				rarity = PetLevels.Rarity.valueOf(st.rarity);
			} catch (IllegalArgumentException ignored) {}
		}
		boolean changed = false;
		if (same && dt > 0) {
			String key = activity == null ? OTHER : activity;
			st.msBy.merge(key, dt, Long::sum);
			if (activity != null) session.computeIfAbsent(r.name(), k -> new SessionStat()).ms += dt;
			changed = true;
		}
		if (same && r.level() > current.level() && r.level() <= PetLevels.maxLevel(r.name())) {
			addLevelUp(d, now, r.name(), r.level());
			changed = true;
		}
		double total = -1;
		if (r.max()) total = rarity == null ? -1 : PetLevels.totalMax(rarity, r.name());
		else if (r.hasXp() && rarity != null) total = PetLevels.totalAt(rarity, r.name(), r.level()) + r.xp();
		if (total >= 0) {
			if (same && lastTotal >= 0) {
				double delta = total - lastTotal;
				if (delta > 0 && delta < MAX_XP_STEP) {
					st.xp += delta;
					if (activity != null) session.computeIfAbsent(r.name(), k -> new SessionStat()).xp += delta;
					changed = true;
				}
			}
			lastTotal = total;
			samples.addLast(new double[]{now, total});
			while (samples.size() > 2 && now - samples.peekFirst()[0] > RATE_WINDOW_MS) samples.removeFirst();
		}
		if (st.level != r.level() || (rarity != null && !st.rarity.equals(rarity.name()))) changed = true;
		st.level = r.level();
		if (rarity != null) st.rarity = rarity.name();
		st.lastSeen = now;
		current = r;
		return changed;
	}

	/**
	 * True when this reading is another pet with the same name as the one before: another rarity, a lower level, or
	 * max level straight from below the last step. A COMMON pet next to an older EPIC one is usual since 0.28 (U7),
	 * and the difference between two pets is not XP earned.
	 */
	private boolean swapped(PetText.Reading r, PetLevels.Rarity found) {
		if (found != null && rarity != null && found != rarity) return true;
		if (r.level() < current.level()) return true;
		return r.max() && !current.max() && current.level() < PetLevels.maxLevel(r.name()) - 1;
	}

	/** The level-up chat line. Returns true when it was logged (not already seen from the tab list). */
	public synchronized boolean onLevelUp(long now, PetText.LevelUp up, String profile) {
		return addLevelUp(data(profile), now, up.name(), up.level());
	}

	private boolean addLevelUp(ProfileData d, long now, String pet, int level) {
		for (int i = d.levelUps.size() - 1; i >= 0 && i >= d.levelUps.size() - 10; i--) {
			LevelUpEntry e = d.levelUps.get(i);
			if (e.pet().equals(pet) && e.level() == level && Math.abs(now - e.at()) < 10 * 60_000L) return false;
		}
		d.levelUps.add(new LevelUpEntry(now, pet, level));
		while (d.levelUps.size() > MAX_LEVEL_UPS) d.levelUps.remove(0);
		return true;
	}

	public synchronized void newSession() {
		session.clear();
	}

	// ---- reading back

	public synchronized PetText.Reading current() {
		return current;
	}

	public synchronized PetLevels.Rarity rarity() {
		return rarity;
	}

	/** True when the pet out now is at its max level. */
	public synchronized boolean currentMax() {
		return current != null && (current.max() || current.level() >= PetLevels.maxLevel(current.name()));
	}

	/** XP per hour over the last 10 minutes, or -1 while there is less than a minute of readings. */
	public synchronized double xpPerHour() {
		if (samples.size() < 2) return -1;
		double[] a = samples.peekFirst(), b = samples.peekLast();
		double span = b[0] - a[0];
		if (span < MIN_RATE_SPAN_MS) return -1;
		return Math.max(0, (b[1] - a[1]) / span * 3_600_000.0);
	}

	/** XP still needed for the next level, or -1 when unknown or at max. */
	public synchronized double xpToNext() {
		if (current == null || !current.hasXp() || rarity == null) return -1;
		long need = PetLevels.need(rarity, current.name(), current.level());
		return need <= 0 ? -1 : Math.max(0, need - current.xp());
	}

	/** XP still needed for max level, or -1 when unknown or at max. */
	public synchronized double xpToMax() {
		if (current == null || !current.hasXp() || rarity == null) return -1;
		double now = PetLevels.totalAt(rarity, current.name(), current.level()) + current.xp();
		return Math.max(0, PetLevels.totalMax(rarity, current.name()) - now);
	}

	/** Fraction of the current level done (0..1), or -1 when unknown. */
	public synchronized double levelFraction() {
		if (current == null) return -1;
		if (currentMax()) return 1;
		if (!current.hasXp() || rarity == null) return -1;
		long need = PetLevels.need(rarity, current.name(), current.level());
		return need <= 0 ? -1 : Math.min(1, current.xp() / need);
	}

	/** Milliseconds until {@code xp} more at the current rate, or -1 when there is no rate. */
	public synchronized long msFor(double xp) {
		double rate = xpPerHour();
		if (xp < 0 || rate <= 0) return -1;
		return (long) (xp / rate * 3_600_000.0);
	}

	public synchronized Map<String, SessionStat> sessionStats() {
		Map<String, SessionStat> out = new LinkedHashMap<>();
		for (Map.Entry<String, SessionStat> e : session.entrySet()) {
			SessionStat c = new SessionStat();
			c.ms = e.getValue().ms;
			c.xp = e.getValue().xp;
			out.put(e.getKey(), c);
		}
		return out;
	}

	/** Every pet seen on this profile, most time first. */
	public synchronized List<Map.Entry<String, PetStat>> pets(String profile) {
		List<Map.Entry<String, PetStat>> out = new ArrayList<>(data(profile).pets.entrySet());
		out.sort((a, b) -> Long.compare(b.getValue().totalMs(), a.getValue().totalMs()));
		return out;
	}

	/** Level-ups on this profile, newest first. */
	public synchronized List<LevelUpEntry> levelUps(String profile) {
		List<LevelUpEntry> out = new ArrayList<>(data(profile).levelUps);
		java.util.Collections.reverse(out);
		return out;
	}

	/** This session's part of the saved session record: {"byPet": {name: {ms, xp}}}, or null when no pet was out. */
	public synchronized JsonObject sessionJson() {
		if (session.isEmpty()) return null;
		JsonObject by = new JsonObject();
		for (Map.Entry<String, SessionStat> e : session.entrySet()) {
			JsonObject o = new JsonObject();
			o.addProperty("ms", e.getValue().ms);
			o.addProperty("xp", Math.round(e.getValue().xp * 10) / 10.0);
			by.add(e.getKey(), o);
		}
		JsonObject root = new JsonObject();
		root.add("byPet", by);
		return root;
	}

	// ---- saving

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, ProfileData> pe : profiles.entrySet()) {
			JsonObject po = new JsonObject();
			JsonObject pets = new JsonObject();
			for (Map.Entry<String, PetStat> e : pe.getValue().pets.entrySet()) {
				PetStat s = e.getValue();
				JsonObject o = new JsonObject();
				JsonObject ms = new JsonObject();
				for (Map.Entry<String, Long> m : s.msBy.entrySet()) ms.addProperty(m.getKey(), m.getValue());
				o.add("msBy", ms);
				o.addProperty("xp", Math.round(s.xp * 10) / 10.0);
				o.addProperty("level", s.level);
				o.addProperty("rarity", s.rarity);
				o.addProperty("lastSeen", s.lastSeen);
				pets.add(e.getKey(), o);
			}
			po.add("pets", pets);
			JsonArray ups = new JsonArray();
			for (LevelUpEntry u : pe.getValue().levelUps) {
				JsonObject o = new JsonObject();
				o.addProperty("at", u.at());
				o.addProperty("pet", u.pet());
				o.addProperty("level", u.level());
				ups.add(o);
			}
			po.add("levelUps", ups);
			ps.add(pe.getKey(), po);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles") || !root.get("profiles").isJsonObject()) return;
		for (Map.Entry<String, JsonElement> pe : root.getAsJsonObject("profiles").entrySet()) {
			if (!pe.getValue().isJsonObject()) continue;
			JsonObject po = pe.getValue().getAsJsonObject();
			ProfileData d = new ProfileData();
			if (po.has("pets") && po.get("pets").isJsonObject()) {
				for (Map.Entry<String, JsonElement> e : po.getAsJsonObject("pets").entrySet()) {
					if (!e.getValue().isJsonObject()) continue;
					JsonObject o = e.getValue().getAsJsonObject();
					PetStat s = new PetStat();
					if (o.has("msBy") && o.get("msBy").isJsonObject())
						for (Map.Entry<String, JsonElement> m : o.getAsJsonObject("msBy").entrySet()) s.msBy.put(m.getKey(), m.getValue().getAsLong());
					if (o.has("xp")) s.xp = o.get("xp").getAsDouble();
					if (o.has("level")) s.level = o.get("level").getAsInt();
					if (o.has("rarity")) s.rarity = o.get("rarity").getAsString();
					if (o.has("lastSeen")) s.lastSeen = o.get("lastSeen").getAsLong();
					d.pets.put(e.getKey(), s);
				}
			}
			if (po.has("levelUps") && po.get("levelUps").isJsonArray()) {
				for (JsonElement el : po.getAsJsonArray("levelUps")) {
					if (!el.isJsonObject()) continue;
					JsonObject o = el.getAsJsonObject();
					if (!o.has("at") || !o.has("pet") || !o.has("level")) continue;
					d.levelUps.add(new LevelUpEntry(o.get("at").getAsLong(), o.get("pet").getAsString(), o.get("level").getAsInt()));
				}
			}
			profiles.put(pe.getKey(), d);
		}
	}
}
