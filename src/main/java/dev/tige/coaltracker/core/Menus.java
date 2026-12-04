package dev.tige.coaltracker.core;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The open menu's title without colour codes, worked out once per menu (audit A2, 3.62.0) and shared
 * by every menu reader instead of each one stripping it again.
 */
public final class Menus {
	private Menus() {}

	private static Screen lastScreen;
	private static Component lastTitle;
	private static String lastText = "";

	/** Same as {@code dev.tige.coaltracker.core.Menus.title(screen)}, cached while the screen and its title stay the same. */
	public static synchronized String title(Screen screen) {
		if (screen == null) return "";
		Component t = screen.getTitle();
		if (screen != lastScreen || t != lastTitle) {
			lastScreen = screen;
			lastTitle = t;
			lastText = TextUtil.strip(t.getString());
		}
		return lastText;
	}
}
