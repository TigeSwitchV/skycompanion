package dev.tige.coaltracker.diana;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DianaTest {
	@Test
	void burrowAndChainLines() {
		DianaText.Line b = DianaText.parse("You dug out a Griffin Burrow! (2/4)");
		assertEquals(DianaText.Kind.BURROW, b.kind());
		assertEquals(2, b.chainPos());
		assertEquals(4, b.chainLen());
		assertEquals(DianaText.Kind.BURROW, DianaText.parse("You dug out a Griffin Burrow! (3/8)").kind());
		DianaText.Line c = DianaText.parse("You finished the Griffin burrow chain! (4/4)");
		assertEquals(DianaText.Kind.CHAIN_DONE, c.kind());
		assertEquals(4, c.chainPos());
		assertNull(DianaText.parse("Defeat the burrow defenders in order to dig it!"));
		assertNull(DianaText.parse("You dug out a Griffin Burrow and something else"));
	}

	@Test
	void treasureLines() {
		DianaText.Line coins = DianaText.parse("Wow! You dug out 25,000 coins!");
		assertEquals(DianaText.Kind.COINS, coins.kind());
		assertEquals(25_000, coins.coins());
		assertEquals(1_000_000, DianaText.parse("You dug out 1,000,000 coins!").coins());
		DianaText.Line f = DianaText.parse("RARE DROP! You dug out a Griffin Feather!");
		assertEquals(DianaText.Kind.TREASURE, f.kind());
		assertEquals("Griffin Feather", f.item());
		assertEquals(1, f.count());
		DianaText.Line m = DianaText.parse("RARE DROP! You dug out 2x Mythos Fragment! (+120% ✯ Magic Find)");
		assertEquals("Mythos Fragment", m.item());
		assertEquals(2, m.count());
		assertEquals("Crown of Greed", DianaText.parse("RARE DROP! You dug out a Crown of Greed!").item());
	}

	@Test
	void creatureLines() {
		assertEquals(DianaText.Mob.MINOS_HUNTER, DianaText.parse("Uh oh! You dug out a Minos Hunter!").mob());
		assertEquals(DianaText.Mob.SIAMESE_LYNXES, DianaText.parse("Woah! You dug out Siamese Lynxes!").mob());
		assertEquals(DianaText.Mob.MINOTAUR, DianaText.parse("Yikes! You dug out a Minotaur!").mob());
		assertEquals(DianaText.Mob.GAIA_CONSTRUCT, DianaText.parse("Danger! You dug out a Gaia Construct!").mob());
		assertEquals(DianaText.Mob.MINOS_CHAMPION, DianaText.parse("Oi! You dug out a Minos Champion!").mob());
		assertEquals(DianaText.Mob.MINOS_INQUISITOR, DianaText.parse("Good Grief! You dug out a Minos Inquisitor!").mob());
		assertEquals(DianaText.Mob.MINOS_INQUISITOR, DianaText.parse("Good Grief! You dug out an Exalted Minos Inquisitor!").mob());
		assertEquals(DianaText.Mob.KING_MINOS, DianaText.parse("Oh no! You dug out King Minos!").mob());
		assertEquals(DianaText.Mob.SPHINX, DianaText.parse("Uh oh! You dug out a Sphinx!").mob());
		assertEquals(DianaText.Mob.CRETAN_BULL, DianaText.parse("Woah! You dug out a Blessed Cretan Bull!").mob());
		assertEquals(DianaText.Kind.MOB, DianaText.parse("Uh oh! You dug out a Harpy!").kind());
	}

	private static DianaTracker tracker() {
		DianaTracker t = new DianaTracker();
		t.priceOf = name -> switch (name) {
			case "Griffin Feather" -> 5_000;
			case "Chimera I" -> 30_000_000;
			case "Mythos Fragment" -> 100_000;
			default -> 0;
		};
		t.countedElsewhere = name -> name.equals("Griffin Feather");
		return t;
	}

	@Test
	void sessionCountsAndCarriesStartingLine() {
		DianaTracker t = tracker();
		double[] coins = {0};
		t.onCoins = v -> coins[0] += v;
		long now = 1_000_000;
		assertFalse(t.isDigging(now));
		assertTrue(t.onChat("You dug out a Griffin Burrow! (1/4)", now));
		assertTrue(t.isDigging(now));
		t.startSession(now + 50);
		assertEquals(1, t.burrows());
		t.onChat("Uh oh! You dug out a Minos Hunter!", now + 10_000);
		t.onChat("Good Grief! You dug out a Minos Inquisitor!", now + 20_000);
		t.onChat("RARE DROP! Chimera I (+250% ✯ Magic Find)", now + 60_000);
		t.onChat("RARE DROP! You dug out a Griffin Feather!", now + 70_000);
		t.onChat("Wow! You dug out 10,000 coins!", now + 80_000);
		t.onChat("RARE DROP! You dug out 2x Mythos Fragment!", now + 85_000);
		t.onChat("You finished the Griffin burrow chain! (4/4)", now + 90_000);
		// 1 start burrow + 1 chain finished line; the treasure and creature lines are the first dig of
		// burrows whose second dig was not in this test, so they add no burrow (3.66.0 double-count fix).
		assertEquals(2, t.burrows());
		assertEquals(1, t.chains());
		assertEquals(3, t.treasures());
		assertEquals(2, t.mobCount());
		assertEquals(1, t.mob(DianaText.Mob.MINOS_INQUISITOR));
		assertEquals(10_000, t.coinsDug());
		// Feather counted from the inventory, not its chat line; Chimera and fragments valued from chat.
		assertEquals(30_200_000, t.dropCoins(), 0.5);
		assertEquals(30_210_000, coins[0], 0.5);
		assertEquals(0, t.sinceLast(DianaText.Mob.MINOS_INQUISITOR));
		assertEquals(2, t.sinceLast(DianaText.Mob.SPHINX));
		assertEquals(2L, t.toJson().getAsJsonObject("mobs").entrySet().stream().mapToLong(e -> e.getValue().getAsLong()).sum());
	}

	@Test
	void dropLinesOnlyWhileDigging() {
		DianaTracker t = tracker();
		t.startSession(0);
		assertFalse(t.onChat("RARE DROP! Chimera I", 1000));
		assertEquals(0, t.dropCoins(), 0.0);
	}

	@Test
	void endsAfterEndMinutes() {
		DianaTracker t = tracker();
		t.endMinutes = () -> 5;
		t.onChat("You dug out a Griffin Burrow! (1/4)", 1);
		assertTrue(t.activeNow(60_000));
		assertFalse(t.activeNow(3 * 60_000));
		assertTrue(t.isDigging(4 * 60_000));
		assertFalse(t.isDigging(6 * 60_000));
	}

	@Test
	void sinceCountersSaveAndLoad() {
		DianaTracker t = tracker();
		t.onChat("Uh oh! You dug out a Minos Hunter!", 0);
		t.onChat("Uh oh! You dug out a Minos Hunter!", 1);
		Map<String, Long> saved = t.saved();
		assertEquals(2L, saved.get("inquisitor"));
		DianaTracker u = new DianaTracker();
		u.load(saved);
		assertEquals(2, u.sinceLast(DianaText.Mob.MINOS_INQUISITOR));
		assertEquals(-1, new DianaTracker().sinceLast(DianaText.Mob.KING_MINOS));
	}

	@Test
	void eachBurrowCountsOnceAlthoughDugTwice() {
		DianaTracker t = tracker();
		t.startSession(0);
		// A full 4-burrow chain: start, a mob burrow (dug twice), a treasure burrow (dug twice), the last treasure.
		t.onChat("You dug out a Griffin Burrow! (1/4)", 1_000);
		t.onChat("Uh oh! You dug out a Minos Hunter!", 2_000);
		t.onChat("You dug out a Griffin Burrow! (2/4)", 3_000);
		t.onChat("Wow! You dug out 5,000 coins!", 4_000);
		t.onChat("You dug out a Griffin Burrow! (3/4)", 5_000);
		t.onChat("RARE DROP! You dug out a Griffin Feather!", 6_000);
		t.onChat("You finished the Griffin burrow chain! (4/4)", 6_001);
		assertEquals(4, t.burrows());
		assertEquals(1, t.chains());
		assertEquals(2, t.treasures());
		assertEquals(1, t.mobCount());
		assertEquals(5_000, t.coinsDug());
	}
}
