package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.hud.HudElement;
import dev.tige.coaltracker.routes.Route;
import dev.tige.coaltracker.routes.Waypoint;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.economy.PriceHistory;
import dev.tige.coaltracker.storage.Exporter;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;

import static dev.tige.coaltracker.gui.CombatPages.*;
import static dev.tige.coaltracker.gui.ForgePages.*;
import static dev.tige.coaltracker.gui.GoalPages.*;
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Routes and waypoints page. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class RoutePages {
	private RoutePages() {}


	// ---- Routes -------------------------------------------------------------------------------

	static String selectedWaypoint = null, selectedRoute = null;
	/** Selected waypoint (0-based) of the selected route, or -1. */
	static int selectedPoint = -1;
	/** Notice from the clipboard buttons. */
	static String routeNotice = "";
	/** The block the player looks at (set by the client; null in tests or with nothing in reach). */
	public static java.util.function.Supplier<int[]> lookedAt = () -> null;
	/** Reads and writes the clipboard (set by the client). */
	public static java.util.function.Supplier<String> clipboardIn = () -> null;
	public static java.util.function.Consumer<String> clipboardOut = t -> { };

	/** The looked-at block, else the block under the player's feet, else null. */
	static int[] pickBlock() {
		int[] b = lookedAt.get();
		if (b != null) return b;
		double[] pos = Mod.playerPos;
		return pos == null ? null : new int[]{(int) Math.floor(pos[0]), (int) Math.floor(pos[1]) - 1, (int) Math.floor(pos[2])};
	}

	static String dist(double[] pos, int x, int y, int z) {
		if (pos == null) return "§7?";
		return Math.round(Math.sqrt(Math.pow(x + 0.5 - pos[0], 2) + Math.pow(y + 0.5 - pos[1], 2) + Math.pow(z + 0.5 - pos[2], 2))) + "m";
	}

	static List<Row> routes(Actions actions) {
		List<Row> rows = new ArrayList<>();
		double[] pos = Mod.playerPos;
		String area = Mod.LOCATION.area();
		Config cfg = Mod.cfg;
		rows.add(new Row.Toggle("Show route waypoints and saved waypoints over the world", cfg.showWaypoints, saving(() -> cfg.showWaypoints = !cfg.showWaypoints)));
		rows.add(new Row.Note("Keys: ] next waypoint, [ previous. Set \"Add/remove looked-at block\" in Controls to build routes in game.", Theme.MUTED));

		// ---- routes
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Routes"));
		Route following = Mod.ROUTES.following();
		Route sr = selectedRoute == null ? null : Mod.ROUTES.route(selectedRoute);
		if (sr == null) selectedPoint = -1;
		List<Row.Button> rb = new ArrayList<>();
		rb.add(new Row.Button("New route", () -> {
			Route r = Mod.ROUTES.newRoute(null, area);
			selectedRoute = r.name;
			selectedPoint = -1;
			routeNotice = "Made " + r.name + " and following it. Add waypoints with the add key or the buttons below.";
		}));
		rb.add(new Row.Button("Import from clipboard", () -> {
			List<int[]> pts = dev.tige.coaltracker.routes.ColeweightFormat.parse(clipboardIn.get());
			if (pts == null) {
				routeNotice = "§cThe clipboard doesn't hold a Coleweight route. Copy one (it starts with [{\"x\":...) and try again.";
				return;
			}
			Route r = Mod.ROUTES.importRoute(pts, area);
			selectedRoute = r.name;
			selectedPoint = -1;
			routeNotice = "Imported " + r.points.size() + " waypoints as " + r.name + " and following it.";
		}));
		if (following != null) rb.add(new Row.Button("Stop following", () -> Mod.ROUTES.follow(null)));
		rows.add(new Row.Buttons(rb));
		if (!routeNotice.isEmpty()) rows.add(new Row.Note(routeNotice, Theme.TEXT));
		if (following != null) rows.add(new Row.Note("Following " + following.name + ": waypoint " + (following.points.isEmpty() ? 0 : Mod.ROUTES.current() + 1) + " of " + following.points.size()
				+ ". What you earn is added to its statistics.", Theme.GOOD));
		if (Mod.ROUTES.routes().isEmpty()) {
			rows.add(new Row.Note("No routes yet. Press New route, or import one from the clipboard.", Theme.MUTED));
		} else {
			float[] rc = {0.34f, 0.48f, 0.6f, 0.74f, 0.87f, 1f};
			rows.add(new Row.Table(new String[]{"Route", "Points", "Laps", "Lap time", "Time", "Coins/hr", "Items/hr"}, rc, true));
			Route best = null;
			for (Route r : Mod.ROUTES.routes()) if (r.activeMs >= Analytics.MIN_RECORD_MS && (best == null || r.coinsPerHour() > best.coinsPerHour())) best = r;
			for (Route r : Mod.ROUTES.routes()) {
				rows.add(new Row.Pick(new String[]{(r == following ? "§a" : "") + r.name + (r == best ? " §6*" : ""), String.valueOf(r.points.size()), String.valueOf(r.laps),
						r.laps > 0 ? TextUtil.time(r.lapMs()) : "§7none", TextUtil.time(r.activeMs), "§6" + TextUtil.fmt(r.coinsPerHour()), TextUtil.fmt(r.itemsPerHour())},
						rc, r.name.equals(selectedRoute), () -> {
							selectedRoute = r.name.equals(selectedRoute) ? null : r.name;
							selectedPoint = -1;
						}));
			}
			rows.add(new Row.Note("A gold star marks the route with the best coins per hour (after five minutes of mining on it). Click a route to edit it.", Theme.MUTED));
		}

		if (sr != null) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title(sr.name));
			List<Row.Button> ab = new ArrayList<>();
			if (sr != following) ab.add(new Row.Button("Follow", () -> Mod.ROUTES.follow(sr)));
			ab.add(new Row.Button("Rename", () -> actions.editCoords("Rename route", sr.name, null, (name, x, y, z) -> {
				if (Mod.ROUTES.renameRoute(sr, name)) selectedRoute = sr.name;
			})));
			ab.add(new Row.Button(sr.beacon ? "Beacons: on" : "Beacons: off", () -> {
				sr.beacon = !sr.beacon;
				Mod.ROUTES.save();
			}));
			ab.add(new Row.Button("Copy to clipboard", () -> {
				clipboardOut.accept(dev.tige.coaltracker.routes.ColeweightFormat.write(sr.points));
				routeNotice = "Copied " + sr.name + " (" + sr.points.size() + " waypoints) in Coleweight format.";
			}));
			ab.add(new Row.Button("Clear stats", () -> {
				sr.laps = 0;
				sr.activeMs = 0;
				sr.coins = 0;
				sr.items = 0;
				Mod.ROUTES.save();
			}));
			ab.add(new Row.Button("Delete", () -> {
				Mod.ROUTES.removeRoute(sr.name);
				selectedRoute = null;
				selectedPoint = -1;
			}));
			rows.add(new Row.Buttons(ab));
			int sel = selectedPoint >= 0 && selectedPoint < sr.points.size() ? selectedPoint : -1;
			List<Row.Button> pb = new ArrayList<>();
			pb.add(new Row.Button(sel >= 0 ? "Add after " + (sel + 1) : "Add waypoint", () -> {
				int[] b = pickBlock();
				if (b == null) b = new int[]{0, 0, 0};
				int at = sel >= 0 ? sel + 1 : sr.points.size();
				Mod.ROUTES.insertPoint(sr, at, b[0], b[1], b[2]);
				selectedPoint = Math.min(at, sr.points.size() - 1);
			}));
			if (sel >= 0) {
				int[] p = sr.points.get(sel);
				pb.add(new Row.Button("Edit coordinates", () -> actions.editCoords(sr.name + ": waypoint " + (sel + 1), null, p,
						(name, x, y, z) -> Mod.ROUTES.setPoint(sr, sel, x, y, z))));
				pb.add(new Row.Button("Move up", () -> selectedPoint = Mod.ROUTES.movePoint(sr, sel, -1)));
				pb.add(new Row.Button("Move down", () -> selectedPoint = Mod.ROUTES.movePoint(sr, sel, 1)));
				if (sr == following) pb.add(new Row.Button("Make current", () -> Mod.ROUTES.setCurrent(sel)));
				pb.add(new Row.Button("Remove", () -> {
					Mod.ROUTES.removePoint(sr, sel);
					selectedPoint = -1;
				}));
			}
			rows.add(new Row.Buttons(pb));
			rows.add(new Row.Note("Add waypoint uses the block you are looking at (else the block under you). Click a waypoint to edit, move or remove it.", Theme.MUTED));
			if (sr.points.isEmpty()) {
				rows.add(new Row.Note("No waypoints in this route yet.", Theme.MUTED));
			} else {
				float[] pc = {0.16f, 0.37f, 0.58f, 0.79f, 1f};
				rows.add(new Row.Table(new String[]{"#", "X", "Y", "Z", "Distance"}, pc, true));
				int cur = sr == following ? Mod.ROUTES.current() : -1;
				for (int i = 0; i < sr.points.size(); i++) {
					int[] p = sr.points.get(i);
					int idx = i;
					String tag = i == cur ? "§a" : "";
					rows.add(new Row.Pick(new String[]{tag + (i + 1) + (i == cur ? " now" : ""), tag + p[0], tag + p[1], tag + p[2], dist(pos, p[0], p[1], p[2])}, pc, i == sel,
							() -> selectedPoint = idx == selectedPoint ? -1 : idx));
				}
			}
		}

		// ---- standalone waypoints
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Saved waypoints (not part of a route)"));
		rows.add(new Row.Toggle("Beacon beam on saved waypoints", cfg.waypointBeaconSaved, saving(() -> cfg.waypointBeaconSaved = !cfg.waypointBeaconSaved)));
		List<Row.Button> wb = new ArrayList<>();
		wb.add(new Row.Button("Add here", () -> {
			int[] b = pickBlock();
			if (b != null) selectedWaypoint = Mod.ROUTES.addWaypoint(null, area, b[0], b[1], b[2]).name;
		}));
		Waypoint sw = null;
		for (Waypoint w : Mod.ROUTES.waypoints()) if (w.name.equals(selectedWaypoint)) sw = w;
		if (sw != null) {
			Waypoint w = sw;
			wb.add(new Row.Button("Edit", () -> actions.editCoords("Edit waypoint", w.name, new int[]{w.x, w.y, w.z}, (name, x, y, z) -> {
				boolean taken = Mod.ROUTES.waypoints().stream().anyMatch(o -> o != w && o.name.equalsIgnoreCase(name));
				if (!taken) w.name = name;
				w.x = x;
				w.y = y;
				w.z = z;
				selectedWaypoint = w.name;
				Mod.ROUTES.save();
			})));
			wb.add(new Row.Button(w.visible ? "Hide" : "Show", () -> {
				w.visible = !w.visible;
				Mod.ROUTES.save();
			}));
			wb.add(new Row.Button("Remove", () -> {
				Mod.ROUTES.removeWaypoint(w.name);
				selectedWaypoint = null;
			}));
		}
		rows.add(new Row.Buttons(wb));
		float[] wc = {0.55f, 0.8f, 1f};
		if (Mod.ROUTES.waypoints().isEmpty()) {
			rows.add(new Row.Note("None yet. Look at a block and press Add here, or use /skycompanion waypoint add <name>. These show as a box with their name, with no line.", Theme.MUTED));
		} else {
			rows.add(new Row.Table(new String[]{"Name", "Area", "Position", "Distance"}, wc, true));
			for (Waypoint w : Mod.ROUTES.waypoints()) {
				boolean here = area == null || w.area.isEmpty() || w.area.equalsIgnoreCase(area);
				rows.add(new Row.Pick(new String[]{(w.visible ? "" : "§7") + w.name + (w.visible ? "" : " (hidden)"), w.area.isEmpty() ? "§7any" : w.area,
						w.x + ", " + w.y + ", " + w.z, here ? dist(pos, w.x, w.y, w.z) : "§7other area"}, wc, w.name.equals(selectedWaypoint),
						() -> selectedWaypoint = w.name.equals(selectedWaypoint) ? null : w.name));
			}
		}

		// ---- look
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Waypoint look"));
		rows.add(slider("Next waypoint when within", cfg.waypointReach, 1, 10, 0.5, trim(cfg.waypointReach) + " blocks", v -> cfg.waypointReach = v));
		rows.add(slider("Waypoints shown before the current one", cfg.waypointsBehind, 0, 5, 1, String.valueOf(cfg.waypointsBehind), v -> cfg.waypointsBehind = (int) Math.round(v)));
		rows.add(slider("Waypoints shown after the current one", cfg.waypointsAhead, 0, 5, 1, String.valueOf(cfg.waypointsAhead), v -> cfg.waypointsAhead = (int) Math.round(v)));
		rows.add(new Row.Toggle("Show through walls", cfg.waypointsThroughWalls, saving(() -> cfg.waypointsThroughWalls = !cfg.waypointsThroughWalls)));
		rows.add(new Row.Toggle("Line from the crosshair to the current waypoint", cfg.waypointLine, saving(() -> cfg.waypointLine = !cfg.waypointLine)));
		rows.add(slider("Line width", cfg.waypointLineWidth, 1, 10, 1, String.valueOf(cfg.waypointLineWidth), v -> cfg.waypointLineWidth = (int) Math.round(v)));
		rows.add(new Row.Toggle("Box outline", cfg.waypointOutline, saving(() -> cfg.waypointOutline = !cfg.waypointOutline)));
		rows.add(slider("Box fill", cfg.waypointFillPercent, 0, 100, 5, cfg.waypointFillPercent + "%", v -> cfg.waypointFillPercent = (int) Math.round(v)));
		rows.add(new Row.Toggle("Number and distance labels", cfg.waypointLabels, saving(() -> cfg.waypointLabels = !cfg.waypointLabels)));
		rows.add(colorCycle("Current waypoint colour", cfg.waypointColorCurrent, false, c -> cfg.waypointColorCurrent = c));
		rows.add(colorCycle("Next waypoint colour", cfg.waypointColorNext, false, c -> cfg.waypointColorNext = c));
		rows.add(colorCycle("Previous waypoint colour", cfg.waypointColorPrevious, false, c -> cfg.waypointColorPrevious = c));
		rows.add(colorCycle("Line colour", cfg.waypointColorLine, true, c -> cfg.waypointColorLine = c));
		rows.add(colorCycle("Saved waypoint colour", cfg.waypointColorSaved, false, c -> cfg.waypointColorSaved = c));
		return rows;
	}

	static Row.Dropdown colorCycle(String label, int value, boolean allowMatch, java.util.function.IntConsumer set) {
		List<String> names = new ArrayList<>();
		List<Integer> values = new ArrayList<>();
		if (allowMatch) {
			names.add("Same as current");
			values.add(0);
		}
		for (int k = 0; k < dev.tige.coaltracker.routes.WaypointColors.VALUES.length; k++) {
			names.add(dev.tige.coaltracker.routes.WaypointColors.NAMES[k]);
			values.add(dev.tige.coaltracker.routes.WaypointColors.VALUES[k]);
		}
		int at = values.indexOf(value);
		if (at < 0) {
			// A colour typed into the config file by hand: keep it as its own choice.
			names.add(dev.tige.coaltracker.routes.WaypointColors.name(value));
			values.add(value);
			at = values.size() - 1;
		}
		return new Row.Dropdown(label, names, at, saving(i -> set.accept(values.get(i))));
	}

	// ---- Utilities ----------------------------------------------------------------------------

	static List<Row> utilities(long now) {
		dev.tige.coaltracker.utilities.MiningUtils u = Mod.UTILS;
		Stats st = Mod.TRACKER.session;
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Pickaxe ability"));
		rows.add(new Row.Note(dev.tige.coaltracker.hud.HudText.abilityLine(now), Theme.TEXT));
		rows.add(new Row.KeyValue("Cooldown measured in your game", u.learnedCooldownMs > 0 ? Math.round(u.learnedCooldownMs / 1000.0) + " s" : "§7not measured yet"));
		rows.add(new Row.Note("A time with ~ in front is an estimate from the measured cooldown. Without it, the time comes from Hypixel's own message.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Drill fuel"));
		if (u.fuelFraction() < 0) {
			rows.add(new Row.Note("No drill fuel seen on the action bar yet.", Theme.MUTED));
		} else {
			rows.add(new Row.Bar("Fuel", "§f" + TextUtil.fmt(u.fuel()) + " §7/ " + TextUtil.fmt(u.fuelMax()) + " (" + Math.round(u.fuelFraction() * 100) + "%)",
					new double[]{u.fuelFraction()}, new int[]{u.fuelFraction() < 0.10 ? Theme.BAD : Theme.GOOD}));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("This session"));
		rows.add(new Row.KeyValue("Treasure chests uncovered", TextUtil.fmt(u.treasureChests()) + " §7(" + TextUtil.fmt(st.perHour(u.treasureChests())) + "/hr)"));
		rows.add(new Row.KeyValue("Compact procs", TextUtil.fmt(u.compactProcs()) + " §7(" + TextUtil.fmt(st.perHour(u.compactProcs())) + "/hr)"));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("From your tab list"));
		if (u.tabStats().isEmpty() && u.timers().isEmpty() && u.forgeReady().isEmpty()) {
			rows.add(new Row.Note("Nothing recognised yet. The Stats, Forges and Pickaxe Ability widgets in /tablist feed this.", Theme.MUTED));
		}
		for (java.util.Map.Entry<String, String> e : u.tabStats().entrySet()) rows.add(new Row.KeyValue(e.getKey(), e.getValue()));
		for (String item : u.forgeReady()) rows.add(new Row.KeyValue("Forge: " + item, "§aReady"));
		for (dev.tige.coaltracker.utilities.MiningUtils.Timer t : u.timers()) rows.add(new Row.KeyValue(t.name(), t.left()));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Notifications"));
		rows.add(new Row.Toggle("Pickaxe ability is ready", cfg.notifyAbility, saving(() -> cfg.notifyAbility = !cfg.notifyAbility)));
		rows.add(new Row.Toggle("Drill fuel below 10%", cfg.notifyFuel, saving(() -> cfg.notifyFuel = !cfg.notifyFuel)));
		rows.add(new Row.Toggle("Forge item ready to collect", cfg.notifyForge, saving(() -> cfg.notifyForge = !cfg.notifyForge)));
		rows.add(new Row.Toggle("Play a sound with a notification", cfg.notifySound, saving(() -> cfg.notifySound = !cfg.notifySound)));
		rows.add(new Row.Note("Goal messages are set on the Goals page. Notices only appear in your own chat.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Pickaxe ability cooldown"));
		rows.add(new Row.Toggle("Shade the drill's hotbar slot while on cooldown", cfg.cooldownHotbar, saving(() -> cfg.cooldownHotbar = !cfg.cooldownHotbar)));
		rows.add(new Row.Toggle("Show the cooldown everywhere on SkyBlock (off: private island only)", cfg.cooldownEverywhere, saving(() -> cfg.cooldownEverywhere = !cfg.cooldownEverywhere)));
		rows.add(new Row.Note("The \"Ability Cooldown\" HUD element is moved or hidden in the HUD editor. The drill's slot is found the first time you use or right-click it.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Note("Not built: commissions and powder (their widgets are not on your tab list), Mining XP,", Theme.MUTED));
		rows.add(new Row.Note("gear comparison and benchmarks. Blocks mined and fortune estimates are on the Analytics page.", Theme.MUTED));
		return rows;
	}
}
