package dev.tige.coaltracker.ticks;

import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GemValueTest {
	private static final BreakTicks.Bonus NONE = new BreakTicks.Bonus(0, 0, 0);

	@Test
	void unitsPerBlockUsesFortuneAndPristine() {
		assertEquals(4.0, GemValue.unitsPerBlock(Double.NaN, Double.NaN), 1e-9);
		assertEquals(8.0, GemValue.unitsPerBlock(100, 0), 1e-9);
		// 2% Pristine: 1 + 0.02 x 79 = 2.58
		assertEquals(4 * 2.5 * 2.58, GemValue.unitsPerBlock(150, 2), 1e-9);
	}

	@Test
	void perHourIsPerBlockTimesBlocksPerHour() {
		// 20 ticks = 1 s, so 3600 blocks an hour
		assertEquals(3600 * 10.0, GemValue.perHour(10, 20), 1e-9);
		assertTrue(Double.isNaN(GemValue.perHour(10, -1)));
		assertTrue(Double.isNaN(GemValue.perHour(Double.NaN, 20)));
	}

	@Test
	void rankingFollowsPriceOverBreakTime() {
		// Wiki NPC prices after 2026-10-29; 5000 speed: Ruby 15 ticks, 3000-strength gems 18, Topaz 21, 4000-strength 24.
		Map<String, Double> npc = Map.ofEntries(Map.entry("RUBY", 3.0), Map.entry("AMBER", 4.0), Map.entry("AMETHYST", 4.0),
				Map.entry("JADE", 4.0), Map.entry("SAPPHIRE", 4.0), Map.entry("OPAL", 4.0), Map.entry("TOPAZ", 5.0),
				Map.entry("JASPER", 6.0), Map.entry("AQUAMARINE", 6.0), Map.entry("CITRINE", 6.0), Map.entry("ONYX", 6.0), Map.entry("PERIDOT", 6.0));
		List<GemValue.Line> r = GemValue.ranked(5000, NONE, 0, 0, k -> npc.getOrDefault(k, 0.0));
		assertEquals(12, r.size());
		// 6 coins / 24 ticks = 0.25 per tick beats Topaz 5/21 = 0.238, 4/18 = 0.222, Ruby 3/15 = 0.2
		assertEquals(6.0, r.get(0).price(), 1e-9);
		assertEquals("TOPAZ", r.get(5).key());
		assertEquals("RUBY", r.get(11).key());
		assertEquals(4 * 6.0, r.get(0).perBlock(), 1e-9);
		assertEquals(24 * 20 * 3600 / 24.0, r.get(0).perHour(), 1e-6);
	}

	@Test
	void fortuneAndPristineNeverChangeTheOrder() {
		Map<String, Double> p = Map.of("RUBY", 9.0, "TOPAZ", 7.0, "JADE", 2.0);
		List<String> a = GemValue.ranked(4000, NONE, 0, 0, k -> p.getOrDefault(k, 1.0)).stream().map(GemValue.Line::key).toList();
		List<String> b = GemValue.ranked(4000, NONE, 400, 5, k -> p.getOrDefault(k, 1.0)).stream().map(GemValue.Line::key).toList();
		assertEquals(a, b);
	}

	@Test
	void unknownSpeedRanksByValuePerBlockAndUnpricedGoLast() {
		List<GemValue.Line> r = GemValue.ranked(-1, NONE, 0, 0, k -> k.equals("JASPER") ? 6 : k.equals("RUBY") ? 0 : 3);
		assertEquals("JASPER", r.get(0).key());
		assertTrue(Double.isNaN(r.get(0).perHour()));
		assertEquals("RUBY", r.get(r.size() - 1).key());
	}

	@Test
	void everyGemBlockIsAMaterialWithTheNewNpcPrices() {
		Map<String, Double> wiki = Map.ofEntries(Map.entry("RUBY", 3.0), Map.entry("AMBER", 4.0), Map.entry("AMETHYST", 4.0),
				Map.entry("JADE", 4.0), Map.entry("SAPPHIRE", 4.0), Map.entry("OPAL", 4.0), Map.entry("TOPAZ", 5.0),
				Map.entry("JASPER", 6.0), Map.entry("AQUAMARINE", 6.0), Map.entry("CITRINE", 6.0), Map.entry("ONYX", 6.0), Map.entry("PERIDOT", 6.0));
		for (BreakTicks.Block b : BreakTicks.BLOCKS) {
			if (b.category() != BreakTicks.Category.GEM) continue;
			Material m = MaterialRegistry.byKey(b.key());
			assertTrue(m != null, b.key());
			assertEquals(wiki.get(b.key()), m.npcPerUnit(), 1e-9, b.key());
		}
	}
}
