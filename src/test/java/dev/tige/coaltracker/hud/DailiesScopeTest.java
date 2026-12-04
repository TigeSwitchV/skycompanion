package dev.tige.coaltracker.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** DL8 (3.39.0): with "everywhere" off the Dailies card shows only on the private island. */
class DailiesScopeTest {
	@Test
	void everywhereShowsOnAnyIsland() {
		assertTrue(HudManager.dailiesInScope(true, "Crystal Hollows", true));
		assertTrue(HudManager.dailiesInScope(true, null, true));
	}

	@Test
	void offShowsOnlyOnPrivateIsland() {
		assertTrue(HudManager.dailiesInScope(true, "Private Island", false));
		assertFalse(HudManager.dailiesInScope(true, "Crystal Hollows", false));
		assertFalse(HudManager.dailiesInScope(true, "Dwarven Mines", false));
		assertFalse(HudManager.dailiesInScope(true, "Garden", false));
		assertFalse(HudManager.dailiesInScope(true, null, false));
	}

	@Test
	void neverOffSkyblock() {
		assertFalse(HudManager.dailiesInScope(false, "Private Island", true));
	}
}
