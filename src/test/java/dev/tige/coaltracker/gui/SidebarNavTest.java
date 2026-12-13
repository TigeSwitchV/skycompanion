package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Dashboard reorganization (4.0.0-beta.18, decisions DR1 to DR5): section order, pins, recent pages, Enter jump. */
class SidebarNavTest {
	@BeforeEach
	void setUp() {
		Mod.cfg = new Config();
	}

	private static List<String> sections() {
		List<String> out = new ArrayList<>();
		for (Pages.NavEntry n : Pages.navEntries()) if (out.isEmpty() || !out.get(out.size() - 1).equals(n.section())) out.add(n.section());
		return out;
	}

	@Test
	void allSkillsShowsNowSkillsThenTheGeneralSections() {
		Mod.cfg.sidebarRecent = false;
		assertEquals(List.of("Now", "Mining", "Fishing", "Dungeons", "History", "Items & Money", "Me & Settings"), sections());
	}

	@Test
	void pickedSkillComesRightAfterNow() {
		Mod.cfg.sidebarRecent = false;
		Mod.cfg.menuSkill = "MINING";
		assertEquals(List.of("Now", "Mining", "History", "Items & Money", "Me & Settings"), sections());
		List<Pages.Page> shown = Pages.visiblePages();
		assertTrue(shown.contains(Pages.Page.FORGE_LEDGER), "the Forge sits in Mining");
		assertTrue(shown.contains(Pages.Page.WHAT_TO_FORGE));
	}

	@Test
	void pagesMovedToTheirNewSections() {
		assertEquals(Pages.Group.NOW, Pages.Page.DAILIES.group);
		assertEquals(Pages.Group.NOW, Pages.Page.CALENDAR.group);
		assertEquals(Pages.Group.NOW, Pages.Page.BUFFS.group);
		assertEquals(Pages.Group.ITEMS, Pages.Page.AFFORD.group);
		assertEquals(Pages.Group.ITEMS, Pages.Page.STORAGE.group);
		assertEquals(Pages.Group.ME, Pages.Page.WRONG_GEAR.group);
		assertEquals(Pages.Group.ME, Pages.Page.SETTINGS.group);
		assertEquals(Pages.Group.MINING, Pages.Page.FORGE_LEDGER.group);
		for (Pages.Page p : Pages.Page.values()) assertNotEquals(Pages.Group.FORGE, p.group, p + " still in the old Forge section");
	}

	@Test
	void pinsComeFirstInPinOrderAndToggleOff() {
		Mod.cfg.sidebarRecent = false;
		Pages.togglePin(Pages.Page.SACKS);
		Pages.togglePin(Pages.Page.PROFIT);
		List<Pages.NavEntry> nav = Pages.navEntries();
		assertEquals(new Pages.NavEntry("Pinned", Pages.Page.SACKS), nav.get(0));
		assertEquals(new Pages.NavEntry("Pinned", Pages.Page.PROFIT), nav.get(1));
		assertTrue(nav.contains(new Pages.NavEntry("Items & Money", Pages.Page.SACKS)), "a pinned page keeps its own row");
		Pages.togglePin(Pages.Page.SACKS);
		assertFalse(Pages.pinned(Pages.Page.SACKS));
		assertEquals(Pages.Page.PROFIT, Pages.navEntries().get(0).page());
	}

	@Test
	void pinsOfAHiddenSkillStepAside() {
		Mod.cfg.sidebarRecent = false;
		Pages.togglePin(Pages.Page.TROPHY_FISH);
		Mod.cfg.menuSkill = "MINING";
		assertNotEquals("Pinned", Pages.navEntries().get(0).section());
		Mod.cfg.menuSkill = "ALL";
		assertEquals("Pinned", Pages.navEntries().get(0).section());
	}

	@Test
	void pinsAreCapped() {
		Pages.Page[] all = Pages.Page.values();
		for (Pages.Page p : all) Pages.togglePin(p);
		assertEquals(Pages.MAX_PINS, Mod.cfg.pinnedPages.size());
		assertFalse(Mod.cfg.pinnedPages.contains("SETUP"));
	}

	@Test
	void recentKeepsNewestFirstWithoutPinsOrRepeats() {
		Pages.noteRecent(Pages.Page.SACKS);
		Pages.noteRecent(Pages.Page.PETS);
		Pages.noteRecent(Pages.Page.SACKS);
		Pages.noteRecent(Pages.Page.CALENDAR);
		Pages.noteRecent(Pages.Page.MINIONS);
		Pages.togglePin(Pages.Page.MINIONS);
		List<Pages.NavEntry> nav = Pages.navEntries();
		assertEquals(new Pages.NavEntry("Pinned", Pages.Page.MINIONS), nav.get(0));
		assertEquals(new Pages.NavEntry("Recent", Pages.Page.CALENDAR), nav.get(1));
		assertEquals(new Pages.NavEntry("Recent", Pages.Page.SACKS), nav.get(2));
		assertEquals(new Pages.NavEntry("Recent", Pages.Page.PETS), nav.get(3));
		assertNotEquals("Recent", nav.get(4).section(), "only three recent pages show");
		for (int i = 0; i < 10; i++) Pages.noteRecent(Pages.Page.values()[i]);
		assertEquals(Pages.RECENT_KEPT, Mod.cfg.recentPages.size());
	}

	@Test
	void mergedPagesCountAsTheirSidebarPage() {
		Pages.noteRecent(Pages.Page.MINING_HISTORY);
		assertEquals("HISTORY", Mod.cfg.recentPages.get(0));
	}

	@Test
	void recentCanBeSwitchedOff() {
		Pages.noteRecent(Pages.Page.SACKS);
		Mod.cfg.sidebarRecent = false;
		assertEquals("Now", Pages.navEntries().get(0).section());
	}

	@Test
	void enterJumpsToTheBestPageMatch() {
		assertEquals(Pages.Page.SACKS, Pages.firstPageMatch("sac"));
		assertEquals(Pages.Page.TROPHY_FISH, Pages.firstPageMatch("troph"));
		assertEquals(Pages.Page.WHAT_TO_FORGE, Pages.firstPageMatch("to forge"));
		assertNull(Pages.firstPageMatch("zzz"));
		assertNull(Pages.firstPageMatch("  "));
	}
}
