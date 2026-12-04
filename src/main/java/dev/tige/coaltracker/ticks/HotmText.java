package dev.tige.coaltracker.ticks;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the block-specific Mining Speed perks from Heart of the Mountain menu items (3.2.0).
 * Pure text in, numbers out, so it is unit tested. The value printed in the lore wins; when the
 * lore has no number, the level and the known formula are used. A perk switched off counts as 0.
 *
 * <p>The exact lore text is not yet confirmed from a capture of Tige's game (decision BT5): the
 * patterns are deliberately loose and every reading is written to the debug capture.
 */
public final class HotmText {
	private HotmText() {}

	public enum Perk {
		PROFESSIONAL("Professional"), STRONG_ARM("Strong Arm");

		public final String title;

		Perk(String title) {
			this.title = title;
		}
	}

	public record Reading(Perk perk, int level, double speed, boolean disabled, boolean fromLore) {}

	private static final Pattern LEVEL = Pattern.compile("\\bLevel\\s+([\\d,]+)(?:\\s*/\\s*([\\d,]+))?", Pattern.CASE_INSENSITIVE);
	private static final Pattern ROMAN_LEVEL = Pattern.compile("\\bLevel\\s+([IVXLC]+)\\b");
	/** "+750 ⸕ Mining Speed" or "+750 Mining Speed" (any symbol between). */
	private static final Pattern SPEED = Pattern.compile("\\+([\\d,]+(?:\\.\\d+)?)\\s*\\S?\\s*Mining Speed", Pattern.CASE_INSENSITIVE);

	/** The perk this menu item is, from its name, or null. */
	public static Perk perkOf(String name) {
		if (name == null) return null;
		String n = name.trim().toLowerCase(Locale.ROOT);
		for (Perk p : Perk.values()) {
			String t = p.title.toLowerCase(Locale.ROOT);
			if (n.equals(t) || n.startsWith(t + " ") || n.startsWith(t + " (")) return p;
		}
		return null;
	}

	/** Reads one perk item, or null when the item is not one of the perks or shows no level and no value. */
	public static Reading read(String name, List<String> lore) {
		Perk perk = perkOf(name);
		if (perk == null) return null;
		int level = level(name);
		double fromLore = Double.NaN;
		boolean disabled = false, locked = false;
		boolean nextSection = false;
		for (String raw : lore) {
			String line = raw.trim();
			String low = line.toLowerCase(Locale.ROOT);
			if (low.contains("disabled") || low.contains("click to enable")) disabled = true;
			if (low.startsWith("requires") || low.contains("locked") || low.contains("click to unlock")) locked = true;
			if (low.startsWith("next level") || low.startsWith("next upgrade")) nextSection = true;
			if (level < 0) level = level(line);
			if (Double.isNaN(fromLore) && !nextSection) {
				Matcher m = SPEED.matcher(line);
				if (m.find()) fromLore = parse(m.group(1));
			}
		}
		if (locked && level < 0) return new Reading(perk, 0, 0, false, false);
		if (level < 0 && Double.isNaN(fromLore)) return null;
		double speed = !Double.isNaN(fromLore) ? fromLore : formula(perk, level);
		if (disabled) speed = 0;
		return new Reading(perk, Math.max(level, -1), speed, disabled, !Double.isNaN(fromLore));
	}

	public static double formula(Perk perk, int level) {
		return perk == Perk.PROFESSIONAL ? BreakTicks.professionalSpeed(level) : BreakTicks.strongArmSpeed(level);
	}

	static int level(String text) {
		if (text == null) return -1;
		Matcher m = LEVEL.matcher(text);
		if (m.find()) {
			double v = parse(m.group(1));
			return Double.isNaN(v) ? -1 : (int) v;
		}
		Matcher r = ROMAN_LEVEL.matcher(text);
		if (r.find()) return roman(r.group(1));
		return -1;
	}

	static int roman(String s) {
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (s.charAt(i)) { case 'I' -> 1; case 'V' -> 5; case 'X' -> 10; case 'L' -> 50; case 'C' -> 100; default -> 0; };
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}

	private static double parse(String s) {
		try {
			return Double.parseDouble(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}
}
