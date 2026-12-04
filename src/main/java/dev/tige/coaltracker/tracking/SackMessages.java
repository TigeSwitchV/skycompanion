package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.data.ItemForm;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the tooltip of Hypixel's "[Sacks] +N items" chat message. Lines look like
 * "  +79 Enchanted Coal (Enchanted Mining Sack)"; removals use "-" in place of "+".
 */
public final class SackMessages {
	private SackMessages() {}

	private record Target(Material material, long units) {}

	/**
	 * What one tooltip says.
	 *
	 * @param added     base units of each tracked material added to sacks
	 * @param removed   base units of each tracked material taken out of sacks
	 * @param untracked items added that are not tracked materials, by name, in items
	 * @param compacted base units of each material that the sack compacted into a higher form
	 *                  (already taken out of {@code added} and {@code removed})
	 */
	public record Parsed(long[] added, long[] removed, Map<String, Long> untracked, long[] compacted) {}

	/** Item name (or alias) as written in the tooltip, to the material and base units it stands for. */
	private static final Map<String, Target> BY_NAME = new HashMap<>();
	private static final Pattern LINE = Pattern.compile("^\\s*([+-])([\\d,]+) (.+?)(?: \\(.*\\))?\\s*$", Pattern.MULTILINE);

	static {
		for (Material m : MaterialRegistry.ALL) {
			for (ItemForm f : m.forms) {
				Target t = new Target(m, f.units());
				BY_NAME.put(f.name(), t);
				for (String alias : f.aliases()) BY_NAME.put(alias, t);
			}
		}
	}

	/**
	 * Parses one whole "[Sacks]" message. Pass every distinct hover of the message together
	 * (Hypixel puts "Added items" and "Removed items" in separate hovers), so that sack
	 * auto-compaction can be recognised: since the 2026-11-17 SkyBlock update a sack turns e.g.
	 * 160 Coal into 1 Enchanted Coal by itself, which shows up as "-160 Coal" and "+1 Enchanted Coal"
	 * in the same message. That is a conversion, not a new pickup, so for each material the
	 * higher forms added are matched against lower forms removed and both are cancelled.
	 */
	public static Parsed parse(String hover) {
		int n = MaterialRegistry.size();
		long[] added = new long[n], removed = new long[n], compacted = new long[n];
		Map<String, Long> untracked = new LinkedHashMap<>();
		// Per material: form size (base units per item) -> {base units added, base units removed}.
		@SuppressWarnings("unchecked")
		java.util.TreeMap<Long, long[]>[] byLevel = new java.util.TreeMap[n];
		Matcher m = LINE.matcher(hover);
		while (m.find()) {
			long count;
			try {
				count = Long.parseLong(m.group(2).replace(",", ""));
			} catch (NumberFormatException e) {
				continue;
			}
			boolean add = m.group(1).equals("+");
			String name = cleanName(m.group(3));
			Target t = BY_NAME.get(name);
			if (t != null) {
				int i = t.material().index;
				(add ? added : removed)[i] += count * t.units();
				if (byLevel[i] == null) byLevel[i] = new java.util.TreeMap<>();
				byLevel[i].computeIfAbsent(t.units(), k -> new long[2])[add ? 0 : 1] += count * t.units();
			} else if (add && !name.isEmpty()) untracked.merge(name, count, Long::sum);
		}
		for (int i = 0; i < n; i++) {
			if (byLevel[i] == null || byLevel[i].size() < 2) continue;
			long matched = 0;
			// Highest form added first, paired with the largest lower form removed.
			for (Map.Entry<Long, long[]> hi : byLevel[i].descendingMap().entrySet()) {
				long[] h = hi.getValue();
				for (long[] lo : byLevel[i].headMap(hi.getKey(), false).descendingMap().values()) {
					long take = Math.min(h[0], lo[1]);
					h[0] -= take;
					lo[1] -= take;
					matched += take;
				}
			}
			compacted[i] = matched;
			added[i] -= matched;
			removed[i] -= matched;
		}
		return new Parsed(added, removed, untracked, compacted);
	}

	/**
	 * The item name without the icon Hypixel puts in front of some names (3.48.0). Gemstones are
	 * written "\uE01C Rough Ruby Gemstone" with a private-use font glyph (capture-20261123-104643),
	 * older versions used symbols like "❤"; neither is part of the item name, so before 3.48.0 no
	 * gemstone in a [Sacks] message was ever recognised.
	 */
	public static String cleanName(String raw) {
		String s = raw.replaceAll("[\\uE000-\\uF8FF]", "").trim();
		// Drop leading symbols (gem icons such as ❤ ⸕ ✎ ☘ ❈ ✧ ❁ ❂ ☠) but keep names that start with a letter or digit.
		int i = 0;
		while (i < s.length() && !Character.isLetterOrDigit(s.codePointAt(i))) i += Character.charCount(s.codePointAt(i));
		s = s.substring(i).trim();
		// A one-letter non-Latin icon such as Aquamarine's "α" followed by a space.
		if (s.length() > 2 && s.charAt(1) == ' ' && s.charAt(0) > 127) s = s.substring(2).trim();
		return s.replaceAll("\\s+", " ");
	}

	/** Base units of each material added, from tooltip lines like "+1,234 Coal (Mining Sack)". */
	public static long[] unitsAdded(String hover) {
		return parse(hover).added();
	}
}
