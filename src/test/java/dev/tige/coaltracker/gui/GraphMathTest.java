package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GraphMathTest {
	@Test
	void rangeFromZeroMatchesTheDrawnScale() {
		GraphMath.Range r = GraphMath.range(new double[]{5, 10, 20}, true);
		assertEquals(0, r.lo());
		assertEquals(20, r.hi());
		GraphMath.Range flat = GraphMath.range(new double[]{3, 3}, true);
		assertEquals(0, flat.lo());
		assertEquals(3, flat.hi());
		GraphMath.Range padded = GraphMath.range(new double[]{10, 20}, false);
		assertEquals(8.8, padded.lo(), 1e-9);
		assertEquals(21.2, padded.hi(), 1e-9);
	}

	@Test
	void nearestPointUnderTheMouse() {
		assertEquals(0, GraphMath.indexAt(100, 100, 200, 5));
		assertEquals(4, GraphMath.indexAt(200, 100, 200, 5));
		assertEquals(2, GraphMath.indexAt(150, 100, 200, 5));
		assertEquals(1, GraphMath.indexAt(137, 100, 200, 5));
		assertEquals(-1, GraphMath.indexAt(90, 100, 200, 5));
		assertEquals(-1, GraphMath.indexAt(150, 100, 200, 1));
		assertEquals(125, GraphMath.xOf(1, 100, 200, 5), 1e-9);
	}

	@Test
	void valueHeight() {
		GraphMath.Range r = new GraphMath.Range(0, 100);
		assertEquals(50, GraphMath.yOf(0, r, 10, 50), 1e-9);
		assertEquals(10, GraphMath.yOf(100, r, 10, 50), 1e-9);
		assertEquals(30, GraphMath.yOf(50, r, 10, 50), 1e-9);
	}

	@Test
	void whenText() {
		long[] wall = {0, 1000};
		long[] mined = {65_000, 3_900_000};
		assertEquals("after 1m of activity", GraphMath.when(0, wall, mined, w -> "CLOCK"));
		assertEquals("CLOCK, after 1h 05m", GraphMath.when(1, wall, mined, w -> "CLOCK"));
		assertEquals("CLOCK", GraphMath.when(1, wall, null, w -> "CLOCK"));
		assertEquals("", GraphMath.when(0, null, null, w -> "CLOCK"));
		assertEquals("45s", GraphMath.duration(45_000));
	}

	@Test
	void sliceHoverIgnoresSeparators() {
		double[] shares = {0.5, 0.25, 0.25};
		assertEquals(0, GraphMath.sliceAtAngle(shares, 10, -10));
		assertEquals(1, GraphMath.sliceAtAngle(shares, -10, 10));
		assertEquals(2, GraphMath.sliceAtAngle(shares, -10, -10));
		assertEquals(0, GraphMath.sliceAtAngle(shares, 0.0001, -10));
		assertEquals(0.25, GraphMath.midTurn(shares, 0), 1e-9);
		assertEquals(0.625, GraphMath.midTurn(shares, 1), 1e-9);
		assertEquals(1, GraphMath.sliceAtAngle(new double[]{0, 1}, 5, 5));
	}
}
