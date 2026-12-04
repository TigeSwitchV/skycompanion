package dev.tige.coaltracker.economy;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.IoThread;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PriceAlertsTest {
	private static BazaarPrices bazaar(double coalSell, double coalBuy, long at) {
		BazaarPrices b = new BazaarPrices();
		b.set(Map.of("ENCHANTED_COAL", new BazaarPrices.Quote(coalSell, coalBuy), "SIL_EX", new BazaarPrices.Quote(2_900_000, 3_000_000)), at);
		return b;
	}

	@Test
	void firesOnceWhenCrossedAndAgainAfterGoingBack() {
		PriceAlerts alerts = new PriceAlerts();
		List<PriceAlert> list = List.of(new PriceAlert("ENCHANTED_COAL", true, 520, false));
		assertTrue(alerts.check(list, bazaar(500, 600, 1)).isEmpty());
		List<String> fired = alerts.check(list, bazaar(525, 600, 2));
		assertEquals(1, fired.size());
		assertTrue(fired.get(0).contains("Enchanted Coal"));
		assertTrue(alerts.check(list, bazaar(530, 600, 3)).isEmpty()); // still above: no repeat
		BazaarPrices same = bazaar(500, 600, 3);
		assertTrue(alerts.check(list, same).isEmpty()); // same fetch time: not checked again
		assertTrue(alerts.check(list, bazaar(510, 600, 4)).isEmpty()); // went back below
		assertEquals(1, alerts.check(list, bazaar(520, 600, 5)).size()); // crossed again (at = counts)
	}

	@Test
	void alreadyTrueAtStartFiresOnceAndBelowAndOfferWork() {
		PriceAlerts alerts = new PriceAlerts();
		List<PriceAlert> list = List.of(new PriceAlert("ENCHANTED_COAL", false, 450, false),
				new PriceAlert("SIL_EX", true, 2_950_000, true), new PriceAlert("SIL_EX", true, 2_950_000, false));
		List<String> fired = alerts.check(list, bazaar(440, 600, 1));
		assertEquals(2, fired.size()); // coal below 450 instasell, Silex sell offer 3.0M >= 2.95M; Silex instasell 2.9M is not
		assertTrue(fired.get(1).contains("sell offer"));
		assertTrue(alerts.check(list, bazaar(440, 600, 2)).isEmpty());
	}

	@Test
	void unknownItemsAndNoPricesAreIgnored() {
		PriceAlerts alerts = new PriceAlerts();
		assertTrue(alerts.check(List.of(new PriceAlert("NOPE", true, 1, false)), bazaar(1, 1, 1)).isEmpty());
		assertTrue(alerts.check(List.of(new PriceAlert("ENCHANTED_COAL", true, 1, false)), new BazaarPrices()).isEmpty());
	}

	@Test
	void resolvesTypedNames() {
		assertEquals("ENCHANTED_COAL", PriceAlerts.resolve("enchanted coal"));
		assertEquals("ENCHANTED_COAL", PriceAlerts.resolve("ENCHANTED_COAL"));
		assertEquals("SIL_EX", PriceAlerts.resolve("silex"));
		assertEquals("SIL_EX", PriceAlerts.resolve("sil_ex"));
		assertEquals("CONCENTRATED_STONE", PriceAlerts.resolve("Concentrated Stone"));
		assertNull(PriceAlerts.resolve("diamond sword"));
		assertEquals("520", PriceAlerts.coins(520));
		assertEquals("2.95M", PriceAlerts.coins(2_950_000));
		assertEquals("12.5", PriceAlerts.coins(12.5));
	}

	@Test
	void historyKeepsRawQuotesNinetyDaysAndReadsOldFiles(@TempDir Path dir) throws Exception {
		Config cfg = new Config();
		PriceManager prices = new PriceManager();
		prices.config = () -> cfg;
		long now = System.currentTimeMillis();
		prices.bazaar.set(Map.of("ENCHANTED_COAL", new BazaarPrices.Quote(480, 640), "CONCENTRATED_STONE", new BazaarPrices.Quote(5000, 5500),
				"SIL_EX", new BazaarPrices.Quote(2_900_000, 3_000_000), "COAL", new BazaarPrices.Quote(2, 3)), now - 200_000);
		Path file = dir.resolve("price-history.json");
		// A file from 2.19.0: no quotes field.
		Files.writeString(file, "{\"samples\":[{\"at\":" + (now - 3_600_000) + ",\"prices\":{\"COAL\":3.0}}]}");
		PriceHistory h = new PriceHistory();
		h.load(file);
		assertEquals(1, h.samples().size());
		assertTrue(h.samples().peekFirst().quotes().isEmpty());
		assertFalse(h.maybeRecord(now, prices)); // 200 s old is stale for the normal rule
		assertTrue(h.maybeRecord(now, prices, 360_000)); // but fine with the slower off-area refresh
		PriceHistory.Sample s = h.samples().peekLast();
		assertEquals(3, s.quotes().size());
		assertEquals(480, s.quotes().get("ENCHANTED_COAL").sell(), 1e-9);
		assertFalse(s.quotes().containsKey("COAL"));
		IoThread.flush(5000);
		PriceHistory again = new PriceHistory();
		again.load(file);
		assertEquals(2, again.samples().size());
		assertEquals(3_000_000, again.samples().peekLast().quotes().get("SIL_EX").buy(), 1e-9);
		assertTrue(Files.readString(file).contains("\"prices\"")); // old readers still find their field
		assertEquals(90 * 48, PriceHistory.MAX_SAMPLES);
	}

	@Test
	void slowerRefreshOutsideTrackedAreas() {
		Config cfg = new Config();
		PriceManager prices = new PriceManager();
		prices.config = () -> cfg;
		assertEquals(20, prices.refreshSeconds(true));
		assertEquals(300, prices.refreshSeconds(false));
		cfg.priceRefreshSeconds = 600;
		assertEquals(600, prices.refreshSeconds(false));
	}

	// ---- 3.52.0 (E16): any item, Auction House lowest BIN ----

	@Test
	void auctionAlertsFireOnNewAuctionReadsOnly() {
		PriceAlerts alerts = new PriceAlerts();
		AuctionPrices ah = new AuctionPrices();
		List<PriceAlert> list = List.of(new PriceAlert("HYPERION", "Hyperion", true, false, 800_000_000, false));
		BazaarPrices b = bazaar(500, 510, 1);
		assertTrue(alerts.check(list, b, ah).isEmpty(), "no AH read yet");
		ah.set(Map.of("HYPERION", 850_000_000.0), 100);
		assertTrue(alerts.check(list, b, ah).isEmpty(), "above the line");
		ah.set(Map.of("HYPERION", 790_000_000.0), 200);
		List<String> out = alerts.check(list, b, ah);
		assertEquals(1, out.size());
		assertTrue(out.get(0).contains("Hyperion lowest BIN"), out.get(0));
		assertTrue(alerts.check(list, bazaar(500, 510, 2), ah).isEmpty(), "a Bazaar fetch does not re-check AH alerts");
		ah.set(Map.of("HYPERION", 780_000_000.0), 300);
		assertTrue(alerts.check(list, b, ah).isEmpty(), "fires once");
	}

	@Test
	void bazaarAlertsForAnyProduct() {
		PriceAlerts alerts = new PriceAlerts();
		BazaarPrices b = new BazaarPrices();
		b.set(Map.of("ENCHANTED_DIAMOND", new BazaarPrices.Quote(1500, 1600)), 1);
		List<String> out = alerts.check(List.of(new PriceAlert("ENCHANTED_DIAMOND", "", false, true, 1400, false)), b, new AuctionPrices());
		assertEquals(1, out.size());
		assertTrue(out.get(0).contains("Enchanted Diamond instasell"), out.get(0));
	}

	@Test
	void namesAndResolveAny() {
		Map<String, String> names = new java.util.LinkedHashMap<>();
		names.put("HYPERION", "Hyperion");
		names.put("ENCHANTED_DIAMOND", "Enchanted Diamond");
		names.put("ENCHANTED_DIAMOND_BLOCK", "Enchanted Diamond Block");
		names.put("ASPECT_OF_THE_END", "Aspect of the End");
		assertEquals("ENCHANTED_COAL", PriceAlerts.resolveAny("enchanted coal", names), "tracked forms first");
		assertEquals("HYPERION", PriceAlerts.resolveAny("hyperion", names));
		assertEquals("ENCHANTED_DIAMOND", PriceAlerts.resolveAny("Enchanted Diamond", names), "exact name beats prefix");
		assertEquals("ENCHANTED_DIAMOND_BLOCK", PriceAlerts.resolveAny("enchanted_diamond_block", names));
		assertEquals("ASPECT_OF_THE_END", PriceAlerts.resolveAny("aspect of the", names), "only one prefix match");
		assertNull(PriceAlerts.resolveAny("ench", names), "ambiguous prefix");
		assertNull(PriceAlerts.resolveAny("nothing like this", names));
		assertEquals("Enchanted Diamond", PriceAlerts.name("ENCHANTED_DIAMOND"));
		assertEquals("Pet Bal Legendary", PriceAlerts.name("PET:BAL:LEGENDARY"));
		assertEquals("Hyperion", PriceAlerts.name(new PriceAlert("HYPERION", "Hyperion", true, false, 1, false)));
		assertEquals("1.20B", PriceAlerts.coins(1_200_000_000));
	}

	@Test
	void fromTargetPicksDirectionAndMarket() {
		PriceAlert up = PriceAlerts.fromTarget("ENCHANTED_COAL", "Enchanted Coal", true, 500, 550);
		assertTrue(up.above);
		assertFalse(up.offer, "rising: instasell, for selling");
		assertFalse(up.ah);
		PriceAlert down = PriceAlerts.fromTarget("ENCHANTED_COAL", "Enchanted Coal", true, 500, 450);
		assertFalse(down.above);
		assertTrue(down.offer, "dropping: sell offer price, what you pay");
		PriceAlert bin = PriceAlerts.fromTarget("HYPERION", "Hyperion", false, 850e6, 800e6);
		assertTrue(bin.ah);
		assertFalse(bin.above);
		assertFalse(bin.offer);
		assertTrue(PriceAlerts.fromTarget("HYPERION", "Hyperion", false, -1, 800e6).above, "unknown price: above");
		assertNotEquals(new PriceAlert("X", "", true, true, 1, false).key(), new PriceAlert("X", "", false, true, 1, false).key());
	}

	@Test
	void oldConfigAlertsReadAsBazaar() {
		com.google.gson.Gson gson = new com.google.gson.Gson();
		PriceAlert a = gson.fromJson("{\"item\":\"SIL_EX\",\"above\":true,\"price\":2950000.0,\"offer\":true}", PriceAlert.class);
		assertFalse(a.ah);
		assertEquals("", a.name);
		assertEquals("Silex sell offer ≥ 2.95M", PriceAlerts.describe(a));
		assertFalse(PriceAlerts.anyAh(List.of(a)));
	}
}
