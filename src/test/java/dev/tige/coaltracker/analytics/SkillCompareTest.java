package dev.tige.coaltracker.analytics;

import dev.tige.coaltracker.analytics.SkillCompare.Lite;
import dev.tige.coaltracker.analytics.SkillCompare.Window;
import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkillCompareTest {
	static final ZoneId Z = ZoneId.of("America/Chicago");
	static final long H = 3_600_000L;

	static long at(int y, int mo, int d, int h) {
		return LocalDateTime.of(y, mo, d, h, 0).atZone(Z).toInstant().toEpochMilli();
	}

	static Lite s(Activity a, long start, long ms, double coins, long main) {
		return new Lite("ses-20261126-1200", a, start, ms, coins, main);
	}

	// Thursday 2026-11-26 15:00
	static final long NOW = at(2026, 11, 26, 15);

	@Test
	void weekStartsOnMonday() {
		assertEquals(at(2026, 11, 23, 0), Window.WEEK.start(NOW, Z));
		assertEquals(at(2026, 11, 16, 0), Window.WEEK.previousStart(NOW, Z));
		assertEquals(at(2026, 11, 1, 0), Window.MONTH.start(NOW, Z));
		assertEquals(at(2026, 10, 1, 0), Window.MONTH.previousStart(NOW, Z));
		assertEquals(at(2026, 1, 1, 0), Window.YEAR.start(NOW, Z));
		assertEquals(Long.MIN_VALUE, Window.ALL.start(NOW, Z));
	}

	@Test
	void skillsStaySeparateAndBestNeedsThirtyMinutes() {
		List<Lite> list = List.of(
				s(Activity.FISHING, at(2026, 11, 26, 10), 10 * 60_000L, 5_000_000, 40), // 30m/hr but only 10 min
				s(Activity.MINING, at(2026, 11, 25, 10), 2 * H, 8_000_000, 100_000),
				s(Activity.MINING, at(2026, 11, 24, 10), 2 * H, 4_000_000, 50_000),
				s(Activity.MINING, at(2026, 11, 18, 10), 2 * H, 4_000_000, 50_000)); // last week
		var r = SkillCompare.compare(list, Window.WEEK, NOW, Z);
		assertEquals(Activity.MINING, r.best().activity());
		var mining = r.lines().stream().filter(l -> l.activity() == Activity.MINING).findFirst().orElseThrow();
		assertEquals(3_000_000, mining.now().perHour(), 1);
		assertEquals(0.5, mining.change(), 1e-9); // 3m/hr vs 2m/hr last week
		assertEquals(4_000_000, mining.best().coinsPerHour(), 1);
		assertEquals(37_500, mining.now().mainPerHour(), 1);
		var fishing = r.lines().stream().filter(l -> l.activity() == Activity.FISHING).findFirst().orElseThrow();
		assertFalse(fishing.enough());
		assertNull(fishing.best()); // under 15 minutes
		assertTrue(Double.isNaN(fishing.change()));
	}

	@Test
	void allTimeHasNoPreviousPeriod() {
		List<Lite> list = List.of(s(Activity.FORAGING, at(2025, 3, 1, 10), H, 1_000_000, 900));
		var r = SkillCompare.compare(list, Window.ALL, NOW, Z);
		assertNull(r.lines().get(0).previous());
		assertEquals(Activity.FORAGING, r.best().activity());
		assertTrue(SkillCompare.compare(list, Window.YEAR, NOW, Z).lines().get(0).now().sessions() == 0);
	}
}
