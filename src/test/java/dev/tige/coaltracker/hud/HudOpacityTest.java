package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.core.Mod;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudOpacityTest {
	@Test
	void defaultKeepsTheOldLook() {
		int old = Mod.cfg.hudOpacity;
		try {
			Mod.cfg.hudOpacity = 85;
			assertEquals(0xD9, HudCards.cardFill(false) >>> 24);
			assertEquals(0x1F, HudCards.cardBorder() >>> 24);
			assertEquals(0x80, HudCards.classicFill(true) >>> 24);
			assertEquals(0x40, HudCards.classicFill(false) >>> 24);
		} finally {
			Mod.cfg.hudOpacity = old;
		}
	}

	@Test
	void zeroIsInvisibleAndHundredIsSolid() {
		int old = Mod.cfg.hudOpacity;
		try {
			Mod.cfg.hudOpacity = 0;
			assertEquals(0, HudCards.cardFill(false) >>> 24);
			assertEquals(0, HudCards.cardBorder() >>> 24);
			assertEquals(0, HudCards.classicFill(true) >>> 24);
			Mod.cfg.hudOpacity = 100;
			assertEquals(0xFF, HudCards.cardFill(false) >>> 24);
			Mod.cfg.hudOpacity = 250; // a hand-edited config is clamped
			assertEquals(0xFF, HudCards.cardFill(false) >>> 24);
		} finally {
			Mod.cfg.hudOpacity = old;
		}
	}
}
