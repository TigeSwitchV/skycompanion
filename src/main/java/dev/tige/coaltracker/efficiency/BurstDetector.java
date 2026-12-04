package dev.tige.coaltracker.efficiency;

import java.util.ArrayList;
import java.util.List;

/**
 * Groups block breaks into mining bursts. A gap longer than the burst timeout starts a new burst,
 * so short pauses between blocks never split one. A lone block is not a burst.
 */
public final class BurstDetector {
	public static final int MIN_BLOCKS = 2;
	private final List<Burst> done = new ArrayList<>();
	private Burst current = null;

	public void reset() {
		done.clear();
		current = null;
	}

	/** A block broke at {@code now}. {@code startHint} is when mining of the first block began, if a new burst starts. */
	public void onBreak(long now, long startHint, long timeoutMs) {
		if (current != null && now - current.end <= timeoutMs) {
			current.end = now;
			current.blocks++;
			return;
		}
		close();
		current = new Burst(startHint, now);
	}

	/** Drops arrived; they go to the burst in progress (or that just ended within the timeout). */
	public void onGain(long now, long items, double coins, long timeoutMs) {
		if (current == null || now - current.end > timeoutMs) return;
		current.items += items;
		current.coins += coins;
	}

	public void close() {
		if (current != null && current.blocks >= MIN_BLOCKS) done.add(current);
		current = null;
	}

	/** The burst in progress, or null. */
	public Burst current() {
		return current;
	}

	/** Finished bursts, plus the one in progress if it already counts. */
	public List<Burst> all() {
		List<Burst> out = new ArrayList<>(done);
		if (current != null && current.blocks >= MIN_BLOCKS) out.add(current);
		return out;
	}
}
