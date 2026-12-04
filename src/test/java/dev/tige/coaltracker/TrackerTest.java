package dev.tige.coaltracker;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.Tracker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pins down how 1.3.0 counts, so later restructuring can be checked against it. */
class TrackerTest {
	private static final Material MAT_COAL = MaterialRegistry.byKey("COAL");
	private static final int COAL = 0, STONE = 1;
	private Tracker t;
	private long now;

	@BeforeEach
	void setUp() {
		t = new Tracker();
		now = 1_000_000;
		t.clock = () -> now;
		t.price = m -> m == MAT_COAL ? 2.0 : 0.5;
	}

	private static long[] units(long coal, long stone) {
		long[] u = new long[MaterialRegistry.size()];
		u[COAL] = coal;
		u[STONE] = stone;
		return u;
	}

	private void inv(long coal, long stone, boolean menuOpen) {
		now += 50;
		t.onInventory(units(coal, stone), menuOpen, now);
	}

	@Test
	void firstInventoryReadingIsBaselineOnly() {
		inv(500, 100, false);
		assertEquals(0, t.session.units[COAL]);
		assertEquals(0, t.session.units[STONE]);
	}

	@Test
	void inventoryGainCountsForSessionAndLifetimeWithCoins() {
		inv(0, 0, false);
		inv(10, 4, false);
		assertEquals(10, t.session.units[COAL]);
		assertEquals(4, t.session.units[STONE]);
		assertEquals(10, t.lifetime.units[COAL]);
		assertEquals(10 * 2.0 + 4 * 0.5, t.session.coins, 1e-9);
		assertEquals(t.session.coins, t.lifetime.coins, 1e-9);
		assertTrue(t.dirty);
	}

	@Test
	void gainsWhileAMenuIsOpenAndShortlyAfterAreIgnored() {
		inv(0, 0, false);
		inv(64, 0, true);              // taken from a chest
		for (int i = 0; i < 9; i++) inv(64 + i + 1, 0, false); // still inside the 10 tick grace period
		assertEquals(0, t.session.units[COAL]);
		inv(73, 0, false);             // grace period ends on this tick, nothing new
		inv(80, 0, false);
		assertEquals(7, t.session.units[COAL]);
	}

	@Test
	void sackGainAfterInventoryLossIsNotCountedTwice() {
		inv(0, 0, false);
		inv(160, 0, false);            // mined 160 coal
		inv(0, 0, false);              // it moved into the sack
		t.onSackGain(units(160, 0));
		assertEquals(160, t.session.units[COAL]);
		t.onSackGain(units(40, 0));    // a later, genuinely new sack gain
		assertEquals(200, t.session.units[COAL]);
	}

	@Test
	void outflowCreditExpiresAfter45Seconds() {
		inv(0, 0, false);
		inv(100, 0, false);
		inv(0, 0, false);
		now += 46_000;
		t.onSackGain(units(100, 0));
		assertEquals(200, t.session.units[COAL]);
	}

	@Test
	void sackGainOfOneMaterialIsNotOffsetByAnother() {
		inv(0, 0, false);
		inv(0, 50, false);
		inv(0, 0, false);
		t.onSackGain(units(30, 0));
		assertEquals(30, t.session.units[COAL]);
		assertEquals(50, t.session.units[STONE]);
	}

	// ---- Material stash (1.5.0: exact menu readings; the old "credit the last material" guess is gone)

	@Test
	void stashTotalAloneNeverCreditsAMaterial() {
		t.onSackGain(units(0, 5));
		t.onStashTotal(100);
		t.onStashTotal(130);
		assertEquals(5, t.session.units[STONE]);
		assertEquals(0, t.session.units[COAL]);
		assertEquals(30, t.unresolvedStashItems());
	}

	@Test
	void firstStashReadingIsOnlyAStartingPoint() {
		t.onStashSnapshot(units(68_148, 5_845_134), 6_107_809);
		assertEquals(0, t.session.units[COAL]);
		assertEquals(0, t.session.units[STONE]);
		assertTrue(t.hasStashBaseline());
		assertEquals(0, t.unresolvedStashItems());
	}

	@Test
	void growthBetweenTwoStashReadingsIsCountedPerMaterial() {
		t.onStashSnapshot(units(68_148, 5_845_134), 6_107_809);
		t.onStashSnapshot(units(68_948, 5_855_134), 6_118_609);
		assertEquals(800, t.session.units[COAL]);
		assertEquals(10_000, t.session.units[STONE]);
		assertEquals(800, t.session.bySource[COAL][Events.Source.MATERIAL_STASH.ordinal()]);
		assertEquals(0, t.session.bySource[COAL][Events.Source.INVENTORY.ordinal()]);
		t.onStashSnapshot(units(68_948, 5_855_134), 6_118_609); // reading again adds nothing
		assertEquals(800, t.session.units[COAL]);
	}

	@Test
	void aShrinkingStashAddsNothing() {
		t.onStashSnapshot(units(1_000, 0), 1_000);
		t.onStashSnapshot(units(200, 0), 200); // sold or moved elsewhere
		assertEquals(0, t.session.units[COAL]);
	}

	@Test
	void itemsPickedUpFromTheStashAreNotCountedAsNewInventoryGains() {
		inv(0, 0, false);
		t.onStashPickup(287);
		inv(200, 0, false);            // 200 of the 287 were coal
		assertEquals(0, t.session.units[COAL]);
		now += 2_500;                  // the rest were other items; the allowance lapses
		inv(250, 0, false);
		assertEquals(50, t.session.units[COAL]);
	}

	@Test
	void pickupsAreAddedBackWhenMeasuringStashGrowth() {
		t.onStashSnapshot(units(1_000, 0), 1_000);
		inv(0, 0, false);
		t.onStashPickup(300);
		inv(300, 0, false);            // 300 coal moved from stash to inventory
		assertEquals(0, t.session.units[COAL]);
		t.onStashSnapshot(units(900, 0), 900); // 1000 - 300 picked up + 200 newly overflowed
		assertEquals(200, t.session.units[COAL]);
		assertEquals(200, t.session.bySource[COAL][Events.Source.MATERIAL_STASH.ordinal()]);
	}

	@Test
	void unresolvedCountsStashGrowthUntilTheMenuIsRead() {
		t.onStashSnapshot(units(1_000, 0), 1_000);
		inv(0, 0, false);
		t.onStashPickup(287);
		inv(287, 0, false);            // the 287 coal arrive in the inventory
		t.onStashTotal(1_213);         // "You still have 1,213 materials": 713 left + 500 new
		assertEquals(500, t.unresolvedStashItems());
		t.onStashSnapshot(units(1_213, 0), 1_213);
		assertEquals(0, t.unresolvedStashItems());
		assertEquals(500, t.session.units[COAL]);
	}

	// ---- Sack removals

	@Test
	void aSackWithdrawalMatchingOneInventoryGainIsUncounted() {
		inv(0, 0, false);
		inv(37, 0, false);             // mined
		inv(37 + 64, 0, false);        // /gfs coal 64
		assertEquals(101, t.session.units[COAL]);
		t.onSackRemoval(units(64, 0));
		assertEquals(37, t.session.units[COAL]);
		assertEquals(37 * 2.0, t.session.coins, 1e-9);
		assertEquals(37, t.lifetime.units[COAL]);
		t.onSackRemoval(units(64, 0)); // nothing left to match
		assertEquals(37, t.session.units[COAL]);
	}

	@Test
	void aSackRemovalWithNoMatchingInventoryGainChangesNothing() {
		inv(0, 0, false);
		inv(37, 0, false);
		t.onSackRemoval(units(5_000, 0)); // sold straight from the sack
		assertEquals(37, t.session.units[COAL]);
	}

	@Test
	void everyGainIsReportedWithItsSource() {
		java.util.List<Events.CollectionGain> gains = new java.util.ArrayList<>();
		t.onGain = gains::add;
		inv(0, 0, false);
		inv(7, 0, false);
		t.onSackGain(units(0, 3));
		t.onStashSnapshot(units(0, 10), 10);
		t.onStashSnapshot(units(0, 12), 12);
		assertEquals(3, gains.size());
		assertEquals(Events.Source.INVENTORY, gains.get(0).source());
		assertEquals(7, gains.get(0).units());
		assertEquals(14.0, gains.get(0).coins(), 1e-9);
		assertEquals(Events.Source.SACKS, gains.get(1).source());
		assertEquals(Events.Source.MATERIAL_STASH, gains.get(2).source());
		assertEquals(2, gains.get(2).units());
	}

	@Test
	void pausedTrackerCountsNothing() {
		t.paused = true;
		t.onSackGain(units(10, 10));
		assertEquals(0, t.session.units[COAL]);
		t.paused = false;
		t.onSackGain(units(10, 0));
		assertEquals(10, t.session.units[COAL]);
	}

	@Test
	void resetClearsSessionButKeepsLifetime() {
		t.onSackGain(units(10, 0));
		t.reset();
		assertEquals(0, t.session.units[COAL]);
		assertEquals(0, t.session.coins, 1e-9);
		assertEquals(10, t.lifetime.units[COAL]);
	}

	@Test
	void idleUntilActivityThenIdleAgainAfterTimeout() {
		Config cfg = new Config();
		assertTrue(t.isIdle(cfg));
		inv(0, 0, false);
		inv(1, 0, false);
		assertFalse(t.isIdle(cfg));
		now += 30_001;
		assertTrue(t.isIdle(cfg));
	}
}
