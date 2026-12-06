package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.gui.Baked;
import dev.tige.coaltracker.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * Draws {@link BackdropArt} over the whole screen with one textured piece. The picture is painted
 * once at up to half the window's resolution (at most 960 pixels wide) and repainted only when the
 * window size or the theme changes. Render thread only.
 */
public final class Backdrop {
	private Backdrop() {}

	private static final int MAX_WIDTH = 960;

	public static void draw(GuiGraphicsExtractor g, int width, int height) {
		var win = Minecraft.getInstance().getWindow();
		int pxW = Math.max(16, win.getWidth()), pxH = Math.max(16, win.getHeight());
		int w = Math.min(MAX_WIDTH, Math.max(16, pxW / 2));
		int h = Math.max(9, (int) Math.round(w * (double) pxH / pxW));
		BackdropArt.Colours c = colours();
		String key = "backdrop_" + w + "x" + h + "_" + c.hashCode();
		Baked.Tex t = Baked.chart(key, w, h, (x, y) -> BackdropArt.argb(x, y, w, h, c));
		g.blit(RenderPipelines.GUI_TEXTURED, t.id(), 0, 0, 0, 0, width, height, w, h, t.width(), t.height(), 0xFFFFFFFF);
	}

	/** The theme's colours (Midnight gives the mockup's navy). */
	static BackdropArt.Colours colours() {
		return new BackdropArt.Colours(Theme.PANEL_2, Theme.NAV, Theme.WINDOW, 0xA77BFF, Theme.BLUE);
	}
}
