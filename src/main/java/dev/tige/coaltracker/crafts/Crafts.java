package dev.tige.coaltracker.crafts;

import dev.tige.coaltracker.backpacks.StorageMemory;
import dev.tige.coaltracker.backpacks.StorageStore;
import dev.tige.coaltracker.collections.CollectionCatalog;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.economy.BazaarPrices;
import dev.tige.coaltracker.goals.CollectionTotals;
import dev.tige.coaltracker.itemlist.ItemList;
import dev.tige.coaltracker.itemlist.ItemRepo;
import dev.tige.coaltracker.sacks.SackStore;
import dev.tige.coaltracker.sacks.Sacks;
import dev.tige.coaltracker.upgrade.Upgrades;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Game glue for the craft profit finder (3.31.0): builds {@link CraftPrices} from the mod's own prices, the
 * item list's recipes, the collection tiers read from menus and the Storage + Sacks memory. Read only.
 */
public final class Crafts {
	private Crafts() {}

	private static CraftPrices cached;
	private static String cachedKey = "";
	private static ItemRepo cachedRepo;

	public static CraftPrices.Buy buyMode() {
		return "INSTABUY".equals(Mod.cfg.craftBuy) ? CraftPrices.Buy.INSTABUY : CraftPrices.Buy.BUY_ORDER;
	}

	public static CraftPrices.Sell sellMode() {
		Config.PriceMode m = Mod.cfg.priceMode;
		return m == Config.PriceMode.SELL_OFFER ? CraftPrices.Sell.SELL_OFFER : m == Config.PriceMode.NPC ? CraftPrices.Sell.NPC : CraftPrices.Sell.INSTASELL;
	}

	private static String collectionsKey() {
		if (Mod.collections == null) return "0";
		long sum = 0;
		var r = Mod.collections.readings();
		for (var e : r.values()) sum += e.readAt();
		return r.size() + ":" + sum;
	}

	/** The pricer for the current settings and prices; rebuilt only when one of them changed. */
	public static synchronized CraftPrices prices() {
		ItemRepo repo = ItemList.repo();
		Config c = Mod.cfg;
		String key = buyMode() + "|" + sellMode() + "|" + c.bazaarTaxPercent + "|" + c.craftSubCraft + "|" + c.craftHideLocked + "|" + c.craftMinWeekly + "|"
				+ Mod.PRICES.bazaar.fetchedAt() + "|" + Upgrades.AUCTIONS.fetchedAt() + "|" + collectionsKey();
		if (cached == null || repo != cachedRepo || !key.equals(cachedKey)) {
			cached = pricer(repo, buyMode());
			cachedRepo = repo;
			cachedKey = key;
			rankKey = "";
			tips.clear();
			baitBoxes.clear();
		}
		return cached;
	}

	private static CraftPrices pricer(ItemRepo repo, CraftPrices.Buy buy) {
		Config c = Mod.cfg;
		Map<String, Integer> tiers = tiers();
		return new CraftPrices(repo, Crafts::quote, id -> Upgrades.AUCTIONS.lowestBin(id), id -> Sacks.index().npc(id),
				text -> CraftUnlock.state(CraftUnlock.parse(text), reached(tiers, CraftUnlock.parse(text))), Crafts::volume,
				new CraftPrices.Settings(buy, sellMode(), c.bazaarTaxPercent, c.craftSubCraft, c.craftHideLocked, c.craftMinWeekly));
	}

	private static final Map<CraftPrices.Buy, List<BaitBoxes.Box>> baitBoxes = new EnumMap<>(CraftPrices.Buy.class);

	/** Bait Boxes priced with a way of buying (S27); kept until prices or settings change. */
	public static synchronized List<BaitBoxes.Box> baitBoxes(CraftPrices.Buy buy) {
		CraftPrices now = prices();
		return baitBoxes.computeIfAbsent(buy, b -> BaitBoxes.of(cachedRepo, b == buyMode() ? now : pricer(cachedRepo, b)));
	}

	private static CraftPrices.Quote quote(String id) {
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
		return q == null ? null : new CraftPrices.Quote(q.sell(), q.buy());
	}

	public static CraftPrices.Volume volume(String id) {
		BazaarPrices.Volume v = Mod.PRICES.bazaar.volume(id);
		return v == null ? null : new CraftPrices.Volume(v.sellWeek(), v.buyWeek());
	}

	/** Tier reached per collection name (lower case), from the collection menus the player opened. */
	private static Map<String, Integer> tiers() {
		Map<String, Integer> out = new HashMap<>();
		if (Mod.collections == null) return out;
		for (Map.Entry<String, CollectionTotals.Reading> e : Mod.collections.readings().entrySet()) {
			CollectionCatalog.Entry entry = CollectionCatalog.byId(e.getKey());
			if (entry == null || e.getValue() == null) continue;
			out.put(entry.name().toLowerCase(java.util.Locale.ROOT), entry.tierAt(e.getValue().total()));
		}
		return out;
	}

	private static Integer reached(Map<String, Integer> tiers, CraftUnlock.Need need) {
		if (need == null) return null;
		return tiers.get(need.collection().toLowerCase(java.util.Locale.ROOT));
	}

	public static CraftPrices.Filter filter() {
		Config c = Mod.cfg;
		return new CraftPrices.Filter(c.craftCrafts, c.craftShops, c.craftBazaarOnly, c.craftMinWeekly, c.craftHideUnknown);
	}

	private static List<CraftPrices.Rank> rankCache = List.of();
	private static String rankKey = "";
	private static long stockAt;

	/** The ranking for the page, redone only when prices, settings or (every 10 s) the stock changed. */
	public static synchronized List<CraftPrices.Rank> ranking() {
		CraftPrices cp = prices();
		Config c = Mod.cfg;
		long now = System.currentTimeMillis();
		String key = cachedKey + "|" + filter() + "|" + c.craftFromStock + "|" + Mod.PROFILE.currentId();
		if (!key.equals(rankKey) || (c.craftFromStock && now - stockAt > 10_000)) {
			rankCache = c.craftFromStock ? cp.fromStock(stock(Mod.PROFILE.currentId()), filter()) : cp.rank(filter());
			rankKey = key;
			stockAt = now;
		}
		return rankCache;
	}

	/** Redo the ranking now (a setting changed). */
	public static synchronized void rerank() {
		rankKey = "";
	}

	/** Items owned on a profile: storage pages, inventory and sacks, as last seen. */
	public static Map<String, Long> stock(String profile) {
		Map<String, Long> out = new HashMap<>();
		for (StorageStore.Page p : StorageMemory.STORE.pages(profile))
			for (StorageStore.Slot s : p.slots()) if (s.id() != null) out.merge(s.id(), (long) s.count(), Long::sum);
		for (SackStore.Reading r : Sacks.STORE.sacks(profile).values())
			for (Map.Entry<String, Long> e : r.items().entrySet()) out.merge(e.getKey(), e.getValue(), Long::sum);
		return out;
	}

	private static final Map<String, String> tips = new HashMap<>();

	/** Item list tooltip line ("Craft cost: 12.3k · profit +1.2k"), or null. Kept until prices change. */
	public static synchronized String tooltip(String id) {
		if (!Mod.cfg.craftTooltip || Mod.PRICES.bazaar.fetchedAt() == 0) return null;
		CraftPrices cp = prices();
		if (tips.containsKey(id)) return tips.get(id);
		String line = line(cp.bestCraft(id));
		tips.put(id, line);
		return line;
	}

	private static String line(CraftPrices.Rank k) {
		if (k == null) return null;
		return "§7Craft cost: §6" + dev.tige.coaltracker.core.TextUtil.fmt(k.cost()) + " §8· §7profit: " + (k.profit() >= 0 ? "§a+" : "§c")
				+ dev.tige.coaltracker.core.TextUtil.fmt(k.profit());
	}
}
