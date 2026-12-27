package dev.tige.coaltracker.gui;

import java.util.Locale;
import java.util.Map;

/**
 * Which vanilla item stands for each sidebar page, section title and HUD card (V7, 3.47.0).
 * Pure names only (vanilla item ids without the namespace) so it can be tested without the game;
 * {@link Icons} turns them into item stacks once and caches them.
 */
public final class IconBook {
	private IconBook() {}

	/** The item beside a sidebar page. Every page has one (the test checks it). */
	public static String page(Pages.Page p) {
		return switch (p) {
			case HOME -> "red_bed";
			case WHAT_NOW -> "oak_sign";
			case OVERVIEW -> "spyglass";
			case PROFIT -> "gold_ingot";
			case COLLECTION -> "book";
			case ACCOUNT_HISTORY -> "writable_book";
			case COMPARE -> "comparator";
			case GOALS -> "target";
			case AFFORD -> "emerald";
			case DAILIES -> "paper";
			case CALENDAR -> "clock";
			case BUFFS -> "cookie";
			case PETS -> "lead";
			case RARE_DROPS -> "diamond";
			case WRONG_GEAR -> "iron_chestplate";
			case HEALTH -> "glistering_melon_slice";
			case CHECKS -> "map";
			case RULES -> "shield";
			case BACKUPS -> "ender_chest";
			case ACCOUNT -> "player_head";
			case ACCESSORIES -> "totem_of_undying";
			case SACKS -> "bundle";
			case MINIONS -> "hopper";
			case STORAGE -> "chest";
			case ITEM_LIST -> "knowledge_book";
			case CRAFT_PROFIT -> "crafting_table";
			case SPOTIFY -> "jukebox";
			case SETTINGS -> "repeater";
			case SETUP -> "name_tag";
			case MINING_HISTORY -> "coal_ore";
			case HISTORY -> "lectern";
			case MINING_ANALYTICS -> "diamond_pickaxe";
			case ANALYTICS -> "observer";
			case MINE_NOW -> "amethyst_shard";
			case PROGRESSION -> "netherite_chestplate";
			case CHESTS -> "trapped_chest";
			case UPGRADES -> "anvil";
			case BREAK_TICKS -> "cobblestone";
			case ROUTES -> "compass";
			case UTILITIES -> "iron_pickaxe";
			case MINING_SETTINGS -> "redstone_torch";
			case FISHING_HISTORY -> "cod";
			case FISHING_ANALYTICS -> "fishing_rod";
			case TROPHY_FISH -> "tropical_fish";
			case FISHING_LUCK -> "heart_of_the_sea";
			case FORAGING_HISTORY -> "oak_log";
			case FORAGING_ANALYTICS -> "iron_axe";
			case SLAYER_HISTORY -> "rotten_flesh";
			case SLAYER_ANALYTICS -> "iron_sword";
			case DUNGEON_RUNS -> "skeleton_skull";
			case DUNGEON_HISTORY -> "wither_skeleton_skull";
			case DUNGEON_ANALYTICS -> "bow";
			case DIANA_HISTORY -> "feather";
			case DIANA_ANALYTICS -> "golden_shovel";
			case FORGE_LEDGER -> "lava_bucket";
			case WHAT_TO_FORGE -> "blast_furnace";
		};
	}

	/**
	 * Words in a section or card title and the item they get, most specific first. The first
	 * word found in the lower-cased title wins.
	 */
	static final String[][] WORDS = {
			{"hard stone", "stone"},
			{"coal", "coal_ore"},
			{"gemstone", "amethyst_shard"},
			{"mithril", "prismarine_crystals"},
			{"glacite", "packed_ice"},
			{"mining session", "iron_pickaxe"},
			{"mining tracker", "iron_pickaxe"},
			{"powder", "glowstone_dust"},
			{"treasure", "trapped_chest"},
			{"chests", "trapped_chest"},
			{"ender chest", "ender_chest"},
			{"backup", "ender_chest"},
			{"restore", "ender_chest"},
			{"trophy", "tropical_fish"},
			{"sea creature", "prismarine_shard"},
			{"rare creature", "prismarine_shard"},
			{"fishing", "fishing_rod"},
			{"foraging", "oak_log"},
			{"slayer", "iron_sword"},
			{"rng", "iron_sword"},
			{"dungeon", "skeleton_skull"},
			{"diana", "golden_shovel"},
			{"burrow", "golden_shovel"},
			{"floor", "skeleton_skull"},
			{"forge", "blast_furnace"},
			{"booster cookie", "cookie"},
			{"buffs", "cookie"},
			{"pickaxe", "iron_pickaxe"},
			{"drill", "lava_bucket"},
			{"blocks mined", "cobblestone"},
			{"fortune", "diamond_pickaxe"},
			{"efficiency", "diamond_pickaxe"},
			{"coleweight", "diamond_pickaxe"},
			{"waypoint", "compass"},
			{"route", "compass"},
			{"mayor", "bell"},
			{"election", "bell"},
			{"jacob", "wheat"},
			{"notification", "bell"},
			{"toast", "bell"},
			{"reminder", "bell"},
			{"alert", "bell"},
			{"discord", "paper"},
			{"accessor", "totem_of_undying"},
			{"magical power", "totem_of_undying"},
			{"minion", "hopper"},
			{"sack", "bundle"},
			{"storage", "chest"},
			{"craft", "crafting_table"},
			{"upgrade", "anvil"},
			{"gear", "iron_chestplate"},
			{"wearing", "iron_chestplate"},
			{"level-up", "experience_bottle"},
			{"skill", "experience_bottle"},
			{"pet", "lead"},
			{"goal", "target"},
			{"progress", "target"},
			{"personal best", "gold_block"},
			{"best", "gold_block"},
			{"expense", "gold_nugget"},
			{"price", "gold_ingot"},
			{"selling", "gold_ingot"},
			{"profit", "gold_ingot"},
			{"coins", "gold_ingot"},
			{"material", "book"},
			{"items", "book"},
			{"collect", "book"},
			{"today", "paper"},
			{"commission", "paper"},
			{"coming up", "clock"},
			{"week", "clock"},
			{"all time", "clock"},
			{"session", "clock"},
			{"history", "writable_book"},
			{"compare", "comparator"},
			{"side by side", "comparator"},
			{"coach", "writable_book"},
			{"health", "glistering_melon_slice"},
			{"account", "player_head"},
			{"profile", "player_head"},
			{"tab list", "player_head"},
			{"spotify", "jukebox"},
			{"music", "jukebox"},
			{"hud", "item_frame"},
			{"where the card", "item_frame"},
			{"look", "painting"},
			{"settings", "repeater"},
			{"tracking", "repeater"},
			{"show", "repeater"},
			{"data", "repeater"},
			{"how to", "knowledge_book"},
			{"setting up", "knowledge_book"},
			{"list", "paper"},
	};

	/** The item for a title, or {@code fallback} when no word matches. */
	public static String title(String text, String fallback) {
		if (text == null || text.isEmpty()) return fallback;
		String t = strip(text).toLowerCase(Locale.ROOT);
		for (String[] w : WORDS) if (t.contains(w[0])) return w[1];
		return fallback;
	}

	/** HUD elements by id. Elements not listed take their title's word, then a paper. */
	static final Map<String, String> HUD = Map.ofEntries(
			Map.entry("summary", "coal_ore"),
			Map.entry("collection", "book"),
			Map.entry("profit", "gold_ingot"),
			Map.entry("stats", "diamond_pickaxe"),
			Map.entry("timer", "clock"),
			Map.entry("utilities", "iron_pickaxe"),
			Map.entry("efficiency", "diamond_pickaxe"),
			Map.entry("goal", "target"),
			Map.entry("coleweight", "diamond_pickaxe"),
			Map.entry("ability", "iron_pickaxe"),
			Map.entry("cooldown", "iron_pickaxe"),
			Map.entry("luck", "heart_of_the_sea"),
			Map.entry("chests", "trapped_chest"),
			Map.entry("dailies", "paper"),
			Map.entry("buffs", "cookie"),
			Map.entry("pets", "lead"),
			Map.entry("mayor", "bell"),
			Map.entry("spotify", "jukebox"),
			Map.entry("server", "clock"),
			Map.entry("toasts", "bell"));

	public static String hud(String id, String title) {
		String s = HUD.get(id);
		if (s == null) {
			// A skill's own card (id = the skill's key) shows the skill's icon from the skill table (CH1).
			dev.tige.coaltracker.data.Activity a = dev.tige.coaltracker.data.Activity.find(id);
			if (a != null) return a.icon;
		}
		return s != null ? s : title(title, "paper");
	}

	/** The tracker card: coal ore for mining, the skill's own item otherwise. */
	public static String tracker(String title) {
		return title(title, "coal_ore");
	}

	static String strip(String s) {
		return s.indexOf('§') < 0 ? s : s.replaceAll("§.", "");
	}
}
