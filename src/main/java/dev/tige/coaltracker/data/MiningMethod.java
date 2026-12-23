package dev.tige.coaltracker.data;

import java.util.Locale;
import java.util.Map;

/**
 * Mining methods a session is labeled with (Tige, 2026-11-20), so one method's stats are not mixed
 * with another's. The label is worked out from the session's drops: the group that earned the most
 * coins, if it earned at least {@link #SHARE_NEEDED} of them, otherwise {@link #MIXED}. Hard Stone
 * drops while mining gems and mithril too, so it only votes when nothing else dropped.
 * No game classes, so it is unit tested; the website uses the same rule (keep them in step).
 */
public enum MiningMethod {
	COAL("Coal"), GEMSTONES("Gemstones"), MITHRIL("Mithril"), GLACITE("Glacite"), OTHER("Other"),
	MIXED("Mixed"), UNLABELED("Unlabeled");

	/** Share of the coins the top group needs to name the session. */
	public static final double SHARE_NEEDED = 0.60;

	public final String label;

	MiningMethod(String label) {
		this.label = label;
	}

	/**
	 * The live tracker card's title for a session of this method (3.108.0, Tige's request of 2026-12-06):
	 * "Gemstone Session", "Coal Session", "Mixed Mining Session"; nothing dropped yet = "Mining Session".
	 */
	public String sessionTitle() {
		return switch (this) {
			case COAL -> "Coal Session";
			case GEMSTONES -> "Gemstone Session";
			case MITHRIL -> "Mithril Session";
			case GLACITE -> "Glacite Session";
			case OTHER -> "Other Mining Session";
			case MIXED -> "Mixed Mining Session";
			case UNLABELED -> "Mining Session";
		};
	}

	/** True for the methods a material can belong to (not Mixed or Unlabeled). */
	public boolean isGroup() {
		return this != MIXED && this != UNLABELED;
	}

	/** "Gemstones", "gem", "COAL" -> the method; null when the name is not one. */
	public static MiningMethod parse(String s) {
		if (s == null) return null;
		String k = s.trim().toLowerCase(Locale.ROOT);
		for (MiningMethod m : values()) if (m.label.toLowerCase(Locale.ROOT).equals(k) || m.name().toLowerCase(Locale.ROOT).equals(k)) return m;
		if (k.startsWith("gem")) return GEMSTONES;
		if (k.startsWith("mith") || k.equals("titanium")) return MITHRIL;
		if (k.startsWith("glac") || k.equals("tungsten") || k.equals("umber")) return GLACITE;
		return null;
	}

	private static final Map<String, MiningMethod> BY_MATERIAL = Map.ofEntries(
			Map.entry("COAL", COAL), Map.entry("HARD_STONE", COAL),
			Map.entry("MITHRIL", MITHRIL), Map.entry("TITANIUM", MITHRIL),
			Map.entry("GLACITE", GLACITE), Map.entry("TUNGSTEN", GLACITE), Map.entry("UMBER", GLACITE),
			Map.entry("RUBY", GEMSTONES), Map.entry("AMBER", GEMSTONES), Map.entry("SAPPHIRE", GEMSTONES),
			Map.entry("JADE", GEMSTONES), Map.entry("AMETHYST", GEMSTONES), Map.entry("TOPAZ", GEMSTONES),
			Map.entry("JASPER", GEMSTONES), Map.entry("OPAL", GEMSTONES), Map.entry("AQUAMARINE", GEMSTONES),
			Map.entry("CITRINE", GEMSTONES), Map.entry("ONYX", GEMSTONES), Map.entry("PERIDOT", GEMSTONES));

	/** The method a material belongs to; anything not listed is Other. */
	public static MiningMethod ofMaterial(String materialKey) {
		return BY_MATERIAL.getOrDefault(materialKey, OTHER);
	}

	/**
	 * The label for a session from coins and units per material (by registry index). Coins decide;
	 * units are used only when nothing has a price.
	 */
	public static MiningMethod classify(double[] coins, long[] units) {
		double[] byCoins = new double[values().length];
		double[] byUnits = new double[values().length];
		double hardCoins = 0, hardUnits = 0;
		for (Material m : MaterialRegistry.ALL) {
			double c = coins == null ? 0 : Math.max(0, coins[m.index]);
			double u = units == null ? 0 : Math.max(0, units[m.index]);
			if (u <= 0 && c <= 0) continue;
			if ("HARD_STONE".equals(m.key)) {
				hardCoins += c;
				hardUnits += u;
				continue;
			}
			byCoins[ofMaterial(m.key).ordinal()] += c;
			byUnits[ofMaterial(m.key).ordinal()] += u;
		}
		MiningMethod pick = pick(byCoins);
		if (pick == null) pick = pick(byUnits);
		if (pick != null) return pick;
		return hardCoins > 0 || hardUnits > 0 ? COAL : UNLABELED;
	}

	/** Top group if it has the needed share; MIXED if not; null when the totals are all zero. */
	static MiningMethod pick(double[] totals) {
		double sum = 0, best = -1;
		MiningMethod top = null;
		for (MiningMethod m : values()) {
			sum += totals[m.ordinal()];
			if (totals[m.ordinal()] > best) {
				best = totals[m.ordinal()];
				top = m;
			}
		}
		if (sum <= 0) return null;
		return best / sum >= SHARE_NEEDED ? top : MIXED;
	}

	// ---- Blocks: which broken blocks count as "breaking this method's blocks" (efficiency %) ----

	/**
	 * The method whose efficiency a broken block counts towards, from its vanilla block id, or null
	 * for blocks that belong to no method (Hard Stone, stone, ice...). Coal counts coal ore only, as
	 * the coal efficiency always has (decision E19).
	 */
	public static MiningMethod ofBlock(String id) {
		if (id == null) return null;
		switch (id) {
			case "coal_ore", "deepslate_coal_ore", "coal_block" -> { return COAL; }
			// Mithril (grey/cyan/blue wool, prismarine, cyan terracotta) and Titanium (polished diorite).
			case "gray_wool", "light_blue_wool", "cyan_terracotta", "prismarine", "prismarine_bricks", "dark_prismarine", "polished_diorite" -> { return MITHRIL; }
			// Glacite Tunnels: Glacite (packed ice), Tungsten (clay), Umber (terracotta, brown terracotta, smooth red sandstone).
			case "packed_ice", "clay", "terracotta", "brown_terracotta", "smooth_red_sandstone" -> { return GLACITE; }
			case "copper_ore", "deepslate_copper_ore", "raw_copper_block", "raw_iron_block", "raw_gold_block", "redstone_block", "lapis_block",
					"iron_ore", "deepslate_iron_ore", "gold_ore", "deepslate_gold_ore", "redstone_ore", "deepslate_redstone_ore",
					"lapis_ore", "deepslate_lapis_ore", "diamond_ore", "deepslate_diamond_ore", "emerald_ore", "deepslate_emerald_ore",
					"nether_quartz_ore", "obsidian", "gold_block", "diamond_block", "emerald_block", "iron_block" -> { return OTHER; }
			default -> {
				if (id.endsWith("_stained_glass") || id.endsWith("_stained_glass_pane")) return GEMSTONES;
				return null;
			}
		}
	}
}
