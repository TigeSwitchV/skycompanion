package dev.tige.coaltracker.hitbox;

import org.junit.jupiter.api.Test;

import static dev.tige.coaltracker.hitbox.HitboxRules.Kind.*;
import static dev.tige.coaltracker.hitbox.HitboxRules.Show.*;
import static org.junit.jupiter.api.Assertions.*;

class HitboxRulesTest {
	@Test
	void eachChoiceBoxesOnlyItsKind() {
		assertTrue(HitboxRules.shows(MOBS, MOB, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(MOBS, PLAYER, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(MOBS, ITEM, false, true, false, 1, 24));
		assertTrue(HitboxRules.shows(PLAYERS, PLAYER, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(PLAYERS, MOB, false, true, false, 1, 24));
		assertTrue(HitboxRules.shows(ITEMS, ITEM, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(ITEMS, MOB, false, true, false, 1, 24));
		for (HitboxRules.Kind k : HitboxRules.Kind.values()) assertTrue(HitboxRules.shows(ALL, k, false, true, false, 1, 24), k.name());
		assertTrue(HitboxRules.shows(null, MOB, false, true, false, 1, 24), "missing setting = mobs");
	}

	@Test
	void neverInvisibleWhateverIsPicked() {
		// Hypixel's 2021 SkyBlock ruling: showing invisible entities (ghosts, Fels) is banned.
		for (HitboxRules.Show s : HitboxRules.Show.values())
			for (HitboxRules.Kind k : HitboxRules.Kind.values())
				assertFalse(HitboxRules.shows(s, k, false, true, true, 1, 24), s + " " + k);
	}

	@Test
	void neverSelfOrDead() {
		assertFalse(HitboxRules.shows(ALL, PLAYER, true, true, false, 1, 24));
		assertFalse(HitboxRules.shows(ALL, MOB, false, false, false, 1, 24));
	}

	@Test
	void rangeIsClampedTo8Chunks() {
		assertTrue(HitboxRules.shows(MOBS, MOB, false, true, false, 24 * 24, 24), "edge counts");
		assertFalse(HitboxRules.shows(MOBS, MOB, false, true, false, 25 * 25, 24));
		assertEquals(8, HitboxRules.clampRange(0));
		assertEquals(128, HitboxRules.clampRange(500));
		assertFalse(HitboxRules.shows(MOBS, MOB, false, true, false, 130 * 130, 500));
	}

	@Test
	void colours() {
		assertEquals(0x123456, HitboxRules.color(HitboxRules.ColorMode.ACCENT, 0xFF123456, 0xABCDEF, 0));
		assertEquals(0x123456, HitboxRules.color(null, 0x123456, 0xABCDEF, 0));
		assertEquals(0xABCDEF, HitboxRules.color(HitboxRules.ColorMode.CUSTOM, 0x123456, 0xFFABCDEF, 0));
		assertEquals(0xFF0000, HitboxRules.color(HitboxRules.ColorMode.RAINBOW, 0, 0, 0));
		assertEquals(0x00FF00, HitboxRules.color(HitboxRules.ColorMode.RAINBOW, 0, 0, HitboxRules.RAINBOW_MS / 3));
		assertEquals(0x0000FF, HitboxRules.color(HitboxRules.ColorMode.RAINBOW, 0, 0, HitboxRules.RAINBOW_MS * 2 / 3));
		assertEquals(0xFF0000, HitboxRules.color(HitboxRules.ColorMode.RAINBOW, 0, 0, HitboxRules.RAINBOW_MS));
	}

	@Test
	void lerpBetweenTicks() {
		assertEquals(5, HitboxRules.lerp(0.5, 4, 6), 1e-9);
	}

	@Test
	void lowFpsRangeIsHalfButNeverUnderTheMinimum() {
		assertEquals(12, HitboxRules.lowFpsRange(24));
		assertEquals(64, HitboxRules.lowFpsRange(128));
		assertEquals(HitboxRules.MIN_RANGE, HitboxRules.lowFpsRange(10));
		assertEquals(HitboxRules.MIN_RANGE, HitboxRules.lowFpsRange(HitboxRules.MIN_RANGE));
		assertEquals(HitboxRules.MAX_RANGE / 2, HitboxRules.lowFpsRange(500), "an out-of-range setting is clamped first");
	}
}
