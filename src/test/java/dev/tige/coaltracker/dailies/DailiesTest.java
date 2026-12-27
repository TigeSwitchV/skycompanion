package dev.tige.coaltracker.dailies;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DailiesTest {
	private static final ZoneId CHICAGO = ZoneId.of("America/Chicago");

	private static long chicago(int y, int mo, int d, int h, int mi, int s) {
		return ZonedDateTime.of(y, mo, d, h, mi, s, 0, CHICAGO).toInstant().toEpochMilli();
	}

	@Test
	void resetMatchesDailyGrindLore() {
		// capture-20261123-164226: "Resets in: 6h 17m" read at 16:42:58 Chicago time.
		long t = chicago(2026, 11, 23, 16, 42, 58);
		long left = DailyText.nextReset(t) - t;
		assertTrue(Math.abs(left - (6 * 3600_000L + 17 * 60_000L)) < 60_000, "left " + left);
		assertEquals(DailyText.day(t), DailyText.day(chicago(2026, 11, 23, 22, 59, 0)));
		assertNotEquals(DailyText.day(t), DailyText.day(chicago(2026, 11, 23, 23, 0, 1)));
	}

	static final List<String> COMMISSION_OPEN = List.of(
			"Commissions are tasks given directly", "by the king which give bountiful", "rewards.", "",
			"Sapphire Crystal Hunter", "Find a Sapphire Crystal in the Lost", "Precursor City.", "",
			"Rewards", "- 3,200 Gemstone Powder (Daily Bonus)", "- 5,000 Gemstone Powder (Daily Grind HOTM Bonus)",
			"- 2,000 Gemstone Powder", "- +15k Mining Exp", "- 9 Bits", "", "Progress", "                     0%");

	@Test
	void commissionsMenu() {
		assertTrue(DailyText.isCommissionsTitle("Commissions"));
		assertFalse(DailyText.isCommissionsTitle("Commission Milestones"));
		assertTrue(DailyText.isCommissionSlot("Commission #1"));
		Map<DailyText.Island, Boolean> open = DailyText.commissionBonus(List.of(COMMISSION_OPEN, COMMISSION_OPEN));
		assertEquals(Map.of(DailyText.Island.CRYSTAL_HOLLOWS, true), open);
		List<String> done = List.of("Rewards", "- 2,000 Gemstone Powder", "- +15k Mining Exp");
		assertEquals(Map.of(DailyText.Island.CRYSTAL_HOLLOWS, false), DailyText.commissionBonus(List.of(done, done)));
		List<String> mithril = List.of("Rewards", "- 1,500 Mithril Powder (Daily Bonus)", "- 600 Mithril Powder");
		assertEquals(true, DailyText.commissionBonus(List.of(mithril)).get(DailyText.Island.DWARVEN_MINES));
		assertTrue(DailyText.commissionBonus(List.of(List.of("Rewards", "- 9 Bits"))).isEmpty());
	}

	@Test
	void forgeFromTab() {
		// capture-20261114-114832 tab list (any order).
		List<String> tab = List.of("7) EMPTY", "Forges:", "3) EMPTY", "1) Refined Diamond: Ready!", "2) EMPTY", "Info", "6) EMPTY", "5) EMPTY", "4) EMPTY",
				"Rockfall: for 6m", "Maniac Miner: Available");
		List<DailyText.ForgeSlot> f = DailyText.forge(tab);
		assertEquals(7, f.size());
		assertEquals(1, f.get(0).number());
		assertTrue(f.get(0).ready());
		assertEquals("Refined Diamond", f.get(0).item());
		assertTrue(f.get(1).empty());
		assertNull(DailyText.forge(List.of("Area: Hub", "Info")));
		DailyText.ForgeSlot busy = DailyText.forgeSlot("2) Gemstone Mixture: 3h 20m");
		assertFalse(busy.ready());
		assertEquals(3 * 3600_000L + 20 * 60_000L, busy.msLeft());
	}

	@Test
	void questsFromTab() {
		// capture-20261122-215241 tab list on the Crimson Isle.
		List<String> tab = List.of("Faction Quests:", "Matriarch: Available", "✖ Soul Fish x1", "Trophy Fish:", "✖ Tenacity Rank D", "✖ Magma Boss",
				"Daily Quests:", "●●●○ Steaming-Hot Flounder", "✖ Sulphur x30", "✖ Rescue Mission", "Profile: Grapes");
		DailyText.Quests q = DailyText.quests(tab);
		assertEquals(5, q.open());
		assertNull(DailyText.quests(List.of("Area: Crystal Hollows", "✖ Not Found")));
		assertEquals(0, DailyText.quests(List.of("Daily Quests:", "✔ Sulphur x30")).open());
	}

	@Test
	void bookChecklist() {
		DailyBook b = new DailyBook();
		long t = chicago(2026, 11, 23, 16, 0, 0);
		DailyBook.Status s = b.status("p", DailyBook.Daily.COMM_CH, t);
		assertFalse(s.done());
		assertFalse(s.seen());
		assertTrue(b.onCommissions("p", Map.of(DailyText.Island.CRYSTAL_HOLLOWS, true), t));
		assertFalse(b.status("p", DailyBook.Daily.COMM_CH, t).done());
		assertTrue(b.onCommissions("p", Map.of(DailyText.Island.CRYSTAL_HOLLOWS, false), t + 1000));
		assertTrue(b.status("p", DailyBook.Daily.COMM_CH, t + 1000).done());
		assertFalse(b.onCommissions("p", Map.of(DailyText.Island.CRYSTAL_HOLLOWS, false), t + 2000));
		// After 11 PM Chicago the day has reset.
		assertFalse(b.status("p", DailyBook.Daily.COMM_CH, chicago(2026, 11, 23, 23, 30, 0)).done());
		// Other profiles are separate.
		assertFalse(b.status("q", DailyBook.Daily.COMM_CH, t + 1000).done());

		b.onQuests("p", new DailyText.Quests(3, 2, List.of("a", "b", "c")), t);
		assertEquals("3 of 5 left", b.status("p", DailyBook.Daily.QUESTS, t).detail());
		b.onQuests("p", new DailyText.Quests(0, 5, List.of()), t);
		assertTrue(b.status("p", DailyBook.Daily.QUESTS, t).done());

		assertTrue(b.toggle("p", DailyBook.Daily.EXPERIMENTS, t));
		assertTrue(b.status("p", DailyBook.Daily.EXPERIMENTS, t).done());
		assertTrue(b.status("p", DailyBook.Daily.EXPERIMENTS, t).manual());
		b.toggle("p", DailyBook.Daily.EXPERIMENTS, t);
		assertFalse(b.status("p", DailyBook.Daily.EXPERIMENTS, t).done());

		// Off items are left out.
		assertEquals(5, b.statuses("p", List.of("COMM_GT"), t).size());
	}

	@Test
	void forgeStatusAndTimers() {
		DailyBook b = new DailyBook();
		long t = chicago(2026, 11, 23, 12, 0, 0);
		assertFalse(b.status("p", DailyBook.Daily.FORGE, t).seen());
		b.onForge("p", List.of(DailyText.forgeSlot("1) Refined Diamond: Ready!"), DailyText.forgeSlot("2) EMPTY")), t);
		DailyBook.Status s = b.status("p", DailyBook.Daily.FORGE, t);
		assertFalse(s.done());
		assertEquals("1 ready, 1 empty", s.detail());
		b.onForge("p", List.of(DailyText.forgeSlot("1) Refined Diamond: 1h 0m"), DailyText.forgeSlot("2) Gemstone Mixture: 2h 0m")), t);
		s = b.status("p", DailyBook.Daily.FORGE, t);
		assertTrue(s.done());
		assertEquals("all 2 busy, next ready in 1h 0m", s.detail());
		// An hour later the first slot is ready even without a new tab reading (e.g. on another island).
		assertFalse(b.status("p", DailyBook.Daily.FORGE, t + 3600_000L + 1).done());
	}

	@Test
	void jsonRoundTrip() {
		DailyBook b = new DailyBook();
		long t = chicago(2026, 11, 23, 12, 0, 0);
		b.onCommissions("p", Map.of(DailyText.Island.CRYSTAL_HOLLOWS, false), t);
		b.onForge("p", List.of(DailyText.forgeSlot("1) Refined Diamond: 1h 0m")), t);
		DailyBook c = new DailyBook();
		c.load(b.toJson());
		assertTrue(c.status("p", DailyBook.Daily.COMM_CH, t).done());
		assertTrue(c.status("p", DailyBook.Daily.FORGE, t).done());
		assertEquals(b.toJson(), c.toJson());
		// Unknown items from a newer version are skipped, not fatal.
		DailyBook d = new DailyBook();
		d.load("{\"formatVersion\":1,\"profiles\":{\"p\":{\"marks\":{\"NEW_THING\":{\"day\":\"2026-11-23\",\"done\":true}}}}}");
		assertFalse(d.status("p", DailyBook.Daily.COMM_CH, t).done());
	}

	@Test
	void doneWithinLooksAtTheLastDaysAndNotAtTheForge() {
		DailyBook b = new DailyBook();
		long day1 = chicago(2026, 12, 12, 12, 0, 0);
		assertFalse(b.doneWithin("p", 7, day1), "nothing seen yet");
		assertTrue(b.mark("p", DailyBook.Daily.COMM_GT, true, "", false, day1));
		assertTrue(b.doneWithin("p", 7, day1));
		assertTrue(b.doneWithin("p", 7, day1 + 6 * 86_400_000L));
		assertFalse(b.doneWithin("p", 7, day1 + 7 * 86_400_000L), "a week without one");
		assertFalse(b.doneWithin("other", 7, day1));
	}
}
