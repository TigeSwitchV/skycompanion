package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.core.Mod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Receives block changes from the read-only hook and passes on the ones that look like the
 * player mining: a solid block turning to air, close by, while the player is breaking blocks.
 */
public final class BlockWatch {
	private BlockWatch() {}

	private static final double REACH = 8.0;
	private static final long MINING_GRACE_MS = 600;
	private static volatile long lastMiningAt = 0;
	/** When the last counted block broke (3.2.0: the Break Ticks page waits for the Flow State streak to end). */
	private static volatile long lastBlockAt = 0;

	public static long lastBlockAt() {
		return lastBlockAt;
	}

	/** Called every client tick to note whether the player is mining right now. */
	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.gameMode == null) return;
		if (mc.gameMode.isDestroying() || (mc.gui.screen() == null && mc.options.keyAttack.isDown())) lastMiningAt = System.currentTimeMillis();
	}

	/** Called by the hook just before the client applies a block change. Must stay cheap and must never throw. */
	public static void onChange(ClientLevel level, BlockPos pos, BlockState newState) {
		try {
			Mod.BLOCKS.markHookSeen();
			if (!newState.isAir()) return;
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.level != level || !mc.isSameThread()) return;
			long now = System.currentTimeMillis();
			if (now - lastMiningAt <= MINING_GRACE_MS && !Mod.TRACKER.stopped && Mod.FORAGING.isForagingArea(Mod.LOCATION.area())) {
				// Foraging (3.14.0): a tree block the player broke, close by, on a foraging island.
				BlockState wood = level.getBlockState(pos);
				if (dev.tige.coaltracker.foraging.ForagingText.isTreeBlock(BuiltInRegistries.BLOCK.getKey(wood.getBlock()).getPath())
						&& mc.player.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= REACH * REACH) {
					Mod.FORAGING.onTreeBlock(now);
					dev.tige.coaltracker.health.Health.hit("world.blocks");
					if (Mod.sessions != null && Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.FORAGING) Mod.TRACKER.markActive();
					return;
				}
			}
			if (now - lastMiningAt > MINING_GRACE_MS || !Mod.miningNow() || Mod.TRACKER.paused || Mod.TRACKER.stopped) return;
			BlockState old = level.getBlockState(pos);
			if (old.isAir() || !old.getFluidState().isEmpty()) return;
			if (mc.player.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH) return;
			String id = BuiltInRegistries.BLOCK.getKey(old.getBlock()).getPath();
			if (Mod.BLOCKS.onMined(id, pos.asLong(), now)) {
				dev.tige.coaltracker.health.Health.hit("world.blocks");
				lastBlockAt = now;
				Mod.ACTIVITY.onBlockBroken(dev.tige.coaltracker.efficiency.GameSignals.now(), id);
				Mod.ABILITY.onBlock();
				Mod.HEATMAP.onBlock(id, pos.getX(), pos.getY(), pos.getZ(), Mod.LOCATION.lobby(), Mod.LOCATION.area(), Mod.LOCATION.zone());
			}
		} catch (Throwable t) {
			// A counting helper must never be able to break the game.
			try {
				dev.tige.coaltracker.health.Health.error("world.blocks", t, "block change at " + pos.toShortString());
			} catch (Throwable ignored) {
			}
		}
	}
}
