package dev.tige.coaltracker.progression;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Menu titles and lore lines the progression guide reads (3.58.0): the pets menu, Heart of the Mountain and
 * the attributes menu. Pure text in, numbers out. None of these formats is confirmed from a capture of
 * Tige's game yet, so the patterns are loose and every reading goes to the debug capture.
 */
public final class MenuText {
	private MenuText() {}

	public static boolean isPetsMenu(String title) {
		return title != null && title.trim().matches("(?i)^pets\\b.*");
	}

	public static boolean isHotm(String title) {
		return title != null && title.toLowerCase(Locale.ROOT).contains("heart of the mountain");
	}

	public static boolean isAttributes(String title) {
		return title != null && title.toLowerCase(Locale.ROOT).contains("attribute");
	}

	private static final Pattern TIER = Pattern.compile("(?i)\\b(?:tier|level)\\s*:?\\s*(\\d+|[IVX]+)\\b");
	private static final Pattern TIER_ITEM = Pattern.compile("(?i)^tier\\s+(\\d+|[IVX]+)$");

	/**
	 * The HotM tier from one menu item, or -1. The "Heart of the Mountain" item states the tier in its
	 * lore; a "Tier N" item counts when its lore does not say it is still locked.
	 */
	public static int hotmTier(String name, List<String> lore) {
		if (name == null) return -1;
		String n = name.trim();
		if (n.equalsIgnoreCase("Heart of the Mountain")) {
			for (String l : lore) {
				Matcher m = TIER.matcher(l);
				if (m.find()) return number(m.group(1));
			}
			return -1;
		}
		Matcher t = TIER_ITEM.matcher(n);
		if (!t.matches()) return -1;
		for (String l : lore) {
			String low = l.toLowerCase(Locale.ROOT);
			if (low.contains("locked") && !low.contains("unlocked")) return -1;
			if (low.contains("requires") || low.contains("click to unlock") || low.contains("not reached")) return -1;
		}
		return number(t.group(1));
	}

	private static final Pattern LEVEL = Pattern.compile("(?i)\\blevel\\s*:?\\s*(\\d+)(?:\\s*/\\s*\\d+)?");

	/** An attribute's level from its menu item: "Level 3/10", "Level: 3", 10 for "Maxed", 0 when locked; -1 when not an attribute. */
	public static int attributeLevel(List<String> lore) {
		boolean maxed = false, locked = false;
		for (String l : lore) {
			String low = l.toLowerCase(Locale.ROOT).trim();
			Matcher m = LEVEL.matcher(l);
			if (m.find()) return Integer.parseInt(m.group(1));
			if (low.equals("maxed") || low.startsWith("maxed!") || low.contains("max level")) maxed = true;
			if (low.contains("not unlocked") || low.contains("locked")) locked = true;
		}
		return maxed ? 10 : locked ? 0 : -1;
	}

	static int number(String s) {
		if (s.matches("\\d+")) return Integer.parseInt(s);
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (Character.toUpperCase(s.charAt(i))) { case 'I' -> 1; case 'V' -> 5; case 'X' -> 10; default -> 0; };
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}

	/** Powder keys used in progression.json and guides, from the coleweight powder ids. */
	public static String powderKey(String cwKey) {
		int c = cwKey.indexOf(':');
		return (c >= 0 ? cwKey.substring(c + 1) : cwKey).toLowerCase(Locale.ROOT);
	}
}
