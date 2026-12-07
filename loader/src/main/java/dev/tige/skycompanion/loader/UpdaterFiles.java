package dev.tige.skycompanion.loader;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * The two files in config/coaltracker/updater/: updater.json (the player's settings; the mod's
 * /skycompanion update command edits it) and state.json (what the loader did; only the loader writes it).
 * Both are read and written as plain JSON objects so unknown fields survive. Pure, tested.
 */
public final class UpdaterFiles {
	private UpdaterFiles() {}

	public static final String SETTINGS = "updater.json";
	public static final String STATE = "state.json";
	public static final String DEFAULT_REPO = "TigeSwitchV/skycompanion";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** updater.json with defaults filled in. */
	public static JsonObject settings(Path dir) {
		JsonObject o = read(dir.resolve(SETTINGS));
		if (!o.has("enabled")) o.addProperty("enabled", true);
		if (!o.has("token")) o.addProperty("token", "");
		if (!o.has("repo")) o.addProperty("repo", DEFAULT_REPO);
		if (!o.has("pin")) o.addProperty("pin", "");
		if (!o.has("maxWaitSeconds")) o.addProperty("maxWaitSeconds", 5);
		// Crash guard (1.2.0): go back a build after this many starts that never reached the title screen
		// (0 = off), or at once when such a start wrote a crash report.
		if (!o.has("rollbackAfterStarts")) o.addProperty("rollbackAfterStarts", CrashGuard.DEFAULT_STARTS);
		if (!o.has("rollbackOnCrashReport")) o.addProperty("rollbackOnCrashReport", true);
		return o;
	}

	public static JsonObject state(Path dir) {
		return read(dir.resolve(STATE));
	}

	public static JsonObject read(Path file) {
		try {
			if (Files.isRegularFile(file)) {
				JsonElement e = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
				if (e.isJsonObject()) return e.getAsJsonObject();
			}
		} catch (Exception ignored) {
			// A broken file is treated as empty; the defaults take over.
		}
		return new JsonObject();
	}

	/** Writes through a temp file so a crash never leaves half a file. */
	public static void write(Path file, JsonObject o) throws IOException {
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	public static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}

	public static boolean bool(JsonObject o, String k, boolean def) {
		JsonElement e = o.get(k);
		try {
			return e == null || e.isJsonNull() ? def : e.getAsBoolean();
		} catch (Exception ex) {
			return def;
		}
	}

	public static long longValue(JsonObject o, String k, long def) {
		JsonElement e = o.get(k);
		try {
			return e == null || e.isJsonNull() ? def : e.getAsLong();
		} catch (Exception ex) {
			return def;
		}
	}

	public static int integer(JsonObject o, String k, int def) {
		JsonElement e = o.get(k);
		try {
			return e == null || e.isJsonNull() ? def : e.getAsInt();
		} catch (Exception ex) {
			return def;
		}
	}
}
