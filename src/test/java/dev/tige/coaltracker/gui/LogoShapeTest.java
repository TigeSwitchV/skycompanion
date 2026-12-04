package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogoShapeTest {
	@Test
	void hexagonWithPickaxeCutOut() {
		assertFalse(LogoShape.inside(0.5, 0.5), "corner outside the hexagon");
		assertFalse(LogoShape.inside(23.5, 12), "right of the hexagon");
		assertTrue(LogoShape.inside(5, 12), "left side of the hexagon is amber");
		assertTrue(LogoShape.inside(12, 20.5), "bottom of the hexagon is amber");
		assertFalse(LogoShape.inside(12, 12), "the pickaxe handle crosses the centre");
	}

	@Test
	void coverageRunsFromEmptyToFull() {
		assertEquals(0.0, LogoShape.coverage(24, 0, 0));
		assertEquals(1.0, LogoShape.coverage(24, 4, 12));
	}
}
