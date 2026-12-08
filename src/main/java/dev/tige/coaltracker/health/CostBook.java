package dev.tige.coaltracker.health;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Time each feature took over the last minute (mod 4.0.0-beta.3, idea PF2, decisions PF2-1 to PF2-6).
 * One record per tick step, HUD card or frame drawing, kept in 60 one-second buckets in memory only.
 * Times are the feature's own time: a step that runs other timed steps inside it does not count their
 * time again ({@link Costs} subtracts it). Pure and tested; the clock is passed in (nanoseconds).
 */
public final class CostBook {
	/** Seconds kept. */
	public static final int WINDOW_S = 60;
	/** An average run above this is flagged (PF2-4). */
	public static final double FLAG_MS = 1.0;

	/** What kind of work a record is. */
	public enum Kind {
		TICK("Tick"), HUD("HUD card"), DRAW("Drawing");
		public final String label;
		Kind(String label) { this.label = label; }
	}

	/** One feature over the window. */
	public record Cost(String id, String label, Kind kind, long runs, double avgMs, double maxMs, double msPerSecond) {
		public boolean flagged() { return avgMs > FLAG_MS; }
	}

	static final class Entry {
		final String id, label;
		final Kind kind;
		final long[] second = new long[WINDOW_S];
		final long[] runs = new long[WINDOW_S];
		final long[] nanos = new long[WINDOW_S];
		final long[] max = new long[WINDOW_S];
		long firstSecond = Long.MIN_VALUE;

		Entry(String id, String label, Kind kind) {
			this.id = id;
			this.label = label;
			this.kind = kind;
			java.util.Arrays.fill(second, Long.MIN_VALUE);
		}
	}

	private final Map<String, Entry> entries = new LinkedHashMap<>();

	/** Records one run of {@code id} that took {@code ns}, ending at {@code nowNanos}. */
	public synchronized void record(String id, String label, Kind kind, long ns, long nowNanos) {
		if (ns < 0) ns = 0;
		Entry e = entries.get(id);
		if (e == null) {
			e = new Entry(id, label, kind);
			entries.put(id, e);
		}
		long sec = Math.floorDiv(nowNanos, 1_000_000_000L);
		if (e.firstSecond == Long.MIN_VALUE) e.firstSecond = sec;
		int i = (int) Math.floorMod(sec, WINDOW_S);
		if (e.second[i] != sec) {
			e.second[i] = sec;
			e.runs[i] = 0;
			e.nanos[i] = 0;
			e.max[i] = 0;
		}
		e.runs[i]++;
		e.nanos[i] += ns;
		if (ns > e.max[i]) e.max[i] = ns;
	}

	/** Every feature that ran in the last minute, most costly per second first. */
	public synchronized List<Cost> snapshot(long nowNanos) {
		long sec = Math.floorDiv(nowNanos, 1_000_000_000L);
		List<Cost> out = new ArrayList<>();
		for (Entry e : entries.values()) {
			long runs = 0, nanos = 0, max = 0;
			for (int i = 0; i < WINDOW_S; i++) {
				long s = e.second[i];
				if (s == Long.MIN_VALUE || s > sec || sec - s >= WINDOW_S) continue;
				runs += e.runs[i];
				nanos += e.nanos[i];
				max = Math.max(max, e.max[i]);
			}
			if (runs == 0) continue;
			long covered = Math.max(1, Math.min(WINDOW_S, sec - e.firstSecond + 1));
			out.add(new Cost(e.id, e.label, e.kind, runs, nanos / 1e6 / runs, max / 1e6, nanos / 1e6 / covered));
		}
		out.sort((a, b) -> Double.compare(b.msPerSecond(), a.msPerSecond()));
		return out;
	}

	/** Sum of every feature's ms per second. */
	public static double totalMsPerSecond(List<Cost> costs) {
		double t = 0;
		for (Cost c : costs) t += c.msPerSecond();
		return t;
	}

	public synchronized void clear() {
		entries.clear();
	}

	/** "0.42 ms", "12 µs" style text for the page and the report. */
	public static String ms(double ms) {
		if (ms < 0.01) return Math.round(ms * 1000) + " µs";
		if (ms < 10) return String.format(java.util.Locale.ROOT, "%.2f ms", ms);
		return String.format(java.util.Locale.ROOT, "%.0f ms", ms);
	}
}
