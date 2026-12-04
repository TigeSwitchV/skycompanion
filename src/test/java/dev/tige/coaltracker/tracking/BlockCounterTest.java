package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.gui.Pages;
import dev.tige.coaltracker.gui.Row;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockCounterTest {
	private static final Material COAL = MaterialRegistry.byKey("COAL");

	@Test
	void countsEachBlockOnceAndGroupsByKind() {
		BlockCounter c = new BlockCounter();
		assertFalse(c.hookSeen());
		c.onMined("coal_ore", 1L, 1_000);
		c.onMined("coal_ore", 1L, 1_100);   // the same block reported again straight away
		c.onMined("coal_ore", 2L, 1_100);
		c.onMined("stone", 3L, 1_150);
		c.onMined("coal_ore", 1L, 5_000);   // the same spot later: it regrew and was mined again
		c.onMined("deepslate_coal_ore", 4L, 5_000);
		assertEquals(5, c.total());
		assertEquals(3, c.byBlock().get("coal_ore"));
		assertEquals(4, c.blocksFor(COAL));
		assertEquals(0, c.blocksFor(MaterialRegistry.byKey("HARD_STONE"))); // no single block type stands for Hard Stone
		c.reset();
		assertEquals(0, c.total());
	}

	@Test
	void fortuneEstimateIsItemsPerOreBlock() {
		BlockCounter c = new BlockCounter();
		for (int i = 0; i < 50; i++) c.onMined("coal_ore", i, 1_000);
		for (int i = 0; i < 5; i++) c.onMined("iron_ore", 100 + i, 1_000);
		Stats st = new Stats();
		st.units[COAL.index] = 900;
		st.units[MaterialRegistry.byKey("IRON").index] = 80;
		List<BlockCounter.Estimate> est = c.estimates(st, 20);
		assertEquals(1, est.size()); // five iron blocks are too few to say anything
		assertEquals(18.0, est.get(0).itemsPerBlock(), 1e-9);
		assertEquals(1_700, est.get(0).impliedFortune(), 1e-9);
	}

	@Test
	void analyticsPageShowsBlocksOnlyOnceTheHookHasReported() {
		Mod.cfg = new Config();
		Mod.TRACKER.reset();
		Mod.BLOCKS.reset();
		boolean seenBefore = Mod.BLOCKS.hookSeen();
		List<Row> rows = Pages.build(Pages.Page.MINING_ANALYTICS, () -> { });
		assertTrue(rows.stream().anyMatch(r -> r instanceof Row.Title t && t.text().equals("Blocks mined")));
		if (!seenBefore) assertTrue(rows.stream().noneMatch(r -> r instanceof Row.KeyValue k && k.key().equals("Blocks mined this session")));
		Mod.BLOCKS.markHookSeen();
		Mod.BLOCKS.onMined("coal_ore", 9L, 1);
		Mod.TRACKER.session.units[COAL.index] = 18;
		rows = Pages.build(Pages.Page.MINING_ANALYTICS, () -> { });
		assertTrue(rows.stream().anyMatch(r -> r instanceof Row.KeyValue k && k.key().equals("Items per block, all materials") && k.value().equals("18.0")));
		assertTrue(rows.stream().anyMatch(r -> r instanceof Row.KeyValue k && k.key().equals("§7  coal ore") && k.value().equals("1")));
		Mod.BLOCKS.reset();
		Mod.TRACKER.reset();
	}
}
