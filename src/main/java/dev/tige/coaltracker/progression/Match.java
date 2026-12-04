package dev.tige.coaltracker.progression;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Compares a guide stage with what the player owns (3.58.0): per slot have / needs upgrades / in storage /
 * missing / unknown, per enchant and upgrade done or not, per step done or not, and what finishing the
 * stage costs. Pure, unit tested; the mod page and progression.json (the website) both use it.
 */
public final class Match {
	private Match() {}

	public enum State {
		HAVE("Have"), PARTIAL("Needs upgrades"), STORAGE("In storage"), MISSING("Missing"), UNKNOWN("Not read yet");

		public final String label;

		State(String label) {
			this.label = label;
		}
	}

	public record ChipView(Guide.Chip chip, boolean done, String now, double price) {}

	public record SlotView(Guide.Pick pick, State state, ItemFacts owned, boolean alt, List<ChipView> enchants, List<ChipView> upgrades,
						   double price, String hint) {
		public boolean isOwned() {
			return state == State.HAVE || state == State.PARTIAL || state == State.STORAGE;
		}
	}

	/** {@code done} null = cannot tell yet ({@code now} says what to open). */
	public record StepView(Guide.Step step, Boolean done, String now, boolean manual, String key) {}

	public record StageView(Guide.Stage stage, List<SlotView> slots, List<StepView> steps, int items, int itemsOwned, int enchants,
							int enchantsDone, int upgrades, int upgradesDone, double cost, int unpriced, String cheapest, double cheapestCost,
							boolean complete) {}

	/** What the page knows besides the owned snapshot. {@code mp} -1 = unknown. */
	public record Context(Owned owned, List<ItemFacts> storage, int mp, Function<String, Double> price) {}

	public static StageView stage(Guide g, int index, Context cx) {
		Guide.Stage st = g.stages().get(index);
		List<SlotView> slots = new ArrayList<>();
		int items = 0, itemsOwned = 0, en = 0, enDone = 0, up = 0, upDone = 0, unpriced = 0;
		double cost = 0, cheapestCost = Double.NaN;
		String cheapest = "";
		for (Guide.Pick p : st.picks()) {
			SlotView v = slot(p, cx);
			slots.add(v);
			items++;
			if (v.isOwned()) itemsOwned++;
			for (ChipView c : v.enchants()) {
				en++;
				if (c.done()) enDone++;
			}
			for (ChipView c : v.upgrades()) {
				up++;
				if (c.done()) upDone++;
			}
			// Cost to finish: the item when missing (its chips come on top), else its missing chips.
			List<double[]> parts = new ArrayList<>();
			List<String> names = new ArrayList<>();
			if (!v.isOwned()) {
				parts.add(new double[]{v.price()});
				names.add(display(p));
			}
			for (ChipView c : concat(v.enchants(), v.upgrades()))
				if (!c.done()) {
					parts.add(new double[]{c.price()});
					names.add(c.chip().label() + " on " + display(p));
				}
			for (int i = 0; i < parts.size(); i++) {
				double c = parts.get(i)[0];
				if (Double.isNaN(c)) {
					unpriced++;
					continue;
				}
				cost += c;
				if (c > 0 && (Double.isNaN(cheapestCost) || c < cheapestCost)) {
					cheapestCost = c;
					cheapest = names.get(i);
				}
			}
		}
		List<StepView> steps = new ArrayList<>();
		for (int i = 0; i < st.steps().size(); i++) steps.add(step(g, st, i, cx));
		boolean complete = true;
		for (SlotView v : slots) if (!(v.state() == State.HAVE || v.state() == State.STORAGE)) complete = false;
		for (StepView s : steps) if (!Boolean.TRUE.equals(s.done())) complete = false;
		return new StageView(st, slots, steps, items, itemsOwned, en, enDone, up, upDone, cost, unpriced, cheapest, cheapestCost, complete);
	}

	/** The stage to show first: the first one not finished (the last when all are). */
	public static int suggested(Guide g, Context cx) {
		for (int i = 0; i < g.stages().size(); i++) if (!stage(g, i, cx).complete()) return i;
		return Math.max(0, g.stages().size() - 1);
	}

	public static String display(Guide.Pick p) {
		return p.name().isEmpty() ? Guide.pretty(p.item()) : p.name();
	}

	// ---- slots ------------------------------------------------------------------------------

	static SlotView slot(Guide.Pick p, Context cx) {
		boolean pet = p.slot().equals("pet");
		List<String> ids = new ArrayList<>();
		ids.add(p.item());
		ids.addAll(p.alts().stream().map(s -> s.toUpperCase(Locale.ROOT)).toList());
		ItemFacts best = null;
		int bestRank = Integer.MAX_VALUE;
		boolean bestAlt = false;
		for (ItemFacts f : candidates(p, cx)) {
			String fid = pet ? f.petType() : f.id();
			int idIdx = ids.indexOf(fid);
			if (idIdx < 0) continue;
			int doneChips = 0;
			for (ChipView c : chips(p, f, cx)) if (c.done()) doneChips++;
			// Main item first, then where it is (worn/equipment/pets > inventory > storage), then most chips done.
			int rank = (idIdx == 0 ? 0 : 1) * 10_000 + whereRank(f.where()) * 1_000 + (999 - doneChips);
			if (rank < bestRank) {
				bestRank = rank;
				best = f;
				bestAlt = idIdx > 0;
			}
		}
		Owned o = cx.owned();
		if (best == null && pet && !o.activePet.isEmpty() && Guide.pretty(p.item()).equalsIgnoreCase(o.activePet)) {
			best = new ItemFacts("", o.activePet, Map.of(), "", false, List.of(), 0, 0, List.of(), p.item(), "", o.activePetLevel, "", ItemFacts.PETS);
		}
		List<ChipView> en = new ArrayList<>(), up = new ArrayList<>();
		for (ChipView c : chips(p, best, cx)) (c.chip().type().equals("enchant") ? en : up).add(c);
		double price = nz(cx.price().apply(pet ? p.item() + ";4" : p.item()));
		if (pet && Double.isNaN(price)) price = nz(cx.price().apply(p.item()));
		if (best == null) {
			boolean equip = Guide.EQUIPMENT.contains(p.slot());
			State s = (equip && o.equipmentAt == 0) || (pet && o.petsAt == 0) ? State.UNKNOWN : State.MISSING;
			String hint = s == State.UNKNOWN ? (equip ? "Open /equipment once so the mod can see it." : "Open your pets menu once so the mod can see them.") : "";
			return new SlotView(p, s, null, false, en, up, price, hint);
		}
		boolean allDone = true;
		for (ChipView c : concat(en, up)) if (!c.done()) allDone = false;
		State s = ItemFacts.STORAGE.equals(best.where()) ? State.STORAGE : allDone ? State.HAVE : State.PARTIAL;
		if (s == State.STORAGE && !allDone) s = State.PARTIAL;
		String hint = switch (best.where()) {
			case ItemFacts.STORAGE -> "Last seen in your storage.";
			case ItemFacts.INVENTORY -> "In your inventory.";
			default -> "";
		};
		if (bestAlt) hint = ("You have " + best.name() + ", which the guide accepts. " + hint).trim();
		return new SlotView(p, s, best, bestAlt, en, up, price, hint);
	}

	private static int whereRank(String w) {
		return switch (w) {
			case ItemFacts.WORN, ItemFacts.EQUIPMENT, ItemFacts.PETS -> 0;
			case ItemFacts.INVENTORY -> 1;
			default -> 2;
		};
	}

	static List<ItemFacts> candidates(Guide.Pick p, Context cx) {
		Owned o = cx.owned();
		List<ItemFacts> out = new ArrayList<>();
		if (p.slot().equals("pet")) {
			out.addAll(o.pets);
			for (ItemFacts f : o.inventory) if (f.isPet()) out.add(f);
			for (ItemFacts f : cx.storage()) if (f.isPet()) out.add(f);
			return out;
		}
		ItemFacts worn = o.armor.get(p.slot());
		if (worn != null) out.add(worn);
		ItemFacts eq = o.equipment.get(p.slot());
		if (eq != null) out.add(eq);
		out.addAll(o.armor.values());
		out.addAll(o.inventory);
		out.addAll(cx.storage());
		return out;
	}

	static List<ChipView> chips(Guide.Pick p, ItemFacts f, Context cx) {
		List<ChipView> out = new ArrayList<>();
		for (Guide.Chip c : concat(p.enchants(), p.upgrades())) out.add(chip(c, f, cx));
		return out;
	}

	static ChipView chip(Guide.Chip c, ItemFacts f, Context cx) {
		Function<String, Double> price = cx.price();
		String now = "";
		boolean done = false;
		double cost;
		switch (c.type()) {
			case "enchant" -> {
				int have = f == null ? 0 : f.enchants().getOrDefault(c.id(), 0);
				done = f != null && have >= Math.max(1, c.level());
				if (f != null && have > 0 && !done) now = Guide.pretty(c.id()) + " " + Guide.roman(have) + " now";
				cost = nz(price.apply("ENCHANTMENT_" + c.id().toUpperCase(Locale.ROOT) + "_" + c.level()));
			}
			case "reforge" -> {
				done = f != null && f.reforge().equalsIgnoreCase(c.id());
				if (f != null && !f.reforge().isEmpty() && !done) now = Guide.pretty(f.reforge()) + " now";
				cost = Double.NaN;
			}
			case "recomb" -> {
				done = f != null && f.recomb();
				cost = nz(price.apply("RECOMBOBULATOR_3000"));
			}
			case "gem" -> {
				int need = Math.max(1, c.level());
				int have = f == null ? 0 : f.gemsAtLeast(c.id());
				done = have >= need;
				if (f != null && have > 0 && !done) now = have + " of " + need;
				double each = nz(price.apply(c.id() + "_GEM"));
				cost = Double.isNaN(each) ? Double.NaN : each * (need - Math.min(have, need));
			}
			case "potato" -> {
				int have = f == null ? 0 : f.potatoBooks();
				done = have >= c.level();
				if (f != null && have > 0 && !done) now = have + " of " + c.level();
				double hpb = nz(price.apply("HOT_POTATO_BOOK"));
				int missing = Math.max(0, Math.min(10, c.level()) - Math.min(10, have));
				int fuming = Math.max(0, c.level() - Math.max(10, have));
				double fpb = nz(price.apply("FUMING_POTATO_BOOK"));
				cost = (missing > 0 && Double.isNaN(hpb)) || (fuming > 0 && Double.isNaN(fpb)) ? Double.NaN
						: (missing > 0 ? hpb * missing : 0) + (fuming > 0 ? fpb * fuming : 0);
			}
			case "stars" -> {
				int have = f == null ? 0 : f.stars();
				done = have >= c.level();
				if (f != null && have > 0 && !done) now = have + " now";
				cost = Double.NaN;
			}
			case "part" -> {
				done = f != null && f.parts().contains(c.id());
				cost = nz(price.apply(c.id()));
			}
			case "pet_level" -> {
				int have = f == null ? 0 : f.petLevel();
				done = have >= c.level();
				if (f != null && have > 0 && !done) now = "Level " + have + " now";
				cost = Double.NaN;
			}
			case "pet_tier" -> {
				int need = TIERS.indexOf(c.id()), have = f == null ? -1 : TIERS.indexOf(f.petTier());
				done = f != null && have >= need;
				if (f != null && have >= 0 && !done) now = Guide.pretty(f.petTier()) + " now";
				cost = Double.NaN;
			}
			case "pet_item" -> {
				done = f != null && f.petItem().equalsIgnoreCase(c.id());
				cost = nz(price.apply(c.id()));
			}
			default -> cost = Double.NaN;
		}
		return new ChipView(c, done, now, done ? 0 : cost);
	}

	static final List<String> TIERS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

	// ---- steps ------------------------------------------------------------------------------

	public static String manualKey(Guide g, Guide.Stage st, int i) {
		return g.id() + "|" + st.id() + "|" + i;
	}

	static StepView step(Guide g, Guide.Stage st, int i, Context cx) {
		Guide.Step s = st.steps().get(i);
		Owned o = cx.owned();
		String key = manualKey(g, st, i);
		return switch (s.check()) {
			case "hotm" -> o.hotmTier < 0 ? new StepView(s, null, "Open /hotm once", false, key)
					: new StepView(s, o.hotmTier >= s.min(), "HotM " + o.hotmTier, false, key);
			case "powder" -> {
				Long v = o.powder.get(s.key().toLowerCase(Locale.ROOT));
				yield v == null ? new StepView(s, null, "Turn on the Powders tab widget", false, key)
						: new StepView(s, v >= s.min(), dev.tige.coaltracker.progression.Match.compact(v) + " " + Guide.pretty(s.key()) + " Powder", false, key);
			}
			case "attribute" -> {
				if (o.attributesAt == 0) yield new StepView(s, null, "Open your attributes menu once", false, key);
				int lvl = 0;
				for (Map.Entry<String, Integer> e : o.attributes.entrySet()) if (e.getKey().equalsIgnoreCase(s.key())) lvl = e.getValue();
				yield new StepView(s, lvl >= s.min(), lvl > 0 ? "Level " + lvl : "Not unlocked", false, key);
			}
			case "mp" -> cx.mp() < 0 ? new StepView(s, null, "Open your Accessory Bag once", false, key)
					: new StepView(s, cx.mp() >= s.min(), cx.mp() + " MP", false, key);
			case "item" -> {
				boolean have = false;
				String id = s.key().toUpperCase(Locale.ROOT);
				for (ItemFacts f : all(cx)) if (id.equals(f.id()) || id.equals(f.petType())) have = true;
				yield new StepView(s, have, have ? "Owned" : "", false, key);
			}
			default -> new StepView(s, o.manual.contains(key), "", true, key);
		};
	}

	static List<ItemFacts> all(Context cx) {
		Owned o = cx.owned();
		List<ItemFacts> out = new ArrayList<>(o.armor.values());
		out.addAll(o.equipment.values());
		out.addAll(o.inventory);
		out.addAll(o.pets);
		out.addAll(cx.storage());
		return out;
	}

	// ---- helpers ----------------------------------------------------------------------------

	static <T> List<T> concat(List<T> a, List<T> b) {
		List<T> out = new ArrayList<>(a);
		out.addAll(b);
		return out;
	}

	private static double nz(Double d) {
		return d == null || d <= 0 ? Double.NaN : d;
	}

	/** 1234567 -> "1.2M". */
	public static String compact(double v) {
		if (Double.isNaN(v)) return "?";
		double a = Math.abs(v);
		if (a >= 1e9) return trim(v / 1e9) + "B";
		if (a >= 1e6) return trim(v / 1e6) + "M";
		if (a >= 1e3) return trim(v / 1e3) + "k";
		return String.valueOf(Math.round(v));
	}

	private static String trim(double v) {
		String s = String.format(Locale.ROOT, "%.1f", v);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}
}
