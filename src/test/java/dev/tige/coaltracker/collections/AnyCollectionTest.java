package dev.tige.coaltracker.collections;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.goals.CollectionTotals;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.tracking.CollectionMenu;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Collection goals for any collection (3.16.0). */
class AnyCollectionTest {
	static final long NOW = Instant.parse("2026-11-26T20:00:00Z").toEpochMilli();
	static final long H = 3_600_000L, D = 86_400_000L;

	static CollectionCounter counter() {
		CollectionCounter c = new CollectionCounter();
		c.zone = ZoneOffset.UTC;
		return c;
	}

	@Test
	void catalogHasEveryCollection() {
		assertEquals(91, CollectionCatalog.all().size());
		assertEquals(6, CollectionCatalog.categories().size());
		assertEquals("INK_SACK:4", CollectionCatalog.byName("Lapis Lazuli").id());
		assertEquals("INK_SACK", CollectionCatalog.byName("ink sac").id());
		// The Lapis menu's item is plain INK_SACK: the title decides.
		assertEquals("INK_SACK:4", CollectionCatalog.idForMenu("Lapis Lazuli", "INK_SACK"));
		assertEquals("WHEAT", CollectionCatalog.idForMenu("Wheat", "WHEAT"));
		assertEquals(160, CollectionCatalog.formById("ENCHANTED_WHEAT").units());
		assertEquals("WHEAT", CollectionCatalog.formByName("Enchanted Hay Bale").entry().id());
		// SkyBlock 0.28: Enchanted Sponge 160 (was 40), Enchanted Wet Sponge 160 Enchanted Sponge, Enchanted Clay Block renamed.
		assertEquals(160, CollectionCatalog.formById("ENCHANTED_SPONGE").units());
		assertEquals(25_600, CollectionCatalog.formById("ENCHANTED_WET_SPONGE").units());
		assertEquals(25_600, CollectionCatalog.formByName("Enchanted Clay").units());
		assertEquals("CLAY_BALL", CollectionCatalog.formByName("Enchanted Clay").entry().id());
		var wheat = CollectionCatalog.byId("WHEAT");
		assertEquals("Farming", wheat.categoryName());
		assertTrue(wheat.tiers().length > 5);
		assertEquals(wheat.tiers()[0], wheat.nextTier(0));
		assertEquals(1, wheat.tierAt(wheat.tiers()[0]));
		assertEquals("IX", CollectionCatalog.roman(9));
	}

	@Test
	void counterSkipsCollectionsTheTrackerFeeds() {
		assertTrue(CollectionCounter.counts("WHEAT"));
		assertTrue(CollectionCounter.counts("ROTTEN_FLESH"));
		assertFalse(CollectionCounter.counts("COAL"));
		assertFalse(CollectionCounter.counts("INK_SACK:4"));
		assertFalse(CollectionCounter.counts(CollectionStoreIds.GEMSTONE));
		assertNull(CollectionCounter.countedForm("ENCHANTED_COAL"));
		assertNotNull(CollectionCounter.countedForm("ENCHANTED_WHEAT"));
	}

	/** Shortcut so the test reads clearly. */
	static final class CollectionStoreIds {
		static final String GEMSTONE = dev.tige.coaltracker.storage.CollectionStore.GEMSTONE;
	}

	@Test
	void countsInventoryGainsOnlyWithNoMenuOpen() {
		CollectionCounter c = counter();
		c.onInventory(Map.of(), false, NOW);
		c.onInventory(Map.of("WHEAT", 10L), false, NOW + 1000);
		assertEquals(10, c.units("WHEAT"));
		c.onInventory(Map.of("WHEAT", 74L), true, NOW + 2000); // took 64 out of a chest
		for (int i = 0; i < 10; i++) c.onInventory(Map.of("WHEAT", 74L), false, NOW + 3000 + i);
		assertEquals(10, c.units("WHEAT"));
		c.onInventory(Map.of("WHEAT", 75L), false, NOW + 5000);
		assertEquals(11, c.units("WHEAT"));
	}

	@Test
	void craftingFormsIsNotNew() {
		CollectionCounter c = counter();
		c.onInventory(Map.of("WHEAT", 160L), false, NOW);
		// 160 Wheat crafted into 1 Enchanted Wheat: still 160 base units, nothing new.
		c.onInventory(Map.of("WHEAT", 160L), false, NOW + 50);
		assertEquals(0, c.units("WHEAT"));
	}

	@Test
	void sackGainsDepositsAndCompaction() {
		CollectionCounter c = counter();
		c.onSackMessage("  +120 Wheat (Agronomy Sack)\n  +2 Enchanted Wheat (Agronomy Sack)", NOW);
		assertEquals(440, c.units("WHEAT"));
		// Auto-compaction: -160 Wheat, +1 Enchanted Wheat is a conversion.
		c.onSackMessage("  +1 Enchanted Wheat (Agronomy Sack)\n  -160 Wheat (Agronomy Sack)", NOW + 1000);
		assertEquals(440, c.units("WHEAT"));
		// Inventory to sack: 64 left the inventory, then the sack says +64.
		c.onInventory(Map.of("ROTTEN_FLESH", 64L), false, NOW);
		c.onInventory(Map.of(), false, NOW + 2000);
		c.onSackMessage("  +64 Rotten Flesh (Combat Sack)", NOW + 3000);
		assertEquals(0, c.units("ROTTEN_FLESH"));
		// Coal belongs to the session tracker.
		c.onSackMessage("  +500 Coal (Mining Sack)", NOW);
		assertEquals(0, c.units("COAL"));
	}

	@Test
	void sackWithdrawalUndoesTheInventoryGain() {
		CollectionCounter c = counter();
		c.onInventory(Map.of(), false, NOW);
		c.onInventory(Map.of("BONE", 64L), false, NOW + 1000);
		assertEquals(64, c.units("BONE"));
		c.onSackMessage("  -64 Bone (Combat Sack)", NOW + 5000);
		assertEquals(0, c.units("BONE"));
	}

	@Test
	void ratesPerHourOfCollectingAndPerDay() {
		CollectionCounter c = counter();
		// Two days, 30 minutes of collecting each: 1,000 per gain every 30 seconds.
		for (int day = 0; day < 2; day++) {
			long start = NOW - (1 - day) * D - 2 * H;
			for (int i = 0; i <= 60; i++) c.onSackMessage("  +1,000 Wheat (Agronomy Sack)", start + i * 30_000L);
		}
		var r = c.rate("WHEAT", NOW);
		assertEquals(2, r.days());
		assertEquals(122_000 / 1.0, r.perHour(), 1); // 122k in one hour of collecting
		assertEquals(61_000, r.perDay(), 1); // over the two days since counting began
		// Saved and loaded: same numbers.
		CollectionCounter back = counter();
		back.load(JsonParser.parseString(c.toJson().toString()).getAsJsonObject());
		assertEquals(c.units("WHEAT"), back.units("WHEAT"));
		assertEquals(r, back.rate("WHEAT", NOW));
	}

	@Test
	void goalFromReadingPlusCountedPickups() {
		CollectionCounter c = counter();
		c.onSackMessage("  +1,000 Wheat (Agronomy Sack)", NOW - 3 * H);
		long at = c.units("WHEAT");
		var reading = new CollectionTotals.Reading(NOW - 2 * H, 10_000_000L, null, Map.of("Tige", 9_000_000.0, "Friend", 500_000.0), null, 0, at, false);
		for (int i = 0; i <= 60; i++) c.onSackMessage("  +500 Wheat (Agronomy Sack)", NOW - H + i * 30_000L);
		var ctx = new Goals.Context(new Stats(), new Stats(), List.of(), null, null, 0, Map.of("WHEAT", reading), "Tige", NOW, null, c);
		var p = Goals.progress(Goal.collection("WHEAT", 10_000_000), ctx);
		assertTrue(p.known());
		assertFalse(p.approx());
		assertEquals(9_500_000 + 30_500, p.have(), 0.5); // own share (exact total minus others) + counted after the reading
		assertTrue(p.etaMs() > 0);
		assertTrue(p.dateMs() > NOW);
		assertTrue(Goals.rateText(p).contains("/day over 1 day"));
		assertTrue(Goals.tierText(Goal.collection("WHEAT", 1), p).startsWith("Tier "));
	}

	@Test
	void overviewItemsGiveRoundedShares() {
		List<String> lore = List.of("View all your Sand Collection", "progress and rewards!", "", "Co-op Contributions:",
				"[MVP+] KoleeMC: 8.6M", "ZphynxWinxy: 1k", "uhKaido: 0", "", "Click to view!");
		var r = CollectionMenu.parseOverview("Mining Collections", "SAND", "Sand VII", lore, "KoleeMC");
		assertNotNull(r);
		assertEquals("SAND", r.collectionId());
		assertTrue(r.approx());
		assertEquals(8_600_000, r.total());
		assertEquals(50_000, r.band(), 0.001);
		var lapis = CollectionMenu.parseOverview("Mining Collections", "INK_SACK", "Lapis Lazuli X", lore, "KoleeMC");
		assertEquals("INK_SACK:4", lapis.collectionId());
		// A plain number is exact.
		var exact = CollectionMenu.parseOverview("Mining Collections", "SAND", "Sand VII", lore, "uhKaido");
		assertFalse(exact.approx());
		assertNull(CollectionMenu.parseOverview("Mining Collections", "SAND", "Sand VII", lore, "Nobody"));
		assertNull(CollectionMenu.parseOverview("Collections", "SAND", "Mining Collections", lore, "KoleeMC"));
	}

	@Test
	void approxReadingIsFlagged() {
		JsonObject o = JsonParser.parseString("{\"readAt\":\"2026-11-26T18:00:00Z\",\"total\":8600000,\"yourShare\":8600000,\"shares\":{\"KoleeMC\":8600000},\"approx\":true,\"counterAt\":5}").getAsJsonObject();
		var r = CollectionTotals.Reading.fromJson(o);
		assertTrue(r.approx());
		assertEquals(5L, r.counterAt());
		assertEquals(8_600_010, CollectionTotals.counted(r, "KoleeMC", 15), 0.01);
	}
}
