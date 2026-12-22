package dev.tige.coaltracker.slayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer Fragments (idea S26, SkyBlock 0.28): the five fragments, the upgrades they buy and the drop line.
 * Pure, unit tested; {@link FragmentBook} keeps the counts.
 *
 * <p>Tier IV and V slayer minibosses drop them while the Packmaster Shard's Fragment Extract attribute is
 * active. Riftstalker Bloodfiend has none. Item ids are Hypixel's own (items resource); costs are the crafting
 * recipes of the item list repo, which match the 0.28 patch notes (16 a set, 18 a weapon, 20 a chase item).
 * An upgraded item keeps its name and gets {@code STARRED_} in front of its id.
 */
public final class Fragments {
	private Fragments() {}

	/** In front of an item's id once it is upgraded. */
	public static final String UPGRADED = "STARRED_";

	/** One upgrade: {@code each} fragments for every item in {@code ids} (four for an armor set). */
	public record Upgrade(String name, int each, List<String> ids) {
		public int cost() { return each * ids.size(); }
	}

	private static Upgrade set(String name, String helmet, String prefix) {
		return new Upgrade(name, 4, List.of(helmet, prefix + "_CHESTPLATE", prefix + "_LEGGINGS", prefix + "_BOOTS"));
	}

	private static Upgrade one(String name, int cost, String id) {
		return new Upgrade(name, cost, List.of(id));
	}

	public enum Kind {
		REVENANT(SlayerText.Type.ZOMBIE, "Revenant", "Revenant Viscera",
				set("Reaper Armor", "REAPER_MASK", "REAPER"), one("Halberd of the Shredded", 18, "AXE_OF_THE_SHREDDED"), one("Warden Helmet", 20, "WARDEN_HELMET")),
		TARANTULA(SlayerText.Type.SPIDER, "Tarantula", "Tarantula Silk",
				set("Primordial Armor", "PRIMORDIAL_HELMET", "PRIMORDIAL"), one("Mosquito Shortbow", 18, "MOSQUITO_BOW"), one("Sting", 18, "STING"), one("The Primordial", 20, "THE_PRIMORDIAL")),
		SVEN(SlayerText.Type.WOLF, "Sven", "Golden Tooth",
				set("Wolfhound Armor", "WOLFHOUND_HELMET", "WOLFHOUND"), one("Pooch Sword", 18, "POOCH_SWORD"), one("Vengeful Monarch Necklace", 20, "VENGEFUL_MONARCH_GLOVES")),
		VOIDGLOOM(SlayerText.Type.ENDERMAN, "Voidgloom", "Null Ovoid",
				set("Final Destination Armor", "FINAL_DESTINATION_HELMET", "FINAL_DESTINATION"), one("Atomsplit Katana", 18, "ATOMSPLIT_KATANA"), one("Terminator", 18, "TERMINATOR")),
		INFERNO(SlayerText.Type.BLAZE, "Inferno", "Molten Powder",
				one("Pyrochaos Dagger", 18, "HEARTFIRE_DAGGER"), one("Deathripper Dagger", 18, "HEARTMAW_DAGGER"), one("Annihilation Cloak", 20, "ANNIHILATION_CLOAK"));

		public final SlayerText.Type type;
		/** Item name as Hypixel shows it, e.g. "Sven Fragment". */
		public final String item;
		/** SkyBlock (and Bazaar) id, e.g. SVEN_FRAGMENT. */
		public final String id;
		/** The boss drop every upgrade also takes (32 per armor piece, 128 for the others). */
		public final String alsoTakes;
		public final List<Upgrade> upgrades;

		Kind(SlayerText.Type type, String word, String alsoTakes, Upgrade... upgrades) {
			this.type = type;
			this.item = word + " Fragment";
			this.id = word.toUpperCase(java.util.Locale.ROOT) + "_FRAGMENT";
			this.alsoTakes = alsoTakes;
			this.upgrades = List.of(upgrades);
		}

		/** The fragment with this item name, or null. */
		public static Kind of(String name) {
			if (name != null) for (Kind k : values()) if (k.item.equalsIgnoreCase(name.trim())) return k;
			return null;
		}
	}

	/** Fragments only drop from minibosses of quests of this tier and up. */
	public static final int MIN_TIER = 4;

	// ---- the drop line ----------------------------------------------------------------------------

	/** A fragment drop: which one and how many. */
	public record Found(Kind kind, int count) {}

	/**
	 * An announcement: words in capitals and a "!" first ("RARE DROP! ", "SLAYER DROP! "). The real wording is not
	 * confirmed by a capture yet, so any such line that names a fragment counts. Player chat, Bazaar, sack and
	 * shop lines never start like that.
	 */
	private static final Pattern HEAD = Pattern.compile("^[A-Z][A-Z' ]{2,40}! ");
	private static final Pattern NAME = Pattern.compile("(?:\\b(\\d{1,3})x )?\\b(Revenant|Tarantula|Sven|Voidgloom|Inferno) Fragments?\\b(?: x(\\d{1,3})\\b)?");
	/** Lines that name a fragment without one dropping: brackets ([Bazaar], [Sacks], ranks), chat, trades and shops. */
	private static final Pattern NOT_A_DROP = Pattern.compile("^(?:\\[|[+\\-]|You (?:sold|bought|don't|need|crafted|claimed)\\b)|: ");

	/** The fragment this drop line announces, or null. */
	public static Found drop(String line) {
		String t = SlayerText.clean(line);
		Matcher h = HEAD.matcher(t);
		if (!h.find()) return null;
		Matcher m = NAME.matcher(t);
		if (!m.find(h.end())) return null;
		int n = m.group(1) != null ? Integer.parseInt(m.group(1)) : m.group(3) != null ? Integer.parseInt(m.group(3)) : 1;
		return new Found(Kind.of(m.group(2) + " Fragment"), Math.max(1, n));
	}

	/** True for a game line that names a fragment but is not understood, so Feature Health can keep a sample. */
	public static boolean unread(String line) {
		String t = SlayerText.clean(line);
		// SlayerText.clean drops a leading "-", so trades are checked on the raw text too.
		String raw = line == null ? "" : line.trim();
		return NAME.matcher(t).find() && !NOT_A_DROP.matcher(t).find() && !NOT_A_DROP.matcher(raw).find() && drop(line) == null;
	}

	// ---- what is still needed ---------------------------------------------------------------------

	/**
	 * Where one upgrade stands. {@code done} items of {@code total} are upgraded, {@code owned} are there but not
	 * upgraded, {@code cost} is what the rest takes and {@code need} how many fragments are missing for it.
	 */
	public record State(Upgrade upgrade, int done, int owned, int total, int cost, int need) {
		public boolean finished() { return done >= total; }
	}

	/** Each upgrade on its own, as if all {@code held} fragments went into it. {@code ids} are the item ids seen. */
	public static List<State> states(Kind k, Set<String> ids, long held) {
		List<State> out = new ArrayList<>();
		for (Upgrade u : k.upgrades) {
			int done = 0, owned = 0;
			for (String id : u.ids()) {
				if (ids.contains(UPGRADED + id)) done++;
				else if (ids.contains(id)) owned++;
			}
			int cost = u.each() * (u.ids().size() - done);
			out.add(new State(u, done, owned, u.ids().size(), cost, (int) Math.max(0, cost - Math.max(0, held))));
		}
		return out;
	}

	/** Fragments still missing to finish every upgrade of this boss. */
	public static int needAll(List<State> states, long held) {
		int cost = 0;
		for (State s : states) cost += s.cost();
		return (int) Math.max(0, cost - Math.max(0, held));
	}

	/** True for the id of an upgraded slayer item. */
	public static boolean isUpgraded(String id) {
		if (id == null || !id.startsWith(UPGRADED)) return false;
		String base = id.substring(UPGRADED.length());
		for (Kind k : Kind.values()) for (Upgrade u : k.upgrades) if (u.ids().contains(base)) return true;
		return false;
	}
}
