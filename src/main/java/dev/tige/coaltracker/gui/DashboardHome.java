package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

import static dev.tige.coaltracker.gui.DashboardCharts.*;
import static dev.tige.coaltracker.gui.DashboardScreen.*;

/** The Home page grid (V9): its card layout state, drawing the tiles, and which card the mouse is on or dragging. Split out of {@link DashboardScreen} in 3.115.0 (CH2). */
final class DashboardHome {

	private final DashboardScreen s;

	DashboardHome(DashboardScreen s) {
		this.s = s;
	}

	// Home page grid (V9, 3.49.0).
	static final int HOME_TILE_H = 62;

	int homeCols = 3, homeTileW = 120;
	/** Per card: title, value and sub line fitted to the tile, made in layout so a frame builds no strings. */
	final java.util.Map<HomeCard, String[]> homeText = new java.util.EnumMap<>(HomeCard.class);

	/** The card pressed on, and whether it is being dragged (it moved more than a few pixels). */
	HomeCard homePress = null;

	boolean homeDrag = false;
	double pressX, pressY;

	/** Where in the card it was grabbed, so it does not jump to the mouse. */
	float grabX, grabY;

	/** Top-left of slot k, relative to the grid. */
	int slotX(int k) { return (k % homeCols) * (homeTileW + GAP); }
	int slotY(int k) { return (k / homeCols) * (HOME_TILE_H + GAP); }
	/** The laid-out Home grid item, or null. */
	Item homeItem() {
		for (Item it : s.items) if (it.kind() == Kind.HOME) return it;
		return null;
	}

	/** The slot the dragged card would land in, from the mouse. */
	int dropSlot(Item it, double mx, double my, int n) {
		// The dragged card's centre, in grid coordinates.
		double cx = mx - grabX - (s.contentX0() + it.x()) + homeTileW / 2.0, cy = my - grabY - (s.contentY0() - s.scroll + it.y()) + HOME_TILE_H / 2.0;
		return HomeLayout.slotAt(cx, cy, homeCols, homeTileW, HOME_TILE_H, GAP, n);
	}

	/** The tile under a point (by card), or null; {@code close} set when on its remove cross. */
	HomeCard homeAt(Item it, Row.Home hm, double mx, double my, boolean[] close) {
		int ax = s.contentX0() + it.x(), ay = s.contentY0() - s.scroll + it.y();
		for (int k = 0; k < hm.tiles().size(); k++) {
			int x = ax + slotX(k), y = ay + slotY(k);
			if (in(mx, my, x, y, x + homeTileW, y + HOME_TILE_H)) {
				if (close != null) close[0] = in(mx, my, x + homeTileW - 17, y + 3, x + homeTileW - 3, y + 17);
				return hm.tiles().get(k).card();
			}
		}
		return null;
	}

	void drawHome(GuiGraphicsExtractor g, Row.Home hm, int ax, int y, int mx, int my) {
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
		boolean inContent = in(mx, my, s.contentX0(), s.contentY0(), s.contentX1(), s.contentY1());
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
			if (hover && t.source() != null) s.tipSource = t.source();
		}
		if (held != null) {
			float fx = mx - grabX, fy = my - grabY;
			Paint.shadow(g, fx, fy, fx + homeTileW, fy + HOME_TILE_H, Theme.CARD_RADIUS, 8, Theme.SHADOW);
			drawTile(g, held, Math.round(fx), Math.round(fy), true, false, true);
		}
	}

	void drawTile(GuiGraphicsExtractor g, Row.Tile t, int x, int y, boolean hover, boolean overClose, boolean lifted) {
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
			Motion.Count cnt = s.counts.get(key);
			if (cnt == null) s.counts.put(key, cnt = new Motion.Count(value, now - s.pageShownAt < Motion.SHORT_MS, now));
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
}
