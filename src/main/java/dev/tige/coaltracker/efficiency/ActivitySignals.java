package dev.tige.coaltracker.efficiency;

/**
 * One game tick of facts, read by {@link GameSignals} (the only class that looks at the game).
 *
 * @param now           monotonic time in ms (System.nanoTime based, never jumps with the PC clock)
 * @param inArea        in a tracked mining area (Crystal Hollows by default)
 * @param paused        the tracker is paused or stopped by the player
 * @param screen        kind of screen open
 * @param screenLabel   menu title or a short description, for the timeline
 * @param focused       the game window is in the foreground
 * @param hasPos        x, y, z are valid
 * @param attackOnBlock holding attack while looking at a block (or breaking one)
 * @param hookActive    the read-only block hook has reported block changes, so block breaks can be trusted
 */
public record ActivitySignals(long now, boolean inArea, boolean paused, ScreenKind screen, String screenLabel, boolean focused,
		boolean hasPos, double x, double y, double z, boolean attackOnBlock, boolean hookActive) {}
