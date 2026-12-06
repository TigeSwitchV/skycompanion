package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.DashboardScreen;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Weight;
import dev.tige.coaltracker.hud.HudEditScreen;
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
 * The SkyCompanion pause menu (3.92.0): just the game's buttons, plus Dashboard and HUD editor, in
 * SkyCompanion's button style over the game's own blur. No panel, cards or pills (Tige, 2026-12-06).
 * The game's own pause screen underneath does every action.
 */
public class SkyPauseScreen extends PauseScreen {
	static final int GAP = 4, ROW = MenuSkin.BUTTON_H;

	private final Map<AbstractWidget, MenuSkin.Style> styles = new IdentityHashMap<>();
	private Button dashboard, hudEditor;
	private int laidOut = -1, titleY;
	private String title = "";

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

		int w = 180;
		int h = 16 + rows.size() * (ROW + GAP) - GAP + (icons.isEmpty() ? 0 : GAP + 4 + ROW);
		int px = width / 2 - w / 2, py = Math.max(20, (height - h) / 2);
		titleY = py;
		int y = py + 16;
		for (List<AbstractWidget> row : rows) {
			List<MenuLayout.Box> cells = MenuLayout.row(px, y, w, ROW, row.size(), GAP);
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
		float tw = Ui.width(title, Weight.SEMIBOLD) + 15;
		float tx = width / 2f - tw / 2f;
		Paint.logo(g, tx, titleY - 1, 10, Theme.ACCENT);
		Ui.text(g, title, tx + 15, titleY, Theme.TEXT, Weight.SEMIBOLD);
		MenuSkin.widgets(g, children(), styles, mx, my, a);
		if (rendersNowPlayingToast()) NowPlayingToast.extractToast(g, font);
	}
}
