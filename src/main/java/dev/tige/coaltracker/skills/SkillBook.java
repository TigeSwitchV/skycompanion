package dev.tige.coaltracker.skills;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Skill XP as read from the Skills menu, per SkyBlock profile (3.29.0, idea A11). Keeps a short list of
 * readings per skill so a goal's time left can use the XP gained per day between menu visits. Saved as
 * {@code skills.json}. Pure, unit tested.
 */
public final class SkillBook {
	public static final int FORMAT = 1;
	public static final String NO_PROFILE = "unknown";
	public static final int MAX_POINTS = 60;
	/** A reading with the same XP is only stored again after this long (so idle days still count). */
	public static final long SAME_XP_GAP_MS = 6 * 3_600_000L;
	public static final long DAY_MS = 86_400_000L;
	/** Rate window: XP gained since the reading at the start of the last 14 days. */
	public static final int RATE_DAYS = 14;
	/** Readings closer together than this give no rate. */
	public static final long MIN_RATE_MS = 3_600_000L;

	/** One reading: when, total XP, level shown, and whether the menu's numbers matched the XP table. */
	public record Point(long at, double xp, int level, boolean exact) {}

	/** XP per calendar day between two readings. {@code days} is the span used (at least one day). */
	public record Rate(double perDay, double days) {}

	private final Map<String, Map<String, List<Point>>> profiles = new LinkedHashMap<>();

	private static String p(String profile) { return profile == null || profile.isEmpty() ? NO_PROFILE : profile; }

	/** Stores a reading; true when something changed (so it is worth saving). */
	public synchronized boolean record(String profile, SkillText.Reading r, long now) {
		List<Point> pts = profiles.computeIfAbsent(p(profile), k -> new LinkedHashMap<>()).computeIfAbsent(r.skill().name(), k -> new ArrayList<>());
		Point last = pts.isEmpty() ? null : pts.get(pts.size() - 1);
		if (last != null && Math.abs(last.xp() - r.totalXp()) < 0.05 && last.level() == r.level() && now - last.at() < SAME_XP_GAP_MS) return false;
		if (last != null && r.totalXp() + 0.05 < last.xp()) pts.clear(); // XP went down: a different profile or a wrong read; start again
		pts.add(new Point(now, r.totalXp(), r.level(), r.exact()));
		while (pts.size() > MAX_POINTS) pts.remove(0);
		return true;
	}

	/** The latest reading of a skill, or null. */
	public synchronized Point latest(String profile, SkillTable.Skill skill) {
		List<Point> pts = points(profile, skill);
		return pts.isEmpty() ? null : pts.get(pts.size() - 1);
	}

	public synchronized List<Point> points(String profile, SkillTable.Skill skill) {
		Map<String, List<Point>> m = profiles.get(p(profile));
		List<Point> pts = m == null ? null : m.get(skill.name());
		return pts == null ? List.of() : List.copyOf(pts);
	}

	/**
	 * XP per day: from the newest reading at or before the start of the last {@link #RATE_DAYS} days
	 * (else the oldest one) to the latest one, over at least one day. Null when the readings are too close
	 * together or no XP was gained.
	 */
	public synchronized Rate rate(String profile, SkillTable.Skill skill, long now) {
		List<Point> pts = points(profile, skill);
		if (pts.size() < 2) return null;
		Point last = pts.get(pts.size() - 1);
		long from = now - RATE_DAYS * DAY_MS;
		Point base = pts.get(0);
		for (Point pt : pts) if (pt.at() <= from) base = pt;
		long span = last.at() - base.at();
		double gained = last.xp() - base.xp();
		if (span < MIN_RATE_MS || gained <= 0) return null;
		double days = Math.max(1, span / (double) DAY_MS);
		return new Rate(gained / days, days);
	}

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (var e : profiles.entrySet()) {
			JsonObject skills = new JsonObject();
			for (var s : e.getValue().entrySet()) {
				JsonArray arr = new JsonArray();
				for (Point pt : s.getValue()) {
					JsonObject o = new JsonObject();
					o.addProperty("at", pt.at());
					o.addProperty("xp", pt.xp());
					o.addProperty("level", pt.level());
					if (!pt.exact()) o.addProperty("exact", false);
					arr.add(o);
				}
				skills.add(s.getKey(), arr);
			}
			ps.add(e.getKey(), skills);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		JsonObject ps = root.has("profiles") ? root.getAsJsonObject("profiles") : new JsonObject();
		for (var e : ps.entrySet()) {
			Map<String, List<Point>> skills = new LinkedHashMap<>();
			for (var s : e.getValue().getAsJsonObject().entrySet()) {
				if (SkillTable.byKey(s.getKey()) == null) continue;
				List<Point> pts = new ArrayList<>();
				for (JsonElement el : s.getValue().getAsJsonArray()) {
					JsonObject o = el.getAsJsonObject();
					pts.add(new Point(o.get("at").getAsLong(), o.get("xp").getAsDouble(), o.has("level") ? o.get("level").getAsInt() : 0,
							!o.has("exact") || o.get("exact").getAsBoolean()));
				}
				skills.put(s.getKey(), pts);
			}
			profiles.put(e.getKey(), skills);
		}
	}
}
