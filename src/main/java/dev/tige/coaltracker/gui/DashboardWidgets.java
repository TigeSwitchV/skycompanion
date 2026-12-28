package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

import static dev.tige.coaltracker.gui.DashboardCharts.*;
import static dev.tige.coaltracker.gui.DashboardScreen.*;

/** Drawing of the bigger dashboard rows: guide loadouts and their item card, tabs, steppers and storage grids. Split out of {@link DashboardScreen} in 3.115.0 (CH2). */
final class DashboardWidgets {

	private final DashboardScreen s;

	DashboardWidgets(DashboardScreen s) {
		this.s = s;
	}

	final java.util.Map<String, net.minecraft.world.item.ItemStack> guideStacks = new java.util.HashMap<>();

	static final int LO_SLOT = 20, LO_COL = 64, LO_LEFT = 2 * LO_COL + 16, CHIP_H = 13;
	/** The stack to draw for a guide id (pets: the repo's pet ids), or a barrier. */
	net.minecraft.world.item.ItemStack guideStack(String id) {
		if (id == null || id.isEmpty()) return net.minecraft.world.item.ItemStack.EMPTY;
		var repo = dev.tige.coaltracker.itemlist.ItemList.repo();
		if (repo == null) return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BARRIER);
		return guideStacks.computeIfAbsent(id, k -> {
			for (String c : List.of(k, k + ";4", k + ";5", k + ";3", k + ";2"))
				if (repo.get(c) != null) return dev.tige.coaltracker.itemlist.ItemStacks.of(repo, c);
			return dev.tige.coaltracker.itemlist.ItemStacks.of(repo, k);
		});
	}

	int loadoutLeftHeight(Row.Loadout lo) {
		return 8 + 10 + 4 * (LO_SLOT + 4) + 6 + 10 + (LO_SLOT + 4) + 6 + 10 + (LO_SLOT + 4) + 8 + lo.summary().size() * 11 + 6;
	}

	int loadoutHeight(Row.Loadout lo, int width) {
		return Math.max(loadoutLeftHeight(lo), detailHeight(lo.detail(), width - LO_LEFT - GAP));
	}

	static int chipW(Row.Chip c) {
		return Ui.width(c.text(), Weight.REGULAR) + 10;
	}

	/** Rows a chip strip needs after a label of width {@code lead}. */
	static int chipRows(List<Row.Chip> chips, int lead, int w) {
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

	int detailHeight(Row.Detail d, int w) {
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

	static int stateColor(int state) {
		return switch (state) {
			case 0 -> Theme.GOOD;
			case 1 -> Theme.WARN;
			case 2 -> Theme.BLUE;
			case 3 -> Theme.BAD;
			default -> Theme.DIM;
		};
	}

	void drawLoadout(GuiGraphicsExtractor g, Row.Loadout lo, int ax, int y, int bx, int h, int mx, int my) {
		boolean inContent = in(mx, my, s.contentX0(), s.contentY0(), s.contentX1(), s.contentY1());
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
			if (inContent && in(mx, my, x, yy, x + 24, yy + 24)) s.tipStack = st;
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
			s.hits.add(new Hit(bxs, yy, bxs + w, yy + BUTTON_H, b.action()));
			bxs += w + 6;
		}
	}

	int drawChips(GuiGraphicsExtractor g, String label, List<Row.Chip> chips, int x, int y, int inner) {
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

	void drawSlot(GuiGraphicsExtractor g, Row.Loadout lo, Row.LoadSlot slot, int x, int y, int mx, int my, boolean inContent) {
		int col = stateColor(slot.state());
		boolean hover = inContent && in(mx, my, x, y, x + LO_SLOT, y + LO_SLOT);
		Paint.panel(g, x, y, x + LO_SLOT, y + LO_SLOT, 3f, hover ? Theme.PANEL_HOVER : Theme.PANEL_2, slot.selected() ? Theme.TEXT : Theme.alpha(col, 0xC0));
		var st = guideStack(slot.itemId());
		if (!st.isEmpty()) {
			g.item(st, x + 2, y + 2);
			if (slot.state() >= 3) g.fill(x + 1, y + 1, x + LO_SLOT - 1, y + LO_SLOT - 1, Theme.alpha(Theme.PANEL_2, 0xA0)); // faded = missing
		}
		// Corner badge: + missing, ! needs upgrades, ✓ have, s storage, ? unknown.
		String mark = switch (slot.state()) { case 0 -> "✓"; case 1 -> "!"; case 2 -> "s"; case 3 -> "+"; default -> "?"; };
		Paint.circle(g, x + LO_SLOT - 1, y + LO_SLOT - 1, 4.5f, col);
		Ui.centered(g, mark, x + LO_SLOT - 1, y + LO_SLOT - 4.5f, 0xFF111111, Weight.SEMIBOLD);
		if (hover) s.tipStack = st;
		String key = slot.key();
		s.hits.add(new Hit(x, y, x + LO_SLOT, y + LO_SLOT, () -> lo.pick().accept(key)));
	}

	/** Height of the Account page header: two rows of account cards (PM1) and the kit viewer's button (KV8). */
	static final int AVATAR_H = 2 * 38 + GAP + GAP + BUTTON_H;
	static final int AVATAR_W = 78;

	/**
	 * The Account page header (PM1, 4.0.0-beta.17): the local player drawn by the game's own inventory
	 * preview call (head and body follow the mouse, armor and held item as worn), cards in a 2 x 2 grid
	 * beside it. One entity per frame, only while this page shows; no packets, nothing tracked. The button under
	 * the cards opens the kit viewer (KV8, 4.0.0-beta.48); without a world there is no kit to show, so no button.
	 */
	void drawAvatar(GuiGraphicsExtractor g, Row.Avatar av, int ax, int y, int bx, int mx, int my) {
		int h = AVATAR_H, px1 = ax + AVATAR_W;
		Paint.panel(g, ax, y, px1, y + h, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		var player = net.minecraft.client.Minecraft.getInstance().player;
		if (player != null) {
			// Same box shape and figure size ratio as the inventory , a little bigger.
			int size = (h - 4) * 9 / 20;
			net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(
					g, ax + 2, y + 2, px1 - 2, y + h - 2, size, 0.0625F, mx, my, player);
		} else {
			Ui.centered(g, "Join a", (ax + px1) / 2f, y + h / 2f - 9, Theme.MUTED, Weight.REGULAR);
			Ui.centered(g, "world", (ax + px1) / 2f, y + h / 2f + 1, Theme.MUTED, Weight.REGULAR);
		}
		List<Row.Card> cards = av.cards();
		int cx0 = px1 + GAP, cols = 2, rows = Math.max(1, (cards.size() + cols - 1) / cols);
		int cw = (bx - cx0 - GAP * (cols - 1)) / cols, ch = (h - BUTTON_H - GAP - GAP * (rows - 1)) / rows;
		for (int i = 0; i < cards.size(); i++) {
			int cx = cx0 + (i % cols) * (cw + GAP), cy = y + (i / cols) * (ch + GAP);
			Row.Card card = cards.get(i);
			Paint.panel(g, cx, cy, cx + cw, cy + ch, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
			Ui.text(g, card.label(), cx + 8, cy + 7, Theme.MUTED, Weight.REGULAR);
			Ui.text(g, card.value(), cx + 8, cy + 18, card.color(), Weight.SEMIBOLD, Ui.Size.MEDIUM);
		}
		int by = y + h - BUTTON_H, bw = Math.min(bx - cx0, Ui.width(KIT_BUTTON, Weight.SEMIBOLD) + 24);
		if (player == null) {
			Ui.text(g, "Join a world and your kit opens from here.", cx0, by + 5, Theme.MUTED, Weight.REGULAR);
			return;
		}
		boolean hover = in(mx, my, s.contentX0(), s.contentY0(), s.contentX1(), s.contentY1()) && in(mx, my, cx0, by, cx0 + bw, by + BUTTON_H);
		Paint.panel(g, cx0, by, cx0 + bw, by + BUTTON_H, 4f, hover ? Theme.PANEL_HOVER : Theme.PANEL_2, hover ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
		Ui.centered(g, KIT_BUTTON, cx0 + bw / 2f, by + 5, Theme.TEXT, Weight.SEMIBOLD);
		s.hits.add(new Hit(cx0, by, cx0 + bw, by + BUTTON_H, () -> dev.tige.coaltracker.kit.Kit.open(net.minecraft.client.Minecraft.getInstance(), s)));
	}

	private static final String KIT_BUTTON = "Open your kit";

	/** Tabs across the page (3.78.0): one rounded strip, the picked tab filled with the soft accent. */
	void drawTabs(GuiGraphicsExtractor g, Row.Tabs tb, int ax, int y, int bx, int mx, int my) {
		int n = Math.max(1, tb.names().size());
		Paint.panel(g, ax, y, bx, y + 24, 5f, Theme.PANEL, Theme.BORDER);
		// Each tab as wide as its name plus an equal share of the room left, so long names never touch.
		float[] tw = new float[n];
		float sum = 0;
		for (int k = 0; k < tb.names().size(); k++) sum += tw[k] = Ui.width(tb.names().get(k), Weight.SEMIBOLD);
		float extra = Math.max(0, (bx - ax - 4 - sum) / n);
		boolean inContent = in(mx, my, s.contentX0(), s.contentY0(), s.contentX1(), s.contentY1());
		float left = ax + 2;
		for (int k = 0; k < tb.names().size(); k++) {
			int x0 = Math.round(left), x1 = Math.round(left + tw[k] + extra);
			left += tw[k] + extra;
			boolean sel = k == tb.selected(), hover = inContent && in(mx, my, x0, y, x1, y + 24);
			if (sel || hover) Paint.box(g, x0, y + 2, x1, y + 22, 4f, sel ? Theme.ACCENT_SOFT : Theme.PANEL_HOVER);
			String name = tb.names().get(k);
			Ui.centered(g, name, (x0 + x1) / 2f, y + 7, sel ? Theme.ACCENT_ON_SOFT : hover ? Theme.TEXT : Theme.MUTED, sel ? Weight.SEMIBOLD : Weight.REGULAR);
			int idx = k;
			s.hits.add(new Hit(x0, y, x1, y + 24, () -> tb.pick().accept(idx)));
		}
	}

	void drawStepper(GuiGraphicsExtractor g, Row.Stepper sp, int ax, int y, int bx, int mx, int my) {
		int n = Math.max(1, sp.names().size());
		float w = (bx - ax - (n - 1) * 6f) / n;
		boolean inContent = in(mx, my, s.contentX0(), s.contentY0(), s.contentX1(), s.contentY1());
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
			s.hits.add(new Hit(x0, y, x1, y + 34, () -> sp.pick().accept(idx)));
		}
	}

	/** A remembered storage page as a chest: name, worth, age, then the slots with their items (3.20.0). */
	void drawGrid(GuiGraphicsExtractor g, Row.Grid gr, int ax, int y, int bx, int h, int mx, int my) {
		Paint.panel(g, ax, y, bx, y + h, Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
		int sx0 = ax + (bx - ax - 9 * 18) / 2, sy0 = y + 32;
		Ui.text(g, Ui.fit(gr.title(), Weight.SEMIBOLD, bx - ax - 70), sx0, y + 7, Theme.TEXT, Weight.SEMIBOLD);
		Ui.right(g, gr.right(), sx0 + 9 * 18, y + 7, Theme.ACCENT, Weight.SEMIBOLD);
		Ui.text(g, Ui.fit(gr.sub(), Weight.REGULAR, 9 * 18), sx0, y + 18, Theme.MUTED, Weight.REGULAR);
		boolean inContent = in(mx, my, s.contentX0(), s.contentY0(), s.contentX1(), s.contentY1());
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
				g.itemDecorations(s.font(), st, x, yy);
			}
			if (gr.filtering() && !match) g.fill(x, yy, x + 17, yy + 17, Theme.alpha(Theme.PANEL, 0xB0));
			if (inContent && in(mx, my, x, yy, x + 17, yy + 17)) {
				g.fill(x, yy, x + 17, yy + 17, 0x40FFFFFF);
				s.tipStack = st;
			}
		}
	}
}
