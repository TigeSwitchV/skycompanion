package dev.tige.coaltracker.config;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Settings saved to config/coaltracker.json. */
public class Config {
	public enum PriceMode { INSTASELL, SELL_OFFER, NPC }

	public boolean enabled = true;
	public boolean skyblockOnly = true;
	/** Only track and show the HUD while in the Crystal Hollows. Old config files load this as true. */
	public boolean hollowsOnly = true;
	/**
	 * While hollowsOnly is on, also track on the other mining islands in {@code data.Islands} (3.48.0).
	 * Before 3.48.0 only the Crystal Hollows counted, so Glacite Tunnels, Dwarven Mines and glowstone mining
	 * were never tracked. Old config files load this as true.
	 */
	public boolean miningIslands = true;
	/** Fishing (2.23.0): minutes without a catch or a cast after which fishing is over (3, Tige's choice in 2.23.2). */
	public int fishingEndMinutes = 3;
	/** Minutes without breaking a tree block after which a foraging session ends (3.14.0, Tige's choice: 3). */
	public int foragingEndMinutes = 3;
	/** Minutes after the last slayer boss killed (no quest running) after which a slayer session ends (3.36.0, Tige's choice: 5). */
	public int slayerEndMinutes = 5;
	/** Minutes after the last Diana burrow line after which a Diana session ends (3.50.0, recommended default 5). */
	public int dianaEndMinutes = 5;
	/** Rare drop log (G23, 3.54.0): drops worth at least this many coins show a toast (0 = every drop, -1 = never). */
	public long rareDropToastMin = 1_000_000;
	/** Rare drop log: save a normal screenshot (screenshots folder, this PC only) on big drops. Off by default. */
	public boolean rareDropScreenshot = false;
	/** Rare drop log: drops worth at least this many coins get a screenshot when that is on. */
	public long rareDropScreenshotMin = 10_000_000;
	/** Rare drop log page: hide drops worth less than this (0 = show all). */
	public long rareDropHideUnder = 0;
	/** Mythological mobs dug since the last of each rare one ("inquisitor" -> 12), 3.50.0. */
	public java.util.Map<String, Long> dianaSince = new java.util.LinkedHashMap<>();
	/** Minutes after the last dungeon run (or chest bought) after which a dungeons session ends (3.37.0, Tige's choice: 5). */
	public int dungeonEndMinutes = 5;
	/** Slayer levels last read from quest complete lines ("zombie" -> "9|0|true"), 3.36.0. */
	public java.util.Map<String, String> slayerLevels = new java.util.LinkedHashMap<>();
	/** RNG meter per slayer ("zombie" -> "Warden Heart|stored|goal"), from the RNG meter menu and quest lines, 3.36.0. */
	public java.util.Map<String, String> slayerMeters = new java.util.LinkedHashMap<>();
	/** Islands (tab list "Area:") where foraging is tracked (3.14.0: Galatea and Torrhus Canyon). */
	public java.util.List<String> foragingAreas = new java.util.ArrayList<>(java.util.List.of("Galatea", "Moonglade Marsh", "Torrhus Canyon"));
	/** HUD shows lifetime totals instead of this session. */
	public boolean showLifetime = false;
	/** Skill picked with the switch at the top of the dashboard sidebar: "ALL" or an Activity name such as "MINING" (3.12.0). */
	public String menuSkill = "ALL";
	/**
	 * First-run setup (UX1, 3.111.0): skills the player said they do not play ("FISHING", "DIANA", ...,
	 * {@code Pages.Group} names). Their pages, skill-switch entry, HUD cards and notices are hidden;
	 * they are still tracked. Empty = every skill shown (old files, and a skill added later shows by itself).
	 */
	public java.util.Set<String> hiddenSkills = new java.util.LinkedHashSet<>();
	/** UX1: the first-run setup was finished or skipped. Old files load this as false, so it shows once to everyone. */
	public boolean setupDone = false;
	/** UX1: the one chat line pointing at the setup was shown (first SkyBlock join before the setup was done). */
	public boolean setupHintShown = false;
	public PriceMode priceMode = PriceMode.INSTASELL;
	public int hudX = 4;
	public int hudY = 4;
	/** Session clock stops after this many seconds with no mining. */
	public int idleSeconds = 30;
	/** Start a new session on every warp or lobby swap (the behaviour up to 1.4.0). Off: only on a new connection. */
	public boolean resetSessionOnWarp = false;
	/** After /skycompanion stop, mining again starts a new session by itself. */
	public boolean autoStartAfterStop = true;
	/** End the session after this many minutes without mining (0 = never). The next gain starts a new one. */
	public int sessionIdleEndMinutes = 0;
	/** Post a short recap in chat when a session ends while you are there, and the last one when you join (2.17.0). */
	public boolean recapInChat = true;
	/** Id of the last session whose recap went to chat, so a recap is shown once. */
	public String lastRecapShownId = "";
	/** Discord summary (3.35.0, idea A3): post session recaps to {@link #discordWebhook}. Off by default. */
	public boolean discordEnabled = false;
	/** The Discord webhook link. A secret: never log, print or export it. */
	public String discordWebhook = "";
	/** Sessions with less active time than this are not posted. */
	public int discordMinMinutes = 5;
	/** Also post last week's summary after Monday 00:00 (this PC's clock). */
	public boolean discordWeekly = true;
	/** Attach a chart picture to Discord posts (3.61.0). */
	public boolean discordCharts = true;
	public boolean discordShowIgn = true;
	public boolean discordShowProfile = true;
	public boolean discordShowPc = true;
	/** Name shown for this PC; blank = the Windows computer name. */
	public String discordPcName = "";
	/** Monday (epoch ms) of the week whose weekly check already ran. */
	public long discordLastWeekPosted = 0;
	/** Areas tracked in addition to the Crystal Hollows while hollowsOnly is on (tab list "Area:" names). */
	public java.util.List<String> extraAreas = new java.util.ArrayList<>();
	/** Bazaar sell tax in percent, taken off Bazaar prices. 1.25 is the base rate. */
	public double bazaarTaxPercent = 1.25;
	/** Chat alerts when a Bazaar price crosses a number (2.20.0). */
	public java.util.List<dev.tige.coaltracker.economy.PriceAlert> priceAlerts = new java.util.ArrayList<>();
	/** 3.52.0 (E16): read the public Auction House listing about hourly while an AH price alert exists. Off = AH alerts only use reads other features make. */
	public boolean priceAlertsAuctions = true;
	/** Seconds between Bazaar price refreshes (10 at the fastest). */
	public int priceRefreshSeconds = 20;
	/** Selling method for single materials (by material key); others use priceMode. */
	public java.util.Map<String, PriceMode> priceModeByMaterial = new java.util.HashMap<>();
	/**
	 * Smallest item a material is sold as on the Bazaar, by material key (2.12.0). The material is
	 * valued at the best of that item and bigger ones, never the NPC, because selling tens of
	 * millions of raw items takes too long. Tige asked for this for Hard Stone on 2026-11-16.
	 */
	public java.util.Map<String, String> sellFromByMaterial = new java.util.HashMap<>(java.util.Map.of("HARD_STONE", "CONCENTRATED_STONE"));
	/**
	 * 3.56.0: leave Flawed gemstones out when picking the best Bazaar item. Tige asked on 2026-12-02:
	 * a sell offer of Flawed gems pays most on paper but takes far too long to fill.
	 */
	public boolean skipFlawedGems = true;
	/**
	 * 3.56.0: a fixed way to sell a material, by material key, chosen by hand on the Profit page.
	 * Value is "NPC" or "INSTASELL:ITEM_ID" / "SELL_OFFER:ITEM_ID". It wins over every automatic
	 * choice; if that item has no Bazaar price right now the automatic choice is used.
	 */
	public java.util.Map<String, String> sellExactByMaterial = new java.util.HashMap<>();
	/** Place, size and visibility of each HUD element, by element id. hudX and hudY above mirror the tracker element. */
	public java.util.Map<String, dev.tige.coaltracker.hud.HudPlacement> hud = new java.util.LinkedHashMap<>();
	/** HUD layout per activity (3.34.0): activity key -> placements by element id. {@link #hud} is the "Anywhere" layout. */
	public java.util.Map<String, java.util.Map<String, dev.tige.coaltracker.hud.HudPlacement>> hudLayouts = new java.util.LinkedHashMap<>();
	/** Switch the HUD layout with the activity (3.34.0). Off: every activity uses the Anywhere layout. */
	public boolean hudPerActivity = true;
	/** Loadout awareness (3.84.0, idea V26): the loadout worn now in the tracker card's subtitle. */
	public boolean loadoutChip = true;
	/** Show saved waypoints and the followed route as markers over the world. */
	public boolean showWaypoints = true;
	// Route waypoints in the Skyblocker style (3.4.0, Tige's request of 2026-11-22). Old config files load these defaults.
	/** Move on to the next waypoint within this many blocks of the current one (eyes to block middle). */
	public double waypointReach = 4;
	/** How many waypoints to show before and after the current one (Tige: previous, current, next). */
	public int waypointsBehind = 1, waypointsAhead = 1;
	/** Draw boxes, lines and labels through walls. */
	public boolean waypointsThroughWalls = true;
	/** Line from the crosshair to the current waypoint. */
	public boolean waypointLine = true;
	public int waypointLineWidth = 3;
	/** Box fill opacity in percent (0 = outline only) and whether the outline is drawn. */
	public int waypointFillPercent = 25;
	public boolean waypointOutline = true;
	/** Number and distance above each waypoint. */
	public boolean waypointLabels = true;
	/** Colours (ARGB). Line colour 0 = same as the current waypoint. */
	public int waypointColorPrevious = 0xFFFF5555, waypointColorCurrent = 0xFF55FF55, waypointColorNext = 0xFFFFFF55,
			waypointColorLine = 0, waypointColorSaved = 0xFF55FFFF;
	/** Beam of light up from each saved waypoint (the group not in a route, 3.4.1; Tige mainly wants it there). */
	public boolean waypointBeaconSaved = true;
	/** Fullbright (FB1, 4.0.0-beta.43, Tige's request of 2026-12-24): dark places drawn bright, on every server and island. */
	public boolean fullbright = false;
	/** The cursor stays put when one menu follows another (CU1, 4.0.0-beta.44, Tige's request of 2026-12-24). */
	public boolean keepCursor = false;
	// Hitbox outlines (3.114.0, Tige's request of 2026-12-06). Never through walls; invisible entities never shown.
	public boolean hitboxes = false;
	/** Which entities get a box: mobs, players, dropped items or all. */
	public dev.tige.coaltracker.hitbox.HitboxRules.Show hitboxShow = dev.tige.coaltracker.hitbox.HitboxRules.Show.MOBS;
	/** Tige (2026-12-06): box only slayer bosses, sea creatures and Diana mobs (by nametag), each group switchable. */
	public boolean hitboxSpecialOnly = false, hitboxSpecialSlayer = true, hitboxSpecialSea = true, hitboxSpecialDiana = true;
	/** Only entities within this many blocks (8 to 128). */
	public int hitboxRange = 24;
	/** Accent colour, the custom colour below, or rainbow. */
	public dev.tige.coaltracker.hitbox.HitboxRules.ColorMode hitboxColorMode = dev.tige.coaltracker.hitbox.HitboxRules.ColorMode.ACCENT;
	/** Custom outline colour (RGB). */
	public int hitboxColor = 0xFFFFFF;
	/** Light see-through fill inside the box, 0 = outline only. */
	public int hitboxFillPercent = 0;
	// Will-o'-wisp range sphere (WS1, 4.0.0-beta.21, Tige's request of 2026-12-16). Never through walls.
	public boolean wispSphere = false;
	/** Sphere colour while you are inside, and while you are outside (RGB). */
	public int wispInsideColor = 0x55FFFF, wispOutsideColor = 0xFF5555;
	/** Shell opacity in percent (5 to 100); the lines are drawn a little stronger. */
	public int wispOpacity = 15;
	/** Shell only (default, Tige 2026-12-16), shell + lines, or lines only. */
	public dev.tige.coaltracker.wisp.WispRules.Look wispLook = dev.tige.coaltracker.wisp.WispRules.Look.SHELL;
	/** Coleweight tracker may download the cost table and your official Coleweight from ninjune.dev (approved by Tige 2026-11-18). */
	public boolean coleweightOnline = true;
	/** Collection and coin targets set by the player, for the profile in {@link #goalsProfile} (2.21.0). */
	public java.util.List<dev.tige.coaltracker.goals.Goal> goals = new java.util.ArrayList<>();
	/** Goals page order (3.29.0, idea A11): soonest first (default) or the order they were added. */
	public boolean goalsSoonestFirst = true;
	/** Idea DS3 (4.0.0-beta.4): leave odd sessions out of averages, records and ETAs until marked fine. */
	public boolean oddSessions = true;
	// Profile awareness (2.21.0, idea A2). Old config files load these as empty.
	public enum LifetimeScope { ALL, PROFILE }
	/** Lifetime totals on the HUD, dashboard and lifetime goals: every profile on this PC (default) or the current one. */
	public LifetimeScope lifetimeScope = LifetimeScope.ALL;
	/** Profile id {@link #goals} belongs to; null = the legacy profile (goals set before 2.21.0). */
	public String goalsProfile = null;
	/** Goals of the other profiles, by profile id. */
	public java.util.Map<String, java.util.List<dev.tige.coaltracker.goals.Goal>> profileGoals = new java.util.LinkedHashMap<>();
	/** The first profile seen after updating to 2.21.0. Everything saved before (old sessions, readings, goals) is its. */
	public String legacyProfileId = null;
	/** The profile last seen in chat, used until Hypixel names one again. */
	public dev.tige.coaltracker.profile.ProfileInfo lastProfile = null;
	/** Every profile seen on this PC, by profile id. */
	public java.util.Map<String, dev.tige.coaltracker.profile.ProfileInfo> knownProfiles = new java.util.LinkedHashMap<>();
	/** Chat notices from the utilities: pickaxe ability ready, drill fuel low, forge item ready, and a ping sound with them. */
	public boolean notifyAbility = true;
	public boolean notifyFuel = true;
	public boolean notifyForge = true;
	public boolean notifySound = true;
	/** Pickaxe ability cooldown measured in game (ms), used to estimate when it is ready again. 0 = not measured yet. */
	public long abilityCooldownMs = 0;
	// Pickaxe ability cooldown display (2.22.0, idea G8). Old config files get these defaults.
	/** Grey sweep with seconds left over the drill's hotbar slot while the ability is on cooldown. */
	public boolean cooldownHotbar = true;
	/** Show the cooldown display (hotbar sweep and the "Ability Cooldown" HUD element) anywhere on SkyBlock, not only in the tracked mining areas. */
	public boolean cooldownEverywhere = false;
	// Mayor perks card (3.42.0, idea G29). Old config files get these defaults.
	/** Read Hypixel's public election resource (no key, no player data) at most hourly while on SkyBlock. */
	public boolean mayorOnline = true;
	/** Show the Mayor HUD card anywhere on SkyBlock; off (Tige's choice) = only on the private island. */
	public boolean mayorEverywhere = false;

	// Dailies checklist (3.7.0, idea G20). Old config files get these defaults.
	/** Chat line on joining SkyBlock (and at the daily reset) listing the dailies still open. */
	public boolean dailiesReminder = true;
	/** Show the Dailies HUD card anywhere on SkyBlock, not only in the tracked mining areas. */
	public boolean dailiesEverywhere = true;
	/** Checklist items switched off, by name (DailyBook.Daily). */
	public java.util.List<String> dailiesOff = new java.util.ArrayList<>();
	// Trophy fish collection and fishing luck (3.8.0, ideas S13 + S14). Old config files get these defaults.
	/** Rare sea creatures the luck report, HUD line and recap follow. */
	public java.util.List<String> luckCreatures = new java.util.ArrayList<>(java.util.List.of("Lord Jawbus", "Thunder", "Plhlegblast", "Ragnarok", "Fiery Scuttler"));
	/** Chat line when a followed rare creature is caught (with how long since the last) or a trophy tier is new. */
	public boolean luckChat = true;
	/** SkyBlock id of the drill last used for the ability, so its slot is found again after a restart. */
	public String cooldownItemId = "";
	// Event calendar and reminders (3.10.0, idea G2). Old config files get these defaults.
	/** Chat reminder lead time in minutes per SbEvent name (0 = when it starts); events not listed have no reminder. */
	public java.util.Map<String, Integer> eventLeads = new java.util.LinkedHashMap<>();
	// Buff expiry notices and Booster Cookie warning (3.11.0, idea G6). Old config files get these defaults.
	/** Big red on-screen text while no Booster Cookie is active or it has under 1 hour left. Only this switch turns it off (Tige). */
	public boolean cookiePopup = true;
	/** Chat line every hour once the Booster Cookie has cookieChatLeadHours or less left, and when it runs out. */
	public boolean cookieChat = true;
	public int cookieChatLeadHours = 24;
	/** Chat line once when the God Potion has godPotionLeadMinutes left, and when it runs out. */
	public boolean godPotionChat = true;
	public int godPotionLeadMinutes = 60;
	/** Chat warning (every 10 minutes) while mining without a Filet O' Fortune, and when it runs out. */
	public boolean filetChat = true;
	/** On-screen countdown for the Filet O' Fortune's last 5 seconds. */
	public boolean filetCountdown = true;
	// Wrong gear warning (3.17.0, idea G21). One switch per skill (Tige). Old config files get these defaults.
	public boolean gearWarnMining = true;
	public boolean gearWarnFishing = true;
	public boolean gearWarnForaging = true;
	/** Wrong gear warning for slayer (3.36.0): off by default, Tige did not ask for it. */
	public boolean gearWarnSlayer = false;
	/** Wrong gear warning for dungeons (3.37.0): off by default, Tige did not ask for it. */
	public boolean gearWarnDungeons = false;
	/** Wrong gear warning for Diana (3.50.0): off by default. */
	public boolean gearWarnDiana = false;
	/** A short on-screen title along with the chat line. */
	public boolean gearWarnTitle = true;
	public enum ChartStyle { PIE, BAR }
	/** How the Profit Tracker and Collection pages draw their breakdowns. */
	public ChartStyle chartStyle = ChartStyle.PIE;
	/** List each drop that is grouped into "Misc" on the dashboard pages. */
	public boolean showMiscItems = false;
	// Efficiency analyzer (2.8.0). Old config files get these defaults.
	/** Standing still with nothing happening for this many seconds counts as idle. */
	public int effIdleSeconds = 30;
	/** Moving at least this many blocks within 5 seconds counts as traveling. */
	public double effMoveBlocks = 3.0;
	/** A gap between two broken blocks longer than this many seconds ends a mining burst. */
	public int effBurstTimeoutSeconds = 5;
	/** An estimated activity (traveling, idle) must last this many seconds before it replaces the current one. */
	public int effTransitionSeconds = 2;
	/** The efficiency tracker pauses after this many minutes without mining. */
	public int effPauseMinutes = 5;
	/** Loading screens (warps, lobby swaps) count as waiting. Off: they count as other. */
	public boolean effWaitingOnLoading = true;
	/** Save the full activity timeline in session files (totals are always saved). */
	public boolean effStoreTimeline = true;
	/** Lines shown by the Efficiency HUD element (see EfficiencyText.HudLine). */
	public java.util.List<String> effHudLines = new java.util.ArrayList<>(java.util.List.of("CURRENT", "EFFICIENCY", "ACTIVE_PERCENT", "BLOCKS_PER_ACTIVE_MINUTE", "PROFIT_PER_ACTIVE_HOUR"));

	/** Mining Fiesta Profit Analyzer: work out the bonus from Fiesta and Fiesta Flasks. Raw data is recorded either way. */
	public boolean fiestaAnalyzer = true;
	/** "Mayor:Cole" or "Minister:Cole" once the player confirmed Mining Fiesta for that term; cleared when Cole leaves office. */
	public String fiestaConfirmedTerm = "";

	// Look (3.0.0, Tige's choices of 2026-11-22). Old config files get these defaults.
	/** Draw the dashboard and HUD in the bundled smooth font (Inter). Off: the Minecraft font. */
	public boolean smoothFont = true;
	/** Motion polish (V5, 3.46.0): count-up numbers, page fades, eased toggles and drop-downs, coins/hr flash. Off: the 3.45.0 look. */
	public boolean animations = true;
	/** Item icons beside sidebar pages, section titles and HUD card titles (V7, 3.47.0). Off: the 3.46.0 look. */
	public boolean icons = true;
	/** Hypixel's skill colours for skill chips, the All-skills split, the skill drop-down and coins/hr lines (V25, 3.87.0). Off: the 3.86.0 colours. */
	public boolean skillColors = true;
	/** A dot on a sidebar log page with new entries since it was last open (NV3, 4.0.0-beta.10). */
	public boolean newDataDots = true;
	/** SkyCompanion title screen, pause menu, main Options screen and loading screen (3.92.0, Tige's pick of 2026-12-06). Off: the game's own menus. */
	public boolean customMenus = true;
	/** Pages pinned to the top of the dashboard sidebar by right-click, in pin order (DR3, 4.0.0-beta.18). Names of {@code Pages.Page}. */
	public java.util.List<String> pinnedPages = new java.util.ArrayList<>();
	/** Pages opened most recently, newest first (DR4, 4.0.0-beta.18). Tied to this PC, never exported. */
	public java.util.List<String> recentPages = new java.util.ArrayList<>();
	/** A Recent section at the top of the sidebar (DR4). */
	public boolean sidebarRecent = true;
	/** V28 (3.107.0): per-hour sparklines on HUD cards (Tracker coins/hr, Fishing, Foraging, Slayer, Diana). Off: no lines. */
	public boolean cardSparklines = true;
	/**
	 * Low-FPS mode (PF6, 4.0.0-beta.27): when FPS stays under 30 for 10 s, the wisp sphere, hitbox outlines,
	 * HUD rebuilds, coins/hr flash and toast slide get lighter until FPS stays at 40+ for 10 s. Off: never.
	 */
	public boolean lowFpsMode = true;
	/** Cards on the dashboard Home page, in order (V9, 3.49.0). Null = the starting six ({@code HomeLayout.DEFAULT}). Names of {@code gui.HomeCard}. */
	public java.util.List<String> homeCards = null;
	public enum HudStyle { CARDS, CLASSIC }
	/** CARDS: rounded cards (3.0.0). CLASSIC: the text-on-a-dark-box HUD of 2.x. */
	public HudStyle hudStyle = HudStyle.CARDS;
	/** HUD background opacity in percent, 0 to 100 (3.19.0, Tige's request of 2026-11-27). 85 = the 3.0.0 look. Text is never faded. */
	public int hudOpacity = 85;
	/** Base theme of the dashboard and HUD cards (V1, 3.43.0). Old config files get Dark, the 3.0.0 look. */
	public dev.tige.coaltracker.gui.Theme.Base themeBase = dev.tige.coaltracker.gui.Theme.Base.DARK;
	/** Accent colour as RGB (V1, 3.43.0). Default amber, the 3.0.0 accent. */
	public int accentColor = dev.tige.coaltracker.gui.Theme.DEFAULT_ACCENT;
	/** Toast notifications (V2, 3.44.0): mod notices as cards on screen. Off: notices go to chat as before. */
	public boolean toasts = true;
	/** Seconds a toast stays (2 to 30) and how many stack at once (1 to 5). */
	public int toastSeconds = 5;
	public int toastMax = 3;
	/** Per notice kind (ToastKind name): true = the chat line is sent too while toasts are on. Missing = toast only. */
	public java.util.Map<String, Boolean> toastAlsoChat = new java.util.LinkedHashMap<>();
	/** Notice kinds switched off in Settings > Notifications (3.81.0, ToastKind names; add-only). */
	public java.util.Set<String> noticesOff = new java.util.LinkedHashSet<>();
	/** What the Account page last read for each SkyBlock profile (by profile id; "" before one is known). */
	public java.util.Map<String, dev.tige.coaltracker.profile.AccountSnapshot> account = new java.util.LinkedHashMap<>();

	// Missing accessories finder (3.1.0, Tige's answers of 2026-11-22).
	public dev.tige.coaltracker.accessories.MissingList.Sort accessorySort = dev.tige.coaltracker.accessories.MissingList.Sort.CHEAPEST;
	/** Off: the next tier of each family. On: only each family's top tier. */
	public boolean accessoryMaxTierOnly = false;
	/** Sort soulbound accessories as costing nothing. */
	public boolean accessorySoulboundFree = false;
	public boolean accessoryHideSoulbound = false;
	public boolean accessoryHideRift = false;
	public boolean accessoryShowDiscontinued = false;
	/** List Recombobulator 3000 upgrades of owned accessories (3.1.1). */
	public boolean accessoryShowRecombs = true;
	/** Accessory Power plan: a new tier's price minus what the replaced tier sells for on the AH (3.72.0, off by default). */
	public boolean accessoryPlanSellOldTier = false;
	/** Sack value panel beside an open sack menu (3.3.0). */
	public boolean sackPanel = true;
	/** Panel beside an open minion menu (3.28.1). */
	public boolean minionPanel = true;
	/** Forge profit ledger (3.25.0, idea E3): follow the tab list forge slots and log each forge. */
	public boolean forgeLedger = true;
	/** Chat line with the profit when a forge is collected. */
	public boolean forgeChat = true;
	/** Buying price for forge inputs: "BUY_ORDER" (Bazaar buy order, default) or "INSTABUY" (Tige asked for both, switchable). */
	public String forgeBuy = "BUY_ORDER";
	/** Quick Forge time cut in percent; 30 = level 20 (capture-20261123-164226). Updated from the HotM menu. */
	public double forgeQuickPct = 30;
	/** "What to forge": only items that sell on the Bazaar. */
	public boolean forgeRankBazaarOnly = false;
	/** "What to forge" order: false = profit per slot-hour (default), true = profit per forge. */
	public boolean forgeRankByForge = false;
	/** "What to forge": hide recipes under 10 minutes (drill parts rank absurdly high per slot-hour). */
	public boolean forgeRankHideQuick = true;
	/** "What to mine" (3.57.0, idea M19): newest sessions per row (default 10, like goal ETA). */
	public int mineNowSessions = 10;
	/** "What to mine": sessions shorter than this many minutes are left out. */
	public int mineNowMinMinutes = 10;
	/** "What to mine": rows per mining method instead of per main material. */
	public boolean mineNowByMethod = false;
	/** "What now" (idea G37, 4.0.0-beta.47): how long the player has, in minutes. */
	public int whatNowMinutes = 60;
	/** Craft profit (3.31.0, idea E13): ingredient buying price, "BUY_ORDER" (default) or "INSTABUY". */
	public String craftBuy = "BUY_ORDER";
	/** Craft an ingredient when that is cheaper than buying it (Tige's answer, 2026-11-29). */
	public boolean craftSubCraft = true;
	/** Hide recipes whose collection tier is below what the recipe needs (from collection menus read). */
	public boolean craftHideLocked = true;
	/** Hide recipes whose collection was never read. */
	public boolean craftHideUnknown = false;
	/** Only Bazaar items (default): Auction House lowest BINs gave nonsense margins (upgraded listings, no volume). */
	public boolean craftBazaarOnly = true;
	/** Hide Bazaar outputs that moved fewer items than this in the last week (0 = off). */
	public long craftMinWeekly = 1000;
	public boolean craftCrafts = true;
	/** NPC shop trades in the ranking (Tige's answer, 2026-11-29). */
	public boolean craftShops = true;
	/** Only what can be made from your Storage + Sacks. */
	public boolean craftFromStock = false;
	/** "Craft cost · profit" line in item list tooltips. */
	public boolean craftTooltip = true;
	/** Storage memory (3.20.0): remember Ender Chest pages, backpacks and the Personal Vault when opened. */
	public boolean storageMemory = true;
	/** Storage memory also keeps the player's inventory (3.20.0). */
	public boolean storageInventory = true;
	/** Search bar under open storage menus that highlights matching slots (3.20.0). */
	public boolean storageSearchBar = true;
	/** Storage preview drawn over Hypixel's Storage menu (3.23.0). */
	public boolean storageOverlay = true;
	/** Item list beside menus (3.21.0). The item list key (O) toggles it inside menus. */
	public boolean itemList = true;
	/** Item list sort: NAME, RARITY or PRICE. */
	public String itemListSort = "NAME";
	/** Item list category filter (RepoItem.Category name), or "" for all. */
	public String itemListCategory = "";
	/** Item list rarity filter, or "" for any. */
	public String itemListRarity = "";
	/** Show prices and how many you own in item list tooltips. */
	public boolean itemListPrices = true;
	/** List cosmetics (skins, pet skins, dyes, furniture) in the item list (3.21.3). */
	public boolean itemListCosmetics = true;
	/** Also show the item list in the player's own inventory (it always shows in chest menus when on). */
	public boolean itemListInventory = true;

	/** Spotify Now playing card (3.22.0): false = every island and off SkyBlock; true = only {@link #spotifyIslands}. */
	public boolean spotifyOnlyPickedIslands = false;
	/** Islands (tab list area names, or "Outside SkyBlock") where the card shows when only picked islands are on. */
	public java.util.List<String> spotifyIslands = new java.util.ArrayList<>();

	/** Hours to Afford wishlist (3.41.0, idea E10). */
	public java.util.List<dev.tige.coaltracker.afford.AffordItem> affordList = new java.util.ArrayList<>();
	/** Last purse read from the sidebar, per profile id ("" = no profile known). */
	public java.util.Map<String, dev.tige.coaltracker.afford.Afford.Purse> affordPurse = new java.util.LinkedHashMap<>();
	/** "Afford: 3h 24m Mining" line in item list tooltips. */
	public boolean affordTooltip = true;

	public int configVersion = 0; // old files lack this field, so they load as 0

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("coaltracker.json");
	}

	static void migrateCollectionGoals(java.util.List<dev.tige.coaltracker.goals.Goal> goals) {
		for (var g : goals) if ((dev.tige.coaltracker.goals.Goal.COLLECTION + "INK_SACK").equals(g.what)) g.what = dev.tige.coaltracker.goals.Goal.COLLECTION + "INK_SACK:4";
	}

	public static Config load() {
		try {
			Path p = path();
			if (Files.exists(p)) {
				Config c = GSON.fromJson(Files.readString(p), Config.class);
				if (c != null) {
					c.normalize();
					if (c.configVersion < 2) { c.idleSeconds = 30; c.configVersion = 2; c.save(); }
					// 2.23.2: fishing ends after 3 minutes, not the 5 that 2.23.0 / 2.23.1 saved.
					if (c.configVersion < 3) { if (c.fishingEndMinutes == 5) c.fishingEndMinutes = 3; c.configVersion = 3; c.save(); }
					// 3.16.0: collection goals use Hypixel's collection ids; Lapis was saved as plain INK_SACK.
					if (c.configVersion < 4) {
						migrateCollectionGoals(c.goals);
						for (var list : c.profileGoals.values()) migrateCollectionGoals(list);
						c.configVersion = 4;
						c.save();
					}
					return c;
				}
			}
		} catch (Exception e) {
			// Audit P5 (3.62.0): keep the unreadable file instead of overwriting it with defaults, so nothing is lost for good.
			try {
				Path p = path();
				Path aside = p.resolveSibling(p.getFileName() + ".broken-" + System.currentTimeMillis());
				Files.copy(p, aside, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				Mod.LOG.warn("Could not read coaltracker config; kept it as {} and using defaults", aside.getFileName(), e);
			} catch (Exception copyFailed) {
				Mod.LOG.warn("Could not read coaltracker config, using defaults", e);
			}
		}
		Config c = new Config();
		c.configVersion = 4;
		c.save();
		return c;
	}

	/** Fills missing or broken values after reading a file (old versions, hand edits, a settings import). */
	public void normalize() {
		if (this.priceMode == null) this.priceMode = PriceMode.INSTASELL;
		if (this.extraAreas == null) this.extraAreas = new java.util.ArrayList<>();
		if (this.priceModeByMaterial == null) this.priceModeByMaterial = new java.util.HashMap<>();
		this.priceModeByMaterial.values().removeIf(java.util.Objects::isNull);
		if (this.sellFromByMaterial == null) this.sellFromByMaterial = new java.util.HashMap<>(java.util.Map.of("HARD_STONE", "CONCENTRATED_STONE"));
		this.sellFromByMaterial.values().removeIf(java.util.Objects::isNull);
		if (this.sellExactByMaterial == null) this.sellExactByMaterial = new java.util.HashMap<>();
		this.sellExactByMaterial.values().removeIf(java.util.Objects::isNull);
		if (this.priceRefreshSeconds < 10) this.priceRefreshSeconds = 10;
		if (this.hud == null) this.hud = new java.util.LinkedHashMap<>();
		if (this.chartStyle == null) this.chartStyle = ChartStyle.PIE;
		if (this.hudStyle == null) this.hudStyle = HudStyle.CARDS;
		if (this.accessorySort == null) this.accessorySort = dev.tige.coaltracker.accessories.MissingList.Sort.CHEAPEST;
		if (this.account == null) this.account = new java.util.LinkedHashMap<>();
		this.account.values().removeIf(java.util.Objects::isNull);
		if (this.affordList == null) this.affordList = new java.util.ArrayList<>();
		this.affordList.removeIf(e -> e == null || (e.id == null && e.coins <= 0));
		if (this.affordPurse == null) this.affordPurse = new java.util.LinkedHashMap<>();
		this.affordPurse.entrySet().removeIf(en -> en.getKey() == null || en.getValue() == null);
		if (this.goals == null) this.goals = new java.util.ArrayList<>();
		this.goals.removeIf(g -> g == null || g.what == null || g.target <= 0);
		if (this.lifetimeScope == null) this.lifetimeScope = LifetimeScope.ALL;
		if (this.profileGoals == null) this.profileGoals = new java.util.LinkedHashMap<>();
		this.profileGoals.values().removeIf(java.util.Objects::isNull);
		for (var list : this.profileGoals.values()) list.removeIf(g -> g == null || g.what == null || g.target <= 0);
		if (this.knownProfiles == null) this.knownProfiles = new java.util.LinkedHashMap<>();
		this.knownProfiles.values().removeIf(pi -> pi == null || pi.id == null);
		if (this.lastProfile != null && this.lastProfile.id == null) this.lastProfile = null;
		this.hud.values().removeIf(java.util.Objects::isNull);
		for (dev.tige.coaltracker.hud.HudPlacement hp : this.hud.values()) hp.scale = dev.tige.coaltracker.hud.HudLayout.clampScale(hp.scale);
		if (this.hudLayouts == null) this.hudLayouts = new java.util.LinkedHashMap<>();
		this.hudLayouts.entrySet().removeIf(en -> en.getKey() == null || en.getValue() == null);
		for (var layout : this.hudLayouts.values()) {
			layout.values().removeIf(java.util.Objects::isNull);
			for (dev.tige.coaltracker.hud.HudPlacement hp : layout.values()) hp.scale = dev.tige.coaltracker.hud.HudLayout.clampScale(hp.scale);
		}
		this.clampEfficiency();
		if (this.fiestaConfirmedTerm == null) this.fiestaConfirmedTerm = "";
		if (this.eventLeads == null) this.eventLeads = new java.util.LinkedHashMap<>();
		this.eventLeads.values().removeIf(v -> v == null || v < 0);
		if (this.dailiesOff == null) this.dailiesOff = new java.util.ArrayList<>();
		if (this.luckCreatures == null) this.luckCreatures = new java.util.ArrayList<>(java.util.List.of("Lord Jawbus", "Thunder", "Plhlegblast", "Ragnarok", "Fiery Scuttler"));
		if (this.discordWebhook == null) this.discordWebhook = "";
		if (this.discordPcName == null) this.discordPcName = "";
		this.discordMinMinutes = Math.max(0, Math.min(240, this.discordMinMinutes));
		if (this.spotifyIslands == null) this.spotifyIslands = new java.util.ArrayList<>();
		this.spotifyIslands.removeIf(java.util.Objects::isNull);
		if (this.fishingEndMinutes < 1) this.fishingEndMinutes = 3;
		if (this.foragingEndMinutes < 1) this.foragingEndMinutes = 3;
		if (this.slayerEndMinutes < 1) this.slayerEndMinutes = 5;
		if (this.dianaEndMinutes < 1) this.dianaEndMinutes = 5;
		if (this.rareDropToastMin < -1) this.rareDropToastMin = 1_000_000;
		if (this.rareDropScreenshotMin < 0) this.rareDropScreenshotMin = 10_000_000;
		if (this.rareDropHideUnder < 0) this.rareDropHideUnder = 0;
		if (this.dianaSince == null) this.dianaSince = new java.util.LinkedHashMap<>();
		if (this.dungeonEndMinutes < 1) this.dungeonEndMinutes = 5;
		if (this.slayerLevels == null) this.slayerLevels = new java.util.LinkedHashMap<>();
		if (this.slayerMeters == null) this.slayerMeters = new java.util.LinkedHashMap<>();
		if (this.homeCards != null) this.homeCards.removeIf(java.util.Objects::isNull);
		if (this.themeBase == null) this.themeBase = dev.tige.coaltracker.gui.Theme.Base.DARK;
		this.accentColor &= 0xFFFFFF;
		if (this.toastAlsoChat == null) this.toastAlsoChat = new java.util.LinkedHashMap<>();
		if (this.noticesOff == null) this.noticesOff = new java.util.LinkedHashSet<>();
		if (this.toastSeconds < 2 || this.toastSeconds > 30) this.toastSeconds = 5;
		if (this.toastMax < 1 || this.toastMax > 5) this.toastMax = 3;
		// 3.53.0: a settings import (G32) can carry hand-edited files, so guard the rest too.
		if (this.priceAlerts == null) this.priceAlerts = new java.util.ArrayList<>();
		this.priceAlerts.removeIf(java.util.Objects::isNull);
		if (this.menuSkill == null) this.menuSkill = "ALL";
		if (this.hiddenSkills == null) this.hiddenSkills = new java.util.LinkedHashSet<>();
		if (this.pinnedPages == null) this.pinnedPages = new java.util.ArrayList<>();
		this.pinnedPages.removeIf(java.util.Objects::isNull);
		if (this.recentPages == null) this.recentPages = new java.util.ArrayList<>();
		this.recentPages.removeIf(java.util.Objects::isNull);
		this.hiddenSkills.removeIf(java.util.Objects::isNull);
		if (this.forgeBuy == null) this.forgeBuy = "BUY_ORDER";
		if (this.craftBuy == null) this.craftBuy = "BUY_ORDER";
		if (this.itemListSort == null) this.itemListSort = "NAME";
		if (this.itemListCategory == null) this.itemListCategory = "";
		if (this.itemListRarity == null) this.itemListRarity = "";
		if (this.lastRecapShownId == null) this.lastRecapShownId = "";
		if (this.cooldownItemId == null) this.cooldownItemId = "";
		if (this.extraAreas != null) this.extraAreas.removeIf(java.util.Objects::isNull);
		if (this.dailiesOff != null) this.dailiesOff.removeIf(java.util.Objects::isNull);
		if (this.luckCreatures != null) this.luckCreatures.removeIf(java.util.Objects::isNull);
		if (this.foragingAreas == null || this.foragingAreas.isEmpty()) this.foragingAreas = new java.util.ArrayList<>(java.util.List.of("Galatea", "Moonglade Marsh", "Torrhus Canyon"));
	}

	/** Copies every saved field of {@code other} into this object, so code holding {@code Mod.cfg} sees the new values (settings import, 3.53.0). */
	public void copyFrom(Config other) {
		for (java.lang.reflect.Field f : Config.class.getDeclaredFields()) {
			int m = f.getModifiers();
			if (java.lang.reflect.Modifier.isStatic(m) || java.lang.reflect.Modifier.isTransient(m)) continue;
			try {
				f.setAccessible(true);
				f.set(this, f.get(other));
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	/** The settings as a JSON tree, in the same form as config/coaltracker.json. */
	public com.google.gson.JsonObject toJsonTree() {
		return GSON.toJsonTree(this).getAsJsonObject();
	}

	/** Reads settings from a JSON tree and fixes missing values; no migrations, nothing saved. */
	public static Config fromJsonTree(com.google.gson.JsonObject o) {
		Config c = GSON.fromJson(o, Config.class);
		if (c == null) c = new Config();
		c.normalize();
		return c;
	}

	/** Keeps the efficiency settings in sensible ranges. */
	public void clampEfficiency() {
		effIdleSeconds = Math.max(5, Math.min(600, effIdleSeconds));
		if (!(effMoveBlocks >= 0.5) || effMoveBlocks > 50) effMoveBlocks = 3.0;
		effBurstTimeoutSeconds = Math.max(1, Math.min(60, effBurstTimeoutSeconds));
		effTransitionSeconds = Math.max(0, Math.min(30, effTransitionSeconds));
		effPauseMinutes = Math.max(1, Math.min(120, effPauseMinutes));
		if (effHudLines == null) effHudLines = new java.util.ArrayList<>(java.util.List.of("CURRENT", "EFFICIENCY", "ACTIVE_PERCENT", "BLOCKS_PER_ACTIVE_MINUTE", "PROFIT_PER_ACTIVE_HOUR"));
		effHudLines.removeIf(java.util.Objects::isNull);
	}

	/** The efficiency thresholds in the form the tracker uses. */
	public dev.tige.coaltracker.efficiency.EfficiencySettings efficiency() {
		return new dev.tige.coaltracker.efficiency.EfficiencySettings(effIdleSeconds * 1000L, effMoveBlocks,
				effBurstTimeoutSeconds * 1000L, effTransitionSeconds * 1000L, effPauseMinutes * 60_000L, effWaitingOnLoading);
	}

	/** Writes the settings on the background thread. */
	/** Pushes the theme settings into {@link dev.tige.coaltracker.gui.Theme}. */
	public void applyTheme() {
		dev.tige.coaltracker.gui.Theme.apply(themeBase, accentColor);
	}

	public void save() {
		final String json;
		final Path p;
		try {
			json = GSON.toJson(this);
			p = path();
		} catch (Exception e) {
			Mod.LOG.warn("Could not save coaltracker config", e);
			return;
		}
		IoThread.run(() -> {
			try {
				dev.tige.coaltracker.core.SafeFiles.write(p, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save coaltracker config", e);
			}
		});
	}
}
