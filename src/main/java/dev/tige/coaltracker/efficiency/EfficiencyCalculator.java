package dev.tige.coaltracker.efficiency;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Every efficiency formula, in one place. Pure maths, no game classes. The website backend uses
 * the same definitions, checked against shared example sessions.
 *
 * <ul>
 * <li>total = sum of all interval durations (tracked time); each category's share = its time / total</li>
 * <li>downtime = everything that is not ACTIVE_MINING, as a share of total</li>
 * <li>coverage = time with a confirmed or estimated classification, as a share of total</li>
 * <li>per active minute/hour = divided by ACTIVE_MINING time; per total = divided by tracked time</li>
 * <li>a rate with nothing to divide by is null, never infinity or zero</li>
 * </ul>
 */
public final class EfficiencyCalculator {
	private EfficiencyCalculator() {}

	private static final double MINUTE = 60_000.0, HOUR = 3_600_000.0;

	public static EfficiencyStats compute(List<ActivityInterval> intervals, List<Burst> bursts, long blocks, long items, double coins,
			long awayMs, long inventoryOpens) {
		Map<ActivityType, Long> ms = EfficiencyStats.zeros();
		Map<ActivityType, Integer> count = new EnumMap<>(ActivityType.class);
		Map<Confidence, Long> byConf = new EnumMap<>(Confidence.class);
		for (Confidence c : Confidence.values()) byConf.put(c, 0L);
		long total = 0;
		double travel = 0;
		for (ActivityInterval i : intervals) {
			long d = i.duration();
			if (d <= 0) continue;
			total += d;
			ms.merge(i.type, d, Long::sum);
			count.merge(i.type, 1, Integer::sum);
			byConf.merge(i.confidence, d, Long::sum);
			if (i.type == ActivityType.TRAVELING) travel += i.distance;
		}
		Map<ActivityType, Double> pct = new EnumMap<>(ActivityType.class);
		for (ActivityType t : ActivityType.values()) pct.put(t, share(ms.get(t), total));
		long active = ms.get(ActivityType.ACTIVE_MINING);
		Double downtime = share(total - active, total);
		Double coverage = share(total - byConf.get(Confidence.UNKNOWN), total);

		int n = bursts.size();
		long longest = 0, burstMs = 0, gaps = 0, gapSum = 0, breakSpan = 0, breakGaps = 0, burstBlocks = 0;
		for (int k = 0; k < n; k++) {
			Burst b = bursts.get(k);
			longest = Math.max(longest, b.duration());
			burstMs += b.duration();
			burstBlocks += b.blocks;
			breakSpan += Math.max(0, b.end - b.firstBreak);
			breakGaps += b.blocks - 1;
			if (k > 0) {
				gapSum += Math.max(0, b.start - bursts.get(k - 1).end);
				gaps++;
			}
		}
		long travelMs = ms.get(ActivityType.TRAVELING);
		return new EfficiencyStats(total, awayMs, ms, count, byConf, pct, downtime, coverage, blocks, items, coins,
				rate(blocks, total, MINUTE), rate(blocks, active, MINUTE),
				rate(items, total, HOUR), rate(items, active, HOUR),
				rate(coins, total, HOUR), rate(coins, active, HOUR),
				breakGaps > 0 ? (double) breakSpan / breakGaps : null,
				n, longest, n > 0 ? (double) burstMs / n : null,
				rate(burstBlocks, burstMs, MINUTE),
				gaps > 0 ? (double) gapSum / gaps : null,
				travel, travelMs > 0 ? travel / (travelMs / 1000.0) : null,
				inventoryOpens);
	}

	/** Part as a percentage of whole, or null when whole is 0. */
	/** Coal ore block ids (registry path), for the coal share. */
	public static boolean isCoalOre(String id) {
		return "coal_ore".equals(id) || "deepslate_coal_ore".equals(id);
	}

	/** Share of counted blocks that were coal ore, 0-100; null when no blocks were counted. */
	public static Double coalSharePercent(long blocks, long coalBlocks) {
		return share(coalBlocks, blocks);
	}

	/**
	 * Efficiency % (Tige, 2026-11-17): uptime (active mining share of tracked time) times the share
	 * of counted blocks that were coal ore. 100% = all tracked time spent breaking only coal.
	 * Null when there is no tracked time or no counted blocks.
	 */
	public static Double efficiencyPercent(long activeMs, long totalMs, long blocks, long coalBlocks) {
		Double up = share(activeMs, totalMs);
		if (up == null || blocks <= 0) return null;
		return up * coalBlocks / blocks;
	}

	/**
	 * Efficiency % (Tige, 2026-11-20): the share of tracked time spent breaking the session's mining
	 * method's blocks (coal ore for Coal, gemstone blocks for Gemstones...). Breaking those blocks
	 * all the time is 100%. Null when there is no tracked time or the session has no method yet.
	 */
	public static Double methodEfficiencyPercent(long methodMs, long totalMs, dev.tige.coaltracker.data.MiningMethod method) {
		if (method == null || method == dev.tige.coaltracker.data.MiningMethod.UNLABELED || totalMs <= 0) return null;
		return Math.min(100.0, methodMs * 100.0 / totalMs);
	}

	public static Double share(long part, long whole) {
		return whole > 0 ? part * 100.0 / whole : null;
	}

	/** Amount per unit of time (MINUTE or HOUR in ms), or null when there is no time. */
	public static Double rate(double amount, long ms, double unitMs) {
		return ms > 0 ? amount * unitMs / ms : null;
	}

	/** Convenience: stats straight from a tracker. */
	public static EfficiencyStats of(ActivityTracker t, long now, long items, double coins) {
		return compute(t.intervals(now), t.bursts(), t.blocks(), items, coins, t.awayMs(now), t.inventoryOpens());
	}
}
