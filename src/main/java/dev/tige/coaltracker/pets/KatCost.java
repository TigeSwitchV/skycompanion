package dev.tige.coaltracker.pets;

import dev.tige.coaltracker.itemlist.ItemRepo;
import dev.tige.coaltracker.itemlist.Recipe;
import dev.tige.coaltracker.itemlist.RepoItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/**
 * What Kat charges to take a pet to its next rarity (4.0.0-beta.35, idea G40), from the NEU repo's
 * "katgrade" recipes the item list already downloads. Coins drop 0.3% per pet level, at most 30% (wiki,
 * Kat: Costs). Items are priced with the caller's price (today's Bazaar buy price); an item without a
 * price leaves the total incomplete instead of guessing. Shows the cost only: no "is it worth it".
 * Pure, unit tested.
 */
public final class KatCost {
	private KatCost() {}

	public static final double DISCOUNT_PER_LEVEL = 0.003, MAX_DISCOUNT = 0.30;

	public record Part(String id, String name, double amount, double each) {
		public boolean priced() {
			return !Double.isNaN(each);
		}
	}

	/**
	 * One upgrade step. {@code coins} is after the level discount; {@code itemsValue} adds the priced items
	 * only; {@code complete} is false when an item has no price.
	 */
	public record Cost(PetLevels.Rarity from, PetLevels.Rarity to, List<Part> items, long baseCoins, long coins, long seconds,
					   double itemsValue, boolean complete) {
		public double total() {
			return coins + itemsValue;
		}
	}

	/** The NEU id of a pet name: "Golden Dragon" to "GOLDEN_DRAGON". */
	public static String petId(String name) {
		return name == null ? "" : name.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
	}

	public static double discount(int level) {
		return Math.min(MAX_DISCOUNT, Math.max(0, level) * DISCOUNT_PER_LEVEL);
	}

	/**
	 * The next step for a pet of this name, rarity and level, or null when the repo has no Kat recipe for it
	 * (top rarity, a pet Kat cannot upgrade, or the item list is not loaded).
	 */
	public static Cost next(ItemRepo repo, String pet, PetLevels.Rarity rarity, int level, ToDoubleFunction<String> price) {
		if (repo == null || pet == null || rarity == null || rarity.ordinal() + 1 >= PetLevels.Rarity.values().length) return null;
		PetLevels.Rarity to = PetLevels.Rarity.values()[rarity.ordinal() + 1];
		String id = petId(pet);
		String in = id + ";" + rarity.ordinal(), out = id + ";" + to.ordinal();
		for (Recipe r : repo.recipesFor(out)) {
			if (!(r instanceof Recipe.Kat k) || !k.input().equals(in)) continue;
			List<Part> parts = new ArrayList<>();
			double value = 0;
			boolean complete = true;
			long extraCoins = 0;
			for (Recipe.Ingredient i : k.items()) {
				if (i.coins()) {
					extraCoins += Math.round(i.amount());
					continue;
				}
				RepoItem item = repo.get(i.id());
				double each = price.applyAsDouble(i.id());
				if (!(each > 0)) each = Double.NaN;
				parts.add(new Part(i.id(), item == null ? i.id() : item.plain(), i.amount(), each));
				if (Double.isNaN(each)) complete = false;
				else value += each * i.amount();
			}
			long base = k.coins() + extraCoins;
			long coins = Math.round(base * (1 - discount(level)));
			return new Cost(rarity, to, List.copyOf(parts), base, coins, k.seconds(), value, complete);
		}
		return null;
	}
}
