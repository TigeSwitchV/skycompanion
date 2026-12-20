package dev.tige.coaltracker.tracking;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bazaar-to-sack guard (AC5, 4.0.0-beta.33, decisions BZ1 to BZ6). Since SkyBlock 0.28 (2026-12-08) a
 * Shift-click on a filled Bazaar order puts the items straight into your sacks. Hypixel first says
 * "[Bazaar] Claimed 576x Wheat worth 345.6 coins bought for 0.6 each!", and the next "[Sacks]" message
 * lists "+576 Wheat (Agronomy Sack, Agronomy Sack)" exactly like a pickup: its hover does not name the
 * Bazaar (capture-20261217-154009). Bought items are not collected, so the claimed amount is taken off the
 * "+N" lines of that item in the next [Sacks] messages, before any tracker reads them. Nothing is guessed
 * and nothing goes to the unresolved bucket: the claim line names the item and the amount.
 * <p>
 * A claim only waits {@link #TTL_MS}: a [Sacks] message covers at most the last 30 seconds. A claim
 * that went into the inventory instead (a plain click) is not in any [Sacks] message, so it can take up
 * to its own amount of the same item off sack gains in that time; never more (BZ3). Pure logic; thread safe.
 */
public final class BazaarClaims {
	/** How long a claim waits for its [Sacks] message (sack messages cover up to 30 s, plus delivery). */
	public static final long TTL_MS = 45_000;
	/** Skipped claims kept for the Profit Tracker list. */
	static final int KEEP = 100;

	/** "[Bazaar] Claimed 576x Wheat worth 345.6 coins bought for 0.6 each!" (buy orders; sell offers pay coins). */
	private static final Pattern CLAIMED = Pattern.compile("^\\[Bazaar\\] Claimed ([\\d,]+)x (.+?) worth [\\d,.]+ coins? bought for [\\d,.]+ each!?$");
	/** One "+N Item (Sack, Sack)" line of a [Sacks] hover. */
	private static final Pattern ADDED = Pattern.compile("^(\\s*)\\+([\\d,]+) (.+?)( \\(.*\\))?\\s*$");

	/** A claim still waiting for its [Sacks] message: item name (as {@link SackMessages#cleanName}), items left, when. */
	private static final class Claim {
		final String name;
		final long at;
		long left;

		Claim(String name, long left, long at) {
			this.name = name;
			this.left = left;
			this.at = at;
		}
	}

	/** Items a [Sacks] message gained from a Bazaar claim and that were not counted. */
	public record Skipped(long at, String name, long count) {}

	/**
	 * A [Sacks] hover with the claimed items taken out.
	 *
	 * @param text    the hover text every reader should use
	 * @param skipped item name to how many items were taken out (empty when none)
	 */
	public record Result(String text, Map<String, Long> skipped) {
		public boolean any() {
			return !skipped.isEmpty();
		}
	}

	private final ArrayDeque<Claim> waiting = new ArrayDeque<>();
	private final ArrayDeque<Skipped> log = new ArrayDeque<>();

	/** Reads one chat line. True when it was a Bazaar claim line (remembered for the next [Sacks] messages). */
	public synchronized boolean onChat(String line, long now) {
		if (line == null || !line.startsWith("[Bazaar] Claimed ")) return false;
		Matcher m = CLAIMED.matcher(line.trim());
		if (!m.matches()) return false;
		long count;
		try {
			count = Long.parseLong(m.group(1).replace(",", ""));
		} catch (NumberFormatException e) {
			return false;
		}
		String name = SackMessages.cleanName(m.group(2));
		if (count <= 0 || name.isEmpty()) return false;
		expire(now);
		waiting.addLast(new Claim(name, count, now));
		return true;
	}

	/**
	 * One whole [Sacks] hover (every distinct hover joined). Takes claimed items off its "+N" lines, oldest
	 * claim first; a line that is all claim is dropped, a line that is partly claim keeps the rest.
	 * "-N" lines (removed items, sack auto-compaction) are left as they are.
	 */
	public synchronized Result strip(String hover, long now) {
		expire(now);
		if (hover == null || waiting.isEmpty()) return new Result(hover == null ? "" : hover, Map.of());
		Map<String, Long> skipped = new LinkedHashMap<>();
		List<String> out = new ArrayList<>();
		for (String line : hover.split("\n", -1)) {
			Matcher m = ADDED.matcher(line);
			if (!m.matches()) {
				out.add(line);
				continue;
			}
			long count;
			try {
				count = Long.parseLong(m.group(2).replace(",", ""));
			} catch (NumberFormatException e) {
				out.add(line);
				continue;
			}
			String name = SackMessages.cleanName(m.group(3));
			long take = 0;
			for (Iterator<Claim> it = waiting.iterator(); it.hasNext() && take < count; ) {
				Claim c = it.next();
				if (!c.name.equalsIgnoreCase(name)) continue;
				long t = Math.min(c.left, count - take);
				c.left -= t;
				take += t;
				if (c.left <= 0) it.remove();
			}
			if (take <= 0) {
				out.add(line);
				continue;
			}
			skipped.merge(name, take, Long::sum);
			long rest = count - take;
			if (rest > 0) out.add(m.group(1) + "+" + rest + " " + m.group(3) + (m.group(4) == null ? "" : m.group(4)));
		}
		if (skipped.isEmpty()) return new Result(hover, Map.of());
		for (Map.Entry<String, Long> e : skipped.entrySet()) {
			log.addLast(new Skipped(now, e.getKey(), e.getValue()));
			while (log.size() > KEEP) log.pollFirst();
		}
		return new Result(String.join("\n", out), java.util.Collections.unmodifiableMap(skipped));
	}

	/** Items skipped since a time (the running session's start), added up by name in the order first seen. */
	public synchronized Map<String, Long> skippedSince(long since) {
		Map<String, Long> out = new LinkedHashMap<>();
		for (Skipped s : log) if (s.at() >= since) out.merge(s.name(), s.count(), Long::sum);
		return out;
	}

	/** Claims still waiting for their [Sacks] message (tests and Feature Health). */
	public synchronized int waiting(long now) {
		expire(now);
		return waiting.size();
	}

	/** Forgets everything (tests). */
	public synchronized void clear() {
		waiting.clear();
		log.clear();
	}

	private void expire(long now) {
		while (!waiting.isEmpty() && now - waiting.peekFirst().at > TTL_MS) waiting.pollFirst();
	}

	/** "576 Wheat, 70,000 Coal" for notices and the Profit Tracker. */
	public static String describe(Map<String, Long> items) {
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, Long> e : items.entrySet()) {
			if (sb.length() > 0) sb.append(", ");
			sb.append(String.format(java.util.Locale.ROOT, "%,d", e.getValue())).append(' ').append(e.getKey());
		}
		return sb.toString();
	}
}
