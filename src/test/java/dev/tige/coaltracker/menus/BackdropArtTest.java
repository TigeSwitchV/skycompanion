package dev.tige.coaltracker.menus;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BackdropArtTest {
	static final BackdropArt.Colours MIDNIGHT = new BackdropArt.Colours(0x162036, 0x070B16, 0x0A0F1C, 0xA77BFF, 0x6AA8FF);

	static int brightness(int argb) {
		return ((argb >> 16) & 0xFF) + ((argb >> 8) & 0xFF) + (argb & 0xFF);
	}

	@Test
	void everyPixelIsOpaque() {
		for (int y = 0; y < 90; y += 3) for (int x = 0; x < 160; x += 3)
			assertEquals(0xFF, BackdropArt.argb(x, y, 160, 90, MIDNIGHT) >>> 24);
	}

	@Test
	void glowIsBrighterInTheMiddleThanAtTheCorners() {
		int w = 320, h = 180;
		int middle = BackdropArt.argb(w / 2, (int) (h * 0.38), w, h, MIDNIGHT);
		int corner = BackdropArt.argb(1, 1, w, h, MIDNIGHT);
		assertTrue(brightness(middle) > brightness(corner));
	}

	@Test
	void bottomRowIsGround() {
		int w = 320, h = 180;
		for (int x = 0; x < w; x += 7) assertEquals(0xFF0A0F1C, BackdropArt.argb(x, h - 1, w, h, MIDNIGHT));
	}

	@Test
	void groundFollowsTheMockupSteps() {
		assertEquals(640 / 720.0, BackdropArt.groundTop(0.01), 1e-9);
		assertEquals(600 / 720.0, BackdropArt.groundTop(300 / 1280.0), 1e-9);
		assertEquals(632 / 720.0, BackdropArt.groundTop(0.999), 1e-9);
	}

	@Test
	void crystalTintsThePixelsItCovers() {
		// Just above the ground in the middle of the tall right crystal (base 1050-1170, tip at y 430).
		int w = 1280, h = 720;
		int inside = BackdropArt.argb(1110, 590, w, h, MIDNIGHT);
		BackdropArt.Colours none = new BackdropArt.Colours(0x162036, 0x070B16, 0x0A0F1C, 0x162036, 0x162036);
		int plain = BackdropArt.argb(1110, 590, w, h, none);
		assertNotEquals(plain, inside);
		assertTrue((inside & 0xFF) > (plain & 0xFF), "the purple crystal adds blue");
	}

	@Test
	void crystalCoverageIsZeroAboveTheTip() {
		BackdropArt.Crystal k = BackdropArt.CRYSTALS[4];
		assertEquals(0, BackdropArt.coverage(k, k.tipX(), k.tipY() - 0.05, 1280, 720));
		assertEquals(1, BackdropArt.coverage(k, k.tipX(), 0.95, 1280, 720));
	}

	@Test
	void mixBlendsEndsExactly() {
		assertEquals(0x102030, BackdropArt.mix(0x102030, 0xFFFFFF, 0));
		assertEquals(0xFFFFFF, BackdropArt.mix(0x102030, 0xFFFFFF, 1));
		assertEquals(0x808080, BackdropArt.mix(0x000000, 0xFFFFFF, 0.5025));
	}

	@Test
	void starsAreSparse() {
		int stars = 0;
		for (int y = 0; y < 300; y++) for (int x = 0; x < 300; x++) if (BackdropArt.star(x, y, 300)) stars++;
		assertTrue(stars > 20 && stars < 300, "stars: " + stars);
	}
}
