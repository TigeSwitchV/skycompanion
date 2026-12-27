package dev.tige.coaltracker.goals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GoalEtaTest {
	static final long H = 3_600_000L, D = 86_400_000L;
	static final long NOW = Instant.parse("2026-11-16T20:00:00Z").toEpochMilli();

	static SessionSummary session(String uuid, long startedAt, long activeMs, String material, long units) {
		JsonObject o = JsonParser.parseString("{\"materials\":{}}").getAsJsonObject();
		o.addProperty("id", "s-" + uuid);
		o.addProperty("uuid", uuid);
		o.addProperty("startedAt", Instant.ofEpochMilli(startedAt).toString());
		o.addProperty("endedAt", Instant.ofEpochMilli(startedAt + activeMs).toString());
		o.addProperty("activeMs", activeMs);
		JsonObject m = new JsonObject();
		m.addProperty("units", units);
		m.addProperty("coins", units * 2.0);
		o.getAsJsonObject("materials").add(material, m);
		o.addProperty("coins", units * 2.0);
		return SessionSummary.fromJson(o);
	}

	static Goals.Context ctx(Stats live, List<SessionSummary> history, Map<String, CollectionTotals.Reading> readings, String player) {
		return new Goals.Context(live, new Stats(), history, "s-live", "live", NOW - H, readings, player, NOW);
	}

	@Test
	void rateUsesOnlySessionsThatMinedItAndAtMostTen() {
		List<SessionSummary> history = new ArrayList<>();
		// newest first: a gemstone session (ignored for coal), then 12 coal sessions
		history.add(session("gem", NOW - 2 * H, 2 * H, "RUBY", 5_000));
		for (int i = 0; i < 12; i++) history.add(session("c" + i, NOW - (3 + i) * D, H, "COAL", i < 9 ? 100_000 : 1_000_000));
		Goals.Rate r = Goals.rate(new Goal("COAL", 1, true), ctx(new Stats(), history, Map.of(), null));
		assertEquals(10, r.sessions());
		// 9 sessions at 100k + the 10th at 1M over 10 hours
		assertEquals((9 * 100_000 + 1_000_000) / 10.0, r.perHour(), 1e-6);
	}

	@Test
	void liveSessionCountsOnceAndItsSavedFileIsSkipped() {
		Stats live = new Stats();
		live.units[MaterialRegistry.byKey("COAL").index] = 50_000;
		live.activeMs = H / 2;
		List<SessionSummary> history = List.of(session("live", NOW - H, 10_000, "COAL", 1), session("old", NOW - D, H, "COAL", 100_000));
		Goals.Rate r = Goals.rate(new Goal("COAL", 1, true), ctx(live, history, Map.of(), null));
		assertEquals(2, r.sessions());
		assertEquals(150_000 / 1.5, r.perHour(), 1e-6);
	}

	@Test
	void collectionGoalUsesOwnShareAndGainsSinceReading() {
		long readAt = NOW - 2 * D;
		var reading = new CollectionTotals.Reading(readAt, 1_000_000_000L, null, Map.of("Tige", 900_000_000.0, "Friend", 99_000_000.0), "old", 40_000);
		List<SessionSummary> history = List.of(
				session("new", NOW - D, 2 * H, "COAL", 2_000_000),     // after the reading: all of it
				session("old", readAt - H, 2 * H, "COAL", 1_040_000),  // reading taken in this one: only what came after
				session("older", readAt - D, 2 * H, "COAL", 5_000_000)); // before: none
		Stats live = new Stats();
		Goal g = Goal.collection("COAL", 905_000_000);
		Goals.Progress p = Goals.progress(g, ctx(live, history, Map.of("COAL", reading), "Tige"));
		assertTrue(p.known());
		// own share = 1,000,000,000 - 99,000,000 = 901,000,000; + 2,000,000 + 1,000,000
		assertEquals(904_000_000, p.have(), 1e-6);
		assertEquals(1_000_000, p.remaining(), 1e-6);
		// rate: 8,040,000 over 6 h
		assertEquals(8_040_000 / 6.0, p.perHour(), 1e-6);
		assertEquals((long) (1_000_000 / (8_040_000 / 6.0) * H), p.etaMs());
		assertTrue(p.dateMs() > NOW);
	}

	@Test
	void collectionGoalWithoutReadingIsUnknown() {
		Goals.Progress p = Goals.progress(Goal.collection("COAL", 1e9), ctx(new Stats(), List.of(), Map.of(), "Tige"));
		assertFalse(p.known());
		assertFalse(p.done());
		assertEquals("open its collection menu once", Goals.eta(p));
		assertTrue(Goals.newlyReached(new ArrayList<>(List.of(Goal.collection("COAL", 1))), ctx(new Stats(), List.of(), Map.of(), null)).isEmpty());
	}

	@Test
	void hoursPerDayCoversTheLastTwoWeeksOrLess() {
		List<SessionSummary> two = List.of(session("a", NOW - D / 2, 3 * H, "COAL", 1), session("b", NOW - 2 * D, H, "COAL", 1));
		// history is 2 days old: 4 h over 2 days
		assertEquals(2.0, Goals.hoursPerDay(ctx(new Stats(), two, Map.of(), null)), 1e-9);
		List<SessionSummary> old = List.of(session("a", NOW - D, 7 * H, "COAL", 1), session("z", NOW - 30 * D, 50 * H, "COAL", 1));
		// the 30-day-old session is outside the window but makes the window a full 14 days
		assertEquals(0.5, Goals.hoursPerDay(ctx(new Stats(), old, Map.of(), null)), 1e-9);
	}

	@Test
	void textFormats() {
		assertEquals("12m", Goals.hours(12 * 60_000));
		assertEquals("41h 12m", Goals.hours(41 * H + 12 * 60_000));
		assertEquals("1,240h", Goals.hours(1240 * H));
		assertEquals("COAL", Goals.collectionIdFor(MaterialRegistry.byKey("COAL")));
		assertEquals("Coal collection", Goals.label(Goal.collection("COAL", 1)));
	}

	@Test
	void pinningKeepsOnlyOne() {
		List<Goal> goals = new ArrayList<>(List.of(new Goal("COAL", 1, true), new Goal("COAL", 2, true)));
		Goals.togglePin(goals, goals.get(0));
		Goals.togglePin(goals, goals.get(1));
		assertFalse(goals.get(0).pinned);
		assertTrue(goals.get(1).pinned);
		assertSame(goals.get(1), Goals.pinned(goals));
		Goals.togglePin(goals, goals.get(1));
		assertNull(Goals.pinned(goals));
	}

	/** A19: a second time from only some sessions; the main one stays as it was. */
	@Test
	void secondTimeUsesOnlyTheSessionsKept() {
		List<SessionSummary> history = new ArrayList<>();
		for (int i = 0; i < 6; i++) history.add(session("plain" + i, NOW - (2 + i) * D, H, "COAL", 100_000));
		for (int i = 0; i < 8; i++) history.add(session("cole" + i, NOW - (10 + i) * D, H, "COAL", 150_000));
		for (int i = 0; i < 8; i++) history.add(session("old" + i, NOW - (20 + i) * D, H, "COAL", 90_000));
		Stats lifetime = new Stats();
		Goals.Context c = new Goals.Context(new Stats(), lifetime, history, null, null, 0, Map.of(), null, NOW);
		Goal g = new Goal("COAL", 1_200_000, true);
		Goals.Progress main = Goals.progress(g, c);
		assertEquals((6 * 100_000 + 4 * 150_000) / 10.0, main.perHour(), 1e-6);
		Goals.Progress without = Goals.alternative(g, c, main, s -> !s.id().startsWith("s-cole"), true);
		assertEquals(10, without.rate().sessions(), "reaches further back for ten sessions");
		assertEquals((6 * 100_000 + 4 * 90_000) / 10.0, without.perHour(), 1e-6);
		assertEquals(12.5 * H, without.etaMs(), 1);
		assertTrue(without.dateMs() > main.dateMs());
		assertEquals(main.perHour(), Goals.progress(g, c).perHour(), 0, "the main time never changes");
		assertEquals(8 * H, Goals.alternative(g, c, main, s -> s.id().startsWith("s-cole"), false).etaMs(), 1);
		assertNull(Goals.alternative(g, c, main, s -> true, true), "same sessions: nothing to add");
		assertNull(Goals.alternative(g, c, main, s -> false, false), "no such session");
		assertNull(Goals.alternative(new Goal("COAL", 0, true), c, Goals.progress(new Goal("COAL", 0, true), c), s -> !s.id().startsWith("s-cole"), true), "done");
	}
}
