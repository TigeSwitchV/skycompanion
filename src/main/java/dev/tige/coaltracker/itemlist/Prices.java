package dev.tige.coaltracker.itemlist;

import dev.tige.coaltracker.backpacks.StorageMemory;
import dev.tige.coaltracker.backpacks.StorageStore;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.economy.BazaarPrices;
import dev.tige.coaltracker.sacks.SackStore;
import dev.tige.coaltracker.sacks.Sacks;
import dev.tige.coaltracker.upgrade.Upgrades;

import java.util.ArrayList;
import java.util.List;

/**
 * Prices and "you have" counts for item list tooltips (3.21.0). Uses only what the mod already
 * reads: Bazaar quotes, NPC prices, the last Auction House lowest-BIN read, and the Storage and
 * Sacks memory. Nothing new is fetched for a tooltip.
 */
final class Prices {
	private Prices() {}

	/** One number for sorting by price: Bazaar instant-buy, else lowest BIN, else NPC. 0 when unknown. */
	static double sortValue(RepoItem it) {
		String id = it.priceId();
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
		if (q != null && q.buy() > 0) return q.buy();
		Double bin = Upgrades.AUCTIONS.lowestBin(id);
		if (bin != null && bin > 0) return bin;
		return Sacks.index().npc(id);
	}

	static List<String> lines(RepoItem it) {
		List<String> out = new ArrayList<>();
		String id = it.priceId();
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
		if (q != null) {
			out.add("§7Bazaar buy: §6" + coins(q.buy()) + " §8· §7sell: §6" + coins(q.sell()));
		}
		Double bin = Upgrades.AUCTIONS.lowestBin(id);
		if (bin != null && bin > 0) {
			long at = Upgrades.AUCTIONS.fetchedAt();
			out.add("§7Lowest BIN: §6" + coins(bin) + (at > 0 ? " §8(" + ago(System.currentTimeMillis() - at) + ")" : ""));
		}
		double npc = Sacks.index().npc(id);
		if (npc > 0) out.add("§7NPC sell: §6" + coins(npc));
		String craft = dev.tige.coaltracker.crafts.Crafts.tooltip(it.id());
		if (craft != null) out.add(craft);
		long[] own = owned(it.id());
		if (own[0] + own[1] > 0) {
			StringBuilder s = new StringBuilder("§7You have: §f").append(String.format("%,d", own[0] + own[1]));
			if (own[0] > 0 && own[1] > 0) s.append(" §8(").append(String.format("%,d", own[0])).append(" storage, ").append(String.format("%,d", own[1])).append(" sacks)");
			else s.append(own[1] > 0 ? " §8(sacks)" : " §8(storage)");
			out.add(s.toString());
		}
		return out;
	}

	/** {in storage pages and inventory, in sacks} on the current profile, as last seen. */
	static long[] owned(String id) {
		String profile = Mod.PROFILE.currentId();
		long storage = 0, sacks = 0;
		for (StorageStore.Page p : StorageMemory.STORE.pages(profile))
			for (StorageStore.Slot s : p.slots()) if (id.equals(s.id())) storage += s.count();
		for (SackStore.Reading r : Sacks.STORE.sacks(profile).values()) sacks += r.items().getOrDefault(id, 0L);
		return new long[]{storage, sacks};
	}

	private static String coins(double v) {
		return v >= 1000 ? TextUtil.fmt(v) : v >= 10 ? String.format("%.0f", v) : String.format("%.1f", v);
	}

	private static String ago(long ms) {
		long m = ms / 60_000;
		if (m < 60) return m + "m ago";
		if (m < 48 * 60) return m / 60 + "h ago";
		return m / 1440 + "d ago";
	}
}
