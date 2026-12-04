package dev.tige.coaltracker.chests;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Crystal Hollows treasure chest chat lines (3.5.0). Pure: no game classes.
 *
 * <p>Opening a chest prints a block framed by "▬" lines: "  CHEST LOCKPICKED", "  LOOT CHEST COLLECTED",
 * "  REWARDS", then one indented line per reward such as "    Gemstone Powder x1,234",
 * "    ◆ Rough Ruby Gemstone x3" or "    Goblin Egg". Lines keep their leading spaces here.
 */
public final class ChestText {
	private ChestText() {}

	public static final String UNCOVERED = "You uncovered a treasure chest!";
	private static final Pattern PICKED = Pattern.compile("^\\s*CHEST LOCKPICKED\\s*$");
	/** An indented reward: optional one-character icon, a name, optional " xN". */
	private static final Pattern REWARD = Pattern.compile("^ {2,}(?:[^A-Za-z0-9\\s]+ )?([A-Za-z0-9][A-Za-z0-9' .:()-]*?)(?: x([\\d,]+))?\\s*$");

	public record Reward(String name, long amount) {}

	/** Printed after a chest whose rewards the Crystal Serendipity attribute doubled. */
	public static boolean isSerendipity(String line) {
		return line.trim().startsWith("SERENDIPITOUS! ");
	}

	public static boolean isUncovered(String line) {
		return line.trim().equals(UNCOVERED);
	}

	public static boolean isLockpicked(String line) {
		return PICKED.matcher(line).matches();
	}

	/** The "▬▬▬" frame that closes the reward block. */
	public static boolean isFrame(String line) {
		String t = line.trim();
		return t.length() >= 8 && t.chars().allMatch(c -> c == '▬');
	}

	static boolean isHeader(String name) {
		String n = name.trim().toUpperCase(java.util.Locale.ROOT);
		return n.equals("REWARDS") || n.equals("LOOT CHEST COLLECTED") || n.equals("CHEST LOCKPICKED");
	}

	/** A reward line inside the block, or null. */
	public static Reward reward(String line) {
		Matcher m = REWARD.matcher(line);
		if (!m.matches()) return null;
		String name = m.group(1).trim();
		if (name.isEmpty() || isHeader(name)) return null;
		long amount = 1;
		if (m.group(2) != null) {
			try {
				amount = Long.parseLong(m.group(2).replace(",", ""));
			} catch (NumberFormatException e) {
				return null;
			}
		}
		return amount > 0 ? new Reward(name, amount) : null;
	}

	/** "gemstone", "mithril" or "glacite" for a powder reward, else null. */
	public static String powderKey(String name) {
		return switch (name) {
			case "Gemstone Powder" -> "gemstone";
			case "Mithril Powder" -> "mithril";
			case "Glacite Powder" -> "glacite";
			default -> null;
		};
	}
}
