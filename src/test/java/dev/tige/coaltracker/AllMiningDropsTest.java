package dev.tige.coaltracker;

import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.SackMessages;
import dev.tige.coaltracker.tracking.Stats;
import dev.tige.coaltracker.tracking.Tracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 3.48.0: gemstone icons in sack messages, the new mining collections and other drops. */
class AllMiningDropsTest {
	private static long added(String hover, String key) {
		return SackMessages.parse(hover).added()[MaterialRegistry.byKey(key).index];
	}

	@Test
	void gemstoneIconIsIgnored() {
		// Hypixel's private-use font glyph before the gem name, as in capture-20261123-104643.
		String hover = "Added items:\n  +120  Rough Ruby Gemstone (Gemstones Sack)\n  +3  Flawed Topaz Gemstone (Gemstones Sack)";
		assertEquals(120, added(hover, "RUBY"));
		assertEquals(240, added(hover, "TOPAZ"));
		assertTrue(SackMessages.parse(hover).untracked().isEmpty());
	}

	@Test
	void oldSymbolIconsAreIgnored() {
		assertEquals("Rough Ruby Gemstone", SackMessages.cleanName("❤ Rough Ruby Gemstone"));
		assertEquals("Rough Jade Gemstone", SackMessages.cleanName("☘ Rough Jade Gemstone"));
		assertEquals("Rough Aquamarine Gemstone", SackMessages.cleanName("α Rough Aquamarine Gemstone"));
		assertEquals("Enchanted Coal", SackMessages.cleanName("Enchanted Coal"));
		assertEquals("Block of Coal", SackMessages.cleanName("  Block   of Coal "));
	}

	@Test
	void newMiningCollectionsCount() {
		String hover = "Added items:\n  +50 Glowstone Dust (Mining Sack)\n  +2 Enchanted Glowstone Dust (Enchanted Mining Sack)\n"
				+ "  +10 End Stone (Mining Sack)\n  +4 Netherrack (Mining Sack)\n  +7 Tungsten (Mining Sack)\n  +9 Umber (Mining Sack)\n"
				+ "  +1 Block of Iron (Mining Sack)";
		assertEquals(50 + 320, added(hover, "GLOWSTONE"));
		assertEquals(10, added(hover, "END_STONE"));
		assertEquals(4, added(hover, "NETHERRACK"));
		assertEquals(7, added(hover, "TUNGSTEN"));
		assertEquals(9, added(hover, "UMBER"));
		assertEquals(9, added(hover, "IRON"));
	}

	@Test
	void oldKeysKeepTheirPlace() {
		// The lifetime file stores totals by key; the first entries must never move.
		String[] first = {"COAL", "HARD_STONE", "MITHRIL", "TITANIUM", "GLACITE", "TUNGSTEN", "UMBER", "RUBY"};
		for (int i = 0; i < first.length; i++) assertEquals(first[i], MaterialRegistry.ALL[i].key);
		for (String k : new String[]{"GLOWSTONE", "END_STONE", "NETHERRACK", "MYCELIUM", "SAND", "RED_SAND", "ICE", "GRAVEL", "FLINT"}) {
			Material m = MaterialRegistry.byKey(k);
			assertNotNull(m, k);
			assertTrue(m.index > MaterialRegistry.byKey("DERELICT_ASHE").index, k + " must be added at the end");
		}
	}

	@Test
	void otherDropsAddCoinsAndAreListed() {
		Tracker t = new Tracker();
		t.addOtherDrop("Starfall", 12, 120);
		t.addOtherDrop("Starfall", 3, 30);
		Stats s = t.session;
		assertEquals(150, s.coins, 1e-9);
		assertArrayEquals(new double[]{15, 150}, s.other.get("Starfall"), 1e-9);
		assertEquals(150, t.lifetime.coins, 1e-9);
		t.paused = true;
		t.addOtherDrop("Treasurite", 1, 5000);
		assertFalse(s.other.containsKey("Treasurite"));
	}
}
