package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Ui.Weight;
import dev.tige.coaltracker.hud.HudEditScreen;
import dev.tige.coaltracker.hud.HudManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.tige.coaltracker.gui.DashboardCharts.*;

/**
 * The SkyCompanion window (3.0.0 look): a sidebar with the logo, version and grouped pages; a top
 * bar with search, the Session / Lifetime switch, the HUD editor and close; and one scrolling page.
 * Pages are lists of rows built by {@link Pages}; this screen lays them out as cards (settings flow
 * in two columns, lists sit on panels), draws them and passes clicks on. It never calculates
 * anything itself. Rows are rebuilt and laid out twice a second, so drawing a frame builds no
 * strings.
 */
public class DashboardScreen extends Screen implements Pages.Actions {
	static final int REFRESH_TICKS = 10;
	/**
	 * Audit A10 (3.62.0): pages whose numbers do not move second by second are rebuilt every 2 s instead of
	 * twice a second. Clicks, typing and finished background reads still rebuild them at once.
	 */
	static final int SLOW_REFRESH_TICKS = 40;
	static final java.util.Set<Pages.Page> SLOW_PAGES = java.util.EnumSet.of(
			Pages.Page.SETTINGS, Pages.Page.MINING_SETTINGS, Pages.Page.PROGRESSION, Pages.Page.ITEM_LIST, Pages.Page.STORAGE,
			Pages.Page.BACKUPS, Pages.Page.HEALTH, Pages.Page.CHECKS, Pages.Page.RULES, Pages.Page.ACCESSORIES, Pages.Page.CRAFT_PROFIT, Pages.Page.WHAT_TO_FORGE,
			Pages.Page.FORGE_LEDGER, Pages.Page.ROUTES, Pages.Page.WRONG_GEAR, Pages.Page.ACCOUNT, Pages.Page.SACKS, Pages.Page.MINIONS,
			Pages.Page.TROPHY_FISH, Pages.Page.COMPARE, Pages.Page.AFFORD, Pages.Page.MINE_NOW, Pages.Page.WHAT_NOW, Pages.Page.UPGRADES,
			Pages.Page.HISTORY, Pages.Page.ANALYTICS, Pages.Page.ACCOUNT_HISTORY, Pages.Page.FISHING_HISTORY, Pages.Page.FISHING_ANALYTICS,
			Pages.Page.FORAGING_HISTORY, Pages.Page.FORAGING_ANALYTICS, Pages.Page.SLAYER_HISTORY, Pages.Page.SLAYER_ANALYTICS,
			Pages.Page.DUNGEON_HISTORY, Pages.Page.DUNGEON_ANALYTICS, Pages.Page.DIANA_HISTORY, Pages.Page.DIANA_ANALYTICS);
	static final int GROUP_ROW = 13;
	/** Group heading height; shrinks with the page rows when the window is short (3.1.0: twelve pages). */
	int groupRow = GROUP_ROW;
	/** False on short windows, where the page list needs the space of the status pill at the bottom of the sidebar. */
	boolean showStatus = true;
	static final int TOP_BAR = 28;
	/** Height of the "All / Mining / Fishing" switch under the logo (3.12.0). */
	static final int SKILL_H = 20;
	/** 3.40.0: the skill switch is a drop-down (six tabs no longer fit the sidebar). */
	/** CH1 (3.100.0): All skills, then every skill in the skill table's order. */
	static final String[] ALL_SKILL_LABELS = skillChoices(true);
	static final String[] ALL_SKILL_VALUES = skillChoices(false);
	/** The skill drop-down's entries: All plus every skill not hidden in the first-run setup (UX1). */
	String[] skillLabels = ALL_SKILL_LABELS, skillValues = ALL_SKILL_VALUES;

	static String[] skillChoices(boolean labels) {
		dev.tige.coaltracker.data.Activity[] all = dev.tige.coaltracker.data.Activity.values();
		String[] out = new String[all.length + 1];
		out[0] = labels ? "All skills" : "ALL";
		for (int i = 0; i < all.length; i++) out[i + 1] = labels ? all[i].label : all[i].name();
		return out;
	}

	/** Drops skills hidden in the first-run setup from the skill drop-down (UX1). */
	private void syncSkills() {
		List<String> l = new ArrayList<>(), v = new ArrayList<>();
		for (int i = 0; i < ALL_SKILL_VALUES.length; i++) {
			if (i > 0 && Pages.hiddenSkill(Pages.Group.valueOf(ALL_SKILL_VALUES[i]))) continue;
			l.add(ALL_SKILL_LABELS[i]);
			v.add(ALL_SKILL_VALUES[i]);
		}
		if (v.size() != skillValues.length) {
			skillLabels = l.toArray(String[]::new);
			skillValues = v.toArray(String[]::new);
		}
	}
	static final int PAGE_HEAD = 34;
	static final int GAP = 8;
	static final int CARD_PAD = 8;
	static final int LIST_PAD = 8;
	static final int TOGGLE_W = 20, TOGGLE_H = 11;
	static final int BUTTON_H = 18;

	/** V9 (3.49.0): the first open after starting the game shows Home; later opens remember the last page. */
	static Pages.Page lastPage = Pages.Page.HOME;

	/** The dashboard opens on the first-run setup's first step next (UX1, 3.111.0). */
	public static void openSetup() {
		SetupPages.step = 0;
		lastPage = Pages.Page.SETUP;
	}

	/** The page the dashboard opens on next (commands that open a page). */
	public static void openOn(Pages.Page p) {
		lastPage = normalize(p);
	}

	Pages.Page page = lastPage;
	private List<Row> rows = List.of();
	Row.Card status = new Row.Card("", "", Theme.MUTED);
	String statusText = "";
	private int refreshIn = 0;
	int scroll = 0;
	String query = "";
	boolean searchFocused = false;
	private int draggingIndex = -1;
	int ticks = 0;

	enum Kind { TITLE, CONTROL, TILES, LIST, GRAPH, PIE, BUTTONS, GRID, HOME, LOADOUT, STEPPER, TABS, AVATAR }

	/** Width of a storage chest card (3.20.0): nine 18 px slots and padding. */
	static final int GRID_W = 9 * 18 + 16;
	/** The remembered item under the mouse this frame, shown as a tooltip after the page is drawn. */
	net.minecraft.world.item.ItemStack tipStack = null;
	/** The "where does this number come from" lines of the number under the mouse this frame (AC2), shown while Shift is held. */
	Row.Source tipSource = null;
	/** The last source built and its lines, so holding Shift does not rebuild them every frame. */
	private Row.Source shownSource = null;
	private List<net.minecraft.network.chat.Component> shownLines = List.of();

	/** One laid-out row: where it sits in the page (before scrolling) and its wrapped text. */
	record Item(Row row, Kind kind, int x, int y, int w, int h, List<String> label, List<String> desc,
			List<net.minecraft.network.chat.Component> more) {
		Item(Row row, Kind kind, int x, int y, int w, int h, List<String> label, List<String> desc) {
			this(row, kind, x, y, w, h, label, desc, List.of());
		}
	}

	/** True while either Shift key is held. */
	boolean shiftDown() {
		return minecraft != null && minecraft.hasShiftDown();
	}

	/** Width of the Shift tooltip of a setting's description (SH1). */
	static final int HELP_W = 220;
	/** Room kept after a control's name for the small Shift mark (SH1). */
	static final int HELP_MARK_W = 10;
	/** The description of the setting under the mouse this frame (SH1), shown while Shift is held. */
	List<net.minecraft.network.chat.Component> tipHelp = null;

	record Rect(int x, int y, int w, int h) {}

	final List<Item> items = new ArrayList<>();
	/** Draws loadouts, tabs, steppers and storage grids (CH2). */
	final DashboardWidgets widgets = new DashboardWidgets(this);
	/** The open drop-down list (CH2). */
	final DashboardDropdown drops = new DashboardDropdown(this);
	/** The Home page grid (CH2). */
	final DashboardHome home = new DashboardHome(this);
	/** Sidebar, top bar, skill list and job bar (CH2). */
	final DashboardChrome chrome = new DashboardChrome(this);
	/** Draws one row of the page (CH2). */
	final DashboardRows rowPainter = new DashboardRows(this);

	/** The screen's font, for the helper classes (Screen.font is protected). */
	net.minecraft.client.gui.Font font() {
		return font;
	}

	/** The game, for the helper classes (Screen.minecraft is protected). */
	net.minecraft.client.Minecraft mc() {
		return minecraft;
	}

	// Motion polish (V5, 3.46.0). Only used while the Animations setting is on.
	/** When the current page was opened: content fades and slides in, tiles count up from zero. */
	long pageShownAt = Motion.now();
	/** Big-number tiles by item index and label, gliding to each new value. */
	final java.util.Map<String, Motion.Count> counts = new java.util.HashMap<>();
	/** When the open drop-down or the skill list was opened, for the reveal. */
	long dropShownAt = 0, skillShownAt = 0;

	private void pageShown() {
		pageShownAt = Motion.now();
		counts.clear();
	}
	private final List<Rect> panels = new ArrayList<>();
	private int contentHeight = 0;

	// Window rectangle, worked out from the screen size so it fits any GUI scale.
	int x0, y0, x1, y1;
	int navRow = 16;

	public DashboardScreen() {
		super(Component.literal("SkyCompanion"));
		// First-run setup (UX1, 3.111.0): every open goes to the setup until it is finished or skipped.
		if (Mod.cfg != null && !Mod.cfg.setupDone) page = Pages.Page.SETUP;
	}

	/** Where closing goes: the SkyCompanion title or pause menu that opened it (3.92.0); null closes to the game as before. */
	private net.minecraft.client.gui.screens.Screen back;

	/** Opens the dashboard so that closing it goes back to {@code screen}. */
	public DashboardScreen returningTo(net.minecraft.client.gui.screens.Screen screen) {
		back = screen;
		return this;
	}

	/** Opens on a given page (used by the test preview). */
	public DashboardScreen(Pages.Page start) {
		this();
		page = normalize(start);
	}

	/**
	 * Audit U2 (3.64.0): a skill's own History / Analytics page is shown as History or Analytics with that
	 * skill picked in the sidebar (Account History and Compare Skills are History / Analytics under All).
	 */
	static Pages.Page normalize(Pages.Page p) {
		if (p == Pages.Page.OVERVIEW) return Pages.Page.PROFIT; // folded into the Profit Tracker (3.77.0)
		// Moved into the Settings tabs (3.78.0).
		if (p == Pages.Page.SPOTIFY || p == Pages.Page.MINING_SETTINGS) {
			SystemPages.settingsTab = p == Pages.Page.SPOTIFY ? SystemPages.TAB_CONNECTIONS : SystemPages.TAB_TRACKING;
			return Pages.Page.SETTINGS;
		}
		if (p == null || !Pages.MERGED.contains(p)) return p;
		Mod.cfg.menuSkill = p.group.skill ? p.group.name() : null;
		return Pages.sidebarPage(p);
	}

	@Override
	protected void init() {
		int w = Math.min(width - 20, 640), h = Math.min(height - 20, 390);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		x1 = x0 + w;
		y1 = y0 + h;
		if (!Pages.visible(page) && page != Pages.Page.SETUP) page = Pages.Page.PROFIT;
		if (!filtersApplied && PageMemory.loaded()) {
			applyFilters();
			filtersApplied = true;
		}
		if (shownKey == null && query.isEmpty()) query = arrivingQuery(page); // NV4: reopening keeps the item search
		layoutNav();
		Pages.opened(page);
		drops.closeDrop();
		refresh();
	}

	/** Sizes the sidebar rows to the pages shown; again after the setup hides or shows a skill (UX1). */
	private void layoutNav() {
		syncSkills();
		int h = y1 - y0;
		List<Pages.NavEntry> entries = nav = Pages.navEntries();
		int pages = Math.max(1, entries.size()), groups = 0;
		String last = null;
		for (Pages.NavEntry n : entries) if (!n.section().equals(last)) { last = n.section(); groups++; }
		int navSpace = h - 48 - 26 - SKILL_H;
		groupRow = GROUP_ROW;
		navRow = (navSpace - groups * groupRow) / pages;
		if (navRow < 12) {
			groupRow = 10;
			navRow = (navSpace - groups * groupRow) / pages;
		}
		navRow = Math.max(10, Math.min(16, navRow));
		showStatus = 44 + SKILL_H + groups * groupRow + pages * navRow <= h - 28;
		navHeight = groups * groupRow + pages * navRow + 4;
		navScroll = Math.max(0, Math.min(navScroll, navMax()));
	}

	/** The sidebar rows (pinned and recent included) the nav was last sized for; drawn and clicked from this list. */
	List<Pages.NavEntry> nav = List.of();

	boolean searching() {
		// On the Storage page the box searches items instead of settings (3.20.0).
		return !query.isBlank() && page != Pages.Page.STORAGE && page != Pages.Page.AFFORD;
	}

	@Override
	public String query() {
		return query;
	}

	@Override
	public void clearQuery() {
		query = "";
		searchFocused = false;
	}

	/** The page heading, worked out when the page is rebuilt rather than every frame. */
	private String headTitle = "", headDesc = "", headChip = null;
	private int headTitleW = 0, headChipW = 0, headChipColor = 0, headChipText = 0;

	private void refreshHeading() {
		Pages.Page shown = Pages.resolved(page);
		headTitle = shown.title;
		headDesc = shown.description;
		headTitleW = Ui.width(headTitle, Weight.SEMIBOLD, Ui.Size.MEDIUM);
		Pages.Group f = Pages.skillFilter();
		if (f != null) {
			headChip = f.title;
			headChipColor = ProfitPages.skillTextColor(ProfitPages.activityOf(f));
		} else if (ProfitPages.SKILL_AWARE.contains(shown)) {
			headChip = "All skills";
			headChipColor = Theme.MUTED;
		} else {
			headChip = null;
		}
		headChipW = headChip == null ? 0 : Ui.width(headChip, Weight.SEMIBOLD, Ui.Size.SMALL);
		headChipText = headChip == null ? 0 : Theme.onTint(headChipColor, 0x30); // V33: readable on its own tint
	}

	void refresh() {
		if (!Pages.navEntries().equals(nav)) layoutNav();
		refreshHeading();
		// NV4: arriving at another place (page, skill, Settings tab) lands where that place was left.
		String k = placeKey();
		if (!java.util.Objects.equals(k, shownKey)) {
			shownKey = k;
			if (k != null) scroll = pageMemory.scroll(k);
		}
		rows = searching() ? searchRows(query) : Pages.build(page, this);
		status = Pages.status();
		statusText = Ui.fit(status.value(), Weight.SEMIBOLD, Theme.NAV_WIDTH - 36);
		refreshIn = searching() || SLOW_PAGES.contains(page) ? SLOW_REFRESH_TICKS : REFRESH_TICKS;
		layout();
		scroll = Math.max(0, Math.min(scroll, maxScroll()));
	}

	@Override
	public void tick() {
		ticks++;
		if (--refreshIn <= 0 && draggingIndex < 0 && drops.dropItem < 0) refresh();
	}

	// ---- Pages.Actions ---------------------------------------------------------------------------

	@Override
	public void openHudEditor() {
		minecraft.gui.setScreen(new HudEditScreen(Mod.cfg));
	}

	@Override
	public void openItemList() {
		minecraft.gui.setScreen(new dev.tige.coaltracker.itemlist.ItemBrowserScreen(this));
	}

	@Override
	public void editNumber(String heading, String label, int value, java.util.function.IntConsumer save) {
		minecraft.gui.setScreen(new NumberEditScreen(this, heading, label, value, save));
	}

	@Override
	public void editCoords(String heading, String name, int[] xyz, CoordsEditScreen.Save save) {
		minecraft.gui.setScreen(new CoordsEditScreen(this, heading, name, xyz, save));
	}

	@Override
	public String accountName() {
		return minecraft == null ? null : minecraft.getUser().getName();
	}

	@Override
	public String accountUuid() {
		return minecraft == null || minecraft.getUser().getProfileId() == null ? null : minecraft.getUser().getProfileId().toString();
	}

	@Override
	public void editColour(int rgb, java.util.function.IntConsumer save) {
		minecraft.gui.setScreen(new ColourEditScreen(this, rgb, save));
	}

	@Override
	public void lookChanged() {
		if (minecraft.player != null) HudManager.rebuild(minecraft);
		statusText = Ui.fit(status.value(), Weight.SEMIBOLD, Theme.NAV_WIDTH - 36);
		layoutNav();
		layout();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		// V25: the HUD and other screens keep the player's own accent.
		Theme.useAccent(Mod.cfg.accentColor);
		// NV4: the page memory (scroll, item search, filters) is saved whenever the dashboard closes.
		storeFilters();
		PageMemory.save();
		super.removed();
	}

	/** V25: the dashboard accent is the sidebar skill's colour (one int compare a frame, no allocation). */
	static void syncSkillAccent() {
		int want = 0xFF000000 | SkillColors.dashboardAccent(Mod.cfg.skillColors, ProfitPages.activityOf(Pages.skillFilter()), Mod.cfg.accentColor);
		if (Theme.ACCENT != want) Theme.useAccent(want);
	}

	@Override
	public void onClose() {
		lastPage = page;
		Mod.cfg.save();
		if (back != null) minecraft.gui.setScreen(back);
		else super.onClose();
	}

	// ---- search ----------------------------------------------------------------------------------

	/**
	 * Settings whose name or description contains what was typed, under their section titles,
	 * and a button for every page whose name matches.
	 */
	private List<Row> searchRows(String q) {
		String needle = q.trim().toLowerCase(Locale.ROOT);
		List<Row> out = new ArrayList<>();
		List<Row.Button> pageButtons = new ArrayList<>();
		for (Pages.Page p : Pages.visiblePages()) {
			if (p.title.toLowerCase(Locale.ROOT).contains(needle)) pageButtons.add(new Row.Button("Open " + p.title, () -> openPage(p)));
		}
		if (!pageButtons.isEmpty()) {
			out.add(new Row.Title("Pages"));
			out.add(new Row.Buttons(pageButtons));
		}
		List<Row> all = new ArrayList<>(SystemPages.settingsAll(this));
		// Audit U3 (3.62.0): settings that live on feature pages (Routes, Goals, Buffs, Storage...) are found too,
		// under "<page> · <section>" titles.
		for (Pages.Page p : pagesWithControls()) {
			if (!Pages.visible(Pages.sidebarPage(p))) continue;
			List<Row> rows;
			try {
				rows = Pages.build(p, this);
			} catch (RuntimeException e) {
				continue;
			}
			all.add(new Row.Title(p.title));
			for (Row r : rows) all.add(r instanceof Row.Title t ? new Row.Title(p.title + " · " + t.text()) : r);
		}
		Row.Title section = null;
		boolean sectionShown = false;
		int found = 0;
		for (int i = 0; i < all.size(); i++) {
			Row r = all.get(i);
			if (r instanceof Row.Title t) {
				section = t;
				sectionShown = false;
				continue;
			}
			String label = controlLabel(r);
			if (label == null) continue;
			StringBuilder text = new StringBuilder(label);
			int j = i + 1;
			for (; j < all.size() && all.get(j) instanceof Row.Note n; j++) text.append(' ').append(n.text());
			if (!text.toString().toLowerCase(Locale.ROOT).contains(needle)) continue;
			if (!sectionShown && section != null) {
				out.add(section);
				sectionShown = true;
			}
			for (int k = i; k < j; k++) out.add(all.get(k));
			found++;
		}
		if (found == 0 && pageButtons.isEmpty()) out.add(new Row.Note("Nothing matches \"" + q.trim() + "\".", Theme.MUTED));
		return out;
	}

	/** Feature pages (not Settings, and not the pages where the search box searches items) that hold any switch, list or slider. */
	static List<Pages.Page> controlPages;

	private List<Pages.Page> pagesWithControls() {
		if (controlPages == null) {
			List<Pages.Page> out = new ArrayList<>();
			for (Pages.Page p : Pages.Page.values()) {
				if (p == Pages.Page.SETTINGS || p == Pages.Page.SETUP || p == Pages.Page.MINING_SETTINGS || p == Pages.Page.SPOTIFY || p == Pages.Page.STORAGE || p == Pages.Page.AFFORD) continue;
				try {
					for (Row r : Pages.build(p, this)) if (controlLabel(r) != null) { out.add(p); break; }
				} catch (RuntimeException e) {
					// a page that cannot be built here is simply not searched
				}
			}
			controlPages = out;
		}
		return controlPages;
	}

	static String controlLabel(Row r) {
		return switch (r) {
			case Row.Toggle t -> t.label();
			case Row.Dropdown c -> c.label();
			case Row.Slider s -> s.label();
			case Row.Swatches w -> w.label();
			default -> null;
		};
	}

	// ---- Remembered scroll and search per page (NV4, 4.0.0-beta.20) -----------------------------------

	/** Kept while the game runs and saved in page-memory.json, so reopening the dashboard, coming back to a page or restarting keeps its place. */
	static final PageMemory pageMemory = PageMemory.SAVED;
	/** True once the saved filters were put back (PG6), done once per game on the first dashboard open after loading. */
	private static boolean filtersApplied = false;

	/** Puts back the page filters that are not settings (PG6). A value that no longer fits is ignored. */
	static void applyFilters() {
		SystemPages.healthFilter = index(pageMemory.filter("healthFilter"), SystemPages.HEALTH_FILTERS.size(), SystemPages.healthFilter);
		SystemPages.checkFilter = index(pageMemory.filter("checkFilter"), SystemPages.CHECK_FILTERS.size(), SystemPages.checkFilter);
		CombatPages.dungeonRange = index(pageMemory.filter("dungeonRange"), 3, CombatPages.dungeonRange);
		var windows = dev.tige.coaltracker.analytics.SkillCompare.Window.values();
		HistoryPages.compareWindow = windows[index(pageMemory.filter("compareWindow"), windows.length, HistoryPages.compareWindow.ordinal())];
		LivePages.trophyMissingOnly = flag(pageMemory.filter("trophyMissingOnly"), LivePages.trophyMissingOnly);
		SystemPages.costShowAll = flag(pageMemory.filter("costShowAll"), SystemPages.costShowAll);
		YouPages.mpPlanAll = flag(pageMemory.filter("mpPlanAll"), YouPages.mpPlanAll);
	}

	/** Copies the page filters into the memory before it is saved. */
	static void storeFilters() {
		pageMemory.filter("healthFilter", Integer.toString(SystemPages.healthFilter));
		pageMemory.filter("checkFilter", Integer.toString(SystemPages.checkFilter));
		pageMemory.filter("dungeonRange", Integer.toString(CombatPages.dungeonRange));
		pageMemory.filter("compareWindow", Integer.toString(HistoryPages.compareWindow.ordinal()));
		pageMemory.filter("trophyMissingOnly", Boolean.toString(LivePages.trophyMissingOnly));
		pageMemory.filter("costShowAll", Boolean.toString(SystemPages.costShowAll));
		pageMemory.filter("mpPlanAll", Boolean.toString(YouPages.mpPlanAll));
	}

	static int index(String saved, int size, int fallback) {
		if (saved == null) return fallback;
		try {
			int i = Integer.parseInt(saved);
			return i >= 0 && i < size ? i : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	static boolean flag(String saved, boolean fallback) {
		return saved == null ? fallback : Boolean.parseBoolean(saved);
	}

	/** The place whose scroll is on screen now; null while searching settings or in the first-run setup. */
	private String shownKey = null;

	/** The remembered place shown now, or null when nothing should be remembered (settings search, setup). */
	String placeKey() {
		if (searching() || page == Pages.Page.SETUP) return null;
		boolean perSkill = ProfitPages.SKILL_AWARE.contains(page) || page == Pages.Page.HISTORY || page == Pages.Page.ANALYTICS;
		return PageMemory.key(page.name(), perSkill ? Mod.cfg.menuSkill : null, page == Pages.Page.SETTINGS ? SystemPages.settingsTab : -1);
	}

	/** Pages where the search box searches items; their search text is remembered too. */
	static boolean itemSearch(Pages.Page p) {
		return p == Pages.Page.STORAGE || p == Pages.Page.AFFORD;
	}

	/** The search text to show on arriving at {@code p}: its remembered item search, or nothing. */
	private static String arrivingQuery(Pages.Page p) {
		return itemSearch(p) ? pageMemory.query(p.name()) : "";
	}

	/** Called after the player scrolls or types: remembers this place's scroll and item search. */
	private void notePlace() {
		pageMemory.scroll(shownKey, scroll);
		if (itemSearch(page)) pageMemory.query(page.name(), query);
	}

	// ---- Back and Forward (NV1, 4.0.0-beta.11) -----------------------------------------------------

	/** One place in the dashboard: page, sidebar skill, Settings tab and how far it was scrolled. */
	record Place(Pages.Page page, String skill, int tab, int scroll) {}

	/** Kept while the game runs, so Back still works after closing and reopening the dashboard. */
	static final NavHistory<Place> history = new NavHistory<>();

	Place here() {
		return new Place(page, Mod.cfg.menuSkill, SystemPages.settingsTab, scroll);
	}

	/** True when Back has somewhere to go (never during the first-run setup). */
	boolean canBack() {
		return page != Pages.Page.SETUP && history.canBack();
	}

	/** Alt+Left, the mouse back button, Backspace or the header arrow. */
	void goBack() {
		if (page == Pages.Page.SETUP) return;
		// A page hidden since (a skill switched off) is skipped; only the first step records where you are.
		Place to = history.back(here());
		while (to != null && !Pages.visible(to.page())) to = history.back(null);
		if (to != null) show(to);
	}

	/** Alt+Right or the mouse forward button. */
	void goForward() {
		if (page == Pages.Page.SETUP) return;
		// A page hidden since (a skill switched off) is skipped; only the first step records where you are.
		Place to = history.forward(here());
		while (to != null && !Pages.visible(to.page())) to = history.forward(null);
		if (to != null) show(to);
	}

	private void show(Place to) {
		boolean skillChanged = !java.util.Objects.equals(to.skill(), Mod.cfg.menuSkill);
		if (skillChanged) {
			Mod.cfg.menuSkill = to.skill();
			Mod.cfg.save();
		}
		SystemPages.settingsTab = to.tab();
		pageShown();
		page = to.page();
		lastPage = page;
		query = arrivingQuery(page);
		searchFocused = false;
		skillOpen = false;
		drops.closeDrop();
		Pages.opened(page);
		if (skillChanged) init(); // the sidebar lists another skill's pages
		else refresh();
		scroll = Math.max(0, Math.min(to.scroll(), maxScroll()));
		notePlace();
	}

	/** Ctrl+Down / Ctrl+Up: the next or previous page in the sidebar. */
	private void stepPage(int dir) {
		List<Pages.Page> list = Pages.visiblePages();
		if (list.isEmpty() || page == Pages.Page.SETUP) return;
		int i = list.indexOf(page);
		int next = i < 0 ? 0 : Math.floorMod(i + dir, list.size());
		openPage(list.get(next));
	}

	/** The sidebar page under the mouse, or null (pinned and recent rows count as their page). */
	private Pages.Page navPageAt(double mx, double my) {
		if (my < navTop() || my >= navBottom()) return null;
		int ny = navTop() - navScroll;
		String section = null;
		for (Pages.NavEntry n : nav) {
			if (!n.section().equals(section)) {
				section = n.section();
				ny += groupRow;
			}
			if (in(mx, my, x0 + 6, ny, x0 + Theme.NAV_WIDTH - 6, ny + navRow)) return n.page();
			ny += navRow;
		}
		return null;
	}

	@Override
	public void openPage(Pages.Page p) {
		p = normalize(p);
		Pages.noteRecent(p);
		if (p != page && page != Pages.Page.SETUP && p != Pages.Page.SETUP) history.visit(here());
		if (p != page || searching()) pageShown();
		page = p;
		lastPage = p;
		query = arrivingQuery(p);
		searchFocused = false;
		scroll = 0;
		Pages.opened(p);
		refresh();
		notePlace();
	}

	// ---- layout ----------------------------------------------------------------------------------

	int contentX0() { return x0 + Theme.NAV_WIDTH + Theme.PAD; }
	int contentX1() { return x1 - Theme.PAD - 4; }
	int contentY0() { return y0 + TOP_BAR + PAGE_HEAD + 8; }
	int contentY1() { return y1 - Theme.PAD; }

	private int maxScroll() {
		return Math.max(0, contentHeight - (contentY1() - contentY0()));
	}

	/** Word-wraps text to a width. */
	static List<String> wrap(String text, Weight w, int maxWidth) {
		List<String> lines = new ArrayList<>();
		if (text == null || text.isEmpty()) return lines;
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && Ui.width(next, w) > maxWidth) {
				lines.add(Ui.fit(line.toString(), w, maxWidth));
				line.setLength(0);
				line.append(word);
			} else {
				line.setLength(0);
				line.append(next);
			}
		}
		if (!line.isEmpty()) lines.add(Ui.fit(line.toString(), w, maxWidth));
		return lines;
	}

	/** The tooltip lines of a number's source (AC2), built once per source and kept while it stays under the mouse. */
	private List<net.minecraft.network.chat.Component> sourceLines(Row.Source src) {
		if (src != shownSource) {
			shownSource = src;
			List<net.minecraft.network.chat.Component> out = new ArrayList<>();
			try {
				List<String> lines = src.get();
				if (lines != null) for (String l : lines) out.add(net.minecraft.network.chat.Component.literal(l));
			} catch (RuntimeException e) {
				out.clear(); // a source that cannot be built shows nothing rather than a broken box
			}
			shownLines = out;
		}
		return shownLines;
	}

	/** The source of a list row, if it has one (AC2). */
	static Row.Source sourceOf(Row r) {
		return switch (r) {
			case Row.KeyValue kv -> kv.source();
			case Row.Table t -> t.source();
			case Row.Pick p -> p.source();
			default -> null;
		};
	}

	static boolean isListRow(Row r) {
		return r instanceof Row.KeyValue || r instanceof Row.Table || r instanceof Row.Pick || r instanceof Row.Bar || r instanceof Row.Note;
	}

	static boolean isControl(Row r) {
		return r instanceof Row.Toggle || r instanceof Row.Dropdown || r instanceof Row.Slider || r instanceof Row.Swatches;
	}

	/** Mouse position of the frame being drawn, for hover effects inside controls. */
	int mouseX = -1, mouseY = -1;

	/** Accent picker dots: diameter and spacing. */
	static final int SWATCH_D = 11, SWATCH_STEP = 15;

	/** Index of the swatch under (mx, my) on a Swatches card, or -1. */
	int swatchAt(Row.Swatches w, int right, int y, double mx, double my) {
		int x0 = right - controlWidth(w, 0);
		int sy = y + CARD_PAD - 2;
		for (int k = 0; k < w.colors().length; k++) {
			int sx = x0 + k * SWATCH_STEP;
			if (in(mx, my, sx - 2, sy - 2, sx + SWATCH_D + 2, sy + SWATCH_D + 2)) return k;
		}
		return -1;
	}

	int controlWidth(Row r, int cardW) {
		return switch (r) {
			case Row.Toggle t -> TOGGLE_W;
			case Row.Dropdown c -> Math.min(cardW / 2, Ui.width(c.value(), Weight.SEMIBOLD) + 22);
			case Row.Slider s -> Ui.width(s.valueText(), Weight.SEMIBOLD) + 12;
			case Row.Swatches w -> w.colors().length * SWATCH_STEP - (SWATCH_STEP - SWATCH_D);
			default -> 0;
		};
	}

	private void layout() {
		items.clear();
		panels.clear();
		int width = contentX1() - contentX0();
		int cols = width >= 330 ? 2 : 1;
		int cardW = (width - GAP * (cols - 1)) / cols;
		int y = 0;
		int col = 0, flowTop = 0, flowH = 0;
		int listTop = -1;
		int gcol = 0, gTop = 0, gH = 0, gCell = 0;
		int gcols = Math.max(1, (width + GAP) / (GRID_W + GAP));
		int gw = (width - GAP * (gcols - 1)) / gcols;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			boolean control = isControl(r);
			if (!(r instanceof Row.Grid) && gcol > 0) {
				y = gTop + gH + GAP;
				gcol = 0;
			}
			// Close the open two-column flow or list panel when something else starts.
			if (!control && col > 0) {
				y = flowTop + flowH + GAP;
				col = 0;
			}
			if (!isListRow(r) && listTop >= 0) {
				panels.add(new Rect(0, listTop, width, y + LIST_PAD - 3 - listTop));
				y += LIST_PAD - 3 + GAP;
				listTop = -1;
			}
			if (control) {
				List<Row.Note> notes = new ArrayList<>();
				int j = i + 1;
				for (; j < rows.size() && rows.get(j) instanceof Row.Note n; j++) notes.add(n);
				// SH1: grey explanations go behind Shift; warnings and status stay. The first-run setup shows everything.
				SettingHelp.Split split = SettingHelp.split(notes, page == Pages.Page.SETUP && !searching());
				int cw = controlWidth(r, cardW);
				int textW = cardW - 2 * CARD_PAD - (r instanceof Row.Slider ? 0 : cw + 8);
				List<String> label = wrap(controlLabel(r), Weight.SEMIBOLD, cardW - 2 * CARD_PAD - cw - 8 - (split.hasMore() ? HELP_MARK_W : 0));
				List<String> lines = wrap(split.shown(), Weight.REGULAR, textW);
				List<net.minecraft.network.chat.Component> more = List.of();
				if (split.hasMore()) {
					List<net.minecraft.network.chat.Component> tip = new ArrayList<>();
					tip.add(net.minecraft.network.chat.Component.literal(controlLabel(r)));
					for (String l : wrap(split.hidden(), Weight.REGULAR, HELP_W))
						tip.add(net.minecraft.network.chat.Component.literal(l).withStyle(net.minecraft.ChatFormatting.GRAY));
					more = List.copyOf(tip);
				}
				int h = Math.max(28, CARD_PAD + label.size() * 10 + lines.size() * 9 + (r instanceof Row.Slider ? 14 : 0) + CARD_PAD - 1);
				if (col == 0) {
					flowTop = y;
					flowH = 0;
				}
				items.add(new Item(r, Kind.CONTROL, col * (cardW + GAP), flowTop, cardW, h, label, lines, more));
				flowH = Math.max(flowH, h);
				if (++col == cols) {
					y = flowTop + flowH + GAP;
					col = 0;
				}
				i = j - 1; // the notes became this card's description
				continue;
			}
			switch (r) {
				case Row.Title t -> {
					if (y > 0) y += 4;
					items.add(new Item(r, Kind.TITLE, 0, y, width, 14, List.of(t.text()), List.of()));
					y += 16;
				}
				case Row.Cards c -> {
					items.add(new Item(r, Kind.TILES, 0, y, width, 38, List.of(), List.of()));
					y += 38 + GAP;
				}
				case Row.Graph gr -> {
					items.add(new Item(r, Kind.GRAPH, 0, y, width, 74, List.of(), List.of()));
					y += 74 + GAP;
				}
				case Row.Pie p -> {
					int h = Math.max(112, 14 + p.slices().size() * 12);
					items.add(new Item(r, Kind.PIE, 0, y, width, h, List.of(), List.of()));
					y += h + GAP;
				}
				case Row.Buttons b -> {
					// Wrap onto more lines when the buttons are wider than the panel (3.4.0).
					List<Row.Button> line = new ArrayList<>();
					int used = 0;
					for (int bi = 0; bi <= b.buttons().size(); bi++) {
						Row.Button btn = bi < b.buttons().size() ? b.buttons().get(bi) : null;
						int bw = btn == null ? 0 : buttonWidth(btn) + 6;
						if (btn == null || (!line.isEmpty() && used + bw - 6 > width)) {
							if (!line.isEmpty()) {
								items.add(new Item(line.size() == b.buttons().size() ? r : new Row.Buttons(List.copyOf(line)), Kind.BUTTONS, 0, y, width, BUTTON_H + 4, List.of(), List.of()));
								y += BUTTON_H + 4 + (btn == null ? GAP : 2);
							}
							line.clear();
							used = 0;
						}
						if (btn != null) {
							line.add(btn);
							used += bw;
						}
					}
				}
				case Row.Gap gap -> y += 2;
				case Row.Home hm -> {
					home.homeCols = HomeLayout.columns(width);
					home.homeTileW = (width - GAP * (home.homeCols - 1)) / home.homeCols;
					home.homeText.clear();
					for (Row.Tile t : hm.tiles()) {
						int side = !Double.isNaN(t.ring()) ? 44 : t.spark() != null ? Math.min(70, home.homeTileW / 3) : 0;
						int inner = home.homeTileW - 16;
						home.homeText.put(t.card(), new String[]{
								Ui.fit(t.card().title, Weight.REGULAR, inner - 30),
								Ui.fit(t.value(), Weight.SEMIBOLD, Ui.Size.MEDIUM, inner - side),
								Ui.fit(t.sub(), Weight.REGULAR, inner - (Double.isNaN(t.ring()) ? 0 : side - 4))}); // a graph ends above the sub line, a ring does not
					}
					int n = hm.tiles().size(), lines = (n + home.homeCols - 1) / home.homeCols;
					int h = lines * DashboardHome.HOME_TILE_H + Math.max(0, lines - 1) * GAP;
					items.add(new Item(r, Kind.HOME, 0, y, width, h, List.of(), List.of()));
					y += h + GAP;
				}
				case Row.Avatar av -> {
					int h = DashboardWidgets.AVATAR_H;
					items.add(new Item(r, Kind.AVATAR, 0, y, width, h, List.of(), List.of()));
					y += h + GAP;
				}
				case Row.Loadout lo -> {
					int h = widgets.loadoutHeight(lo, width);
					items.add(new Item(r, Kind.LOADOUT, 0, y, width, h, List.of(), List.of()));
					y += h + GAP;
				}
				case Row.Stepper st -> {
					items.add(new Item(r, Kind.STEPPER, 0, y, width, 34, List.of(), List.of()));
					y += 34 + GAP;
				}
				case Row.Tabs tb -> {
					items.add(new Item(r, Kind.TABS, 0, y, width, 24, List.of(), List.of()));
					y += 24 + GAP;
				}
				case Row.Grid gr -> {
					if (gcol == 0) {
						gTop = y;
						gH = 0;
					}
					// Every storage page in a run gets the same cell, sized for the tallest, so
					// smaller backpacks never break the grid (Tige, 2026-12-07).
					if (i == 0 || !(rows.get(i - 1) instanceof Row.Grid)) {
						gCell = 0;
						for (int j = i; j < rows.size() && rows.get(j) instanceof Row.Grid g2; j++) gCell = Math.max(gCell, g2.height());
					}
					int h = gCell;
					items.add(new Item(r, Kind.GRID, gcol * (gw + GAP), gTop, gw, h, List.of(), List.of()));
					gH = Math.max(gH, h);
					if (++gcol == gcols) {
						y = gTop + gH + GAP;
						gcol = 0;
					}
				}
				default -> {
					// KeyValue, Table, Pick, Bar, Note: lines on a shared panel.
					if (listTop < 0) {
						listTop = y;
						y += LIST_PAD - 2;
					}
					int inner = width - 2 * LIST_PAD;
					if (r instanceof Row.Note n) {
						List<String> lines = wrap(n.text(), Weight.REGULAR, inner);
						int h = Math.max(1, lines.size()) * 10 + 2;
						items.add(new Item(r, Kind.LIST, LIST_PAD, y, inner, h, lines, List.of()));
						y += h;
					} else {
						int h = switch (r) {
							case Row.Bar b -> 16;
							case Row.Pick p -> 14;
							default -> 13;
						};
						items.add(new Item(r, Kind.LIST, LIST_PAD, y, inner, h, List.of(), List.of()));
						y += h;
					}
				}
			}
		}
		if (col > 0) y = flowTop + flowH + GAP;
		if (gcol > 0) y = gTop + gH + GAP;
		if (listTop >= 0) {
			panels.add(new Rect(0, listTop, width, y + LIST_PAD - 3 - listTop));
			y += LIST_PAD - 3 + GAP;
		}
		contentHeight = y;
	}

	/** The item under a point, or -1. */
	private int itemAt(double mx, double my) {
		if (mx < contentX0() || mx > contentX1() || my < contentY0() || my > contentY1()) return -1;
		double py = my - contentY0() + scroll, px = mx - contentX0();
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			if (px >= it.x() && px < it.x() + it.w() && py >= it.y() && py < it.y() + it.h()) return i;
		}
		return -1;
	}

	static boolean in(double mx, double my, int ax, int ay, int bx, int by) {
		return mx >= ax && mx < bx && my >= ay && my < by;
	}

	// ---- top bar geometry --------------------------------------------------------------------------

	int[] searchBox() {
		int sx = x0 + Theme.NAV_WIDTH + Theme.PAD;
		int ex = sx + Math.min(170, (x1 - sx) / 3);
		// 3.81.0: the three-way view switch is wider; the search box gives way to it on small windows.
		if (viewSwitchShown()) ex = Math.max(sx + 22, Math.min(ex, viewSwitch()[0] - 6));
		return new int[]{sx, y0 + 6, ex, y0 + 22};
	}

	/** The Back arrow left of the page title (NV1): {x0, y0, x1, y1}. */
	int[] backButton() {
		int hx = contentX0(), hy = y0 + TOP_BAR;
		return new int[]{hx - 3, hy + 3, hx + 13, hy + 19};
	}

	int[] closeButton() {
		return new int[]{x1 - Theme.PAD - 16, y0 + 6, x1 - Theme.PAD, y0 + 22};
	}

	int[] hudButton() {
		int[] c = closeButton();
		int w = Ui.width("Edit HUD", Weight.SEMIBOLD) + 14;
		return new int[]{c[0] - 6 - w, y0 + 6, c[0] - 6, y0 + 22};
	}

	/** The Session / Lifetime switch: {x0, y0, x1, y1, middle}. */
	/** Audit U4 (3.62.0): the Session / Lifetime switch only shows on the pages it changes (and the HUD with them). */
	boolean viewSwitchShown() {
		return !searching() && (page == Pages.Page.HOME || page == Pages.Page.PROFIT || page == Pages.Page.COLLECTION);
	}

	/**
	 * Session / Profile / Lifetime (3.81.0: the "Lifetime totals" setting became the middle choice):
	 * {x0, y0, x1, y1, end of Session, end of Profile}.
	 */
	int[] viewSwitch() {
		int[] h = hudButton();
		int a = Ui.width("Session", Weight.SEMIBOLD) + 14, p = Ui.width("Profile", Weight.SEMIBOLD) + 14, b = Ui.width("Lifetime", Weight.SEMIBOLD) + 14;
		int right = h[0] - 6, left = right - a - p - b - 4;
		return new int[]{left, y0 + 6, right, y0 + 22, left + 2 + a, left + 2 + a + p};
	}

	/** 0 Session, 1 Profile (this profile's lifetime), 2 Lifetime (every profile on this PC). */
	static int viewChoice() {
		if (!Mod.cfg.showLifetime) return 0;
		return Mod.cfg.lifetimeScope == dev.tige.coaltracker.config.Config.LifetimeScope.PROFILE ? 1 : 2;
	}

	/** Sidebar page list height and scroll (3.12.0: the All view can be taller than small windows). */
	int navHeight = 0, navScroll = 0;

	int navBottom() {
		return showStatus ? y1 - 28 : y1 - 4;
	}

	int navMax() {
		return Math.max(0, navHeight - (navBottom() - navTop()));
	}

	/** True while the skill drop-down list under the logo is open (3.40.0). */
	boolean skillOpen = false;

	/** The open skill list: {x0, y0, x1, y1}, right under the skill field. */
	int[] skillList() {
		int[] sk = skillSwitch();
		return new int[]{sk[0], sk[3] + 2, sk[2], sk[3] + 2 + skillLabels.length * DashboardDropdown.DROP_ROW + 6};
	}

	int navTop() {
		return y0 + 44 + SKILL_H;
	}

	/** The skill drop-down field: {x0, y0, x1, y1}. */
	int[] skillSwitch() {
		return new int[]{x0 + 8, y0 + 43, x0 + Theme.NAV_WIDTH - 8, y0 + 43 + 14};
	}

	int skillIndex() {
		Pages.Group f = Pages.skillFilter();
		if (f == null) return 0;
		for (int i = 1; i < skillValues.length; i++) if (skillValues[i].equals(f.name())) return i;
		return 0;
	}

	/** The colour of a skill drop-down entry (V25): the skill's colour, the accent for All skills. */
	int skillLabelColor(int k) {
		if (k <= 0 || k >= skillValues.length) return 0xFF000000 | Mod.cfg.accentColor;
		return ProfitPages.skillTextColor(dev.tige.coaltracker.data.Activity.valueOf(skillValues[k]));
	}

	private void pickSkill(int i) {
		skillOpen = false;
		if (i == skillIndex()) return;
		if (page != Pages.Page.SETUP) history.visit(here());
		Mod.cfg.menuSkill = skillValues[i];
		Mod.cfg.save();
		pageShown();
		Pages.Page next = Pages.afterSkillChange(page);
		if (next != page) {
			page = next;
			lastPage = page;
			scroll = 0;
			Pages.opened(page);
		} else if (ProfitPages.SKILL_AWARE.contains(page) || page == Pages.Page.HISTORY || page == Pages.Page.ANALYTICS) {
			scroll = 0;
			Pages.opened(page); // now shows another skill's numbers
		}
		init();
	}

	// ---- drawing ---------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) extractBlurredBackground(g);
		else super.extractBackground(g, mouseX, mouseY, partialTick);
		g.fill(0, 0, width, height, Theme.BACKDROP);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		syncSkillAccent();
		mouseX = mx;
		mouseY = my;
		float r = 8f;
		int opaqueWindow = Theme.WINDOW | 0xFF000000;
		Paint.shadow(g, x0, y0, x1, y1, r, 10, Theme.SHADOW);
		Paint.box(g, x0, y0, x1, y1, r, Theme.NAV);
		int mainX = x0 + Theme.NAV_WIDTH;
		g.fill(mainX, y0, x1 - (int) r, y1, opaqueWindow);
		Paint.box(g, x1 - 2 * r, y0, x1, y1, r, opaqueWindow);
		g.fill(mainX, y0, mainX + 1, y1, Theme.LINE);
		Paint.outline(g, x0, y0, x1, y1, r, Theme.BORDER);

		chrome.drawSidebar(g, mx, my);
		chrome.drawTopBar(g, mx, my);

		// Page heading
		int hx = contentX0(), hy = y0 + TOP_BAR;
		g.fill(mainX + 1, hy, x1 - 1, hy + 1, Theme.LINE);
		String title = searching() ? "Search" : headTitle;
		String desc = searching() ? "Matching settings and pages. " + SettingHelp.HINT : headDesc;
		// Back arrow (NV1): only while there is somewhere to go back to; the title moves right to make room.
		int tx = hx;
		if (canBack() && !searching()) {
			int[] bk = backButton();
			boolean hover = in(mx, my, bk[0], bk[1], bk[2], bk[3]);
			if (hover) Paint.box(g, bk[0], bk[1], bk[2], bk[3], 3f, Theme.PANEL_HOVER);
			int col = hover ? Theme.TEXT : Theme.MUTED;
			float ax = bk[0] + 7.5f, ay = (bk[1] + bk[3]) / 2f;
			Paint.line(g, ax + 2.5f, ay - 3.5f, ax - 1f, ay, 0.8f, col);
			Paint.line(g, ax - 1f, ay, ax + 2.5f, ay + 3.5f, 0.8f, col);
			tx = bk[2] + 4;
		}
		Ui.text(g, title, tx, hy + 6, Theme.TEXT, Weight.SEMIBOLD, Ui.Size.MEDIUM);
		Ui.text(g, desc, hx, hy + 21, Theme.MUTED, Weight.REGULAR);
		// Skill chip (3.77.0): which skill the page shows, in that skill's colour.
		if (!searching() && headChip != null) {
			int cx0 = tx + headTitleW + 8, cw = headChipW + 10;
			Paint.box(g, cx0, hy + 6, cx0 + cw, hy + 17, 3f, Theme.alpha(headChipColor, 0x30));
			Ui.text(g, headChip, cx0 + 5, hy + 7.5f, headChipText, Weight.SEMIBOLD, Ui.Size.SMALL);
		}
		g.fill(mainX + 1, hy + PAGE_HEAD, x1 - 1, hy + PAGE_HEAD + 1, Theme.LINE);

		// Page content. Nothing under an open drop-down list shows hover.
		int[] dl = drops.dropList();
		boolean overList = dl != null && in(mx, my, dl[0], dl[1], dl[2], dl[3]);
		int hmx = overList ? -1000 : mx, hmy = overList ? -1000 : my;
		long now = Motion.now();
		float shown = Motion.on() ? Motion.easeOut(Motion.progress(pageShownAt, now, Motion.SHORT_MS)) : 1f;
		int cx = contentX0(), cy = contentY0() - scroll + Math.round((1f - shown) * 8f);
		tipStack = null;
		tipSource = null;
		tipHelp = null;
		hits.clear();
		g.enableScissor(mainX + 1, contentY0() - 3, x1 - 1, contentY1() + 3);
		for (Rect p : panels) {
			if (cy + p.y() + p.h() < contentY0() || cy + p.y() > contentY1()) continue;
			Paint.panel(g, cx + p.x(), cy + p.y(), cx + p.x() + p.w(), cy + p.y() + p.h(), Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		}
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			int top = cy + it.y();
			if (top + it.h() < contentY0() || top > contentY1()) continue;
			rowPainter.drawItem(g, it, cx + it.x(), top, hmx, hmy, i == draggingIndex, i == drops.dropItem, i);
		}
		// Page fade (V5): the window colour over the new page, clearing as it arrives. One fill.
		if (shown < 1f) g.fill(mainX + 1, contentY0() - 3, x1 - 1, contentY1() + 3, Theme.alpha(opaqueWindow, Math.round((1f - shown) * 255)));
		g.disableScissor();
		if (tipStack != null && !tipStack.isEmpty() && dl == null) g.setTooltipForNextFrame(font, tipStack, mx, my);
		else if (tipSource != null && dl == null && minecraft != null && minecraft.hasShiftDown()) {
			List<net.minecraft.network.chat.Component> lines = sourceLines(tipSource);
			if (!lines.isEmpty()) g.setComponentTooltipForNextFrame(font, lines, mx, my);
		}
		else if (tipHelp != null && dl == null && minecraft != null && minecraft.hasShiftDown()) g.setComponentTooltipForNextFrame(font, tipHelp, mx, my);

		// Scroll bar
		int max = maxScroll();
		if (max > 0) {
			int trackH = contentY1() - contentY0();
			int barH = Math.max(14, trackH * trackH / contentHeight);
			int barY = contentY0() + (trackH - barH) * scroll / max;
			Paint.box(g, x1 - 7, barY, x1 - 4, barY + barH, 1.5f, Theme.DIM);
		}
		chrome.drawJobBar(g, mainX, hy);
		if (dl != null) drops.drawDropList(g, dl, mx, my);
		if (skillOpen) chrome.drawSkillList(g, mx, my);
	}

	/** Development preview only: plays the page fade and count-up again, and slides every toggle knob (V5). */
	public void previewReplayMotion() {
		pageShown();
		for (var e : rowPainter.knobs.values()) {
			e[0] = e[1] == 0 ? 1000 : 0; // slide in from the other side
			e[2] = Motion.now();
		}
	}

	/** Development preview only: shows the skill list open. */
	public void previewOpenSkill() {
		skillOpen = true;
		skillShownAt = Motion.now();
	}

	/** A small rounded label with a dot, in a colour: "● Tracking". */
	public static void pill(GuiGraphicsExtractor g, float x, float y, String text, int color) {
		int w = Ui.width(text, Weight.SEMIBOLD) + 16;
		Paint.box(g, x, y, x + w, y + 12, 6f, Theme.alpha(color, 0x22));
		Paint.outline(g, x, y, x + w, y + 12, 6f, Theme.alpha(color, 0x55));
		Paint.circle(g, x + 6.5f, y + 6f, 2f, color);
		Ui.text(g, text, x + 11, y + 2, color, Weight.SEMIBOLD);
	}

	// ---- Home page (V9, 3.49.0) --------------------------------------------------------------------

	// ---- Progression guide (3.58.0) -----------------------------------------------------------------

	/** A clickable area drawn this frame. */
	record Hit(int x0, int y0, int x1, int y1, Runnable action) {}

	final List<Hit> hits = new ArrayList<>();

	/** Tiles whose value flashes on change: coins or profit per hour. */
	static boolean moneyRate(String label) {
		String l = label.toLowerCase(Locale.ROOT);
		return (l.contains("coins") || l.contains("profit")) && (l.contains("/hr") || l.contains("per hour") || l.contains("/h"));
	}

	static int buttonWidth(Row.Button b) {
		return Math.max(70, Ui.width(b.label(), Weight.SEMIBOLD) + 20);
	}

	// ---- drop-down list (3.9.0) ------------------------------------------------------------------

	/** Development preview only: opens the drop-down with this label, as if it had been clicked. */
	/** Test preview only: types {@code q} into the search box. */
	public void previewSearch(String q) {
		query = q;
		refresh();
	}

	public void previewOpenDrop(String label) {
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i).row() instanceof Row.Dropdown d && d.label().equals(label)) {
				drops.openDrop(i);
				return;
			}
		}
	}

	/**
	 * V5: an opening list unrolls from its control (down, or up when it opened above) over a moment.
	 * Starts a scissor and returns true while it is still unrolling.
	 */
	boolean reveal(GuiGraphicsExtractor g, int[] l, long since, boolean down) {
		if (!Motion.on()) return false;
		float e = Motion.easeOut(Motion.progress(since, Motion.now(), Motion.SHORT_MS * 3 / 4));
		if (e >= 1f) return false;
		int h = Math.max(1, Math.round((l[3] - l[1] + 8) * e));
		if (down) g.enableScissor(l[0] - 8, l[1] - 1, l[2] + 8, l[1] - 1 + h);
		else g.enableScissor(l[0] - 8, l[3] + 1 - h, l[2] + 8, l[3] + 1);
		return true;
	}

	// ---- input -----------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		// Mouse back / forward side buttons (NV1).
		if (e.button() == MOUSE_BACK || e.button() == MOUSE_FORWARD) {
			if (drops.dropItem >= 0 || skillOpen || home.homePress != null || draggingIndex >= 0) return true;
			if (e.button() == MOUSE_BACK) goBack();
			else goForward();
			return true;
		}
		if (e.button() == 1 && drops.dropItem < 0 && !skillOpen) {
			// DR3: right-click a sidebar page to pin it to the top, again to unpin.
			Pages.Page pin = navPageAt(e.x(), e.y());
			if (pin != null) {
				Pages.togglePin(pin);
				Mod.cfg.save();
				layoutNav();
				return true;
			}
		}
		if (e.button() != 0) return super.mouseClicked(e, doubleClick);
		double mx = e.x(), my = e.y();
		if (drops.dropItem >= 0) return drops.clickDrop(mx, my);
		if (skillOpen) {
			int[] l = skillList();
			if (in(mx, my, l[0], l[1] + 3, l[2], l[3] - 3)) {
				int k = (int) ((my - l[1] - 3) / DashboardDropdown.DROP_ROW);
				if (k >= 0 && k < skillLabels.length) pickSkill(k);
			}
			skillOpen = false;
			return true;
		}

		int[] s = searchBox();
		searchFocused = in(mx, my, s[0], s[1], s[2], s[3]);
		if (searchFocused) return true;

		int[] bk = backButton();
		if (canBack() && !searching() && in(mx, my, bk[0], bk[1], bk[2], bk[3])) {
			goBack();
			return true;
		}

		int[] c = closeButton();
		if (in(mx, my, c[0], c[1], c[2], c[3])) {
			onClose();
			return true;
		}
		int[] h = hudButton();
		if (in(mx, my, h[0], h[1], h[2], h[3])) {
			openHudEditor();
			return true;
		}
		int[] v = viewSwitch();
		if (viewSwitchShown() && in(mx, my, v[0], v[1], v[2], v[3])) {
			int choice = mx < v[4] ? 0 : mx < v[5] ? 1 : 2;
			if (choice != viewChoice()) {
				Mod.cfg.showLifetime = choice > 0;
				if (choice > 0) Mod.cfg.lifetimeScope = choice == 1 ? dev.tige.coaltracker.config.Config.LifetimeScope.PROFILE : dev.tige.coaltracker.config.Config.LifetimeScope.ALL;
				Mod.cfg.save();
				if (minecraft.player != null) HudManager.rebuild(minecraft);
				refresh();
			}
			return true;
		}

		int[] sk = skillSwitch();
		if (in(mx, my, sk[0], sk[1], sk[2], sk[3])) {
			skillOpen = true;
			skillShownAt = Motion.now();
			searchFocused = false;
			return true;
		}

		Pages.Page navHit = navPageAt(mx, my);
		if (navHit != null) {
			openPage(navHit);
			return true;
		}

		// Progression page (3.58.0): slots, steps and card buttons drawn last frame.
		if (in(mx, my, contentX0(), contentY0(), contentX1(), contentY1()))
			for (Hit hit : List.copyOf(hits))
				if (in(mx, my, hit.x0(), hit.y0(), hit.x1(), hit.y1())) {
					hit.action().run();
					if (minecraft.gui.screen() == this) refresh();
					return true;
				}

		int i = itemAt(mx, my);
		if (i < 0) return super.mouseClicked(e, doubleClick);
		Item it = items.get(i);
		int ax = contentX0() + it.x(), y = contentY0() - scroll + it.y();
		switch (it.row()) {
			case Row.Toggle t -> t.flip().run();
			case Row.Dropdown dd -> {
				// Anywhere on the card opens the list, as clicking the card used to cycle it.
				if (!dd.options().isEmpty()) drops.openDrop(i);
				return true;
			}
			case Row.Pick p -> p.click().run();
			case Row.Home hm -> {
				boolean[] close = {false};
				HomeCard card = home.homeAt(it, hm, mx, my, close);
				if (card == null) return true;
				if (close[0]) {
					Mod.cfg.homeCards = HomeLayout.remove(Mod.cfg.homeCards, card);
					Mod.cfg.save();
					break;
				}
				// Pressed: a drag moves it, a plain click opens its page (on release).
				int k = 0;
				for (int j = 0; j < hm.tiles().size(); j++) if (hm.tiles().get(j).card() == card) k = j;
				home.homePress = card;
				home.homeDrag = false;
				home.pressX = mx;
				home.pressY = my;
				home.grabX = (float) (mx - (ax + home.slotX(k)));
				home.grabY = (float) (my - (y + home.slotY(k)));
				return true;
			}
			case Row.Swatches w -> {
				int k = swatchAt(w, ax + it.w() - CARD_PAD, y, mx, my);
				if (k < 0) return true;
				w.choose().accept(k);
			}
			case Row.Slider sl -> {
				draggingIndex = i;
				slide(mx);
				return true;
			}
			case Row.Buttons b -> {
				int bxs = ax;
				for (Row.Button btn : b.buttons()) {
					int w = buttonWidth(btn);
					if (in(mx, my, bxs, y + 2, bxs + w, y + 2 + BUTTON_H)) {
						btn.action().run();
						break;
					}
					bxs += w + 6;
				}
			}
			default -> {
				return super.mouseClicked(e, doubleClick);
			}
		}
		if (minecraft.gui.screen() == this) refresh();
		return true;
	}

	private void slide(double mx) {
		if (draggingIndex < 0 || draggingIndex >= items.size() || !(items.get(draggingIndex).row() instanceof Row.Slider s)) return;
		Item it = items.get(draggingIndex);
		int tx0 = contentX0() + it.x() + CARD_PAD + 3, tx1 = contentX0() + it.x() + it.w() - CARD_PAD - 3;
		s.setFraction().accept((mx - tx0) / (double) (tx1 - tx0));
		refresh();
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (home.homePress != null) {
			if (!home.homeDrag && Math.hypot(e.x() - home.pressX, e.y() - home.pressY) > 4) home.homeDrag = true;
			return true;
		}
		if (draggingIndex >= 0) {
			slide(e.x());
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (home.homePress != null) {
			HomeCard card = home.homePress;
			boolean moved = home.homeDrag;
			home.homePress = null;
			home.homeDrag = false;
			Item it = home.homeItem();
			if (moved && it != null && it.row() instanceof Row.Home hm) {
				int to = home.dropSlot(it, e.x(), e.y(), hm.tiles().size());
				Mod.cfg.homeCards = HomeLayout.move(Mod.cfg.homeCards != null ? Mod.cfg.homeCards : HomeLayout.names(HomeLayout.DEFAULT), card, to);
				Mod.cfg.save();
				refresh();
			} else if (!moved && Pages.visible(Pages.sidebarPage(card.page))) openPage(card.page);
			return true;
		}
		if (draggingIndex >= 0) {
			draggingIndex = -1;
			return true;
		}
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (skillOpen) return true;
		if (drops.dropItem >= 0) {
			int[] l = drops.dropList();
			if (l != null && in(x, y, l[0], l[1], l[2], l[3])) {
				int n = ((Row.Dropdown) items.get(drops.dropItem).row()).options().size();
				drops.dropScroll = Math.max(0, Math.min(n - l[4], drops.dropScroll - (int) Math.signum(scrollY)));
			}
			return true;
		}
		if (x < x0 + Theme.NAV_WIDTH) {
			navScroll = Math.max(0, Math.min(navMax(), navScroll - (int) Math.round(scrollY * 14)));
			return true;
		}
		scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.round(scrollY * 18)));
		notePlace();
		return true;
	}

	static final int KEY_ESCAPE = 256, KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_BACKSPACE = 259, KEY_F = 70;
	static final int KEY_RIGHT = 262, KEY_LEFT = 263, KEY_DOWN = 264, KEY_UP = 265;
	static final int KEY_PAGE_UP = 266, KEY_PAGE_DOWN = 267, KEY_HOME = 268, KEY_END = 269, KEY_1 = 49;
	static final int MOD_CONTROL = 2, MOD_ALT = 4;
	/** GLFW mouse buttons 4 and 5, the side buttons most mice have. */
	static final int MOUSE_BACK = 3, MOUSE_FORWARD = 4;
	/** Pixels one arrow press scrolls, the same as one mouse wheel notch. */
	static final int ARROW_STEP = 18;

	/**
	 * NV1 keys while nothing is typed into the search box and no list is open: Back / Forward, scrolling, the
	 * next page and Settings tabs. Returns false for any other key. Only moves the dashboard; nothing reaches the game.
	 */
	private boolean navKey(int key, int mods) {
		boolean ctrl = (mods & MOD_CONTROL) != 0, alt = (mods & MOD_ALT) != 0;
		if (alt && key == KEY_LEFT || key == KEY_BACKSPACE && mods == 0 && !searching()) {
			goBack();
			return true;
		}
		if (alt && key == KEY_RIGHT) {
			goForward();
			return true;
		}
		if (ctrl && (key == KEY_UP || key == KEY_DOWN)) {
			stepPage(key == KEY_DOWN ? 1 : -1);
			return true;
		}
		if (ctrl || alt) return false;
		int view = Math.max(ARROW_STEP, contentY1() - contentY0() - 2 * ARROW_STEP);
		int to = switch (key) {
			case KEY_UP -> scroll - ARROW_STEP;
			case KEY_DOWN -> scroll + ARROW_STEP;
			case KEY_PAGE_UP -> scroll - view;
			case KEY_PAGE_DOWN -> scroll + view;
			case KEY_HOME -> 0;
			case KEY_END -> maxScroll();
			default -> Integer.MIN_VALUE;
		};
		if (to != Integer.MIN_VALUE) {
			scroll = Math.max(0, Math.min(maxScroll(), to));
			notePlace();
			return true;
		}
		int tab = key - KEY_1;
		if (page == Pages.Page.SETTINGS && !searching() && tab >= 0 && tab < SystemPages.SETTINGS_TABS.size()) {
			if (tab != SystemPages.settingsTab) {
				SystemPages.settingsTab = tab;
				scroll = 0;
				pageShown();
				refresh();
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (skillOpen) {
			skillOpen = false;
			if (e.key() == KEY_ESCAPE) return true;
		}
		if (drops.dropItem >= 0) {
			if (e.key() == KEY_ESCAPE) {
				drops.closeDrop();
				refresh();
				return true;
			}
			drops.closeDrop();
		}
		if (e.key() == KEY_F && (e.modifiers() & MOD_CONTROL) != 0) {
			searchFocused = true;
			return true;
		}
		if (searchFocused && (e.key() == KEY_ENTER || e.key() == KEY_KP_ENTER) && searching()) {
			// DR5: Enter jumps to the first page whose name matches what was typed.
			Pages.Page hit = Pages.firstPageMatch(query);
			if (hit != null) {
				openPage(hit);
				return true;
			}
		}
		if (searchFocused || !query.isEmpty()) {
			if (e.key() == KEY_ESCAPE) {
				if (!query.isEmpty()) {
					query = "";
					scroll = 0;
					refresh();
					notePlace();
				}
				searchFocused = false;
				return true;
			}
			if (e.key() == KEY_BACKSPACE && searchFocused) {
				if (!query.isEmpty()) {
					query = (e.modifiers() & MOD_CONTROL) != 0 ? "" : query.substring(0, query.length() - 1);
					scroll = 0;
					refresh();
					notePlace();
				}
				return true;
			}
		}
		if (!searchFocused && navKey(e.key(), e.modifiers())) return true;
		return super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (!searchFocused || !e.isAllowedChatCharacter()) return super.charTyped(e);
		drops.closeDrop();
		if (query.length() < 40) {
			query += e.codepointAsString();
			scroll = 0;
			refresh();
			notePlace();
		}
		return true;
	}
}
