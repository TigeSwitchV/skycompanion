package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.menus.CursorKeeper.Spot;
import org.junit.jupiter.api.Test;

import static dev.tige.coaltracker.menus.CursorKeeper.SWITCH_MS;
import static dev.tige.coaltracker.menus.CursorKeeper.restores;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Menu cursor (4.0.0-beta.44, decisions CU1 to CU5): when the cursor goes back to where it was. */
class CursorKeeperTest {
	private static final Spot SPOT = new Spot(300.5, 200, 1921, 1080, 10_000);

	@Test
	void goesBackWhenTheNextMenuOpensRightAway() {
		assertTrue(restores(SPOT, 960, 540, 1921, 1080, 10_000), "same tick; the game halves 1921 to 960");
		assertTrue(restores(SPOT, 960, 540, 1921, 1080, 10_000 + SWITCH_MS));
	}

	@Test
	void startsInTheMiddleAfterPlayingForAWhile() {
		assertFalse(restores(SPOT, 960, 540, 1921, 1080, 10_001 + SWITCH_MS));
	}

	@Test
	void leavesACursorTheGameDidNotMove() {
		assertFalse(restores(SPOT, 300.5, 200, 1921, 1080, 10_000), "one menu directly replaced another");
		assertFalse(restores(SPOT, 960, 541, 1921, 1080, 10_100));
	}

	@Test
	void ignoresASpotFromAnotherWindowSizeOrOutsideTheWindow() {
		assertFalse(restores(SPOT, 640, 360, 1280, 720, 10_100));
		assertFalse(restores(new Spot(-4, 200, 1920, 1080, 10_000), 960, 540, 1920, 1080, 10_100));
		assertFalse(restores(new Spot(300, 1080, 1920, 1080, 10_000), 960, 540, 1920, 1080, 10_100));
	}
}
