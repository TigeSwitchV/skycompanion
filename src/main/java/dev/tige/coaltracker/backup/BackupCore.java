package dev.tige.coaltracker.backup;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Save backups (3.27.0, idea G26, Tige's choices of 2026-11-28: daily zip, last 7 kept, restore applied on
 * the next game start, price caches left out). Pure file logic with no game classes, so it is unit tested.
 *
 * A backup is one zip in {@code config/coaltracker-backups/} holding:
 * {@code config/coaltracker/**} (minus the item repo download and the re-downloadable price caches),
 * {@code config/coaltracker.json}, {@code coaltracker-lifetime.json} and {@code backup-info.json}.
 *
 * Restore never overwrites the lifetime file unless the player ticks its own box (B6).
 */
public final class BackupCore {
	private BackupCore() {}

	public static final String DIR_NAME = "coaltracker-backups";
	public static final String PENDING = "restore-pending.json";
	public static final String STATE = "backup-state.json";
	public static final String RESULT = "restore-result.json";
	public static final String INFO = "backup-info.json";
	public static final String LIFETIME = "coaltracker-lifetime.json";
	public static final String SETTINGS = "coaltracker.json";
	public static final String DATA_PREFIX = "config/coaltracker/";
	public static final String SETTINGS_ENTRY = "config/" + SETTINGS;

	/** Re-downloadable files left out of backups (Tige: prices are easy to get again). */
	public static final Set<String> SKIP_FILES = Set.of("prices.json", "ah-prices.json", "item-index.json", "accessory-catalog.json");
	/** Folders left out: the NEU item repo download (23 MB), exports the player wrote out themselves, and the loader's downloaded builds + GitHub token (updater). */
	public static final Set<String> SKIP_DIRS = Set.of("item-repo", "exports", "updater");

	/** Regular (daily, first, manual) backups kept. */
	public static final int KEEP_REGULAR = 7;
	/** Pre-update and pre-restore backups kept, each. */
	public static final int KEEP_SPECIAL = 3;

	public enum Reason {
		DAILY("daily", "Daily"), FIRST("first", "First"), MANUAL("manual", "Manual"),
		UPDATE("update", "Before update"), RESTORE("prerestore", "Before restore"),
		/** Before a settings file import (G32, 3.53.0). Older versions list it as Manual. */
		IMPORT("preimport", "Before import");

		public final String id;
		public final String label;

		Reason(String id, String label) {
			this.id = id;
			this.label = label;
		}

		public boolean regular() {
			return this == DAILY || this == FIRST || this == MANUAL;
		}

		public static Reason of(String id) {
			for (Reason r : values()) if (r.id.equals(id)) return r;
			return null;
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	/** Lifetime totals shown side by side before a restore. */
	public record Lifetime(long coal, long hardStone, double coins, long activeMs) {
		public static Lifetime read(String json) {
			try {
				JsonObject o = JsonParser.parseString(json).getAsJsonObject();
				JsonObject u = o.has("units") ? o.getAsJsonObject("units") : new JsonObject();
				return new Lifetime(u.has("COAL") ? u.get("COAL").getAsLong() : 0, u.has("HARD_STONE") ? u.get("HARD_STONE").getAsLong() : 0,
						o.has("coins") ? o.get("coins").getAsDouble() : 0, o.has("activeMs") ? o.get("activeMs").getAsLong() : 0);
			} catch (Exception e) {
				return null;
			}
		}

		public static Lifetime readFile(Path p) {
			try {
				return Files.exists(p) ? read(Files.readString(p)) : null;
			} catch (IOException e) {
				return null;
			}
		}
	}

	/** One backup on disk. */
	public record Entry(Path file, String name, long createdAt, String version, Reason reason, long bytes, int files, int sessions, Lifetime lifetime) {}

	/** Where the mod's files live. */
	public record Dirs(Path gameDir, Path configDir) {
		public Path data() {
			return configDir.resolve("coaltracker");
		}

		public Path settings() {
			return configDir.resolve(SETTINGS);
		}

		public Path lifetime() {
			return gameDir.resolve(LIFETIME);
		}

		public Path backups() {
			return configDir.resolve(DIR_NAME);
		}
	}

	/** True when this data-folder path (relative, forward slashes) goes in a backup. */
	public static boolean included(String rel) {
		int slash = rel.indexOf('/');
		if (slash > 0 && SKIP_DIRS.contains(rel.substring(0, slash))) return false;
		if (slash < 0 && SKIP_FILES.contains(rel)) return false;
		return !rel.endsWith(".tmp");
	}

	/** Writes a backup zip and returns its path. The zip is written to a temp name first, then moved. */
	public static Path create(Dirs d, String version, Reason reason, long now, ZoneId zone) throws IOException {
		Path dir = d.backups();
		Files.createDirectories(dir);
		String stamp = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone).format(STAMP);
		String safeVersion = version == null ? "unknown" : version.replaceAll("[^0-9A-Za-z.+]", "");
		String base = "skycompanion-" + stamp + "-" + safeVersion + "-" + reason.id;
		Path out = dir.resolve(base + ".zip");
		for (int i = 2; Files.exists(out); i++) out = dir.resolve(base + "-" + i + ".zip");
		Path tmp = out.resolveSibling(out.getFileName() + ".tmp");
		int files = 0, sessions = 0;
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(tmp))) {
			Path data = d.data();
			if (Files.isDirectory(data)) {
				List<Path> all;
				try (Stream<Path> s = Files.walk(data)) {
					all = s.filter(Files::isRegularFile).sorted().toList();
				}
				for (Path p : all) {
					String rel = data.relativize(p).toString().replace('\\', '/');
					if (!included(rel)) continue;
					if (add(zip, DATA_PREFIX + rel, p)) {
						files++;
						if (rel.startsWith("sessions/")) sessions++;
					}
				}
			}
			if (add(zip, SETTINGS_ENTRY, d.settings())) files++;
			Lifetime life = null;
			if (add(zip, LIFETIME, d.lifetime())) {
				files++;
				life = Lifetime.readFile(d.lifetime());
			}
			JsonObject info = new JsonObject();
			info.addProperty("createdAt", now);
			info.addProperty("version", version);
			info.addProperty("reason", reason.id);
			info.addProperty("files", files);
			info.addProperty("sessions", sessions);
			if (life != null) info.add("lifetime", GSON.toJsonTree(life));
			zip.putNextEntry(new ZipEntry(INFO));
			zip.write(GSON.toJson(info).getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		} catch (IOException e) {
			Files.deleteIfExists(tmp);
			throw e;
		}
		Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		return out;
	}

	/** Copies one file into the zip; a file that vanished or is locked is skipped (false). */
	private static boolean add(ZipOutputStream zip, String name, Path p) throws IOException {
		if (!Files.isRegularFile(p)) return false;
		byte[] bytes;
		try {
			bytes = Files.readAllBytes(p);
		} catch (IOException e) {
			return false;
		}
		ZipEntry e = new ZipEntry(name);
		e.setTime(Files.getLastModifiedTime(p).toMillis());
		zip.putNextEntry(e);
		zip.write(bytes);
		zip.closeEntry();
		return true;
	}

	/** Every readable backup, newest first. */
	public static List<Entry> list(Path dir) {
		List<Entry> out = new ArrayList<>();
		if (!Files.isDirectory(dir)) return out;
		try (Stream<Path> s = Files.list(dir)) {
			for (Path p : s.filter(f -> f.getFileName().toString().endsWith(".zip")).toList()) {
				Entry e = read(p);
				if (e != null) out.add(e);
			}
		} catch (IOException ignored) {}
		out.sort(Comparator.comparingLong(Entry::createdAt).reversed().thenComparing(Entry::name, Comparator.reverseOrder()));
		return out;
	}

	/** Reads a backup's info; null when the zip is not one of ours or is damaged. */
	public static Entry read(Path p) {
		try (ZipFile z = new ZipFile(p.toFile())) {
			ZipEntry ie = z.getEntry(INFO);
			if (ie == null) return null;
			JsonObject info;
			try (InputStream in = z.getInputStream(ie)) {
				info = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			}
			Reason r = Reason.of(info.has("reason") ? info.get("reason").getAsString() : "");
			if (r == null) r = Reason.MANUAL;
			Lifetime life = info.has("lifetime") ? GSON.fromJson(info.get("lifetime"), Lifetime.class) : null;
			return new Entry(p, p.getFileName().toString(), info.has("createdAt") ? info.get("createdAt").getAsLong() : Files.getLastModifiedTime(p).toMillis(),
					info.has("version") && !info.get("version").isJsonNull() ? info.get("version").getAsString() : "?", r, Files.size(p),
					info.has("files") ? info.get("files").getAsInt() : 0, info.has("sessions") ? info.get("sessions").getAsInt() : 0, life);
		} catch (Exception e) {
			return null;
		}
	}

	/** Deletes the oldest backups beyond the limits; returns how many were deleted. */
	public static int prune(Path dir) {
		int regular = 0, update = 0, restore = 0, imported = 0, deleted = 0;
		// DS1: a backup holding the last good copy of a file the save doctor found broken is kept.
		Set<String> pinned = SaveDoctor.pinned(dir);
		for (Entry e : list(dir)) {
			if (pinned.contains(e.name())) continue;
			int n = e.reason().regular() ? ++regular : e.reason() == Reason.UPDATE ? ++update : e.reason() == Reason.IMPORT ? ++imported : ++restore;
			int keep = e.reason().regular() ? KEEP_REGULAR : KEEP_SPECIAL;
			if (n > keep) {
				try {
					Files.deleteIfExists(e.file());
					deleted++;
				} catch (IOException ignored) {}
			}
		}
		return deleted;
	}

	/** True when any backup was made on this local date. */
	public static boolean hasBackupOn(List<Entry> entries, LocalDate day, ZoneId zone) {
		for (Entry e : entries) {
			if (LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(e.createdAt()), zone).toLocalDate().equals(day)) return true;
		}
		return false;
	}

	/** The version the mod last started as, from backup-state.json; null on the first run. */
	public static String lastVersion(Path dir) {
		try {
			Path f = dir.resolve(STATE);
			if (!Files.exists(f)) return null;
			JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
			return o.has("lastVersion") ? o.get("lastVersion").getAsString() : null;
		} catch (Exception e) {
			return null;
		}
	}

	public static void writeLastVersion(Path dir, String version) throws IOException {
		Files.createDirectories(dir);
		JsonObject o = new JsonObject();
		o.addProperty("lastVersion", version);
		writeAtomic(dir.resolve(STATE), GSON.toJson(o));
	}

	/** What the startup check should make, if anything. */
	public static Reason startupReason(String lastVersion, String version, List<Entry> entries, LocalDate today, ZoneId zone) {
		if (lastVersion != null && !lastVersion.equals(version)) return Reason.UPDATE;
		if (hasBackupOn(entries, today, zone)) return null;
		return entries.isEmpty() && lastVersion == null ? Reason.FIRST : Reason.DAILY;
	}

	// ---- Restore ---------------------------------------------------------------------------------

	/**
	 * A staged restore. {@code only} (DS1, 4.0.0-beta.6) limits it to these backup entries, for the save
	 * doctor's "restore this file"; null restores the whole backup as before. Older versions ignore
	 * {@code only}; {@code lifetime} is then true only when the lifetime file is in the list.
	 */
	public record Pending(String file, boolean lifetime, long requestedAt, List<String> only) {
		public Pending(String file, boolean lifetime, long requestedAt) {
			this(file, lifetime, requestedAt, null);
		}
	}

	public static void stageRestore(Path dir, Path backup, boolean lifetime, long now) throws IOException {
		stageRestore(dir, backup, lifetime, now, null);
	}

	/** Stages a restore of only these entries of a backup (the save doctor's restore). */
	public static void stageFileRestore(Path dir, Path backup, List<String> entries, long now) throws IOException {
		stageRestore(dir, backup, entries.contains(LIFETIME), now, List.copyOf(entries));
	}

	private static void stageRestore(Path dir, Path backup, boolean lifetime, long now, List<String> only) throws IOException {
		if (read(backup) == null) throw new IOException("Not a readable backup: " + backup.getFileName());
		JsonObject o = new JsonObject();
		o.addProperty("file", backup.getFileName().toString());
		o.addProperty("lifetime", lifetime);
		o.addProperty("requestedAt", now);
		if (only != null) {
			com.google.gson.JsonArray a = new com.google.gson.JsonArray();
			for (String s : only) a.add(s);
			o.add("only", a);
		}
		writeAtomic(dir.resolve(PENDING), GSON.toJson(o));
	}

	public static Pending pending(Path dir) {
		try {
			Path f = dir.resolve(PENDING);
			if (!Files.exists(f)) return null;
			JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
			List<String> only = null;
			if (o.has("only") && o.get("only").isJsonArray()) {
				only = new ArrayList<>();
				for (var e : o.getAsJsonArray("only")) only.add(e.getAsString());
			}
			return new Pending(o.get("file").getAsString(), o.has("lifetime") && o.get("lifetime").getAsBoolean(),
					o.has("requestedAt") ? o.get("requestedAt").getAsLong() : 0, only);
		} catch (Exception e) {
			return null;
		}
	}

	public static void cancelRestore(Path dir) throws IOException {
		Files.deleteIfExists(dir.resolve(PENDING));
	}

	/** The outcome of a restore, shown on the Backups page after the restart. {@code only} echoes a file restore's entries. */
	public record Result(boolean ok, String message, long at, List<String> only) {
		public Result(boolean ok, String message, long at) {
			this(ok, message, at, null);
		}
	}

	/**
	 * Applies a staged restore. Called at the very start of the game, before anything is loaded, so no
	 * running code can write its in-memory state over the restored files. Takes a pre-restore backup of
	 * the current files first. Files in the backup replace the current ones; files made after the backup
	 * (for example newer sessions) are kept. The lifetime file is replaced only when the player ticked it.
	 * Returns null when nothing was staged.
	 */
	public static Result applyPending(Dirs d, String version, long now, ZoneId zone) {
		Path dir = d.backups();
		Path pf = dir.resolve(PENDING);
		if (!Files.exists(pf)) return null;
		Pending p = pending(dir);
		Result r;
		try {
			if (p == null) throw new IOException("the restore request was unreadable");
			Path zipPath = dir.resolve(p.file()).normalize();
			if (!zipPath.getParent().equals(dir.normalize()) || read(zipPath) == null) throw new IOException("backup " + p.file() + " is missing or damaged");
			Path safety = create(d, version, Reason.RESTORE, now, zone);
			int restored = 0;
			boolean lifeDone = false;
			try (ZipFile z = new ZipFile(zipPath.toFile())) {
				// Unpack everything to temp files first, so a damaged zip changes nothing.
				List<Path[]> moves = new ArrayList<>();
				try {
					var en = z.entries();
					while (en.hasMoreElements()) {
						ZipEntry e = en.nextElement();
						if (e.isDirectory()) continue;
						if (p.only() != null && !p.only().contains(e.getName())) continue;
						Path target = target(d, e.getName(), p.lifetime());
						if (target == null) continue;
						Files.createDirectories(target.getParent());
						Path tmp = target.resolveSibling(target.getFileName() + ".restore.tmp");
						try (InputStream in = z.getInputStream(e); OutputStream out = Files.newOutputStream(tmp)) {
							in.transferTo(out);
						}
						moves.add(new Path[]{tmp, target});
					}
				} catch (IOException e) {
					for (Path[] m : moves) Files.deleteIfExists(m[0]);
					throw e;
				}
				for (Path[] m : moves) {
					Files.move(m[0], m[1], StandardCopyOption.REPLACE_EXISTING);
					restored++;
					if (m[1].equals(d.lifetime())) lifeDone = true;
				}
			}
			r = new Result(true, "Restored " + restored + (restored == 1 ? " file" : " files") + " from " + p.file()
					+ (lifeDone ? ", including lifetime totals" : ", lifetime totals left as they were")
					+ ". Your saves from before the restore are in " + safety.getFileName() + ".", now, p.only());
		} catch (Exception e) {
			r = new Result(false, "Restore failed, nothing was changed: " + e.getMessage(), now);
		}
		try {
			Files.deleteIfExists(pf);
			writeAtomic(dir.resolve(RESULT), GSON.toJson(r));
		} catch (IOException ignored) {}
		return r;
	}

	/** Where a zip entry goes back to; null for entries that must not be restored. */
	static Path target(Dirs d, String name, boolean lifetime) {
		if (name.contains("..") || name.startsWith("/") || name.contains("\\")) return null;
		if (name.equals(LIFETIME)) return lifetime ? d.lifetime() : null;
		if (name.equals(SETTINGS_ENTRY)) return d.settings();
		if (name.startsWith(DATA_PREFIX)) {
			String rel = name.substring(DATA_PREFIX.length());
			if (rel.isEmpty() || !included(rel)) return null;
			Path t = d.data().resolve(rel).normalize();
			return t.startsWith(d.data()) ? t : null;
		}
		return null;
	}

	public static Result lastResult(Path dir) {
		try {
			Path f = dir.resolve(RESULT);
			return Files.exists(f) ? GSON.fromJson(Files.readString(f), Result.class) : null;
		} catch (Exception e) {
			return null;
		}
	}

	public static void clearResult(Path dir) {
		try {
			Files.deleteIfExists(dir.resolve(RESULT));
		} catch (IOException ignored) {}
	}

	private static void writeAtomic(Path f, String text) throws IOException {
		Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
		Files.writeString(tmp, text);
		Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
