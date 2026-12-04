package dev.tige.coaltracker.afford;

import dev.tige.coaltracker.analytics.SkillCompare.Lite;
import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AffordMathTest {
	private static final long MIN = 60_000L, HOUR = 3_600_000L;

	private static Lite s(Activity a, long ms, double coins) {
		return new Lite("20261130-1200", a, 0, ms, coins, 0);
	}

	@Test
	void ratesAverageLastTenOfEachSkillFastestFirst() {
		List<Lite> l = new ArrayList<>();
		l.add(s(Activity.FISHING, HOUR, 20_000_000));
		l.add(s(Activity.MINING, 10 * MIN, 999_000_000)); // under 15 min: left out
		for (int i = 0; i < 10; i++) l.add(s(Activity.MINING, HOUR, 10_000_000));
		l.add(s(Activity.MINING, HOUR, 500_000_000)); // 11th mining session: left out
		l.add(s(Activity.SLAYER, HOUR, 0)); // no coins: no rate
		var r = AffordMath.rates(l);
		assertEquals(2, r.size());
		assertEquals(Activity.FISHING, r.get(0).activity());
		assertEquals(20_000_000, r.get(0).perHour(), 1e-6);
		assertEquals(Activity.MINING, r.get(1).activity());
		assertEquals(10_000_000, r.get(1).perHour(), 1e-6);
		assertEquals(10, r.get(1).sessions());
	}

	@Test
	void exactlyFifteenMinutesCounts() {
		var r = AffordMath.rates(List.of(s(Activity.FORAGING, 15 * MIN, 1_000_000)));
		assertEquals(4_000_000, r.get(0).perHour(), 1e-6);
	}

	@Test
	void neededTakesOffPurse() {
		assertEquals(700, AffordMath.needed(1000, 300.0));
		assertEquals(0, AffordMath.needed(1000, 5000.0));
		assertEquals(1000, AffordMath.needed(1000, null));
		assertEquals(1000, AffordMath.needed(1000, -5.0));
	}

	@Test
	void hoursAndText() {
		assertEquals(0, AffordMath.hours(0, 0));
		assertTrue(Double.isNaN(AffordMath.hours(10, 0)));
		assertEquals(2.5, AffordMath.hours(25_000_000, 10_000_000), 1e-9);
		assertEquals("2h 30m", AffordMath.hoursText(2.5));
		assertEquals("1m", AffordMath.hoursText(0.001));
		assertEquals("45m", AffordMath.hoursText(0.75));
		assertEquals("1,240h", AffordMath.hoursText(1240));
		assertEquals("-", AffordMath.hoursText(Double.NaN));
	}

	@Test
	void readsPurseAndPiggyLinesFromCaptures() {
		assertEquals(19_354_333, AffordMath.purse(List.of("12/01/26 m14AB", "Purse: 19,354,333", "Bits: 1,234")), 1e-6);
		assertEquals(53_370_196, AffordMath.purse(List.of("Piggy: 53,370,196")), 1e-6);
		assertEquals(1_234.5, AffordMath.purseLine("Purse: 1,234.5 (+50)"), 1e-6);
		assertNull(AffordMath.purse(List.of("Bits: 1,234", "Motes: 5")));
		assertNull(AffordMath.purseLine(null));
	}
}
