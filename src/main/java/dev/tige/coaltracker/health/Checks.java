package dev.tige.coaltracker.health;

import dev.tige.coaltracker.data.Activity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The check list (4.0.0-beta.32, idea QA2): every feature not yet confirmed in game by Tige, with one line
 * on how to check it and the readers it needs. Shown on the Check list page, answered there with
 * Works / Broken / Skip ({@link CheckBook}).
 * <p>Ids are saved in checks.json: never rename one. A new or changed feature adds or updates its line here
 * with {@code since} set to that version, so an older answer comes back as "changed since you checked".
 * Once a thread has marked a feature "Verified in game" in FEATURE_STATUS.md, its line is removed.
 * Order here is the page's order within each skill.
 */
public final class Checks {
	private Checks() {}

	/**
	 * One check: id (saved), skill (null = general), short name, how to check it in one line, the version
	 * the feature last changed, and the {@link Readers} ids it needs (may be empty).
	 */
	public record Check(String id, Activity activity, String name, String howTo, String since, List<String> readers) {}

	private static final Map<String, Check> BY_ID = new LinkedHashMap<>();
	public static final List<Check> ALL;

	private static void c(Activity a, String id, String name, String howTo, String since, String... readers) {
		if (BY_ID.containsKey(id)) throw new IllegalStateException("Duplicate check id " + id);
		BY_ID.put(id, new Check(id, a, name, howTo, since, List.of(readers)));
	}

	static {
		Activity g = null;
		// ---- dashboard and settings
		c(g, "dash.sidebar", "Dashboard sidebar and pins", "Open the dashboard; right-click a page to pin it under Pinned", "4.0.0-beta.18");
		c(g, "dash.home", "Home page cards", "Open Home: drag a card, add one from the list, click one to open its page", "3.49.0");
		c(g, "now.whatnow", "What should I do now?", "What Now under Now: jobs you left waiting first, then your best skill", "4.0.0-beta.47", "tab.forge");
		c(g, "dash.back", "Back and Forward", "Open a few pages, then Alt+Left or the mouse back button steps back", "4.0.0-beta.11");
		c(g, "dash.scroll", "Scroll kept per page", "Scroll down on History, open another page and come back", "4.0.0-beta.20");
		c(g, "dash.search", "Dashboard search", "Press Ctrl+F in the dashboard and type a setting or page name", "3.0.0");
		c(g, "dash.profit", "Profit Tracker per skill", "Profit Tracker under All: today by skill; pick a skill: its session", "3.77.0");
		c(g, "dash.scope", "Session / Profile / Lifetime switch", "Flip the switch at the top of the Profit Tracker", "3.81.0");
		c(g, "dash.source", "Where a number comes from", "Profit Tracker: hold Shift over Coins per hour", "4.0.0-beta.12");
		c(g, "dash.dots", "New-data dots", "Get a rare drop with the dashboard closed: Rare Drops gets a dot", "4.0.0-beta.10", "chat.drop");
		c(g, "settings.tabs", "Settings tabs", "Settings has six tabs; a page's settings link opens the right one", "3.78.0");
		c(g, "settings.shift", "Setting descriptions behind Shift", "Settings > General: hold Shift over a card", "4.0.0-beta.16");
		c(g, "setup.firstrun", "First-run setup", "Run /skycompanion setup, untick a skill: its pages and HUD cards hide", "3.111.0");
		c(g, "account.page", "Account page", "Open Account on SkyBlock: your character, SkyBlock level, skill average", "4.0.0-beta.17", "tab.sblevel", "menu.sbmenu");
		c(g, "kit.viewer", "Kit viewer", "Account > Open your kit: a card per piece; click one for its full tooltip", "4.0.0-beta.48", "menu.kit");
		c(g, "rules.page", "What it never does", "Open Me & Settings > What it never does", "4.0.0-beta.19");
		c(g, "health.hosts", "Web hosts on Feature Health", "After a few minutes on SkyBlock: api.hypixel.net listed, nothing refused", "4.0.0-beta.9", "web.bazaar");
		c(g, "health.costs", "Cost per feature", "Feature Health after a minute of play: a time for each feature", "4.0.0-beta.3");
		c(g, "health.lowfps", "Low-FPS mode", "FPS under 30 for 10 s: Cost per feature says Low-FPS mode on", "4.0.0-beta.27");
		c(g, "health.checks", "This check list", "Answer a line here, restart the game: the answer is still there", "4.0.0-beta.32");
		// ---- look
		c(g, "look.theme", "Themes and accent colour", "Settings > General > Look: try Midnight or OLED and another accent", "3.43.0");
		c(g, "look.contrast", "Readable text in every theme", "Dark, Midnight, OLED: hints and labels readable; Dungeons red too", "4.0.0-beta.29");
		c(g, "look.skillcolours", "Hypixel skill colours", "Pick a skill in the sidebar: the chip and accent take its colour", "3.87.0");
		c(g, "look.icons", "Sidebar and card icons", "Sidebar pages and HUD cards show small item icons", "3.47.0");
		c(g, "look.motion", "Animations", "Pages and drop-downs glide; Settings > General > Animations off stops it", "3.46.0");
		c(g, "look.graphs", "Graph hover", "Hover a graph on Analytics: its value and when", "3.45.0");
		c(g, "look.menus", "SkyCompanion title and pause screens", "Start the game: our loading and title screens; Esc in game: pause menu", "4.0.0-beta.2");
		c(g, "look.cursor", "Menu cursor", "Turn on in Settings > General; click through SkyBlock menus: the cursor stays", "4.0.0-beta.44");
		c(g, "look.beta", "Beta version label", "The dashboard pill and title screen say v4.0.0 Beta and a number", "4.0.0-beta.1");
		// ---- HUD
		c(g, "hud.cards", "Card HUD", "Mine a bit: tracker card with coins/hr, trend, top 2 and Misc", "3.18.1");
		c(g, "hud.sparklines", "Sparklines on skill cards", "Fishing, Foraging, Slayer and Diana cards draw a per-hour line", "3.107.0");
		c(g, "hud.editor", "HUD editor snap guides", "/skycompanion edit: drag a card, a line shows the snap; arrows nudge", "3.51.0");
		c(g, "hud.opacity", "HUD background opacity", "Settings > HUD: move the background opacity slider", "3.19.0");
		c(g, "hud.layouts", "HUD layout per skill", "/skycompanion edit while fishing: the Fishing layout is its own", "3.34.0");
		c(g, "hud.server", "Server card", "On SkyBlock: Server card with FPS, ping, TPS and lobby day", "3.110.0");
		c(g, "hud.toasts", "Toast notices", "Notices slide in at the top right; Settings > Notifications sets each", "3.44.0");
		c(g, "hud.jobs", "Progress bar for long jobs", "Open Item List after a restart: a thin bar at the top while it loads", "3.55.0");
		// ---- saves, setup, commands
		c(g, "cmd.help", "Command help", "/skycompanion help: click a line to put it in chat", "3.33.0");
		c(g, "save.backups", "Daily backups", "Backups page lists today's backup; Back up now adds one", "3.27.0");
		c(g, "save.doctor", "Save doctor", "Break a copy of a small save such as dailies.json, start: toast + restore", "4.0.0-beta.6");
		c(g, "save.settingsfile", "Settings file for your other PC", "Backups > Export settings, then import it on the other PC", "3.53.0");
		c(g, "loader.update", "Auto-update", "/skycompanion update: the running build and the last check", "4.0.0-beta.2");
		c(g, "profile.switch", "Per-profile totals", "Switch SkyBlock profile: goals and totals follow it", "2.21.0", "chat.profile");
		c(g, "recap.chat", "Session recap", "Finish a session: one recap in chat", "2.17.0");
		c(g, "odd.session", "Odd session flag", "A session marked ! in History says why and can be counted", "4.0.0-beta.4");
		c(g, "compare.skills", "Compare skills", "History under All: which skill paid best this week", "3.15.0");
		// ---- goals
		c(g, "goals.collection", "Collection goals", "Goals > Add a collection goal, then open that item in /collection", "3.16.0", "menu.collection");
		c(g, "goals.overview", "Every collection at once", "Open /collection, then a category: every item there gets a total", "3.16.0", "menu.collection.overview");
		c(g, "goals.skills", "Skill goals", "Open /skills, add a skill goal on Goals: time left shows", "3.29.0", "menu.skills");
		c(g, "goals.fiesta", "Goal time without Mining Fiesta", "Goals: a coal goal shows a second time under it if some sessions had the Fiesta", "4.0.0-beta.45", "web.election");
		c(g, "goals.pinned", "Pinned goal on the HUD", "Pin a goal: a bar at the bottom of the tracker card", "2.11.0");
		// ---- items and money
		c(g, "items.list", "Item list and recipes", "Open any menu: item list on the right; R over an item: recipes", "3.21.0", "web.itemrepo");
		c(g, "items.afford", "Hours to Afford", "Hover an item in the item list: Afford line; A adds it to the page", "3.41.0", "sidebar.purse");
		c(g, "items.alerts", "Price alerts for any item", "Item list: P over an item, type a price, Enter", "3.52.0", "web.bazaar");
		c(g, "items.craft", "Craft Profit", "Craft Profit ranks crafts; click one for its ingredients", "3.31.0", "web.bazaar");
		c(g, "items.baitbox", "Bait Boxes on Craft Profit", "Craft Profit: click the Bait Boxes line; prices match the Bazaar", "4.0.0-beta.38", "web.bazaar");
		c(g, "items.storage", "Storage memory", "Open /storage and a backpack, then the Storage page", "3.20.0", "menu.storage");
		c(g, "items.storagegrid", "Storage preview in /storage", "Open /storage: the preview covers it, pages in a grid; click one", "3.113.0", "menu.storage");
		c(g, "items.sacks", "Sack value", "Open /sacks, then a sack: a value panel beside it", "3.3.0", "menu.sacks");
		c(g, "items.minions", "Minions", "Open a minion: a panel beside it and a row on the Minions page", "3.28.1", "menu.minions");
		c(g, "items.newminions", "Minions renamed in 0.28", "Open a Cod, Sponge or Copper Minion: it gets an Est./day", "4.0.0-beta.24", "menu.minions");
		c(g, "items.hoppers", "Golden hoppers", "Open a minion with an Enchanted Golden Hopper: hopper at 70% on Minions", "4.0.0-beta.24", "menu.minions");
		c(g, "items.accessories", "Accessory Power plan", "Open /accessories, then Accessories: AP to max and the cheapest plan", "4.0.0-beta.14", "menu.accessories", "web.auctions");
		c(g, "items.bazaarclaim", "Bazaar claims into sacks not counted", "Shift-click a filled Bazaar buy order: a notice says not counted, coins/hr stays", "4.0.0-beta.35", "chat.bazaar.claim", "chat.sacks");
		// ---- now: dailies, calendar, buffs
		c(g, "now.dailies", "Dailies", "Dailies card and page tick commissions, forge and quests as you do them", "3.39.0", "menu.commissions", "tab.forge");
		c(g, "now.calendar", "Event calendar and reminders", "Calendar: set a reminder a minute before an event and wait for it", "3.10.0", "tab.mayor");
		c(g, "now.jacob", "Jacob's contest crops", "Open /calendar: the next contests show their crops", "3.10.0", "menu.calendar");
		c(g, "now.resets", "Reset clock card", "Add Resets on Home; its daily reset matches the Dailies card", "4.0.0-beta.7");
		c(g, "now.mayor", "Mayor perks card", "On your island: the Mayor card shows mayor and minister perks", "3.42.0", "web.election");
		c(g, "buffs.cookie", "Booster Cookie warning", "Buffs & Alerts: cookie time matches the tab list", "3.11.0", "footer.cookie");
		c(g, "buffs.god", "God Potion notice", "With a God Potion active: its time on Buffs & Alerts", "3.11.0", "footer.god");
		// ---- pets, drops, gear, world
		c(g, "pets.tracker", "Pet XP tracker", "Pets page: your pet's XP per hour and time to next level", "3.38.0", "tab.petxp");
		c(g, "pets.levelup", "Pet level-up log", "Level up a pet: it shows in the log on the Pets page", "3.38.0", "chat.petlevel");
		c(g, "pets.kat", "Pet upgrade timer", "Give Kat a pet: the Pets page shows when it is ready, then one notice", "4.0.0-beta.36", "chat.kat", "menu.kat");
		c(g, "drops.log", "Rare drop log", "Get a rare drop: it shows on Rare Drops with its value", "4.0.0-beta.15", "chat.drop");
		c(g, "drops.pets", "Pet drop value", "Get a pet drop: Rare Drops shows a value for its rarity (COMMON since 0.28)", "4.0.0-beta.40", "chat.drop");
		c(Activity.MINING, "drops.scatha", "Scatha pet luck", "Let a worm spawn in a Crystal Hollows tunnel: Rare Drops counts it at the end", "4.0.0-beta.39", "chat.worm", "chat.drop");
		c(g, "gear.wrong", "Wrong gear warning", "Start mining in another skill's armor or pet: one warning", "3.17.0", "tab.pet", "menu.equipment");
		c(g, "gear.loadout", "Loadout awareness", "Swap loadout with /loadout: the tracker card names it", "3.84.0", "chat.loadout");
		c(g, "world.fullbright", "Fullbright", "Settings > General > Fullbright on: a dark tunnel is bright; off: dark again", "4.0.0-beta.43");
		c(g, "world.hitboxes", "Hitbox outlines", "Settings > General > Hitboxes on: visible mobs boxed, never through walls", "3.114.0");
		c(g, "world.special", "Hitboxes on special mobs only", "Switch to special mobs only: a slayer boss or sea creature is boxed", "3.114.0", "world.nametag");
		// ---- connections
		c(g, "conn.discord", "Discord summary", "Set a webhook, then /skycompanion discord test: a post with charts", "3.116.0");
		c(g, "conn.spotify", "Spotify card", "Connect Spotify in Settings > Connections: the song shows", "3.22.0");

		Activity m = Activity.MINING;
		c(m, "mining.islands", "Tracking on every mining island", "Mine in the Dwarven Mines or a Mineshaft: the tracker card counts it", "3.48.0", "sidebar.area", "chat.sacks");
		c(m, "mining.golemforge", "Golemforge and Deep Caverns", "Mine Copper there: the card shows, Copper counts, Feature Health blocks grow", "4.0.0-beta.42", "sidebar.area", "chat.sacks", "world.blocks");
		c(m, "mining.gems", "Gemstones from sacks", "Mine gems with sacks on: the gems show on the tracker card", "3.48.0", "chat.sacks");
		c(m, "mining.other", "Other drops valued", "Mine with sacks on: untracked drops go in Misc with a value", "3.48.0", "chat.sacks");
		c(m, "mining.compact", "Compactor in sacks", "Mine with a compactor in your sacks: nothing is counted twice", "2.14.0", "chat.sacks");
		c(m, "mining.method", "Session named by method", "Mine gems: the tracker card is titled Gemstone Session", "3.108.0");
		c(m, "mining.efficiency", "Efficiency and blocks mined", "Mine 5 minutes: Efficiency % on Analytics", "2.16.0", "world.blocks");
		c(m, "mining.mayors", "Rates by mayor", "Mining > History: mayors and dates match; Coal/block is higher with Fiesta on", "4.0.0-beta.45", "web.election", "world.blocks");
		c(m, "mining.change", "Why your rate changed", "Mining > History: click a clearly good or bad session; the reason fits", "4.0.0-beta.46", "world.blocks");
		c(m, "mining.breakcheck", "Client-side breaking check", "Mine in CH: Feature Health > Block counting, Broken by the server grows", "4.0.0-beta.31", "world.blocks");
		c(m, "mining.sellas", "Sells as, Rough and Flawed left out", "Profit Tracker > selling methods: pick what Ruby sells as", "3.59.0");
		c(m, "mining.cooldown", "Ability cooldown", "Use your drill ability: the cooldown card counts down", "2.22.0", "chat.ability.used", "chat.ability.ready");
		c(m, "mining.ability", "Ability usage", "Turn on the Ability Usage card in the HUD editor and mine", "2.18.0", "chat.ability.used");
		c(m, "mining.fuel", "Low drill fuel notice", "Mine with a drill low on fuel: one notice", "2.22.0", "bar.fuel");
		c(m, "mining.breakticks", "Break Ticks from your stats", "Hold your drill 4 s, open Break Ticks: speed matches the tab Stats", "3.2.0", "tab.stats", "item.flowstate");
		c(m, "mining.hotm", "HotM perks in Break Ticks", "Open /hotm, then Break Ticks: Professional and Strong Arm read", "3.2.0", "menu.hotm");
		c(m, "mining.gemvalue", "Gem value per block", "Break Ticks: Gem value per block; Gemstone Fortune matches your stats", "4.0.0-beta.8", "tab.stats");
		c(m, "mining.whattomine", "What to Mine", "What to Mine ranks what you have mined by coins per hour", "4.0.0-beta.8");
		c(m, "mining.coleweight", "Coleweight", "/skycompanion cw: official Coleweight and CW/hr this session", "2.15.0", "web.coleweight", "tab.powder");
		c(m, "mining.fiesta", "Mining Fiesta analyzer", "During a Fiesta: /skycompanion fiesta says it is on", "2.10.0", "tab.mayor");
		c(m, "mining.skymall", "Sky Mall log", "Open /hotm: today's Sky Mall buff shows in the event log", "3.6.0", "menu.skymall", "chat.skymall.day");
		c(m, "mining.events", "Mining event log", "Be in a lobby during a mining event: it's in the recap", "3.6.0", "chat.events", "sidebar.nearby");
		c(m, "mining.chests", "Treasure chest loot", "Open a treasure chest: Treasure Chests card and page", "3.5.0", "chat.chest");
		c(m, "mining.compactprocs", "Compact procs", "Mine with Compact: Mining Tools counts the procs", "3.0.0", "chat.compact");
		c(m, "mining.forge", "Forge Ledger", "Start and collect a forge: it shows in Forge Ledger", "3.25.0", "tab.forge", "menu.quickforge");
		c(m, "mining.whattoforge", "What to Forge", "What to Forge ranks recipes by profit per slot-hour", "3.25.0");
		c(m, "mining.routes", "Route waypoints", "Routes: make a route and add blocks; boxes and a line show", "3.4.0");
		c(m, "mining.coach", "Session coach", "Finish a mining session: tips under the recap in History", "3.26.0");
		c(m, "mining.progression", "Progression guide", "Open your pets menu and /hotm: Progression shows what you have", "3.58.0", "menu.progression", "tab.progression");
		c(m, "mining.upgrades", "Upgrade calculator", "Upgrades: price an upgrade and see the coins per hour it adds", "2.19.0", "web.auctions");
		c(m, "mining.filet", "Filet O' Fortune warning", "Mine without Filet: a warning; with it: a countdown", "3.11.0", "footer.filet", "menu.effects");
		c(m, "mining.wisp", "Will-o'-wisp range sphere", "Turn it on in Settings > General, place your wisp: a sphere", "4.0.0-beta.22", "world.wisp");

		Activity f = Activity.FISHING;
		c(f, "fishing.tracker", "Fishing tracker", "Fish up sea creatures: the Fishing card counts them per hour", "2.23.0", "chat.fish.creature");
		c(f, "fishing.creatures", "New sea creatures", "Fish in the Hub, Bayou or Galatea: each catch adds one on the Fishing card", "4.0.0-beta.40", "chat.fish.creature");
		c(f, "fishing.treasure", "Fishing treasure", "Fish up treasure: it counts on the Fishing card", "2.23.0", "chat.fish.treasure");
		c(f, "fishing.trophy", "Trophy Fish page", "Open Odger's Trophy Fish menu, then the Trophy Fish page", "3.8.0", "menu.trophy", "chat.fish.trophy");
		c(f, "fishing.luck", "Fishing luck", "Fishing Luck: creatures since your last rare one, against your average", "3.8.0", "chat.fish.creature");
		c(f, "fishing.hubchallenge", "Hub Fishing Challenge", "Talk to Angler Marvin in the Hub, then Fishing Luck shows the same progress", "4.0.0-beta.37", "menu.hubfishing");

		Activity fo = Activity.FORAGING;
		c(fo, "foraging.tracker", "Foraging tracker", "Fell trees on Galatea: Foraging card with logs per hour and trees", "3.14.0", "chat.forage.gift", "world.blocks");
		c(fo, "foraging.bonus", "Tree bonus drops", "Get a bonus after a tree gift: it counts on the Foraging card", "3.14.0", "chat.forage.extra");

		Activity s = Activity.SLAYER;
		c(s, "slayer.tracker", "Slayer tracker", "Do a slayer quest: Slayer card with bosses per hour and kill time", "3.36.0", "chat.slayer.start", "chat.slayer.slain", "sidebar.slayer");
		c(s, "slayer.rng", "RNG meter", "Open a slayer's RNG Meter menu, finish a quest: % and time left", "3.36.0", "menu.slayer.rng", "chat.slayer.rng");
		c(s, "slayer.level", "Slayer XP to next level", "Finish a quest: XP to next level on Slayer Analytics", "3.36.0", "chat.slayer.level");
		c(s, "slayer.drops", "Slayer drops in profit", "Get a slayer drop, pets included: it is valued in profit", "4.0.0-beta.40", "chat.slayer.drop");
		c(s, "slayer.sven", "Sven tier V", "Do a Sven tier V quest: the Slayer card says Sven Packmaster V, cost 100k", "4.0.0-beta.40", "sidebar.slayer");
		c(s, "slayer.fragments", "Slayer Fragments log", "Get a fragment from a miniboss: it is counted on Slayer Analytics", "4.0.0-beta.41", "chat.slayer.fragment");

		Activity d = Activity.DUNGEONS;
		c(d, "dungeons.runs", "Dungeon run log", "Finish a run: Dungeon Runs shows floor, score and time", "3.37.0", "chat.dungeon.start", "chat.dungeon.score", "sidebar.dungeon.floor");
		c(d, "dungeons.chests", "Dungeon chests", "Buy a reward chest: its loot and cost go on the run", "3.37.0", "menu.dungeon.chest", "menu.dungeon.buy");
		c(d, "dungeons.croesus", "Croesus claims", "Open a run at Croesus: it is matched to its run", "3.37.0", "menu.dungeon.croesus");

		Activity di = Activity.DIANA;
		c(di, "diana.tracker", "Diana tracker", "Dig burrows: Diana card with burrows per hour, one per burrow", "3.66.0", "chat.diana.burrow");
		c(di, "diana.treasure", "Burrow coins and treasure", "Dig a treasure burrow: coins and items counted", "3.50.0", "chat.diana.treasure");
		c(di, "diana.mobs", "Mobs since Inquisitor", "Dig out creatures: the Diana card counts them", "3.50.0", "chat.diana.mob");
		c(di, "diana.shards", "Diana shards", "Charm a shard from a creature: it shows on the Diana pages", "3.70.0", "chat.diana.shard");
		c(di, "diana.drops", "Diana drops in profit", "Get a Chimera book or a relic: it is valued in profit", "4.0.0-beta.15", "chat.diana.drop");

		ALL = Collections.unmodifiableList(new ArrayList<>(BY_ID.values()));
	}

	public static Check get(String id) {
		return BY_ID.get(id);
	}

	public static boolean known(String id) {
		return BY_ID.containsKey(id);
	}

	/** How far a check's readers got in real play. */
	public enum Ready {
		/** No reader needed: check it by looking. */
		NO_READER,
		/** Every reader it needs has matched real text. */
		SEEN,
		/** Some of its readers matched. */
		PARTLY,
		/** None of its readers matched yet: needs the activity first. */
		NOT_SEEN
	}

	/** Readiness from which readers matched ({@code seen} answers per reader id). */
	public static Ready ready(Check c, java.util.function.Predicate<String> seen) {
		if (c.readers().isEmpty()) return Ready.NO_READER;
		int n = 0;
		for (String r : c.readers()) if (seen.test(r)) n++;
		return n == c.readers().size() ? Ready.SEEN : n == 0 ? Ready.NOT_SEEN : Ready.PARTLY;
	}

	/** Number of its readers that matched. */
	public static int seenCount(Check c, java.util.function.Predicate<String> seen) {
		int n = 0;
		for (String r : c.readers()) if (seen.test(r)) n++;
		return n;
	}

	/** One check as the page shows it: where it stands, its answer (null if none) and its readers. */
	public record Line(Check check, CheckBook.Status status, CheckBook.Entry answer, Ready ready, int seenReaders) {}

	/**
	 * The checks in page order: general first, then each skill in {@link Activity} order; inside each,
	 * changed since answered, then open ones whose readers matched, need no reader, partly matched,
	 * never matched; then Broken, Works, Skipped. Catalog order breaks ties.
	 */
	public static List<Line> lines(List<Check> checks, CheckBook book, java.util.function.Predicate<String> seen) {
		return lines(checks, book, seen, null, 0);
	}

	/**
	 * Same, with the check {@code keepPlace} (the one just answered) sorted by {@code keepRank}, the
	 * {@link #rank} it had before the answer, so it stays where it was instead of jumping away.
	 */
	public static List<Line> lines(List<Check> checks, CheckBook book, java.util.function.Predicate<String> seen, String keepPlace, int keepRank) {
		List<Line> out = new ArrayList<>();
		for (Check c : checks) {
			CheckBook.Entry a = book.get(c.id());
			out.add(new Line(c, CheckBook.status(c.since(), a), a, ready(c, seen), seenCount(c, seen)));
		}
		// List.sort is stable, so catalog order stays within equal keys.
		out.sort(java.util.Comparator.<Line>comparingInt(l -> l.check().activity() == null ? -1 : l.check().activity().ordinal())
				.thenComparingInt(l -> l.check().id().equals(keepPlace) ? keepRank : rank(l)));
		return out;
	}

	/** Sort key inside a section; see {@link #lines(List, CheckBook, java.util.function.Predicate)}. */
	public static int rank(Line l) {
		return switch (l.status()) {
			case CHANGED -> 0;
			case OPEN -> switch (l.ready()) {
				case SEEN -> 1;
				case NO_READER -> 2;
				case PARTLY -> 3;
				case NOT_SEEN -> 4;
			};
			case BROKEN -> 5;
			case WORKS -> 6;
			case SKIPPED -> 7;
		};
	}

	/** {to check, works, broken, skipped}. A check changed since its answer counts as to check. */
	public static int[] counts(List<Line> lines) {
		int[] c = new int[4];
		for (Line l : lines) {
			switch (l.status()) {
				case OPEN, CHANGED -> c[0]++;
				case WORKS -> c[1]++;
				case BROKEN -> c[2]++;
				case SKIPPED -> c[3]++;
			}
		}
		return c;
	}
}
