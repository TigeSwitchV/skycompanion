package dev.tige.coaltracker.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.tracking.SessionManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Session history: one JSON file per session in {@code config/coaltracker/sessions/}.
 * Separate from the lifetime save file, which this class never touches.
 * All reading and writing happens on the background IO thread.
 */
public final class SessionStorage implements SessionManager.Sink {
	// Compact since 3.62.0 (audit P2): the same JSON about 3.5x smaller; older pretty files still read the same way.
	private static final Gson GSON = new GsonBuilder().create();
	private final Path dir;

	public SessionStorage(Path dir) {
		this.dir = dir;
	}

	public Path dir() {
		return dir;
	}

	@Override
	public void save(String id, JsonObject record) {
		String json = GSON.toJson(record);
		String uuid = record.has("uuid") ? record.get("uuid").getAsString() : null;
		IoThread.run(() -> writeNow(id, json, uuid));
	}

	@Override
	public void discard(String id) {
		IoThread.run(() -> {
			try {
				Files.deleteIfExists(dir.resolve(id + ".json"));
			} catch (Exception e) {
				Mod.LOG.warn("Could not remove unfinished session file {}", id, e);
			}
		});
	}

	void writeNow(String id, String json) {
		writeNow(id, json, null);
	}

	/**
	 * Writes atomically. An existing file is replaced only if it belongs to the same session
	 * (same uuid); a different session's file is never overwritten, the new one gets another name.
	 */
	void writeNow(String id, String json, String uuid) {
		try {
			Files.createDirectories(dir);
			String name = id;
			for (int n = 2; uuid != null && !ownedBy(dir.resolve(name + ".json"), uuid); n++) name = id + "-" + n;
			Path file = dir.resolve(name + ".json"), tmp = dir.resolve(name + ".json.tmp");
			Files.writeString(tmp, json);
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (java.nio.file.AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
			if (uuid != null) written.put(name + ".json", uuid);
		} catch (Exception e) {
			Mod.LOG.warn("Could not save session {}", id, e);
		}
	}

	/** Session files this game wrote, by file name, with the uuid of the session in them (IO thread only). */
	private final java.util.Map<String, String> written = new java.util.HashMap<>();
	private static final java.util.regex.Pattern UUID_FIELD = java.util.regex.Pattern.compile("\"uuid\"\\s*:\\s*\"([^\"]+)\"");
	private static final java.util.regex.Pattern IN_PROGRESS = java.util.regex.Pattern.compile("\"inProgress\"\\s*:\\s*true");

	/** The first 2 KB of a file, where the uuid field sits (it is the third field of every record). */
	private static String head(Path file) throws java.io.IOException {
		try (java.io.InputStream in = Files.newInputStream(file)) {
			return new String(in.readNBytes(2048), java.nio.charset.StandardCharsets.UTF_8);
		}
	}

	/** True if the file does not exist, or holds the session with this uuid. */
	private boolean ownedBy(Path file, String uuid) {
		if (!Files.exists(file)) return true;
		// Audit P2 (3.62.0): a file this game already wrote for this session is not read again on every autosave.
		if (uuid.equals(written.get(file.getFileName().toString()))) return true;
		try {
			String head = head(file);
			java.util.regex.Matcher m = UUID_FIELD.matcher(head);
			if (m.find()) return uuid.equals(m.group(1));
			JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			return o.has("uuid") && uuid.equals(o.get("uuid").getAsString());
		} catch (Exception e) {
			return false; // unreadable: keep it and write elsewhere
		}
	}

	/** Queues {@link #recoverInterruptedNow()} on the IO thread. Call once at startup, before any session is saved. */
	public void recoverInterrupted() {
		IoThread.run(this::recoverInterruptedNow);
	}

	/**
	 * Sessions still marked in progress at startup were cut off by a crash or a forced quit.
	 * They are kept with their numbers unchanged and marked {@code status: "interrupted"}.
	 * {@code inProgress} stays true so older versions keep showing them as unfinished.
	 * Returns how many files were marked.
	 */
	int recoverInterruptedNow() {
		if (!Files.isDirectory(dir)) return 0;
		int marked = 0;
		List<Path> files;
		try (Stream<Path> s = Files.list(dir)) {
			files = s.filter(p -> p.getFileName().toString().endsWith(".json")).toList();
		} catch (Exception e) {
			Mod.LOG.warn("Could not list saved sessions", e);
			return 0;
		}
		for (Path p : files) {
			try {
				String text = Files.readString(p);
				// Audit P2 (3.62.0): most files are finished; only parse the ones that say they are still in progress.
				if (!IN_PROGRESS.matcher(text).find()) continue;
				JsonObject o = JsonParser.parseString(text).getAsJsonObject();
				boolean open = o.has("inProgress") && o.get("inProgress").getAsBoolean();
				boolean already = o.has("status") && "interrupted".equals(o.get("status").getAsString());
				if (!open || already) continue;
				o.addProperty("status", "interrupted");
				o.addProperty("recoveredAt", java.time.Instant.now().toString());
				String name = p.getFileName().toString();
				writeRaw(name.substring(0, name.length() - 5), GSON.toJson(o));
				marked++;
			} catch (Exception e) {
				Mod.LOG.warn("Could not check session file {}", p.getFileName());
			}
		}
		if (marked > 0) Mod.LOG.info("Marked {} interrupted session(s)", marked);
		return marked;
	}

	private void writeRaw(String name, String json) throws java.io.IOException {
		Path file = dir.resolve(name + ".json"), tmp = dir.resolve(name + ".json.tmp");
		Files.writeString(tmp, json);
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (java.nio.file.AtomicMoveNotSupportedException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** Reads the newest {@code limit} sessions on the IO thread and hands them to {@code then} (also on the IO thread). */
	public void loadRecent(int limit, Consumer<List<JsonObject>> then) {
		IoThread.read(() -> then.accept(readRecentNow(limit)));
	}

	/** The newest {@code limit} session files, newest first (call on the IO thread). */
	public List<Path> recentFilesNow(int limit) {
		if (!Files.isDirectory(dir)) return List.of();
		try (Stream<Path> s = Files.list(dir)) {
			return s.filter(p -> p.getFileName().toString().endsWith(".json"))
					.sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
					.limit(limit).toList();
		} catch (Exception e) {
			Mod.LOG.warn("Could not list saved sessions", e);
			return List.of();
		}
	}

	List<JsonObject> readRecentNow(int limit) {
		List<JsonObject> out = new ArrayList<>();
		if (!Files.isDirectory(dir)) return out;
		List<Path> files;
		try (Stream<Path> s = Files.list(dir)) {
			files = s.filter(p -> p.getFileName().toString().endsWith(".json"))
					.sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
					.limit(limit).toList();
		} catch (Exception e) {
			Mod.LOG.warn("Could not list saved sessions", e);
			return out;
		}
		for (Path p : files) {
			try {
				out.add(JsonParser.parseString(Files.readString(p)).getAsJsonObject());
			} catch (Exception e) {
				Mod.LOG.warn("Skipping unreadable session file {}", p.getFileName());
			}
		}
		return out;
	}
}
