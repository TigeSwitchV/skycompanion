package dev.tige.coaltracker.data;

import dev.tige.coaltracker.spotify.SpotifyIslands;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The one island table (U1, 4.0.0-beta.42): SkyBlock 0.28's Golemforge, and picks saved under the old name. */
class IslandsTest {
	@Test
	void miningIslandsAsBeforePlusTheGolemforge() {
		for (String a : List.of("Dwarven Mines", "Mineshaft", "Golemforge", "Deep Caverns", "The End", "Crimson Isle")) assertTrue(Islands.isMining(a), a);
		assertEquals(6, Islands.MINING.size());
		assertTrue(Islands.isMining("Gold Mine"), "the name before 0.28 still counts");
		assertTrue(Islands.isMining(" golemforge "));
		assertTrue(Islands.isMining("The Golemforge"));
		// The Crystal Hollows have their own setting; everywhere else stays off.
		for (String a : new String[]{"Crystal Hollows", "Hub", "Private Island", "Garden", "Somewhere new", "", null}) assertFalse(Islands.isMining(a), a);
	}

	@Test
	void onlyTheTwoRebuiltIslandsLeaveStone() {
		assertTrue(Islands.oresLeaveBlock("Golemforge"));
		assertTrue(Islands.oresLeaveBlock("Deep Caverns"));
		for (String a : new String[]{"Dwarven Mines", "Crystal Hollows", "Mineshaft", "The End", "Crimson Isle", null}) assertFalse(Islands.oresLeaveBlock(a), a);
	}

	@Test
	void oldAndNewNameAreTheSameIsland() {
		assertTrue(Islands.same("Gold Mine", "Golemforge"));
		assertTrue(Islands.same("golemforge", "Gold Mine"));
		assertTrue(Islands.same("Some new island", "some new island"));
		assertFalse(Islands.same("Hub", "Dungeon Hub"));
		assertFalse(Islands.same("Some new island", "Other island"));
		assertFalse(Islands.same(null, "Hub"));
	}

	@Test
	void spotifyPickSavedBeforeTheRenameStillWorks() {
		assertTrue(SpotifyIslands.allowed(true, List.of("Gold Mine"), true, "Golemforge"));
		assertTrue(SpotifyIslands.allowed(true, List.of("Golemforge"), true, "Golemforge"));
		assertFalse(SpotifyIslands.allowed(true, List.of("Gold Mine"), true, "Deep Caverns"));
		assertTrue(SpotifyIslands.KNOWN.contains("Golemforge"));
		assertFalse(SpotifyIslands.KNOWN.contains("Gold Mine"));
		assertEquals(SpotifyIslands.OFF_SKYBLOCK, SpotifyIslands.KNOWN.getLast());
	}

	@Test
	void idsAndNamesAreUnique() {
		Set<String> ids = new HashSet<>(), names = new HashSet<>();
		for (Islands.Island i : Islands.ALL) {
			assertTrue(ids.add(i.id()), i.id());
			assertTrue(names.add(i.name()), i.name());
			for (String o : i.oldNames()) assertTrue(names.add(o), o);
		}
		assertEquals("Golemforge", Islands.nameOfId("mining_1"));
		assertEquals("Dwarven Mines", Islands.nameOfId("mining_3"));
		assertNull(Islands.nameOfId("new_island"));
	}
}
