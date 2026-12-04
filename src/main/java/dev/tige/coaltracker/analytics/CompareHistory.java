package dev.tige.coaltracker.analytics;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Every saved session (not just the newest 200 that {@link History} keeps), reduced to a few numbers
 * for the Compare page's year and all time views (3.15.0). Read on the background thread; a file is
 * read again only when it changed, so after the first read only the running session is re-read.
 */
public final class CompareHistory {
	private static final long RELOAD_AFTER_MS = 5_000;

	private record Cached(long modified, long size, SkillCompare.Lite lite) {}

	private final Map<String, Cached> cache = new HashMap<>();
	private volatile List<SkillCompare.Lite> sessions = List.of();
	private volatile boolean loaded = false;
	private volatile long requestedAt = 0;

	public List<SkillCompare.Lite> sessions() {
		return sessions;
	}

	public boolean loaded() {
		return loaded;
	}

	/** For tests. Newest first. */
	public void set(List<SkillCompare.Lite> list) {
		sessions = List.copyOf(list);
		loaded = true;
	}

	/** Set only by the development preview, so its example sessions are not replaced by the empty folder. */
	public static boolean previewData = false;

	public void reload(Path dir, boolean force) {
		if (previewData) return;
		long now = System.currentTimeMillis();
		if (!force && now - requestedAt < RELOAD_AFTER_MS) return;
		requestedAt = now;
		IoThread.read(() -> set(readNow(dir)));
	}

	/** Runs on the IO thread only (the cache is not shared with any other thread). */
	List<SkillCompare.Lite> readNow(Path dir) {
		List<SkillCompare.Lite> out = new ArrayList<>();
		if (dir == null || !Files.isDirectory(dir)) return out;
		List<Path> files;
		try (Stream<Path> s = Files.list(dir)) {
			files = s.filter(p -> p.getFileName().toString().endsWith(".json"))
					.sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList();
		} catch (Exception e) {
			Mod.LOG.warn("Could not list saved sessions", e);
			return out;
		}
		Map<String, Cached> seen = new HashMap<>();
		for (Path p : files) {
			String name = p.getFileName().toString();
			try {
				long mod = Files.getLastModifiedTime(p).toMillis(), size = Files.size(p);
				Cached c = cache.get(name);
				if (c == null || c.modified() != mod || c.size() != size) {
					SessionSummary s = SessionSummary.fromJson(JsonParser.parseString(Files.readString(p)).getAsJsonObject());
					c = new Cached(mod, size, SkillCompare.lite(s));
				}
				seen.put(name, c);
				out.add(c.lite());
			} catch (Exception e) {
				Mod.LOG.warn("Skipping unreadable session file {}", name);
			}
		}
		cache.clear();
		cache.putAll(seen);
		return out;
	}
}
