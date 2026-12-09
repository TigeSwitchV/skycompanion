package dev.tige.coaltracker.economy;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.Tracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PricingTest {
	private static final Material COAL = MaterialRegistry.byKey("COAL"), MITHRIL = MaterialRegistry.byKey("MITHRIL");
	private PriceManager prices;
	private Config cfg;

	@BeforeEach
	void setUp() {
		cfg = new Config();
		cfg.bazaarTaxPercent = 0;
		prices = new PriceManager();
		prices.config = () -> cfg;
		prices.bazaar.set(Map.of(
				"COAL", new BazaarPrices.Quote(2.0, 3.0),
				"ENCHANTED_COAL", new BazaarPrices.Quote(480.0, 640.0),   // 3.0 and 4.0 per coal
				"MITHRIL_ORE", new BazaarPrices.Quote(5.0, 6.0)),          // below the NPC price of 8
				System.currentTimeMillis());
	}

	@Test
	void bestBazaarFormWinsAndIsNamed() {
		assertEquals(3.0, prices.perUnit(COAL), 1e-9);
		assertEquals("Enchanted Coal", prices.bestSource(COAL));
		cfg.priceMode = PriceMode.SELL_OFFER;
		assertEquals(4.0, prices.perUnit(COAL), 1e-9);
		cfg.priceMode = PriceMode.NPC;
		assertEquals(1.0, prices.perUnit(COAL), 1e-9);
		assertEquals("NPC", prices.bestSource(COAL));
	}

	@Test
	void npcPriceIsUsedWhenItBeatsTheBazaar() {
		assertEquals(8.0, prices.perUnit(MITHRIL), 1e-9);
		assertEquals("NPC", prices.bestSource(MITHRIL));
		assertFalse(prices.missingFromBazaar(MITHRIL));
	}

	@Test
	void bazaarTaxComesOffBazaarPricesOnly() {
		cfg.bazaarTaxPercent = 1.25;
		assertEquals(3.0 * 0.9875, prices.perUnit(COAL), 1e-9);
		assertEquals(8.0, prices.perUnit(MITHRIL), 1e-9); // NPC, untaxed
		cfg.bazaarTaxPercent = 100;
		assertEquals(1.0, prices.perUnit(COAL), 1e-9);    // falls back to NPC
	}

	@Test
	void aMaterialCanHaveItsOwnSellingMethod() {
		cfg.priceModeByMaterial.put("COAL", PriceMode.NPC);
		assertEquals(1.0, prices.perUnit(COAL), 1e-9);
		assertEquals(PriceMode.NPC, prices.modeFor(COAL));
		assertEquals(PriceMode.INSTASELL, prices.modeFor(MITHRIL));
		cfg.priceModeByMaterial.remove("COAL");
		assertEquals(3.0, prices.perUnit(COAL), 1e-9);
	}

	private static final Material HARD_STONE = MaterialRegistry.byKey("HARD_STONE");

	/** Live prices of 2026-11-17: NPC (1 per Hard Stone) beats every Bazaar item. */
	private void hardStonePrices() {
		prices.bazaar.set(Map.of(
				"HARD_STONE", new BazaarPrices.Quote(0.0, 0.3),
				"ENCHANTED_HARD_STONE", new BazaarPrices.Quote(506.2, 568.75),
				"CONCENTRATED_STONE", new BazaarPrices.Quote(280_000, 305_990),
				"SIL_EX", new BazaarPrices.Quote(2_483_488, 2_992_391)),
				System.currentTimeMillis());
	}

	@Test
	void hardStoneIsSoldAsConcentratedStoneOrBiggerByDefault() {
		hardStonePrices();
		assertEquals("CONCENTRATED_STONE", cfg.sellFromByMaterial.get("HARD_STONE"));
		assertEquals("Concentrated Stone", prices.bestSource(HARD_STONE));
		assertEquals(280_000.0 / 331_776, prices.perUnit(HARD_STONE), 1e-9);
		cfg.priceMode = PriceMode.SELL_OFFER; // Silex pays more per Hard Stone as a sell offer
		assertEquals("Silex", prices.bestSource(HARD_STONE));
		assertEquals(2_992_391.0 / 2_985_984, prices.perUnit(HARD_STONE), 1e-9);
		cfg.priceMode = PriceMode.NPC;        // choosing NPC still means NPC
		assertEquals("NPC", prices.bestSource(HARD_STONE));
		PriceManager.Valuation best = prices.bestOfAll(HARD_STONE);
		assertEquals(PriceMode.SELL_OFFER, best.mode());
		assertEquals("Silex", best.source());
	}

	@Test
	void withoutTheLimitTheNpcWinsForHardStone() {
		hardStonePrices();
		cfg.sellFromByMaterial.clear();
		cfg.bazaarTaxPercent = 1.25; // untaxed, a Silex sell offer would just beat 1 coin
		assertEquals(1.0, prices.perUnit(HARD_STONE), 1e-9);
		assertEquals("NPC", prices.bestSource(HARD_STONE));
		assertEquals(PriceMode.NPC, prices.bestOfAll(HARD_STONE).mode());
	}

	@Test
	void limitFallsBackWhenBigItemsHaveNoPrice() {
		prices.bazaar.set(Map.of("ENCHANTED_HARD_STONE", new BazaarPrices.Quote(506.2, 568.75)), System.currentTimeMillis());
		assertEquals("NPC", prices.bestSource(HARD_STONE));
		cfg.sellFromByMaterial.put("HARD_STONE", "NOT_AN_ITEM"); // unknown ids are ignored
		assertEquals("NPC", prices.bestSource(HARD_STONE));
	}

	@Test
	void silexIsPricedButNeverCountedAsCollected() {
		assertEquals(0, HARD_STONE.unitsFor("SIL_EX"));
		assertEquals(2_985_984, HARD_STONE.priceForm("SIL_EX").units());
		assertTrue(BazaarPrices.trackedIds().contains("SIL_EX"));
	}

	@Test
	void bestOfAllComparesEveryMethod() {
		PriceManager.Valuation v = prices.bestOfAll(COAL);
		assertEquals(PriceMode.SELL_OFFER, v.mode());
		assertEquals(4.0, v.perUnit(), 1e-9);
		assertEquals(PriceMode.NPC, prices.bestOfAll(MITHRIL).mode());
	}

	@Test
	void bazaarResponseIsReducedToTrackedItems() {
		String body = """
				{"success":true,"products":{
				  "COAL":{"quick_status":{"sellPrice":2.5,"buyPrice":3.5}},
				  "BOOSTER_COOKIE":{"quick_status":{"sellPrice":1,"buyPrice":2}},
				  "ENCHANTED_COAL":{"quick_status":{"sellPrice":400}}}}""";
		Map<String, BazaarPrices.Quote> q = BazaarPrices.parse(body, Set.of("COAL", "ENCHANTED_COAL", "HARD_STONE"));
		assertEquals(Set.of("COAL"), q.keySet());
		assertEquals(2.5, q.get("COAL").sell(), 1e-9);
		assertEquals(3.5, q.get("COAL").buy(), 1e-9);
		assertTrue(BazaarPrices.trackedIds().contains("FLAWED_RUBY_GEM"));
	}

	@Test
	void pricesSurviveARestartThroughTheCache(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("prices.json");
		Files.writeString(file, "{\"fetchedAt\":12345,\"items\":{\"COAL\":{\"sell\":2.0,\"buy\":3.0}}}");
		BazaarPrices b = new BazaarPrices();
		b.loadCache(file);
		assertEquals(12345, b.fetchedAt());
		assertEquals(2.0, b.quote("COAL").sell(), 1e-9);
		assertNull(b.quote("HARD_STONE"));

		Files.writeString(file, "not json");
		BazaarPrices broken = new BazaarPrices();
		broken.loadCache(file); // ignored, no crash
		assertEquals(0, broken.fetchedAt());
	}

	@Test
	void expensesReduceProfitButNotCoins() {
		Tracker t = new Tracker();
		t.price = m -> 2.0;
		long[] u = new long[MaterialRegistry.size()];
		u[COAL.index] = 1_000;
		t.onSackGain(u);
		t.addExpense(500);
		assertEquals(2_000, t.session.coins, 1e-9);
		assertEquals(1_500, t.session.profit(), 1e-9);
		assertEquals(500, t.lifetime.expenses, 1e-9);
		assertEquals(2_000, t.session.coinsByMaterial[COAL.index], 1e-9);
		t.addExpense(-9_999);
		assertEquals(0, t.session.expenses, 1e-9);
	}

	@Test
	void priceHistoryRecordsEveryHalfHourAndOnlyRealBazaarData() {
		PriceHistory h = new PriceHistory();
		long now = System.currentTimeMillis();
		assertTrue(h.maybeRecord(now, prices));
		assertFalse(h.maybeRecord(now + 60_000, prices));
		assertEquals(1, h.samples().size());
		assertEquals(3.0, h.samples().peekLast().perUnit()[COAL.index], 1e-9);
		assertEquals(0.0, h.samples().peekLast().perUnit()[MaterialRegistry.byKey("HARD_STONE").index], 1e-9);

		PriceManager empty = new PriceManager();
		assertFalse(new PriceHistory().maybeRecord(now, empty)); // nothing fetched yet
	}

	@Test
	void flawedGemsAreLeftOutUnlessPickedByHand() {
		Material ruby = MaterialRegistry.byKey("RUBY");
		prices.bazaar.set(Map.of(
				"ROUGH_RUBY_GEM", new BazaarPrices.Quote(2.0, 3.0),
				"FLAWED_RUBY_GEM", new BazaarPrices.Quote(240.0, 400.0),  // 3.0 and 5.0 per rough
				"FINE_RUBY_GEM", new BazaarPrices.Quote(19_200.0, 25_600.0)), // 3.0 and 4.0 per rough
				System.currentTimeMillis());
		cfg.priceMode = PriceMode.SELL_OFFER;
		assertEquals("Fine Ruby Gemstone", prices.bestSource(ruby));
		assertEquals(4.0, prices.perUnit(ruby), 1e-9);
		assertEquals("Fine Ruby Gemstone", prices.bestOfAll(ruby).source());
		cfg.skipFlawedGems = false;
		assertEquals("Flawed Ruby Gemstone", prices.bestSource(ruby));
		cfg.skipFlawedGems = true;
		// 3.59.0: Rough is left out too, even when it pays most.
		prices.bazaar.set(Map.of(
				"ROUGH_RUBY_GEM", new BazaarPrices.Quote(9.0, 9.0),
				"FINE_RUBY_GEM", new BazaarPrices.Quote(19_200.0, 25_600.0)), System.currentTimeMillis());
		assertEquals("Fine Ruby Gemstone", prices.bestSource(ruby));
		prices.bazaar.set(Map.of(
				"ROUGH_RUBY_GEM", new BazaarPrices.Quote(2.0, 3.0),
				"FLAWED_RUBY_GEM", new BazaarPrices.Quote(240.0, 400.0),
				"FINE_RUBY_GEM", new BazaarPrices.Quote(19_200.0, 25_600.0)), System.currentTimeMillis());
		// Hand pick wins, even a Flawed gem.
		cfg.sellExactByMaterial.put("RUBY", "INSTASELL:ROUGH_RUBY_GEM");
		assertEquals(2.0, prices.perUnit(ruby), 1e-9);
		assertEquals(PriceMode.INSTASELL, prices.modeFor(ruby));
		cfg.sellExactByMaterial.put("RUBY", "SELL_OFFER:FLAWED_RUBY_GEM");
		assertEquals(5.0, prices.perUnit(ruby), 1e-9);
		cfg.sellExactByMaterial.put("RUBY", "NPC");
		assertEquals("NPC", prices.bestSource(ruby));
		// Item with no price now falls back to automatic.
		cfg.sellExactByMaterial.put("RUBY", "SELL_OFFER:PERFECT_RUBY_GEM");
		assertEquals("Fine Ruby Gemstone", prices.bestSource(ruby));
		assertEquals("Fine Ruby Gemstone", prices.automatic(ruby).source());
	}

	@Test
	void itemsListNpcPriceWinsOverTheTableButNeverSellsUnsellables() {
		Material topaz = MaterialRegistry.byKey("TOPAZ");
		cfg.priceMode = PriceMode.NPC;
		assertEquals(5.0, prices.perUnit(topaz), 1e-9); // table, raised 2026-10-29
		// Flawless has no NPC price in the table, so a live one is ignored (NPCs never buy it).
		prices.setLiveNpc(id -> id.equals("ROUGH_TOPAZ_GEM") ? 7.0 : id.equals("FLAWLESS_TOPAZ_GEM") ? 1e9 : 0);
		assertEquals(7.0, prices.perUnit(topaz), 1e-9);
		prices.setLiveNpc(id -> { throw new IllegalStateException(); });
		assertEquals(5.0, prices.perUnit(topaz), 1e-9);
	}
}
