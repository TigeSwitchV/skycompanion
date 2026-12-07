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

/**
 * The SkyCompanion window (3.0.0 look): a sidebar with the logo, version and grouped pages; a top
 * bar with search, the Session / Lifetime switch, the HUD editor and close; and one scrolling page.
 * Pages are lists of rows built by {@link Pages}; this screen lays them out as cards (settings flow
 * in two columns, lists sit on panels), draws them and passes clicks on. It never calculates
 * anything itself. Rows are rebuilt and laid out twice a second, so drawing a frame builds no
 * strings.
 */
public class DashboardScreen extends Screen implements Pages.Actions {
	private static final int REFRESH_TICKS = 10;
	/**
	 * Audit A10 (3.62.0): pages whose numbers do not move second by second are rebuilt every 2 s instead of
	 * twice a second. Clicks, typing and finished background reads still rebuild them at once.
	 */
	private static final int SLOW_REFRESH_TICKS = 40;
	private static final java.util.Set<Pages.Page> SLOW_PAGES = java.util.EnumSet.of(
			Pages.Page.SETTINGS, Pages.Page.MINING_SETTINGS, Pages.Page.PROGRESSION, Pages.Page.ITEM_LIST, Pages.Page.STORAGE,
			Pages.Page.BACKUPS, Pages.Page.HEALTH, Pages.Page.ACCESSORIES, Pages.Page.CRAFT_PROFIT, Pages.Page.WHAT_TO_FORGE,
			Pages.Page.FORGE_LEDGER, Pages.Page.ROUTES, Pages.Page.WRONG_GEAR, Pages.Page.ACCOUNT, Pages.Page.SACKS, Pages.Page.MINIONS,
			Pages.Page.TROPHY_FISH, Pages.Page.COMPARE, Pages.Page.AFFORD, Pages.Page.MINE_NOW, Pages.Page.UPGRADES,
			Pages.Page.HISTORY, Pages.Page.ANALYTICS, Pages.Page.ACCOUNT_HISTORY, Pages.Page.FISHING_HISTORY, Pages.Page.FISHING_ANALYTICS,
			Pages.Page.FORAGING_HISTORY, Pages.Page.FORAGING_ANALYTICS, Pages.Page.SLAYER_HISTORY, Pages.Page.SLAYER_ANALYTICS,
			Pages.Page.DUNGEON_HISTORY, Pages.Page.DUNGEON_ANALYTICS, Pages.Page.DIANA_HISTORY, Pages.Page.DIANA_ANALYTICS);
	private static final int GROUP_ROW = 13;
	/** Group heading height; shrinks with the page rows when the window is short (3.1.0: twelve pages). */
	private int groupRow = GROUP_ROW;
	/** False on short windows, where the page list needs the space of the status pill at the bottom of the sidebar. */
	private boolean showStatus = true;
	private static final int TOP_BAR = 28;
	/** Height of the "All / Mining / Fishing" switch under the logo (3.12.0). */
	private static final int SKILL_H = 20;
	/** 3.40.0: the skill switch is a drop-down (six tabs no longer fit the sidebar). */
	/** CH1 (3.100.0): All skills, then every skill in the skill table's order. */
	private static final String[] ALL_SKILL_LABELS = skillChoices(true);
	private static final String[] ALL_SKILL_VALUES = skillChoices(false);
	/** The skill drop-down's entries: All plus every skill not hidden in the first-run setup (UX1). */
	private String[] skillLabels = ALL_SKILL_LABELS, skillValues = ALL_SKILL_VALUES;

	private static String[] skillChoices(boolean labels) {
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
	private static final int PAGE_HEAD = 34;
	private static final int GAP = 8;
	private static final int CARD_PAD = 8;
	private static final int LIST_PAD = 8;
	private static final int TOGGLE_W = 20, TOGGLE_H = 11;
	private static final int BUTTON_H = 18;

	/** V9 (3.49.0): the first open after starting the game shows Home; later opens remember the last page. */
	private static Pages.Page lastPage = Pages.Page.HOME;

	/** The dashboard opens on the first-run setup's first step next (UX1, 3.111.0). */
	public static void openSetup() {
		SetupPages.step = 0;
		lastPage = Pages.Page.SETUP;
	}

	/** The page the dashboard opens on next (commands that open a page). */
	public static void openOn(Pages.Page p) {
		lastPage = normalize(p);
	}

	private Pages.Page page = lastPage;
	private List<Row> rows = List.of();
	private Row.Card status = new Row.Card("", "", Theme.MUTED);
	private String statusText = "";
	private int refreshIn = 0;
	private int scroll = 0;
	private String query = "";
	private boolean searchFocused = false;
	private int draggingIndex = -1;
	private int ticks = 0;

	// The open drop-down list (3.9.0): the item it belongs to, -1 when closed. Rows are not
	// rebuilt while it is open, so the item index stays valid.
	private static final int DROP_ROW = 13, DROP_MAX_ROWS = 10;
	private int dropItem = -1;
	private int dropScroll = 0;
	private int dropW = 0;
	private List<String> dropText = List.of();

	private enum Kind { TITLE, CONTROL, TILES, LIST, GRAPH, PIE, BUTTONS, GRID, HOME, LOADOUT, STEPPER, TABS }

	/** Width of a storage chest card (3.20.0): nine 18 px slots and padding. */
	private static final int GRID_W = 9 * 18 + 16;
	/** The remembered item under the mouse this frame, shown as a tooltip after the page is drawn. */
	private net.minecraft.world.item.ItemStack tipStack = null;

	/** One laid-out row: where it sits in the page (before scrolling) and its wrapped text. */
	private record Item(Row row, Kind kind, int x, int y, int w, int h, List<String> label, List<String> desc) {}

	private record Rect(int x, int y, int w, int h) {}

	private final List<Item> items = new ArrayList<>();

	// Home page grid (V9, 3.49.0).
	private static final int HOME_TILE_H = 62;
	private int homeCols = 3, homeTileW = 120;
	/** Per card: title, value and sub line fitted to the tile, made in layout so a frame builds no strings. */
	private final java.util.Map<HomeCard, String[]> homeText = new java.util.EnumMap<>(HomeCard.class);
	/** The card pressed on, and whether it is being dragged (it moved more than a few pixels). */
	private HomeCard homePress = null;
	private boolean homeDrag = false;
	private double pressX, pressY;
	/** Where in the card it was grabbed, so it does not jump to the mouse. */
	private float grabX, grabY;

	// Motion polish (V5, 3.46.0). Only used while the Animations setting is on.
	/** When the current page was opened: content fades and slides in, tiles count up from zero. */
	private long pageShownAt = Motion.now();
	/** Big-number tiles by item index and label, gliding to each new value. */
	private final java.util.Map<String, Motion.Count> counts = new java.util.HashMap<>();
	/** Toggle knobs by label: {from 0..1, to 0..1, start ms}. */
	private final java.util.Map<String, long[]> knobs = new java.util.HashMap<>();
	/** When the open drop-down or the skill list was opened, for the reveal. */
	private long dropShownAt = 0, skillShownAt = 0;

	private void pageShown() {
		pageShownAt = Motion.now();
		counts.clear();
	}
	private final List<Rect> panels = new ArrayList<>();
	private int contentHeight = 0;

	// Window rectangle, worked out from the screen size so it fits any GUI scale.
	private int x0, y0, x1, y1;
	private int navRow = 16;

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
		layoutNav();
		Pages.opened(page);
		closeDrop();
		refresh();
	}

	/** Sizes the sidebar rows to the pages shown; again after the setup hides or shows a skill (UX1). */
	private void layoutNav() {
		syncSkills();
		int h = y1 - y0;
		int pages = Math.max(1, Pages.visiblePages().size()), groups = 0;
		Pages.Group last = null;
		for (Pages.Page p : Pages.visiblePages()) if (p.group != last) { last = p.group; groups++; }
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

	/** How many sidebar pages the nav was last sized for. */
	private int pagesShown = -1;

	private boolean searching() {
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
	private int headTitleW = 0, headChipW = 0, headChipColor = 0;

	private void refreshHeading() {
		Pages.Page shown = Pages.resolved(page);
		headTitle = shown.title;
		headDesc = shown.description;
		headTitleW = Ui.width(headTitle, Weight.SEMIBOLD, Ui.Size.MEDIUM);
		Pages.Group f = Pages.skillFilter();
		if (f != null) {
			headChip = f.title;
			headChipColor = ProfitPages.skillColor(ProfitPages.activityOf(f));
		} else if (ProfitPages.SKILL_AWARE.contains(shown)) {
			headChip = "All skills";
			headChipColor = Theme.MUTED;
		} else {
			headChip = null;
		}
		headChipW = headChip == null ? 0 : Ui.width(headChip, Weight.SEMIBOLD, Ui.Size.SMALL);
	}

	private void refresh() {
		if (pagesShown != Pages.visiblePages().size()) {
			pagesShown = Pages.visiblePages().size();
			layoutNav();
		}
		refreshHeading();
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
		if (--refreshIn <= 0 && draggingIndex < 0 && dropItem < 0) refresh();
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
		super.removed();
	}

	/** V25: the dashboard accent is the sidebar skill's colour (one int compare a frame, no allocation). */
	private static void syncSkillAccent() {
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
	private static List<Pages.Page> controlPages;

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

	private static String controlLabel(Row r) {
		return switch (r) {
			case Row.Toggle t -> t.label();
			case Row.Dropdown c -> c.label();
			case Row.Slider s -> s.label();
			case Row.Swatches w -> w.label();
			default -> null;
		};
	}

	@Override
	public void openPage(Pages.Page p) {
		p = normalize(p);
		if (p != page || searching()) pageShown();
		page = p;
		lastPage = p;
		query = "";
		searchFocused = false;
		scroll = 0;
		Pages.opened(p);
		refresh();
	}

	// ---- layout ----------------------------------------------------------------------------------

	private int contentX0() { return x0 + Theme.NAV_WIDTH + Theme.PAD; }
	private int contentX1() { return x1 - Theme.PAD - 4; }
	private int contentY0() { return y0 + TOP_BAR + PAGE_HEAD + 8; }
	private int contentY1() { return y1 - Theme.PAD; }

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

	private static boolean isListRow(Row r) {
		return r instanceof Row.KeyValue || r instanceof Row.Table || r instanceof Row.Pick || r instanceof Row.Bar || r instanceof Row.Note;
	}

	private static boolean isControl(Row r) {
		return r instanceof Row.Toggle || r instanceof Row.Dropdown || r instanceof Row.Slider || r instanceof Row.Swatches;
	}

	/** Mouse position of the frame being drawn, for hover effects inside controls. */
	private int mouseX = -1, mouseY = -1;

	/** Accent picker dots: diameter and spacing. */
	private static final int SWATCH_D = 11, SWATCH_STEP = 15;

	/** Index of the swatch under (mx, my) on a Swatches card, or -1. */
	private int swatchAt(Row.Swatches w, int right, int y, double mx, double my) {
		int x0 = right - controlWidth(w, 0);
		int sy = y + CARD_PAD - 2;
		for (int k = 0; k < w.colors().length; k++) {
			int sx = x0 + k * SWATCH_STEP;
			if (in(mx, my, sx - 2, sy - 2, sx + SWATCH_D + 2, sy + SWATCH_D + 2)) return k;
		}
		return -1;
	}

	private int controlWidth(Row r, int cardW) {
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
				StringBuilder desc = new StringBuilder();
				int j = i + 1;
				for (; j < rows.size() && rows.get(j) instanceof Row.Note n; j++) {
					if (!desc.isEmpty()) desc.append(' ');
					desc.append(n.text());
				}
				int cw = controlWidth(r, cardW);
				int textW = cardW - 2 * CARD_PAD - (r instanceof Row.Slider ? 0 : cw + 8);
				List<String> label = wrap(controlLabel(r), Weight.SEMIBOLD, cardW - 2 * CARD_PAD - cw - 8);
				List<String> lines = wrap(desc.toString(), Weight.REGULAR, textW);
				int h = Math.max(28, CARD_PAD + label.size() * 10 + lines.size() * 9 + (r instanceof Row.Slider ? 14 : 0) + CARD_PAD - 1);
				if (col == 0) {
					flowTop = y;
					flowH = 0;
				}
				items.add(new Item(r, Kind.CONTROL, col * (cardW + GAP), flowTop, cardW, h, label, lines));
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
					homeCols = HomeLayout.columns(width);
					homeTileW = (width - GAP * (homeCols - 1)) / homeCols;
					homeText.clear();
					for (Row.Tile t : hm.tiles()) {
						int side = !Double.isNaN(t.ring()) ? 44 : t.spark() != null ? Math.min(70, homeTileW / 3) : 0;
						int inner = homeTileW - 16;
						homeText.put(t.card(), new String[]{
								Ui.fit(t.card().title, Weight.REGULAR, inner - 30),
								Ui.fit(t.value(), Weight.SEMIBOLD, Ui.Size.MEDIUM, inner - side),
								Ui.fit(t.sub(), Weight.REGULAR, inner - (Double.isNaN(t.ring()) ? 0 : side - 4))}); // a graph ends above the sub line, a ring does not
					}
					int n = hm.tiles().size(), lines = (n + homeCols - 1) / homeCols;
					int h = lines * HOME_TILE_H + Math.max(0, lines - 1) * GAP;
					items.add(new Item(r, Kind.HOME, 0, y, width, h, List.of(), List.of()));
					y += h + GAP;
				}
				case Row.Loadout lo -> {
					int h = loadoutHeight(lo, width);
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

	private static boolean in(double mx, double my, int ax, int ay, int bx, int by) {
		return mx >= ax && mx < bx && my >= ay && my < by;
	}

	// ---- top bar geometry --------------------------------------------------------------------------

	private int[] searchBox() {
		int sx = x0 + Theme.NAV_WIDTH + Theme.PAD;
		int ex = sx + Math.min(170, (x1 - sx) / 3);
		// 3.81.0: the three-way view switch is wider; the search box gives way to it on small windows.
		if (viewSwitchShown()) ex = Math.max(sx + 22, Math.min(ex, viewSwitch()[0] - 6));
		return new int[]{sx, y0 + 6, ex, y0 + 22};
	}

	private int[] closeButton() {
		return new int[]{x1 - Theme.PAD - 16, y0 + 6, x1 - Theme.PAD, y0 + 22};
	}

	private int[] hudButton() {
		int[] c = closeButton();
		int w = Ui.width("Edit HUD", Weight.SEMIBOLD) + 14;
		return new int[]{c[0] - 6 - w, y0 + 6, c[0] - 6, y0 + 22};
	}

	/** The Session / Lifetime switch: {x0, y0, x1, y1, middle}. */
	/** Audit U4 (3.62.0): the Session / Lifetime switch only shows on the pages it changes (and the HUD with them). */
	private boolean viewSwitchShown() {
		return !searching() && (page == Pages.Page.HOME || page == Pages.Page.PROFIT || page == Pages.Page.COLLECTION);
	}

	/**
	 * Session / Profile / Lifetime (3.81.0: the "Lifetime totals" setting became the middle choice):
	 * {x0, y0, x1, y1, end of Session, end of Profile}.
	 */
	private int[] viewSwitch() {
		int[] h = hudButton();
		int a = Ui.width("Session", Weight.SEMIBOLD) + 14, p = Ui.width("Profile", Weight.SEMIBOLD) + 14, b = Ui.width("Lifetime", Weight.SEMIBOLD) + 14;
		int right = h[0] - 6, left = right - a - p - b - 4;
		return new int[]{left, y0 + 6, right, y0 + 22, left + 2 + a, left + 2 + a + p};
	}

	/** 0 Session, 1 Profile (this profile's lifetime), 2 Lifetime (every profile on this PC). */
	private static int viewChoice() {
		if (!Mod.cfg.showLifetime) return 0;
		return Mod.cfg.lifetimeScope == dev.tige.coaltracker.config.Config.LifetimeScope.PROFILE ? 1 : 2;
	}

	/** Sidebar page list height and scroll (3.12.0: the All view can be taller than small windows). */
	private int navHeight = 0, navScroll = 0;

	private int navBottom() {
		return showStatus ? y1 - 28 : y1 - 4;
	}

	private int navMax() {
		return Math.max(0, navHeight - (navBottom() - navTop()));
	}

	/** True while the skill drop-down list under the logo is open (3.40.0). */
	private boolean skillOpen = false;

	/** The open skill list: {x0, y0, x1, y1}, right under the skill field. */
	private int[] skillList() {
		int[] sk = skillSwitch();
		return new int[]{sk[0], sk[3] + 2, sk[2], sk[3] + 2 + skillLabels.length * DROP_ROW + 6};
	}

	private int navTop() {
		return y0 + 44 + SKILL_H;
	}

	/** The skill drop-down field: {x0, y0, x1, y1}. */
	private int[] skillSwitch() {
		return new int[]{x0 + 8, y0 + 43, x0 + Theme.NAV_WIDTH - 8, y0 + 43 + 14};
	}

	private int skillIndex() {
		Pages.Group f = Pages.skillFilter();
		if (f == null) return 0;
		for (int i = 1; i < skillValues.length; i++) if (skillValues[i].equals(f.name())) return i;
		return 0;
	}

	/** The colour of a skill drop-down entry (V25): the skill's colour, the accent for All skills. */
	private int skillLabelColor(int k) {
		if (k <= 0 || k >= skillValues.length) return 0xFF000000 | Mod.cfg.accentColor;
		return ProfitPages.skillColor(dev.tige.coaltracker.data.Activity.valueOf(skillValues[k]));
	}

	private void pickSkill(int i) {
		skillOpen = false;
		if (i == skillIndex()) return;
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

		drawSidebar(g, mx, my);
		drawTopBar(g, mx, my);

		// Page heading
		int hx = contentX0(), hy = y0 + TOP_BAR;
		g.fill(mainX + 1, hy, x1 - 1, hy + 1, Theme.LINE);
		String title = searching() ? "Search" : headTitle;
		String desc = searching() ? "Settings and pages matching your search." : headDesc;
		Ui.text(g, title, hx, hy + 6, Theme.TEXT, Weight.SEMIBOLD, Ui.Size.MEDIUM);
		Ui.text(g, desc, hx, hy + 21, Theme.MUTED, Weight.REGULAR);
		// Skill chip (3.77.0): which skill the page shows, in that skill's colour.
		if (!searching() && headChip != null) {
			int cx0 = hx + headTitleW + 8, cw = headChipW + 10;
			Paint.box(g, cx0, hy + 6, cx0 + cw, hy + 17, 3f, Theme.alpha(headChipColor, 0x30));
			Ui.text(g, headChip, cx0 + 5, hy + 7.5f, headChipColor, Weight.SEMIBOLD, Ui.Size.SMALL);
		}
		g.fill(mainX + 1, hy + PAGE_HEAD, x1 - 1, hy + PAGE_HEAD + 1, Theme.LINE);

		// Page content. Nothing under an open drop-down list shows hover.
		int[] dl = dropList();
		boolean overList = dl != null && in(mx, my, dl[0], dl[1], dl[2], dl[3]);
		int hmx = overList ? -1000 : mx, hmy = overList ? -1000 : my;
		long now = Motion.now();
		float shown = Motion.on() ? Motion.easeOut(Motion.progress(pageShownAt, now, Motion.SHORT_MS)) : 1f;
		int cx = contentX0(), cy = contentY0() - scroll + Math.round((1f - shown) * 8f);
		tipStack = null;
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
			drawItem(g, it, cx + it.x(), top, hmx, hmy, i == draggingIndex, i == dropItem, i);
		}
		// Page fade (V5): the window colour over the new page, clearing as it arrives. One fill.
		if (shown < 1f) g.fill(mainX + 1, contentY0() - 3, x1 - 1, contentY1() + 3, Theme.alpha(opaqueWindow, Math.round((1f - shown) * 255)));
		g.disableScissor();
		if (tipStack != null && !tipStack.isEmpty() && dl == null) g.setTooltipForNextFrame(font, tipStack, mx, my);

		// Scroll bar
		int max = maxScroll();
		if (max > 0) {
			int trackH = contentY1() - contentY0();
			int barH = Math.max(14, trackH * trackH / contentHeight);
			int barY = contentY0() + (trackH - barH) * scroll / max;
			Paint.box(g, x1 - 7, barY, x1 - 4, barY + barH, 1.5f, Theme.DIM);
		}
		drawJobBar(g, mainX, hy);
		if (dl != null) drawDropList(g, dl, mx, my);
		if (skillOpen) drawSkillList(g, mx, my);
	}

	private String jobKey = "", jobText = "";

	/**
	 * Long background jobs (V24): a slim bar along the top edge of the page area and a short label at the
	 * right of the page heading. Two fills and one text when a job shows; nothing at all otherwise.
	 */
	private void drawJobBar(GuiGraphicsExtractor g, int mainX, int headY) {
		dev.tige.coaltracker.jobs.JobBoard.View v = dev.tige.coaltracker.jobs.Jobs.view();
		if (v == null) return;
		boolean failed = v.state() == dev.tige.coaltracker.jobs.JobBoard.State.FAILED;
		int a = Math.round(v.alpha() * 255);
		if (a <= 0) return;
		int color = failed ? Theme.BAD : v.state() == dev.tige.coaltracker.jobs.JobBoard.State.DONE ? Theme.GOOD : Theme.ACCENT;
		int bx0 = mainX + 1, bx1 = x1 - 8, by0 = y0 + 1, by1 = y0 + 3;
		g.fill(bx0, by0, bx1, by1, Theme.alpha(color, Math.round(0x38 * v.alpha())));
		int w = bx1 - bx0;
		if (failed) {
			g.fill(bx0, by0, bx1, by1, Theme.alpha(color, a));
		} else if (v.fraction() >= 0) {
			g.fill(bx0, by0, bx0 + Math.round(w * v.fraction()), by1, Theme.alpha(color, a));
		} else if (Motion.on()) {
			float[] seg = dev.tige.coaltracker.jobs.JobBoard.slide(dev.tige.coaltracker.jobs.Jobs.clock(), 1400);
			int sx0 = bx0 + Math.round(w * seg[0]), sx1 = bx0 + Math.round(w * seg[1]);
			if (sx1 > sx0) g.fill(sx0, by0, sx1, by1, Theme.alpha(color, a));
		} else {
			g.fill(bx0, by0, bx1, by1, Theme.alpha(color, a / 2));
		}
		// Label, rebuilt only when what it says changes.
		String pct = failed ? "" : dev.tige.coaltracker.jobs.JobBoard.percent(v.fraction());
		String key = v.label() + '|' + pct + '|' + v.others() + '|' + v.state();
		if (!key.equals(jobKey)) {
			jobKey = key;
			String t = v.state() == dev.tige.coaltracker.jobs.JobBoard.State.DONE ? v.label() + " · done"
					: v.label() + (pct.isEmpty() ? "…" : " · " + pct);
			if (v.others() > 0) t += "  (+" + v.others() + " more)";
			jobText = Ui.fit(t, Weight.REGULAR, Ui.Size.SMALL, Math.max(40, (x1 - mainX) / 2));
		}
		Ui.right(g, jobText, x1 - Theme.PAD - 4, headY + 8, Theme.alpha(failed ? Theme.BAD : Theme.MUTED, a), Weight.REGULAR, Ui.Size.SMALL);
	}

	private void drawSkillList(GuiGraphicsExtractor g, int mx, int my) {
		int[] l = skillList();
		int chosen = skillIndex();
		boolean reveal = reveal(g, l, skillShownAt, true);
		Paint.shadow(g, l[0], l[1], l[2], l[3], 4f, 6, Theme.SHADOW);
		Paint.panel(g, l[0], l[1], l[2], l[3], 4f, Theme.PANEL_2, Theme.alpha(Theme.ACCENT, 0x60));
		for (int k = 0; k < skillLabels.length; k++) {
			int ry = l[1] + 3 + k * DROP_ROW;
			boolean on = k == chosen, hover = in(mx, my, l[0] + 3, ry, l[2] - 3, ry + DROP_ROW);
			if (hover || on) Paint.box(g, l[0] + 3, ry, l[2] - 3, ry + DROP_ROW, 3f, hover ? Theme.PANEL_HOVER : Theme.ACCENT_SOFT);
			if (on) {
				Paint.line(g, l[0] + 7, ry + 6.5f, l[0] + 9f, ry + 8.5f, 0.7f, Theme.ACCENT);
				Paint.line(g, l[0] + 9f, ry + 8.5f, l[0] + 13f, ry + 4f, 0.7f, Theme.ACCENT);
			}
			Ui.text(g, skillLabels[k], l[0] + 17, ry + 3, k > 0 && Mod.cfg.skillColors ? skillLabelColor(k) : on ? Theme.ACCENT : Theme.TEXT, on ? Weight.SEMIBOLD : Weight.REGULAR);
		}
		if (reveal) g.disableScissor();
	}

	/** Development preview only: plays the page fade and count-up again, and slides every toggle knob (V5). */
	public void previewReplayMotion() {
		pageShown();
		for (var e : knobs.values()) {
			e[0] = e[1] == 0 ? 1000 : 0; // slide in from the other side
			e[2] = Motion.now();
		}
	}

	/** Development preview only: shows the skill list open. */
	public void previewOpenSkill() {
		skillOpen = true;
		skillShownAt = Motion.now();
	}

	private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
		int lx = x0 + 10, ly = y0 + 10;
		// Logo (3.40.0, Tige's pick): an amber hexagon with a pickaxe cut out.
		Paint.logo(g, lx, ly, 19, Theme.ACCENT);
		Ui.text(g, "SkyCompanion", lx + 24, ly, Theme.TEXT, Weight.SEMIBOLD);
		String v = "v" + Ui.version();
		int vw = Ui.width(v, Weight.SEMIBOLD);
		Paint.box(g, lx + 24, ly + 11, lx + 24 + vw + 8, ly + 21, 3f, Theme.ACCENT_SOFT);
		Ui.text(g, v, lx + 28, ly + 12, Theme.ACCENT, Weight.SEMIBOLD);
		g.fill(x0 + 8, y0 + 37, x0 + Theme.NAV_WIDTH - 8, y0 + 38, Theme.LINE);

		int[] sk = skillSwitch();
		boolean skHover = !skillOpen && dropItem < 0 && in(mx, my, sk[0], sk[1], sk[2], sk[3]);
		Paint.panel(g, sk[0], sk[1], sk[2], sk[3], 4f, skHover ? Theme.PANEL_HOVER : Theme.PANEL,
				skillOpen ? Theme.alpha(Theme.ACCENT, 0x90) : skHover ? Theme.DIM : Theme.BORDER);
		Ui.text(g, "Skill", sk[0] + 7, sk[1] + 3, Theme.MUTED, Weight.REGULAR);
		Ui.text(g, skillLabels[skillIndex()], sk[0] + 9 + Ui.width("Skill", Weight.REGULAR), sk[1] + 3, skillLabelColor(skillIndex()), Weight.SEMIBOLD);
		// Chevron like the page drop-downs: down when closed, up while open.
		float tip = skillOpen ? 4.5f : 7f, ends = skillOpen ? 7f : 4.5f;
		int chev = skillOpen ? Theme.ACCENT : Theme.MUTED;
		Paint.line(g, sk[2] - 11, sk[1] + ends, sk[2] - 8.5f, sk[1] + tip, 0.6f, chev);
		Paint.line(g, sk[2] - 8.5f, sk[1] + tip, sk[2] - 6f, sk[1] + ends, 0.6f, chev);
		if (skillOpen) { mx = -1000; my = -1000; } // nothing under the open list shows hover

		int ny = navTop() - navScroll;
		boolean clip = navMax() > 0;
		if (clip) g.enableScissor(x0 + 1, navTop(), x0 + Theme.NAV_WIDTH, navBottom());
		boolean overNav = my >= navTop() && my < navBottom();
		Pages.Group group = null;
		for (Pages.Page p : Pages.visiblePages()) {
			if (p.group != group) {
				group = p.group;
				Ui.text(g, group.title.toUpperCase(Locale.ROOT), x0 + 12, ny + groupRow - 9, Theme.DIM, Weight.SEMIBOLD, Ui.Size.SMALL);
				ny += groupRow;
			}
			boolean on = p == page && !searching();
			boolean hover = overNav && in(mx, my, x0 + 6, ny, x0 + Theme.NAV_WIDTH - 6, ny + navRow);
			if (on || hover) Paint.box(g, x0 + 6, ny, x0 + Theme.NAV_WIDTH - 6, ny + navRow - 1, 4f, on ? Theme.PANEL_2 : Theme.PANEL);
			if (on) Paint.box(g, x0 + 6, ny + 3, x0 + 8, ny + navRow - 4, 1f, Theme.ACCENT);
			int tx = x0 + 14;
			if (Icons.on()) {
				// V7: the page's item; the open page's sits on an accent chip. Rows scrolled out of view get none (each item costs a render state).
				int box = Math.max(9, Math.min(12, navRow - 3));
				float iy = ny + (navRow - 1 - box) / 2f;
				boolean seen = ny + navRow > navTop() && ny < navBottom();
				if (seen && on) Icons.chip(g, IconBook.page(p), tx - 1, iy, box, Theme.ACCENT_SOFT);
				else if (seen) Icons.draw(g, IconBook.page(p), tx, iy + 1, box - 2);
				tx += box + 4;
			}
			Ui.text(g, p.title, tx, ny + (navRow - 9) / 2f, on || hover ? Theme.TEXT : Theme.MUTED, on ? Weight.SEMIBOLD : Weight.REGULAR);
			ny += navRow;
		}
		if (clip) {
			g.disableScissor();
			int track = navBottom() - navTop(), barH = Math.max(10, track * track / navHeight);
			int barY = navTop() + (track - barH) * navScroll / navMax();
			Paint.box(g, x0 + Theme.NAV_WIDTH - 4, barY, x0 + Theme.NAV_WIDTH - 2, barY + barH, 1f, Theme.DIM);
		}

		// Tracker status at the bottom.
		if (!showStatus) return;
		int sy = y1 - 22;
		g.fill(x0 + 8, sy - 6, x0 + Theme.NAV_WIDTH - 8, sy - 5, Theme.LINE);
		pill(g, x0 + 10, sy, statusText, status.color());
	}

	/** A small rounded label with a dot, in a colour: "● Tracking". */
	public static void pill(GuiGraphicsExtractor g, float x, float y, String text, int color) {
		int w = Ui.width(text, Weight.SEMIBOLD) + 16;
		Paint.box(g, x, y, x + w, y + 12, 6f, Theme.alpha(color, 0x22));
		Paint.outline(g, x, y, x + w, y + 12, 6f, Theme.alpha(color, 0x55));
		Paint.circle(g, x + 6.5f, y + 6f, 2f, color);
		Ui.text(g, text, x + 11, y + 2, color, Weight.SEMIBOLD);
	}

	private void drawTopBar(GuiGraphicsExtractor g, int mx, int my) {
		int[] s = searchBox();
		boolean sHover = in(mx, my, s[0], s[1], s[2], s[3]);
		Paint.panel(g, s[0], s[1], s[2], s[3], 4f, Theme.PANEL, searchFocused ? Theme.alpha(Theme.ACCENT, 0x90) : sHover ? Theme.DIM : Theme.BORDER);
		Paint.magnifier(g, s[0] + 9, s[1] + 7.5f, searchFocused ? Theme.ACCENT : Theme.MUTED, Theme.PANEL);
		if (query.isEmpty() && !searchFocused) {
			String hint = page == Pages.Page.STORAGE && !searching() ? "Search items…" : page == Pages.Page.AFFORD && !searching() ? "Add item or coins…" : "Search settings and pages…";
			Ui.text(g, Ui.fit(hint, Weight.REGULAR, s[2] - s[0] - 22), s[0] + 18, s[1] + 4, Theme.DIM, Weight.REGULAR);
		} else {
			Ui.text(g, query, s[0] + 18, s[1] + 4, Theme.TEXT, Weight.REGULAR);
			if (searchFocused && (ticks / 10) % 2 == 0) {
				int cx = s[0] + 18 + Ui.width(query, Weight.REGULAR) + 1;
				g.fill(cx, s[1] + 3, cx + 1, s[3] - 3, Theme.ACCENT);
			}
		}

		if (viewSwitchShown()) {
			int[] v = viewSwitch();
			Paint.panel(g, v[0], v[1], v[2], v[3], 4f, Theme.PANEL, Theme.BORDER);
			int c = viewChoice();
			int[] xs = {v[0] + 2, v[4], v[5], v[2] - 2};
			Paint.box(g, xs[c], v[1] + 2, xs[c + 1], v[3] - 2, 3f, Theme.PANEL_2);
			Ui.centered(g, "Session", (xs[0] + xs[1]) / 2f + 1, v[1] + 4, c == 0 ? Theme.GOOD : Theme.MUTED, Weight.SEMIBOLD);
			Ui.centered(g, "Profile", (xs[1] + xs[2]) / 2f, v[1] + 4, c == 1 ? Theme.BLUE : Theme.MUTED, Weight.SEMIBOLD);
			Ui.centered(g, "Lifetime", (xs[2] + xs[3]) / 2f, v[1] + 4, c == 2 ? Theme.BLUE : Theme.MUTED, Weight.SEMIBOLD);
		}

		int[] h = hudButton();
		boolean hHover = in(mx, my, h[0], h[1], h[2], h[3]);
		Paint.panel(g, h[0], h[1], h[2], h[3], 4f, hHover ? Theme.PANEL_HOVER : Theme.PANEL, hHover ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
		Ui.centered(g, "Edit HUD", (h[0] + h[2]) / 2f, h[1] + 4, Theme.TEXT, Weight.SEMIBOLD);

		int[] c = closeButton();
		boolean cHover = in(mx, my, c[0], c[1], c[2], c[3]);
		if (cHover) Paint.box(g, c[0], c[1], c[2], c[3], 4f, Theme.alpha(Theme.BAD, 0x30));
		Paint.cross(g, (c[0] + c[2]) / 2f, (c[1] + c[3]) / 2f, 3.5f, cHover ? Theme.BAD : Theme.MUTED);
	}

	private void drawItem(GuiGraphicsExtractor g, Item it, int ax, int y, int mx, int my, boolean dragging, boolean open, int index) {
		int bx = ax + it.w();
		boolean hover = in(mx, my, ax, y, bx, y + it.h()) && in(mx, my, contentX0(), contentY0(), contentX1(), contentY1());
		switch (it.kind()) {
			case TITLE -> {
				String t = it.label().get(0);
				int tx = ax;
				if (Icons.on()) {
					// V7: an item for the section, on an accent chip; the page's own item when no word matches.
					Icons.chip(g, Icons.forTitle(t, IconBook.page(page)), ax, y + 1, 12, Theme.ACCENT_SOFT);
					tx += 16;
				}
				Ui.text(g, t, tx, y + 3, Theme.ACCENT, Weight.SEMIBOLD);
				int tw = Ui.width(t, Weight.SEMIBOLD);
				g.fill(tx + tw + 6, y + 7, bx, y + 8, Theme.LINE);
			}
			case CONTROL -> drawControl(g, it, ax, y, bx, hover || open, dragging, open);
			case TILES -> {
				List<Row.Card> cards = ((Row.Cards) it.row()).cards();
				int n = cards.size(), cw = (it.w() - GAP * (n - 1)) / n;
				for (int i = 0; i < n; i++) {
					int cx = ax + i * (cw + GAP);
					Row.Card card = cards.get(i);
					Paint.panel(g, cx, y, cx + cw, y + it.h(), Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
					Ui.text(g, card.label(), cx + 8, y + 7, Theme.MUTED, Weight.REGULAR);
					String value = card.value();
					int color = card.color();
					if (Motion.on()) {
						// V5: count up on a new page, glide to new values, money per hour flashes green or red.
						long now = Motion.now();
						String key = index + "|" + i + "|" + card.label();
						Motion.Count cnt = counts.get(key);
						if (cnt == null) counts.put(key, cnt = new Motion.Count(value, now - pageShownAt < Motion.SHORT_MS, now));
						else cnt.set(value, now);
						value = cnt.text(now);
						if (moneyRate(card.label())) color = cnt.flash(color, now, Theme.GOOD, Theme.BAD);
					}
					Ui.text(g, value, cx + 8, y + 18, color, Weight.SEMIBOLD, Ui.Size.MEDIUM);
				}
			}
			case GRAPH -> {
				Row.Graph gr = (Row.Graph) it.row();
				Paint.panel(g, ax, y, bx, y + it.h(), Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
				Ui.text(g, gr.caption(), ax + 8, y + 7, Theme.MUTED, Weight.REGULAR);
				Ui.right(g, gr.topLabel(), bx - 8, y + 7, Theme.TEXT, Weight.SEMIBOLD);
				int gy0 = y + 20, gy1 = y + it.h() - 6;
				for (int k = 0; k <= 2; k++) g.fill(ax + 8, gy0 + (gy1 - gy0) * k / 2, bx - 8, gy0 + (gy1 - gy0) * k / 2 + 1, 0x14FFFFFF);
				double max = 0;
				for (double d : gr.values()) max = Math.max(max, d);
				if (gr.values().length >= 2 && max > 0) {
					Paint.sparkline(g, ax + 8, gy0, bx - 8, gy1, gr.values(), gr.color(), true);
					if (hover && !dragging && !open && dropItem < 0) drawGraphHover(g, gr, ax + 8, gy0, bx - 8, gy1, mx, my);
				} else Ui.centered(g, "Not enough data yet", (ax + bx) / 2f, (gy0 + gy1) / 2f - 4, Theme.MUTED, Weight.REGULAR);
			}
			case PIE -> drawPie(g, (Row.Pie) it.row(), ax, y, bx, it.h(), hover && !dragging && dropItem < 0 ? mx : Integer.MIN_VALUE, my);
			case BUTTONS -> {
				int bxs = ax;
				for (Row.Button b : ((Row.Buttons) it.row()).buttons()) {
					int w = buttonWidth(b);
					boolean bh = in(mx, my, bxs, y + 2, bxs + w, y + 2 + BUTTON_H);
					Paint.panel(g, bxs, y + 2, bxs + w, y + 2 + BUTTON_H, 4f, bh ? Theme.PANEL_HOVER : Theme.PANEL_2, bh ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
					Ui.centered(g, b.label(), bxs + w / 2f, y + 7, Theme.TEXT, Weight.SEMIBOLD);
					bxs += w + 6;
				}
			}
			case LIST -> drawListRow(g, it, ax, y, bx, hover);
			case GRID -> drawGrid(g, (Row.Grid) it.row(), ax, y, bx, it.h(), mx, my);
			case HOME -> drawHome(g, (Row.Home) it.row(), ax, y, mx, my);
			case LOADOUT -> drawLoadout(g, (Row.Loadout) it.row(), ax, y, bx, it.h(), mx, my);
			case STEPPER -> drawStepper(g, (Row.Stepper) it.row(), ax, y, bx, mx, my);
			case TABS -> drawTabs(g, (Row.Tabs) it.row(), ax, y, bx, mx, my);
		}
	}

	// ---- Home page (V9, 3.49.0) --------------------------------------------------------------------

	/** Top-left of slot k, relative to the grid. */
	private int slotX(int k) { return (k % homeCols) * (homeTileW + GAP); }
	private int slotY(int k) { return (k / homeCols) * (HOME_TILE_H + GAP); }

	/** The laid-out Home grid item, or null. */
	private Item homeItem() {
		for (Item it : items) if (it.kind() == Kind.HOME) return it;
		return null;
	}

	/** The slot the dragged card would land in, from the mouse. */
	private int dropSlot(Item it, double mx, double my, int n) {
		// The dragged card's centre, in grid coordinates.
		double cx = mx - grabX - (contentX0() + it.x()) + homeTileW / 2.0, cy = my - grabY - (contentY0() - scroll + it.y()) + HOME_TILE_H / 2.0;
		return HomeLayout.slotAt(cx, cy, homeCols, homeTileW, HOME_TILE_H, GAP, n);
	}

	/** The tile under a point (by card), or null; {@code close} set when on its remove cross. */
	private HomeCard homeAt(Item it, Row.Home hm, double mx, double my, boolean[] close) {
		int ax = contentX0() + it.x(), ay = contentY0() - scroll + it.y();
		for (int k = 0; k < hm.tiles().size(); k++) {
			int x = ax + slotX(k), y = ay + slotY(k);
			if (in(mx, my, x, y, x + homeTileW, y + HOME_TILE_H)) {
				if (close != null) close[0] = in(mx, my, x + homeTileW - 17, y + 3, x + homeTileW - 3, y + 17);
				return hm.tiles().get(k).card();
			}
		}
		return null;
	}

	private void drawHome(GuiGraphicsExtractor g, Row.Home hm, int ax, int y, int mx, int my) {
		List<Row.Tile> tiles = hm.tiles();
		boolean dragging = homeDrag && homePress != null;
		Row.Tile held = null;
		List<Row.Tile> order = tiles;
		Item it = dragging ? homeItem() : null;
		if (dragging && it != null) {
			for (Row.Tile t : tiles) if (t.card() == homePress) held = t;
			if (held != null) {
				int to = dropSlot(it, mx, my, tiles.size());
				order = new ArrayList<>(tiles);
				order.remove(held);
				order.add(Math.min(to, order.size()), held);
			}
		}
		boolean inContent = in(mx, my, contentX0(), contentY0(), contentX1(), contentY1());
		for (int k = 0; k < order.size(); k++) {
			Row.Tile t = order.get(k);
			int x = ax + slotX(k), ty = y + slotY(k);
			if (t == held) {
				// Where the card will land: an outline only.
				Paint.outline(g, x, ty, x + homeTileW, ty + HOME_TILE_H, Theme.CARD_RADIUS, Theme.alpha(Theme.ACCENT, 0x90));
				continue;
			}
			boolean hover = !dragging && inContent && in(mx, my, x, ty, x + homeTileW, ty + HOME_TILE_H);
			drawTile(g, t, x, ty, hover, hover && in(mx, my, x + homeTileW - 17, ty + 3, x + homeTileW - 3, ty + 17), false);
		}
		if (held != null) {
			float fx = mx - grabX, fy = my - grabY;
			Paint.shadow(g, fx, fy, fx + homeTileW, fy + HOME_TILE_H, Theme.CARD_RADIUS, 8, Theme.SHADOW);
			drawTile(g, held, Math.round(fx), Math.round(fy), true, false, true);
		}
	}

	private void drawTile(GuiGraphicsExtractor g, Row.Tile t, int x, int y, boolean hover, boolean overClose, boolean lifted) {
		int bx = x + homeTileW, by = y + HOME_TILE_H;
		Paint.panel(g, x, y, bx, by, Theme.CARD_RADIUS, hover ? Theme.PANEL_HOVER : Theme.PANEL, lifted ? Theme.alpha(Theme.ACCENT, 0x90) : hover ? Theme.DIM : Theme.BORDER);
		String[] txt = homeText.get(t.card());
		if (txt == null) return;
		int tx = x + 8;
		if (Icons.on()) {
			Icons.chip(g, t.card().icon, x + 7, y + 6, 12, Theme.ACCENT_SOFT);
			tx += 16;
		}
		Ui.text(g, txt[0], tx, y + 8, Theme.MUTED, Weight.REGULAR);
		if (hover && !lifted) {
			if (overClose) Paint.box(g, bx - 17, y + 3, bx - 3, y + 17, 3f, Theme.alpha(Theme.BAD, 0x30));
			Paint.cross(g, bx - 10, y + 10, 3f, overClose ? Theme.BAD : Theme.DIM);
		}
		String value = txt[1];
		int color = t.color();
		if (Motion.on()) {
			long now = Motion.now();
			String key = "home|" + t.card().name();
			Motion.Count cnt = counts.get(key);
			if (cnt == null) counts.put(key, cnt = new Motion.Count(value, now - pageShownAt < Motion.SHORT_MS, now));
			else cnt.set(value, now);
			value = cnt.text(now);
			if (t.card() == HomeCard.COINS_HOUR) color = cnt.flash(color, now, Theme.GOOD, Theme.BAD);
		}
		Ui.text(g, value, x + 8, y + 23, color, Weight.SEMIBOLD, Ui.Size.MEDIUM);
		Ui.text(g, txt[2], x + 8, y + 44, Theme.MUTED, Weight.REGULAR);
		if (!Double.isNaN(t.ring())) {
			float cx = bx - 25, cy = y + 36, r = 15f;
			Paint.pie(g, cx, cy, r, new double[]{t.ring(), 1 - t.ring()}, List.of(Theme.ACCENT, Theme.TRACK), Theme.TRACK, 0, 0, r - 3.5f);
			Ui.centered(g, t.ringText(), cx, cy - 4, Theme.TEXT, Weight.SEMIBOLD);
		} else if (t.spark() != null && t.spark().length >= 2) {
			int w = Math.min(70, homeTileW / 3);
			Paint.sparkline(g, bx - 8 - w, y + 24, bx - 8, y + 42, t.spark(), color, false);
		}
	}

	// ---- Progression guide (3.58.0) -----------------------------------------------------------------

	/** A clickable area drawn this frame. */
	private record Hit(int x0, int y0, int x1, int y1, Runnable action) {}

	private final List<Hit> hits = new ArrayList<>();
	private final java.util.Map<String, net.minecraft.world.item.ItemStack> guideStacks = new java.util.HashMap<>();

	private static final int LO_SLOT = 20, LO_COL = 64, LO_LEFT = 2 * LO_COL + 16, CHIP_H = 13;

	/** The stack to draw for a guide id (pets: the repo's pet ids), or a barrier. */
	private net.minecraft.world.item.ItemStack guideStack(String id) {
		if (id == null || id.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
		var repo = dev.tige.coaltracker.itemlist.ItemList.repo();
		if (repo == null) return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BARRIER);
		return guideStacks.computeIfAbsent(id, k -> {
			for (String c : List.of(k, k + ";4", k + ";5", k + ";3", k + ";2"))
				if (repo.get(c) != null) return dev.tige.coaltracker.itemlist.ItemStacks.of(repo, c);
			return dev.tige.coaltracker.itemlist.ItemStacks.of(repo, k);
		});
	}

	private int loadoutLeftHeight(Row.Loadout lo) {
		return 8 + 10 + 4 * (LO_SLOT + 4) + 6 + 10 + (LO_SLOT + 4) + 6 + 10 + (LO_SLOT + 4) + 8 + lo.summary().size() * 11 + 6;
	}

	private int loadoutHeight(Row.Loadout lo, int width) {
		return Math.max(loadoutLeftHeight(lo), detailHeight(lo.detail(), width - LO_LEFT - GAP));
	}

	private static int chipW(Row.Chip c) {
		return Ui.width(c.text(), Weight.REGULAR) + 10;
	}

	/** Rows a chip strip needs after a label of width {@code lead}. */
	private static int chipRows(List<Row.Chip> chips, int lead, int w) {
		if (chips.isEmpty()) return 0;
		int x = lead, rows = 1;
		for (Row.Chip c : chips) {
			int cw = chipW(c);
			if (x > lead && x + cw > w) {
				rows++;
				x = 0;
			}
			x += cw + 4;
		}
		return rows;
	}

	private int detailHeight(Row.Detail d, int w) {
		if (d == null) return 60;
		int inner = w - 20;
		int h = 10 + 28 + 4;
		h += wrap(d.why(), Weight.REGULAR, inner).size() * 10 + 6;
		int lead = Ui.width("Enchants to apply", Weight.SEMIBOLD) + 6;
		h += chipRows(d.enchants(), lead, inner) * (CHIP_H + 3) + (d.enchants().isEmpty() ? 0 : 4);
		lead = Ui.width("Upgrades to apply", Weight.SEMIBOLD) + 6;
		h += chipRows(d.upgrades(), lead, inner) * (CHIP_H + 3) + (d.upgrades().isEmpty() ? 0 : 4);
		if (!d.buttons().isEmpty()) h += BUTTON_H + 6;
		return h + 8;
	}

	private static int stateColor(int state) {
		return switch (state) {
			case 0 -> Theme.GOOD;
			case 1 -> Theme.WARN;
			case 2 -> Theme.BLUE;
			case 3 -> Theme.BAD;
			default -> Theme.DIM;
		};
	}

	private void drawLoadout(GuiGraphicsExtractor g, Row.Loadout lo, int ax, int y, int bx, int h, int mx, int my) {
		boolean inContent = in(mx, my, contentX0(), contentY0(), contentX1(), contentY1());
		// Left: the slots.
		int lx1 = ax + LO_LEFT;
		Paint.panel(g, ax, y, lx1, y + h, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		int c0 = ax + 8, c1 = ax + 8 + LO_COL;
		int ty = y + 8;
		Ui.text(g, "ARMOR", c0, ty, Theme.MUTED, Weight.SEMIBOLD, Ui.Size.SMALL);
		Ui.text(g, "EQUIPMENT", c1, ty, Theme.MUTED, Weight.SEMIBOLD, Ui.Size.SMALL);
		ty += 10;
		for (int k = 0; k < 4; k++) {
			if (k < lo.armor().size()) drawSlot(g, lo, lo.armor().get(k), c0, ty + k * (LO_SLOT + 4), mx, my, inContent);
			if (k < lo.equipment().size()) drawSlot(g, lo, lo.equipment().get(k), c1, ty + k * (LO_SLOT + 4), mx, my, inContent);
		}
		ty += 4 * (LO_SLOT + 4) + 6;
		Ui.text(g, "PETS", c0, ty, Theme.MUTED, Weight.SEMIBOLD, Ui.Size.SMALL);
		ty += 10;
		for (int k = 0; k < lo.pets().size(); k++) drawSlot(g, lo, lo.pets().get(k), c0 + k * (LO_SLOT + 6), ty, mx, my, inContent);
		ty += LO_SLOT + 4 + 6;
		Ui.text(g, "TOOLS", c0, ty, Theme.MUTED, Weight.SEMIBOLD, Ui.Size.SMALL);
		ty += 10;
		for (int k = 0; k < lo.tools().size(); k++) drawSlot(g, lo, lo.tools().get(k), c0 + k * (LO_SLOT + 6), ty, mx, my, inContent);
		ty += LO_SLOT + 4 + 6;
		g.fill(ax + 8, ty, lx1 - 8, ty + 1, Theme.LINE);
		ty += 5;
		for (String[] kv : lo.summary()) {
			Ui.text(g, Ui.fit(kv[0], Weight.REGULAR, LO_LEFT / 2 - 4), ax + 8, ty, Theme.MUTED, Weight.REGULAR);
			Ui.right(g, Ui.fit(kv[1], Weight.SEMIBOLD, LO_LEFT / 2 + 4), lx1 - 8, ty, Theme.TEXT, Weight.SEMIBOLD);
			ty += 11;
		}
		// Right: the clicked item's card.
		int rx0 = lx1 + GAP;
		Row.Detail d = lo.detail();
		int dh = detailHeight(d, bx - rx0);
		Paint.panel(g, rx0, y, bx, y + dh, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		if (d == null) {
			Ui.text(g, "Click a slot to see what it needs.", rx0 + 10, y + 12, Theme.MUTED, Weight.REGULAR);
			return;
		}
		int x = rx0 + 10, inner = bx - rx0 - 20;
		int yy = y + 10;
		g.fill(x, yy, x + 24, yy + 24, Theme.PANEL_2);
		var st = guideStack(d.itemId());
		if (!st.isEmpty()) {
			g.item(st, x + 4, yy + 4);
			if (inContent && in(mx, my, x, yy, x + 24, yy + 24)) tipStack = st;
		}
		Ui.text(g, Ui.fit(d.name(), Weight.SEMIBOLD, Ui.Size.MEDIUM, inner - 32), x + 30, yy, d.nameColor(), Weight.SEMIBOLD, Ui.Size.MEDIUM);
		int px = x + 30, py = yy + 15;
		for (Row.Chip c : d.pills()) {
			int w = chipW(c);
			if (px + w > x + inner) break;
			int col = c.state() < 0 ? Theme.MUTED : stateColor(c.state());
			Paint.panel(g, px, py, px + w, py + CHIP_H, 3f, Theme.PANEL_2, Theme.alpha(col, 0x90));
			Ui.text(g, c.text(), px + 5, py + 3, c.state() < 0 ? Theme.TEXT : col, Weight.REGULAR);
			px += w + 4;
		}
		yy += 28 + 4;
		for (String l : wrap(d.why(), Weight.REGULAR, inner)) {
			Ui.text(g, l, x, yy, Theme.TEXT, Weight.REGULAR);
			yy += 10;
		}
		yy += 6;
		yy = drawChips(g, "Enchants to apply", d.enchants(), x, yy, inner);
		yy = drawChips(g, "Upgrades to apply", d.upgrades(), x, yy, inner);
		int bxs = x;
		for (Row.Button b : d.buttons()) {
			int w = buttonWidth(b);
			boolean bh = inContent && in(mx, my, bxs, yy, bxs + w, yy + BUTTON_H);
			Paint.panel(g, bxs, yy, bxs + w, yy + BUTTON_H, 4f, bh ? Theme.PANEL_HOVER : Theme.PANEL_2, bh ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
			Ui.centered(g, b.label(), bxs + w / 2f, yy + 5, Theme.TEXT, Weight.SEMIBOLD);
			hits.add(new Hit(bxs, yy, bxs + w, yy + BUTTON_H, b.action()));
			bxs += w + 6;
		}
	}

	private int drawChips(GuiGraphicsExtractor g, String label, List<Row.Chip> chips, int x, int y, int inner) {
		if (chips.isEmpty()) return y;
		Ui.text(g, label, x, y + 3, Theme.TEXT, Weight.SEMIBOLD);
		int lead = Ui.width(label, Weight.SEMIBOLD) + 6;
		int cx = lead, cy = y;
		for (Row.Chip c : chips) {
			int w = chipW(c);
			if (cx > lead && cx + w > inner) {
				cx = 0;
				cy += CHIP_H + 3;
			}
			int col = stateColor(c.state() == 0 ? 0 : c.state() == 2 ? 1 : 3);
			Paint.panel(g, x + cx, cy, x + cx + w, cy + CHIP_H, 3f, Theme.PANEL_2, Theme.alpha(col, 0x70));
			Ui.text(g, c.text(), x + cx + 5, cy + 3, c.state() == 0 ? Theme.GOOD : Theme.TEXT, Weight.REGULAR);
			cx += w + 4;
		}
		return cy + CHIP_H + 3 + 4;
	}

	private void drawSlot(GuiGraphicsExtractor g, Row.Loadout lo, Row.LoadSlot s, int x, int y, int mx, int my, boolean inContent) {
		int col = stateColor(s.state());
		boolean hover = inContent && in(mx, my, x, y, x + LO_SLOT, y + LO_SLOT);
		Paint.panel(g, x, y, x + LO_SLOT, y + LO_SLOT, 3f, hover ? Theme.PANEL_HOVER : Theme.PANEL_2, s.selected() ? Theme.TEXT : Theme.alpha(col, 0xC0));
		var st = guideStack(s.itemId());
		if (!st.isEmpty()) {
			g.item(st, x + 2, y + 2);
			if (s.state() >= 3) g.fill(x + 1, y + 1, x + LO_SLOT - 1, y + LO_SLOT - 1, Theme.alpha(Theme.PANEL_2, 0xA0)); // faded = missing
		}
		// Corner badge: + missing, ! needs upgrades, ✓ have, s storage, ? unknown.
		String mark = switch (s.state()) { case 0 -> "✓"; case 1 -> "!"; case 2 -> "s"; case 3 -> "+"; default -> "?"; };
		Paint.circle(g, x + LO_SLOT - 1, y + LO_SLOT - 1, 4.5f, col);
		Ui.centered(g, mark, x + LO_SLOT - 1, y + LO_SLOT - 4.5f, 0xFF111111, Weight.SEMIBOLD);
		if (hover) tipStack = st;
		String key = s.key();
		hits.add(new Hit(x, y, x + LO_SLOT, y + LO_SLOT, () -> lo.pick().accept(key)));
	}

	/** Tabs across the page (3.78.0): one rounded strip, the picked tab filled with the soft accent. */
	private void drawTabs(GuiGraphicsExtractor g, Row.Tabs tb, int ax, int y, int bx, int mx, int my) {
		int n = Math.max(1, tb.names().size());
		Paint.panel(g, ax, y, bx, y + 24, 5f, Theme.PANEL, Theme.BORDER);
		// Each tab as wide as its name plus an equal share of the room left, so long names never touch.
		float[] tw = new float[n];
		float sum = 0;
		for (int k = 0; k < tb.names().size(); k++) sum += tw[k] = Ui.width(tb.names().get(k), Weight.SEMIBOLD);
		float extra = Math.max(0, (bx - ax - 4 - sum) / n);
		boolean inContent = in(mx, my, contentX0(), contentY0(), contentX1(), contentY1());
		float left = ax + 2;
		for (int k = 0; k < tb.names().size(); k++) {
			int x0 = Math.round(left), x1 = Math.round(left + tw[k] + extra);
			left += tw[k] + extra;
			boolean sel = k == tb.selected(), hover = inContent && in(mx, my, x0, y, x1, y + 24);
			if (sel || hover) Paint.box(g, x0, y + 2, x1, y + 22, 4f, sel ? Theme.ACCENT_SOFT : Theme.PANEL_HOVER);
			String name = tb.names().get(k);
			Ui.centered(g, name, (x0 + x1) / 2f, y + 7, sel ? Theme.ACCENT : hover ? Theme.TEXT : Theme.MUTED, sel ? Weight.SEMIBOLD : Weight.REGULAR);
			int idx = k;
			hits.add(new Hit(x0, y, x1, y + 24, () -> tb.pick().accept(idx)));
		}
	}

	private void drawStepper(GuiGraphicsExtractor g, Row.Stepper sp, int ax, int y, int bx, int mx, int my) {
		int n = Math.max(1, sp.names().size());
		float w = (bx - ax - (n - 1) * 6f) / n;
		boolean inContent = in(mx, my, contentX0(), contentY0(), contentX1(), contentY1());
		for (int k = 0; k < sp.names().size(); k++) {
			int x0 = Math.round(ax + k * (w + 6)), x1 = Math.round(ax + k * (w + 6) + w);
			int state = sp.states()[k];
			boolean sel = k == sp.selected();
			int bar = state == 0 ? Theme.GOOD : state == 1 ? Theme.ACCENT : Theme.TRACK;
			boolean hover = inContent && in(mx, my, x0, y, x1, y + 34);
			g.fill(x0, y, x1, y + 3, bar);
			Ui.text(g, Ui.fit("Step " + (k + 1) + (state == 1 ? " · you are here" : state == 0 ? " · done" : ""), Weight.SEMIBOLD, Ui.Size.SMALL, x1 - x0 - 2), x0, y + 7,
					sel ? Theme.ACCENT : hover ? Theme.TEXT : Theme.MUTED, Weight.SEMIBOLD, Ui.Size.SMALL);
			Ui.text(g, Ui.fit(sp.names().get(k), Weight.SEMIBOLD, x1 - x0), x0, y + 18, sel ? Theme.TEXT : Theme.MUTED, Weight.SEMIBOLD);
			int idx = k;
			hits.add(new Hit(x0, y, x1, y + 34, () -> sp.pick().accept(idx)));
		}
	}

	/** Tiles whose value flashes on change: coins or profit per hour. */
	static boolean moneyRate(String label) {
		String l = label.toLowerCase(Locale.ROOT);
		return (l.contains("coins") || l.contains("profit")) && (l.contains("/hr") || l.contains("per hour") || l.contains("/h"));
	}

	/** A remembered storage page as a chest: name, worth, age, then the slots with their items (3.20.0). */
	private void drawGrid(GuiGraphicsExtractor g, Row.Grid gr, int ax, int y, int bx, int h, int mx, int my) {
		Paint.panel(g, ax, y, bx, y + h, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		int sx0 = ax + (bx - ax - 9 * 18) / 2, sy0 = y + 32;
		Ui.text(g, Ui.fit(gr.title(), Weight.SEMIBOLD, bx - ax - 70), sx0, y + 7, Theme.TEXT, Weight.SEMIBOLD);
		Ui.right(g, gr.right(), sx0 + 9 * 18, y + 7, Theme.ACCENT, Weight.SEMIBOLD);
		Ui.text(g, Ui.fit(gr.sub(), Weight.REGULAR, 9 * 18), sx0, y + 18, Theme.MUTED, Weight.REGULAR);
		boolean inContent = in(mx, my, contentX0(), contentY0(), contentX1(), contentY1());
		for (int r = 0; r < gr.rows(); r++)
			for (int c = 0; c < 9; c++) {
				int x = sx0 + c * 18, yy = sy0 + r * 18;
				g.fill(x, yy, x + 17, yy + 17, Theme.PANEL_2);
			}
		for (dev.tige.coaltracker.backpacks.StorageStore.Slot sl : gr.slots()) {
			int x = sx0 + (sl.index() % 9) * 18, yy = sy0 + (sl.index() / 9) * 18;
			if (sl.index() / 9 >= gr.rows()) continue;
			boolean match = gr.match().contains(sl.index());
			if (match) g.fill(x - 1, yy - 1, x + 18, yy + 18, Theme.alpha(Theme.ACCENT, 0x90));
			net.minecraft.world.item.ItemStack st = dev.tige.coaltracker.backpacks.StorageMemory.stack(sl);
			if (!st.isEmpty()) {
				g.item(st, x, yy);
				g.itemDecorations(font, st, x, yy);
			}
			if (gr.filtering() && !match) g.fill(x, yy, x + 17, yy + 17, Theme.alpha(Theme.PANEL, 0xB0));
			if (inContent && in(mx, my, x, yy, x + 17, yy + 17)) {
				g.fill(x, yy, x + 17, yy + 17, 0x40FFFFFF);
				tipStack = st;
			}
		}
	}

	private static int buttonWidth(Row.Button b) {
		return Math.max(70, Ui.width(b.label(), Weight.SEMIBOLD) + 20);
	}

	private void drawControl(GuiGraphicsExtractor g, Item it, int ax, int y, int bx, boolean hover, boolean dragging, boolean open) {
		Paint.panel(g, ax, y, bx, y + it.h(), Theme.CARD_RADIUS, hover ? Theme.PANEL_HOVER : Theme.PANEL, hover ? Theme.DIM : Theme.BORDER);
		int tx = ax + CARD_PAD, ty = y + CARD_PAD;
		for (String l : it.label()) {
			Ui.text(g, l, tx, ty, Theme.TEXT, Weight.SEMIBOLD);
			ty += 10;
		}
		for (String l : it.desc()) {
			Ui.text(g, l, tx, ty, Theme.MUTED, Weight.REGULAR);
			ty += 9;
		}
		int right = bx - CARD_PAD;
		switch (it.row()) {
			case Row.Toggle t -> {
				int sx = right - TOGGLE_W, sy = y + CARD_PAD - 1;
				float p = t.on() ? 1f : 0f;
				if (Motion.on()) p = knob(t.label(), t.on());
				Paint.box(g, sx, sy, sx + TOGGLE_W, sy + TOGGLE_H, TOGGLE_H / 2f, p >= 1f ? Theme.ACCENT : p <= 0f ? Theme.TRACK : Motion.blend(Theme.TRACK, Theme.ACCENT, p));
				float kx = sx + TOGGLE_H / 2f + (TOGGLE_W - TOGGLE_H) * p;
				Paint.circle(g, kx, sy + TOGGLE_H / 2f, TOGGLE_H / 2f - 1.6f, p >= 1f ? 0xFFFFFFFF : p <= 0f ? 0xFFC9CCD3 : Motion.blend(0xFFC9CCD3, 0xFFFFFFFF, p));
			}
			case Row.Dropdown c -> {
				int w = controlWidth(c, it.w());
				String v = Ui.fit(c.value(), Weight.SEMIBOLD, w - 18);
				Paint.panel(g, right - w, y + CARD_PAD - 3, right, y + CARD_PAD + 10, 3.5f, Theme.PANEL_2, open ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
				Ui.text(g, v, right - w + 7, y + CARD_PAD, Theme.TEXT, Weight.SEMIBOLD);
				// Chevron: points down when closed, up while the list is open.
				float tip = open ? 2.5f : 5f, ends = open ? 5f : 2.5f;
				int chev = open ? Theme.ACCENT : Theme.MUTED;
				Paint.line(g, right - 9, y + CARD_PAD + ends, right - 6.5f, y + CARD_PAD + tip, 0.6f, chev);
				Paint.line(g, right - 6.5f, y + CARD_PAD + tip, right - 4f, y + CARD_PAD + ends, 0.6f, chev);
			}
			case Row.Slider s -> {
				int w = controlWidth(s, it.w());
				Paint.panel(g, right - w, y + CARD_PAD - 3, right, y + CARD_PAD + 10, 3.5f, Theme.PANEL_2, Theme.BORDER);
				Ui.centered(g, s.valueText(), right - w / 2f, y + CARD_PAD, Theme.ACCENT, Weight.SEMIBOLD);
				float ty0 = y + it.h() - CARD_PAD - 3;
				int tx0 = ax + CARD_PAD + 3, tx1 = bx - CARD_PAD - 3;
				Paint.box(g, tx0, ty0, tx1, ty0 + 3, 1.5f, Theme.TRACK);
				float kx = tx0 + (tx1 - tx0) * (float) s.fraction();
				if (kx > tx0 + 1) Paint.box(g, tx0, ty0, kx, ty0 + 3, 1.5f, Theme.ACCENT);
				Paint.circle(g, kx, ty0 + 1.5f, dragging ? 4.6f : 4f, 0x60000000);
				Paint.circle(g, kx, ty0 + 1.5f, dragging ? 3.8f : 3.3f, Theme.KNOB);
			}
			case Row.Swatches w -> {
				int x0 = right - controlWidth(w, it.w());
				float sy = y + CARD_PAD - 2 + SWATCH_D / 2f;
				for (int k = 0; k < w.colors().length; k++) {
					float sx = x0 + k * SWATCH_STEP + SWATCH_D / 2f;
					boolean over = hover && swatchAt(w, right, y, mouseX, mouseY) == k;
					if (k == w.selected()) Paint.circle(g, sx, sy, SWATCH_D / 2f + 2.2f, Theme.TEXT);
					else if (over) Paint.circle(g, sx, sy, SWATCH_D / 2f + 1.6f, Theme.DIM);
					if (k == w.selected() || over) Paint.circle(g, sx, sy, SWATCH_D / 2f + 1f, Theme.PANEL);
					Paint.circle(g, sx, sy, SWATCH_D / 2f, 0xFF000000 | w.colors()[k]);
				}
			}
			default -> { }
		}
	}

	/** Eased knob position 0 (off) .. 1 (on) of a toggle; it slides when the setting flips (V5). */
	private float knob(String label, boolean on) {
		long now = Motion.now();
		long target = on ? 1000 : 0;
		long[] k = knobs.get(label);
		if (k == null) {
			knobs.put(label, new long[]{target, target, now});
			return on ? 1f : 0f;
		}
		float e = Motion.easeOut(Motion.progress(k[2], now, Motion.SHORT_MS));
		float at = (k[0] + (k[1] - k[0]) * e) / 1000f;
		if (k[1] != target) {
			k[0] = Math.round(at * 1000);
			k[1] = target;
			k[2] = now;
			return at;
		}
		return at;
	}

	private void drawListRow(GuiGraphicsExtractor g, Item it, int ax, int y, int bx, boolean hover) {
		int w = bx - ax;
		switch (it.row()) {
			case Row.KeyValue kv -> {
				Ui.text(g, kv.key(), ax, y + 2, Theme.MUTED, Weight.REGULAR);
				Ui.right(g, kv.value(), bx, y + 2, Theme.TEXT, Weight.SEMIBOLD);
			}
			case Row.Table t -> {
				int color = t.header() ? Theme.MUTED : Theme.TEXT;
				Weight wt = t.header() ? Weight.SEMIBOLD : Weight.REGULAR;
				Ui.text(g, t.cells()[0], ax, y + 2, color, wt);
				for (int i = 1; i < t.cells().length; i++) Ui.right(g, t.cells()[i], ax + Math.round(w * t.rightEdges()[i - 1]), y + 2, color, wt);
				if (t.header()) g.fill(ax, y + 12, bx, y + 13, Theme.LINE);
			}
			case Row.Bar b -> {
				int labelW = Math.min(120, w / 3), valueW = Math.min(130, w / 3);
				Ui.text(g, b.label(), ax, y + 4, Theme.TEXT, Weight.REGULAR);
				Ui.right(g, b.value(), bx, y + 4, Theme.TEXT, Weight.SEMIBOLD);
				int tx0 = ax + labelW, tx1 = bx - valueW - 6;
				Paint.box(g, tx0, y + 5, tx1, y + 11, 3f, Theme.TRACK);
				double at = 0;
				for (int i = 0; i < b.parts().length; i++) {
					float sx = tx0 + (float) ((tx1 - tx0) * at);
					at = Math.min(1, at + b.parts()[i]);
					float ex = tx0 + (float) ((tx1 - tx0) * at);
					if (ex - sx >= 0.5f) Paint.box(g, sx, y + 5, ex, y + 11, b.parts().length == 1 ? 3f : 0f, b.colors()[i]);
				}
			}
			case Row.Note n -> {
				int ty = y + 1;
				for (String l : it.label()) {
					Ui.text(g, l, ax, ty, n.color(), Weight.REGULAR);
					ty += 10;
				}
			}
			case Row.Pick p -> {
				if (p.selected() || hover) Paint.box(g, ax - 4, y, bx + 4, y + 13, 3f, p.selected() ? Theme.ACCENT_SOFT : Theme.PANEL_HOVER);
				Ui.text(g, p.cells()[0], ax, y + 3, Theme.TEXT, p.selected() ? Weight.SEMIBOLD : Weight.REGULAR);
				for (int i = 1; i < p.cells().length; i++) Ui.right(g, p.cells()[i], ax + Math.round(w * p.rightEdges()[i - 1]), y + 3, Theme.TEXT, Weight.REGULAR);
			}
			default -> { }
		}
	}

	// ---- drop-down list (3.9.0) ------------------------------------------------------------------

	/** The closed control's box of an item, in screen coordinates: {x0, y0, x1, y1}. */
	private int[] dropBox(int index) {
		Item it = items.get(index);
		int ax = contentX0() + it.x(), y = contentY0() - scroll + it.y();
		int right = ax + it.w() - CARD_PAD;
		return new int[]{right - controlWidth(it.row(), it.w()), y + CARD_PAD - 3, right, y + CARD_PAD + 10};
	}

	/**
	 * Where the open list sits: {x0, y0, x1, y1, visible rows}, or null when no list is open.
	 * It opens below its control, or above when there is more room there, right-aligned with it.
	 */
	private int[] dropList() {
		if (dropItem < 0 || dropItem >= items.size() || !(items.get(dropItem).row() instanceof Row.Dropdown d)) return null;
		int[] b = dropBox(dropItem);
		int below = y1 - 6 - (b[3] + 2), above = (b[1] - 2) - (y0 + TOP_BAR + 2);
		int room = Math.max(below, above);
		int rows = Math.max(1, Math.min(Math.min(d.options().size(), DROP_MAX_ROWS), (room - 6) / DROP_ROW));
		int h = rows * DROP_ROW + 6;
		boolean down = below >= h || below >= above;
		int top = down ? b[3] + 2 : b[1] - 2 - h;
		int right = b[2], left = Math.max(contentX0(), right - dropW);
		return new int[]{left, top, right, top + h, rows};
	}

	private void openDrop(int index) {
		Row.Dropdown d = (Row.Dropdown) items.get(index).row();
		Item it = items.get(index);
		int widest = controlWidth(d, it.w());
		for (String o : d.options()) widest = Math.max(widest, Ui.width(o, Weight.REGULAR) + 24);
		dropW = Math.min(widest, Math.max(controlWidth(d, it.w()), contentX1() - contentX0()));
		List<String> text = new ArrayList<>(d.options().size());
		for (String o : d.options()) text.add(Ui.fit(o, Weight.REGULAR, dropW - 24));
		dropText = text;
		dropItem = index;
		dropShownAt = Motion.now();
		int[] l = dropList();
		int rows = l == null ? DROP_MAX_ROWS : l[4];
		// Start with the chosen option in view.
		dropScroll = Math.max(0, Math.min(d.selected() - rows / 2, d.options().size() - rows));
	}

	/** Development preview only: opens the drop-down with this label, as if it had been clicked. */
	/** Test preview only: types {@code q} into the search box. */
	public void previewSearch(String q) {
		query = q;
		refresh();
	}

	public void previewOpenDrop(String label) {
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i).row() instanceof Row.Dropdown d && d.label().equals(label)) {
				openDrop(i);
				return;
			}
		}
	}

	private void closeDrop() {
		dropItem = -1;
		dropText = List.of();
	}

	private void drawDropList(GuiGraphicsExtractor g, int[] l, int mx, int my) {
		Row.Dropdown d = (Row.Dropdown) items.get(dropItem).row();
		int rows = l[4], n = d.options().size();
		boolean reveal = reveal(g, l, dropShownAt, l[1] > dropBox(dropItem)[1]);
		Paint.shadow(g, l[0], l[1], l[2], l[3], 4f, 6, Theme.SHADOW);
		Paint.panel(g, l[0], l[1], l[2], l[3], 4f, Theme.PANEL_2, Theme.alpha(Theme.ACCENT, 0x60));
		boolean scrolls = n > rows;
		int inner = l[2] - (scrolls ? 6 : 3);
		for (int r = 0; r < rows && dropScroll + r < n; r++) {
			int k = dropScroll + r, ry = l[1] + 3 + r * DROP_ROW;
			boolean chosen = k == d.selected();
			boolean hover = in(mx, my, l[0] + 3, ry, inner, ry + DROP_ROW);
			if (hover || chosen) Paint.box(g, l[0] + 3, ry, inner, ry + DROP_ROW, 3f, hover ? Theme.PANEL_HOVER : Theme.ACCENT_SOFT);
			if (chosen) {
				Paint.line(g, l[0] + 7, ry + 6.5f, l[0] + 9f, ry + 8.5f, 0.7f, Theme.ACCENT);
				Paint.line(g, l[0] + 9f, ry + 8.5f, l[0] + 13f, ry + 4f, 0.7f, Theme.ACCENT);
			}
			Ui.text(g, dropText.get(k), l[0] + 17, ry + 3, chosen ? Theme.ACCENT : Theme.TEXT, chosen ? Weight.SEMIBOLD : Weight.REGULAR);
		}
		if (scrolls) {
			int trackH = l[3] - l[1] - 6;
			int barH = Math.max(8, trackH * rows / n);
			int barY = l[1] + 3 + (trackH - barH) * dropScroll / Math.max(1, n - rows);
			Paint.box(g, l[2] - 5, barY, l[2] - 3, barY + barH, 1f, Theme.DIM);
		}
		if (reveal) g.disableScissor();
	}

	/**
	 * V5: an opening list unrolls from its control (down, or up when it opened above) over a moment.
	 * Starts a scissor and returns true while it is still unrolling.
	 */
	private boolean reveal(GuiGraphicsExtractor g, int[] l, long since, boolean down) {
		if (!Motion.on()) return false;
		float e = Motion.easeOut(Motion.progress(since, Motion.now(), Motion.SHORT_MS * 3 / 4));
		if (e >= 1f) return false;
		int h = Math.max(1, Math.round((l[3] - l[1] + 8) * e));
		if (down) g.enableScissor(l[0] - 8, l[1] - 1, l[2] + 8, l[1] - 1 + h);
		else g.enableScissor(l[0] - 8, l[3] + 1 - h, l[2] + 8, l[3] + 1);
		return true;
	}

	/** Handles a click while a list is open. Picking an option runs its choice; any other click just closes the list. */
	private boolean clickDrop(double mx, double my) {
		int[] l = dropList();
		int index = dropItem;
		if (l != null && in(mx, my, l[0], l[1] + 3, l[2], l[3] - 3)) {
			int k = dropScroll + (int) ((my - l[1] - 3) / DROP_ROW);
			Row.Dropdown d = (Row.Dropdown) items.get(index).row();
			closeDrop();
			if (k >= 0 && k < d.options().size()) {
				d.choose().accept(k);
				if (minecraft.gui.screen() == this) refresh();
			}
			return true;
		}
		closeDrop();
		if (minecraft.gui.screen() == this) refresh();
		return true;
	}

	static final int PIE_RADIUS = 46;

	private void drawPie(GuiGraphicsExtractor g, Row.Pie pie, int ax, int y, int bx, int h, int mx, int my) {
		Paint.panel(g, ax, y, bx, y + h, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		List<Row.Slice> slices = pie.slices();
		double[] fractions = new double[slices.size()];
		List<Integer> colors = new ArrayList<>(slices.size());
		for (int i = 0; i < fractions.length; i++) {
			fractions[i] = slices.get(i).fraction();
			colors.add(slices.get(i).color());
		}
		double[] shares = PieMath.drawnShares(fractions);
		float cx = ax + 10 + PIE_RADIUS, cy = y + h / 2f;
		float hole = PIE_RADIUS * 0.56f;
		int lx = (int) (cx + PIE_RADIUS + 16), ly0 = y + Math.max(8, (h - slices.size() * 12) / 2);

		// Which slice is hovered (3.45.0): the ring itself, or that slice's legend line.
		int lifted = -1;
		if (mx != Integer.MIN_VALUE) {
			double dx = mx - cx, dy = my - cy, d = Math.sqrt(dx * dx + dy * dy);
			if (d <= PIE_RADIUS + PIE_LIFT && d >= hole - 1) lifted = GraphMath.sliceAtAngle(shares, dx, dy);
			else if (mx >= lx - 4 && mx < bx - 4 && my >= ly0 - 2 && my < ly0 - 2 + slices.size() * 12) lifted = (my - ly0 + 2) / 12;
			if (lifted >= 0 && (lifted >= shares.length || shares[lifted] <= 0)) lifted = -1;
		}

		if (lifted < 0) {
			Paint.pie(g, cx, cy, PIE_RADIUS, shares, colors, Theme.TRACK, Theme.PANEL, Theme.PANEL, hole);
		} else {
			// The ring without the hovered slice, then that slice alone, pushed out along its middle.
			List<Integer> rest = new ArrayList<>(colors), only = new ArrayList<>(colors.size());
			rest.set(lifted, 0);
			for (int i = 0; i < colors.size(); i++) only.add(i == lifted ? colors.get(i) : 0);
			Paint.pie(g, cx, cy, PIE_RADIUS, shares, rest, Theme.TRACK, Theme.PANEL, Theme.PANEL, hole);
			double turn = GraphMath.midTurn(shares, lifted) * 2 * Math.PI;
			float ox = (float) (Math.sin(turn) * PIE_LIFT), oy = (float) (-Math.cos(turn) * PIE_LIFT);
			Paint.pie(g, cx + ox, cy + oy, PIE_RADIUS, shares, only, Theme.TRACK, 0, Theme.PANEL, hole);
			// The share in the middle of the ring.
			Row.Slice sl = slices.get(lifted);
			Ui.centered(g, pct(shares[lifted]), cx, cy - 8, sl.color(), Weight.SEMIBOLD);
			String name = Ui.fit(stripCodes(sl.label()), Weight.REGULAR, (int) (hole * 1.7f));
			Ui.centered(g, name, cx, cy + 3, Theme.MUTED, Weight.REGULAR);
		}

		int ly = ly0;
		for (int i = 0; i < slices.size(); i++) {
			Row.Slice s = slices.get(i);
			if (i == lifted) Paint.box(g, lx - 4, ly - 2, bx - 4, ly + 10, 3f, Theme.PANEL_HOVER);
			Paint.circle(g, lx + 3, ly + 4, i == lifted ? 3.8f : 3f, s.color());
			Weight lw = i == lifted ? Weight.SEMIBOLD : Weight.REGULAR;
			int room = bx - 10 - Ui.width(s.value(), Weight.SEMIBOLD) - 6 - (lx + 11);
			Ui.text(g, Ui.fit(s.label(), lw, Math.max(20, room)), lx + 11, ly, Theme.TEXT, lw);
			Ui.right(g, s.value(), bx - 10, ly, Theme.TEXT, Weight.SEMIBOLD);
			ly += 12;
		}
	}

	/** How far, in GUI units, a hovered pie slice moves out from the centre. */
	static final float PIE_LIFT = 4f;

	private static String pct(double share) {
		double p = share * 100;
		return p >= 10 || p == 0 ? Math.round(p) + "%" : String.format(java.util.Locale.ROOT, "%.1f%%", p);
	}

	private static String stripCodes(String s) {
		return s.replaceAll("\u00a7.", "");
	}

	private static final java.time.format.DateTimeFormatter HOVER_TIME = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH);
	private static final java.time.format.DateTimeFormatter HOVER_DAY = java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm a", java.util.Locale.ENGLISH);

	/** A clock time; with the date when it was not today. */
	private static String hoverClock(long wall) {
		java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(wall).atZone(java.time.ZoneId.systemDefault());
		boolean today = t.toLocalDate().equals(java.time.LocalDate.now());
		return t.format(today ? HOVER_TIME : HOVER_DAY);
	}

	/**
	 * The hover readout on a line graph (3.45.0, idea V3): a guide line at the nearest point, a dot
	 * on it, and a small box with the exact value and when it happened.
	 */
	private void drawGraphHover(GuiGraphicsExtractor g, Row.Graph gr, int x0, int y0, int x1, int y1, int mx, int my) {
		double[] v = gr.values();
		int i = GraphMath.indexAt(mx, x0, x1, v.length);
		if (i < 0 || my < y0 - 14 || my > y1 + 4) return;
		GraphMath.Range r = GraphMath.range(v, true);
		float px = (float) GraphMath.xOf(i, x0, x1, v.length);
		float py = (float) GraphMath.yOf(v[i], r, y0 + 0.6, y1 - 0.6);
		Paint.box(g, px - 0.5f, y0, px + 0.5f, y1, 0f, Theme.alpha(Theme.TEXT, 0x55));
		Paint.circle(g, px, py, 3.2f, Theme.PANEL);
		Paint.circle(g, px, py, 2.3f, gr.color());

		String value = gr.format() != null ? gr.format().apply(v[i]) : dev.tige.coaltracker.core.TextUtil.fmt(v[i]);
		String when = GraphMath.when(i, gr.wall(), gr.mined(), DashboardScreen::hoverClock);
		int w = Math.max(Ui.width(value, Weight.SEMIBOLD), when.isEmpty() ? 0 : Ui.width(when, Weight.REGULAR)) + 12;
		int bh = when.isEmpty() ? 14 : 25;
		// Beside the guide line, on whichever side has room, inside the graph so nothing covers it.
		float tx = px + 6 + w <= x1 ? px + 6 : px - 6 - w;
		tx = Math.max(x0, tx);
		float ty = Math.max(y0, Math.min(y1 - bh, py - bh / 2f));
		Paint.panel(g, tx, ty, tx + w, ty + bh, 4f, Theme.PANEL_2, Theme.alpha(gr.color(), 0x90));
		Ui.text(g, value, tx + 6, ty + 3, Theme.TEXT, Weight.SEMIBOLD);
		if (!when.isEmpty()) Ui.text(g, when, tx + 6, ty + 14, Theme.MUTED, Weight.REGULAR);
	}

	// ---- input -----------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.button() != 0) return super.mouseClicked(e, doubleClick);
		double mx = e.x(), my = e.y();
		if (dropItem >= 0) return clickDrop(mx, my);
		if (skillOpen) {
			int[] l = skillList();
			if (in(mx, my, l[0], l[1] + 3, l[2], l[3] - 3)) {
				int k = (int) ((my - l[1] - 3) / DROP_ROW);
				if (k >= 0 && k < skillLabels.length) pickSkill(k);
			}
			skillOpen = false;
			return true;
		}

		int[] s = searchBox();
		searchFocused = in(mx, my, s[0], s[1], s[2], s[3]);
		if (searchFocused) return true;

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

		int ny = navTop() - navScroll;
		boolean overNav = my >= navTop() && my < navBottom();
		Pages.Group group = null;
		for (Pages.Page p : Pages.visiblePages()) {
			if (p.group != group) {
				group = p.group;
				ny += groupRow;
			}
			if (overNav && in(mx, my, x0 + 6, ny, x0 + Theme.NAV_WIDTH - 6, ny + navRow)) {
				openPage(p);
				return true;
			}
			ny += navRow;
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
				if (!dd.options().isEmpty()) openDrop(i);
				return true;
			}
			case Row.Pick p -> p.click().run();
			case Row.Home hm -> {
				boolean[] close = {false};
				HomeCard card = homeAt(it, hm, mx, my, close);
				if (card == null) return true;
				if (close[0]) {
					Mod.cfg.homeCards = HomeLayout.remove(Mod.cfg.homeCards, card);
					Mod.cfg.save();
					break;
				}
				// Pressed: a drag moves it, a plain click opens its page (on release).
				int k = 0;
				for (int j = 0; j < hm.tiles().size(); j++) if (hm.tiles().get(j).card() == card) k = j;
				homePress = card;
				homeDrag = false;
				pressX = mx;
				pressY = my;
				grabX = (float) (mx - (ax + slotX(k)));
				grabY = (float) (my - (y + slotY(k)));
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
		if (homePress != null) {
			if (!homeDrag && Math.hypot(e.x() - pressX, e.y() - pressY) > 4) homeDrag = true;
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
		if (homePress != null) {
			HomeCard card = homePress;
			boolean moved = homeDrag;
			homePress = null;
			homeDrag = false;
			Item it = homeItem();
			if (moved && it != null && it.row() instanceof Row.Home hm) {
				int to = dropSlot(it, e.x(), e.y(), hm.tiles().size());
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
		if (dropItem >= 0) {
			int[] l = dropList();
			if (l != null && in(x, y, l[0], l[1], l[2], l[3])) {
				int n = ((Row.Dropdown) items.get(dropItem).row()).options().size();
				dropScroll = Math.max(0, Math.min(n - l[4], dropScroll - (int) Math.signum(scrollY)));
			}
			return true;
		}
		if (x < x0 + Theme.NAV_WIDTH) {
			navScroll = Math.max(0, Math.min(navMax(), navScroll - (int) Math.round(scrollY * 14)));
			return true;
		}
		scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.round(scrollY * 18)));
		return true;
	}

	private static final int KEY_ESCAPE = 256, KEY_BACKSPACE = 259, KEY_F = 70;
	private static final int MOD_CONTROL = 2;

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (skillOpen) {
			skillOpen = false;
			if (e.key() == KEY_ESCAPE) return true;
		}
		if (dropItem >= 0) {
			if (e.key() == KEY_ESCAPE) {
				closeDrop();
				refresh();
				return true;
			}
			closeDrop();
		}
		if (e.key() == KEY_F && (e.modifiers() & MOD_CONTROL) != 0) {
			searchFocused = true;
			return true;
		}
		if (searchFocused || !query.isEmpty()) {
			if (e.key() == KEY_ESCAPE) {
				if (!query.isEmpty()) {
					query = "";
					scroll = 0;
					refresh();
				}
				searchFocused = false;
				return true;
			}
			if (e.key() == KEY_BACKSPACE && searchFocused) {
				if (!query.isEmpty()) {
					query = (e.modifiers() & MOD_CONTROL) != 0 ? "" : query.substring(0, query.length() - 1);
					scroll = 0;
					refresh();
				}
				return true;
			}
		}
		return super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (!searchFocused || !e.isAllowedChatCharacter()) return super.charTyped(e);
		closeDrop();
		if (query.length() < 40) {
			query += e.codepointAsString();
			scroll = 0;
			refresh();
		}
		return true;
	}
}
