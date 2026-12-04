package dev.tige.coaltracker.efficiency;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Tracker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EfficiencyStorageTest {
	private static EfficiencyTest.Sim workedSession() {
		EfficiencyTest.Sim s = new EfficiencyTest.Sim();
		s.mine(20, 500);
		s.speed = 0.25;
		s.step(10_000);
		s.speed = 0;
		s.screen = ScreenKind.INVENTORY;
		s.label = "Mining Sack";
		s.step(5_000);
		s.screen = ScreenKind.NONE;
		s.mine(20, 500);
		s.step(40_000);
		s.mine(5, 500);
		return s;
	}

	@Test
	void timelineAddsUpAndUsesOffsetsFromTheSessionStart() {
		EfficiencyTest.Sim s = workedSession();
		JsonObject o = EfficiencyJson.build(s.t, s.now, 900, 12_345.6, EfficiencySettings.DEFAULTS, true);
		assertEquals(EfficiencyJson.VERSION, o.get("efficiencyVersion").getAsInt());
		long tracked = o.get("trackedMs").getAsLong();
		assertEquals(s.t.trackedMs(s.now), tracked);
		JsonArray tl = o.getAsJsonArray("timeline");
		long sum = 0, prevEnd = -1;
		for (JsonElement e : tl) {
			JsonArray row = e.getAsJsonArray();
			assertEquals(5, row.size());
			assertTrue("MTIWDOU".contains(row.get(0).getAsString()));
			assertTrue("ceu".contains(row.get(3).getAsString()));
			long start = row.get(1).getAsLong(), dur = row.get(2).getAsLong();
			assertTrue(start >= prevEnd && dur > 0);
			prevEnd = start + dur;
			sum += dur;
		}
		assertEquals(tracked, sum);
		// The first interval starts shortly after the session began (first attack), not at some absolute clock value.
		assertTrue(tl.get(0).getAsJsonArray().get(1).getAsLong() < 1_000);
		long byType = 0;
		for (var e : o.getAsJsonObject("activityMs").entrySet()) byType += e.getValue().getAsLong();
		assertEquals(tracked, byType);
		assertEquals(7, o.getAsJsonObject("activityMs").size());
		assertEquals(45, o.get("blocks").getAsLong());
		assertTrue(o.getAsJsonObject("bursts").get("count").getAsInt() >= 2);
		assertFalse(o.getAsJsonObject("metrics").get("activeMiningPercent").isJsonNull());
		boolean sawSack = false;
		for (JsonElement e : tl) if (!e.getAsJsonArray().get(4).isJsonNull() && e.getAsJsonArray().get(4).getAsString().equals("Mining Sack")) sawSack = true;
		assertTrue(sawSack);
	}

	@Test
	void timelineCanBeLeftOutButTotalsStay() {
		EfficiencyTest.Sim s = workedSession();
		JsonObject o = EfficiencyJson.build(s.t, s.now, 0, 0, EfficiencySettings.DEFAULTS, false);
		assertFalse(o.has("timeline"));
		assertFalse(o.get("timelineStored").getAsBoolean());
		assertTrue(o.get("trackedMs").getAsLong() > 0);
	}

	@Test
	void anUntrackedSessionSavesZerosAndNoRates() {
		EfficiencyTest.Sim s = new EfficiencyTest.Sim();
		s.step(10_000);
		JsonObject o = EfficiencyJson.build(s.t, s.now, 0, 0, EfficiencySettings.DEFAULTS, true);
		assertEquals(0, o.get("trackedMs").getAsLong());
		assertTrue(o.getAsJsonObject("metrics").get("profitPerActiveHour").isJsonNull());
		assertEquals(0, o.getAsJsonArray("timeline").size());
	}

	@Test
	void sessionRecordCarriesTheEfficiencyObjectOnlyWhenGiven() {
		List<JsonObject> saved = new ArrayList<>();
		Tracker tr = new Tracker();
		long[] now = {1_800_000_000_000L};
		tr.clock = () -> now[0];
		SessionManager sm = new SessionManager(tr, new SessionManager.Sink() {
			@Override public void save(String id, JsonObject record) { saved.add(record); }
			@Override public void discard(String id) {}
		}, "test");
		sm.start(now[0]);
		tr.session.activeMs = 60_000;
		sm.end(now[0] + 120_000);
		assertFalse(saved.get(0).has("efficiency"), "nothing added unless the analyzer provides it");

		EfficiencyTest.Sim s = workedSession();
		sm.efficiency = () -> EfficiencyJson.build(s.t, s.now, 0, 0, EfficiencySettings.DEFAULTS, true);
		sm.start(now[0] + 200_000);
		tr.session.activeMs = 60_000;
		sm.end(now[0] + 400_000);
		JsonObject rec = saved.get(1);
		assertEquals(2, rec.get("formatVersion").getAsInt(), "format stays 2: the efficiency object is optional");
		assertTrue(rec.getAsJsonObject("efficiency").get("trackedMs").getAsLong() > 0);
	}

	@Test
	void hudShowsOnlyTheChosenLines() {
		EfficiencyTest.Sim s = workedSession();
		List<String> two = EfficiencyText.hud(s.t, s.now, 50_000, Set.of("ACTIVE_PERCENT", "PROFIT_PER_TOTAL_HOUR"));
		assertEquals(3, two.size()); // title + 2
		assertTrue(two.get(1).contains("Uptime"));
		assertTrue(two.get(2).contains("Profit/total h"));
		List<String> all = new ArrayList<>();
		for (EfficiencyText.HudLine l : EfficiencyText.HudLine.values()) all.add(l.name());
		assertEquals(8, EfficiencyText.hud(s.t, s.now, 0, all).size());
		List<String> eff = EfficiencyText.hud(s.t, s.now, 0, Set.of("EFFICIENCY"));
		assertTrue(eff.get(1).contains("Efficiency") && eff.get(1).contains("Coal"));
		// Same numbers as the calculator.
		EfficiencyStats st = EfficiencyCalculator.of(s.t, s.now, 0, 50_000);
		assertTrue(two.get(1).contains(EfficiencyText.pct(st.percent(ActivityType.ACTIVE_MINING))));
	}
}
