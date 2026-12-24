package dev.tige.coaltracker.menus;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.util.Util;

import java.lang.reflect.Field;

/**
 * Keeps the mouse cursor where it was when one menu follows another (Tige's request of 2026-12-24). The
 * game leaves the cursor alone when a menu directly replaces another, but when the server closes the first
 * one before it opens the next, the game takes the mouse for a moment and puts the cursor back in the
 * middle. This remembers where the cursor was as a menu closes and, when the next one opens right after,
 * puts it back there: only ever the player's own last spot, never a slot or a button. It clicks and sends
 * nothing, and needs no Mixin. Not in dungeon runs, whose terminals are menus too.
 */
public final class CursorKeeper {
	private CursorKeeper() {}

	/** How soon the next menu has to open for the cursor to stay where it was. */
	static final long SWITCH_MS = 2000;

	/** Where the cursor was when a menu closed, in window units, the window's size then, and when that was. */
	record Spot(double x, double y, int width, int height, long closedAt) {}

	/** Where the last menu left the cursor; null until one closes and while a menu is open. */
	private static Spot last;
	private static Field xField, yField;
	private static boolean fieldsFailed = false;

	/** Registered before {@link Menus#init()}, which may swap a freshly opened screen for ours. */
	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof ChatScreen) return; // opens in the middle as always, and does not count as a menu in between
			opened(mc);
			ScreenEvents.remove(screen).register(s -> closed(mc)); // runs before the game takes the mouse
		});
	}

	private static void closed(Minecraft mc) {
		Window win = mc.getWindow();
		last = new Spot(mc.mouseHandler.xpos(), mc.mouseHandler.ypos(), win.getScreenWidth(), win.getScreenHeight(), Util.getMillis());
	}

	private static void opened(Minecraft mc) {
		Spot spot = last;
		last = null; // used once, so resizing the window (which sets an open menu up again) never moves the cursor
		Config cfg = Mod.cfg;
		if (spot == null || cfg == null || !cfg.enabled || !cfg.keepCursor || Mod.DUNGEONS.inDungeon()) return;
		Window win = mc.getWindow();
		MouseHandler mouse = mc.mouseHandler;
		if (!restores(spot, mouse.xpos(), mouse.ypos(), win.getScreenWidth(), win.getScreenHeight(), Util.getMillis())) return;
		InputConstants.grabOrReleaseMouse(win, InputConstants.CURSOR_NORMAL, spot.x(), spot.y());
		tellGame(mouse, spot);
	}

	/**
	 * True when the last menu closed a moment ago and the game has just put the cursor in the middle of the
	 * same window. A cursor that is anywhere else was not moved by the game and is left alone.
	 */
	static boolean restores(Spot spot, double x, double y, int width, int height, long now) {
		return now - spot.closedAt() <= SWITCH_MS
				&& x == width / 2 && y == height / 2 // the same whole-number middle the game uses
				&& spot.width() == width && spot.height() == height
				&& spot.x() >= 0 && spot.x() < width && spot.y() >= 0 && spot.y() < height;
	}

	/**
	 * The game only hears about the new position with the next mouse event. Until then it would show the
	 * tooltip, and take a quick click, in the middle, so its own two position fields are set as well. If a
	 * game update renames them, the cursor still goes back and the game catches up with the next event.
	 */
	private static void tellGame(MouseHandler mouse, Spot spot) {
		if (fieldsFailed) return;
		try {
			if (yField == null) {
				xField = MouseHandler.class.getDeclaredField("xpos");
				yField = MouseHandler.class.getDeclaredField("ypos");
				xField.setAccessible(true);
				yField.setAccessible(true);
			}
			xField.setDouble(mouse, spot.x());
			yField.setDouble(mouse, spot.y());
		} catch (ReflectiveOperationException | RuntimeException e) {
			fieldsFailed = true;
			Mod.LOG.warn("Cursor position fields not found; the cursor may show in the middle for one frame", e);
		}
	}
}
