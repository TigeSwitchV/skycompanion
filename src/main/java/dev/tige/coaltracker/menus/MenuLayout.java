package dev.tige.coaltracker.menus;

import java.util.ArrayList;
import java.util.List;

/** Placement maths for the SkyCompanion menus (3.92.0): rows of equal buttons. Pure and tested. */
public final class MenuLayout {
	private MenuLayout() {}

	/** A box in GUI units. */
	public record Box(int x, int y, int w, int h) {
		public int right() { return x + w; }
		public int bottom() { return y + h; }
	}

	/**
	 * Splits a row {@code width} wide into {@code n} equal cells with {@code gap} between them; the
	 * last cell takes any rounding left over so the row ends exactly at x + width.
	 */
	public static List<Box> row(int x, int y, int width, int height, int n, int gap) {
		List<Box> out = new ArrayList<>();
		if (n <= 0) return out;
		int cell = Math.max(1, (width - gap * (n - 1)) / n);
		for (int i = 0; i < n; i++) {
			int cx = x + i * (cell + gap);
			int w = i == n - 1 ? x + width - cx : cell;
			out.add(new Box(cx, y, Math.max(1, w), height));
		}
		return out;
	}

	/** Groups {@code count} items into rows of at most {@code perRow}, as even as possible ("5 in rows of 3" gives 3 + 2). */
	public static int[] split(int count, int perRow) {
		if (count <= 0) return new int[0];
		int rows = (count + perRow - 1) / perRow;
		int[] out = new int[rows];
		for (int i = 0; i < count; i++) out[i % rows]++;
		return out;
	}

	/** x of the first of {@code n} items {@code size} wide with {@code gap} between them, centred on cx. */
	public static int centred(int cx, int n, int size, int gap) {
		return cx - (n * size + Math.max(0, n - 1) * gap) / 2;
	}

	/** True when side cards {@code side} wide fit both sides of a centre column {@code centre} wide with {@code gap} margins. */
	public static boolean sidesFit(int screenWidth, int centre, int side, int gap) {
		return screenWidth >= centre + 2 * (side + 2 * gap);
	}

	/**
	 * The part of a srcW x srcH picture that covers a dstW x dstH screen without stretching: the
	 * largest box of the screen's shape, centred across and kept low (three quarters of the spare
	 * height goes above), so the crystals at the bottom stay in view.
	 */
	public static Box cover(int srcW, int srcH, int dstW, int dstH) {
		if ((long) srcW * dstH > (long) srcH * dstW) {
			int w = Math.max(1, (int) Math.round(srcH * (double) dstW / dstH));
			return new Box((srcW - w) / 2, 0, w, srcH);
		}
		int h = Math.max(1, (int) Math.round(srcW * (double) dstH / dstW));
		return new Box(0, (int) Math.round((srcH - h) * 0.75), srcW, h);
	}
}
