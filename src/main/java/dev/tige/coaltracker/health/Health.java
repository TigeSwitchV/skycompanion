package dev.tige.coaltracker.health;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.debug.DebugCapture;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Feature health (3.18.0, idea G16): every reader of Hypixel text reports here when it matched real
 * text, threw, or saw text of its kind it could not read. Shown on the Feature Health page and written
 * as a short report by {@code /skycompanion health export}. Purely local; nothing is sent anywhere.
 */
public final class Health {
	private Health() {}

	public static final HealthBook BOOK = new HealthBook();
	private static final long SAVE_EVERY_MS = 60_000;
	private static Path file;
	private static String version = "?";
	private static long lastSaveCheck;
	/** Readers that already logged an exception this run (one log line each). */
	private static final java.util.Set<String> logged = java.util.concurrent.ConcurrentHashMap.newKeySet();

	public static void init(Path dataDir, String modVersion) {
		file = dataDir.resolve("feature-health.json");
		version = modVersion == null ? "?" : modVersion;
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) BOOK.load(Files.readString(file), Readers::known);
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable feature-health.json", e);
			}
		});
	}

	/** The reader matched real Hypixel text. */
	public static void hit(String id) {
		if (BOOK.hit(id, System.currentTimeMillis(), version)) DebugCapture.log("health", "first match: " + id);
	}

	/** The reader threw on this text. Logged once per reader per run. */
	public static void error(String id, Throwable t, String line) {
		BOOK.error(id, System.currentTimeMillis(), t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage()), line);
		if (logged.add(id)) Mod.LOG.warn("Reader " + id + " failed on: " + HealthBook.cut(line), t);
		DebugCapture.log("health", "error in " + id + ": " + t + " | " + HealthBook.cut(line));
	}

	/** Text that looked like this reader's kind but gave nothing. */
	public static void odd(String id, String line) {
		BOOK.odd(id, System.currentTimeMillis(), line);
		DebugCapture.log("health", "unread " + id + ": " + HealthBook.cut(line));
	}

	/** Runs a reader, recording (not throwing) any exception, so one broken reader cannot stop the others. */
	public static void guard(String id, String line, Runnable reader) {
		try {
			reader.run();
		} catch (Throwable t) {
			error(id, t, line);
		}
	}

	/** Same, with the text the reader was looking at worked out only if it fails (an open menu's title, say). */
	public static void guard(String id, java.util.function.Supplier<String> context, Runnable reader) {
		try {
			reader.run();
		} catch (Throwable t) {
			String c;
			try {
				c = context.get();
			} catch (Throwable ignored) {
				c = "?";
			}
			error(id, t, c);
		}
	}

	/** A reader that answers something; {@code fallback} when it fails. */
	public static <T> T guard(String id, String line, java.util.function.Supplier<T> reader, T fallback) {
		try {
			return reader.get();
		} catch (Throwable t) {
			error(id, t, line);
			return fallback;
		}
	}

	// ---- "A reader broke" alert (3.106.0, idea G33) ------------------------------------------------

	private static final java.util.Map<BrokeRule.Watch, Integer> secondsToday = new java.util.EnumMap<>(BrokeRule.Watch.class);
	private static String secondsDay = "";
	private static long lastSecond;
	private static long onSkyblockSince;
	private static String checkedDay = "";
	private static final long CHECK_AFTER_JOIN_MS = 60_000;

	/**
	 * Once a second: counts how long SkyBlock and the current activity ran today (a day counts after
	 * {@link BrokeRule#ACTIVE_SECONDS}), and once a day, a minute after joining SkyBlock, reports newly broken readers.
	 */
	private static void tickBroke(long now, boolean onSkyblock, dev.tige.coaltracker.data.Activity activity,
			java.util.function.Consumer<String> notify) {
		if (now - lastSecond < 1000) return;
		lastSecond = now;
		if (!onSkyblock) {
			onSkyblockSince = 0;
			return;
		}
		String day = BOOK.day(now);
		if (!day.equals(secondsDay)) {
			secondsDay = day;
			secondsToday.clear();
		}
		count(BrokeRule.Watch.SKYBLOCK, day);
		BrokeRule.Watch w = BrokeRule.Watch.of(activity);
		if (w != null) count(w, day);
		if (onSkyblockSince == 0) onSkyblockSince = now;
		if (now - onSkyblockSince >= CHECK_AFTER_JOIN_MS && !day.equals(checkedDay)) {
			checkedDay = day;
			List<BrokeRule.Broken> fresh = BrokeRule.fresh(BOOK, BrokeRule.find(BOOK, day));
			if (fresh.isEmpty()) return;
			for (BrokeRule.Broken b : fresh) BOOK.alerted(b.id(), b.lastMatch());
			DebugCapture.log("health", "readers look broken: " + fresh);
			// Toasts.notify drops it when "Reader stopped working" is off in Settings > Notifications.
			for (String t : BrokeRule.toasts(fresh, Health::shortDate)) notify.accept(t);
		}
	}

	private static void count(BrokeRule.Watch w, String day) {
		int s = secondsToday.merge(w, 1, Integer::sum);
		if (s == BrokeRule.ACTIVE_SECONDS) BOOK.markActive(w.key, day);
	}

	/** Readers that look broken now (for the page and the report). */
	public static List<BrokeRule.Broken> broken() {
		return BrokeRule.find(BOOK, BOOK.day(System.currentTimeMillis()));
	}

	private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MMM d", java.util.Locale.ENGLISH).withZone(ZoneId.systemDefault());

	public static String shortDate(long ms) {
		return ms <= 0 ? "never" : SHORT.format(Instant.ofEpochMilli(ms));
	}

	/** Called on the game tick: broken-reader check once a second, saves at most once a minute when something changed. */
	public static void tick(boolean onSkyblock, dev.tige.coaltracker.data.Activity activity, java.util.function.Consumer<String> notify) {
		long now = System.currentTimeMillis();
		tickBroke(now, onSkyblock, activity, notify);
		if (now - lastSaveCheck < SAVE_EVERY_MS) return;
		lastSaveCheck = now;
		save();
	}

	public static void save() {
		if (file == null || !BOOK.takeDirty()) return;
		String json = BOOK.toJson();
		IoThread.run(() -> {
			try {
				Files.createDirectories(file.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save feature-health.json", e);
			}
		});
	}

	public static void clear() {
		BOOK.clear(System.currentTimeMillis());
		save();
	}

	// ---- rows for the page and the report -----------------------------------------------------

	public enum State { SEEN, NEVER, ERRORS }

	public record Row(Readers.Reader reader, HealthBook.Entry entry, State state) {}

	public static State state(HealthBook.Entry e) {
		if (e.errors > 0) return State.ERRORS;
		return e.seen() ? State.SEEN : State.NEVER;
	}

	public static List<Row> rows() {
		List<Row> out = new ArrayList<>();
		for (Readers.Reader r : Readers.ALL) {
			HealthBook.Entry e = BOOK.get(r.id());
			out.add(new Row(r, e, state(e)));
		}
		return out;
	}

	public static int[] counts(List<Row> rows) {
		int seen = 0, never = 0, errors = 0;
		for (Row r : rows) {
			switch (r.state()) {
				case SEEN -> seen++;
				case NEVER -> never++;
				case ERRORS -> errors++;
			}
		}
		return new int[]{seen, never, errors};
	}

	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

	public static String when(long ms) {
		return ms <= 0 ? "never" : WHEN.format(Instant.ofEpochMilli(ms));
	}

	/** Plain-text report, the same as the page. */
	public static String report(List<Row> rows, String modVersion, long now) {
		int[] c = counts(rows);
		StringBuilder sb = new StringBuilder();
		sb.append("SkyCompanion feature health report\n");
		sb.append("Mod ").append(modVersion).append(", written ").append(when(now));
		long cleared = BOOK.clearedAt();
		sb.append(cleared > 0 ? ", cleared " + when(cleared) : "").append('\n');
		sb.append(c[0]).append(" seen, ").append(c[1]).append(" never seen, ").append(c[2]).append(" with errors\n\n");
		List<BrokeRule.Broken> broken = BrokeRule.find(BOOK, BOOK.day(now));
		if (!broken.isEmpty()) {
			sb.append("== LOOK BROKEN ==\n");
			for (BrokeRule.Broken b : broken) sb.append(b.id()).append(" | ").append(BrokeRule.line(b, Health::shortDate).replaceAll("§.", "")).append('\n');
			sb.append('\n');
		}
		for (State s : new State[]{State.ERRORS, State.NEVER, State.SEEN}) {
			boolean head = false;
			for (Row r : rows) {
				if (r.state() != s) continue;
				if (!head) {
					sb.append(switch (s) {
						case ERRORS -> "== ERRORS ==\n";
						case NEVER -> "== NEVER SEEN ==\n";
						case SEEN -> "== SEEN ==\n";
					});
					head = true;
				}
				HealthBook.Entry e = r.entry();
				sb.append(r.reader().id()).append(" | ").append(r.reader().kind().label).append(": ").append(r.reader().label());
				if (e.seen()) sb.append(" | ").append(e.count).append("x, last ").append(when(e.last)).append(", first ").append(when(e.first)).append(" on ").append(e.version);
				else sb.append(" | how: ").append(r.reader().howTo());
				sb.append(" | feeds: ").append(r.reader().feeds()).append('\n');
				if (e.errors > 0) sb.append("    ").append(e.errors).append(e.errors == 1 ? " error, last " : " errors, last ").append(when(e.lastErrorAt)).append(": ").append(e.lastError)
						.append("\n    on: ").append(e.lastErrorLine).append('\n');
				if (e.odd > 0) sb.append("    ").append(e.odd).append(" unread, last ").append(when(e.lastOddAt)).append(": ").append(e.lastOddLine).append('\n');
			}
			if (head) sb.append('\n');
		}
		return sb.toString();
	}

	/** Writes the report into coaltracker-debug/ on the IO thread; the callback gets the path or null. */
	public static void export(Path gameDir, java.util.function.Consumer<Path> done) {
		String text = report(rows(), version, System.currentTimeMillis()) + CheckList.report(CheckList.lines()) + TickGuard.report() + Costs.report();
		IoThread.run(() -> {
			try {
				Path dir = gameDir.resolve("coaltracker-debug");
				Files.createDirectories(dir);
				Path out = dir.resolve("feature-health-report.txt");
				Files.writeString(out, text);
				done.accept(out);
			} catch (Exception e) {
				Mod.LOG.warn("Could not write the feature health report", e);
				done.accept(null);
			}
		});
	}

	public static String version() {
		return version;
	}
}
