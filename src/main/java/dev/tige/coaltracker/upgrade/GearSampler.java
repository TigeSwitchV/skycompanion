package dev.tige.coaltracker.upgrade;

import com.google.gson.JsonObject;

import java.util.Map;

/**
 * Averages the tab-list Mining Fortune, Mining Speed and Pristine over the session's mining time,
 * skipping time while a pickaxe ability runs (Mining Speed Boost and others raise the numbers for a
 * few seconds), and keeps the block types mined. Saved as the session's "gear" record so the
 * upgrade calculator (and a later gear change log) know what the player mined with.
 * Only reads what the game already shows. No game classes, so it is unit tested.
 */
public final class GearSampler {
	public static final int VERSION = 1;
	/** Gaps longer than this between samples are not counted (paused, menus, loading). */
	static final long MAX_STEP_MS = 5_000;

	private double fSum, sSum, pSum;
	private long fMs, sMs, pMs, sampledMs;
	private long lastActiveMs = -1;
	private String heldTool = "";

	public void reset() {
		fSum = sSum = pSum = 0;
		fMs = sMs = pMs = sampledMs = 0;
		lastActiveMs = -1;
		heldTool = "";
	}

	/**
	 * Called about once a second with the session's mining clock. Only the mining time that passed
	 * since the last call counts, so time with the clock stopped is ignored.
	 */
	public void sample(long sessionActiveMs, Map<String, String> tabStats, boolean abilityRunning, String tool) {
		long step = lastActiveMs < 0 ? 0 : sessionActiveMs - lastActiveMs;
		lastActiveMs = sessionActiveMs;
		if (step <= 0 || step > MAX_STEP_MS || abilityRunning) return;
		double f = read(tabStats, "Mining Fortune"), s = read(tabStats, "Mining Speed"), p = read(tabStats, "Pristine");
		if (Double.isNaN(f) && Double.isNaN(s) && Double.isNaN(p)) return;
		sampledMs += step;
		if (!Double.isNaN(f)) { fSum += f * step; fMs += step; }
		if (!Double.isNaN(s)) { sSum += s * step; sMs += step; }
		if (!Double.isNaN(p)) { pSum += p * step; pMs += step; }
		if (tool != null && !tool.isBlank()) heldTool = tool;
	}

	public static double read(Map<String, String> tab, String key) {
		String v = tab == null ? null : tab.get(key);
		if (v == null) return Double.NaN;
		try {
			return Double.parseDouble(v.replace(",", ""));
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}

	public double avgFortune() { return fMs > 0 ? fSum / fMs : Double.NaN; }
	public double avgSpeed() { return sMs > 0 ? sSum / sMs : Double.NaN; }
	public double avgPristine() { return pMs > 0 ? pSum / pMs : Double.NaN; }
	public long sampledMs() { return sampledMs; }

	/** The session's "gear" record, or null when nothing was seen. Fields are only ever added. */
	public JsonObject toJson(Map<String, Long> blockTypes) {
		if (sampledMs <= 0 && (blockTypes == null || blockTypes.isEmpty())) return null;
		JsonObject o = new JsonObject();
		o.addProperty("gearVersion", VERSION);
		o.addProperty("source", "tab list Stats widget while mining, pickaxe ability time left out");
		o.addProperty("sampledMs", sampledMs);
		if (fMs > 0) o.addProperty("avgMiningFortune", Math.round(avgFortune() * 10) / 10.0);
		if (sMs > 0) o.addProperty("avgMiningSpeed", Math.round(avgSpeed() * 10) / 10.0);
		if (pMs > 0) o.addProperty("avgPristine", Math.round(avgPristine() * 100) / 100.0);
		if (!heldTool.isEmpty()) o.addProperty("heldTool", heldTool);
		if (blockTypes != null && !blockTypes.isEmpty()) {
			JsonObject t = new JsonObject();
			for (Map.Entry<String, Long> e : blockTypes.entrySet()) t.addProperty(e.getKey(), e.getValue());
			o.add("blockTypes", t);
		}
		return o;
	}
}
