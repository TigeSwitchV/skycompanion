package dev.tige.coaltracker.efficiency;

import java.util.EnumMap;
import java.util.Map;

/**
 * Efficiency numbers for one session, made by {@link EfficiencyCalculator}. A rate is null when
 * there is no time to divide by. "Total" means tracked time (time mining in the area, pauses
 * excluded), "active" means time in ACTIVE_MINING intervals.
 */
public record EfficiencyStats(
		long totalMs,
		long awayMs,
		Map<ActivityType, Long> msByType,
		Map<ActivityType, Integer> intervalsByType,
		Map<Confidence, Long> msByConfidence,
		Map<ActivityType, Double> percentByType,
		Double downtimePercent,
		Double coveragePercent,
		long blocks,
		long items,
		double coins,
		Double blocksPerTotalMinute,
		Double blocksPerActiveMinute,
		Double itemsPerTotalHour,
		Double itemsPerActiveHour,
		Double profitPerTotalHour,
		Double profitPerActiveHour,
		Double avgBreakIntervalMs,
		int burstCount,
		long longestBurstMs,
		Double avgBurstMs,
		Double avgBurstBlocksPerMinute,
		Double avgGapBetweenBurstsMs,
		double travelDistance,
		Double travelSpeed,
		long inventoryOpens) {

	public long ms(ActivityType t) {
		return msByType.getOrDefault(t, 0L);
	}

	public Double percent(ActivityType t) {
		return percentByType.get(t);
	}

	static Map<ActivityType, Long> zeros() {
		Map<ActivityType, Long> m = new EnumMap<>(ActivityType.class);
		for (ActivityType t : ActivityType.values()) m.put(t, 0L);
		return m;
	}
}
