package dev.tige.coaltracker.analytics;

import java.util.List;

/** Calculations over session timelines and the session history. Pure maths, no game classes. */
public final class Analytics {
	private Analytics() {}

	public static final long RATE_WINDOW_MS = 120_000;
	/** Sessions shorter than this do not count for rate records, so a lucky first minute is not a "best". */
	public static final long MIN_RECORD_MS = 5 * 60_000;

	/** Share of elapsed time spent mining, 0 to 1 (0 when unknown). */
	public static double uptime(long activeMs, long elapsedMs) {
		if (elapsedMs <= 0 || activeMs <= 0) return 0;
		return Math.min(1, (double) activeMs / elapsedMs);
	}

	/**
	 * Amount per hour at each timeline point, measured over the last two minutes of mining time
	 * before it. The first point has no rate and is left out, so the result is one shorter.
	 */
	public static double[] rateSeries(long[] activeMs, double[] amount) {
		int n = Math.min(activeMs.length, amount.length);
		if (n < 2) return new double[0];
		double[] out = new double[n - 1];
		int j = 0;
		for (int i = 1; i < n; i++) {
			while (j + 1 < i && activeMs[i] - activeMs[j + 1] >= RATE_WINDOW_MS) j++;
			long dt = activeMs[i] - activeMs[j];
			out[i - 1] = dt <= 0 ? 0 : (amount[i] - amount[j]) * 3_600_000.0 / dt;
		}
		return out;
	}

	/**
	 * Amount per hour over the last {@code windowMs} of mining time, or -1 when the timeline is
	 * shorter than that window (3.0.0, the HUD card's trend).
	 */
	public static double windowRate(long[] activeMs, double[] amount, long windowMs) {
		int n = Math.min(activeMs.length, amount.length);
		if (n < 2 || activeMs[n - 1] - activeMs[0] < windowMs) return -1;
		int j = n - 1;
		while (j > 0 && activeMs[n - 1] - activeMs[j] < windowMs) j--;
		long dt = activeMs[n - 1] - activeMs[j];
		return dt <= 0 ? -1 : (amount[n - 1] - amount[j]) * 3_600_000.0 / dt;
	}

	/** At most {@code max} values spread evenly over the series, always keeping the last one. */
	public static double[] downsample(double[] v, int max) {
		if (v.length <= max || max < 2) return v.clone();
		double[] out = new double[max];
		for (int i = 0; i < max; i++) out[i] = v[(int) Math.round(i * (v.length - 1) / (double) (max - 1))];
		return out;
	}

	/** The latest value of {@link #rateSeries}, or 0. */
	public static double recentRate(long[] activeMs, double[] amount) {
		double[] r = rateSeries(activeMs, amount);
		return r.length == 0 ? 0 : r[r.length - 1];
	}

	/** Records across the saved sessions. Any field is null when no session qualifies. */
	public record Bests(SessionSummary coinsPerHour, SessionSummary coins, SessionSummary items, SessionSummary longest) {}

	public static Bests bests(List<SessionSummary> sessions) {
		SessionSummary rate = null, coins = null, items = null, longest = null;
		for (SessionSummary s : sessions) {
			if (OddSessions.left(s.id())) continue; // idea DS3
			if (s.activeMs() >= MIN_RECORD_MS && (rate == null || s.coinsPerHour() > rate.coinsPerHour())) rate = s;
			if (s.coins() > 0 && (coins == null || s.coins() > coins.coins())) coins = s;
			if (s.items() > 0 && (items == null || s.items() > items.items())) items = s;
			if (s.activeMs() > 0 && (longest == null || s.activeMs() > longest.activeMs())) longest = s;
		}
		return new Bests(rate, coins, items, longest);
	}

	/** Averages over a group of sessions, weighted by mining time. */
	public record Average(int sessions, double coinsPerHour, double itemsPerHour, double uptime) {}

	public static Average average(List<SessionSummary> sessions) {
		long active = 0, elapsed = 0, items = 0;
		double coins = 0;
		int n = 0;
		for (SessionSummary s : sessions) {
			if (s.activeMs() < 10_000 || OddSessions.left(s.id())) continue; // idea DS3
			n++;
			active += s.activeMs();
			elapsed += Math.max(s.activeMs(), s.endedAt() - s.startedAt());
			items += s.items();
			coins += s.coins();
		}
		if (n == 0 || active == 0) return new Average(0, 0, 0, 0);
		double hours = active / 3_600_000.0;
		return new Average(n, coins / hours, items / hours, uptime(active, elapsed));
	}
}
