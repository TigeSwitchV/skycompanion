package dev.tige.coaltracker.gui;

/**
 * The SkyCompanion logo (3.40.0, Tige's pick "H"): an amber hexagon with a pickaxe cut out of it,
 * drawn on a 24 x 24 grid. Pure geometry so it can be painted at any pixel size and tested.
 */
public final class LogoShape {
	private LogoShape() {}

	private static final double[][] HEX = {{12, 1.8}, {20.8, 6.9}, {20.8, 17.1}, {12, 22.2}, {3.2, 17.1}, {3.2, 6.9}};
	/** The pickaxe head: a curved bar from (6.5, 9.6) over (12, 5.6) to (17.5, 9.6), back through (12, 8.4). */
	private static final double[][] HEAD = head();
	private static final double COS = Math.cos(Math.toRadians(40)), SIN = Math.sin(Math.toRadians(40));

	private static double[][] head() {
		int n = 16;
		double[][] p = new double[n + 2][];
		for (int i = 0; i <= n; i++) {
			double t = i / (double) n, u = 1 - t;
			p[i] = new double[]{u * u * 6.5 + 2 * u * t * 12 + t * t * 17.5, u * u * 9.6 + 2 * u * t * 5.6 + t * t * 9.6};
		}
		p[n + 1] = new double[]{12, 8.4};
		return p;
	}

	/** True when the point (on the 24 grid) is part of the amber logo. */
	public static boolean inside(double x, double y) {
		if (!inPolygon(HEX, x, y)) return false;
		// Undo the pickaxe's -40 degree turn about the centre.
		double dx = x - 12, dy = y - 12;
		double px = 12 + dx * COS - dy * SIN, py = 12 + dx * SIN + dy * COS;
		boolean handle = capsule(px, py, 12, 8.9, 12, 16.1, 0.9);
		boolean head = inPolygon(HEAD, px, py) || nearEdge(HEAD, px, py, 0.6);
		return !(handle || head);
	}

	/** Share of a pixel covered, for a square of side {@code n} pixels holding the 24 grid; 4 x 4 samples. */
	public static double coverage(int n, int x, int y) {
		int hits = 0;
		for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
			double gx = (x + (i + 0.5) / 4) * 24 / n, gy = (y + (j + 0.5) / 4) * 24 / n;
			if (inside(gx, gy)) hits++;
		}
		return hits / 16.0;
	}

	private static boolean inPolygon(double[][] p, double x, double y) {
		boolean in = false;
		for (int i = 0, j = p.length - 1; i < p.length; j = i++) {
			if ((p[i][1] > y) != (p[j][1] > y) && x < (p[j][0] - p[i][0]) * (y - p[i][1]) / (p[j][1] - p[i][1]) + p[i][0]) in = !in;
		}
		return in;
	}

	private static boolean nearEdge(double[][] p, double x, double y, double r) {
		for (int i = 0, j = p.length - 1; i < p.length; j = i++) {
			if (segDist(x, y, p[j][0], p[j][1], p[i][0], p[i][1]) <= r) return true;
		}
		return false;
	}

	private static boolean capsule(double x, double y, double ax, double ay, double bx, double by, double r) {
		return segDist(x, y, ax, ay, bx, by) <= r;
	}

	private static double segDist(double x, double y, double ax, double ay, double bx, double by) {
		double vx = bx - ax, vy = by - ay, len = vx * vx + vy * vy;
		double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * vx + (y - ay) * vy) / len));
		double cx = ax + t * vx - x, cy = ay + t * vy - y;
		return Math.sqrt(cx * cx + cy * cy);
	}
}
