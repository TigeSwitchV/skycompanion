package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

import static dev.tige.coaltracker.gui.DashboardCharts.*;
import static dev.tige.coaltracker.gui.DashboardScreen.*;

/** The open drop-down list of a Row.Dropdown: where it sits, drawing it, scrolling and picking with the mouse. Split out of {@link DashboardScreen} in 3.115.0 (CH2). */
final class DashboardDropdown {

	private final DashboardScreen s;

	DashboardDropdown(DashboardScreen s) {
		this.s = s;
	}

	// The open drop-down list (3.9.0): the item it belongs to, -1 when closed. Rows are not
	// rebuilt while it is open, so the item index stays valid.
	static final int DROP_ROW = 13, DROP_MAX_ROWS = 10;

	int dropItem = -1;
	int dropScroll = 0;

	int dropW = 0;
	List<String> dropText = List.of();

	/** The closed control's box of an item, in screen coordinates: {x0, y0, x1, y1}. */
	int[] dropBox(int index) {
		Item it = s.items.get(index);
		int ax = s.contentX0() + it.x(), y = s.contentY0() - s.scroll + it.y();
		int right = ax + it.w() - CARD_PAD;
		return new int[]{right - s.controlWidth(it.row(), it.w()), y + CARD_PAD - 3, right, y + CARD_PAD + 10};
	}

	/**
	 * Where the open list sits: {x0, y0, x1, y1, visible rows}, or null when no list is open.
	 * It opens below its control, or above when there is more room there, right-aligned with it.
	 */
	int[] dropList() {
		if (dropItem < 0 || dropItem >= s.items.size() || !(s.items.get(dropItem).row() instanceof Row.Dropdown d)) return null;
		int[] b = dropBox(dropItem);
		int below = s.y1 - 6 - (b[3] + 2), above = (b[1] - 2) - (s.y0 + TOP_BAR + 2);
		int room = Math.max(below, above);
		int rows = Math.max(1, Math.min(Math.min(d.options().size(), DROP_MAX_ROWS), (room - 6) / DROP_ROW));
		int h = rows * DROP_ROW + 6;
		boolean down = below >= h || below >= above;
		int top = down ? b[3] + 2 : b[1] - 2 - h;
		int right = b[2], left = Math.max(s.contentX0(), right - dropW);
		return new int[]{left, top, right, top + h, rows};
	}

	void openDrop(int index) {
		Row.Dropdown d = (Row.Dropdown) s.items.get(index).row();
		Item it = s.items.get(index);
		int widest = s.controlWidth(d, it.w());
		for (String o : d.options()) widest = Math.max(widest, Ui.width(o, Weight.REGULAR) + 24);
		dropW = Math.min(widest, Math.max(s.controlWidth(d, it.w()), s.contentX1() - s.contentX0()));
		List<String> text = new ArrayList<>(d.options().size());
		for (String o : d.options()) text.add(Ui.fit(o, Weight.REGULAR, dropW - 24));
		dropText = text;
		dropItem = index;
		s.dropShownAt = Motion.now();
		int[] l = dropList();
		int rows = l == null ? DROP_MAX_ROWS : l[4];
		// Start with the chosen option in view.
		dropScroll = Math.max(0, Math.min(d.selected() - rows / 2, d.options().size() - rows));
	}

	void closeDrop() {
		dropItem = -1;
		dropText = List.of();
	}

	void drawDropList(GuiGraphicsExtractor g, int[] l, int mx, int my) {
		Row.Dropdown d = (Row.Dropdown) s.items.get(dropItem).row();
		int rows = l[4], n = d.options().size();
		boolean reveal = s.reveal(g, l, s.dropShownAt, l[1] > dropBox(dropItem)[1]);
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
			Ui.text(g, dropText.get(k), l[0] + 17, ry + 3, chosen ? Theme.ACCENT_ON_SOFT : Theme.TEXT, chosen ? Weight.SEMIBOLD : Weight.REGULAR);
		}
		if (scrolls) {
			int trackH = l[3] - l[1] - 6;
			int barH = Math.max(8, trackH * rows / n);
			int barY = l[1] + 3 + (trackH - barH) * dropScroll / Math.max(1, n - rows);
			Paint.box(g, l[2] - 5, barY, l[2] - 3, barY + barH, 1f, Theme.DIM);
		}
		if (reveal) g.disableScissor();
	}

	/** Handles a click while a list is open. Picking an option runs its choice; any other click just closes the list. */
	boolean clickDrop(double mx, double my) {
		int[] l = dropList();
		int index = dropItem;
		if (l != null && in(mx, my, l[0], l[1] + 3, l[2], l[3] - 3)) {
			int k = dropScroll + (int) ((my - l[1] - 3) / DROP_ROW);
			Row.Dropdown d = (Row.Dropdown) s.items.get(index).row();
			closeDrop();
			if (k >= 0 && k < d.options().size()) {
				d.choose().accept(k);
				if (s.mc().gui.screen() == s) s.refresh();
			}
			return true;
		}
		closeDrop();
		if (s.mc().gui.screen() == s) s.refresh();
		return true;
	}
}
