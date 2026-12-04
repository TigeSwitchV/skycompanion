package dev.tige.coaltracker.jobs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JobBoardTest {
	@Test
	void quickJobsNeverShow() {
		JobBoard b = new JobBoard();
		b.start("a", "Saving backup", 0, false);
		assertNull(b.view(100));
		b.finish("a", 200);
		assertNull(b.view(250));
		assertNull(b.view(5000));
	}

	@Test
	void showsAfterDelayWithProgressThenFades() {
		JobBoard b = new JobBoard();
		b.start("ah", "Reading Auction House prices", 0, false);
		b.progress("ah", 10, 40);
		JobBoard.View v = b.view(JobBoard.DELAY_MS);
		assertNotNull(v);
		assertEquals("Reading Auction House prices", v.label());
		assertEquals(0.25f, v.fraction(), 1e-6);
		assertEquals("25%", JobBoard.percent(v.fraction()));
		b.finish("ah", 1000);
		JobBoard.View done = b.view(1000 + JobBoard.FADE_MS / 2);
		assertEquals(JobBoard.State.DONE, done.state());
		assertEquals(1f, done.fraction());
		assertEquals(0.5f, done.alpha(), 0.01f);
		assertNull(b.view(1000 + JobBoard.FADE_MS));
	}

	@Test
	void quietJobsWaitLongerAndHideQuickFailures() {
		JobBoard b = new JobBoard();
		b.start("bz", "Updating Bazaar prices", 0, true);
		assertNull(b.view(JobBoard.DELAY_MS + 10));
		b.fail("bz", "Bazaar prices could not be updated", 500);
		assertNull(b.view(600));
		b.start("bz", "Updating Bazaar prices", 1000, true);
		assertNotNull(b.view(1000 + JobBoard.QUIET_DELAY_MS));
		b.fail("bz", "Bazaar prices could not be updated", 3000);
		JobBoard.View f = b.view(3100);
		assertEquals(JobBoard.State.FAILED, f.state());
		assertEquals("Bazaar prices could not be updated", f.label());
		assertNull(b.view(3000 + JobBoard.FAIL_MS));
	}

	@Test
	void playerJobFailureShowsEvenWhenQuick() {
		JobBoard b = new JobBoard();
		b.start("item", "Downloading item list", 0, false);
		b.fail("item", "Item list download failed", 50);
		assertEquals(JobBoard.State.FAILED, b.view(60).state());
	}

	@Test
	void unknownSizeAndSeveralJobs() {
		JobBoard b = new JobBoard();
		b.start("one", "Downloading item list", 0, false);
		b.start("two", "Saving backup", 100, false);
		JobBoard.View v = b.view(1000);
		assertEquals("Downloading item list", v.label());
		assertEquals(-1f, v.fraction());
		assertEquals("", JobBoard.percent(v.fraction()));
		assertEquals(1, v.others());
		b.label("one", "Reading item list");
		assertEquals("Reading item list", b.view(1001).label());
		b.fail("two", "Backup failed", 1100);
		assertEquals("Backup failed", b.view(1200).label()); // a failure is shown first
	}

	@Test
	void forgottenJobsExpire() {
		JobBoard b = new JobBoard();
		b.start("x", "Stuck", 0, false);
		assertNotNull(b.view(1000));
		assertNull(b.view(JobBoard.STALE_MS + 1));
	}

	@Test
	void slideStaysInsideTheBar() {
		for (long t = 0; t < 3000; t += 37) {
			float[] s = JobBoard.slide(t, 1400);
			assertTrue(s[0] >= 0 && s[1] <= 1 && s[0] <= s[1]);
		}
	}
}
