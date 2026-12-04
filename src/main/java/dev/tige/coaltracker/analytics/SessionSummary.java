package dev.tige.coaltracker.analytics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.time.Instant;

/** A saved session, read from its history file into numbers the dashboard can use. */
public record SessionSummary(String id, long startedAt, long endedAt, long activeMs, double coins, double expenses,
		boolean inProgress, String priceMode, long[] units, double[] coinsByMaterial,
		long[] sampleTimes, double[] sampleCoins, JsonObject raw) {

	public static SessionSummary fromJson(JsonObject o) {
		long[] units = new long[MaterialRegistry.size()];
		double[] coinsBy = new double[MaterialRegistry.size()];
		if (o.has("materials")) {
			JsonObject mats = o.getAsJsonObject("materials");
			for (Material m : MaterialRegistry.ALL) {
				if (!mats.has(m.key)) continue;
				JsonObject mo = mats.getAsJsonObject(m.key);
				if (mo.has("units")) units[m.index] = mo.get("units").getAsLong();
				if (mo.has("coins")) coinsBy[m.index] = mo.get("coins").getAsDouble();
			}
		}
		int n = o.has("samples") ? o.getAsJsonArray("samples").size() : 0;
		long[] times = new long[n];
		double[] coins = new double[n];
		for (int i = 0; i < n; i++) {
			JsonObject p = o.getAsJsonArray("samples").get(i).getAsJsonObject();
			times[i] = p.has("t") ? p.get("t").getAsLong() : 0;
			coins[i] = p.has("coins") ? p.get("coins").getAsDouble() : 0;
		}
		return new SessionSummary(str(o, "id", "?"), time(o, "startedAt"), time(o, "endedAt"), lng(o, "activeMs"),
				dbl(o, "coins"), dbl(o, "expenses"), o.has("inProgress") && o.get("inProgress").getAsBoolean(),
				str(o, "priceMode", ""), units, coinsBy, times, coins, o);
	}

	private static String str(JsonObject o, String k, String or) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? or : e.getAsString();
	}

	private static long lng(JsonObject o, String k) {
		return o.has(k) ? o.get(k).getAsLong() : 0;
	}

	private static double dbl(JsonObject o, String k) {
		return o.has(k) ? o.get(k).getAsDouble() : 0;
	}

	private static long time(JsonObject o, String k) {
		try {
			return o.has(k) ? Instant.parse(o.get(k).getAsString()).toEpochMilli() : 0;
		} catch (Exception e) {
			return 0;
		}
	}

	/**
	 * The session's mining method: the label saved with it (2.16.0+; a manual one wins), else worked
	 * out from its drops, so older sessions get one too without their files changing.
	 */
	public dev.tige.coaltracker.data.MiningMethod method() {
		if (raw != null && raw.has("miningMethod") && !raw.get("miningMethod").isJsonNull()) {
			dev.tige.coaltracker.data.MiningMethod m = dev.tige.coaltracker.data.MiningMethod.parse(raw.get("miningMethod").getAsString());
			if (m != null) return m;
		}
		return dev.tige.coaltracker.data.MiningMethod.classify(coinsByMaterial, units);
	}

	/** The session's activity (2.23.0); files without one are mining. */
	public dev.tige.coaltracker.data.Activity activity() {
		return dev.tige.coaltracker.data.Activity.of(raw != null && raw.has("activity") && !raw.get("activity").isJsonNull()
				? raw.get("activity").getAsString() : null);
	}

	/** A number from the session's "fishing" part (3.13.0), 0 when missing. */
	public long fishing(String key) {
		if (raw == null || !raw.has("fishing") || !raw.get("fishing").isJsonObject()) return 0;
		JsonObject f = raw.getAsJsonObject("fishing");
		return f.has(key) && f.get(key).isJsonPrimitive() ? f.get(key).getAsLong() : 0;
	}

	/** A number from the session's "foraging" part (3.14.0), 0 when missing. */
	public long foraging(String key) {
		JsonObject f = foragingPart();
		return f != null && f.has(key) && f.get(key).isJsonPrimitive() ? f.get(key).getAsLong() : 0;
	}

	public double foragingPerHour(String key) {
		return activeMs < 10_000 ? 0 : foraging(key) / hours();
	}

	/** A number from the session's "slayer" part (3.36.0), 0 when missing. */
	public long slayer(String key) {
		JsonObject f = slayerPart();
		return f != null && f.has(key) && f.get(key).isJsonPrimitive() ? f.get(key).getAsLong() : 0;
	}

	public double slayerPerHour(String key) {
		return activeMs < 10_000 ? 0 : slayer(key) / hours();
	}

	/** A number from the session's "diana" part (3.50.0), 0 when missing. */
	public long diana(String key) {
		JsonObject f = dianaPart();
		return f != null && f.has(key) && f.get(key).isJsonPrimitive() ? f.get(key).getAsLong() : 0;
	}

	public double dianaPerHour(String key) {
		return activeMs < 10_000 ? 0 : diana(key) / hours();
	}

	/** The session's "diana" part, or null. */
	public JsonObject dianaPart() {
		return raw != null && raw.has("diana") && raw.get("diana").isJsonObject() ? raw.getAsJsonObject("diana") : null;
	}

	/** A number from the session's "dungeons" part (3.37.0), 0 when missing. */
	public long dungeons(String key) {
		JsonObject f = dungeonsPart();
		return f != null && f.has(key) && f.get(key).isJsonPrimitive() ? f.get(key).getAsLong() : 0;
	}

	public double dungeonsPerHour(String key) {
		return activeMs < 10_000 ? 0 : dungeons(key) / hours();
	}

	/** The session's "dungeons" part, or null. */
	public JsonObject dungeonsPart() {
		return raw != null && raw.has("dungeons") && raw.get("dungeons").isJsonObject() ? raw.getAsJsonObject("dungeons") : null;
	}

	/** The session's "slayer" part, or null. */
	public JsonObject slayerPart() {
		return raw != null && raw.has("slayer") && raw.get("slayer").isJsonObject() ? raw.getAsJsonObject("slayer") : null;
	}

	/** The session's "foraging" part, or null. */
	public JsonObject foragingPart() {
		return raw != null && raw.has("foraging") && raw.get("foraging").isJsonObject() ? raw.getAsJsonObject("foraging") : null;
	}

	public double fishingPerHour(String key) {
		return activeMs < 10_000 ? 0 : fishing(key) / hours();
	}

	public double profit() {
		return coins - expenses;
	}

	public double hours() {
		return activeMs / 3_600_000.0;
	}

	public double coinsPerHour() {
		return activeMs < 10_000 ? 0 : coins / hours();
	}

	public long items() {
		long t = 0;
		for (long u : units) t += u;
		return t;
	}

	public double itemsPerHour() {
		return activeMs < 10_000 ? 0 : items() / hours();
	}

	/** Share of the time between start and end that was spent mining, 0 to 1. */
	public double uptime() {
		return Analytics.uptime(activeMs, endedAt - startedAt);
	}

	/** The material that earned the most, or null. */
	public Material topMaterial() {
		Material top = null;
		for (Material m : MaterialRegistry.ALL) {
			if (units[m.index] <= 0) continue;
			if (top == null || coinsByMaterial[m.index] > coinsByMaterial[top.index]
					|| (coinsByMaterial[m.index] == coinsByMaterial[top.index] && units[m.index] > units[top.index])) top = m;
		}
		return top;
	}

	/** "11/14 12:55" from the session id, which is its local start time. */
	public String when() {
		return id.length() >= 13 ? id.substring(4, 6) + "/" + id.substring(6, 8) + " " + id.substring(9, 11) + ":" + id.substring(11, 13) : id;
	}
}
