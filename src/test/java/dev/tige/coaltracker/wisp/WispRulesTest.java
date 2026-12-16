package dev.tige.coaltracker.wisp;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WispRulesTest {
	@Test
	void namesMatchOnlyTheWisp() {
		assertTrue(WispRules.isWispName("Will-o'-wisp"));
		assertTrue(WispRules.isWispName("Will o' Wisp 2m 59s"));
		assertTrue(WispRules.isWispName("WILL-O-WISP"));
		assertFalse(WispRules.isWispName("[Lvl 100] Frost Wisp"));
		assertFalse(WispRules.isWispName("Droplet Wisp"));
		assertFalse(WispRules.isWispName(null));
		assertTrue(WispRules.isWispItem("WILL_O_WISP"));
		assertFalse(WispRules.isWispItem("GLACITE_LANTERN"));
	}

	@Test
	void insideIsThirtyBlocks() {
		assertTrue(WispRules.inside(30, 0, 0));
		assertTrue(WispRules.inside(17, 17, 17)); // ~29.4
		assertFalse(WispRules.inside(18, 18, 18)); // ~31.2
	}

	@Test
	void edgeSaysOnceAndRearmsInside() {
		WispRules.Edge e = new WispRules.Edge();
		assertFalse(e.update(10 * 10));
		assertTrue(e.update(31 * 31));
		assertTrue(e.outside());
		assertFalse(e.update(32 * 32));
		assertFalse(e.update(29.5 * 29.5)); // back in but not past the re-arm line: still counts as outside
		assertTrue(e.outside());
		assertFalse(e.update(28 * 28));
		assertFalse(e.outside());
		assertTrue(e.update(31 * 31));
	}

	@Test
	void mineshaftHidesIt() {
		assertTrue(WispRules.hiddenIn("Mineshaft"));
		assertFalse(WispRules.hiddenIn("Dwarven Mines"));
		assertFalse(WispRules.hiddenIn(null));
	}

	@Test
	void unitSphereHasPolesAndUnitLength() {
		double[][][] p = WispRules.unitSphere(12, 24);
		assertEquals(13, p.length);
		assertEquals(1.0, p[0][0][1], 1e-9);
		assertEquals(-1.0, p[12][5][1], 1e-9);
		for (double[][] ring : p) for (double[] v : ring) assertEquals(1.0, Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1e-9);
	}

	@Test
	void opacityClamps() {
		assertEquals(100, WispRules.fillPercent(150));
		assertEquals(54, WispRules.linePercent(12));
		assertEquals(100, WispRules.linePercent(100));
	}
}
