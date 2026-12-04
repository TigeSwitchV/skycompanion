package dev.tige.coaltracker.pets;

import java.util.Locale;

/**
 * Pet XP needed per level (3.38.0, idea G7). Numbers from the NotEnoughUpdates repo's
 * constants/pets.json (pet_levels, pet_rarity_offset, custom_pet_leveling), copied 2026-11-29.
 * Pure data, unit tested.
 */
public final class PetLevels {
	private PetLevels() {}

	public enum Rarity {
		COMMON(0), UNCOMMON(6), RARE(11), EPIC(16), LEGENDARY(20), MYTHIC(20);

		final int offset;

		Rarity(int offset) {
			this.offset = offset;
		}

		public String label() {
			return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
		}
	}

	/** XP for each level step; a pet of rarity r at level L needs STEPS[r.offset + L - 1] to reach L + 1. */
	static final long[] STEPS = {
			100, 110, 120, 130, 145, 160, 175, 190, 210, 230, 250, 275, 300, 330, 360, 400, 440, 490, 540, 600, 660, 730,
			800, 880, 960, 1050, 1150, 1260, 1380, 1510, 1650, 1800, 1960, 2130, 2310, 2500, 2700, 2920, 3160, 3420, 3700,
			4000, 4350, 4750, 5200, 5700, 6300, 7000, 7800, 8700, 9700, 10800, 12000, 13300, 14700, 16200, 17800, 19500,
			21300, 23200, 25200, 27400, 29800, 32400, 35200, 38200, 41400, 44800, 48400, 52200, 56200, 60400, 64800,
			69400, 74200, 79200, 84700, 90700, 97200, 104200, 111700, 119700, 128200, 137200, 146700, 156700, 167700,
			179700, 192700, 206700, 221700, 237700, 254700, 272700, 291700, 311700, 333700, 357700, 383700, 411700,
			441700, 476700, 516700, 561700, 611700, 666700, 726700, 791700, 861700, 936700, 1016700, 1101700, 1191700,
			1286700, 1386700, 1496700, 1616700, 1746700, 1886700};

	/** Golden, Jade and Rose Dragon: levels 100 to 199 each need this much (max level 200). */
	static final long DRAGON_STEP = 1_886_700L;

	/** True for the pets that go to level 200. */
	public static boolean isDragon(String name) {
		if (name == null) return false;
		String n = name.toLowerCase(Locale.ROOT);
		return n.startsWith("golden dragon") || n.startsWith("jade dragon") || n.startsWith("rose dragon");
	}

	public static int maxLevel(String name) {
		return isDragon(name) ? 200 : 100;
	}

	/** XP to go from {@code level} to {@code level + 1}; 0 at or above max. */
	public static long need(Rarity r, String name, int level) {
		if (level < 1 || level >= maxLevel(name)) return 0;
		if (level >= 100) return DRAGON_STEP;
		Rarity rr = isDragon(name) ? Rarity.LEGENDARY : r;
		int i = rr.offset + level - 1;
		return i < STEPS.length ? STEPS[i] : 0;
	}

	/** Total XP from level 1 up to the start of {@code level}. */
	public static long totalAt(Rarity r, String name, int level) {
		long t = 0;
		for (int l = 1; l < Math.min(level, maxLevel(name)); l++) t += need(r, name, l);
		return t;
	}

	public static long totalMax(Rarity r, String name) {
		return totalAt(r, name, maxLevel(name));
	}

	/**
	 * The rarity whose step at {@code level} matches the tab list's shown need (e.g. "1.2M" = 1,200,000),
	 * or null when none is within 6 %. Mythic and Legendary share a table; Legendary is returned.
	 */
	public static Rarity rarityFromNeed(String name, int level, double shownNeed) {
		if (shownNeed <= 0) return null;
		Rarity best = null;
		double bestErr = 0.06;
		for (Rarity r : new Rarity[]{Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC, Rarity.LEGENDARY}) {
			long n = need(r, name, level);
			if (n <= 0) continue;
			double err = Math.abs(n - shownNeed) / n;
			if (err < bestErr) {
				bestErr = err;
				best = r;
			}
		}
		return best;
	}
}
