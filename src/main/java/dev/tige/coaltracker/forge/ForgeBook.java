package dev.tige.coaltracker.forge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.dailies.DailyText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Forge profit ledger (3.25.0, idea E3, Tige's pick of 2026-11-28). Pure: no game classes, so it is
 * unit tested. Follows the tab list "Forges:" widget slot by slot:
 * <ul>
 *   <li>a slot that was EMPTY and now shows an item = a forge started (cost priced now);</li>
 *   <li>a slot that showed an item and is now EMPTY (or shows another item) = collected (value priced now).</li>
 * </ul>
 * A slot already busy the first time it is seen is logged too, marked "start not seen". Saved as
 * {@code forge-ledger.json}, per SkyBlock profile, add-only:
 * <pre>{"formatVersion":1,"profiles":{"&lt;id&gt;":{"readAt":0,"empty":[2,3],"slots":[{"n":1,...}],"history":[{...}]}},"ranking":{...}}</pre>
 */
public final class ForgeBook {
	public static final int FORMAT = 1;
	public static final String NO_PROFILE = "unknown";
	/** History kept per profile; oldest dropped first. */
	public static final int MAX_HISTORY = 2000;

	/** Prices and recipes, given by the game glue (or a test). */
	public interface Pricer {
		/** The repo item id for a name as the tab list shows it, or null. */
		String idOf(String name);

		/** Coins to start this forge (recipe inputs at buying prices); NaN when the recipe is unknown. */
		Cost cost(String id);

		/** Coins the output sells for (whole recipe output); NaN when unpriced. */
		double value(String id);

		/** Recipe time with Quick Forge applied, in ms; 0 when unknown. */
		long durationMs(String id);
	}

	/** Cost of one forge; {@code complete} false when an input had no price (counted as 0). */
	public record Cost(double coins, boolean complete) {
		public static final Cost UNKNOWN = new Cost(Double.NaN, false);
	}

	/** A slot that is working or ready. endAt / readyAt 0 = unknown; startedAt 0 = unknown. */
	public static final class Live {
		public int n;
		public String item, id;
		public long startedAt, endAt, readyAt;
		public boolean startSeen;
		public double cost = Double.NaN;
		public boolean costComplete;

		public boolean ready() { return readyAt > 0; }
	}

	/** One finished forge. durationMs 0 = unknown (start not seen and no recipe time). */
	public record Entry(int slot, String item, String id, long startedAt, boolean startSeen, long readyAt, long collectedAt,
						double cost, boolean costComplete, double value) {
		public boolean priced() { return !Double.isNaN(cost) && !Double.isNaN(value); }

		public double profit() { return priced() ? value - cost : Double.NaN; }

		public long durationMs() { return startedAt > 0 && readyAt > startedAt ? readyAt - startedAt : 0; }

		/** Profit per slot-hour; NaN when unpriced or the time is unknown. */
		public double perHour() {
			long d = durationMs();
			return d <= 0 || !priced() ? Double.NaN : profit() / (d / 3_600_000.0);
		}
	}

	static final class Profile {
		long readAt;
		final TreeSet<Integer> empty = new TreeSet<>();
		final TreeMap<Integer, Live> slots = new TreeMap<>();
		final List<Entry> history = new ArrayList<>();
		JsonObject extra = new JsonObject();
	}

	private final Map<String, Profile> profiles = new LinkedHashMap<>();
	private JsonObject ranking;
	private int version;

	private static String p(String profile) {
		return profile == null || profile.isEmpty() ? NO_PROFILE : profile;
	}

	private Profile prof(String profile) {
		return profiles.computeIfAbsent(p(profile), k -> new Profile());
	}

	/** Goes up on every change (the dashboard redraws on it). */
	public synchronized int version() { return version; }

	// ---- readings ----------------------------------------------------------------------------------

	/**
	 * One reading of the tab list's forge widget. Returns the forges collected in this reading
	 * (for a chat line), and changes the book when slots changed.
	 */
	public synchronized List<Entry> onSlots(String profile, List<DailyText.ForgeSlot> slots, long now, Pricer pricer) {
		Profile pr = prof(profile);
		List<Entry> done = new ArrayList<>();
		boolean changed = false;
		for (DailyText.ForgeSlot s : slots) {
			int n = s.number();
			Live live = pr.slots.get(n);
			if (s.empty()) {
				if (live != null) {
					done.add(finish(pr, live, now, pricer));
					pr.slots.remove(n);
					changed = true;
				}
				changed |= pr.empty.add(n);
				continue;
			}
			String item = ForgePrices.clean(s.item());
			if (live != null && !live.item.equals(item)) {
				// Collected and restarted between two readings: the new one's start was not seen.
				done.add(finish(pr, live, now, pricer));
				pr.slots.remove(n);
				live = null;
				changed = true;
			}
			if (live == null) {
				live = start(n, item, pr.empty.contains(n), s, now, pricer);
				pr.slots.put(n, live);
				changed = true;
			}
			changed |= pr.empty.remove(n);
			if (s.ready()) {
				if (live.readyAt == 0) {
					live.readyAt = live.endAt > 0 && live.endAt <= now ? live.endAt : now;
					changed = true;
				}
			} else if (s.msLeft() >= 0) {
				long end = now + s.msLeft();
				// The tab rounds to minutes or hours: keep the earlier estimate unless it moved a lot.
				if (live.endAt == 0 || Math.abs(live.endAt - end) > 120_000) {
					live.endAt = end;
					changed = true;
				}
			}
		}
		pr.readAt = now;
		if (changed) version++;
		return done;
	}

	private static Live start(int n, String item, boolean wasEmpty, DailyText.ForgeSlot s, long now, Pricer pricer) {
		Live l = new Live();
		l.n = n;
		l.item = item;
		l.id = pricer.idOf(item);
		l.startSeen = wasEmpty;
		if (wasEmpty) {
			l.startedAt = now;
		} else {
			long dur = l.id == null ? 0 : pricer.durationMs(l.id);
			if (dur > 0 && s.msLeft() >= 0 && !s.ready()) l.startedAt = now - Math.max(0, dur - s.msLeft());
		}
		if (s.msLeft() > 0) l.endAt = now + s.msLeft();
		Cost c = l.id == null ? Cost.UNKNOWN : pricer.cost(l.id);
		l.cost = c.coins();
		l.costComplete = c.complete();
		return l;
	}

	private static Entry finish(Profile pr, Live l, long now, Pricer pricer) {
		if (l.id == null) l.id = pricer.idOf(l.item); // the item list was not loaded when it started
		long ready = l.readyAt > 0 ? l.readyAt : l.endAt > 0 ? Math.min(l.endAt, now) : now;
		long started = l.startedAt;
		if (started == 0 && l.id != null) {
			long dur = pricer.durationMs(l.id);
			if (dur > 0) started = ready - dur;
		}
		double value = l.id == null ? Double.NaN : pricer.value(l.id);
		Entry e = new Entry(l.n, l.item, l.id, started, l.startSeen, ready, now, l.cost, l.costComplete, value);
		pr.history.add(e);
		while (pr.history.size() > MAX_HISTORY) pr.history.remove(0);
		return e;
	}

	/** Removes one history entry (the page's "Remove" on a wrong line). */
	public synchronized boolean remove(String profile, long collectedAt, int slot) {
		Profile pr = profiles.get(p(profile));
		if (pr == null) return false;
		boolean r = pr.history.removeIf(e -> e.collectedAt() == collectedAt && e.slot() == slot);
		if (r) version++;
		return r;
	}

	public synchronized List<Live> live(String profile) {
		Profile pr = profiles.get(p(profile));
		if (pr == null) return List.of();
		List<Live> out = new ArrayList<>();
		for (Live l : pr.slots.values()) out.add(copy(l));
		return out;
	}

	public synchronized List<Integer> emptySlots(String profile) {
		Profile pr = profiles.get(p(profile));
		return pr == null ? List.of() : List.copyOf(pr.empty);
	}

	public synchronized long readAt(String profile) {
		Profile pr = profiles.get(p(profile));
		return pr == null ? 0 : pr.readAt;
	}

	/** Newest first. */
	public synchronized List<Entry> history(String profile) {
		Profile pr = profiles.get(p(profile));
		if (pr == null) return List.of();
		List<Entry> out = new ArrayList<>(pr.history);
		Collections.reverse(out);
		return out;
	}

	public synchronized void setRanking(JsonObject r) {
		ranking = r;
	}

	private static Live copy(Live l) {
		Live c = new Live();
		c.n = l.n;
		c.item = l.item;
		c.id = l.id;
		c.startedAt = l.startedAt;
		c.endAt = l.endAt;
		c.readyAt = l.readyAt;
		c.startSeen = l.startSeen;
		c.cost = l.cost;
		c.costComplete = l.costComplete;
		return c;
	}

	// ---- totals ------------------------------------------------------------------------------------

	public record Totals(int forges, int priced, double profit, double cost, double value, double slotHours, double perHour) {}

	/** Totals of forges collected at or after {@code since} (0 = all). perHour only uses forges with a known time. */
	public static Totals totals(List<Entry> history, long since) {
		int n = 0, priced = 0;
		double profit = 0, cost = 0, value = 0, hours = 0, timedProfit = 0;
		for (Entry e : history) {
			if (e.collectedAt() < since) continue;
			n++;
			if (!e.priced()) continue;
			priced++;
			profit += e.profit();
			cost += e.cost();
			value += e.value();
			if (e.durationMs() > 0) {
				hours += e.durationMs() / 3_600_000.0;
				timedProfit += e.profit();
			}
		}
		return new Totals(n, priced, profit, cost, value, hours, hours > 0 ? timedProfit / hours : Double.NaN);
	}

	// ---- save file ---------------------------------------------------------------------------------

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Profile> pe : profiles.entrySet()) {
			Profile pr = pe.getValue();
			JsonObject po = pr.extra.deepCopy();
			po.addProperty("readAt", pr.readAt);
			JsonArray em = new JsonArray();
			for (int n : pr.empty) em.add(n);
			po.add("empty", em);
			JsonArray sl = new JsonArray();
			for (Live l : pr.slots.values()) {
				JsonObject o = new JsonObject();
				o.addProperty("n", l.n);
				o.addProperty("item", l.item);
				if (l.id != null) o.addProperty("id", l.id);
				o.addProperty("startedAt", l.startedAt);
				o.addProperty("startSeen", l.startSeen);
				o.addProperty("endAt", l.endAt);
				o.addProperty("readyAt", l.readyAt);
				num(o, "cost", l.cost);
				o.addProperty("costComplete", l.costComplete);
				sl.add(o);
			}
			po.add("slots", sl);
			JsonArray h = new JsonArray();
			for (Entry e : pr.history) {
				JsonObject o = new JsonObject();
				o.addProperty("slot", e.slot());
				o.addProperty("item", e.item());
				if (e.id() != null) o.addProperty("id", e.id());
				o.addProperty("startedAt", e.startedAt());
				o.addProperty("startSeen", e.startSeen());
				o.addProperty("readyAt", e.readyAt());
				o.addProperty("collectedAt", e.collectedAt());
				num(o, "cost", e.cost());
				o.addProperty("costComplete", e.costComplete());
				num(o, "value", e.value());
				h.add(o);
			}
			po.add("history", h);
			ps.add(pe.getKey(), po);
		}
		root.add("profiles", ps);
		if (ranking != null) root.add("ranking", ranking);
		return root.toString();
	}

	private static void num(JsonObject o, String k, double v) {
		if (!Double.isNaN(v) && !Double.isInfinite(v)) o.addProperty(k, Math.round(v * 10) / 10.0);
	}

	private static double dbl(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : Double.NaN;
	}

	private static long lng(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsLong() : 0;
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
	}

	private static boolean bool(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() && o.get(k).getAsBoolean();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (root.has("ranking") && root.get("ranking").isJsonObject()) ranking = root.getAsJsonObject("ranking");
		if (!root.has("profiles") || !root.get("profiles").isJsonObject()) return;
		for (Map.Entry<String, JsonElement> pe : root.getAsJsonObject("profiles").entrySet()) {
			if (!pe.getValue().isJsonObject()) continue;
			JsonObject po = pe.getValue().getAsJsonObject();
			Profile pr = new Profile();
			pr.readAt = lng(po, "readAt");
			if (po.has("empty") && po.get("empty").isJsonArray()) for (JsonElement e : po.getAsJsonArray("empty")) pr.empty.add(e.getAsInt());
			if (po.has("slots") && po.get("slots").isJsonArray()) {
				for (JsonElement e : po.getAsJsonArray("slots")) {
					JsonObject o = e.getAsJsonObject();
					Live l = new Live();
					l.n = o.get("n").getAsInt();
					l.item = str(o, "item");
					if (l.item == null) continue;
					l.id = str(o, "id");
					l.startedAt = lng(o, "startedAt");
					l.startSeen = bool(o, "startSeen");
					l.endAt = lng(o, "endAt");
					l.readyAt = lng(o, "readyAt");
					l.cost = dbl(o, "cost");
					l.costComplete = bool(o, "costComplete");
					pr.slots.put(l.n, l);
				}
			}
			if (po.has("history") && po.get("history").isJsonArray()) {
				for (JsonElement e : po.getAsJsonArray("history")) {
					JsonObject o = e.getAsJsonObject();
					String item = str(o, "item");
					if (item == null) continue;
					pr.history.add(new Entry(o.has("slot") ? o.get("slot").getAsInt() : 0, item, str(o, "id"), lng(o, "startedAt"), bool(o, "startSeen"),
							lng(o, "readyAt"), lng(o, "collectedAt"), dbl(o, "cost"), bool(o, "costComplete"), dbl(o, "value")));
				}
			}
			for (Map.Entry<String, JsonElement> x : po.entrySet())
				if (!List.of("readAt", "empty", "slots", "history").contains(x.getKey())) pr.extra.add(x.getKey(), x.getValue());
			profiles.put(pe.getKey(), pr);
		}
		version++;
	}
}
