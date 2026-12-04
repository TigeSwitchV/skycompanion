package dev.tige.coaltracker.foraging;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's foraging chat lines (3.14.0). Pure text in, facts out, so it can be unit tested.
 * Every pattern here was seen in Tige's capture of 2026-11-26 (capture-20261126-140024: Fig and
 * Mangrove trees on Galatea / Moonglade Marsh, Helix trees in Torrhus Canyon).
 */
public final class ForagingText {
	private ForagingText() {}

	/**
	 * "Fig Tree Gift. You helped cut 100.0% and gained 4 rewards!" with the rewards in its hover:
	 * "Forest Essence x6", "Foraging Experience x300", "Tender Wood x3", "Forest Whispers x360".
	 */
	public record TreeGift(String tree, double percent, Map<String, Long> rewards) {}

	/** The line after a tree gift: "- Stretching Sticks" (a bonus drop) or "- A wild Groundhog appeared!" (a creature). */
	public record Extra(String name, boolean creature) {}

	private static final Pattern GIFT = Pattern.compile("^(.+?) Tree Gift\\. You helped cut ([0-9.]+)% and gained (\\d+) rewards?!$");
	private static final Pattern REWARD = Pattern.compile("^(.+?) x([0-9,]+)$");
	private static final Pattern CREATURE = Pattern.compile("^- An? wild (.+?) appeared!$");
	private static final Pattern EXTRA = Pattern.compile("^- (.+)$");

	/** A tree gift line, or null. {@code hover} is the text of the line's hover (may be null). */
	public static TreeGift gift(String line, String hover) {
		if (line == null) return null;
		Matcher m = GIFT.matcher(line.trim());
		if (!m.matches()) return null;
		double pct;
		try {
			pct = Double.parseDouble(m.group(2));
		} catch (NumberFormatException e) {
			pct = 0;
		}
		Map<String, Long> rewards = new LinkedHashMap<>();
		if (hover != null) {
			for (String raw : hover.split("\n")) {
				Matcher r = REWARD.matcher(raw.trim());
				if (!r.matches()) continue;
				try {
					rewards.merge(r.group(1).trim(), Long.parseLong(r.group(2).replace(",", "")), Long::sum);
				} catch (NumberFormatException ignored) {
					// not a reward line
				}
			}
		}
		return new TreeGift(m.group(1).trim(), pct, rewards);
	}

	/** A "- ..." line that follows a tree gift, or null. */
	public static Extra extra(String line) {
		if (line == null) return null;
		String t = line.trim();
		Matcher c = CREATURE.matcher(t);
		if (c.matches()) return new Extra(c.group(1).trim(), true);
		Matcher e = EXTRA.matcher(t);
		if (e.matches() && !e.group(1).isBlank() && e.group(1).length() <= 48) return new Extra(e.group(1).trim(), false);
		return null;
	}

	/** True for a block id that is part of a tree trunk or branch (logs, wood, stripped forms; Hypixel's trees use these). */
	public static boolean isTreeBlock(String blockId) {
		if (blockId == null) return false;
		String id = blockId.toLowerCase(Locale.ROOT);
		return id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem") || id.endsWith("_hyphae");
	}
}
