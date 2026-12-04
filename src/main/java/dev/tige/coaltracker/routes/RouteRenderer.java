package dev.tige.coaltracker.routes;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Draws route waypoints in the world in the Skyblocker style (3.4.0): a box on each shown block,
 * a line from the crosshair to the current waypoint and a number and distance label. Uses the
 * game's own gizmo drawing; "through walls" draws them on top of everything. Purely visual: it
 * never moves the player or the camera and sends nothing.
 */
public final class RouteRenderer {
	private RouteRenderer() {}

	/** Label size near the player (the game default text gizmo is 0.32). */
	private static final double LABEL_SCALE = 0.9;
	/** Top of a waypoint beacon beam (the build limit). */
	private static final double BEAM_TOP = 320;

	/** Hooked to LevelRenderEvents.BEFORE_GIZMOS, once per frame. */
	public static void render(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = Mod.cfg;
		if (mc.player == null || cfg == null || !cfg.enabled || !cfg.showWaypoints) return;
		Route route = Mod.ROUTES.following();
		String area = Mod.LOCATION.area();
		boolean anySaved = false;
		for (Waypoint w : Mod.ROUTES.waypoints()) if (shows(w, area)) anySaved = true;
		if ((route == null || route.points.isEmpty()) && !anySaved) return;

		Camera cam = mc.gameRenderer.mainCamera();
		Vec3 eye = cam.position();
		try (Gizmos.TemporaryCollection ignored = ctx.levelRenderer().collectPerFrameRenderThreadGizmos()) {
			for (Waypoint w : Mod.ROUTES.waypoints()) {
				if (shows(w, area)) block(cfg, eye, w.x, w.y, w.z, cfg.waypointColorSaved, w.name, cfg.waypointBeaconSaved);
			}
			if (route == null || route.points.isEmpty()) return;
			int n = route.points.size(), at = Mod.ROUTES.current();
			List<RouteBook.Shown> shown = RouteBook.visible(n, at, cfg.waypointsBehind, cfg.waypointsAhead);
			for (RouteBook.Shown s : shown) {
				int[] p = route.points.get(s.index());
				int color = s.role() == 0 ? cfg.waypointColorCurrent : s.role() < 0 ? cfg.waypointColorPrevious : cfg.waypointColorNext;
				block(cfg, eye, p[0], p[1], p[2], color, String.valueOf(s.index() + 1), route.beacon);
			}
			if (cfg.waypointLine) {
				int[] p = route.points.get(at);
				// Start a little in front of the eyes so the line comes out of the crosshair.
				org.joml.Vector3fc f = cam.forwardVector();
				Vec3 start = eye.add(f.x() * 0.6, f.y() * 0.6, f.z() * 0.6);
				int color = cfg.waypointColorLine == 0 ? cfg.waypointColorCurrent : cfg.waypointColorLine;
				top(cfg, Gizmos.line(start, new Vec3(p[0] + 0.5, p[1] + 0.5, p[2] + 0.5), color | 0xFF000000, Math.max(1, cfg.waypointLineWidth)));
			}
		}
	}

	private static boolean shows(Waypoint w, String area) {
		return w.visible && (area == null || w.area.isEmpty() || w.area.equalsIgnoreCase(area));
	}

	private static void block(Config cfg, Vec3 eye, int x, int y, int z, int color, String name, boolean beacon) {
		AABB box = new AABB(x, y, z, x + 1, y + 1, z + 1).inflate(0.003);
		int fill = cfg.waypointFillPercent <= 0 ? 0 : WaypointColors.withAlpha(color, cfg.waypointFillPercent);
		GizmoStyle style = cfg.waypointOutline
				? (fill == 0 ? GizmoStyle.stroke(color | 0xFF000000, 2.5f) : GizmoStyle.strokeAndFill(color | 0xFF000000, 2.5f, fill))
				: (fill == 0 ? null : GizmoStyle.fill(fill));
		if (style != null) top(cfg, Gizmos.cuboid(box, style, false));
		if (beacon) {
			// A see-through column of the waypoint's colour from the block up to the build limit.
			top(cfg, Gizmos.cuboid(new AABB(x + 0.3, y + 1, z + 0.3, x + 0.7, BEAM_TOP, z + 0.7), GizmoStyle.fill(WaypointColors.withAlpha(color, 45)), false));
			top(cfg, Gizmos.cuboid(new AABB(x + 0.15, y + 1, z + 0.15, x + 0.85, BEAM_TOP, z + 0.85), GizmoStyle.fill(WaypointColors.withAlpha(color, 18)), false));
		}
		if (cfg.waypointLabels) {
			double cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
			double dist = Math.sqrt((cx - eye.x) * (cx - eye.x) + (cy - eye.y) * (cy - eye.y) + (cz - eye.z) * (cz - eye.z));
			// Readable up close and grows with distance so far labels stay readable.
			float scale = (float) (LABEL_SCALE * Math.max(1, dist / 10));
			top(cfg, Gizmos.billboardText(name + "  " + Math.round(dist) + "m", new Vec3(cx, y + 1.25 + 0.25 * scale, cz),
					TextGizmo.Style.forColorAndCentered(color | 0xFF000000).withScale(scale)));
		}
	}

	private static void top(Config cfg, GizmoProperties g) {
		if (cfg.waypointsThroughWalls) g.setAlwaysOnTop();
	}
}
