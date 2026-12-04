package dev.tige.coaltracker.skills;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one skill item of Hypixel's "Your Skills" menu (3.29.0, idea A11). Pure, unit tested against
 * capture-20261123-164226:
 * <pre>
 * "Farming 50"   Progress to Level 51: 92.6%  /  3,979,880.3/4.3M
 * "Mining 60"    Max Skill level reached!     /  491,322,418.9
 * "Taming 57"    Progress to Level 58: 6,562.1%  /  419,977,136.6/6.4M   (XP past the level cap)
 * </pre>
 * Total XP = the table's XP for the level shown plus the XP in the level, or the total itself once maxed.
 */
public final class SkillText {
	private SkillText() {}

	private static final Pattern NAME = Pattern.compile("^([A-Za-z]+) ([0-9]+|[IVXLC]+)$");
	private static final Pattern IN_LEVEL = Pattern.compile("^([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*/\\s*([0-9][0-9,.]*[kKmMbB]?)$");
	private static final Pattern NUMBER = Pattern.compile("^([0-9][0-9,]*(?:\\.[0-9]+)?)$");

	/**
	 * One skill as read. {@code exact} is false when the XP needed for the next level shown in the menu
	 * does not match the table (then the total may be off).
	 */
	public record Reading(SkillTable.Skill skill, int level, double totalXp, boolean maxed, boolean exact) {}

	/** The reading from an item's name and lore lines (colour codes removed), or null when it is no skill item. */
	public static Reading read(String name, List<String> lore) {
		if (name == null || lore == null) return null;
		Matcher m = NAME.matcher(name.trim());
		if (!m.matches()) return null;
		SkillTable.Skill skill = SkillTable.byName(m.group(1));
		if (skill == null) return null;
		int level = parseLevel(m.group(2));
		if (level < 0) return null;
		for (int i = 0; i < lore.size(); i++) {
			String line = lore.get(i).trim();
			if (line.startsWith("Max Skill level reached")) {
				for (int j = i + 1; j < Math.min(lore.size(), i + 3); j++) {
					Matcher n = NUMBER.matcher(lore.get(j).trim());
					if (n.matches()) return new Reading(skill, level, num(n.group(1)), true, true);
				}
				return null;
			}
			if (line.startsWith("Progress to Level")) {
				for (int j = i + 1; j < Math.min(lore.size(), i + 3); j++) {
					Matcher n = IN_LEVEL.matcher(lore.get(j).trim());
					if (!n.matches()) continue;
					double in = num(n.group(1));
					double need = shortNum(n.group(2));
					long step = skill.step(level + 1);
					boolean exact = step > 0 && need > 0 && Math.abs(step - need) <= Math.max(1, need * 0.05);
					return new Reading(skill, level, skill.xpFor(level) + in, false, exact);
				}
				return null;
			}
		}
		return null;
	}

	/** "50" or "L" → 50, -1 when neither. */
	static int parseLevel(String s) {
		if (s.chars().allMatch(Character::isDigit)) {
			try {
				return Integer.parseInt(s);
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (s.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				case 'C' -> 100;
				default -> -1;
			};
			if (v < 0) return -1;
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}

	private static double num(String s) {
		return Double.parseDouble(s.replace(",", ""));
	}

	/** "4.3M" → 4,300,000; "100" → 100. */
	static double shortNum(String s) {
		char last = Character.toLowerCase(s.charAt(s.length() - 1));
		double mult = last == 'k' ? 1e3 : last == 'm' ? 1e6 : last == 'b' ? 1e9 : 1;
		String digits = mult == 1 ? s : s.substring(0, s.length() - 1);
		try {
			return Double.parseDouble(digits.replace(",", "")) * mult;
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
