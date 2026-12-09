package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import static dev.tige.coaltracker.gui.Pages.Page.*;
import static org.junit.jupiter.api.Assertions.*;

class NewDotsTest {
	@Test
	void onlyLogPagesGetDots() {
		NewDots.Book b = new NewDots.Book();
		assertFalse(b.mark(PROFIT, Activity.MINING));
		assertFalse(b.mark(SACKS, null));
		assertFalse(b.shows(PROFIT, null));
		assertTrue(b.mark(DUNGEON_RUNS, null));
		assertFalse(b.mark(DUNGEON_RUNS, null), "a second mark changes nothing, so nothing is saved");
		assertTrue(b.shows(DUNGEON_RUNS, null));
		assertTrue(b.shows(DUNGEON_RUNS, Activity.FISHING), "pages that do not follow the skill show under every skill");
	}

	@Test
	void openingThePageClearsIt() {
		NewDots.Book b = new NewDots.Book();
		b.mark(FORGE_LEDGER, null);
		assertTrue(b.seen(FORGE_LEDGER, Activity.MINING));
		assertFalse(b.shows(FORGE_LEDGER, null));
		assertFalse(b.seen(FORGE_LEDGER, null));
	}

	@Test
	void skillPagesKeepTheirDotPerSkill() {
		NewDots.Book b = new NewDots.Book();
		b.mark(RARE_DROPS, Activity.FISHING);
		assertTrue(b.shows(RARE_DROPS, null));
		assertTrue(b.shows(RARE_DROPS, Activity.FISHING));
		assertFalse(b.shows(RARE_DROPS, Activity.MINING), "a fishing drop is not on the Mining view of the page");
		b.mark(RARE_DROPS, Activity.MINING);
		b.seen(RARE_DROPS, Activity.MINING);
		assertFalse(b.shows(RARE_DROPS, Activity.MINING));
		assertTrue(b.shows(RARE_DROPS, Activity.FISHING), "opening the Mining view leaves the fishing dot");
		b.seen(RARE_DROPS, null);
		assertFalse(b.shows(RARE_DROPS, null), "opening under All clears every skill");
	}

	@Test
	void dropsOutsideASkillShowOnlyUnderAll() {
		NewDots.Book b = new NewDots.Book();
		b.mark(RARE_DROPS, (Activity) null);
		assertTrue(b.shows(RARE_DROPS, null));
		assertFalse(b.shows(RARE_DROPS, Activity.SLAYER));
	}

	@Test
	void savedMarksComeBack() {
		NewDots.Book b = new NewDots.Book();
		b.mark(HISTORY, Activity.DIANA);
		b.mark(HISTORY, null);
		b.mark(TROPHY_FISH, Activity.FISHING);
		String json = b.toJson();
		assertEquals("{\"HISTORY\":[\"*\",\"diana\"],\"TROPHY_FISH\":[\"*\"]}", json.replace(Activity.DIANA.key, "diana"));
		NewDots.Book c = new NewDots.Book();
		c.load(json);
		assertEquals(json, c.toJson());
		assertTrue(c.shows(HISTORY, Activity.DIANA));
		assertFalse(c.shows(HISTORY, Activity.MINING));
	}

	@Test
	void unknownPagesAndSkillsAreSkipped() {
		NewDots.Book b = new NewDots.Book();
		b.load("{\"GONE_PAGE\":[\"*\"],\"PROFIT\":[\"*\"],\"RARE_DROPS\":[\"cooking\",\"*\"]}");
		assertEquals("{\"RARE_DROPS\":[\"*\"]}", b.toJson());
	}
}
