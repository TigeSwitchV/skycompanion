package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Counts blocks that disappeared next to the player while they were mining, by block type.
 * This is an observation, not a certainty: a block another player breaks right beside you while
 * you mine is counted too. No game classes, so it is unit tested.
 */
public final class BlockCounter {
	/** The same block reported twice within this time is one break. */
	static final long SAME_BLOCK_MS = 250;

	/** Vanilla block names that are one SkyBlock material when mined. Others are counted but not matched. */
	private static final Map<String, String> ORE = Map.ofEntries(
			Map.entry("coal_ore", "COAL"), Map.entry("deepslate_coal_ore", "COAL"),
			Map.entry("copper_ore", "COPPER"), Map.entry("deepslate_copper_ore", "COPPER"),
			Map.entry("iron_ore", "IRON"), Map.entry("deepslate_iron_ore", "IRON"),
			Map.entry("gold_ore", "GOLD"), Map.entry("deepslate_gold_ore", "GOLD"),
			Map.entry("redstone_ore", "REDSTONE"), Map.entry("deepslate_redstone_ore", "REDSTONE"),
			Map.entry("lapis_ore", "LAPIS"), Map.entry("deepslate_lapis_ore", "LAPIS"),
			Map.entry("diamond_ore", "DIAMOND"), Map.entry("deepslate_diamond_ore", "DIAMOND"),
			Map.entry("emerald_ore", "EMERALD"), Map.entry("deepslate_emerald_ore", "EMERALD"),
			Map.entry("nether_quartz_ore", "QUARTZ"), Map.entry("obsidian", "OBSIDIAN"));

	private final Map<String, Long> byBlock = new LinkedHashMap<>();
	private final Map<Long, Long> recent = new HashMap<>();
	private long total = 0;
	private boolean hookSeen = false;

	public long total() { return total; }
	public Map<String, Long> byBlock() { return byBlock; }
	/** True once the game has reported any block change through the hook, so "0 blocks" can be trusted. */
	public boolean hookSeen() { return hookSeen; }
	public void markHookSeen() { hookSeen = true; }

	public void reset() {
		byBlock.clear();
		recent.clear();
		total = 0;
	}

	/** The player mined a block close by ({@link BreakCheck}). Returns true if this counted as a new block break. */
	public boolean onMined(String block, long posKey, long now) {
		Long last = recent.get(posKey);
		if (last != null && now - last < SAME_BLOCK_MS) return false;
		if (recent.size() > 512) recent.values().removeIf(t -> now - t >= SAME_BLOCK_MS);
		recent.put(posKey, now);
		total++;
		byBlock.merge(block, 1L, Long::sum);
		return true;
	}

	/**
	 * Takes back a break the server refused (M30, 4.0.0-beta.31): the client broke the block, the server put it back.
	 * The spot is forgotten so mining the block again counts once.
	 */
	public void unMined(String block, long posKey) {
		Long n = byBlock.get(block);
		if (n == null || n <= 0 || total <= 0) return;
		if (n == 1) byBlock.remove(block);
		else byBlock.put(block, n - 1);
		total--;
		recent.remove(posKey);
	}

	/** Blocks of the kinds that drop this material, or 0 if the mod does not know which blocks do. */
	public long blocksFor(Material m) {
		long n = 0;
		for (Map.Entry<String, Long> e : byBlock.entrySet()) if (m.key.equals(ORE.get(e.getKey()))) n += e.getValue();
		return n;
	}

	/** One line of the fortune table. Fortune is what the drop count implies when a block drops one item at no fortune. */
	public record Estimate(Material material, long blocks, long items, double itemsPerBlock, double impliedFortune) {}

	/** Items per block for every material whose blocks were seen at least {@code minBlocks} times. */
	public List<Estimate> estimates(Stats st, int minBlocks) {
		List<Estimate> out = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) {
			long blocks = blocksFor(m), items = st.units[m.index];
			if (blocks < minBlocks || items <= 0) continue;
			double per = (double) items / blocks;
			out.add(new Estimate(m, blocks, items, per, Math.max(0, (per - 1) * 100)));
		}
		return out;
	}
}
