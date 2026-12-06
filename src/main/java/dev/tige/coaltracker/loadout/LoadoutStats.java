package dev.tige.coaltracker.loadout;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coins per hour per loadout over saved sessions (idea G35, 3.84.0). Reads only the add-only
 * "loadouts" part that {@link LoadoutTally} saves; sessions without it (everything before 3.84.0)
 * and the part of a session before a loadout was known count as "Untagged", shown separately and
 * never spread over the named loadouts. Coins are the values saved with each session, never
 * revalued. Pure logic, unit tested.
 */
public final class LoadoutStats {
	private LoadoutStats() {}

	/** Label for time with no known loadout. */
	public static final String UNTAGGED = "Untagged";

	/** One loadout's totals. {@code sessions} counts sessions in which it was worn at all. */
	public record Row(String name, int sessions, long activeMs, double coins) {
		public double perHour() {
			return activeMs <= 0 ? 0 : coins * 3_600_000d / activeMs;
		}

		public boolean untagged() {
			return UNTAGGED.equals(name);
		}
	}

	/**
	 * Totals per loadout for these session files, best coins/hr first, Untagged last. Loadouts worn
	 * for less than {@code minActiveMs} in total are left out (too short to compare); Untagged is kept.
	 */
	public static List<Row> rank(List<JsonObject> sessions, long minActiveMs) {
		Map<String, long[]> ms = new LinkedHashMap<>();
		Map<String, double[]> coins = new LinkedHashMap<>();
		for (JsonObject s : sessions) {
			if (s == null) continue;
			JsonElement lo = s.get("loadouts");
			if (lo == null || !lo.isJsonObject() || lo.getAsJsonObject().isEmpty()) {
				add(ms, coins, UNTAGGED, num(s, "activeMs"), num(s, "coins"));
				continue;
			}
			for (var e : lo.getAsJsonObject().entrySet()) {
				if (!e.getValue().isJsonObject()) continue;
				JsonObject p = e.getValue().getAsJsonObject();
				String name = e.getKey().isBlank() ? UNTAGGED : e.getKey();
				add(ms, coins, name, num(p, "activeMs"), num(p, "coins"));
			}
		}
		List<Row> out = new ArrayList<>();
		for (var e : ms.entrySet()) {
			Row r = new Row(e.getKey(), (int) e.getValue()[1], e.getValue()[0], coins.get(e.getKey())[0]);
			if (r.untagged() || r.activeMs() >= minActiveMs) out.add(r);
		}
		out.sort(Comparator.comparing(Row::untagged).thenComparing(Comparator.comparingDouble(Row::perHour).reversed()));
		return out;
	}

	private static void add(Map<String, long[]> ms, Map<String, double[]> coins, String name, double activeMs, double c) {
		long[] m = ms.computeIfAbsent(name, k -> new long[2]);
		m[0] += (long) activeMs;
		m[1]++;
		coins.computeIfAbsent(name, k -> new double[1])[0] += c;
	}

	private static double num(JsonObject o, String k) {
		JsonElement e = o.get(k);
		try {
			return e == null || e.isJsonNull() ? 0 : e.getAsDouble();
		} catch (Exception ex) {
			return 0;
		}
	}

	/**
	 * The recap line for a saved session, or null when it has no loadout. One loadout: its name;
	 * several: each with its share of the active time, longest first.
	 */
	public static String recapLine(JsonObject raw) {
		if (raw == null || !raw.has("loadouts") || !raw.get("loadouts").isJsonObject()) return null;
		List<Map.Entry<String, Double>> parts = new ArrayList<>();
		double total = 0;
		for (var e : raw.getAsJsonObject("loadouts").entrySet()) {
			if (e.getKey().isBlank() || !e.getValue().isJsonObject()) continue;
			double ms = num(e.getValue().getAsJsonObject(), "activeMs");
			if (ms <= 0) continue;
			parts.add(Map.entry(e.getKey(), ms));
			total += ms;
		}
		if (parts.isEmpty()) return null;
		parts.sort(Map.Entry.<String, Double>comparingByValue().reversed());
		if (parts.size() == 1) return "§fLoadout §d" + parts.get(0).getKey();
		StringBuilder sb = new StringBuilder("§fLoadouts ");
		for (int i = 0; i < parts.size(); i++) {
			if (i > 0) sb.append("§7, ");
			sb.append("§d").append(parts.get(i).getKey()).append(" §7").append(Math.round(parts.get(i).getValue() * 100 / total)).append('%');
		}
		return sb.toString();
	}
}
