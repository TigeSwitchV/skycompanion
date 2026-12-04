package dev.tige.coaltracker.pets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reading the pet from text the game already shows (3.38.0, idea G7): the tab list's Pet widget
 * ("[Lvl 93] Flying Fish", then "1,107,190.9/1.2M XP (92.9%)" or "MAX LEVEL") and the level-up chat line.
 * The mod's tab list comes back in no fixed order, so the XP line is matched by its shape and checked
 * against the pet's level table. Pure, unit tested.
 */
public final class PetText {
	private PetText() {}

	private static final Pattern PET = Pattern.compile("^\\[Lvl (\\d+)\\]\\s+(.+)$");
	private static final Pattern XP = Pattern.compile("^([\\d,]+(?:\\.\\d+)?)/([\\d,]+(?:\\.\\d+)?)([kKmMbB]?) XP \\((\\d+(?:\\.\\d+)?)%\\)$");
	/** "Your Flying Fish leveled up to level 94!" (wording from the wiki; unconfirmed in a capture). */
	private static final Pattern LEVEL_UP = Pattern.compile("^Your (.+?) leveled up to level (\\d+)!$");

	/** One tab list reading. {@code xp} is the XP into the current level (-1 when unknown); {@code max} when "MAX LEVEL" shows. */
	public record Reading(String name, int level, double xp, double shownNeed, boolean max) {
		public boolean hasXp() {
			return xp >= 0;
		}
	}

	public record LevelUp(String name, int level) {}

	/** The pet in the tab list, or null when there is no pet line (widget off or no pet out). */
	public static Reading fromTab(List<String> tab) {
		if (tab == null) return null;
		String name = null;
		int level = 0;
		boolean max = false;
		List<double[]> xps = new ArrayList<>();
		for (String raw : tab) {
			String t = raw.trim();
			Matcher m = PET.matcher(t);
			if (m.matches() && name == null) {
				level = Integer.parseInt(m.group(1));
				name = clean(m.group(2));
				continue;
			}
			if (t.equals("MAX LEVEL")) {
				max = true;
				continue;
			}
			Matcher x = XP.matcher(t);
			if (x.matches()) {
				double cur = num(x.group(1), "");
				double need = num(x.group(2), x.group(3));
				if (cur >= 0 && need > 0) xps.add(new double[]{cur, need});
			}
		}
		if (name == null) return null;
		int maxLevel = PetLevels.maxLevel(name);
		if (level >= maxLevel) return new Reading(name, level, -1, 0, true);
		// The XP line whose "need" fits this pet's level for some rarity (other widgets can look alike).
		double[] pick = null;
		for (double[] c : xps) {
			if (pick == null && PetLevels.rarityFromNeed(name, level, c[1]) != null) pick = c;
		}
		if (pick == null && xps.size() == 1) pick = xps.get(0);
		if (pick != null) return new Reading(name, level, pick[0], pick[1], false);
		// "MAX LEVEL" below max level would be some other widget's line; only trust it at max.
		return new Reading(name, level, -1, 0, false);
	}

	/** The level-up a chat line announces, or null. */
	public static LevelUp levelUp(String line) {
		if (line == null) return null;
		Matcher m = LEVEL_UP.matcher(line.trim());
		if (!m.matches()) return null;
		return new LevelUp(clean(m.group(1)), Integer.parseInt(m.group(2)));
	}

	/** "1,107,190.9" with no suffix, or "1.2" with "M". -1 when it is not a number. */
	static double num(String digits, String suffix) {
		try {
			double v = Double.parseDouble(digits.replace(",", ""));
			return switch (suffix.toLowerCase(Locale.ROOT)) {
				case "k" -> v * 1_000;
				case "m" -> v * 1_000_000;
				case "b" -> v * 1_000_000_000;
				default -> v;
			};
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** Drops skin stars and similar marks after the name: "Scatha ✦" becomes "Scatha". */
	static String clean(String s) {
		String t = s.trim();
		int end = t.length();
		while (end > 0 && !Character.isLetterOrDigit(t.charAt(end - 1)) && t.charAt(end - 1) != ')') end--;
		return t.substring(0, end).trim();
	}
}
