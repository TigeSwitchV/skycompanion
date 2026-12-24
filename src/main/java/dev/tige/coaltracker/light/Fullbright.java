package dev.tige.coaltracker.light;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.network.chat.Component;

/**
 * Fullbright (Tige's request of 2026-12-24): dark places are drawn as bright as day. Every frame the game
 * works out its light colours, then draws the 16x16 light texture from them; in between, this raises the
 * ambient light to white, so every light level comes out bright. Only that drawing state is touched: no
 * Mixin, no fake Night Vision effect, and the game's Brightness option (options.txt) is never changed, so
 * switching it off gives the game's own light back within a tick. The Darkness effect and a boss bar's
 * darkening still show, because the game takes them off after the ambient light. Nothing is sent.
 */
public final class Fullbright {
	private Fullbright() {}

	/** Hooked to LevelExtractionEvents.END_EXTRACTION, after the game filled in its light colours for the frame. */
	public static void onExtracted(LevelExtractionContext ctx) {
		Config cfg = Mod.cfg;
		if (cfg == null || !cfg.enabled || !cfg.fullbright) return;
		brighten(ctx.gameRenderer().gameRenderState().lightmapRenderState);
	}

	static void brighten(LightmapRenderState light) {
		light.ambientColor = LightmapRenderStateExtractor.WHITE;
	}

	/** The key in Controls: on or off, with an action bar line (client only). */
	public static void toggle(Minecraft mc) {
		Mod.cfg.fullbright = !Mod.cfg.fullbright;
		Mod.cfg.save();
		if (mc.player != null) mc.player.sendOverlayMessage(Component.literal("Fullbright: " + (Mod.cfg.fullbright ? "§aon" : "§coff")));
	}
}
