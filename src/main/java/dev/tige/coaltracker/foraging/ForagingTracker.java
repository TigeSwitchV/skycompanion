package dev.tige.coaltracker.foraging;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Foraging tracker (3.14.0, Tige's request of 2026-11-26, idea S5). Read-only: it is told about tree
 * blocks the player breaks (from the existing read-only block hook) and reads tree gift chat lines.
 * It never chops, clicks or sends anything.
 *
 * Detection (Tige's answers of 2026-11-26): only on the foraging islands (Galatea / Moonglade Marsh and
 * Torrhus Canyon by default). Foraging starts with the first tree block broken and ends after
 * {@code endMinutes} (3) without breaking one. A warp on its own does not end it.
 *
 * Logs and gift items are counted by the normal sack / inventory reader; this class only keeps the
 * foraging-specific numbers (blocks, trees, gift rewards, bonus drops, creatures that appeared).
 */
public final class ForagingTracker {
	/** Blocks and gifts this much older than the session start are not carried into it. */
	static final long CARRY_MS = 60_000;
	/** A "- ..." line counts as part of a tree gift only this soon after it. */
	static final long EXTRA_WINDOW_MS = 1_500;
	/** In a mining area, foraging only wins while a tree block was broken this recently. */
	public static final long RECENT_MS = 30_000;

	private long lastBreakAt = 0;
	private long lastGiftAt = 0;
	private long sessionStart = Long.MAX_VALUE;
	private final List<Long> pendingBlocks = new ArrayList<>();
	private final List<long[]> pendingGiftTimes = new ArrayList<>();
	private final List<ForagingText.TreeGift> pendingGifts = new ArrayList<>();

	// This session's numbers.
	private long blocks = 0;
	private long trees = 0;
	private double percentSum = 0;
	private final Map<String, Long> byTree = new LinkedHashMap<>();
	private final Map<String, Long> rewards = new LinkedHashMap<>();
	private final Map<String, Long> bonusDrops = new LinkedHashMap<>();
	private final Map<String, Long> creatures = new LinkedHashMap<>();
	private String lastTree = null;
	private double lastPercent = 0;

	/** Minutes without breaking a tree block after which foraging is over. */
	public java.util.function.IntSupplier endMinutes = () -> 3;
	/** The islands (tab list "Area:") where foraging is tracked. */
	public java.util.function.Supplier<List<String>> areas = () -> List.of("Galatea", "Moonglade Marsh", "Torrhus Canyon");

	/** True if this tab-list area is one of the foraging islands. */
	public boolean isForagingArea(String area) {
		if (area == null) return false;
		String a = area.trim().toLowerCase(Locale.ROOT);
		for (String s : areas.get()) if (s != null && a.equals(s.trim().toLowerCase(Locale.ROOT))) return true;
		return false;
	}

	private boolean inSession(long now) {
		return now >= sessionStart;
	}

	/** The player broke a tree block on a foraging island. */
	public void onTreeBlock(long now) {
		lastBreakAt = now;
		if (inSession(now)) blocks++;
		else {
			pendingBlocks.add(now);
			if (pendingBlocks.size() > 400) pendingBlocks.remove(0);
		}
	}

	/** True while the player counts as foraging. */
	public boolean isForaging(long now) {
		long end = Math.max(1, endMinutes.getAsInt()) * 60_000L;
		return lastBreakAt > 0 && now - lastBreakAt <= end;
	}

	/** True if a tree block was broken in the last {@link #RECENT_MS}. */
	public boolean brokeRecently(long now) {
		return lastBreakAt > 0 && now - lastBreakAt <= RECENT_MS;
	}

	public long lastBreakAt() {
		return lastBreakAt;
	}

	/** A chat line (with its hover text). Returns true if it was a foraging line that was counted. */
	public boolean onChat(String line, String hover, long now) {
		ForagingText.TreeGift g = ForagingText.gift(line, hover);
		if (g != null) {
			dev.tige.coaltracker.health.Health.hit("chat.forage.gift");
			if (!isForaging(now)) return false;
			lastGiftAt = now;
			if (inSession(now)) apply(g);
			else {
				pendingGifts.add(g);
				pendingGiftTimes.add(new long[]{now});
				if (pendingGifts.size() > 50) {
					pendingGifts.remove(0);
					pendingGiftTimes.remove(0);
				}
			}
			return true;
		}
		if (lastGiftAt > 0 && now - lastGiftAt <= EXTRA_WINDOW_MS && inSession(now)) {
			ForagingText.Extra e = ForagingText.extra(line);
			if (e != null) {
				dev.tige.coaltracker.health.Health.hit("chat.forage.extra");
				(e.creature() ? creatures : bonusDrops).merge(e.name(), 1L, Long::sum);
				return true;
			}
		}
		return false;
	}

	private void apply(ForagingText.TreeGift g) {
		trees++;
		percentSum += g.percent();
		byTree.merge(g.tree(), 1L, Long::sum);
		for (var r : g.rewards().entrySet()) rewards.merge(r.getKey(), r.getValue(), Long::sum);
		lastTree = g.tree();
		lastPercent = g.percent();
	}

	/** A foraging session began (or the session became a foraging one). Blocks and gifts of the last minute are carried in. */
	public void startSession(long now) {
		clear();
		sessionStart = now;
		for (long t : pendingBlocks) if (now - t <= CARRY_MS) blocks++;
		for (int i = 0; i < pendingGifts.size(); i++) if (now - pendingGiftTimes.get(i)[0] <= CARRY_MS) apply(pendingGifts.get(i));
		pendingBlocks.clear();
		pendingGifts.clear();
		pendingGiftTimes.clear();
	}

	/** The session is no longer a foraging session. */
	public void endSession() {
		clear();
		sessionStart = Long.MAX_VALUE;
	}

	private void clear() {
		blocks = trees = 0;
		percentSum = 0;
		byTree.clear();
		rewards.clear();
		bonusDrops.clear();
		creatures.clear();
		lastTree = null;
		lastPercent = 0;
	}

	public long blocks() { return blocks; }
	public long trees() { return trees; }
	public double averagePercent() { return trees == 0 ? 0 : percentSum / trees; }
	public Map<String, Long> byTree() { return byTree; }
	public Map<String, Long> rewards() { return rewards; }
	public Map<String, Long> bonusDrops() { return bonusDrops; }
	public Map<String, Long> creatures() { return creatures; }
	public String lastTree() { return lastTree; }
	public double lastPercent() { return lastPercent; }

	/** Total of one reward from tree gifts this session ("Foraging Experience", "Forest Essence"...). */
	public long reward(String name) {
		return rewards.getOrDefault(name, 0L);
	}

	/** Every kind of Whispers together (Forest Whispers on Galatea, Desert Whispers in Torrhus Canyon). */
	public long whispers() {
		long n = 0;
		for (var e : rewards.entrySet()) if (e.getKey().endsWith("Whispers")) n += e.getValue();
		return n;
	}

	public long bonusDropCount() {
		long n = 0;
		for (long v : bonusDrops.values()) n += v;
		return n;
	}

	/** The session file's "foraging" part. */
	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("version", 1);
		o.addProperty("detection", "tree blocks broken on foraging islands");
		o.addProperty("blocks", blocks);
		o.addProperty("trees", trees);
		o.addProperty("averagePercent", Math.round(averagePercent() * 10) / 10.0);
		o.addProperty("whispers", whispers());
		o.add("byTree", map(byTree));
		o.add("giftRewards", map(rewards));
		o.add("bonusDrops", map(bonusDrops));
		o.add("creatures", map(creatures));
		return o;
	}

	private static JsonObject map(Map<String, Long> m) {
		JsonObject o = new JsonObject();
		for (var e : m.entrySet()) o.addProperty(e.getKey(), e.getValue());
		return o;
	}
}
