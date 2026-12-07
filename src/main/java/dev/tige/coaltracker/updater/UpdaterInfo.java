package dev.tige.coaltracker.updater;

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
import java.util.ArrayList;
import java.util.List;

/**
 * The mod's side of the SkyCompanion Loader (auto-update, Tige 2026-12-05): reads the loader's
 * config/coaltracker/updater/state.json and edits updater.json for /skycompanion update. The loader
 * is a separate jar with its own copy of the file format; keep the keys in step with its UpdaterFiles.
 * The token is never printed: only its last 4 characters. Pure (no Minecraft classes), tested.
 */
public final class UpdaterInfo {
	private UpdaterInfo() {}

	public static final String SETTINGS = "updater.json";
	public static final String STATE = "state.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	public static Path dir(Path gameDir) {
		return gameDir.resolve("config").resolve("coaltracker").resolve("updater");
	}

	/** Chat lines for /skycompanion update. */
	public static List<String> status(Path dir, String runningVersion, long now) {
		List<String> out = new ArrayList<>();
		JsonObject st = read(dir.resolve(STATE)), s = read(dir.resolve(SETTINGS));
		if (!Files.exists(dir.resolve(STATE))) {
			out.add("SkyCompanion Loader is not installed: this copy (" + runningVersion + ") came from the mods folder and does not update itself.");
			return out;
		}
		String from = str(st, "loadedFrom");
		out.add("Running " + runningVersion + (from.equals("loader") ? ", loaded by the SkyCompanion Loader." : from.equals("mods") ? ", from the mods folder." : "."));
		long at = num(st, "lastCheck");
		String when = at <= 0 ? "never" : ago(now - at);
		out.add("Last check (" + when + "): " + (str(st, "lastResult").isEmpty() ? "-" : str(st, "lastResult")));
		boolean on = !s.has("enabled") || bool(s, "enabled");
		String pin = str(s, "pin");
		out.add("Updates " + (on ? "on" : "off") + (pin.isEmpty() ? ", newest build." : ", pinned to " + pin + ".")
				+ (str(st, "previous").isEmpty() ? "" : " Previous build: " + str(st, "previous") + "."));
		String token = str(s, "token").trim();
		if (!token.isEmpty()) out.add("GitHub token set (ends ..." + token.substring(Math.max(0, token.length() - 4)) + "); not needed since the repo is public.");
		// Crash guard (loader 1.2.0, RT3): a build that never reached the title screen was given up.
		String bad = str(st, "badVersion");
		if (!bad.isEmpty() && !bad.equals(clean(runningVersion))) {
			long rb = num(st, "rolledBackAt");
			out.add("Crash guard: " + bad + " didn't start" + (rb > 0 ? " (" + ago(now - rb) + ")" : "") + ", so the previous build was used. "
					+ bad + " is skipped until a newer build; /skycompanion update pin " + bad + " tries it again.");
		}
		if (!str(st, "injectBrokenFor").isEmpty())
			out.add("Fallback mode: this Fabric Loader needs one restart per update.");
		return out;
	}

	public static String setEnabled(Path dir, boolean on) throws IOException {
		JsonObject s = read(dir.resolve(SETTINGS));
		s.addProperty("enabled", on);
		write(dir.resolve(SETTINGS), s);
		return on ? "Updates on: the newest build loads when you start the game." : "Updates off: the game keeps using " + current(dir) + ".";
	}

	public static String pin(Path dir, String version) throws IOException {
		JsonObject s = read(dir.resolve(SETTINGS));
		String v = clean(version);
		s.addProperty("pin", v);
		write(dir.resolve(SETTINGS), s);
		return v.isEmpty() ? "Unpinned: the newest build loads next start." : "Pinned to " + v + ": it loads next start.";
	}

	/** Pins the build before the current one. */
	public static String rollback(Path dir) throws IOException {
		String prev = str(read(dir.resolve(STATE)), "previous");
		if (prev.isEmpty()) return "There is no previous build to go back to yet.";
		pin(dir, prev);
		return "Going back to " + prev + " next start (pinned; /skycompanion update unpin to follow the newest again).";
	}

	/** Saves a GitHub token. Only accepts something shaped like a token, so a stray clipboard is not saved. */
	public static String token(Path dir, String clip) throws IOException {
		String t = clip == null ? "" : clip.trim();
		if (!t.matches("(github_pat_|ghp_)[A-Za-z0-9_]{20,}")) return "The clipboard does not hold a GitHub token. Copy the token first, then run this again.";
		JsonObject s = read(dir.resolve(SETTINGS));
		s.addProperty("token", t);
		write(dir.resolve(SETTINGS), s);
		return "Token saved (ends ..." + t.substring(t.length() - 4) + "). It is used next time you start the game.";
	}

	private static String current(Path dir) {
		String c = str(read(dir.resolve(STATE)), "current");
		return c.isEmpty() ? "this build" : c;
	}

	public static String clean(String v) {
		String s = v == null ? "" : v.trim();
		if (s.startsWith("v")) s = s.substring(1);
		int plus = s.indexOf('+');
		return plus >= 0 ? s.substring(0, plus) : s;
	}

	/**
	 * How a version is shown to the player: "4.0.0-beta.1" -> "4.0.0 Beta 1", "3.117.0" stays.
	 * Only the display changes; files, releases and the loader keep the real version (decision BV1).
	 */
	public static String label(String v) {
		String s = clean(v);
		int dash = s.indexOf('-');
		if (dash < 0) return s;
		String pre = s.substring(dash + 1);
		String[] p = pre.split("\\.");
		StringBuilder sb = new StringBuilder(s.substring(0, dash));
		for (String part : p) {
			if (part.isEmpty()) continue;
			sb.append(' ').append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return sb.toString();
	}

	/** True for a pre-release build such as 4.0.0-beta.1. */
	public static boolean isBeta(String v) {
		return clean(v).contains("-");
	}

	static String ago(long ms) {
		long m = Math.max(0, ms) / 60000;
		if (m < 1) return "just now";
		if (m < 60) return m + " min ago";
		if (m < 48 * 60) return (m / 60) + " h ago";
		return (m / 1440) + " days ago";
	}

	static JsonObject read(Path f) {
		try {
			if (Files.isRegularFile(f)) {
				JsonElement e = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
				if (e.isJsonObject()) return e.getAsJsonObject();
			}
		} catch (Exception ignored) {
		}
		return new JsonObject();
	}

	static void write(Path f, JsonObject o) throws IOException {
		Files.createDirectories(f.getParent());
		Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
		Files.writeString(tmp, GSON.toJson(o), StandardCharsets.UTF_8);
		Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}

	private static boolean bool(JsonObject o, String k) {
		try {
			return o.get(k).getAsBoolean();
		} catch (Exception e) {
			return true;
		}
	}

	private static long num(JsonObject o, String k) {
		try {
			return o.get(k).getAsLong();
		} catch (Exception e) {
			return 0;
		}
	}
}
