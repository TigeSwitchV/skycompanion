package dev.tige.coaltracker.events;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EventLogTest {
	private static final String BAR = "▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬";
	/** 2026-11-23 22:55:01.720 UTC, the "New day!" line in capture-20261123-164226. */
	private static final long NEW_DAY = 1795474501720L;

	private static void banner(EventLog log, String title, String desc, long at) {
		log.onLine(BAR, at);
		log.onLine("                           " + title, at);
		log.onLine("                           Passive Active Event", at + 2);
		log.onLine("        " + desc, at + 3);
		log.onLine(BAR, at + 4);
	}

	@Test
	void bannerText() {
		assertEquals(new EventText.Banner("2x Powder", true), EventText.banner("                          2X POWDER STARTED!"));
		assertEquals(new EventText.Banner("Better Together", false), EventText.banner("   BETTER TOGETHER ENDED!"));
		assertEquals("Gone with the Wind", EventText.banner("GONE WITH THE WIND STARTED!").name());
		assertNull(EventText.banner("The Better Together festival is active for 20 minutes!"));
		assertNull(EventText.banner("You started something!"));
		assertTrue(EventText.isEventKind("                           Passive Active Event"));
	}

	@Test
	void skyMallDayMatchesCapture() {
		// the message came 1.7 s after the computed day start
		assertEquals(1_720, NEW_DAY - EventText.dayStart(NEW_DAY));
		assertTrue(EventText.isNewDay("New day! Your Sky Mall buff changed!"));
	}

	@Test
	void skyMallLoreFromCapture() {
		List<String> lore = List.of("Every SkyBlock day, you receive a", "random buff while on any Mining", "Island.", "",
				"Possible Buffs", " ■ Gain +100 Mining Speed.", " ■ Gain +50 Mining Fortune.", "",
				"Your Current Effect", " ■ Gain +50 Mining Fortune.", "", "ENABLED", "", "Right-click to disable!");
		assertEquals("+50 Mining Fortune", EventText.buffFromLore(lore));
		assertEquals("FORTUNE", EventText.buffKey("+50 Mining Fortune"));
		List<String> wrapped = List.of("Your Current Effect", " ■ 10x chance to find Golden and", "    Diamond Goblins.", "");
		assertEquals("10x chance to find Golden and Diamond Goblins", EventText.buffFromLore(wrapped));
		assertEquals("10x Goblin chance", EventText.buffLabel(EventText.buffFromLore(wrapped)));
		assertEquals("+100 Mining Speed", EventText.newBuff("New buff: Gain +100 Mining Speed."));
		assertNull(EventText.buffFromLore(List.of("Possible Buffs", " ■ Gain +100 Mining Speed.")));
	}

	@Test
	void skyMallDaysCutToSession() {
		EventLog log = new EventLog();
		long day1 = EventText.dayStart(NEW_DAY) - EventText.DAY_MS, day2 = day1 + EventText.DAY_MS;
		long sessionStart = day1 + 600_000, end = day2 + 300_000;
		log.onSkyMallBuff("+50 Mining Fortune", "hotm", day1 + 700_000);
		assertTrue(log.onLine("New day! Your Sky Mall buff changed!", day2 + 1_720));
		log.onSkyMallBuff("+100 Mining Speed", "hotm", day2 + 200_000);
		List<EventLog.Stretch> s = log.between(sessionStart, end);
		assertEquals(2, s.size());
		assertEquals("+50 Mining Fortune", s.get(0).name());
		assertEquals(600_000, s.get(0).ms());
		assertEquals("SPEED", s.get(1).key());
		assertEquals(300_000, s.get(1).ms());
		// a day with no reading is unknown, and the same buff on following days merges
		EventLog log2 = new EventLog();
		log2.onSkyMallBuff("+100 Mining Speed", "chat", day1 + 1);
		log2.onSkyMallBuff("+100 Mining Speed", "chat", day2 + 1);
		assertEquals(1, log2.between(day1, day2 + EventText.DAY_MS).size());
		assertEquals("UNKNOWN", new EventLog().between(day1, day2).get(0).key());
	}

	@Test
	void eventsFromBannersAndLobbies() {
		EventLog log = new EventLog();
		long t = 1_000_000_000_000L;
		log.onLobbyChange(t);
		// ends without a seen start: ran at least since arriving in the lobby
		banner(log, "2X POWDER ENDED!", "Powder amount is back to normal", t + 60_000);
		banner(log, "2X POWDER STARTED!", "Everybody gets twice as much powder of all types!", t + 300_000);
		log.onNearbyPlayers(4);
		log.onNearbyPlayers(2);
		List<EventLog.Stretch> s = log.between(t, t + 600_000);
		List<EventLog.Stretch> ev = s.stream().filter(x -> x.kind().equals("EVENT")).toList();
		assertEquals(2, ev.size());
		assertFalse(ev.get(0).startSeen());
		assertEquals(60_000, ev.get(0).ms());
		assertTrue(ev.get(1).startSeen());
		assertFalse(ev.get(1).endSeen()); // still running
		assertEquals(3.0, ev.get(1).nearbyAvg(), 1e-9);
		// a warp ends it without a seen end
		log.onLobbyChange(t + 900_000);
		EventLog.Stretch closed = log.between(t, t + 2_000_000).stream().filter(x -> x.kind().equals("EVENT")).toList().get(1);
		assertEquals(600_000, closed.ms());
		assertFalse(closed.endSeen());
		assertFalse(log.anyOpen());
	}

	@Test
	void bannerNeedsItsEventLine() {
		EventLog log = new EventLog();
		long t = 2_000_000_000_000L;
		log.onLine("SOMETHING STARTED!", t);
		log.onLine("hello", t + 10);
		log.onLine("Passive Active Event", t + 5_000); // too late
		assertFalse(log.anyOpen());
	}

	@Test
	void jsonRoundTripAndRecap() {
		EventLog log = new EventLog();
		long day = EventText.dayStart(NEW_DAY);
		log.onSkyMallBuff("+100 Mining Speed", "hotm", day + 10);
		banner(log, "BETTER TOGETHER STARTED!", "The Better Together festival is underway!", day + 60_000);
		banner(log, "BETTER TOGETHER ENDED!", "over", day + 60_000 + 1_200_000);
		JsonObject j = log.toJson(day, day + 1_500_000);
		List<EventLog.Stretch> back = EventLog.fromJson(j);
		Map<String, Long> mall = EventLog.totals(back, "SKY_MALL"), ev = EventLog.totals(back, "EVENT");
		assertEquals(1_200_000L, mall.get("+100 Mining Speed"));
		assertEquals(1_200_000L, ev.get("Better Together"));
		String line = MiningEvents.recapLine(back);
		assertNotNull(line);
		assertTrue(line.contains("+100 Mining Speed") && line.contains("Better Together"), line);
		assertNull(new EventLog().toJson(day, day));
	}
}
