package dev.tige.coaltracker.calendar;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResetsTest {
	private static final ZoneId ET = ZoneId.of("America/New_York");

	private static long et(int y, int mo, int d, int h, int mi) {
		return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ET).toInstant().toEpochMilli();
	}

	@Test
	void dailyIsNextMidnightEastern() {
		assertEquals(et(2026, 12, 9, 0, 0), Resets.nextDaily(et(2026, 12, 8, 21, 7)));
		assertEquals(et(2026, 12, 10, 0, 0), Resets.nextDaily(et(2026, 12, 9, 0, 0)), "exactly at midnight the next one is a day away");
		// Daylight saving: the day after the March change is 23 hours, midnight is still midnight.
		assertEquals(et(2027, 3, 15, 0, 0), Resets.nextDaily(et(2027, 3, 14, 12, 0)));
	}

	@Test
	void electionMatchesTheCalendar() {
		long now = et(2026, 12, 8, 21, 7);
		Schedule.Occurrence o = Schedule.next(SbEvent.ELECTION_OVER, now, Schedule.Office.NONE);
		long at = Resets.nextElection(now);
		assertTrue(at > now);
		assertTrue(o.ongoing(now) || o.start() == at, "same day as the calendar's Election over");
		assertEquals(3, SkyblockClock.month(SkyblockClock.day(at)));
		assertEquals(27, SkyblockClock.dayOfMonth(SkyblockClock.day(at)));
		assertTrue(at - now <= SkyblockClock.YEAR_MS);
	}

	@Test
	void electionOnItsOwnDayPointsAtNextYear() {
		long start = Resets.nextElection(et(2026, 12, 8, 21, 7));
		assertEquals(start + SkyblockClock.YEAR_MS, Resets.nextElection(start));
		assertEquals(start + SkyblockClock.YEAR_MS, Resets.nextElection(start + 60_000));
	}

	@Test
	void listIsSoonestFirstAndSkipsUnknownCookie() {
		long now = et(2026, 12, 8, 21, 0);
		List<Resets.Reset> noCookie = Resets.upcoming(now, -1);
		assertTrue(noCookie.stream().noneMatch(r -> r.kind() == Resets.Kind.COOKIE));
		List<Resets.Reset> withCookie = Resets.upcoming(now, 30 * 60_000L);
		assertEquals(Resets.Kind.COOKIE, withCookie.get(0).kind(), "cookie in 30 min comes before midnight");
		assertEquals(Resets.Kind.DAILY, withCookie.get(1).kind());
		for (int i = 1; i < withCookie.size(); i++) assertTrue(withCookie.get(i - 1).at() <= withCookie.get(i).at());
		assertTrue(Resets.upcoming(now, 0).stream().noneMatch(r -> r.kind() == Resets.Kind.COOKIE), "an ended cookie is not a reset");
	}

	@Test
	void petAtKatIsListedWhileAhead() {
		long now = et(2026, 12, 8, 21, 0);
		List<Resets.Reset> list = Resets.upcoming(now, -1, now + 3_600_000L, "Scatha to Uncommon");
		assertEquals(Resets.Kind.PET, list.get(0).kind(), "ready in 1 h comes before midnight");
		assertEquals("Scatha to Uncommon", list.get(0).note());
		assertEquals(Resets.Kind.DAILY.note, list.get(1).note(), "other rows keep their note");
		assertTrue(Resets.upcoming(now, -1, now - 1, "Scatha").stream().noneMatch(r -> r.kind() == Resets.Kind.PET), "a ready pet is not ahead");
		assertTrue(Resets.upcoming(now, -1, -1, null).stream().noneMatch(r -> r.kind() == Resets.Kind.PET), "no pet, no row");
		assertEquals(Resets.Kind.PET.note, new Resets.Reset(Resets.Kind.PET, now, null).note());
	}
}
