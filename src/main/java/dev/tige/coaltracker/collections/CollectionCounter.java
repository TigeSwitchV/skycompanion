package dev.tige.coaltracker.collections;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.storage.CollectionStore;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Counts pickups for every collection the session tracker does not feed (3.16.0, Tige's pick of idea S9:
 * farming crops, mob drops, logs and so on), anywhere on SkyBlock, so collection goals move between two
 * readings of the collection menu. Same rules as the coal tracker, per collection instead of per material:
 * <ul>
 * <li>inventory gains only while no menu is open (chests, Bazaar buys and trades are ignored)</li>
 * <li>"[Sacks] +N" lines, minus what just left the inventory (inventory to sack is not new)</li>
 * <li>a sack removal that matches one recent inventory gain undoes it (sack to inventory)</li>
 * <li>sack auto-compaction (-160 Wheat, +1 Enchanted Wheat in one message) cancels out</li>
 * </ul>
 * Also keeps, per collection, the time spent collecting it (gaps of up to {@link #ACTIVE_GAP_MS} between
 * gains) and day totals, for the per hour and per day averages. Pure logic; thread safe.
 */
public final class CollectionCounter {
	public static final long ACTIVE_GAP_MS = 60_000;
	/** Averages use the last this many days that collected the item (like the last 10 sessions for coal). */
	public static final int RATE_DAYS = 10;
	/** Per day averages cover this many calendar days, counting days without any. */
	public static final int DAY_WINDOW = 14;
	static final int KEEP_DAYS = 60;
	private static final long CREDIT_TTL_MS = 45_000;
	private static final long RECENT_GAIN_MS = 40_000;
	private static final int GRACE_TICKS_AFTER_MENU = 10;
	private static final int GRACE_TICKS_AFTER_WORLD = 60;
	private static final Pattern LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?)(?: \\(.*\\))?\\s*$", Pattern.MULTILINE);

	/** Per collection state. {@code days}: date to {units, ms}. */
	private static final class Count {
		long units, activeMs, lastGainAt;
		final TreeMap<String, long[]> days = new TreeMap<>();
		// Not saved: movement matching.
		long outflow, outflowAt;
		final ArrayDeque<long[]> recent = new ArrayDeque<>();
	}

	private final Map<String, Count> counts = new HashMap<>();
	private final Map<String, Long> lastInv = new HashMap<>();
	private boolean haveInv = false;
	private int grace = 0;
	private boolean dirty = false;
	public ZoneId zone = ZoneId.systemDefault();

	private static volatile Set<String> counted = null;

	/** True if this counter (not the session tracker) counts pickups for the collection. */
	public static boolean counts(String collectionId) {
		Set<String> s = counted;
		if (s == null) {
			Set<String> out = new HashSet<>();
			for (CollectionCatalog.Entry e : CollectionCatalog.all()) {
				if (CollectionStore.GEMSTONE.equals(e.id()) || e.forms().isEmpty()) continue;
				if (CollectionStore.materialsFor(e.id()).isEmpty()) out.add(e.id());
			}
			counted = s = Set.copyOf(out);
		}
		return s.contains(collectionId);
	}

	/** The form behind an item id, if this counter counts its collection. */
	public static CollectionCatalog.Hit countedForm(String itemId) {
		CollectionCatalog.Hit h = CollectionCatalog.formById(itemId);
		return h != null && counts(h.entry().id()) ? h : null;
	}

	private Count count(String id) {
		return counts.computeIfAbsent(id, k -> new Count());
	}

	public synchronized void onWorldChange() {
		haveInv = false;
		grace = GRACE_TICKS_AFTER_WORLD;
	}

	/** One tick's inventory totals in base units, per counted collection. */
	public synchronized void onInventory(Map<String, Long> inv, boolean menuOpen, long now) {
		if (!haveInv) {
			lastInv.clear();
			lastInv.putAll(inv);
			haveInv = true;
			return;
		}
		if (menuOpen) grace = Math.max(grace, GRACE_TICKS_AFTER_MENU);
		else if (grace > 0) grace--;
		Set<String> ids = new HashSet<>(lastInv.keySet());
		ids.addAll(inv.keySet());
		for (String id : ids) {
			long was = lastInv.getOrDefault(id, 0L), is = inv.getOrDefault(id, 0L);
			long delta = is - was;
			if (is == 0) lastInv.remove(id);
			else lastInv.put(id, is);
			if (delta == 0) continue;
			Count c = count(id);
			if (delta < 0) {
				if (now - c.outflowAt > CREDIT_TTL_MS) c.outflow = 0;
				c.outflow += -delta;
				c.outflowAt = now;
			} else if (!menuOpen && grace == 0) {
				gain(id, c, delta, now);
				while (!c.recent.isEmpty() && now - c.recent.peekFirst()[0] > RECENT_GAIN_MS) c.recent.pollFirst();
				c.recent.addLast(new long[]{now, delta});
			}
		}
	}

	/** One whole "[Sacks]" message (all its hovers joined). */
	public synchronized void onSackMessage(String hover, long now) {
		Map<String, TreeMap<Long, long[]>> byLevel = new HashMap<>();
		Matcher m = LINE.matcher(hover);
		while (m.find()) {
			long n;
			try {
				n = Long.parseLong(m.group(2).replace(",", ""));
			} catch (NumberFormatException e) {
				continue;
			}
			CollectionCatalog.Hit h = CollectionCatalog.formByName(m.group(3));
			if (h == null || !counts(h.entry().id())) continue;
			boolean add = m.group(1).equals("+");
			byLevel.computeIfAbsent(h.entry().id(), k -> new TreeMap<>()).computeIfAbsent(h.units(), k -> new long[2])[add ? 0 : 1] += n * h.units();
		}
		for (Map.Entry<String, TreeMap<Long, long[]>> e : byLevel.entrySet()) {
			TreeMap<Long, long[]> levels = e.getValue();
			// Auto-compaction: a higher form added against a lower form removed in the same message.
			for (Map.Entry<Long, long[]> hi : levels.descendingMap().entrySet()) {
				long[] h = hi.getValue();
				for (long[] lo : levels.headMap(hi.getKey(), false).descendingMap().values()) {
					long take = Math.min(h[0], lo[1]);
					h[0] -= take;
					lo[1] -= take;
				}
			}
			long added = 0, removed = 0;
			for (long[] v : levels.values()) {
				added += v[0];
				removed += v[1];
			}
			Count c = count(e.getKey());
			if (added > 0) {
				if (now - c.outflowAt > CREDIT_TTL_MS) c.outflow = 0;
				long offset = Math.min(c.outflow, added);
				c.outflow -= offset;
				if (added - offset > 0) gain(e.getKey(), c, added - offset, now);
			}
			if (removed > 0) {
				Iterator<long[]> it = c.recent.descendingIterator();
				while (it.hasNext()) {
					long[] g = it.next();
					if (now - g[0] > RECENT_GAIN_MS) break;
					if (g[1] == removed) {
						it.remove();
						ungain(c, removed, g[0]);
						break;
					}
				}
			}
		}
	}

	private String day(long at) {
		return LocalDate.ofInstant(Instant.ofEpochMilli(at), zone).toString();
	}

	private void gain(String id, Count c, long units, long now) {
		long ms = c.lastGainAt > 0 && now - c.lastGainAt <= ACTIVE_GAP_MS && now > c.lastGainAt ? now - c.lastGainAt : 0;
		c.units += units;
		c.activeMs += ms;
		c.lastGainAt = now;
		long[] d = c.days.computeIfAbsent(day(now), k -> new long[2]);
		d[0] += units;
		d[1] += ms;
		while (c.days.size() > KEEP_DAYS) c.days.pollFirstEntry();
		dirty = true;
	}

	private void ungain(Count c, long units, long at) {
		c.units = Math.max(0, c.units - units);
		long[] d = c.days.get(day(at));
		if (d != null) d[0] = Math.max(0, d[0] - units);
		dirty = true;
	}

	/** Everything counted for this collection since the counter began (on this profile). */
	public synchronized long units(String id) {
		Count c = counts.get(id);
		return c == null ? 0 : c.units;
	}

	/**
	 * Averages for time left: per hour over the last {@link #RATE_DAYS} days that collected it (time spent
	 * collecting only), per day over the last {@link #DAY_WINDOW} calendar days (or since counting began).
	 */
	public record Rate(double perHour, double perDay, int days) {}

	public synchronized Rate rate(String id, long now) {
		Count c = counts.get(id);
		if (c == null || c.days.isEmpty()) return new Rate(0, 0, 0);
		long units = 0, ms = 0;
		int n = 0;
		for (long[] d : c.days.descendingMap().values()) {
			if (n >= RATE_DAYS) break;
			if (d[0] <= 0) continue;
			units += d[0];
			ms += d[1];
			n++;
		}
		double perHour = ms < 60_000 ? 0 : units / (ms / 3_600_000.0);
		LocalDate today = LocalDate.ofInstant(Instant.ofEpochMilli(now), zone);
		LocalDate from = today.minusDays(DAY_WINDOW - 1);
		LocalDate first = LocalDate.parse(c.days.firstKey());
		if (first.isAfter(from)) from = first;
		long inWindow = 0;
		for (Map.Entry<String, long[]> e : c.days.tailMap(from.toString(), true).entrySet()) inWindow += e.getValue()[0];
		long dayCount = Math.max(1, today.toEpochDay() - from.toEpochDay() + 1);
		return new Rate(perHour, inWindow / (double) dayCount, n);
	}

	public synchronized boolean takeDirty() {
		boolean d = dirty;
		dirty = false;
		return d;
	}

	/** Saved form: {id: {"units", "activeMs", "days": {date: [units, ms]}}}. */
	public synchronized JsonObject toJson() {
		JsonObject o = new JsonObject();
		for (Map.Entry<String, Count> e : counts.entrySet()) {
			Count c = e.getValue();
			if (c.units == 0 && c.days.isEmpty()) continue;
			JsonObject j = new JsonObject();
			j.addProperty("units", c.units);
			j.addProperty("activeMs", c.activeMs);
			JsonObject days = new JsonObject();
			for (Map.Entry<String, long[]> d : c.days.entrySet()) {
				JsonArray a = new JsonArray();
				a.add(d.getValue()[0]);
				a.add(d.getValue()[1]);
				days.add(d.getKey(), a);
			}
			j.add("days", days);
			o.add(e.getKey(), j);
		}
		return o;
	}

	/** Replaces everything with a saved form (null = empty, e.g. a new profile). */
	public synchronized void load(JsonObject o) {
		counts.clear();
		haveInv = false;
		dirty = false;
		if (o == null) return;
		for (Map.Entry<String, JsonElement> e : o.entrySet()) {
			try {
				JsonObject j = e.getValue().getAsJsonObject();
				Count c = count(e.getKey());
				c.units = j.has("units") ? j.get("units").getAsLong() : 0;
				c.activeMs = j.has("activeMs") ? j.get("activeMs").getAsLong() : 0;
				if (j.has("days")) for (Map.Entry<String, JsonElement> d : j.getAsJsonObject("days").entrySet()) {
					JsonArray a = d.getValue().getAsJsonArray();
					c.days.put(d.getKey(), new long[]{a.get(0).getAsLong(), a.size() > 1 ? a.get(1).getAsLong() : 0});
				}
			} catch (Exception ignored) {
				// one bad entry does not lose the rest
			}
		}
	}
}
