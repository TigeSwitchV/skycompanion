package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.DashboardScreen;
import dev.tige.coaltracker.gui.HomeCard;
import dev.tige.coaltracker.gui.HomePages;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Row;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Size;
import dev.tige.coaltracker.gui.Ui.Weight;
import dev.tige.coaltracker.hud.HudEditScreen;
import dev.tige.coaltracker.server.ServerStats;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The SkyCompanion pause menu (3.92.0): the game's buttons in one rounded panel, plus Dashboard
 * and HUD editor, with this session's numbers on the right, buffs and the next event on the left
 * and the FPS / ping / TPS pills on top. The game's own pause screen underneath does every action.
 */
public class SkyPauseScreen extends PauseScreen {
	static final int SIDE = 128, GAP = 4, ROW = MenuSkin.BUTTON_H, PAD = 10;

	private final Map<AbstractWidget, MenuSkin.Style> styles = new IdentityHashMap<>();
	private Button dashboard, hudEditor;
	private int laidOut = -1;
	private MenuLayout.Box panel, left, right;
	private long cardsAt;
	private Row.Tile[] leftTiles = new Row.Tile[0], rightTiles = new Row.Tile[0];
	private String title = "";
	private final String[] pills = new String[4];
	private final int[] pillColours = new int[4];

	public SkyPauseScreen() {
		super(true);
	}

	@Override
	protected void init() {
		super.init();
		dashboard = addRenderableWidget(Button.builder(Component.literal("Dashboard"),
				b -> minecraft.gui.setScreen(new DashboardScreen().returningTo(this))).build());
		hudEditor = addRenderableWidget(Button.builder(Component.literal("HUD editor"),
				b -> minecraft.gui.setScreen(new HudEditScreen(Mod.cfg).returningTo(this))).build());
		title = getTitle().getString();
		cardsAt = 0;
		layout();
	}

	private void layout() {
		AbstractWidget back = null, advancements = null, stats = null, options = null, mpOptions = null, disconnect = null;
		List<AbstractWidget> extras = new ArrayList<>(), icons = new ArrayList<>();
		for (GuiEventListener l : children()) {
			if (!(l instanceof AbstractWidget w) || w == dashboard || w == hudEditor) continue;
			if (w instanceof StringWidget) {
				w.visible = false; // the title is drawn in the panel header
				continue;
			}
			String key = MenuSkin.key(w);
			if (MenuSkin.icon(w)) icons.add(w);
			else if ("menu.returnToGame".equals(key)) back = w;
			else if ("gui.advancements".equals(key)) advancements = w;
			else if ("gui.stats".equals(key)) stats = w;
			else if ("menu.options".equals(key)) options = w;
			else if ("menu.multiplayerOptions.button".equals(key)) mpOptions = w;
			else if ("menu.disconnect".equals(key) || "menu.returnToMenu".equals(key)) disconnect = w;
			else if (w.visible) extras.add(w);
		}
		List<List<AbstractWidget>> rows = new ArrayList<>();
		if (back != null) {
			rows.add(List.of(back));
			styles.put(back, MenuSkin.Style.PRIMARY);
		}
		rows.add(List.of(dashboard, hudEditor));
		pair(rows, advancements, stats);
		// Other buttons (server links, other mods): half-width ones in pairs, the rest one per row.
		AbstractWidget half = null;
		for (AbstractWidget w : extras) {
			if (w.getWidth() <= 100) {
				if (half == null) half = w;
				else {
					rows.add(List.of(half, w));
					half = null;
				}
			} else rows.add(List.of(w));
		}
		if (half != null) rows.add(List.of(half));
		pair(rows, options, mpOptions);
		if (disconnect != null) {
			rows.add(List.of(disconnect));
			styles.put(disconnect, MenuSkin.Style.DANGER);
		}

		int w = 172;
		int ph = PAD + 18 + rows.size() * (ROW + GAP) - GAP + (icons.isEmpty() ? 0 : GAP + 4 + ROW) + PAD;
		int px = width / 2 - w / 2 - PAD, py = Math.max(24, (height - ph) / 2);
		panel = new MenuLayout.Box(px, py, w + 2 * PAD, ph);
		int y = py + PAD + 18;
		for (List<AbstractWidget> row : rows) {
			List<MenuLayout.Box> cells = MenuLayout.row(px + PAD, y, w, ROW, row.size(), GAP);
			for (int i = 0; i < row.size(); i++) row.get(i).setRectangle(cells.get(i).w(), ROW, cells.get(i).x(), y);
			y += ROW + GAP;
		}
		if (!icons.isEmpty()) {
			int x = MenuLayout.centred(width / 2, icons.size(), 20, GAP);
			for (AbstractWidget i : icons) {
				i.setPosition(x, y + 4);
				x += i.getWidth() + GAP;
			}
		}
		boolean sides = MenuLayout.sidesFit(width, panel.w(), SIDE, 6);
		left = sides ? new MenuLayout.Box(px - 14 - SIDE, py, SIDE, 0) : null;
		right = sides ? new MenuLayout.Box(panel.right() + 14, py, SIDE, 0) : null;
		laidOut = children().size();
	}

	private static void pair(List<List<AbstractWidget>> rows, AbstractWidget a, AbstractWidget b) {
		if (a != null && b != null) rows.add(List.of(a, b));
		else if (a != null) rows.add(List.of(a));
		else if (b != null) rows.add(List.of(b));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
		if (children().size() != laidOut) layout();
		refresh();
		drawPills(g);
		MenuSkin.card(g, panel.x(), panel.y(), panel.right(), panel.bottom());
		Paint.logo(g, panel.x() + PAD, panel.y() + PAD, 12, Theme.ACCENT);
		Ui.text(g, title, panel.x() + PAD + 17, panel.y() + PAD + 2, Theme.TEXT, Weight.BOLD);
		if (left != null && leftTiles.length > 0) drawTiles(g, left, "BUFFS & EVENTS", leftTiles, Theme.GOOD);
		if (right != null && rightTiles.length > 0) drawTiles(g, right, "THIS SESSION", rightTiles, Theme.ACCENT);
		MenuSkin.widgets(g, children(), styles, mx, my, a);
		if (rendersNowPlayingToast()) NowPlayingToast.extractToast(g, font);
	}

	/** Card values and pills, rebuilt once a second. */
	private void refresh() {
		long now = System.currentTimeMillis();
		if (now - cardsAt < 1000) return;
		cardsAt = now;
		boolean skyblock = Mod.LOCATION.onSkyblock() || HomePages.homePreview;
		leftTiles = skyblock ? tiles(now, HomeCard.COOKIE, HomeCard.NEXT_EVENT, HomeCard.GOAL) : new Row.Tile[0];
		boolean tracking = HomePages.homePreview || Mod.sessions != null && Mod.TRACKER.session.activeMs > 0;
		rightTiles = tracking ? tiles(now, HomeCard.COINS_HOUR, HomeCard.SESSION) : new Row.Tile[0];
		boolean server = !minecraft.hasSingleplayerServer() || HomePages.homePreview;
		if (server) {
			int fps = ServerStats.fps(), ping = ServerStats.ping();
			double tps = ServerStats.tps();
			pills[0] = "FPS " + fps;
			pills[1] = "Ping " + (ping > 0 ? ping + " ms" : "?");
			pills[2] = "TPS " + ServerStats.tpsText(tps);
			long day = ServerStats.day();
			pills[3] = day > 0 ? "Lobby day " + day : null;
			pillColours[0] = tone(ServerStats.fpsTone(fps));
			pillColours[1] = tone(ServerStats.pingTone(ping));
			pillColours[2] = tone(ServerStats.tpsTone(tps));
			pillColours[3] = Theme.TEXT;
		} else java.util.Arrays.fill(pills, null);
	}

	private static int tone(ServerStats.Tone t) {
		return switch (t) {
			case GOOD -> Theme.GOOD;
			case WARN -> Theme.WARN;
			case BAD -> Theme.BAD;
			default -> Theme.TEXT;
		};
	}

	private static Row.Tile[] tiles(long now, HomeCard... cards) {
		List<Row.Tile> out = new ArrayList<>();
		for (HomeCard c : cards) {
			try {
				out.add(HomePages.tileFor(c, now));
			} catch (RuntimeException e) {
				// a card that cannot be worked out right now is left out
			}
		}
		return out.toArray(new Row.Tile[0]);
	}

	private void drawPills(GuiGraphicsExtractor g) {
		int n = 0, total = 0;
		for (String p : pills) if (p != null) {
			total += Ui.width(p, Weight.SEMIBOLD, Size.SMALL) + 14;
			n++;
		}
		if (n == 0) return;
		float x = width / 2f - (total + (n - 1) * 4) / 2f;
		for (int i = 0; i < pills.length; i++) {
			if (pills[i] == null) continue;
			float w = Ui.width(pills[i], Weight.SEMIBOLD, Size.SMALL) + 14;
			Paint.panel(g, x, 6, x + w, 18, 6, Theme.alpha(Theme.PANEL, 0xE6), Theme.BORDER);
			Ui.text(g, pills[i], x + 7, 9, pillColours[i], Weight.SEMIBOLD, Size.SMALL);
			x += w + 4;
		}
	}

	private static void drawTiles(GuiGraphicsExtractor g, MenuLayout.Box at, String heading, Row.Tile[] tiles, int dot) {
		int h = 20 + tiles.length * 32 + (tiles[0].spark() != null && tiles[0].spark().length > 1 ? 22 : 0);
		MenuSkin.card(g, at.x(), at.y(), at.right(), at.y() + h);
		float x = at.x() + 8, y = at.y() + 7;
		MenuSkin.heading(g, heading, x, y, dot);
		y += 13;
		int w = at.w() - 16;
		for (int i = 0; i < tiles.length; i++) {
			Row.Tile t = tiles[i];
			Ui.text(g, Ui.fit(t.card().title, Weight.REGULAR, Size.SMALL, w), x, y, Theme.MUTED, Weight.REGULAR, Size.SMALL);
			Ui.text(g, Ui.fit(t.value(), Weight.BOLD, w), x, y + 8, t.color(), Weight.BOLD);
			Ui.text(g, Ui.fit(t.sub(), Weight.REGULAR, Size.SMALL, w), x, y + 19, Theme.MUTED, Weight.REGULAR, Size.SMALL);
			y += 32;
			if (i == 0 && t.spark() != null && t.spark().length > 1) {
				Paint.sparkline(g, x, y - 2, x + w, y + 16, t.spark(), Theme.ACCENT, false);
				y += 22;
			}
		}
	}
}
