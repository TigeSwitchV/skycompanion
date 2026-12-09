package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NavHistoryTest {

	@Test
	void backAndForwardLikeABrowser() {
		NavHistory<String> h = new NavHistory<>();
		assertFalse(h.canBack());
		assertNull(h.back("Home"));
		h.visit("Home");      // Home -> Profit
		h.visit("Profit");    // Profit -> Settings
		assertEquals("Profit", h.back("Settings"));
		assertTrue(h.canForward());
		assertEquals("Home", h.back("Profit"));
		assertFalse(h.canBack());
		assertEquals("Profit", h.forward("Home"));
		assertEquals("Settings", h.forward("Profit"));
		assertNull(h.forward("Settings"));
	}

	@Test
	void openingAPageClearsForward() {
		NavHistory<String> h = new NavHistory<>();
		h.visit("Home");
		assertEquals("Home", h.back("Profit"));
		h.visit("Home"); // Home -> History
		assertFalse(h.canForward());
		assertEquals("Home", h.back("History"));
	}

	@Test
	void sameplaceTwiceInARowIsKeptOnce() {
		NavHistory<String> h = new NavHistory<>();
		h.visit("Home");
		h.visit("Home");
		assertEquals("Home", h.back("Profit"));
		assertFalse(h.canBack());
	}

	@Test
	void keepsAtMostTheLimit() {
		NavHistory<Integer> h = new NavHistory<>();
		for (int i = 0; i < NavHistory.LIMIT + 10; i++) h.visit(i);
		int n = 0;
		Integer cur = -1;
		while ((cur = h.back(cur)) != null) n++;
		assertEquals(NavHistory.LIMIT, n);
	}
}
