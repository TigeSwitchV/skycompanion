package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.SkillCompare;
import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HomeLayoutTest {
	@Test
	void nullMeansTheStartingSix() {
		assertEquals(HomeLayout.DEFAULT, HomeLayout.cards(null));
		assertEquals(6, HomeLayout.DEFAULT.size());
	}

	@Test
	void unknownAndRepeatedNamesAreSkipped() {
		List<String> saved = new ArrayList<>(Arrays.asList("COOKIE", "FUTURE_CARD", null, "COOKIE", "PET"));
		assertEquals(List.of(HomeCard.COOKIE, HomeCard.PET), HomeLayout.cards(saved));
	}

	@Test
	void emptyListStaysEmpty() {
		assertEquals(List.of(), HomeLayout.cards(List.of()));
		assertEquals(HomeCard.values().length, HomeLayout.missing(List.of()).size());
	}

	@Test
	void addRemoveMove() {
		List<String> s = HomeLayout.add(null, HomeCard.PET);
		assertEquals(7, s.size());
		assertEquals("PET", s.get(6));
		assertEquals(s, HomeLayout.add(s, HomeCard.PET), "adding twice does nothing");
		s = HomeLayout.remove(s, HomeCard.COOKIE);
		assertFalse(s.contains("COOKIE"));
		assertTrue(HomeLayout.missing(s).contains(HomeCard.COOKIE));
		s = HomeLayout.move(s, HomeCard.PET, 0);
		assertEquals("PET", s.get(0));
		s = HomeLayout.move(s, HomeCard.PET, 99);
		assertEquals("PET", s.get(s.size() - 1));
		assertEquals(s, HomeLayout.move(s, HomeCard.COOKIE, 0), "moving a card not shown changes nothing");
	}

	@Test
	void previewMakesRoom() {
		List<HomeCard> l = List.of(HomeCard.COINS_TODAY, HomeCard.COINS_HOUR, HomeCard.GOAL);
		assertEquals(List.of(HomeCard.COINS_HOUR, HomeCard.GOAL, HomeCard.COINS_TODAY), HomeLayout.preview(l, HomeCard.COINS_TODAY, 2));
	}

	@Test
	void columnsByWidth() {
		assertEquals(3, HomeLayout.columns(498));
		assertEquals(2, HomeLayout.columns(300));
		assertEquals(1, HomeLayout.columns(200));
	}

	@Test
	void slotFromPoint() {
		// 3 columns of 160 px with 8 px gaps, tiles 62 high, 7 cards.
		assertEquals(0, HomeLayout.slotAt(80, 31, 3, 160, 62, 8, 7));
		assertEquals(1, HomeLayout.slotAt(250, 31, 3, 160, 62, 8, 7));
		assertEquals(5, HomeLayout.slotAt(420, 100, 3, 160, 62, 8, 7));
		assertEquals(6, HomeLayout.slotAt(80, 140, 3, 160, 62, 8, 7));
		assertEquals(6, HomeLayout.slotAt(420, 140, 3, 160, 62, 8, 7), "past the end: last slot");
		assertEquals(0, HomeLayout.slotAt(-50, -50, 3, 160, 62, 8, 7), "above and left: first slot");
		assertEquals(2, HomeLayout.slotAt(900, 10, 3, 160, 62, 8, 7), "right of the grid: last column");
	}

	@Test
	void coinsTodayCountsTheLiveSessionOnce() {
		ZoneId z = ZoneId.of("America/New_York");
		long now = LocalDateTime.of(2026, 12, 1, 15, 0).atZone(z).toInstant().toEpochMilli();
		long morning = LocalDateTime.of(2026, 12, 1, 9, 0).atZone(z).toInstant().toEpochMilli();
		long yesterday = LocalDateTime.of(2026, 11, 30, 23, 0).atZone(z).toInstant().toEpochMilli();
		List<SkillCompare.Lite> saved = List.of(
				new SkillCompare.Lite("live", Activity.MINING, morning + 3_600_000, 0, 999, 0), // autosaved copy of the running session
				new SkillCompare.Lite("a", Activity.MINING, morning, 0, 1_000_000, 0),
				new SkillCompare.Lite("b", Activity.FISHING, morning, 0, 500_000, 0),
				new SkillCompare.Lite("old", Activity.MINING, yesterday, 0, 7_000_000, 0));
		assertEquals(1_500_000 + 2_000, HomeLayout.coinsToday(saved, "live", 2_000, now, z), 0.001);
		assertEquals(1_500_999, HomeLayout.coinsToday(saved, null, 0, now, z), 0.001);
	}

	@Test
	void cardNamesAreStable() {
		// Names are saved in the config: never rename or reorder them.
		assertEquals("COINS_TODAY", HomeCard.values()[0].name());
		assertEquals("MINIONS", HomeCard.values()[13].name());
		for (HomeCard c : HomeCard.values()) assertFalse(c.title.isEmpty());
	}

	@Test
	void homePageBuildsEveryCardWithoutAGame() {
		var cfg = dev.tige.coaltracker.core.Mod.cfg;
		List<String> before = cfg.homeCards;
		try {
			cfg.homeCards = HomeLayout.names(List.of(HomeCard.values()));
			List<Row> rows = Pages.build(Pages.Page.HOME, () -> { });
			Row.Home home = (Row.Home) rows.get(0);
			assertEquals(HomeCard.values().length, home.tiles().size());
			for (Row.Tile t : home.tiles()) assertNotNull(t.value(), t.card().name());
			assertTrue(rows.stream().noneMatch(r -> r instanceof Row.Dropdown), "nothing left to add");
			cfg.homeCards = null;
			rows = Pages.build(Pages.Page.HOME, () -> { });
			assertEquals(6, ((Row.Home) rows.get(0)).tiles().size());
			assertTrue(rows.stream().anyMatch(r -> r instanceof Row.Dropdown d && d.label().equals("Add a card")));
		} finally {
			cfg.homeCards = before;
		}
	}
}
