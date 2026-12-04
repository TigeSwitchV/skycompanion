package dev.tige.coaltracker.itemlist;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The item list beside menus (3.21.0, Tige's request of 2026-11-27): a paged grid of every
 * SkyBlock item with search, filters, sort and price tooltips, like NEU's. Clicking an item opens
 * the recipe view ({@link RecipeView}) drawn over the menu.
 * <p>
 * Display only. Clicks and keys inside the panel or the recipe view stay there and never reach
 * the menu (so a click beside a chest cannot drop the held item); nothing is clicked, typed or
 * sent to the server.
 */
public final class ItemPanel {
	private ItemPanel() {}

	public static KeyMapping toggleKey;

	private static final int CELL = 18, BAR = 16, GAP = 4;

	// Shared between menus, like NEU: the search and page stay as you move between chests.
	private static String query = "";
	private static boolean focused;
	private static int page, caretTicks;
	private static RecipeView view;
	// Price alert being typed (3.52.0, E16): P over an item turns the search box into a price box.
	private static RepoItem alertFor;
	private static String alertText = "";

	// Results are worked out when something changes, not every frame.
	private static List<RepoItem> results = List.of();
	private static String resultsKey = "";
	private static ItemRepo resultsRepo;
	private static long resultsAt;

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof ItemBrowserScreen b) attach(screen, b::area, null);
			else if (screen instanceof AbstractContainerScreen<?> acs) attach(screen, () -> area(acs), acs);
		});
	}

	/** Hooks the panel onto a screen. {@code acs} is null for the stand-alone browser. */
	static void attach(Screen screen, java.util.function.Supplier<int[]> area, AbstractContainerScreen<?> acs) {
		ScreenEvents.afterTick(screen).register(s -> caretTicks++);
		// The list is drawn right after the background, so the game's own item tooltips (drawn last)
		// cover it, and its own tooltips go through the normal tooltip pass. The recipe view has to
		// cover the menu, so it is drawn after everything and draws its tooltip itself.
		ScreenEvents.afterBackground(screen).register((s, g, mx, my, d) -> {
			if (!shown(acs)) return;
			ItemList.refresh(false);
			int[] a = area.get();
			if (a != null) draw(g, a, mx, my);
		});
		ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
			if (!shown(acs)) return;
			if (view != null) view.draw(g, s.width, s.height, mx, my);
		});
		ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> allowKey(s, e, area, acs));
		ScreenKeyboardEvents.allowCharType(screen).register((s, e) -> allowChar(e, acs));
		ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> allowClick(s, e, area, acs));
		ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, h, v) -> allowScroll(s, x, y, v, area, acs));
		ScreenEvents.remove(screen).register(s -> {
			focused = false;
			view = null;
			alertFor = null;
		});
	}

	private static boolean shown(AbstractContainerScreen<?> acs) {
		if (acs == null) return true; // the stand-alone browser
		if (!Mod.cfg.itemList) return false;
		if (dev.tige.coaltracker.backpacks.StorageMemory.previewCovers(acs)) return false; // the Storage preview covers the menu (3.23.0)
		if (acs instanceof InventoryScreen && !Mod.cfg.itemListInventory) return false;
		// Only on SkyBlock, unless this is a development preview.
		return Mod.LOCATION.onSkyblock() || !System.getProperty("coaltracker.itemRepoDir", "").isEmpty();
	}

	// ---- layout ------------------------------------------------------------------------------------

	private static final Field[] LEFT = new Field[1], IMG_W = new Field[1];

	private static int field(Field[] cache, String name, AbstractContainerScreen<?> s, int fallback) {
		try {
			if (cache[0] == null) {
				cache[0] = AbstractContainerScreen.class.getDeclaredField(name);
				cache[0].setAccessible(true);
			}
			return cache[0].getInt(s);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return fallback;
		}
	}

	/** {x0, y0, x1, y1}: the space right of the menu. Null when there is no room. */
	static int[] area(AbstractContainerScreen<?> s) {
		int w = field(IMG_W, "imageWidth", s, 176);
		int left = field(LEFT, "leftPos", s, (s.width - w) / 2);
		int x0 = left + w + 6, x1 = s.width - 4;
		if (x1 - x0 < CELL * 4 + 8) return null;
		return new int[]{x0, 4, x1, s.height - 4};
	}

	/** Grid geometry for an area: {gridX, gridY, cols, rows}. */
	private static int[] grid(int[] a) {
		int w = a[2] - a[0] - 8, h = a[3] - a[1] - (BAR + GAP) - (BAR * 2 + GAP * 2) - 8;
		int cols = Math.max(1, w / CELL), rows = Math.max(1, h / CELL);
		int gx = a[0] + 4 + (w - cols * CELL) / 2, gy = a[1] + 4 + BAR + GAP;
		return new int[]{gx, gy, cols, rows};
	}

	// ---- results -----------------------------------------------------------------------------------

	private static RepoItem.Category category() {
		try {
			return Mod.cfg.itemListCategory == null || Mod.cfg.itemListCategory.isEmpty() ? null : RepoItem.Category.valueOf(Mod.cfg.itemListCategory);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static String rarity() {
		return Mod.cfg.itemListRarity == null || Mod.cfg.itemListRarity.isEmpty() ? null : Mod.cfg.itemListRarity;
	}

	private static ItemSearch.Sort sort() {
		try {
			return ItemSearch.Sort.valueOf(Mod.cfg.itemListSort);
		} catch (RuntimeException e) {
			return ItemSearch.Sort.NAME;
		}
	}

	static List<RepoItem> results() {
		ItemRepo repo = ItemList.repo();
		String key = query + "|" + Mod.cfg.itemListCosmetics + "|" + Mod.cfg.itemListCategory + "|" + Mod.cfg.itemListRarity + "|" + Mod.cfg.itemListSort;
		long now = System.currentTimeMillis();
		// Price order changes as prices refresh, so it is redone every 30 s.
		boolean stale = sort() == ItemSearch.Sort.PRICE && now - resultsAt > 30_000;
		if (repo != resultsRepo || !key.equals(resultsKey) || stale) {
			results = ItemSearch.filter(repo.listed(), query, category(), rarity(), sort(), Prices::sortValue, Mod.cfg.itemListCosmetics);
			if (repo != resultsRepo || !key.equals(resultsKey)) page = 0;
			resultsRepo = repo;
			resultsKey = key;
			resultsAt = now;
		}
		return results;
	}

	// ---- drawing -----------------------------------------------------------------------------------

	private static void draw(GuiGraphicsExtractor g, int[] a, int mx, int my) {
		Minecraft mc = Minecraft.getInstance();
		Paint.panel(g, a[0], a[1], a[2], a[3], 5, Theme.alpha(Theme.HUD_CARD, 0xE6), Theme.HUD_BORDER);
		List<RepoItem> list = results();
		int[] gr = grid(a);
		int perPage = gr[2] * gr[3];
		int pages = Math.max(1, (list.size() + perPage - 1) / perPage);
		page = Math.max(0, Math.min(page, pages - 1));

		// Page bar
		int bx0 = a[0] + 4, bx1 = a[2] - 4, by = a[1] + 4;
		button(g, bx0, by, bx0 + 22, by + BAR, "<", mx, my, page > 0);
		button(g, bx1 - 22, by, bx1, by + BAR, ">", mx, my, page < pages - 1);
		Ui.centered(g, "Page " + (page + 1) + "/" + pages, (bx0 + bx1) / 2f, by + 4, Theme.TEXT, Ui.Weight.SEMIBOLD);

		ItemRepo repo = ItemList.repo();
		if (repo.size() == 0) {
			Ui.text(g, Ui.fit(ItemList.busy() ? "Downloading item list…" : ItemList.status(), Ui.Weight.REGULAR, Ui.Size.SMALL, a[2] - a[0] - 12),
					a[0] + 6, gr[1] + 4, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
		}

		RepoItem hover = null;
		int start = page * perPage;
		for (int i = 0; i < perPage && start + i < list.size(); i++) {
			RepoItem it = list.get(start + i);
			int x = gr[0] + (i % gr[2]) * CELL, y = gr[1] + (i / gr[2]) * CELL;
			boolean over = mx >= x && mx < x + CELL && my >= y && my < y + CELL && view == null;
			g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, over ? 0x60FFFFFF : 0x40000000);
			int rc = Theme.legacy("§" + RepoItem.rarityColor(it.rarity()));
			if (!it.rarity().isEmpty()) g.fill(x + 2, y + CELL - 2, x + CELL - 2, y + CELL - 1, Theme.alpha(rc, 0xC0));
			g.item(ItemStacks.of(repo, it), x + 1, y + 1);
			if (over) hover = it;
		}

		// Search box and filter buttons
		int sy = a[3] - 4 - BAR * 2 - GAP;
		boolean overSearch = mx >= bx0 && mx < bx1 && my >= sy && my < sy + BAR;
		if (alertFor != null) {
			drawAlertBox(g, bx0, bx1, sy, mx, my, hover == null && view == null);
		} else {
		Paint.panel(g, bx0, sy, bx1, sy + BAR, 4f, Theme.PANEL, focused ? Theme.alpha(Theme.ACCENT, 0xC0) : overSearch ? Theme.DIM : Theme.BORDER);
		Paint.magnifier(g, bx0 + 9, sy + 7.5f, focused ? Theme.ACCENT : Theme.MUTED, Theme.PANEL);
		int textX = bx0 + 18, right = bx1 - 6;
		if (!query.isEmpty()) {
			Paint.cross(g, right - 3, sy + 8, 2.5f, Theme.MUTED);
			right -= 12;
			String n = TextUtil.fmt(list.size());
			Ui.right(g, n, right, sy + 4, list.isEmpty() ? Theme.BAD : Theme.ACCENT, Ui.Weight.SEMIBOLD);
			right -= Ui.width(n, Ui.Weight.SEMIBOLD) + 6;
		}
		if (query.isEmpty() && !focused) Ui.text(g, Ui.fit("Search items…", Ui.Weight.REGULAR, right - textX), textX, sy + 4, Theme.DIM, Ui.Weight.REGULAR);
		else {
			String q = Ui.fit(query, Ui.Weight.REGULAR, Math.max(10, right - textX));
			Ui.text(g, q, textX, sy + 4, Theme.TEXT, Ui.Weight.REGULAR);
			if (focused && (caretTicks / 10) % 2 == 0) {
				int cx = textX + Ui.width(q, Ui.Weight.REGULAR) + 1;
				g.fill(cx, sy + 3, cx + 1, sy + BAR - 3, Theme.ACCENT);
			}
		}
		}
		int fy = a[3] - 4 - BAR;
		int[][] fb = filterButtons(bx0, bx1, fy);
		RepoItem.Category cat = category();
		String rar = rarity();
		filterButton(g, fb[0], cat == null ? "All" : cat.label, cat != null, mx, my);
		filterButton(g, fb[1], rar == null ? "Any rarity" : title(rar), rar != null, mx, my);
		filterButton(g, fb[2], "Sort: " + sort().label, sort() != ItemSearch.Sort.NAME, mx, my);

		if (view == null) {
			if (hover != null) tooltip(g, repo, hover, mx, my);
			else if (alertFor != null) {
				// drawAlertBox already set the help tooltip
			} else if (overSearch && !focused && query.isEmpty()) {
				g.setComponentTooltipForNextFrame(mc.font, List.of(Component.literal("§fSearch names and lore"),
						Component.literal("§7r:legendary §8rarity  §7t:drill §8type"), Component.literal("§7-word §8leave out  §7\"two words\""),
						Component.literal("§8Ctrl+F focuses, right-click clears")), mx, my);
			} else if (inside(fb[0], mx, my) || inside(fb[1], mx, my) || inside(fb[2], mx, my)) {
				g.setComponentTooltipForNextFrame(mc.font, List.of(Component.literal("§7Left-click: next  §8·  §7Right-click: back")), mx, my);
			}
		}
	}

	private static int[][] filterButtons(int x0, int x1, int y) {
		int w = (x1 - x0 - 2 * GAP) / 3;
		return new int[][]{{x0, y, x0 + w, y + BAR}, {x0 + w + GAP, y, x0 + 2 * w + GAP, y + BAR}, {x1 - w, y, x1, y + BAR}};
	}

	private static boolean inside(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3];
	}

	private static void filterButton(GuiGraphicsExtractor g, int[] r, String label, boolean active, int mx, int my) {
		boolean over = inside(r, mx, my);
		Paint.panel(g, r[0], r[1], r[2], r[3], 4f, over ? Theme.PANEL_HOVER : Theme.PANEL, active ? Theme.alpha(Theme.ACCENT, 0xA0) : Theme.BORDER);
		Ui.centered(g, Ui.fit(label, Ui.Weight.SEMIBOLD, r[2] - r[0] - 6), (r[0] + r[2]) / 2f, r[1] + 4, active ? Theme.ACCENT : Theme.TEXT, Ui.Weight.SEMIBOLD);
	}

	static void button(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, String label, int mx, int my, boolean enabled) {
		boolean over = enabled && mx >= x0 && mx < x1 && my >= y0 && my < y1;
		Paint.panel(g, x0, y0, x1, y1, 4f, over ? Theme.PANEL_HOVER : Theme.PANEL, Theme.BORDER);
		int col = enabled ? Theme.TEXT : Theme.DIM;
		float cx = (x0 + x1) / 2f, cy = (y0 + y1) / 2f;
		switch (label) {
			case "<" -> {
				Paint.line(g, cx + 1.5f, cy - 3.5f, cx - 2f, cy, 1.5f, col);
				Paint.line(g, cx - 2f, cy, cx + 1.5f, cy + 3.5f, 1.5f, col);
			}
			case ">" -> {
				Paint.line(g, cx - 1.5f, cy - 3.5f, cx + 2f, cy, 1.5f, col);
				Paint.line(g, cx + 2f, cy, cx - 1.5f, cy + 3.5f, 1.5f, col);
			}
			case "x" -> Paint.cross(g, cx, cy, 3f, col);
			default -> Ui.centered(g, label, cx, y0 + (y1 - y0 - 8) / 2f, col, Ui.Weight.SEMIBOLD);
		}
	}

	static String title(String rarity) {
		String s = rarity.replace('_', ' ').toLowerCase();
		StringBuilder b = new StringBuilder();
		for (String w : s.split(" ")) b.append(b.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		return b.toString();
	}

	/** Item tooltip: name and lore as in game, then prices, how many you have, and the keys. */
	static void tooltip(GuiGraphicsExtractor g, ItemRepo repo, RepoItem it, int mx, int my) {
		tooltip(g, repo, it, mx, my, false);
	}

	/** {@code now}: draw it at once on top (the recipe view, drawn after the game's tooltip pass). */
	static void tooltip(GuiGraphicsExtractor g, ItemRepo repo, RepoItem it, int mx, int my, boolean now) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(it.name()));
		for (String l : it.lore()) lines.add(Component.literal(l));
		if (Mod.cfg.itemListPrices) {
			List<String> extra = Prices.lines(it);
			extra.addAll(dev.tige.coaltracker.afford.Afford.tooltip(it.priceId()));
			if (!extra.isEmpty()) {
				lines.add(Component.empty());
				for (String s : extra) lines.add(Component.literal(s));
			}
		}
		lines.add(Component.empty());
		int made = repo.recipesFor(it.id()).size(), used = repo.usagesOf(it.id()).size();
		lines.add(Component.literal("§8" + (made > 0 ? "Click or R: " + made + (made == 1 ? " recipe" : " recipes") : "No recipe")
				+ "  ·  " + (used > 0 ? "right-click or U: " + used + (used == 1 ? " use" : " uses") : "no uses")));
		if (it.wiki() != null) lines.add(Component.literal("§8W: open the wiki page"));
		for (dev.tige.coaltracker.economy.PriceAlert a : Mod.cfg.priceAlerts) {
			if (a.item.equals(it.priceId())) lines.add(Component.literal("§eAlert: §7" + dev.tige.coaltracker.economy.PriceAlerts.market(a) + (a.above ? " ≥ " : " ≤ ") + dev.tige.coaltracker.economy.PriceAlerts.coins(a.price)));
		}
		lines.add(Component.literal("§8P: price alert"));
		if (now) drawTooltip(g, lines, mx, my);
		else g.setTooltipForNextFrame(Minecraft.getInstance().font, lines, Optional.empty(), mx, my);
	}

	/** Draws a tooltip immediately, above everything drawn so far. */
	static void drawTooltip(GuiGraphicsExtractor g, List<Component> lines, int mx, int my) {
		net.minecraft.client.gui.Font font = Minecraft.getInstance().font;
		List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> parts = new ArrayList<>();
		for (Component c : lines) parts.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(c.getVisualOrderText()));
		g.nextStratum();
		g.tooltip(font, parts, mx, my, net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner.INSTANCE, null);
	}

	// ---- input -------------------------------------------------------------------------------------

	private static final int KEY_ESCAPE = 256, KEY_ENTER = 257, KEY_BACKSPACE = 259, KEY_KP_ENTER = 335, KEY_F = 70,
			KEY_R = 82, KEY_U = 85, KEY_W = 87, KEY_A = 65, KEY_P = 80, MOD_CONTROL = 2;

	/** The repo item under the mouse: in the list, in the recipe view, or in a menu slot. */
	private static RepoItem hovered(Screen s, double mx, double my, java.util.function.Supplier<int[]> area, AbstractContainerScreen<?> acs) {
		ItemRepo repo = ItemList.repo();
		if (view != null) return repo.get(view.hoveredId(mx, my));
		int[] a = area.get();
		if (a != null) {
			RepoItem it = at(a, mx, my);
			if (it != null) return it;
		}
		if (acs != null) {
			int w = field(IMG_W, "imageWidth", acs, 176);
			int left = field(LEFT, "leftPos", acs, (acs.width - w) / 2);
			int h = acs.getMenu() instanceof ChestMenu cm ? 114 + cm.getRowCount() * 18 : 166;
			int top = (acs.height - h) / 2;
			try {
				Field tf = AbstractContainerScreen.class.getDeclaredField("topPos");
				tf.setAccessible(true);
				top = tf.getInt(acs);
			} catch (ReflectiveOperationException | RuntimeException ignored) {
			}
			for (Slot sl : acs.getMenu().slots) {
				int x = left + sl.x, y = top + sl.y;
				if (mx >= x - 1 && mx < x + 17 && my >= y - 1 && my < y + 17) {
					ItemStack st = sl.getItem();
					return st.isEmpty() ? null : repo.get(InventoryScanner.skyblockId(st));
				}
			}
		}
		return null;
	}

	private static RepoItem at(int[] a, double mx, double my) {
		int[] gr = grid(a);
		if (mx < gr[0] || my < gr[1]) return null;
		int c = (int) ((mx - gr[0]) / CELL), r = (int) ((my - gr[1]) / CELL);
		if (c >= gr[2] || r >= gr[3]) return null;
		int i = page * gr[2] * gr[3] + r * gr[2] + c;
		List<RepoItem> list = results();
		return i < list.size() ? list.get(i) : null;
	}

	private static boolean allowKey(Screen s, KeyEvent e, java.util.function.Supplier<int[]> area, AbstractContainerScreen<?> acs) {
		if (!shown(acs)) return true;
		if (alertFor != null) {
			switch (e.key()) {
				case KEY_ESCAPE -> alertFor = null;
				case KEY_ENTER, KEY_KP_ENTER -> saveAlert();
				case KEY_BACKSPACE -> {
					if (!alertText.isEmpty()) alertText = (e.modifiers() & MOD_CONTROL) != 0 ? "" : alertText.substring(0, alertText.length() - 1);
				}
				default -> {}
			}
			return false; // every key goes to the price box, so typing "e" cannot close the menu
		}
		if (focused) {
			switch (e.key()) {
				case KEY_ESCAPE, KEY_ENTER, KEY_KP_ENTER -> focused = false;
				case KEY_BACKSPACE -> {
					if (!query.isEmpty()) query = (e.modifiers() & MOD_CONTROL) != 0 ? "" : query.substring(0, query.length() - 1);
				}
				default -> {}
			}
			return false;
		}
		if (view != null && (e.key() == KEY_ESCAPE || e.key() == KEY_BACKSPACE)) {
			view = view.back();
			return false;
		}
		if (toggleKey != null && toggleKey.matches(e)) {
			Mod.cfg.itemList = !Mod.cfg.itemList;
			Mod.cfg.save();
			view = null;
			return false;
		}
		if (e.key() == KEY_F && (e.modifiers() & MOD_CONTROL) != 0 && area.get() != null) {
			focused = true;
			return false;
		}
		if (e.key() == KEY_R || e.key() == KEY_U || e.key() == KEY_W || e.key() == KEY_A || e.key() == KEY_P) {
			Minecraft mc = Minecraft.getInstance();
			double mx = mc.mouseHandler.getScaledXPos(mc.getWindow());
			double my = mc.mouseHandler.getScaledYPos(mc.getWindow());
			RepoItem it = hovered(s, mx, my, area, acs);
			if (it == null) return true;
			if (e.key() == KEY_W) openWiki(it);
			else if (e.key() == KEY_A) toggleAfford(it);
			else if (e.key() == KEY_P) {
				alertFor = it;
				alertText = "";
				focused = false;
			}
			else open(it.id(), e.key() == KEY_U);
			return false;
		}
		return view == null;
	}

	private static boolean allowChar(CharacterEvent e, AbstractContainerScreen<?> acs) {
		if (!shown(acs)) return true;
		if (alertFor != null) {
			String c = e.codepointAsString().toLowerCase(java.util.Locale.ROOT);
			if (c.length() == 1 && "0123456789.,kmb".contains(c) && alertText.length() < 14) alertText += c;
			return false;
		}
		if (!focused) return true;
		if (e.isAllowedChatCharacter() && query.length() < 60) query += e.codepointAsString();
		return false;
	}

	private static boolean allowClick(Screen s, MouseButtonEvent e, java.util.function.Supplier<int[]> area, AbstractContainerScreen<?> acs) {
		if (!shown(acs)) return true;
		if (view != null) {
			view = view.click(e.x(), e.y(), e.button(), s.width, s.height);
			return false;
		}
		int[] a = area.get();
		if (a == null || e.x() < a[0] || e.x() >= a[2] || e.y() < a[1] || e.y() >= a[3]) {
			focused = false;
			return true;
		}
		int bx0 = a[0] + 4, bx1 = a[2] - 4, by = a[1] + 4;
		int sy = a[3] - 4 - BAR * 2 - GAP, fy = a[3] - 4 - BAR;
		boolean right = e.button() == 1;
		if (e.y() >= sy && e.y() < sy + BAR) {
			if (right || (!query.isEmpty() && e.x() >= bx1 - 14)) query = "";
			focused = true;
			return false;
		}
		focused = false;
		if (e.y() >= by && e.y() < by + BAR) {
			if (e.x() < bx0 + 22) page = Math.max(0, page - 1);
			else if (e.x() >= bx1 - 22) page++;
			return false;
		}
		int[][] fb = filterButtons(bx0, bx1, fy);
		if (inside(fb[0], e.x(), e.y())) cycleCategory(right ? -1 : 1);
		else if (inside(fb[1], e.x(), e.y())) cycleRarity(right ? -1 : 1);
		else if (inside(fb[2], e.x(), e.y())) cycleSort(right ? -1 : 1);
		else {
			RepoItem it = at(a, e.x(), e.y());
			if (it != null) open(it.id(), right);
		}
		return false;
	}

	private static boolean allowScroll(Screen s, double x, double y, double v, java.util.function.Supplier<int[]> area, AbstractContainerScreen<?> acs) {
		if (!shown(acs)) return true;
		if (view != null) {
			view.scroll(x, y, v, s.width, s.height);
			return false;
		}
		int[] a = area.get();
		if (a == null || x < a[0] || x >= a[2] || y < a[1] || y >= a[3]) return true;
		if (v < 0) page++;
		else if (v > 0) page = Math.max(0, page - 1);
		return false;
	}

	private static void cycleCategory(int dir) {
		RepoItem.Category[] all = RepoItem.Category.values();
		RepoItem.Category c = category();
		int i = c == null ? -1 : c.ordinal();
		i += dir;
		if (i >= all.length) i = -1;
		if (i < -1) i = all.length - 1;
		Mod.cfg.itemListCategory = i < 0 ? "" : all[i].name();
		Mod.cfg.save();
	}

	private static final List<String> RARITY_FILTERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY_SPECIAL");

	private static void cycleRarity(int dir) {
		String r = rarity();
		int i = r == null ? -1 : RARITY_FILTERS.indexOf(r);
		i += dir;
		if (i >= RARITY_FILTERS.size()) i = -1;
		if (i < -1) i = RARITY_FILTERS.size() - 1;
		Mod.cfg.itemListRarity = i < 0 ? "" : RARITY_FILTERS.get(i);
		Mod.cfg.save();
	}

	private static void cycleSort(int dir) {
		ItemSearch.Sort[] all = ItemSearch.Sort.values();
		Mod.cfg.itemListSort = all[Math.floorMod(sort().ordinal() + dir, all.length)].name();
		Mod.cfg.save();
	}

	/** Opens the recipe view (or its "uses" side) for an item, over the current screen. */
	/** Shows an item's recipe in the item list (3.58.0, progression page). */
	public static void showRecipe(String id) {
		open(id, false);
	}

	static void open(String id, boolean usages) {
		ItemRepo repo = ItemList.repo();
		if (repo.get(id) == null && repo.recipesFor(id).isEmpty() && repo.usagesOf(id).isEmpty()) return;
		view = new RecipeView(repo, id, usages, view);
	}

	/** The price an alert for this item would compare with now: Bazaar instasell, else lowest BIN; -1 when unknown. */
	private static double alertNow(RepoItem it) {
		var q = Mod.PRICES.bazaar.quote(it.priceId());
		if (q != null) return q.sell() > 0 ? q.sell() : q.buy();
		Double bin = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.lowestBin(it.priceId());
		return bin != null && bin > 0 ? bin : -1;
	}

	/** The search box while a price alert is typed, plus its help tooltip. */
	private static void drawAlertBox(GuiGraphicsExtractor g, int bx0, int bx1, int sy, int mx, int my, boolean help) {
		RepoItem it = alertFor;
		boolean bazaar = Mod.PRICES.bazaar.quote(it.priceId()) != null;
		double now = alertNow(it);
		double target = TextUtil.parseAmount(alertText);
		Paint.panel(g, bx0, sy, bx1, sy + BAR, 4f, Theme.PANEL, Theme.alpha(Theme.ACCENT, 0xC0));
		int textX = bx0 + 5, right = bx1 - 6;
		String sign = target > 0 ? (now <= 0 || target >= now ? "≥ " : "≤ ") : "";
		String label = "Alert " + sign;
		Ui.text(g, label, textX, sy + 4, Theme.ACCENT, Ui.Weight.SEMIBOLD);
		int tx = textX + Ui.width(label, Ui.Weight.SEMIBOLD) + 2;
		String t = Ui.fit(alertText, Ui.Weight.REGULAR, Math.max(10, right - tx));
		Ui.text(g, t, tx, sy + 4, target > 0 || alertText.isEmpty() ? Theme.TEXT : Theme.BAD, Ui.Weight.REGULAR);
		if ((caretTicks / 10) % 2 == 0) {
			int cx = tx + Ui.width(t, Ui.Weight.REGULAR) + 1;
			g.fill(cx, sy + 3, cx + 1, sy + BAR - 3, Theme.ACCENT);
		}
		if (!help) return;
		String market = bazaar ? "Bazaar instasell" : "Auction House lowest BIN";
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal("§ePrice alert: §f" + it.plain()));
		lines.add(Component.literal("§7Now: §6" + (now > 0 ? dev.tige.coaltracker.economy.PriceAlerts.coins(now) : "unknown") + " §8(" + market + ")"));
		lines.add(Component.literal("§7Type a price: 520, 1.2k, 2.9m"));
		lines.add(Component.literal("§7Higher than now: tells you when it rises to it."));
		lines.add(Component.literal("§7Lower: when it drops to it" + (bazaar ? " (sell offer price)." : ".")));
		lines.add(Component.literal("§8Enter saves · Esc cancels"));
		g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, lines, mx, my);
	}

	/** Enter in the price box: saves the alert with the defaults from {@link dev.tige.coaltracker.economy.PriceAlerts#fromTarget}. */
	private static void saveAlert() {
		RepoItem it = alertFor;
		double target = TextUtil.parseAmount(alertText);
		if (it == null || target <= 0) return;
		boolean bazaar = Mod.PRICES.bazaar.quote(it.priceId()) != null;
		double now = alertNow(it);
		dev.tige.coaltracker.economy.PriceAlert a = dev.tige.coaltracker.economy.PriceAlerts.fromTarget(it.priceId(), it.plain(), bazaar, now, target);
		Mod.cfg.priceAlerts.add(a);
		Mod.cfg.save();
		alertFor = null;
		alertText = "";
		var p = Minecraft.getInstance().player;
		if (p != null) p.sendSystemMessage(Component.literal("§6[SkyCompanion] §fAlert added: " + dev.tige.coaltracker.economy.PriceAlerts.describe(a)
				+ (now > 0 ? " §7(now " + dev.tige.coaltracker.economy.PriceAlerts.coins(now) + ")" : bazaar ? "" : " §7(no Auction House price yet; read within a few minutes)")
				+ "§7. /skycompanion alert lists or removes them."));
	}

	/** A over an item (3.41.0): adds it to Hours to Afford, or takes it off. Only a local chat line is shown. */
	static void toggleAfford(RepoItem it) {
		boolean added = dev.tige.coaltracker.afford.Afford.toggle(it.priceId(), it.name());
		var p = Minecraft.getInstance().player;
		if (p != null) p.sendSystemMessage(Component.literal("§6[SkyCompanion] §f" + it.name() + (added ? " §7added to Hours to Afford (/skycompanion afford)." : " §7removed from Hours to Afford.")));
	}

	/** Opens the item's wiki page in the browser. Only wiki links from the repo, only https. */
	static void openWiki(RepoItem it) {
		String u = it.wiki();
		if (u == null) return;
		try {
			URI uri = URI.create(u);
			String host = uri.getHost() == null ? "" : uri.getHost();
			if (!"https".equals(uri.getScheme()) || !(host.equals("hypixelskyblock.minecraft.wiki") || host.equals("wiki.hypixel.net"))) return;
			net.minecraft.util.Util.getPlatform().openUri(uri);
		} catch (RuntimeException ignored) {
		}
	}

	/** Development preview: a search already typed in. */
	public static void previewQuery(String q, boolean openRecipeOf) {
		query = q;
		if (openRecipeOf) {
			List<RepoItem> r = results();
			if (!r.isEmpty()) open(r.get(0).id(), false);
		}
	}
}
