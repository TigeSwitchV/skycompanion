package dev.tige.coaltracker.health;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Errors of the per-tick steps (3.117.0, idea RT4). A side feature that throws {@link #LIMIT} times
 * within {@link #WINDOW_MS} is paused until the game restarts (or the player resumes it on Feature
 * Health); a core step (location, tracker, sessions, saving) is never paused, only counted, so a hiccup
 * can never stop the counts. Each step is reported once when it crosses the limit. Pure, tested; kept
 * in memory only (a paused feature should run again after a restart).
 */
public final class StepBook {
	public static final int LIMIT = 3;
	public static final long WINDOW_MS = 60_000;
	/** Longest stored error text. */
	static final int MAX_TEXT = 200;

	/** One step's record. Read the fields through {@link #steps()} copies only. */
	public static final class Step {
		public final String id, label;
		public final boolean core;
		public long errors, lastErrorAt, pausedAt;
		public String lastError = "";
		public boolean paused, reported;
		final ArrayDeque<Long> recent = new ArrayDeque<>();

		Step(String id, String label, boolean core) {
			this.id = id;
			this.label = label;
			this.core = core;
		}

		Step copy() {
			Step s = new Step(id, label, core);
			s.errors = errors; s.lastErrorAt = lastErrorAt; s.pausedAt = pausedAt;
			s.lastError = lastError; s.paused = paused; s.reported = reported;
			return s;
		}
	}

	/** What a failure led to. */
	public enum Outcome { COUNTED, PAUSED, CORE_REPEATING }

	private final Map<String, Step> steps = new LinkedHashMap<>();

	public synchronized boolean paused(String id) {
		Step s = steps.get(id);
		return s != null && s.paused;
	}

	/** Records a failure of a step at {@code now}. */
	public synchronized Outcome failed(String id, String label, boolean core, String error, long now) {
		Step s = steps.computeIfAbsent(id, k -> new Step(id, label, core));
		s.errors++;
		s.lastErrorAt = now;
		s.lastError = error == null ? "" : error.length() > MAX_TEXT ? error.substring(0, MAX_TEXT) : error;
		s.recent.addLast(now);
		while (!s.recent.isEmpty() && now - s.recent.peekFirst() > WINDOW_MS) s.recent.removeFirst();
		if (s.recent.size() < LIMIT || s.reported) return Outcome.COUNTED;
		s.reported = true;
		if (core) return Outcome.CORE_REPEATING;
		s.paused = true;
		s.pausedAt = now;
		return Outcome.PAUSED;
	}

	/** Runs every paused feature again (Feature Health button). Returns how many were paused. */
	public synchronized int resumeAll() {
		int n = 0;
		for (Step s : steps.values()) {
			if (s.paused) n++;
			s.paused = false;
			s.reported = false;
			s.recent.clear();
		}
		return n;
	}

	public synchronized void clear() {
		steps.clear();
	}

	/** Copies of every step that failed this run, in the order they first failed. */
	public synchronized List<Step> steps() {
		List<Step> out = new ArrayList<>();
		for (Step s : steps.values()) out.add(s.copy());
		return out;
	}

	public synchronized int pausedCount() {
		int n = 0;
		for (Step s : steps.values()) if (s.paused) n++;
		return n;
	}
}
