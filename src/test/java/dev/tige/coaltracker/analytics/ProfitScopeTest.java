package dev.tige.coaltracker.analytics;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProfitScopeTest {
	static SessionSummary saved(String id, Activity a, long start, double coins, long activeMs) {
		JsonObject raw = new JsonObject();
		raw.addProperty("activity", a.key);
		long[] units = new long[MaterialRegistry.size()];
		double[] by = new double[MaterialRegistry.size()];
		units[0] = 10;
		by[0] = coins;
		return new SessionSummary(id, start, start + activeMs, activeMs, coins, 0, false, "", units, by, new long[0], new double[0], raw);
	}

	static Stats running(double coins, long activeMs) {
		Stats s = new Stats();
		s.coins = coins;
		s.coinsByMaterial[0] = coins;
		s.units[0] = 5;
		s.bySource[0][0] = 5;
		s.activeMs = activeMs;
		return s;
	}

	@Test
	void skillSessionPrefersTheRunningOneOfThatSkill() {
		List<SessionSummary> saved = List.of(saved("f2", Activity.FISHING, 2_000, 300, 60_000), saved("f1", Activity.FISHING, 1_000, 100, 60_000));
		Stats run = running(50, 1_000);
		var r = ProfitScope.skillSession(Activity.FISHING, run, Activity.FISHING, true, saved, "f2");
		assertEquals(ProfitScope.Kind.RUNNING, r.kind());
		assertSame(run, r.stats());
		assertTrue(r.sources());
	}

	@Test
	void skillSessionFallsBackToTheNewestSavedOne() {
		List<SessionSummary> saved = List.of(saved("m1", Activity.MINING, 3_000, 900, 60_000), saved("f2", Activity.FISHING, 2_000, 300, 60_000),
				saved("f1", Activity.FISHING, 1_000, 100, 60_000));
		var r = ProfitScope.skillSession(Activity.FISHING, running(50, 1_000), Activity.MINING, true, saved, "m1");
		assertEquals(ProfitScope.Kind.LAST, r.kind());
		assertEquals(300, r.stats().coins, 1e-9);
		assertEquals(62_000, r.endedAt());
		assertFalse(r.sources());
		var none = ProfitScope.skillSession(Activity.DIANA, running(50, 1_000), Activity.MINING, true, saved, "m1");
		assertEquals(ProfitScope.Kind.NONE, none.kind());
		assertEquals(0, none.stats().coins, 1e-9);
	}

	@Test
	void todayAddsSessionsSinceMidnightAndTheRunningOneOnce() {
		long midnight = 10_000;
		List<SessionSummary> saved = List.of(
				saved("run", Activity.MINING, 20_000, 999, 60_000), // the running session's own file: skipped
				saved("f", Activity.FISHING, 15_000, 300, 120_000),
				saved("m", Activity.MINING, 12_000, 200, 60_000),
				saved("old", Activity.MINING, 5_000, 7_000, 60_000)); // before midnight
		var r = ProfitScope.today(saved, "run", running(50, 30_000), Activity.MINING, true, midnight);
		assertEquals(ProfitScope.Kind.TODAY, r.kind());
		assertEquals(550, r.stats().coins, 1e-9);
		assertEquals(210_000, r.stats().activeMs);
		assertEquals(250, r.bySkill().get(Activity.MINING).coins, 1e-9);
		assertEquals(300, r.bySkill().get(Activity.FISHING).coins, 1e-9);
		// Each skill keeps its own hours, so fishing's slow hours never lower mining's rate.
		assertEquals(90_000, r.bySkill().get(Activity.MINING).activeMs);
		assertFalse(r.sources());
		var onlyRunning = ProfitScope.today(List.of(), "run", running(50, 30_000), Activity.MINING, true, midnight);
		assertTrue(onlyRunning.sources());
		assertEquals(50, onlyRunning.stats().coins, 1e-9);
	}

	@Test
	void lifetimeAddsEverySkill() {
		Stats mining = running(1_000, 3_600_000);
		EnumMap<Activity, Stats> others = new EnumMap<>(Activity.class);
		others.put(Activity.FISHING, running(400, 1_800_000));
		others.put(Activity.SLAYER, running(600, 600_000));
		var all = ProfitScope.lifetime(mining, others);
		assertEquals(2_000, all.stats().coins, 1e-9);
		assertEquals(15, all.stats().units[0]);
		assertEquals(15, all.stats().bySource[0][0]);
		assertEquals(3, all.bySkill().size());
		assertEquals(1_000, mining.coins, 1e-9); // the originals are never changed
		assertEquals(400, ProfitScope.skillLifetime(Activity.FISHING, mining, others).stats().coins, 1e-9);
		assertSame(mining, ProfitScope.skillLifetime(Activity.MINING, mining, others).stats());
		assertEquals(0, ProfitScope.skillLifetime(Activity.DIANA, mining, others).stats().coins, 1e-9);
	}

	static SessionSummary mined(String id, String material, long start, double coins) {
		JsonObject raw = new JsonObject();
		raw.addProperty("activity", Activity.MINING.key);
		long[] units = new long[MaterialRegistry.size()];
		double[] by = new double[MaterialRegistry.size()];
		int i = MaterialRegistry.byKey(material).index;
		units[i] = 10;
		by[i] = coins;
		return new SessionSummary(id, start, start + 60_000, 60_000, coins, 0, false, "", units, by, new long[0], new double[0], raw);
	}

	@Test
	void methodSessionPicksTheNewestOfThatMethod() {
		var mm = dev.tige.coaltracker.data.MiningMethod.class;
		List<SessionSummary> saved = List.of(mined("c2", "COAL", 3_000, 50), mined("g1", "RUBY", 2_000, 700), mined("c1", "COAL", 1_000, 40));
		Stats run = running(10, 1_000);
		var r = ProfitScope.methodSession(dev.tige.coaltracker.data.MiningMethod.GEMSTONES, run, dev.tige.coaltracker.data.MiningMethod.COAL, true, true, saved, null);
		assertEquals(ProfitScope.Kind.LAST, r.kind());
		assertEquals(700, r.stats().coins, 1e-9);
		var running = ProfitScope.methodSession(dev.tige.coaltracker.data.MiningMethod.COAL, run, dev.tige.coaltracker.data.MiningMethod.COAL, true, true, saved, null);
		assertEquals(ProfitScope.Kind.RUNNING, running.kind());
		var none = ProfitScope.methodSession(dev.tige.coaltracker.data.MiningMethod.MITHRIL, run, dev.tige.coaltracker.data.MiningMethod.COAL, true, true, saved, null);
		assertEquals(ProfitScope.Kind.NONE, none.kind());
		assertNotNull(mm);
	}

	@Test
	void methodLifetimeAddsUpEverySessionOfThatMethod() {
		List<SessionSummary> saved = List.of(mined("c2", "COAL", 3_000, 50), mined("g1", "RUBY", 2_000, 700), mined("c1", "COAL", 1_000, 40),
				saved("f1", Activity.FISHING, 500, 999, 60_000));
		Stats run = running(10, 1_000);
		var r = ProfitScope.methodLifetime(dev.tige.coaltracker.data.MiningMethod.COAL, run, dev.tige.coaltracker.data.MiningMethod.COAL, true, true, saved, "c2");
		assertEquals(ProfitScope.Kind.LIFETIME, r.kind());
		assertEquals(40 + 10, r.stats().coins, 1e-9); // c2 is the running session's own file
		var g = ProfitScope.methodLifetime(dev.tige.coaltracker.data.MiningMethod.GEMSTONES, run, dev.tige.coaltracker.data.MiningMethod.COAL, true, true, saved, "c2");
		assertEquals(700, g.stats().coins, 1e-9);
	}
}
