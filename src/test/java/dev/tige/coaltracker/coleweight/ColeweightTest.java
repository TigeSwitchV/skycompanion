package dev.tige.coaltracker.coleweight;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ColeweightTest {
	static final long H = 3_600_000L;
	/** The list form the Coleweight mod reads from ninjune.dev/api/cwinfo?new=true. */
	static final String NEW_FORM = """
			[{"category":"experience","cost":1000000,"nameStringed":"mining exp"},
			 {"category":"powder","cost":60000,"nameStringed":"mithril powder"},
			 {"category":"powder","cost":30000,"nameStringed":"gemstone powder"},
			 {"category":"collection","cost":100000,"nameStringed":"coal"},
			 {"category":"collection","cost":400000,"nameStringed":"hardstone"},
			 {"category":"collection","cost":5000,"nameStringed":"gemstone"},
			 {"category":"collection","cost":200000,"nameStringed":"netherrack"},
			 {"category":"miscellaneous","cost":10,"nameStringed":"scatha kills"}]
			""";

	@AfterEach
	void reset() {
		CwLive.rates = CwRates.EMPTY;
		CwLive.applySync(CwLive.Official.NONE);
		CwLive.newSession();
	}

	@Test
	void parsesListFormAndMatchesNames() {
		CwRates r = CwRates.parse(NEW_FORM, 5);
		assertEquals(100_000, r.cost(MaterialRegistry.byKey("COAL")));
		assertEquals(400_000, r.cost(MaterialRegistry.byKey("HARD_STONE")));
		assertEquals(5_000, r.cost(MaterialRegistry.byKey("RUBY")), "every gemstone uses the Gemstone collection");
		assertEquals(60_000, r.cost(CwRates.MITHRIL_POWDER));
		assertEquals(1_000_000, r.cost(CwRates.MINING_XP));
		assertEquals(0, r.cost(MaterialRegistry.byKey("IRON")), "not in the table");
		List<String> unmatched = r.unmatched().stream().map(CwRates.Entry::name).toList();
		assertEquals(List.of("scatha kills"), unmatched, "Netherrack is a tracked material since 3.48.0");
	}

	/** The real table Tige copied from ninjune.dev/api/cwinfo?new=true on 2026-11-18 (costs are sometimes strings). */
	@Test
	void realTableFromTheSite() throws Exception {
		String body;
		try (var in = getClass().getResourceAsStream("/coleweight/cwinfo-20261118.json")) {
			body = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
		CwRates r = CwRates.parse(body, 7);
		Map<String, Double> want = new java.util.LinkedHashMap<>();
		want.put("COAL", 850_000.0);
		want.put("HARD_STONE", 2_000_000.0);
		want.put("MITHRIL", 350_000.0);
		want.put("RUBY", 1_450_000.0);
		want.put("TOPAZ", 1_450_000.0);
		want.put("GOLD", 1_450_000.0);
		want.put("IRON", 500_000.0);
		want.put("LAPIS", 1_000_000.0);
		want.put("DIAMOND", 500_000.0);
		want.put("REDSTONE", 1_000_000.0);
		want.put("EMERALD", 600_000.0);
		want.put("QUARTZ", 600_000.0);
		want.put("OBSIDIAN", 400_000.0);
		want.put("COBBLESTONE", 2_000_000.0);
		want.put("GLACITE", 80_000.0);
		want.put("TUNGSTEN", 67_000.0);
		want.put("UMBER", 65_000.0);
		want.put("SULPHUR", 9_999_999_999.0);
		want.put("TITANIUM", 0.0);
		for (var e : want.entrySet()) assertEquals(e.getValue(), r.cost(MaterialRegistry.byKey(e.getKey())), 1e-6, e.getKey());
		assertEquals(700_000, r.cost(CwRates.MITHRIL_POWDER));
		assertEquals(700_000, r.cost(CwRates.GEMSTONE_POWDER));
		assertEquals(700_000, r.cost(CwRates.GLACITE_POWDER));
		assertEquals(2_400_000, r.cost(CwRates.MINING_XP));
		List<String> unmatched = r.unmatched().stream().map(CwRates.Entry::name).toList();
		// Netherrack, Ice, End Stone, Glowstone Dust, Gravel, Mycelium, Red Sand and Sand are tracked since 3.48.0.
		assertEquals(List.of("Living Metal Heart", "Timite", "Scatha Kills", "Worm Kills", "Nucleus Runs"), unmatched);
		CwRates back = CwRates.fromCache(r.toJson().toString());
		for (var e : want.entrySet()) assertEquals(e.getValue(), back.cost(MaterialRegistry.byKey(e.getKey())), 1e-6, "cached " + e.getKey());
	}

	/** Tab lines from Tige's capture-20261118-073346 (Powders widget on, no Glacite line shown). */
	@Test
	void realPowdersWidget() {
		List<String> tab = List.of("Breeze: in 1m 14s", "Mithril: 2,531,952", "Gems: 840", "Pet:", "Gemstone: 11,774,016",
				"Mining Speed: 5050", "Powders:", "Players (18)");
		assertEquals(Map.of(CwRates.MITHRIL_POWDER, 2_531_952L, CwRates.GEMSTONE_POWDER, 11_774_016L), PowderWatch.read(tab));
	}

	@Test
	void parsesOlderGroupedFormAndOtherSpellings() {
		CwRates r = CwRates.parse("""
				{"experience":{"req":1000000},
				 "powder":[{"name":"Mithril Powder","req":60000},{"name":"Glacite Powder","req":20000}],
				 "collection":[{"name":"Hard Stone","req":400000},{"name":"Lapis Lazuli","req":300000},{"name":"Mithril Collection","req":90000}]}
				""", 1);
		assertEquals(400_000, r.cost(MaterialRegistry.byKey("HARD_STONE")));
		assertEquals(300_000, r.cost(MaterialRegistry.byKey("LAPIS")));
		assertEquals(90_000, r.cost(MaterialRegistry.byKey("MITHRIL")), "collection, not the powder");
		assertEquals(60_000, r.cost(CwRates.MITHRIL_POWDER));
		assertEquals(20_000, r.cost(CwRates.GLACITE_POWDER));
		assertEquals(1_000_000, r.cost(CwRates.MINING_XP));
	}

	@Test
	void emptyAnswerIsRejectedAndCacheRoundTrips() {
		assertThrows(Exception.class, () -> CwRates.parse("[]", 0));
		CwRates r = CwRates.parse(NEW_FORM, 1234);
		CwRates back = CwRates.fromCache(r.toJson().toString());
		assertEquals(1234, back.fetchedAt());
		assertEquals(r.entries(), back.entries());
	}

	@Test
	void coleweightOfUnits() {
		CwRates r = CwRates.parse(NEW_FORM, 0);
		long[] units = new long[MaterialRegistry.size()];
		units[MaterialRegistry.byKey("COAL").index] = 1_000_000;      // 10 CW
		units[MaterialRegistry.byKey("HARD_STONE").index] = 2_000_000; // 5 CW
		units[MaterialRegistry.byKey("IRON").index] = 999_999;        // not counted
		assertEquals(15, r.cw(units), 1e-9);
	}

	@Test
	void powderWidgetGainsIgnoreSpendingAndFirstReading() {
		PowderWatch w = new PowderWatch();
		List<String> tab = List.of("Powders:", "Mithril: 1,000,000", "Gemstone: 500,000", "Glacite: 10");
		assertTrue(w.update(PowderWatch.read(tab), true).isEmpty(), "first reading only sets the start");
		Map<String, Long> g = w.update(PowderWatch.read(List.of("Powders:", "Mithril: 1,000,600", "Gemstone: 400,000", "Glacite: 10")), true);
		assertEquals(Map.of(CwRates.MITHRIL_POWDER, 600L), g, "gemstone went down (spent), glacite unchanged");
		// not counting (outside the tracked area): only moves the start
		assertTrue(w.update(PowderWatch.read(List.of("Powders:", "Mithril: 2,000,000")), false).isEmpty());
		assertEquals(Map.of(CwRates.MITHRIL_POWDER, 5L), w.update(PowderWatch.read(List.of("Powders:", "Mithril: 2,000,005")), true));
		assertTrue(PowderWatch.read(List.of("Mithril: 5")).isEmpty(), "needs the widget header");
	}

	@Test
	void liveTotalIsSyncPlusCountedGainsAndPowder() {
		CwLive.rates = CwRates.parse(NEW_FORM, 0);
		CwLive.applySync(new CwLive.Official(1, 1000, 50, 2, 0, 0, 0, 0));
		CwLive.onMaterialGain(MaterialRegistry.byKey("COAL"), 200_000); // 2 CW
		CwLive.onPowderGain(CwRates.GEMSTONE_POWDER, 60_000);           // 2 CW
		assertEquals(1004, CwLive.total(), 1e-9);
		CwLive.applySync(new CwLive.Official(2, 1004.5, 50, 2, 0, 0, 0, 0));
		assertEquals(1004.5, CwLive.total(), 1e-9, "a sync replaces the counted gains");
		long[] units = new long[MaterialRegistry.size()];
		units[MaterialRegistry.byKey("COAL").index] = 200_000;
		assertEquals(4, CwLive.session(units), 1e-9, "session = its materials + its powder");
		JsonObject saved = CwLive.sessionJson(units, H);
		assertEquals(4, saved.get("gained").getAsDouble(), 1e-9);
		assertEquals(60_000, saved.getAsJsonObject("powder").get("gemstone").getAsLong());
	}

	@Test
	void playerAnswerParsesAndErrorsThrow() {
		CwLive.Official o = CwService.parsePlayer("""
				{"name":"KoleeMC","rank":123,"coleweight":4567.89,"percentile":3.2,
				 "experience":{"total":100.5},"powder":{"total":200},"collection":{"total":4000},"miscellaneous":{"total":267.39}}
				""", 99);
		assertEquals(4567.89, o.coleweight(), 1e-9);
		assertEquals(123, o.rank());
		assertEquals(4000, o.collection(), 1e-9);
		assertEquals(99, o.syncedAt());
		Exception e = assertThrows(IllegalStateException.class, () -> CwService.parsePlayer("{\"error\":\"Player not found\",\"code\":404}", 1));
		assertTrue(e.getMessage().contains("Player not found"));
		CwLive.Official back = CwService.officialFromState(CwService.stateJson(o, 1.5));
		assertEquals(o, back);
	}

	@Test
	void coleweightGoalUsesLiveTotalAndRecentSessionRate() {
		CwLive.rates = CwRates.parse(NEW_FORM, 0);
		long now = Instant.parse("2026-11-18T12:00:00Z").toEpochMilli();
		Goal g = Goal.coleweight(1100);
		Goals.Context c = new Goals.Context(new Stats(), new Stats(), List.of(saved(now - 86_400_000L, H, 1_000_000)), null, null, 0, Map.of(), null, now);
		assertFalse(Goals.progress(g, c).known(), "unknown until synced");
		assertEquals("run /skycompanion cw sync", Goals.eta(g, Goals.progress(g, c)));
		CwLive.applySync(new CwLive.Official(now, 1000, 0, 0, 0, 0, 0, 0));
		Goals.Progress p = Goals.progress(g, c);
		assertTrue(p.known());
		assertEquals(100, p.remaining(), 1e-9);
		assertEquals(10, p.perHour(), 1e-9, "1M coal = 10 CW in one hour, re-scored at today's rates");
		assertEquals(10 * H, p.etaMs());
	}

	static SessionSummary saved(long startedAt, long activeMs, long coal) {
		JsonObject o = JsonParser.parseString("{\"materials\":{\"COAL\":{\"units\":" + coal + ",\"coins\":1}}}").getAsJsonObject();
		o.addProperty("id", "s1");
		o.addProperty("uuid", "u1");
		o.addProperty("startedAt", Instant.ofEpochMilli(startedAt).toString());
		o.addProperty("endedAt", Instant.ofEpochMilli(startedAt + activeMs).toString());
		o.addProperty("activeMs", activeMs);
		o.addProperty("coins", 1.0);
		return SessionSummary.fromJson(o);
	}
}
