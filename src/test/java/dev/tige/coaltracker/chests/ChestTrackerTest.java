package dev.tige.coaltracker.chests;

import dev.tige.coaltracker.sacks.SackValue;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ChestTrackerTest {
	private static final String FRAME = "▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬";

	private static void chest(ChestTracker t, long now, String... rewards) {
		t.onLine(FRAME, now);
		t.onLine("  CHEST LOCKPICKED ", now);
		t.onLine("  LOOT CHEST COLLECTED ", now);
		t.onLine("", now);
		t.onLine("  REWARDS", now);
		for (String r : rewards) t.onLine(r, now);
		t.onLine(FRAME, now);
	}

	@Test
	void readsRewardLines() {
		assertEquals(new ChestText.Reward("Gemstone Powder", 1234), ChestText.reward("    Gemstone Powder x1,234"));
		assertEquals(new ChestText.Reward("Rough Ruby Gemstone", 3), ChestText.reward("    ❤ Rough Ruby Gemstone x3"));
		assertEquals(new ChestText.Reward("Goblin Egg", 1), ChestText.reward("    Goblin Egg"));
		assertEquals(new ChestText.Reward("Pickonimbus 2000", 1), ChestText.reward("    Pickonimbus 2000"));
		assertNull(ChestText.reward("  REWARDS"));
		assertNull(ChestText.reward("Gemstone Powder x5")); // not indented: not a reward line
		assertTrue(ChestText.isLockpicked("  CHEST LOCKPICKED"));
		assertTrue(ChestText.isFrame(FRAME));
	}

	@Test
	void countsChestsPowderAndItems() {
		ChestTracker t = new ChestTracker();
		t.onLine("You uncovered a treasure chest!", 0);
		t.onLine("You uncovered a treasure chest!", 10);
		chest(t, 100, "    Gemstone Powder x1,200", "    ❤ Rough Ruby Gemstone x16", "    Treasurite x2");
		chest(t, 5000, "    Gemstone Powder x800", "    Mithril Powder x300", "    Treasurite");
		assertEquals(2, t.uncovered());
		assertEquals(2, t.opened());
		assertEquals(2000, t.powder("gemstone"));
		assertEquals(300, t.powder("mithril"));
		assertEquals(Map.of("Rough Ruby Gemstone", 16L, "Treasurite", 3L), t.items());
	}

	@Test
	void ignoresIndentedChatAfterTheBlockOrWindow() {
		ChestTracker t = new ChestTracker();
		chest(t, 0, "    Gemstone Powder x100");
		t.onLine("    Passive Active Event", 10); // after the closing frame
		t.onLine("  CHEST LOCKPICKED", 20_000);
		t.onLine("    Gemstone Powder x50", 20_000 + ChestTracker.WINDOW_MS + 1); // too late
		assertEquals(100, t.powder("gemstone"));
		assertTrue(t.items().isEmpty());
		t.reset();
		assertFalse(t.hasData());
	}

	@Test
	void trackedItemsAreNotCountedTwice() {
		SackValue.Pricer prices = id -> switch (id) {
			case "ROUGH_RUBY_GEM" -> new SackValue.Price(3, "Bazaar");
			case "TREASURITE" -> new SackValue.Price(500, "Bazaar");
			default -> null;
		};
		ChestValue.Result r = ChestValue.of(Map.of("Rough Ruby Gemstone", 16L, "Treasurite", 2L, "Mystery", 1L),
				n -> n.equals("Rough Ruby Gemstone") ? "ROUGH_RUBY_GEM" : n.equals("Treasurite") ? "TREASURITE" : null,
				prices, id -> id.endsWith("_GEM"));
		assertEquals(1000, r.extra(), 1e-9);
		assertEquals(48, r.inTracker(), 1e-9);
		assertEquals("Treasurite", r.lines().get(0).name());
		assertNull(r.lines().get(2).source());
	}

	/** Lines exactly as in Tige's capture of 2026-11-23 (capture-20261123-104643.log). */
	@Test
	void realCapture() {
		ChestTracker t = new ChestTracker();
		String[] lines = {FRAME, "  CHEST LOCKPICKED ", "  REWARDS", "     Flawed Topaz Gemstone x4", "     Rough Topaz Gemstone x32",
				"    Gemstone Powder x2,276", FRAME, "SERENDIPITOUS! Your Crystal Serendipity attribute doubled your rewards!",
				"This chest has already been looted.", FRAME, "  CHEST LOCKPICKED ", "  REWARDS", "    Ascension Rope",
				"     Flawed Topaz Gemstone", "    Gold Essence x2", FRAME, "This chest has already been looted."};
		for (String l : lines) t.onLine(l, 1000);
		assertEquals(2, t.opened());
		assertEquals(1, t.serendipity());
		assertEquals(2276, t.powder("gemstone"));
		assertEquals(Map.of("Flawed Topaz Gemstone", 5L, "Rough Topaz Gemstone", 32L, "Ascension Rope", 1L, "Gold Essence", 2L), t.items());
		assertEquals("ESSENCE_GOLD", ChestLoot.idFor("Gold Essence"));
		assertEquals("FLAWED_TOPAZ_GEM", ChestLoot.idFor("Flawed Topaz Gemstone"));
	}
}
