package dev.tige.coaltracker.pets;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reading Kat the Pet Sitter (4.0.0-beta.35, idea G40): her chat lines and her Pet Sitter menu.
 * Kat upgrades one pet's rarity at a time and tells you when to come back. A Kat Flower or Bouquet skips
 * time, so the ready time is always taken from what she says, never from a table.
 * <p>Every wording here is from the wiki's Kat page (dialogue section, read 2026-12-20) and stays
 * unconfirmed until a capture shows it. The menu's "pet in care" shape is not on the wiki at all, so the
 * menu reader only takes a lore line that names a time left. Pure, unit tested.
 */
public final class KatText {
	private KatText() {}

	public static final long DAY_MS = 86_400_000L;
	/** A Kat Flower skips 1 day, a Kat Bouquet 5 days (wiki, Kat: Duration). */
	public static final long FLOWER_MS = DAY_MS, BOUQUET_MS = 5 * DAY_MS;

	public enum Kind {
		/** "I'll get your Scatha upgraded to UNCOMMON in no time!" */
		STARTED,
		/** "I'm currently taking care of your Scatha!" */
		CARING,
		/** "Come back in 1 hour to pick it up!" or "You can pick it up in 59m 12s." */
		TIME,
		/** "I was able to upgrade your pet Scatha to UNCOMMON." */
		DONE,
		/** "A flower? For me? How sweet!" */
		FLOWER,
		/** "A bouquet? For me? How sweet!" */
		BOUQUET
	}

	/**
	 * One Kat line. {@code pet} and {@code rarity} are "" when the line does not name them; {@code ms} is the
	 * time left (TIME) or skipped (FLOWER, BOUQUET), else 0; {@code unitMs} is the smallest unit the time was
	 * given in (a "1 day" answer may be rounded, a "23h 59m" one is close).
	 */
	public record Line(Kind kind, String pet, String rarity, long ms, long unitMs) {}

	/** "[NPC] Kat: ..." and the Abiphone's "[NPC] Kat: ✆ ...". */
	private static final Pattern NPC = Pattern.compile("^\\[NPC\\] Kat: (?:✆\\s*)?(.+)$");
	private static final String APOS = "['’]";
	private static final Pattern STARTED = Pattern.compile("^I" + APOS + "ll get your (.+?) upgraded to ([A-Za-z ]+?) in no time!?$");
	private static final Pattern CARING = Pattern.compile("^I" + APOS + "m currently taking care of your (.+?)!?$");
	private static final Pattern COME_BACK = Pattern.compile("^Come back in (.+?) to pick it up!?$");
	private static final Pattern PICK_UP = Pattern.compile("^You can pick it up in (.+?)[.!]?$");
	private static final Pattern DONE = Pattern.compile("^I was able to upgrade your pet (.+?) to ([A-Za-z ]+?)[.!]?$");
	private static final Pattern FLOWER = Pattern.compile("^A flower\\? For me\\? How sweet!?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern BOUQUET = Pattern.compile("^A bouquet\\? For me\\? How sweet!?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern LVL = Pattern.compile("^\\[Lvl \\d+\\]\\s+");

	/** The Kat line in a chat message (colour codes already removed), or null when it is not one. */
	public static Line parse(String chat) {
		if (chat == null) return null;
		Matcher n = NPC.matcher(chat.trim());
		if (!n.matches()) return null;
		String t = n.group(1).trim();
		Matcher m;
		if ((m = STARTED.matcher(t)).matches()) return new Line(Kind.STARTED, pet(m.group(1)), rarity(m.group(2)), 0, 0);
		if ((m = CARING.matcher(t)).matches()) return new Line(Kind.CARING, pet(m.group(1)), "", 0, 0);
		if ((m = DONE.matcher(t)).matches()) return new Line(Kind.DONE, pet(m.group(1)), rarity(m.group(2)), 0, 0);
		if ((m = COME_BACK.matcher(t)).matches() || (m = PICK_UP.matcher(t)).matches()) {
			long[] d = duration(m.group(1));
			return d == null ? null : new Line(Kind.TIME, "", "", d[0], d[1]);
		}
		if (FLOWER.matcher(t).matches()) return new Line(Kind.FLOWER, "", "", FLOWER_MS, 0);
		if (BOUQUET.matcher(t).matches()) return new Line(Kind.BOUQUET, "", "", BOUQUET_MS, 0);
		return null;
	}

	/** True for any "[NPC] Kat:" line, matched or not (for the debug capture and Feature Health). */
	public static boolean isKat(String chat) {
		return chat != null && NPC.matcher(chat.trim()).matches();
	}

	/** "[Lvl 54] Scatha" or "Scatha" to "Scatha". */
	static String pet(String s) {
		return LVL.matcher(s.trim()).replaceFirst("").trim();
	}

	/** "UNCOMMON" or "Uncommon" to "UNCOMMON"; "" when it is not a rarity. */
	static String rarity(String s) {
		String u = s.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
		for (PetLevels.Rarity r : PetLevels.Rarity.values()) if (r.name().equals(u)) return u;
		return "";
	}

	// ---- durations

	private static final Pattern PART = Pattern.compile(
			"(?:(\\d+(?:\\.\\d+)?)\\s*|(?<![a-z])(an?|one)\\s+)(days?|d|hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)(?![a-z])", Pattern.CASE_INSENSITIVE);
	private static final Pattern FILLER = Pattern.compile("^[\\s,]*(?:and\\s*)?[\\s,]*$", Pattern.CASE_INSENSITIVE);

	/**
	 * "1 hour", "6 Hours", "1 day", "2 days and 3 hours", "1d 2h 3m 4s", "59m 12s", "an hour", "1h59m" to
	 * {time in ms, smallest unit in ms}. Null when the text is not only a duration.
	 */
	public static long[] duration(String text) {
		if (text == null) return null;
		String s = text.trim();
		if (s.isEmpty()) return null;
		Matcher m = PART.matcher(s);
		long total = 0, unit = Long.MAX_VALUE;
		int at = 0, parts = 0;
		while (m.find()) {
			if (!FILLER.matcher(s.substring(at, m.start())).matches()) return null;
			double v = m.group(1) != null ? Double.parseDouble(m.group(1)) : 1; // "a", "an", "one"
			long u = unitMs(m.group(3));
			total += Math.round(v * u);
			unit = Math.min(unit, u);
			at = m.end();
			parts++;
		}
		if (parts == 0 || !FILLER.matcher(s.substring(at)).matches()) return null;
		return new long[]{total, unit};
	}

	private static long unitMs(String u) {
		char c = Character.toLowerCase(u.charAt(0));
		return switch (c) {
			case 'd' -> DAY_MS;
			case 'h' -> 3_600_000L;
			case 'm' -> 60_000L;
			default -> 1_000L;
		};
	}

	// ---- Pet Sitter menu

	/** One item in the menu: its name and lore, colour codes removed. */
	public record MenuItem(String name, List<String> lore) {}

	/** What the menu says. {@code ms} and {@code unitMs} are set for IN_CARE with a time; {@code pet} may be "". */
	public record Menu(MenuState state, String pet, long ms, long unitMs) {}

	public enum MenuState {
		/** The "Place a pet above for Kat to take care of!" item: no pet with Kat. */
		EMPTY,
		/** A lore line with a time left. */
		IN_CARE,
		/** Neither: the menu changed, or a state the wiki does not show. */
		UNKNOWN
	}

	public static boolean isMenu(String title) {
		return title != null && title.toLowerCase(Locale.ROOT).contains("pet sitter");
	}

	private static final Pattern EMPTY_LORE = Pattern.compile("place a pet above", Pattern.CASE_INSENSITIVE);
	/** "Time Remaining: 5h 59m", "Ready in: 2d", "Pick it up in 1 hour", "Come back in 6 hours", "5h 59m left". */
	private static final Pattern TIME_BEFORE = Pattern.compile(
			"(?:remaining|time left|left|ready in|pick(?: it)? up in|come back in|done in|finish(?:es|ed)? in)\\s*:?\\s*(.+?)[.!]?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern TIME_AFTER = Pattern.compile("^(.+?)\\s+(?:remaining|left)[.!]?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern PET_ITEM = Pattern.compile("^\\[Lvl \\d+\\]\\s+(.+)$");

	public static Menu menu(List<MenuItem> items) {
		String pet = "";
		for (MenuItem it : items) {
			Matcher p = PET_ITEM.matcher(it.name().trim());
			if (p.matches() && pet.isEmpty()) pet = p.group(1).trim();
		}
		for (MenuItem it : items) {
			for (String raw : it.lore()) {
				String l = raw.trim();
				long[] d = timeIn(l);
				if (d != null) return new Menu(MenuState.IN_CARE, pet, d[0], d[1]);
			}
		}
		for (MenuItem it : items) for (String l : it.lore()) if (EMPTY_LORE.matcher(l).find()) return new Menu(MenuState.EMPTY, "", 0, 0);
		return new Menu(MenuState.UNKNOWN, pet, 0, 0);
	}

	static long[] timeIn(String line) {
		Matcher b = TIME_BEFORE.matcher(line);
		if (b.find()) {
			long[] d = duration(b.group(1));
			if (d != null) return d;
		}
		Matcher a = TIME_AFTER.matcher(line);
		if (a.matches()) {
			String s = a.group(1);
			int colon = s.lastIndexOf(':');
			return duration(colon >= 0 ? s.substring(colon + 1) : s);
		}
		return null;
	}
}
