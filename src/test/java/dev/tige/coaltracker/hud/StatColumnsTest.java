package dev.tige.coaltracker.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StatColumnsTest {
	private static int total(int[] room, int gap) {
		int t = gap * (room.length - 1);
		for (int r : room) t += r;
		return t;
	}

	@Test
	void equalColumnsWhenEverythingFits() {
		assertArrayEquals(new int[] {40, 40, 40}, HudCards.statColumns(new int[] {26, 30, 31}, 136, 8));
	}

	@Test
	void wideLabelGetsItsOwnRoom() {
		// Tige's screenshot: COAL/HR, HARD STONE/HR, TIME
		int[] need = {26, 53, 31};
		int[] room = HudCards.statColumns(need, 136, 8);
		for (int i = 0; i < need.length; i++) assertTrue(room[i] >= need[i], "column " + i);
		assertTrue(total(room, 8) <= 136);
	}

	@Test
	void capsTheWidestWhenNothingFits() {
		int[] need = {20, 90, 80};
		int[] room = HudCards.statColumns(need, 136, 8);
		assertEquals(20, room[0]);
		assertTrue(total(room, 8) <= 136);
		assertEquals(room[1], room[2]);
	}

	@Test
	void emptyRow() {
		assertEquals(0, HudCards.statColumns(new int[0], 136, 8).length);
	}
}
