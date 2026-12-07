package dev.tige.skycompanion.loader;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Crash guard (loader 1.2.0, idea RT3): a build the loader starts is marked in state.json, and marked
 * good once the title screen shows ({@link LoaderClient}). If a start never got there, the next start
 * decides whether to go back to the previous build: at once when a crash report (or a JVM crash file)
 * was written during that start, otherwise after {@code rollbackAfterStarts} failed starts in a row
 * (updater.json, default 2; 0 switches the guard off). The build that failed is skipped by the update
 * check until a newer one is released. Pure logic on JSON and files, tested.
 * <p>state.json keys: {@code launchVersion}, {@code launchStartedAt}, {@code launchReached},
 * {@code launchFailures}, {@code badVersion}, {@code rolledBackAt}. updater.json keys:
 * {@code rollbackAfterStarts}, {@code rollbackOnCrashReport}.
 */
public final class CrashGuard {
	private CrashGuard() {}

	public static final int DEFAULT_STARTS = 2;

	/** What the last start tells us. */
	public enum Verdict { NOTHING, FAILED_WAIT, ROLL_BACK }

	/**
	 * Looks at the last start recorded in state (and counts it as failed if it never reached the title
	 * screen). {@code crashSince} says whether a crash file appeared after it began.
	 */
	public static Verdict judge(JsonObject settings, JsonObject state, String currentVersion, boolean crashSince) {
		String last = UpdaterFiles.str(state, "launchVersion");
		if (last.isEmpty() || !last.equals(currentVersion)) return Verdict.NOTHING;
		if (UpdaterFiles.bool(state, "launchReached", true)) {
			state.addProperty("launchFailures", 0);
			return Verdict.NOTHING;
		}
		int failures = UpdaterFiles.integer(state, "launchFailures", 0) + 1;
		state.addProperty("launchFailures", failures);
		int after = UpdaterFiles.integer(settings, "rollbackAfterStarts", DEFAULT_STARTS);
		if (after <= 0) return Verdict.NOTHING;
		boolean onCrash = UpdaterFiles.bool(settings, "rollbackOnCrashReport", true);
		return failures >= after || (onCrash && crashSince) ? Verdict.ROLL_BACK : Verdict.FAILED_WAIT;
	}

	/** Records that {@code bad} was given up for the previous build. */
	public static void rolledBack(JsonObject state, String bad, long now) {
		state.addProperty("badVersion", bad);
		state.addProperty("rolledBackAt", now);
		state.addProperty("launchFailures", 0);
		state.remove("launchVersion");
	}

	/** The update check skips this version unless the player pinned it on purpose. */
	public static boolean skip(String badVersion, String version, String pin) {
		return pin.isEmpty() && !version.isEmpty() && version.equals(badVersion);
	}

	/** Called right after a build is loaded: this start is not good until the title screen shows. */
	public static void starting(JsonObject state, String version, long now) {
		if (!version.equals(UpdaterFiles.str(state, "launchVersion"))) state.addProperty("launchFailures", 0);
		state.addProperty("launchVersion", version);
		state.addProperty("launchStartedAt", now);
		state.addProperty("launchReached", false);
	}

	/** No guarded start (the copy came from the mods folder, or nothing was loaded). */
	public static void notGuarded(JsonObject state) {
		state.remove("launchVersion");
		state.remove("launchReached");
	}

	/** True when a Minecraft crash report or a JVM crash file was written at or after {@code since}. */
	public static boolean crashSince(Path gameDir, long since) {
		if (since <= 0) return false;
		return newer(gameDir.resolve("crash-reports"), "crash-", ".txt", since) || newer(gameDir, "hs_err_pid", ".log", since);
	}

	private static boolean newer(Path dir, String prefix, String suffix, long since) {
		if (!Files.isDirectory(dir)) return false;
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, prefix + "*" + suffix)) {
			for (Path p : ds) {
				try {
					if (Files.getLastModifiedTime(p).toMillis() >= since) return true;
				} catch (IOException ignored) {
				}
			}
		} catch (IOException ignored) {
		}
		return false;
	}
}
