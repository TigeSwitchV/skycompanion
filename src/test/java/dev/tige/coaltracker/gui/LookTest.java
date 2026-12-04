package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.profile.AccountReader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 3.0.0 look: rounded-corner masks, card maths and the Account page readers. */
class LookTest {
	@Test
	void cornerMaskIsSymmetricAndSolidInside() {
		CornerMask.Mask m = CornerMask.fill(8);
		assertEquals(8, m.rows().length);
		// The last row of the corner is almost fully covered; the first row only at its right end.
		assertTrue(m.solidFrom()[7] <= 1);
		assertTrue(m.solidFrom()[0] >= 3);
		for (int j = 0; j < 8; j++) for (CornerMask.Run r : m.rows()[j]) {
			assertTrue(r.alpha() > 0 && r.alpha() < 255);
			assertTrue(r.from() < r.to() && r.to() <= m.solidFrom()[j]);
		}
		// Coverage is symmetric about the diagonal.
		for (int i = 0; i < 8; i++) for (int j = 0; j < 8; j++)
			assertEquals(CornerMask.coverage(8, 8, i, j), CornerMask.coverage(8, 8, j, i), 1e-9);
	}

	@Test
	void ringHasNoFullyCoveredInterior() {
		CornerMask.Mask ring = CornerMask.ring(6, 1);
		assertEquals(6, ring.rows().length);
		int pixels = 0;
		for (var row : ring.rows()) for (CornerMask.Run r : row) pixels += r.to() - r.from();
		assertTrue(pixels > 0 && pixels < 6 * 6 / 2);
	}

	@Test
	void coverageScalesAlpha() {
		assertEquals(0x80FFFFFF, CornerMask.withCoverage(0xFFFFFFFF, 128) | 0x00FFFFFF);
		assertEquals(0, CornerMask.quantize(0));
		assertEquals(255, CornerMask.quantize(1));
	}

	@Test
	void windowRateAndDownsample() {
		long[] t = {0, 300_000, 600_000, 900_000};
		double[] c = {0, 100, 300, 600};
		assertEquals(-1, Analytics.windowRate(new long[]{0, 60_000}, new double[]{0, 1}, 600_000));
		// Last 10 minutes: 300 -> 600? window reaches back to 300_000 (100 coins): 500 coins in 10 min = 3000/h.
		assertEquals(3000, Analytics.windowRate(t, c, 600_000), 1e-9);
		double[] d = Analytics.downsample(new double[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10}, 4);
		assertArrayEquals(new double[]{1, 4, 7, 10}, d);
		assertEquals(3, Analytics.downsample(new double[]{1, 2, 3}, 40).length);
	}

	@Test
	void trendText() {
		assertEquals("", dev.tige.coaltracker.hud.HudText.trend(-1, 100));
		assertEquals("▲ 10% last 10 min vs average", dev.tige.coaltracker.hud.HudText.trend(110, 100));
		assertEquals("▼ 25% last 10 min vs average", dev.tige.coaltracker.hud.HudText.trend(75, 100));
	}

	@Test
	void sbLevelFromTabList() {
		assertArrayEquals(new int[]{375, 42, 100}, AccountReader.parseSbLevel("SB Level: [375] 42/100 XP"));
		assertArrayEquals(new int[]{12, -1, -1}, AccountReader.parseSbLevel(" SB Level: [12]"));
		assertNull(AccountReader.parseSbLevel("Bank: 1.2B / 35M"));
	}

	@Test
	void skillAverageFromMenuLore() {
		assertEquals(54.8, AccountReader.parseSkillAverage("54.8 Skill Avg. (non-cosmetic)"), 1e-9);
		assertEquals(40, AccountReader.parseSkillAverage("Your Skill Avg: none"), 1e9);
		assertEquals(-1, AccountReader.parseSkillAverage("Mining 60: MAX"));
	}

	@Test
	void pageGroupsCoverEveryPage() {
		for (Pages.Page p : Pages.Page.values()) {
			assertNotNull(p.group);
			assertFalse(p.description.isBlank());
		}
		assertEquals(Pages.Group.YOU, Pages.Page.ACCOUNT.group);
		assertEquals("just now", Pages.ago(1000, 30_000));
		assertEquals("5 min ago", Pages.ago(0, 300_000));
		assertEquals("2 days ago", Pages.ago(0, 2 * 86_400_000L));
	}
}
