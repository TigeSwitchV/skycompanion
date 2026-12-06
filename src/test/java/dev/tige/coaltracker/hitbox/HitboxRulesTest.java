package dev.tige.coaltracker.hitbox;

import org.junit.jupiter.api.Test;

import static dev.tige.coaltracker.hitbox.HitboxRules.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class HitboxRulesTest {
	@Test
	void onlyVisibleLivingMobsInRange() {
		assertTrue(HitboxRules.shows(MOB, false, true, false, 10 * 10, 24));
		assertFalse(HitboxRules.shows(MOB, false, true, false, 25 * 25, 24), "out of range");
		assertTrue(HitboxRules.shows(MOB, false, true, false, 24 * 24, 24), "edge counts");
	}

	@Test
	void neverInvisibleMobs() {
		// Hypixel's 2021 SkyBlock ruling: showing invisible entities (ghosts, Fels) is banned.
		assertFalse(HitboxRules.shows(MOB, false, true, true, 1, 24));
	}

	@Test
	void neverPlayersArmorStandsSelfOrDead() {
		assertFalse(HitboxRules.shows(PLAYER, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(ARMOR_STAND, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(OTHER, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(MOB, true, true, false, 1, 24));
		assertFalse(HitboxRules.shows(MOB, false, false, false, 1, 24));
	}

	@Test
	void rangeIsClamped() {
		assertEquals(8, HitboxRules.clampRange(0));
		assertEquals(64, HitboxRules.clampRange(500));
		assertFalse(HitboxRules.shows(MOB, false, true, false, 70 * 70, 500), "hand-edited config cannot go past 64");
		assertTrue(HitboxRules.shows(MOB, false, true, false, 7 * 7, 0));
	}

	@Test
	void lerpBetweenTicks() {
		assertEquals(5, HitboxRules.lerp(0.5, 4, 6), 1e-9);
		assertEquals(4, HitboxRules.lerp(0, 4, 6), 1e-9);
	}
}
