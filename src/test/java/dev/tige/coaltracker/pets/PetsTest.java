package dev.tige.coaltracker.pets;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PetsTest {
	/** capture-20261129-171135 (kolee-laptop), tab list as the mod gets it: in no fixed order. */
	static final List<String> TAB = List.of("✔ Rescue Mission", "Area: Crimson Isle", "[Lvl 93] Flying Fish", "Server: mini72CR",
			"Info", "Pet:", "SB Level: [387] 22/100 XP", "Mage Reputation:", "|||||||||||||||||||||||||||||||||| (80.6%)",
			"Players (12)", "1,107,190.9/1.2M XP (92.9%)", "Profile: Grapes");

	@Test
	void tableTotals() {
		assertEquals(25_353_230L, PetLevels.totalMax(PetLevels.Rarity.LEGENDARY, "Flying Fish"));
		assertEquals(5_624_785L, PetLevels.totalMax(PetLevels.Rarity.COMMON, "Rabbit"));
		assertEquals(1_191_700L, PetLevels.need(PetLevels.Rarity.LEGENDARY, "Flying Fish", 93));
		assertEquals(200, PetLevels.maxLevel("Golden Dragon"));
		assertEquals(25_353_230L + 100 * 1_886_700L, PetLevels.totalMax(PetLevels.Rarity.LEGENDARY, "Golden Dragon"));
		assertEquals(1_886_700L, PetLevels.need(PetLevels.Rarity.COMMON, "Golden Dragon", 150));
		assertEquals(0, PetLevels.need(PetLevels.Rarity.LEGENDARY, "Scatha", 100));
	}

	@Test
	void readsCaptureTab() {
		PetText.Reading r = PetText.fromTab(TAB);
		assertNotNull(r);
		assertEquals("Flying Fish", r.name());
		assertEquals(93, r.level());
		assertEquals(1_107_190.9, r.xp(), 0.01);
		assertFalse(r.max());
		assertEquals(PetLevels.Rarity.LEGENDARY, PetLevels.rarityFromNeed(r.name(), r.level(), r.shownNeed()));
		assertEquals(PetLevels.Rarity.EPIC, PetLevels.rarityFromNeed("Squid", 93, 861_700));
	}

	@Test
	void maxAndNoPet() {
		PetText.Reading r = PetText.fromTab(List.of("Pet:", "[Lvl 100] Scatha", "MAX LEVEL"));
		assertTrue(r.max());
		assertEquals("Scatha", r.name());
		assertNull(PetText.fromTab(List.of("Pet:", "Area: Hub")));
		// A Golden Dragon at 100 is not max.
		PetText.Reading g = PetText.fromTab(List.of("[Lvl 100] Golden Dragon ✦", "0/1.9M XP (0%)"));
		assertFalse(g.max());
		assertEquals("Golden Dragon", g.name());
		assertEquals(0, g.xp(), 0.001);
	}

	@Test
	void ignoresOtherXpShapedLines() {
		PetText.Reading r = PetText.fromTab(List.of("[Lvl 93] Flying Fish", "136,818.1/516.7k XP (26.5%)", "1,107,190.9/1.2M XP (92.9%)"));
		assertEquals(1_107_190.9, r.xp(), 0.01);
	}

	@Test
	void levelUpLine() {
		PetText.LevelUp u = PetText.levelUp("Your Flying Fish leveled up to level 94!");
		assertEquals("Flying Fish", u.name());
		assertEquals(94, u.level());
		assertNull(PetText.levelUp("You summoned your [Lvl 93] Flying Fish!"));
	}

	private static PetText.Reading fish(int level, double xp) {
		long need = PetLevels.need(PetLevels.Rarity.LEGENDARY, "Flying Fish", level);
		return new PetText.Reading("Flying Fish", level, xp, need, false);
	}

	@Test
	void rateTimeAndLevelUps() {
		PetTracker t = new PetTracker();
		long t0 = 1_000_000L;
		// 2 s readings for 5 minutes, 1,000 XP each = 1.8M XP/hr.
		double xp = 1_000_000;
		for (int i = 0; i <= 150; i++) {
			t.onTab(t0 + i * 2000L, fish(93, xp), "fishing", "p1");
			xp += 1000;
		}
		assertEquals(1_800_000, t.xpPerHour(), 1);
		assertEquals(1_191_700 - (xp - 1000), t.xpToNext(), 0.5);
		Long ms = t.pets("p1").get(0).getValue().msBy.get("fishing");
		assertEquals(300_000L, ms);
		assertEquals(150_000, t.pets("p1").get(0).getValue().xp, 0.5);
		assertEquals(300_000L, t.sessionStats().get("Flying Fish").ms);
		// Level up: XP into level resets, total keeps going up.
		long tl = t0 + 151 * 2000L;
		t.onTab(tl, fish(94, 500), "fishing", "p1");
		assertEquals(1, t.levelUps("p1").size());
		assertEquals(94, t.levelUps("p1").get(0).level());
		assertTrue(t.pets("p1").get(0).getValue().xp > 150_000);
		// The chat line for the same level-up is not logged twice.
		assertFalse(t.onLevelUp(tl + 500, new PetText.LevelUp("Flying Fish", 94), "p1"));
		// A gap of more than 10 s adds no time.
		t.onTab(tl + 60_000, fish(94, 600), null, "p1");
		assertEquals(300_000L + 2000L, (long) t.pets("p1").get(0).getValue().msBy.get("fishing"));
		assertNull(t.pets("p1").get(0).getValue().msBy.get(PetTracker.OTHER));
	}

	@Test
	void swapResetsRateAndSaveRoundTrips() {
		PetTracker t = new PetTracker();
		t.onTab(1000, fish(93, 1000), "mining", "p1");
		t.onTab(3000, fish(93, 2000), "mining", "p1");
		t.onTab(5000, new PetText.Reading("Scatha", 100, -1, 0, true), "mining", "p1");
		assertTrue(t.currentMax());
		assertEquals(-1, t.xpPerHour());
		t.onTab(7000, new PetText.Reading("Scatha", 100, -1, 0, true), null, "p1");
		PetTracker back = new PetTracker();
		back.load(t.toJson());
		var pets = back.pets("p1");
		assertEquals(2, pets.size());
		assertEquals(2000L, (long) pets.stream().filter(e -> e.getKey().equals("Scatha")).findFirst().get().getValue().msBy.get(PetTracker.OTHER));
		assertEquals("LEGENDARY", pets.stream().filter(e -> e.getKey().equals("Flying Fish")).findFirst().get().getValue().rarity);
		assertTrue(back.pets("other-profile").isEmpty());
		assertNotNull(t.sessionJson());
		t.newSession();
		assertNull(t.sessionJson());
	}

	private static PetText.Reading slug(PetLevels.Rarity r, int level, double xp) {
		return new PetText.Reading("Slug", level, xp, PetLevels.need(r, "Slug", level), false);
	}

	private static PetText.Reading maxSlug() {
		return new PetText.Reading("Slug", 100, -1, 0, true);
	}

	/** Two pets of one name (a COMMON drop next to an old EPIC): the difference between them is not XP (U7). */
	@Test
	void anotherPetOfTheSameNameIsNotXpOrALevelUp() {
		PetTracker t = new PetTracker();
		t.onTab(1000, slug(PetLevels.Rarity.COMMON, 10, 50), "mining", "p1");
		t.onTab(3000, slug(PetLevels.Rarity.EPIC, 60, 1000), "mining", "p1");
		assertEquals(PetLevels.Rarity.EPIC, t.rarity());
		assertEquals(0, t.pets("p1").get(0).getValue().xp, 1e-9);
		assertTrue(t.levelUps("p1").isEmpty());
		t.onTab(5000, slug(PetLevels.Rarity.EPIC, 60, 1500), "mining", "p1");
		assertEquals(500, t.pets("p1").get(0).getValue().xp, 1e-9);
		// Swapped to a lower one of the same rarity, then to one at max level.
		t.onTab(7000, slug(PetLevels.Rarity.EPIC, 20, 100), "mining", "p1");
		t.onTab(9000, maxSlug(), "mining", "p1");
		assertEquals(500, t.pets("p1").get(0).getValue().xp, 1e-9);
		assertTrue(t.levelUps("p1").isEmpty());
		assertNull(t.rarity(), "the max level one's rarity is not known, so it is not guessed from the other pet");
	}

	@Test
	void reachingMaxLevelIsStillALevelUp() {
		PetTracker t = new PetTracker();
		t.onTab(1000, slug(PetLevels.Rarity.EPIC, 99, 1000), "mining", "p1");
		t.onTab(3000, maxSlug(), "mining", "p1");
		assertEquals(1, t.levelUps("p1").size());
		assertEquals(PetLevels.Rarity.EPIC, t.rarity());
		assertEquals(PetLevels.need(PetLevels.Rarity.EPIC, "Slug", 99) - 1000, t.pets("p1").get(0).getValue().xp, 1e-6);
		// After a restart the same pet keeps its rarity.
		PetTracker back = new PetTracker();
		back.load(t.toJson());
		back.onTab(5000, maxSlug(), "mining", "p1");
		assertEquals(PetLevels.Rarity.EPIC, back.rarity());
	}
}
