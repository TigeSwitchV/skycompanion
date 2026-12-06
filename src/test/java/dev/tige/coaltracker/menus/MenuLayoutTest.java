package dev.tige.coaltracker.menus;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MenuLayoutTest {
	@Test
	void rowFillsTheWidthExactly() {
		List<MenuLayout.Box> cells = MenuLayout.row(10, 5, 170, 20, 3, 4);
		assertEquals(3, cells.size());
		assertEquals(10, cells.get(0).x());
		assertEquals(180, cells.get(2).right());
		assertEquals(cells.get(0).w(), cells.get(1).w());
		assertEquals(cells.get(0).right() + 4, cells.get(1).x());
		for (MenuLayout.Box b : cells) assertEquals(20, b.h());
	}

	@Test
	void oneCellIsTheWholeRow() {
		MenuLayout.Box b = MenuLayout.row(0, 0, 171, 20, 1, 4).get(0);
		assertEquals(171, b.w());
	}

	@Test
	void emptyRowHasNoCells() {
		assertTrue(MenuLayout.row(0, 0, 100, 20, 0, 4).isEmpty());
	}

	@Test
	void splitIsEven() {
		assertArrayEquals(new int[]{3}, MenuLayout.split(3, 3));
		assertArrayEquals(new int[]{2, 2}, MenuLayout.split(4, 3));
		assertArrayEquals(new int[]{3, 2}, MenuLayout.split(5, 3));
		assertArrayEquals(new int[0], MenuLayout.split(0, 3));
	}

	@Test
	void centredRow() {
		assertEquals(100 - (3 * 20 + 2 * 4) / 2, MenuLayout.centred(100, 3, 20, 4));
	}

	@Test
	void sidesFitOnlyOnWideScreens() {
		assertTrue(MenuLayout.sidesFit(640, 190, 124, 8));
		assertFalse(MenuLayout.sidesFit(400, 190, 124, 8));
	}

	@Test
	void coverKeepsTheScreenShape() {
		assertEquals(new MenuLayout.Box(0, 0, 2560, 1440), MenuLayout.cover(2560, 1440, 1920, 1080));
		// Ultrawide: full width, cut from the top more than the bottom.
		MenuLayout.Box wide = MenuLayout.cover(2560, 1440, 3440, 1440);
		assertEquals(2560, wide.w());
		assertEquals(1072, wide.h());
		assertEquals(276, wide.y());
		// Tall window: full height, centred across.
		MenuLayout.Box tall = MenuLayout.cover(2560, 1440, 1000, 1000);
		assertEquals(new MenuLayout.Box(560, 0, 1440, 1440), tall);
	}
}
