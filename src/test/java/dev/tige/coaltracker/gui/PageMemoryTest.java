package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PageMemoryTest {

	@Test
	void eachPlaceKeepsItsOwnScroll() {
		PageMemory m = new PageMemory();
		String history = PageMemory.key("HISTORY", null, -1);
		String historyMining = PageMemory.key("HISTORY", "MINING", -1);
		assertEquals(0, m.scroll(history));
		m.scroll(history, 120);
		m.scroll(historyMining, 40);
		assertEquals(120, m.scroll(history));
		assertEquals(40, m.scroll(historyMining));
		m.scroll(history, 0);
		assertEquals(0, m.scroll(history));
	}

	@Test
	void settingsTabsAreSeparate() {
		assertNotEquals(PageMemory.key("SETTINGS", null, 0), PageMemory.key("SETTINGS", null, 1));
		assertNotEquals(PageMemory.key("SETTINGS", null, -1), PageMemory.key("SETTINGS", null, 0));
		assertNotEquals(PageMemory.key("PROFIT", "MINING", -1), PageMemory.key("PROFIT", "FISHING", -1));
	}

	@Test
	void searchTextIsKeptPerPage() {
		PageMemory m = new PageMemory();
		assertEquals("", m.query("STORAGE"));
		m.query("STORAGE", "drill");
		assertEquals("drill", m.query("STORAGE"));
		assertEquals("", m.query("AFFORD"));
		m.query("STORAGE", " ");
		assertEquals("", m.query("STORAGE"));
	}

	@Test
	void nullKeysAreIgnored() {
		PageMemory m = new PageMemory();
		m.scroll(null, 50);
		assertEquals(0, m.scroll(null));
		m.query(null, "x");
		assertEquals("", m.query(null));
	}
}
