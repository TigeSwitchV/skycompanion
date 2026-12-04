package dev.tige.coaltracker.jobs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Long background jobs (idea V24, 3.55.0): price fetches, Auction House reads, backups, the item list
 * download, settings export/import. Pure and tested; {@link Jobs} is the thread-safe front used by the
 * mod, and the dashboard draws {@link #view(long)} as a slim bar on its top edge.
 *
 * A job shows only once it has run longer than its delay, so quick fetches never flicker. Jobs the
 * player started wait {@link #DELAY_MS}; automatic ones (the 20 s Bazaar refresh) wait {@link #QUIET_DELAY_MS}.
 * A job that was showing fills to the end and fades out over {@link #FADE_MS}; a failed one turns red
 * and stays {@link #FAIL_MS} (a quick failure of an automatic job is not shown, so being offline
 * does not flash red every refresh). A job never shows longer than {@link #STALE_MS} (a forgotten end).
 */
public final class JobBoard {
	public static final long DELAY_MS = 300;
	public static final long QUIET_DELAY_MS = 1500;
	public static final long FADE_MS = 600;
	public static final long FAIL_MS = 4000;
	public static final long STALE_MS = 10 * 60_000L;

	public enum State { RUNNING, DONE, FAILED }

	/** What the bar draws. {@code fraction} is 0..1, or -1 when the size is unknown (sliding bar). */
	public record View(String label, float fraction, State state, float alpha, int others) {}

	private static final class Job {
		final String id;
		final long start, delay;
		final boolean quiet;
		String label;
		long done, total;
		State state = State.RUNNING;
		long endedAt;
		boolean wasShown;

		Job(String id, String label, long start, boolean quiet) {
			this.id = id;
			this.label = label;
			this.start = start;
			this.quiet = quiet;
			this.delay = quiet ? QUIET_DELAY_MS : DELAY_MS;
		}

		boolean due(long now) { return now - start >= delay; }

		float fraction() {
			if (state == State.DONE) return 1f;
			if (total <= 0) return -1f;
			return Math.max(0f, Math.min(1f, done / (float) total));
		}
	}

	private final Map<String, Job> jobs = new LinkedHashMap<>();

	/** Starts (or restarts) a job. The same id replaces an earlier run. */
	public void start(String id, String label, long now, boolean quiet) {
		jobs.put(id, new Job(id, label, now, quiet));
	}

	/** Progress in any unit (bytes, pages, files). {@code total <= 0} means unknown. */
	public void progress(String id, long done, long total) {
		Job j = jobs.get(id);
		if (j == null || j.state != State.RUNNING) return;
		j.done = done;
		j.total = total;
	}

	public void label(String id, String label) {
		Job j = jobs.get(id);
		if (j != null && j.state == State.RUNNING && label != null) j.label = label;
	}

	public void finish(String id, long now) {
		end(id, now, State.DONE, null);
	}

	public void fail(String id, String label, long now) {
		end(id, now, State.FAILED, label);
	}

	private void end(String id, long now, State state, String label) {
		Job j = jobs.get(id);
		if (j == null || j.state != State.RUNNING) return;
		j.wasShown = j.due(now);
		if (!j.wasShown && (state == State.DONE || j.quiet)) {
			// Finished before anyone saw it, or an automatic job failed quickly (offline): nothing to show.
			jobs.remove(id);
			return;
		}
		j.state = state;
		j.endedAt = now;
		if (label != null) j.label = label;
	}

	public boolean running(String id) {
		Job j = jobs.get(id);
		return j != null && j.state == State.RUNNING;
	}

	/** Drops ended and stale jobs. */
	private void prune(long now) {
		jobs.values().removeIf(j -> switch (j.state) {
			case RUNNING -> now - j.start > STALE_MS;
			case DONE -> now - j.endedAt >= FADE_MS;
			case FAILED -> now - j.endedAt >= FAIL_MS;
		});
	}

	/**
	 * The job the bar shows, or null for no bar. A failure wins (so it is seen), then the oldest job
	 * still running, then one fading out. {@code others} counts the other jobs showing.
	 */
	public View view(long now) {
		prune(now);
		List<Job> shown = new ArrayList<>();
		for (Job j : jobs.values()) if (j.state != State.RUNNING || j.due(now)) shown.add(j);
		if (shown.isEmpty()) return null;
		Job pick = null;
		for (Job j : shown) if (j.state == State.FAILED) { pick = j; break; }
		if (pick == null) for (Job j : shown) if (j.state == State.RUNNING) { pick = j; break; }
		if (pick == null) pick = shown.get(0);
		float alpha = 1f;
		if (pick.state == State.DONE) alpha = 1f - Math.min(1f, (now - pick.endedAt) / (float) FADE_MS);
		else if (pick.state == State.FAILED) alpha = 1f - Math.max(0f, (now - pick.endedAt - (FAIL_MS - FADE_MS)) / (float) FADE_MS);
		return new View(pick.label, pick.fraction(), pick.state, Math.max(0f, Math.min(1f, alpha)), shown.size() - 1);
	}

	/** "43%" or "" for a job of unknown size. Pure helper for the label. */
	public static String percent(float fraction) {
		return fraction < 0 ? "" : Math.round(fraction * 100) + "%";
	}

	/**
	 * Where the sliding segment of an unknown-size bar sits: start and end as 0..1 of the bar,
	 * one sweep every {@code periodMs}.
	 */
	public static float[] slide(long now, long periodMs) {
		float t = (now % periodMs) / (float) periodMs;
		float len = 0.3f;
		float a = t * (1f + len) - len;
		return new float[]{Math.max(0f, a), Math.min(1f, a + len)};
	}
}
