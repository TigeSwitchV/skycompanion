package dev.tige.coaltracker.server;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServerStatsTest {
	private static final long S = 1_000_000_000L;
	private final Object world = new Object();

	@BeforeEach
	void reset() {
		ServerStats.clear();
	}

	@Test
	void noTpsUntilTwoSecondsOfUpdates() {
		ServerStats.onServerTime(world, 1000, 0);
		assertTrue(Double.isNaN(ServerStats.tps(0)));
		ServerStats.onServerTime(world, 1020, S);
		assertTrue(Double.isNaN(ServerStats.tps(S)));
		ServerStats.onServerTime(world, 1040, 2 * S);
		assertEquals(20.0, ServerStats.tps(2 * S), 1e-9);
	}

	@Test
	void slowServerShowsLowerTps() {
		// 15 ticks pass for every second of real time
		for (int i = 0; i <= 10; i++) ServerStats.onServerTime(world, 15L * i, i * S);
		assertEquals(15.0, ServerStats.tps(10 * S), 1e-9);
	}

	@Test
	void neverAboveTwenty() {
		for (int i = 0; i <= 5; i++) ServerStats.onServerTime(world, 25L * i, i * S);
		assertEquals(20.0, ServerStats.tps(5 * S), 1e-9);
	}

	@Test
	void stalledServerDragsTpsDown() {
		for (int i = 0; i <= 4; i++) ServerStats.onServerTime(world, 20L * i, i * S);
		assertEquals(20.0, ServerStats.tps(5 * S), 1e-9); // 1 s late is normal
		assertEquals(80.0 / 8.0, ServerStats.tps(8 * S), 1e-9); // 4 s with no update
	}

	@Test
	void newWorldStartsOver() {
		for (int i = 0; i <= 4; i++) ServerStats.onServerTime(world, 15L * i, i * S);
		Object other = new Object();
		ServerStats.onServerTime(other, 500, 5 * S);
		assertTrue(Double.isNaN(ServerStats.tps(5 * S)));
	}

	@Test
	void oldSamplesDropOut() {
		for (int i = 0; i <= 10; i++) ServerStats.onServerTime(world, 10L * i, i * S); // 10 TPS
		for (int i = 11; i <= 40; i++) ServerStats.onServerTime(world, 100 + 20L * (i - 10), i * S); // then 20 TPS
		assertEquals(20.0, ServerStats.tps(40 * S), 1e-9);
	}

	@Test
	void colours() {
		assertEquals(ServerStats.Tone.GOOD, ServerStats.fpsTone(298));
		assertEquals(ServerStats.Tone.WARN, ServerStats.pingTone(88));
		assertEquals(ServerStats.Tone.GOOD, ServerStats.tpsTone(19.85));
		assertEquals(ServerStats.Tone.BAD, ServerStats.tpsTone(12));
		assertEquals(ServerStats.Tone.NONE, ServerStats.pingTone(-1));
		assertEquals("19.85", ServerStats.tpsText(19.849));
	}

	@Test
	void pingAskedOnlyEveryFiveSecondsWhileCardShows() {
		assertTrue(ServerStats.dueForPing(true, 0, 100));
		assertFalse(ServerStats.dueForPing(true, 1000, 5999));
		assertTrue(ServerStats.dueForPing(true, 1000, 6000));
		assertFalse(ServerStats.dueForPing(false, 0, 100_000)); // card off or not on SkyBlock: nothing sent
	}
}
