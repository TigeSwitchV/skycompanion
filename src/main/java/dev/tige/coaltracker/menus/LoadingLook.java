package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * What {@code LoadingOverlayMixin} draws (3.92.0): the SkyCompanion logo where the Mojang Studios
 * logo was, a rounded accent progress bar, on the theme's darkest colour. No text: the game may
 * still be loading its fonts while this shows.
 */
public final class LoadingLook {
	private LoadingLook() {}

	public static boolean on() {
		return Menus.on();
	}

	public static int background() {
		return 0xFF000000 | (Theme.NAV & 0xFFFFFF);
	}

	/**
	 * Draws the logo centred where the game's two logo halves would go: the first half starts at
	 * (x, y) and is {@code halfWidth} wide, so the whole logo area is twice that.
	 */
	public static void logo(GuiGraphicsExtractor g, int x, int y, int halfWidth, int height, int colour) {
		int alpha = (colour >>> 24) & 0xFF;
		if (alpha == 0) return;
		float size = height * 1.1f;
		float cx = x + halfWidth;
		Paint.logo(g, cx - size / 2, y + height / 2f - size / 2, size, Theme.alpha(Theme.ACCENT, alpha));
	}

	public static void bar(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float fade, float progress) {
		int alpha = Math.round(Math.max(0, Math.min(1, fade)) * 255);
		if (alpha == 0) return;
		float mid = (y0 + y1) / 2f, h = 2f;
		float w = (x1 - x0) * 0.6f, left = (x0 + x1) / 2f - w / 2;
		Paint.box(g, left, mid - h, left + w, mid + h, h, Theme.alpha(Theme.TRACK, alpha));
		float fill = w * Math.max(0, Math.min(1, progress));
		if (fill >= 2 * h) Paint.box(g, left, mid - h, left + fill, mid + h, h, Theme.alpha(Theme.ACCENT, alpha));
	}
}
