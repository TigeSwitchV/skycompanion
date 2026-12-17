package dev.tige.coaltracker.health;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LowFpsRuleTest {
	private static final int FREE = 260; // the game's "unlimited"

	/** Feeds one reading a second from {@code fromS} to {@code toS} (inclusive); returns how many times it switched. */
	private static int feed(LowFpsRule r, int fps, int limit, int fromS, int toS) {
		int switches = 0;
		for (int s = fromS; s <= toS; s++) if (r.observe(fps, limit, s * 1000L)) switches++;
		return switches;
	}

	@Test
	void onAfterTenSecondsUnderThirty() {
		LowFpsRule r = new LowFpsRule();
		feed(r, 25, FREE, 0, 9);
		assertFalse(r.on(), "9 s is not enough");
		assertTrue(r.observe(25, FREE, 10_000));
		assertTrue(r.on());
		assertEquals(1, r.times());
		assertEquals(25, r.fpsAtOn());
		assertEquals(10_000, r.since());
	}

	@Test
	void oneGoodSecondStartsTheWaitAgain() {
		LowFpsRule r = new LowFpsRule();
		feed(r, 20, FREE, 0, 8);
		r.observe(31, FREE, 9_000); // a lobby with nothing around for a moment
		feed(r, 20, FREE, 10, 19);
		assertFalse(r.on());
		feed(r, 20, FREE, 20, 20);
		assertTrue(r.on());
	}

	@Test
	void exactlyThirtyIsNotLow() {
		LowFpsRule r = new LowFpsRule();
		assertEquals(0, feed(r, LowFpsRule.LOW_FPS, FREE, 0, 60));
		assertFalse(r.on());
	}

	@Test
	void offOnlyAfterTenSecondsAtFortyOrMore() {
		LowFpsRule r = new LowFpsRule();
		feed(r, 20, FREE, 0, 10);
		assertTrue(r.on());
		// Between 30 and 40 it stays on: no flicker around the line
		assertEquals(0, feed(r, 35, FREE, 11, 60));
		assertTrue(r.on());
		feed(r, 40, FREE, 61, 70);
		assertTrue(r.on(), "9 s at 40 is not enough");
		assertTrue(r.observe(40, FREE, 71_000));
		assertFalse(r.on());
		assertEquals(71_000, r.since());
		assertEquals(1, r.times());
	}

	@Test
	void theGamesOwnCapIsNotLowFps() {
		LowFpsRule r = new LowFpsRule();
		// Minimised or long AFK (10), short AFK (30), or the player's own 30 FPS limit
		assertEquals(0, feed(r, 10, 10, 0, 30));
		assertEquals(0, feed(r, 29, 30, 31, 60));
		assertEquals(0, feed(r, 29, LowFpsRule.MIN_LIMIT, 61, 90));
		assertFalse(r.on());
		// A limit above the line still counts
		feed(r, 25, 60, 91, 101);
		assertTrue(r.on());
	}

	@Test
	void aCappedReadingBreaksTheRun() {
		LowFpsRule r = new LowFpsRule();
		feed(r, 20, FREE, 0, 8);
		r.observe(10, 10, 9_000); // minimised for a second
		feed(r, 20, FREE, 10, 18);
		assertFalse(r.on());
	}

	@Test
	void unknownFrameRateIsIgnored() {
		LowFpsRule r = new LowFpsRule();
		assertEquals(0, feed(r, 0, FREE, 0, 30));
		assertFalse(r.on());
		feed(r, 20, FREE, 31, 41);
		assertTrue(r.on());
		assertEquals(0, feed(r, 0, FREE, 42, 80), "out of a world: stays as it was");
		assertTrue(r.on());
	}

	@Test
	void resetTurnsOffAndKeepsTheCount() {
		LowFpsRule r = new LowFpsRule();
		feed(r, 20, FREE, 0, 10);
		r.reset(50_000);
		assertFalse(r.on());
		assertEquals(50_000, r.since());
		assertEquals(1, r.times());
		feed(r, 20, FREE, 60, 70);
		assertTrue(r.on());
		assertEquals(2, r.times());
	}
}
