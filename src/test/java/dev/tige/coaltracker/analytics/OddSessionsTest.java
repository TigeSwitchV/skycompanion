package dev.tige.coaltracker.analytics;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class OddSessionsTest {
	private static final long H = 3_600_000L;

	private static OddSessions.Facts f(String id, String group, long active, double coins) {
		return new OddSessions.Facts(id, group, 1_000_000L, 1_000_000L + active + 60_000, active, coins, false, false);
	}

	@AfterEach
	void clear() {
		OddSessions.reset();
	}

	@Test
	void normalSessionsAreNotFlagged() {
		List<OddSessions.Facts> l = new ArrayList<>();
		for (int i = 0; i < 8; i++) l.add(f("s" + i, "mining/COAL", H, 1_000_000 + i * 100_000));
		assertTrue(OddSessions.judge(l).isEmpty());
	}

	@Test
	void selfRules() {
		long t = 1_000_000L;
		assertNotNull(OddSessions.selfReason(new OddSessions.Facts("a", "g", t, t + H, 2 * H, 1, false, false)), "active longer than wall");
		assertNull(OddSessions.selfReason(new OddSessions.Facts("a", "g", t, t + H, H + 30_000, 1, false, false)), "within the slack");
		assertNotNull(OddSessions.selfReason(new OddSessions.Facts("a", "g", t + H, t, 1000, 1, false, false)), "ends before start");
		assertNotNull(OddSessions.selfReason(new OddSessions.Facts("a", "g", t, t + 30 * H, 25 * H, 1, false, false)), "over a day");
		assertNotNull(OddSessions.selfReason(new OddSessions.Facts("a", "g", t, t + H, H, -5, true, false)), "negative");
		assertNull(OddSessions.selfReason(new OddSessions.Facts("a", "g", t, t + H, 2 * H, 1, false, true)), "running sessions are never judged");
		assertNull(OddSessions.selfReason(new OddSessions.Facts("a", "g", 0, 0, H, 1, false, false)), "no times known");
	}

	@Test
	void rateFarAboveTheMedianIsFlaggedOnlyWithEnoughPeers() {
		List<OddSessions.Facts> l = new ArrayList<>();
		for (int i = 0; i < 5; i++) l.add(f("s" + i, "mining/COAL", H, 1_000_000));
		l.add(f("big", "mining/COAL", H, 6_000_000));
		Map<String, String> r = OddSessions.judge(l);
		assertEquals(Set.of("big"), r.keySet());
		assertTrue(r.get("big").contains("6x"));
		// 5x exactly is not over the line.
		l.set(5, f("big", "mining/COAL", H, 5_000_000));
		assertTrue(OddSessions.judge(l).isEmpty());
		// Only four peers: no rate rule.
		l.set(5, f("big", "mining/COAL", H, 9_000_000));
		l.remove(0);
		assertTrue(OddSessions.judge(l).isEmpty());
	}

	@Test
	void groupsAreSeparateAndShortSessionsAreNotPeers() {
		List<OddSessions.Facts> l = new ArrayList<>();
		for (int i = 0; i < 5; i++) l.add(f("c" + i, "mining/COAL", H, 1_000_000));
		for (int i = 0; i < 5; i++) l.add(f("g" + i, "mining/GEMSTONES", H, 8_000_000));
		assertTrue(OddSessions.judge(l).isEmpty(), "gem sessions are not compared with coal");
		List<OddSessions.Facts> shorts = new ArrayList<>();
		for (int i = 0; i < 6; i++) shorts.add(f("s" + i, "fishing", 5 * 60_000L, 100_000));
		shorts.add(f("x", "fishing", H, 10_000_000));
		assertTrue(OddSessions.judge(shorts).isEmpty(), "sessions under 10 minutes are not peers");
	}

	@Test
	void selfFlaggedSessionsDoNotSetTheMedian() {
		List<OddSessions.Facts> l = new ArrayList<>();
		for (int i = 0; i < 5; i++) l.add(f("s" + i, "slayer", H, 1_000_000));
		long t = 1_000_000L;
		l.add(new OddSessions.Facts("broken", "slayer", t, t + H, 3 * H, 1_000_000_000, false, false));
		Map<String, String> r = OddSessions.judge(l);
		assertEquals(Set.of("broken"), r.keySet());
		assertTrue(r.get("broken").contains("active time"));
	}

	@Test
	void leftOutUntilMarkedFineAndSwitchTurnsItOff() {
		OddSessions.setFlagged(Map.of("odd", "why"));
		assertTrue(OddSessions.left("odd"));
		assertFalse(OddSessions.left("other"));
		assertEquals(1, OddSessions.leftCount());
		OddSessions.setFine(Set.of("odd"));
		assertFalse(OddSessions.left("odd"));
		assertEquals("why", OddSessions.reason("odd"), "the reason stays visible");
		OddSessions.setFine(Set.of());
		OddSessions.on = () -> false;
		assertFalse(OddSessions.left("odd"));
		assertEquals(0, OddSessions.leftCount());
	}

	@Test
	void fineFileRoundTrip() {
		Set<String> s = OddSessionFile.parse(OddSessionFile.toJson(new java.util.LinkedHashSet<>(List.of("a", "b"))));
		assertEquals(Set.of("a", "b"), s);
		assertTrue(OddSessionFile.parse("{\"formatVersion\":1}").isEmpty());
	}
}
