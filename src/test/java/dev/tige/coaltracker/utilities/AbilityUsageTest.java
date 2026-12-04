package dev.tige.coaltracker.utilities;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.analytics.Recap;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.TextUtil;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Pickaxe ability usage analysis (2.18.0). Chat lines are from Tige's capture of 2026-11-17 11:42. */
class AbilityUsageTest {
	private static final MiningUtils.Ability R = MiningUtils.Ability.READY, A = MiningUtils.Ability.ACTIVE, C = MiningUtils.Ability.COOLDOWN;

	/** Ticks every 50 ms from {@code from} to {@code to} in one state. */
	private static void run(AbilityUsage u, long from, long to, MiningUtils.Ability st, boolean mining) {
		for (long t = from; t <= to; t += 50) u.tick(t, st, mining, "Maniac Miner");
	}

	@Test
	void falseAvailableRightAfterACastIsIgnored() {
		MiningUtils m = new MiningUtils();
		m.notifyAbility = true;
		long t0 = 1_000_000;
		m.onChat("You used your Maniac Miner Pickaxe Ability!", t0);
		m.drainNotices();
		m.onChat("Maniac Miner is now available!", t0 + 926); // 11:43:15.906 -> 11:43:16.832
		assertEquals(MiningUtils.Ability.ACTIVE, m.ability());
		assertTrue(m.drainNotices().isEmpty());
		m.onChat("Your Maniac Miner has expired!", t0 + 35_900);
		assertEquals(MiningUtils.Ability.COOLDOWN, m.ability());
		m.onChat("Maniac Miner is now available!", t0 + 97_700);
		assertEquals(MiningUtils.Ability.READY, m.ability());
		assertEquals(97_700, m.learnedCooldownMs);
		assertEquals(List.of("Maniac Miner is ready."), m.drainNotices());
	}

	@Test
	void castAndNoManaCallbacksFire() {
		MiningUtils m = new MiningUtils();
		int[] casts = {0}, mana = {0};
		m.onCast = () -> casts[0]++;
		m.onNoMana = () -> mana[0]++;
		m.onChat("Not enough mana! (Costs 881 mana)", 0);
		m.onChat("You used your Maniac Miner Pickaxe Ability!", 300);
		m.onChat("Not enough mana!", 400); // not the exact line: ignored
		assertEquals(1, casts[0]);
		assertEquals(1, mana[0]);
	}

	@Test
	void readyTimeCountsOnlyWhileMiningAndAfterTheGrace() {
		AbilityUsage u = new AbilityUsage();
		u.startSession(0);
		run(u, 0, 10_000, R, true);   // 10 s ready while mining: 7 s wasted
		run(u, 10_050, 20_000, R, false); // not mining: nothing
		u.onCast();
		run(u, 20_050, 50_000, A, true);
		run(u, 50_050, 60_000, C, true);
		run(u, 60_050, 62_000, R, true);  // 2 s: inside the grace
		u.tick(62_050, A, true, "Maniac Miner");
		u.onCast();
		assertEquals(7_000, u.wastedMs(), 100);
		assertEquals(10_000, u.longestWaitMs(), 100);
		assertEquals(2, u.casts());
	}

	@Test
	void liveEpisodeShowsWhileStillReady() {
		AbilityUsage u = new AbilityUsage();
		u.startSession(0);
		run(u, 0, 8_000, R, true);
		assertEquals(5_000, u.wastedMs(), 100);
	}

	@Test
	void blocksLostUsesTheRateDifference() {
		// 2 blocks/s with the ability, 1 block/s without, 10 s wasted -> 10 blocks lost.
		assertEquals(10.0, AbilityUsage.blocksLost(10_000, 30_000, 60, 60_000, 60), 1e-9);
		// Not enough time on one side: unknown.
		assertNull(AbilityUsage.blocksLost(10_000, 10_000, 20, 60_000, 60));
		// The ability made you slower: nothing lost, never negative.
		assertEquals(0.0, AbilityUsage.blocksLost(10_000, 30_000, 10, 60_000, 60), 1e-9);
		assertEquals(500.0, AbilityUsage.coinsLost(10.0, 50_000, 1_000), 1e-9);
		assertNull(AbilityUsage.coinsLost(10.0, 50_000, 0));
	}

	@Test
	void blocksAreSplitByAbilityState() {
		AbilityUsage u = new AbilityUsage();
		u.startSession(0);
		u.tick(0, A, true, "Maniac Miner");
		u.onBlock();
		u.onBlock();
		u.tick(50, C, true, "Maniac Miner");
		u.onBlock();
		u.tick(100, C, false, "Maniac Miner");
		u.onBlock(); // not mining: not counted
		assertEquals(2, u.abilityBlocks());
		assertEquals(1, u.otherBlocks());
	}

	@Test
	void noManaCountsOnlyWhileReadyAndMining() {
		AbilityUsage u = new AbilityUsage();
		u.startSession(0);
		u.tick(0, C, true, "");
		u.onNoMana();
		u.tick(50, R, true, "");
		u.onNoMana();
		assertEquals(1, u.noMana());
	}

	@Test
	void maxCastsRoundsUpAndNeverBelowRealCasts() {
		assertEquals(4, AbilityUsage.maxCasts(300_000, 97_000, 2));
		assertEquals(5, AbilityUsage.maxCasts(300_000, 97_000, 5));
		assertNull(AbilityUsage.maxCasts(300_000, 0, 2));
	}

	@Test
	void savedObjectRoundTripsIntoTheRecapLine() {
		AbilityUsage u = new AbilityUsage();
		u.startSession(0);
		u.tick(0, A, true, "Maniac Miner");
		u.onCast();
		for (int i = 0; i < 60; i++) u.onBlock();
		run(u, 50, 30_000, A, true);
		u.tick(30_050, C, true, "Maniac Miner");
		for (int i = 0; i < 30; i++) u.onBlock();
		run(u, 30_100, 60_000, C, true);
		run(u, 60_050, 73_000, R, true);
		u.endSession(73_050);
		JsonObject a = u.toJson(97_000, 9_000, 90);
		assertEquals(1, a.get("casts").getAsInt());
		assertEquals(1, a.get("maxCasts").getAsInt());
		assertEquals(10_000, a.get("readyUnusedMs").getAsLong(), 100);
		assertTrue(a.get("blocksLostEstimate").getAsDouble() > 0);
		assertFalse(a.get("coinsLostEstimate").isJsonNull());

		JsonObject raw = new JsonObject();
		raw.add("ability", a);
		String line = TextUtil.strip(AbilityText.recapLine(raw));
		assertTrue(line.startsWith("Ability 1/1 casts · ready unused 10s"), line);
		assertTrue(line.contains("blocks") && line.contains("coins lost"), line);
	}

	@Test
	void olderSessionsHaveNoAbilityLine() {
		assertNull(AbilityText.recapLine(new JsonObject()));
		assertNull(AbilityText.Usage.of(null));
	}

	@Test
	void recapIncludesTheAbilityLine() {
		String json = "{\"id\":\"cst-20261121-1000\",\"startedAt\":\"2026-11-21T10:00:00Z\",\"endedAt\":\"2026-11-21T11:00:00Z\","
				+ "\"activeMs\":3600000,\"coins\":1000000,\"ability\":{\"casts\":30,\"maxCasts\":36,\"readyUnusedMs\":190000,"
				+ "\"blocksLostEstimate\":140.2,\"coinsLostEstimate\":45000,\"abilityMiningMs\":1000000,\"otherMiningMs\":2500000}}";
		SessionSummary s = SessionSummary.fromJson(JsonParser.parseString(json).getAsJsonObject());
		List<String> lines = Recap.lines("Session recap", s, List.of(), List.of());
		boolean found = false;
		for (String l : lines) if (TextUtil.strip(l).equals("Ability 30/36 casts · ready unused 3m 10s · ~140 blocks, ~45.0k coins lost")) found = true;
		assertTrue(found, String.join("\n", lines));
	}

	@Test
	void recentAverageSkipsLiveAndOldSessions() {
		List<SessionSummary> list = new ArrayList<>();
		list.add(s("cst-3", "{\"casts\":10,\"maxCasts\":10,\"readyUnusedMs\":0,\"abilityMiningMs\":1800000,\"otherMiningMs\":1800000}"));
		list.add(s("cst-2", "{\"casts\":5,\"maxCasts\":10,\"readyUnusedMs\":600000,\"coinsLostEstimate\":20000,\"abilityMiningMs\":1800000,\"otherMiningMs\":1800000}"));
		list.add(SessionSummary.fromJson(JsonParser.parseString("{\"id\":\"cst-1\"}").getAsJsonObject()));
		AbilityText.Average a = AbilityText.recent(list, "cst-3");
		assertEquals(1, a.sessions());
		assertEquals(600_000, a.unusedPerHourMs(), 1e-6);
		assertEquals(0.5, a.castShare(), 1e-9);
		assertEquals(20_000, a.coinsLostPerHour(), 1e-6);
	}

	private static SessionSummary s(String id, String ability) {
		return SessionSummary.fromJson(JsonParser.parseString("{\"id\":\"" + id + "\",\"ability\":" + ability + "}").getAsJsonObject());
	}
}
