package dev.tige.coaltracker.routes;

/** The colours the waypoint settings cycle through (3.4.0). */
public final class WaypointColors {
	private WaypointColors() {}

	public static final String[] NAMES = {"Green", "Yellow", "Red", "Aqua", "Blue", "Purple", "Pink", "Orange", "White"};
	public static final int[] VALUES = {0xFF55FF55, 0xFFFFFF55, 0xFFFF5555, 0xFF55FFFF, 0xFF5577FF, 0xFFAA55FF, 0xFFFF77DD, 0xFFFFAA00, 0xFFFFFFFF};

	public static String name(int argb) {
		if (argb == 0) return "Same as current";
		for (int i = 0; i < VALUES.length; i++) if (VALUES[i] == argb) return NAMES[i];
		return String.format("#%06X", argb & 0xFFFFFF);
	}

	/** The next colour in the list; with allowMatch, "same as current" (0) is one of the choices. */
	public static int next(int argb, boolean allowMatch) {
		int at = -1;
		for (int i = 0; i < VALUES.length; i++) if (VALUES[i] == argb) at = i;
		if (allowMatch) {
			if (argb == 0) return VALUES[0];
			return at == VALUES.length - 1 ? 0 : VALUES[at + 1];
		}
		return VALUES[(at + 1) % VALUES.length];
	}

	/** Same colour with alpha set from a percentage. */
	public static int withAlpha(int argb, int percent) {
		int a = Math.max(0, Math.min(255, Math.round(percent * 2.55f)));
		return (a << 24) | (argb & 0xFFFFFF);
	}
}
