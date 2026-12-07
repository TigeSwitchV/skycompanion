package dev.tige.coaltracker.health;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What each reader of Hypixel text has seen (3.18.0, idea G16). Pure state, no Minecraft classes, so it
 * can be unit tested. Saved as {@code feature-health.json}:
 * <pre>{"formatVersion":1,"readers":{"&lt;id&gt;":{"first":ms,"last":ms,"count":n,"version":"3.18.0",
 *   "errors":n,"lastErrorAt":ms,"lastError":"..","lastErrorLine":"..","odd":n,"lastOddAt":ms,"lastOddLine":".."}}}</pre>
 * Readers this version does not know are kept as read, so an older or newer jar loses nothing.
 * <p>3.105.0 (G33) adds, all optional: per reader {@code "days"} (local days it matched, newest last),
 * {@code "oddDays"} (days it saw text it could not read) and {@code "alertedFor"} (the {@code last} value
 * it was reported as stopped for, -1 never); at the top {@code "activeDays":{"mining":["2026-12-05",..]}}.
 */
public final class HealthBook {
	public static final int FORMAT = 1;
	/** Longest stored sample line; Hypixel lines are short, menu lore is cut here. */
	public static final int MAX_LINE = 200;
	/** Days kept per reader (matched / could not read). */
	public static final int KEEP_DAYS = 14;
	/** Active days kept per activity. */
	public static final int KEEP_ACTIVE_DAYS = 30;

	/** One reader's record. Fields are only changed inside the book's lock. */
	public static final class Entry {
		public long first, last, count;
		public String version = "";
		public long errors, lastErrorAt;
		public String lastError = "", lastErrorLine = "";
		/** Text that looked like this reader's kind but gave nothing ("[Sacks]" line with no items, say). */
		public long odd, lastOddAt;
		public String lastOddLine = "";
		/** Local days ("yyyy-MM-dd", oldest first) it matched / saw unreadable text, at most {@link #KEEP_DAYS}. */
		public List<String> days = new ArrayList<>(), oddDays = new ArrayList<>();
		/** The {@link #last} value this reader was last reported as stopped for; -1 = never reported. */
		public long alertedFor = -1;

		Entry copy() {
			Entry e = new Entry();
			e.first = first; e.last = last; e.count = count; e.version = version;
			e.errors = errors; e.lastErrorAt = lastErrorAt; e.lastError = lastError; e.lastErrorLine = lastErrorLine;
			e.odd = odd; e.lastOddAt = lastOddAt; e.lastOddLine = lastOddLine;
			e.days = new ArrayList<>(days); e.oddDays = new ArrayList<>(oddDays); e.alertedFor = alertedFor;
			return e;
		}

		public boolean seen() {
			return count > 0;
		}
	}

	private final Map<String, Entry> entries = new LinkedHashMap<>();
	/** Days each activity ran long enough to count (see {@code BrokeRule}), oldest first. */
	private final Map<String, List<String>> activeDays = new LinkedHashMap<>();
	private final ZoneId zone;
	private long dayFrom = Long.MAX_VALUE, dayTo = Long.MIN_VALUE;
	private String dayKey = "";

	public HealthBook() {
		this(ZoneId.systemDefault());
	}

	public HealthBook(ZoneId zone) {
		this.zone = zone;
	}

	/** The local day of a time, as "yyyy-MM-dd". Cached, since readers call this many times a second. */
	public synchronized String day(long ms) {
		if (ms < dayFrom || ms >= dayTo) {
			LocalDate d = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate();
			dayKey = d.toString();
			dayFrom = d.atStartOfDay(zone).toInstant().toEpochMilli();
			dayTo = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
		}
		return dayKey;
	}

	/** Adds a day to the end of a list of days kept in order, dropping the oldest past {@code keep}. */
	static void addDay(List<String> list, String day, int keep) {
		if (!list.isEmpty() && list.get(list.size() - 1).equals(day)) return;
		if (list.contains(day)) return;
		list.add(day);
		list.sort(null);
		while (list.size() > keep) list.remove(0);
	}

	/** The activity ({@code BrokeRule.Watch} key) ran long enough today to count as an active day. */
	public synchronized void markActive(String activity, String day) {
		List<String> l = activeDays.computeIfAbsent(activity, k -> new ArrayList<>());
		int before = l.size();
		String lastBefore = before == 0 ? null : l.get(before - 1);
		addDay(l, day, KEEP_ACTIVE_DAYS);
		if (l.size() != before || !day.equals(lastBefore)) dirty = true;
	}

	/** Copy of the active days of one activity, oldest first. */
	public synchronized List<String> activeDays(String activity) {
		List<String> l = activeDays.get(activity);
		return l == null ? new ArrayList<>() : new ArrayList<>(l);
	}

	/** Notes that a reader was reported as stopped for its current last match. */
	public synchronized void alerted(String id, long forLast) {
		e(id).alertedFor = forLast;
		dirty = true;
	}
	/** Records of readers this version has no catalog entry for, kept untouched for other versions. */
	private final Map<String, JsonObject> foreign = new LinkedHashMap<>();
	private long clearedAt;
	private boolean dirty;

	private Entry e(String id) {
		return entries.computeIfAbsent(id, k -> new Entry());
	}

	/** The reader matched real text. Returns true the first time it ever did. */
	public synchronized boolean hit(String id, long now, String version) {
		Entry e = e(id);
		boolean first = e.count == 0;
		if (first) {
			e.first = now;
			e.version = version == null ? "" : version;
		}
		e.count++;
		e.last = now;
		addDay(e.days, day(now), KEEP_DAYS);
		dirty = true;
		return first;
	}

	/** The reader threw on this text. */
	public synchronized void error(String id, long now, String error, String line) {
		Entry e = e(id);
		e.errors++;
		e.lastErrorAt = now;
		e.lastError = cut(error);
		e.lastErrorLine = cut(line);
		dirty = true;
	}

	/** Text that looked like the reader's kind but gave nothing. */
	public synchronized void odd(String id, long now, String line) {
		Entry e = e(id);
		e.odd++;
		e.lastOddAt = now;
		e.lastOddLine = cut(line);
		addDay(e.oddDays, day(now), KEEP_DAYS);
		dirty = true;
	}

	/** A copy of one reader's record, or an empty one when it has none. */
	public synchronized Entry get(String id) {
		Entry e = entries.get(id);
		return e == null ? new Entry() : e.copy();
	}

	/** Forgets everything (the page's Clear button). Readers of other versions go too. */
	public synchronized void clear(long now) {
		entries.clear();
		foreign.clear();
		activeDays.clear();
		clearedAt = now;
		dirty = true;
	}

	public synchronized long clearedAt() {
		return clearedAt;
	}

	/** True once after something changed, so the caller saves. */
	public synchronized boolean takeDirty() {
		boolean d = dirty;
		dirty = false;
		return d;
	}

	static String cut(String s) {
		if (s == null) return "";
		s = s.replace('\n', ' ').replace('\r', ' ');
		return s.length() <= MAX_LINE ? s : s.substring(0, MAX_LINE - 1) + "…";
	}

	// ---- JSON ---------------------------------------------------------------------------------

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		root.addProperty("clearedAt", clearedAt);
		JsonObject rs = new JsonObject();
		for (Map.Entry<String, JsonObject> f : foreign.entrySet()) rs.add(f.getKey(), f.getValue());
		for (Map.Entry<String, Entry> me : entries.entrySet()) {
			Entry e = me.getValue();
			JsonObject o = new JsonObject();
			o.addProperty("first", e.first);
			o.addProperty("last", e.last);
			o.addProperty("count", e.count);
			o.addProperty("version", e.version);
			o.addProperty("errors", e.errors);
			o.addProperty("lastErrorAt", e.lastErrorAt);
			o.addProperty("lastError", e.lastError);
			o.addProperty("lastErrorLine", e.lastErrorLine);
			o.addProperty("odd", e.odd);
			o.addProperty("lastOddAt", e.lastOddAt);
			o.addProperty("lastOddLine", e.lastOddLine);
			o.add("days", strings(e.days));
			o.add("oddDays", strings(e.oddDays));
			o.addProperty("alertedFor", e.alertedFor);
			rs.add(me.getKey(), o);
		}
		root.add("readers", rs);
		JsonObject ad = new JsonObject();
		for (Map.Entry<String, List<String>> me : activeDays.entrySet()) ad.add(me.getKey(), strings(me.getValue()));
		root.add("activeDays", ad);
		return root.toString();
	}

	/**
	 * Reads a saved book. {@code known} says which ids this version reads; the others are kept as they are.
	 * Records already counted in this run (before the file finished loading) are added on top.
	 */
	public synchronized void load(String json, java.util.function.Predicate<String> known) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		clearedAt = num(root, "clearedAt");
		JsonElement adEl = root.get("activeDays");
		if (adEl != null && adEl.isJsonObject()) {
			for (Map.Entry<String, JsonElement> me : adEl.getAsJsonObject().entrySet()) {
				List<String> l = activeDays.computeIfAbsent(me.getKey(), k -> new ArrayList<>());
				for (String d : days(me.getValue())) addDay(l, d, KEEP_ACTIVE_DAYS);
			}
		}
		JsonElement rsEl = root.get("readers");
		if (rsEl == null || !rsEl.isJsonObject()) return;
		for (Map.Entry<String, JsonElement> me : rsEl.getAsJsonObject().entrySet()) {
			if (!me.getValue().isJsonObject()) continue;
			JsonObject o = me.getValue().getAsJsonObject();
			if (!known.test(me.getKey())) {
				foreign.put(me.getKey(), o);
				continue;
			}
			Entry saved = new Entry();
			saved.first = num(o, "first");
			saved.last = num(o, "last");
			saved.count = num(o, "count");
			saved.version = str(o, "version");
			saved.errors = num(o, "errors");
			saved.lastErrorAt = num(o, "lastErrorAt");
			saved.lastError = str(o, "lastError");
			saved.lastErrorLine = str(o, "lastErrorLine");
			saved.odd = num(o, "odd");
			saved.lastOddAt = num(o, "lastOddAt");
			saved.lastOddLine = str(o, "lastOddLine");
			for (String d : days(o.get("days"))) addDay(saved.days, d, KEEP_DAYS);
			for (String d : days(o.get("oddDays"))) addDay(saved.oddDays, d, KEEP_DAYS);
			saved.alertedFor = o.has("alertedFor") ? num(o, "alertedFor") : -1;
			Entry now = entries.get(me.getKey());
			if (now != null) merge(saved, now);
			entries.put(me.getKey(), saved);
		}
	}

	/** Adds what this run already saw ({@code now}) onto the saved record. */
	private static void merge(Entry saved, Entry now) {
		if (saved.count == 0) {
			saved.first = now.first;
			saved.version = now.version;
		}
		saved.count += now.count;
		saved.last = Math.max(saved.last, now.last);
		saved.errors += now.errors;
		if (now.lastErrorAt >= saved.lastErrorAt && now.errors > 0) {
			saved.lastErrorAt = now.lastErrorAt;
			saved.lastError = now.lastError;
			saved.lastErrorLine = now.lastErrorLine;
		}
		saved.odd += now.odd;
		if (now.lastOddAt >= saved.lastOddAt && now.odd > 0) {
			saved.lastOddAt = now.lastOddAt;
			saved.lastOddLine = now.lastOddLine;
		}
		for (String d : now.days) addDay(saved.days, d, KEEP_DAYS);
		for (String d : now.oddDays) addDay(saved.oddDays, d, KEEP_DAYS);
		if (now.alertedFor != -1) saved.alertedFor = now.alertedFor;
	}

	private static com.google.gson.JsonArray strings(List<String> l) {
		com.google.gson.JsonArray a = new com.google.gson.JsonArray();
		for (String s : l) a.add(s);
		return a;
	}

	/** Day strings from a JSON array; anything that is not "yyyy-MM-dd" is skipped. */
	private static List<String> days(JsonElement el) {
		List<String> out = new ArrayList<>();
		if (el == null || !el.isJsonArray()) return out;
		for (JsonElement x : el.getAsJsonArray()) {
			if (x == null || !x.isJsonPrimitive()) continue;
			String d = x.getAsString();
			if (d.matches("\\d{4}-\\d{2}-\\d{2}")) out.add(d);
		}
		return out;
	}

	private static long num(JsonObject o, String k) {
		JsonElement e = o.get(k);
		try {
			return e == null || e.isJsonNull() ? 0 : e.getAsLong();
		} catch (Exception x) {
			return 0;
		}
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? "" : e.getAsString();
	}
}
