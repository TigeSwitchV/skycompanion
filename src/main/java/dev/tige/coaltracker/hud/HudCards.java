package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.core.TextUtil;

import dev.tige.coaltracker.gui.DashboardScreen;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Size;
import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * Draws HUD elements as rounded cards (3.0.0, the default HUD style; Classic keeps the 2.x text).
 * The same code measures a card (with no graphics) and draws it, so the size the HUD editor uses
 * always matches what is drawn.
 */
public final class HudCards {
	private HudCards() {}

	public static final int TRACKER_WIDTH = 150;
	static final int PAD = 7;
	static final float RADIUS = 5f;
	/** V7 icon chip on card titles: its size and the room it takes before the title. */
	static final int ICON_BOX = 11, ICON_SPACE = 14;

	// ---- simple cards --------------------------------------------------------------------------

	/** Turns an element's text lines into a card: the first line is the title. */
	public static CardModel.Simple simple(List<String> lines) {
		return simple(lines, null);
	}

	/** V7 (3.47.0): {@code icon} is the item id drawn on a chip before the title, or null for none. */
	public static CardModel.Simple simple(List<String> lines, String icon) {
		return simple(lines, icon, null);
	}

	/** V28 (3.107.0): {@code spark} (per-hour values, at least two) adds a line under the text; null or shorter: none. */
	public static CardModel.Simple simple(List<String> lines, String icon, double[] spark) {
		// Audit U5: every card title in the same colour, like the tracker card; " · extra" parts are drawn muted.
		String title = TextUtil.strip(lines.get(0)).trim();
		List<CardModel.Line> body = new java.util.ArrayList<>();
		for (int i = 1; i < lines.size(); i++) body.add(line(lines.get(i)));
		int w = titleWidth(title);
		for (CardModel.Line l : body) w = Math.max(w, l.bar() ? 80 : l.label() != null
				? Ui.width(l.label(), Weight.REGULAR) + LABEL_GAP + Ui.width(l.text(), Weight.SEMIBOLD) : Ui.width(l.text(), Weight.REGULAR));
		if (icon != null) w = Math.max(w, titleWidth(title) + ICON_SPACE);
		w += 2 * PAD;
		int h = simpleHeight(body.size());
		boolean line = spark != null && spark.length >= 2;
		if (line) {
			w = Math.max(w, 2 * PAD + 80);
			h += SPARK_H;
		}
		return new CardModel.Simple(title, body, w, h, icon, line ? spark : null);
	}

	/** V28: height a simple card's sparkline adds (20 px line + gap), like the Tracker card's graph. */
	static final int SPARK_H = 24;

	static int simpleHeight(int lines) {
		return PAD + 9 + (lines > 0 ? 4 + lines * 10 : 0) + PAD - 2;
	}

	/** A line made only of "|" marks in two colours (the cooldown bar) becomes a real progress bar. */
	static CardModel.Line line(String s) {
		String plain = s.replaceAll("§.", "");
		if (!plain.isEmpty() && plain.chars().allMatch(c -> c == '|')) {
			int split = s.indexOf("§8");
			String first = split < 0 ? s : s.substring(0, split);
			int done = first.replaceAll("§.", "").length();
			return new CardModel.Line("", true, done / (double) plain.length(), Theme.GOOD);
		}
		// "Label: value" with a short label: the label is drawn muted on the left and the value on the right.
		int colon = plain.indexOf(": ");
		if (colon > 0 && colon <= 22 && colon < plain.length() - 2) {
			int at = rawIndex(s, colon);
			if (at > 0) {
				String label = plain.substring(0, colon).trim();
				String value = s.substring(at + 2).trim();
				if (!label.isEmpty() && !TextUtil.strip(value).isEmpty()) return new CardModel.Line(value, false, 0, 0, label);
			}
		}
		return new CardModel.Line(s, false, 0, 0);
	}

	static final int LABEL_GAP = 10;

	/** Index in {@code s} (with § codes) of the character at {@code plainIndex} once the codes are removed; -1 if none. */
	static int rawIndex(String s, int plainIndex) {
		int p = 0;
		for (int i = 0; i < s.length(); i++) {
			if (s.charAt(i) == '§' && i + 1 < s.length()) {
				i++;
				continue;
			}
			if (p == plainIndex) return i;
			p++;
		}
		return -1;
	}

	private static int titleWidth(String title) {
		int dot = title.indexOf(" · ");
		if (dot < 0) return Ui.width(title, Weight.SEMIBOLD);
		return Ui.width(title.substring(0, dot), Weight.SEMIBOLD) + Ui.width(title.substring(dot), Weight.REGULAR);
	}

	public static void drawSimple(GuiGraphicsExtractor g, CardModel.Simple c, boolean dim) {
		int w = c.width(), h = c.height();
		Paint.box(g, 0, 0, w, h, RADIUS, cardFill(dim));
		Paint.outline(g, 0, 0, w, h, RADIUS, cardBorder());
		int text = dim ? 0x99FFFFFF : 0xFFFFFFFF;
		int tx = PAD;
		if (c.icon() != null) {
			dev.tige.coaltracker.gui.Icons.chip(g, c.icon(), PAD - 1, PAD - 2, ICON_BOX, Theme.ACCENT_SOFT);
			tx += ICON_SPACE;
		}
		int dot = c.title().indexOf(" · ");
		if (dot < 0) Ui.text(g, c.title(), tx, PAD, text, Weight.SEMIBOLD);
		else {
			String head = c.title().substring(0, dot);
			Ui.text(g, head, tx, PAD, text, Weight.SEMIBOLD);
			Ui.text(g, c.title().substring(dot), tx + Ui.width(head, Weight.SEMIBOLD), PAD, dim ? Theme.alpha(Theme.MUTED, 0x99) : Theme.MUTED, Weight.REGULAR);
		}
		if (c.lines().isEmpty()) return;
		int y = PAD + 11;
		g.fill(PAD, y, w - PAD, y + 1, Theme.HUD_LINE);
		y += 3;
		for (CardModel.Line l : c.lines()) {
			if (l.bar()) {
				Paint.box(g, PAD, y + 3, w - PAD, y + 6, 1.5f, Theme.TRACK);
				float end = PAD + (w - 2 * PAD) * (float) l.fraction();
				if (end > PAD + 1) Paint.box(g, PAD, y + 3, end, y + 6, 1.5f, l.color());
			} else if (l.label() != null) {
				Ui.text(g, l.label(), PAD, y, dim ? Theme.alpha(Theme.MUTED, 0x99) : Theme.MUTED, Weight.REGULAR);
				Ui.right(g, l.text(), w - PAD, y, text, Weight.SEMIBOLD);
			} else {
				Ui.text(g, l.text(), PAD, y, text, Weight.REGULAR);
			}
			y += 10;
		}
		if (c.spark() != null) Paint.sparkline(g, PAD, y + 2, w - PAD, y + 2 + SPARK_H - 4, c.spark(), Theme.ACCENT, false);
	}

	// ---- the Spotify card (3.22.0) -------------------------------------------------------------

	public static void drawMusic(GuiGraphicsExtractor g, CardModel.Music c, boolean dim) {
		int w = c.width(), h = c.height();
		int pad = dev.tige.coaltracker.spotify.SpotifyHud.PAD, cover = dev.tige.coaltracker.spotify.SpotifyHud.COVER;
		int green = dev.tige.coaltracker.spotify.SpotifyHud.GREEN;
		Paint.box(g, 0, 0, w, h, RADIUS, cardFill(dim));
		Paint.outline(g, 0, 0, w, h, RADIUS, cardBorder());
		int cy = (h - cover) / 2;
		net.minecraft.resources.Identifier tex = dev.tige.coaltracker.spotify.SpotifyCover.texture(c.coverUrl());
		if (tex != null) {
			int size = dev.tige.coaltracker.spotify.SpotifyCover.SIZE;
			g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, pad, cy, 0, 0, cover, cover, size, size, size, size, dim ? 0x99FFFFFF : 0xFFFFFFFF);
		} else {
			Paint.box(g, pad, cy, pad + cover, cy + cover, 3f, Theme.TRACK);
			Ui.centered(g, "♪", pad + cover / 2f, cy + cover / 2f - 4, Theme.MUTED, Weight.SEMIBOLD);
		}
		int x = pad + cover + 6, right = w - pad;
		int text = dim ? 0x99FFFFFF : Theme.TEXT;
		Ui.text(g, c.title(), x, pad + 1, text, Weight.SEMIBOLD);
		Ui.text(g, c.artist(), x, pad + 12, Theme.MUTED, Weight.REGULAR);
		// Play / pause state in the top right corner
		int ix = right - 6, iy = pad + 1;
		if (c.playing()) {
			for (int r = 0; r < 7; r++) {
				int len = Math.min(r, 6 - r) + 1;
				g.fill(ix, iy + r, ix + len, iy + r + 1, green);
			}
		} else {
			g.fill(ix, iy, ix + 2, iy + 7, Theme.MUTED);
			g.fill(ix + 4, iy, ix + 6, iy + 7, Theme.MUTED);
		}
		// Time and bar
		int timeW = Ui.width(c.time(), Weight.SEMIBOLD, Size.SMALL);
		int by = h - pad - 6;
		Ui.right(g, c.time(), right, by - 1, Theme.MUTED, Weight.SEMIBOLD, Size.SMALL);
		float barEnd = right - timeW - 5;
		Paint.box(g, x, by, barEnd, by + 3, 1.5f, Theme.TRACK);
		dev.tige.coaltracker.spotify.NowPlaying np = dev.tige.coaltracker.spotify.Spotify.current();
		double f = np == null ? 0.37 : np.fractionAt(System.currentTimeMillis());
		float end = x + (barEnd - x) * (float) f;
		if (end > x + 1) Paint.box(g, x, by, end, by + 3, 1.5f, c.playing() ? green : Theme.MUTED);
	}

	// ---- the Server card (3.60.0) --------------------------------------------------------------

	public static void drawPills(GuiGraphicsExtractor g, CardModel.Pills c, boolean dim) {
		int w = c.width(), h = c.height();
		float r = h / 2f;
		Paint.box(g, 0, 0, w, h, r, cardFill(dim));
		Paint.outline(g, 0, 0, w, h, r, cardBorder());
		int text = dim ? 0x99FFFFFF : Theme.TEXT;
		int ty = (h - 8) / 2;
		float x = dev.tige.coaltracker.server.ServerHud.PAD;
		int dot = dev.tige.coaltracker.server.ServerHud.DOT;
		for (int i = 0; i < c.pills().size(); i++) {
			CardModel.Pill p = c.pills().get(i);
			if (i > 0) {
				x += dev.tige.coaltracker.server.ServerHud.DIVIDER_GAP;
				g.fill(Math.round(x), 4, Math.round(x) + 1, h - 4, Theme.HUD_LINE);
				x += 1 + dev.tige.coaltracker.server.ServerHud.DIVIDER_GAP;
			}
			Paint.circle(g, x + dot / 2f, h / 2f, dot / 2f, dim ? Theme.alpha(p.color(), 0x99) : p.color());
			x += dot + dev.tige.coaltracker.server.ServerHud.DOT_GAP;
			Ui.text(g, p.label(), x, ty, Theme.MUTED, Weight.SEMIBOLD);
			x += Ui.width(p.label(), Weight.SEMIBOLD) + dev.tige.coaltracker.server.ServerHud.LABEL_GAP;
			Ui.text(g, p.value(), x, ty, text, Weight.SEMIBOLD);
			x += Ui.width(p.value(), Weight.SEMIBOLD);
		}
	}

	/** The 3.0.0 card look is 85 % opaque; the HUD opacity setting scales the background and border from there. */
	static final int DEFAULT_OPACITY = 85;

	/** HUD background opacity setting as a 0..1 factor of full opacity. */
	static float opacity() {
		int pct = dev.tige.coaltracker.core.Mod.cfg == null ? DEFAULT_OPACITY : dev.tige.coaltracker.core.Mod.cfg.hudOpacity;
		return Math.max(0, Math.min(100, pct)) / 100f;
	}

	/** Alpha 0..255 for a part whose alpha is {@code designed} at the default opacity. */
	public static int scaledAlpha(int designed, float opacity) {
		return Math.max(0, Math.min(255, Math.round(designed * opacity * 100f / DEFAULT_OPACITY)));
	}

	static int cardFill(boolean dim) {
		float o = opacity();
		// Hidden cards in the HUD editor stay fainter than shown ones
		int a = dim ? Math.round(Math.round(255 * o) * 0x70 / (float) 0xD9) : Math.round(255 * o);
		return Theme.alpha(Theme.HUD_CARD, Math.max(0, Math.min(255, a)));
	}

	static int cardBorder() {
		return Theme.alpha(Theme.HUD_BORDER, scaledAlpha(Theme.HUD_BORDER >>> 24, opacity()));
	}

	/** Background of the classic (2.x) text HUD: 50 % black at the default setting. */
	public static int classicFill(boolean visible) {
		return scaledAlpha(visible ? 0x80 : 0x40, opacity()) << 24;
	}

	/** Space between two stat columns; the divider line sits in its middle. */
	static final int STAT_GAP = 8;

	/**
	 * Text room for each column of the stat row (COAL/HR, HARD STONE/HR, TIME ...), so that no label or value
	 * runs into the next column. {@code need} is each column's widest text, {@code inner} the row width.
	 * Equal columns when everything fits in them (the original look); otherwise each column gets its own
	 * width plus an equal share of what is left; if even that is too wide, the widest columns are capped.
	 */
	static int[] statColumns(int[] need, int inner, int gap) {
		int n = need.length;
		int[] room = new int[n];
		if (n == 0) return room;
		int text = inner - gap * (n - 1);
		int equal = text / n;
		boolean fits = true;
		for (int v : need) if (v > equal) fits = false;
		if (fits) {
			java.util.Arrays.fill(room, equal);
			return room;
		}
		int sum = 0;
		for (int v : need) sum += v;
		if (sum <= text) {
			int spare = text - sum;
			for (int i = 0; i < n; i++) room[i] = need[i] + spare / n + (i < spare % n ? 1 : 0);
			return room;
		}
		// Too wide even at content size: cap the widest columns at one level so the total fits.
		int[] sorted = need.clone();
		java.util.Arrays.sort(sorted);
		int cap = 0, used = 0;
		for (int k = 0; k < n; k++) {
			int left = n - k;
			int c = (text - used) / left;
			if (sorted[k] >= c) { cap = Math.max(0, c); break; }
			used += sorted[k];
			cap = sorted[k];
		}
		for (int i = 0; i < n; i++) room[i] = Math.min(need[i], cap);
		return room;
	}

	private static int statNeed(String label, String value) {
		return Math.max(Ui.width(label, Weight.SEMIBOLD, Size.SMALL), Ui.width(value, Weight.SEMIBOLD));
	}

	// ---- the tracker card ----------------------------------------------------------------------

	/** Height of a tracker card, measured by laying it out without drawing. */
	public static int trackerHeight(CardModel.Tracker c) {
		return tracker(null, c, false);
	}

	public static void drawTracker(GuiGraphicsExtractor g, CardModel.Tracker c, boolean dim) {
		tracker(g, c, dim);
	}

	private static void small(GuiGraphicsExtractor g, String s, float x, float y, int color) {
		Ui.text(g, s, x, y, color, Weight.SEMIBOLD, Size.SMALL);
	}

	private static void smallRight(GuiGraphicsExtractor g, String s, float right, float y, int color) {
		Ui.right(g, s, right, y, color, Weight.SEMIBOLD, Size.SMALL);
	}

	/** Coins/hr headline per card (by its "where · Session/Lifetime" line), for the V5 flash. */
	private static final java.util.Map<String, dev.tige.coaltracker.gui.Motion.Count> RATES = new java.util.HashMap<>();

	/**
	 * V5 (3.46.0): the coins/hr number flashes green when it goes up and red when it drops, fading
	 * back over a second. Only the colour changes, so no text is built while drawing. Paused in Low-FPS mode (PF6).
	 */
	static int rateColor(CardModel.Tracker c) {
		if (!dev.tige.coaltracker.gui.Motion.on() || dev.tige.coaltracker.health.LowFps.on()) return Theme.TEXT;
		long now = dev.tige.coaltracker.gui.Motion.now();
		var count = RATES.get(c.sub());
		if (count == null) {
			if (RATES.size() > 16) RATES.clear();
			RATES.put(c.sub(), new dev.tige.coaltracker.gui.Motion.Count(c.rate(), false, now));
			return Theme.TEXT;
		}
		count.set(c.rate(), now);
		return count.flash(Theme.TEXT, now, Theme.GOOD, Theme.BAD);
	}

	/** Lays the card out from the top; draws when {@code g} is not null. Returns the height. */
	private static int tracker(GuiGraphicsExtractor g, CardModel.Tracker c, boolean dim) {
		int w = c.width(), right = w - PAD;
		boolean draw = g != null;
		if (draw) {
			Paint.box(g, 0, 0, w, c.height(), RADIUS + 1, cardFill(dim));
			Paint.outline(g, 0, 0, w, c.height(), RADIUS + 1, cardBorder());
		}
		int y = PAD;
		// Title, where and what, and the status pill
		if (draw) {
			int tx = PAD;
			if (dev.tige.coaltracker.gui.Icons.on()) {
				dev.tige.coaltracker.gui.Icons.chip(g, dev.tige.coaltracker.gui.Icons.forTitle(c.title(), "coal_ore"), PAD - 1, y - 2, ICON_BOX, Theme.ACCENT_SOFT);
				tx += ICON_SPACE;
			}
			Ui.text(g, c.title(), tx, y, Theme.TEXT, Weight.SEMIBOLD);
			int pw = Ui.width(c.status(), Weight.SEMIBOLD) + 16;
			DashboardScreen.pill(g, right - pw, y - 1, c.status(), c.statusColor());
			Ui.text(g, c.sub(), PAD, y + 11, Theme.MUTED, Weight.REGULAR, Size.SMALL);
		}
		y += 23;

		// Headline: coins per hour and the total
		if (draw) {
			small(g, "COINS / HOUR", PAD, y, Theme.MUTED);
			smallRight(g, "TOTAL", right, y, Theme.MUTED);
			Ui.text(g, c.rate(), PAD, y + 9, rateColor(c), Weight.BOLD, Size.LARGE);
			String total = c.total();
			Ui.right(g, total, right, y + 12, Theme.ACCENT, Weight.SEMIBOLD, Size.MEDIUM);
		}
		y += 29;
		if (!c.trend().isEmpty()) {
			if (draw) Ui.text(g, c.trend(), PAD, y, c.trendColor(), Weight.SEMIBOLD, Size.SMALL);
			y += 9;
		}

		// Graph of coins per hour through the session
		if (c.spark().length >= 2) {
			if (draw) Paint.sparkline(g, PAD, y + 1, right, y + 21, c.spark(), Theme.ACCENT, false);
			y += 24;
		}

		// Stat row
		int n = c.statLabels().size();
		if (n > 0) {
			if (draw) {
				g.fill(0, y, w, y + 1, Theme.HUD_LINE);
				int[] need = new int[n];
				String[] labels = c.statLabels().toArray(new String[0]);
				for (int i = 0; i < n; i++) need[i] = statNeed(labels[i], c.statValues().get(i));
				int[] room = statColumns(need, w - 2 * PAD, STAT_GAP);
				// Row too wide: shorten two-word labels to their last word (HARD STONE/HR -> STONE/HR) and lay out again
				boolean shortened = false;
				for (int i = 0; i < n; i++) if (need[i] > room[i] && labels[i].contains(" ")) {
					labels[i] = labels[i].substring(labels[i].lastIndexOf(' ') + 1);
					need[i] = statNeed(labels[i], c.statValues().get(i));
					shortened = true;
				}
				if (shortened) room = statColumns(need, w - 2 * PAD, STAT_GAP);
				int cx = PAD;
				for (int i = 0; i < n; i++) {
					if (i > 0) g.fill(cx - STAT_GAP / 2, y + 3, cx - STAT_GAP / 2 + 1, y + 22, Theme.HUD_LINE);
					String label = labels[i], value = c.statValues().get(i);
					if (need[i] > room[i]) { // only when the row cannot fit at all: cut rather than overlap
						label = Ui.fit(label, Weight.SEMIBOLD, Size.SMALL, room[i]);
						value = Ui.fit(value, Weight.SEMIBOLD, room[i]);
					}
					small(g, label, cx, y + 4, Theme.MUTED);
					Ui.text(g, value, cx, y + 13, c.statColors().get(i), Weight.SEMIBOLD);
					cx += room[i] + STAT_GAP;
				}
				g.fill(0, y + 25, w, y + 26, Theme.HUD_LINE);
			}
			y += 29;
		}

		// Drops table
		if (!c.drops().isEmpty()) {
			int qtyRight = right - 40;
			if (draw) {
				small(g, "ITEM", PAD, y, Theme.MUTED);
				smallRight(g, "QTY", qtyRight, y, Theme.MUTED);
				smallRight(g, "COINS", right, y, Theme.MUTED);
			}
			y += 8;
			for (CardModel.Drop d : c.drops()) {
				if (draw) {
					Paint.circle(g, PAD + 2.5f, y + 4f, 2.5f, d.color());
					Ui.text(g, d.name(), PAD + 8, y, Theme.TEXT, Weight.REGULAR);
					Ui.right(g, d.qty(), qtyRight, y, Theme.MUTED, Weight.REGULAR);
					Ui.right(g, d.coins(), right, y, Theme.ACCENT, Weight.SEMIBOLD);
				}
				y += 10;
			}
			y += 2;
		}

		// Profit after spending
		if (!c.profit().isEmpty()) {
			if (draw) {
				g.fill(PAD, y, right, y + 1, Theme.HUD_LINE);
				Ui.text(g, c.profitLabel(), PAD, y + 5, Theme.TEXT, Weight.REGULAR);
				Ui.right(g, c.profit(), right, y + 5, Theme.ACCENT, Weight.SEMIBOLD);
			}
			y += 17;
		}

		// Pinned goal
		if (!c.goalLabel().isEmpty()) {
			if (draw) {
				Ui.text(g, c.goalLabel(), PAD, y, Theme.MUTED, Weight.REGULAR, Size.SMALL);
				Ui.right(g, c.goalRight(), right, y, Theme.MUTED, Weight.REGULAR, Size.SMALL);
				if (c.goalFraction() >= 0) {
					Paint.box(g, PAD, y + 10, right, y + 13, 1.5f, Theme.TRACK);
					float end = PAD + (right - PAD) * (float) Math.min(1, c.goalFraction());
					if (end > PAD + 1) Paint.box(g, PAD, y + 10, end, y + 13, 1.5f, Theme.ACCENT);
				}
			}
			y += c.goalFraction() >= 0 ? 17 : 11;
		}

		// Warnings (unresolved stash, stale prices)
		for (String warn : c.warnings()) {
			if (draw) Ui.text(g, warn, PAD, y, Theme.WARN, Weight.REGULAR, Size.SMALL);
			y += 9;
		}

		// Footer (MUTED since V33: the price source is read text, DIM was 2:1 on the card)
		if (draw) {
			small(g, c.footLeft(), PAD, y + 1, Theme.MUTED);
			smallRight(g, c.footRight(), right, y + 1, Theme.MUTED);
		}
		y += 7 + PAD - 1;
		return y;
	}
}
