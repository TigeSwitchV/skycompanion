package dev.tige.coaltracker.hitbox;

/**
 * Which entities get a hitbox outline (3.91.0, Tige's request of 2026-12-06). Pure so the rules are
 * tested: only living mobs the player can already see. Players (and Hypixel's player-shaped NPCs),
 * armor stands (nametags and holograms) and invisible mobs are never boxed: Hypixel's 2021 SkyBlock
 * ruling bans showing invisible entities, and the boxes are never drawn through walls.
 */
public final class HitboxRules {
	private HitboxRules() {}

	/** What kind of entity it is, as far as the rules care. */
	public enum Kind { MOB, PLAYER, ARMOR_STAND, OTHER }

	public static final int MIN_RANGE = 8, MAX_RANGE = 64, DEFAULT_RANGE = 24;

	public static boolean shows(Kind kind, boolean self, boolean alive, boolean invisible, double distanceSq, int range) {
		if (self || !alive || invisible || kind != Kind.MOB) return false;
		int r = clampRange(range);
		return distanceSq <= (double) r * r;
	}

	public static int clampRange(int range) {
		return Math.max(MIN_RANGE, Math.min(MAX_RANGE, range));
	}

	/** Linear position between the last tick and this one, for smooth boxes on moving mobs. */
	public static double lerp(double partial, double from, double to) {
		return from + (to - from) * partial;
	}
}
