package dev.tige.coaltracker.menus;

/**
 * The crystal scene behind the SkyCompanion menus (Tige's pick of 2026-12-06): a soft glow in the
 * middle fading to the theme's darkest colour, faint purple and blue crystals rising from the
 * bottom corners, a few stars and a blocky ground line. Pure maths over normalised coordinates so
 * it can be painted at any size and tested; {@link Backdrop} paints it once into a texture.
 */
public final class BackdropArt {
	private BackdropArt() {}

	/** The colours to paint with (RGB, alpha ignored). */
	public record Colours(int glow, int edge, int ground, int crystalA, int crystalB) {}

	/** A crystal: base from {@code left} to {@code right}, tip at ({@code tipX}, {@code tipY}); x as a share of the width, y of the height. */
	record Crystal(double left, double tipX, double right, double tipY, boolean a, double alpha) {}

	/** Placed like the approved mockup (1280 x 720). */
	static final Crystal[] CRYSTALS = {
			new Crystal(40 / 1280.0, 70 / 1280.0, 110 / 1280.0, 560 / 720.0, false, 0.14),
			new Crystal(90 / 1280.0, 140 / 1280.0, 190 / 1280.0, 470 / 720.0, true, 0.16),
			new Crystal(170 / 1280.0, 230 / 1280.0, 270 / 1280.0, 520 / 720.0, true, 0.16),
			new Crystal(980 / 1280.0, 1010 / 1280.0, 1050 / 1280.0, 580 / 720.0, false, 0.14),
			new Crystal(1050 / 1280.0, 1110 / 1280.0, 1170 / 1280.0, 430 / 720.0, true, 0.16),
			new Crystal(1150 / 1280.0, 1200 / 1280.0, 1240 / 1280.0, 540 / 720.0, true, 0.16),
			new Crystal(1210 / 1280.0, 1250 / 1280.0, 1280 / 1280.0, 500 / 720.0, false, 0.14),
	};

	/** The ground's top edge: {start x, top y} steps on the 1280 x 720 mockup. */
	static final int[][] GROUND = {{0, 640}, {80, 616}, {176, 656}, {296, 600}, {384, 632}, {524, 616}, {704, 664},
			{816, 624}, {916, 648}, {1048, 600}, {1144, 632}};

	/** Top of the ground at x (share of the width), as a share of the height. */
	static double groundTop(double fx) {
		double x = fx * 1280;
		int top = GROUND[0][1];
		for (int[] step : GROUND) if (x >= step[0]) top = step[1];
		return top / 720.0;
	}

	/** The opaque ARGB colour of pixel (x, y) of a w x h picture. */
	public static int argb(int x, int y, int w, int h, Colours c) {
		double fx = (x + 0.5) / w, fy = (y + 0.5) / h;
		if (fy >= groundTop(fx)) return 0xFF000000 | (c.ground() & 0xFFFFFF);
		// Glow: round on screen whatever the shape, centred a little above the middle.
		double dx = (fx - 0.5) * w / h, dy = fy - 0.38;
		double t = Math.min(1, Math.sqrt(dx * dx + dy * dy) / 0.95);
		t = t * t * (3 - 2 * t);
		int rgb = mix(c.glow(), c.edge(), t);
		for (Crystal k : CRYSTALS) {
			double a = coverage(k, fx, fy, w, h);
			if (a <= 0) continue;
			// The left face catches a little more light, so each crystal reads as faceted.
			double face = fx < k.tipX() ? 1.35 : 1.0;
			rgb = mix(rgb, k.a() ? c.crystalA() : c.crystalB(), Math.min(1, a * k.alpha() * face));
		}
		if (fy < 0.42 && star(x, y, w)) rgb = mix(rgb, 0xE9E9EC, 0.35);
		return 0xFF000000 | rgb;
	}

	/** How much of the pixel the crystal covers (0 to 1), with a one-pixel soft edge. */
	static double coverage(Crystal k, double fx, double fy, int w, int h) {
		if (fy < k.tipY() || fx < k.left() || fx > k.right()) return 0;
		double up = (1 - fy) / (1 - k.tipY()); // 0 at the bottom, 1 at the tip
		double lo = k.left() + (k.tipX() - k.left()) * up;
		double hi = k.right() - (k.right() - k.tipX()) * up;
		if (fx < lo || fx > hi) {
			double out = Math.min(Math.abs(fx - lo), Math.abs(fx - hi)) * w;
			return Math.max(0, 1 - out);
		}
		return 1;
	}

	/** A sparse, fixed sprinkle of stars (about one in 900 pixels). */
	static boolean star(int x, int y, int w) {
		int h = (x * 73856093) ^ (y * 19349663) ^ (w * 83492791);
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		h ^= h >>> 15;
		return Math.floorMod(h, 900) == 0;
	}

	/** Blend of two RGB colours: t = 0 gives a, 1 gives b. */
	static int mix(int a, int b, double t) {
		t = Math.max(0, Math.min(1, t));
		int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
		int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
		int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return (r << 16) | (g << 8) | bl;
	}
}
