package dev.tige.coaltracker.calendar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The reset clock (4.0.0-beta.7, idea G36): the next real-time resets in one list, soonest first.
 * Pure: no game classes. Only resets that fall on a known clock time are listed (decision RC1):
 * <ul>
 *   <li>Daily reset: midnight US Eastern (the HotM "Daily Grind" lore in capture-20261123-164226, decision DL).</li>
 *   <li>Booster Cookie ends: from the tab list footer, only when its time left is known.</li>
 *   <li>Election over: the {@link SbEvent#ELECTION_OVER} day of the SkyBlock calendar.</li>
 * </ul>
 * The free Rift infusion (every 4 h, up to 3 stored) and Experimentation Table charges (each back 24 h
 * after use) run on the player's own timers, so they are not listed until a capture shows their text.
 * <p>Since 4.0.0-beta.33 (idea G40) the pet with Kat is listed too, while its ready time is ahead and known
 * (Kat names it in chat), with the pet's name in place of the kind's note.
 */
public final class Resets {
	private Resets() {}

	public enum Kind {
		DAILY("Daily reset", "Commissions bonus, dailies, Daily Grind"),
		COOKIE("Booster Cookie ends", "Bits and the cookie buffs stop"),
		ELECTION("Election over", "New mayor and minister"),
		/** The pet with Kat is ready (G40). Its row names the pet instead of this note. */
		PET("Pet upgrade ready", "Pick it up at Kat");

		public final String label, note;

		Kind(String label, String note) {
			this.label = label;
			this.note = note;
		}
	}

	/** One reset. {@code detail} replaces the kind's note when set (the pet with Kat). */
	public record Reset(Kind kind, long at, String detail) {
		public Reset(Kind kind, long at) {
			this(kind, at, null);
		}

		public String note() {
			return detail == null || detail.isEmpty() ? kind.note : detail;
		}
	}

	/** Midnight US Eastern after {@code now} (the dailies' own reset). */
	public static long nextDaily(long now) {
		return dev.tige.coaltracker.dailies.DailyText.nextReset(now);
	}

	/** Start of the next "Election over" day (Late Spring 27), strictly after {@code now}. */
	public static long nextElection(long now) {
		long today = SkyblockClock.day(now);
		long year = Math.floorDiv(today, SkyblockClock.DAYS_PER_YEAR);
		for (long y = year; y <= year + 1; y++) {
			long d = y * SkyblockClock.DAYS_PER_YEAR + (long) (SbEvent.ELECTION_OVER.monthFrom - 1) * SkyblockClock.DAYS_PER_MONTH + (SbEvent.ELECTION_OVER.dayFrom - 1);
			long at = SkyblockClock.dayStart(d);
			if (at > now) return at;
		}
		return -1;
	}

	/**
	 * Every known reset after {@code now}, soonest first.
	 *
	 * @param cookieLeft Booster Cookie time left in ms, or a negative number when not known or not active
	 */
	public static List<Reset> upcoming(long now, long cookieLeft) {
		return upcoming(now, cookieLeft, -1, null);
	}

	/**
	 * Every known reset after {@code now}, soonest first, with the pet upgrade.
	 *
	 * @param petReadyAt when the pet with Kat is ready, or a negative number when no pet is with her or the time is not known
	 * @param petDetail  what to show for it ("Scatha to Uncommon")
	 */
	public static List<Reset> upcoming(long now, long cookieLeft, long petReadyAt, String petDetail) {
		List<Reset> out = new ArrayList<>();
		if (petReadyAt > now) out.add(new Reset(Kind.PET, petReadyAt, petDetail));
		out.add(new Reset(Kind.DAILY, nextDaily(now)));
		if (cookieLeft > 0) out.add(new Reset(Kind.COOKIE, now + cookieLeft));
		long e = nextElection(now);
		if (e > now) out.add(new Reset(Kind.ELECTION, e));
		out.sort(Comparator.comparingLong(Reset::at));
		return out;
	}
}
