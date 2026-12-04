package dev.tige.coaltracker.events;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Sky Mall buffs and mining events over time (3.6.0, idea M2). Pure: fed chat lines and menu readings
 * with wall-clock times; no game classes. Keeps a short global history so a session can be cut out of it
 * at any time, which also covers events that started before the session did.
 */
public final class EventLog {
	/** A banner title counts only when its "Passive Active Event" line follows within this time. */
	static final long BANNER_CONFIRM_MS = 2_000;
	static final int MAX_CLOSED = 300;
	static final int MAX_DAYS = 300;

	public record Stretch(String kind, String name, String key, long start, long end, boolean startSeen, boolean endSeen,
						 String source, double nearbyAvg) {
		public long ms() { return Math.max(0, end - start); }
	}

	private static final class Open {
		final String name;
		final long start;
		final boolean startSeen;
		double nearbySum;
		int nearbyN;
		Open(String name, long start, boolean startSeen) { this.name = name; this.start = start; this.startSeen = startSeen; }
	}

	private record Buff(String text, String source) {}

	private EventText.Banner pending;
	private long pendingAt;
	private final Map<String, Open> open = new LinkedHashMap<>();
	private final List<Stretch> closed = new ArrayList<>();
	private final TreeMap<Long, Buff> skyMall = new TreeMap<>();
	/** When the player last arrived in a lobby; an event that ends without a seen start ran at least since then. */
	private long lobbySince;
	private long version;

	/** One chat line. Returns true when it was an event or Sky Mall line. */
	public synchronized boolean onLine(String line, long now) {
		EventText.Banner b = EventText.banner(line);
		if (b != null) {
			pending = b;
			pendingAt = now;
			return true;
		}
		if (pending != null && EventText.isEventKind(line)) {
			EventText.Banner p = pending;
			pending = null;
			if (now - pendingAt <= BANNER_CONFIRM_MS) {
				if (p.started()) start(p.name(), pendingAt);
				else end(p.name(), pendingAt);
				return true;
			}
			return false;
		}
		String buff = EventText.newBuff(line);
		if (buff != null) {
			onSkyMallBuff(buff, "chat", now);
			return true;
		}
		return EventText.isNewDay(line);
	}

	private void start(String name, long now) {
		if (open.containsKey(name)) return; // the same banner twice
		open.put(name, new Open(name, now, true));
		version++;
	}

	private void end(String name, long now) {
		Open o = open.remove(name);
		if (o == null) o = new Open(name, lobbySince > 0 ? lobbySince : now, false);
		addClosed(o, now, true);
	}

	private void addClosed(Open o, long end, boolean endSeen) {
		if (end > o.start) closed.add(new Stretch("EVENT", o.name, null, o.start, end, o.startSeen, endSeen, "chat",
				o.nearbyN > 0 ? o.nearbySum / o.nearbyN : -1));
		while (closed.size() > MAX_CLOSED) closed.remove(0);
		version++;
	}

	/** The Sky Mall buff read now (from chat or the /hotm menu); it holds for the whole SkyBlock day. */
	public synchronized void onSkyMallBuff(String buff, String source, long now) {
		long day = EventText.dayStart(now);
		Buff old = skyMall.get(day);
		if (old != null && old.text().equals(buff)) return;
		skyMall.put(day, new Buff(buff, source));
		while (skyMall.size() > MAX_DAYS) skyMall.pollFirstEntry();
		version++;
	}

	/** A warp or lobby change: events belong to one lobby, so open ones end here (end not seen). */
	public synchronized void onLobbyChange(long now) {
		for (Open o : open.values()) addClosed(o, now, false);
		open.clear();
		pending = null;
		lobbySince = now;
		version++;
	}

	/** The sidebar's "Nearby Players" count, sampled while an event is open. */
	public synchronized void onNearbyPlayers(int n) {
		for (Open o : open.values()) {
			o.nearbySum += n;
			o.nearbyN++;
		}
	}

	public synchronized boolean anyOpen() { return !open.isEmpty(); }
	public synchronized long version() { return version; }

	/** The current Sky Mall buff if it was read today, else null. */
	public synchronized String skyMallNow(long now) {
		Buff b = skyMall.get(EventText.dayStart(now));
		return b == null ? null : b.text();
	}

	/** Everything that overlaps [from, to], cut to it: Sky Mall days first (same buff on following days merged), then events by start. */
	public synchronized List<Stretch> between(long from, long to) {
		List<Stretch> out = new ArrayList<>();
		if (to <= from) return out;
		Stretch last = null;
		for (long d = EventText.dayStart(from); d < to; d += EventText.DAY_MS) {
			long s = Math.max(d, from), e = Math.min(d + EventText.DAY_MS, to);
			if (e <= s) continue;
			Buff b = skyMall.get(d);
			String text = b == null ? null : b.text();
			String key = EventText.buffKey(text);
			if (last != null && last.key().equals(key) && java.util.Objects.equals(last.name(), text) && last.end() == s) {
				last = new Stretch("SKY_MALL", text, key, last.start(), e, true, true, last.source(), -1);
				out.set(out.size() - 1, last);
			} else {
				last = new Stretch("SKY_MALL", text, key, s, e, true, true, b == null ? null : b.source(), -1);
				out.add(last);
			}
		}
		List<Stretch> ev = new ArrayList<>();
		for (Stretch c : closed) {
			if (c.end() <= from || c.start() >= to) continue;
			ev.add(new Stretch(c.kind(), c.name(), null, Math.max(c.start(), from), Math.min(c.end(), to),
					c.startSeen() && c.start() >= from, c.endSeen() && c.end() <= to, c.source(), c.nearbyAvg()));
		}
		for (Open o : open.values()) {
			if (o.start >= to) continue;
			ev.add(new Stretch("EVENT", o.name, null, Math.max(o.start, from), to, o.startSeen && o.start >= from, false, "chat",
					o.nearbyN > 0 ? o.nearbySum / o.nearbyN : -1));
		}
		ev.sort((a, b) -> Long.compare(a.start(), b.start()));
		out.addAll(ev);
		return out;
	}

	/** The "events" part of a session file (add-only), or null when nothing overlaps. */
	public JsonObject toJson(long from, long to) {
		List<Stretch> all = between(from, to);
		if (all.isEmpty()) return null;
		JsonObject o = new JsonObject();
		o.addProperty("v", 1);
		JsonArray mall = new JsonArray(), events = new JsonArray();
		for (Stretch s : all) {
			JsonObject j = new JsonObject();
			j.addProperty("start", s.start());
			j.addProperty("end", s.end());
			if (s.kind().equals("SKY_MALL")) {
				if (s.name() != null) j.addProperty("buff", s.name());
				j.addProperty("key", s.key());
				if (s.source() != null) j.addProperty("source", s.source());
				mall.add(j);
			} else {
				j.addProperty("name", s.name());
				j.addProperty("startSeen", s.startSeen());
				j.addProperty("endSeen", s.endSeen());
				if (s.nearbyAvg() >= 0) j.addProperty("nearbyAvg", Math.round(s.nearbyAvg() * 10) / 10.0);
				events.add(j);
			}
		}
		o.add("skyMall", mall);
		o.add("events", events);
		return o;
	}

	/** Reads the stretches back from a session file's "events" part (for recaps and the dashboard). */
	public static List<Stretch> fromJson(JsonObject part) {
		List<Stretch> out = new ArrayList<>();
		if (part == null) return out;
		if (part.has("skyMall") && part.get("skyMall").isJsonArray()) {
			for (JsonElement e : part.getAsJsonArray("skyMall")) {
				if (!e.isJsonObject()) continue;
				JsonObject j = e.getAsJsonObject();
				String buff = j.has("buff") ? j.get("buff").getAsString() : null;
				out.add(new Stretch("SKY_MALL", buff, EventText.buffKey(buff), j.get("start").getAsLong(), j.get("end").getAsLong(),
						true, true, j.has("source") ? j.get("source").getAsString() : null, -1));
			}
		}
		if (part.has("events") && part.get("events").isJsonArray()) {
			for (JsonElement e : part.getAsJsonArray("events")) {
				if (!e.isJsonObject()) continue;
				JsonObject j = e.getAsJsonObject();
				out.add(new Stretch("EVENT", j.get("name").getAsString(), null, j.get("start").getAsLong(), j.get("end").getAsLong(),
						!j.has("startSeen") || j.get("startSeen").getAsBoolean(), !j.has("endSeen") || j.get("endSeen").getAsBoolean(),
						"chat", j.has("nearbyAvg") ? j.get("nearbyAvg").getAsDouble() : -1));
			}
		}
		return out;
	}

	/** Total time per label, in first-seen order: Sky Mall buffs then events. */
	public static Map<String, Long> totals(List<Stretch> stretches, String kind) {
		Map<String, Long> m = new LinkedHashMap<>();
		for (Stretch s : stretches) {
			if (!s.kind().equals(kind)) continue;
			String label = kind.equals("SKY_MALL") ? EventText.buffLabel(s.name()) : s.name();
			m.merge(label, s.ms(), Long::sum);
		}
		return m;
	}

}
