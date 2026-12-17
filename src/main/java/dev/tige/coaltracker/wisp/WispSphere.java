package dev.tige.coaltracker.wisp;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.routes.WaypointColors;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Will-o'-wisp range sphere (WS1, 4.0.0-beta.21, Tige's request of 2026-12-16): a see-through sphere of the
 * wisp's 30-block radius around YOUR placed Will-o'-wisp, in a second colour while you stand outside it, plus
 * one notice when you step out.
 *
 * Which wisp is yours: when you right-click a Will-o'-wisp, the nearest named entity whose name says
 * "Will-o'-wisp" that shows up within {@link WispRules#CLAIM_RANGE} blocks of you in the next
 * {@link WispRules#CLAIM_MS} ms is taken as yours; if none shows up, the sphere sits where you used it.
 * It goes away when that entity is gone, when you use another wisp, or on a world change.
 *
 * Read-only and visual only: the use callbacks only note the click and always pass, nothing is sent,
 * and the sphere is depth tested (never drawn through walls).
 */
public final class WispSphere {
	private WispSphere() {}

	/**
	 * Sphere detail: rings from pole to pole and points around each ring. 32 x 64 (4.0.0-beta.22, Tige asked for a
	 * rounder sphere): at the 30-block radius each segment is under 3 blocks wide, so the outline reads as a circle.
	 */
	private static final int BANDS = 32, STEPS = 64;
	/** With lines on: one ring every 4 bands and one meridian every 4 steps (7 rings, 16 meridians). */
	private static final int LINE_EVERY = 4;
	/** PF6: step through the points in Low-FPS mode (BANDS, STEPS and LINE_EVERY divide by it). */
	private static final int LOW_FPS_STEP = 2;
	private static final double[][][] UNIT = WispRules.unitSphere(BANDS, STEPS);
	private static final float LINE = 1.5f;

	// Client-thread state.
	private static Vec3 usedAt = null;
	private static long usedMs = 0;
	private static Entity wisp = null;
	private static Vec3 fallback = null;
	private static Object level = null;
	private static int scanTimer = 0;
	/** Wisps already standing near you when you clicked: someone else's, never claimed as yours. */
	private static final java.util.Set<Integer> before = new java.util.HashSet<>();
	private static final WispRules.Edge EDGE = new WispRules.Edge();
	/** Read by the renderer every frame. */
	private static volatile Vec3 centre = null;

	/** Registers the click notes. Both callbacks always return PASS, so the game handles the click as usual. */
	public static void init() {
		UseItemCallback.EVENT.register((player, lvl, hand) -> {
			note(player, hand);
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, lvl, hand, hit) -> {
			note(player, hand);
			return InteractionResult.PASS;
		});
	}

	private static void note(Player player, InteractionHand hand) {
		Minecraft mc = Minecraft.getInstance();
		if (player != mc.player || !player.level().isClientSide()) return;
		if (!WispRules.isWispItem(InventoryScanner.skyblockId(player.getItemInHand(hand)))) return;
		usedAt = player.position();
		usedMs = System.currentTimeMillis();
		wisp = null;
		fallback = null;
		EDGE.reset();
		before.clear();
		if (mc.level != null)
			for (Entity e : near(mc, usedAt)) before.add(e.getId());
		if (dev.tige.coaltracker.debug.DebugCapture.isOn())
			dev.tige.coaltracker.debug.DebugCapture.log("wisp", String.format("used at %.1f %.1f %.1f", usedAt.x, usedAt.y, usedAt.z));
	}

	/** Client tick (from ClientTick): find your wisp, follow it, and say once when you step outside. */
	public static void tick(Minecraft mc) {
		Config cfg = Mod.cfg;
		if (mc.level != level) { // world change: any wisp is gone
			level = mc.level;
			clear();
		}
		if (mc.player == null || mc.level == null || cfg == null || !cfg.enabled || !cfg.wispSphere) {
			centre = null;
			return;
		}
		long now = System.currentTimeMillis();
		if (usedAt != null && wisp == null && fallback == null) {
			if (++scanTimer >= 5) {
				scanTimer = 0;
				wisp = find(mc, usedAt);
				if (wisp != null) dev.tige.coaltracker.health.Health.hit("world.wisp");
			}
			if (wisp == null && now - usedMs > WispRules.CLAIM_MS) fallback = usedAt;
		}
		if (wisp != null && (wisp.isRemoved() || !wisp.isAlive())) clear();
		Vec3 c = wisp != null ? wisp.position() : fallback;
		if (c == null || !shownHere()) {
			centre = null;
			return;
		}
		centre = c;
		if (EDGE.update(mc.player.position().distanceToSqr(c)))
			dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.WISP, "You left your Will-o'-wisp's range (30 blocks)");
	}

	private static void clear() {
		before.clear();
		usedAt = null;
		wisp = null;
		fallback = null;
		centre = null;
		EDGE.reset();
	}

	/** On SkyBlock mining islands only, and never in the Glacite Mineshafts (the wisp covers all of it there). */
	private static boolean shownHere() {
		if (previewAnywhere) return true;
		if (!Mod.LOCATION.onSkyblock()) return false;
		String area = Mod.LOCATION.area();
		if (WispRules.hiddenIn(area)) return false;
		return Mod.LOCATION.inHollows() || Mod.isMiningIsland(area);
	}

	/** Entities named like a Will-o'-wisp within {@link WispRules#CLAIM_RANGE} of a point. */
	private static java.util.List<Entity> near(Minecraft mc, Vec3 at) {
		return mc.level.getEntities((Entity) null, new AABB(at, at).inflate(WispRules.CLAIM_RANGE),
				x -> x.hasCustomName() && WispRules.isWispName(ChatFormatting.stripFormatting(x.getCustomName().getString())));
	}

	/** The nearest new wisp-named entity near where you used it (not one that was there before), or null. */
	private static Entity find(Minecraft mc, Vec3 at) {
		Entity best = null;
		double bestD = Double.MAX_VALUE;
		for (Entity e : near(mc, at)) {
			if (before.contains(e.getId())) continue;
			double d = e.distanceToSqr(at);
			if (d < bestD) { bestD = d; best = e; }
		}
		return best;
	}

	/** Dev-only preview (-Dcoaltracker.preview=WISP3D): a wisp at this spot, shown in any world. */
	private static boolean previewAnywhere = false;

	public static void previewAt(Vec3 at) {
		previewAnywhere = true;
		usedAt = at;
		usedMs = 0;
		fallback = at;
	}

	/** True while you stand outside (for the colour). */
	public static boolean outside() { return EDGE.outside(); }

	/** The sphere's points, kept while the wisp stays put (it does not move), so a frame builds none. */
	private static Vec3 pointsFor = null;
	private static Vec3[][] points = null;

	private static Vec3[][] points(Vec3 c) {
		if (points != null && c.equals(pointsFor)) return points;
		double r = WispRules.RADIUS;
		Vec3[][] p = new Vec3[BANDS + 1][STEPS];
		for (int b = 0; b <= BANDS; b++)
			for (int s = 0; s < STEPS; s++) p[b][s] = new Vec3(c.x + UNIT[b][s][0] * r, c.y + UNIT[b][s][1] * r, c.z + UNIT[b][s][2] * r);
		pointsFor = c;
		points = p;
		return p;
	}

	/** Hooked to LevelRenderEvents.BEFORE_GIZMOS, once per frame. */
	public static void render(LevelRenderContext ctx) {
		Config cfg = Mod.cfg;
		Vec3 c = centre;
		if (c == null || cfg == null || !cfg.enabled || !cfg.wispSphere) return;
		int rgb = (EDGE.outside() ? cfg.wispOutsideColor : cfg.wispInsideColor) & 0xFFFFFF;
		WispRules.Look look = cfg.wispLook == null ? WispRules.Look.SHELL : cfg.wispLook;
		int fill = WaypointColors.withAlpha(rgb, WispRules.fillPercent(cfg.wispOpacity));
		int line = WaypointColors.withAlpha(rgb, WispRules.linePercent(cfg.wispOpacity));
		GizmoStyle shell = GizmoStyle.fill(fill);
		Vec3[][] p = points(c);

		// Low-FPS mode (PF6): every second point each way, 16x32 = 512 pieces instead of 2,048.
		int k = dev.tige.coaltracker.health.LowFps.on() ? LOW_FPS_STEP : 1;
		try (Gizmos.TemporaryCollection ignored = ctx.levelRenderer().collectPerFrameRenderThreadGizmos()) {
			// No setAlwaysOnTop(): blocks hide the parts of the sphere behind them.
			for (int b = 0; b < BANDS; b += k) {
				for (int s = 0; s < STEPS; s += k) {
					int n = (s + k) % STEPS;
					if (look.shell()) Gizmos.rect(p[b][s], p[b][n], p[b + k][n], p[b + k][s], shell);
					if (look.lines()) {
						if (b % LINE_EVERY == 0 && b > 0) Gizmos.line(p[b][s], p[b][n], line, LINE);
						if (s % LINE_EVERY == 0) Gizmos.line(p[b][s], p[b + k][s], line, LINE);
					}
				}
			}
		}
	}
}
