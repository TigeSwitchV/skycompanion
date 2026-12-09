package dev.tige.coaltracker.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Save doctor (DS1, 4.0.0-beta.6). At game start, after a staged restore and before any save is
 * loaded, every save file a backup would hold ({@code .json} files under {@code config/coaltracker/},
 * the settings file and {@code coaltracker-lifetime.json}) is read once. A file that is empty or is not
 * valid JSON is moved, never deleted or repaired, to {@code coaltracker-backups/broken/<time>/}, so the
 * save that owns it starts as if it were missing instead of quietly writing an empty file over it.
 *
 * <p>Each finding remembers the newest backup that still has a readable copy of the file. That backup is
 * pinned (never pruned) until the finding is restored or dismissed, so a good copy cannot age out of the
 * seven-day rotation while the player hasn't looked. Files that read fine but hold odd values are left to
 * their own save code. Pure file work, no game classes, so it is unit tested.
 */
public final class SaveDoctor {
	private SaveDoctor() {}

	public static final String BROKEN_DIR = "broken";
	public static final String STATE = "save-doctor.json";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	/**
	 * One broken file. {@code file} is its backup entry name (for example
	 * {@code config/coaltracker/sacks.json}), {@code movedTo} is relative to the backups folder,
	 * {@code goodBackup} is the zip name of the newest backup with a readable copy (null when none).
	 */
	public record Finding(String file, String movedTo, String problem, long at, String goodBackup, long goodBackupAt) {}

	/** What the last start found. {@code findings} are the open ones, from this or earlier starts. */
	public record State(long checkedAt, int checked, long tookMs, int newThisStart, List<Finding> findings) {}

	/** Null when the bytes are a readable save, otherwise a short reason. */
	public static String problem(byte[] bytes) {
		boolean blank = true;
		for (byte b : bytes) {
			if (b != 0 && b != ' ' && b != '\n' && b != '\r' && b != '\t') {
				blank = false;
				break;
			}
		}
		if (blank) return bytes.length == 0 ? "empty file" : "file holds no data";
		return problem(new InputStreamReader(new java.io.ByteArrayInputStream(bytes), StandardCharsets.UTF_8));
	}

	/** Streams through the JSON without building it, so a big file costs little. Lenient, like the saves' own reading. */
	static String problem(Reader r) {
		try (JsonReader in = new JsonReader(r)) {
			in.setStrictness(com.google.gson.Strictness.LENIENT);
			in.skipValue();
			if (in.peek() != JsonToken.END_DOCUMENT) return "extra text after the data";
			return null;
		} catch (Exception e) {
			String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			if (m.length() > 90) m = m.substring(0, 87) + "...";
			return "not valid JSON (" + m + ")";
		}
	}

	/** Every file the doctor checks, as backup entry names mapped to their paths. */
	static List<String[]> targets(BackupCore.Dirs d) throws IOException {
		List<String[]> out = new ArrayList<>();
		Path data = d.data();
		if (Files.isDirectory(data)) {
			List<Path> all;
			try (Stream<Path> s = Files.walk(data)) {
				all = s.filter(Files::isRegularFile).sorted().toList();
			}
			for (Path p : all) {
				String rel = data.relativize(p).toString().replace('\\', '/');
				if (!rel.endsWith(".json") || !BackupCore.included(rel)) continue;
				out.add(new String[]{BackupCore.DATA_PREFIX + rel, p.toString()});
			}
		}
		if (Files.isRegularFile(d.settings())) out.add(new String[]{BackupCore.SETTINGS_ENTRY, d.settings().toString()});
		if (Files.isRegularFile(d.lifetime())) out.add(new String[]{BackupCore.LIFETIME, d.lifetime().toString()});
		return out;
	}

	/**
	 * Checks every save, moves broken ones aside and records them. Call before any save is loaded.
	 * Never throws: a check that fails leaves the files where they are.
	 */
	public static State run(BackupCore.Dirs d, long now, ZoneId zone) {
		Path dir = d.backups();
		long t0 = System.nanoTime();
		List<Finding> open = new ArrayList<>(read(dir).findings());
		int checked = 0, found = 0;
		try {
			List<String[]> all = targets(d);
			List<BackupCore.Entry> backups = null;
			String stamp = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone).format(STAMP);
			for (String[] t : all) {
				Path p = Path.of(t[1]);
				byte[] bytes;
				try {
					bytes = Files.readAllBytes(p);
				} catch (IOException e) {
					continue; // locked or vanished: not ours to judge
				}
				checked++;
				String why = problem(bytes);
				if (why == null) continue;
				String movedRel = BROKEN_DIR + "/" + stamp + "/" + t[0];
				Path moved = dir.resolve(movedRel);
				try {
					Files.createDirectories(moved.getParent());
					Files.move(p, moved, StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException e) {
					continue; // couldn't move it: leave it, the save's own code handles it as before
				}
				if (backups == null) backups = BackupCore.list(dir);
				BackupCore.Entry good = goodCopy(backups, t[0]);
				open.removeIf(f -> f.file().equals(t[0]));
				open.add(new Finding(t[0], movedRel, why, now, good == null ? null : good.name(), good == null ? 0 : good.createdAt()));
				found++;
			}
		} catch (Exception ignored) {
			// A failed walk changes nothing.
		}
		State s = new State(now, checked, (System.nanoTime() - t0) / 1_000_000, found, open);
		try {
			write(dir, s);
		} catch (IOException ignored) {}
		return s;
	}

	/** The newest backup whose copy of this entry is readable, or null. */
	static BackupCore.Entry goodCopy(List<BackupCore.Entry> newestFirst, String entry) {
		for (BackupCore.Entry b : newestFirst) {
			try (ZipFile z = new ZipFile(b.file().toFile())) {
				ZipEntry e = z.getEntry(entry);
				if (e == null) continue;
				byte[] bytes;
				try (InputStream in = z.getInputStream(e)) {
					bytes = in.readAllBytes();
				}
				if (problem(bytes) == null) return b;
			} catch (Exception ignored) {}
		}
		return null;
	}

	/** Backups that hold the last good copy of an open finding. {@link BackupCore#prune} keeps them. */
	public static Set<String> pinned(Path backupsDir) {
		Set<String> out = new HashSet<>();
		for (Finding f : read(backupsDir).findings()) if (f.goodBackup() != null) out.add(f.goodBackup());
		return out;
	}

	/** Forgets findings (after a restore or when the player dismisses them); unpins their backups. */
	public static void resolve(Path backupsDir, Collection<String> files) throws IOException {
		State s = read(backupsDir);
		List<Finding> left = new ArrayList<>(s.findings());
		if (!left.removeIf(f -> files.contains(f.file()))) return;
		write(backupsDir, new State(s.checkedAt(), s.checked(), s.tookMs(), s.newThisStart(), left));
	}

	public static State read(Path backupsDir) {
		try {
			Path f = backupsDir.resolve(STATE);
			if (!Files.exists(f)) return empty();
			JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
			List<Finding> list = new ArrayList<>();
			if (o.has("findings")) {
				for (JsonElement e : o.getAsJsonArray("findings")) {
					Finding x = GSON.fromJson(e, Finding.class);
					if (x != null && x.file() != null) list.add(x);
				}
			}
			return new State(o.has("checkedAt") ? o.get("checkedAt").getAsLong() : 0, o.has("checked") ? o.get("checked").getAsInt() : 0,
					o.has("tookMs") ? o.get("tookMs").getAsLong() : 0, o.has("newThisStart") ? o.get("newThisStart").getAsInt() : 0, list);
		} catch (Exception e) {
			return empty();
		}
	}

	private static State empty() {
		return new State(0, 0, 0, 0, List.of());
	}

	static void write(Path backupsDir, State s) throws IOException {
		Files.createDirectories(backupsDir);
		JsonObject o = new JsonObject();
		o.addProperty("checkedAt", s.checkedAt());
		o.addProperty("checked", s.checked());
		o.addProperty("tookMs", s.tookMs());
		o.addProperty("newThisStart", s.newThisStart());
		JsonArray a = new JsonArray();
		for (Finding f : s.findings()) a.add(GSON.toJsonTree(f));
		o.add("findings", a);
		Path f = backupsDir.resolve(STATE);
		Path tmp = f.resolveSibling(STATE + ".tmp");
		Files.writeString(tmp, GSON.toJson(o));
		Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	/** Short file name for the page, like "sacks.json" or "sessions/2026....json". */
	public static String shortName(String entry) {
		if (entry.startsWith(BackupCore.DATA_PREFIX)) return entry.substring(BackupCore.DATA_PREFIX.length());
		if (entry.equals(BackupCore.SETTINGS_ENTRY)) return BackupCore.SETTINGS + " (settings)";
		if (entry.equals(BackupCore.LIFETIME)) return "lifetime totals";
		return entry;
	}
}
