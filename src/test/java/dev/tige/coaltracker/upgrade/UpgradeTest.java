package dev.tige.coaltracker.upgrade;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.economy.NbtLite;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class UpgradeTest {
	private static JsonObject resource(String name) throws Exception {
		try (InputStream in = UpgradeTest.class.getResourceAsStream("/upgrade/" + name)) {
			return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static UpgradeMath.Baseline baseline(JsonObject b) {
		Map<String, Long> mix = new LinkedHashMap<>();
		JsonObject m = b.getAsJsonObject("blockMix");
		for (String k : m.keySet()) mix.put(k, m.get(k).getAsLong());
		return new UpgradeMath.Baseline(b.get("method").getAsString(), b.get("sessions").getAsInt(), 1, b.get("coinsPerHour").getAsDouble(),
				b.get("gemCoinShare").getAsDouble(), b.get("fortune").getAsDouble(), "test", b.get("speed").getAsDouble(), "test",
				b.get("pristine").getAsDouble(), "test", mix, false, b.get("blocks").getAsLong(), b.get("blockSeconds").getAsDouble());
	}

	@Test
	void goldenTicksAndCases() throws Exception {
		JsonObject g = resource("upgrade-golden.json");
		for (JsonElement e : g.getAsJsonArray("ticks")) {
			JsonObject t = e.getAsJsonObject();
			assertEquals(t.get("ticks").getAsInt(), UpgradeMath.ticks(t.get("strength").getAsDouble(), t.get("ore").getAsBoolean(), t.get("speed").getAsDouble()), t.toString());
		}
		for (JsonElement e : g.getAsJsonArray("cases")) {
			JsonObject c = e.getAsJsonObject();
			JsonObject cand = c.getAsJsonObject("candidate"), exp = c.getAsJsonObject("expected");
			UpgradeMath.Result r = UpgradeMath.evaluate(baseline(c.getAsJsonObject("baseline")), new UpgradeMath.Candidate(
					cand.get("fortune").getAsDouble(), cand.get("speed").getAsDouble(), cand.get("pristine").getAsDouble(), cand.get("cost").getAsDouble()));
			String name = c.get("name").getAsString();
			assertEquals(exp.get("fortuneFactor").getAsDouble(), r.fortuneFactor(), 1e-9, name);
			assertEquals(exp.get("speedFactor").getAsDouble(), r.speedFactor(), 1e-9, name);
			assertEquals(exp.get("pristineFactor").getAsDouble(), r.pristineFactor(), 1e-9, name);
			assertEquals(exp.get("coinsPerHourNew").getAsDouble(), r.coinsPerHourNew(), 1e-3, name);
			assertEquals(exp.get("gainPerHour").getAsDouble(), r.gainPerHour(), 1e-3, name);
			if (exp.get("paybackHours").isJsonNull()) assertTrue(Double.isNaN(r.paybackHours()), name);
			else assertEquals(exp.get("paybackHours").getAsDouble(), r.paybackHours(), 1e-6, name);
		}
	}

	@Test
	void instantCoalSaysSpeedAddsNothing() throws Exception {
		JsonObject c = resource("upgrade-golden.json").getAsJsonArray("cases").get(1).getAsJsonObject();
		UpgradeMath.Result r = UpgradeMath.evaluate(baseline(c.getAsJsonObject("baseline")), new UpgradeMath.Candidate(0, 500, 0, 0));
		assertTrue(r.notes().stream().anyMatch(n -> n.contains("crosses no breakpoint")));
	}

	@Test
	void breakpoints() {
		// A 3800-strength block (Topaz before 0.27.3) at 9000 speed: 13 ticks; 12 ticks needs 30*3800/12.5 = 9120 -> first speed above is 9121.
		assertEquals(9121, UpgradeMath.nextBreakpoint(3800, false, 9000));
		assertEquals(12, UpgradeMath.ticks(3800, false, 9121));
		assertEquals(13, UpgradeMath.ticks(3800, false, 9120));
		// At the 4-tick floor the next step is instant (30x, 60x for ores).
		assertEquals(114000, UpgradeMath.nextBreakpoint(3800, false, 30000));
		assertEquals(1800, UpgradeMath.nextBreakpoint(30, true, 1000));
		assertEquals(-1, UpgradeMath.nextBreakpoint(30, true, 8400));
		assertEquals(-1, UpgradeMath.ticks(30, true, Double.NaN));
	}

	@Test
	void blockStrengthTable() {
		assertEquals(30, BlockStrength.of("coal_ore").strength());
		assertTrue(BlockStrength.of("minecraft:coal_ore").ore());
		assertEquals(3500, BlockStrength.of("yellow_stained_glass_pane").strength());
		assertNull(BlockStrength.of("player_wall_head"));
		assertEquals("yellow_stained_glass", BlockStrength.blockOfGem("TOPAZ"));
	}

	@Test
	void specParsing() throws Exception {
		UpgradeSpec s = UpgradeSpec.parse("gems speed 400 pristine +1 item topaz_drill x2");
		assertEquals(MiningMethod.GEMSTONES, s.method());
		assertEquals(400, s.speed());
		assertEquals(1, s.pristine());
		assertEquals("TOPAZ_DRILL", s.item());
		assertEquals(2, s.count());
		UpgradeSpec c = UpgradeSpec.parse("coal fortune 60 cost 12.5m basefortune 1,900");
		assertEquals(12_500_000, c.cost());
		assertEquals(1900, c.baseFortune());
		assertEquals(-50, UpgradeSpec.parse("coal fortune -50").fortune());
		assertThrows(UpgradeSpec.ParseError.class, () -> UpgradeSpec.parse("mithril fortune 5"));
		assertThrows(UpgradeSpec.ParseError.class, () -> UpgradeSpec.parse("coal cost 5m"));
		assertThrows(UpgradeSpec.ParseError.class, () -> UpgradeSpec.parse("coal fortune lots"));
		assertThrows(UpgradeSpec.ParseError.class, () -> UpgradeSpec.parse("coal fortune"));
	}

	@Test
	void gearSamplerSkipsAbilityAndGaps() {
		GearSampler g = new GearSampler();
		Map<String, String> tab = new HashMap<>(Map.of("Mining Fortune", "2,000", "Mining Speed", "8000", "Pristine", "5"));
		g.sample(0, tab, false, "Divan's Drill");
		g.sample(1000, tab, false, "Divan's Drill");
		tab.put("Mining Speed", "32000");
		g.sample(2000, tab, true, "Divan's Drill"); // ability running: ignored
		tab.put("Mining Speed", "9000");
		g.sample(3000, tab, false, "Divan's Drill");
		g.sample(60_000, tab, false, "Divan's Drill"); // long gap: ignored
		assertEquals(2000, g.sampledMs());
		assertEquals(8500, g.avgSpeed(), 1e-9);
		assertEquals(2000, g.avgFortune(), 1e-9);
		JsonObject o = g.toJson(Map.of("coal_ore", 5L));
		assertEquals(1, o.get("gearVersion").getAsInt());
		assertEquals(5, o.getAsJsonObject("blockTypes").get("coal_ore").getAsLong());
		assertEquals("Divan's Drill", o.get("heldTool").getAsString());
		assertNull(new GearSampler().toJson(Map.of()));
	}

	private static SessionSummary session(String id, String method, long activeMs, double coins, JsonObject extra) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		o.addProperty("activeMs", activeMs);
		o.addProperty("coins", coins);
		o.addProperty("miningMethod", method);
		JsonObject mats = new JsonObject();
		JsonObject coal = new JsonObject();
		coal.addProperty("units", 1000);
		coal.addProperty("coins", method.equals("Coal") ? coins : 0);
		mats.add("COAL", coal);
		if (method.equals("Gemstones")) {
			JsonObject topaz = new JsonObject();
			topaz.addProperty("units", 500);
			topaz.addProperty("coins", coins * 0.8);
			mats.add("TOPAZ", topaz);
		}
		o.add("materials", mats);
		if (extra != null) for (String k : extra.keySet()) o.add(k, extra.get(k));
		return SessionSummary.fromJson(o);
	}

	@Test
	void baselineFromSessions() {
		JsonObject gearExtra = JsonParser.parseString("{\"blocksMined\":3600,\"gear\":{\"sampledMs\":3600000,\"avgMiningFortune\":1800,\"avgMiningSpeed\":8400,\"blockTypes\":{\"coal_ore\":3000,\"stone\":600}}}").getAsJsonObject();
		JsonObject fiestaOnly = JsonParser.parseString("{\"fiesta\":{\"intervals\":[{\"materials\":{\"COAL\":{\"unitsWithFortune\":100,\"fortuneSum\":150000}}}]}}").getAsJsonObject();
		List<SessionSummary> list = new ArrayList<>();
		list.add(session("20261121-1000", "Coal", 3_600_000, 4_000_000, gearExtra));
		list.add(session("20261121-0900", "Gemstones", 3_600_000, 9_000_000, null));
		list.add(session("20261120-1000", "Coal", 30_000, 99_000_000, null)); // under a minute: skipped
		UpgradeMath.Baseline b = UpgradeBaseline.build(MiningMethod.COAL, list, new UpgradeBaseline.Live(1000, 5000, 3));
		assertEquals(1, b.sessions());
		assertEquals(4_000_000, b.coinsPerHour(), 1e-6);
		assertEquals(1800, b.fortune(), 1e-9);
		assertEquals("average while mining", b.fortuneSource());
		assertEquals(8400, b.speed(), 1e-9);
		assertEquals(3, b.pristine(), 1e-9);
		assertEquals("tab list now", b.pristineSource());
		assertEquals(3600, b.blocks());
		assertEquals(3600, b.blockSeconds(), 1e-9);
		assertFalse(b.blockMixGuessed());
		assertEquals(3000L, b.blockMix().get("coal_ore"));

		// Fiesta fortune readings are used when there is no gear record; gem share and the guessed mix.
		List<SessionSummary> gems = List.of(session("20261121-0800", "Gemstones", 3_600_000, 10_000_000,
				JsonParser.parseString("{\"blocksMined\":1000,\"fiesta\":{\"intervals\":[{\"materials\":{\"TOPAZ\":{\"unitsWithFortune\":100,\"fortuneSum\":120000}}}]}}").getAsJsonObject()));
		UpgradeMath.Baseline g = UpgradeBaseline.build(MiningMethod.GEMSTONES, gems, UpgradeBaseline.Live.NONE);
		assertEquals(1200, g.fortune(), 1e-9);
		assertEquals("average at each drop", g.fortuneSource());
		assertEquals(0.8, g.gemCoinShare(), 1e-9);
		assertTrue(g.blockMixGuessed());
		assertEquals(1L, g.blockMix().get("yellow_stained_glass"));
		assertTrue(Double.isNaN(g.speed()));

		assertEquals(0, UpgradeBaseline.build(MiningMethod.COAL, List.of(session("x", "Coal", 3_600_000, 1, fiestaOnly)), UpgradeBaseline.Live.NONE).sessions() - 1);
	}

	@Test
	void auctionPageLowestBinPerItem() throws Exception {
		Map<String, Double> into = new HashMap<>();
		int pages;
		try (InputStream in = UpgradeTest.class.getResourceAsStream("/upgrade/auctions-page.json")) {
			pages = dev.tige.coaltracker.economy.AuctionPrices.parsePage(new String(in.readAllBytes(), StandardCharsets.UTF_8), into);
		}
		assertEquals(43, pages);
		assertEquals(1398999, into.get("VAMPIRE_MASK"), 1e-9); // the cheaper of two listings
		assertEquals(10_000_000, into.get("PET:ROCK:" + petTier(into)), 1e-9);
		assertFalse(into.values().contains(77040.0)); // not Buy It Now
	}

	private static String petTier(Map<String, Double> m) {
		for (String k : m.keySet()) if (k.startsWith("PET:ROCK:")) return k.substring(9);
		fail("no pet key in " + m.keySet());
		return null;
	}

	@Test
	void nbtGarbageIsNull() {
		assertNull(NbtLite.skyblockId("not base64!"));
		assertNull(NbtLite.skyblockId(""));
	}
}
