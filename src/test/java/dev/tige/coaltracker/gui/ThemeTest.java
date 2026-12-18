package dev.tige.coaltracker.gui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThemeTest {
	@AfterEach
	void reset() {
		Theme.apply(Theme.Base.DARK, Theme.DEFAULT_ACCENT);
	}

	@Test
	void darkAmberIsThe300Look() {
		Theme.apply(Theme.Base.DARK, Theme.DEFAULT_ACCENT);
		assertEquals(0xFFFFB02E, Theme.ACCENT);
		assertEquals(0x30FFB02E, Theme.ACCENT_SOFT);
		assertEquals(0xFF171A21, Theme.PANEL);
		assertEquals(0xF7111318, Theme.WINDOW);
		assertEquals(0xD90E1015, Theme.HUD_CARD);
	}

	@Test
	void applySwapsBaseAndAccent() {
		Theme.apply(Theme.Base.OLED, 0x5B9DFF);
		assertEquals(0xFF5B9DFF, Theme.ACCENT);
		assertEquals(0x305B9DFF, Theme.ACCENT_SOFT);
		assertEquals(0xFF000000, Theme.PANEL);
		assertEquals(Theme.Base.OLED, Theme.base());
		Theme.apply(null, 0xFF123456);
		assertEquals(Theme.Base.DARK, Theme.base());
		assertEquals(0xFF123456, Theme.ACCENT);
		// Status colours never follow the theme.
		assertEquals(0xFF5BD68A, Theme.GOOD);
		assertEquals(0xFFE26B69, Theme.BAD); // V33: a hair lighter than 0xFFE0605E
	}

	@Test
	void parsesHex() {
		assertEquals(0xFFB02E, Theme.parseHex("#FFB02E"));
		assertEquals(0xFFB02E, Theme.parseHex(" ffb02e "));
		assertEquals(0xFFB02E, Theme.parseHex("0xFFB02E"));
		assertEquals(0xFFBB22, Theme.parseHex("#fb2"));
		assertNull(Theme.parseHex("#FFB02"));
		assertNull(Theme.parseHex("orange"));
		assertNull(Theme.parseHex(""));
		assertNull(Theme.parseHex(null));
		assertEquals("#FFB02E", Theme.hex(0xFFFFB02E));
	}

	@Test
	void presetsAndDarkness() {
		assertEquals(0, Theme.presetIndex(Theme.DEFAULT_ACCENT));
		assertEquals(1, Theme.presetIndex(0xFF5B9DFF));
		assertEquals(-1, Theme.presetIndex(0x123456));
		assertEquals(Theme.ACCENT_NAMES.length, Theme.ACCENT_PRESETS.length);
		assertTrue(Theme.tooDark(0x101010));
		assertFalse(Theme.tooDark(0x7000FF));
		for (int c : Theme.ACCENT_PRESETS) assertFalse(Theme.tooDark(c));
	}
}
