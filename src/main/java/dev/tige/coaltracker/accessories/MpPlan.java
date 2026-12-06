package dev.tige.coaltracker.accessories;

import dev.tige.coaltracker.accessories.AccessoryCatalog.Accessory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Cheapest way to reach a target Accessory Power (3.30.0, Tige's request and answers of 2026-11-28; the "honest" version
 * of 3.72.0, idea E20, Tige's answers of 2026-12-05). Pure logic, unit tested, mirrored by the website's
 * {@code services/accessories.ts} {@code planToTarget} (both checked against {@code accessories-golden.json}).
 *
 * <p>Greedy by coins per Accessory Power: each step is the move with the lowest price / AP gained over all families.
 * A family's moves are buying any tier above the one owned (jumping tiers when that is cheaper per AP) and, when
 * "Recombobulator upgrades" is on, recombobulating the owned tier. A new tier arrives not recombobulated. After each
 * step that family's moves are worked out again. Stops once the target is reached or nothing priced is left.
 * Soulbound accessories cost 0 and come first only when "soulbound counts as free" is on; otherwise they, and
 * accessories with no Auction House listing, are left out of the cost and reported as "not counted".
 *
 * <p>3.72.0 (decisions AP1 to AP6):
 * <ul>
 * <li>No double buys: when the greedy run buys a family more than once (a Talisman, later its Ring), every step of that
 *     family before its last new tier is dropped, recombs of a tier that gets replaced included. The family ends the same,
 *     so the end AP is the same and the cost can only fall.</li>
 * <li>{@link Extras#topTierOnly}: new buys are only a family's top tier, never a tier that would be upgraded later.</li>
 * <li>{@link Extras#sellOldTier}: a new tier's price is minus what the replaced tier sells for on the Auction House
 *     (lowest BIN after the listing and collection fees, {@link #resale}); never below 0.</li>
 * <li>3.75.0: a higher tier that gives no more AP than the owned recombobulated tier until it is recombobulated too
 *     (Candy Artifact recombobulated to Legendary vs a plain Candy Relic) is bought and recombobulated as one move, two steps.</li>
 * <li>Bag slots ({@link Extras#bagSlots} &gt; 0): a new accessory needs a free slot, a higher tier or a recomb does not.
 *     Free slots = bag slots - accessories read in the bag (ids the catalog knows). When none is free the step also buys +2 slots from Jacobus
 *     ({@link Extras#slotPrice}); the second of the two slots is then free for the next new accessory. While ranking,
 *     a new accessory with no free slot counts half the +2 price.</li>
 * </ul>
 */
public final class MpPlan {
	private MpPlan() {}

	/** The most Jacobus charges per +2 bag slots (wiki, 2026-12-05: "caps out at 10,000,000 coins per +2 slots"). */
	public static final double DEFAULT_SLOT_PRICE = 10_000_000;

	/**
	 * Plan settings beyond the list's filters. {@code bagSlots}: the bag's total slots (0 = unknown, slots ignored).
	 * {@code slotPrice}: coins for +2 slots at Jacobus.
	 */
	public record Extras(boolean topTierOnly, boolean sellOldTier, int bagSlots, double slotPrice) {
		public static final Extras NONE = new Extras(false, false, 0, DEFAULT_SLOT_PRICE);

		boolean slotsOn() { return bagSlots > 0 && slotPrice > 0; }
	}

	/**
	 * One step. {@code recomb}: recombobulate {@code acc} to {@code tier}. {@code upgradeFrom}: the owned tier it replaces.
	 * {@code price}: coins spent at this step = {@code itemPrice} - {@code resale} (not below 0) + {@code slotCoins}.
	 */
	public record Step(Accessory acc, boolean recomb, String tier, double price, int mpGain, int mpAfter, double coinsAfter, String upgradeFrom,
					   double itemPrice, double resale, double slotCoins) {
		public double coinsPerMp() { return price / mpGain; }
	}

	/**
	 * {@code notCountedMp}/{@code notCountedCount}: AP still available after the plan from accessories with no price
	 * (soulbound when not free, or no AH listing), best tier per family. {@code slotsBought}: +2 slot purchases in the plan;
	 * {@code freeSlotsLeft}: -1 when slots are not counted. {@code dropped}: steps removed as double buys.
	 */
	public record Plan(int startMp, int target, List<Step> steps, boolean reached, int endMp, double cost, int notCountedMp, int notCountedCount,
					   int slotsBought, double slotCoins, double resale, int freeSlotsLeft, int dropped) {
		public int stillNeeded() { return Math.max(0, target - endMp); }
	}

	/** Stat multiplier the Accessory Power gives to the chosen Power: 29.97 x ln(0.0019 x AP + 1)^1.2 (wiki, 2026-12-05). */
	public static double statMultiplier(int ap) {
		if (ap <= 0) return 0;
		return 29.97 * Math.pow(Math.log(0.0019 * ap + 1), 1.2);
	}

	/** Tuning Points from Accessory Power: one per 10 AP. */
	public static int tuningPoints(int ap) {
		return Math.max(0, ap) / 10;
	}

	/**
	 * What an accessory listed at {@code bin} brings in on the Auction House: minus the BIN listing fee (1% under 10M,
	 * 2% under 100M, 2.5% from 100M) and the 1% collection fee above 1M. 0 for no price.
	 */
	public static double resale(double bin) {
		if (!(bin > 0)) return 0;
		double fee = bin * (bin < 10_000_000 ? 0.01 : bin < 100_000_000 ? 0.02 : 0.025);
		if (bin > 1_000_000) fee += bin * 0.01;
		return bin - fee;
	}

	/** Accessory Power the bag gives now: the best owned tier of each family, at its raised rarity when recombobulated. */
	public static int currentMp(AccessoryCatalog cat, Set<String> owned, Set<String> recombed) {
		Map<String, Integer> best = new HashMap<>();
		for (String id : owned) {
			Accessory a = cat.get(id);
			if (a == null) continue;
			best.merge(cat.family(id), MissingList.ownedMp(a, recombed), Math::max);
		}
		int sum = 0;
		for (int v : best.values()) sum += v;
		return sum;
	}

	private static final class Fam {
		final List<Accessory> tiers = new ArrayList<>();
		Accessory have;
		boolean haveRecombed;
		Accessory startHave;
		boolean startRecombed;

		int haveMp() {
			return mpOf(have, haveRecombed);
		}

		static int mpOf(Accessory a, boolean recombed) {
			if (a == null) return 0;
			String up = recombed ? AccessoryCatalog.nextTier(a.tier()) : null;
			return up == null ? a.mp() : AccessoryCatalog.magicalPower(a.id(), up);
		}
	}

	/** A possible move; price null = cannot be bought. {@code rank}: price used to order moves. */
	private record Move(Fam fam, Accessory acc, boolean recomb, String tier, Double price, int gain, double rank, boolean thenRecomb) {}

	/** One greedy pick, before double buys are dropped and prices are worked out. */
	private record Pick(Fam fam, Accessory acc, boolean recomb, String tier) {}

	/** The plan with no 3.72.0 extras (double buys are still dropped). */
	public static Plan plan(AccessoryCatalog cat, Set<String> owned, Set<String> recombed, Function<String, Double> lowestBin,
							Double recombPrice, MissingList.Options opt, int startMp, int target) {
		return plan(cat, owned, recombed, lowestBin, recombPrice, opt, startMp, target, Extras.NONE);
	}

	/**
	 * @param startMp the player's AP now (from {@link #currentMp} or typed by the player)
	 * @param opt     uses soulboundFree, hideSoulbound, hideRift, showDiscontinued, showRecombs; sort and tiers do not apply
	 */
	public static Plan plan(AccessoryCatalog cat, Set<String> owned, Set<String> recombed, Function<String, Double> lowestBin,
							Double recombPrice, MissingList.Options opt, int startMp, int target, Extras ex) {
		if (ex == null) ex = Extras.NONE;
		Double rp = recombPrice != null && recombPrice > 0 ? recombPrice : null;
		Map<String, Fam> fams = new LinkedHashMap<>();
		for (Accessory a : cat.all().values()) fams.computeIfAbsent(cat.family(a.id()), k -> new Fam()).tiers.add(a);
		for (Fam f : fams.values()) {
			for (Accessory a : f.tiers) {
				if (!owned.contains(a.id())) continue;
				if (f.have == null || MissingList.ownedMp(a, recombed) > MissingList.ownedMp(f.have, recombed)) f.have = a;
			}
			f.haveRecombed = f.have != null && recombed.contains(f.have.id());
			f.startHave = f.have;
			f.startRecombed = f.haveRecombed;
		}
		Map<String, Double> bins = new HashMap<>();
		Function<String, Double> bin = id -> bins.computeIfAbsent(id, k -> {
			Double v = lowestBin.apply(k);
			return v != null && v > 0 ? v : -1.0;
		});
		int used = 0;
		for (String id : owned) if (cat.get(id) != null) used++;
		int freeStart = ex.slotsOn() ? Math.max(0, ex.bagSlots() - used) : -1;

		// 1. greedy picks
		List<Pick> picks = new ArrayList<>();
		int mp = startMp;
		int free = freeStart;
		Map<Fam, Move> best = new LinkedHashMap<>();
		for (Fam f : fams.values()) best.put(f, bestMove(cat, f, bin, rp, opt, ex, free, true));
		while (mp < target) {
			Move pick = null;
			for (Move m : best.values()) if (m != null && (pick == null || better(m, pick))) pick = m;
			if (pick == null) break;
			Fam f = pick.fam();
			boolean newFamily = !pick.recomb() && f.have == null;
			if (pick.recomb()) {
				f.haveRecombed = true;
			} else {
				f.have = pick.acc();
				f.haveRecombed = pick.thenRecomb();
			}
			mp += pick.gain();
			picks.add(new Pick(f, pick.acc(), pick.recomb(), pick.tier()));
			if (pick.thenRecomb()) picks.add(new Pick(f, pick.acc(), true, pick.acc().recombTier()));
			boolean freeBefore = free > 0;
			if (newFamily && ex.slotsOn()) free = free > 0 ? free - 1 : free + 1;
			if (ex.slotsOn() && freeBefore != (free > 0)) {
				for (Fam g : fams.values()) best.put(g, bestMove(cat, g, bin, rp, opt, ex, free, true));
			} else {
				best.put(f, bestMove(cat, f, bin, rp, opt, ex, free, true));
			}
		}

		// 2. drop double buys: every step of a family before its last new tier
		Map<Fam, Integer> lastNew = new IdentityHashMap<>();
		for (int i = 0; i < picks.size(); i++) if (!picks.get(i).recomb()) lastNew.put(picks.get(i).fam(), i);
		List<Pick> kept = new ArrayList<>();
		for (int i = 0; i < picks.size(); i++) {
			Integer last = lastNew.get(picks.get(i).fam());
			if (last == null || i >= last) kept.add(picks.get(i));
		}

		// 3. prices, slots and AP in the kept order
		for (Fam f : fams.values()) {
			f.have = f.startHave;
			f.haveRecombed = f.startRecombed;
		}
		List<Step> steps = new ArrayList<>();
		mp = startMp;
		free = freeStart;
		double coins = 0, slotTotal = 0, resaleTotal = 0;
		int slotsBought = 0;
		for (Pick p : kept) {
			Fam f = p.fam();
			int before = f.haveMp();
			String from = null;
			double item, back = 0, slot = 0;
			if (p.recomb()) {
				item = rp == null ? 0 : rp;
				f.haveRecombed = true;
			} else {
				item = itemPrice(p.acc(), bin, opt);
				if (f.have != null) {
					from = f.have.name();
					if (ex.sellOldTier()) back = resaleOf(f.have, bin);
				} else if (ex.slotsOn()) {
					if (free > 0) free--;
					else {
						slot = ex.slotPrice();
						slotsBought++;
						free++;
					}
				}
				f.have = p.acc();
				f.haveRecombed = false;
			}
			int gain = f.haveMp() - before;
			double price = Math.max(0, item - back) + slot;
			mp += gain;
			coins += price;
			slotTotal += slot;
			resaleTotal += Math.min(back, item);
			steps.add(new Step(p.acc(), p.recomb(), p.tier(), price, gain, mp, coins, from, item, Math.min(back, item), slot));
		}

		int ncMp = 0, ncCount = 0;
		for (Fam f : fams.values()) {
			Move m = bestMove(cat, f, bin, rp, opt, ex, 1, false);
			if (m != null) {
				ncMp += m.gain();
				ncCount++;
			}
		}
		return new Plan(startMp, target, steps, mp >= target, mp, coins, ncMp, ncCount, slotsBought, slotTotal, resaleTotal,
				ex.slotsOn() ? free : -1, picks.size() - kept.size());
	}

	private static double itemPrice(Accessory a, Function<String, Double> bin, MissingList.Options opt) {
		if (a.isSoulbound()) return 0;
		double b = bin.apply(a.id());
		return b > 0 ? b : 0;
	}

	private static double resaleOf(Accessory a, Function<String, Double> bin) {
		if (a.isSoulbound()) return 0;
		return resale(bin.apply(a.id()));
	}

	/** Lower coins per AP first; then more AP, then name, new before recomb, then id. */
	private static boolean better(Move a, Move b) {
		int c = Double.compare(a.rank() / a.gain(), b.rank() / b.gain());
		if (c != 0) return c < 0;
		if (a.gain() != b.gain()) return a.gain() > b.gain();
		c = a.acc().name().compareTo(b.acc().name());
		if (c != 0) return c < 0;
		if (a.recomb() != b.recomb()) return !a.recomb();
		return a.acc().id().compareTo(b.acc().id()) < 0;
	}

	/** priced=true: the best move with a price. priced=false: the biggest AP gain among new tiers with no price. */
	private static Move bestMove(AccessoryCatalog cat, Fam f, Function<String, Double> bin, Double rp, MissingList.Options opt, Extras ex, int free,
								 boolean priced) {
		int have = f.haveMp();
		Set<String> mine = f.have == null ? Set.of() : Set.of(f.have.id());
		double back = f.have != null && ex.sellOldTier() ? resaleOf(f.have, bin) : 0;
		double slotRank = f.have == null && ex.slotsOn() && free <= 0 ? ex.slotPrice() / 2 : 0;
		Move out = null;
		for (Accessory a : f.tiers) {
			if (f.have != null && (a == f.have || MissingList.covered(cat, a.id(), mine))) continue;
			if (!opt.showDiscontinued() && cat.discontinued(a.id())) continue;
			if (opt.hideRift() && a.rift()) continue;
			if (opt.hideSoulbound() && a.isSoulbound()) continue;
			if (ex.topTierOnly() && !cat.higher(a.id()).isEmpty()) continue;
			int gain = a.mp() - have;
			// 3.75.0: a tier that only beats the owned (recombobulated) one once it is recombobulated too: buy it and recomb it in one move
			boolean thenRecomb = false;
			if (gain <= 0 && priced && opt.showRecombs() && rp != null && a.recombTier() != null) {
				gain = AccessoryCatalog.magicalPower(a.id(), a.recombTier()) - have;
				thenRecomb = true;
			}
			if (gain <= 0) continue;
			Double price;
			if (a.isSoulbound()) price = opt.soulboundFree() ? 0.0 : null;
			else {
				double b = bin.apply(a.id());
				price = b > 0 ? b : null;
			}
			if (priced != (price != null)) continue;
			double rank = price == null ? 0 : Math.max(0, price - back) + slotRank + (thenRecomb ? rp : 0);
			if (thenRecomb && price != null) price = price + rp;
			Move m = new Move(f, a, false, a.tier(), price, gain, rank, thenRecomb);
			if (out == null || (priced ? better(m, out) : gain > out.gain() || (gain == out.gain() && a.id().compareTo(out.acc().id()) < 0))) out = m;
		}
		if (priced && opt.showRecombs() && rp != null && f.have != null && !f.haveRecombed && f.have.recombTier() != null
				&& !(opt.hideRift() && f.have.rift())) {
			int gain = AccessoryCatalog.magicalPower(f.have.id(), f.have.recombTier()) - have;
			if (gain > 0) {
				Move m = new Move(f, f.have, true, f.have.recombTier(), rp, gain, rp, false);
				if (out == null || better(m, out)) out = m;
			}
		}
		return out;
	}
}
