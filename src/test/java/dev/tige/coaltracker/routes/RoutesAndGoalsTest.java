package dev.tige.coaltracker.routes;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.gui.Pages;
import dev.tige.coaltracker.gui.Row;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutesAndGoalsTest {
	@AfterEach
	void tearDown() {
		Mod.cfg = new Config();
		Mod.TRACKER.reset();
		Mod.TRACKER.lifetime.clear();
		Mod.playerPos = null;
	}

	@Test
	void pointsLandWhereTheCameraLooks() {
		// Looking south (+Z), level, 90 degree vertical field of view, square screen.
		double[] ahead = Projection.project(0, 0, 0, 0, 0, 90, 200, 200, 0, 0, 10);
		assertEquals(100, ahead[0], 1e-6);
		assertEquals(100, ahead[1], 1e-6);
		assertEquals(10, ahead[2], 1e-6);
		// West (+X is east) of a south-facing camera is to the right... +X is to the player's left when facing south.
		double[] left = Projection.project(0, 0, 0, 0, 0, 90, 200, 200, 5, 0, 10);
		assertEquals(50, left[0], 1e-6);
		double[] above = Projection.project(0, 0, 0, 0, 0, 90, 200, 200, 0, 5, 10);
		assertEquals(50, above[1], 1e-6);
		// Behind the camera: not drawn.
		assertNull(Projection.project(0, 0, 0, 0, 0, 90, 200, 200, 0, 0, -10));
		// Turn to face west (yaw 90): a point to the west is now dead ahead.
		double[] west = Projection.project(0, 0, 0, 90, 0, 90, 200, 200, -10, 0, 0);
		assertEquals(100, west[0], 1e-6);
		assertEquals(100, west[1], 1e-6);
		// Look straight down at a point below.
		double[] below = Projection.project(0, 10, 0, 0, 90, 90, 200, 200, 0, 0, 0);
		assertEquals(100, below[0], 1e-6);
		assertEquals(100, below[1], 1e-6);
		// Wider screen: same world offset sits closer to the middle horizontally.
		double[] wide = Projection.project(0, 0, 0, 0, 0, 90, 400, 200, 5, 0, 10);
		assertEquals(150, wide[0], 1e-6);
	}

	@Test
	void blockRoutesAreBuiltEditedAndSaved(@TempDir Path dir) throws Exception {
		RouteBook book = new RouteBook();
		// The add key with no route followed starts a new one.
		RouteBook.Toggled t = book.toggleBlock(1, 64, 2, "Crystal Hollows");
		assertTrue(t.added());
		assertEquals(1, t.number());
		Route r = t.route();
		assertEquals("Route 1", r.name);
		assertSame(r, book.following());
		book.toggleBlock(5, 64, 2, "Crystal Hollows");
		book.toggleBlock(9, 64, 2, "Crystal Hollows");
		assertEquals(3, r.points.size());
		// Pressing it on a waypoint again removes it.
		t = book.toggleBlock(5, 64, 2, "Crystal Hollows");
		assertFalse(t.added());
		assertEquals(2, t.number());
		assertEquals(2, r.points.size());
		book.insertPoint(r, 1, 5, 65, 2);
		assertArrayEquals(new int[]{5, 65, 2}, r.points.get(1));
		assertEquals(2, book.movePoint(r, 1, 1));
		assertArrayEquals(new int[]{9, 64, 2}, r.points.get(1));
		book.setPoint(r, 0, -3, 70, 4);
		assertArrayEquals(new int[]{-3, 70, 4}, r.points.get(0));
		assertTrue(book.renameRoute(r, "Coal loop"));
		Route second = book.newRoute("Second", "");
		assertSame(second, book.following());
		assertFalse(book.renameRoute(book.route("Second"), "coal loop"));
		assertSame(r, book.route("coal loop"));

		assertEquals("Waypoint 1", book.addWaypoint(null, "Crystal Hollows", 10.7, 64.2, -3.2).name);
		assertEquals(-4, book.waypoints().get(0).z);
		assertEquals("Waypoint 2", book.addWaypoint(" ", null, 0, 0, 0).name);
		assertTrue(book.removeWaypoint("waypoint 2"));
		assertFalse(book.removeWaypoint("nope"));

		// Old files (walked routes from before 3.4.0) still load with their statistics.
		Path file = dir.resolve("routes.json");
		Files.writeString(file, "{\"waypoints\":[{\"name\":\"Nucleus\",\"area\":\"Crystal Hollows\",\"x\":513,\"y\":106,\"z\":513,\"visible\":true}],"
				+ "\"routes\":[{\"name\":\"Loop\",\"area\":\"\",\"points\":[[0,0,0],[3,4,0]],\"laps\":2,\"activeMs\":600000,\"coins\":100000.0,\"items\":5000}]}");
		RouteBook loaded = new RouteBook();
		loaded.load(file);
		assertEquals("Nucleus", loaded.waypoints().get(0).name);
		assertEquals(5, loaded.route("loop").length(), 1e-9);
		assertEquals(600_000, loaded.route("Loop").coinsPerHour(), 1e-6);
		assertEquals(300_000, loaded.route("Loop").lapMs());
		assertFalse(loaded.route("Loop").beacon); // beacons are off for routes saved before 3.4.1
		Files.writeString(file, "garbage");
		RouteBook broken = new RouteBook();
		broken.load(file);
		assertTrue(broken.routes().isEmpty());
	}

	@Test
	void waypointsAdvanceWithinReachAndKeysSkip() {
		RouteBook book = new RouteBook();
		Route r = book.newRoute("Tri", "");
		r.points.add(new int[]{0, 0, 0});
		r.points.add(new int[]{10, 0, 0});
		r.points.add(new int[]{10, 0, 10});
		book.follow(r);
		// Eyes 3.9 blocks from the middle of block 1: within 4, moves on.
		book.advance(0.5 + 3.9, 0.5, 0.5, 4);
		assertEquals(1, book.current());
		book.advance(0.5 + 3.9, 0.5, 0.5, 4); // 6.1 from block 2: stays
		assertEquals(1, book.current());
		book.advance(10.5, 0.5, 4.4, 4);      // within 4 of block 2 at (10,0,0)
		assertEquals(2, book.current());
		book.advance(10.5, 0.5, 7, 4);        // within 4 of block 3: back to the first, one lap
		assertEquals(0, book.current());
		assertEquals(1, r.laps);

		// Previous: back to waypoint 3 while standing next to it does not jump straight on again.
		book.previous();
		assertEquals(2, book.current());
		book.advance(10.5, 0.5, 7, 4);
		assertEquals(2, book.current());
		book.advance(10.5, 0.5, 20, 4);       // walk away once...
		book.advance(10.5, 0.5, 7, 4);        // ...and come back: now it moves on
		assertEquals(0, book.current());
		assertEquals(2, r.laps);
		book.next();
		assertEquals(1, book.current());
		assertEquals(2, r.laps);              // skipping never counts a lap
		book.setCurrent(2);
		assertEquals(2, book.current());

		// Removing a waypoint before the current one keeps the same waypoint current.
		book.removePoint(r, 0);
		assertEquals(1, book.current());
		assertArrayEquals(new int[]{10, 0, 10}, r.points.get(book.current()));
	}

	@Test
	void followingOnlyCountsWhatWasEarnedMeanwhile() {
		RouteBook book = new RouteBook();
		Route r = book.newRoute("Tri", "");
		book.follow(r);
		// The session already had 5,000 coins before following: not credited.
		book.tickFollowing(60_000, 5_000, 100);
		assertEquals(0, r.coins, 1e-9);
		book.tickFollowing(120_000, 7_000, 200);
		assertEquals(60_000, r.activeMs);
		assertEquals(2_000, r.coins, 1e-9);
		assertEquals(100, r.items);
		// Session reset: totals drop, nothing negative is added.
		book.tickFollowing(1_000, 10, 1);
		assertEquals(2_000, r.coins, 1e-9);
		book.tickFollowing(2_000, 30, 2);
		assertEquals(2_020, r.coins, 1e-9);
		book.follow(null);
		assertNull(book.following());
		assertTrue(book.removeRoute("tri"));
	}

	@Test
	void onlyPreviousCurrentAndNextAreShown() {
		List<RouteBook.Shown> s = RouteBook.visible(10, 0, 1, 1);
		assertEquals(3, s.size());
		assertEquals(new RouteBook.Shown(0, 0), s.get(0));
		assertTrue(s.contains(new RouteBook.Shown(1, 1)));
		assertTrue(s.contains(new RouteBook.Shown(9, -1)));      // wraps round the loop
		assertEquals(2, RouteBook.visible(2, 1, 1, 1).size());   // a two-point loop shows each once
		assertEquals(1, RouteBook.visible(5, 2, 0, 0).size());
		assertEquals(0, RouteBook.visible(0, 0, 1, 1).size());
	}

	@Test
	void coleweightRoutesRoundTrip() {
		String text = "[{\"x\":10,\"y\":64,\"z\":-3,\"r\":0,\"g\":1,\"b\":0,\"options\":{\"name\":2}},"
				+ "{\"x\":1,\"y\":65,\"z\":2,\"r\":0,\"g\":1,\"b\":0,\"options\":{\"name\":1}},"
				+ "{\"x\":-5.7,\"y\":60,\"z\":0,\"r\":1,\"g\":0,\"b\":0,\"options\":{\"name\":\"3\"}}]";
		List<int[]> pts = ColeweightFormat.parse(text);
		assertEquals(3, pts.size());
		assertArrayEquals(new int[]{1, 65, 2}, pts.get(0));      // sorted by the number names
		assertArrayEquals(new int[]{10, 64, -3}, pts.get(1));
		assertArrayEquals(new int[]{-6, 60, 0}, pts.get(2));
		List<int[]> back = ColeweightFormat.parse(ColeweightFormat.write(pts));
		assertEquals(3, back.size());
		for (int i = 0; i < 3; i++) assertArrayEquals(pts.get(i), back.get(i));
		// Text names keep list order.
		List<int[]> named = ColeweightFormat.parse("[{\"x\":5,\"y\":1,\"z\":1,\"options\":{\"name\":\"b\"}},{\"x\":2,\"y\":1,\"z\":1,\"options\":{\"name\":\"a\"}}]");
		assertEquals(5, named.get(0)[0]);
		assertNull(ColeweightFormat.parse("hello"));
		assertNull(ColeweightFormat.parse("[{\"x\":1}]"));
		assertNull(ColeweightFormat.parse("[]"));
		assertNull(ColeweightFormat.parse(null));
	}

	@Test
	void goalsTrackProgressAndTimeLeft() {
		Stats session = new Stats(), lifetime = new Stats();
		int coal = MaterialRegistry.byKey("COAL").index;
		session.units[coal] = 20_000;
		session.coins = 50_000;
		session.activeMs = 1_800_000; // 40k coal/hr, 100k coins/hr
		lifetime.units[coal] = 900_000;

		Goals.Progress p = Goals.progress(new Goal("COAL", 100_000, false), session, lifetime);
		assertEquals(0.2, p.fraction(), 1e-9);
		assertEquals(80_000, p.remaining(), 1e-9);
		assertEquals(2 * 3_600_000L, p.etaMs());
		assertEquals("2h 0m", Goals.eta(p));

		Goals.Progress life = Goals.progress(new Goal("COAL", 1_000_000, true), session, lifetime);
		assertEquals(0.9, life.fraction(), 1e-9);
		assertEquals("2h 30m", Goals.eta(life));

		Goals.Progress coins = Goals.progress(new Goal(Goal.COINS, 40_000, false), session, lifetime);
		assertTrue(coins.done());
		assertEquals("done", Goals.eta(coins));
		assertEquals("no rate yet", Goals.eta(Goals.progress(new Goal("MITHRIL", 10, false), session, lifetime)));
		assertEquals("Coins", Goals.label(new Goal(Goal.COINS, 1, false)));

		List<Goal> goals = new ArrayList<>(List.of(new Goal(Goal.COINS, 40_000, false), new Goal("COAL", 100_000, false)));
		assertEquals(1, Goals.newlyReached(goals, session, lifetime).size());
		assertTrue(Goals.newlyReached(goals, session, lifetime).isEmpty()); // only announced once
		session.clear();                                                    // new session
		assertTrue(Goals.newlyReached(goals, session, lifetime).isEmpty());
		assertFalse(goals.get(0).reached);                                  // can be reached again
	}

	@Test
	void goalsAndRoutesPagesWork() {
		Mod.cfg = new Config();
		Mod.TRACKER.reset();
		List<Row> g = Pages.build(Pages.Page.GOALS, () -> { });
		Row.Buttons add = (Row.Buttons) g.stream().filter(r -> r instanceof Row.Buttons).findFirst().orElseThrow();
		add.buttons().get(0).action().run();
		assertEquals(1, Mod.cfg.goals.size());
		assertEquals(Goal.COINS, Mod.cfg.goals.get(0).what);
		assertEquals(1_000_000, Mod.cfg.goals.get(0).target, 1e-9);
		g = Pages.build(Pages.Page.GOALS, () -> { });
		assertTrue(g.stream().anyMatch(r -> r instanceof Row.Pick p && p.cells()[0].equals("§e★ §f1.00M Coins §a(session)") && p.cells()[3].equals("§fno rate yet")));

		Mod.playerPos = new double[]{12.5, 70, -8.5};
		int before = Mod.ROUTES.waypoints().size();
		List<Row> r = Pages.build(Pages.Page.ROUTES, () -> { });
		Row.Buttons wb = (Row.Buttons) r.stream().filter(x -> x instanceof Row.Buttons b && b.buttons().get(0).label().equals("Add here")).findFirst().orElseThrow();
		wb.buttons().get(0).action().run();
		assertEquals(before + 1, Mod.ROUTES.waypoints().size());
		Waypoint w = Mod.ROUTES.waypoints().get(before);
		assertEquals(-9, w.z);
		assertEquals(69, w.y); // no block looked at: the block under the player's feet
		r = Pages.build(Pages.Page.ROUTES, () -> { });
		assertTrue(r.stream().anyMatch(x -> x instanceof Row.Pick p && p.selected() && p.cells()[2].equals("12, 69, -9")));
		assertNotNull(w.name);
		Mod.ROUTES.removeWaypoint(w.name);
	}
}
