package dev.tige.coaltracker.health;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StepBookTest {
	@Test
	void sideFeaturePausesAfterThreeErrorsInAMinute() {
		StepBook b = new StepBook();
		assertEquals(StepBook.Outcome.COUNTED, b.failed("hud", "HUD", false, "x", 0));
		assertEquals(StepBook.Outcome.COUNTED, b.failed("hud", "HUD", false, "x", 70_000), "the first error fell out of the minute");
		assertEquals(StepBook.Outcome.COUNTED, b.failed("hud", "HUD", false, "x", 80_000));
		assertFalse(b.paused("hud"));
		assertEquals(StepBook.Outcome.PAUSED, b.failed("hud", "HUD", false, "boom", 90_000));
		assertTrue(b.paused("hud"));
		assertEquals(1, b.pausedCount());
		StepBook.Step s = b.steps().get(0);
		assertEquals(4, s.errors);
		assertEquals("boom", s.lastError);
	}

	@Test
	void coreIsNeverPausedAndReportedOnce() {
		StepBook b = new StepBook();
		b.failed("tracker", "Tracker", true, "x", 0);
		b.failed("tracker", "Tracker", true, "x", 1);
		assertEquals(StepBook.Outcome.CORE_REPEATING, b.failed("tracker", "Tracker", true, "x", 2));
		assertEquals(StepBook.Outcome.COUNTED, b.failed("tracker", "Tracker", true, "x", 3));
		assertFalse(b.paused("tracker"));
	}

	@Test
	void resumeRunsPausedFeaturesAgain() {
		StepBook b = new StepBook();
		for (int i = 0; i < 3; i++) b.failed("ping", "Ping", false, "x", i);
		assertEquals(1, b.resumeAll());
		assertFalse(b.paused("ping"));
		for (int i = 0; i < 2; i++) assertEquals(StepBook.Outcome.COUNTED, b.failed("ping", "Ping", false, "x", 10 + i));
		assertEquals(StepBook.Outcome.PAUSED, b.failed("ping", "Ping", false, "x", 20));
	}

	@Test
	void longErrorTextIsCut() {
		StepBook b = new StepBook();
		b.failed("a", "A", false, "y".repeat(500), 0);
		assertEquals(StepBook.MAX_TEXT, b.steps().get(0).lastError.length());
	}
}
