package dev.tige.coaltracker;

import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.SackMessages;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialsAndSackParsingTest {
	private static final Material MAT_COAL = MaterialRegistry.byKey("COAL"), MAT_STONE = MaterialRegistry.byKey("HARD_STONE");
	private static final int COAL = 0, STONE = 1;

	private static long[] units(long coal, long stone) {
		long[] u = new long[MaterialRegistry.size()];
		u[COAL] = coal;
		u[STONE] = stone;
		return u;
	}

	@Test
	void registryKeepsKeysAndOrderUsedByTheSaveFile() {
		assertTrue(MaterialRegistry.size() >= 2);
		assertTrue(MAT_COAL.pinned && MAT_STONE.pinned);
		assertEquals("COAL", MaterialRegistry.ALL[0].key);
		assertEquals("HARD_STONE", MaterialRegistry.ALL[1].key);
		assertEquals(0, MAT_COAL.index);
		assertEquals(1, MAT_STONE.index);
		assertEquals("Coal", MAT_COAL.label);
		assertEquals("Hard Stone", MAT_STONE.label);
	}

	@Test
	void baseUnitsPerForm() {
		assertEquals(1, MAT_COAL.unitsFor("COAL"));
		assertEquals(9, MAT_COAL.unitsFor("COAL_BLOCK"));
		assertEquals(160, MAT_COAL.unitsFor("ENCHANTED_COAL"));
		assertEquals(25_600, MAT_COAL.unitsFor("ENCHANTED_COAL_BLOCK"));
		assertEquals(1, MAT_STONE.unitsFor("HARD_STONE"));
		assertEquals(576, MAT_STONE.unitsFor("ENCHANTED_HARD_STONE"));
		assertEquals(331_776, MAT_STONE.unitsFor("CONCENTRATED_STONE"));
		assertEquals(0, MAT_COAL.unitsFor("HARD_STONE"));
		assertEquals(0, MAT_COAL.unitsFor(""));
	}

	@Test
	void npcPricePerUnit() {
		assertEquals(1.0, MAT_COAL.npcPerUnit(), 1e-9);
		assertEquals(1.0, MAT_STONE.npcPerUnit(), 1e-9);
	}

	@Test
	void sackHoverPlainLines() {
		String hover = "Added items:\n+1,234 Coal (Mining Sack)\n+56 Hard Stone (Mining Sack)\n\nThis message can be disabled in the settings.";
		assertArrayEquals(units(1234, 56), SackMessages.unitsAdded(hover));
	}

	@Test
	void sackHoverCompactedForms() {
		assertArrayEquals(units(2 * 160, 3 * 576),
				SackMessages.unitsAdded("+2 Enchanted Coal (Mining Sack)\n+3 Enchanted Hard Stone (Mining Sack)"));
		assertArrayEquals(units(9, 576L * 576), SackMessages.unitsAdded("+1 Block of Coal\n+1 Concentrated Stone"));
	}

	@Test
	void enchantedCoalBlockIsNotReadAsEnchantedCoal() {
		// Up to 1.3.0 this name matched "Enchanted Coal" and counted 160.
		assertArrayEquals(units(25_600, 0), SackMessages.unitsAdded("+1 Enchanted Coal Block (Mining Sack)"));
		assertArrayEquals(units(25_600, 0), SackMessages.unitsAdded("+1 Enchanted Block of Coal (Mining Sack)"));
	}

	@Test
	void renamesAndRecipesFrom028() {
		Material clay = MaterialRegistry.byKey("CLAY"), sponge = MaterialRegistry.byKey("SPONGE");
		// SkyBlock 0.28 renamed Enchanted Clay Block to Enchanted Clay; the old name stays readable.
		long[] a = SackMessages.unitsAdded("+2 Enchanted Clay (Fishing Sack)");
		assertEquals(2 * 25_600, a[clay.index]);
		assertEquals(25_600, SackMessages.unitsAdded("+1 Enchanted Clay Block (Fishing Sack)")[clay.index]);
		assertEquals(160, SackMessages.unitsAdded("+1 Enchanted Clay Ball (Fishing Sack)")[clay.index]);
		// 0.28: Enchanted Sponge takes 160 Sponge and Enchanted Wet Sponge 160 Enchanted Sponge (was 40 and 40).
		assertEquals(160, sponge.unitsFor("ENCHANTED_SPONGE"));
		assertEquals(25_600, sponge.unitsFor("ENCHANTED_WET_SPONGE"));
		assertEquals(3 * 160, SackMessages.unitsAdded("+3 Enchanted Sponge (Fishing Sack)")[sponge.index]);
		assertEquals(20, sponge.npcPerUnit(), 1e-9);
	}

	@Test
	void otherItemsAndRemovalsAreIgnored() {
		long[] other = SackMessages.unitsAdded("+12 Rough Ruby Gemstone (Gemstones Sack)\n+3 Mithril (Mining Sack)");
		assertEquals(0, other[COAL]);
		assertEquals(0, other[STONE]);
		assertArrayEquals(units(0, 0), SackMessages.unitsAdded("-64 Coal (Mining Sack)"));
		assertArrayEquals(units(0, 0), SackMessages.unitsAdded("+5 Coalition Token"));
		assertArrayEquals(units(0, 0), SackMessages.unitsAdded(""));
	}

	@Test
	void newMaterialsUseTheirOwnCompactionRatios() {
		assertEquals(160, MaterialRegistry.byKey("MITHRIL").unitsFor("ENCHANTED_MITHRIL"));
		assertEquals(25_600, MaterialRegistry.byKey("MITHRIL").unitsFor("REFINED_MITHRIL"));
		assertEquals(2_560, MaterialRegistry.byKey("TITANIUM").unitsFor("REFINED_TITANIUM"));
		assertEquals(80, MaterialRegistry.byKey("RUBY").unitsFor("FLAWED_RUBY_GEM"));
		assertEquals(6_400, MaterialRegistry.byKey("RUBY").unitsFor("FINE_RUBY_GEM"));
		assertEquals(512_000, MaterialRegistry.byKey("RUBY").unitsFor("FLAWLESS_RUBY_GEM"));
		assertEquals(160, MaterialRegistry.byKey("GLACITE").unitsFor("ENCHANTED_GLACITE"));
		assertEquals(160, MaterialRegistry.byKey("TUNGSTEN").unitsFor("ENCHANTED_TUNGSTEN"));
		assertFalse(MaterialRegistry.byKey("MITHRIL").pinned);
	}

	@Test
	void everyItemIdAndSackNameBelongsToExactlyOneMaterial() {
		java.util.Set<String> ids = new java.util.HashSet<>(), names = new java.util.HashSet<>(), keys = new java.util.HashSet<>();
		for (Material m : MaterialRegistry.ALL) {
			assertTrue(keys.add(m.key), "duplicate key " + m.key);
			assertEquals(1, m.forms[0].units(), m.key + " must start with its base item");
			for (var f : m.forms) {
				assertTrue(ids.add(f.id()), "duplicate id " + f.id());
				assertTrue(names.add(f.name()), "duplicate name " + f.name());
				// An alias may not be another form's name either (0.28 gave "Enchanted Clay" to the block).
				for (String a : f.aliases()) assertTrue(names.add(a), "duplicate name or alias " + a);
			}
		}
	}

	@Test
	void sackTooltipSplitsAddedRemovedAndUntracked() {
		SackMessages.Parsed p = SackMessages.parse(
				"Added items:\n  +3 Mithril (Mining Sack)\n  +5 Rough Ruby Gemstone (Gemstones Sack)\n  +7 Blobfish SILVER (Silver Trophy Fishing Sack)\n"
						+ "Removed items:\n  -64 Coal (Mining Sack)\n  -2 Enchanted Coal (Enchanted Mining Sack)");
		assertEquals(3, p.added()[MaterialRegistry.byKey("MITHRIL").index]);
		assertEquals(5, p.added()[MaterialRegistry.byKey("RUBY").index]);
		assertEquals(0, p.added()[COAL]);
		assertEquals(64 + 320, p.removed()[COAL]);
		assertEquals(java.util.Map.of("Blobfish SILVER", 7L), p.untracked());
	}
}
