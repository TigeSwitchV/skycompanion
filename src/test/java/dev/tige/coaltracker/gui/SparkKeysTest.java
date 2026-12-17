package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SparkKeysTest {
	@Test
	void sameLineAndSizeGivesTheSameNameWithoutBuildingIt() {
		Paint.SparkKeys keys = new Paint.SparkKeys();
		double[] line = {1, 2, 3};
		String first = keys.key(line, 100, 20, 1, false);
		assertSame(first, keys.key(line, 100, 20, 1, false), "found again, not built again");
		assertSame(first, keys.key(new double[]{1, 2, 3}, 100, 20, 1, false), "same values in a new array");
		assertEquals("spark" + java.util.Arrays.hashCode(line) + "_100x20_1", first, "same name as before PF6, so the same cached picture");
	}

	@Test
	void anyDifferenceGivesAnotherName() {
		Paint.SparkKeys keys = new Paint.SparkKeys();
		double[] line = {1, 2, 3};
		String base = keys.key(line, 100, 20, 1, false);
		assertNotEquals(base, keys.key(new double[]{1, 2, 4}, 100, 20, 1, false));
		assertNotEquals(base, keys.key(line, 101, 20, 1, false));
		assertNotEquals(base, keys.key(line, 100, 21, 1, false));
		assertNotEquals(base, keys.key(line, 100, 20, 2, false));
		assertEquals(base + "z", keys.key(line, 100, 20, 1, true));
	}

	@Test
	void oldNamesMakeRoomForNewOnes() {
		Paint.SparkKeys keys = new Paint.SparkKeys();
		for (int i = 0; i < Paint.SparkKeys.SIZE * 3; i++) {
			double[] line = {i, i + 1};
			assertEquals("spark" + java.util.Arrays.hashCode(line) + "_50x10_1", keys.key(line, 50, 10, 1, false));
		}
	}
}
