package dev.tige.coaltracker.coleweight;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Powder gains from the tab list's Powders widget ("Powders:" then "Mithril: 1,234,567",
 * "Gemstone: ...", "Glacite: ..."). The widget shows powder you have right now, so a rise is a gain
 * and a drop is powder spent, which is ignored. Pure: no game classes.
 *
 * <p>The first reading, and the first after the widget was missing or counting was off, only sets
 * the starting point. That way powder earned while the mod was not looking is never counted at once.
 */
public final class PowderWatch {
	private static final Pattern LINE = Pattern.compile("^(Mithril|Gemstone|Glacite)(?: Powder)?: ([\\d,]+)$");

	private final Map<String, Long> last = new HashMap<>();

	/** The widget's values by powder key ({@link CwRates#MITHRIL_POWDER}...), or an empty map when the widget is not shown. */
	public static Map<String, Long> read(List<String> tabLines) {
		Map<String, Long> out = new LinkedHashMap<>();
		boolean header = false;
		for (String raw : tabLines) {
			String l = raw.trim();
			if (l.equals("Powders:") || l.equals("Powder:")) header = true;
			Matcher m = LINE.matcher(l);
			if (!m.matches()) continue;
			try {
				out.put(key(m.group(1)), Long.parseLong(m.group(2).replace(",", "")));
			} catch (NumberFormatException ignored) {}
		}
		return header ? out : Map.of();
	}

	static String key(String name) {
		return switch (name) {
			case "Mithril" -> CwRates.MITHRIL_POWDER;
			case "Gemstone" -> CwRates.GEMSTONE_POWDER;
			default -> CwRates.GLACITE_POWDER;
		};
	}

	/**
	 * Takes a new reading and returns the powder gained since the last one, by key. With
	 * {@code counting} false (outside the tracked areas, or the session is stopped) the reading only
	 * moves the starting point.
	 */
	public Map<String, Long> update(Map<String, Long> now, boolean counting) {
		Map<String, Long> gains = new LinkedHashMap<>();
		for (String k : CwRates.POWDERS) {
			Long v = now.get(k);
			if (v == null) {
				last.remove(k);
				continue;
			}
			Long before = last.put(k, v);
			if (counting && before != null && v > before) gains.put(k, v - before);
		}
		return gains;
	}

	public void forget() {
		last.clear();
	}

	public boolean seen() {
		return !last.isEmpty();
	}
}
