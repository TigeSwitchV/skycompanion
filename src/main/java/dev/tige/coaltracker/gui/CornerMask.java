package dev.tige.coaltracker.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anti-aliased rounded corners, worked out once per radius in screen pixels. A corner is the
 * top-left quarter of a circle of radius r in an r by r box; each row is a short list of runs of
 * pixels with the same coverage, so a rounded box costs a few dozen flat fills and no textures
 * or shaders. Pure maths, no game classes, so it is unit tested.
 */
public final class CornerMask {
	private CornerMask() {}

	/** Pixels [from, to) of one row, all with this coverage (0 to 255). */
	public record Run(int from, int to, int alpha) {}

	/**
	 * One corner. {@code rows[j]} are the runs of row j (0 = top). {@code solidFrom[j]} is where the
	 * row becomes fully covered up to the right edge of the box (r when it never does).
	 */
	public record Mask(int radius, List<Run>[] rows, int[] solidFrom) {}

	private static final int SUB = 4;
	private static final int LEVELS = 32;
	private static final ConcurrentHashMap<Long, Mask> CACHE = new ConcurrentHashMap<>();

	/** A filled corner of radius r. */
	public static Mask fill(int r) {
		return CACHE.computeIfAbsent(key(r, 0), k -> build(r, 0));
	}

	/** Only the outline of a corner: a band of the given thickness just inside the edge. */
	public static Mask ring(int r, int thickness) {
		return CACHE.computeIfAbsent(key(r, thickness), k -> build(r, thickness));
	}

	private static long key(int r, int t) {
		return ((long) r << 32) | t;
	}

	/** How much of pixel (i, j) of the corner box lies inside a circle of radius rad centred on (r, r). */
	static double coverage(int r, double rad, int i, int j) {
		if (rad <= 0) return 0;
		int in = 0;
		for (int a = 0; a < SUB; a++) {
			double y = j + (a + 0.5) / SUB - r;
			for (int b = 0; b < SUB; b++) {
				double x = i + (b + 0.5) / SUB - r;
				if (x * x + y * y <= rad * rad) in++;
			}
		}
		return in / (double) (SUB * SUB);
	}

	@SuppressWarnings("unchecked")
	private static Mask build(int r, int thickness) {
		r = Math.max(0, r);
		List<Run>[] rows = new List[r];
		int[] solidFrom = new int[r];
		for (int j = 0; j < r; j++) {
			int[] alpha = new int[r];
			for (int i = 0; i < r; i++) {
				double c = coverage(r, r, i, j);
				if (thickness > 0) c -= coverage(r, r - thickness, i, j);
				alpha[i] = quantize(c);
			}
			int solid = r;
			if (thickness == 0) while (solid > 0 && alpha[solid - 1] == 255) solid--;
			solidFrom[j] = solid;
			List<Run> runs = new ArrayList<>();
			int i = 0;
			while (i < solid) {
				int a = alpha[i], s = i;
				while (i < solid && alpha[i] == a) i++;
				if (a > 0) runs.add(new Run(s, i, a));
			}
			rows[j] = runs;
		}
		return new Mask(r, rows, solidFrom);
	}

	/** Coverage as 0..255 in a few steps, so neighbouring pixels share runs. */
	static int quantize(double c) {
		if (c <= 0.5 / LEVELS) return 0;
		if (c >= 1 - 0.5 / LEVELS) return 255;
		return (int) Math.round(Math.round(c * LEVELS) * 255.0 / LEVELS);
	}

	/** A colour with its alpha multiplied by a coverage of 0..255. */
	public static int withCoverage(int argb, int coverage) {
		int a = (argb >>> 24) * coverage / 255;
		return (a << 24) | (argb & 0x00FFFFFF);
	}
}
