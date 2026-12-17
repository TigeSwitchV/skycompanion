package dev.tige.coaltracker.health;

/**
 * Times the features for {@link CostBook} (idea PF2). Call {@link #begin()} and then {@link #end} in a
 * finally block. Nested timings are subtracted from the one around them, so a group step shows only
 * its own work. Always on (PF2-2): one {@code System.nanoTime} pair per run, no strings built, memory only.
 */
public final class Costs {
	private Costs() {}

	public static final CostBook BOOK = new CostBook();

	private static final class Stack {
		long[] child = new long[16];
		int depth = -1;
	}

	private static final ThreadLocal<Stack> STACK = ThreadLocal.withInitial(Stack::new);

	/** Starts a timing; returns the start time to pass to {@link #end}. */
	public static long begin() {
		Stack s = STACK.get();
		if (++s.depth >= s.child.length) s.child = java.util.Arrays.copyOf(s.child, s.child.length * 2);
		s.child[s.depth] = 0;
		return System.nanoTime();
	}

	/** Ends the timing started at {@code start}. */
	public static void end(long start, String id, String label, CostBook.Kind kind) {
		long now = System.nanoTime();
		Stack s = STACK.get();
		if (s.depth < 0) return;
		long total = now - start;
		long own = total - s.child[s.depth];
		s.depth--;
		if (s.depth >= 0) s.child[s.depth] += total;
		BOOK.record(id, label, kind, own, now);
	}

	/** Runs a frame drawing step and times it. */
	public static void draw(String id, String label, Runnable r) {
		long t = begin();
		try {
			r.run();
		} finally {
			end(t, id, label, CostBook.Kind.DRAW);
		}
	}

	/** Report lines for /skycompanion health export. */
	public static String report() {
		java.util.List<CostBook.Cost> costs = BOOK.snapshot(System.nanoTime());
		if (costs.isEmpty()) return "";
		double total = CostBook.totalMsPerSecond(costs);
		StringBuilder sb = new StringBuilder("== COST PER FEATURE (last minute) ==\n")
				.append("Total: ").append(CostBook.ms(total)).append(" per second (")
				.append(String.format(java.util.Locale.ROOT, "%.1f", total / 10)).append("% of the time)\n")
				.append("Low-FPS mode: ").append(LowFps.status()).append('\n');
		for (CostBook.Cost c : costs)
			sb.append(c.flagged() ? "!! " : "").append(c.id()).append(" | ").append(c.label()).append(" | ").append(c.kind().label)
					.append(" | avg ").append(CostBook.ms(c.avgMs())).append(" | worst ").append(CostBook.ms(c.maxMs()))
					.append(" | ").append(CostBook.ms(c.msPerSecond())).append("/s | ").append(c.runs()).append(" runs\n");
		return sb.append('\n').toString();
	}
}
