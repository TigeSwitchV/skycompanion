package dev.tige.coaltracker.health;

import dev.tige.coaltracker.core.Mod;
import net.minecraft.client.Minecraft;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Low-FPS mode (idea PF6, 4.0.0-beta.25, Tige's pick of 2026-12-17: "slow what actually costs"). While
 * {@link #on()}: the Will-o'-wisp sphere is drawn with a quarter of its pieces, hitbox outlines reach half as
 * far (special mobs keep their range), HUD text is rebuilt once a second instead of four times, and the
 * coins/hr flash and toast slide pause. Switching rules are in {@link LowFpsRule}. {@code Config.lowFpsMode}
 * (Settings > HUD, on by default) turns it off. Reads the frame rate once a second on the client tick.
 */
public final class LowFps {
	private LowFps() {}

	static final LowFpsRule RULE = new LowFpsRule();
	private static final int EVERY_TICKS = 20;
	private static int countdown = 0;
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

	/** True while the mode is switched on in Settings and the frame rate is low. */
	public static boolean on() {
		var cfg = Mod.cfg;
		return cfg != null && cfg.lowFpsMode && RULE.on();
	}

	/** Client tick: one reading a second. */
	public static void tick(Minecraft mc) {
		if (--countdown > 0) return;
		countdown = EVERY_TICKS;
		if (Mod.cfg == null || !Mod.cfg.lowFpsMode) {
			if (RULE.on()) RULE.reset(System.currentTimeMillis());
			return;
		}
		// Out of a world (loading, lobby swap) the reading says nothing; it only breaks the current run.
		int fps = mc.player == null ? 0 : mc.getFps();
		if (RULE.observe(fps, mc.getFramerateLimitTracker().getFramerateLimit(), System.currentTimeMillis()))
			Mod.LOG.info(RULE.on() ? "Low-FPS mode on (FPS {})" : "Low-FPS mode off (FPS {})", fps);
	}

	/** One line for Feature Health and its report file. */
	public static String status() {
		if (Mod.cfg != null && !Mod.cfg.lowFpsMode) return "switched off in Settings";
		if (RULE.on()) return "on since " + CLOCK.format(Instant.ofEpochMilli(RULE.since())) + " (FPS dropped to " + RULE.fpsAtOn()
				+ "). The sphere, hitbox outlines and HUD numbers are lighter until FPS stays at " + LowFpsRule.BACK_FPS + " or more for 10 s.";
		int n = RULE.times();
		if (n == 0) return "off. FPS has not stayed under " + LowFpsRule.LOW_FPS + " for 10 s since the game started.";
		return "off. It switched on " + (n == 1 ? "once" : n + " times") + " since the game started, last until " + CLOCK.format(Instant.ofEpochMilli(RULE.since())) + ".";
	}
}
