package dev.tige.coaltracker.health;

/**
 * When Low-FPS mode switches on and off (idea PF6, 4.0.0-beta.27, decisions PF6-1 to PF6-7). Pure, no game
 * classes, so it is unit tested. Fed one reading a second: the frame rate and the game's own frame limit.
 *
 * <p>On after the frame rate stays under {@link #LOW_FPS} for {@link #HOLD_MS}; off again after it stays at
 * {@link #BACK_FPS} or more for {@link #HOLD_MS}. The gap between the two stops it flickering around 30.
 * A reading while the game caps its own frames at {@link #MIN_LIMIT} or less (window minimised, AFK, a menu
 * outside a world, or a low limit the player set) says nothing about how heavy the game is, so it neither
 * counts nor keeps a streak going. Neither does an unknown frame rate (0 or less).
 */
public final class LowFpsRule {
	public static final int LOW_FPS = 30;
	public static final int BACK_FPS = 40;
	public static final long HOLD_MS = 10_000;
	/** At this frame limit or under, the game is slowing itself down on purpose. */
	public static final int MIN_LIMIT = 45;

	private boolean on;
	/** When the current run of readings toward a change began, or -1. */
	private long streakStart = -1;
	private long since;
	private int times;
	private int fpsAtOn;

	/** One reading. Returns true when the mode switched on or off. */
	public boolean observe(int fps, int limit, long nowMs) {
		boolean toward = fps > 0 && limit > MIN_LIMIT && (on ? fps >= BACK_FPS : fps < LOW_FPS);
		if (!toward) {
			streakStart = -1;
			return false;
		}
		if (streakStart < 0) {
			streakStart = nowMs;
			return false;
		}
		if (nowMs - streakStart < HOLD_MS) return false;
		on = !on;
		since = nowMs;
		streakStart = -1;
		if (on) {
			times++;
			fpsAtOn = fps;
		}
		return true;
	}

	/** Back to off (the switch was turned off). The count of times stays for Feature Health. */
	public void reset(long nowMs) {
		if (on) since = nowMs;
		on = false;
		streakStart = -1;
	}

	public boolean on() {
		return on;
	}

	/** When it last switched on or off (0: never). */
	public long since() {
		return since;
	}

	/** How many times it switched on since the game started. */
	public int times() {
		return times;
	}

	/** The frame rate that switched it on last. */
	public int fpsAtOn() {
		return fpsAtOn;
	}
}
