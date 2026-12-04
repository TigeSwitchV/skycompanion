package dev.tige.coaltracker.forge;

import dev.tige.coaltracker.itemlist.ItemRepo;
import dev.tige.coaltracker.itemlist.Recipe;
import dev.tige.coaltracker.itemlist.RepoItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Prices forge recipes (3.25.0). Pure: the game glue passes the price lookups, so this is tested.
 * <ul>
 *   <li>Inputs: Bazaar at the chosen buying price (buy order = the Bazaar's sell price, instabuy = its buy
 *   price), else the Auction House lowest BIN; coins as they are.</li>
 *   <li>Output: Bazaar per the selling setting (instasell or sell offer), else lowest BIN, else NPC.</li>
 *   <li>Time: the repo's recipe time minus Quick Forge.</li>
 * </ul>
 * Recipes and names come from the NEU repo the item list already keeps.
 */
public final class ForgePrices implements ForgeBook.Pricer {
	/** Bazaar quote: sell = instasell price, buy = instabuy price (as Hypixel's quick_status names them). */
	public record Quote(double sell, double buy) {}

	public enum Buy { BUY_ORDER, INSTABUY }

	public enum Sell { INSTASELL, SELL_OFFER, NPC }

	/** Where a price came from, for the page. */
	public enum Source { BAZAAR, AUCTION, NPC, COINS, NONE }

	private final ItemRepo repo;
	private final Function<String, Quote> bazaar;
	private final Function<String, Double> bin;
	private final Function<String, Double> npc;
	private final Buy buy;
	private final Sell sell;
	private final double quickForge;
	private final Map<String, String> byName = new HashMap<>();

	/** @param quickForgePct Quick Forge time cut in percent (30 at level 20). */
	public ForgePrices(ItemRepo repo, Function<String, Quote> bazaar, Function<String, Double> bin, Function<String, Double> npc,
					   Buy buy, Sell sell, double quickForgePct) {
		this.repo = repo;
		this.bazaar = bazaar;
		this.bin = bin;
		this.npc = npc;
		this.buy = buy;
		this.sell = sell;
		this.quickForge = Math.max(0, Math.min(90, quickForgePct)) / 100.0;
		for (RepoItem it : repo.all()) {
			if (forgeRecipe(it.id()) == null) continue;
			byName.putIfAbsent(key(it.plain()), it.id());
		}
	}

	/** Without the gemstone icons (private-use glyphs such as \ue00d) the menu font cannot draw. */
	public static String clean(String name) {
		return name == null ? "" : name.replaceAll("[\\uE000-\\uF8FF]", "").trim();
	}

	static String key(String name) {
		String s = clean(name);
		// "Refined Mithril x2" or "2x Refined Mithril", if the tab ever shows amounts.
		s = s.replaceFirst("\\s+x\\d+$", "").replaceFirst("^\\d+x\\s+", "");
		return s.toLowerCase(Locale.ROOT);
	}

	/** The first forge recipe that makes this item, or null. */
	public Recipe.Forge forgeRecipe(String id) {
		for (Recipe r : repo.recipesFor(id)) if (r instanceof Recipe.Forge f && f.output().equals(id)) return f;
		return null;
	}

	@Override
	public String idOf(String name) {
		return byName.get(key(name));
	}

	public String nameOf(String id) {
		RepoItem it = repo.get(id);
		return it == null ? id : clean(it.plain());
	}

	private String priceId(String id) {
		RepoItem it = repo.get(id);
		return it == null ? id : it.priceId();
	}

	/** One unit at the buying price, with its source. NaN when nobody sells it. */
	public double buyUnit(String id) {
		String pid = priceId(id);
		Quote q = bazaar.apply(pid);
		if (q != null) {
			double v = buy == Buy.INSTABUY ? q.buy() : q.sell();
			if (v > 0) return v;
			if (q.buy() > 0) return q.buy();
		}
		Double b = bin.apply(pid);
		return b != null && b > 0 ? b : Double.NaN;
	}

	/** One unit at the selling price. NaN when unpriced. */
	public double sellUnit(String id) {
		String pid = priceId(id);
		Quote q = bazaar.apply(pid);
		Double n = npc.apply(pid);
		double npcV = n == null ? 0 : n;
		if (q != null) {
			double v = switch (sell) {
				case INSTASELL -> q.sell();
				case SELL_OFFER -> q.buy();
				case NPC -> npcV;
			};
			if (v > 0) return v;
			if (q.sell() > 0) return q.sell();
		}
		Double b = bin.apply(pid);
		if (b != null && b > 0) return b;
		return npcV > 0 ? npcV : Double.NaN;
	}

	public Source sellSource(String id) {
		String pid = priceId(id);
		Quote q = bazaar.apply(pid);
		if (q != null && (q.sell() > 0 || q.buy() > 0)) return Source.BAZAAR;
		Double b = bin.apply(pid);
		if (b != null && b > 0) return Source.AUCTION;
		Double n = npc.apply(pid);
		return n != null && n > 0 ? Source.NPC : Source.NONE;
	}

	/** One input line priced. */
	public record Line(String id, String name, double amount, double coins, Source source) {}

	public List<Line> inputs(String id) {
		Recipe.Forge f = forgeRecipe(id);
		if (f == null) return List.of();
		List<Line> out = new ArrayList<>();
		for (Recipe.Ingredient in : f.items()) {
			if (in.coins()) {
				out.add(new Line(in.id(), "Coins", in.amount(), in.amount(), Source.COINS));
				continue;
			}
			double u = buyUnit(in.id());
			String pid = priceId(in.id());
			Source s = Double.isNaN(u) ? Source.NONE : bazaar.apply(pid) != null ? Source.BAZAAR : Source.AUCTION;
			out.add(new Line(in.id(), nameOf(in.id()), in.amount(), Double.isNaN(u) ? Double.NaN : u * in.amount(), s));
		}
		return out;
	}

	@Override
	public ForgeBook.Cost cost(String id) {
		Recipe.Forge f = forgeRecipe(id);
		if (f == null) return ForgeBook.Cost.UNKNOWN;
		double c = 0;
		boolean complete = true;
		for (Line l : inputs(id)) {
			if (Double.isNaN(l.coins())) complete = false;
			else c += l.coins();
		}
		return new ForgeBook.Cost(c, complete);
	}

	@Override
	public double value(String id) {
		Recipe.Forge f = forgeRecipe(id);
		int count = f == null ? 1 : Math.max(1, f.count());
		double u = sellUnit(id);
		return Double.isNaN(u) ? Double.NaN : u * count;
	}

	@Override
	public long durationMs(String id) {
		Recipe.Forge f = forgeRecipe(id);
		if (f == null || f.seconds() <= 0) return 0;
		return Math.round(f.seconds() * 1000.0 * (1 - quickForge));
	}

	// ---- "What to forge" ---------------------------------------------------------------------------

	/** One recipe in the ranking. */
	public record Rank(String id, String name, double cost, boolean costComplete, double value, Source sellSource, long durationMs,
					   double profit, double perHour) {}

	/** Every forge recipe with a price on both sides, best profit per slot-hour first. */
	public List<Rank> rank(boolean bazaarOnly, boolean completeOnly) {
		return rank(bazaarOnly, completeOnly, false);
	}

	/** @param byForge sort by profit per forge instead of per slot-hour. */
	public List<Rank> rank(boolean bazaarOnly, boolean completeOnly, boolean byForge) {
		List<Rank> out = new ArrayList<>();
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (RepoItem it : repo.all()) {
			String id = it.id();
			if (!seen.add(id) || forgeRecipe(id) == null) continue;
			ForgeBook.Cost c = cost(id);
			double v = value(id);
			if (Double.isNaN(c.coins()) || Double.isNaN(v)) continue;
			if (completeOnly && !c.complete()) continue;
			Source src = sellSource(id);
			if (bazaarOnly && src != Source.BAZAAR) continue;
			long d = durationMs(id);
			double profit = v - c.coins();
			double ph = d > 0 ? profit / (d / 3_600_000.0) : Double.NaN;
			out.add(new Rank(id, clean(it.plain()), c.coins(), c.complete(), v, src, d, profit, ph));
		}
		out.sort((a, b) -> {
			if (byForge) return Double.compare(b.profit(), a.profit());
			double x = Double.isNaN(a.perHour()) ? a.profit() : a.perHour(), y = Double.isNaN(b.perHour()) ? b.profit() : b.perHour();
			return Double.compare(y, x);
		});
		return out;
	}
}
