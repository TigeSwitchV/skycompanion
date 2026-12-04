package dev.tige.coaltracker.heatmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where this session's own broken blocks were (2.24.0, idea M17). Every block the block hook counts
 * as the player's own break lands in a square of {@link #CELL}×{@link #CELL} blocks seen from above,
 * kept apart per lobby because every Crystal Hollows lobby is generated differently. A second,
 * lobby-independent tally keeps blocks by zone and height band, which does carry over between lobbies.
 *
 * It stores only what the player broke; nothing is shown in the world. No game classes, so it is
 * unit tested. Used on the client thread only.
 */
public final class HeatmapRecorder {
	public static final int CELL = 4;
	public static final int BAND = 10;
	/** Squares kept per session; past this, blocks still count in the zone tally and the map says it is cut short. */
	public static final int MAX_CELLS = 4_000;
	public static final int FORMAT_VERSION = 1;

	static final class Cell {
		final int cx, cz;
		final int zone;
		long sumY = 0, count = 0;
		final Map<String, Integer> blocks = new LinkedHashMap<>(4);
		Cell(int cx, int cz, int zone) { this.cx = cx; this.cz = cz; this.zone = zone; }
	}

	static final class Lobby {
		final String name, area;
		final Map<Long, Cell> cells = new LinkedHashMap<>();
		Lobby(String name, String area) { this.name = name; this.area = area; }
	}

	private final List<Lobby> lobbies = new ArrayList<>();
	private final List<String> zones = new ArrayList<>();
	/** zone index -> band start (y) -> block -> count */
	private final Map<Integer, Map<Integer, Map<String, Long>>> bands = new LinkedHashMap<>();
	private final Map<String, Long> totals = new HashMap<>();
	private int cellCount = 0;
	private long blocks = 0, dropped = 0;
	private String routeName = null;
	private List<int[]> routePoints = null;

	public long blocks() { return blocks; }
	public int cells() { return cellCount; }
	public boolean hasData() { return blocks > 0; }

	public void reset() {
		lobbies.clear();
		zones.clear();
		bands.clear();
		totals.clear();
		cellCount = 0;
		blocks = 0;
		dropped = 0;
		routeName = null;
		routePoints = null;
	}

	/** One block the player broke. Lobby, area and zone may be null when the sidebar or tab list does not show them. */
	public void onBlock(String block, int x, int y, int z, String lobby, String area, String zone) {
		if (block == null) return;
		blocks++;
		totals.merge(block, 1L, Long::sum);
		int zi = zoneIndex(zone);
		int band = Math.floorDiv(y, BAND) * BAND;
		bands.computeIfAbsent(zi, k -> new LinkedHashMap<>()).computeIfAbsent(band, k -> new LinkedHashMap<>()).merge(block, 1L, Long::sum);

		Lobby l = lobby(lobby == null ? "" : lobby, area == null ? "" : area);
		int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
		long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
		Cell c = l.cells.get(key);
		if (c == null) {
			if (cellCount >= MAX_CELLS) {
				dropped++;
				return;
			}
			c = new Cell(cx, cz, zi);
			l.cells.put(key, c);
			cellCount++;
		}
		c.sumY += y;
		c.count++;
		c.blocks.merge(block, 1, Integer::sum);
	}

	/** The route followed this session, drawn on the map. The last one followed wins. */
	public void route(String name, List<int[]> points) {
		if (name == null || points == null || points.isEmpty()) return;
		if (name.equals(routeName) && routePoints != null && routePoints.size() == points.size()) return;
		routeName = name;
		routePoints = new ArrayList<>();
		for (int[] p : points) if (p != null && p.length == 3) routePoints.add(new int[]{p[0], p[1], p[2]});
	}

	private int zoneIndex(String zone) {
		String z = zone == null ? "" : zone;
		int i = zones.indexOf(z);
		if (i >= 0) return i;
		zones.add(z);
		return zones.size() - 1;
	}

	private Lobby lobby(String name, String area) {
		for (Lobby l : lobbies) if (l.name.equals(name)) return l;
		Lobby l = new Lobby(name, area);
		lobbies.add(l);
		return l;
	}

	/** The session file's "heatmap" part, or null when no block was recorded. */
	public JsonObject toJson() {
		if (blocks <= 0) return null;
		JsonObject o = new JsonObject();
		o.addProperty("formatVersion", FORMAT_VERSION);
		o.addProperty("cellSize", CELL);
		o.addProperty("bandSize", BAND);
		o.addProperty("blocks", blocks);
		o.addProperty("blocksNotMapped", dropped);
		o.addProperty("source", "own block breaks seen by the block hook");
		JsonArray zs = new JsonArray();
		for (String z : zones) zs.add(z);
		o.add("zones", zs);
		JsonObject tot = new JsonObject();
		totals.forEach(tot::addProperty);
		o.add("blockTotals", tot);
		JsonArray ls = new JsonArray();
		for (Lobby l : lobbies) {
			JsonObject lo = new JsonObject();
			lo.addProperty("lobby", l.name);
			lo.addProperty("area", l.area);
			JsonArray cells = new JsonArray();
			for (Cell c : l.cells.values()) {
				// [x, z, average y, zone index, {block: count}]
				JsonArray row = new JsonArray();
				row.add(c.cx);
				row.add(c.cz);
				row.add(Math.round((double) c.sumY / c.count));
				row.add(c.zone);
				JsonObject b = new JsonObject();
				c.blocks.forEach(b::addProperty);
				row.add(b);
				cells.add(row);
			}
			lo.add("cells", cells);
			ls.add(lo);
		}
		o.add("lobbies", ls);
		JsonArray bs = new JsonArray();
		bands.forEach((zi, byBand) -> byBand.forEach((band, byBlock) -> byBlock.forEach((block, n) -> {
			// [zone index, band start y, block, count]
			JsonArray row = new JsonArray();
			row.add(zi);
			row.add(band);
			row.add(block);
			row.add(n);
			bs.add(row);
		})));
		o.add("bands", bs);
		if (routeName != null) {
			JsonObject r = new JsonObject();
			r.addProperty("name", routeName);
			JsonArray pts = new JsonArray();
			for (int[] p : routePoints) {
				JsonArray a = new JsonArray();
				a.add(p[0]);
				a.add(p[1]);
				a.add(p[2]);
				pts.add(a);
			}
			r.add("points", pts);
			o.add("route", r);
		}
		return o;
	}
}
