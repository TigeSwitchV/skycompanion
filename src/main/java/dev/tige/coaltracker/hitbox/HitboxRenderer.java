package dev.tige.coaltracker.hitbox;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.routes.WaypointColors;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Mob hitbox outlines (3.91.0): a box around each visible living mob near the player, drawn with
 * the same vanilla gizmos as the route waypoints. Unlike the waypoints there is no "through walls"
 * choice: the boxes are always depth tested like vanilla F3+B, so a wall hides the part of a mob
 * behind it. Invisible mobs, players and armor stands are skipped (see {@link HitboxRules}).
 * Purely visual: it reads entities the game already has and sends nothing.
 */
public final class HitboxRenderer {
	private HitboxRenderer() {}

	/** Line width of the outline (the waypoint boxes use 2.5). */
	private static final float LINE = 2.0f;
	/** Development preview only: draw outside SkyBlock too. */
	public static boolean anywhere = false;

	/** Hooked to LevelRenderEvents.BEFORE_GIZMOS, once per frame. */
	public static void render(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = Mod.cfg;
		if (mc.player == null || mc.level == null || cfg == null || !cfg.enabled || !cfg.hitboxes) return;
		if (!anywhere && !Mod.LOCATION.onSkyblock()) return;

		int range = HitboxRules.clampRange(cfg.hitboxRange);
		int rgb = (cfg.hitboxColor == 0 ? cfg.accentColor : cfg.hitboxColor) & 0xFFFFFF;
		int fill = cfg.hitboxFillPercent <= 0 ? 0 : WaypointColors.withAlpha(rgb, cfg.hitboxFillPercent);
		GizmoStyle style = fill == 0 ? GizmoStyle.stroke(rgb | 0xFF000000, LINE) : GizmoStyle.strokeAndFill(rgb | 0xFF000000, LINE, fill);
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 me = mc.player.position();
		Entity camera = mc.getCameraEntity();

		try (Gizmos.TemporaryCollection ignored = ctx.levelRenderer().collectPerFrameRenderThreadGizmos()) {
			for (Entity e : mc.level.entitiesForRendering()) {
				HitboxRules.Kind kind = e instanceof Player ? HitboxRules.Kind.PLAYER
						: e instanceof ArmorStand ? HitboxRules.Kind.ARMOR_STAND
						: e instanceof LivingEntity ? HitboxRules.Kind.MOB : HitboxRules.Kind.OTHER;
				if (!HitboxRules.shows(kind, e == mc.player || e == camera, e.isAlive(), e.isInvisible(), e.distanceToSqr(me), range)) continue;
				// Where the mob is drawn this frame, between its last two tick positions.
				double dx = HitboxRules.lerp(pt, e.xo, e.getX()) - e.getX();
				double dy = HitboxRules.lerp(pt, e.yo, e.getY()) - e.getY();
				double dz = HitboxRules.lerp(pt, e.zo, e.getZ()) - e.getZ();
				AABB box = e.getBoundingBox().move(dx, dy, dz).inflate(0.002);
				// No setAlwaysOnTop(): never drawn through blocks.
				Gizmos.cuboid(box, style, false);
			}
		}
	}
}
