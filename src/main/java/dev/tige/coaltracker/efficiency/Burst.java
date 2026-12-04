package dev.tige.coaltracker.efficiency;

/**
 * A mining burst: blocks broken with no gap longer than the burst timeout. {@code start} may be a
 * little before {@code firstBreak} when attack was already held on the first block.
 * Coins and items are the drops that arrived during the burst; they are estimates, because
 * "[Sacks]" messages report up to 30 seconds late.
 */
public final class Burst {
	public long start;
	public long firstBreak;
	public long end;
	public long blocks;
	public long items;
	public double coins;

	public Burst(long start, long firstBreak) {
		this.start = Math.min(start, firstBreak);
		this.firstBreak = firstBreak;
		this.end = firstBreak;
		this.blocks = 1;
	}

	public long duration() {
		return Math.max(0, end - start);
	}
}
