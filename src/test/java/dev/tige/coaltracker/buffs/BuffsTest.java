package dev.tige.coaltracker.buffs;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BuffsTest {
	static final long H = BuffBook.HOUR, M = BuffBook.MINUTE;

	@Test
	void durations() {
		assertEquals(new BuffText.Left(4 * 86_400_000L, 5 * 86_400_000L), BuffText.duration("Lushlilac IV: 4d"));
		assertEquals(12 * M, BuffText.duration("Breeze: for 12m").minMs());
		long t = BuffText.duration("3d 2h 5m 4s").minMs();
		assertEquals(((3 * 24 + 2) * 60 + 5) * 60_000L + 4000, t);
		assertEquals((3 * 24 + 2) * H, BuffText.duration("3 Days, 2 Hours").minMs());
		assertEquals(59 * M + 30_000, BuffText.duration("59:30").minMs());
		assertEquals(H + 2 * M + 3000, BuffText.duration("1:02:03").minMs());
		assertTrue(BuffText.duration("59:30").precise());
		assertFalse(BuffText.duration("59m").precise());
		assertNull(BuffText.duration("Not active! Obtain booster cookies"));
	}

	@Test
	void cookieFromFooter() {
		List<String> off = List.of("Active Effects", "No effects active.", "Cookie Buff", "Not active! Obtain booster cookies from the community shop in the hub.");
		assertEquals(BuffText.Cookie.NOT_ACTIVE, BuffText.cookie(off).state());
		BuffText.CookieReading on = BuffText.cookie(List.of("Cookie Buff", "2d 4h 12m"));
		assertEquals(BuffText.Cookie.ACTIVE, on.state());
		assertEquals((52 * 60 + 12) * M, on.left().minMs());
		assertNull(BuffText.cookie(List.of("www.hypixel.net")));
	}

	@Test
	void godPotionAndFilet() {
		assertEquals(23 * H + 59 * M + 1000, BuffText.godPotion(List.of("You have a God Potion active! 23:59:01")).minMs());
		assertEquals(59 * M, BuffText.filet(List.of("Filet O' Fortune I: 59m")).minMs());
		assertEquals(12 * M + 34_000, BuffText.filet(List.of("Filet O’ Fortune I 12:34")).minMs());
		assertNull(BuffText.filet(List.of("Filet O' Fortune I")));
		assertTrue(BuffText.filetEnded("Your Filet O' Fortune I effect has expired!"));
	}

	@Test
	void cookieWarnings() {
		BuffBook b = new BuffBook();
		long now = 1_000_000_000L;
		assertNull(b.popup(now)); // nothing read yet: no warning
		BuffText.CookieReading off = new BuffText.CookieReading(BuffText.Cookie.NOT_ACTIVE, null);
		b.onCookie(off, now);
		assertNull(b.popup(now)); // one reading is not enough
		b.onCookie(off, now + 2000);
		assertEquals("NO BOOSTER COOKIE ACTIVE", b.popup(now));

		b = new BuffBook();
		b.onCookie(new BuffText.CookieReading(BuffText.Cookie.ACTIVE, new BuffText.Left(3 * 86_400_000L, 3 * 86_400_000L + 1000)), now);
		b.tick(now, false);
		assertTrue(b.drainNotices().isEmpty());
		assertNull(b.popup(now));
		// Two days later: one day left, hourly chat starts.
		long later = now + 2 * 86_400_000L;
		b.tick(later, false);
		assertEquals(1, b.drainNotices().size());
		b.tick(later + 30 * M, false);
		assertTrue(b.drainNotices().isEmpty());
		b.tick(later + H, false);
		assertEquals(1, b.drainNotices().size());
		assertNull(b.popup(later + H));
		// Under an hour left: the popup.
		long end = now + 3 * 86_400_000L;
		assertNotNull(b.popup(end - 30 * M));
		assertTrue(b.popup(end - 30 * M).startsWith("BOOSTER COOKIE: 30M"));
		b.tick(end + 1000, false);
		assertTrue(b.drainNotices().get(0).contains("run out"));
		assertEquals("BOOSTER COOKIE RAN OUT", b.popup(end + 1000));
	}

	@Test
	void godPotionNotices() {
		BuffBook b = new BuffBook();
		long now = 5_000_000L;
		b.onGodPotion(new BuffText.Left(2 * H, 2 * H + 1000), now);
		b.tick(now, false);
		assertTrue(b.drainNotices().isEmpty());
		b.tick(now + H + M, false);
		assertEquals(1, b.drainNotices().size());
		b.tick(now + H + 2 * M, false);
		assertTrue(b.drainNotices().isEmpty());
		b.tick(now + 2 * H + 1, false);
		assertTrue(b.drainNotices().get(0).contains("run out"));
		assertEquals(-1, b.godLeft(now + 3 * H));
	}

	@Test
	void filetWarningAndCountdown() {
		BuffBook b = new BuffBook();
		long now = 9_000_000L;
		b.tick(now, true);
		b.tick(now + 10_000, true);
		assertTrue(b.drainNotices().isEmpty()); // waits 20 s of mining
		b.tick(now + 21_000, true);
		assertTrue(b.drainNotices().get(0).contains("No Filet"));
		b.tick(now + 60_000, true);
		assertTrue(b.drainNotices().isEmpty()); // every 10 minutes only

		b.onFilet(new BuffText.Left(10_000, 11_000), now);
		assertEquals(0, b.filetCountdown(now));
		assertEquals(5, b.filetCountdown(now + 5_000));
		assertEquals(1, b.filetCountdown(now + 9_500));
		b.tick(now + 10_001, true);
		assertTrue(b.drainNotices().get(0).contains("run out"));
		assertTrue(b.filetKnownOff());
		b.tick(now + 11 * M, true);
		assertTrue(b.drainNotices().get(0).contains("Mining without"));
	}

	@Test
	void coarseReadingsNarrow() {
		BuffBook b = new BuffBook();
		long now = 0;
		b.onFilet(BuffText.duration("Filet O' Fortune I: 59m"), now); // 59 to 60 min
		b.onFilet(BuffText.duration("59m"), now + 40_000); // 59m still at +40 s: ends after 59m40s
		assertEquals(59 * M + 40_000, b.filetLeft(0));
		b.onFilet(BuffText.duration("58m"), now + 61_000); // now 58m: ends before 59m01s+... 
		assertTrue(b.filetLeft(0) <= 60 * M);
		// A fresh Filet (eaten again) replaces the old timer.
		b.onFilet(BuffText.duration("12:00"), 50 * M);
		assertEquals(62 * M, b.filetLeft(0));
	}
}
