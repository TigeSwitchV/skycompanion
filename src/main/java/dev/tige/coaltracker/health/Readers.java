package dev.tige.coaltracker.health;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every place the mod reads Hypixel text (3.18.0, idea G16), with what it feeds and how to make it fire.
 * Ids are saved in feature-health.json: never rename one, only add. Order here is the page's order.
 */
public final class Readers {
	private Readers() {}

	public enum Kind {
		CHAT("Chat"), ACTION_BAR("Action bar"), TAB("Tab list"), FOOTER("Tab footer"), SIDEBAR("Sidebar"),
		MENU("Menu"), ITEM("Held item"), WORLD("World"), WEB("Web");

		public final String label;

		Kind(String label) {
			this.label = label;
		}
	}

	/** One reader: id (saved), where it reads, short name, the features it feeds, how to make it fire. */
	public record Reader(String id, Kind kind, String label, String feeds, String howTo) {}

	private static final Map<String, Reader> BY_ID = new LinkedHashMap<>();
	public static final List<Reader> ALL;

	private static void r(String id, Kind kind, String label, String feeds, String howTo) {
		BY_ID.put(id, new Reader(id, kind, label, feeds, howTo));
	}

	static {
		// ---- location and profile: everything depends on these
		r("sidebar.area", Kind.SIDEBAR, "Area name", "HUD, sessions, every mining feature", "Join SkyBlock");
		r("chat.profile", Kind.CHAT, "Profile join message", "Profile awareness, per-profile totals and goals", "Join SkyBlock");
		r("sidebar.lobby", Kind.SIDEBAR, "Lobby / server id", "Route heatmap lobby name", "Join the Crystal Hollows");
		r("world.blocks", Kind.WORLD, "Block updates", "Blocks mined, coal share, efficiency %, heatmap, foraging blocks", "Mine a few blocks");

		// ---- mining collections and coins
		r("chat.sacks", Kind.CHAT, "[Sacks] message", "Coal / Hard Stone tracking, collection counter, fishing detection", "Mine with sacks on for 30 s");
		r("chat.bazaar.claim", Kind.CHAT, "Bazaar order claimed", "Bazaar-to-sack guard (bought items are not counted as collected)", "Shift-click a filled Bazaar buy order");
		r("chat.stash", Kind.CHAT, "Material stash lines", "Collection tracking when sacks are full", "Pick up from the stash");
		r("menu.stash", Kind.MENU, "Material stash menu", "Collection tracking when sacks are full", "Open /pickupstash");
		r("menu.collection", Kind.MENU, "Collection item menu", "Collection goals and totals", "Open /collection, then an item");
		r("menu.collection.overview", Kind.MENU, "Collection overview menu", "Approximate totals for every collection", "Open /collection, then a category");

		// ---- pickaxe and drill
		r("chat.ability.used", Kind.CHAT, "Ability used", "Ability cooldown HUD, ability usage", "Use your pickaxe ability");
		r("chat.ability.ready", Kind.CHAT, "Ability available", "Ability ready notice, learned cooldown", "Wait for the ability to come back");
		r("chat.ability.cooldown", Kind.CHAT, "Ability on cooldown", "Ability cooldown HUD", "Right-click while on cooldown");
		r("chat.ability.nomana", Kind.CHAT, "Not enough mana", "Ability usage (mana-blocked)", "Cast with no mana");
		r("tab.ability", Kind.TAB, "Tab ability line", "Ability state after joining", "Have the Pickaxe Ability tab widget on");
		r("bar.fuel", Kind.ACTION_BAR, "Drill fuel", "Low fuel notice", "Hold a drill and mine");
		r("item.flowstate", Kind.ITEM, "Flow State on held tool", "Break Ticks", "Hold your drill");
		r("chat.compact", Kind.CHAT, "COMPACT! proc", "Utilities counter", "Mine with Compact");

		// ---- tab list stats and timers
		r("tab.stats", Kind.TAB, "Tab stats (Speed, Fortune...)", "Upgrades, Break Ticks, gear sample", "Have the Stats tab widget on");
		r("tab.forge", Kind.TAB, "Forge slots", "Forge ready notice, Dailies forge, Forge Ledger", "Have the Forges tab widget on");
		r("tab.quests", Kind.TAB, "Faction quests", "Dailies", "Crimson Isle with the quests widget on");
		r("tab.mayor", Kind.TAB, "Mayor and minister", "Mining Fiesta, event calendar", "Have the Election tab widget on");
		r("tab.jacob", Kind.TAB, "Jacob's contest", "Event calendar crops", "Have the Jacob's Contest widget on");
		r("tab.powder", Kind.TAB, "Powders", "Coleweight live, Powders widget", "Have the Powders tab widget on");
		r("tab.pet", Kind.TAB, "Pet line", "Wrong gear warning", "Have the Pet tab widget on");
		r("tab.progression", Kind.TAB, "Pet and Powders lines", "Progression guide", "Have the Pet and Powders tab widgets on");
		r("tab.petxp", Kind.TAB, "Pet XP line", "Pet tracker: XP/hr, time to next level and max", "Have the Pet tab widget on with a pet below max level");
		r("tab.sblevel", Kind.TAB, "SkyBlock level", "Account page", "Have the Profile tab widget on");
		r("footer.cookie", Kind.FOOTER, "Booster Cookie", "Cookie warning", "Join SkyBlock");
		r("footer.god", Kind.FOOTER, "God Potion", "God Potion notices", "Have a God Potion active");
		r("footer.filet", Kind.FOOTER, "Filet O' Fortune", "Filet warning and countdown", "Have Filet O' Fortune active");
		r("sidebar.nearby", Kind.SIDEBAR, "Players nearby", "Event log", "During a mining event");

		// ---- mining chat events
		r("chat.chest", Kind.CHAT, "Treasure chest loot", "Treasure Chests page and HUD", "Open a treasure chest");
		r("chat.treasure", Kind.CHAT, "Treasure chest found", "Utilities counter", "Find a treasure chest");
		r("chat.events", Kind.CHAT, "Mining event banners", "Sky Mall and event log", "Be in a lobby during an event");
		r("chat.skymall.day", Kind.CHAT, "Sky Mall new day", "Sky Mall log", "Be underground at a SkyBlock day change");
		r("chat.filet.end", Kind.CHAT, "Filet O' Fortune ended", "Filet warning", "Let Filet run out");
		r("chat.pet", Kind.CHAT, "Pet summoned", "Wrong gear warning", "Summon a pet");
		r("world.nametag", Kind.WORLD, "Special mob nametags", "Hitbox outlines: special mobs only", "Stand near a slayer boss, sea creature or Diana mob");
		r("world.wisp", Kind.WORLD, "Will-o'-wisp name tag (unconfirmed)", "Will-o'-wisp range sphere", "Place your Will-o'-wisp");
		r("chat.loadout", Kind.CHAT, "Loadout swapped (unconfirmed)", "Loadout awareness, Wrong gear warning", "Swap loadout with /loadout");
		r("chat.petlevel", Kind.CHAT, "Pet level up", "Pet tracker level-up log", "Level up a pet");
		r("chat.drop", Kind.CHAT, "RARE / PET DROP line", "Rare drop log", "Get any rare drop");
		r("chat.worm", Kind.CHAT, "Worm spawn line (unconfirmed)", "Scatha pet luck on Rare Drops", "Mine Hard Stone in a Crystal Hollows tunnel until a Stoneworm or Scatha spawns");
		r("chat.kat", Kind.CHAT, "Kat pet sitter lines (unconfirmed)", "Pet upgrade timer", "Give Kat a pet, or talk to her while she has one");

		// ---- menus
		r("menu.hotm", Kind.MENU, "HotM perks", "Break Ticks", "Open /hotm");
		r("menu.quickforge", Kind.MENU, "Quick Forge perk", "Forge Ledger times, What to Forge", "Open /hotm");
		r("menu.skymall", Kind.MENU, "Sky Mall in /hotm", "Sky Mall log", "Open /hotm");
		r("menu.sbmenu", Kind.MENU, "Skill average", "Account page", "Open the SkyBlock Menu");
		r("menu.accessories", Kind.MENU, "Accessory Bag", "Missing accessories", "Open /accessories");
		r("menu.sacks", Kind.MENU, "Sack menus", "Sack value", "Open /sacks, then a sack");
		r("menu.minions", Kind.MENU, "Minion menus", "Minions page", "Open a minion on your island");
		r("menu.skills", Kind.MENU, "Skills menu", "Skill goals", "Open /skills");
		r("menu.storage", Kind.MENU, "Ender Chest / backpack pages", "Storage memory", "Open /storage, then a page");
		r("menu.commissions", Kind.MENU, "Commissions", "Dailies", "Open the Commissions menu");
		r("menu.calendar", Kind.MENU, "Calendar / Jacob menus", "Event calendar crops", "Open /calendar");
		r("menu.trophy", Kind.MENU, "Odger's Trophy Fish", "Trophy Fish page", "Open Odger's Trophy Fish menu");
		r("menu.hubfishing", Kind.MENU, "Angler Marvin's challenge menu (unconfirmed)", "Hub Fishing Challenge on Fishing Luck", "Talk to Angler Marvin at the Hub's Fishing Outpost");
		r("menu.effects", Kind.MENU, "Active Effects", "Filet warning", "Open /effects");
		r("menu.equipment", Kind.MENU, "Equipment", "Wrong gear warning", "Open /equipment");
		r("menu.loadout", Kind.MENU, "Loadouts (unconfirmed)", "Loadout awareness, Wrong gear warning", "Open /loadout");
		r("menu.progression", Kind.MENU, "Pets, HotM, attributes", "Progression guide", "Open your pets menu, /hotm and the attributes menu");
		r("menu.kit", Kind.MENU, "Equipment and pets with their tooltips", "Kit viewer", "Open /equipment, then your pets menu");
		r("menu.kat", Kind.MENU, "Kat's Pet Sitter menu (unconfirmed)", "Pet upgrade timer", "Open Kat's menu in the Hub's Pet Care, or call her on the Abiphone");

		// ---- fishing and foraging
		r("chat.fish.creature", Kind.CHAT, "Sea creature caught", "Fishing tracker, fishing luck", "Fish up a sea creature");
		r("chat.fish.trophy", Kind.CHAT, "Trophy fish caught", "Trophy Fish page", "Catch a trophy fish");
		r("chat.fish.treasure", Kind.CHAT, "Fishing treasure", "Fishing tracker", "Fish up treasure");
		r("chat.hubfishing", Kind.CHAT, "HUB FISHING CHALLENGE! line (unconfirmed)", "Hub Fishing Challenge on Fishing Luck", "Catch a Hub Sea Creature for the first time");
		r("chat.fish.rare", Kind.CHAT, "RARE DROP line", "Fishing tracker (rare drops while fishing)", "Get any rare drop");
		r("chat.forage.gift", Kind.CHAT, "Tree gift", "Foraging tracker", "Fell a tree on Galatea");
		r("chat.forage.extra", Kind.CHAT, "Tree bonus / creature", "Foraging tracker", "Get a bonus after a tree gift");

		// ---- Diana (3.50.0)
		r("chat.diana.burrow", Kind.CHAT, "Griffin Burrow dug line", "Diana tracker (burrows, chains)", "Dig a Griffin burrow");
		r("chat.diana.treasure", Kind.CHAT, "Burrow treasure line", "Diana coins and treasure", "Dig a treasure burrow");
		r("chat.diana.mob", Kind.CHAT, "Creature dug out line", "Diana mobs and mobs since Inquisitor", "Dig out a mythological creature");
		r("chat.diana.shard", Kind.CHAT, "Shard charmed / loot share line", "Diana shards and profit", "Charm a shard from a mythological creature");
		r("chat.diana.drop", Kind.CHAT, "Diana drop line", "Diana rare drops and profit", "Get a rare drop from a mythological creature");

		// ---- slayer (3.36.0)
		r("chat.slayer.start", Kind.CHAT, "SLAYER QUEST STARTED", "Slayer tracker", "Start a slayer quest");
		r("chat.slayer.slain", Kind.CHAT, "SLAYER BOSS SLAIN", "Slayer tracker (bosses, kill time)", "Kill a slayer boss");
		r("chat.slayer.complete", Kind.CHAT, "SLAYER QUEST COMPLETE", "Slayer tracker", "Finish a slayer quest");
		r("chat.slayer.failed", Kind.CHAT, "SLAYER QUEST FAILED", "Slayer tracker (failed quests)", "Fail or cancel a quest");
		r("chat.slayer.level", Kind.CHAT, "Slayer LVL line", "Slayer XP to next level", "Finish a slayer quest");
		r("chat.slayer.rng", Kind.CHAT, "RNG Meter stored XP", "RNG meter progress", "Finish a slayer quest");
		r("chat.slayer.drop", Kind.CHAT, "Slayer drop line", "Slayer drops and profit", "Get a rare slayer drop");
		r("chat.slayer.fragment", Kind.CHAT, "Slayer Fragment drop", "Slayer Fragments log", "Kill tier IV or V minibosses with Fragment Extract active");
		r("sidebar.purse", Kind.SIDEBAR, "Purse / Piggy sidebar line", "Hours to Afford (coins still needed)", "Join SkyBlock");
		r("sidebar.slayer", Kind.SIDEBAR, "Slayer Quest sidebar", "Slayer boss and tier, spawn time", "Start a slayer quest");
		r("tab.slayer", Kind.TAB, "Tab Slayer widget", "Slayer boss and tier (fallback)", "Have the Slayer tab widget on");
		r("menu.slayer.rng", Kind.MENU, "RNG Meter menu", "RNG meter drop and goal", "Open a slayer's RNG Meter menu");

		// ---- dungeons (3.37.0)
		r("sidebar.dungeon.floor", Kind.SIDEBAR, "The Catacombs (F7) sidebar", "Dungeon run log (floor, run start)", "Enter a dungeon");
		r("sidebar.dungeon.time", Kind.SIDEBAR, "Time Elapsed sidebar", "Dungeon run log (run time)", "Start a dungeon run");
		r("chat.dungeon.start", Kind.CHAT, "Mort's start line", "Dungeon run log (run start)", "Start a dungeon run");
		r("chat.dungeon.score", Kind.CHAT, "Team Score summary", "Dungeon run log (score, end of run)", "Finish a dungeon run");
		r("chat.dungeon.defeated", Kind.CHAT, "Defeated ... in mm:ss", "Dungeon run log (run time)", "Kill a dungeon boss");
		r("chat.dungeon.xp", Kind.CHAT, "+X Catacombs Experience", "Dungeon run log (Catacombs and class XP)", "Finish a dungeon run");
		r("chat.dungeon.death", Kind.CHAT, "Dungeon death line", "Dungeon run log (deaths)", "Die in a dungeon");
		r("tab.dungeon.secrets", Kind.TAB, "Tab Secrets Found", "Dungeon run log (secrets %)", "Run a dungeon");
		r("menu.dungeon.chest", Kind.MENU, "Reward chest menu", "Dungeon chest loot", "Open a reward chest");
		r("menu.dungeon.croesus", Kind.MENU, "Croesus run menu", "Croesus claims matched to runs", "Open a run at Croesus");
		r("menu.dungeon.buy", Kind.MENU, "Open Reward Chest", "Dungeon chest loot and cost", "Buy a reward chest");

		// ---- outside sources (public endpoints, no player data)
		r("web.bazaar", Kind.WEB, "Bazaar prices", "Coins per hour, price alerts, sack value", "Automatic");
		r("web.auctions", Kind.WEB, "Auction prices", "Upgrades, accessories", "Price an upgrade or open Accessories");
		r("web.coleweight", Kind.WEB, "Coleweight site", "Coleweight tracker", "Automatic in the Crystal Hollows");
		r("web.election", Kind.WEB, "Election data (Hypixel public)", "Mayor perks card, calendar mayor events", "Automatic on SkyBlock");
		r("web.itemrepo", Kind.WEB, "Item list (NEU repo)", "Item list and recipes", "Open a menu with the item list on");
		ALL = Collections.unmodifiableList(new ArrayList<>(BY_ID.values()));
	}

	public static Reader get(String id) {
		return BY_ID.get(id);
	}

	public static boolean known(String id) {
		return BY_ID.containsKey(id);
	}
}
