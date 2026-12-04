package dev.tige.coaltracker.skills;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SkyBlock skills and their XP tables (3.29.0, idea A11). Pure, unit tested.
 *
 * <p>Every skill uses the normal table except Runecrafting and Social. Checked against the Skills menu
 * in capture-20261123-164226: Farming 50 → 51 needs 4.3M, Hunting 33 → 34 needs 1.6M, Social 1 → 2 needs 100.
 */
public final class SkillTable {
	private SkillTable() {}

	/** XP needed for each level (index 0 = level 1). A holder class, so the enum can use them while it loads. */
	private static final class T {
	static final long[] NORMAL = {50, 125, 200, 300, 500, 750, 1_000, 1_500, 2_000, 3_500, 5_000, 7_500, 10_000, 15_000, 20_000,
			30_000, 50_000, 75_000, 100_000, 200_000, 300_000, 400_000, 500_000, 600_000, 700_000, 800_000, 900_000, 1_000_000, 1_100_000,
			1_200_000, 1_300_000, 1_400_000, 1_500_000, 1_600_000, 1_700_000, 1_800_000, 1_900_000, 2_000_000, 2_100_000, 2_200_000,
			2_300_000, 2_400_000, 2_500_000, 2_600_000, 2_750_000, 2_900_000, 3_100_000, 3_400_000, 3_700_000, 4_000_000, 4_300_000,
			4_600_000, 4_900_000, 5_200_000, 5_500_000, 5_800_000, 6_100_000, 6_400_000, 6_700_000, 7_000_000};
	static final long[] RC = {50, 100, 125, 160, 200, 250, 315, 400, 500, 625, 785, 1_000, 1_250, 1_565, 2_000, 2_500,
			3_125, 4_000, 5_000, 6_250, 7_850, 9_800, 12_250, 15_300, 19_050};
	static final long[] SOCIAL = {50, 100, 150, 250, 500, 750, 1_000, 1_250, 1_500, 2_000, 2_500, 3_000, 3_750, 4_500, 6_000,
			8_000, 10_000, 12_500, 15_000, 20_000, 25_000, 30_000, 35_000, 40_000, 50_000};
	}

	/** Skills in the order of the Skills menu. Keys are saved in goals ("SKILL:FARMING"): never rename one. */
	public enum Skill {
		COMBAT("Combat", T.NORMAL), FARMING("Farming", T.NORMAL), FISHING("Fishing", T.NORMAL), MINING("Mining", T.NORMAL),
		FORAGING("Foraging", T.NORMAL), ENCHANTING("Enchanting", T.NORMAL), ALCHEMY("Alchemy", T.NORMAL), CARPENTRY("Carpentry", T.NORMAL),
		RUNECRAFTING("Runecrafting", T.RC), TAMING("Taming", T.NORMAL), SOCIAL("Social", T.SOCIAL), HUNTING("Hunting", T.NORMAL);

		public final String label;
		private final long[] steps;
		private final long[] cumulative;

		Skill(String label, long[] steps) {
			this.label = label;
			this.steps = steps;
			this.cumulative = new long[steps.length + 1];
			for (int i = 0; i < steps.length; i++) cumulative[i + 1] = cumulative[i] + steps[i];
		}

		/** The highest level in the table (60, or 25 for Runecrafting and Social). */
		public int maxLevel() { return steps.length; }

		/** Total XP to reach a level (0 for level 0 or below; the top level's total above it). */
		public long xpFor(int level) {
			return cumulative[Math.max(0, Math.min(level, steps.length))];
		}

		/** XP needed to go from {@code level - 1} to {@code level}, or 0 outside the table. */
		public long step(int level) {
			return level < 1 || level > steps.length ? 0 : steps[level - 1];
		}

		/** The level a total XP gives, at most the table's top. */
		public int levelAt(double xp) {
			int l = 0;
			while (l < steps.length && xp >= cumulative[l + 1]) l++;
			return l;
		}
	}

	private static final Map<String, Skill> BY_NAME = new LinkedHashMap<>();

	static {
		for (Skill s : Skill.values()) BY_NAME.put(s.label.toLowerCase(Locale.ROOT), s);
	}

	/** The skill called this ("farming", "Farming"), or null. */
	public static Skill byName(String name) {
		return name == null ? null : BY_NAME.get(name.trim().toLowerCase(Locale.ROOT));
	}

	/** The skill with this saved key ("FARMING"), or null. */
	public static Skill byKey(String key) {
		if (key == null) return null;
		for (Skill s : Skill.values()) if (s.name().equals(key)) return s;
		return null;
	}

	public static List<Skill> all() {
		return List.of(Skill.values());
	}
}
