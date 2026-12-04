package dev.tige.coaltracker.upgrade;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The upgrade what-if calculator (Tige, 2026-11-21, option A of NEXT_UPGRADE_PLAN.md).
 * It predicts coins per hour after a stat change from the player's own recent coins per hour,
 * scaled by three factors:
 * <ul>
 * <li>Fortune: drops scale with (100 + fortune) / 100.</li>
 * <li>Speed: time per block = break time from the block-strength formula + the player's own
 * overhead per block (measured time per block minus break time). Speed only helps when it lowers
 * the break ticks of blocks they actually mine.</li>
 * <li>Pristine: each point is a 1% chance a gem drop comes as a Flawed gem worth 80 rough, so gem
 * value scales with 1 + 0.79 x Pristine. Only the gemstone share of coins changes.</li>
 * </ul>
 * No game classes, so it is unit tested. The website has the same maths in services/upgrade.ts
 * (both are checked against test fixture upgrade-golden.json; keep them in step).
 */
public final class UpgradeMath {
	private UpgradeMath() {}

	public static final int METHOD_VERSION = 1;
	/** Ticks per second. */
	static final double TPS = 20;

	/** What the calculator starts from. Missing numbers are NaN. */
	public record Baseline(String method, int sessions, double activeHours, double coinsPerHour, double gemCoinShare,
			double fortune, String fortuneSource, double speed, String speedSource, double pristine, String pristineSource,
			Map<String, Long> blockMix, boolean blockMixGuessed, long blocks, double blockSeconds) {}

	/** The stat change being tried and what it costs (0 = not given). */
	public record Candidate(double fortune, double speed, double pristine, double cost) {}

	public record Result(double fortuneFactor, double speedFactor, double pristineFactor, double coinsPerHourNow,
			double coinsPerHourNew, double gainPerHour, double gainPercent, double paybackHours,
			double secondsPerBlockNow, double secondsPerBlockNew, double overheadSeconds, List<String> notes) {}

	/** Ticks to break a block, or 1 when it breaks instantly. -1 when speed is unknown. Same formula as the Break Ticks page (3.2.0). */
	public static int ticks(double strength, boolean ore, double speed) {
		return dev.tige.coaltracker.ticks.BreakTicks.ticks(strength, ore, speed);
	}

	/** The lowest Mining Speed that breaks the block in fewer ticks than now, or -1 when it already breaks instantly. */
	public static double nextBreakpoint(double strength, boolean ore, double speed) {
		return dev.tige.coaltracker.ticks.BreakTicks.nextBreakpoint(strength, ore, speed);
	}

	/** Seconds of breaking per block for a mix of blocks (unknown blocks count as 0 here: their time is in the overhead). */
	static double breakSeconds(Map<String, Long> mix, double speed) {
		long total = 0;
		for (long n : mix.values()) total += n;
		if (total <= 0 || !(speed > 0)) return Double.NaN;
		double sum = 0;
		for (Map.Entry<String, Long> e : mix.entrySet()) {
			BlockStrength.Info info = BlockStrength.of(e.getKey());
			if (info == null) continue;
			sum += e.getValue() * ticks(info.strength(), info.ore(), speed) / TPS;
		}
		return sum / total;
	}

	public static double pristineValue(double pristine) {
		return 1 + 0.79 * Math.max(0, pristine);
	}

	public static Result evaluate(Baseline b, Candidate c) {
		List<String> notes = new ArrayList<>();
		double fortuneFactor = 1, speedFactor = 1, pristineFactor = 1;
		double now = Double.NaN, next = Double.NaN, overhead = Double.NaN;

		if (c.fortune() != 0) {
			if (Double.isNaN(b.fortune())) notes.add("Fortune not estimated: no Mining Fortune reading yet (Stats widget in /tablist).");
			else fortuneFactor = Math.max(0, 100 + b.fortune() + c.fortune()) / (100 + b.fortune());
		}

		if (c.speed() != 0) {
			if (Double.isNaN(b.speed())) {
				notes.add("Speed not estimated: no Mining Speed reading yet (Stats widget in /tablist).");
			} else if (b.blocks() <= 0 || !(b.blockSeconds() > 0) || b.blockMix().isEmpty()) {
				notes.add("Speed not estimated: these sessions have no block counts.");
			} else {
				now = breakSeconds(b.blockMix(), b.speed());
				next = breakSeconds(b.blockMix(), Math.max(1, b.speed() + c.speed()));
				double measured = b.blockSeconds() / b.blocks();
				overhead = Math.max(0, measured - now);
				speedFactor = (now + overhead) / (next + overhead);
				if (Math.abs(now - next) < 1e-9) notes.add("This speed change crosses no breakpoint for the blocks you mine, so it adds nothing.");
				if (b.blockMixGuessed()) notes.add("Block mix guessed from your drops (older sessions did not save block types).");
			}
		}

		if (c.pristine() != 0) {
			if (b.gemCoinShare() <= 0) notes.add("Pristine only changes gemstone drops, and these sessions earned nothing from gems.");
			else if (Double.isNaN(b.pristine())) notes.add("Pristine not estimated: no Pristine reading yet.");
			else pristineFactor = pristineValue(b.pristine() + c.pristine()) / pristineValue(b.pristine());
		}

		double share = Math.max(0, Math.min(1, b.gemCoinShare()));
		double factor = speedFactor * fortuneFactor * (1 - share + share * pristineFactor);
		double cphNow = b.coinsPerHour();
		double cphNew = cphNow * factor;
		double gain = cphNew - cphNow;
		double payback = c.cost() > 0 && gain > 0 ? c.cost() / gain : Double.NaN;
		if (b.sessions() < 3) notes.add("Only " + b.sessions() + " session(s) of this method: treat the result as rough.");
		return new Result(fortuneFactor, speedFactor, pristineFactor, cphNow, cphNew, gain,
				cphNow > 0 ? gain / cphNow * 100 : 0, payback, now, next, overhead, notes);
	}

	/** One line per block type the player mines: ticks now, and the next speed breakpoint. */
	public record BlockLine(String blockId, String name, long count, double share, int ticks, double nextSpeed, boolean confirmed) {}

	public static List<BlockLine> blockLines(Map<String, Long> mix, double speed, int max) {
		long total = 0;
		for (long n : mix.values()) total += n;
		List<Map.Entry<String, Long>> known = new ArrayList<>();
		Map<String, Long> merged = new LinkedHashMap<>();
		for (Map.Entry<String, Long> e : mix.entrySet()) {
			BlockStrength.Info info = BlockStrength.of(e.getKey());
			if (info == null) continue;
			String key = e.getKey().endsWith("_pane") ? e.getKey().substring(0, e.getKey().length() - 5) : e.getKey();
			merged.merge(key, e.getValue(), Long::sum);
		}
		known.addAll(merged.entrySet());
		known.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
		List<BlockLine> out = new ArrayList<>();
		for (Map.Entry<String, Long> e : known) {
			if (out.size() >= max) break;
			BlockStrength.Info info = BlockStrength.of(e.getKey());
			out.add(new BlockLine(e.getKey(), info.name(), e.getValue(), total > 0 ? (double) e.getValue() / total : 0,
					ticks(info.strength(), info.ore(), speed), nextBreakpoint(info.strength(), info.ore(), speed), info.confirmed()));
		}
		return out;
	}
}
