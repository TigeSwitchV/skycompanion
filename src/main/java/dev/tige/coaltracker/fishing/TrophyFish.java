package dev.tige.coaltracker.fishing;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The trophy fish of the Crimson Isle and Odger's "Trophy Fish" menu (3.8.0, idea S13). Pure.
 *
 * Odger's lore lines read "Gold ✔ (12)" for a tier caught 12 times and "Diamond ✖" for one never caught.
 * That wording comes from SkyHanni's patterns for the same menu (its regex tests); Tige's capture of
 * 2026-11-25 shows the menu is titled "Trophy Fish" but did not record its lore, so it is unconfirmed here.
 */
public final class TrophyFish {
	private TrophyFish() {}

	public enum Tier {
		BRONZE("Bronze", "§8"), SILVER("Silver", "§7"), GOLD("Gold", "§6"), DIAMOND("Diamond", "§b");

		public final String label, color;

		Tier(String label, String color) {
			this.label = label;
			this.color = color;
		}

		public static Tier of(String s) {
			if (s == null) return null;
			for (Tier t : values()) if (t.name().equalsIgnoreCase(s.trim())) return t;
			return null;
		}
	}

	/** All 18 trophy fish, as Hypixel names them. */
	public static final List<String> ALL = List.of(
			"Blobfish", "Flyfish", "Golden Fish", "Gusher", "Karate Fish", "Lavahorse", "Mana Ray", "Moldfin",
			"Obfuscated 1", "Obfuscated 2", "Obfuscated 3", "Skeleton Fish", "Slugfish", "Soul Fish",
			"Steaming-Hot Flounder", "Sulphur Skitter", "Vanille", "Volcanic Stonefish");

	public static final String MENU_TITLE = "Trophy Fish";

	/** The listed name for a name as chat, menus or the tab list write it ("Obfuscated-1" -> "Obfuscated 1"), or null. */
	public static String canonical(String name) {
		if (name == null) return null;
		String k = key(name);
		for (String f : ALL) if (key(f).equals(k)) return f;
		return null;
	}

	private static String key(String s) {
		return s.toLowerCase(Locale.ROOT).replace('-', ' ').replaceAll("[^a-z0-9 ]", "").replaceAll("\\s+", " ").trim();
	}

	private static final Pattern HAVE = Pattern.compile("^\\s*(Bronze|Silver|Gold|Diamond) ✔ \\(([\\d,]+)\\)\\s*$");
	private static final Pattern MISSING = Pattern.compile("^\\s*(Bronze|Silver|Gold|Diamond) ✖\\s*$");

	/**
	 * Counts per tier from one fish's lore in Odger's menu: index = tier ordinal, -1 where the lore says nothing.
	 * Null if no tier line was found (not a trophy fish slot).
	 */
	public static long[] odgerCounts(List<String> lore) {
		long[] out = {-1, -1, -1, -1};
		boolean any = false;
		for (String line : lore) {
			Matcher m = HAVE.matcher(line);
			if (m.matches()) {
				out[Tier.of(m.group(1)).ordinal()] = Long.parseLong(m.group(2).replace(",", ""));
				any = true;
			} else if ((m = MISSING.matcher(line)).matches()) {
				out[Tier.of(m.group(1)).ordinal()] = 0;
				any = true;
			}
		}
		return any ? out : null;
	}
}
