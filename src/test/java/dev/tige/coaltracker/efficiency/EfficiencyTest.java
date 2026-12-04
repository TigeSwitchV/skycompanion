package dev.tige.coaltracker.efficiency;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EfficiencyTest {
	/** Drives a tracker the way the game does: a tick every 50 ms. */
	static final class Sim {
		final ActivityTracker t = new ActivityTracker();
		final List<String> log = new ArrayList<>();
		long now = 1_000_000;
		boolean inArea = true, paused = false, focused = true, attack = false, hook = true, hasPos = true;
		ScreenKind screen = ScreenKind.NONE;
		String label = null;
		double x, y, z;
		/** Blocks per tick to move while {@link #step} runs. */
		double speed = 0;

		Sim() {
			t.log = log::add;
			t.method = () -> method;
			t.startSession(now, 0);
		}

		void tick() {
			x += speed;
			t.tick(new ActivitySignals(now, inArea, paused, screen, label, focused, hasPos, x, y, z, attack, hook));
		}

		/** Advances time in 50 ms ticks. */
		void step(long ms) {
			for (long e = 0; e < ms; e += 50) {
				now += 50;
				tick();
			}
		}

		/** Whether mined blocks are coal ore. */
		boolean coal = false;
		/** Block id mined instead of the coal flag, when set. */
		String block = null;
		/** The session's mining method. */
		dev.tige.coaltracker.data.MiningMethod method = dev.tige.coaltracker.data.MiningMethod.COAL;

		/** Mines {@code n} blocks, one every {@code every} ms, holding attack. */
		void mine(int n, long every) {
			attack = true;
			for (int i = 0; i < n; i++) {
				step(every);
				if (block != null) t.onBlockBroken(now, block);
				else t.onBlockBroken(now, coal);
			}
			attack = false;
		}

		List<ActivityInterval> iv() {
			return t.intervals(now);
		}

		long ms(ActivityType type) {
			long s = 0;
			for (ActivityInterval i : iv()) if (i.type == type) s += i.duration();
			return s;
		}

		EfficiencyStats stats() {
			return EfficiencyCalculator.of(t, now, 0, 0);
		}
	}

	/** Intervals are in order, never overlap, and add up exactly to tracked time. */
	static void checkInvariants(Sim s) {
		List<ActivityInterval> list = s.iv();
		long sum = 0;
		for (int i = 0; i < list.size(); i++) {
			ActivityInterval a = list.get(i);
			assertTrue(a.end >= a.start, "negative interval " + a);
			assertTrue(a.duration() > 0, "empty interval kept " + a);
			if (i > 0) assertTrue(a.start >= list.get(i - 1).end, "overlap " + list.get(i - 1) + " / " + a);
			sum += a.duration();
		}
		assertEquals(s.t.trackedMs(s.now), sum, "intervals must add up to tracked time");
		EfficiencyStats st = s.stats();
		assertEquals(st.totalMs(), sum);
		long byType = 0;
		for (ActivityType t : ActivityType.values()) byType += st.ms(t);
		assertEquals(sum, byType);
		if (sum > 0) {
			double pct = 0;
			for (ActivityType t : ActivityType.values()) pct += st.percent(t);
			assertEquals(100.0, pct, 1e-9);
		}
	}

	@Test
	void nothingIsTrackedBeforeTheFirstBlock() {
		Sim s = new Sim();
		s.speed = 0.5;
		s.step(20_000);
		assertFalse(s.t.isRunning());
		assertEquals(0, s.t.trackedMs(s.now));
		assertTrue(s.iv().isEmpty());
		checkInvariants(s);
	}

	@Test
	void miningBurstRunsFromAttackStartToLastBlock() {
		Sim s = new Sim();
		long attackStart = s.now + 50;
		s.mine(20, 500); // 20 blocks, one every 0.5 s
		long lastBreak = s.now;
		s.step(10_000);  // stand still
		List<ActivityInterval> list = s.iv();
		ActivityInterval first = list.get(0);
		assertEquals(ActivityType.ACTIVE_MINING, first.type);
		assertEquals(Confidence.CONFIRMED, first.confidence);
		assertEquals(attackStart, first.start, "burst starts when attack began on the first block");
		assertEquals(lastBreak, first.end, "mining ends at the last block, not when the timeout runs out");
		assertEquals(20, first.blocks);
		assertEquals(1, s.t.bursts().size());
		assertEquals(20, s.t.bursts().get(0).blocks);
		assertEquals(500.0, s.stats().avgBreakIntervalMs(), 1e-9);
		checkInvariants(s);
	}

	@Test
	void holdingAttackIsNotMining() {
		Sim s = new Sim();
		s.mine(3, 500);
		s.attack = true; // keeps swinging but nothing breaks
		s.step(20_000);
		s.attack = false;
		long active = s.ms(ActivityType.ACTIVE_MINING);
		assertEquals(1_450, active); // attack start to the third block, nothing after
		boolean sawHolding = false;
		for (ActivityInterval i : s.iv()) if (i.type == ActivityType.UNKNOWN && "Holding attack, no blocks breaking".equals(i.label)) sawHolding = true;
		assertTrue(sawHolding);
		checkInvariants(s);
	}

	@Test
	void movingWhileMiningStaysMining() {
		Sim s = new Sim();
		s.speed = 0.3; // walking along the vein
		s.mine(40, 400);
		assertEquals(1, s.iv().size());
		assertEquals(ActivityType.ACTIVE_MINING, s.iv().get(0).type);
		assertTrue(s.iv().get(0).distance > 0);
		checkInvariants(s);
	}

	@Test
	void travelBetweenVeinsIsTraveling() {
		Sim s = new Sim();
		s.mine(10, 500);
		s.speed = 0.25; // 5 blocks a second
		s.step(20_000);
		s.speed = 0;
		s.mine(10, 500);
		long travel = s.ms(ActivityType.TRAVELING);
		assertTrue(travel > 15_000 && travel <= 20_100, "travel " + travel);
		EfficiencyStats st = s.stats();
		assertTrue(st.travelDistance() > 60, "distance " + st.travelDistance());
		assertNotNull(st.travelSpeed());
		assertEquals(2, st.burstCount());
		assertNotNull(st.avgGapBetweenBurstsMs());
		checkInvariants(s);
	}

	@Test
	void aShortGapDoesNotSplitABurstButALongOneDoes() {
		Sim s = new Sim();
		s.mine(5, 500);
		s.step(3_000);   // under the 5 s timeout
		s.mine(5, 500);
		assertEquals(1, s.t.bursts().size());
		s.step(8_000);   // over it
		s.mine(5, 500);
		assertEquals(2, s.t.bursts().size());
		checkInvariants(s);
	}

	@Test
	void inventoryMenusAreConfirmedInventoryTime() {
		Sim s = new Sim();
		s.mine(5, 500);
		s.screen = ScreenKind.INVENTORY;
		s.label = "Mining Sack";
		s.step(6_000);
		s.screen = ScreenKind.NONE;
		s.mine(5, 500);
		s.screen = ScreenKind.INVENTORY;
		s.label = "Inventory";
		s.step(2_000);
		s.screen = ScreenKind.NONE;
		s.mine(2, 500);
		assertEquals(2, s.t.inventoryOpens());
		long inv = s.ms(ActivityType.INVENTORY_MANAGEMENT);
		assertTrue(inv >= 8_000 && inv <= 9_000, "inventory " + inv);
		for (ActivityInterval i : s.iv()) if (i.type == ActivityType.INVENTORY_MANAGEMENT) assertEquals(Confidence.CONFIRMED, i.confidence);
		checkInvariants(s);
	}

	@Test
	void otherAndUnknownMenusAreNotInventory() {
		Sim s = new Sim();
		s.mine(3, 500);
		s.screen = ScreenKind.OTHER_KNOWN;
		s.label = "Commissions";
		s.step(4_000);
		s.screen = ScreenKind.UNKNOWN;
		s.label = "Some Mod Screen";
		s.step(4_000);
		s.screen = ScreenKind.NONE;
		s.mine(3, 500);
		assertEquals(0, s.ms(ActivityType.INVENTORY_MANAGEMENT));
		assertTrue(s.ms(ActivityType.OTHER) >= 4_000);
		assertTrue(s.ms(ActivityType.UNKNOWN) >= 4_000);
		EfficiencyStats st = s.stats();
		assertTrue(st.coveragePercent() < 100);
		checkInvariants(s);
	}

	@Test
	void standingStillBecomesIdleAfterTheThreshold() {
		Sim s = new Sim();
		s.mine(5, 500);
		long lastBreak = s.now;
		s.step(60_000);
		List<ActivityInterval> list = s.iv();
		ActivityInterval gap = list.get(1), idle = list.get(2);
		assertEquals(ActivityType.UNKNOWN, gap.type, "a short pause is not called idle");
		assertEquals(lastBreak, gap.start);
		assertEquals(ActivityType.IDLE, idle.type);
		assertEquals(Confidence.ESTIMATED, idle.confidence);
		assertEquals(lastBreak + 30_000, idle.start, 50, "idle is backdated to when stillness passed the threshold");
		checkInvariants(s);
	}

	@Test
	void gameInTheBackgroundIsConfirmedIdle() {
		Sim s = new Sim();
		s.mine(3, 500);
		s.focused = false;
		s.step(10_000);
		s.focused = true;
		s.mine(3, 500);
		boolean found = false;
		for (ActivityInterval i : s.iv())
			if (i.type == ActivityType.IDLE && i.confidence == Confidence.CONFIRMED) found = true;
		assertTrue(found);
		checkInvariants(s);
	}

	@Test
	void aShortEstimatedBlipIsAbsorbed() {
		Sim s = new Sim();
		s.mine(3, 500);
		s.step(8_000);          // pause: unknown
		s.speed = 0.5;
		s.step(150);            // a step or two (not travel: the window total stays small)
		s.speed = 0;
		s.step(1_000);
		int before = s.iv().size();
		assertEquals(2, before, "mining, then one unknown pause");
		checkInvariants(s);
	}

	@Test
	void pausesAfterFiveMinutesWithoutMiningAndDropsTheIdleTail() {
		Sim s = new Sim();
		s.mine(10, 500);
		long lastBreak = s.now;
		s.step(6 * 60_000);
		assertFalse(s.t.isRunning());
		assertEquals(0, s.ms(ActivityType.IDLE), "idle right before the pause is the start of a break");
		assertEquals(lastBreak + 30_000, s.iv().get(s.iv().size() - 1).end, 50);
		assertTrue(s.t.awayMs(s.now) > 5 * 60_000);
		s.mine(10, 500); // back to work: tracker restarts
		assertTrue(s.t.isRunning());
		assertEquals(2, s.t.spans());
		checkInvariants(s);
	}

	@Test
	void leavingTheAreaStopsAtTheMomentYouLeft() {
		Sim s = new Sim();
		s.mine(10, 500);
		s.step(2_000);
		s.screen = ScreenKind.LOADING; // warp out
		s.step(3_000);
		s.screen = ScreenKind.NONE;
		s.inArea = false;
		long left = s.now + 50;
		s.step(10_000);
		assertFalse(s.t.isRunning());
		assertEquals(0, s.ms(ActivityType.WAITING), "the warp out's loading screen is not counted");
		List<ActivityInterval> list = s.iv();
		assertTrue(list.get(list.size() - 1).end < left);
		checkInvariants(s);
	}

	@Test
	void aLobbySwapInsideTheHollowsCountsAsWaiting() {
		Sim s = new Sim();
		s.mine(10, 500);
		s.screen = ScreenKind.LOADING;
		s.step(4_000);
		s.screen = ScreenKind.NONE;
		s.inArea = false; // area not detected yet in the new lobby
		s.step(2_000);
		s.inArea = true;
		s.mine(10, 500);
		assertTrue(s.t.isRunning());
		assertTrue(s.ms(ActivityType.WAITING) >= 4_000);
		checkInvariants(s);
	}

	@Test
	void pausingTheSessionStopsTheTracker() {
		Sim s = new Sim();
		s.mine(5, 500);
		s.paused = true;
		s.step(5_000);
		assertFalse(s.t.isRunning());
		checkInvariants(s);
	}

	@Test
	void withoutTheBlockHookHoldingAttackIsEstimatedMining() {
		Sim s = new Sim();
		s.hook = false;
		s.attack = true;
		s.step(10_000);
		s.attack = false;
		s.step(10_000);
		assertTrue(s.t.isRunning());
		ActivityInterval first = s.iv().get(0);
		assertEquals(ActivityType.ACTIVE_MINING, first.type);
		assertEquals(Confidence.ESTIMATED, first.confidence);
		checkInvariants(s);
	}

	@Test
	void endingTheSessionClosesEverything() {
		Sim s = new Sim();
		s.mine(10, 500);
		s.step(3_000);
		s.t.endSession(s.now);
		assertFalse(s.t.isRunning());
		long tracked = s.t.trackedMs(s.now);
		s.step(10_000);
		assertEquals(tracked, s.t.trackedMs(s.now));
		checkInvariants(s);
	}

	@Test
	void manyShortIntervalsAreFoldedWithoutLosingTime() {
		Sim s = new Sim();
		s.mine(2, 500);
		for (int i = 0; i < 3_000; i++) {
			s.screen = ScreenKind.INVENTORY;
			s.step(100);
			s.screen = ScreenKind.OTHER_KNOWN;
			s.step(100);
			if (i % 50 == 0) s.t.onBlockBroken(s.now); // keep the tracker from pausing
		}
		assertTrue(s.iv().size() <= ActivityTracker.MAX_INTERVALS + 1);
		assertTrue(s.t.folded() > 0);
		checkInvariants(s);
	}

	@Test
	void emptyAndZeroDataGiveNoNumbersNotErrors() {
		EfficiencyStats st = EfficiencyCalculator.compute(List.of(), List.of(), 0, 0, 0, 0, 0);
		assertEquals(0, st.totalMs());
		assertNull(st.downtimePercent());
		assertNull(st.coveragePercent());
		assertNull(st.blocksPerActiveMinute());
		assertNull(st.profitPerActiveHour());
		assertNull(st.avgBurstMs());
		assertNull(st.percent(ActivityType.IDLE));
		assertFalse(EfficiencyText.report(st, null, false, false, 0).isEmpty());
	}

	@Test
	void formulasMatchTheDefinitions() {
		List<ActivityInterval> list = new ArrayList<>();
		long t = 0;
		Object[][] spec = {{ActivityType.ACTIVE_MINING, Confidence.CONFIRMED, 30 * 60_000L}, {ActivityType.TRAVELING, Confidence.ESTIMATED, 10 * 60_000L},
				{ActivityType.INVENTORY_MANAGEMENT, Confidence.CONFIRMED, 5 * 60_000L}, {ActivityType.IDLE, Confidence.ESTIMATED, 10 * 60_000L},
				{ActivityType.UNKNOWN, Confidence.UNKNOWN, 5 * 60_000L}};
		for (Object[] row : spec) {
			ActivityInterval i = new ActivityInterval((ActivityType) row[0], (Confidence) row[1], t, null);
			t += (Long) row[2];
			i.end = t;
			list.add(i);
		}
		// 1 hour tracked, 30 minutes active, 3,000 blocks, 1.2M coins
		EfficiencyStats st = EfficiencyCalculator.compute(list, List.of(), 3_000, 6_000, 1_200_000, 600_000, 4);
		assertEquals(3_600_000, st.totalMs());
		assertEquals(50.0, st.percent(ActivityType.ACTIVE_MINING), 1e-9);
		assertEquals(50.0, st.downtimePercent(), 1e-9);
		assertEquals(100.0 * 55 / 60, st.coveragePercent(), 1e-9);
		assertEquals(100.0, st.blocksPerActiveMinute(), 1e-9);
		assertEquals(50.0, st.blocksPerTotalMinute(), 1e-9);
		assertEquals(2_400_000, st.profitPerActiveHour(), 1e-6);
		assertEquals(1_200_000, st.profitPerTotalHour(), 1e-6);
		assertEquals(12_000, st.itemsPerActiveHour(), 1e-9);
		assertEquals(6_000, st.itemsPerTotalHour(), 1e-9);
		assertEquals(600_000, st.awayMs());
	}

	@Test
	void screensAreSortedByTitle() {
		assertEquals(ScreenKind.INVENTORY, ScreenClassifier.classify("InventoryScreen", true, "Crafting").kind());
		assertEquals(ScreenKind.INVENTORY, ScreenClassifier.classify("ContainerScreen", true, "Mining Sack").kind());
		assertEquals(ScreenKind.INVENTORY, ScreenClassifier.classify("ContainerScreen", true, "Sack of Sacks").kind());
		assertEquals(ScreenKind.INVENTORY, ScreenClassifier.classify("ContainerScreen", true, "Storage").kind());
		assertEquals(ScreenKind.INVENTORY, ScreenClassifier.classify("ContainerScreen", true, "Ender Chest (1/9)").kind());
		assertEquals(ScreenKind.INVENTORY, ScreenClassifier.classify("ContainerScreen", true, "View Stash").kind());
		assertEquals(ScreenKind.OTHER_KNOWN, ScreenClassifier.classify("ContainerScreen", true, "SkyBlock Menu").kind());
		assertEquals(ScreenKind.OTHER_KNOWN, ScreenClassifier.classify("ContainerScreen", true, "Commissions").kind());
		assertEquals(ScreenKind.OTHER_KNOWN, ScreenClassifier.classify("ContainerScreen", true, "Coal Collection").kind());
		assertEquals(ScreenKind.UNKNOWN, ScreenClassifier.classify("ContainerScreen", true, "Mystery Box").kind());
		assertEquals(ScreenKind.LOADING, ScreenClassifier.classify("LevelLoadingScreen", false, "").kind());
		assertEquals(ScreenKind.PAUSE, ScreenClassifier.classify("PauseScreen", false, "Game Menu").kind());
		assertEquals(ScreenKind.OTHER_KNOWN, ScreenClassifier.classify("ChatScreen", false, "").kind());
		assertEquals(ScreenKind.UNKNOWN, ScreenClassifier.classify("SkyHanniConfigScreen", false, "").kind());
	}

	@Test
	void efficiencyIsUptimeTimesCoalShare() {
		Sim s = new Sim();
		s.coal = true;
		s.mine(15, 300);
		s.coal = false;
		s.mine(45, 300);
		assertEquals(60, s.t.blocks());
		assertEquals(15, s.t.coalBlocks());
		assertEquals(25.0, EfficiencyCalculator.coalSharePercent(s.t.blocks(), s.t.coalBlocks()), 1e-9);
		long active = s.ms(ActivityType.ACTIVE_MINING), total = s.t.trackedMs(s.now);
		Double eff = EfficiencyCalculator.efficiencyPercent(active, total, s.t.blocks(), s.t.coalBlocks());
		assertEquals(EfficiencyCalculator.share(active, total) * 0.25, eff, 1e-9);
		assertNull(EfficiencyCalculator.efficiencyPercent(active, total, 0, 0));
		assertNull(EfficiencyCalculator.efficiencyPercent(0, 0, 10, 5));
		s.t.endSession(s.now);
		s.t.startSession(s.now, 0);
		assertEquals(0, s.t.coalBlocks());
		assertTrue(EfficiencyCalculator.isCoalOre("coal_ore"));
		assertTrue(EfficiencyCalculator.isCoalOre("deepslate_coal_ore"));
		assertFalse(EfficiencyCalculator.isCoalOre("stone"));
	}

	@Test
	void efficiencyIsTimeSpentBreakingTheMethodsBlocks() {
		Sim s = new Sim();
		s.method = dev.tige.coaltracker.data.MiningMethod.GEMSTONES;
		s.block = "lime_stained_glass";
		s.mine(10, 1_000); // ~10 s on gems (first block from attack start)
		s.block = "stone";
		s.mine(10, 1_000); // 10 s on Hard Stone
		long gem = s.t.methodMs(dev.tige.coaltracker.data.MiningMethod.GEMSTONES);
		assertEquals(10_000, gem, 100);
		assertEquals(10, s.t.methodBlocks(dev.tige.coaltracker.data.MiningMethod.GEMSTONES));
		long total = 0;
		for (long v : s.t.msByType(s.now)) total += v;
		Double pct = EfficiencyCalculator.methodEfficiencyPercent(gem, total, s.t.method.get());
		assertEquals(50.0, pct, 1.0);
		// A long gap is a new burst: the time before attack started is not counted.
		s.block = "lime_stained_glass";
		s.step(20_000);
		s.mine(1, 500);
		assertEquals(10_500, s.t.methodMs(dev.tige.coaltracker.data.MiningMethod.GEMSTONES), 100);
	}
}
