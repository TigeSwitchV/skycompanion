package dev.tige.coaltracker.accessories;

import dev.tige.coaltracker.accessories.AccessoryCatalog.Accessory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Cheapest way to reach a target Magical Power (3.30.0, Tige's request and answers of 2026-11-28). Pure logic,
 * unit tested, mirrored by the website's {@code services/accessories.ts} {@code planToTarget} (both checked against
 * {@code accessories-golden.json}).
 *
 * <p>Greedy by coins per Magical Power: each step is the move with the lowest price / MP gained over all families.
 * A family's moves are buying any tier above the one owned (jumping tiers when that is cheaper per MP) and, when
 * "Recombobulator upgrades" is on, recombobulating the owned tier. A new tier arrives not recombobulated. After each
 * step that family's moves are worked out again. Stops once the target is reached or nothing priced is left.
 * Soulbound accessories cost 0 and come first only when "soulbound counts as free" is on; otherwise they, and
 * accessories with no Auction House listing, are left out of the cost and reported as "not counted".
 */
public final class MpPlan {
	private MpPlan() {}

	/** One step. {@code recomb}: recombobulate {@code acc} to {@code tier}. {@code upgradeFrom}: the owned tier it replaces. */
	public record Step(Accessory acc, boolean recomb, String tier, double price, int mpGain, int mpAfter, double coinsAfter, String upgradeFrom) {
		public double coinsPerMp() { return price / mpGain; }
	}

	/**
	 * {@code notCountedMp}/{@code notCountedCount}: MP still available after the plan from accessories with no price
	 * (soulbound when not free, or no AH listing), best tier per family.
	 */
	public record Plan(int startMp, int target, List<Step> steps, boolean reached, int endMp, double cost, int notCountedMp, int notCountedCount) {
		public int stillNeeded() { return Math.max(0, target - endMp); }
	}

	/** Magical Power the bag gives now: the best owned tier of each family, at its raised rarity when recombobulated. */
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

		int haveMp() {
			if (have == null) return 0;
			String up = haveRecombed ? AccessoryCatalog.nextTier(have.tier()) : null;
			return up == null ? have.mp() : AccessoryCatalog.magicalPower(have.id(), up);
		}
	}

	/** A possible move; price null = cannot be bought. */
	private record Move(Fam fam, Accessory acc, boolean recomb, String tier, Double price, int gain) {}

	/**
	 * @param startMp the player's MP now (from {@link #currentMp} or typed by the player)
	 * @param opt     uses soulboundFree, hideSoulbound, hideRift, showDiscontinued, showRecombs; sort and tiers do not apply
	 */
	public static Plan plan(AccessoryCatalog cat, Set<String> owned, Set<String> recombed, Function<String, Double> lowestBin,
							Double recombPrice, MissingList.Options opt, int startMp, int target) {
		Double rp = recombPrice != null && recombPrice > 0 ? recombPrice : null;
		Map<String, Fam> fams = new LinkedHashMap<>();
		for (Accessory a : cat.all().values()) fams.computeIfAbsent(cat.family(a.id()), k -> new Fam()).tiers.add(a);
		for (Fam f : fams.values()) {
			for (Accessory a : f.tiers) {
				if (!owned.contains(a.id())) continue;
				if (f.have == null || MissingList.ownedMp(a, recombed) > MissingList.ownedMp(f.have, recombed)) f.have = a;
			}
			f.haveRecombed = f.have != null && recombed.contains(f.have.id());
		}
		Map<String, Double> bins = new HashMap<>();
		Function<String, Double> bin = id -> bins.computeIfAbsent(id, k -> {
			Double v = lowestBin.apply(k);
			return v != null && v > 0 ? v : -1.0;
		});

		List<Step> steps = new ArrayList<>();
		int mp = startMp;
		double coins = 0;
		Map<Fam, Move> best = new LinkedHashMap<>();
		for (Fam f : fams.values()) best.put(f, bestMove(cat, f, bin, rp, opt, true));
		while (mp < target) {
			Move pick = null;
			for (Move m : best.values()) if (m != null && (pick == null || better(m, pick))) pick = m;
			if (pick == null) break;
			Fam f = pick.fam();
			String from = null;
			if (pick.recomb()) {
				f.haveRecombed = true;
			} else {
				from = f.have == null ? null : f.have.name();
				f.have = pick.acc();
				f.haveRecombed = false;
			}
			mp += pick.gain();
			coins += pick.price();
			steps.add(new Step(pick.acc(), pick.recomb(), pick.tier(), pick.price(), pick.gain(), mp, coins, from));
			best.put(f, bestMove(cat, f, bin, rp, opt, true));
		}
		int ncMp = 0, ncCount = 0;
		for (Fam f : fams.values()) {
			Move m = bestMove(cat, f, bin, rp, opt, false);
			if (m != null) {
				ncMp += m.gain();
				ncCount++;
			}
		}
		return new Plan(startMp, target, steps, mp >= target, mp, coins, ncMp, ncCount);
	}

	/** Lower coins per MP first; then more MP, then name, new before recomb, then id. */
	private static boolean better(Move a, Move b) {
		int c = Double.compare(a.price() / a.gain(), b.price() / b.gain());
		if (c != 0) return c < 0;
		if (a.gain() != b.gain()) return a.gain() > b.gain();
		c = a.acc().name().compareTo(b.acc().name());
		if (c != 0) return c < 0;
		if (a.recomb() != b.recomb()) return !a.recomb();
		return a.acc().id().compareTo(b.acc().id()) < 0;
	}

	/** priced=true: the best move with a price. priced=false: the biggest MP gain among new tiers with no price. */
	private static Move bestMove(AccessoryCatalog cat, Fam f, Function<String, Double> bin, Double rp, MissingList.Options opt, boolean priced) {
		int have = f.haveMp();
		Set<String> mine = f.have == null ? Set.of() : Set.of(f.have.id());
		Move out = null;
		for (Accessory a : f.tiers) {
			if (f.have != null && (a == f.have || MissingList.covered(cat, a.id(), mine))) continue;
			if (!opt.showDiscontinued() && cat.discontinued(a.id())) continue;
			if (opt.hideRift() && a.rift()) continue;
			if (opt.hideSoulbound() && a.isSoulbound()) continue;
			int gain = a.mp() - have;
			if (gain <= 0) continue;
			Double price;
			if (a.isSoulbound()) price = opt.soulboundFree() ? 0.0 : null;
			else {
				double b = bin.apply(a.id());
				price = b > 0 ? b : null;
			}
			if (priced != (price != null)) continue;
			Move m = new Move(f, a, false, a.tier(), price, gain);
			if (out == null || (priced ? better(m, out) : gain > out.gain() || (gain == out.gain() && a.id().compareTo(out.acc().id()) < 0))) out = m;
		}
		if (priced && opt.showRecombs() && rp != null && f.have != null && !f.haveRecombed && f.have.recombTier() != null
				&& !(opt.hideRift() && f.have.rift())) {
			int gain = AccessoryCatalog.magicalPower(f.have.id(), f.have.recombTier()) - have;
			if (gain > 0) {
				Move m = new Move(f, f.have, true, f.have.recombTier(), rp, gain);
				if (out == null || better(m, out)) out = m;
			}
		}
		return out;
	}
}
