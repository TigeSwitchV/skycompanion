package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SkillColorsTest {
	@Test
	void hypixelColoursAreTheChatCodes() {
		assertEquals(0xFFFFAA00, SkillColors.of(Activity.MINING, true, 0xFF123456));
		assertEquals(0xFF55FFFF, SkillColors.of(Activity.FISHING, true, 0));
		assertEquals(0xFF00AA00, SkillColors.of(Activity.FORAGING, true, 0));
		assertEquals(0xFFFF5555, SkillColors.of(Activity.SLAYER, true, 0));
		assertEquals(0xFFAA0000, SkillColors.of(Activity.DUNGEONS, true, 0));
		assertEquals(0xFFFFFF55, SkillColors.of(Activity.DIANA, true, 0));
	}

	@Test
	void everyActivityHasItsOwnOpaqueColour() {
		Set<Integer> seen = new HashSet<>();
		for (Activity a : Activity.values()) {
			int c = SkillColors.hypixel(a);
			assertEquals(0xFF, c >>> 24, a + " must be opaque");
			assertTrue(seen.add(c), a + " shares a colour");
		}
	}

	@Test
	void offGivesTheOldColoursAndAllSkillsIsTheAccent() {
		assertEquals(0xFF123456, SkillColors.of(Activity.MINING, false, 0xFF123456));
		assertEquals(Theme.BLUE, SkillColors.of(Activity.FISHING, false, 0));
		assertEquals(0xFF123456, SkillColors.of(null, true, 0xFF123456));
	}

	@Test
	void dashboardAccentFollowsTheSidebarSkillOnlyWhenOn() {
		assertEquals(0xFFAA00, SkillColors.dashboardAccent(true, Activity.MINING, 0x5B9DFF));
		assertEquals(0x55FFFF, SkillColors.dashboardAccent(true, Activity.FISHING, 0x5B9DFF));
		assertEquals(0x5B9DFF, SkillColors.dashboardAccent(true, null, 0xFF5B9DFF));
		assertEquals(0x5B9DFF, SkillColors.dashboardAccent(false, Activity.FISHING, 0x5B9DFF));
	}
}
