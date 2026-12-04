package dev.tige.coaltracker.buffs;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text readers for buff timers (3.11.0, idea G6). Pure: no game classes, so unit tested.
 *
 * <p>Sources: the tab list footer ("Cookie Buff" section, "You have a God Potion active! ..."), tab
 * list lines and the lore of the Active Effects menu the player opens. Hypixel's exact footer
 * wording was not in any capture when this was written, so the readers are loose: they look for
 * the buff's name and the first time-looking text after it.
 */
public final class BuffText {
	private BuffText() {}

	/** A time read from text: at least {@code minMs}, below {@code maxMs} (the text's precision). */
	public record Left(long minMs, long maxMs) {
		public boolean precise() { return maxMs - minMs <= 2_000; }
	}

	private static final Pattern CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,3}):(\\d{2})(?::(\\d{2}))?(?![\\d:])");
	private static final Pattern UNIT = Pattern.compile("(\\d+)\\s*(years?|y|days?|d|hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\\b", Pattern.CASE_INSENSITIVE);

	/** Reads "1d 2h 3m 4s", "4d", "for 12m", "3 Days, 2 Hours", "59:30" or "1:02:03". Null when none. */
	public static Left duration(String text) {
		if (text == null) return null;
		Matcher c = CLOCK.matcher(text);
		if (c.find()) {
			long a = Long.parseLong(c.group(1)), b = Long.parseLong(c.group(2));
			long ms = c.group(3) == null ? (a * 60 + b) * 1000 : ((a * 60 + b) * 60 + Long.parseLong(c.group(3))) * 1000;
			return new Left(ms, ms + 1000);
		}
		Matcher u = UNIT.matcher(text);
		long total = 0, smallest = 0;
		boolean any = false;
		while (u.find()) {
			long n = Long.parseLong(u.group(1));
			String unit = u.group(2).toLowerCase(Locale.ROOT);
			long size;
			if (unit.startsWith("y")) size = 365L * 86_400_000;
			else if (unit.startsWith("d")) size = 86_400_000;
			else if (unit.startsWith("h")) size = 3_600_000;
			else if (unit.startsWith("m")) size = 60_000;
			else size = 1000;
			total += n * size;
			smallest = smallest == 0 ? size : Math.min(smallest, size);
			any = true;
		}
		return any ? new Left(total, total + smallest) : null;
	}

	public enum Cookie { ACTIVE, NOT_ACTIVE }

	/** Cookie state from the footer: the line after "Cookie Buff". Null when the footer has no such section. */
	public record CookieReading(Cookie state, Left left) {}

	public static CookieReading cookie(List<String> footer) {
		for (int i = 0; i < footer.size(); i++) {
			String line = footer.get(i).trim();
			if (!line.toLowerCase(Locale.ROOT).startsWith("cookie buff")) continue;
			// The value may sit on the same line or on the next non-empty one.
			String rest = line.substring("cookie buff".length()).trim();
			for (int j = i + 1; rest.isEmpty() && j < footer.size(); j++) rest = footer.get(j).trim();
			if (rest.isEmpty()) return null;
			if (rest.toLowerCase(Locale.ROOT).contains("not active")) return new CookieReading(Cookie.NOT_ACTIVE, null);
			Left left = duration(rest);
			return left == null ? null : new CookieReading(Cookie.ACTIVE, left);
		}
		return null;
	}

	/** God Potion time from "You have a God Potion active! ..." (footer), or null. */
	public static Left godPotion(List<String> lines) {
		for (String line : lines) {
			String lower = line.toLowerCase(Locale.ROOT);
			int at = lower.indexOf("god potion");
			if (at < 0 || !lower.contains("active")) continue;
			Left left = duration(line.substring(at));
			if (left != null) return left;
		}
		return null;
	}

	/** True when a line names the Filet O' Fortune (apostrophe styles vary). */
	public static boolean isFilet(String line) {
		return line.toLowerCase(Locale.ROOT).replace('’', '\'').contains("filet o' fortune");
	}

	/** Filet O' Fortune time from any line naming it ("Filet O' Fortune I: 59m", "Filet O' Fortune I 12:34"), or null. */
	public static Left filet(List<String> lines) {
		for (String line : lines) {
			if (!isFilet(line)) continue;
			String lower = line.toLowerCase(Locale.ROOT).replace('’', '\'');
			String after = line.substring(lower.indexOf("filet o' fortune") + "filet o' fortune".length());
			// Skip the roman numeral level so "I" is not read; durations need a digit anyway.
			Left left = duration(after);
			if (left != null) return left;
		}
		return null;
	}

	/** Chat line saying the Filet effect ran out. Wording not captured yet, so loose. */
	public static boolean filetEnded(String chat) {
		if (!isFilet(chat)) return false;
		String l = chat.toLowerCase(Locale.ROOT);
		return l.contains("expired") || l.contains("worn off") || l.contains("wore off") || l.contains("has ended") || l.contains("ran out");
	}

	/** "1d 3h", "42m", "12s": the largest two units. */
	public static String shortTime(long ms) {
		long s = Math.max(0, ms / 1000);
		long d = s / 86_400, h = s % 86_400 / 3600, m = s % 3600 / 60, sec = s % 60;
		if (d > 0) return d + "d " + h + "h";
		if (h > 0) return h + "h " + m + "m";
		if (m > 0) return m + "m " + sec + "s";
		return sec + "s";
	}
}
