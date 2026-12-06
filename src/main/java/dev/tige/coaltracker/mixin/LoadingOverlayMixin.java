package dev.tige.coaltracker.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.tige.coaltracker.menus.LoadingLook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.IntSupplier;

/**
 * The mod's second hook (approved by Tige on 2026-12-06, draw only): the loading screen shows the
 * SkyCompanion logo and an accent progress bar on the theme's darkest colour instead of the
 * Mojang Studios logo. Loading itself, its timing and its fades are untouched. With
 * {@code Config.customMenus} off, or if a game update breaks it, the game's own screen shows.
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Shadow
	private float currentProgress;

	/** The background colour (the game picks red or black here). */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"), require = 0)
	private int coaltracker$background(IntSupplier colour, Operation<Integer> original) {
		return LoadingLook.on() ? LoadingLook.background() : original.call(colour);
	}

	/** The Mojang Studios logo is drawn in two halves; the first half's place gets our logo, the second is skipped. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"), require = 0)
	private void coaltracker$logo(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
			int width, int height, int srcWidth, int srcHeight, int textureWidth, int textureHeight, int colour, Operation<Void> original) {
		if (!LoadingLook.on()) {
			original.call(g, pipeline, texture, x, y, u, v, width, height, srcWidth, srcHeight, textureWidth, textureHeight, colour);
			return;
		}
		if (u < 0) LoadingLook.logo(g, x, y, width, height, colour);
	}

	/** The progress bar. */
	@Inject(method = "extractProgressBar", at = @At("HEAD"), cancellable = true, require = 0)
	private void coaltracker$bar(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float fade, CallbackInfo ci) {
		if (!LoadingLook.on()) return;
		LoadingLook.bar(g, x0, y0, x1, y1, fade, currentProgress);
		ci.cancel();
	}
}
