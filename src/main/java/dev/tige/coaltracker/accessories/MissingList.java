package dev.tige.coaltracker.accessories;

import dev.tige.coaltracker.accessories.AccessoryCatalog.Accessory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Works out which accessories the player is missing and in what order to show them
 * (Tige's request and answers of 2026-11-22). Pure logic, unit tested, and mirrored by the website's
 * {@code services/accessories.ts} (both checked against {@code accessories-golden.json}).
 *
 * <ul>
 * <li>An accessory is covered when it or any higher tier of its family is owned. Tiers of one family
 *     count as one accessory in the owned / total tally.</li>
 * <li>Next tier (default): one row per family, the lowest tier above what is owned.
 *     Max tier only: the family's top tier(s), when not owned.</li>
 * <li>Recombobulate rows: the best owned tier of each family, when it is not recombobulated yet and can be.</li>
 * <li>Magical Power gained = the row's MP minus the MP of the best owned tier of its family (at its recombobulated
 *     rarity when it is recombobulated).</li>
 * <li>Price = lowest Auction House BIN; for a recombobulation the Recombobulator 3000's Bazaar price.
 *     Soulbound accessories have no price, unless "soulbound counts as free".</li>
 * </ul>
 */
public final class MissingList {
	private MissingList() {}

	public static final String RECOMBOBULATOR = "RECOMBOBULATOR_3000";

	public enum Sort {
		CHEAPEST("Cheapest first"), EXPENSIVE("Most expensive first"), COINS_PER_MP("Coins per Accessory Power");

		public final String label;

		Sort(String label) {
			this.label = label;
		}

		public Sort next() {
			return values()[(ordinal() + 1) % values().length];
		}
	}

	public enum Kind { PRICED, FREE_SOULBOUND, NO_LISTING, SOULBOUND }

	public record Options(Sort sort, boolean maxTierOnly, boolean soulboundFree, boolean hideSoulbound, boolean hideRift, boolean showDiscontinued,
						  boolean showRecombs) {
		public static final Options DEFAULTS = new Options(Sort.CHEAPEST, false, false, false, false, false, true);
	}

	/**
	 * One row. {@code recomb}: recombobulate the owned {@code acc} (to {@code tier}) instead of getting a new accessory.
	 * {@code price} is null when it has none; {@code upgradeFrom} names the owned tier a new tier replaces.
	 */
	public record Entry(Accessory acc, Double price, Kind kind, int mpGain, String upgradeFrom, boolean recomb, String tier) {
		/** Coins per Magical Power, or NaN when there is no price or no MP gain. */
		public double coinsPerMp() {
			return price == null || mpGain <= 0 ? Double.NaN : price / mpGain;
		}
	}

	/**
	 * Counts are families (all tiers of an accessory count once). {@code mpToGain}: AP of the rows listed (the next tier of each
	 * family, or its top tier with "max tier only", plus recombs of owned ones). {@code mpToMax} (3.75.0): AP still to gain until
	 * every family is at its best tier, recombobulated when recombs are on; follows the soulbound, Rift and discontinued filters.
	 */
	public record Result(List<Entry> entries, int ownedCount, int activeCount, int missingCount, int recombCount, int mpToGain, double pricedCost, int pricedCount,
						 int mpToMax) {}

	public static boolean covered(AccessoryCatalog cat, String id, Set<String> owned) {
		if (owned.contains(id)) return true;
		for (String h : cat.higher(id)) if (owned.contains(h)) return true;
		return false;
	}

	/** MP an owned accessory gives: at its raised rarity when recombobulated. */
	static int ownedMp(Accessory a, Set<String> recombed) {
		String up = recombed.contains(a.id()) ? AccessoryCatalog.nextTier(a.tier()) : null;
		return up == null ? a.mp() : AccessoryCatalog.magicalPower(a.id(), up);
	}

	public static Result compute(AccessoryCatalog cat, Set<String> owned, Set<String> recombed, Function<String, Double> lowestBin,
								 Double recombPrice, Options opt) {
		Map<String, List<Accessory>> families = new LinkedHashMap<>();
		for (Accessory a : cat.all().values()) families.computeIfAbsent(cat.family(a.id()), k -> new ArrayList<>()).add(a);
		int active = 0, ownedCount = 0, missing = 0, recombs = 0, toMax = 0;
		List<Entry> out = new ArrayList<>();
		for (List<Accessory> fam : families.values()) {
			Accessory bestOwned = null;
			boolean anyActive = false;
			for (Accessory a : fam) {
				if (!cat.discontinued(a.id())) anyActive = true;
				if (owned.contains(a.id()) && (bestOwned == null || ownedMp(a, recombed) > ownedMp(bestOwned, recombed))) bestOwned = a;
			}
			if (anyActive || bestOwned != null) active++;
			if (bestOwned != null) ownedCount++;
			int ownedMp = bestOwned == null ? 0 : ownedMp(bestOwned, recombed);
			int famMax = ownedMp;
			for (Accessory a : fam) {
				if (!owned.contains(a.id()) && !opt.showDiscontinued() && cat.discontinued(a.id())) continue;
				if (opt.hideRift() && a.rift()) continue;
				if (opt.hideSoulbound() && a.isSoulbound()) continue;
				int v = opt.showRecombs() && a.recombTier() != null ? AccessoryCatalog.magicalPower(a.id(), a.recombTier()) : a.mp();
				famMax = Math.max(famMax, v);
			}
			toMax += famMax - ownedMp;

			if (opt.showRecombs() && bestOwned != null && !recombed.contains(bestOwned.id()) && bestOwned.recombTier() != null
					&& !(opt.hideRift() && bestOwned.rift())) {
				int gain = AccessoryCatalog.magicalPower(bestOwned.id(), bestOwned.recombTier()) - ownedMp;
				if (gain > 0) {
					out.add(new Entry(bestOwned, recombPrice != null && recombPrice > 0 ? recombPrice : null,
							recombPrice != null && recombPrice > 0 ? Kind.PRICED : Kind.NO_LISTING, gain, null, true, bestOwned.recombTier()));
					recombs++;
				}
			}

			List<Accessory> uncovered = new ArrayList<>();
			for (Accessory a : fam) if (!covered(cat, a.id(), owned) && (opt.showDiscontinued() || !cat.discontinued(a.id()))) uncovered.add(a);
			if (uncovered.isEmpty()) continue;
			List<Accessory> picks = new ArrayList<>();
			if (opt.maxTierOnly()) {
				for (Accessory a : uncovered) if (cat.higher(a.id()).isEmpty()) picks.add(a);
			} else {
				// lowest tier above what is owned: the uncovered one with the most higher tiers
				Accessory low = null;
				for (Accessory a : uncovered) {
					if (low == null) { low = a; continue; }
					int c = Integer.compare(cat.higher(a.id()).size(), cat.higher(low.id()).size());
					if (c > 0 || (c == 0 && a.id().compareTo(low.id()) < 0)) low = a;
				}
				picks.add(low);
			}
			boolean counted = false;
			for (Accessory a : picks) {
				if (opt.hideSoulbound() && a.isSoulbound()) continue;
				if (opt.hideRift() && a.rift()) continue;
				Double price;
				Kind kind;
				if (a.isSoulbound()) {
					price = opt.soulboundFree() ? 0.0 : null;
					kind = opt.soulboundFree() ? Kind.FREE_SOULBOUND : Kind.SOULBOUND;
				} else {
					Double bin = lowestBin.apply(a.id());
					price = bin != null && bin > 0 ? bin : null;
					kind = price == null ? Kind.NO_LISTING : Kind.PRICED;
				}
				out.add(new Entry(a, price, kind, Math.max(0, a.mp() - ownedMp), bestOwned == null ? null : bestOwned.name(), false, a.tier()));
				if (!counted) missing++;
				counted = true;
			}
		}
		out.sort(order(opt.sort()));
		int mp = 0, pricedCount = 0;
		double cost = 0;
		for (Entry e : out) {
			mp += e.mpGain();
			if (e.price() != null) {
				cost += e.price();
				pricedCount++;
			}
		}
		return new Result(out, ownedCount, active, missing, recombs, mp, cost, pricedCount, toMax);
	}

	/** Rows with a price first (ordered by the chosen sort), then no price found, then soulbound; ties by name, new before recomb. */
	static Comparator<Entry> order(Sort sort) {
		Comparator<Entry> group = Comparator.comparingInt(e -> switch (e.kind()) {
			case PRICED, FREE_SOULBOUND -> sort == Sort.COINS_PER_MP && e.mpGain() <= 0 ? 1 : 0;
			case NO_LISTING -> 2;
			case SOULBOUND -> 3;
		});
		Comparator<Entry> within = switch (sort) {
			case CHEAPEST -> Comparator.comparingDouble(e -> e.price() == null ? 0 : e.price());
			case EXPENSIVE -> Comparator.comparingDouble(e -> e.price() == null ? 0 : -e.price());
			case COINS_PER_MP -> Comparator.comparingDouble(e -> Double.isNaN(e.coinsPerMp()) ? (e.price() == null ? 0 : e.price()) : e.coinsPerMp());
		};
		return group.thenComparing(within).thenComparing(e -> e.acc().name()).thenComparing(e -> e.recomb()).thenComparing(e -> e.acc().id());
	}
}
