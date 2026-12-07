package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class IconBookTest {
	/** Every icon name the book can give. */
	private static Set<String> allIds() {
		Set<String> ids = new HashSet<>();
		for (Pages.Page p : Pages.Page.values()) ids.add(IconBook.page(p));
		for (String[] w : IconBook.WORDS) ids.add(w[1]);
		ids.addAll(IconBook.HUD.values());
		for (dev.tige.coaltracker.data.Activity a : dev.tige.coaltracker.data.Activity.values()) ids.add(a.icon); // skill table (CH1)
		ids.add("paper");
		ids.add("coal_ore");
		for (HomeCard c : HomeCard.values()) ids.add(c.icon); // Home page cards (V9, 3.49.0)
		return ids;
	}

	@Test
	void everyIconIsARealVanillaItem() {
		// The game jar is on the test classpath; every vanilla item has an item model definition there.
		ClassLoader cl = IconBookTest.class.getClassLoader();
		for (String id : allIds())
			assertNotNull(cl.getResource("assets/minecraft/items/" + id + ".json"), "not a vanilla item: " + id);
	}

	@Test
	void pagesInTheSameSkillDiffer() {
		Set<String> seen = new HashSet<>();
		for (Pages.Page p : Pages.Page.values()) assertTrue(seen.add(IconBook.page(p)), "two pages share " + IconBook.page(p));
	}

	@Test
	void titlesPickTheirWord() {
		assertEquals("cookie", IconBook.title("Buffs: Booster Cookie, God Potion, Filet O' Fortune", "x"));
		assertEquals("fishing_rod", IconBook.title("Compared with earlier fishing sessions", "x"));
		assertEquals("clock", IconBook.title("Compared with earlier sessions", "x"));
		assertEquals("trapped_chest", IconBook.title("Items from chests", "x"));
		assertEquals("compass", IconBook.title("Waypoint look", "x"));
		assertEquals("item_frame", IconBook.title("Where the card shows", "x"));
		assertEquals("coal_ore", IconBook.title("§6§lCoal Tracker", "x"));
		assertEquals("fishing_rod", IconBook.tracker("Fishing Tracker"));
		assertEquals("coal_ore", IconBook.tracker("Something new"));
		assertEquals("x", IconBook.title("Also send to chat", "x"));
		assertEquals("x", IconBook.title("Wrong gear warning".replace("gear", "kit").replace("warning", "zzz"), "x"));
	}

	@Test
	void hudCardsUseTheirElement() {
		assertEquals("cookie", IconBook.hud("buffs", "Buffs"));
		assertEquals("bell", IconBook.hud("new-thing", "Price alert"));
		assertEquals("paper", IconBook.hud("new-thing", "Nothing"));
	}
}
