package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.core.Mod;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/**
 * SkyCompanion menus (Tige's pick of 2026-12-06): when the game opens its own title screen, pause
 * menu or main Options screen, the SkyCompanion version opens in its place. Each one is the game's
 * own screen underneath (a subclass), so every button the game or another mod adds is still there
 * and does exactly what it did; only the look and layout change. Cosmetic only: nothing is sent,
 * clicked or changed in the game. {@code Config.customMenus} off gives the vanilla menus back.
 */
public final class Menus {
	private Menus() {}

	public static boolean on() {
		return Mod.cfg != null && Mod.cfg.customMenus;
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> swap(mc, screen));
	}

	/** Replaces a freshly opened vanilla screen by its SkyCompanion version. Only exact vanilla classes are swapped. */
	static void swap(Minecraft mc, Screen screen) {
		if (!on() || mc.gui.screen() != screen) return;
		Screen ours = null;
		if (screen.getClass() == TitleScreen.class) ours = new SkyTitleScreen();
		else if (screen.getClass() == PauseScreen.class && ((PauseScreen) screen).showsPauseMenu()) ours = new SkyPauseScreen();
		else if (screen.getClass() == OptionsScreen.class) {
			OptionsScreen o = (OptionsScreen) screen;
			ours = new SkyOptionsScreen(o.getLastScreen(), mc.options, mc.level != null);
		}
		if (ours != null) mc.gui.setScreen(ours);
	}

	private static String footer;

	/** "SkyCompanion 3.92.0 · Fabric 0.20.1 · Minecraft 26.2", built once. */
	static String footer() {
		if (footer == null) {
			String fabric = FabricLoader.getInstance().getModContainer("fabricloader")
					.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
			footer = "SkyCompanion " + dev.tige.coaltracker.gui.Ui.versionLabel() + " · Fabric " + fabric + " · Minecraft "
					+ SharedConstants.getCurrentVersion().name();
		}
		return footer;
	}
}
