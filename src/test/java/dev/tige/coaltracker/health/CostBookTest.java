package dev.tige.coaltracker.health;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CostBookTest {
	static final long S = 1_000_000_000L, MS = 1_000_000L;

	@Test
	void averagesWorstAndPerSecond() {
		CostBook b = new CostBook();
		long t0 = 100 * S;
		for (int s = 0; s < 10; s++) {
			b.record("hud.coal", "Coal", CostBook.Kind.HUD, MS / 2, t0 + s * S);
			b.record("hud.coal", "Coal", CostBook.Kind.HUD, MS / 2, t0 + s * S + 1);
		}
		b.record("hud.coal", "Coal", CostBook.Kind.HUD, 3 * MS, t0 + 9 * S + 2);
		List<CostBook.Cost> c = b.snapshot(t0 + 9 * S + 5);
		assertEquals(1, c.size());
		CostBook.Cost x = c.get(0);
		assertEquals(21, x.runs());
		assertEquals(3.0, x.maxMs(), 1e-9);
		assertEquals(13.0 / 21, x.avgMs(), 1e-9);
		assertEquals(13.0 / 10, x.msPerSecond(), 1e-9); // 10 seconds covered
		assertFalse(x.flagged());
	}

	@Test
	void forgetsAfterAMinuteAndFlagsSlowSteps() {
		CostBook b = new CostBook();
		b.record("old", "Old", CostBook.Kind.TICK, 5 * MS, 0);
		b.record("slow", "Slow", CostBook.Kind.TICK, 2 * MS, 70 * S);
		List<CostBook.Cost> c = b.snapshot(70 * S);
		assertEquals(1, c.size());
		assertEquals("slow", c.get(0).id());
		assertTrue(c.get(0).flagged());
	}

	@Test
	void reusedBucketStartsFresh() {
		CostBook b = new CostBook();
		b.record("a", "A", CostBook.Kind.DRAW, 9 * MS, 5 * S);
		b.record("a", "A", CostBook.Kind.DRAW, MS, 65 * S); // same bucket index, a minute later
		CostBook.Cost x = b.snapshot(65 * S).get(0);
		assertEquals(1, x.runs());
		assertEquals(1.0, x.maxMs(), 1e-9);
	}

	@Test
	void sortedByPerSecondAndTotal() {
		CostBook b = new CostBook();
		b.record("cheap", "Cheap", CostBook.Kind.TICK, MS / 10, 10 * S);
		b.record("dear", "Dear", CostBook.Kind.TICK, 4 * MS, 10 * S);
		List<CostBook.Cost> c = b.snapshot(10 * S);
		assertEquals("dear", c.get(0).id());
		assertEquals(4.1, CostBook.totalMsPerSecond(c), 1e-9);
	}

	@Test
	void nestedTimingCountsOwnTimeOnly() throws Exception {
		Costs.BOOK.clear();
		long outer = Costs.begin();
		long inner = Costs.begin();
		Thread.sleep(20);
		Costs.end(inner, "inner", "Inner", CostBook.Kind.TICK);
		Costs.end(outer, "outer", "Outer", CostBook.Kind.TICK);
		var c = Costs.BOOK.snapshot(System.nanoTime());
		CostBook.Cost in = c.stream().filter(x -> x.id().equals("inner")).findFirst().orElseThrow();
		CostBook.Cost out = c.stream().filter(x -> x.id().equals("outer")).findFirst().orElseThrow();
		assertTrue(in.maxMs() >= 19);
		assertTrue(out.maxMs() < 10, "outer must not count inner's time: " + out.maxMs());
		Costs.BOOK.clear();
	}

	@Test
	void formatsTimes() {
		assertEquals("5 µs", CostBook.ms(0.005));
		assertEquals("0.42 ms", CostBook.ms(0.42));
		assertEquals("12 ms", CostBook.ms(12.2));
	}
}
