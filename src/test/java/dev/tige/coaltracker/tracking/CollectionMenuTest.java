package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.storage.CollectionStore;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Lore copied from Tige's capture of 2026-11-15 (capture-20261115-114912). */
class CollectionMenuTest {
	private static final List<String> COAL_LORE = List.of(
			"View all your Coal Collection", "progress and rewards!", "",
			"Total Collected: 255,018,267", "",
			"Co-op Contributions:", "[MVP+] KoleeMC: 253.6M", "[VIP+] lilRusto: 1.4M", "ZphynxWinxy: 74", "uhKaido: 0");

	@Test
	void readsTheExactTotalAndTheRoundedShares() {
		CollectionMenu.Reading r = CollectionMenu.parse("Coal Collection", "COAL", "Coal X", COAL_LORE);
		assertEquals(255_018_267L, r.total());
		assertEquals("Coal", r.name());
		assertEquals(253_600_000, r.shares().get("KoleeMC"), 1);
		assertEquals(74, r.shares().get("ZphynxWinxy"), 0);
		assertEquals(4, r.shares().size());
	}

	@Test
	void ignoresOverviewMenusAndTierItems() {
		assertNull(CollectionMenu.parse("Mining Collections", "COAL", "Coal X", COAL_LORE));
		assertNull(CollectionMenu.parse("Coal Collection", "", "Coal I", List.of("", "Progress: 100%", "255,018,267/50")));
		assertNull(CollectionMenu.parse("Coal Collection", "COAL", "Coal X", List.of("View all your Coal Collection")));
	}

	@Test
	void collectionsMapToTrackedMaterials() {
		assertEquals(List.of("COAL"), CollectionStore.materialsFor("COAL").stream().map(m -> m.key).toList());
		assertEquals(List.of("MITHRIL"), CollectionStore.materialsFor("MITHRIL_ORE").stream().map(m -> m.key).toList());
		assertEquals(List.of("LAPIS"), CollectionStore.materialsFor("INK_SACK:4").stream().map(m -> m.key).toList());
		assertEquals(12, CollectionStore.materialsFor(CollectionStore.GEMSTONE).size());
		assertEquals(List.of("END_STONE"), CollectionStore.materialsFor("ENDER_STONE").stream().map(m -> m.key).toList());
		assertEquals(0, CollectionStore.materialsFor("PUMPKIN").size());
	}
}
