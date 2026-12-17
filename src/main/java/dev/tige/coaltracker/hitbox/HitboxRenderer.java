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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Hitbox outlines (3.114.0): a box around each visible entity of the chosen kind near the player, drawn with
 * the same vanilla gizmos as the route waypoints. Unlike the waypoints there is no "through walls"
 * choice: the boxes are always depth tested like vanilla F3+B, so a wall hides the part of a mob
 * behind it. Invisible entities and the player's own box are always skipped (see {@link HitboxRules}).
 * Purely visual: it reads entities the game already has and sends nothing.
 */
public final class HitboxRenderer {
	private HitboxRenderer() {}

	/** Line width of the outline (the waypoint boxes use 2.5). */
	private static final float LINE = 2.0f;
	/** Mobs whose nametag names a special mob, rebuilt every {@link #SCAN_TICKS} ticks (not per frame). */
	private static Set<Entity> special = Collections.emptySet();
	private static int scanTimer = 0;
	private static final int SCAN_TICKS = 10;

	/** Client tick: find special mobs from their nametag armor stands, only while "special mobs only" is on. */
	public static void tick(Minecraft mc) {
		Config cfg = Mod.cfg;
		if (mc.level == null || cfg == null || !cfg.enabled || !cfg.hitboxes || !cfg.hitboxSpecialOnly) {
			if (!special.isEmpty()) special = Collections.emptySet();
			return;
		}
		if (++scanTimer < SCAN_TICKS) return;
		scanTimer = 0;
		Set<Entity> found = Collections.newSetFromMap(new IdentityHashMap<>());
		int range = HitboxRules.clampRange(cfg.hitboxRange) + 4;
		double rangeSq = (double) range * range;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!e.hasCustomName() || e.distanceToSqr(mc.player) > rangeSq) continue;
			String name = net.minecraft.ChatFormatting.stripFormatting(e.getCustomName().getString());
			SpecialMobs.Group g = SpecialMobs.of(name);
			if (g == null) continue;
			dev.tige.coaltracker.health.Health.hit("world.nametag");
			if (!SpecialMobs.wanted(g, cfg.hitboxSpecialSlayer, cfg.hitboxSpecialSea, cfg.hitboxSpecialDiana)) continue;
			if (!(e instanceof ArmorStand) && e instanceof LivingEntity) { // the mob carries its own name
				found.add(e);
				continue;
			}
			// Hypixel's nametag stand floats over the mob's head: take the nearest living mob under it.
			AABB under = new AABB(e.getX() - 1.5, e.getY() - 4, e.getZ() - 1.5, e.getX() + 1.5, e.getY() + 0.5, e.getZ() + 1.5);
			Entity best = null;
			double bestD = Double.MAX_VALUE;
			for (Entity m : mc.level.getEntities(e, under, x -> x instanceof LivingEntity && !(x instanceof ArmorStand) && x != mc.player)) {
				double d = m.distanceToSqr(e);
				if (d < bestD) { bestD = d; best = m; }
			}
			if (best != null) found.add(best);
		}
		special = found;
	}

	/** Hooked to LevelRenderEvents.BEFORE_GIZMOS, once per frame. */
	public static void render(LevelRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = Mod.cfg;
		if (mc.player == null || mc.level == null || cfg == null || !cfg.enabled || !cfg.hitboxes) return;
		// Tige (2026-12-06): anywhere, not only on SkyBlock.

		int range = HitboxRules.clampRange(cfg.hitboxRange);
		// Low-FPS mode (PF6): half the reach; special mobs keep the full range.
		int near = dev.tige.coaltracker.health.LowFps.on() ? HitboxRules.lowFpsRange(range) : range;
		int rgb = HitboxRules.color(cfg.hitboxColorMode, cfg.accentColor, cfg.hitboxColor, System.currentTimeMillis());
		int fill = cfg.hitboxFillPercent <= 0 ? 0 : WaypointColors.withAlpha(rgb, cfg.hitboxFillPercent);
		GizmoStyle style = fill == 0 ? GizmoStyle.stroke(rgb | 0xFF000000, LINE) : GizmoStyle.strokeAndFill(rgb | 0xFF000000, LINE, fill);
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 me = mc.player.position();
		Entity camera = mc.getCameraEntity();

		try (Gizmos.TemporaryCollection ignored = ctx.levelRenderer().collectPerFrameRenderThreadGizmos()) {
			for (Entity e : mc.level.entitiesForRendering()) {
				HitboxRules.Kind kind = e instanceof Player ? HitboxRules.Kind.PLAYER
						: e instanceof ArmorStand ? HitboxRules.Kind.ARMOR_STAND
						: e instanceof LivingEntity ? HitboxRules.Kind.MOB
						: e instanceof ItemEntity ? HitboxRules.Kind.ITEM : HitboxRules.Kind.OTHER;
				boolean isSpecial = special.contains(e);
				if (!HitboxRules.shows(cfg.hitboxShow, cfg.hitboxSpecialOnly, isSpecial, kind, e == mc.player || e == camera, e.isAlive(), e.isInvisible(), e.distanceToSqr(me), isSpecial ? range : near)) continue;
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
