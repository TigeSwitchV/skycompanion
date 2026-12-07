package dev.tige.coaltracker.backpacks;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Storage preview over the Hypixel "Storage" menu (3.23.0, Tige's request of 2026-11-27, in the
 * style of NEU's storage overlay). While the Storage menu is open, the whole screen is drawn over
 * with every remembered Ender Chest page and backpack, their items, worth and the search bar.
 * <p>
 * The real menu stays open underneath. Clicks, drags, scrolls and keys that would reach the menu
 * are held back while the preview shows (Escape and the inventory key still close it as usual).
 * Clicking a page card opens that page the way NEU does (Tige's choice of 2026-11-27): the one
 * left click becomes one normal click on that page's icon in the real menu, nothing more, and only
 * when the player clicks. "Hypixel menu" hides the preview for this menu.
 */
final class StorageOverlay {
	private StorageOverlay() {}

	private static final int CARD_W = 9 * 18 + 12, GAP = 8, MARGIN = 12, TOP = 40;

	/** The Storage menu the preview was hidden on; it shows again on the next Storage menu. */
	private static WeakReference<Screen> hiddenOn = new WeakReference<>(null);
	private static int scroll, contentH;
	private static ItemStack tip;

	static boolean enabled() {
		return Mod.cfg.storageMemory && Mod.cfg.storageOverlay;
	}

	static boolean active(Screen s) {
		return enabled() && hiddenOn.get() != s;
	}

	static void opened() {
		scroll = 0;
	}

	// ---- layout ----------------------------------------------------------------------------------

	private record Card(String key, StorageStore.Page page, int x, int y, int h, int rows) {}

	/** Pages to show: every remembered page plus pages the menu lists that were never opened. */
	private static List<String> keys(AbstractContainerScreen<?> acs, String profile) {
		Set<String> keys = new LinkedHashSet<>();
		Minecraft mc = Minecraft.getInstance();
		for (Slot sl : acs.getMenu().slots) {
			if (mc.player != null && sl.container == mc.player.getInventory()) continue;
			ItemStack st = sl.getItem();
			if (st.isEmpty()) continue;
			String name = TextUtil.strip(st.getHoverName().getString());
			String k = StorageText.overviewKey(name);
			if (k != null && !name.toLowerCase(java.util.Locale.ROOT).contains("locked")) keys.add(k);
		}
		for (StorageStore.Page p : StorageMemory.STORE.pages(profile)) if (!p.key().equals(StorageText.INVENTORY)) keys.add(p.key());
		List<String> out = new ArrayList<>(keys);
		out.sort((a, b) -> Integer.compare(StorageText.order(a), StorageText.order(b)));
		return out;
	}

	/**
	 * Fixed grid (Tige, 2026-12-07): pages fill left to right, row by row, in page order, and every
	 * card has the same size, made for the tallest page shown. A small backpack sits at the top of
	 * its cell, so cards line up in rows and columns whatever their sizes.
	 */
	private static List<Card> layout(AbstractContainerScreen<?> acs, int width) {
		String profile = Mod.PROFILE.currentId();
		String q = StorageMemory.query.trim();
		int cols = Math.max(1, (width - 2 * MARGIN + GAP) / (CARD_W + GAP));
		int x0 = (width - (cols * CARD_W + (cols - 1) * GAP)) / 2;
		List<String> shown = new ArrayList<>();
		List<StorageStore.Page> pages = new ArrayList<>();
		List<Integer> rowsOf = new ArrayList<>();
		int maxRows = 1;
		for (String k : keys(acs, profile)) {
			StorageStore.Page p = StorageMemory.STORE.get(profile, k);
			if (!q.isEmpty()) {
				boolean any = false;
				if (p != null) for (StorageStore.Slot s : p.slots()) any |= StorageText.matches(s.search(), q);
				if (!any) continue;
			}
			int rows = p == null ? 1 : Math.max(1, p.rows());
			if (p != null) for (StorageStore.Slot s : p.slots()) rows = Math.max(rows, s.index() / 9 + 1);
			shown.add(k);
			pages.add(p);
			rowsOf.add(rows);
			maxRows = Math.max(maxRows, rows);
		}
		int cellH = cellHeight(maxRows);
		List<Card> cards = new ArrayList<>();
		for (int i = 0; i < shown.size(); i++)
			cards.add(new Card(shown.get(i), pages.get(i), x0 + (i % cols) * (CARD_W + GAP), (i / cols) * (cellH + GAP), cellH, rowsOf.get(i)));
		int gridRows = (shown.size() + cols - 1) / cols;
		contentH = gridRows == 0 ? 0 : gridRows * (cellH + GAP);
		return cards;
	}

	/** Height of one grid cell for pages of up to {@code rows} rows of slots. */
	static int cellHeight(int rows) {
		return 24 + Math.max(1, rows) * 18 + 6;
	}

	private static int[] hypixelButton(Screen s) {
		int w = Ui.width("Hypixel menu", Ui.Weight.SEMIBOLD) + 14;
		return new int[]{s.width - MARGIN - w, 10, s.width - MARGIN, 26};
	}

	private static int[] searchBox(Screen s) {
		int w = Math.min(220, s.width / 3);
		int x = (s.width - w) / 2;
		return new int[]{x, 10, x + w, 26};
	}

	private static int[] showButton(AbstractContainerScreen<?> s) {
		int w = Ui.width("Storage preview", Ui.Weight.SEMIBOLD) + 14;
		return new int[]{6, 6, 6 + w, 22};
	}

	// ---- drawing ---------------------------------------------------------------------------------

	static void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> acs, int mx, int my) {
		if (!enabled()) return;
		if (!active(acs)) {
			int[] b = showButton(acs);
			boolean h = in(mx, my, b);
			Paint.panel(g, b[0], b[1], b[2], b[3], 4f, h ? Theme.PANEL_HOVER : Theme.PANEL, h ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
			Ui.centered(g, "Storage preview", (b[0] + b[2]) / 2f, b[1] + 4, Theme.TEXT, Ui.Weight.SEMIBOLD);
			return;
		}
		clearVanillaTooltip(g);
		tip = null;
		g.nextStratum(); // above the menu's own items, which would otherwise draw through

		int w = acs.width, h = acs.height;
		g.fill(0, 0, w, h, 0xFF0E1015);
		String profile = Mod.PROFILE.currentId();
		List<Card> cards = layout(acs, w);
		double total = 0;
		for (Card c : cards) if (c.page() != null) total += StorageMemory.value(c.page()).coins();

		// Top bar: title and worth, search, Hypixel menu button.
		Ui.text(g, "Storage", MARGIN, 10, Theme.TEXT, Ui.Weight.SEMIBOLD, Ui.Size.MEDIUM);
		Ui.text(g, TextUtil.fmt(total) + " coins" + (StorageMemory.query.isBlank() ? "" : " matching"), MARGIN, 24, Theme.ACCENT, Ui.Weight.SEMIBOLD, Ui.Size.SMALL);
		int[] sb = searchBox(acs);
		StorageMemory.drawSearch(g, sb[0], sb[1], sb[2], sb[3], in(mx, my, sb), cards.size() + (cards.size() == 1 ? " page" : " pages"));
		int[] hb = hypixelButton(acs);
		boolean hh = in(mx, my, hb);
		Paint.panel(g, hb[0], hb[1], hb[2], hb[3], 4f, hh ? Theme.PANEL_HOVER : Theme.PANEL_2, hh ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
		Ui.centered(g, "Hypixel menu", (hb[0] + hb[2]) / 2f, hb[1] + 4, Theme.TEXT, Ui.Weight.SEMIBOLD);
		g.fill(0, TOP - 6, w, TOP - 5, Theme.LINE);

		int viewTop = TOP, viewBottom = h - 14;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - (viewBottom - viewTop))));
		String q = StorageMemory.query.trim();
		long now = System.currentTimeMillis();
		g.enableScissor(0, viewTop - 2, w, viewBottom);
		for (Card c : cards) {
			int x = c.x(), y = viewTop + c.y() - scroll;
			if (y > viewBottom || y + c.h() < viewTop) continue;
			boolean overCard = mx >= x && mx < x + CARD_W && my >= Math.max(y, viewTop) && my < Math.min(y + c.h(), viewBottom) && iconSlot(acs, c.key()) >= 0;
			Paint.panel(g, x, y, x + CARD_W, y + c.h(), 5f, Theme.PANEL, overCard ? Theme.alpha(Theme.ACCENT, 0xB0) : Theme.BORDER);
			int sx = x + 6, sy = y + 22;
			Ui.text(g, StorageText.label(c.key()), sx, y + 6, Theme.TEXT, Ui.Weight.SEMIBOLD, Ui.Size.SMALL);
			StorageStore.Page p = c.page();
			if (p == null) {
				Ui.text(g, "Not seen yet, open it once", sx, sy + 4, Theme.DIM, Ui.Weight.REGULAR, Ui.Size.SMALL);
				continue;
			}
			StorageMemory.Value v = StorageMemory.value(p);
			String right = (v.coins() > 0 ? TextUtil.fmt(v.coins()) : "–") + " · " + ago(now - p.seen());
			Ui.right(g, right, x + CARD_W - 6, y + 6, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
			int rows = c.rows();
			for (int r = 0; r < rows; r++)
				for (int col = 0; col < 9; col++) g.fill(sx + col * 18, sy + r * 18, sx + col * 18 + 17, sy + r * 18 + 17, Theme.PANEL_2);
			for (StorageStore.Slot s : p.slots()) {
				int ix = sx + (s.index() % 9) * 18, iy = sy + (s.index() / 9) * 18;
				boolean match = !q.isEmpty() && StorageText.matches(s.search(), q);
				if (match) g.fill(ix - 1, iy - 1, ix + 18, iy + 18, Theme.alpha(Theme.ACCENT, 0x90));
				ItemStack st = StorageMemory.stack(s);
				if (!st.isEmpty()) {
					g.item(st, ix, iy);
					g.itemDecorations(acs.getFont(), st, ix, iy);
				}
				if (!q.isEmpty() && !match) g.fill(ix, iy, ix + 17, iy + 17, 0xB0171A21);
				if (my >= viewTop && my < viewBottom && mx >= ix && mx < ix + 17 && my >= iy && my < iy + 17) {
					g.fill(ix, iy, ix + 17, iy + 17, 0x40FFFFFF);
					tip = st;
				}
			}
		}
		g.disableScissor();
		if (cards.isEmpty())
			Ui.centered(g, q.isEmpty() ? "No pages yet. Click \"Hypixel menu\" to see your pages." : "Nothing matching \"" + q + "\" in your pages.", w / 2f, viewTop + 20, Theme.MUTED, Ui.Weight.REGULAR);
		String foot = "Each page as you last saw it. Click a page to open it.";
		Ui.text(g, foot, (w - Ui.width(foot, Ui.Weight.REGULAR, Ui.Size.SMALL)) / 2f, h - 11, Theme.DIM, Ui.Weight.REGULAR, Ui.Size.SMALL);
		if (tip != null && !tip.isEmpty()) g.setTooltipForNextFrame(acs.getFont(), tip, mx, my);
	}

	private static String ago(long ms) {
		long m = Math.max(0, ms / 60_000);
		if (m < 1) return "now";
		if (m < 60) return m + "m ago";
		if (m < 48 * 60) return (m / 60) + "h ago";
		return (m / 1440) + "d ago";
	}

	private static Field deferred;

	/** The menu underneath sets its own slot tooltip before the preview is drawn; drop it so it never shows through. */
	private static void clearVanillaTooltip(GuiGraphicsExtractor g) {
		try {
			if (deferred == null) {
				deferred = GuiGraphicsExtractor.class.getDeclaredField("deferredTooltip");
				deferred.setAccessible(true);
			}
			deferred.set(g, null);
		} catch (ReflectiveOperationException | RuntimeException ignored) {
		}
	}

	private static boolean in(double mx, double my, int[] r) {
		return mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3];
	}

	// ---- input (nothing here reaches the menu) ---------------------------------------------------

	/** Returns whether the click may reach the menu. */
	static boolean click(AbstractContainerScreen<?> acs, MouseButtonEvent e) {
		if (!active(acs)) {
			if (enabled() && in(e.x(), e.y(), showButton(acs))) {
				hiddenOn = new WeakReference<>(null);
				return false;
			}
			return true;
		}
		if (in(e.x(), e.y(), hypixelButton(acs))) {
			hiddenOn = new WeakReference<>(acs);
			StorageMemory.focused = false;
			return false;
		}
		int[] sb = searchBox(acs);
		if (in(e.x(), e.y(), sb)) {
			if (e.button() == 1 || (!StorageMemory.query.isEmpty() && e.x() >= sb[2] - 14)) StorageMemory.query = "";
			StorageMemory.focused = true;
			scroll = 0;
			return false;
		}
		StorageMemory.focused = false;
		if (e.button() == 0 && e.y() >= TOP && e.y() < acs.height - 14) {
			for (Card c : layout(acs, acs.width)) {
				int x = c.x(), y = TOP + c.y() - scroll;
				if (e.x() >= x && e.x() < x + CARD_W && e.y() >= y && e.y() < y + c.h()) {
					openPage(acs, c.key());
					break;
				}
			}
		}
		return false;
	}

	/** Menu index of the Storage menu icon for a page, or -1. */
	private static int iconSlot(AbstractContainerScreen<?> acs, String key) {
		Minecraft mc = Minecraft.getInstance();
		List<Slot> slots = acs.getMenu().slots;
		for (int i = 0; i < slots.size(); i++) {
			Slot sl = slots.get(i);
			if (mc.player != null && sl.container == mc.player.getInventory()) continue;
			ItemStack st = sl.getItem();
			if (!st.isEmpty() && key.equals(StorageText.overviewKey(TextUtil.strip(st.getHoverName().getString())))) return i;
		}
		return -1;
	}

	/** The player's click on a page card, passed on as one left click on that page's icon (as if they had clicked it). */
	private static void openPage(AbstractContainerScreen<?> acs, String key) {
		Minecraft mc = Minecraft.getInstance();
		int i = iconSlot(acs, key);
		if (i < 0 || mc.gameMode == null || mc.player == null) return;
		mc.gameMode.handleContainerInput(acs.getMenu().containerId, i, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, mc.player);
	}

	static boolean scroll(Screen s, double dy) {
		if (!active(s)) return true;
		scroll = Math.max(0, scroll - (int) Math.round(dy * 24));
		return false;
	}

	/** Keys while the preview shows: the search box gets typing; only Escape and the inventory key reach the menu (to close it). */
	static boolean key(Screen s, KeyEvent e) {
		if (StorageMemory.focused) return StorageMemory.searchKey(e);
		if (e.key() == 256) return true;
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.keyInventory.matches(e)) return true;
		if (e.key() == 70 && (e.modifiers() & 2) != 0) {
			StorageMemory.focused = true;
			return false;
		}
		return false;
	}
}
