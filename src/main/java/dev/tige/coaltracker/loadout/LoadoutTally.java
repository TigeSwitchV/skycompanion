package dev.tige.coaltracker.loadout;

import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Splits one session's active time and coins between the loadouts worn during it (idea G35,
 * 3.84.0). Event-driven: {@link #wear} is called only when the loadout changes, and the share
 * since the last change goes to the loadout that was worn. Nothing is guessed: time and coins
 * before any loadout was known go to {@link #UNKNOWN}. Pure logic, unit tested.
 *
 * <p>Saved in the session file as the add-only part
 * {@code "loadouts":{"<name>":{"activeMs":..,"coins":..}}}; older versions ignore it.
 */
public final class LoadoutTally {
	/** Name used for the part of a session before any loadout was known. */
	public static final String UNKNOWN = "";

	private final Map<String, double[]> parts = new LinkedHashMap<>();
	private String current = UNKNOWN;
	private long fromMs;
	private double fromCoins;

	/** The loadout worn now ({@link #UNKNOWN} if none known yet). */
	public String current() {
		return current;
	}

	/**
	 * The player now wears {@code name}. {@code activeMs} and {@code coins} are the session's
	 * running totals at this moment. Wearing the same loadout again changes nothing.
	 */
	public void wear(String name, long activeMs, double coins) {
		String n = name == null ? UNKNOWN : name.strip();
		if (n.equals(current)) return;
		close(activeMs, coins);
		current = n;
	}

	private void close(long activeMs, double coins) {
		long dMs = Math.max(0, activeMs - fromMs);
		double dCoins = coins - fromCoins;
		if (dMs > 0 || dCoins != 0) {
			double[] p = parts.computeIfAbsent(current, k -> new double[2]);
			p[0] += dMs;
			p[1] += dCoins;
		}
		fromMs = activeMs;
		fromCoins = coins;
	}

	/** The split so far, including the open part up to these running totals. Does not change the tally. */
	public Map<String, double[]> split(long activeMs, double coins) {
		Map<String, double[]> out = new LinkedHashMap<>();
		for (var e : parts.entrySet()) out.put(e.getKey(), e.getValue().clone());
		long dMs = Math.max(0, activeMs - fromMs);
		double dCoins = coins - fromCoins;
		if (dMs > 0 || dCoins != 0) {
			double[] p = out.computeIfAbsent(current, k -> new double[2]);
			p[0] += dMs;
			p[1] += dCoins;
		}
		return out;
	}

	/** The session file's "loadouts" part, or null when no loadout was ever known (nothing to save). */
	public JsonObject toJson(long activeMs, double coins) {
		Map<String, double[]> s = split(activeMs, coins);
		if (s.keySet().stream().allMatch(String::isEmpty)) return null;
		JsonObject o = new JsonObject();
		for (var e : s.entrySet()) {
			JsonObject p = new JsonObject();
			p.addProperty("activeMs", (long) e.getValue()[0]);
			p.addProperty("coins", e.getValue()[1]);
			o.add(e.getKey(), p);
		}
		return o;
	}
}
