package dev.tige.coaltracker.analytics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.data.MiningMethod;

/**
 * What one mining session broke and got of its method's own ore (ideas A19 and A20): blocks broken, how many
 * were that ore, how many items those gave and what they sold for. Items per ore block is what fortune and the
 * Mining Fiesta change, whatever the price or speed did. Hard Stone never counts as ore: many blocks drop it.
 * Pure: reads one saved session.
 */
public record OreYield(long activeMs, double blocks, double oreBlocks, double items, double oreCoins, double allCoins) {
	/** Fewer ore blocks than this say nothing about items per block. */
	public static final double MIN_ORE_BLOCKS = 200;

	/** This session's numbers for its method, or null when its blocks were not counted (block hook off, older files). */
	public static OreYield of(SessionSummary s, MiningMethod m) {
		if (s.raw() == null || s.activity() != Activity.MINING || m == null || !m.isGroup()) return null;
		JsonObject eff = obj(s.raw(), "efficiency");
		if (eff == null || (eff.has("blocksSource") && !"block hook".equals(eff.get("blocksSource").getAsString()))) return null;
		Double blocks = num(eff, "blocks");
		Double ore = num(obj(eff, "methodBlocks"), m.label);
		if (ore == null && m == MiningMethod.COAL) ore = num(eff, "coalBlocks"); // files from before 2.16.0
		if (blocks == null || ore == null || blocks <= 0 || ore <= 0) return null;
		double items = 0, coins = 0;
		for (Material mat : MaterialRegistry.ALL) {
			if (mat.activity != Activity.MINING || "HARD_STONE".equals(mat.key) || MiningMethod.ofMaterial(mat.key) != m) continue;
			items += Math.max(0, s.units()[mat.index]);
			coins += Math.max(0, s.coinsByMaterial()[mat.index]);
		}
		return new OreYield(s.activeMs(), blocks, ore, items, coins, s.coins());
	}

	public OreYield plus(OreYield o) {
		return o == null ? this : new OreYield(activeMs + o.activeMs, blocks + o.blocks, oreBlocks + o.oreBlocks, items + o.items,
				oreCoins + o.oreCoins, allCoins + o.allCoins);
	}

	/** Items per ore block, or NaN with too few blocks. */
	public double perBlock() {
		return oreBlocks >= MIN_ORE_BLOCKS ? items / oreBlocks : Double.NaN;
	}

	/** "Coal", "Gems", "Mithril"...: what an ore block of this method gives, for column names. */
	public static String itemName(MiningMethod m) {
		return m == MiningMethod.GEMSTONES ? "Gems" : m == MiningMethod.OTHER ? "Items" : m.label;
	}

	private static JsonObject obj(JsonObject o, String k) {
		return o != null && o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : null;
	}

	private static Double num(JsonObject o, String k) {
		if (o == null || !o.has(k)) return null;
		JsonElement e = o.get(k);
		return e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? (Double) e.getAsDouble() : null;
	}
}
