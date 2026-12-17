package dev.tige.coaltracker.mixin;

import dev.tige.coaltracker.tracking.BlockWatch;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The mod's only hook into the game. It looks at block changes as the client applies them, so
 * blocks the player mines can be counted, and at the world time the server sends, for TPS (3.60.0). It reads and returns: it never cancels, changes or
 * sends anything. If a game update breaks it, it switches itself off instead of crashing.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	/** Block changes confirmed by the server. */
	@Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"), require = 0)
	private void coaltracker$onServerBlock(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
		BlockWatch.onChange((ClientLevel) (Object) this, pos, state, true);
	}

	/** The world time the server sends about once a second; the Server card works out TPS from it (3.60.0). */
	@Inject(method = "setTimeFromServer", at = @At("HEAD"), require = 0)
	private void coaltracker$onServerTime(long gameTime, CallbackInfo ci) {
		dev.tige.coaltracker.server.ServerStats.onServerTime((ClientLevel) (Object) this, gameTime);
	}

	/**
	 * Block changes the client makes itself, such as a block it finishes breaking before the server answers, or a
	 * refused break being put back when the server's answer arrives (M30). Server changes skip this method: 26.2's
	 * {@code setServerVerifiedBlockState} calls {@code Level.setBlock} directly.
	 */
	@Inject(method = "setBlock", at = @At("HEAD"), require = 0)
	private void coaltracker$onLocalBlock(BlockPos pos, BlockState state, int flags, int recursion, CallbackInfoReturnable<Boolean> cir) {
		BlockWatch.onChange((ClientLevel) (Object) this, pos, state, false);
	}
}
