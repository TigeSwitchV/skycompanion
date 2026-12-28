package dev.tige.coaltracker.kit;

import dev.tige.coaltracker.gui.Motion;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Size;
import dev.tige.coaltracker.gui.Ui.Weight;
import dev.tige.coaltracker.kit.KitLayout.Box;
import dev.tige.coaltracker.kit.KitLayout.Look;
import dev.tige.coaltracker.menus.Backdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The fullscreen kit viewer (4.0.0-beta.48, Tige's pick of layout A on 2026-12-28): the player's character in the
 * middle, a card per armor piece, equipment piece, tool, weapon and the pet around it. Clicking a card makes it grow
 * in place into the item's full tooltip. Shows only the local player's own items; nothing is clicked or sent.
 */
public final class KitScreen extends Screen {
	private static final int REFRESH_TICKS = 10, LINE_H = 10, PAD = 10, HEAD_H = 40, KEY_ESCAPE = 256;
	/** How dark the picture behind the cards is, so headings read on any part of it (V33). */
	public static final int VEIL_ALPHA = 0xD0;

	/** How much of the mouse's distance the character turns by. */
	private static final float FOLLOW = 0.2f;

	private final Screen parent;
	private KitCards.All all;
	private KitLayout layout;
	private int refreshIn;
	/** Muted text straight on the picture, light enough to read on any part of it. */
	private int noteColor = Theme.MUTED;
	private String loadoutText = "", equipmentNote = "", toolsNote = "";
	/** First tool shown in the bottom row when they don't all fit; the wheel moves it. */
	private int toolsFrom;

	/** A card where it stands, its text already cut to fit. */
	private record Placed(KitCards.Card card, Box box, String name, String kind, List<Text> stats, Stats style) {}

	/** How a group of cards shows its stats: beside the icon, or across the card under it when that keeps the text whole. */
	private record Stats(Size size, boolean under) {}

	/** One stat on a card: its value and name, and how far from the left of the stats they start. */
	private record Text(String value, String name, int color, int x, int nameX, int row) {}

	private List<Placed> placed = List.of();

	/** The opened card's id, or null; {@code since} is when it started to grow or shrink. */
	private String open;
	private boolean closing;
	private long since;
	private Box openFrom, openTo;
	private String openName = "", openKind = "";
	private List<FormattedCharSequence> openLines = List.of();
	private int openScroll;

	public KitScreen(Screen parent) {
		super(Component.literal("Your kit"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		refresh();
	}

	@Override
	public void tick() {
		if (--refreshIn <= 0) refresh();
	}

	// ---- data -------------------------------------------------------------------------------------

	private void refresh() {
		refreshIn = REFRESH_TICKS;
		if (minecraft.player == null) return;
		long now = System.currentTimeMillis();
		noteColor = Theme.veiled(Theme.MUTED, VEIL_ALPHA);
		all = KitCards.read(minecraft, now);
		layout = new KitLayout(width, height, all.tools().size() + 1);
		loadoutText = all.loadout().isEmpty() ? "" : Ui.fit(all.loadout(), Weight.SEMIBOLD, Math.max(40, width / 4));
		equipmentNote = all.equipmentAt() == 0 ? "" : "as last seen " + KitCards.ago(all.equipmentAt(), now);

		List<Placed> out = new ArrayList<>();
		List<KitCards.Card> side = new ArrayList<>(all.armor()), row = new ArrayList<>(all.tools());
		side.addAll(all.equipment());
		row.add(all.pet());
		// One text size per group, so neighbouring cards look alike.
		Stats sideStats = stats(side, layout.left.getFirst()), rowStats = stats(row, layout.bottom.getFirst());
		for (int i = 0; i < KitLayout.SIDE; i++) {
			out.add(place(all.armor().get(i), layout.left.get(i), sideStats));
			out.add(place(all.equipment().get(i), layout.right.get(i), sideStats));
		}
		// The pet keeps the last card; the tools share the others.
		int room = layout.bottom.size() - 1, tools = all.tools().size();
		toolsFrom = Math.max(0, Math.min(tools - room, toolsFrom));
		for (int i = 0; i < room; i++) out.add(place(all.tools().get(toolsFrom + i), layout.bottom.get(i), rowStats));
		out.add(place(all.pet(), layout.bottom.getLast(), rowStats));
		toolsNote = tools > room ? "scroll for " + (tools - room) + " more" : "";
		placed = out;

		if (open != null) {
			Placed p = find(open);
			if (p == null || !p.card().opens()) open = null;
			else fillOpen(p);
		}
	}

	private Placed find(String id) {
		for (Placed p : placed) if (p.card().id().equals(id)) return p;
		return null;
	}

	/** Room between a card's edge and its icon, the icon box's size, and where the text starts. */
	private int inset() { return layout.look == Look.FULL ? 8 : layout.look == Look.MEDIUM ? 6 : 4; }

	private int iconBox() { return layout.look == Look.FULL ? 32 : layout.look == Look.MEDIUM ? 24 : 18; }

	private int textX() { return inset() + iconBox() + (layout.look == Look.SMALL ? 4 : 8); }

	private int statRows() {
		return switch (layout.look) { case FULL -> 2; case MEDIUM -> layout.cardH >= 54 ? 2 : 1; case SMALL -> layout.cardH >= 34 ? 2 : 1; };
	}

	/** Normal text on full cards when every card's stats fit whole, beside the icon or else under it; small text otherwise. */
	private Stats stats(List<KitCards.Card> cards, Box b) {
		if (layout.look == Look.FULL) for (boolean under : new boolean[]{false, true}) {
			boolean all = true;
			for (KitCards.Card c : cards) all &= fits(columns(c.stats(), 2 * statRows(), 2, Size.NORMAL), room(b, under));
			if (all) return new Stats(Size.NORMAL, under);
		}
		return new Stats(Size.SMALL, false);
	}

	private int room(Box b, boolean under) {
		return b.w() - (under ? inset() : textX()) - inset();
	}

	private static final int STAT_GAP = 6;

	private static boolean fits(int[] columns, int room) {
		return columns[0] + (columns[1] > 0 ? STAT_GAP + columns[1] : 0) <= room;
	}

	/** How wide each column of stats is with nothing cut. */
	private static int[] columns(List<KitText.Stat> stats, int most, int cols, Size size) {
		int[] w = new int[2];
		for (int i = 0; i < Math.min(most, stats.size()); i++)
			w[i % cols] = Math.max(w[i % cols], Ui.width(stats.get(i).value(), Weight.SEMIBOLD, size) + 3 + Ui.width(stats.get(i).name(), Weight.REGULAR, size));
		return w;
	}

	private Placed place(KitCards.Card c, Box b, Stats style) {
		int room = room(b, false);
		String name = Ui.fit(c.name(), Weight.SEMIBOLD, room);
		String kind = Ui.fit(c.hint().isEmpty() ? c.kind() : c.hint(), Weight.REGULAR, layout.look == Look.FULL ? Size.NORMAL : Size.SMALL, room);
		// Two columns of stats when they fit whole, else one with the first few: a cut stat name says less than no stat.
		Size size = style.size();
		room = room(b, style.under());
		int cols = 2;
		int[] wide = columns(c.stats(), 2 * statRows(), 2, size);
		if (!fits(wide, room)) cols = 1;
		int half = (room + STAT_GAP) / 2, second = half + wide[1] <= room ? Math.max(wide[0] + STAT_GAP, half) : room - wide[1];
		List<Text> stats = new ArrayList<>();
		for (int i = 0; i < Math.min(statRows() * cols, c.stats().size()); i++) {
			KitText.Stat s = c.stats().get(i);
			int x = i % cols == 0 ? 0 : second, nameX = x + Ui.width(s.value(), Weight.SEMIBOLD, size) + 3;
			stats.add(new Text(s.value(), Ui.fit(s.name(), Weight.REGULAR, size, Math.max(8, room - nameX)), s.red() ? Theme.BAD : Theme.GOOD, x, nameX, i / cols));
		}
		return new Placed(c, b, name, kind, stats, style);
	}

	/** The opened card's text and size: the item's whole tooltip as the game builds it, the name moved to the heading. */
	private void fillOpen(Placed p) {
		KitCards.Card c = p.card();
		List<Component> tip = new ArrayList<>(getTooltipFromItem(minecraft, c.stack()));
		if (!tip.isEmpty()) tip.removeFirst();
		if (c.fromMenu()) {
			List<String> plain = new ArrayList<>();
			for (Component l : tip) plain.add(dev.tige.coaltracker.core.TextUtil.strip(l.getString()));
			List<Component> kept = new ArrayList<>();
			for (int i : KitText.keptLines(plain)) kept.add(tip.get(i));
			tip = kept;
		}
		int most = Math.min(width - 2 * Math.min(8, layout.margin), 340) - 2 * PAD, widest = 0;
		openLines = new ArrayList<>();
		for (Component l : tip) {
			List<FormattedCharSequence> parts = font.split(Ui.itemText(l), most);
			if (parts.isEmpty()) openLines.add(FormattedCharSequence.EMPTY);
			for (FormattedCharSequence s : parts) {
				openLines.add(s);
				widest = Math.max(widest, font.width(s));
			}
		}
		openKind = c.kind();
		int head = PAD + 28 + 8, right = 14 + PAD + 6;
		int w = Math.max(widest + 2 * PAD, Math.min(most + 2 * PAD, head + Ui.width(c.name(), Weight.SEMIBOLD) + right));
		openFrom = p.box();
		openTo = layout.grown(p.box(), w, HEAD_H + 6 + openLines.size() * LINE_H + PAD - 2);
		openName = Ui.fit(c.name(), Weight.SEMIBOLD, openTo.w() - head - right);
		openScroll = Math.max(0, Math.min(maxScroll(), openScroll));
	}

	private int bodyH() { return openTo.h() - HEAD_H - 6 - (PAD - 2); }

	private int maxScroll() { return Math.max(0, openLines.size() * LINE_H - bodyH()); }

	private void open(Placed p) {
		open = p.card().id();
		openScroll = 0;
		closing = false;
		since = Motion.now();
		fillOpen(p);
	}

	private void closeCard() {
		if (Motion.on() && open != null && !closing) {
			closing = true;
			since = Motion.now();
		} else open = null;
	}

	// ---- drawing ----------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		Backdrop.draw(g, width, height);
		g.fill(0, 0, width, height, Theme.alpha(Theme.NAV, VEIL_ALPHA));
	}

	private Box closeButton() {
		int s = layout.headerH >= 40 ? 18 : 14, y = (layout.headerH - s) / 2 - 1;
		return new Box(width - layout.margin - s, y, width - layout.margin, y + s);
	}

	private Box openClose() {
		return new Box(openTo.x1() - PAD - 14, openTo.y0() + PAD, openTo.x1() - PAD, openTo.y0() + PAD + 14);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		if (all == null || minecraft.player == null) return;
		KitLayout l = layout;
		boolean covered = open != null;
		drawHeader(g, mx, my, covered);

		Box f = l.figure;
		// The game's inventory character looks at the mouse; on a full screen it would twist round, so it only sees a part of the distance.
		float cx = (f.x0() + f.x1()) / 2f, cy = (f.y0() + f.y1()) / 2f;
		InventoryScreen.extractEntityInInventoryFollowsMouse(g, f.x0(), f.y0(), f.x1(), f.y1(), l.figureSize(), 0.0625F,
				cx + (mx - cx) * FOLLOW, cy + (my - cy) * FOLLOW, minecraft.player);

		heading(g, "Armor", "", l.left.getFirst().x0(), l.sideTitleY);
		heading(g, "Equipment", equipmentNote, l.right.getFirst().x0(), l.sideTitleY);
		heading(g, "Tools, weapons and pet", toolsNote, l.bottom.getFirst().x0(), l.bottomTitleY);
		for (Placed p : placed) drawCard(g, p, !covered && p.card().opens() && p.box().has(mx, my));
		if (covered) drawOpen(g, mx, my);
	}

	private void drawHeader(GuiGraphicsExtractor g, int mx, int my, boolean covered) {
		boolean roomy = layout.headerH >= 40;
		Box x = closeButton();
		int mid = (x.y0() + x.y1()) / 2, logo = roomy ? 16 : 12;
		Paint.logo(g, layout.margin, mid - logo / 2f, logo, Theme.ACCENT);
		int tx = layout.margin + logo + 6;
		Size size = roomy ? Size.MEDIUM : Size.NORMAL;
		Ui.text(g, "Your kit", tx, mid - (roomy ? 6 : 4), Theme.TEXT, Weight.SEMIBOLD, size);
		int right = x.x0() - 6;
		if (!loadoutText.isEmpty()) {
			int nw = Ui.width(loadoutText, Weight.SEMIBOLD), lw = Ui.width("Loadout", Weight.REGULAR), w = nw + lw + 20;
			Paint.panel(g, right - w, x.y0(), right, x.y1(), 4f, Theme.PANEL, Theme.BORDER);
			Ui.text(g, "Loadout", right - w + 8, mid - 4, Theme.MUTED, Weight.REGULAR);
			Ui.text(g, loadoutText, right - 8 - nw, mid - 4, Theme.TEXT, Weight.SEMIBOLD);
			right -= w + 6;
		}
		int hx = tx + Ui.width("Your kit", Weight.SEMIBOLD, size) + 10;
		if (hx + Ui.width(HELP, Weight.REGULAR) < right) Ui.text(g, HELP, hx, mid - 4, noteColor, Weight.REGULAR);
		boolean hover = !covered && x.has(mx, my);
		Paint.panel(g, x.x0(), x.y0(), x.x1(), x.y1(), 4f, hover ? Theme.PANEL_HOVER : Theme.PANEL, Theme.BORDER);
		Paint.cross(g, (x.x0() + x.x1()) / 2f, (x.y0() + x.y1()) / 2f, 3f, hover ? Theme.TEXT : Theme.MUTED);
	}

	private static final String HELP = "Click a card for its full tooltip";

	private void heading(GuiGraphicsExtractor g, String text, String note, int x, int y) {
		Ui.text(g, text, x, y, Theme.TEXT, Weight.SEMIBOLD);
		if (!note.isEmpty()) Ui.text(g, note, x + Ui.width(text, Weight.SEMIBOLD) + 6, y, noteColor, Weight.REGULAR, Size.SMALL);
	}

	private void icon(GuiGraphicsExtractor g, ItemStack st, int x, int y, int box) {
		if (box > 18) Paint.box(g, x, y, x + box, y + box, 4f, Theme.NAV);
		if (st.isEmpty()) return;
		float scale = box >= 28 ? 1.5f : 1f, off = (box - 16 * scale) / 2f;
		g.pose().pushMatrix();
		g.pose().translate(x + off, y + off);
		g.pose().scale(scale, scale);
		g.item(st, 0, 0);
		g.itemDecorations(font, st, 0, 0);
		g.pose().popMatrix();
	}

	private void drawCard(GuiGraphicsExtractor g, Placed p, boolean hover) {
		Box b = p.box();
		KitCards.Card c = p.card();
		Paint.panel(g, b.x0(), b.y0(), b.x1(), b.y1(), Theme.CARD_RADIUS, hover ? Theme.PANEL_HOVER : Theme.PANEL, hover ? Theme.ACCENT : Theme.BORDER);
		Look look = layout.look;
		int in = inset(), tx = b.x0() + textX();
		icon(g, c.stack(), b.x0() + in, b.y0() + in, iconBox());
		Size small = look == Look.FULL ? Size.NORMAL : Size.SMALL;
		int row = p.style().size() == Size.NORMAL ? 12 : 9, y = b.y0() + (look == Look.FULL ? 9 : look == Look.MEDIUM ? 6 : 4);
		Ui.text(g, p.name(), tx, y, c.nameColor(), Weight.SEMIBOLD);
		y += look == Look.FULL ? 13 : 11;
		// A small card has no room for the kind line; its stats say enough. An empty slot always says why.
		if (look != Look.SMALL || !c.opens()) {
			Ui.text(g, p.kind(), tx, y, Theme.MUTED, Weight.REGULAR, small);
			y += look == Look.FULL ? 17 : 11;
		}
		if (p.style().under()) {
			tx = b.x0() + in;
			y = b.y0() + in + iconBox() + 5;
		}
		for (Text s : p.stats()) {
			Ui.text(g, s.value(), tx + s.x(), y + s.row() * row, s.color(), Weight.SEMIBOLD, p.style().size());
			Ui.text(g, s.name(), tx + s.nameX(), y + s.row() * row, Theme.MUTED, Weight.REGULAR, p.style().size());
		}
	}

	/** The opened card, growing out of the small one over the dimmed screen. */
	private void drawOpen(GuiGraphicsExtractor g, int mx, int my) {
		float t = Motion.on() ? Motion.easeOut(Motion.progress(since, Motion.now(), Motion.SHORT_MS)) : 1f;
		if (closing) {
			if (t >= 1f) {
				open = null;
				return;
			}
			t = 1f - t;
		}
		Placed p = find(open);
		if (p == null) return;
		g.nextStratum(); // above the cards' own items and the character, which would otherwise draw through
		g.fill(0, 0, width, height, Theme.alpha(0, Math.round(0x90 * t)));
		Box b = KitLayout.between(openFrom, openTo, t);
		Paint.shadow(g, b.x0(), b.y0(), b.x1(), b.y1(), Theme.CARD_RADIUS, 8, Theme.SHADOW);
		Paint.panel(g, b.x0(), b.y0(), b.x1(), b.y1(), Theme.CARD_RADIUS, Theme.PANEL, Theme.ACCENT);
		g.enableScissor(b.x0() + 1, b.y0() + 1, b.x1() - 1, b.y1() - 1);
		icon(g, p.card().stack(), b.x0() + PAD, b.y0() + 6, 28);
		int tx = b.x0() + PAD + 28 + 8;
		Ui.text(g, openName, tx, b.y0() + 10, p.card().nameColor(), Weight.SEMIBOLD);
		Ui.text(g, openKind, tx, b.y0() + 22, Theme.MUTED, Weight.REGULAR);
		g.fill(b.x0() + 1, b.y0() + HEAD_H, b.x1() - 1, b.y0() + HEAD_H + 1, Theme.LINE);
		if (t >= 1f) {
			Box x = openClose();
			boolean hover = x.has(mx, my);
			Paint.panel(g, x.x0(), x.y0(), x.x1(), x.y1(), 4f, hover ? Theme.PANEL_HOVER : Theme.PANEL_2, Theme.BORDER);
			Paint.cross(g, (x.x0() + x.x1()) / 2f, (x.y0() + x.y1()) / 2f, 2.5f, hover ? Theme.TEXT : Theme.MUTED);
		}
		g.disableScissor();
		int top = b.y0() + HEAD_H + 6, bottom = Math.min(b.y1() - 2, b.y0() + HEAD_H + 6 + bodyH());
		if (bottom > top) {
			g.enableScissor(b.x0() + 1, top, b.x1() - 1, bottom);
			int y = top - openScroll;
			for (FormattedCharSequence s : openLines) {
				if (y + LINE_H > top && y < bottom) g.text(font, s, b.x0() + PAD, y, Theme.TEXT, false);
				y += LINE_H;
			}
			g.disableScissor();
		}
		int max = maxScroll();
		if (max > 0 && t >= 1f) {
			int track = bodyH(), bar = Math.max(12, track * track / (openLines.size() * LINE_H)), by = top + (track - bar) * openScroll / max;
			Paint.box(g, b.x1() - 5, by, b.x1() - 3, by + bar, 1f, Theme.DIM);
		}
	}

	// ---- input ------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.button() != 0 || layout == null) return super.mouseClicked(e, doubleClick);
		if (open != null) {
			// The card on top takes the click: its cross or anywhere outside closes it.
			if (!closing && (!openTo.has(e.x(), e.y()) || openClose().has(e.x(), e.y()))) closeCard();
			return true;
		}
		if (closeButton().has(e.x(), e.y())) {
			onClose();
			return true;
		}
		for (Placed p : placed) if (p.card().opens() && p.box().has(e.x(), e.y())) {
			open(p);
			return true;
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int step = -(int) Math.signum(scrollY);
		if (open != null) openScroll = Math.max(0, Math.min(maxScroll(), openScroll + step * 2 * LINE_H));
		else if (layout != null && y >= layout.bottomTitleY) {
			toolsFrom += step;
			refresh();
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.key() == KEY_ESCAPE && open != null) {
			closeCard();
			return true;
		}
		if (Kit.key != null && Kit.key.matches(e)) {
			onClose();
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Development preview only: opens a card as if it had been clicked. */
	public void previewOpen(String id) {
		refresh();
		Placed p = find(id);
		if (p != null && p.card().opens()) open(p);
	}
}
