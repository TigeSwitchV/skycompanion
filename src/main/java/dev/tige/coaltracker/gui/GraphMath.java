package dev.tige.coaltracker.gui;

/**
 * The geometry behind hovering a line graph (3.45.0, idea V3): which point the mouse is over and
 * where that point sits, using the same scale {@link Paint#sparkline} draws with. No game classes.
 */
public final class GraphMath {
	private GraphMath() {}

	/** The value range a graph is drawn over: {@code lo} at the bottom, {@code hi} at the top. */
	public record Range(double lo, double hi) {}

	/** The drawn range of {@code values}, exactly as {@link Paint#sparkline} works it out. */
	public static Range range(double[] values, boolean fromZero) {
		double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
		for (double v : values) {
			lo = Math.min(lo, v);
			hi = Math.max(hi, v);
		}
		if (values.length == 0) {
			lo = 0;
			hi = 1;
		}
		if (fromZero) lo = Math.min(0, lo);
		if (hi - lo < 1e-9) {
			hi = lo + 1;
			if (!fromZero) lo -= 1;
		} else if (!fromZero) {
			double pad = (hi - lo) * 0.12;
			lo -= pad;
			hi += pad;
		}
		return new Range(lo, hi);
	}

	/** The point nearest to {@code mx} on a graph of {@code n} points spread from x0 to x1, or -1 outside it. */
	public static int indexAt(double mx, double x0, double x1, int n) {
		if (n < 2 || x1 <= x0 || mx < x0 - 0.5 || mx > x1 + 0.5) return -1;
		double f = (mx - x0) / (x1 - x0);
		return (int) Math.max(0, Math.min(n - 1, Math.round(f * (n - 1))));
	}

	/** The x of point {@code i} of {@code n}. */
	public static double xOf(int i, double x0, double x1, int n) {
		return n < 2 ? x0 : x0 + (x1 - x0) * i / (n - 1);
	}

	/** The y of value {@code v}, with the top of the box at y0 and the bottom at y1. */
	public static double yOf(double v, Range r, double y0, double y1) {
		double f = (v - r.lo()) / (r.hi() - r.lo());
		return y1 - (y1 - y0) * Math.max(0, Math.min(1, f));
	}

	/**
	 * When point {@code i} happened, for the hover box: the clock time when known, then how far
	 * into the session's mining it was. {@code wall} and {@code mined} may be null or hold 0 for
	 * unknown; {@code clock} turns a wall time into text. Empty when nothing is known.
	 */
	public static String when(int i, long[] wall, long[] mined, java.util.function.LongFunction<String> clock) {
		long w = wall != null && i >= 0 && i < wall.length ? wall[i] : 0;
		long m = mined != null && i >= 0 && i < mined.length ? mined[i] : -1;
		String into = m >= 0 && mined != null ? "after " + duration(m) : "";
		if (w > 0) return into.isEmpty() ? clock.apply(w) : clock.apply(w) + ", " + into;
		return into.isEmpty() ? "" : into + " of activity";
	}

	/** A short duration: "45s", "12m", "1h 05m". */
	public static String duration(long ms) {
		long s = Math.max(0, ms) / 1000;
		if (s < 60) return s + "s";
		long m = s / 60;
		if (m < 60) return m + "m";
		return String.format("%dh %02dm", m / 60, m % 60);
	}

	/**
	 * Which slice a point at angle (dx, dy) from the centre falls in, ignoring the thin lines
	 * between slices so the hover never flickers on an edge. Slices start at the top, clockwise.
	 */
	public static int sliceAtAngle(double[] shares, double dx, double dy) {
		double turn = Math.atan2(dx, -dy) / (2 * Math.PI);
		if (turn < 0) turn += 1;
		double lo = 0;
		int last = -1;
		for (int i = 0; i < shares.length; i++) {
			if (shares[i] <= 0) continue;
			last = i;
			lo += shares[i];
			if (turn < lo) return i;
		}
		return last;
	}

	/** The middle of slice {@code i} as a fraction of a turn from the top, clockwise. */
	public static double midTurn(double[] shares, int i) {
		double lo = 0;
		for (int k = 0; k < i; k++) lo += Math.max(0, shares[k]);
		return lo + Math.max(0, shares[i]) / 2;
	}
}
