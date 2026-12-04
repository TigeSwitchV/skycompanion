package dev.tige.coaltracker.hud;

/** Placement maths for the HUD editor. No game classes, so it can be tested directly. */
public final class HudLayout {
	private HudLayout() {}

	public static final int MARGIN = 2;
	public static final int SNAP_DISTANCE = 5;
	public static final float MIN_SCALE = 0.5f, MAX_SCALE = 3f;

	/** No guide line (3.51.0, V22). */
	public static final int NO_LINE = Integer.MIN_VALUE;

	/** Where a snapped axis ends up and the screen coordinate of the guide it snapped to ({@link #NO_LINE} if none). */
	public record Snap(int pos, int line) {}

	/**
	 * Snaps one axis of a dragged element. It sticks to the screen edges, the screen centre and
	 * the edges of other elements (the guides) when within reach, and always stays on screen.
	 *
	 * @param pos    where the drag would put the element's near edge
	 * @param size   the element's length on this axis
	 * @param screen the screen's length on this axis
	 * @param guides edges of other elements on this axis
	 * @param reach  how close counts as "near" (0 turns snapping off)
	 */
	public static int snap(int pos, int size, int screen, int[] guides, int reach) {
		return snapGuided(pos, size, screen, guides, new int[0], reach).pos();
	}

	/**
	 * Like {@link #snap} but also lines up centres with other elements' centres and says which
	 * guide won, so the editor can draw its alignment line (3.51.0, V22).
	 *
	 * @param centres centres of other elements on this axis
	 */
	public static Snap snapGuided(int pos, int size, int screen, int[] guides, int[] centres, int reach) {
		int best = pos, line = NO_LINE, bestDistance = reach + 1;
		int[][] own = {{MARGIN, MARGIN}, {screen - size - MARGIN, screen - MARGIN}, {(screen - size) / 2, screen / 2}};
		for (int[] c : own) {
			int d = Math.abs(c[0] - pos);
			if (d < bestDistance) { best = c[0]; line = c[1]; bestDistance = d; }
		}
		for (int g : guides) {
			for (int c : new int[]{g, g - size}) {
				int d = Math.abs(c - pos);
				if (d < bestDistance) { best = c; line = g; bestDistance = d; }
			}
		}
		for (int m : centres) {
			int c = m - size / 2, d = Math.abs(c - pos);
			if (d < bestDistance) { best = c; line = m; bestDistance = d; }
		}
		int kept = clamp(best, size, screen);
		return new Snap(kept, kept == best ? line : NO_LINE);
	}

	/** Moves an element by a nudge, kept on screen (3.51.0, V22: arrow keys, Shift = 10). */
	public static int nudge(int pos, int by, int size, int screen) {
		return clamp(pos + by, size, screen);
	}

	/** Keeps an element fully on screen where it fits. */
	public static int clamp(int pos, int size, int screen) {
		return Math.max(MARGIN, Math.min(Math.max(MARGIN, screen - size - MARGIN), pos));
	}

	/** Limits a scale to the allowed range, in steps of 0.05. */
	public static float clampScale(float scale) {
		if (Float.isNaN(scale)) return 1f;
		float s = Math.round(scale * 20f) / 20f;
		return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
	}
}
