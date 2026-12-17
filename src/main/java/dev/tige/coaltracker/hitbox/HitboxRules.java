package dev.tige.coaltracker.hitbox;

/**
 * Which entities get a hitbox outline (3.114.0, Tige's request of 2026-12-06). Pure so the rules are
 * tested. Whatever is picked, invisible entities are never boxed (Hypixel's 2021 SkyBlock ruling bans
 * showing them; this also skips Hypixel's invisible nametag armor stands), the player's own box is
 * never drawn, and the boxes are never drawn through walls.
 */
public final class HitboxRules {
	private HitboxRules() {}

	/** What kind of entity it is, as far as the rules care. */
	public enum Kind { MOB, PLAYER, ITEM, ARMOR_STAND, OTHER }

	/** What the player chose to box (Tige: mobs, players, items or all entities). */
	public enum Show {
		MOBS("Mobs"), PLAYERS("Players"), ITEMS("Dropped items"), ALL("All entities");
		public final String label;
		Show(String label) { this.label = label; }
	}

	/** Outline colour: the accent, a picked colour, or a rainbow that cycles over time. */
	public enum ColorMode {
		ACCENT("Accent colour"), CUSTOM("Custom colour"), RAINBOW("Rainbow");
		public final String label;
		ColorMode(String label) { this.label = label; }
	}

	/** Tige: up to the max render distance; Hypixel sends 8 chunks. */
	public static final int MIN_RANGE = 8, MAX_RANGE = 128, DEFAULT_RANGE = 24;
	/** One full trip round the colour wheel, in ms. */
	public static final long RAINBOW_MS = 4000;

	public static boolean shows(Show show, Kind kind, boolean self, boolean alive, boolean invisible, double distanceSq, int range) {
		return shows(show, false, false, kind, self, alive, invisible, distanceSq, range);
	}

	/**
	 * {@code specialOnly} (Tige, 2026-12-06): box only mobs whose nametag names a slayer boss, sea creature
	 * or Diana mob ({@link SpecialMobs}); the kind choice is then ignored. Some of those (Minos Inquisitor)
	 * are player-shaped, so players count as mobs here.
	 */
	public static boolean shows(Show show, boolean specialOnly, boolean special, Kind kind, boolean self, boolean alive, boolean invisible, double distanceSq, int range) {
		if (self || !alive || invisible) return false;
		if (specialOnly ? !(special && (kind == Kind.MOB || kind == Kind.PLAYER)) : !picked(show, kind)) return false;
		int r = clampRange(range);
		return distanceSq <= (double) r * r;
	}

	static boolean picked(Show show, Kind kind) {
		if (show == null) show = Show.MOBS;
		return switch (show) {
			case MOBS -> kind == Kind.MOB;
			case PLAYERS -> kind == Kind.PLAYER;
			case ITEMS -> kind == Kind.ITEM;
			case ALL -> true;
		};
	}

	public static int clampRange(int range) {
		return Math.max(MIN_RANGE, Math.min(MAX_RANGE, range));
	}

	/** Low-FPS mode (PF6): half the range, never under {@link #MIN_RANGE}. */
	public static int lowFpsRange(int range) {
		return clampRange(clampRange(range) / 2);
	}

	/** RGB of the outline this frame. */
	public static int color(ColorMode mode, int accentRgb, int customRgb, long nowMs) {
		if (mode == ColorMode.RAINBOW) return hue((nowMs % RAINBOW_MS) / (double) RAINBOW_MS);
		if (mode == ColorMode.CUSTOM) return customRgb & 0xFFFFFF;
		return accentRgb & 0xFFFFFF;
	}

	/** Fully saturated, full brightness colour at hue h (0..1). */
	static int hue(double h) {
		double x = (h - Math.floor(h)) * 6;
		int sector = (int) x;
		double f = x - sector;
		int up = (int) Math.round(255 * f), down = 255 - up;
		return switch (sector) {
			case 0 -> 0xFF0000 | up << 8;
			case 1 -> down << 16 | 0x00FF00;
			case 2 -> 0x00FF00 | up;
			case 3 -> down << 8 | 0x0000FF;
			case 4 -> up << 16 | 0x0000FF;
			default -> 0xFF0000 | down;
		};
	}

	/** Linear position between the last tick and this one, for smooth boxes on moving entities. */
	public static double lerp(double partial, double from, double to) {
		return from + (to - from) * partial;
	}
}
