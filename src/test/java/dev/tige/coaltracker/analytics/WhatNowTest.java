package dev.tige.coaltracker.analytics;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.analytics.WhatNow.Job;
import dev.tige.coaltracker.analytics.WhatNow.JobKind;
import dev.tige.coaltracker.analytics.WhatNow.Open;
import dev.tige.coaltracker.analytics.WhatNow.Plan;
import dev.tige.coaltracker.analytics.WhatNow.Skill;
import dev.tige.coaltracker.analytics.WhatNow.Soon;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.mayor.Terms;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/** What should I do now? (G37): waiting jobs first, then the player's own best skill. */
class WhatNowTest {
	private static final long HOUR = 3_600_000L;
	private static final double NONE = Double.NaN;

	private static SessionSummary s(String id, String activity, long minutes, double coins, double expenses) {
		return SessionSummary.fromJson(JsonParser.parseString("{\"id\":\"" + id + "\",\"activity\":\"" + activity + "\",\"startedAt\":\"2026-11-20T10:00:00Z\","
				+ "\"endedAt\":\"2026-11-20T12:00:00Z\",\"activeMs\":" + minutes * 60_000 + ",\"coins\":" + coins + ",\"expenses\":" + expenses + "}").getAsJsonObject());
	}

	private static SessionSummary mined(String id, long minutes, String key, long units) {
		return SessionSummary.fromJson(JsonParser.parseString("{\"id\":\"" + id + "\",\"activity\":\"mining\",\"startedAt\":\"2026-11-20T10:00:00Z\","
				+ "\"endedAt\":\"2026-11-20T12:00:00Z\",\"activeMs\":" + minutes * 60_000 + ",\"coins\":1,\"materials\":{\"" + key + "\":{\"units\":" + units + ",\"coins\":1}}}").getAsJsonObject());
	}

	private static Skill skill(Activity a, double perHour, Open open) {
		return new Skill(a, WhatNow.verb(a), perHour, 5, HOUR, 0, open, "");
	}

	private static Job job(JobKind k, double coins) {
		return new Job(k, k.name(), "", coins, false);
	}

	@Test
	void jobsWithAValueComeFirstBiggestFirst() {
		Plan p = WhatNow.plan(List.of(job(JobKind.DAILIES, NONE), job(JobKind.PET, NONE), job(JobKind.MINIONS, 5_000_000), job(JobKind.FORGE, 9_000_000)),
				List.of(skill(Activity.MINING, 60_000_000, Open.YES)), List.of(), 0, HOUR);
		assertEquals(List.of(JobKind.FORGE, JobKind.MINIONS, JobKind.PET, JobKind.DAILIES), p.first().stream().map(Job::kind).toList());
		assertTrue(p.later().isEmpty());
		assertEquals(9, WhatNow.minutes(p.first().get(0), p.best()), 1e-9);
	}

	@Test
	void jobsWorthLessThanTheTripCanWait() {
		// The best skill makes 1M a minute: 1.9M can wait, 2M is worth going for, no value is never called small.
		Plan p = WhatNow.plan(List.of(job(JobKind.FORGE, 1_900_000), job(JobKind.MINIONS, 2_000_000), job(JobKind.DAILIES, NONE)),
				List.of(skill(Activity.MINING, 60_000_000, Open.YES)), List.of(), 0, HOUR);
		assertEquals(List.of(JobKind.MINIONS, JobKind.DAILIES), p.first().stream().map(Job::kind).toList());
		assertEquals(List.of(JobKind.FORGE), p.later().stream().map(Job::kind).toList());
	}

	@Test
	void withoutASkillEveryJobCounts() {
		Plan p = WhatNow.plan(List.of(job(JobKind.FORGE, 10)), List.of(), List.of(), 0, HOUR);
		assertNull(p.best());
		assertEquals(1, p.first().size());
		assertTrue(Double.isNaN(WhatNow.minutes(p.first().get(0), null)));
	}

	@Test
	void aSkillThatCannotBeDoneNowGoesLast() {
		Plan p = WhatNow.plan(List.of(), List.of(skill(Activity.DIANA, 90, Open.NO), skill(Activity.FISHING, 10, Open.YES), skill(Activity.MINING, 60, Open.YES)), List.of(), 0, HOUR);
		assertEquals(List.of(Activity.MINING, Activity.FISHING, Activity.DIANA), p.skills().stream().map(Skill::activity).toList());
		assertEquals(Activity.MINING, p.best().activity());
		// Mayor not read yet: Diana is listed, but never the suggestion.
		assertEquals(Activity.MINING, WhatNow.plan(List.of(), List.of(skill(Activity.MINING, 60, Open.YES), skill(Activity.DIANA, 90, Open.UNKNOWN)), List.of(), 0, HOUR).best().activity());
		// A skill that costs more than it makes is no suggestion.
		assertNull(WhatNow.plan(List.of(), List.of(skill(Activity.DUNGEONS, -5, Open.YES)), List.of(), 0, HOUR).best());
	}

	@Test
	void onlyWhatHappensInTheChosenTimeIsListedSoonestFirst() {
		Plan p = WhatNow.plan(List.of(), List.of(), List.of(new Soon("late", 2 * HOUR + 1), new Soon("b", 2 * HOUR), new Soon("a", HOUR), new Soon("over", 0)), 0, 2 * HOUR);
		assertEquals(List.of("a", "b"), p.soon().stream().map(Soon::text).toList());
		assertEquals(30, skill(Activity.MINING, 60, Open.YES).coinsIn(HOUR / 2), 1e-9);
	}

	@Test
	void aSkillsRateIsItsNewestSessionsAfterCosts() {
		List<SessionSummary> list = new ArrayList<>();
		list.add(s("short", "slayer", 9, 1e12, 0));
		list.add(s("other", "fishing", 60, 1e12, 0));
		for (int i = 0; i < WhatNow.SESSIONS; i++) list.add(s("n" + i, "slayer", 30, 700, 200));
		list.add(s("old", "slayer", 600, 1e12, 0));
		Skill sk = WhatNow.skill(Activity.SLAYER, list, Open.YES);
		assertEquals(1000, sk.perHour(), 1e-6);
		assertEquals(WhatNow.SESSIONS, sk.sessions());
		assertEquals(5 * HOUR, sk.activeMs());
		assertEquals("", sk.note());
		assertNull(WhatNow.skill(Activity.DUNGEONS, list, Open.YES), "never played");
		assertFalse(WhatNow.skill(Activity.SLAYER, list, Open.NO).note().isEmpty());
	}

	@Test
	void miningUsesOnlySessionsLikeToday() {
		// Coal during the Fiesta paid 900/h, without it 100/h; Ruby 200/h was only mined without it.
		List<SessionSummary> list = List.of(mined("on", 60, "COAL", 900), mined("off", 60, "COAL", 100), mined("ruby", 60, "RUBY", 200));
		Function<SessionSummary, Terms.Fiesta> f = x -> x.id().equals("on") ? Terms.Fiesta.ON : Terms.Fiesta.OFF;
		var st = new MineNow.Settings(10, 10 * 60_000L, MineNow.GroupBy.MATERIAL);

		Skill off = WhatNow.mining(list, m -> 1, st, Terms.Fiesta.OFF, f).skill();
		assertEquals("Mine Ruby", off.title());
		assertEquals(200, off.perHour(), 1e-6);
		assertEquals("Mining Fiesta sessions left out", off.note());

		Skill on = WhatNow.mining(list, m -> 1, st, Terms.Fiesta.ON, f).skill();
		assertEquals("Mine Coal", on.title());
		assertEquals(900, on.perHour(), 1e-6);

		// Today unknown: every session counts, like What to Mine.
		assertEquals(500, WhatNow.mining(list, m -> 1, st, Terms.Fiesta.UNKNOWN, f).skill().perHour(), 1e-6);
		// Nothing matches today: all sessions, and the note says what to expect.
		Skill only = WhatNow.mining(list.subList(0, 1), m -> 1, st, Terms.Fiesta.OFF, f).skill();
		assertEquals(900, only.perHour(), 1e-6);
		assertTrue(only.note().contains("expect less"));
		assertNull(WhatNow.mining(List.of(), m -> 1, st, Terms.Fiesta.OFF, f));
	}
}
