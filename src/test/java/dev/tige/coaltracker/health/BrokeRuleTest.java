package dev.tige.coaltracker.health;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BrokeRuleTest {
	private static long at(String day) {
		return LocalDate.parse(day).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli();
	}

	private static List<String> days(String... d) {
		return List.of(d);
	}

	@Test
	void regularReaderThatGoesQuietForTwoActiveDaysIsFlagged() {
		var active = days("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05");
		var hits = days("2026-12-01", "2026-12-02", "2026-12-03");
		assertEquals(2, BrokeRule.quietDays(hits, active, "2026-12-06"));
	}

	@Test
	void oneQuietDayIsNotEnough() {
		var active = days("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04");
		var hits = days("2026-12-01", "2026-12-02", "2026-12-03");
		assertEquals(0, BrokeRule.quietDays(hits, active, "2026-12-06"));
	}

	@Test
	void todayDoesNotCountUntilItIsOver() {
		var active = days("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05");
		var hits = days("2026-12-01", "2026-12-02", "2026-12-03");
		assertEquals(0, BrokeRule.quietDays(hits, active, "2026-12-05"));
	}

	@Test
	void daysWithoutTheActivityDoNotCount() {
		// Not mining on Dec 4-9 says nothing about a mining reader.
		var active = days("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-10");
		var hits = days("2026-12-01", "2026-12-02", "2026-12-03");
		assertEquals(0, BrokeRule.quietDays(hits, active, "2026-12-11"));
	}

	@Test
	void readerThatRarelyFiresIsNeverFlagged() {
		var active = days("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06", "2026-12-07");
		var hits = days("2026-12-01", "2026-12-04");
		assertEquals(0, BrokeRule.quietDays(hits, active, "2026-12-08"));
	}

	@Test
	void unreadableOnTwoDaysSinceLastMatchIsFlagged() {
		assertEquals(2, BrokeRule.unreadableDays(days("2026-11-15"), days("2026-11-18", "2026-11-20")));
		assertEquals(0, BrokeRule.unreadableDays(days("2026-11-15", "2026-11-20"), days("2026-11-18", "2026-11-20")));
		assertEquals(2, BrokeRule.unreadableDays(days(), days("2026-11-18", "2026-11-20")), "never matched counts too");
	}

	@Test
	void bookFindsQuietReaderAndAlertsOncePerBreak() {
		HealthBook b = new HealthBook(ZoneOffset.UTC);
		for (String d : days("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05")) b.markActive("mining", d);
		for (String d : days("2026-12-01", "2026-12-02", "2026-12-03")) b.hit("chat.sacks", at(d), "3.106.0");
		// A menu reader that was never opened is not judged by silence.
		var broken = BrokeRule.find(b, "2026-12-06");
		assertEquals(1, broken.size());
		assertEquals("chat.sacks", broken.get(0).id());
		assertEquals(BrokeRule.Why.QUIET, broken.get(0).why());
		assertEquals(1, BrokeRule.fresh(b, broken).size());
		b.alerted("chat.sacks", broken.get(0).lastMatch());
		assertTrue(BrokeRule.fresh(b, BrokeRule.find(b, "2026-12-06")).isEmpty(), "reported once");
		// It matches again: fixed, and a later break is reported again.
		b.hit("chat.sacks", at("2026-12-06"), "3.106.0");
		assertTrue(BrokeRule.find(b, "2026-12-07").isEmpty());
	}

	@Test
	void webReadersNeverAlert() {
		HealthBook b = new HealthBook(ZoneOffset.UTC);
		b.odd("web.bazaar", at("2026-12-01"), "fetch failed");
		b.odd("web.bazaar", at("2026-12-02"), "fetch failed");
		b.odd("menu.accessories", at("2026-12-01"), "no ids");
		b.odd("menu.accessories", at("2026-12-02"), "no ids");
		var broken = BrokeRule.find(b, "2026-12-03");
		assertEquals(1, broken.size());
		assertEquals("menu.accessories", broken.get(0).id());
	}

	@Test
	void everyWatchedReaderIsInTheCatalog() {
		for (String id : BrokeRule.WATCHED.keySet()) assertTrue(Readers.known(id), id);
	}

	@Test
	void daysSurviveSaveAndLoad() {
		HealthBook a = new HealthBook(ZoneOffset.UTC);
		a.hit("chat.sacks", at("2026-12-01"), "3.106.0");
		a.odd("menu.hotm", at("2026-12-02"), "x");
		a.markActive("mining", "2026-12-01");
		a.alerted("chat.sacks", 42);
		HealthBook b = new HealthBook(ZoneOffset.UTC);
		b.hit("chat.sacks", at("2026-12-03"), "3.106.0");
		b.load(a.toJson(), id -> true);
		assertEquals(List.of("2026-12-01", "2026-12-03"), b.get("chat.sacks").days);
		assertEquals(List.of("2026-12-02"), b.get("menu.hotm").oddDays);
		assertEquals(List.of("2026-12-01"), b.activeDays("mining"));
		assertEquals(42, b.get("chat.sacks").alertedFor);
		assertEquals(-1, b.get("menu.hotm").alertedFor);
	}

	@Test
	void toastSummarisesManyBrokenReaders() {
		var many = List.of(new BrokeRule.Broken("chat.sacks", BrokeRule.Why.QUIET, 1, 2),
				new BrokeRule.Broken("tab.stats", BrokeRule.Why.QUIET, 1, 2),
				new BrokeRule.Broken("menu.accessories", BrokeRule.Why.UNREADABLE, 0, 2));
		var t = BrokeRule.toasts(many, ms -> "Nov 17");
		assertEquals(1, t.size());
		assertTrue(t.get(0).contains("3 readers"));
		var one = BrokeRule.toasts(List.of(many.get(1)), ms -> "Nov 17");
		assertTrue(one.get(0).contains("since Nov 17") && one.get(0).contains("tab widget"), one.get(0));
	}
}
