package dev.tige.coaltracker.crafts;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.itemlist.ItemRepo;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CraftPricesTest {
	private static String item(String id, String name, String craftText, String recipes) {
		return "{\"itemid\":\"minecraft:coal\",\"displayname\":\"§a" + name + "\",\"damage\":0,\"nbttag\":\"{}\",\"lore\":[\"§a§lUNCOMMON\"],"
				+ "\"internalname\":\"" + id + "\",\"crafttext\":\"" + craftText + "\"" + (recipes == null ? "" : ",\"recipes\":[" + recipes + "]") + "}";
	}

	private static String grid(String a1, String a2, String a3, String b1, String b2, String b3, String c1, String c2, String c3, int count) {
		return "{\"type\":\"crafting\",\"A1\":\"" + a1 + "\",\"A2\":\"" + a2 + "\",\"A3\":\"" + a3 + "\",\"B1\":\"" + b1 + "\",\"B2\":\"" + b2 + "\",\"B3\":\"" + b3
				+ "\",\"C1\":\"" + c1 + "\",\"C2\":\"" + c2 + "\",\"C3\":\"" + c3 + "\",\"count\":" + count + "}";
	}

	static ItemRepo repo() {
		return ItemRepo.parse(Map.of(
				"items/COAL.json", item("COAL", "Coal", "", grid("", "", "", "", "COAL_BLOCK:1", "", "", "", "", 9)),
				"items/COAL_BLOCK.json", item("COAL_BLOCK", "Block of Coal", "",
						grid("COAL:1", "COAL:1", "COAL:1", "COAL:1", "COAL:1", "COAL:1", "COAL:1", "COAL:1", "COAL:1", 1)),
				"items/ENCHANTED_COAL.json", item("ENCHANTED_COAL", "Enchanted Coal", "Requires: Coal III",
						grid("", "COAL:32", "", "COAL:32", "COAL:32", "COAL:32", "", "COAL:32", "", 1)),
				"items/ENCHANTED_COAL_BLOCK.json", item("ENCHANTED_COAL_BLOCK", "Enchanted Block of Coal", "Requires: Coal IX",
						grid("ENCHANTED_COAL:32", "ENCHANTED_COAL:32", "ENCHANTED_COAL:32", "ENCHANTED_COAL:32", "ENCHANTED_COAL:32", "", "", "", "", 1)),
				"items/MINER_NPC.json", item("MINER_NPC", "Miner", "",
						"{\"type\":\"npc_shop\",\"cost\":[\"SKYBLOCK_COIN:1.5\"],\"result\":\"COAL:1\"}")
		), "test");
	}

	static final Map<String, CraftPrices.Quote> BZ = Map.of(
			"COAL", new CraftPrices.Quote(2.0, 2.2),
			"ENCHANTED_COAL", new CraftPrices.Quote(330, 350),
			"ENCHANTED_COAL_BLOCK", new CraftPrices.Quote(50_000, 52_000));
	static final Map<String, Double> NPC = Map.of("COAL", 2.0, "ENCHANTED_COAL", 320.0, "ENCHANTED_COAL_BLOCK", 1.0);

	static CraftPrices prices(boolean subCraft, boolean hideLocked, int coalTier) {
		return prices(subCraft, hideLocked, coalTier, Map.of(), 0);
	}

	static CraftPrices prices(boolean subCraft, boolean hideLocked, int coalTier, Map<String, CraftPrices.Volume> vol, long minWeekly) {
		return new CraftPrices(repo(), BZ::get, id -> null, NPC::get,
				t -> CraftUnlock.state(CraftUnlock.parse(t), coalTier < 0 ? null : coalTier), vol::get,
				new CraftPrices.Settings(CraftPrices.Buy.BUY_ORDER, CraftPrices.Sell.INSTASELL, 1.25, subCraft, hideLocked, minWeekly));
	}

	static final CraftPrices.Filter ALL = new CraftPrices.Filter(true, true, false, 0, false);

	static CraftPrices.Rank find(List<CraftPrices.Rank> l, String id, CraftPrices.Kind k) {
		return l.stream().filter(r -> r.id().equals(id) && r.kind() == k).findFirst().orElse(null);
	}

	@Test
	void cheaperToCraftOrBuyFromNpc() {
		CraftPrices cp = prices(true, true, 9);
		// Coal is cheapest from the Miner's shop (1.5) rather than the Bazaar buy order (2.0).
		assertEquals(1.5, cp.acquire("COAL").coins(), 1e-9);
		assertEquals(CraftPrices.Source.SHOP, cp.acquire("COAL").source());
		// Enchanted Coal: 160 coal at 1.5 = 240, cheaper than its buy order 330.
		assertEquals(240, cp.acquire("ENCHANTED_COAL").coins(), 1e-9);
		assertEquals(CraftPrices.Source.CRAFT, cp.acquire("ENCHANTED_COAL").source());
		List<CraftPrices.Rank> r = cp.rank(ALL);
		CraftPrices.Rank block = find(r, "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT);
		assertEquals(160 * 240, block.cost(), 1e-6);
		assertEquals(50_000 * 0.9875, block.value(), 1e-6);
		assertEquals(50_000 * 0.9875 - 38_400, block.profit(), 1e-6);
		assertEquals(CraftPrices.Source.CRAFT, block.lines().get(0).source());
		assertEquals(160, block.lines().get(0).amount(), 1e-9, "grid cells are added up");
		// Shop row: buy coal for 1.5, it sells best to the NPC at 2.
		CraftPrices.Rank shop = find(r, "COAL", CraftPrices.Kind.SHOP);
		assertEquals("Miner", shop.shopNpc());
		assertEquals(CraftPrices.Source.NPC, shop.sellSource());
		assertEquals(0.5, shop.profit(), 1e-9);
		// Best first.
		assertEquals("ENCHANTED_COAL_BLOCK", r.get(0).id());
	}

	@Test
	void buyOnlyWhenSubCraftIsOff() {
		CraftPrices cp = prices(false, true, 9);
		CraftPrices.Rank block = find(cp.rank(ALL), "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT);
		assertEquals(160 * 330, block.cost(), 1e-6);
		assertTrue(block.profit() < 0);
	}

	@Test
	void lockedAndUnknownRecipes() {
		// Coal VII: the block needs IX, Enchanted Coal needs III.
		List<CraftPrices.Rank> r = prices(true, true, 7).rank(ALL);
		assertNull(find(r, "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT));
		assertNotNull(find(r, "ENCHANTED_COAL", CraftPrices.Kind.CRAFT));
		// Shown when the switch is off.
		assertNotNull(find(prices(true, false, 7).rank(ALL), "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT));
		// Collection never read: shown with "?" unless hidden too.
		CraftPrices unknown = prices(true, true, -1);
		assertEquals(CraftPrices.Unlock.UNKNOWN, find(unknown.rank(ALL), "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT).unlock());
		assertNull(find(unknown.rank(new CraftPrices.Filter(true, true, false, 0, true)), "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT));
	}

	@Test
	void volumeAndKindFilters() {
		Map<String, CraftPrices.Volume> v = Map.of("ENCHANTED_COAL_BLOCK", new CraftPrices.Volume(500, 90_000), "ENCHANTED_COAL", new CraftPrices.Volume(5_000_000, 4_000_000));
		CraftPrices cp = prices(true, true, 9, v, 1000);
		List<CraftPrices.Rank> r = cp.rank(new CraftPrices.Filter(true, true, false, 1000, false));
		assertNull(find(r, "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT), "500 instasold a week is under 1,000");
		assertNotNull(find(r, "ENCHANTED_COAL", CraftPrices.Kind.CRAFT));
		assertEquals(5_000_000, cp.weekly(find(r, "ENCHANTED_COAL", CraftPrices.Kind.CRAFT).volume()));
		// Ingredients too: Enchanted Coal that barely trades is not bought, so the block is made from coal instead.
		CraftPrices thin = prices(false, true, 9, Map.of("ENCHANTED_COAL", new CraftPrices.Volume(10, 10)), 1000);
		assertTrue(Double.isNaN(thin.buyUnit("ENCHANTED_COAL")));
		assertTrue(Double.isNaN(thin.acquire("ENCHANTED_COAL").coins()), "sub-crafting off: no way to get it");
		// Crafting only drops the shop row; shops only drops the crafts.
		assertNull(find(cp.rank(new CraftPrices.Filter(true, false, false, 0, false)), "COAL", CraftPrices.Kind.SHOP));
		assertTrue(cp.rank(new CraftPrices.Filter(false, true, false, 0, false)).stream().allMatch(k -> k.kind() == CraftPrices.Kind.SHOP));
	}

	@Test
	void fromStockComparesWithSellingTheIngredients() {
		CraftPrices cp = prices(true, true, 9);
		Map<String, Long> stock = Map.of("COAL", 20_000L, "ENCHANTED_COAL", 200L);
		List<CraftPrices.Rank> r = cp.fromStock(stock, ALL);
		CraftPrices.Rank ec = find(r, "ENCHANTED_COAL", CraftPrices.Kind.CRAFT);
		assertEquals(125, ec.stockCrafts());
		// Coal sells best to the NPC at 2: 160 x 2 = 320 given up for 330 x 0.9875.
		assertEquals(320, ec.cost(), 1e-9);
		assertEquals(330 * 0.9875 - 320, ec.profit(), 1e-9);
		CraftPrices.Rank block = find(r, "ENCHANTED_COAL_BLOCK", CraftPrices.Kind.CRAFT);
		assertEquals(1, block.stockCrafts());
		assertNull(find(r, "COAL", CraftPrices.Kind.SHOP), "coin-only shop trades are not limited by stock and not listed");
		assertTrue(cp.fromStock(Map.of(), ALL).isEmpty());
	}

	@Test
	void auctionFeesAndUnlockText() {
		assertEquals(500_000 * 0.99, CraftPrices.afterAuctionFees(500_000), 1e-6);
		assertEquals(5_000_000 * 0.98, CraftPrices.afterAuctionFees(5_000_000), 1e-6);
		assertEquals(50_000_000 * 0.97, CraftPrices.afterAuctionFees(50_000_000), 1e-6);
		assertEquals(200_000_000 * 0.965, CraftPrices.afterAuctionFees(200_000_000), 1e-6);
		assertEquals(new CraftUnlock.Need("Coal", 3), CraftUnlock.parse("Requires: Coal III"));
		assertEquals(new CraftUnlock.Need("Mithril", 3), CraftUnlock.parse("Requires Mithril III"));
		assertEquals(new CraftUnlock.Need("Iron Ingot", 9), CraftUnlock.parse("§cRequires: Iron Ingot IX"));
		assertEquals(14, CraftUnlock.roman("XIV"));
		assertNull(CraftUnlock.parse(""));
		assertNull(CraftUnlock.parse("Talk to the Blacksmith"));
		assertEquals(CraftPrices.Unlock.OPEN, CraftUnlock.state(null, null));
	}

	/** Runs on a real repo plus a real Bazaar cache when -Dneu.dir and -Dcraft.prices are set (not in normal builds). */
	@Test
	void realRepo() throws Exception {
		String dir = System.getProperty("neu.dir"), pf = System.getProperty("craft.prices");
		Assumptions.assumeTrue(dir != null && !dir.isEmpty() && pf != null && !pf.isEmpty());
		ItemRepo repo = ItemRepo.fromFolder(Path.of(dir), "local");
		// The raw public Bazaar response (products -> quick_status).
		JsonObject products = JsonParser.parseString(Files.readString(Path.of(pf))).getAsJsonObject().getAsJsonObject("products");
		Map<String, CraftPrices.Quote> bz = new HashMap<>();
		Map<String, CraftPrices.Volume> vol = new HashMap<>();
		for (String id : products.keySet()) {
			JsonObject q = products.getAsJsonObject(id).getAsJsonObject("quick_status");
			bz.put(id, new CraftPrices.Quote(q.get("sellPrice").getAsDouble(), q.get("buyPrice").getAsDouble()));
			vol.put(id, new CraftPrices.Volume(q.get("sellMovingWeek").getAsLong(), q.get("buyMovingWeek").getAsLong()));
		}
		long t0 = System.nanoTime();
		CraftPrices cp = new CraftPrices(repo, bz::get, id -> null, id -> null, null, vol::get,
				new CraftPrices.Settings(CraftPrices.Buy.BUY_ORDER, CraftPrices.Sell.INSTASELL, 1.25, true, true, 1000));
		List<CraftPrices.Rank> r = cp.rank(new CraftPrices.Filter(true, true, true, 1000, false));
		System.out.println("ranked " + r.size() + " in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
		for (int i = 0; i < Math.min(15, r.size()); i++) {
			CraftPrices.Rank k = r.get(i);
			System.out.printf("%-40s %-5s cost %,.0f value %,.0f profit %,.0f wk %d%n", k.name(), k.kind(), k.cost(), k.value(), k.profit(), cp.weekly(k.volume()));
			for (CraftPrices.Line l : k.lines()) System.out.printf("      %,.0fx %s %s %,.0f%n", l.amount(), l.name(), l.source(), l.coins());
		}
		assertFalse(r.isEmpty());
	}
}
