package dev.tige.coaltracker.core;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.economy.PriceHistory;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.storage.LifetimeStore;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Tracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The mod's shared services. Created once at startup by the client entry point. */
public final class Mod {
	private Mod() {}

	public static final Logger LOG = LoggerFactory.getLogger("coaltracker");

	public static final EventBus BUS = new EventBus();
	public static final Tracker TRACKER = new Tracker();
	/** Bazaar orders claimed into sacks, taken out of [Sacks] messages before anything counts them (AC5). */
	public static final dev.tige.coaltracker.tracking.BazaarClaims BAZAAR_CLAIMS = new dev.tige.coaltracker.tracking.BazaarClaims();
	public static final PriceManager PRICES = new PriceManager();
	public static final PriceHistory PRICE_HISTORY = new PriceHistory();
	/** Chat price alerts, checked on each Bazaar fetch (2.20.0). */
	public static final dev.tige.coaltracker.economy.PriceAlerts PRICE_ALERTS = new dev.tige.coaltracker.economy.PriceAlerts();
	public static final dev.tige.coaltracker.routes.RouteBook ROUTES = new dev.tige.coaltracker.routes.RouteBook();
	/** The player's position {x, y, z} as of the last game tick, or null when not in a world. */
	public static volatile double[] playerPos = null;
	public static final dev.tige.coaltracker.utilities.MiningUtils UTILS = new dev.tige.coaltracker.utilities.MiningUtils();
	/** Pickaxe ability usage for the session (2.18.0). */
	public static final dev.tige.coaltracker.utilities.AbilityUsage ABILITY = new dev.tige.coaltracker.utilities.AbilityUsage();
	public static final dev.tige.coaltracker.tracking.BlockCounter BLOCKS = new dev.tige.coaltracker.tracking.BlockCounter();
	/** Client-side breaking check (M30): who broke each block, ghost blocks, the no-blocks warning. */
	public static final dev.tige.coaltracker.tracking.BreakCheck BREAK_CHECK = new dev.tige.coaltracker.tracking.BreakCheck();
	public static final dev.tige.coaltracker.analytics.History HISTORY = new dev.tige.coaltracker.analytics.History();
	/** Every saved session in short form, for the Compare page (3.15.0). */
	public static final dev.tige.coaltracker.analytics.CompareHistory COMPARE = new dev.tige.coaltracker.analytics.CompareHistory();
	public static final LocationService LOCATION = new LocationService();
	/** Where this session's own broken blocks were (2.24.0). */
	public static final dev.tige.coaltracker.heatmap.HeatmapRecorder HEATMAP = new dev.tige.coaltracker.heatmap.HeatmapRecorder();
	/** Splits tracked mining time into activities (efficiency analyzer). */
	public static final dev.tige.coaltracker.efficiency.ActivityTracker ACTIVITY = new dev.tige.coaltracker.efficiency.ActivityTracker();
	/** Mining Fiesta and Fiesta Flask stretches of the session (Fiesta analyzer). */
	public static final dev.tige.coaltracker.fiesta.FiestaTracker FIESTA = new dev.tige.coaltracker.fiesta.FiestaTracker();
	/** Coleweight rates, official total and powder gains (2.15.0). */
	public static final dev.tige.coaltracker.coleweight.CwService CW = new dev.tige.coaltracker.coleweight.CwService();
	public static Config cfg = new Config();
	/** Which SkyBlock profile is being played (2.21.0). */
	public static final dev.tige.coaltracker.profile.ProfileService PROFILE = new dev.tige.coaltracker.profile.ProfileService();

	/** Lifetime totals as the player chose to see them: every profile (default) or the current one (2.21.0). */
	public static dev.tige.coaltracker.tracking.Stats lifetimeView() {
		return cfg.lifetimeScope == Config.LifetimeScope.PROFILE && PROFILE.current() != null ? TRACKER.profileLifetime : TRACKER.lifetime;
	}

	static {
		PRICES.config = () -> cfg;
	}
	public static LifetimeStore lifetimeStore;
	public static SessionManager sessions;
	/** Hypixel collection readings (collections.json), for collection goals. */
	public static dev.tige.coaltracker.storage.CollectionStore collections;
	public static SessionManager.Sink sessionSink;

	/** Track and show only where the settings allow (Crystal Hollows by default), or while another activity is detected. */
	private static volatile long tick = 0;

	/** The game tick count, advanced at the start of every client tick (audit A1/A4: per-tick caches key on it). */
	public static long tick() {
		return tick;
	}

	public static void nextTick() {
		tick++;
	}

	/** The activity worked out at the end of the last client tick (audit A1, 3.62.0); null = nothing tracked here. */
	private static volatile dev.tige.coaltracker.data.Activity lastTickActivity = null;

	public static void rememberActivity(dev.tige.coaltracker.data.Activity a) {
		lastTickActivity = a;
	}

	/** The activity worked out at the end of the last client tick, or null. */
	public static dev.tige.coaltracker.data.Activity lastActivity() {
		return lastTickActivity;
	}

	/** For drawing (every frame): the last tick's answer instead of working it out again up to 300 times a second. */
	public static boolean shouldRunForDraw() {
		return lastTickActivity != null;
	}

	public static boolean miningNowForDraw() {
		return lastTickActivity == dev.tige.coaltracker.data.Activity.MINING;
	}

	public static boolean shouldRun() {
		return detectedActivity() != null;
	}

	/** True in the mining areas the settings allow (Crystal Hollows plus added areas by default; unchanged from before 2.23.0). */
	public static boolean inMiningArea() {
		if (cfg.hollowsOnly) return LOCATION.inHollows() || isExtraArea(LOCATION.area()) || (cfg.miningIslands && isMiningIsland(LOCATION.area()));
		return !cfg.skyblockOnly || LOCATION.onSkyblock();
	}

	/**
	 * What the player is doing right now (activity framework, 2.23.0), or null when nothing is tracked here.
	 * Another activity seen happening wins over the mining area (you can fish in the Crystal Hollows).
	 */
	public static dev.tige.coaltracker.data.Activity detectedActivity() {
		boolean mining = inMiningArea();
		dev.tige.coaltracker.data.Activity other = LOCATION.onSkyblock() ? OTHER_ACTIVITY.get() : null;
		// In a mining area, fishing only wins while the bobber is actually being used (2.23.1).
		// Foraging likewise only while tree blocks are being broken (3.14.0).
		long now = System.currentTimeMillis();
		boolean recent = other == dev.tige.coaltracker.data.Activity.FISHING ? FISHING.castRecently(now)
				: other == dev.tige.coaltracker.data.Activity.FORAGING ? FORAGING.brokeRecently(now)
				: other == dev.tige.coaltracker.data.Activity.SLAYER ? SLAYER.activeNow(now)
				: other == dev.tige.coaltracker.data.Activity.DIANA ? DIANA.activeNow(now)
				: other == dev.tige.coaltracker.data.Activity.DUNGEONS && DUNGEONS.activeNow(now);
		if (other != null && (!mining || recent)) return other;
		return mining ? dev.tige.coaltracker.data.Activity.MINING : null;
	}

	/** Detection of activities other than mining; returns the one going on now, or null. Set up by each activity's tracker. */
	public static java.util.function.Supplier<dev.tige.coaltracker.data.Activity> OTHER_ACTIVITY = () -> {
		long now = System.currentTimeMillis();
		boolean fishing = Mod.FISHING.isFishing(now), foraging = Mod.FORAGING.isForaging(now), slayer = Mod.SLAYER.isSlaying(now);
		// Several can be "on" for a few minutes after switching; the one done most recently wins (3.14.0).
		// A running slayer quest always wins (3.36.0): you fight while it runs.
		if (Mod.SLAYER.activeNow(now)) return dev.tige.coaltracker.data.Activity.SLAYER;
		// Being inside a dungeon always wins too (3.37.0).
		if (Mod.DUNGEONS.inDungeon()) return dev.tige.coaltracker.data.Activity.DUNGEONS;
		dev.tige.coaltracker.data.Activity best = null;
		long bestAt = Long.MIN_VALUE;
		if (fishing && Mod.FISHING.lastActiveAt() > bestAt) { best = dev.tige.coaltracker.data.Activity.FISHING; bestAt = Mod.FISHING.lastActiveAt(); }
		if (foraging && Mod.FORAGING.lastBreakAt() > bestAt) { best = dev.tige.coaltracker.data.Activity.FORAGING; bestAt = Mod.FORAGING.lastBreakAt(); }
		if (slayer && Mod.SLAYER.lastActiveAt(now) > bestAt) { best = dev.tige.coaltracker.data.Activity.SLAYER; bestAt = Mod.SLAYER.lastActiveAt(now); }
		if (Mod.DIANA.isDigging(now) && Mod.DIANA.lastActiveAt() > bestAt) { best = dev.tige.coaltracker.data.Activity.DIANA; bestAt = Mod.DIANA.lastActiveAt(); }
		if (Mod.DUNGEONS.isDungeoning(now) && Mod.DUNGEONS.lastActiveAt(now) > bestAt) best = dev.tige.coaltracker.data.Activity.DUNGEONS;
		return best;
	};
	/** Diana (Mythological Ritual) tracker (3.50.0): burrow, treasure, creature and drop chat lines, read only. */
	public static final dev.tige.coaltracker.diana.DianaTracker DIANA = new dev.tige.coaltracker.diana.DianaTracker();
	/** Dungeon run log (3.37.0): dungeon sidebar, end-of-run chat and reward chest menus, read only. */
	public static final dev.tige.coaltracker.dungeons.DungeonTracker DUNGEONS = new dev.tige.coaltracker.dungeons.DungeonTracker();
	/** Slayer tracker (3.36.0): quest chat lines, quest sidebar and RNG meter menu, read only. */
	public static final dev.tige.coaltracker.slayer.SlayerTracker SLAYER = new dev.tige.coaltracker.slayer.SlayerTracker();
	/** Foraging tracker (3.14.0): tree blocks broken and tree gift lines on the foraging islands, read only. */
	public static final dev.tige.coaltracker.foraging.ForagingTracker FORAGING = new dev.tige.coaltracker.foraging.ForagingTracker();
	/** Fishing tracker (2.23.0): bobber and catch lines, read only. */
	public static final dev.tige.coaltracker.fishing.FishingTracker FISHING = new dev.tige.coaltracker.fishing.FishingTracker();

	/** True when the player is mining right now in the sense of {@link #detectedActivity()}. Mining-only features use this. */
	public static boolean miningNow() {
		return detectedActivity() == dev.tige.coaltracker.data.Activity.MINING;
	}

	/** True when the running session is a mining session (mining-only HUD lines and features check this). */
	public static boolean miningSession() {
		return sessions == null || sessions.isMining();
	}

	/**
	 * Islands where mining is tracked besides the Crystal Hollows when {@code Config.miningIslands} is on (3.48.0),
	 * as the tab list "Area:" line names them. The Glacite Tunnels are part of the Dwarven Mines.
	 */
	public static final java.util.List<String> MINING_ISLANDS = java.util.List.of(
			"Dwarven Mines", "Mineshaft", "Gold Mine", "Deep Caverns", "The End", "Crimson Isle");

	/** True if this tab list area is one of {@link #MINING_ISLANDS}. */
	public static boolean isMiningIsland(String area) {
		if (area == null) return false;
		for (String a : MINING_ISLANDS) if (a.equalsIgnoreCase(area.trim())) return true;
		return false;
	}

	/** True if the player added this area with /skycompanion area. */
	public static boolean isExtraArea(String area) {
		if (area == null) return false;
		for (String a : cfg.extraAreas) if (a.equalsIgnoreCase(area)) return true;
		return false;
	}

	public static String priceLabel() {
		return priceLabel(cfg.priceMode);
	}

	public static String priceLabel(dev.tige.coaltracker.config.Config.PriceMode mode) {
		return switch (mode) {
			case INSTASELL -> "Bazaar instasell";
			case SELL_OFFER -> "Bazaar sell offer";
			case NPC -> "NPC";
		};
	}

	/** Queues a lifetime save on the background thread. */
	public static void saveLifetime() {
		TRACKER.dirty = false;
		if (lifetimeStore != null) lifetimeStore.saveAsync(TRACKER.lifetime, PROFILE.current(), TRACKER.profileLifetime, TRACKER.activityLifetime);
	}
}
