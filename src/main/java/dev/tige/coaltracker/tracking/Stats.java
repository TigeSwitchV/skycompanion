package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.data.MaterialRegistry;

/** Totals for one period: units of each material, coins earned (at the price when earned), active time. */
public class Stats {
	public final long[] units = new long[MaterialRegistry.size()];
	/** The same units split by where they were observed: [material][Events.Source ordinal]. */
	public final long[][] bySource = new long[MaterialRegistry.size()][Events.Source.values().length];
	/** Coins earned per material, at the price when earned. Sums to {@link #coins} for totals recorded since 1.6.0. */
	public final double[] coinsByMaterial = new double[MaterialRegistry.size()];
	public double coins = 0;
	/** Coins the player says they spent (fuel, consumables...). Profit is coins minus this. */
	public double expenses = 0;
	public long activeMs = 0;
	/**
	 * Other drops (3.48.0): items that are not tracked materials, picked up into sacks while mining (Starfall,
	 * Sludge Juice, Treasurite...), by item name, as {count, coins at the price when picked up}. Their coins
	 * are already in {@link #coins}. Kept in the session file; lifetime keeps only the coins.
	 */
	public final java.util.Map<String, double[]> other = new java.util.LinkedHashMap<>();

	/** Total count and coins of {@link #other}. */
	public double[] otherTotals() {
		double n = 0, c = 0;
		for (double[] v : other.values()) { n += v[0]; c += v[1]; }
		return new double[]{n, c};
	}

	public void clear() {
		java.util.Arrays.fill(units, 0);
		for (long[] row : bySource) java.util.Arrays.fill(row, 0);
		java.util.Arrays.fill(coinsByMaterial, 0);
		coins = 0;
		expenses = 0;
		activeMs = 0;
		other.clear();
	}

	public double profit() { return coins - expenses; }

	public double hours() { return activeMs / 3_600_000.0; }

	/** Rate per hour; waits for ~10s of active time before showing one. */
	public double perHour(double amount) {
		double h = hours();
		return h < 1.0 / 360 ? 0 : amount / h;
	}
}
