package dev.tige.coaltracker.crafts;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The collection a recipe needs, from the NEU repo's craft text (3.31.0): "Requires: Coal III",
 * "Requires Mithril III". Pure and tested.
 */
public final class CraftUnlock {
	private CraftUnlock() {}

	/** A collection name as the repo writes it and the tier needed. */
	public record Need(String collection, int tier) {}

	private static final Pattern REQ = Pattern.compile("^Requires:?\\s+(.+?)\\s+([IVXLCDM]+|\\d+)$");

	/** The need, or null when the text names none or cannot be read. */
	public static Need parse(String text) {
		if (text == null) return null;
		String t = text.replaceAll("§.", "").trim();
		Matcher m = REQ.matcher(t);
		if (!m.matches()) return null;
		String n = m.group(2);
		int tier = Character.isDigit(n.charAt(0)) ? Integer.parseInt(n) : roman(n);
		if (tier <= 0) return null;
		return new Need(m.group(1).trim(), tier);
	}

	static int roman(String s) {
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (Character.toUpperCase(s.charAt(i))) {
				case 'I' -> 1; case 'V' -> 5; case 'X' -> 10; case 'L' -> 50; case 'C' -> 100; case 'D' -> 500; case 'M' -> 1000;
				default -> 0;
			};
			if (v == 0) return 0;
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}

	/**
	 * Unlock state for a need given the tier the player has reached.
	 * @param reached tier reached in that collection, or null when that collection was never read
	 */
	public static CraftPrices.Unlock state(Need need, Integer reached) {
		if (need == null) return CraftPrices.Unlock.OPEN;
		if (reached == null) return CraftPrices.Unlock.UNKNOWN;
		return reached >= need.tier() ? CraftPrices.Unlock.OPEN : CraftPrices.Unlock.LOCKED;
	}

	static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}
}
