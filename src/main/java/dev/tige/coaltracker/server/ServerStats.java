package dev.tige.coaltracker.server;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.ArrayDeque;

/**
 * FPS, ping, TPS and lobby day for the Server card (3.60.0). Everything here is read except one small ping request every 5 s (3.107.0, Tige's choice):
 * FPS is the client's own counter, ping is timed from the server's answers to blocks we break or
 * place (3.107.0), TPS is worked out from the world time the server sends (it arrives about once a second
 * and says how many ticks have passed), and the day is the one F3 shows.
 */
public final class ServerStats {
	private ServerStats() {}

	/** How far back TPS looks; long enough to smooth out frame jitter, short enough to show lag. */
	static final long WINDOW_NANOS = 15_000_000_000L;
	/** Fewer than this many seconds of samples gives no TPS yet. */
	static final double MIN_SPAN_SECONDS = 2.0;
	/** Without a time update for this long, the missing time counts against TPS (the server is stalling). */
	static final double STALL_SECONDS = 2.5;

	private record Sample(long nanos, long gameTime) {}

	private static final ArrayDeque<Sample> SAMPLES = new ArrayDeque<>();
	private static Object level;

	/** Called from ClientLevelMixin when the server's world time is applied (read only). */
	public static synchronized void onServerTime(ClientLevel lvl, long gameTime) {
		onServerTime(lvl, gameTime, System.nanoTime());
	}

	static synchronized void onServerTime(Object lvl, long gameTime, long now) {
		Sample last = SAMPLES.peekLast();
		// A new world, or the clock going back, starts over
		if (lvl != level || (last != null && gameTime < last.gameTime)) {
			SAMPLES.clear();
			level = lvl;
		}
		SAMPLES.addLast(new Sample(now, gameTime));
		while (SAMPLES.size() > 2 && now - SAMPLES.peekFirst().nanos > WINDOW_NANOS) SAMPLES.removeFirst();
	}

	/** Ticks per second from the samples, at most 20, or NaN while there is not enough to tell. */
	public static synchronized double tps() {
		return tps(System.nanoTime());
	}

	static synchronized double tps(long now) {
		if (SAMPLES.size() < 2) return Double.NaN;
		Sample first = SAMPLES.peekFirst(), last = SAMPLES.peekLast();
		double span = (last.nanos - first.nanos) / 1e9;
		if (span < MIN_SPAN_SECONDS) return Double.NaN;
		double sinceLast = (now - last.nanos) / 1e9;
		if (sinceLast > STALL_SECONDS) span = (now - first.nanos) / 1e9;
		double tps = (last.gameTime - first.gameTime) / span;
		return Math.max(0, Math.min(20, tps));
	}

	public static synchronized void clear() {
		SAMPLES.clear();
		level = null;
	}

	public static int fps() {
		return Minecraft.getInstance().getFps();
	}

	/**
	 * Our ping in ms, or -1 before the first answer (3.107.0). Hypixel sets the tab-list latency
	 * at join and does not keep it current, so while the Server card can show, the mod sends the
	 * same small ping request F3's ping graph uses, once every {@link #PING_EVERY_MS} ms (Tige
	 * approved this on 2026-12-06; it is the mod's only packet of its own). The game itself times
	 * the answer into F3's ping log, and the newest entry is read from there.
	 */
	public static int ping() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || !answered) return -1;
		net.minecraft.util.debugchart.LocalSampleLogger log = mc.getDebugOverlay().getPingLogger();
		int n = log.size();
		return n == 0 ? -1 : (int) log.get(n - 1);
	}

	public static final long PING_EVERY_MS = 5000;
	private static long lastPingSent;
	private static Object pingConnection;
	private static boolean answered;

	/** Every client tick; {@code wanted} is true while the Server card is on and can show. */
	public static void tickPing(Minecraft mc, boolean wanted) {
		var conn = mc.getConnection();
		if (conn != pingConnection) { // new server: old values do not count
			pingConnection = conn;
			answered = false;
			lastPingSent = 0;
			mc.getDebugOverlay().getPingLogger().reset();
		}
		if (conn == null) return;
		if (!answered && mc.getDebugOverlay().getPingLogger().size() > 0) answered = true;
		long now = net.minecraft.util.Util.getMillis();
		if (!dueForPing(wanted, lastPingSent, now)) return;
		lastPingSent = now;
		conn.send(new net.minecraft.network.protocol.ping.ServerboundPingRequestPacket(now));
	}

	static boolean dueForPing(boolean wanted, long lastSent, long now) {
		return wanted && (lastSent == 0 || now - lastSent >= PING_EVERY_MS);
	}

	/** The lobby's day as F3 shows it, or -1 outside a world. */
	public static long day() {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel lvl = mc.level;
		if (lvl == null) return -1;
		try {
			var timeline = lvl.registryAccess().get(net.minecraft.world.timeline.Timelines.OVERWORLD_DAY);
			if (timeline.isPresent()) return timeline.get().value().getPeriodCount(lvl.clockManager());
		} catch (RuntimeException ignored) {
			// fall through to the plain clock
		}
		try {
			return lvl.getOverworldClockTime() / 24000L;
		} catch (RuntimeException e) {
			return -1;
		}
	}

	// ---- colours (Tige can change the limits later) --------------------------------------------

	public enum Tone { GOOD, WARN, BAD, NONE }

	public static Tone fpsTone(int fps) {
		if (fps <= 0) return Tone.NONE;
		return fps >= 60 ? Tone.GOOD : fps >= 30 ? Tone.WARN : Tone.BAD;
	}

	public static Tone pingTone(int ms) {
		if (ms < 0) return Tone.NONE;
		return ms < 80 ? Tone.GOOD : ms < 150 ? Tone.WARN : Tone.BAD;
	}

	public static Tone tpsTone(double tps) {
		if (Double.isNaN(tps)) return Tone.NONE;
		return tps >= 19 ? Tone.GOOD : tps >= 15 ? Tone.WARN : Tone.BAD;
	}

	public static String tpsText(double tps) {
		return Double.isNaN(tps) ? "–" : String.format(java.util.Locale.ROOT, "%.2f", tps);
	}
}
