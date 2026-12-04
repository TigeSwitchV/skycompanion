package dev.tige.coaltracker.efficiency;

/**
 * How sure the classifier is about an interval. CONFIRMED comes from a direct game signal (a block
 * broke, a known menu is open, a loading screen is up, the window is in the background).
 * ESTIMATED comes from thresholds (moving, standing still). UNKNOWN means there was not enough to go on.
 */
public enum Confidence {
	CONFIRMED('c'), ESTIMATED('e'), UNKNOWN('u');

	public final char code;

	Confidence(char code) {
		this.code = code;
	}

	public static Confidence byCode(char c) {
		for (Confidence x : values()) if (x.code == c) return x;
		return UNKNOWN;
	}
}
