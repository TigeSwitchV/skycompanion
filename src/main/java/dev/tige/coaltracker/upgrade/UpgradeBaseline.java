package dev.tige.coaltracker.upgrade;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.data.MiningMethod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the calculator's starting point from the last sessions of one mining method (same rule as
 * Goal ETA: the last {@link #SESSIONS} sessions of at least a minute). Stats come from the session's
 * own "gear" record (2.19.0+: averages of the tab list while mining without an ability running),
 * then from the Fiesta analyzer's fortune readings, then from the tab list right now.
 * No game classes, so it is unit tested; the website has the same rules.
 */
public final class UpgradeBaseline {
	private UpgradeBaseline() {}

	public static final int SESSIONS = 10;
	public static final long MIN_SESSION_MS = 60_000;

	/** Current tab-list readings, NaN when not seen. */
	public record Live(double fortune, double speed, double pristine) {
		public static final Live NONE = new Live(Double.NaN, Double.NaN, Double.NaN);
	}

	public static UpgradeMath.Baseline build(MiningMethod method, List<SessionSummary> newestFirst, Live live) {
		int n = 0;
		long ms = 0, blocks = 0, blockMs = 0;
		double coins = 0, gemCoins = 0;
		double fSum = 0, fW = 0, sSum = 0, sW = 0, pSum = 0, pW = 0;
		double fiestaSum = 0, fiestaW = 0;
		Map<String, Long> mix = new LinkedHashMap<>();
		Map<String, Long> unitsByMat = new LinkedHashMap<>();
		boolean anyMix = false;
		for (SessionSummary s : newestFirst) {
			if (n >= SESSIONS) break;
			if (s.activeMs() < MIN_SESSION_MS || s.method() != method) continue;
			n++;
			ms += s.activeMs();
			coins += s.coins();
			for (Material m : MaterialRegistry.ALL) {
				if (MiningMethod.ofMaterial(m.key) == MiningMethod.GEMSTONES) gemCoins += s.coinsByMaterial()[m.index];
				if (s.units()[m.index] > 0) unitsByMat.merge(m.key, s.units()[m.index], Long::sum);
			}
			JsonObject raw = s.raw();
			if (raw == null) continue;
			JsonObject gear = obj(raw, "gear");
			if (gear != null) {
				double w = num(gear, "sampledMs");
				if (w > 0) {
					double f = num(gear, "avgMiningFortune"), sp = num(gear, "avgMiningSpeed"), p = num(gear, "avgPristine");
					if (!Double.isNaN(f)) { fSum += f * w; fW += w; }
					if (!Double.isNaN(sp)) { sSum += sp * w; sW += w; }
					if (!Double.isNaN(p)) { pSum += p * w; pW += w; }
				}
				JsonObject types = obj(gear, "blockTypes");
				if (types != null) {
					for (String k : types.keySet()) mix.merge(k, types.get(k).getAsLong(), Long::sum);
					anyMix = true;
				}
			}
			double b = num(raw, "blocksMined");
			if (b > 0) {
				blocks += (long) b;
				blockMs += s.activeMs();
			}
			JsonObject fiesta = obj(raw, "fiesta");
			if (fiesta != null && fiesta.has("intervals")) {
				for (JsonElement e : fiesta.getAsJsonArray("intervals")) {
					JsonObject mats = obj(e.getAsJsonObject(), "materials");
					if (mats == null) continue;
					for (String k : mats.keySet()) {
						JsonObject mo = mats.getAsJsonObject(k);
						double u = num(mo, "unitsWithFortune"), sum = num(mo, "fortuneSum");
						if (u > 0 && !Double.isNaN(sum)) { fiestaSum += sum; fiestaW += u; }
					}
				}
			}
		}

		double fortune;
		String fortuneSource;
		if (fW > 0) { fortune = fSum / fW; fortuneSource = "average while mining"; }
		else if (fiestaW > 0) { fortune = fiestaSum / fiestaW; fortuneSource = "average at each drop"; }
		else { fortune = live.fortune(); fortuneSource = Double.isNaN(fortune) ? "not seen" : "tab list now"; }
		double speed = sW > 0 ? sSum / sW : live.speed();
		String speedSource = sW > 0 ? "average while mining" : Double.isNaN(live.speed()) ? "not seen" : "tab list now";
		double pristine = pW > 0 ? pSum / pW : live.pristine();
		String pristineSource = pW > 0 ? "average while mining" : Double.isNaN(live.pristine()) ? "not seen" : "tab list now";

		boolean guessed = false;
		if (!anyMix && blocks > 0) {
			mix = guessMix(method, unitsByMat);
			guessed = !mix.isEmpty();
		}
		// Block time only from sessions that counted blocks, matched to the mix when it was saved.
		return new UpgradeMath.Baseline(method.label, n, ms / 3_600_000.0, ms > 0 ? coins / (ms / 3_600_000.0) : 0,
				coins > 0 ? gemCoins / coins : 0, fortune, fortuneSource, speed, speedSource, pristine, pristineSource,
				mix, guessed, blocks, blockMs / 1000.0);
	}

	/** For sessions saved before 2.19.0: coal is coal ore, gemstones are the gem that dropped most. */
	static Map<String, Long> guessMix(MiningMethod method, Map<String, Long> unitsByMat) {
		Map<String, Long> mix = new LinkedHashMap<>();
		if (method == MiningMethod.COAL) {
			mix.put("coal_ore", 1L);
		} else if (method == MiningMethod.GEMSTONES) {
			String best = null;
			long most = 0;
			for (Map.Entry<String, Long> e : unitsByMat.entrySet()) {
				if (BlockStrength.blockOfGem(e.getKey()) != null && e.getValue() > most) {
					most = e.getValue();
					best = e.getKey();
				}
			}
			if (best != null) mix.put(BlockStrength.blockOfGem(best), 1L);
		}
		return mix;
	}

	private static JsonObject obj(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	private static double num(JsonObject o, String k) {
		JsonElement e = o.get(k);
		if (e == null || e.isJsonNull() || !e.isJsonPrimitive()) return Double.NaN;
		try {
			return e.getAsDouble();
		} catch (Exception ex) {
			return Double.NaN;
		}
	}
}
