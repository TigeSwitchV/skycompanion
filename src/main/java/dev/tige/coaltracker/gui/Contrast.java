package dev.tige.coaltracker.gui;

/**
 * How well one colour reads on another (V33, contrast test for every theme): the WCAG 2 contrast ratio,
 * from 1:1 (the same colour) to 21:1 (white on black). Text the player reads needs {@link #TEXT} on what it
 * sits on; hints, disabled text and small symbols need {@link #HINT}. Pure maths with no game classes, so
 * {@code ThemeContrastTest}, the typed accent check and the readable skill colours share it.
 */
public final class Contrast {
	private Contrast() {}

	/** Reading text: 4.5:1 (WCAG AA for normal text). */
	public static final double TEXT = 4.5;
	/** Hints, disabled text and symbols: 3:1 (WCAG AA for large text and UI parts). */
	public static final double HINT = 3.0;

	/** Contrast ratio of two colours, 1..21. Alpha is ignored: blend see-through colours with {@link #over} first. */
	public static double ratio(int a, int b) {
		double la = luminance(a), lb = luminance(b);
		return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
	}

	/** Relative luminance 0..1 of an RGB colour (alpha ignored). */
	public static double luminance(int rgb) {
		return 0.2126 * channel((rgb >> 16) & 0xFF) + 0.7152 * channel((rgb >> 8) & 0xFF) + 0.0722 * channel(rgb & 0xFF);
	}

	private static double channel(int c) {
		double s = c / 255.0;
		return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
	}

	/** {@code fg}, with its alpha, drawn over {@code bg} (whose alpha is ignored): the opaque RGB the eye sees. */
	public static int over(int fg, int bg) {
		double a = ((fg >>> 24) & 0xFF) / 255.0;
		int out = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int f = (fg >> shift) & 0xFF, b = (bg >> shift) & 0xFF;
			out |= (int) Math.round(f * a + b * (1 - a)) << shift;
		}
		return out;
	}

	/**
	 * {@code rgb} moved toward white just far enough to reach {@code min} on {@code bg}, in 1 % steps, so
	 * its hue stays recognisable. Unchanged when it already reads. Returns opaque ARGB.
	 */
	public static int lift(int rgb, int bg, double min) {
		for (int step = 0; step <= 100; step++) {
			int c = toWhite(rgb, step / 100.0);
			if (ratio(c, bg) >= min) return 0xFF000000 | c;
		}
		return 0xFFFFFFFF;
	}

	private static int toWhite(int rgb, double w) {
		int out = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int v = (rgb >> shift) & 0xFF;
			out |= (int) Math.round(v + (255 - v) * w) << shift;
		}
		return out;
	}
}
