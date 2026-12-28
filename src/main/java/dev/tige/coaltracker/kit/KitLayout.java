package dev.tige.coaltracker.kit;

import java.util.ArrayList;
import java.util.List;

/**
 * Where everything sits on the kit viewer (KV3, 4.0.0-beta.48), in GUI units: armor down the left, equipment down the
 * right, the character between them, and tools, weapons and the pet along the bottom. Cards keep less text on a
 * small window or a big GUI scale instead of overlapping. Pure maths, so it is unit tested.
 */
public final class KitLayout {
	public record Box(int x0, int y0, int x1, int y1) {
		public int w() { return x1 - x0; }

		public int h() { return y1 - y0; }

		public boolean has(double x, double y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
	}

	/** How much a card shows: a big icon and two rows of stats, a smaller one, or only the name and one or two rows. */
	public enum Look { FULL, MEDIUM, SMALL }

	public final int width, height, margin, headerH, gap, cardH;
	public final Look look;
	/** Baselines of the "Armor" / "Equipment" headings and of the bottom row's heading. */
	public final int sideTitleY, bottomTitleY;
	public final List<Box> left = new ArrayList<>(), right = new ArrayList<>(), bottom = new ArrayList<>();
	public final Box figure;

	static final int SIDE = 4, TITLE_H = 14;

	/** @param wanted how many bottom cards there are; fewer fit on a narrow window, never fewer than two */
	public KitLayout(int width, int height, int wanted) {
		this.width = width;
		this.height = height;
		boolean roomy = height >= 400;
		margin = clamp(Math.round(width * 0.029f), 6, 40);
		headerH = roomy ? 44 : 26;
		int foot = roomy ? 22 : 6;
		int minGap = roomy ? 7 : 4;
		int between = roomy ? 10 : 4;
		int cards = height - headerH - 2 * TITLE_H - between - foot - (SIDE - 1) * minGap;
		cardH = clamp(cards / (SIDE + 1), 26, 72);
		look = cardH >= 70 ? Look.FULL : cardH >= 46 ? Look.MEDIUM : Look.SMALL;

		int bottomTop = height - foot - cardH;
		bottomTitleY = bottomTop - TITLE_H;
		sideTitleY = headerH;
		int sideTop = headerH + TITLE_H;
		// A tall window spreads the four side cards a little, but keeps them together as a column.
		int room = bottomTitleY - between - sideTop - SIDE * cardH;
		gap = clamp(room / (SIDE - 1), Math.min(minGap, 4), 16);
		// On a narrow window the side cards take what the character can spare, so names and stats stay whole.
		int colW = clamp(Math.round(width * 0.245f), Math.min(190, (width - 2 * margin - 112) / 2), 300);
		for (int i = 0; i < SIDE; i++) {
			int y = sideTop + i * (cardH + gap);
			left.add(new Box(margin, y, margin + colW, y + cardH));
			right.add(new Box(width - margin - colW, y, width - margin, y + cardH));
		}
		figure = new Box(margin + colW + 4, headerH, width - margin - colW - 4, bottomTitleY - 2);

		int avail = width - 2 * margin, minW = roomy ? 190 : clamp(width / 5, 100, 140);
		int fit = Math.max(2, (avail + minGap) / (minW + minGap));
		int n = clamp(wanted, 1, fit);
		int w = Math.min(colW, (avail - (n - 1) * minGap) / n);
		int x = (width - n * w - (n - 1) * minGap) / 2;
		for (int i = 0; i < n; i++) bottom.add(new Box(x + i * (w + minGap), bottomTop, x + i * (w + minGap) + w, bottomTop + cardH));
	}

	/** How many units tall one block of the character is drawn, so the whole figure with a held item fits its box. */
	public int figureSize() {
		return Math.max(16, Math.min(figure.h() * 45 / 100, figure.w() * 70 / 100));
	}

	/**
	 * The opened card: it covers the card it grew from and is {@code w} x {@code h}, moved only as far as needed to
	 * stay on the window. A card at the bottom therefore grows upward.
	 */
	public Box grown(Box card, int w, int h) {
		int edge = Math.min(8, margin), top = Math.max(edge, headerH - 4);
		int gw = clamp(Math.max(w, card.w()), 60, width - 2 * edge), gh = clamp(Math.max(h, card.h()), 40, height - edge - top);
		// Right-hand cards keep their right edge, the others their left one.
		int x = card.x0() + card.w() / 2 > width / 2 && card.x1() >= width - margin ? card.x1() - gw : card.x0();
		x = clamp(x, edge, width - edge - gw);
		int y = clamp(card.y0(), top, height - edge - gh);
		return new Box(x, y, x + gw, y + gh);
	}

	/** A box part of the way from {@code a} to {@code b}. */
	public static Box between(Box a, Box b, float t) {
		return new Box(mix(a.x0(), b.x0(), t), mix(a.y0(), b.y0(), t), mix(a.x1(), b.x1(), t), mix(a.y1(), b.y1(), t));
	}

	private static int mix(int a, int b, float t) {
		return Math.round(a + (b - a) * t);
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}
}
