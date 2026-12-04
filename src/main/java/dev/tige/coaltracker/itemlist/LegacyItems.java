package dev.tige.coaltracker.itemlist;

/**
 * The NotEnoughUpdates repo still names base items the 1.8 way ("skull" damage 3, "dye" damage 4).
 * Almost every item also carries its modern model id, so this only covers the few that do not,
 * and items whose model comes from Hypixel's resource pack (3.21.0). Pure, unit tested.
 */
public final class LegacyItems {
	private LegacyItems() {}

	/** 1.8 wool / glass / clay / carpet colours by damage. */
	private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
			"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};

	/** Modern item id (without "minecraft:") for a 1.8 name and damage. Unknown names come back unchanged. */
	public static String modern(String legacy, int damage) {
		int d = Math.max(0, Math.min(15, damage));
		return switch (legacy) {
			case "skull" -> switch (damage) {
				case 0 -> "skeleton_skull";
				case 1 -> "wither_skeleton_skull";
				case 2 -> "zombie_head";
				case 4 -> "creeper_head";
				case 5 -> "dragon_head";
				default -> "player_head";
			};
			case "dye" -> switch (damage) {
				case 0 -> "ink_sac";
				case 3 -> "cocoa_beans";
				case 4 -> "lapis_lazuli";
				case 15 -> "bone_meal";
				default -> COLORS[15 - d] + "_dye";
			};
			case "banner" -> COLORS[15 - d] + "_banner";
			case "wool" -> COLORS[d] + "_wool";
			case "carpet" -> COLORS[d] + "_carpet";
			case "stained_glass" -> COLORS[d] + "_stained_glass";
			case "stained_glass_pane" -> COLORS[d] + "_stained_glass_pane";
			case "stained_hardened_clay" -> COLORS[d] + "_terracotta";
			case "hardened_clay" -> "terracotta";
			case "red_flower" -> switch (damage) {
				case 1 -> "blue_orchid";
				case 2 -> "allium";
				case 3 -> "azure_bluet";
				case 4 -> "red_tulip";
				case 5 -> "orange_tulip";
				case 6 -> "white_tulip";
				case 7 -> "pink_tulip";
				case 8 -> "oxeye_daisy";
				default -> "poppy";
			};
			case "yellow_flower" -> "dandelion";
			case "double_plant" -> switch (damage) {
				case 1 -> "lilac";
				case 2 -> "tall_grass";
				case 3 -> "large_fern";
				case 4 -> "rose_bush";
				case 5 -> "peony";
				default -> "sunflower";
			};
			case "deadbush" -> "dead_bush";
			case "tallgrass" -> damage == 2 ? "fern" : "short_grass";
			case "fish" -> switch (damage) {
				case 1 -> "salmon";
				case 2 -> "tropical_fish";
				case 3 -> "pufferfish";
				default -> "cod";
			};
			case "cooked_fish" -> damage == 1 ? "cooked_salmon" : "cooked_cod";
			case "golden_apple" -> damage == 1 ? "enchanted_golden_apple" : "golden_apple";
			case "log" -> new String[]{"oak_log", "spruce_log", "birch_log", "jungle_log"}[damage & 3];
			case "log2" -> (damage & 1) == 1 ? "dark_oak_log" : "acacia_log";
			case "leaves" -> new String[]{"oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves"}[damage & 3];
			case "leaves2" -> (damage & 1) == 1 ? "dark_oak_leaves" : "acacia_leaves";
			case "sapling" -> new String[]{"oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling", "dark_oak_sapling"}[Math.min(5, d)];
			case "planks" -> new String[]{"oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks"}[Math.min(5, d)];
			case "stone" -> new String[]{"stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite", "polished_andesite"}[Math.min(6, d)];
			case "sand" -> damage == 1 ? "red_sand" : "sand";
			case "prismarine" -> damage == 1 ? "prismarine_bricks" : damage == 2 ? "dark_prismarine" : "prismarine";
			case "sponge" -> damage == 1 ? "wet_sponge" : "sponge";
			case "firework_charge" -> "firework_star";
			case "fireworks" -> "firework_rocket";
			case "boat" -> "oak_boat";
			case "sulphur" -> "gunpowder";
			case "reeds" -> "sugar_cane";
			case "melon" -> "melon_slice";
			case "speckled_melon" -> "glistering_melon_slice";
			case "red_mushroom_block", "brown_mushroom_block" -> legacy;
			case "quartz_ore" -> "nether_quartz_ore";
			case "lit_pumpkin" -> "jack_o_lantern";
			case "web" -> "cobweb";
			case "waterlily" -> "lily_pad";
			case "netherbrick" -> "nether_brick";
			case "nether_brick" -> "nether_bricks";
			case "monster_egg" -> "infested_stone";
			case "mob_spawner" -> "spawner";
			case "golden_rail" -> "powered_rail";
			case "wooden_door" -> "oak_door";
			case "fence" -> "oak_fence";
			case "fence_gate" -> "oak_fence_gate";
			case "trapdoor" -> "oak_trapdoor";
			case "wooden_button" -> "oak_button";
			case "wooden_pressure_plate" -> "oak_pressure_plate";
			case "sign" -> "oak_sign";
			case "bed" -> "red_bed";
			case "noteblock" -> "note_block";
			case "brick_block" -> "bricks";
			case "stonebrick" -> new String[]{"stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks"}[damage & 3];
			case "snow_layer" -> "snow";
			case "potato" -> "potato";
			case "carrot" -> "carrot";
			case "carrots", "potatoes" -> legacy.substring(0, legacy.length() - 1);
			case "nether_wart" -> "nether_wart";
			case "spawn_egg" -> "pig_spawn_egg";
			case "record_13" -> "music_disc_13";
			case "filled_map" -> "filled_map";
			case "chorus_fruit_popped" -> "popped_chorus_fruit";
			case "magma" -> "magma_block";
			case "red_nether_brick" -> "red_nether_bricks";
			case "slime" -> "slime_block";
			case "end_bricks" -> "end_stone_bricks";
			case "grass" -> "grass_block";
			case "silver_shulker_box" -> "light_gray_shulker_box";
			default -> legacy;
		};
	}
}
