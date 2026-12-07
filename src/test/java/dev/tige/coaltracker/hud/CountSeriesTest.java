package dev.tige.coaltracker.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CountSeriesTest {
	@Test
	void addsPointsOnlyAfterTheSpacing() {
		CountSeries s = new CountSeries();
		s.observe(0, 0);
		s.observe(5_000, 2);
		s.observe(14_999, 3);
		assertEquals(1, s.size());
		s.observe(15_000, 4);
		assertEquals(2, s.size());
	}

	@Test
	void needsThreePointsForALine() {
		CountSeries s = new CountSeries();
		s.observe(0, 0);
		s.observe(15_000, 5);
		assertEquals(1, s.perHour().length);
		s.observe(30_000, 10);
		assertEquals(2, s.perHour().length);
		// 5 per 15 s = 1200 per hour
		assertEquals(1200, s.perHour()[1], 1e-9);
	}

	@Test
	void startsOverWhenTimeOrCountGoesBack() {
		CountSeries s = new CountSeries();
		for (int i = 0; i < 5; i++) s.observe(i * 15_000L, i * 3);
		assertEquals(5, s.size());
		s.observe(1_000, 0);
		assertEquals(1, s.size());
		for (int i = 1; i < 4; i++) s.observe(i * 15_000L, 50);
		s.observe(80_000, 1);
		assertEquals(1, s.size());
	}

	@Test
	void sameArrayUntilAPointIsAdded() {
		CountSeries s = new CountSeries();
		for (int i = 0; i < 4; i++) s.observe(i * 15_000L, i);
		double[] a = s.perHour();
		s.observe(50_000, 4);
		assertSame(a, s.perHour());
		s.observe(60_000, 5);
		assertNotSame(a, s.perHour());
	}

	@Test
	void longSessionsStayBoundedAndDrawFortyPoints() {
		CountSeries s = new CountSeries();
		for (long i = 0; i < 5_000; i++) s.observe(i * 15_000L, i * 2);
		assertTrue(s.size() <= CountSeries.MAX_POINTS);
		assertEquals(CountSeries.DRAWN, s.perHour().length);
		assertEquals(480, s.perHour()[CountSeries.DRAWN - 1], 1e-6);
	}
}
