package dev.tige.coaltracker.analytics;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecapTest {
	private static SessionSummary session(String id, String status, long activeMin, double coins, long coal, long stone, String extra) {
		String json = "{\"id\":\"" + id + "\",\"uuid\":\"u-" + id + "\",\"status\":\"" + status + "\",\"inProgress\":" + !"completed".equals(status)
				+ ",\"startedAt\":\"2026-11-21T10:00:00Z\",\"endedAt\":\"" + java.time.Instant.parse("2026-11-21T10:00:00Z").plusSeconds(activeMin * 75)
				+ "\",\"activeMs\":" + activeMin * 60_000 + ",\"coins\":" + coins + ",\"materials\":{"
				+ "\"COAL\":{\"units\":" + coal + ",\"coins\":" + coins * 0.8 + "},"
				+ "\"HARD_STONE\":{\"units\":" + stone + ",\"coins\":" + coins * 0.2 + "}},"
				+ "\"samples\":[{\"t\":0,\"coins\":0},{\"t\":120000,\"coins\":" + coins * 0.1 + "},{\"t\":240000,\"coins\":" + coins * 0.3
				+ "},{\"t\":" + activeMin * 60_000 + ",\"coins\":" + coins + "}]" + extra + "}";
		return SessionSummary.fromJson(JsonParser.parseString(json).getAsJsonObject());
	}

	private static String plain(List<String> lines) {
		StringBuilder b = new StringBuilder();
		for (String l : lines) b.append(TextUtil.strip(l)).append('\n');
		return b.toString();
	}

	@Test
	void recapComparesWithTheSameMethodAverageAndSkipsItself() {
		SessionSummary now = session("20261121-1000-aaaa", "completed", 60, 12_000_000, 100_000, 50_000,
				",\"efficiency\":{\"metrics\":{\"efficiencyPercent\":74.4}},\"coleweight\":{\"gained\":3.456}");
		SessionSummary old = session("20261120-1000-bbbb", "completed", 60, 10_000_000, 90_000, 40_000, "");
		String text = plain(Recap.lines("Session recap", now, List.of(now, old), List.of()));
		assertTrue(text.startsWith("Session recap 11/21 10:00 · Coal"), text);
		assertTrue(text.contains("+20% vs your Coal average"), text);
		assertTrue(text.contains("Efficiency 74%"), text);
		assertTrue(text.contains("Uptime 80%"), text);
		assertTrue(text.contains("Coleweight +3.46"), text);
		assertTrue(text.contains("Top drops Coal"), text);
		assertTrue(text.contains("Hard Stone"), text);
		assertTrue(text.contains("Best 2 min"), text);
	}

	@Test
	void noAverageWhenThereIsNoOtherSession() {
		SessionSummary now = session("20261121-1000-aaaa", "completed", 30, 5_000_000, 1, 1, "");
		String text = plain(Recap.lines("Session recap", now, List.of(now), List.of()));
		assertFalse(text.contains("average"), text);
		assertFalse(text.contains("Efficiency"), text);
	}

	@Test
	void bestStretchIsTheFastestTwoMinutes() {
		SessionSummary s = session("20261121-1000-aaaa", "completed", 10, 1_000_000, 1, 1, "");
		// 0-2 min: 100k, 2-4 min: 200k (6M/hr), 4-10 min: 700k over 6 min, last 2 min about 233k (7M/hr).
		assertEquals(7_000_000, Recap.bestStretch(s), 1);
	}

	@Test
	void lastFinishedSkipsTheLiveAndUnfinishedSessions() {
		SessionSummary live = session("20261121-1200-cccc", "in_progress", 5, 1, 1, 1, "");
		SessionSummary unfinished = session("20261121-1100-dddd", "in_progress", 5, 1, 1, 1, "");
		SessionSummary interrupted = session("20261121-1000-eeee", "interrupted", 5, 1, 1, 1, "");
		SessionSummary done = session("20261120-1000-ffff", "completed", 5, 1, 1, 1, "");
		assertEquals(interrupted, Recap.lastFinished(List.of(live, unfinished, interrupted, done), live.id()));
		assertEquals(done, Recap.lastFinished(List.of(live, done), live.id()));
		assertNull(Recap.lastFinished(List.of(live), live.id()));
	}

	@Test
	void goalLinesShowWhatTheSessionAddedPinnedFirst() {
		SessionSummary s = session("20261121-1000-aaaa", "completed", 60, 12_000_000, 100_000, 50_000, "");
		Goal coins = new Goal(Goal.COINS, 100_000_000, true);
		Goal sessionCoins = new Goal(Goal.COINS, 24_000_000, false);
		Goal stone = new Goal("HARD_STONE", 1_000_000, true);
		stone.pinned = true;
		Goal nothing = new Goal("MITHRIL", 1_000, true);
		Stats lifetime = new Stats();
		lifetime.coins = 50_000_000;
		Goals.Context c = Goals.Context.of(new Stats(), lifetime);
		var lines = Goals.recapLines(List.of(coins, sessionCoins, nothing, stone), s, c, 2);
		assertEquals(2, lines.size());
		assertEquals("Hard Stone (lifetime)", lines.get(0).label());
		assertEquals(50_000, lines.get(0).gained());
		assertEquals("Coins (lifetime)", lines.get(1).label());
		assertEquals(0.5, lines.get(1).fractionNow(), 1e-9);
		var all = Goals.recapLines(List.of(sessionCoins), s, c, 2);
		assertEquals(0.5, all.get(0).fractionNow(), 1e-9);
		String text = plain(Recap.lines("Session recap", s, List.of(), lines));
		assertTrue(text.contains("Goal 1.00M Hard Stone (lifetime) +50.0k"), text);
	}
}
