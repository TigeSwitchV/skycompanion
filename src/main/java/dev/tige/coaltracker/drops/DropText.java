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
	private static final Pattern MAGIC_FIND = Pattern.compile("\\(\\+([\\d.,]+)%? ?✯? ?Magic Find\\)", Pattern.CASE_INSENSITIVE);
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

	/** Item name used to price a pet drop: "Baby Yeti" is not an item id, so pets stay unpriced unless named plainly. */
	public static String priceName(Drop d) {
		return d.item();
	}
}
