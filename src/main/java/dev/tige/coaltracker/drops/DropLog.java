package dev.tige.coaltracker.drops;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Rare drop log (G23, 3.54.0): every rare drop across activities with its value then and how many actions
 * (bosses, sea creatures, burrows, runs, blocks, logs) since the last drop of the same item. Pure state,
 * unit tested; saved as rare-drops.json by {@link RareDrops}.
 *
 * "Since last" counts in the activity's own unit from lifetime counters this log keeps itself, so it starts
 * at the first drop seen after 3.54.0 (decision RD3). Drops outside a tracked activity ("other") get the
 * time since the last one instead.
 */
public final class DropLog {
	/** At most this many drops are kept; the oldest go first. */
	public static final int MAX = 3000;
	public static final String OTHER = "other";

	public static final class Entry {
		public long at;
		public String item;
		public int count = 1;
		public String rarity;
		/** Magic Find shown in the message, -1 if none. */
		public double magicFind = -1;
		/** Activity key ("mining", "slayer", ...) or {@link #OTHER}. */
		public String activity;
		/** Coins for all of {@link #count} at the time, or -1 if unknown. */
		public double value = -1;
		/** Actions since the last drop of the same item in this activity, or -1 for the first one logged. */
		public long since = -1;
		/** Ms since the last drop of the same item, or -1 for the first one logged. */
		public long sinceMs = -1;
		public String profile;
		/** Copied from a session saved before the log existed: time is the session's end, no Magic Find. */
		public boolean old;

		JsonObject toJson() {
			JsonObject o = new JsonObject();
			o.addProperty("at", at);
			o.addProperty("item", item);
			if (count != 1) o.addProperty("n", count);
			o.addProperty("rarity", rarity);
			if (magicFind >= 0) o.addProperty("mf", magicFind);
			o.addProperty("act", activity);
			if (value >= 0) o.addProperty("value", Math.round(value));
			if (since >= 0) o.addProperty("since", since);
			if (sinceMs >= 0) o.addProperty("sinceMs", sinceMs);
			if (profile != null) o.addProperty("profile", profile);
			if (old) o.addProperty("old", true);
			return o;
		}

		static Entry of(JsonObject o) {
			Entry e = new Entry();
			e.at = o.has("at") ? o.get("at").getAsLong() : 0;
			String raw = o.has("item") ? o.get("item").getAsString() : "?";
			e.item = DropText.cleanName(raw);
			e.count = o.has("n") ? o.get("n").getAsInt() : 1;
			e.rarity = o.has("rarity") ? o.get("rarity").getAsString() : "RARE";
			e.magicFind = o.has("mf") ? o.get("mf").getAsDouble() : DropText.magicFindIn(raw);
			e.activity = o.has("act") ? o.get("act").getAsString() : OTHER;
			e.value = o.has("value") ? o.get("value").getAsDouble() : -1;
			e.since = o.has("since") ? o.get("since").getAsLong() : -1;
			e.sinceMs = o.has("sinceMs") ? o.get("sinceMs").getAsLong() : -1;
			e.profile = o.has("profile") && !o.get("profile").isJsonNull() ? o.get("profile").getAsString() : null;
			e.old = o.has("old") && o.get("old").getAsBoolean();
			return e;
		}
	}

	/** The unit "since last" counts in, by activity key; null for {@link #OTHER} (time instead). */
	public static String unit(String activity) {
		if (activity == null) return null;
		return switch (activity) {
			case "mining" -> "blocks";
			case "fishing" -> "sea creatures";
			case "foraging" -> "logs";
			case "slayer" -> "bosses";
			case "dungeons" -> "runs";
			case "diana" -> "burrows";
			default -> null;
		};
	}

	private final List<Entry> entries = new ArrayList<>();
	/** Lifetime action counters by "profile|activity". */
	private final Map<String, Long> units = new HashMap<>();
	/** Last drop of an item by "profile|activity|item": {units then, time}. */
	private final Map<String, long[]> last = new HashMap<>();
	/** Session totals last read from each tracker, to turn them into deltas (not saved). */
	private final Map<String, Long> seen = new HashMap<>();
	private boolean backfilled;

	private static String p(String profile) {
		return profile == null ? "" : profile;
	}

	private static String itemKey(String profile, String activity, String item) {
		return p(profile) + "|" + activity + "|" + item.toLowerCase(Locale.ROOT);
	}

	/** Adds actions to an activity's lifetime counter. */
	public void addUnits(String profile, String activity, long n) {
		if (n <= 0 || activity == null) return;
		units.merge(p(profile) + "|" + activity, n, Long::sum);
	}

	/**
	 * Feeds a tracker's running session total (bosses slain, sea creatures, ...). Only the increase since the
	 * last reading is added; a smaller number means a new session started, so it counts from zero.
	 */
	public void observeTotal(String profile, String activity, long total) {
		if (activity == null || total < 0) return;
		Long before = seen.put(activity, total);
		if (before == null) return; // first reading after start-up: the session may predate this run
		long delta = total >= before ? total - before : total;
		addUnits(profile, activity, delta);
	}

	public long units(String profile, String activity) {
		return units.getOrDefault(p(profile) + "|" + activity, 0L);
	}

	/** Logs a drop and returns its entry. {@code unitPrice} is coins for one item, or -1 if unknown. */
	public Entry onDrop(long now, DropText.Drop d, String activity, double unitPrice, String profile) {
		String act = activity == null || unit(activity) == null ? OTHER : activity;
		Entry e = new Entry();
		e.at = now;
		e.item = d.item();
		e.count = d.count();
		e.rarity = d.rarity();
		e.magicFind = d.magicFind();
		e.activity = act;
		e.value = unitPrice > 0 ? unitPrice * d.count() : -1;
		e.profile = profile;
		String key = itemKey(profile, act, d.item());
		long u = units(profile, act);
		long[] prev = last.get(key);
		if (prev != null) {
			e.sinceMs = Math.max(0, now - prev[1]);
			if (unit(act) != null) e.since = Math.max(0, u - prev[0]);
		}
		last.put(key, new long[]{u, now});
		entries.add(e);
		while (entries.size() > MAX) entries.remove(0);
		return e;
	}

	/** Adds an older drop (from a saved session) without touching the counters. */
	public void addOld(long at, String item, int count, String rarity, String activity, double value, String profile) {
		Entry e = new Entry();
		e.at = at;
		e.item = DropText.cleanName(item);
		e.magicFind = DropText.magicFindIn(item);
		e.count = Math.max(1, count);
		e.rarity = rarity == null ? "RARE" : rarity;
		e.activity = activity == null || unit(activity) == null ? OTHER : activity;
		e.value = value > 0 ? value : -1;
		e.profile = profile;
		e.old = true;
		int i = entries.size();
		while (i > 0 && entries.get(i - 1).at > at) i--;
		entries.add(i, e);
		while (entries.size() > MAX) entries.remove(0);
	}

	public boolean backfilled() { return backfilled; }
	public void markBackfilled() { backfilled = true; }

	/** All drops, oldest first. */
	public List<Entry> entries() { return entries; }

	/** Drops of a profile (null = all), an activity (null = all) and at least {@code minValue} coins, newest first. */
	public List<Entry> view(String profile, String activity, double minValue) {
		List<Entry> out = new ArrayList<>();
		for (int i = entries.size() - 1; i >= 0; i--) {
			Entry e = entries.get(i);
			if (profile != null && e.profile != null && !profile.equals(e.profile)) continue;
			if (activity != null && !activity.equals(e.activity)) continue;
			if (minValue > 0 && e.value < minValue) continue;
			out.add(e);
		}
		return out;
	}

	/** Drops between two times (inclusive), oldest first. */
	public List<Entry> between(long from, long to) {
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries) if (!e.old && e.at >= from && e.at <= to) out.add(e);
		return out;
	}

	/** Per item: count and total value, most valuable first. */
	public record ItemStat(String item, String activity, long drops, double value, double avgSince, String unit) {}

	public List<ItemStat> byItem(String profile, String activity) {
		Map<String, double[]> m = new LinkedHashMap<>();
		Map<String, String> act = new HashMap<>();
		Map<String, String> name = new HashMap<>();
		for (Entry e : view(profile, activity, 0)) {
			String k = e.activity + "|" + e.item.toLowerCase(Locale.ROOT);
			double[] s = m.computeIfAbsent(k, x -> new double[4]);
			s[0] += e.count;
			if (e.value > 0) s[1] += e.value;
			if (e.since >= 0) {
				s[2] += e.since;
				s[3]++;
			}
			act.put(k, e.activity);
			name.putIfAbsent(k, e.item);
		}
		List<ItemStat> out = new ArrayList<>();
		for (Map.Entry<String, double[]> x : m.entrySet()) {
			double[] s = x.getValue();
			String a = act.get(x.getKey());
			out.add(new ItemStat(name.get(x.getKey()), a, (long) s[0], s[1], s[3] == 0 ? -1 : s[2] / s[3], unit(a)));
		}
		out.sort((a, b) -> Double.compare(b.value(), a.value()));
		return out;
	}

	/** "Rare drops 3 worth 12.5M: Overflux Capacitor, ..." for the session recap, or null when there were none. */
	public static String recapLine(List<Entry> es) {
		if (es == null || es.isEmpty()) return null;
		List<Entry> sorted = new ArrayList<>(es);
		sorted.sort((a, b) -> Double.compare(b.value, a.value));
		double total = 0;
		for (Entry e : es) if (e.value > 0) total += e.value;
		StringBuilder sb = new StringBuilder("§fRare drops §d").append(es.size());
		if (total > 0) sb.append(" §7worth §6").append(dev.tige.coaltracker.core.TextUtil.fmt(total));
		sb.append("§7: ");
		for (int i = 0; i < Math.min(3, sorted.size()); i++) {
			Entry e = sorted.get(i);
			sb.append(i > 0 ? "§7, " : "").append("§d").append(e.count > 1 ? e.count + "x " : "").append(e.item);
		}
		if (sorted.size() > 3) sb.append(" §7+").append(sorted.size() - 3).append(" more");
		return sb.toString();
	}

	public String toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("version", 1);
		o.addProperty("backfilled", backfilled);
		JsonObject u = new JsonObject();
		for (Map.Entry<String, Long> e : units.entrySet()) u.addProperty(e.getKey(), e.getValue());
		o.add("units", u);
		JsonObject l = new JsonObject();
		for (Map.Entry<String, long[]> e : last.entrySet()) {
			JsonArray a = new JsonArray();
			a.add(e.getValue()[0]);
			a.add(e.getValue()[1]);
			l.add(e.getKey(), a);
		}
		o.add("last", l);
		JsonArray arr = new JsonArray();
		for (Entry e : entries) arr.add(e.toJson());
		o.add("drops", arr);
		return o.toString();
	}

	public void load(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		entries.clear();
		units.clear();
		last.clear();
		backfilled = o.has("backfilled") && o.get("backfilled").getAsBoolean();
		if (o.has("units")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("units").entrySet()) units.put(e.getKey(), e.getValue().getAsLong());
		if (o.has("last")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("last").entrySet()) {
			JsonArray a = e.getValue().getAsJsonArray();
			last.put(e.getKey(), new long[]{a.get(0).getAsLong(), a.get(1).getAsLong()});
		}
		if (o.has("drops")) for (JsonElement e : o.getAsJsonArray("drops")) entries.add(Entry.of(e.getAsJsonObject()));
	}
}
