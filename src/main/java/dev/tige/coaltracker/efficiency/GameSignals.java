package dev.tige.coaltracker.efficiency;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.phys.HitResult;

/**
 * The only efficiency class that looks at the game. It reads, once per tick: which screen is open,
 * whether the window is focused, where the player is and whether attack is held on a block.
 * Read only: it never sends or changes anything.
 */
public final class GameSignals {
	private GameSignals() {}

	private static Screen lastScreen = null;
	private static ScreenClassifier.Result lastResult = ScreenClassifier.NONE;

	/** Monotonic milliseconds, unaffected by changes to the PC clock. */
	public static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	public static ActivitySignals read(Minecraft mc, long now) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			// The title is read once per screen, not every tick.
			lastScreen = screen;
			if (screen == null) lastResult = ScreenClassifier.NONE;
			else {
				String cls = screen.getClass().getSimpleName();
				if (cls.isEmpty()) cls = screen.getClass().getName();
				String title = null;
				try {
					title = dev.tige.coaltracker.core.Menus.title(screen);
				} catch (Throwable ignored) {
				}
				lastResult = ScreenClassifier.classify(cls, screen instanceof AbstractContainerScreen<?>, title);
			}
		}
		boolean hasPos = mc.player != null;
		boolean attack = mc.player != null && mc.gameMode != null && screen == null
				&& (mc.gameMode.isDestroying() || (mc.options.keyAttack.isDown() && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK));
		boolean paused = Mod.TRACKER.paused || Mod.TRACKER.stopped || !Mod.cfg.enabled;
		return new ActivitySignals(now, Mod.miningNow(), paused, lastResult.kind(), lastResult.label(), mc.isWindowActive(),
				hasPos, hasPos ? mc.player.getX() : 0, hasPos ? mc.player.getY() : 0, hasPos ? mc.player.getZ() : 0,
				attack, Mod.BLOCKS.hookSeen());
	}
}
