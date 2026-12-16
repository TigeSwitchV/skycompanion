package dev.tige.coaltracker.wisp;

import java.util.Locale;

/**
 * Pure rules for the Will-o'-wisp range sphere (WS1, 4.0.0-beta.21). Game facts from the Hypixel SkyBlock
 * wiki (2026-12-16): the Will-o'-wisp buffs up to 10 players within a 30-block radius, or everyone in
 * the Glacite Mineshafts. How the placed wisp looks in the world (entity type, name tag) is not on the
 * wiki, so the name match below is unconfirmed until a capture shows it.
 */
public final class WispRules {
	private WispRules() {}

	/** Effect radius in blocks (wiki). */
	public static final double RADIUS = 30;
	/** SkyBlock item id of the Will-o'-wisp. */
	public static final String ITEM_ID = "WILL_O_WISP";
	/** A named entity this close to where you used the item counts as your wisp. */
	public static final double CLAIM_RANGE = 6;
	/** How long after using the item we look for the placed wisp before falling back to the spot you used it. */
	public static final long CLAIM_MS = 5000;
	/** Blocks back inside the edge before a new "you left" notice can fire (stops flicker at the edge). */
	public static final double REARM = 1.5;

	/** The three looks. Order is saved as the enum name. */
	public enum Look {
		SHELL_AND_LINES("Shell + lines"), SHELL("Shell only"), LINES("Lines only");
		public final String label;
		Look(String label) { this.label = label; }
		public boolean shell() { return this != LINES; }
		public boolean lines() { return this != SHELL; }
	}

	/** True if this item id is the Will-o'-wisp. */
	public static boolean isWispItem(String skyblockId) {
		return ITEM_ID.equals(skyblockId);
	}

	/**
	 * True if a name tag (colours already stripped) names a Will-o'-wisp. Letters only, so "Will-o'-wisp",
	 * "Will o' Wisp" and "WILL-O-WISP 2m 59s" all match; pet names like "Frost Wisp" do not.
	 */
	public static boolean isWispName(String name) {
		if (name == null) return false;
		String letters = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		return letters.contains("willowisp");
	}

	/** True when the point is inside the sphere of {@link #RADIUS} around the centre. */
	public static boolean inside(double dx, double dy, double dz) {
		return dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS;
	}

	/** True in areas where the sphere means nothing (the wisp covers the whole Glacite Mineshaft). */
	public static boolean hiddenIn(String area) {
		return area != null && area.trim().equalsIgnoreCase("Mineshaft");
	}

	/**
	 * Fill alpha for an opacity percent (5 to 100), and the matching stronger line alpha so the lines stay
	 * readable over a faint shell.
	 */
	public static int fillPercent(int opacity) {
		return Math.max(0, Math.min(100, opacity));
	}

	public static int linePercent(int opacity) {
		return Math.max(15, Math.min(100, 30 + Math.max(0, opacity) * 2));
	}

	/** Remembers whether you were outside and says once when you step out. */
	public static final class Edge {
		private boolean outside = false;

		/** Feeds the squared distance to the centre; true exactly when you have just stepped outside. */
		public boolean update(double distSq) {
			double r = RADIUS, back = RADIUS - REARM;
			if (!outside && distSq > r * r) {
				outside = true;
				return true;
			}
			if (outside && distSq <= back * back) outside = false;
			return false;
		}

		public boolean outside() { return outside; }

		public void reset() { outside = false; }
	}

	/**
	 * Unit sphere points: {@code [band][step] = {x, y, z}} for {@code bands + 1} rings from the top pole to the
	 * bottom pole, {@code steps} points around each ring. Worked out once, scaled per frame.
	 */
	public static double[][][] unitSphere(int bands, int steps) {
		double[][][] p = new double[bands + 1][steps][];
		for (int b = 0; b <= bands; b++) {
			double lat = Math.PI * b / bands; // 0 = top
			double y = Math.cos(lat), r = Math.sin(lat);
			for (int s = 0; s < steps; s++) {
				double lon = 2 * Math.PI * s / steps;
				p[b][s] = new double[] {r * Math.cos(lon), y, r * Math.sin(lon)};
			}
		}
		return p;
	}
}
