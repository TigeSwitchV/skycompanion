package dev.tige.coaltracker.routes;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The player's standalone waypoints, routes, and the route being followed.
 * Routes are ordered lists of blocks the player picked (3.4.0; older routes are walked paths).
 * It only shows markers; it never moves the player or the camera.
 * Saved to config/coaltracker/routes.json on the background thread.
 */
public final class RouteBook {
	public static final int MAX_POINTS = 2_000;

	/** What is written to disk. */
	static final class Saved {
		List<Waypoint> waypoints = new ArrayList<>();
		List<Route> routes = new ArrayList<>();
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private Saved data = new Saved();
	private Path file = null;

	private Route following = null;
	/** Index of the current waypoint of the followed route. */
	private int current = 0;
	/**
	 * Auto-advance waits until the player has been out of reach of the current waypoint once.
	 * Set after a manual skip, so going back to a waypoint you stand next to does not jump on again.
	 */
	private boolean armed = true;
	private long lastActiveMs = -1, lastItems = 0;
	private double lastCoins = 0;

	public List<Waypoint> waypoints() { return data.waypoints; }
	public List<Route> routes() { return data.routes; }
	public Route following() { return following; }
	/** Index of the current waypoint of the followed route. */
	public int current() {
		Route r = following;
		return r == null || r.points.isEmpty() ? 0 : Math.min(current, r.points.size() - 1);
	}

	public void load(Path path) {
		file = path;
		try {
			if (!Files.exists(path)) return;
			Saved read = parse(Files.readString(path));
			if (read != null) data = read;
		} catch (Exception e) {
			Mod.LOG.warn("Ignoring unreadable routes file", e);
		}
	}

	private static Saved parse(String json) {
		Saved read = GSON.fromJson(json, Saved.class);
		if (read == null) return null;
		if (read.waypoints == null) read.waypoints = new ArrayList<>();
		if (read.routes == null) read.routes = new ArrayList<>();
		read.waypoints.removeIf(w -> w == null || w.name == null);
		read.routes.removeIf(r -> r == null || r.name == null || r.points == null);
		for (Route r : read.routes) r.points.removeIf(p -> p == null || p.length != 3);
		return read;
	}

	/** The routes.json content as it would be saved now (settings export, G32). */
	public String toJson() {
		return GSON.toJson(data);
	}

	/** Replaces every saved waypoint and route (settings import, G32) and saves. Stops following a route. */
	public boolean replaceAll(String json) {
		Saved read;
		try {
			read = parse(json);
		} catch (Exception e) {
			Mod.LOG.warn("Ignoring unreadable imported routes", e);
			return false;
		}
		if (read == null) return false;
		following = null;
		current = 0;
		armed = true;
		lastActiveMs = -1;
		data = read;
		save();
		return true;
	}

	public void save() {
		Path path = file;
		if (path == null) return;
		String json = GSON.toJson(data);
		IoThread.run(() -> {
			try {
				Files.createDirectories(path.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(path, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save routes", e);
			}
		});
	}

	// ---- waypoints -----------------------------------------------------------------------------

	/** Adds a waypoint. Without a name it is called "Waypoint N". */
	public Waypoint addWaypoint(String name, String area, double x, double y, double z) {
		String n = name == null || name.isBlank() ? freeName("Waypoint ", true) : name.trim();
		Waypoint w = new Waypoint(n, area == null ? "" : area, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
		data.waypoints.add(w);
		save();
		return w;
	}

	public boolean removeWaypoint(String name) {
		boolean removed = data.waypoints.removeIf(w -> w.name.equalsIgnoreCase(name.trim()));
		if (removed) save();
		return removed;
	}

	private String freeName(String prefix, boolean waypoint) {
		for (int i = 1; ; i++) {
			String candidate = prefix + i;
			boolean taken = waypoint ? data.waypoints.stream().anyMatch(w -> w.name.equalsIgnoreCase(candidate))
					: data.routes.stream().anyMatch(r -> r.name.equalsIgnoreCase(candidate));
			if (!taken) return candidate;
		}
	}

	// ---- editing (3.4.0) ----------------------------------------------------------------------

	/** Makes an empty route, follows it and returns it. Waypoints are then added to it. */
	public Route newRoute(String name, String area) {
		Route r = new Route();
		r.name = name == null || name.isBlank() || route(name) != null ? freeName("Route ", false) : name.trim();
		r.area = area == null ? "" : area;
		data.routes.add(r);
		follow(r);
		save();
		return r;
	}

	/** Result of the add-waypoint key: which route, the waypoint number (1-based) and whether it was added or removed. */
	public record Toggled(Route route, int number, boolean added) {}

	/**
	 * The add-waypoint key: adds the block to the end of the followed route, or removes it if it
	 * is already one of its waypoints. With no route followed, a new route is made first.
	 */
	public Toggled toggleBlock(int x, int y, int z, String area) {
		Route r = following != null ? following : newRoute(null, area);
		for (int i = 0; i < r.points.size(); i++) {
			int[] p = r.points.get(i);
			if (p[0] == x && p[1] == y && p[2] == z) {
				removePoint(r, i);
				return new Toggled(r, i + 1, false);
			}
		}
		if (r.points.size() >= MAX_POINTS) return new Toggled(r, -1, false);
		r.points.add(new int[]{x, y, z});
		save();
		return new Toggled(r, r.points.size(), true);
	}

	/** Inserts a waypoint at an index (clamped to the list). */
	public void insertPoint(Route r, int index, int x, int y, int z) {
		if (r.points.size() >= MAX_POINTS) return;
		int at = Math.max(0, Math.min(index, r.points.size()));
		r.points.add(at, new int[]{x, y, z});
		if (r == following && at <= current && r.points.size() > 1) current++;
		save();
	}

	public void removePoint(Route r, int index) {
		if (index < 0 || index >= r.points.size()) return;
		r.points.remove(index);
		if (r == following) {
			if (index < current) current--;
			if (current >= r.points.size()) current = 0;
		}
		save();
	}

	/** Swaps a waypoint with its neighbour (by = -1 up, +1 down). Returns the new index. */
	public int movePoint(Route r, int index, int by) {
		int to = index + by;
		if (index < 0 || index >= r.points.size() || to < 0 || to >= r.points.size()) return index;
		java.util.Collections.swap(r.points, index, to);
		if (r == following) {
			if (current == index) current = to;
			else if (current == to) current = index;
		}
		save();
		return to;
	}

	public void setPoint(Route r, int index, int x, int y, int z) {
		if (index < 0 || index >= r.points.size()) return;
		r.points.set(index, new int[]{x, y, z});
		save();
	}

	public boolean renameRoute(Route r, String name) {
		if (name == null || name.isBlank()) return false;
		Route other = route(name);
		if (other != null && other != r) return false;
		r.name = name.trim();
		save();
		return true;
	}

	/** Adds a route read from the clipboard (Coleweight format), follows it and returns it. */
	public Route importRoute(List<int[]> points, String area) {
		Route r = newRoute(freeName("Imported ", false), area);
		for (int[] p : points) if (r.points.size() < MAX_POINTS) r.points.add(p);
		save();
		return r;
	}

	public Route route(String name) {
		for (Route r : data.routes) if (r.name.equalsIgnoreCase(name.trim())) return r;
		return null;
	}

	public boolean removeRoute(String name) {
		Route r = route(name);
		if (r == null) return false;
		if (following == r) following = null;
		data.routes.remove(r);
		save();
		return true;
	}

	// ---- following -----------------------------------------------------------------------------

	/** Starts (or with null, stops) following a route. Earnings from now on are added to it. */
	public void follow(Route route) {
		if (following != null) save();
		following = route;
		current = 0;
		armed = true;
		lastActiveMs = -1;
	}

	/** Makes a waypoint of the followed route the current one (Routes page). */
	public void setCurrent(int index) {
		Route r = following;
		if (r == null || index < 0 || index >= r.points.size()) return;
		current = index;
		armed = false;
	}

	/** Manual skip to the next waypoint (key). Does not count a lap. */
	public void next() {
		Route r = following;
		if (r == null || r.points.isEmpty()) return;
		current = (current() + 1) % r.points.size();
		armed = false;
	}

	/** Manual step back to the previous waypoint (key). */
	public void previous() {
		Route r = following;
		if (r == null || r.points.isEmpty()) return;
		int n = r.points.size();
		current = (current() - 1 + n) % n;
		armed = false;
	}

	/** Distance from a point (the player's eyes) to the middle of a waypoint block. */
	public static double distanceToBlock(int[] p, double x, double y, double z) {
		return Route.distance(p, x - 0.5, y - 0.5, z - 0.5);
	}

	/**
	 * Called every client tick while a route is followed, with the player's eye position: moves to
	 * the next waypoint once the player is within {@code reach} blocks of the current one. After
	 * the last waypoint it goes back to the first and counts a lap. One step per tick at most.
	 */
	public void advance(double x, double y, double z, double reach) {
		Route r = following;
		if (r == null || r.points.isEmpty()) return;
		int at = current();
		if (distanceToBlock(r.points.get(at), x, y, z) > reach) {
			armed = true;
			return;
		}
		if (!armed || r.points.size() < 2) return;
		current = at + 1;
		if (current >= r.points.size()) {
			current = 0;
			r.laps++;
			save();
		}
	}

	/** Called on the game tick in tracked areas while a route is followed: adds what the session earned since the last call. */
	public void tickFollowing(long sessionActiveMs, double sessionCoins, long sessionItems) {
		Route r = following;
		if (r == null) return;
		if (lastActiveMs >= 0 && sessionActiveMs >= lastActiveMs && sessionCoins >= lastCoins && sessionItems >= lastItems) {
			r.activeMs += sessionActiveMs - lastActiveMs;
			r.coins += sessionCoins - lastCoins;
			r.items += sessionItems - lastItems;
		}
		// Otherwise the session was reset or this is the first tick: start counting from here.
		lastActiveMs = sessionActiveMs;
		lastCoins = sessionCoins;
		lastItems = sessionItems;
	}

	/** Role of a shown waypoint: -k = k before the current one, 0 = current, +k = k after. */
	public record Shown(int index, int role) {}

	/** Which waypoints of an n-point loop to show around the current one, each once, current first. */
	public static List<Shown> visible(int n, int current, int behind, int ahead) {
		List<Shown> out = new ArrayList<>();
		if (n <= 0) return out;
		int at = Math.max(0, Math.min(current, n - 1));
		boolean[] used = new boolean[n];
		out.add(new Shown(at, 0));
		used[at] = true;
		for (int k = 1; k <= Math.max(behind, ahead); k++) {
			if (k <= ahead) {
				int i = (at + k) % n;
				if (!used[i]) { used[i] = true; out.add(new Shown(i, k)); }
			}
			if (k <= behind) {
				int i = ((at - k) % n + n) % n;
				if (!used[i]) { used[i] = true; out.add(new Shown(i, -k)); }
			}
		}
		return out;
	}
}
