package dev.tige.coaltracker.calendar;

import java.util.Locale;

/**
 * The SkyBlock calendar (3.10.0, idea G2). Pure: no game classes.
 *
 * <p>SkyBlock time starts at {@link #EPOCH_MS} (Year 1, Early Spring 1, 00:00). One SkyBlock day is
 * 20 real minutes, an hour 50 seconds, a month 31 days and a year 12 months (372 days, 124 real hours).
 * The same epoch matched Tige's capture of the Sky Mall "New day!" line to 1.7 s (decision EV4), and
 * the Dark Auction (every 3 days at real :55) and Jacob's contests (every 3 days at real :15) fall on it.
 */
public final class SkyblockClock {
	private SkyblockClock() {}

	public static final long EPOCH_MS = 1_560_275_700_000L;
	public static final long DAY_MS = 1_200_000L;
	public static final long HOUR_MS = DAY_MS / 24;
	public static final int DAYS_PER_MONTH = 31;
	public static final int DAYS_PER_YEAR = 372;
	public static final long YEAR_MS = DAY_MS * DAYS_PER_YEAR;

	public static final String[] MONTHS = {"Early Spring", "Spring", "Late Spring", "Early Summer", "Summer", "Late Summer",
			"Early Autumn", "Autumn", "Late Autumn", "Early Winter", "Winter", "Late Winter"};

	/** SkyBlock day number since the epoch (day 0 = Year 1, Early Spring 1). */
	public static long day(long ms) {
		return Math.floorDiv(ms - EPOCH_MS, DAY_MS);
	}

	public static long dayStart(long day) {
		return EPOCH_MS + day * DAY_MS;
	}

	public static int year(long day) {
		return (int) Math.floorDiv(day, DAYS_PER_YEAR) + 1;
	}

	/** 1 = Early Spring ... 12 = Late Winter. */
	public static int month(long day) {
		return (int) (Math.floorMod(day, DAYS_PER_YEAR) / DAYS_PER_MONTH) + 1;
	}

	/** Day of the month, 1 to 31. */
	public static int dayOfMonth(long day) {
		return (int) Math.floorMod(day, DAYS_PER_MONTH) + 1;
	}

	public static long dayOf(int year, int month, int dayOfMonth) {
		return (long) (year - 1) * DAYS_PER_YEAR + (long) (month - 1) * DAYS_PER_MONTH + (dayOfMonth - 1);
	}

	/** 1 to 12 for a month name such as "Late Winter" (any case), else 0. */
	public static int monthOf(String name) {
		String n = name.trim();
		for (int i = MONTHS.length - 1; i >= 0; i--) if (MONTHS[i].equalsIgnoreCase(n)) return i + 1;
		return 0;
	}

	/** "Late Winter 24, Year 527". */
	public static String date(long day) {
		return MONTHS[month(day) - 1] + " " + dayOfMonth(day) + ", Year " + year(day);
	}

	/** SkyBlock clock time of a moment, "14:30". */
	public static String clock(long ms) {
		long inDay = Math.floorMod(ms - EPOCH_MS, DAY_MS);
		int h = (int) (inDay / HOUR_MS);
		int m = (int) (inDay % HOUR_MS * 60 / HOUR_MS);
		return String.format(Locale.ROOT, "%02d:%02d", h, m);
	}

	/** The day the current mayor's term began: the latest Late Spring 27 on or before this day. */
	public static long termStartDay(long day) {
		long thisYear = dayOf(year(day), 3, 27);
		return thisYear <= day ? thisYear : thisYear - DAYS_PER_YEAR;
	}
}
