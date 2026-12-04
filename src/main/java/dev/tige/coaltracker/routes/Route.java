package dev.tige.coaltracker.routes;

import java.util.ArrayList;
import java.util.List;

/** A recorded path, with what the player earned while following it. */
public class Route {
	public String name = "";
	public String area = "";
	/** Block positions along the path, each {x, y, z}. */
	public List<int[]> points = new ArrayList<>();
	public int laps = 0;
	/** Mining time, coins and items counted while this route was being followed. */
	public long activeMs = 0;
	public double coins = 0;
	public long items = 0;
	/** Beam of light up from each shown waypoint (3.4.1). Old files load this as off. */
	public boolean beacon = false;

	/** Length of the path in blocks. */
	public double length() {
		double total = 0;
		for (int i = 1; i < points.size(); i++) total += distance(points.get(i - 1), points.get(i)[0], points.get(i)[1], points.get(i)[2]);
		return total;
	}

	public double coinsPerHour() {
		return activeMs < 10_000 ? 0 : coins * 3_600_000.0 / activeMs;
	}

	public double itemsPerHour() {
		return activeMs < 10_000 ? 0 : items * 3_600_000.0 / activeMs;
	}

	/** Average mining time per completed lap, or 0. */
	public long lapMs() {
		return laps <= 0 ? 0 : activeMs / laps;
	}

	static double distance(int[] p, double x, double y, double z) {
		double dx = p[0] - x, dy = p[1] - y, dz = p[2] - z;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
