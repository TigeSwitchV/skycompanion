package dev.tige.coaltracker.analytics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MineNowTest {
	/** A saved mining session: minutes active, then material key, units, coins (repeated). */
	private static SessionSummary s(String id, String area, long minutes, double expenses, Object... mats) {
		StringBuilder m = new StringBuilder();
		for (int i = 0; i < mats.length; i += 3) {
			if (m.length() > 0) m.append(',');
			m.append('"').append(mats[i]).append("\":{\"units\":").append(mats[i + 1]).append(",\"coins\":").append(mats[i + 2]).append('}');
		}
		String json = "{\"id\":\"" + id + "\",\"activity\":\"mining\",\"startedAt\":\"2026-11-20T10:00:00Z\",\"endedAt\":\"2026-11-20T12:00:00Z\","
				+ "\"activeMs\":" + minutes * 60_000 + ",\"coins\":0,\"expenses\":" + expenses + ","
				+ (area == null ? "" : "\"primaryArea\":\"" + area + "\",") + "\"materials\":{" + m + "}}";
		return SessionSummary.fromJson(JsonParser.parseString(json).getAsJsonObject());
	}

	private static ToDoubleFunction<Material> prices(Map<String, Double> p) {
		return mat -> p.getOrDefault(mat.key, 0.0);
	}

	private static final MineNow.Settings TEN = new MineNow.Settings(10, 10 * 60_000L, MineNow.GroupBy.MATERIAL);

	@Test
	void ranksByTodaysPricesNotOldOnes() {
		// Coal paid more when mined, but Ruby is worth far more today.
		List<SessionSummary> list = List.of(
				s("a", "Crystal Hollows", 60, 0, "COAL", 1_000_000, 4_000_000.0, "HARD_STONE", 100_000, 100_000.0),
				s("b", "Crystal Hollows", 60, 0, "RUBY", 10_000, 2_000_000.0, "HARD_STONE", 50_000, 50_000.0));
		var rank = MineNow.rank(list, prices(Map.of("COAL", 3.0, "RUBY", 500.0, "HARD_STONE", 1.0)), TEN);
		assertEquals(2, rank.size());
		assertEquals("RUBY", rank.get(0).key());
		assertEquals("Ruby", rank.get(0).label());
		assertEquals(10_000 * 500 + 50_000, rank.get(0).todayPerHour(), 1e-6);
		assertEquals(2_050_000, rank.get(0).thenPerHour(), 1e-6);
		assertEquals(3_000_000 + 100_000, rank.get(1).todayPerHour(), 1e-6);
		assertEquals("Crystal Hollows", rank.get(0).island());
		assertEquals("RUBY", rank.get(0).parts().get(0).material().key);
	}

	@Test
	void hardStoneIsOnlyTheMainMaterialWhenAlone() {
		SessionSummary gems = s("a", null, 30, 0, "HARD_STONE", 500_000, 500_000.0, "AMBER", 100, 10_000.0);
		assertEquals("AMBER", MineNow.groupKey(gems, MineNow.GroupBy.MATERIAL));
		SessionSummary stone = s("b", null, 30, 0, "HARD_STONE", 500_000, 500_000.0);
		assertEquals("HARD_STONE", MineNow.groupKey(stone, MineNow.GroupBy.MATERIAL));
	}

	@Test
	void usesOnlyTheNewestSessionsOfEachAndSkipsShortOnes() {
		List<SessionSummary> list = new ArrayList<>();
		// Newest first: five coal sessions at 2/unit-hour, then an older very good one that must not count.
		for (int i = 0; i < 5; i++) list.add(s("n" + i, null, 60, 0, "COAL", 100, 100.0));
		list.add(s("old", null, 60, 0, "COAL", 1_000_000, 1_000_000.0));
		list.add(0, s("short", null, 5, 0, "COAL", 9_999_999, 1.0));
		var rank = MineNow.rank(list, prices(Map.of("COAL", 2.0)), new MineNow.Settings(5, 10 * 60_000L, MineNow.GroupBy.MATERIAL));
		assertEquals(1, rank.size());
		assertEquals(5, rank.get(0).sessions());
		assertEquals(200, rank.get(0).todayPerHour(), 1e-6);
		assertEquals(1.0, rank.get(0).change(), 1e-9);
	}

	@Test
	void expensesAndOtherDropsCountAndUnpricedKeepOldValue() {
		JsonObject raw = s("a", null, 60, 1_000, "MITHRIL", 1_000, 5_000.0).raw().deepCopy();
		raw.add("otherDrops", JsonParser.parseString("{\"Goblin Egg\":{\"count\":2,\"coins\":3000}}"));
		SessionSummary withOther = SessionSummary.fromJson(raw);
		var rank = MineNow.rank(List.of(withOther), prices(Map.of()), TEN);
		var e = rank.get(0);
		assertTrue(e.unpriced());
		assertEquals(5_000 + 3_000 - 1_000, e.todayPerHour(), 1e-6);
		assertEquals(3_000, e.otherPerHour(), 1e-6);
		assertEquals(1_000, e.expensesPerHour(), 1e-6);
	}

	@Test
	void methodGroupingLeavesOutMixedAndOtherActivities() {
		SessionSummary mixed = s("m", null, 60, 0, "COAL", 1000, 1000.0, "RUBY", 10, 1000.0);
		SessionSummary gems = s("g", null, 60, 0, "RUBY", 10, 1000.0, "AMBER", 10, 500.0);
		JsonObject fishRaw = s("f", null, 60, 0, "COAL", 10, 10.0).raw().deepCopy();
		fishRaw.addProperty("activity", "fishing");
		var rank = MineNow.rank(List.of(mixed, gems, SessionSummary.fromJson(fishRaw)), prices(Map.of("RUBY", 100.0, "AMBER", 50.0)),
				new MineNow.Settings(10, 60_000L, MineNow.GroupBy.METHOD));
		assertEquals(1, rank.size());
		assertEquals("GEMSTONES", rank.get(0).key());
		assertEquals("Gemstones", rank.get(0).label());
		assertFalse(rank.get(0).unpriced());
		assertEquals(1_500, rank.get(0).todayPerHour(), 1e-6);
	}

	@Test
	void fishingItemsNeverBecomeTheMainMaterial() {
		long[] units = new long[MaterialRegistry.size()];
		double[] coins = new double[MaterialRegistry.size()];
		units[MaterialRegistry.byKey("RAW_COD").index] = 100;
		coins[MaterialRegistry.byKey("RAW_COD").index] = 1e9;
		units[MaterialRegistry.byKey("COAL").index] = 1;
		assertEquals("COAL", MineNow.mainMaterial(coins, units).key);
	}

	@Test
	void fiestaSessionsAreCountedButChangeNoNumber() {
		List<SessionSummary> list = List.of(s("a", null, 60, 0, "COAL", 100, 100.0), s("b", null, 60, 0, "COAL", 200, 200.0));
		var plain = MineNow.rank(list, prices(Map.of("COAL", 2.0)), TEN).get(0);
		var marked = MineNow.rank(list, prices(Map.of("COAL", 2.0)), TEN, x -> x.id().equals("b")).get(0);
		assertEquals(0, plain.fiesta());
		assertEquals(1, marked.fiesta());
		assertEquals(plain.todayPerHour(), marked.todayPerHour(), 0);
	}
}
