package dev.tige.coaltracker.forge;

import dev.tige.coaltracker.dailies.DailyText;
import dev.tige.coaltracker.itemlist.ItemRepo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ForgeTest {
	private static String item(String id, String name, String recipes) {
		return "{\"itemid\":\"minecraft:diamond\",\"displayname\":\"§9" + name + "\",\"damage\":0,\"nbttag\":\"{}\",\"lore\":[\"§9§lRARE\"],"
				+ "\"internalname\":\"" + id + "\"" + (recipes == null ? "" : ",\"recipes\":[" + recipes + "]") + "}";
	}

	static ItemRepo repo() {
		return ItemRepo.parse(Map.of(
				"items/REFINED_DIAMOND.json", item("REFINED_DIAMOND", "Refined Diamond",
						"{\"type\":\"forge\",\"inputs\":[\"ENCHANTED_DIAMOND_BLOCK:2\"],\"count\":1,\"duration\":28800}"),
				"items/ENCHANTED_DIAMOND_BLOCK.json", item("ENCHANTED_DIAMOND_BLOCK", "Enchanted Diamond Block", null),
				"items/GEMSTONE_MIXTURE.json", item("GEMSTONE_MIXTURE", "Gemstone Mixture",
						"{\"type\":\"forge\",\"inputs\":[\"FINE_RUBY_GEM:4\",\"SKYBLOCK_COIN:50000\"],\"count\":1,\"duration\":14400}"),
				"items/FINE_RUBY_GEM.json", item("FINE_RUBY_GEM", "Fine Ruby Gemstone", null),
				"items/DIVAN_DRILL.json", item("DIVAN_DRILL", "Divan's Drill",
						"{\"type\":\"forge\",\"inputs\":[\"ENCHANTED_DIAMOND_BLOCK:1\",\"MYSTERY_PART:1\"],\"count\":1,\"duration\":3600}")
		), "test");
	}

	static final Map<String, ForgePrices.Quote> BZ = Map.of(
			"ENCHANTED_DIAMOND_BLOCK", new ForgePrices.Quote(100_000, 110_000),
			"REFINED_DIAMOND", new ForgePrices.Quote(250_000, 270_000),
			"FINE_RUBY_GEM", new ForgePrices.Quote(10_000, 12_000));

	static ForgePrices prices(ForgePrices.Buy buy, ForgePrices.Sell sell) {
		return new ForgePrices(repo(), BZ::get, id -> Map.of("GEMSTONE_MIXTURE", 300_000.0, "DIVAN_DRILL", 9e6).get(id),
				id -> null, buy, sell, 30);
	}

	@Test
	void pricesRecipes() {
		ForgePrices fp = prices(ForgePrices.Buy.BUY_ORDER, ForgePrices.Sell.INSTASELL);
		assertEquals("REFINED_DIAMOND", fp.idOf("Refined Diamond"));
		assertEquals("REFINED_DIAMOND", fp.idOf(" refined diamond x1"));
		assertNull(fp.idOf("Enchanted Diamond Block"), "only forgeable items are matched");
		assertEquals("Perfect Jasper Gemstone", ForgePrices.clean("\ue00d Perfect Jasper Gemstone"));
		// Buy order = Bazaar sell price: 2 x 100k.
		assertEquals(200_000, fp.cost("REFINED_DIAMOND").coins(), 0.01);
		assertTrue(fp.cost("REFINED_DIAMOND").complete());
		assertEquals(250_000, fp.value("REFINED_DIAMOND"), 0.01);
		// 8 h minus Quick Forge 30 % = 5.6 h.
		assertEquals(Math.round(28_800_000 * 0.7), fp.durationMs("REFINED_DIAMOND"));
		// Coins count as they are; output from the Auction House.
		assertEquals(4 * 10_000 + 50_000, fp.cost("GEMSTONE_MIXTURE").coins(), 0.01);
		assertEquals(ForgePrices.Source.AUCTION, fp.sellSource("GEMSTONE_MIXTURE"));
		// An input without any price makes the cost incomplete.
		assertFalse(fp.cost("DIVAN_DRILL").complete());

		ForgePrices insta = prices(ForgePrices.Buy.INSTABUY, ForgePrices.Sell.SELL_OFFER);
		assertEquals(220_000, insta.cost("REFINED_DIAMOND").coins(), 0.01);
		assertEquals(270_000, insta.value("REFINED_DIAMOND"), 0.01);
	}

	@Test
	void ranking() {
		ForgePrices fp = prices(ForgePrices.Buy.BUY_ORDER, ForgePrices.Sell.INSTASELL);
		List<ForgePrices.Rank> r = fp.rank(false, false);
		assertEquals(3, r.size());
		// Drill: (9m - 100k) / 0.7 h is far ahead.
		assertEquals("DIVAN_DRILL", r.get(0).id());
		for (int i = 1; i < r.size(); i++) assertTrue(r.get(i - 1).perHour() >= r.get(i).perHour());
		List<ForgePrices.Rank> bz = fp.rank(true, false);
		assertEquals(1, bz.size());
		assertEquals("REFINED_DIAMOND", bz.get(0).id());
		assertEquals(2, fp.rank(false, true).size());
	}

	private static List<DailyText.ForgeSlot> tab(String... lines) {
		List<String> l = new java.util.ArrayList<>(List.of("Forges:"));
		l.addAll(List.of(lines));
		return DailyText.forge(l);
	}

	@Test
	void ledgerFollowsSlots() {
		ForgePrices fp = prices(ForgePrices.Buy.BUY_ORDER, ForgePrices.Sell.INSTASELL);
		ForgeBook b = new ForgeBook();
		long t = 1_800_000_000_000L;
		assertTrue(b.onSlots("p", tab("1) EMPTY", "2) EMPTY"), t, fp).isEmpty());
		// Slot 1 started: cost priced now.
		long h = 3_600_000L;
		b.onSlots("p", tab("1) Refined Diamond: 5h 36m", "2) EMPTY"), t + 2000, fp);
		ForgeBook.Live l = b.live("p").get(0);
		assertTrue(l.startSeen);
		assertEquals(200_000, l.cost, 0.01);
		assertEquals(t + 2000, l.startedAt);
		// Ready, then collected later.
		b.onSlots("p", tab("1) Refined Diamond: Ready!", "2) EMPTY"), t + 6 * h, fp);
		List<ForgeBook.Entry> done = b.onSlots("p", tab("1) EMPTY", "2) EMPTY"), t + 9 * h, fp);
		assertEquals(1, done.size());
		ForgeBook.Entry e = done.get(0);
		assertEquals(50_000, e.profit(), 0.01);
		// Ready time is the end estimate from the timer (5h 36m after the start), not the collect time.
		assertEquals(t + 2000 + 5 * h + 36 * 60_000L, e.readyAt());
		assertEquals(50_000 / (e.durationMs() / (double) h), e.perHour(), 0.01);
		assertTrue(b.live("p").isEmpty());

		// A slot already busy when first seen: start estimated from the recipe time.
		ForgeBook c = new ForgeBook();
		c.onSlots("p", tab("1) Refined Diamond: 2h"), t, fp);
		ForgeBook.Live x = c.live("p").get(0);
		assertFalse(x.startSeen);
		assertEquals(t - (fp.durationMs("REFINED_DIAMOND") - 2 * h), x.startedAt);
		// Collected and restarted between two readings: one entry, a new live slot.
		List<ForgeBook.Entry> d2 = c.onSlots("p", tab("1) Gemstone Mixture: 2h 48m"), t + 3 * h, fp);
		assertEquals(1, d2.size());
		assertEquals("Gemstone Mixture", c.live("p").get(0).item);
		assertFalse(c.live("p").get(0).startSeen);
	}

	@Test
	void saveRoundTripAndTotals() {
		ForgePrices fp = prices(ForgePrices.Buy.BUY_ORDER, ForgePrices.Sell.INSTASELL);
		ForgeBook b = new ForgeBook();
		long t = 1_800_000_000_000L;
		b.onSlots("p", tab("1) EMPTY"), t, fp);
		b.onSlots("p", tab("1) Refined Diamond: 5h"), t + 1000, fp);
		b.onSlots("p", tab("1) EMPTY"), t + 6 * 3_600_000L, fp);
		b.onSlots("p", tab("1) Gemstone Mixture: 2h"), t + 7 * 3_600_000L, fp);
		String json = b.toJson();
		ForgeBook c = new ForgeBook();
		c.load(json);
		assertEquals(json, c.toJson());
		assertEquals(1, c.history("p").size());
		assertEquals(1, c.live("p").size());
		ForgeBook.Totals all = ForgeBook.totals(c.history("p"), 0);
		assertEquals(1, all.forges());
		assertEquals(50_000, all.profit(), 0.01);
		assertTrue(c.remove("p", c.history("p").get(0).collectedAt(), 1));
		assertTrue(c.history("p").isEmpty());
	}

	@Test
	void quickForgeLore() {
		// capture-20261123-164226, HotM "Quick Forge": "Decreases the time it takes to forge" / "by 30%."
		assertEquals(30, Forge.quickForge("Level 20  Decreases the time it takes to forge by 30%.  ENABLED ", false), 0.001);
		assertEquals(0, Forge.quickForge("Decreases the time it takes to forge by 30%.", true), 0.001);
		assertTrue(Double.isNaN(Forge.quickForge("Level 20", false)));
	}
}
