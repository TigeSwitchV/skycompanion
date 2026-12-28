package dev.tige.coaltracker.gear;

import dev.tige.coaltracker.data.Activity;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reading gear from text the game already shows (3.17.0, idea G21): the pet from the tab list's
 * Pet widget and the summon / despawn chat lines, which skill an item's lore stats boost, and
 * which equipment slot an item from the /equipment menu fills. No game classes, so it is unit tested.
 */
public final class GearText {
	private GearText() {}

	/** "[Lvl 100] Scatha" in the tab list (the pet widget). Player lines use "[310] Name", so "Lvl" is the pet. */
	private static final Pattern TAB_PET = Pattern.compile("^\\[Lvl \\d+\\]\\s+(.+)$");
	/** "You summoned your [Lvl 100] Scatha!", "Autopet equipped your [Lvl 100] Scatha! VIEW RULE". */
	private static final Pattern CHAT_PET_ON = Pattern.compile("^(?:You summoned your|Autopet equipped your) \\[Lvl \\d+\\]\\s+(.+?)!");
	/** "You despawned your Scatha!" */
	private static final Pattern CHAT_PET_OFF = Pattern.compile("^You despawned your .+!$");
	/** "Mining Fortune: +50" or "Sea Creature Chance: +2.5%" at the start of a lore line. */
	private static final Pattern STAT = Pattern.compile("^([A-Za-z' ]+?): ?[+-]");

	/** Lore stat names that boost each skill. Anything else (Strength, Health ...) counts for no skill. */
	static final Map<Activity, List<String>> STATS = Map.of(
			Activity.MINING, List.of("mining fortune", "mining speed", "pristine", "mining spread", "gemstone fortune",
					"ore fortune", "block fortune", "dwarven metal fortune", "mining wisdom", "heat resistance", "cold resistance",
					"gemstone spread", "breaking power"),
			Activity.FISHING, List.of("sea creature chance", "fishing speed", "double hook chance", "trophy fish chance",
					"treasure chance", "fishing wisdom"),
			Activity.FORAGING, List.of("foraging fortune", "sweep", "foraging wisdom", "fig fortune", "mangrove fortune"),
			// Slayer (3.36.0): no automatic rule, combat stats are on almost every item. Saved gear only.
			Activity.SLAYER, List.of(),
			// Dungeons (3.37.0): no automatic rule either. Saved gear only.
			Activity.DUNGEONS, List.of(),
			// Diana (3.50.0): saved gear only.
			Activity.DIANA, List.of());

	/**
	 * A short built-in list of pets by skill, for when no gear is saved for a skill. Pets not listed
	 * count for no skill, so they never cause a warning by themselves.
	 */
	static final Map<Activity, List<String>> PETS = Map.of(
			Activity.MINING, List.of("scatha", "mithril golem", "glacite golem", "silverfish", "bal", "rock", "armadillo", "mole", "endermite"),
			Activity.FISHING, List.of("flying fish", "megalodon", "squid", "dolphin", "ammonite", "reindeer", "penguin", "hermit crab", "baby yeti"),
			Activity.FORAGING, List.of("monkey", "ocelot", "giraffe"),
			Activity.SLAYER, List.of(),
			// Dungeons (3.37.0): no automatic rule either. Saved gear only.
			Activity.DUNGEONS, List.of(),
			// Diana (3.50.0): saved gear only.
			Activity.DIANA, List.of());

	/** The pet named in the tab list, or null when no pet line is there (widget off or no pet). */
	public static String petFromTab(List<String> tab) {
		if (tab == null) return null;
		for (String line : tab) {
			Matcher m = TAB_PET.matcher(line.trim());
			if (m.matches()) return cleanPet(m.group(1));
		}
		return null;
	}

	/** The pet a chat line summons, "" when it despawns the pet, or null when the line is about something else. */
	public static String petFromChat(String line) {
		if (line == null) return null;
		String t = line.trim();
		Matcher m = CHAT_PET_ON.matcher(t);
		if (m.find()) return cleanPet(m.group(1));
		if (CHAT_PET_OFF.matcher(t).matches()) return "";
		return null;
	}

	/** Drops skin stars and similar marks after the pet's name: "Scatha ✦" becomes "Scatha". */
	static String cleanPet(String s) {
		String t = s.trim();
		int end = t.length();
		while (end > 0 && !Character.isLetterOrDigit(t.charAt(end - 1)) && t.charAt(end - 1) != ')') end--;
		return t.substring(0, end).trim();
	}

	/** The skills an item's lore stats boost (stripped lore lines). Empty when it boosts none. */
	public static Set<Activity> skillsOfLore(List<String> lore) {
		Set<Activity> out = EnumSet.noneOf(Activity.class);
		if (lore == null) return out;
		for (String line : lore) {
			Matcher m = STAT.matcher(line.trim());
			if (!m.find()) continue;
			String stat = m.group(1).trim().toLowerCase(Locale.ROOT);
			for (Map.Entry<Activity, List<String>> e : STATS.entrySet()) if (e.getValue().contains(stat)) out.add(e.getKey());
		}
		return out;
	}

	/** The skill a pet belongs to by the built-in list, or null when it is not listed. */
	public static Activity skillOfPet(String pet) {
		if (pet == null || pet.isBlank()) return null;
		String p = pet.toLowerCase(Locale.ROOT).trim();
		for (Map.Entry<Activity, List<String>> e : PETS.entrySet()) if (e.getValue().contains(p)) return e.getKey();
		return null;
	}

	/**
	 * Which equipment slot an item fills, from the rarity line at the end of its lore
	 * ("LEGENDARY NECKLACE", "EPIC GLOVES"), or null when it is not equipment.
	 */
	public static String equipmentSlot(List<String> lore) {
		if (lore == null) return null;
		for (int i = lore.size() - 1; i >= 0; i--) {
			String t = lore.get(i).trim();
			if (t.isEmpty()) continue;
			String u = t.toUpperCase(Locale.ROOT);
			if (u.endsWith("NECKLACE")) return GearCheck.NECKLACE;
			if (u.endsWith("CLOAK")) return GearCheck.CLOAK;
			if (u.endsWith("BELT")) return GearCheck.BELT;
			if (u.endsWith("GLOVES") || u.endsWith("BRACELET") || u.endsWith("GAUNTLET")) return GearCheck.GLOVES;
			return null; // the last line is the rarity line; anything else is not equipment
		}
		return null;
	}

	/**
	 * True for the /equipment menu ("Stats & Equipment"). Not for "(1/2) Equipment Sets" (Tige's capture of
	 * 2026-11-23): that one lists saved sets, so what it shows is not what is worn (KV7, 4.0.0-beta.48).
	 */
	public static boolean isEquipmentMenu(String title) {
		if (title == null) return false;
		String t = title.toLowerCase(Locale.ROOT);
		return t.contains("equipment") && !t.contains("equipment sets");
	}
}
