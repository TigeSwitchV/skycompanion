package dev.tige.coaltracker.calendar;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CalendarTest {
	private static final long MIN = 60_000L;
	private static final Schedule.Office NONE = Schedule.Office.NONE;

	private static long at(int year, int month, int dom) {
		return SkyblockClock.dayStart(SkyblockClock.dayOf(year, month, dom));
	}

	@Test
	void clockMatchesEpoch() {
		assertEquals(0, SkyblockClock.day(SkyblockClock.EPOCH_MS));
		assertEquals("Early Spring 1, Year 1", SkyblockClock.date(0));
		assertEquals("Late Winter 31, Year 1", SkyblockClock.date(371));
		assertEquals("Early Spring 1, Year 2", SkyblockClock.date(372));
		assertEquals(124 * 3_600_000L, SkyblockClock.YEAR_MS);
		assertEquals("12:00", SkyblockClock.clock(SkyblockClock.EPOCH_MS + SkyblockClock.DAY_MS / 2));
		long d = SkyblockClock.dayOf(527, 12, 24);
		assertEquals(527, SkyblockClock.year(d));
		assertEquals(12, SkyblockClock.month(d));
		assertEquals(24, SkyblockClock.dayOfMonth(d));
		assertEquals(12, SkyblockClock.monthOf("late winter"));
		assertEquals(2, SkyblockClock.monthOf("Spring"));
	}

	@Test
	void darkAuctionAtFiftyFiveAndJacobAtFifteen() {
		long now = ZonedDateTime.of(2026, 11, 26, 2, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli();
		Schedule.Occurrence da = Schedule.next(SbEvent.DARK_AUCTION, now, NONE);
		assertEquals(55, Instant.ofEpochMilli(da.start()).atZone(ZoneOffset.UTC).getMinute());
		assertEquals(5 * MIN, da.end() - da.start());
		Schedule.Occurrence jacob = Schedule.next(SbEvent.JACOB, now, NONE);
		assertEquals(15, Instant.ofEpochMilli(jacob.start()).atZone(ZoneOffset.UTC).getMinute());
		assertEquals(20 * MIN, jacob.end() - jacob.start());
		assertTrue(jacob.start() - now <= 60 * MIN);
		// Every hour, 124 of each per SkyBlock year.
		assertEquals(60 * MIN, Schedule.nextN(SbEvent.DARK_AUCTION, now, NONE, 2).get(1).start() - da.start());
	}

	@Test
	void ongoingJacobIsReturned() {
		long s = SkyblockClock.dayStart(1);
		Schedule.Occurrence j = Schedule.next(SbEvent.JACOB, s + 5 * MIN, NONE);
		assertEquals(s, j.start());
		assertTrue(j.ongoing(s + 5 * MIN));
	}

	@Test
	void cultMeetsOnSeventhFirstSixHours() {
		Schedule.Occurrence c = Schedule.next(SbEvent.CULT, at(500, 4, 1), NONE);
		assertEquals(at(500, 4, 7), c.start());
		assertEquals(5 * MIN, c.end() - c.start());
		Schedule.Occurrence after = Schedule.next(SbEvent.CULT, c.end(), NONE);
		assertEquals(at(500, 4, 14), after.start());
		assertEquals(at(500, 5, 7), Schedule.next(SbEvent.CULT, at(500, 4, 28) + 6 * MIN, NONE).start());
	}

	@Test
	void yearlyStretches() {
		Schedule.Occurrence spooky = Schedule.next(SbEvent.SPOOKY, at(500, 1, 1), NONE);
		assertEquals(at(500, 8, 29), spooky.start());
		assertEquals(at(500, 9, 1), spooky.end());
		Schedule.Occurrence hop = Schedule.next(SbEvent.HOPPITY, at(500, 2, 10), NONE);
		assertEquals(at(500, 1, 1), hop.start());
		assertEquals(at(500, 4, 1), hop.end());
		Schedule.Occurrence zoo = Schedule.next(SbEvent.ZOO, at(500, 5, 1), NONE);
		assertEquals(at(500, 10, 1), zoo.start());
		assertEquals(at(500, 10, 4), zoo.end());
		Schedule.Occurrence ny = Schedule.next(SbEvent.NEW_YEAR, at(500, 12, 30), NONE);
		assertEquals(at(500, 12, 29), ny.start());
		assertEquals(at(501, 1, 1), ny.end());
		assertEquals(at(501, 12, 29), Schedule.next(SbEvent.NEW_YEAR, at(501, 1, 1), NONE).start());
	}

	@Test
	void mayorEventsNeedTheMayorThisTerm() {
		long now = at(500, 5, 10);
		long term = at(500, 3, 27);
		Schedule.Office marina = new Schedule.Office("Marina", "Cole", term + MIN);
		Schedule.Occurrence ff = Schedule.next(SbEvent.FISHING_FESTIVAL, now, marina);
		assertEquals(at(500, 6, 1), ff.start());
		assertEquals(at(500, 6, 4), ff.end());
		assertEquals(Schedule.Sure.MAYOR, ff.sure());
		assertNull(Schedule.next(SbEvent.STOCK_EXCHANGE, now, marina));
		Schedule.Occurrence fiesta = Schedule.next(SbEvent.MINING_FIESTA, now, marina);
		assertEquals(Schedule.Sure.MINISTER, fiesta.sure());
		assertEquals(term, fiesta.start());
		assertEquals(term + SkyblockClock.YEAR_MS, fiesta.end());
		// Read before this term began: unknown again.
		Schedule.Office stale = new Schedule.Office("Marina", null, term - MIN);
		assertFalse(stale.known(now));
		assertEquals(Schedule.Sure.UNKNOWN, Schedule.next(SbEvent.FISHING_FESTIVAL, now, stale).sure());
		// Never past the end of the term.
		assertNull(Schedule.next(SbEvent.FISHING_FESTIVAL, at(501, 3, 5), new Schedule.Office("Marina", null, at(500, 3, 28))));
		assertEquals(at(501, 3, 27), SkyblockClock.dayStart(SkyblockClock.termStartDay(SkyblockClock.day(at(501, 3, 27)))));
		assertEquals(at(500, 3, 27), SkyblockClock.dayStart(SkyblockClock.termStartDay(SkyblockClock.day(at(501, 3, 26)))));
	}

	@Test
	void upcomingListsEveryTimedEvent() {
		List<Schedule.Occurrence> all = Schedule.upcoming(at(500, 5, 10) + 3 * MIN, NONE);
		// Mayor events are listed as "unknown" until the tab list is read.
		assertEquals(SbEvent.values().length, all.size());
		for (int i = 1; i < all.size(); i++) {
			boolean prevOn = all.get(i - 1).ongoing(at(500, 5, 10) + 3 * MIN), on = all.get(i).ongoing(at(500, 5, 10) + 3 * MIN);
			if (prevOn == on) assertTrue(all.get(i - 1).start() <= all.get(i).start());
			else assertTrue(prevOn);
		}
	}

	@Test
	void remindersFireOncePerOccurrence() {
		Reminders r = new Reminders();
		Map<String, Integer> leads = Map.of("CULT", 5);
		long start = at(500, 4, 7);
		assertTrue(r.due(start - 6 * MIN, leads, NONE).isEmpty());
		List<Reminders.Due> due = r.due(start - 5 * MIN + 1000, leads, NONE);
		assertEquals(1, due.size());
		assertEquals(start, due.get(0).occurrence().start());
		assertTrue(r.due(start - 4 * MIN, leads, NONE).isEmpty());
		// Joining late inside the lead time still reminds.
		Reminders late = new Reminders();
		assertEquals(1, late.due(start - MIN, leads, NONE).size());
		// After it started, no "starts in" reminder.
		assertTrue(new Reminders().due(start + MIN, leads, NONE).isEmpty());
	}

	@Test
	void whenItStartsReminder() {
		Reminders r = new Reminders();
		Map<String, Integer> leads = Map.of("SPOOKY", 0);
		long start = at(500, 8, 29);
		assertTrue(r.due(start - 1000, leads, NONE).isEmpty());
		assertEquals(1, r.due(start + 1000, leads, NONE).size());
		assertTrue(r.due(start + 2000, leads, NONE).isEmpty());
		assertTrue(new Reminders().due(start + 5 * MIN, leads, NONE).isEmpty());
	}

	@Test
	void frequentEventsRemindForTheNextOneToo() {
		// Starlyn every 20 min with a 30 min lead: right after one starts, the next one is already inside the lead.
		Reminders r = new Reminders();
		Map<String, Integer> leads = Map.of("STARLYN", 30);
		long s = SkyblockClock.dayStart(100);
		List<Reminders.Due> due = r.due(s + 1000, leads, NONE);
		assertEquals(1, due.size());
		assertEquals(SkyblockClock.dayStart(101), due.get(0).occurrence().start());
	}

	@Test
	void leadLabels() {
		assertEquals("Off", Reminders.leadLabel(-1));
		assertEquals("When it starts", Reminders.leadLabel(0));
		assertEquals("5 min before", Reminders.leadLabel(5));
		assertEquals("1 hour before", Reminders.leadLabel(60));
		assertEquals("12 hours before", Reminders.leadLabel(720));
		assertEquals(0, Reminders.leadIndex(null));
		assertEquals(5, Reminders.leadIndex(5));
	}

	@Test
	void tabListJacobWidget() {
		List<String> tab = List.of("Pests:", " Alive: 0", "", "Jacob's Contest:", " Starts In: 12m 30s", " ○ Wheat", " ○ Cactus", " ○ Sugar Cane", "", "Visitors: (3)");
		CalendarText.Contest c = CalendarText.contest(tab);
		assertNotNull(c);
		assertEquals(List.of("Wheat", "Cactus", "Sugar Cane"), c.crops());
		assertEquals(12 * MIN + 30_000, c.inMs());
		assertFalse(c.running());
		List<String> active = List.of("Jacob's Contest: ACTIVE", " ☘ Nether Wart ✔", " ○ Cocoa Beans", " ○ Mushroom", " Ends In: 5m 2s");
		CalendarText.Contest a = CalendarText.contest(active);
		assertEquals(List.of("Nether Wart", "Cocoa Beans", "Mushroom"), a.crops());
		assertTrue(a.running());
		assertNull(CalendarText.contest(List.of("Area: Garden", "Wheat Collection")));
	}

	@Test
	void calendarLore() {
		List<String> lore = List.of("Late Winter 24th, Year 527", "", "Jacob's Farming Contest", "○ Potato", "○ Carrot", "○ Melon", "", "Dark Auction");
		CalendarText.Contest c = CalendarText.contest(lore);
		assertEquals(List.of("Potato", "Carrot", "Melon"), c.crops());
		assertArrayEquals(new int[]{12, 527}, CalendarText.titleMonth("Late Winter, Year 527"));
		assertArrayEquals(new int[]{2, 0}, CalendarText.titleMonth("Spring"));
		assertNull(CalendarText.titleMonth("Calendar and Events"));
		assertArrayEquals(new int[]{24, 0}, CalendarText.itemDay("Day 24"));
		assertArrayEquals(new int[]{3, 0}, CalendarText.itemDay("3rd"));
		assertArrayEquals(new int[]{24, 12}, CalendarText.itemDay("Late Winter 24th, Year 527"));
		long now = at(527, 12, 1);
		long d = EventCalendar.menuDay("Late Winter 25th", lore, null, new CalendarText.Contest(List.of("Potato"), -1, false), now);
		assertEquals(SkyblockClock.dayOf(527, 12, 25), d);
		assertEquals(SkyblockClock.dayOf(527, 12, 4), EventCalendar.menuDay("Day 4", List.of(), new int[]{12, 0}, new CalendarText.Contest(List.of("Potato"), -1, false), now));
		// No year and the date has passed this year: next year.
		assertEquals(SkyblockClock.dayOf(528, 1, 4), EventCalendar.menuDay("Day 4", List.of(), new int[]{1, 0}, new CalendarText.Contest(List.of("Potato"), -1, false), now));
		assertEquals(Long.MIN_VALUE, EventCalendar.menuDay("Enchanted Wheat", List.of(), null, new CalendarText.Contest(List.of("Wheat"), -1, false), now));
	}

	@Test
	void jacobDayFromTimes() {
		long jacobDay = 4; // 4 mod 3 == 1
		long now = SkyblockClock.dayStart(jacobDay) - 13 * MIN;
		assertEquals(jacobDay, CalendarText.jacobDay(now, 13 * MIN, false));
		assertEquals(jacobDay, CalendarText.jacobDay(now, -1, false));
		assertEquals(jacobDay + 3, CalendarText.jacobDay(now, 73 * MIN, false));
		assertEquals(jacobDay, CalendarText.jacobDay(SkyblockClock.dayStart(jacobDay) + MIN, -1, true));
		assertEquals(12 * MIN + 30_000, CalendarText.duration("Starts In: 12m 30s"));
		assertEquals(3_600_000L + 5 * MIN, CalendarText.duration("1h 5m"));
		assertEquals(-1, CalendarText.duration("soon"));
	}

	@Test
	void jacobBookKeepsFullSets() {
		JacobBook b = new JacobBook();
		assertFalse(b.put(5, List.of("Wheat")), "not a Jacob day");
		assertTrue(b.put(4, List.of("Wheat", "Cactus", "Melon")));
		assertFalse(b.put(4, List.of("Wheat")));
		assertEquals(3, b.crops(4).size());
		JacobBook c = new JacobBook();
		c.load(b.toJson());
		assertEquals(b.all(), c.all());
		c.prune(100);
		assertTrue(c.all().isEmpty());
	}
}
