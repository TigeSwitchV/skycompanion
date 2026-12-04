package dev.tige.coaltracker.spotify;

/**
 * What Spotify is playing, as last read from the Web API (3.22.0). Progress moves on locally
 * between reads: {@link #progressAt} adds the time since the read while the song plays.
 *
 * @param fetchedAt when the read came back (System.currentTimeMillis)
 */
public record NowPlaying(String id, String title, String artist, String coverUrl,
		long progressMs, long durationMs, boolean playing, long fetchedAt) {

	/** Song position at {@code now}, never past the end. */
	public long progressAt(long now) {
		long p = progressMs + (playing ? Math.max(0, now - fetchedAt) : 0);
		return durationMs > 0 ? Math.min(p, durationMs) : Math.max(0, p);
	}

	/** Share of the song played at {@code now}, 0..1. */
	public double fractionAt(long now) {
		return durationMs <= 0 ? 0 : Math.max(0, Math.min(1, progressAt(now) / (double) durationMs));
	}

	/** "1:23 / 3:45" (hours shown as "1:02:03" for long podcasts). */
	public String timeLabel(long now) {
		return clock(progressAt(now)) + " / " + clock(durationMs);
	}

	public static String clock(long ms) {
		long s = Math.max(0, ms) / 1000;
		long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
	}
}
