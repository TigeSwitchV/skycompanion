package dev.tige.coaltracker.hud;

import java.util.Arrays;

/**
 * V28 (3.105.0): a running count (sea creatures, logs, bosses, burrows) against active time, kept in memory
 * for one HUD card's sparkline. A point is added only after {@link #SPACING_MS} more active time, so feeding it
 * on every HUD model rebuild costs almost nothing; the per-hour line is rebuilt only when a point is added.
 * A count or active time that goes backwards means a new session, so the series starts over. No game classes.
 */
public final class CountSeries {
	/** Same spacing as the session samples the Tracker card's line uses. */
	public static final long SPACING_MS = 15_000;
	/** Points kept before every second one is dropped (and the spacing doubles), like the session samples. */
	static final int MAX_POINTS = 480;
	/** Points drawn, like the Tracker card. */
	static final int DRAWN = 40;

	private long[] t = new long[64];
	private double[] v = new double[64];
	private int n;
	private long spacing = SPACING_MS;
	private double[] line = new double[0];
	private boolean dirty;

	/** Feeds the current active time and count. Cheap when nothing changed. */
	public void observe(long activeMs, double count) {
		if (n > 0 && (activeMs < t[n - 1] || count < v[n - 1])) reset();
		if (n > 0 && activeMs - t[n - 1] < spacing) return;
		if (n == t.length) {
			t = Arrays.copyOf(t, n * 2);
			v = Arrays.copyOf(v, n * 2);
		}
		t[n] = activeMs;
		v[n] = count;
		n++;
		dirty = true;
		if (n > MAX_POINTS) {
			int k = 0;
			for (int i = 1; i < n; i += 2) {
				t[k] = t[i];
				v[k] = v[i];
				k++;
			}
			n = k;
			spacing *= 2;
		}
	}

	public void reset() {
		n = 0;
		spacing = SPACING_MS;
		line = new double[0];
		dirty = false;
	}

	public int size() {
		return n;
	}

	/** Count per hour through the session, at most {@link #DRAWN} points; empty before two points. */
	public double[] perHour() {
		if (dirty) {
			line = dev.tige.coaltracker.analytics.Analytics.downsample(
					dev.tige.coaltracker.analytics.Analytics.rateSeries(Arrays.copyOf(t, n), Arrays.copyOf(v, n)), DRAWN);
			dirty = false;
		}
		return line;
	}
}
