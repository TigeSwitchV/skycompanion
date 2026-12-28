package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.hud.HudElement;
import dev.tige.coaltracker.routes.Route;
import dev.tige.coaltracker.routes.Waypoint;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.economy.PriceHistory;
import dev.tige.coaltracker.storage.Exporter;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;

import static dev.tige.coaltracker.gui.CombatPages.*;
import static dev.tige.coaltracker.gui.ForgePages.*;
import static dev.tige.coaltracker.gui.GoalPages.*;
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.ProfitPages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/**
 * Builds the rows of each dashboard page from the shared tracker, prices and settings.
 * Nothing here tracks or calculates on its own, and nothing touches game classes, so the
 * pages can be checked in unit tests.
 */
public final class Pages {
	Pages() {}

	/** Sidebar sections by skill (3.12.0, Tige's request of 2026-11-26; were Tracking / Insights / Tools / You). */
	public enum Group {
		/** HUD elements that belong to no skill ("General HUD elements" in Settings); no page uses it since 3.64.0. */
		GENERAL("General"),
		// Sidebar sections that always show, whatever skill is picked (dashboard reorganization, 4.0.0-beta.18,
		// Tige's pick of option A on 2026-12-13; were Live / History / Money / Inventory / You / Tools / System).
		NOW("Now"), HISTORY("History"), ITEMS("Items & Money"), ME("Me & Settings"),
		// One section per skill, named like its Activity (the skill switch saves that name in Config.menuSkill).
		MINING(dev.tige.coaltracker.data.Activity.MINING), FISHING(dev.tige.coaltracker.data.Activity.FISHING), FORAGING(dev.tige.coaltracker.data.Activity.FORAGING), SLAYER(dev.tige.coaltracker.data.Activity.SLAYER),
		DUNGEONS(dev.tige.coaltracker.data.Activity.DUNGEONS), DIANA(dev.tige.coaltracker.data.Activity.DIANA),
		/** The Forge (3.25.0). Its pages sit in the Mining section since 4.0.0-beta.18; kept for the first-run setup, which hides it with Mining. */
		FORGE("Forge");

		public final String title;
		/** A skill's own section, shown only under All or that skill. */
		public final boolean skill;
		/** The skill of a skill section (CH1); null for every other section. */
		public final dev.tige.coaltracker.data.Activity activity;

		Group(String title) {
			this.title = title;
			this.skill = false;
			this.activity = null;
		}

		Group(dev.tige.coaltracker.data.Activity activity) {
			this.title = activity.label;
			this.skill = true;
			this.activity = activity;
		}

		/** The sidebar section of a skill. */
		public static Group of(dev.tige.coaltracker.data.Activity a) {
			for (Group g : values()) if (g.activity == a) return g;
			throw new IllegalStateException("No sidebar section for " + a); // SkillTableTest catches this at build time
		}
	}

	/** Pages in sidebar order: each section's pages together. Pages in {@link #MERGED} keep their builders but are reached through History / Analytics. */
	public enum Page {
		HOME("Home", Group.NOW, "Your cards at a glance. Drag to move, click to open, × to remove."),
		WHAT_NOW("What Now", Group.NOW, "What is waiting for you, then your best skill for the time you have."),
		OVERVIEW("Overview", Group.NOW, "Live numbers for this session or your lifetime."),
		PROFIT("Profit Tracker", Group.NOW, "Coins and profit of the skill picked in the sidebar; every skill under All."),
		COLLECTION("Collection", Group.NOW, "What the skill picked in the sidebar collected, by item."),
		GOALS("Goals", Group.NOW, "Targets and when you will reach them, for the skill picked."),
		HISTORY("History", Group.HISTORY, "Saved sessions of the skill picked at the top of the sidebar; every skill side by side under All."),
		ANALYTICS("Analytics", Group.HISTORY, "Rates and comparisons for the skill picked at the top of the sidebar; which skill pays best under All."),
		RARE_DROPS("Rare Drops", Group.HISTORY, "Every rare drop from every skill: value, Magic Find and how long since the last one."),
		AFFORD("Hours to Afford", Group.ITEMS, "Hours of each skill to buy what you want, after your purse."),
		CRAFT_PROFIT("Craft Profit", Group.ITEMS, "Crafts and NPC shop trades ranked by profit, or what you can make from your own stock."),
		STORAGE("Storage", Group.ITEMS, "Your storage as you last saw it. Search finds an item."),
		SACKS("Sacks", Group.ITEMS, "What your sacks are worth, from the last time you opened each one."),
		ACCESSORIES("Accessories", Group.ITEMS, "Accessories you are missing, with prices and how to get them."),
		MINIONS("Minions", Group.ITEMS, "Every minion you opened: coins per day, fuel and when each one fills up."),
		ITEM_LIST("Item List", Group.ITEMS, "Every SkyBlock item with recipes, uses and prices, beside your menus."),
		ACCOUNT("Account", Group.ME, "Your Minecraft account and SkyBlock profile."),
		PETS("Pets", Group.ME, "Your pet's XP per hour and time to max, how long each pet was out, and every level-up."),
		DAILIES("Dailies", Group.NOW, "Daily tasks: commissions, forge, faction quests, experiments."),
		CALENDAR("Calendar", Group.NOW, "Upcoming SkyBlock events and your chat reminders for each."),
		BUFFS("Buffs & Alerts", Group.NOW, "Booster Cookie, God Potion and Filet timers, and your price alerts."),
		MINE_NOW("What to Mine", Group.MINING, "Everything you have mined, ranked by what it would pay per hour at today's prices."),
		PROGRESSION("Progression", Group.MINING, "The best loadout for each stage of the game, what you have and what is still missing."),
		CHESTS("Treasure Chests", Group.MINING, "Chests opened this session: powder, items and what they are worth."),
		UPGRADES("Upgrades", Group.MINING, "What an upgrade would earn you."),
		BREAK_TICKS("Break Ticks", Group.MINING, "Ticks to break each block at your speed."),
		ROUTES("Routes", Group.MINING, "Waypoints and routes."),
		UTILITIES("Mining Tools", Group.MINING, "Pickaxe ability, drill fuel, forge and mining notices."),
		MINING_SETTINGS("Mining Settings", Group.MINING, "Where mining is tracked, the idle pause and the efficiency analyzer."),
		TROPHY_FISH("Trophy Fish", Group.FISHING, "Every trophy fish and tier you have or still need."),
		FISHING_LUCK("Fishing Luck", Group.FISHING, "Rare sea creatures and drops against your own average, and the Hub Fishing Challenge."),
		DUNGEON_RUNS("Dungeon Runs", Group.DUNGEONS, "Every dungeon run: floor, score, time, chests bought and profit."),
		FORGE_LEDGER("Forge Ledger", Group.MINING, "Your forge slots and every forge you collected, with cost, value and profit."),
		WHAT_TO_FORGE("What to Forge", Group.MINING, "Every forge recipe ranked by profit per slot-hour at today's prices."),
		WRONG_GEAR("Wrong Gear", Group.ME, "A warning when your armor, pet, equipment or tool belongs to another skill."),
		SPOTIFY("Spotify", Group.ME, "The song playing on your Spotify, as a card on your screen."),
		SETTINGS("Settings", Group.ME, "Changes save right away. " + SettingHelp.HINT),
		HEALTH("Feature Health", Group.ME, "Which readers have seen real Hypixel text, and any that failed."),
		// Check list (QA2, 4.0.0-beta.32): features not yet confirmed in game, answered Works / Broken / Skip.
		CHECKS("Check list", Group.ME, "Features not yet confirmed in game, how to check each, and your answers."),
		// Rules page for friends (RL3, 4.0.0-beta.19): CLAUDE.md's "Never build" in plain words.
		RULES("What it never does", Group.ME, "The mod's rules in plain words, and what it contacts online."),
		BACKUPS("Backups", Group.ME, "Daily backups of your saves, restoring one, and the settings file for your other PC."),
		/** First-run setup (UX1, 3.111.0): never in the sidebar; opened on the first dashboard open, from Settings > General and /skycompanion setup. */
		SETUP("First-run setup", Group.ME, "Skills you play, your HUD and prices. All of it can be changed later."),
		// Reached through History / Analytics since 3.64.0 (audit U2); kept so their builders, links and tests stay.
		ACCOUNT_HISTORY("Account History", Group.HISTORY, "Every skill side by side. Each skill's rates only use its own sessions."),
		COMPARE("Compare Skills", Group.HISTORY, "Which skill pays best this week, month, year or all time."),
		MINING_HISTORY("Mining History", Group.MINING, "Every saved mining session."),
		MINING_ANALYTICS("Mining Analytics", Group.MINING, "Mining rates over time and how your sessions compare."),
		FISHING_HISTORY("Fishing History", Group.FISHING, "Every saved fishing session."),
		FISHING_ANALYTICS("Fishing Analytics", Group.FISHING, "Fishing rates and how your fishing sessions compare. Mining never counts here."),
		FORAGING_HISTORY("Foraging History", Group.FORAGING, "Every saved foraging session."),
		FORAGING_ANALYTICS("Foraging Analytics", Group.FORAGING, "Foraging rates and trees. Other skills never count here."),
		SLAYER_HISTORY("Slayer History", Group.SLAYER, "Every saved slayer session."),
		SLAYER_ANALYTICS("Slayer Analytics", Group.SLAYER, "Bosses per hour, profit per boss, RNG meter and slayer levels."),
		DUNGEON_HISTORY("Dungeon History", Group.DUNGEONS, "Every saved dungeon session."),
		DUNGEON_ANALYTICS("Dungeon Analytics", Group.DUNGEONS, "Runs per hour, profit per run and per floor numbers."),
		DIANA_HISTORY("Diana History", Group.DIANA, "Every saved Diana (Mythological Ritual) session."),
		DIANA_ANALYTICS("Diana Analytics", Group.DIANA, "Profit per hour, burrows, mythological creatures and drops.");

		public final String title;
		public final Group group;
		public final String description;

		Page(String title, Group group, String description) {
			this.title = title;
			this.group = group;
			this.description = description;
		}
	}

	/** Pages shown inside History / Analytics instead of in the sidebar (audit U2). */
	public static final java.util.Set<Page> MERGED = merged();

	private static java.util.Set<Page> merged() {
		java.util.Set<Page> m = java.util.EnumSet.of(Page.ACCOUNT_HISTORY, Page.COMPARE);
		for (dev.tige.coaltracker.data.Activity a : dev.tige.coaltracker.data.Activity.values()) {
			m.add(historyOf(a));
			m.add(analyticsOf(a));
		}
		return java.util.Collections.unmodifiableSet(m);
	}

	/** A skill's own History page (shown inside History when that skill is picked). */
	public static Page historyOf(dev.tige.coaltracker.data.Activity a) {
		return switch (a) {
			case MINING -> Page.MINING_HISTORY;
			case FISHING -> Page.FISHING_HISTORY;
			case FORAGING -> Page.FORAGING_HISTORY;
			case SLAYER -> Page.SLAYER_HISTORY;
			case DUNGEONS -> Page.DUNGEON_HISTORY;
			case DIANA -> Page.DIANA_HISTORY;
		};
	}

	/** A skill's own Analytics page. */
	public static Page analyticsOf(dev.tige.coaltracker.data.Activity a) {
		return switch (a) {
			case MINING -> Page.MINING_ANALYTICS;
			case FISHING -> Page.FISHING_ANALYTICS;
			case FORAGING -> Page.FORAGING_ANALYTICS;
			case SLAYER -> Page.SLAYER_ANALYTICS;
			case DUNGEONS -> Page.DUNGEON_ANALYTICS;
			case DIANA -> Page.DIANA_ANALYTICS;
		};
	}

	/** The skill whose own History page this is, or null. */
	static dev.tige.coaltracker.data.Activity historySkill(Page p) {
		for (dev.tige.coaltracker.data.Activity a : dev.tige.coaltracker.data.Activity.values()) if (historyOf(a) == p) return a;
		return null;
	}

	/** The page History (or Analytics) shows for the skill picked in the sidebar. */
	public static Page resolved(Page p) {
		Group f = skillFilter();
		if (p == Page.HISTORY) {
			if (f == null) return Page.ACCOUNT_HISTORY;
			return historyOf(f.activity);
		}
		if (p == Page.ANALYTICS) {
			if (f == null) return Page.COMPARE;
			return analyticsOf(f.activity);
		}
		return p;
	}

	/** The sidebar page a merged page lives under (for highlighting and links). */
	public static Page sidebarPage(Page p) {
		if (p == Page.OVERVIEW) return Page.PROFIT;
		if (!MERGED.contains(p) || visible(p)) return p;
		return p == Page.COMPARE || p.name().endsWith("_ANALYTICS") ? Page.ANALYTICS : Page.HISTORY;
	}

	/** The skill picked with the switch at the top of the sidebar; null = all skills (3.12.0). */
	public static Group skillFilter() {
		String s = Mod.cfg.menuSkill;
		if (s == null) return null;
		for (Group g : Group.values()) if (g.skill && g.name().equalsIgnoreCase(s)) return hiddenSkill(g) ? null : g;
		return null;
	}

	/** True for a skill the player hid in the first-run setup (UX1, 3.111.0); the Forge counts as Mining. */
	public static boolean hiddenSkill(Group g) {
		return Mod.cfg != null && dev.tige.coaltracker.setup.FirstRun.hidden(Mod.cfg.hiddenSkills, g);
	}

	/** General pages always show; a skill's pages show under All or that skill. */
	public static boolean visible(Page p) {
		Group f = skillFilter();
		// Overview was folded into the Profit Tracker (3.77.0, Tige's pick of 2026-12-06).
		if (p == Page.OVERVIEW) return false;
		// Their settings moved into the Settings tabs (3.78.0): Mining Settings to Tracking, Spotify to Connections.
		if (p == Page.MINING_SETTINGS || p == Page.SPOTIFY) return false;
		// The setup is opened on its own, never from the sidebar (UX1, 3.111.0).
		if (p == Page.SETUP) return false;
		// Skills the player said they do not play (first-run setup): their pages are hidden, and the Forge with Mining.
		if (hiddenSkill(p.group)) return false;
		// With one skill picked, its own History and Analytics sit in its section (3.77.0), so every skill
		// shows pages of its own; the shared History / Analytics entries then step aside.
		if (MERGED.contains(p)) return f != null && p.group == f;
		if ((p == Page.HISTORY || p == Page.ANALYTICS) && f != null) return false;
		return !p.group.skill || f == null || p.group == f;
	}

	/** Sidebar sections that always show, in order around the skill sections (4.0.0-beta.18). */
	private static final Group[] BEFORE_SKILLS = {Group.NOW}, AFTER_SKILLS = {Group.HISTORY, Group.ITEMS, Group.ME};

	/**
	 * Sidebar order (4.0.0-beta.18, Tige's pick of option A): Now, then the skill sections (only the picked
	 * skill's, its History and Analytics first, so the switch visibly changes the top of the list), then
	 * History, Items and Money, and Me and Settings.
	 */
	public static List<Page> visiblePages() {
		Group f = skillFilter();
		List<Page> out = new ArrayList<>();
		for (Group g : BEFORE_SKILLS) addGroup(out, g);
		if (f != null) {
			for (Page p : Page.values()) if (p.group == f && MERGED.contains(p) && visible(p)) out.add(p);
			for (Page p : Page.values()) if (p.group == f && !MERGED.contains(p) && visible(p)) out.add(p);
		} else {
			for (Group g : Group.values()) if (g.skill) addGroup(out, g);
		}
		for (Group g : AFTER_SKILLS) addGroup(out, g);
		return out;
	}

	private static void addGroup(List<Page> out, Group g) {
		for (Page p : Page.values()) if (p.group == g && visible(p)) out.add(p);
	}

	/** One sidebar row: the section it is listed under and its page. A pinned or recent page also keeps its own row. */
	public record NavEntry(String section, Page page) {}

	/** Most pages that can be pinned, and recent pages kept and shown (DR3, DR4). */
	public static final int MAX_PINS = 12, RECENT_KEPT = 6, RECENT_SHOWN = 3;

	/** Every sidebar row in order: Pinned, then Recent, then the sections of {@link #visiblePages()}. */
	public static List<NavEntry> navEntries() {
		List<NavEntry> out = new ArrayList<>();
		List<Page> shown = visiblePages();
		List<Page> pinned = pinnedPages(shown);
		for (Page p : pinned) out.add(new NavEntry("Pinned", p));
		if (Mod.cfg.sidebarRecent) {
			int n = 0;
			for (String name : Mod.cfg.recentPages) {
				Page p = pageNamed(name);
				if (p == null || !shown.contains(p) || pinned.contains(p) || n >= RECENT_SHOWN) continue;
				out.add(new NavEntry("Recent", p));
				n++;
			}
		}
		for (Page p : shown) out.add(new NavEntry(p.group.title, p));
		return out;
	}

	/** Pinned pages that the sidebar shows right now, in the order they were pinned. */
	static List<Page> pinnedPages(List<Page> shown) {
		List<Page> out = new ArrayList<>();
		for (String name : Mod.cfg.pinnedPages) {
			Page p = pageNamed(name);
			if (p != null && shown.contains(p) && !out.contains(p)) out.add(p);
		}
		return out;
	}

	static Page pageNamed(String name) {
		if (name == null) return null;
		try {
			return Page.valueOf(name);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public static boolean pinned(Page p) {
		return Mod.cfg.pinnedPages.contains(p.name());
	}

	/** Right-click on a sidebar page: pins it, or unpins it when it is pinned (DR3). */
	public static void togglePin(Page p) {
		if (p == null || p == Page.SETUP) return;
		if (!Mod.cfg.pinnedPages.remove(p.name()) && Mod.cfg.pinnedPages.size() < MAX_PINS) Mod.cfg.pinnedPages.add(p.name());
	}

	/** Puts a page that was just opened at the front of the recent list (DR4). */
	public static void noteRecent(Page p) {
		if (p == null || p == Page.SETUP) return;
		p = sidebarPage(p);
		Mod.cfg.recentPages.remove(p.name());
		Mod.cfg.recentPages.add(0, p.name());
		while (Mod.cfg.recentPages.size() > RECENT_KEPT) Mod.cfg.recentPages.remove(Mod.cfg.recentPages.size() - 1);
	}

	/** The first sidebar page whose name contains what was typed in the search box (Enter opens it), or null. */
	public static Page firstPageMatch(String q) {
		String needle = q == null ? "" : q.trim().toLowerCase(java.util.Locale.ROOT);
		if (needle.isEmpty()) return null;
		Page contains = null;
		for (Page p : visiblePages()) {
			String t = p.title.toLowerCase(java.util.Locale.ROOT);
			if (t.startsWith(needle)) return p;
			if (contains == null && t.contains(needle)) contains = p;
		}
		return contains;
	}

	/** The page to stay on after the skill switch changes: History and Analytics follow the skill; a hidden page goes to the Profit Tracker. */
	public static Page afterSkillChange(Page p) {
		boolean hist = p == Page.HISTORY || p == Page.ACCOUNT_HISTORY || p.name().endsWith("_HISTORY");
		boolean ana = p == Page.ANALYTICS || p == Page.COMPARE || p.name().endsWith("_ANALYTICS");
		if (hist || ana) {
			Page r = resolved(hist ? Page.HISTORY : Page.ANALYTICS);
			return visible(r) ? r : sidebarPage(r);
		}
		return visible(p) ? p : Page.PROFIT;
	}

	/** Which skill a HUD element belongs to, for grouping its switches in Settings. */
	public static Group hudSkill(String id) {
		return switch (id) {
			case "stats", "utilities", "efficiency", "coleweight", "ability", "chests", "cooldown" -> Group.MINING;
			case "luck" -> Group.FISHING;
			default -> {
				// A skill's own card has the skill's key as its id (CH1).
				dev.tige.coaltracker.data.Activity a = dev.tige.coaltracker.data.Activity.find(id);
				yield a != null ? Group.of(a) : Group.GENERAL;
			}
		};
	}

	/** Things a page asks the screen to do, since pages cannot open screens themselves. */
	public interface Actions {
		void openHudEditor();

		/** The logged-in Minecraft account's name, or null. */
		default String accountName() { return null; }

		/** The logged-in Minecraft account's UUID, or null. */
		default String accountUuid() { return null; }

		/** The font or HUD style changed: redo layout and HUD text. */
		default void lookChanged() {}

		/** Opens the coordinate form (3.4.0); name null = no name box. */
		default void editCoords(String heading, String name, int[] xyz, CoordsEditScreen.Save save) {}

		/** Opens a one-number form (3.30.0); the number is passed on Done. */
		default void editNumber(String heading, String label, int value, java.util.function.IntConsumer save) {}

		/** Opens the custom accent colour form (V1, 3.43.0); the RGB colour is passed on Done. */
		default void editColour(int rgb, java.util.function.IntConsumer save) {}

		/** Opens the stand-alone item list (3.21.0). */
		default void openItemList() {}

		/** The text in the search box (3.20.0: the Storage page searches items with it). */
		default String query() { return ""; }

		/** Empties the search box (3.41.0: after adding to Hours to Afford). */
		default void clearQuery() {}

		/** Opens a page (3.78.0: the "Settings for this" buttons). */
		default void openPage(Page p) {}
	}

	/** Development only: rows the preview client shows instead of a page (3.45.0, never set in a normal game). */
	public static List<Row> previewRows;

	/** The dashboard building the page, for the "Settings for this" buttons (3.78.0). */
	static Actions lastActions;

	public static List<Row> build(Page page, Actions actions) {
		lastActions = actions;
		if (previewRows != null) return previewRows;
		List<Row> rows = buildRows(page, actions);
		dev.tige.coaltracker.data.Activity lo = historySkill(page);
		if (lo == null) return rows;
		// Loadout awareness (3.84.0): every skill's history ends with coins/hr per loadout.
		List<Row> out = new ArrayList<>(rows);
		// Rates by mayor (A19): mining shows it above its session list instead.
		if (lo != dev.tige.coaltracker.data.Activity.MINING) out.addAll(MayorRows.block(lo, null));
		out.addAll(HistoryPages.loadoutBlock(lo));
		return out;
	}

	private static List<Row> buildRows(Page page, Actions actions) {
		return switch (page) {
			case HOME -> home(System.currentTimeMillis());
			case WHAT_NOW -> WhatNowPages.page(System.currentTimeMillis());
			case OVERVIEW -> overview();
			case PROFIT -> profit();
			case COLLECTION -> collection();
			case CHESTS -> chests();
			case TROPHY_FISH -> trophyFish(System.currentTimeMillis());
			case FISHING_LUCK -> fishingLuck(System.currentTimeMillis());
			case MINING_ANALYTICS -> analytics(System.currentTimeMillis());
			case ANALYTICS, HISTORY -> build(resolved(page), actions);
			case MINE_NOW -> mineNow(System.currentTimeMillis());
			case PROGRESSION -> progression(actions, System.currentTimeMillis());
			case MINING_HISTORY -> history();
			case GOALS -> goals();
			case AFFORD -> afford(actions);
			case DAILIES -> dailies(System.currentTimeMillis());
			case CALENDAR -> calendar(System.currentTimeMillis());
			case BREAK_TICKS -> breakTicks(System.currentTimeMillis());
			case ROUTES -> routes(actions);
			case UTILITIES -> utilities(System.currentTimeMillis());
			case BUFFS -> buffs(System.currentTimeMillis());
			case PETS -> pets(System.currentTimeMillis());
			case RARE_DROPS -> rareDrops(System.currentTimeMillis());
			case WRONG_GEAR -> wrongGear();
			case HEALTH -> health();
			case CHECKS -> checkList();
			case RULES -> rules();
			case BACKUPS -> backups(System.currentTimeMillis());
			case ACCOUNT_HISTORY -> accountHistory();
			case COMPARE -> compare(System.currentTimeMillis(), java.time.ZoneId.systemDefault());
			case FISHING_HISTORY -> fishingHistory();
			case FISHING_ANALYTICS -> fishingAnalytics();
			case FORAGING_HISTORY -> foragingHistory();
			case FORAGING_ANALYTICS -> foragingAnalytics();
			case SLAYER_HISTORY -> slayerHistory();
			case SLAYER_ANALYTICS -> slayerAnalytics();
			case DUNGEON_RUNS -> dungeonRuns();
			case DUNGEON_HISTORY -> dungeonHistory();
			case DUNGEON_ANALYTICS -> dungeonAnalytics();
			case DIANA_HISTORY -> dianaHistory();
			case DIANA_ANALYTICS -> dianaAnalytics();
			case MINING_SETTINGS -> miningSettings();
			case UPGRADES -> upgrades(System.currentTimeMillis());
			case ACCOUNT -> account(actions, System.currentTimeMillis());
			case ACCESSORIES -> accessories(System.currentTimeMillis(), actions);
			case SACKS -> sacks(System.currentTimeMillis());
			case MINIONS -> minions(System.currentTimeMillis());
			case STORAGE -> storage(actions, System.currentTimeMillis());
			case ITEM_LIST -> itemList(actions);
			case CRAFT_PROFIT -> craftProfit(System.currentTimeMillis());
			case SPOTIFY -> spotify(actions);
			case SETTINGS -> settings(actions);
			case SETUP -> SetupPages.setup(actions);
			case FORGE_LEDGER -> forgeLedger(System.currentTimeMillis());
			case WHAT_TO_FORGE -> whatToForge(System.currentTimeMillis());
		};
	}

	/** Called when a page is opened: the history pages re-read the saved sessions in the background. */
	public static void opened(Page page) {
		if (page == Page.FORGE_LEDGER || page == Page.WHAT_TO_FORGE || page == Page.CRAFT_PROFIT) {
			long now = System.currentTimeMillis();
			dev.tige.coaltracker.itemlist.ItemList.refresh(false);
			if (!dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fresh(now)) dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.refresh(ok -> {});
		}
		if (page == Page.AFFORD) {
			dev.tige.coaltracker.itemlist.ItemList.refresh(false);
			if (!dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fresh(System.currentTimeMillis())) dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.refresh(ok -> {});
			if (Mod.sessionSink instanceof SessionStorage st) Mod.COMPARE.reload(st.dir(), false);
		}
		if (page == Page.ACCESSORIES) {
			long now = System.currentTimeMillis();
			dev.tige.coaltracker.accessories.Accessories.refreshIfStale(now);
			if (!dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fresh(now)) dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.refresh(ok -> {});
		}
		if ((page == Page.ANALYTICS || page == Page.HISTORY || page == Page.MINING_ANALYTICS || page == Page.MINING_HISTORY || page == Page.ACCOUNT_HISTORY || page == Page.FISHING_HISTORY || page == Page.FISHING_ANALYTICS || page == Page.FORAGING_HISTORY || page == Page.FORAGING_ANALYTICS || page == Page.SLAYER_HISTORY || page == Page.SLAYER_ANALYTICS || page == Page.DUNGEON_HISTORY || page == Page.DUNGEON_ANALYTICS || page == Page.DIANA_HISTORY || page == Page.DIANA_ANALYTICS || page == Page.GOALS || page == Page.PROFIT || page == Page.COLLECTION || page == Page.UPGRADES || page == Page.MINE_NOW || page == Page.WHAT_NOW || page == Page.HOME) && Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, false);
		if ((page == Page.COMPARE || page == Page.HOME || page == Page.ANALYTICS) && Mod.sessionSink instanceof SessionStorage st) Mod.COMPARE.reload(st.dir(), false);
	}

	public static String viewName() {
		return !Mod.cfg.showLifetime ? "Session" : Mod.lifetimeView() == Mod.TRACKER.profileLifetime ? "Profile lifetime" : "Lifetime";
	}

	/** One word on what the tracker is doing right now, and its colour. */
	public static Row.Card status() {
		if (!Mod.shouldRun()) return new Row.Card("Status", "Not in a tracked area", Theme.MUTED);
		if (Mod.TRACKER.stopped) return new Row.Card("Status", "Stopped", Theme.BAD);
		if (Mod.TRACKER.paused) return new Row.Card("Status", "Paused", Theme.BAD);
		if (Mod.TRACKER.isIdle(Mod.cfg)) return new Row.Card("Status", "Idle", Theme.MUTED);
		return new Row.Card("Status", "Tracking", Theme.GOOD);
	}

	/** Materials with anything collected, most valuable first (pinned ones always included). */
	static List<Material> shown(Stats st) {
		List<Material> list = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) if (m.pinned || st.units[m.index] > 0) list.add(m);
		list.sort(Comparator.comparingDouble((Material m) -> -st.coinsByMaterial[m.index]).thenComparingInt(m -> m.index));
		return list;
	}

	static String priceNote() {
		String warn = Mod.cfg.priceMode == PriceMode.NPC ? "" : Mod.PRICES.warning();
		return "Prices: " + Mod.priceLabel() + (Mod.cfg.priceMode == PriceMode.NPC ? "" : ", after " + trim(Mod.cfg.bazaarTaxPercent) + "% tax")
				+ (warn.isEmpty() ? "" : " (" + warn + ")");
	}

	static int priceNoteColor() {
		return Mod.cfg.priceMode != PriceMode.NPC && !Mod.PRICES.warning().isEmpty() ? Theme.BAD : Theme.MUTED;
	}

	static String trim(double v) {
		String s = String.format("%.2f", v);
		return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
	}

	static final int[] SLICE_COLORS = {0xFFFFB02E, 0xFF6FA8FF, 0xFF5BD68A, 0xFFE0605E, 0xFFB98CFF, 0xFF4FD6D6,
			0xFFF2E05A, 0xFFFF8FC8, 0xFF9AA4B2, 0xFFC98A4B};

	/** Pie slices get clearly different colours by rank, because many materials share a chat colour. */
	static int sliceColor(int rank) {
		return SLICE_COLORS[rank % SLICE_COLORS.length];
	}

	/**
	 * A button on a feature page that opens the Settings tab holding its settings (3.78.0): settings decide
	 * what the mod does and live in Settings; feature pages only keep controls for what they show.
	 */
	static Row.Buttons settingsLink(int tab, String what) {
		return new Row.Buttons(List.of(new Row.Button("Settings: " + what, () -> {
			SystemPages.settingsTab = tab;
			if (lastActions != null) lastActions.openPage(Page.SETTINGS);
		})));
	}

	/** The pie chart / bar graph switch shown on the Profit Tracker and Collection pages. */
	static Row.Dropdown chartSwitch() {
		return new Row.Dropdown("Show as", List.of("Pie chart", "Bar graph"), Mod.cfg.chartStyle == Config.ChartStyle.PIE ? 0 : 1, saving(i ->
				Mod.cfg.chartStyle = i == 0 ? Config.ChartStyle.PIE : Config.ChartStyle.BAR));
	}

	/** {@link #saving(Runnable)} for a drop-down choice. */
	static java.util.function.IntConsumer saving(java.util.function.IntConsumer choose) {
		return i -> saving(() -> choose.accept(i)).run();
	}

	/** Option labels of an enum, from a label function. */
	static <E extends Enum<E>> List<String> labels(E[] values, java.util.function.Function<E, String> label) {
		List<String> out = new ArrayList<>(values.length);
		for (E e : values) out.add(label.apply(e));
		return out;
	}

	// ---- Top drops and Misc --------------------------------------------------------------------

	static final int MISC_COLOR = 0xFF9AA4B2;

	/** The two drops earning the most (the same two the on-screen tracker names). */
	static List<Material> top(Stats st) {
		return dev.tige.coaltracker.hud.HudText.topDrops(st);
	}

	/** Every other drop with something collected: what "Misc" stands for. Biggest earner first. */
	static List<Material> misc(Stats st) {
		List<Material> top = top(st), list = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) if (st.units[m.index] > 0 && !top.contains(m)) list.add(m);
		list.sort(Comparator.comparingDouble((Material m) -> -st.coinsByMaterial[m.index]).thenComparingInt(m -> m.index));
		return list;
	}

	/** The switch that lists what is inside Misc, shown on the pages that group drops. */
	static Row.Toggle miscSwitch() {
		return new Row.Toggle("List the drops inside Misc", Mod.cfg.showMiscItems, saving(() -> Mod.cfg.showMiscItems = !Mod.cfg.showMiscItems));
	}

	static long units(Stats st, List<Material> list) {
		long n = 0;
		for (Material m : list) n += st.units[m.index];
		return n;
	}

	static double coins(Stats st, List<Material> list) {
		double c = 0;
		for (Material m : list) c += st.coinsByMaterial[m.index];
		return c;
	}

	// ---- Overview ------------------------------------------------------------------------------

	static List<Row> overview() {
		Stats st = stats();
		List<Row> rows = new ArrayList<>();
		long total = 0;
		for (long u : st.units) total += u;
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins per hour", TextUtil.fmt(st.perHour(st.coins)), Theme.ACCENT),
				new Row.Card("Coins", TextUtil.fmt(st.coins), Theme.ACCENT),
				new Row.Card("Items per hour", TextUtil.fmt(st.perHour(total)), Theme.TEXT),
				new Row.Card("Active time", TextUtil.time(st.activeMs), Theme.TEXT))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Materials"));
		float[] cols = {0.55f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Material", "Collected", "Per hour", "Coins"}, cols, true));
		List<Material> misc = misc(st);
		for (Material m : top(st)) rows.add(materialLine(st, m, "", cols));
		if (!misc.isEmpty()) {
			long n = units(st, misc);
			rows.add(new Row.Table(new String[]{"§7Misc (" + misc.size() + " drops)", TextUtil.fmt(n), TextUtil.fmt(st.perHour(n)),
					"§6" + TextUtil.fmt(coins(st, misc))}, cols, false));
			if (Mod.cfg.showMiscItems) for (Material m : misc) rows.add(materialLine(st, m, "  ", cols));
		}
		otherDropRows(rows, st, cols);
		rows.add(miscSwitch());
		if (!Mod.cfg.showLifetime && Mod.sessions != null && Mod.sessions.startedAt() > 0 && Mod.miningSession())
			eventRows(rows, dev.tige.coaltracker.events.MiningEvents.LOG.between(Mod.sessions.startedAt(), System.currentTimeMillis()), "Buffs and events this session");
		long unresolved = Mod.cfg.showLifetime ? 0 : Mod.TRACKER.unresolvedStashItems();
		if (unresolved > 0) {
			rows.add(new Row.Gap());
			rows.add(new Row.Note(TextUtil.fmt(unresolved) + " items went to your material stash and are not counted yet. Open /viewstash material to count them.", Theme.ACCENT));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Note(priceNote(), priceNoteColor()));
		return rows;
	}

	// ---- Analytics ----------------------------------------------------------------------------

	static String pct(double fraction) {
		return Math.round(fraction * 100) + "%";
	}

	/** Saved sessions other than the one running now, newest first. */
	static List<SessionSummary> past() {
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		List<SessionSummary> list = new ArrayList<>();
		for (SessionSummary s : Mod.HISTORY.miningSessions()) if (!s.id().equals(current)) list.add(s);
		return list;
	}

	/** Colours of the activity types on the dashboard, in ActivityType order. */
	static final int[] ACTIVITY_COLORS = {0xFF5BD68A, 0xFF6FA8FF, 0xFFFFB02E, 0xFFB98CFF, 0xFF9AA4B2, 0xFF4FD6D6, 0xFF5A5F6B};

	/** The efficiency analyzer's numbers for the current session (2.9.0). */
	static void efficiencyRows(List<Row> rows, long items, double coins) {
		var A = dev.tige.coaltracker.efficiency.ActivityType.values();
		var t = Mod.ACTIVITY;
		long now = dev.tige.coaltracker.efficiency.GameSignals.now();
		var e = dev.tige.coaltracker.efficiency.EfficiencyCalculator.of(t, now, items, coins);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Efficiency (this session)"));
		if (e.totalMs() <= 0) {
			rows.add(new Row.Note("Nothing tracked yet. The efficiency tracker starts when you break a block in a tracked area.", Theme.MUTED));
			return;
		}
		Double activePct = e.percent(A[0]);
		var mm = t.method.get();
		Double effPct = dev.tige.coaltracker.efficiency.EfficiencyCalculator.methodEfficiencyPercent(t.methodMs(mm), e.totalMs(), mm);
		Double blockPct = dev.tige.coaltracker.efficiency.EfficiencyCalculator.share(t.methodBlocks(mm), t.blocks());
		rows.add(new Row.Cards(List.of(
				new Row.Card("Efficiency", dev.tige.coaltracker.efficiency.EfficiencyText.pct(effPct), Theme.GOOD),
				new Row.Card("Uptime", dev.tige.coaltracker.efficiency.EfficiencyText.pct(activePct), Theme.TEXT),
				new Row.Card(mm.isGroup() ? mm.label + " blocks" : "Method", mm.isGroup() ? dev.tige.coaltracker.efficiency.EfficiencyText.pct(blockPct) : mm.label, Theme.TEXT),
				new Row.Card("Profit/active h", dev.tige.coaltracker.efficiency.EfficiencyText.num(e.profitPerActiveHour()), Theme.ACCENT))));
		rows.add(new Row.Note("Mining method: " + mm.label + ". Efficiency = share of tracked time spent breaking " + (mm == dev.tige.coaltracker.data.MiningMethod.MIXED ? "any method's" : mm.label.toLowerCase())
				+ " blocks (coal ore for Coal, gemstone blocks for Gemstones). Breaking them 100% of the time is 100%.", Theme.MUTED));
		double[] parts = new double[A.length];
		for (int i = 0; i < A.length; i++) parts[i] = (double) e.ms(A[i]) / e.totalMs();
		rows.add(new Row.Bar("Time split", dev.tige.coaltracker.efficiency.EfficiencyText.dur(e.totalMs()) + " tracked", parts, ACTIVITY_COLORS));
		float[] cols = {0.55f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Activity", "Time", "Share"}, cols, true));
		for (int i = 0; i < A.length; i++) {
			if (e.ms(A[i]) <= 0) continue;
			rows.add(new Row.Table(new String[]{A[i].label, dev.tige.coaltracker.efficiency.EfficiencyText.dur(e.ms(A[i])),
					dev.tige.coaltracker.efficiency.EfficiencyText.pct(e.percent(A[i]))}, cols, false));
		}
		rows.add(new Row.KeyValue("Blocks per active minute", dev.tige.coaltracker.efficiency.EfficiencyText.num(e.blocksPerActiveMinute())));
		rows.add(new Row.KeyValue("Classified", dev.tige.coaltracker.efficiency.EfficiencyText.pct(e.coveragePercent())));
		rows.add(new Row.KeyValue("Profit per total hour", dev.tige.coaltracker.efficiency.EfficiencyText.num(e.profitPerTotalHour())));
		rows.add(new Row.KeyValue("Mining bursts", e.burstCount() + ", longest " + dev.tige.coaltracker.efficiency.EfficiencyText.dur(e.longestBurstMs())
				+ ", average " + dev.tige.coaltracker.efficiency.EfficiencyText.dur(e.avgBurstMs())));
		rows.add(new Row.KeyValue("Not counted (outside the area or paused)", dev.tige.coaltracker.efficiency.EfficiencyText.dur(e.awayMs())));
		rows.add(new Row.Note("Tracked time only counts while you mine in a tracked area. Bar colours follow the table order.", Theme.MUTED));
	}

	/** "Fig 12, Helix 4" from a name -> count map, biggest first. */
	static String countList(java.util.Map<String, Long> m, int max) {
		List<java.util.Map.Entry<String, Long>> list = new ArrayList<>(m.entrySet());
		list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < Math.min(max, list.size()); i++) sb.append(i > 0 ? ", " : "").append(list.get(i).getKey()).append(" ").append(TextUtil.fmt(list.get(i).getValue()));
		if (list.size() > max) sb.append(" +").append(list.size() - max).append(" more");
		return sb.toString();
	}

	static java.util.Map<String, Long> jsonCounts(com.google.gson.JsonObject part, String key) {
		java.util.Map<String, Long> out = new java.util.LinkedHashMap<>();
		if (part == null || !part.has(key) || !part.get(key).isJsonObject()) return out;
		for (var e : part.getAsJsonObject(key).entrySet()) if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsLong());
		return out;
	}

	static List<Row> foragingHistory() {
		List<Row> rows = new ArrayList<>();
		List<SessionSummary> all = Mod.HISTORY.sessionsOf(FORAGE);
		rows.add(new Row.Buttons(List.of(new Row.Button("Reload", () -> {
			if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, true);
		}))));
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No saved foraging sessions yet. A session starts with the first log you break on Galatea or in Torrhus Canyon and is saved after "
					+ Mod.cfg.foragingEndMinutes + " minutes without breaking one, or when you disconnect or quit." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		float[] cols = {0.32f, 0.52f, 0.72f, 1f};
		rows.add(new Row.Table(new String[]{"Started", "Foraging time", "Coins", "Coins/hr", "Trees/hr"}, cols, true));
		SessionSummary selected = null;
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		for (SessionSummary s : all) {
			boolean isSelected = s.id().equals(selectedSession);
			if (isSelected) selected = s;
			rows.add(new Row.Pick(new String[]{s.when() + OddRows.mark(s) + (s.id().equals(current) ? " §a(now)" : ""), TextUtil.time(s.activeMs()), "§6" + TextUtil.fmt(s.coins()),
					"§6" + TextUtil.fmt(s.coinsPerHour()), "§a" + TextUtil.fmt(s.foragingPerHour("trees"))}, cols, isSelected, () -> selectedSession = s.id()));
		}
		rows.add(new Row.Note(all.size() + " foraging sessions. Click one for its details.", Theme.MUTED));
		OddRows.listNote(rows, all);
		if (selected == null) return rows;

		SessionSummary s = selected;
		com.google.gson.JsonObject part = s.foragingPart();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Foraging session of " + s.when()));
		OddRows.detail(rows, s);
		long logs = logUnits(s.units());
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins", TextUtil.fmt(s.coins()), Theme.ACCENT),
				new Row.Card("Coins per hour", TextUtil.fmt(s.coinsPerHour()), Theme.ACCENT),
				new Row.Card("Foraging time", TextUtil.time(s.activeMs()), Theme.TEXT),
				new Row.Card("Logs per hour", TextUtil.fmt(s.hours() > 0 ? logs / s.hours() : 0), Theme.GOOD))));
		rows.add(new Row.KeyValue("Trees felled", TextUtil.fmt(s.foraging("trees")) + (part != null && part.has("averagePercent")
				? " §7(you cut " + String.format(java.util.Locale.ROOT, "%.0f%%", part.get("averagePercent").getAsDouble()) + " on average)" : "")));
		java.util.Map<String, Long> trees = jsonCounts(part, "byTree");
		if (!trees.isEmpty()) rows.add(new Row.KeyValue("By tree", countList(trees, 4)));
		rows.add(new Row.KeyValue("Tree blocks broken", TextUtil.fmt(s.foraging("blocks"))));
		java.util.Map<String, Long> gift = jsonCounts(part, "giftRewards");
		if (!gift.isEmpty()) rows.add(new Row.KeyValue("Tree gift rewards", countList(gift, 5)));
		java.util.Map<String, Long> bonus = jsonCounts(part, "bonusDrops");
		if (!bonus.isEmpty()) rows.add(new Row.KeyValue("Bonus drops", countList(bonus, 4)));
		java.util.Map<String, Long> mobs = jsonCounts(part, "creatures");
		if (!mobs.isEmpty()) rows.add(new Row.KeyValue("Creatures that appeared", countList(mobs, 4)));
		float[] mc = {0.55f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Item", "Collected", "Per hour", "Coins"}, mc, true));
		for (Material m : MaterialRegistry.ALL) {
			if (s.units()[m.index] <= 0) continue;
			rows.add(new Row.Table(new String[]{m.color + m.label, TextUtil.fmt(s.units()[m.index]),
					TextUtil.fmt(s.hours() > 0 ? s.units()[m.index] / s.hours() : 0), "§6" + TextUtil.fmt(s.coinsByMaterial()[m.index])}, mc, false));
		}
		rows.add(sessionGraph(s));
		return rows;
	}

	static String whole(double v) {
		return String.format("%,.0f", v);
	}

	static String ago(long ms) {
		long min = Math.max(0, ms / 60_000);
		return min < 1 ? "just now" : min < 120 ? min + " min ago" : (min / 60) + " h ago";
	}

	// ---- Settings ------------------------------------------------------------------------------

	static Runnable saving(Runnable change) {
		return () -> {
			change.run();
			Mod.cfg.save();
		};
	}

	/** A slider over [min, max] in steps, reading and writing a setting. */
	static Row.Slider slider(String label, double value, double min, double max, double step, String shown, DoubleConsumer set) {
		double fraction = max > min ? Math.max(0, Math.min(1, (value - min) / (max - min))) : 0;
		return new Row.Slider(label, shown, fraction, f -> {
			set.accept(fromFraction(f, min, max, step));
			Mod.cfg.save();
		});
	}

	static double fromFraction(double f, double min, double max, double step) {
		double raw = min + Math.max(0, Math.min(1, f)) * (max - min);
		return Math.max(min, Math.min(max, min + Math.round((raw - min) / step) * step));
	}

	/** Open state of the Advanced efficiency fold (3.81.0); not saved, closed on every start. */
	static boolean advancedOpen;

	/** "Track mining in" choices (3.81.0: replaces three toggles). */
	static final List<String> MINING_AREAS = List.of("Crystal Hollows only", "All mining islands", "Anywhere on SkyBlock", "Anywhere");

	static int miningAreaChoice(Config cfg) {
		if (cfg.hollowsOnly) return cfg.miningIslands ? 1 : 0;
		return cfg.skyblockOnly ? 2 : 3;
	}

	static void setMiningArea(Config cfg, int i) {
		cfg.hollowsOnly = i <= 1;
		if (i <= 1) cfg.miningIslands = i == 1;
		if (i >= 2) cfg.skyblockOnly = i == 2;
	}

	static List<Row> miningSettings() {
		return miningSettings(advancedOpen);
	}

	/** Mining-only settings (3.12.0: split off the general Settings page). */
	static List<Row> miningSettings(boolean advanced) {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Tracking"));
		rows.add(new Row.Dropdown("Track mining in", MINING_AREAS, miningAreaChoice(cfg), saving(i -> setMiningArea(cfg, i))));
		rows.add(new Row.Note("Mining islands: Dwarven Mines, Glacite, Mineshafts, Golemforge, Deep Caverns, End, Crimson Isle. Extra areas below are always tracked.", Theme.MUTED));
		String area = Mod.LOCATION.area();
		if (area != null && !area.isEmpty() && !area.equalsIgnoreCase("Crystal Hollows") && !(cfg.miningIslands && Mod.isMiningIsland(area))) {
			boolean tracked = Mod.isExtraArea(area);
			rows.add(new Row.Toggle("Track this area: " + area, tracked, saving(() -> {
				if (tracked) cfg.extraAreas.removeIf(a -> dev.tige.coaltracker.data.Islands.same(a, area));
				else cfg.extraAreas.add(area);
			})));
		}
		if (!cfg.extraAreas.isEmpty()) rows.add(new Row.Note("Extra areas: " + String.join(", ", cfg.extraAreas), Theme.MUTED));
		rows.add(slider("Pause the clock after no mining for", cfg.idleSeconds, 10, 300, 5, cfg.idleSeconds + " s", v -> cfg.idleSeconds = (int) Math.round(v)));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Efficiency analyzer"));
		rows.add(new Row.Toggle("Show advanced efficiency timings", advanced, () -> advancedOpen = !advancedOpen));
		if (advanced) {
			rows.add(slider("Pause efficiency after no mining for", cfg.effPauseMinutes, 1, 60, 1, cfg.effPauseMinutes + " min", v -> cfg.effPauseMinutes = (int) Math.round(v)));
			rows.add(new Row.Note("Longer breaks stop the tracker; idle time just before the pause is not counted.", Theme.MUTED));
			rows.add(slider("Idle after standing still for", cfg.effIdleSeconds, 5, 300, 5, cfg.effIdleSeconds + " s", v -> cfg.effIdleSeconds = (int) Math.round(v)));
			rows.add(new Row.Note("Shorter still moments between blocks count as Unknown, not Idle.", Theme.MUTED));
			rows.add(slider("Traveling when moving at least", cfg.effMoveBlocks, 1, 20, 0.5, trim(cfg.effMoveBlocks) + " blocks in 5 s", v -> cfg.effMoveBlocks = v));
			rows.add(new Row.Note("Movement while you are breaking blocks always stays Active mining.", Theme.MUTED));
			rows.add(slider("A mining burst ends after a gap of", cfg.effBurstTimeoutSeconds, 1, 30, 1, cfg.effBurstTimeoutSeconds + " s", v -> cfg.effBurstTimeoutSeconds = (int) Math.round(v)));
			rows.add(new Row.Note("Also how long after your last block the time stops counting as Active mining.", Theme.MUTED));
			rows.add(slider("Ignore activity changes shorter than", cfg.effTransitionSeconds, 0, 10, 1, cfg.effTransitionSeconds + " s", v -> cfg.effTransitionSeconds = (int) Math.round(v)));
			rows.add(new Row.Note("Only for estimated activities (traveling, idle); menus and blocks switch at once.", Theme.MUTED));
			rows.add(new Row.Toggle("Loading screens count as Waiting", cfg.effWaitingOnLoading, saving(() -> cfg.effWaitingOnLoading = !cfg.effWaitingOnLoading)));
			rows.add(new Row.Toggle("Save the full activity timeline in session files", cfg.effStoreTimeline, saving(() -> cfg.effStoreTimeline = !cfg.effStoreTimeline)));
			rows.add(new Row.Note("Off: only totals are saved, and the website cannot show a timeline for new sessions.", Theme.MUTED));
		}
		for (var line : dev.tige.coaltracker.efficiency.EfficiencyText.HudLine.values()) {
			boolean on = cfg.effHudLines.contains(line.name());
			rows.add(new Row.Toggle("Efficiency HUD: " + line.label, on, saving(() -> {
				if (on) cfg.effHudLines.remove(line.name());
				else cfg.effHudLines.add(line.name());
			})));
		}
		rows.add(new Row.Note("Turn the Efficiency element itself on in Settings → HUD.", Theme.MUTED));

		return rows;
	}

	// ---- Account (3.0.0, Tige's request of 2026-11-22; more to come) --------------------------

	/** How long ago, in words: "just now", "5 min ago", "3 h ago", "2 days ago". */
	public static String ago(long then, long now) {
		long s = Math.max(0, (now - then) / 1000);
		if (s < 60) return "just now";
		if (s < 3600) return (s / 60) + " min ago";
		if (s < 86_400) return (s / 3600) + " h ago";
		long d = s / 86_400;
		return d == 1 ? "1 day ago" : d + " days ago";
	}

	static List<Row> account(Actions actions, long now) {
		List<Row> rows = new ArrayList<>();
		dev.tige.coaltracker.profile.ProfileInfo profile = Mod.PROFILE.current();
		dev.tige.coaltracker.profile.AccountSnapshot snap = dev.tige.coaltracker.profile.AccountReader.peek(Mod.cfg, Mod.PROFILE.currentId());
		String name = actions.accountName() != null ? actions.accountName() : profile != null && profile.accountName != null ? profile.accountName : "unknown";
		String level = snap == null || snap.sbLevel < 0 ? "–" : String.valueOf(snap.sbLevel);
		String avg = snap == null || snap.skillAverage < 0 ? "–" : String.format("%.1f", snap.skillAverage);
		rows.add(new Row.Avatar(List.of(
				new Row.Card("Account", name, Theme.TEXT),
				new Row.Card("SkyBlock profile", profile == null ? "–" : profile.name + (profile.coop ? " (co-op)" : ""), Theme.TEXT),
				new Row.Card("SkyBlock level", level, Theme.ACCENT),
				new Row.Card("Skill average", avg, Theme.ACCENT))));
		rows.add(new Row.Gap());

		rows.add(new Row.Title("Minecraft account"));
		rows.add(new Row.KeyValue("Name", name));
		String uuid = actions.accountUuid() != null ? actions.accountUuid() : profile != null && profile.accountUuid != null ? profile.accountUuid : "unknown";
		rows.add(new Row.KeyValue("UUID", uuid));
		rows.add(new Row.Gap());

		rows.add(new Row.Title("SkyBlock profile"));
		if (profile == null) {
			rows.add(new Row.Note("Not known yet. Join SkyBlock and the profile is read from the join message.", Theme.MUTED));
		} else {
			rows.add(new Row.KeyValue("Profile", profile.name));
			rows.add(new Row.KeyValue("Type", profile.coop ? "Co-op" : "Solo"));
			rows.add(new Row.KeyValue("Profile ID", profile.id));
			if (Mod.cfg.knownProfiles.size() > 1) rows.add(new Row.KeyValue("Profiles seen on this PC", String.valueOf(Mod.cfg.knownProfiles.size())));
		}
		rows.add(new Row.Gap());

		rows.add(new Row.Title("Progress"));
		if (snap != null && snap.sbLevel >= 0) {
			double xp = Math.max(0, snap.sbLevelXp) / 100.0;
			rows.add(new Row.Bar("SkyBlock level " + snap.sbLevel, snap.sbLevelXp >= 0 ? snap.sbLevelXp + " / 100 XP" : "",
					new double[]{xp}, new int[]{Theme.ACCENT}));
			rows.add(new Row.Note("Read from the tab list " + ago(snap.sbLevelAt, now) + ".", Theme.MUTED));
		} else {
			rows.add(new Row.Note("SkyBlock level: turn on the tab list's \"SB Level\" line (Hypixel's /tab settings) and it shows here.", Theme.MUTED));
		}
		if (snap != null && snap.skillAverage >= 0) {
			rows.add(new Row.KeyValue("Skill average", String.format("%.2f", snap.skillAverage)));
			rows.add(new Row.Note("Read from the SkyBlock Menu " + ago(snap.skillAverageAt, now) + ". Open it again to update.", Theme.MUTED));
		} else {
			rows.add(new Row.Note("Skill average: open the SkyBlock Menu once and it is read from \"Your Skills\".", Theme.MUTED));
		}
		return rows;
	}
}
