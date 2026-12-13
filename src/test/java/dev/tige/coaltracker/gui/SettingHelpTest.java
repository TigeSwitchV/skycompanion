package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingHelpTest {
	@Test
	void greyExplanationsGoBehindShift() {
		SettingHelp.Split s = SettingHelp.split(List.of(
				new Row.Note("The bundled Inter font.", Theme.MUTED),
				new Row.Note("Off: the Minecraft font.", Theme.DIM)), false);
		assertEquals("", s.shown());
		assertEquals("The bundled Inter font. Off: the Minecraft font.", s.hidden());
		assertTrue(s.hasMore());
	}

	@Test
	void warningsAndStatusStayVisible() {
		SettingHelp.Split s = SettingHelp.split(List.of(
				new Row.Note("Lifetime totals will be replaced.", Theme.BAD),
				new Row.Note("Sessions made after this backup are kept.", Theme.MUTED),
				new Row.Note("No webhook yet.", Theme.WARN)), false);
		assertEquals("Lifetime totals will be replaced. No webhook yet.", s.shown());
		assertEquals("Sessions made after this backup are kept.", s.hidden());
	}

	@Test
	void showAllKeepsEverythingOnTheCard() {
		SettingHelp.Split s = SettingHelp.split(List.of(new Row.Note("Explained.", Theme.MUTED)), true);
		assertEquals("Explained.", s.shown());
		assertFalse(s.hasMore());
	}

	@Test
	void noNotesNoMark() {
		assertFalse(SettingHelp.split(List.of(), false).hasMore());
	}
}
