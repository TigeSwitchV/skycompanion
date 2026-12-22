package dev.tige.coaltracker.crafts;

import dev.tige.coaltracker.itemlist.ItemRepo;
import dev.tige.coaltracker.itemlist.Recipe;
import dev.tige.coaltracker.itemlist.RepoItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Craft profit finder (3.31.0, Tige's pick of idea E13 on 2026-11-29). Pure: the game glue passes the price,
 * volume, unlock and stock lookups, so all of it is tested.
 * <ul>
 *   <li>Recipes: crafting grids and NPC shop trades from the NEU repo the item list keeps.</li>
 *   <li>Ingredients: the cheapest way to get one, out of buying it (Bazaar per the buying setting, else the
 *   Auction House lowest BIN), crafting it, or buying it from an NPC, looked up to {@link #MAX_DEPTH} levels
 *   deep (Tige's answer 4).</li>
 *   <li>Output: Bazaar per the selling setting after Bazaar tax, else lowest BIN after Auction House fees,
 *   and the NPC price when that pays more.</li>
 * </ul>
 * Nothing here crafts, buys or opens anything; it only ranks.
 */
public final class CraftPrices {
	public record Quote(double sell, double buy) {}

	public enum Buy { BUY_ORDER, INSTABUY }

	public enum Sell { INSTASELL, SELL_OFFER, NPC }

	/** How one unit is got or sold. */
	public enum Source { BAZAAR, AUCTION, NPC, CRAFT, SHOP, COINS, NONE }

	public enum Kind { CRAFT, SHOP }

	/** Whether the collection a recipe needs is reached: from collection menus the player opened. */
	public enum Unlock { OPEN, LOCKED, UNKNOWN }

	/** How deep ingredients are crafted when that is cheaper (item, its ingredients, theirs). */
	public static final int MAX_DEPTH = 3;

	/** @param minWeekly Bazaar items moving fewer than this a week are not bought or sold (0 = off) */
	public record Settings(Buy buy, Sell sell, double bazaarTaxPct, boolean subCraft, boolean hideLocked, long minWeekly) {}

	private final ItemRepo repo;
	private final Function<String, Quote> bazaar;
	private final Function<String, Double> bin;
	private final Function<String, Double> npc;
	private final Function<String, Unlock> unlock;
	private final Function<String, Volume> volume;
	private final Settings s;
	private final Map<String, Got> acquired = new HashMap<>();

	/**
	 * @param unlock unlock state for a recipe's craft text ("Requires: Coal III"); null = always open
	 */
	public CraftPrices(ItemRepo repo, Function<String, Quote> bazaar, Function<String, Double> bin, Function<String, Double> npc,
					   Function<String, Unlock> unlock, Function<String, Volume> volume, Settings settings) {
		this.repo = repo;
		this.bazaar = bazaar;
		this.bin = bin;
		this.npc = npc;
		this.unlock = unlock == null ? t -> Unlock.OPEN : unlock;
		this.volume = volume == null ? id -> null : volume;
		this.s = settings;
	}

	public Settings settings() { return s; }

	public String nameOf(String id) {
		RepoItem it = repo.get(id);
		return it == null ? id : clean(it.plain());
	}

	/** Without the private-use glyphs (gemstone icons) the menu font cannot draw. */
	public static String clean(String name) {
		return name == null ? "" : name.replaceAll("[\\uE000-\\uF8FF]", "").trim();
	}

	private String priceId(String id) {
		RepoItem it = repo.get(id);
		return it == null ? id : it.priceId();
	}

	// ---- prices of one unit -----------------------------------------------------------------------

	/** One unit bought at the buying price, NaN when nobody sells it. */
	public double buyUnit(String id) {
		String pid = priceId(id);
		Quote q = bazaar.apply(pid);
		if (q != null) {
			// A buy order fills from instasellers, an instabuy from sell offers.
			Volume vol = volume.apply(pid);
			if (s.minWeekly > 0 && vol != null && (s.buy == Buy.INSTABUY ? vol.buyWeek() : vol.sellWeek()) < s.minWeekly) return Double.NaN;
			double v = s.buy == Buy.INSTABUY ? q.buy() : q.sell();
			if (v > 0) return v;
			if (q.buy() > 0) return q.buy();
		}
		Double b = bin.apply(pid);
		return b != null && b > 0 ? b : Double.NaN;
	}

	private Source buySource(String id) {
		Quote q = bazaar.apply(priceId(id));
		return q != null && (q.sell() > 0 || q.buy() > 0) ? Source.BAZAAR : Source.AUCTION;
	}

	/** What a seller keeps of an Auction House sale: listing fee 1% / 2% / 2.5% (10M, 100M) and 1% claim tax from 1M. */
	public static double afterAuctionFees(double price) {
		if (price <= 0) return 0;
		double fee = price < 10_000_000 ? 0.01 : price < 100_000_000 ? 0.02 : 0.025;
		double claim = price >= 1_000_000 ? 0.01 : 0;
		return price * (1 - fee - claim);
	}

	/** One unit sold: coins kept after tax and fees, with where it sells. */
	public record Sale(double coins, Source source) {
		static final Sale NONE = new Sale(Double.NaN, Source.NONE);
	}

	public Sale sellUnit(String id) {
		String pid = priceId(id);
		Double n = npc.apply(pid);
		double npcV = n == null ? 0 : n;
		Quote q = bazaar.apply(pid);
		double keep = 1 - Math.max(0, Math.min(100, s.bazaarTaxPct)) / 100.0;
		Sale best = Sale.NONE;
		if (q != null && s.sell != Sell.NPC) {
			double v = s.sell == Sell.SELL_OFFER ? q.buy() : q.sell();
			if (v <= 0) v = q.sell();
			if (v > 0) best = new Sale(v * keep, Source.BAZAAR);
		} else if (q == null) {
			Double b = bin.apply(pid);
			if (b != null && b > 0 && s.sell != Sell.NPC) best = new Sale(afterAuctionFees(b), Source.AUCTION);
		}
		if (npcV > 0 && (Double.isNaN(best.coins()) || npcV > best.coins())) best = new Sale(npcV, Source.NPC);
		return best;
	}

	// ---- cheapest way to get one unit ------------------------------------------------------------

	/** One unit got the cheapest way, NaN coins when there is none. */
	public record Got(double coins, Source source) {}

	public Got acquire(String id) {
		return acquire(id, 1, new HashSet<>());
	}

	private Got acquire(String id, int depth, Set<String> path) {
		if (Recipe.Ingredient.COINS.equals(id)) return new Got(1, Source.COINS);
		Got memo = depth == 1 ? acquired.get(id) : null;
		if (memo != null) return memo;
		double buy = buyUnit(id);
		Got best = Double.isNaN(buy) ? new Got(Double.NaN, Source.NONE) : new Got(buy, buySource(id));
		if (s.subCraft && depth <= MAX_DEPTH && path.add(id)) {
			for (Recipe r : repo.recipesFor(id)) {
				Option o = option(r, id, depth + 1, path);
				if (o == null || Double.isNaN(o.cost) || o.perCraft <= 0) continue;
				double unit = o.cost / o.perCraft;
				if (Double.isNaN(best.coins()) || unit < best.coins() - 1e-9)
					best = new Got(unit, o.kind == Kind.SHOP ? Source.SHOP : Source.CRAFT);
			}
			path.remove(id);
		}
		if (depth == 1 && path.isEmpty()) acquired.put(id, best);
		return best;
	}

	/** One priced recipe: what it costs once and how many it makes. */
	private record Option(Kind kind, Recipe recipe, double cost, double perCraft, List<Line> lines) {}

	/** One ingredient line priced: amount used per craft, coins for it, how each unit is got. */
	public record Line(String id, String name, double amount, double coins, Source source) {}

	/** Ingredients of a recipe added up (a grid lists the same item in several cells). */
	public static Map<String, Double> ingredients(Recipe r) {
		Map<String, Double> m = new LinkedHashMap<>();
		List<Recipe.Ingredient> list = r instanceof Recipe.Crafting c ? c.grid() : r instanceof Recipe.Shop sh ? sh.cost() : List.of();
		for (Recipe.Ingredient i : list) if (i != null && i.amount() > 0) m.merge(i.id(), i.amount(), Double::sum);
		return m;
	}

	/** Items one craft makes, or 0 when this recipe does not make {@code id}. */
	static double perCraft(Recipe r, String id) {
		if (r instanceof Recipe.Crafting c) return c.output().equals(id) ? Math.max(1, c.count()) : 0;
		if (r instanceof Recipe.Shop sh) return sh.result().id().equals(id) ? Math.max(1, sh.result().amount()) : 0;
		return 0;
	}

	public Unlock unlockOf(Recipe r) {
		if (r instanceof Recipe.Crafting c && c.text() != null && !c.text().isBlank()) return unlock.apply(c.text());
		return Unlock.OPEN;
	}

	private Option option(Recipe r, String id, int depth, Set<String> path) {
		Kind kind = r instanceof Recipe.Crafting ? Kind.CRAFT : r instanceof Recipe.Shop ? Kind.SHOP : null;
		if (kind == null) return null;
		double per = perCraft(r, id);
		if (per <= 0) return null;
		if (s.hideLocked && unlockOf(r) == Unlock.LOCKED) return null;
		Map<String, Double> in = ingredients(r);
		if (in.isEmpty()) return null;
		if (in.size() == 1 && in.containsKey(id)) return null; // makes itself (repo oddities)
		double cost = 0;
		List<Line> lines = new ArrayList<>();
		for (Map.Entry<String, Double> e : in.entrySet()) {
			Got g = depth > 1 && path.contains(e.getKey()) ? new Got(Double.NaN, Source.NONE) : acquire(e.getKey(), depth, path);
			if (depth > 1 && Double.isNaN(g.coins())) return new Option(kind, r, Double.NaN, per, lines);
			double c = g.coins() * e.getValue();
			cost += c;
			lines.add(new Line(e.getKey(), g.source() == Source.COINS ? "Coins" : nameOf(e.getKey()), e.getValue(), c, g.source()));
		}
		return new Option(kind, r, cost, per, lines);
	}

	// ---- ranking ----------------------------------------------------------------------------------

	/**
	 * One recipe in the ranking: cost of one craft, what its output sells for, profit and margin.
	 * {@code stockCrafts} is how many times the player can make it from their own stock (0 when not asked).
	 */
	public record Rank(String id, String name, Kind kind, String shopNpc, Unlock unlock, double count, double cost, double value,
					   Source sellSource, double profit, double margin, Volume volume, List<Line> lines, long stockCrafts) {}

	public record Volume(long sellWeek, long buyWeek) {}

	/** Filters for {@link #rank}; {@code minWeekly} hides Bazaar outputs that sell fewer a week. */
	public record Filter(boolean crafts, boolean shops, boolean bazaarOnly, long minWeekly, boolean hideUnknownUnlock) {}

	/** Weekly items moved on the selling side used: instasell = sellWeek, sell offer = buyWeek. */
	public long weekly(Volume v) {
		if (v == null) return -1;
		return s.sell == Sell.SELL_OFFER ? v.buyWeek() : v.sellWeek();
	}

	/**
	 * Every crafting / NPC shop recipe with a price on both sides, best profit per craft first. One row per item
	 * and kind (its cheapest recipe of that kind).
	 */
	public List<Rank> rank(Filter f) {
		List<Rank> out = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (RepoItem it : repo.all()) {
			String id = it.id();
			if (!seen.add(id)) continue;
			Rank best = null, bestShop = null;
			for (Recipe r : repo.recipesFor(id)) {
				Kind kind = r instanceof Recipe.Crafting ? Kind.CRAFT : r instanceof Recipe.Shop ? Kind.SHOP : null;
				if (kind == null || (kind == Kind.CRAFT && !f.crafts) || (kind == Kind.SHOP && !f.shops)) continue;
				Rank k = rankOne(id, r);
				if (k == null) continue;
				if (kind == Kind.CRAFT && (best == null || k.profit > best.profit)) best = k;
				if (kind == Kind.SHOP && (bestShop == null || k.profit > bestShop.profit)) bestShop = k;
			}
			for (Rank k : new Rank[]{best, bestShop}) if (k != null && passes(k, f)) out.add(k);
		}
		out.sort((a, b) -> Double.compare(b.profit, a.profit));
		return out;
	}

	private boolean passes(Rank k, Filter f) {
		if (f.hideUnknownUnlock && k.unlock == Unlock.UNKNOWN) return false;
		if (f.bazaarOnly) {
			if (k.sellSource != Source.BAZAAR) return false;
			for (Line l : k.lines) if (l.source() == Source.AUCTION) return false;
		}
		if (f.minWeekly > 0 && k.sellSource == Source.BAZAAR) {
			long w = weekly(k.volume);
			if (w >= 0 && w < f.minWeekly) return false;
		}
		return true;
	}

	/** One recipe priced, or null when a side has no price. */
	public Rank rankOne(String id, Recipe r) {
		Unlock u = unlockOf(r);
		if (s.hideLocked && u == Unlock.LOCKED) return null;
		Option o = option(r, id, 1, new HashSet<>());
		if (o == null || Double.isNaN(o.cost)) return null;
		for (Line l : o.lines) if (Double.isNaN(l.coins())) return null;
		// A recipe whose every ingredient is the output's own smaller form bought on the Bazaar is fine;
		// one that only moves the item back and forth (Block of Coal -> Coal) still ranks by its numbers.
		Sale sale = sellUnit(id);
		if (Double.isNaN(sale.coins())) return null;
		double value = sale.coins() * o.perCraft;
		double profit = value - o.cost;
		double margin = o.cost > 0 ? profit / o.cost : Double.NaN;
		String npcId = r instanceof Recipe.Shop sh ? sh.npc() : null;
		return new Rank(id, nameOf(id), o.kind, npcId == null ? null : nameOf(npcId), u, o.perCraft, o.cost, value, sale.source(), profit, margin,
				volume.apply(priceId(id)), List.copyOf(o.lines), 0);
	}

	// ---- from my stock ----------------------------------------------------------------------------

	/**
	 * Recipes the player can make from what they own (only the direct ingredients; coins are not limited).
	 * Profit here is the output's value against selling those ingredients instead, so it says whether
	 * crafting beats selling what you already have.
	 */
	public List<Rank> fromStock(Map<String, Long> stock, Filter f) {
		List<Rank> out = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (RepoItem it : repo.all()) {
			String id = it.id();
			if (!seen.add(id)) continue;
			Rank best = null;
			for (Recipe r : repo.recipesFor(id)) {
				Kind kind = r instanceof Recipe.Crafting ? Kind.CRAFT : r instanceof Recipe.Shop ? Kind.SHOP : null;
				if (kind == null || (kind == Kind.CRAFT && !f.crafts) || (kind == Kind.SHOP && !f.shops)) continue;
				Rank k = stockOne(id, r, stock);
				if (k != null && (best == null || k.profit * k.stockCrafts > best.profit * best.stockCrafts)) best = k;
			}
			if (best != null && passes(best, f)) out.add(best);
		}
		out.sort((a, b) -> Double.compare(b.profit * b.stockCrafts, a.profit * a.stockCrafts));
		return out;
	}

	Rank stockOne(String id, Recipe r, Map<String, Long> stock) {
		double per = perCraft(r, id);
		if (per <= 0) return null;
		Unlock u = unlockOf(r);
		if (s.hideLocked && u == Unlock.LOCKED) return null;
		Map<String, Double> in = ingredients(r);
		if (in.isEmpty() || (in.size() == 1 && in.containsKey(id))) return null;
		long times = Long.MAX_VALUE;
		boolean anyItem = false;
		double cost = 0;
		List<Line> lines = new ArrayList<>();
		for (Map.Entry<String, Double> e : in.entrySet()) {
			if (Recipe.Ingredient.COINS.equals(e.getKey())) {
				cost += e.getValue();
				lines.add(new Line(e.getKey(), "Coins", e.getValue(), e.getValue(), Source.COINS));
				continue;
			}
			anyItem = true;
			long have = stock.getOrDefault(e.getKey(), 0L);
			times = Math.min(times, (long) Math.floor(have / e.getValue()));
			Sale sv = sellUnit(e.getKey());
			if (Double.isNaN(sv.coins())) return null;
			double c = sv.coins() * e.getValue();
			cost += c;
			lines.add(new Line(e.getKey(), nameOf(e.getKey()), e.getValue(), c, sv.source()));
		}
		if (!anyItem || times <= 0 || times == Long.MAX_VALUE) return null;
		Sale sale = sellUnit(id);
		if (Double.isNaN(sale.coins())) return null;
		double value = sale.coins() * per;
		double profit = value - cost;
		Kind kind = r instanceof Recipe.Shop ? Kind.SHOP : Kind.CRAFT;
		String npcId = r instanceof Recipe.Shop sh ? sh.npc() : null;
		return new Rank(id, nameOf(id), kind, npcId == null ? null : nameOf(npcId), u, per, cost, value, sale.source(), profit,
				cost > 0 ? profit / cost : Double.NaN, volume.apply(priceId(id)), List.copyOf(lines), times);
	}

	// ---- cost only (Bait Boxes, S27) ---------------------------------------------------------------

	/** What one craft of an item costs, without a selling side. NaN coins: an ingredient has no price, or the recipe is locked and hidden. */
	public record Cost(double coins, Unlock unlock, List<Line> lines) {}

	/** The cheapest crafting recipe for an item, one the player can make before a locked one; null when it has none. */
	public Cost craftCost(String id) {
		Cost best = null;
		for (Recipe r : repo.recipesFor(id)) {
			if (!(r instanceof Recipe.Crafting)) continue;
			Option o = option(r, id, 1, new HashSet<>());
			Cost c = o == null ? new Cost(Double.NaN, unlockOf(r), List.of()) : new Cost(o.cost / o.perCraft, unlockOf(r), List.copyOf(o.lines));
			if (best == null || better(c, best)) best = c;
		}
		return best;
	}

	private static boolean better(Cost a, Cost b) {
		boolean lockedA = a.unlock == Unlock.LOCKED, lockedB = b.unlock == Unlock.LOCKED;
		if (lockedA != lockedB) return lockedB;
		return Double.isNaN(b.coins) || a.coins < b.coins;
	}

	// ---- tooltip ----------------------------------------------------------------------------------

	/** Cheapest crafting recipe for an item (cost of one craft and its profit), or null. */
	public Rank bestCraft(String id) {
		Rank best = null;
		for (Recipe r : repo.recipesFor(id)) {
			if (!(r instanceof Recipe.Crafting)) continue;
			Rank k = rankOne(id, r);
			if (k != null && (best == null || k.profit > best.profit)) best = k;
		}
		return best;
	}
}
