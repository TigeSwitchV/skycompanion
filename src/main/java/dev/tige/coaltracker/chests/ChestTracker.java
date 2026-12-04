package dev.tige.coaltracker.chests;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Treasure chests of the running mining session (3.5.0): found, opened, powder and items from them.
 * Pure: fed chat lines with their leading spaces kept; no game classes.
 */
public final class ChestTracker {
	/** A reward block is read for at most this long after "CHEST LOCKPICKED". */
	static final long WINDOW_MS = 3_000;
	static final int MAX_LINES = 30;

	private long uncovered, opened, serendipity;
	private final Map<String, Long> powder = new LinkedHashMap<>();
	/** Item rewards by their chat name. */
	private final Map<String, Long> items = new LinkedHashMap<>();
	private long readingSince = -1;
	private int linesRead;
	private long firstOpenAt, lastOpenAt;
	/** Goes up on every change, so views can cache their work. */
	private long version;

	public synchronized void reset() {
		uncovered = opened = serendipity = 0;
		powder.clear();
		items.clear();
		readingSince = -1;
		firstOpenAt = lastOpenAt = 0;
		version++;
	}

	/** One chat line (formatting removed, leading spaces kept). Returns true when it was a chest line. */
	public synchronized boolean onLine(String line, long now) {
		if (ChestText.isUncovered(line)) {
			uncovered++;
			version++;
			return true;
		}
		if (ChestText.isSerendipity(line)) {
			serendipity++;
			version++;
			return true;
		}
		if (ChestText.isLockpicked(line)) {
			opened++;
			if (firstOpenAt == 0) firstOpenAt = now;
			lastOpenAt = now;
			readingSince = now;
			linesRead = 0;
			version++;
			return true;
		}
		if (readingSince < 0) return false;
		if (now - readingSince > WINDOW_MS || ++linesRead > MAX_LINES || ChestText.isFrame(line)) {
			readingSince = -1;
			return ChestText.isFrame(line);
		}
		ChestText.Reward r = ChestText.reward(line);
		if (r == null) return line.trim().isEmpty() || ChestText.isHeader(line);
		String pk = ChestText.powderKey(r.name());
		if (pk != null) powder.merge(pk, r.amount(), Long::sum);
		else items.merge(r.name(), r.amount(), Long::sum);
		version++;
		return true;
	}

	public synchronized long uncovered() { return uncovered; }
	public synchronized long opened() { return opened; }
	public synchronized long serendipity() { return serendipity; }
	public synchronized long powder(String key) { return powder.getOrDefault(key, 0L); }
	public synchronized Map<String, Long> powder() { return new LinkedHashMap<>(powder); }
	public synchronized Map<String, Long> items() { return new LinkedHashMap<>(items); }
	public synchronized long lastOpenAt() { return lastOpenAt; }
	public synchronized long version() { return version; }
	public synchronized boolean hasData() { return uncovered > 0 || opened > 0; }
}
