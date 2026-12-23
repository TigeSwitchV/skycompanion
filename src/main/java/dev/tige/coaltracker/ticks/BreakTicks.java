package dev.tige.coaltracker.ticks;

import java.util.ArrayList;
import java.util.List;

/**
 * Break ticks of the common SkyBlock mining blocks (Tige's request of 2026-11-22, mod 3.2.0,
 * decisions BT1 to BT8). Pure maths, no game classes, so it is unit tested; the website has the
 * same table and maths in services/breakTicks.ts (both checked against test fixture
 * ticks-golden.json; keep them in step).
 *
 * <p>Formula (as SkyHanni and the wiki use it): a block breaks instantly once Mining Speed reaches
 * 60 x its strength (30 x for plain blocks such as Hard Stone); otherwise it takes
 * round(30 x strength / speed) ticks, but never fewer than 4 (the soft cap, reached at
 * ceil(20/3 x strength) speed).
 *
 * <p>Block-specific speed: Professional (gemstones) and Strong Arm (Dwarven Metals) from the
 * Heart of the Mountain, and Flow State at its full 200-block streak (Tige chose max stacks only).
 */
public final class BreakTicks {
	private BreakTicks() {}

	public static final int VERSION = 1;
	public static final String SOURCE = "Block strengths: SkyHanni-REPO constants/Mining.json (matches the Hypixel SkyBlock Wiki and SkyBlock 0.27.3), read 2026-12-05";

	/** Flow State: +1 Mining Speed per level for each block of the streak, up to 200 blocks; the streak ends 10 s after the last block. */
	public static final int FLOW_MAX_STREAK = 200;
	public static final long FLOW_RESET_MS = 10_000;

	public enum Category {
		/** Plain blocks (Hard Stone, Cobblestone...): instant at 30x strength. */
		BLOCK,
		ORE,
		/** Dwarven Metals: Mithril, Titanium, Umber, Tungsten, Glacite. Strong Arm applies. */
		METAL,
		/** Gemstones. Professional applies. */
		GEM
	}

	public record Block(String key, String name, String group, double strength, Category category) {
		public double instantSpeed() {
			return strength * (category == Category.BLOCK ? 30 : 60);
		}
	}

	public static final List<Block> BLOCKS = List.of(
			new Block("RUBY", "Ruby", "Gemstones", 2500, Category.GEM),
			new Block("AMBER", "Amber", "Gemstones", 3000, Category.GEM),
			new Block("AMETHYST", "Amethyst", "Gemstones", 3000, Category.GEM),
			new Block("JADE", "Jade", "Gemstones", 3000, Category.GEM),
			new Block("SAPPHIRE", "Sapphire", "Gemstones", 3000, Category.GEM),
			new Block("OPAL", "Opal", "Gemstones", 3000, Category.GEM),
			new Block("TOPAZ", "Topaz", "Gemstones", 3500, Category.GEM),
			new Block("JASPER", "Jasper", "Gemstones", 4000, Category.GEM),
			new Block("AQUAMARINE", "Aquamarine", "Gemstones", 4000, Category.GEM),
			new Block("CITRINE", "Citrine", "Gemstones", 4000, Category.GEM),
			new Block("ONYX", "Onyx", "Gemstones", 4000, Category.GEM),
			new Block("PERIDOT", "Peridot", "Gemstones", 4000, Category.GEM),

			new Block("MITHRIL_LOW", "Mithril (gray)", "Dwarven Metals", 500, Category.METAL),
			new Block("MITHRIL_MID", "Mithril (prismarine)", "Dwarven Metals", 800, Category.METAL),
			new Block("MITHRIL_HIGH", "Mithril (light blue)", "Dwarven Metals", 1500, Category.METAL),
			new Block("TITANIUM", "Titanium", "Dwarven Metals", 2000, Category.METAL),
			new Block("UMBER", "Umber", "Dwarven Metals", 5600, Category.METAL),
			new Block("TUNGSTEN", "Tungsten", "Dwarven Metals", 5600, Category.METAL),
			new Block("GLACITE", "Glacite", "Dwarven Metals", 6000, Category.METAL),

			new Block("COAL_ORE", "Coal Ore", "Ores", 30, Category.ORE),
			new Block("COPPER_ORE", "Copper Ore", "Ores", 30, Category.ORE),
			new Block("IRON_ORE", "Iron Ore", "Ores", 30, Category.ORE),
			new Block("GOLD_ORE", "Gold Ore", "Ores", 30, Category.ORE),
			new Block("LAPIS_ORE", "Lapis Ore", "Ores", 30, Category.ORE),
			new Block("REDSTONE_ORE", "Redstone Ore", "Ores", 30, Category.ORE),
			new Block("EMERALD_ORE", "Emerald Ore", "Ores", 30, Category.ORE),
			new Block("DIAMOND_ORE", "Diamond Ore", "Ores", 30, Category.ORE),
			new Block("QUARTZ_ORE", "Quartz Ore", "Ores", 30, Category.ORE),

			new Block("PURE_COAL", "Pure Coal", "Pure ores", 600, Category.ORE),
			new Block("PURE_COPPER", "Pure Copper", "Pure ores", 300, Category.ORE),
			new Block("PURE_IRON", "Pure Iron", "Pure ores", 600, Category.ORE),
			new Block("PURE_GOLD", "Pure Gold", "Pure ores", 600, Category.ORE),
			new Block("PURE_LAPIS", "Pure Lapis", "Pure ores", 600, Category.ORE),
			new Block("PURE_REDSTONE", "Pure Redstone", "Pure ores", 600, Category.ORE),
			new Block("PURE_EMERALD", "Pure Emerald", "Pure ores", 600, Category.ORE),
			new Block("PURE_DIAMOND", "Pure Diamond", "Pure ores", 600, Category.ORE),

			new Block("HARD_STONE", "Hard Stone", "Stone and others", 50, Category.BLOCK),
			new Block("STONE", "Stone (Dwarven Mines)", "Stone and others", 15, Category.BLOCK),
			new Block("COBBLESTONE", "Cobblestone", "Stone and others", 20, Category.BLOCK),
			new Block("END_STONE", "End Stone", "Stone and others", 30, Category.BLOCK),
			new Block("NETHERRACK", "Netherrack", "Stone and others", 8, Category.BLOCK),
			new Block("OBSIDIAN", "Obsidian", "Stone and others", 500, Category.ORE),
			new Block("SULPHUR", "Sulphur", "Stone and others", 500, Category.ORE));

	public static final List<String> GROUPS = List.of("Gemstones", "Dwarven Metals", "Ores", "Pure ores", "Stone and others");

	/** Ticks to break, 1 when instant, -1 when speed or strength is unknown. */
	public static int ticks(double strength, boolean sixtyTimes, double speed) {
		if (!(speed > 0) || !(strength > 0)) return -1;
		if (speed >= strength * (sixtyTimes ? 60 : 30)) return 1;
		if (speed >= softCap(strength)) return 4;
		return (int) Math.max(4, Math.round(strength * 30 / speed));
	}

	public static int ticks(Block b, double speed) {
		return ticks(b.strength(), b.category() != Category.BLOCK, speed);
	}

	/** Speed from which the block takes the 4-tick minimum. */
	public static double softCap(double strength) {
		return Math.ceil(20.0 / 3.0 * strength);
	}

	/** The lowest speed that breaks the block in fewer ticks, or -1 when it already breaks instantly or speed is unknown. */
	public static double nextBreakpoint(double strength, boolean sixtyTimes, double speed) {
		int t = ticks(strength, sixtyTimes, speed);
		if (t <= 1) return -1;
		double instant = strength * (sixtyTimes ? 60 : 30);
		if (t <= 4) return instant;
		// round(30s/S) <= t-1 needs 30s/S < t - 0.5.
		double need = Math.floor(strength * 30 / (t - 0.5)) + 1;
		if (t == 5) need = Math.min(need, softCap(strength));
		return Math.min(need, instant);
	}

	/** Professional: +50 +5 per level Mining Speed on gemstones (max level 140 = +750). */
	public static double professionalSpeed(int level) {
		return level > 0 ? 50 + 5.0 * level : 0;
	}

	/** Strong Arm: +5 per level Mining Speed on Dwarven Metals (max level 100 = +500). */
	public static double strongArmSpeed(int level) {
		return level > 0 ? 5.0 * level : 0;
	}

	/** Flow State at a full streak: +200 Mining Speed per enchantment level. */
	public static double flowStateMax(int level) {
		return level > 0 ? (double) FLOW_MAX_STREAK * level : 0;
	}

	/** Extra speed that applies on top of the tab list speed. NaN parts count as 0. */
	public record Bonus(double gems, double metals, double flow) {
		public double on(Category c) {
			double extra = ok(flow);
			if (c == Category.GEM) extra += ok(gems);
			if (c == Category.METAL) extra += ok(metals);
			return extra;
		}

		private static double ok(double v) {
			return Double.isNaN(v) || v < 0 ? 0 : v;
		}
	}

	public record Line(Block block, double speed, int ticks, double seconds, double nextSpeed) {
		/** Extra speed needed for one tick less, or -1. */
		public double speedToNext() {
			return nextSpeed < 0 ? -1 : Math.max(0, nextSpeed - speed);
		}
	}

	public static Line line(Block b, double baseSpeed, Bonus bonus) {
		double speed = baseSpeed > 0 ? baseSpeed + bonus.on(b.category()) : Double.NaN;
		int t = ticks(b, speed);
		double next = nextBreakpoint(b.strength(), b.category() != Category.BLOCK, speed);
		return new Line(b, speed, t, t > 0 ? t / 20.0 : Double.NaN, next);
	}

	public static List<Line> lines(String group, double baseSpeed, Bonus bonus) {
		List<Line> out = new ArrayList<>();
		for (Block b : BLOCKS) if (group == null || b.group().equals(group)) out.add(line(b, baseSpeed, bonus));
		return out;
	}
}
