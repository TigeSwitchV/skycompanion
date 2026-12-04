package dev.tige.coaltracker.gui;

/** The geometry of a pie chart: how wide each slice is drawn and which slice a pixel belongs to. No game classes. */
public final class PieMath {
	private PieMath() {}

	/** Half the width, in pixels, of the dark line between two slices. */
	public static final double SEPARATOR = 0.8;

	/** Shares of the circle to draw, in true proportion and summing to 1. All zero gives all zero. */
	public static double[] drawnShares(double[] fractions) {
		double[] out = new double[fractions.length];
		double total = 0;
		for (double f : fractions) total += Math.max(0, f);
		if (total <= 0) return out;
		for (int i = 0; i < out.length; i++) out[i] = Math.max(0, fractions[i]) / total;
		return out;
	}

	/**
	 * Which slice the pixel at (dx, dy) from the centre belongs to. Slices start at the top and run
	 * clockwise. Returns -1 on the thin line between two slices.
	 */
	public static int sliceAt(double[] shares, double dx, double dy) {
		double turn = Math.atan2(dx, -dy) / (2 * Math.PI);
		if (turn < 0) turn += 1;
		double radius = Math.sqrt(dx * dx + dy * dy);
		int drawn = 0, last = -1;
		for (int i = 0; i < shares.length; i++) {
			if (shares[i] > 0) {
				drawn++;
				last = i;
			}
		}
		double lo = 0;
		for (int i = 0; i < shares.length; i++) {
			if (shares[i] <= 0) continue;
			double hi = i == last ? 1.0000001 : lo + shares[i];
			if (turn < hi) {
				if (drawn > 1) {
					double edge = Math.min(turn - lo, hi - turn) * 2 * Math.PI * radius;
					if (edge < SEPARATOR) return -1;
				}
				return i;
			}
			lo = hi;
		}
		return last;
	}
}
