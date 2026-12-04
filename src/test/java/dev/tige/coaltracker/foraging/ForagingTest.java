package dev.tige.coaltracker.foraging;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.SackMessages;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Foraging lines from Tige's capture of 2026-11-26 (capture-20261126-140024: Galatea and Torrhus Canyon). */
class ForagingTest {
	private static final String FIG_HOVER = "Forest Essence x6\nForaging Experience x300\nTender Wood x3\nForest Whispers x360";
	private static final String HELIX_HOVER = "Forest Essence x16\nForaging Experience x6,000\nDesert Whispers x840";

	@Test
	void parsesTreeGifts() {
		ForagingText.TreeGift g = ForagingText.gift("Fig Tree Gift. You helped cut 100.0% and gained 4 rewards!", FIG_HOVER);
		assertNotNull(g);
		assertEquals("Fig", g.tree());
		assertEquals(100.0, g.percent(), 1e-9);
		assertEquals(6L, g.rewards().get("Forest Essence"));
		assertEquals(360L, g.rewards().get("Forest Whispers"));
		ForagingText.TreeGift h = ForagingText.gift("Helix Tree Gift. You helped cut 100.0% and gained 3 rewards!", HELIX_HOVER);
		assertEquals("Helix", h.tree());
		assertEquals(6000L, h.rewards().get("Foraging Experience"));
		assertEquals("Mangrove", ForagingText.gift("Mangrove Tree Gift. You helped cut 42.5% and gained 1 reward!", null).tree());
	}

	@Test
	void parsesTheLinesAfterAGift() {
		assertEquals(new ForagingText.Extra("Stretching Sticks", false), ForagingText.extra("- Stretching Sticks"));
		assertEquals(new ForagingText.Extra("Groundhog", true), ForagingText.extra(" - A wild Groundhog appeared!"));
		assertEquals(new ForagingText.Extra("Firefox", true), ForagingText.extra("- A wild Firefox appeared!"));
		assertNull(ForagingText.extra("There are blocks in the way!"));
	}

	@Test
	void ignoresOtherLines() {
		assertNull(ForagingText.gift("There are blocks in the way!", null));
		assertNull(ForagingText.gift("You cannot damage a tree while it is regenerating!", null));
		assertNull(ForagingText.gift("HIVE! You found Honeycomb x28 and Honeybuzz Shard!", null));
	}

	@Test
	void treeBlocks() {
		assertTrue(ForagingText.isTreeBlock("stripped_spruce_wood"));
		assertTrue(ForagingText.isTreeBlock("mangrove_wood"));
		assertTrue(ForagingText.isTreeBlock("stripped_birch_wood"));
		assertTrue(ForagingText.isTreeBlock("oak_log"));
		assertFalse(ForagingText.isTreeBlock("bee_nest"));
		assertFalse(ForagingText.isTreeBlock("torch"));
		assertFalse(ForagingText.isTreeBlock("coal_ore"));
	}

	@Test
	void foragingStartsWithALogAndEndsAfterThreeMinutes() {
		ForagingTracker f = new ForagingTracker();
		long t = 10_000_000;
		assertFalse(f.isForaging(t));
		f.onTreeBlock(t);
		assertTrue(f.isForaging(t));
		assertTrue(f.isForaging(t + 179_000));
		assertFalse(f.isForaging(t + 181_000));
		f.endMinutes = () -> 5;
		assertTrue(f.isForaging(t + 181_000));
	}

	@Test
	void islands() {
		ForagingTracker f = new ForagingTracker();
		assertTrue(f.isForagingArea("Moonglade Marsh"));
		assertTrue(f.isForagingArea("Torrhus Canyon"));
		assertTrue(f.isForagingArea("Galatea"));
		assertFalse(f.isForagingArea("Crystal Hollows"));
		assertFalse(f.isForagingArea("Hub"));
		assertFalse(f.isForagingArea(null));
		f.areas = () -> List.of("Hub");
		assertTrue(f.isForagingArea("hub"));
	}

	@Test
	void sessionCountsCarriedBlocksGiftsAndDrops() {
		ForagingTracker f = new ForagingTracker();
		long t = 10_000_000;
		f.onTreeBlock(t);
		f.onTreeBlock(t + 100);
		assertTrue(f.onChat("Fig Tree Gift. You helped cut 100.0% and gained 4 rewards!", FIG_HOVER, t + 500));
		f.startSession(t + 1_000); // the session switches over on the next tick
		assertEquals(2, f.blocks());
		assertEquals(1, f.trees());
		f.onTreeBlock(t + 2_000);
		assertTrue(f.onChat("Fig Tree Gift. You helped cut 100.0% and gained 4 rewards!", FIG_HOVER, t + 5_000));
		assertTrue(f.onChat("- Stretching Sticks", null, t + 5_001));
		assertTrue(f.onChat("Helix Tree Gift. You helped cut 50.0% and gained 3 rewards!", HELIX_HOVER, t + 9_000));
		assertTrue(f.onChat("- A wild Groundhog appeared!", null, t + 9_001));
		assertFalse(f.onChat("- Stretching Sticks", null, t + 20_000), "too long after the gift");
		assertEquals(3, f.blocks());
		assertEquals(3, f.trees());
		assertEquals(2L, f.byTree().get("Fig"));
		assertEquals(1L, f.byTree().get("Helix"));
		assertEquals((100 + 100 + 50) / 3.0, f.averagePercent(), 1e-9);
		assertEquals(360 * 2 + 840, f.whispers());
		assertEquals(1L, f.bonusDrops().get("Stretching Sticks"));
		assertEquals(1L, f.creatures().get("Groundhog"));
		JsonObject j = f.toJson();
		assertEquals(3, j.get("trees").getAsLong());
		assertEquals(6600, j.getAsJsonObject("giftRewards").get("Foraging Experience").getAsLong());
		f.endSession();
		assertEquals(0, f.trees());
	}

	@Test
	void giftsDoNotCountWhenNotForaging() {
		ForagingTracker f = new ForagingTracker();
		assertFalse(f.onChat("Fig Tree Gift. You helped cut 100.0% and gained 4 rewards!", FIG_HOVER, 1_000));
	}

	@Test
	void foragingItemsAreForagingMaterials() {
		for (String k : List.of("FIG_LOG", "MANGROVE_LOG", "HELIX_LOG", "TENDER_WOOD", "STRETCHING_STICKS", "HONEYCOMB")) {
			assertNotNull(MaterialRegistry.byKey(k), k);
			assertEquals(Activity.FORAGING, MaterialRegistry.byKey(k).activity, k);
		}
		assertEquals("COAL", MaterialRegistry.ALL[0].key, "existing materials keep their place");
	}

	@Test
	void capturedSackMessageCompactsLogsOnce() {
		// [Sacks] +8,233 items, -1,920 items. (Last 30s.) on Galatea
		SackMessages.Parsed p = SackMessages.parse("""
				Added items:
				  +12 Enchanted Fig Log (Enchanted Foraging Sack)
				  +4,497 Fig Log (Foraging Sack)
				  +3,717 Mangrove Log (Foraging Sack)
				  +1 Stretching Sticks (Foraging Sack)
				  +6 Tender Wood (Foraging Sack)

				This message can be disabled in the settings.
				Removed items:
				  -1,920 Fig Log (Foraging Sack)
				""");
		assertEquals(4_497, p.added()[MaterialRegistry.byKey("FIG_LOG").index]);
		assertEquals(0, p.removed()[MaterialRegistry.byKey("FIG_LOG").index]);
		assertEquals(3_717, p.added()[MaterialRegistry.byKey("MANGROVE_LOG").index]);
		assertEquals(1, p.added()[MaterialRegistry.byKey("STRETCHING_STICKS").index]);
		assertEquals(6, p.added()[MaterialRegistry.byKey("TENDER_WOOD").index]);
	}

	@Test
	void capturedHelixSackMessage() {
		SackMessages.Parsed p = SackMessages.parse("""
				Added items:
				  +27 Enchanted Helix Log (Enchanted Foraging Sack)
				  +1 Enchanted Honeycomb (Enchanted Foraging Sack)
				  +4,366 Helix Log (Foraging Sack)
				  +88 Honeycomb (Foraging Sack)
				Removed items:
				  -4,320 Helix Log (Foraging Sack)
				""");
		assertEquals(4_366, p.added()[MaterialRegistry.byKey("HELIX_LOG").index]);
		assertEquals(0, p.removed()[MaterialRegistry.byKey("HELIX_LOG").index]);
		assertEquals(88 + 160, p.added()[MaterialRegistry.byKey("HONEYCOMB").index]);
	}
}
