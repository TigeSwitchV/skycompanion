package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

import static dev.tige.coaltracker.gui.DashboardCharts.*;
import static dev.tige.coaltracker.gui.DashboardScreen.*;

/** Drawing one laid-out row of a page: cards, settings controls with their animated switches, and list rows; bigger rows go to the other helpers. Split out of {@link DashboardScreen} in 3.115.0 (CH2). */
final class DashboardRows {

	private final DashboardScreen s;

	DashboardRows(DashboardScreen s) {
		this.s = s;
	}

	/** Toggle knobs by label: {from 0..1, to 0..1, start ms}. */
	final java.util.Map<String, long[]> knobs = new java.util.HashMap<>();

	void drawItem(GuiGraphicsExtractor g, Item it, int ax, int y, int mx, int my, boolean dragging, boolean open, int index) {
		int bx = ax + it.w();
		boolean hover = in(mx, my, ax, y, bx, y + it.h()) && in(mx, my, s.contentX0(), s.contentY0(), s.contentX1(), s.contentY1());
		switch (it.kind()) {
			case TITLE -> {
				String t = it.label().get(0);
				int tx = ax;
				if (Icons.on()) {
					// V7: an item for the section, on an accent chip; the page's own item when no word matches.
					Icons.chip(g, Icons.forTitle(t, IconBook.page(s.page)), ax, y + 1, 12, Theme.ACCENT_SOFT);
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
					if (card.source() != null && hover && in(mx, my, cx, y, cx + cw, y + it.h())) s.tipSource = card.source();
					Paint.panel(g, cx, y, cx + cw, y + it.h(), Theme.CARD_RADIUS, Theme.PANEL, Theme.BORDER);
					Ui.text(g, card.label(), cx + 8, y + 7, Theme.MUTED, Weight.REGULAR);
					String value = card.value();
					int color = card.color();
					if (Motion.on()) {
						// V5: count up on a new page, glide to new values, money per hour flashes green or red.
						long now = Motion.now();
						String key = index + "|" + i + "|" + card.label();
						Motion.Count cnt = s.counts.get(key);
						if (cnt == null) s.counts.put(key, cnt = new Motion.Count(value, now - s.pageShownAt < Motion.SHORT_MS, now));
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
					if (hover && !dragging && !open && s.drops.dropItem < 0) drawGraphHover(g, gr, ax + 8, gy0, bx - 8, gy1, mx, my);
				} else Ui.centered(g, "Not enough data yet", (ax + bx) / 2f, (gy0 + gy1) / 2f - 4, Theme.MUTED, Weight.REGULAR);
			}
			case PIE -> drawPie(g, (Row.Pie) it.row(), ax, y, bx, it.h(), hover && !dragging && s.drops.dropItem < 0 ? mx : Integer.MIN_VALUE, my);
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
			case LIST -> {
				drawListRow(g, it, ax, y, bx, hover);
				if (hover) {
					Row.Source src = sourceOf(it.row());
					if (src != null) s.tipSource = src;
				}
			}
			case GRID -> s.widgets.drawGrid(g, (Row.Grid) it.row(), ax, y, bx, it.h(), mx, my);
			case HOME -> s.home.drawHome(g, (Row.Home) it.row(), ax, y, mx, my);
			case LOADOUT -> s.widgets.drawLoadout(g, (Row.Loadout) it.row(), ax, y, bx, it.h(), mx, my);
			case STEPPER -> s.widgets.drawStepper(g, (Row.Stepper) it.row(), ax, y, bx, mx, my);
			case TABS -> s.widgets.drawTabs(g, (Row.Tabs) it.row(), ax, y, bx, mx, my);
			case AVATAR -> s.widgets.drawAvatar(g, (Row.Avatar) it.row(), ax, y, bx, mx, my);
		}
	}

	void drawControl(GuiGraphicsExtractor g, Item it, int ax, int y, int bx, boolean hover, boolean dragging, boolean open) {
		Paint.panel(g, ax, y, bx, y + it.h(), Theme.CARD_RADIUS, hover ? Theme.PANEL_HOVER : Theme.PANEL, hover ? Theme.DIM : Theme.BORDER);
		int tx = ax + CARD_PAD, ty = y + CARD_PAD;
		for (String l : it.label()) {
			Ui.text(g, l, tx, ty, Theme.TEXT, Weight.SEMIBOLD);
			ty += 10;
		}
		if (!it.more().isEmpty() && !it.label().isEmpty()) {
			// SH1: a small Shift-key arrow after the name; the description shows while Shift is held over the card.
			boolean shift = hover && s.shiftDown();
			if (hover && !open) s.tipHelp = it.more();
			shiftMark(g, tx + Ui.width(it.label().get(it.label().size() - 1), Weight.SEMIBOLD) + 4, ty - 10 + 1, shift ? Theme.ACCENT : hover ? Theme.MUTED : Theme.DIM);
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
				int w = s.controlWidth(c, it.w());
				String v = Ui.fit(c.value(), Weight.SEMIBOLD, w - 18);
				Paint.panel(g, right - w, y + CARD_PAD - 3, right, y + CARD_PAD + 10, 3.5f, Theme.PANEL_2, open ? Theme.alpha(Theme.ACCENT, 0x90) : Theme.BORDER);
				Ui.text(g, v, right - w + 7, y + CARD_PAD, Theme.TEXT, Weight.SEMIBOLD);
				// Chevron: points down when closed, up while the list is open.
				float tip = open ? 2.5f : 5f, ends = open ? 5f : 2.5f;
				int chev = open ? Theme.ACCENT : Theme.MUTED;
				Paint.line(g, right - 9, y + CARD_PAD + ends, right - 6.5f, y + CARD_PAD + tip, 0.6f, chev);
				Paint.line(g, right - 6.5f, y + CARD_PAD + tip, right - 4f, y + CARD_PAD + ends, 0.6f, chev);
			}
			case Row.Slider sld -> {
				int w = s.controlWidth(sld, it.w());
				Paint.panel(g, right - w, y + CARD_PAD - 3, right, y + CARD_PAD + 10, 3.5f, Theme.PANEL_2, Theme.BORDER);
				Ui.centered(g, sld.valueText(), right - w / 2f, y + CARD_PAD, Theme.ACCENT, Weight.SEMIBOLD);
				float ty0 = y + it.h() - CARD_PAD - 3;
				int tx0 = ax + CARD_PAD + 3, tx1 = bx - CARD_PAD - 3;
				Paint.box(g, tx0, ty0, tx1, ty0 + 3, 1.5f, Theme.TRACK);
				float kx = tx0 + (tx1 - tx0) * (float) sld.fraction();
				if (kx > tx0 + 1) Paint.box(g, tx0, ty0, kx, ty0 + 3, 1.5f, Theme.ACCENT);
				Paint.circle(g, kx, ty0 + 1.5f, dragging ? 4.6f : 4f, 0x60000000);
				Paint.circle(g, kx, ty0 + 1.5f, dragging ? 3.8f : 3.3f, Theme.KNOB);
			}
			case Row.Swatches w -> {
				int x0 = right - s.controlWidth(w, it.w());
				float sy = y + CARD_PAD - 2 + SWATCH_D / 2f;
				for (int k = 0; k < w.colors().length; k++) {
					float sx = x0 + k * SWATCH_STEP + SWATCH_D / 2f;
					boolean over = hover && s.swatchAt(w, right, y, s.mouseX, s.mouseY) == k;
					if (k == w.selected()) Paint.circle(g, sx, sy, SWATCH_D / 2f + 2.2f, Theme.TEXT);
					else if (over) Paint.circle(g, sx, sy, SWATCH_D / 2f + 1.6f, Theme.DIM);
					if (k == w.selected() || over) Paint.circle(g, sx, sy, SWATCH_D / 2f + 1f, Theme.PANEL);
					Paint.circle(g, sx, sy, SWATCH_D / 2f, 0xFF000000 | w.colors()[k]);
				}
			}
			default -> { }
		}
	}

	/** An outlined up arrow, the Shift key's symbol, 7 px wide and 7 px tall from (x, y). */
	static void shiftMark(GuiGraphicsExtractor g, float x, float y, int color) {
		float c = x + 3.5f, t = 0.6f;
		Paint.line(g, c, y, x + 7f, y + 3.5f, t, color);
		Paint.line(g, x + 7f, y + 3.5f, c + 1.5f, y + 3.5f, t, color);
		Paint.line(g, c + 1.5f, y + 3.5f, c + 1.5f, y + 7f, t, color);
		Paint.line(g, c + 1.5f, y + 7f, c - 1.5f, y + 7f, t, color);
		Paint.line(g, c - 1.5f, y + 7f, c - 1.5f, y + 3.5f, t, color);
		Paint.line(g, c - 1.5f, y + 3.5f, x, y + 3.5f, t, color);
		Paint.line(g, x, y + 3.5f, c, y, t, color);
	}

	/** Eased knob position 0 (off) .. 1 (on) of a toggle; it slides when the setting flips (V5). */
	float knob(String label, boolean on) {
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

	void drawListRow(GuiGraphicsExtractor g, Item it, int ax, int y, int bx, boolean hover) {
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
}
