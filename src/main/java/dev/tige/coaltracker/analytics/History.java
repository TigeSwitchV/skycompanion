package dev.tige.coaltracker.analytics;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.storage.SessionStorage;

import java.util.ArrayList;
import java.util.List;

/**
 * The saved sessions, held in memory for the dashboard. Files are read on the background
 * thread; the dashboard only ever sees a finished, unchanging list (newest first).
 */
public final class History {
	public static final int LIMIT = 200;
	private static final long RELOAD_AFTER_MS = 5_000;

	private volatile List<SessionSummary> sessions = List.of();
	private volatile boolean loaded = false;
	private volatile long requestedAt = 0;
	/** Goes up every time the list is replaced, so callers can wait for a fresh read. */
	private volatile int version = 0;

	public int version() {
		return version;
	}

	public List<SessionSummary> sessions() {
		return sessions;
	}

	/** Only the mining sessions (2.23.0): for averages, comparisons and pages that are about mining. */
	public List<SessionSummary> miningSessions() {
		List<SessionSummary> out = new java.util.ArrayList<>();
		for (SessionSummary s : sessions) if (s.activity() == dev.tige.coaltracker.data.Activity.MINING) out.add(s);
		return out;
	}

	/** Only one activity's sessions (3.13.0), so each skill's averages stay its own. */
	public List<SessionSummary> sessionsOf(dev.tige.coaltracker.data.Activity a) {
		List<SessionSummary> out = new java.util.ArrayList<>();
		for (SessionSummary s : sessions) if (s.activity() == a) out.add(s);
		return out;
	}

	public boolean loaded() {
		return loaded;
	}

	/** Replaces the list. Used by the loader and tests. */
	public void set(List<SessionSummary> list) {
		sessions = List.copyOf(list);
		OddSessions.update(sessions);
		loaded = true;
		version++;
	}

	/** One read file: its size and time when read, and what came out of it (audit P3, 3.62.0). */
	private record Cached(long modified, long size, SessionSummary summary) {}

	/** Read files by name, so an unchanged file is never parsed twice (IO thread only). */
	private final java.util.Map<String, Cached> cache = new java.util.HashMap<>();

	/** Reads the history again, unless that was asked for within the last few seconds. Only new or changed files are parsed. */
	public void reload(SessionStorage storage, boolean force) {
		long now = System.currentTimeMillis();
		if (!force && now - requestedAt < RELOAD_AFTER_MS) return;
		requestedAt = now;
		dev.tige.coaltracker.core.IoThread.read(() -> set(readNow(storage)));
	}

	/** Runs on the IO thread. */
	List<SessionSummary> readNow(SessionStorage storage) {
		List<SessionSummary> list = new ArrayList<>();
		java.util.Map<String, Cached> seen = new java.util.HashMap<>();
		for (java.nio.file.Path p : storage.recentFilesNow(LIMIT)) {
			String name = p.getFileName().toString();
			try {
				long mod = java.nio.file.Files.getLastModifiedTime(p).toMillis(), size = java.nio.file.Files.size(p);
				Cached c = cache.get(name);
				if (c == null || c.modified() != mod || c.size() != size) {
					JsonObject o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(p)).getAsJsonObject();
					c = new Cached(mod, size, SessionSummary.fromJson(o));
				}
				seen.put(name, c);
				list.add(c.summary());
			} catch (Exception e) {
				Mod.LOG.warn("Skipping a session record that could not be read: {}", name);
			}
		}
		cache.clear();
		cache.putAll(seen);
		return list;
	}
}
