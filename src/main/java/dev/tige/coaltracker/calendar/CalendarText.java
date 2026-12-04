package dev.tige.coaltracker.calendar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jacob's contest crops from Hypixel's text (3.10.0, idea G2). Pure: no game classes.
 *
 * <p>Hypixel names the three crops of upcoming contests in the tab list ("Jacob's Contest" widget),
 * in Jacob's menu and in the Calendar menu (wiki, Jacob's Farming Contest page). Tige's captures do not
 * contain that text yet, so the readers are deliberately loose: a "Jacob's ... Contest" line followed
 * by lines naming crops, with an optional "in 12m 30s" style time. Check against a capture (decision EC4).
 */
public final class CalendarText {
	private CalendarText() {}

	/** Farming contest crops, longest names first so "Sugar Cane" wins over shorter matches. */
	public static final String[] CROPS = {"Cocoa Beans", "Nether Wart", "Sugar Cane", "Moonflower", "Sunflower", "Wild Rose",
			"Mushroom", "Pumpkin", "Potato", "Carrot", "Cactus", "Melon", "Wheat"};

	private static final Pattern JACOB = Pattern.compile("(?i)jacob'?s?\\s+(farming\\s+)?contest");
	private static final Pattern DURATION = Pattern.compile("(?i)(?:(\\d+)\\s*d)?\\s*(?:(\\d+)\\s*h)?\\s*(?:(\\d+)\\s*m(?:in)?)?\\s*(?:(\\d+)\\s*s)?");
	private static final Pattern MONTH_YEAR = Pattern.compile("(?i)\\b((?:early |late )?(?:spring|summer|autumn|winter))\\b,?\\s*(?:year\\s*(\\d+))?");
	private static final Pattern DAY_NAME = Pattern.compile("(?i)^(?:day\\s*)?(\\d{1,2})(?:st|nd|rd|th)?$");
	private static final Pattern MONTH_DAY = Pattern.compile("(?i)\\b((?:early |late )?(?:spring|summer|autumn|winter))\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b");

	public static boolean isJacobLine(String line) {
		return JACOB.matcher(line).find();
	}

	/** The crop a short line names, or null ("○ Wheat", "☘ Sugar Cane ✔"). Long lines are descriptions, not crop lines. */
	public static String crop(String line) {
		String t = line.trim();
		if (t.isEmpty() || t.length() > 32) return null;
		String low = t.toLowerCase(Locale.ROOT);
		for (String c : CROPS) if (low.contains(c.toLowerCase(Locale.ROOT))) return c;
		if (low.contains("cocoa")) return "Cocoa Beans";
		if (low.contains("wart")) return "Nether Wart";
		return null;
	}

	/** The first duration in a line, in ms, or -1: "Starts in: 12m 30s", "1h 5m", "45s". */
	public static long duration(String line) {
		Matcher m = DURATION.matcher(line);
		while (m.find()) {
			if (m.group(1) == null && m.group(2) == null && m.group(3) == null && m.group(4) == null) continue;
			long ms = 0;
			if (m.group(1) != null) ms += Long.parseLong(m.group(1)) * 86_400_000L;
			if (m.group(2) != null) ms += Long.parseLong(m.group(2)) * 3_600_000L;
			if (m.group(3) != null) ms += Long.parseLong(m.group(3)) * 60_000L;
			if (m.group(4) != null) ms += Long.parseLong(m.group(4)) * 1000L;
			return ms;
		}
		return -1;
	}

	/** Crops found after a Jacob line, with the time to the contest if one was given and whether it is running now. */
	public record Contest(List<String> crops, long inMs, boolean running) {}

	/**
	 * Reads one block of lines (tab list, or an item's lore) for a Jacob contest: the crops on the up to
	 * six lines after the "Jacob's Contest" line. Null without one, or with fewer than one crop.
	 */
	public static Contest contest(List<String> lines) {
		for (int i = 0; i < lines.size(); i++) {
			if (!isJacobLine(lines.get(i))) continue;
			List<String> crops = new ArrayList<>();
			long in = -1;
			boolean running = false;
			for (int j = i; j < Math.min(lines.size(), i + 7); j++) {
				String l = lines.get(j).trim();
				if (j > i && (l.isEmpty() || (l.endsWith(":") && crop(l) == null && !l.toLowerCase(Locale.ROOT).contains("in")))) break;
				String low = l.toLowerCase(Locale.ROOT);
				if (low.contains("active") || low.contains("ends in") || low.contains("ongoing")) running = true;
				if (j > i) {
					String c = crop(l);
					if (c != null && !crops.contains(c)) crops.add(c);
				}
				if (in < 0 && (low.contains("in") || low.contains("start"))) in = duration(l.replaceAll("(?i)[^0-9dhms ]", " "));
			}
			if (!crops.isEmpty()) return new Contest(crops, running ? -1 : in, running);
		}
		return null;
	}

	/** Month and year of a Calendar menu title such as "Late Winter, Year 527"; null if the title has no month. */
	public static int[] titleMonth(String title) {
		Matcher m = MONTH_YEAR.matcher(title);
		if (!m.find()) return null;
		int month = SkyblockClock.monthOf(m.group(1));
		int year = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
		return month == 0 ? null : new int[]{month, year};
	}

	/** Day of month from a Calendar item name: "Day 24", "24", "24th", or "Late Winter 24th" (then the month too). */
	public static int[] itemDay(String name) {
		String t = name.trim();
		Matcher md = MONTH_DAY.matcher(t);
		if (md.find()) return new int[]{Integer.parseInt(md.group(2)), SkyblockClock.monthOf(md.group(1))};
		Matcher m = DAY_NAME.matcher(t);
		return m.matches() ? new int[]{Integer.parseInt(m.group(1)), 0} : null;
	}

	/**
	 * Which SkyBlock day a reading is about. {@code inMs} >= 0: the Jacob day whose start is nearest to
	 * now + inMs. Running: today's contest. Otherwise the next contest to start.
	 */
	public static long jacobDay(long now, long inMs, boolean running) {
		long today = SkyblockClock.day(now);
		if (running && SbEvent.JACOB.matches(today)) return today;
		long d = today + 1;
		while (!SbEvent.JACOB.matches(d)) d++;
		if (inMs < 0) return d;
		long target = now + inMs, best = d;
		for (long c = d; c <= SkyblockClock.day(target) + 3; c += 3)
			if (Math.abs(SkyblockClock.dayStart(c) - target) < Math.abs(SkyblockClock.dayStart(best) - target)) best = c;
		return best;
	}

}
