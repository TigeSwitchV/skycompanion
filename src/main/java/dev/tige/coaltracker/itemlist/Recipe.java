package dev.tige.coaltracker.itemlist;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One way to get an item, as the NotEnoughUpdates repo describes it (3.21.0). Pure data: the
 * recipe view only draws these, it never crafts, buys or opens anything in game.
 */
public sealed interface Recipe {
	/** Item ids this recipe makes (for "how do I get X"). */
	Set<String> outputs();

	/** Item ids this recipe uses (for "what is X used in"). */
	Set<String> inputs();

	/** Short heading for the recipe view. */
	String label();

	/** An item id with an amount ("COAL:32", "SKYBLOCK_COIN:8.0"). */
	record Ingredient(String id, double amount) {
		public static final String COINS = "SKYBLOCK_COIN";

		public static Ingredient parse(String s) {
			if (s == null) return null;
			s = s.trim();
			if (s.isEmpty()) return null;
			int c = s.lastIndexOf(':');
			if (c > 0) {
				try {
					return new Ingredient(s.substring(0, c), Double.parseDouble(s.substring(c + 1)));
				} catch (NumberFormatException ignored) {
				}
			}
			return new Ingredient(s, 1);
		}

		public boolean coins() { return COINS.equals(id); }

		/** "32", "1.5", "8" */
		public String amountText() {
			if (amount == Math.rint(amount)) return String.valueOf((long) amount);
			return String.valueOf(amount);
		}
	}

	/** 3x3 crafting grid; {@code grid} has 9 cells, null where empty. */
	record Crafting(List<Ingredient> grid, String output, int count, String text) implements Recipe {
		public Set<String> outputs() { return Set.of(output); }
		public Set<String> inputs() { return ids(grid); }
		public String label() { return "Crafting"; }
	}

	/** The Dwarven Forge. */
	record Forge(List<Ingredient> items, String output, int count, long seconds) implements Recipe {
		public Set<String> outputs() { return Set.of(output); }
		public Set<String> inputs() { return ids(items); }
		public String label() { return "Forge" + (seconds > 0 ? " · " + duration(seconds) : ""); }
	}

	/** Sold by an NPC. {@code npc} is the NPC's repo id. */
	record Shop(String npc, List<Ingredient> cost, Ingredient result) implements Recipe {
		public Set<String> outputs() { return Set.of(result.id()); }
		public Set<String> inputs() { return ids(cost); }
		public String label() { return "NPC shop"; }
	}

	/** A trade (for example the Rift or Bits). */
	record Trade(Ingredient cost, Ingredient result) implements Recipe {
		public Set<String> outputs() { return Set.of(result.id()); }
		public Set<String> inputs() { return ids(List.of(cost)); }
		public String label() { return "Trade"; }
	}

	/** What a mob drops. {@code mob} is the mob's repo id. */
	record Drops(String mob, String mobName, int level, List<Drop> drops, int coins, int combatXp) implements Recipe {
		public Set<String> outputs() {
			Set<String> s = new LinkedHashSet<>();
			for (Drop d : drops) s.add(d.item().id());
			return s;
		}
		public Set<String> inputs() { return Set.of(); }
		public String label() { return "Mob drops"; }
	}

	record Drop(Ingredient item, String chance, List<String> extra) {}

	/** Kat pet upgrade. */
	record Kat(String input, String output, List<Ingredient> items, long coins, long seconds) implements Recipe {
		public Set<String> outputs() { return Set.of(output); }
		public Set<String> inputs() {
			Set<String> s = new LinkedHashSet<>(ids(items));
			s.add(input);
			return s;
		}
		public String label() { return "Kat upgrade" + (seconds > 0 ? " · " + duration(seconds) : ""); }
	}

	private static Set<String> ids(List<Ingredient> list) {
		Set<String> s = new LinkedHashSet<>();
		for (Ingredient i : list) if (i != null && !i.coins()) s.add(i.id());
		return s;
	}

	/** "2h 30m", "45m", "20s", "3d 4h". */
	static String duration(long seconds) {
		long d = seconds / 86400, h = seconds % 86400 / 3600, m = seconds % 3600 / 60, s = seconds % 60;
		List<String> parts = new ArrayList<>();
		if (d > 0) parts.add(d + "d");
		if (h > 0) parts.add(h + "h");
		if (m > 0 && d == 0) parts.add(m + "m");
		if (s > 0 && d == 0 && h == 0) parts.add(s + "s");
		return parts.isEmpty() ? "instant" : String.join(" ", parts);
	}
}
