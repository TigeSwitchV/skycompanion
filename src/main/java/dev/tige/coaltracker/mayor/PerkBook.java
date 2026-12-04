package dev.tige.coaltracker.mayor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Every mayor perk the mod knows, which activity it helps, and which mayor has it (3.42.0, idea G29).
 * Pure: no game classes. Names are Hypixel's (as the public election resource writes them); the pools
 * come from the Hypixel SkyBlock Wiki (Module:Mayor/Data, read 2026-11-30). A perk the table does not
 * know is shown with the tag "Other", so a new Hypixel perk never breaks the card.
 */
public final class PerkBook {
	private PerkBook() {}

	/** What a perk helps. {@link #ALL} matches every skill filter. */
	public enum Tag {
		MINING("Mining"), FISHING("Fishing"), FORAGING("Foraging"), HUNTING("Hunting"), SLAYER("Slayer"), DUNGEONS("Dungeons"),
		FARMING("Farming"), PETS("Pets"), ECONOMY("Economy"), EVENTS("Events"), ALL("All skills"), OTHER("Other");

		public final String label;

		Tag(String label) {
			this.label = label;
		}
	}

	public record Perk(String name, String mayor, List<Tag> tags, String usedBy) {
		public boolean has(Tag t) {
			return tags.contains(t);
		}
	}

	/** Scorpius, Derpy and Jerry: one of them runs every 8th election, in that order (year mod 24 = 0, 8, 16). */
	public static final List<String> SPECIAL = List.of("Scorpius", "Derpy", "Jerry");
	/** The eight mayors who run in normal elections. */
	public static final List<String> REGULAR = List.of("Aatrox", "Cole", "Diana", "Diaz", "Finnegan", "Foxy", "Marina", "Paul");

	private static final Map<String, Perk> BY_NAME = new LinkedHashMap<>();

	private static void p(String mayor, String name, String usedBy, Tag... tags) {
		BY_NAME.put(key(name), new Perk(name, mayor, List.of(tags), usedBy));
	}

	static {
		p("Aatrox", "SLASHED Pricing", "Slayer quest cost is halved in the Slayer page", Tag.SLAYER);
		p("Aatrox", "Slayer XP Buff", null, Tag.SLAYER);
		p("Aatrox", "Pathfinder", null, Tag.SLAYER);
		p("Cole", "Prospection", null, Tag.MINING);
		p("Cole", "Mining XP Buff", null, Tag.MINING);
		p("Cole", "Mining Fiesta", "Mining Fiesta analyzer and the calendar", Tag.MINING);
		p("Cole", "Molten Forge", null, Tag.MINING);
		p("Diana", "Huntress' Intuition", null, Tag.HUNTING);
		p("Diana", "Mythological Ritual", "Calendar (whole term)", Tag.EVENTS);
		p("Diana", "Pet XP Buff", null, Tag.PETS);
		p("Diana", "Sharing is Caring", null, Tag.PETS);
		p("Diana", "Lucky!", null, Tag.PETS);
		p("Diaz", "Long Term Investment", null, Tag.OTHER);
		p("Diaz", "Volume Trading", null, Tag.ECONOMY);
		p("Diaz", "Stock Exchange", "Calendar (end of each month)", Tag.ECONOMY);
		p("Diaz", "Shopping Spree", null, Tag.ECONOMY);
		p("Diaz", "Barrier Street", null, Tag.ECONOMY);
		p("Finnegan", "Grand Feast", null, Tag.FARMING);
		p("Finnegan", "GOATed", null, Tag.FARMING);
		p("Finnegan", "Blooming Business", null, Tag.FARMING);
		p("Finnegan", "Pest Eradicator", null, Tag.FARMING);
		p("Finnegan", "Pelt-pocalypse", null, Tag.FARMING, Tag.HUNTING);
		p("Finnegan", "Farming Simulator", null, Tag.FARMING);
		p("Foxy", "Sweet Benevolence", null, Tag.EVENTS);
		p("Foxy", "Sweet Tooth", null, Tag.EVENTS);
		p("Foxy", "Benevolence", null, Tag.EVENTS);
		p("Foxy", "Extra Event", "Calendar (extra Mining Fiesta or Fishing Festival)", Tag.EVENTS);
		p("Foxy", "A Time for Giving", null, Tag.EVENTS);
		p("Foxy", "Chivalrous Carnival", "Calendar (whole term)", Tag.EVENTS);
		p("Marina", "Fishing XP Buff", null, Tag.FISHING);
		p("Marina", "Luck of the Sea 2.0", null, Tag.FISHING);
		p("Marina", "Fishing Festival", "Calendar (first 3 days of each month)", Tag.FISHING);
		p("Marina", "Double Trouble", null, Tag.FISHING);
		p("Paul", "Marauder", null, Tag.DUNGEONS);
		p("Paul", "EZPZ", null, Tag.DUNGEONS);
		p("Paul", "Benediction", null, Tag.DUNGEONS);
		p("Derpy", "QUAD TAXES!!!", null, Tag.ECONOMY);
		p("Derpy", "TURBO MINIONS!!!", null, Tag.OTHER);
		p("Derpy", "DOUBLE MOBS HP!!!", null, Tag.SLAYER, Tag.DUNGEONS);
		p("Derpy", "MOAR SKILLZ!!!", null, Tag.ALL);
		p("Jerry", "Perkpocalypse", null, Tag.ALL);
		p("Jerry", "Statspocalypse", null, Tag.ALL);
		p("Jerry", "Jerrypocalypse", null, Tag.OTHER);
		p("Scorpius", "Bribe", null, Tag.ECONOMY);
		p("Scorpius", "Darker Auctions", null, Tag.ECONOMY);
	}

	static String key(String name) {
		return name == null ? "" : name.replaceAll("§.", "").replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
	}

	/** The perk with this name (colour codes, case and punctuation ignored), or an "Other" entry for an unknown one. */
	public static Perk of(String name, String mayor) {
		Perk p = BY_NAME.get(key(name));
		return p != null ? p : new Perk(name == null ? "?" : name.replaceAll("§.", ""), mayor, List.of(Tag.OTHER), null);
	}

	public static boolean known(String name) {
		return BY_NAME.containsKey(key(name));
	}

	/** Every perk this mayor can run with (empty for a mayor the table does not know). */
	public static List<Perk> pool(String mayor) {
		List<Perk> out = new ArrayList<>();
		for (Perk p : BY_NAME.values()) if (p.mayor().equalsIgnoreCase(mayor == null ? "" : mayor)) out.add(p);
		return out;
	}

	public static List<Perk> all() {
		return List.copyOf(BY_NAME.values());
	}

	public static boolean special(String mayor) {
		for (String s : SPECIAL) if (s.equalsIgnoreCase(mayor)) return true;
		return false;
	}

	/** The special mayor of an election year (the year as Hypixel's election resource numbers it), or null. */
	public static String specialFor(int electionYear) {
		int m = Math.floorMod(electionYear, 24);
		return m == 0 ? "Scorpius" : m == 8 ? "Derpy" : m == 16 ? "Jerry" : null;
	}

	/**
	 * Does a perk count for the dashboard's skill filter? {@code skill} is the menu skill key
	 * (ALL, MINING, FISHING, FORAGING, SLAYER, DUNGEONS). Hunting counts as foraging (both on Galatea).
	 */
	public static boolean forSkill(Perk p, String skill) {
		if (skill == null || skill.equalsIgnoreCase("ALL")) return true;
		if (p.has(Tag.ALL)) return true;
		// Diana (3.50.0): her Mythological Ritual and Huntress' Intuition (Tracking) are the Diana skill's perks.
		if (skill.equalsIgnoreCase("DIANA")) return p.name().equalsIgnoreCase("Mythological Ritual") || p.name().equalsIgnoreCase("Huntress' Intuition");
		Set<Tag> want = switch (skill.toUpperCase(Locale.ROOT)) {
			case "MINING" -> Set.of(Tag.MINING);
			case "FISHING" -> Set.of(Tag.FISHING);
			case "FORAGING" -> Set.of(Tag.FORAGING, Tag.HUNTING);
			case "SLAYER" -> Set.of(Tag.SLAYER);
			case "DUNGEONS" -> Set.of(Tag.DUNGEONS);
			default -> Set.of();
		};
		for (Tag t : p.tags()) if (want.contains(t)) return true;
		return false;
	}

	/** "Mining, Slayer". */
	public static String tagText(Perk p) {
		StringBuilder b = new StringBuilder();
		for (Tag t : p.tags()) {
			if (b.length() > 0) b.append(", ");
			b.append(t.label);
		}
		return b.toString();
	}
}
