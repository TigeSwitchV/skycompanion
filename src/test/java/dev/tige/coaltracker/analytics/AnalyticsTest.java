package dev.tige.coaltracker.analytics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.gui.Pages;
import dev.tige.coaltracker.gui.Row;
import dev.tige.coaltracker.storage.Exporter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalyticsTest {
	private static SessionSummary session(String id, long activeMin, long elapsedMin, double coins, long coal, long stone) {
		String json = "{\"id\":\"" + id + "\",\"startedAt\":\"2026-11-14T10:00:00Z\",\"endedAt\":\"" 
				+ java.time.Instant.parse("2026-11-14T10:00:00Z").plusSeconds(elapsedMin * 60) + "\",\"activeMs\":" + activeMin * 60_000
				+ ",\"coins\":" + coins + ",\"expenses\":100,\"priceMode\":\"INSTASELL\",\"materials\":{"
				+ "\"COAL\":{\"units\":" + coal + ",\"coins\":" + coins * 0.75 + "},"
				+ "\"HARD_STONE\":{\"units\":" + stone + ",\"coins\":" + coins * 0.25 + "},\"SOMETHING_NEW\":{\"units\":5}},"
				+ "\"samples\":[{\"t\":0,\"coins\":0},{\"t\":" + activeMin * 60_000 + ",\"coins\":" + coins + "}]}";
		return SessionSummary.fromJson(JsonParser.parseString(json).getAsJsonObject());
	}

	@AfterEach
	void tearDown() {
		Mod.HISTORY.set(List.of());
		Mod.TRACKER.reset();
		Mod.cfg = new Config();
	}

	@Test
	void sessionRecordIsReadIntoNumbers() {
		SessionSummary s = session("20261114-125550", 30, 40, 60_000, 9_000, 3_000);
		assertEquals("11/14 12:55", s.when());
		assertEquals(120_000, s.coinsPerHour(), 1e-6);
		assertEquals(12_000, s.items());
		assertEquals(24_000, s.itemsPerHour(), 1e-6);
		assertEquals(0.75, s.uptime(), 1e-9);
		assertEquals(59_900, s.profit(), 1e-9);
		assertEquals("COAL", s.topMaterial().key);
		assertEquals(2, s.sampleCoins().length);
		// A record with almost nothing in it still loads.
		SessionSummary empty = SessionSummary.fromJson(new JsonObject());
		assertEquals(0, empty.coinsPerHour(), 1e-9);
		assertNull(empty.topMaterial());
	}

	@Test
	void rateSeriesUsesATwoMinuteWindow() {
		long[] t = {0, 60_000, 120_000, 180_000, 240_000};
		double[] coins = {0, 1_000, 2_000, 2_000, 2_000};
		double[] r = Analytics.rateSeries(t, coins);
		assertArrayEquals(new double[]{60_000, 60_000, 30_000, 0}, r, 1e-6);
		assertEquals(0, Analytics.recentRate(t, coins), 1e-9);
		assertEquals(0, Analytics.rateSeries(new long[]{5}, new double[]{5}).length);
		assertEquals(0.5, Analytics.uptime(30, 60), 1e-9);
		assertEquals(1, Analytics.uptime(90, 60), 1e-9);
		assertEquals(0, Analytics.uptime(90, 0), 1e-9);
	}

	@Test
	void bestsIgnoreVeryShortSessionsForRates() {
		SessionSummary lucky = session("a", 2, 2, 50_000, 10, 10);      // 1.5m/hr but only two minutes
		SessionSummary solid = session("b", 60, 70, 300_000, 40_000, 10_000);
		SessionSummary long_ = session("c", 180, 200, 400_000, 30_000, 10_000);
		Analytics.Bests b = Analytics.bests(List.of(lucky, solid, long_));
		assertEquals("b", b.coinsPerHour().id());
		assertEquals("c", b.coins().id());
		assertEquals("b", b.items().id());
		assertEquals("c", b.longest().id());
		assertNull(Analytics.bests(List.of()).coins());

		Analytics.Average avg = Analytics.average(List.of(solid, long_));
		assertEquals(2, avg.sessions());
		assertEquals(700_000 / 4.0, avg.coinsPerHour(), 1e-6);
		assertEquals(240.0 / 270.0, avg.uptime(), 1e-9);
	}

	@Test
	void exportsHaveOneLinePerSessionOldestFirst(@TempDir Path dir) throws Exception {
		List<SessionSummary> newestFirst = List.of(session("20261114-130000", 60, 60, 300_000, 40_000, 0), session("20261113-090000", 30, 40, 60_000, 9_000, 3_000));
		String csv = Exporter.csv(newestFirst);
		String[] lines = csv.split("\n");
		assertEquals("session,started_at,ended_at,active_seconds,coins,expenses,profit,coins_per_hour,price_mode,coal_units,hard_stone_units", lines[0]);
		assertEquals("20261113-090000,2026-11-14T10:00:00Z,2026-11-14T10:40:00Z,1800,60000.00,100.00,59900.00,120000.00,INSTASELL,9000,3000", lines[1]);
		assertTrue(lines[2].startsWith("20261114-130000,"));
		assertEquals(3, lines.length);

		Path file = Exporter.write(dir.resolve("exports"), "stamp", false, newestFirst);
		assertEquals("sessions-stamp.json", file.getFileName().toString());
		var arr = JsonParser.parseString(Files.readString(file)).getAsJsonArray();
		assertEquals(2, arr.size());
		assertEquals(5, arr.get(0).getAsJsonObject().getAsJsonObject("materials").getAsJsonObject("SOMETHING_NEW").get("units").getAsInt()); // unknown data kept
	}

	@Test
	void analyticsAndHistoryPagesReadTheSavedSessions() {
		Mod.cfg = new Config();
		Mod.cfg.priceMode = Config.PriceMode.NPC;
		Mod.TRACKER.reset();
		Mod.HISTORY.set(List.of(session("20261114-130000", 60, 60, 300_000, 40_000, 0), session("20261113-090000", 30, 40, 60_000, 9_000, 3_000)));

		List<Row> a = Pages.build(Pages.Page.MINING_ANALYTICS, () -> { });
		Row.Cards cards = (Row.Cards) a.get(0);
		assertEquals("300.0k", cards.cards().get(3).value());
		assertTrue(a.stream().anyMatch(r -> r instanceof Row.Table t && t.cells()[0].equals("Previous (11/14 13:00)") && t.cells()[1].equals("§6300.0k")));
		assertTrue(a.stream().anyMatch(r -> r instanceof Row.Table t && t.cells()[0].equals("Average of last 2")));
		assertTrue(a.stream().anyMatch(r -> r instanceof Row.KeyValue k && k.key().equals("Longest session") && k.value().equals("§61:00:00 §7on 11/14 13:00")));
		assertEquals(2, a.stream().filter(r -> r instanceof Row.Graph).count());

		List<Row> h = Pages.build(Pages.Page.MINING_HISTORY, () -> { });
		List<Row.Pick> picks = h.stream().filter(r -> r instanceof Row.Pick).map(r -> (Row.Pick) r).toList();
		assertEquals(2, picks.size());
		assertArrayEquals(new String[]{"11/13 09:00", "0:30:00", "§660.0k", "§6120.0k", "§fCoal"}, picks.get(1).cells());
		// Only the recap card (2.17.0), Coach, By mayor (4.0.0-beta.45) and By loadout (3.84.0) have a title until a session is clicked.
		assertEquals(List.of("Last session 11/14 13:00 · Coal", "Coach", "By mayor (Coal sessions)", "By loadout"), h.stream().filter(r -> r instanceof Row.Title).map(r -> ((Row.Title) r).text()).toList());
		picks.get(1).click().run();
		List<Row> detail = Pages.build(Pages.Page.MINING_HISTORY, () -> { });
		assertTrue(detail.stream().anyMatch(r -> r instanceof Row.Title t && t.text().equals("Session of 11/13 09:00")));
		assertTrue(detail.stream().anyMatch(r -> r instanceof Row.Title t && t.text().equals("Session recap 11/13 09:00 · Coal")));
		assertTrue(detail.stream().anyMatch(r -> r instanceof Row.Table t && t.cells()[0].equals("§7Hard Stone") && t.cells()[1].equals("3.0k")));
		assertEquals(MaterialRegistry.byKey("COAL"), Mod.HISTORY.sessions().get(0).topMaterial());
	}
}
