package dev.tige.coaltracker.upgrade;

import java.util.Map;

/**
 * Block strengths for the blocks of the coal and gemstone methods, by vanilla block id.
 * Values from the Hypixel SkyBlock Wiki (Fandom) page "Block Strength", read 2026-11-21, content
 * under CC BY-SA; Copper and the raw metal blocks from the 0.28 pages of the Hypixel SkyBlock Wiki, read 2026-12-23. Gemstone values are marked "needs confirmation" on that page. Ores, gemstones and
 * Dwarven Metals need 60x their strength in Mining Speed to break instantly, plain blocks 30x (the
 * {@code ore} flag means "60x"; gemstones moved to 60x in 3.2.0 to match SkyHanni, decision BT3). Update this table when Hypixel
 * changes strengths (the website has the same table in services/upgrade.ts; keep them in step).
 */
public final class BlockStrength {
	private BlockStrength() {}

	public record Info(String name, double strength, boolean ore, boolean confirmed) {}

	public static final String SOURCE = "Hypixel SkyBlock Wiki (Fandom), Block Strength, CC BY-SA, read 2026-11-21";

	private static final Map<String, Info> TABLE = Map.ofEntries(
			Map.entry("coal_ore", new Info("Coal Ore", 30, true, true)),
			Map.entry("deepslate_coal_ore", new Info("Coal Ore", 30, true, true)),
			Map.entry("coal_block", new Info("Pure Coal", 600, true, true)),
			Map.entry("copper_ore", new Info("Copper Ore", 30, true, true)),
			Map.entry("raw_copper_block", new Info("Pure Copper", 300, true, true)),
			Map.entry("raw_iron_block", new Info("Pure Iron", 600, true, true)),
			Map.entry("raw_gold_block", new Info("Pure Gold", 600, true, true)),
			Map.entry("iron_ore", new Info("Iron Ore", 30, true, true)),
			Map.entry("gold_ore", new Info("Gold Ore", 30, true, true)),
			Map.entry("redstone_ore", new Info("Redstone Ore", 30, true, true)),
			Map.entry("lapis_ore", new Info("Lapis Ore", 30, true, true)),
			Map.entry("diamond_ore", new Info("Diamond Ore", 30, true, true)),
			Map.entry("emerald_ore", new Info("Emerald Ore", 30, true, true)),
			Map.entry("stone", new Info("Hard Stone", 50, false, true)),
			Map.entry("cobblestone", new Info("Cobblestone", 20, false, true)),
			Map.entry("red_stained_glass", new Info("Ruby", 2500, true, false)),
			Map.entry("orange_stained_glass", new Info("Amber", 3000, true, false)),
			Map.entry("light_blue_stained_glass", new Info("Sapphire", 3000, true, false)),
			Map.entry("lime_stained_glass", new Info("Jade", 3000, true, false)),
			Map.entry("purple_stained_glass", new Info("Amethyst", 3000, true, false)),
			Map.entry("white_stained_glass", new Info("Opal", 3000, true, false)),
			Map.entry("yellow_stained_glass", new Info("Topaz", 3500, true, false)),
			Map.entry("magenta_stained_glass", new Info("Jasper", 4000, true, false)),
			Map.entry("black_stained_glass", new Info("Onyx", 4000, true, false)),
			Map.entry("blue_stained_glass", new Info("Aquamarine", 4000, true, false)),
			Map.entry("brown_stained_glass", new Info("Citrine", 4000, true, false)),
			Map.entry("green_stained_glass", new Info("Peridot", 4000, true, false)));

	/** The block's strength, or null when it is not in the table. Panes count as their glass block. */
	public static Info of(String blockId) {
		if (blockId == null) return null;
		String id = blockId.startsWith("minecraft:") ? blockId.substring(10) : blockId;
		if (id.endsWith("_stained_glass_pane")) id = id.substring(0, id.length() - 5);
		return TABLE.get(id);
	}

	/** The glass block of a gemstone material key ("TOPAZ" -> yellow_stained_glass), or null. */
	public static String blockOfGem(String materialKey) {
		return switch (materialKey) {
			case "RUBY" -> "red_stained_glass";
			case "AMBER" -> "orange_stained_glass";
			case "SAPPHIRE" -> "light_blue_stained_glass";
			case "JADE" -> "lime_stained_glass";
			case "AMETHYST" -> "purple_stained_glass";
			case "OPAL" -> "white_stained_glass";
			case "TOPAZ" -> "yellow_stained_glass";
			case "JASPER" -> "magenta_stained_glass";
			case "ONYX" -> "black_stained_glass";
			case "AQUAMARINE" -> "blue_stained_glass";
			case "CITRINE" -> "brown_stained_glass";
			case "PERIDOT" -> "green_stained_glass";
			default -> null;
		};
	}
}
