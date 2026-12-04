package dev.tige.coaltracker.efficiency;

/**
 * Thresholds the efficiency tracker uses. All times in milliseconds.
 *
 * @param idleMs          standing still with nothing happening for this long counts as idle
 * @param moveBlocks      moving at least this many blocks within {@link #MOVE_WINDOW_MS} counts as traveling
 * @param burstTimeoutMs  a gap between two blocks longer than this ends a mining burst
 * @param transitionMs    an estimated activity must last this long before the tracker switches to it
 * @param pauseMs         the tracker pauses after this long without mining
 * @param waitingOnLoading loading screens count as waiting (otherwise as other)
 */
public record EfficiencySettings(long idleMs, double moveBlocks, long burstTimeoutMs, long transitionMs, long pauseMs, boolean waitingOnLoading) {
	/** How far back movement is added up to decide whether the player is traveling. */
	public static final long MOVE_WINDOW_MS = 5_000;
	/** Leaving the tracked area only stops the tracker after this long, so a lobby swap does not. */
	public static final long AREA_GRACE_MS = 5_000;
	/** A single tick move longer than this is a teleport (etherwarp, pads): travel time, but not distance. */
	public static final double TELEPORT_BLOCKS = 20;

	public static final EfficiencySettings DEFAULTS = new EfficiencySettings(30_000, 3.0, 5_000, 2_000, 5 * 60_000, true);
}
