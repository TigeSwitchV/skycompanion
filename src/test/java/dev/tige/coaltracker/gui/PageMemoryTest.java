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

	@Test
	void savesAndLoadsEverything() {
		PageMemory m = new PageMemory();
		m.scroll(PageMemory.key("HISTORY", "mining", -1), 120);
		m.scroll(PageMemory.key("SETTINGS", null, 2), 40);
		m.query("STORAGE", "drill \"x\"");
		m.filter("healthFilter", "2");
		PageMemory back = new PageMemory();
		back.load(m.toJson());
		assertEquals(120, back.scroll("HISTORY|mining"));
		assertEquals(40, back.scroll("SETTINGS#2"));
		assertEquals("drill \"x\"", back.query("STORAGE"));
		assertEquals("2", back.filter("healthFilter"));
	}

	@Test
	void brokenEntriesAreSkipped() {
		PageMemory m = new PageMemory();
		m.load("{\"scroll\":{\"A\":\"x\",\"B\":30,\"C\":-5},\"search\":[1],\"filters\":{\"f\":{}},\"later\":1}");
		assertEquals(0, m.scroll("A"));
		assertEquals(30, m.scroll("B"));
		assertEquals(0, m.scroll("C"));
		assertNull(m.filter("f"));
	}

	@Test
	void savedFilterValuesAreChecked() {
		assertEquals(2, DashboardScreen.index("2", 4, 0));
		assertEquals(0, DashboardScreen.index("9", 4, 0));
		assertEquals(1, DashboardScreen.index("abc", 4, 1));
		assertEquals(3, DashboardScreen.index(null, 4, 3));
		assertTrue(DashboardScreen.flag("true", false));
		assertFalse(DashboardScreen.flag(null, false));
	}
}
