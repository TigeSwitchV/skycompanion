package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.gui.DashboardScreen;
import dev.tige.coaltracker.gui.Pages;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Size;
import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The SkyCompanion main Options screen (3.92.0, Tige's pick: only this screen, the ones behind it
 * stay vanilla): the game's category buttons down the left, everyday video settings on the right
 * (the game's own option sliders and switches, so they save and apply exactly as in Video
 * Settings), and a link to SkyCompanion's settings.
 */
public class SkyOptionsScreen extends OptionsScreen {
	static final int NAV_W = 128, GAP = 4, ROW = MenuSkin.BUTTON_H, PAD = 10;
	static final Set<String> CATEGORIES = Set.of("options.skinCustomisation", "options.sounds", "options.video", "options.controls",
			"options.language", "options.chat", "options.resourcepack", "options.accessibility", "options.telemetry",
			"options.credits_and_attribution");

	private final Options gameOptions;
	private final Map<AbstractWidget, MenuSkin.Style> styles = new IdentityHashMap<>();
	private final List<AbstractWidget> quick = new ArrayList<>();
	private Button ours;
	private int laidOut = -1;
	private MenuLayout.Box panel;
	private String heading = "";

	public SkyOptionsScreen(Screen lastScreen, Options options, boolean inWorld) {
		super(lastScreen, options, inWorld);
		this.gameOptions = options;
	}

	@Override
	protected void init() {
		super.init();
		quick.clear();
		// Everyday video settings, as the game's own option widgets.
		quick.add(addRenderableWidget(gameOptions.renderDistance().createButton(gameOptions)));
		quick.add(addRenderableWidget(gameOptions.gamma().createButton(gameOptions)));
		quick.add(addRenderableWidget(gameOptions.framerateLimit().createButton(gameOptions)));
		quick.add(addRenderableWidget(gameOptions.guiScale().createButton(gameOptions)));
		quick.add(addRenderableWidget(gameOptions.cloudStatus().createButton(gameOptions)));
		quick.add(addRenderableWidget(gameOptions.enableVsync().createButton(gameOptions)));
		quick.add(addRenderableWidget(gameOptions.fullscreen().createButton(gameOptions)));
		ours = addRenderableWidget(Button.builder(Component.literal("SkyCompanion settings"),
				b -> minecraft.gui.setScreen(new DashboardScreen(Pages.Page.SETTINGS).returningTo(this))).build());
		styles.put(ours, MenuSkin.Style.NAV_ACCENT);
		heading = getTitle().getString();
		layout();
	}

	@Override
	protected void repositionElements() {
		super.repositionElements();
		laidOut = -1;
	}

	private void layout() {
		List<AbstractWidget> nav = new ArrayList<>(), right = new ArrayList<>();
		AbstractWidget done = null;
		for (GuiEventListener l : children()) {
			if (!(l instanceof AbstractWidget w) || w == ours) continue;
			if (w instanceof StringWidget) {
				w.visible = false;
				continue;
			}
			String key = MenuSkin.key(w);
			if (key != null && CATEGORIES.contains(key)) {
				nav.add(w);
				styles.put(w, MenuSkin.Style.NAV);
			} else if ("gui.done".equals(key)) done = w;
			else if (!quick.contains(w) && w.visible) right.add(w); // FOV, Online / Difficulty, other mods' buttons
		}
		right.addAll(quick);
		nav.add(ours);

		int pw = Math.min(width - 16, 460), ph = Math.min(height - 16, 280);
		panel = new MenuLayout.Box(width / 2 - pw / 2, height / 2 - ph / 2, pw, ph);
		int navRow = Math.max(12, Math.min(18, (ph - 2 * PAD - 22) / Math.max(1, nav.size())));
		int y = panel.y() + PAD + 22;
		for (AbstractWidget w : nav) {
			w.setRectangle(NAV_W - 2 * 6, navRow, panel.x() + 6, y);
			y += navRow;
		}
		int rx = panel.x() + NAV_W + PAD, rw = panel.right() - PAD - rx;
		int rows = (right.size() + 1) / 2;
		int rowH = Math.max(14, Math.min(ROW, (ph - 2 * PAD - 22 - ROW - 8) / Math.max(1, rows) - GAP));
		y = panel.y() + PAD + 22;
		for (int i = 0; i < right.size(); i += 2) {
			int n = Math.min(2, right.size() - i);
			List<MenuLayout.Box> cells = MenuLayout.row(rx, y, rw, rowH, n, GAP);
			for (int k = 0; k < n; k++) right.get(i + k).setRectangle(cells.get(k).w(), rowH, cells.get(k).x(), y);
			y += rowH + GAP;
		}
		if (done != null) {
			done.setRectangle(90, ROW, panel.right() - PAD - 90, panel.bottom() - PAD - ROW);
			styles.put(done, MenuSkin.Style.PRIMARY);
		}
		laidOut = children().size();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float a) {
		if (minecraft.level != null) super.extractBackground(g, mx, my, a); // in a world: the game's blur behind the panel
		else Backdrop.draw(g, width, height);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) {
		if (children().size() != laidOut || panel == null) layout();
		MenuLayout.Box p = panel;
		MenuSkin.card(g, p.x(), p.y(), p.right(), p.bottom());
		Paint.box(g, p.x() + 1, p.y() + 1, p.x() + NAV_W, p.bottom() - 1, 5, Theme.alpha(Theme.NAV, 0xF0));
		g.fill(p.x() + NAV_W, p.y() + 1, p.x() + NAV_W + 1, p.bottom() - 1, Theme.LINE);
		Paint.logo(g, p.x() + PAD, p.y() + PAD - 1, 12, Theme.ACCENT);
		Ui.text(g, heading, p.x() + PAD + 17, p.y() + PAD + 1, Theme.TEXT, Weight.BOLD);
		Ui.text(g, "Quick settings", p.x() + NAV_W + PAD, p.y() + PAD + 2, Theme.MUTED, Weight.SEMIBOLD, Size.SMALL);
		MenuSkin.widgets(g, children(), styles, mx, my, a);
	}
}
