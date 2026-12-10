package dev.tige.coaltracker.analytics;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Idea AC2: the "where does this number come from" lines. */
class NumberSourceTest {
	private static final Material COAL = MaterialRegistry.byKey("COAL"), STONE = MaterialRegistry.byKey("HARD_STONE");
	private static final long NOW = 1_800_000_000_000L;

	@AfterEach
	void tearDown() {
		OddSessions.setFlagged(Map.of());
		OddSessions.setFine(Set.of());
	}

	private static Stats stats() {
		Stats s = new Stats();
		s.units[COAL.index] = 10_000;
		s.bySource[COAL.index][Events.Source.SACKS.ordinal()] = 6_000;
		s.bySource[COAL.index][Events.Source.INVENTORY.ordinal()] = 4_000;
		s.units[STONE.index] = 2_000;
		s.bySource[STONE.index][Events.Source.MATERIAL_STASH.ordinal()] = 2_000;
		s.coinsByMaterial[COAL.index] = 25_000;
		s.coinsByMaterial[STONE.index] = 2_000;
		s.coins = 27_000;
		s.activeMs = 3_600_000;
		return s;
	}

	private static String plain(List<String> lines) {
		return String.join("\n", lines).replaceAll("§.", "");
	}

	@Test
	void coinsExplainScopePricesUnitsAndTopItems() {
		NumberSource.Prices prices = m -> m == COAL ? new PriceManager.Valuation(2.4, "Enchanted Coal", PriceMode.INSTASELL)
				: new PriceManager.Valuation(1, "NPC", PriceMode.NPC);
		List<String> lines = NumberSource.coins(stats(), "Mining: the session running now.", true, prices, NOW - 120_000, 300, NOW);
		String text = plain(lines);
		assertEquals(NumberSource.HEAD, lines.get(0));
		assertTrue(text.contains("Mining: the session running now."));
		assertTrue(text.contains("Per hour = coins ÷ active time (1:00:00)"), text);
		assertTrue(text.contains("never revalued"));
		assertTrue(text.contains("Today's prices: Bazaar, loaded 2 min ago"), text);
		assertTrue(text.contains("Items counted: 12.0k (inventory 4.0k, sacks 6.0k, stash 2.0k)"), text);
		assertTrue(text.contains("Unresolved: 300 stash items, not counted yet"));
		// Coal earned 2.50 each and is worth 2.40 today; the biggest earner comes first.
		int coal = text.indexOf("Coal 25.0k · 2.50 → 2.40 (Instasell, Enchanted Coal)"), stone = text.indexOf("Hard Stone 2.0k · 1.00 → 1.00 (NPC)");
		assertTrue(coal > 0 && stone > coal, text);
	}

	@Test
	void totalsSkipPerHourAndShowMissingPrices() {
		String text = plain(NumberSource.coins(stats(), "", false, null, 0, 0, NOW));
		assertFalse(text.contains("Per hour"));
		assertFalse(text.contains("Unresolved"));
		assertTrue(text.contains("Bazaar prices not loaded yet: NPC prices used"));
		assertTrue(text.contains("Coal 25.0k · 2.50"));
		assertFalse(text.contains("→"));
	}

	@Test
	void stalePricesAreYellow() {
		assertTrue(NumberSource.priceAge(NOW - 2 * 3_600_000, NOW).contains("§e2 h"));
		assertTrue(NumberSource.priceAge(NOW - 30_000, NOW).contains("§f30 s"));
	}

	@Test
	void topItemsStopAtFive() {
		Stats s = new Stats();
		for (int i = 0; i < Math.min(8, MaterialRegistry.size()); i++) s.coinsByMaterial[i] = 100 + i;
		assertEquals(Math.min(NumberSource.TOP_ITEMS, MaterialRegistry.size()), NumberSource.top(s).size());
		assertEquals(MaterialRegistry.ALL[Math.min(8, MaterialRegistry.size()) - 1], NumberSource.top(s).get(0));
	}

	@Test
	void rulesNameMethodAndItem() {
		assertEquals("Sell offer, Enchanted Coal", NumberSource.rule(new PriceManager.Valuation(3, "Enchanted Coal", PriceMode.SELL_OFFER)));
		assertEquals("NPC", NumberSource.rule(new PriceManager.Valuation(2, "NPC", PriceMode.INSTASELL)));
		assertEquals("no price", NumberSource.rule(null));
	}

	@Test
	void averagesSayWhatIsBehindThemAndLeftOut() {
		String text = plain(NumberSource.average("Coins/hr of your last 10 sessions.", 2, 7_200_000, 1, 3, "under 10 seconds"));
		assertTrue(text.contains("Based on 2 sessions, 2:00:00 active"), text);
		assertTrue(text.contains("Fewer than 3 sessions"));
		assertTrue(text.contains("Left out: 1 odd session (mark fine on History)"));
		assertTrue(text.contains("Left out: 3 under 10 seconds"));
		assertFalse(plain(NumberSource.average("", 5, 1, 0, 0, null)).contains("Left out"));
	}

	@Test
	void savedSessionsKeepTheirPricesAndShowOddFlag() {
		String json = "{\"id\":\"s1\",\"startedAt\":\"2026-11-14T10:00:00Z\",\"endedAt\":\"2026-11-14T11:00:00Z\",\"activeMs\":3600000,"
				+ "\"coins\":5000,\"expenses\":100,\"priceMode\":\"SELL_OFFER\",\"materials\":{\"COAL\":{\"units\":2000,\"coins\":5000}}}";
		SessionSummary s = SessionSummary.fromJson(JsonParser.parseString(json).getAsJsonObject());
		String text = plain(NumberSource.session(s, true));
		assertTrue(text.contains("(sell offer)"), text);
		assertTrue(text.contains("Coal 5.0k · 2.50"), text);
		assertTrue(text.contains("Expenses you entered: 100"));
		assertTrue(text.contains("Odd session"));
		assertFalse(plain(NumberSource.session(s, false)).contains("Odd session"));
	}

	@Test
	void longTextWrapsToTooltipWidth() {
		List<String> out = new java.util.ArrayList<>();
		NumberSource.wrap(out, "§7", "word ".repeat(60).trim());
		assertTrue(out.size() > 1);
		for (String l : out) assertTrue(NumberSource.visibleLength(l) <= NumberSource.WIDTH, l);
		assertEquals(3, NumberSource.visibleLength("§6abc"));
	}
}
