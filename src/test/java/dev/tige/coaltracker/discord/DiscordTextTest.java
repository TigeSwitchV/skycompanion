package dev.tige.coaltracker.discord;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.analytics.SessionSummary;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DiscordTextTest {
	private static final ZoneId ZONE = ZoneId.of("America/Chicago");

	private static SessionSummary session(String id, String start, long activeMin, double coins, String activity) {
		String json = "{\"id\":\"" + id + "\",\"uuid\":\"u-" + id + "\",\"status\":\"completed\",\"inProgress\":false"
				+ ",\"startedAt\":\"" + start + "\",\"endedAt\":\"" + Instant.parse(start).plusSeconds(activeMin * 70) + "\""
				+ ",\"activeMs\":" + activeMin * 60_000 + ",\"coins\":" + coins
				+ (activity == null ? "" : ",\"activity\":\"" + activity + "\"")
				+ ",\"materials\":{\"COAL\":{\"units\":1000,\"coins\":" + coins + "}}}";
		return SessionSummary.fromJson(JsonParser.parseString(json).getAsJsonObject());
	}

	private static String desc(JsonObject msg) {
		return msg.getAsJsonArray("embeds").get(0).getAsJsonObject().get("description").getAsString();
	}

	private static String footer(JsonObject msg) {
		return msg.getAsJsonArray("embeds").get(0).getAsJsonObject().getAsJsonObject("footer").get("text").getAsString();
	}

	@Test
	void onlyRealDiscordWebhooksAreAccepted() {
		assertTrue(DiscordText.validWebhook("https://discord.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz_-0123456789"));
		assertTrue(DiscordText.validWebhook(" https://canary.discord.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz "));
		assertFalse(DiscordText.validWebhook("http://discord.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz"));
		assertFalse(DiscordText.validWebhook("https://evil.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz"));
		assertFalse(DiscordText.validWebhook("https://discord.com.evil.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz"));
		assertFalse(DiscordText.validWebhook(""));
		assertFalse(DiscordText.validWebhook(null));
	}

	@Test
	void maskedLinkHidesTheToken() {
		String m = DiscordText.masked("https://discord.com/api/webhooks/123456789012345678/AbCdEfGhIjKlMnOpQrStUvWxYz");
		assertFalse(m.contains("123456789012345678"));
		assertFalse(m.contains("EfGh"));
		assertEquals("not set", DiscordText.masked(""));
	}

	private static void keep(String name, JsonObject msg) {
		try {
			java.nio.file.Path dir = java.nio.file.Path.of("build", "discord-preview");
			java.nio.file.Files.createDirectories(dir);
			java.nio.file.Files.writeString(dir.resolve(name), msg.toString());
		} catch (Exception ignored) {}
	}

	private static String fieldValue(JsonObject msg, String nameStart) {
		for (var f : msg.getAsJsonArray("embeds").get(0).getAsJsonObject().getAsJsonArray("fields"))
			if (f.getAsJsonObject().get("name").getAsString().contains(nameStart)) return f.getAsJsonObject().get("value").getAsString();
		return null;
	}

	@Test
	void sessionMessageUsesAFieldGridAndNeverPings() {
		SessionSummary s = session("20261129-1000-aaaa", "2026-11-29T16:00:00Z", 60, 12_000_000, null);
		JsonObject msg = DiscordText.sessionMessage(s, List.of("§6§lSession recap §711/29 10:00 · Coal", "§fCoins §612M §7· §612M/hr",
				"§fAbility §bused 3 of 4 @everyone *x*"), 10_000_000,
				List.of(new dev.tige.coaltracker.analytics.Recap.GoalLine("coal", 1e9, 1000, 0.62)),
				false, new DiscordText.Footer("Tige", "Grapes", "LOLZ"), true);
		keep("session.json", msg);
		JsonObject embed = msg.getAsJsonArray("embeds").get(0).getAsJsonObject();
		assertTrue(embed.get("title").getAsString().startsWith("⛏️ Mining session · "), embed.get("title").getAsString());
		assertEquals("12.00M", fieldValue(msg, "Coins"));
		assertEquals("+20%", fieldValue(msg, "vs average"));
		assertEquals("1h 00m", fieldValue(msg, "Time"));
		assertTrue(fieldValue(msg, "Goals").contains("▰▰▰▰▰▰▱▱▱▱ 62%"), fieldValue(msg, "Goals"));
		String more = fieldValue(msg, "More");
		assertTrue(more.startsWith("**Ability**"), more);
		assertFalse(more.contains("@everyone"), more);
		assertTrue(more.contains("\\*x\\*"), more);
		assertEquals(0, msg.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").size());
		assertEquals(DiscordText.COLOR_UP, embed.get("color").getAsInt());
		assertEquals("attachment://chart.png", embed.getAsJsonObject("image").get("url").getAsString());
		assertEquals("https://mc-heads.net/avatar/Tige/64", embed.getAsJsonObject("author").get("icon_url").getAsString());
		assertEquals("Profile Grapes · PC LOLZ · SkyCompanion", footer(msg));
		assertFalse(embed.has("description"), "no empty description");

		JsonObject below = DiscordText.sessionMessage(s, List.of(), 20_000_000, List.of(), false, new DiscordText.Footer(null, null, null), false);
		JsonObject e2 = below.getAsJsonArray("embeds").get(0).getAsJsonObject();
		assertEquals(DiscordText.COLOR_DOWN, e2.get("color").getAsInt());
		assertFalse(e2.has("image"));
		assertFalse(e2.has("author"));
		assertEquals("first one", fieldValue(DiscordText.sessionMessage(s, List.of(), 0, List.of(), false, null, false), "vs average"));
	}

	@Test
	void goalBarRoundsAndClamps() {
		assertEquals("▱▱▱▱▱▱▱▱▱▱ 0%", DiscordText.bar(-1));
		assertEquals("▰▰▰▰▰▰▰▰▰▰ 100%", DiscordText.bar(1.4));
		assertEquals("▰▰▰▰▰▱▱▱▱▱ 50%", DiscordText.bar(0.5));
	}

	@Test
	void headOnlyForRealNames() {
		assertTrue(DiscordText.validIgn("Kolee_MC"));
		assertFalse(DiscordText.validIgn("a/b"));
		assertFalse(DiscordText.validIgn("averyveryverylongname"));
	}

	@Test
	void footerSkipsSwitchedOffParts() {
		assertEquals("PC LOLZ · SkyCompanion", new DiscordText.Footer(null, "", "LOLZ").text());
	}

	@Test
	void newBestNeedsAnotherSessionToBeatAndEnoughTime() {
		SessionSummary now = session("20261129-1000-aaaa", "2026-11-29T16:00:00Z", 60, 12_000_000, null);
		SessionSummary old = session("20261128-1000-bbbb", "2026-11-28T16:00:00Z", 60, 10_000_000, null);
		SessionSummary better = session("20261127-1000-cccc", "2026-11-27T16:00:00Z", 60, 13_000_000, null);
		SessionSummary fish = session("20261126-1000-dddd", "2026-11-26T16:00:00Z", 60, 50_000_000, "fishing");
		assertTrue(DiscordText.newBest(now, List.of(now, old, fish)), "fishing is not compared with mining");
		assertFalse(DiscordText.newBest(now, List.of(now, old, better)));
		assertFalse(DiscordText.newBest(now, List.of(now)), "first session is no record");
		SessionSummary shortOne = session("20261129-1100-eeee", "2026-11-29T17:00:00Z", 3, 2_000_000, null);
		assertFalse(DiscordText.newBest(shortOne, List.of(shortOne, old)));
		JsonObject msg = DiscordText.sessionMessage(now, List.of("Session recap"), 0, List.of(), true, null, false);
		assertTrue(desc(msg).startsWith("🏆 **New best coins/hr"), desc(msg));
		assertEquals(DiscordText.COLOR_BEST, msg.getAsJsonArray("embeds").get(0).getAsJsonObject().get("color").getAsInt());
	}

	@Test
	void weeksStartMondayMidnightLocal() {
		long sun = Instant.parse("2026-11-29T19:00:00Z").toEpochMilli(); // Sunday 1 PM Chicago
		assertEquals(Instant.parse("2026-11-23T06:00:00Z").toEpochMilli(), DiscordText.weekStart(sun, ZONE));
		long mon = Instant.parse("2026-11-30T06:00:00Z").toEpochMilli(); // Monday 00:00 Chicago
		assertEquals(mon, DiscordText.weekStart(mon, ZONE));
		// DST: the week before Nov 2 2026 (US clocks go back Nov 1) is still Monday 00:00 local
		long wk = DiscordText.weekStart(Instant.parse("2026-11-03T12:00:00Z").toEpochMilli(), ZONE);
		assertEquals(Instant.parse("2026-10-26T05:00:00Z").toEpochMilli(), DiscordText.previousWeek(wk, ZONE));
	}

	@Test
	void weeklyTotalsPerActivityWithChangeVsLastWeek() {
		long week = Instant.parse("2026-11-23T06:00:00Z").toEpochMilli();
		List<SessionSummary> all = List.of(
				session("20261124-1000-a", "2026-11-24T16:00:00Z", 60, 12_000_000, null),
				session("20261125-1000-b", "2026-11-25T16:00:00Z", 60, 8_000_000, null),
				session("20261126-1000-c", "2026-11-26T16:00:00Z", 30, 3_000_000, "fishing"),
				session("20261118-1000-d", "2026-11-18T16:00:00Z", 60, 8_000_000, null),
				session("20261130-1000-e", "2026-11-30T16:00:00Z", 60, 99_000_000, null));
		JsonObject msg = DiscordText.weeklyMessage(all, week, ZONE, new DiscordText.Footer(null, null, "LOLZ"), true);
		assertNotNull(msg);
		keep("weekly.json", msg);
		String title = msg.getAsJsonArray("embeds").get(0).getAsJsonObject().get("title").getAsString();
		assertEquals("📅 Weekly summary · Nov 23 – Nov 29", title);
		assertEquals("23.00M\n+188% vs last week", fieldValue(msg, "Total coins"));
		assertEquals("2h 30m", fieldValue(msg, "Time played"));
		assertEquals("3", fieldValue(msg, "Sessions"));
		assertEquals("20.00M · 2h 00m\n10.00M/hr (+25%)", fieldValue(msg, "Mining"));
		assertEquals("3.00M · 30m\n6.00M/hr", fieldValue(msg, "Fishing"));
		assertTrue(fieldValue(msg, "Best session").startsWith("11/24 10:00"), fieldValue(msg, "Best session"));
		DiscordText.WeekDays d = DiscordText.days(all, week, ZONE);
		assertEquals(12_000_000, d.coins().get(dev.tige.coaltracker.data.Activity.MINING)[1], 1);
		assertTrue(Double.isNaN(d.perHour()[0]));
		assertEquals(12_000_000, d.perHour()[1], 1);
		assertNull(DiscordText.weeklyMessage(all, Instant.parse("2026-11-09T06:00:00Z").toEpochMilli(), ZONE, null, false));
	}

	@Test
	void lateMessagesSaySo() {
		JsonObject msg = DiscordText.message("t", "d", 1, new DiscordText.Footer(null, null, "PC"), 0);
		JsonObject late = DiscordText.markedLate(msg);
		assertTrue(footer(late).endsWith("· sent late"));
		assertFalse(footer(msg).endsWith("sent late"), "original untouched");
		assertEquals(footer(late), footer(DiscordText.markedLate(late)));
	}
}
