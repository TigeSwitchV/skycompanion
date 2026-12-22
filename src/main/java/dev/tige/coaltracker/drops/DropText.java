package dev.tige.coaltracker.drops;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rare drop log (G23, 3.54.0): reads Hypixel's drop announcement lines. Pure, unit tested.
 * <ul>
 *   <li>"RARE DROP! Moogma Leggings (+135 Magic Find)" (captured 2026-11-22)</li>
 *   <li>"CRAZY RARE DROP! (Overflux Capacitor) (+303% ✯ Magic Find)" (slayer wording)</li>
 *   <li>"RARE DROP! You dug out a Griffin Feather!" (Diana)</li>
 *   <li>"PET DROP! Baby Yeti (+150 ✯ Magic Find)"</li>
 *   <li>Since 0.27.3 Hypixel draws the Magic Find star as a font icon (U+E01A), so any symbol is accepted there (3.69.0).</li>
 * </ul>
 * Lines must start with the drop word, so players typing it in chat ("[MVP+] Name: RARE DROP! ...") never count.
 */
public final class DropText {
	private DropText() {}

	/**
	 * One drop. {@code magicFind} is -1 when the line has none. {@code rarity} is the drop word Hypixel used
	 * (RARE, VERY RARE, CRAZY RARE, INSANE, PRAY TO RNGESUS, RNGESUS INCARNATE, PET).
	 */
	public record Drop(String rarity, String item, int count, double magicFind) {
		public boolean pet() { return "PET".equals(rarity); }
	}

	private static final Pattern HEAD = Pattern.compile("^(PET DROP|(?:RARE|VERY RARE|CRAZY RARE|INSANE|PRAY TO RNGESUS|RNGESUS INCARNATE)(?: DROP)?)! (.+)$");
	private static final Pattern MAGIC_FIND = Pattern.compile("\\(\\+([\\d.,]+)%? ?[^\\w\\s()]* ?Magic Find\\)", Pattern.CASE_INSENSITIVE);
	/** Any other bonus in brackets at the end, e.g. "(+20 ♣ Pet Luck)". */
	private static final Pattern TRAILING_BONUS = Pattern.compile("\\s*\\(\\+[^()]*\\)\\s*!?$");
	private static final Pattern DUG = Pattern.compile("^You dug out (?:an? )?(.+?)!?$");
	private static final Pattern COUNT_PREFIX = Pattern.compile("^(\\d+)x (.+)$");
	private static final Pattern COUNT_SUFFIX = Pattern.compile("^(.+?) x(\\d+)$");

	/** Leading spaces, arrows and bullets removed; Hypixel indents some lines. */
	static String clean(String line) {
		if (line == null) return "";
		return line.replaceAll("^[\\s»→>•\\-]+", "").trim();
	}

	/** The drop on this chat line (colour codes already removed), or null. */
	public static Drop parse(String line) {
		Matcher m = HEAD.matcher(clean(line));
		// Slayer Fragments (S26): logged by item name whatever the announcement says around it.
		dev.tige.coaltracker.slayer.Fragments.Found f0 = dev.tige.coaltracker.slayer.Fragments.drop(line);
		if (f0 != null) return new Drop(m.matches() ? m.group(1).replace(" DROP", "") : "RARE", f0.kind().item, f0.count(), magicFindIn(line));
		if (!m.matches()) return null;
		String word = m.group(1);
		String rarity = word.equals("PET DROP") ? "PET" : word.replace(" DROP", "");
		String rest = m.group(2).trim();
		double mf = -1;
		Matcher f = MAGIC_FIND.matcher(rest);
		if (f.find()) {
			try {
				mf = Double.parseDouble(f.group(1).replace(",", ""));
			} catch (NumberFormatException ignored) {
				mf = -1;
			}
			rest = (rest.substring(0, f.start()) + rest.substring(f.end())).trim();
		}
		String before;
		do {
			before = rest;
			rest = TRAILING_BONUS.matcher(rest).replaceAll("").trim();
		} while (!rest.equals(before));
		Matcher d = DUG.matcher(rest);
		if (d.matches()) rest = d.group(1).trim();
		if (rest.endsWith("!")) rest = rest.substring(0, rest.length() - 1).trim();
		if (rest.startsWith("(") && rest.endsWith(")")) rest = rest.substring(1, rest.length() - 1).trim();
		int count = 1;
		Matcher c;
		if ((c = COUNT_PREFIX.matcher(rest)).matches()) {
			count = Integer.parseInt(c.group(1));
			rest = c.group(2).trim();
		} else if ((c = COUNT_SUFFIX.matcher(rest)).matches()) {
			count = Integer.parseInt(c.group(2));
			rest = c.group(1).trim();
		}
		if (rest.startsWith("(") && rest.endsWith(")")) rest = rest.substring(1, rest.length() - 1).trim();
		if (rest.isEmpty()) return null;
		return new Drop(rarity, rest, Math.max(1, count), mf);
	}

	/**
	 * Tidies an item name saved by an older version (3.69.0): before Hypixel's Magic Find icon was understood,
	 * names like "Foul Flesh) (+109 Magic Find" were stored. Removes the Magic Find bracket, other "(+...)"
	 * bonuses and parentheses left without a partner at either end.
	 */
	public static String cleanName(String name) {
		if (name == null) return "?";
		String s = MAGIC_FIND.matcher(name).replaceAll("");
		s = s.replaceAll("\\s*\\(\\+[^()]*(?:\\)|$)", "").trim();
		boolean changed = true;
		while (changed && !s.isEmpty()) {
			changed = false;
			if (s.startsWith("(") && s.indexOf(')') < 0) { s = s.substring(1).trim(); changed = true; }
			else if (s.endsWith(")") && s.indexOf('(') < 0) { s = s.substring(0, s.length() - 1).trim(); changed = true; }
			else if (s.startsWith("(") && s.endsWith(")") && s.indexOf(')') == s.length() - 1) { s = s.substring(1, s.length() - 1).trim(); changed = true; }
		}
		return s.isEmpty() ? name.trim() : s;
	}

	/** The Magic Find number in a text such as "(+109 Magic Find)", or -1. */
	public static double magicFindIn(String text) {
		if (text == null) return -1;
		Matcher f = MAGIC_FIND.matcher(text);
		if (!f.find()) return -1;
		try {
			return Double.parseDouble(f.group(1).replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** Item name used to price a pet drop: "Baby Yeti" is not an item id, so pets stay unpriced unless named plainly. */
	public static String priceName(Drop d) {
		return d.item();
	}
}
