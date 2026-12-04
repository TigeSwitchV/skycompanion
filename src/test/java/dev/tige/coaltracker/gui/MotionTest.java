package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MotionTest {
	@Test
	void readsDisplayedNumbers() {
		Motion.Num m = Motion.parse("4.82M");
		assertEquals(4_820_000, m.value(), 1e-6);
		assertEquals(2, m.decimals());
		assertEquals('M', m.unit());
		assertEquals("4.82M", m.format(4_820_000));

		Motion.Num g = Motion.parse("12,345 coins");
		assertEquals(12_345, g.value(), 1e-9);
		assertTrue(g.grouped());
		assertEquals("1,000 coins", g.format(1000));

		Motion.Num pct = Motion.parse("87%");
		assertEquals("43%", pct.format(43.2));

		Motion.Num signed = Motion.parse("+310k/hr");
		assertEquals(310_000, signed.value(), 1e-9);
		assertEquals("+120k/hr", signed.format(120_000));

		Motion.Num neg = Motion.parse("-1.5M");
		assertEquals(-1_500_000, neg.value(), 1e-6);

		assertEquals(1.24e9, Motion.parse("1.24B").value(), 1);
	}

	@Test
	void leavesTimesDatesAndWordsAlone() {
		assertNull(Motion.parse("0:27:23"));
		assertNull(Motion.parse("1h 05m"));
		assertNull(Motion.parse("Dec 3"));
		assertNull(Motion.parse("Mining"));
		assertNull(Motion.parse("T3"));
		assertNull(Motion.parse(""));
		assertNull(Motion.parse("§a12"));
		assertNull(Motion.parse("41h · Dec 3"));
	}

	@Test
	void countsUpFromZeroThenSettles() {
		Motion.Count c = new Motion.Count("4.82M", true, 0);
		assertEquals("0.00M", c.text(0));
		String mid = c.text(Motion.COUNT_MS / 2);
		double v = Motion.parse(mid).value();
		assertTrue(v > 2_000_000 && v < 4_820_000, mid);
		assertEquals("4.82M", c.text(Motion.COUNT_MS));
		assertFalse(c.moving(Motion.COUNT_MS));
		// Same text object once it has arrived: no strings built per frame
		assertSame(c.text(Motion.COUNT_MS + 5), c.text(Motion.COUNT_MS + 50));
	}

	@Test
	void glidesToNewValuesAndFlashesTheDirection() {
		Motion.Count c = new Motion.Count("4.00M", false, 0);
		assertEquals("4.00M", c.text(0));
		assertEquals(1, c.set("5.00M", 1000));
		assertEquals("4.00M", c.text(1000));
		assertEquals("5.00M", c.text(1000 + Motion.COUNT_MS));
		int white = 0xFFFFFFFF, green = 0xFF00FF00, red = 0xFFFF0000;
		assertEquals(green, c.flash(white, 1000, green, red));
		assertEquals(white, c.flash(white, 1000 + Motion.FLASH_MS, green, red));
		assertEquals(-1, c.set("3.00M", 5000));
		assertEquals(red, c.flash(white, 5000, green, red));
		assertEquals(0, c.set("3.00M", 6000));
		// Text that is not a number just switches
		c.set("—", 7000);
		assertEquals("—", c.text(7000));
	}

	@Test
	void easingAndBlend() {
		assertEquals(0f, Motion.easeOut(0f));
		assertEquals(1f, Motion.easeOut(1f));
		assertTrue(Motion.easeOut(0.5f) > 0.5f);
		assertEquals(0xFF808080, Motion.blend(0xFF000000, 0xFFFFFFFF, 0.5f));
		assertEquals(0xFF000000, Motion.blend(0xFF000000, 0xFFFFFFFF, 0f));
		assertEquals(0xFFFFFFFF, Motion.blend(0xFF000000, 0xFFFFFFFF, 1f));
		assertEquals(1f, Motion.progress(0, 500, 200));
		assertEquals(0.5f, Motion.progress(0, 100, 200));
	}
}
