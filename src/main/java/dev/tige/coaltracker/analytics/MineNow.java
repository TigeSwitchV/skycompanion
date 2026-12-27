package dev.tige.coaltracker.analytics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.data.MiningMethod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * "What should I mine now?" (idea M19, 3.57.0): ranks what the player has actually mined by what it
 * would pay per hour today. For each group (the session's main material, or its mining method) the
 * newest saved sessions give the player's own amounts per hour; those amounts are priced with today's
 * prices. Saved sessions are never changed or revalued on disk: this is a projection only.
 * No game classes, so it is unit tested.
 */
public final class MineNow {
	private MineNow() {}

	public enum GroupBy { MATERIAL, METHOD }

	/** How many of each group's newest sessions count, and the shortest session that counts. */
	public record Settings(int lastSessions, long minActiveMs, GroupBy by) {}

	/** One material's share of a row: today's coins per hour and the coins per hour when it was mined. */
	public record Part(Material material, double unitsPerHour, double todayPerHour, double thenPerHour) {}

	/**
	 * A ranked row. {@code todayPerHour} is the materials at today's prices plus other drops at their
	 * old value, less expenses; {@code thenPerHour} is the same with the prices of the day it was mined.
	 * {@code fiesta} counts the sessions with the Mining Fiesta on (A19), which raised their amounts.
	 */
	public record Entry(String key, String label, int sessions, long activeMs, double todayPerHour, double thenPerHour,
			double otherPerHour, double expensesPerHour, String island, long lastStartedAt, List<Part> parts, boolean unpriced, int fiesta) {
		/** Change from then to today, as a fraction (0.12 = 12% more today); NaN when nothing earned then. */
		public double change() {
			return thenPerHour > 0 ? todayPerHour / thenPerHour - 1 : Double.NaN;
		}
	}

	/**
	 * The ranking, best first. {@code sessions} is newest first (as {@link History} holds them);
	 * {@code priceToday} gives today's coins per base unit, 0 or NaN when there is no price (then the
	 * old value of that material is used and the row is marked).
	 */
	public static List<Entry> rank(List<SessionSummary> sessions, ToDoubleFunction<Material> priceToday, Settings st) {
		return rank(sessions, priceToday, st, s -> false);
	}

	/** The same ranking, counting in each row the sessions {@code fiesta} says had the Mining Fiesta on. The numbers don't change. */
	public static List<Entry> rank(List<SessionSummary> sessions, ToDoubleFunction<Material> priceToday, Settings st, java.util.function.Predicate<SessionSummary> fiesta) {
		Map<String, List<SessionSummary>> groups = new LinkedHashMap<>();
		for (SessionSummary s : sessions) {
			if (s.activity() != Activity.MINING || s.activeMs() < Math.max(1, st.minActiveMs())) continue;
			String key = groupKey(s, st.by());
			if (key == null) continue;
			List<SessionSummary> g = groups.computeIfAbsent(key, k -> new ArrayList<>());
			if (g.size() < Math.max(1, st.lastSessions())) g.add(s);
		}
		Map<Material, Double> priceCache = new HashMap<>();
		List<Entry> out = new ArrayList<>();
		for (Map.Entry<String, List<SessionSummary>> e : groups.entrySet()) {
			out.add(entry(e.getKey(), e.getValue(), m -> priceCache.computeIfAbsent(m, priceToday::applyAsDouble), fiesta));
		}
		out.sort(Comparator.comparingDouble(Entry::todayPerHour).reversed());
		return out;
	}

	/** The group a session belongs to: its main material's key, or its mining method's name; null for none. */
	public static String groupKey(SessionSummary s, GroupBy by) {
		if (by == GroupBy.METHOD) {
			MiningMethod m = s.method();
			return m.isGroup() ? m.name() : null;
		}
		Material m = mainMaterial(s.coinsByMaterial(), s.units());
		return m == null ? null : m.key;
	}

	/**
	 * The material that earned the most coins (most units when nothing had a price). Hard Stone drops
	 * beside gems and mithril, so it is the main material only when nothing else dropped.
	 */
	public static Material mainMaterial(double[] coins, long[] units) {
		Material best = null, hard = null;
		double bestCoins = -1;
		long bestUnits = -1;
		for (Material m : MaterialRegistry.ALL) {
			long u = units == null ? 0 : units[m.index];
			if (u <= 0 || m.activity != Activity.MINING) continue;
			if ("HARD_STONE".equals(m.key)) {
				hard = m;
				continue;
			}
			double c = coins == null ? 0 : coins[m.index];
			if (c > bestCoins || (c == bestCoins && u > bestUnits)) {
				best = m;
				bestCoins = c;
				bestUnits = u;
			}
		}
		return best != null ? best : hard;
	}

	/** A group's name for people: "Ruby", "Coal", "Gemstones". */
	public static String label(String key) {
		MiningMethod mm = null;
		try { mm = MiningMethod.valueOf(key); } catch (IllegalArgumentException ignored) {}
		if (mm != null) return mm.label;
		Material m = MaterialRegistry.byKey(key);
		return m == null ? key : m.label;
	}

	static Entry entry(String key, List<SessionSummary> list, ToDoubleFunction<Material> price, java.util.function.Predicate<SessionSummary> fiesta) {
		long ms = 0, last = 0;
		int fiestas = 0;
		double other = 0, expenses = 0;
		long[] units = new long[MaterialRegistry.size()];
		double[] then = new double[MaterialRegistry.size()];
		Map<String, Long> islandMs = new HashMap<>();
		for (SessionSummary s : list) {
			ms += s.activeMs();
			if (fiesta.test(s)) fiestas++;
			last = Math.max(last, s.startedAt());
			expenses += Math.max(0, s.expenses());
			other += otherCoins(s.raw());
			for (Material m : MaterialRegistry.ALL) {
				units[m.index] += Math.max(0, s.units()[m.index]);
				then[m.index] += Math.max(0, s.coinsByMaterial()[m.index]);
			}
			String isl = island(s.raw());
			if (isl != null) islandMs.merge(isl, s.activeMs(), Long::sum);
		}
		double hours = ms / 3_600_000.0;
		double todaySum = 0, thenSum = 0;
		boolean unpriced = false;
		List<Part> parts = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) {
			if (units[m.index] <= 0) continue;
			double p = price.applyAsDouble(m);
			double today;
			if (Double.isNaN(p) || p <= 0) {
				today = then[m.index];
				if (today <= 0 && m.npcPerUnit() <= 0) continue; // a worthless block: nothing to show
				unpriced = true;
			} else {
				today = units[m.index] * p;
			}
			todaySum += today;
			thenSum += then[m.index];
			parts.add(new Part(m, units[m.index] / hours, today / hours, then[m.index] / hours));
		}
		parts.sort(Comparator.comparingDouble(Part::todayPerHour).reversed());
		String island = null;
		long bestIsland = -1;
		for (Map.Entry<String, Long> e : islandMs.entrySet()) if (e.getValue() > bestIsland) { bestIsland = e.getValue(); island = e.getKey(); }
		double otherH = other / hours, expH = expenses / hours;
		return new Entry(key, label(key), list.size(), ms, todaySum / hours + otherH - expH, thenSum / hours + otherH - expH,
				otherH, expH, island, last, List.copyOf(parts), unpriced, fiestas);
	}

	/** Coins of the session's other drops (3.48.0), at the value they had when picked up. */
	static double otherCoins(JsonObject raw) {
		if (raw == null || !raw.has("otherDrops") || !raw.get("otherDrops").isJsonObject()) return 0;
		double t = 0;
		for (Map.Entry<String, JsonElement> e : raw.getAsJsonObject("otherDrops").entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			JsonObject d = e.getValue().getAsJsonObject();
			if (d.has("coins") && d.get("coins").isJsonPrimitive()) t += Math.max(0, d.get("coins").getAsDouble());
		}
		return t;
	}

	/** The island the session spent most time on ("Crystal Hollows"), or null. */
	static String island(JsonObject raw) {
		if (raw == null || !raw.has("primaryArea") || raw.get("primaryArea").isJsonNull()) return null;
		String a = raw.get("primaryArea").getAsString();
		return a.isBlank() ? null : a;
	}
}
