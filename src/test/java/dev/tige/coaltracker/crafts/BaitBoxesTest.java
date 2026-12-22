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

/** Bait Boxes (S27). Lore and recipes are the item list's own (NEU repo, 2026-12-22), prices are made up. */
class BaitBoxesTest {
	private static String item(String id, String name, String craftText, String lore, String recipes) {
		return "{\"itemid\":\"minecraft:paper\",\"displayname\":\"" + name + "\",\"damage\":0,\"nbttag\":\"{}\",\"lore\":[" + lore + "],"
				+ "\"internalname\":\"" + id + "\",\"crafttext\":\"" + craftText + "\"" + (recipes == null ? "" : ",\"recipes\":[" + recipes + "]") + "}";
	}

	private static String grid(String b1, String b2, String b3, String c1) {
		return "{\"type\":\"crafting\",\"A1\":\"\",\"A2\":\"\",\"A3\":\"\",\"B1\":\"" + b1 + "\",\"B2\":\"" + b2 + "\",\"B3\":\"" + b3
				+ "\",\"C1\":\"" + c1 + "\",\"C2\":\"\",\"C3\":\"\",\"count\":1}";
	}

	private static final String OPEN = "\"§8Consumable\",\"\",\"§7Open up this handy box to obtain";

	static ItemRepo repo() {
		return ItemRepo.parse(Map.of(
				"items/BOX_OF_FISHING_BAIT_WHALE.json", item("BOX_OF_FISHING_BAIT_WHALE", "§dBox of Whale Bait", "",
						OPEN + "\",\"§dWhale Bait §8x160§7.\",\"\",\"§d§lMYTHIC\"", grid("GLISTENING_SCALE:1", "ENCHANTED_RAW_FISH:1", "HYDRA_HEART:1", "")),
				"items/BOX_OF_FISHING_BAIT_ICE.json", item("BOX_OF_FISHING_BAIT_ICE", "§aBox of Ice Bait", "Requires: Ice IV",
						OPEN + " §aIce\",\"§aBait §8x160§7.\",\"\",\"§a§lUNCOMMON\"", grid("ENCHANTED_RAW_FISH:1", "ENCHANTED_ICE:1", "", "")),
				"items/BOX_OF_FISHING_BAIT_FISH.json", item("BOX_OF_FISHING_BAIT_FISH", "§aBox of Fish Bait", "Requires: Raw Salmon VII",
						OPEN + "\",\"§aFish Bait §8x160§7.\",\"\",\"§a§lUNCOMMON\"", grid("ENCHANTED_RAW_SALMON:1", "ENCHANTED_RAW_FISH:1", "", "ENCHANTED_RAW_FISH:1")),
				"items/WHALE_BAIT.json", item("WHALE_BAIT", "§dWhale Bait", "", "\"§d§lMYTHIC BAIT\"", null),
				"items/ICE_BAIT.json", item("ICE_BAIT", "§aIce Bait", "", "\"§a§lUNCOMMON BAIT\"", null),
				"items/FISH_BAIT.json", item("FISH_BAIT", "§aFish Bait", "", "\"§a§lUNCOMMON BAIT\"", null),
				"items/ENCHANTED_RAW_FISH.json", item("ENCHANTED_RAW_FISH", "§aEnchanted Raw Cod", "", "\"§a§lUNCOMMON\"", null)
		), "test");
	}

	private static final Map<String, CraftPrices.Quote> BZ = Map.of(
			"GLISTENING_SCALE", new CraftPrices.Quote(400_000, 480_000),
			"HYDRA_HEART", new CraftPrices.Quote(700_000, 790_000),
			"ENCHANTED_RAW_FISH", new CraftPrices.Quote(900, 1_000),
			"ENCHANTED_ICE", new CraftPrices.Quote(100, 240),
			"ENCHANTED_RAW_SALMON", new CraftPrices.Quote(1_700, 2_600),
			"WHALE_BAIT", new CraftPrices.Quote(8_000, 9_000),
			"ICE_BAIT", new CraftPrices.Quote(0.5, 1.5),
			"FISH_BAIT", new CraftPrices.Quote(4, 80),
			"BOX_OF_FISHING_BAIT_WHALE", new CraftPrices.Quote(1_180_000, 1_360_000));

	private static List<BaitBoxes.Box> boxes(CraftPrices.Buy buy, Map<String, Integer> tiers, Map<String, CraftPrices.Volume> vol, long minWeekly) {
		ItemRepo repo = repo();
		return BaitBoxes.of(repo, new CraftPrices(repo, BZ::get, id -> null, id -> null, t -> {
			CraftUnlock.Need n = CraftUnlock.parse(t);
			return CraftUnlock.state(n, n == null ? null : tiers.get(n.collection()));
		}, vol::get, new CraftPrices.Settings(buy, CraftPrices.Sell.INSTASELL, 1.25, true, true, minWeekly)));
	}

	private static BaitBoxes.Box find(List<BaitBoxes.Box> l, String bait) {
		return l.stream().filter(b -> b.bait().equals(bait)).findFirst().orElseThrow();
	}

	private static final Map<String, Integer> OPEN_TIERS = Map.of("Ice", 9, "Raw Salmon", 9);

	@Test
	void contentsFromLore() {
		assertEquals(new BaitBoxes.Contents("Whale Bait", 160), BaitBoxes.contents(List.of("§8Consumable", "", "§7Open up this handy box to obtain", "§dWhale Bait §8x160§7.")));
		// The bait's name wraps over two lore lines on the Ice box.
		assertEquals(new BaitBoxes.Contents("Ice Bait", 160), BaitBoxes.contents(List.of("§7Open up this handy box to obtain §aIce", "§aBait §8x160§7.")));
		assertNull(BaitBoxes.contents(List.of("§8Fishing Bait", "§8Consumes on Catch")));
	}

	@Test
	void craftAgainstBuyingTheBait() {
		List<BaitBoxes.Box> l = boxes(CraftPrices.Buy.BUY_ORDER, OPEN_TIERS, Map.of(), 0);
		assertEquals(List.of("Whale Bait", "Ice Bait", "Fish Bait"), l.stream().map(BaitBoxes.Box::bait).toList(), "best saving first");
		BaitBoxes.Box whale = find(l, "Whale Bait");
		assertEquals(400_000 + 900 + 700_000, whale.craft(), 1e-6);
		assertEquals(160 * 8_000, whale.buyBait(), 1e-6);
		assertEquals(1_180_000, whale.buyBox(), 1e-6);
		assertEquals(1_280_000 - 1_100_900, whale.saves(), 1e-6);
		assertEquals(3, whale.lines().size());
		BaitBoxes.Box fish = find(l, "Fish Bait");
		assertEquals(1_700 + 2 * 900, fish.craft(), 1e-6, "the grid lists Enchanted Raw Cod twice");
		assertEquals(640 - 3_500, fish.saves(), 1e-6, "buying is cheaper");
		assertEquals(1, BaitBoxes.craftWins(l));
		// Instant prices turn the Fish box around.
		assertEquals(160 * 80 - 4_600, find(boxes(CraftPrices.Buy.INSTABUY, OPEN_TIERS, Map.of(), 0), "Fish Bait").saves(), 1e-6);
	}

	@Test
	void lockedAndThinlyTradedAreNeverCalledCheaper() {
		// Raw Salmon VII not reached: locked, whatever the prices say. Ice never read: compared, marked unknown.
		List<BaitBoxes.Box> l = boxes(CraftPrices.Buy.INSTABUY, Map.of("Raw Salmon", 6), Map.of(), 0);
		assertEquals(CraftPrices.Unlock.LOCKED, find(l, "Fish Bait").unlock());
		assertTrue(Double.isNaN(find(l, "Fish Bait").saves()));
		assertEquals("Fish Bait", l.get(l.size() - 1).bait(), "no comparison goes last");
		assertEquals(CraftPrices.Unlock.UNKNOWN, find(l, "Ice Bait").unlock());
		assertFalse(Double.isNaN(find(l, "Ice Bait").saves()));
		// Whale Bait trading under the player's weekly minimum has no price, so there is nothing to compare.
		BaitBoxes.Box whale = find(boxes(CraftPrices.Buy.BUY_ORDER, OPEN_TIERS, Map.of("WHALE_BAIT", new CraftPrices.Volume(500, 9_000)), 1_000), "Whale Bait");
		assertTrue(Double.isNaN(whale.buyBait()));
		assertTrue(Double.isNaN(whale.saves()));
	}

	/** Runs on a real repo plus a saved public Bazaar response when -Dneu.dir and -Dcraft.prices are set (not in normal builds). */
	@Test
	void realRepo() throws Exception {
		String dir = System.getProperty("neu.dir"), pf = System.getProperty("craft.prices");
		Assumptions.assumeTrue(dir != null && !dir.isEmpty() && pf != null && !pf.isEmpty());
		ItemRepo repo = ItemRepo.fromFolder(Path.of(dir), "local");
		JsonObject products = JsonParser.parseString(Files.readString(Path.of(pf))).getAsJsonObject().getAsJsonObject("products");
		Map<String, CraftPrices.Quote> bz = new HashMap<>();
		Map<String, CraftPrices.Volume> vol = new HashMap<>();
		for (String id : products.keySet()) {
			JsonObject q = products.getAsJsonObject(id).getAsJsonObject("quick_status");
			bz.put(id, new CraftPrices.Quote(q.get("sellPrice").getAsDouble(), q.get("buyPrice").getAsDouble()));
			vol.put(id, new CraftPrices.Volume(q.get("sellMovingWeek").getAsLong(), q.get("buyMovingWeek").getAsLong()));
		}
		for (CraftPrices.Buy buy : CraftPrices.Buy.values()) {
			CraftPrices cp = new CraftPrices(repo, bz::get, id -> null, id -> null, null, vol::get,
					new CraftPrices.Settings(buy, CraftPrices.Sell.INSTASELL, 1.25, true, true, 1000));
			long t0 = System.nanoTime();
			List<BaitBoxes.Box> l = BaitBoxes.of(repo, cp);
			System.out.println(buy + ": crafting wins " + BaitBoxes.craftWins(l) + " of " + l.size() + " in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
			for (BaitBoxes.Box b : l) System.out.printf("  %-15s craft %,12.0f bait %,12.0f saves %,12.0f box %,12.0f%n", b.bait(), b.craft(), b.buyBait(), b.saves(), b.buyBox());
			assertEquals(12, l.size());
		}
	}
}
