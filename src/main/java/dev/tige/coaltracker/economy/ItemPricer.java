package dev.tige.coaltracker.economy;

import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.sacks.SackValue;

/**
 * The one rule for what an item is worth when sold (audit A7, Tige's choice of 2026-12-04). Used by Sacks,
 * Storage, Treasure Chests, Rare Drops, Slayer, Dungeons, Diana, Minions and the other-drops value:
 * <ol>
 * <li>Tracked mining materials follow their own selling setting (Hard Stone stays Concentrated Stone / Silex).</li>
 * <li>NPC mode: the NPC price.</li>
 * <li>Otherwise the Bazaar price for the price setting (instasell or sell offer) with the Bazaar tax taken off,
 * but never less than the NPC price.</li>
 * <li>Not on the Bazaar: the last Auction House lowest BIN read, else the NPC price.</li>
 * </ol>
 * Hours to Afford keeps buy prices, since there it is a cost.
 */
public final class ItemPricer {
	private ItemPricer() {}

	/** The price of one item with this SkyBlock id, or null when nothing prices it. */
	public static SackValue.Price price(String id) {
		if (id == null || id.isEmpty()) return null;
		PriceManager pm = Mod.PRICES;
		for (Material m : MaterialRegistry.ALL) {
			long units = m.unitsFor(id);
			if (units <= 0) continue;
			PriceManager.Valuation v = pm.chosen(m);
			if (v.perUnit() > 0) return new SackValue.Price(v.perUnit() * units, v.source() == null ? "Bazaar" : v.source());
		}
		PriceMode mode = Mod.cfg.priceMode;
		double npc = dev.tige.coaltracker.sacks.Sacks.index().npc(id);
		BazaarPrices.Quote q = pm.bazaar.quote(id);
		double keep = 1 - Math.max(0, Math.min(100, Mod.cfg.bazaarTaxPercent)) / 100.0;
		double bz = q == null ? 0 : (mode == PriceMode.SELL_OFFER ? q.buy() : q.sell()) * keep;
		SackValue.Price p = SackValue.pick(bz, npc, mode == PriceMode.NPC);
		if (mode == PriceMode.NPC || bz > 0) return p;
		Double bin = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.lowestBin(id);
		if (bin != null && bin > 0 && bin > npc) return new SackValue.Price(bin, "AH");
		return p;
	}

	/** Coins for one item, 0 when unknown. */
	public static double each(String id) {
		SackValue.Price p = price(id);
		return p == null ? 0 : p.each();
	}
}
