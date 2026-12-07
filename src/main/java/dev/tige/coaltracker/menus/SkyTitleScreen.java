package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.analytics.RecapLive;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.gui.DashboardScreen;
import dev.tige.coaltracker.gui.HomeCard;
import dev.tige.coaltracker.gui.HomePages;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Row;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Size;
import dev.tige.coaltracker.gui.Ui.Weight;
import dev.tige.coaltracker.storage.SessionStorage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The SkyCompanion title screen (3.92.0, Tige's direction A): crystal backdrop, logo and buttons
 * in the middle, your skin on the left and your last session on the right. Underneath it is the
 * game's own title screen, so every button keeps its action; Realms is hidden.
 */
public class SkyTitleScreen extends TitleScreen {
	static final int SIDE = 124, GAP = 4, ROW = MenuSkin.BUTTON_H;

	private final Map<AbstractWidget, MenuSkin.Style> styles = new IdentityHashMap<>();
	private Button dashboard;
	private PlayerSkinWidget skin;
	private int laidOut = -1;
	private int colX, colW, headerY, sideY;
	private boolean sides;
	private MenuLayout.Box leftCard, rightCard;
	private long cardsAt;
	private String[] lastLines = new String[0];
	private String accountName = "";
	private static final String VERSION = "v" + Ui.versionLabel();

	public SkyTitleScreen() {
		super(false);
	}

	@Override
	protected void init() {
		super.init();
		dashboard = addRenderableWidget(Button.builder(Component.literal("SkyCompanion dashboard"),
				b -> minecraft.gui.setScreen(new DashboardScreen().returningTo(this))).build());
		styles.put(dashboard, MenuSkin.Style.PRIMARY);
		try {
			skin = addRenderableWidget(new PlayerSkinWidget(60, 100, minecraft.getEntityModels(),
					minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), false)));
		} catch (RuntimeException e) {
			skin = null; // no skin preview is better than no title screen
		}
		accountName = minecraft.getUser().getName();
		if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, false);
		cardsAt = 0;
		layout();
	}

	/** Places every widget; run again whenever another mod adds or removes one. */
	private void layout() {
		List<AbstractWidget> top = new ArrayList<>(), bottom = new ArrayList<>(), icons = new ArrayList<>();
		AbstractWidget options = null, quit = null;
		for (GuiEventListener l : children()) {
			if (!(l instanceof AbstractWidget w) || w == skin || w == dashboard || w instanceof PlainTextButton) continue;
			String key = MenuSkin.key(w);
			if ("menu.online".equals(key)) {
				w.visible = false; // Realms: not used for SkyBlock (mockup A)
				continue;
			}
			if (MenuSkin.icon(w)) icons.add(w);
			else if ("menu.singleplayer".equals(key) || "menu.multiplayer".equals(key) || "menu.playdemo".equals(key) || "menu.resetdemo".equals(key)) top.add(w);
			else if ("menu.options".equals(key)) options = w;
			else if ("menu.quit".equals(key)) quit = w;
			else if (w.visible) bottom.add(w);
		}
		if (options != null) bottom.add(0, options);
		if (quit != null) bottom.add(quit);
		top.add(dashboard);

		colW = Math.max(140, Math.min(190, width * 3 / 10));
		colX = width / 2 - colW / 2;
		int[] rows = MenuLayout.split(bottom.size(), 3);
		int header = 62;
		int buttons = top.size() * (ROW + GAP) + 4 + rows.length * (ROW + GAP) + (icons.isEmpty() ? 0 : 4 + ROW);
		int y = Math.max(4, (height - header - buttons) / 2 - 4);
		headerY = y;
		y += header;
		sideY = y - 18;
		for (AbstractWidget w : top) {
			w.setRectangle(colW, ROW, colX, y);
			y += ROW + GAP;
		}
		y += 4;
		int i = 0;
		for (int n : rows) {
			List<MenuLayout.Box> cells = MenuLayout.row(colX, y, colW, ROW, n, GAP);
			for (MenuLayout.Box b : cells) bottom.get(i++).setRectangle(b.w(), b.h(), b.x(), b.y());
			y += ROW + GAP;
		}
		if (!icons.isEmpty()) {
			int x = MenuLayout.centred(width / 2, icons.size(), 20, GAP);
			for (AbstractWidget w : icons) {
				w.setPosition(x, y + 4);
				x += w.getWidth() + GAP;
			}
		}

		sides = MenuLayout.sidesFit(width, colW, SIDE, 8);
		if (sides) {
			int lx = colX - 16 - SIDE, rx = colX + colW + 16;
			int skinH = Math.max(60, Math.min(104, height - sideY - 50));
			leftCard = new MenuLayout.Box(lx, sideY, SIDE, 22 + skinH + 8);
			rightCard = new MenuLayout.Box(rx, sideY, SIDE, 104);
			if (skin != null) {
				skin.visible = true;
				int sw = skinH * 6 / 10;
				skin.setRectangle(sw, skinH - 8, lx + SIDE / 2 - sw / 2, sideY + 26);
			}
		} else if (skin != null) skin.visible = false;
		laidOut = children().size();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
		if (children().size() != laidOut) layout();
		Backdrop.draw(g, width, height);
		if (sides) drawSides(g);
		MenuSkin.widgets(g, children(), styles, mx, my, a);
		// Logo, name and version above the buttons.
		Paint.logo(g, width / 2f - 14, headerY, 28, Theme.ACCENT);
		String name = "SkyCompanion";
		float nameW = Ui.width(name, Weight.BOLD, Size.LARGE);
		Ui.text(g, name, width / 2f - nameW / 2f, headerY + 32, Theme.TEXT, Weight.BOLD, Size.LARGE);
		String version = VERSION;
		Ui.text(g, version, width / 2f - Ui.width(version, Weight.REGULAR, Size.SMALL) / 2f, headerY + 52, Theme.MUTED, Weight.REGULAR, Size.SMALL);
		Ui.text(g, Menus.footer(), 3, height - 9, Theme.MUTED, Weight.REGULAR, Size.SMALL);
	}

	private void drawSides(GuiGraphicsExtractor g) {
		long now = System.currentTimeMillis();
		if (now - cardsAt > 1000) {
			cardsAt = now;
			lastLines = lastSession(now);
		}
		MenuLayout.Box l = leftCard, r = rightCard;
		// Account: name with a green dot, then the skin (drawn by its own widget; drag to turn it).
		MenuSkin.card(g, l.x(), l.y(), l.right(), l.y() + 20);
		Paint.circle(g, l.x() + 9, l.y() + 10, 2, Theme.GOOD);
		Ui.text(g, Ui.fit(accountName, Weight.SEMIBOLD, SIDE - 24), l.x() + 15, l.y() + 6, Theme.TEXT, Weight.SEMIBOLD);
		MenuSkin.card(g, l.x(), l.y() + 24, l.right(), l.bottom());
		Ui.text(g, "Drag to turn", l.x() + SIDE / 2f - Ui.width("Drag to turn", Weight.REGULAR, Size.SMALL) / 2f, l.bottom() - 9, Theme.MUTED, Weight.REGULAR, Size.SMALL);

		MenuSkin.card(g, r.x(), r.y(), r.right(), lastLines.length == 2 ? r.y() + 44 : r.bottom());
		float x = r.x() + 8, y = r.y() + 7;
		MenuSkin.heading(g, "LAST SESSION", x, y, Theme.ACCENT);
		y += 11;
		if (lastLines.length == 2) { // no session yet: a hint
			Ui.text(g, lastLines[0], x, y, Theme.TEXT, Weight.SEMIBOLD);
			Ui.text(g, Ui.fit(lastLines[1], Weight.REGULAR, Size.SMALL, SIDE - 16), x, y + 12, Theme.MUTED, Weight.REGULAR, Size.SMALL);
			return;
		}
		Ui.text(g, Ui.fit(lastLines[0], Weight.SEMIBOLD, SIDE - 16), x, y, Theme.TEXT, Weight.SEMIBOLD);
		y += 13;
		float half = (SIDE - 16) / 2f;
		for (int i = 0; i < 4; i++) {
			float cx = x + (i % 2) * half, cy = y + (i / 2) * 24;
			Ui.text(g, lastLines[1 + i * 2], cx, cy, i == 0 ? Theme.ACCENT : Theme.TEXT, Weight.BOLD);
			Ui.text(g, lastLines[2 + i * 2], cx, cy + 10, Theme.MUTED, Weight.REGULAR, Size.SMALL);
		}
		y += 48;
		g.fill((int) x, (int) y, (int) (r.right() - 8), (int) y + 1, Theme.LINE);
		Ui.text(g, Ui.fit(lastLines[9], Weight.REGULAR, Size.SMALL, SIDE - 16), x, y + 4, Theme.MUTED, Weight.REGULAR, Size.SMALL);
	}

	/**
	 * The right card's text, built once a second: [title, 4 x (value, label), next event], or
	 * [hint, sub] when there is no finished session yet.
	 */
	static String[] lastSession(long now) {
		SessionSummary s = Mod.HISTORY.loaded() ? RecapLive.lastFinished() : null;
		if (s == null) return new String[]{Mod.HISTORY.loaded() ? "No sessions yet" : "Reading sessions...", "Your last session shows here."};
		String what = s.activity().label;
		if (s.activity() == dev.tige.coaltracker.data.Activity.MINING) what += " · " + s.method().label;
		String next = "";
		try {
			Row.Tile t = HomePages.tileFor(HomeCard.NEXT_EVENT, now);
			next = "Next: " + t.value() + " · " + t.sub();
		} catch (RuntimeException e) {
			next = "";
		}
		return new String[]{what,
				TextUtil.fmt(s.coinsPerHour()), "coins / hour",
				TextUtil.time(s.activeMs()), "active time",
				TextUtil.fmt(s.coins()), "coins",
				String.format(Locale.ROOT, "%.0f%%", s.uptime() * 100), "uptime",
				next};
	}
}
