package dev.tige.coaltracker;

import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.efficiency.EfficiencyCalculator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MiningMethodTest {
	private static double[] coins = new double[MaterialRegistry.size()];
	private static long[] units = new long[MaterialRegistry.size()];

	private static void set(String key, long u, double c) {
		int i = MaterialRegistry.byKey(key).index;
		units[i] = u;
		coins[i] = c;
	}

	private static void clear() {
		coins = new double[MaterialRegistry.size()];
		units = new long[MaterialRegistry.size()];
	}

	@Test
	void coalAndHardStoneIsCoal() {
		clear();
		set("COAL", 50_000, 120_000);
		set("HARD_STONE", 400_000, 300_000);
		assertEquals(MiningMethod.COAL, MiningMethod.classify(coins, units));
	}

	@Test
	void hardStoneAloneIsCoal() {
		clear();
		set("HARD_STONE", 10_000, 5_000);
		assertEquals(MiningMethod.COAL, MiningMethod.classify(coins, units));
	}

	@Test
	void hardStoneDoesNotVoteWhenGemsDropped() {
		clear();
		set("HARD_STONE", 900_000, 2_000_000); // lots of Hard Stone from breaking through
		set("RUBY", 2_000, 1_000_000);
		set("AMBER", 1_000, 500_000);
		assertEquals(MiningMethod.GEMSTONES, MiningMethod.classify(coins, units));
	}

	@Test
	void noGroupWithSixtyPercentIsMixed() {
		clear();
		set("COAL", 1_000, 500_000);
		set("MITHRIL", 1_000, 450_000);
		assertEquals(MiningMethod.MIXED, MiningMethod.classify(coins, units));
		set("MITHRIL", 1_000, 300_000); // coal now 62.5%
		assertEquals(MiningMethod.COAL, MiningMethod.classify(coins, units));
	}

	@Test
	void unitsDecideWithoutPricesAndEmptyIsUnlabeled() {
		clear();
		assertEquals(MiningMethod.UNLABELED, MiningMethod.classify(coins, units));
		set("TUNGSTEN", 500, 0);
		set("UMBER", 400, 0);
		assertEquals(MiningMethod.GLACITE, MiningMethod.classify(coins, units));
	}

	@Test
	void namesAndBlocks() {
		assertEquals(MiningMethod.GEMSTONES, MiningMethod.parse("gems"));
		assertEquals(MiningMethod.COAL, MiningMethod.parse("Coal"));
		assertNull(MiningMethod.parse("banana"));
		assertEquals(MiningMethod.GEMSTONES, MiningMethod.ofBlock("purple_stained_glass_pane"));
		assertEquals(MiningMethod.COAL, MiningMethod.ofBlock("coal_ore"));
		assertNull(MiningMethod.ofBlock("stone"));
		assertEquals(MiningMethod.MITHRIL, MiningMethod.ofMaterial("TITANIUM"));
	}

	@Test
	void efficiencyIsTimeShare() {
		assertEquals(25.0, EfficiencyCalculator.methodEfficiencyPercent(15_000, 60_000, MiningMethod.GEMSTONES), 1e-9);
		assertNull(EfficiencyCalculator.methodEfficiencyPercent(15_000, 60_000, MiningMethod.UNLABELED));
		assertNull(EfficiencyCalculator.methodEfficiencyPercent(0, 0, MiningMethod.COAL));
	}

	@Test
	void sessionTitleNamesWhatEarnedTheMost() {
		double[] coins = new double[dev.tige.coaltracker.data.MaterialRegistry.size()];
		long[] units = new long[coins.length];
		coins[dev.tige.coaltracker.data.MaterialRegistry.byKey("RUBY").index] = 900;
		units[dev.tige.coaltracker.data.MaterialRegistry.byKey("RUBY").index] = 30;
		coins[dev.tige.coaltracker.data.MaterialRegistry.byKey("COAL").index] = 100;
		units[dev.tige.coaltracker.data.MaterialRegistry.byKey("COAL").index] = 3000;
		org.junit.jupiter.api.Assertions.assertEquals("Gemstone Session", dev.tige.coaltracker.data.MiningMethod.classify(coins, units).sessionTitle());
		org.junit.jupiter.api.Assertions.assertEquals("Coal Session", dev.tige.coaltracker.data.MiningMethod.COAL.sessionTitle());
		org.junit.jupiter.api.Assertions.assertEquals("Mining Session", dev.tige.coaltracker.data.MiningMethod.classify(new double[coins.length], new long[coins.length]).sessionTitle());
	}
}
