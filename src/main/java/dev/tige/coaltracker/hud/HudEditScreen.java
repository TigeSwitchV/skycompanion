package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.config.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Opened with /skycompanion edit. Drag an element to move it (it snaps to edges, the centre and
 * other elements; hold Shift to place freely), drag its corner or scroll to resize, right-click
 * to show or hide, R to reset the one under the mouse. Since 3.51.0 (V22) a line shows which edge
 * or centre it snapped to, and the arrow keys nudge the last clicked element (Shift = 10).
 */
public class HudEditScreen extends Screen {
	private static final int HANDLE = 6;
	private static final int KEY_R = 82;
	private static final int MOD_SHIFT = 1;
	private static final int KEY_RIGHT = 262, KEY_LEFT = 263, KEY_DOWN = 264, KEY_UP = 265;
	/** Snap guide colour: cyan, so it never reads as the gold "dragging" outline (V22). */
	private static final int GUIDE = 0xFF4FD8FF;

	private final Config cfg;
	private HudElement active = null;
	private boolean resizing = false;
	private double grabX, grabY;
	private int mouseX, mouseY;
	/** Last clicked element: the arrow keys move it (V22). */
	private HudElement selected = null;
	/** Guide lines of the current drag, or HudLayout.NO_LINE (V22). */
	private int lineX = HudLayout.NO_LINE, lineY = HudLayout.NO_LINE;

	/** Where closing goes: the SkyCompanion pause menu that opened it (3.92.0); null closes to the game as before. */
	private net.minecraft.client.gui.screens.Screen back;

	public HudEditScreen returningTo(net.minecraft.client.gui.screens.Screen screen) {
		back = screen;
		return this;
	}

	public HudEditScreen(Config cfg) {
		super(Component.literal("Arrange SkyCompanion HUD"));
		this.cfg = cfg;
	}

	/** The "Copy from" row is open (3.34.0). */
	private boolean copyOpen = false;

	@Override
	protected void init() {
		// Opens on the layout that is live now (3.34.0); kept when the window is resized
		if (HudManager.editLayout == null) HudManager.editLayout = cfg.hudPerActivity ? HudManager.liveLayout() : HudLayouts.ANYWHERE;
		HudManager.rebuild(Minecraft.getInstance());
		if (cfg.hudPerActivity) {
			String cur = HudManager.editLayout;
			addRenderableWidget(Button.builder(Component.literal("Layout: " + HudLayouts.label(cur) + " >"), b -> {
				int i = HudLayouts.KEYS.indexOf(HudManager.editLayout);
				HudManager.editLayout = HudLayouts.KEYS.get((i + 1) % HudLayouts.KEYS.size());
				copyOpen = false;
				cfg.save();
				refresh();
			}).bounds(width / 2 - 102, 6, 120, 20).build());
			addRenderableWidget(Button.builder(Component.literal(copyOpen ? "Cancel copy" : "Copy from..."), b -> {
				copyOpen = !copyOpen;
				refresh();
			}).bounds(width / 2 + 22, 6, 80, 20).build());
			if (copyOpen) {
				int n = HudLayouts.KEYS.size() - 1, x = width / 2 - (n * 82 - 2) / 2;
				for (String key : HudLayouts.KEYS) {
					if (key.equals(cur)) continue;
					addRenderableWidget(Button.builder(Component.literal(HudLayouts.label(key)), b -> {
						HudLayouts.copy(cfg, key, HudManager.editLayout);
						copyOpen = false;
						cfg.save();
						refresh();
					}).bounds(x, 30, 80, 20).build());
					x += 82;
				}
			}
		}
		addRenderableWidget(Button.builder(Component.literal("Reset all"), b -> {
			for (HudElement e : HudManager.ELEMENTS) HudManager.reset(e);
			HudManager.rebuild(Minecraft.getInstance());
		}).bounds(width / 2 - 102, height - 26, 100, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
				.bounds(width / 2 + 2, height - 26, 100, 20).build());
	}

	/** Re-creates the buttons (labels change) and the HUD models (another layout shows other cards). */
	private void refresh() {
		clearWidgets();
		init();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// No blur, so the HUD stays visible while you place it.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		HudElement hovered = active != null ? active : at(mouseX, mouseY);
		// Snap guides (V22): two 1-px fills at most, so UI9 holds
		if (active != null && !resizing) {
			if (lineX != HudLayout.NO_LINE) g.fill(lineX, 0, lineX + 1, height, GUIDE);
			if (lineY != HudLayout.NO_LINE) g.fill(0, lineY, width, lineY + 1, GUIDE);
		}
		for (HudElement e : HudManager.ELEMENTS) {
			int[] b = HudManager.box(e);
			boolean visible = HudManager.placement(e).visible;
			int color = e == active ? 0xFFFFD700 : e == selected ? 0xFFFFE680 : e == hovered ? 0xFFFFFFFF : visible ? 0xFFAAAAAA : 0xFF775555;
			int x0 = b[0] - 3, y0 = b[1] - 3, x1 = b[2] + 3, y1 = b[3] + 2;
			g.fill(x0, y0, x1, y0 + 1, color);
			g.fill(x0, y1 - 1, x1, y1, color);
			g.fill(x0, y0, x0 + 1, y1, color);
			g.fill(x1 - 1, y0, x1, y1, color);
			g.fill(x1 - HANDLE, y1 - HANDLE, x1, y1, color);
			if (e == hovered || e == selected || !visible) {
				HudPlacement p = HudManager.placement(e);
				String label = e.title + (visible ? "" : " (hidden)") + " " + Math.round(p.scale * 100) + "%"
						+ (e == active || e == selected ? "  " + p.x + ", " + p.y : "");
				int ly = y0 - font.lineHeight - 1 >= 0 ? y0 - font.lineHeight - 1 : y1 + 2;
				g.text(font, label, x0, ly, color, true);
			}
		}
		String hint = "Drag to move (Shift: no snapping), drag a corner or scroll to resize.";
		String hint2 = "Click one, then arrow keys nudge it (Shift: 10). Right-click shows or hides, R resets one.";
		if (cfg.hudPerActivity) {
			String live = HudManager.liveLayout();
			String which = "Editing the " + HudLayouts.label(HudManager.editLayout) + " layout. Live now: " + HudLayouts.label(live) + ".";
			g.text(font, which, (width - font.width(which)) / 2, height - 64, 0xFFFFD700, true);
		}
		g.text(font, hint, (width - font.width(hint)) / 2, height - 52, 0xFFFFFFFF, true);
		g.text(font, hint2, (width - font.width(hint2)) / 2, height - 40, 0xFFFFFFFF, true);
	}

	/** The topmost element under a point, or null. */
	private HudElement at(double x, double y) {
		for (int i = HudManager.ELEMENTS.size() - 1; i >= 0; i--) {
			HudElement e = HudManager.ELEMENTS.get(i);
			int[] b = HudManager.box(e);
			if (x >= b[0] - 3 && x <= b[2] + 3 && y >= b[1] - 3 && y <= b[3] + 2) return e;
		}
		return null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (super.mouseClicked(e, doubleClick)) return true;
		HudElement hit = at(e.x(), e.y());
		if (hit == null) {
			if (e.button() == 0) selected = null;
			return false;
		}
		HudPlacement p = HudManager.placement(hit);
		if (e.button() == 1) {
			p.visible = !p.visible;
			return true;
		}
		if (e.button() != 0) return false;
		int[] b = HudManager.box(hit);
		active = hit;
		selected = hit;
		lineX = lineY = HudLayout.NO_LINE;
		resizing = e.x() >= b[2] + 3 - HANDLE && e.y() >= b[3] + 2 - HANDLE;
		grabX = e.x() - p.x;
		grabY = e.y() - p.y;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (active == null) return super.mouseDragged(e, dx, dy);
		HudPlacement p = HudManager.placement(active);
		HudModel m = HudManager.model(active);
		if (resizing) {
			if (m.width() > 0) p.scale = HudLayout.clampScale((float) ((e.x() - p.x) / m.width()));
			return true;
		}
		int[] b = HudManager.box(active);
		int w = b[2] - b[0], h = b[3] - b[1];
		int reach = (e.modifiers() & MOD_SHIFT) != 0 ? 0 : HudLayout.SNAP_DISTANCE;
		int others = 0;
		for (HudElement other : HudManager.ELEMENTS) if (other != active && HudManager.placement(other).visible) others++;
		int[] gx = new int[others * 2], gy = new int[others * 2], cx = new int[others], cy = new int[others];
		int i = 0;
		for (HudElement other : HudManager.ELEMENTS) {
			// Hidden elements are not snap targets (V22): a line to an invisible card would confuse
			if (other == active || !HudManager.placement(other).visible) continue;
			int[] ob = HudManager.box(other);
			gx[i * 2] = ob[0]; gx[i * 2 + 1] = ob[2];
			gy[i * 2] = ob[1]; gy[i * 2 + 1] = ob[3];
			cx[i] = (ob[0] + ob[2]) / 2;
			cy[i] = (ob[1] + ob[3]) / 2;
			i++;
		}
		HudLayout.Snap sx = HudLayout.snapGuided((int) Math.round(e.x() - grabX), w, width, gx, cx, reach);
		HudLayout.Snap sy = HudLayout.snapGuided((int) Math.round(e.y() - grabY), h, height, gy, cy, reach);
		lineX = sx.line();
		lineY = sy.line();
		HudManager.moveTo(active, sx.pos(), sy.pos());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (active != null) {
			active = null;
			resizing = false;
			lineX = lineY = HudLayout.NO_LINE;
			cfg.save();
			return true;
		}
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		HudElement hit = at(x, y);
		if (hit == null || scrollY == 0) return super.mouseScrolled(x, y, scrollX, scrollY);
		HudPlacement p = HudManager.placement(hit);
		p.scale = HudLayout.clampScale(p.scale + (scrollY > 0 ? 0.1f : -0.1f));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (selected != null && active == null) {
			int step = (e.modifiers() & MOD_SHIFT) != 0 ? 10 : 1;
			int dx = e.key() == KEY_LEFT ? -step : e.key() == KEY_RIGHT ? step : 0;
			int dy = e.key() == KEY_UP ? -step : e.key() == KEY_DOWN ? step : 0;
			if (dx != 0 || dy != 0) {
				int[] b = HudManager.box(selected);
				HudPlacement p = HudManager.placement(selected);
				HudManager.moveTo(selected, HudLayout.nudge(p.x, dx, b[2] - b[0], width), HudLayout.nudge(p.y, dy, b[3] - b[1], height));
				return true; // saved when the editor closes or the next drag ends
			}
		}
		if (e.key() == KEY_R) {
			HudElement hit = at(mouseX, mouseY);
			if (hit != null) {
				HudManager.reset(hit);
				HudManager.rebuild(Minecraft.getInstance());
				return true;
			}
		}
		return super.keyPressed(e);
	}

	@Override
	public void onClose() {
		cfg.save();
		HudManager.editLayout = null;
		if (back != null) minecraft.gui.setScreen(back);
		else super.onClose();
		HudManager.rebuild(Minecraft.getInstance());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
