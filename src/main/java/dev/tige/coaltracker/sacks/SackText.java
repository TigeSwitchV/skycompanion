package dev.tige.coaltracker.sacks;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text of Hypixel's sack menus (3.3.0, idea E7). Pure, so it can be unit tested.
 *
 * <p>Format assumed until Tige's capture confirms it (the one SkyHanni reads): a sack menu is titled
 * like "Mining Sack" or "Large Gemstone Sack"; each item slot is the item with a lore line
 * "Stored: 12,345/60.4k". Gemstone sacks show one slot per gem type ("Ruby Gemstones") with the
 * lines "Rough: 1,234", "Flawed: 56" and "Fine: 7" instead.
 */
public final class SackText {
	private SackText() {}

	private static final Pattern STORED = Pattern.compile("^Stored:\\s*([\\d,.]+[kKmMbB]?)\\s*/");
	private static final Pattern GEM_LINE = Pattern.compile("^(Rough|Flawed|Fine|Flawless|Perfect):\\s*([\\d,.]+[kKmMbB]?)");
	private static final Pattern GEM_NAME = Pattern.compile("^(.+?) Gemstones?$");

	/** True for a menu that lists one sack's items: "Mining Sack", "Large Gemstone Sack". The Sack of Sacks only lists sacks. */
	public static boolean isSackTitle(String title) {
		String t = title.trim();
		return t.endsWith(" Sack") && !t.startsWith("Sack of Sacks");
	}

	/** The sack's name without its size, so a Small and later a Large Mining Sack are one sack: "Large Mining Sack" -> "Mining Sack". */
	public static String sackKey(String title) {
		String t = title.trim();
		for (String size : new String[]{"Small ", "Medium ", "Large "}) if (t.startsWith(size)) return t.substring(size.length());
		return t;
	}

	/** "12,345" -> 12345, "60.4k" -> 60400; -1 if it is not a number. */
	public static long amount(String s) {
		String t = s.trim().replace(",", "");
		if (t.isEmpty()) return -1;
		double mult = 1;
		char last = Character.toLowerCase(t.charAt(t.length() - 1));
		if (last == 'k' || last == 'm' || last == 'b') {
			mult = last == 'k' ? 1e3 : last == 'm' ? 1e6 : 1e9;
			t = t.substring(0, t.length() - 1);
		}
		try {
			return Math.round(Double.parseDouble(t) * mult);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** The amount on the item's "Stored: 12,345/60.4k" line, or -1 if it has none. */
	public static long stored(List<String> lore) {
		for (String l : lore) {
			Matcher m = STORED.matcher(l.trim());
			if (m.find()) return amount(m.group(1));
		}
		return -1;
	}

	/** "Ruby Gemstones" -> "RUBY", or null when the name is not a gem type. */
	public static String gemType(String name) {
		Matcher m = GEM_NAME.matcher(name.trim());
		if (!m.matches()) return null;
		return m.group(1).trim().toUpperCase(Locale.ROOT).replace(' ', '_');
	}

	/** Gem item ids and amounts from a gem slot's "Rough: 1,234" lines: ROUGH_RUBY_GEM etc. Empty if none. */
	public static Map<String, Long> gems(String gemType, List<String> lore) {
		Map<String, Long> out = new LinkedHashMap<>();
		for (String l : lore) {
			Matcher m = GEM_LINE.matcher(l.trim());
			if (!m.find()) continue;
			long n = amount(m.group(2));
			if (n < 0) continue;
			out.merge(m.group(1).toUpperCase(Locale.ROOT) + "_" + gemType + "_GEM", n, Long::sum);
		}
		return out;
	}

	/** One item slot of a sack menu, as text. */
	public record Slot(String name, String id, List<String> lore) {}

	/** What a sack holds: item id -> amount (zero amounts kept out), plus names no id could be found for. */
	public record Contents(Map<String, Long> items, List<String> unknown) {
		public boolean isEmpty() { return items.isEmpty() && unknown.isEmpty(); }
	}

	/** Reads a sack menu. {@code idForName} turns a display name into a SkyBlock id (null if unknown); used when a slot has no id. */
	public static Contents read(List<Slot> slots, java.util.function.Function<String, String> idForName) {
		Map<String, Long> items = new LinkedHashMap<>();
		List<String> unknown = new java.util.ArrayList<>();
		for (Slot s : slots) {
			String gem = gemType(s.name());
			if (gem != null) {
				Map<String, Long> g = gems(gem, s.lore());
				if (!g.isEmpty()) {
					g.forEach((id, n) -> { if (n > 0) items.merge(id, n, Long::sum); });
					continue;
				}
			}
			long n = stored(s.lore());
			if (n < 0) continue; // a button or filler, not an item
			if (n == 0) continue;
			String id = s.id() != null && !s.id().isEmpty() ? s.id() : idForName.apply(s.name());
			if (id == null) unknown.add(s.name() + " x" + n);
			else items.merge(id, n, Long::sum);
		}
		return new Contents(items, unknown);
	}
}
