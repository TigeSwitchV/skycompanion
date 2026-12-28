package dev.tige.coaltracker.kit;

import dev.tige.coaltracker.kit.KitLayout.Box;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class KitLayoutTest {
	/** GUI sizes the game really gives: 1080p at scale 1 to 4, 1440p at 3, a small window, the smallest allowed. */
	private static final int[][] SIZES = {{1920, 1080}, {960, 540}, {640, 360}, {480, 270}, {853, 480}, {427, 240}, {320, 240}};

	private static boolean overlap(Box a, Box b) {
		return a.x0() < b.x1() && b.x0() < a.x1() && a.y0() < b.y1() && b.y0() < a.y1();
	}

	@Test
	void nothingOverlapsOrLeavesTheWindow() {
		for (int[] s : SIZES) for (int n = 2; n <= 10; n++) {
			KitLayout l = new KitLayout(s[0], s[1], n);
			String at = s[0] + "x" + s[1] + " with " + n;
			List<Box> all = new ArrayList<>(l.left);
			all.addAll(l.right);
			all.addAll(l.bottom);
			for (int i = 0; i < all.size(); i++) {
				Box b = all.get(i);
				assertTrue(b.x0() >= 0 && b.y0() >= l.headerH && b.x1() <= s[0] && b.y1() <= s[1], at + ": " + b);
				for (int j = i + 1; j < all.size(); j++) assertFalse(overlap(b, all.get(j)), at + ": " + b + " and " + all.get(j));
				assertFalse(overlap(b, l.figure), at + ": character and " + b);
			}
			assertTrue(l.left.getLast().y1() <= l.bottomTitleY, at + ": heading under a card");
			assertTrue(l.figure.w() > 40 && l.figure.h() > 100, at + ": " + l.figure);
			assertTrue(l.bottom.size() >= 2 && l.bottom.size() <= n, at);
		}
	}

	@Test
	void conceptSizeShowsFourFullBottomCards() {
		KitLayout l = new KitLayout(960, 540, 4);
		assertEquals(4, l.bottom.size());
		assertEquals(KitLayout.Look.FULL, l.look);
		assertEquals(KitLayout.Look.SMALL, new KitLayout(480, 270, 4).look);
	}

	@Test
	void anOpenedCardStaysOnTheWindow() {
		for (int[] s : SIZES) {
			KitLayout l = new KitLayout(s[0], s[1], 4);
			List<Box> all = new ArrayList<>(l.left);
			all.addAll(l.right);
			all.addAll(l.bottom);
			for (Box c : all) for (int h : new int[]{60, 200, 2000}) {
				Box b = l.grown(c, 280, h);
				assertTrue(b.x0() >= 0 && b.y0() >= 0 && b.x1() <= s[0] && b.y1() <= s[1], s[0] + "x" + s[1] + ": " + b);
			}
			// It grows out of its own card: left cards keep their left edge, right cards their right one.
			assertEquals(l.left.getFirst().x0(), l.grown(l.left.getFirst(), 200, 100).x0());
			assertEquals(l.right.getFirst().x1(), l.grown(l.right.getFirst(), 200, 100).x1());
		}
	}

	@Test
	void growingStartsAtTheCardAndEndsAtThePanel() {
		Box a = new Box(10, 10, 110, 60), b = new Box(10, 5, 210, 305);
		assertEquals(a, KitLayout.between(a, b, 0f));
		assertEquals(b, KitLayout.between(a, b, 1f));
	}
}
