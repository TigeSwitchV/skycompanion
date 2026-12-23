package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.core.Mod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Receives block changes from the read-only hook and passes on the ones that look like the
 * player mining: a solid block turning to air, close by, while the player is breaking blocks. On the Golemforge and
 * in the Deep Caverns also an ore turning into another block (4.0.0-beta.42, see {@link BreakCheck}).
 */
public final class BlockWatch {
	private BlockWatch() {}

	private static final double REACH = 8.0;
	private static final long MINING_GRACE_MS = 600;
	private static volatile long lastMiningAt = 0;
	/** When the last counted block broke (3.2.0: the Break Ticks page waits for the Flow State streak to end). */
	private static volatile long lastBlockAt = 0;
	/** Set every tick: the player is mining on an island where a mined ore turns into stone (Islands.oresLeaveBlock). */
	private static boolean oresLeaveBlock = false;

	public static long lastBlockAt() {
		return lastBlockAt;
	}

	/** Called every client tick to note whether the player is mining right now, and to run the breaking check (M30). */
	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.gameMode == null) return;
		boolean attack = mc.gui.screen() == null && mc.options.keyAttack.isDown();
		long now = System.currentTimeMillis();
		if (mc.gameMode.isDestroying() || attack) lastMiningAt = now;
		boolean mining = Mod.miningNow();
		oresLeaveBlock = mining && dev.tige.coaltracker.data.Islands.oresLeaveBlock(Mod.LOCATION.area());
		if (!mining || Mod.TRACKER.paused || Mod.TRACKER.stopped) return;
		// Time hitting a block (not air, not a mob) with nothing counted: one notice per session after 60 s.
		boolean hittingBlock = (attack || mc.gameMode.isDestroying()) && mc.hitResult != null && mc.hitResult.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
		if (Mod.BREAK_CHECK.onTick(hittingBlock, Mod.BLOCKS.total(), now))
			dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.BREAKS,
					"No blocks counted after 60 s of mining. Hypixel may have changed how blocks break; see Feature Health.");
	}

	/**
	 * Called by the hook just before the client applies a block change. {@code fromServer} is true for the server's
	 * changes and false for the client's own (predicted breaks, refused breaks put back). Must stay cheap and must never throw.
	 */
	public static void onChange(ClientLevel level, BlockPos pos, BlockState newState, boolean fromServer) {
		try {
			Mod.BLOCKS.markHookSeen();
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.level != level || !mc.isSameThread()) return;
			boolean newAir = newState.isAir();
			if (!newAir && !newState.is(net.minecraft.world.level.block.Blocks.BEDROCK)) {
				// A block appearing: the client putting back a break the server refused (ghost block, M30)?
				if (!fromServer && level.getBlockState(pos).isAir()) {
					String back = Mod.BREAK_CHECK.onClientPutBack(BuiltInRegistries.BLOCK.getKey(newState.getBlock()).getPath(), pos.asLong(), System.currentTimeMillis());
					if (back != null) Mod.BLOCKS.unMined(back, pos.asLong());
				}
				if (!oresLeaveBlock) return;
			}
			long now = System.currentTimeMillis();
			// The key is read here too, so the first block of a single quick click counts before the next tick notes it (M30).
			boolean swinging = now - lastMiningAt <= MINING_GRACE_MS || mc.gameMode != null && mc.gameMode.isDestroying()
					|| mc.gui.screen() == null && mc.options.keyAttack.isDown();
			if (newAir && swinging && !Mod.TRACKER.stopped && Mod.FORAGING.isForagingArea(Mod.LOCATION.area())) {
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
			if (!swinging || !Mod.miningNow() || Mod.TRACKER.paused || Mod.TRACKER.stopped) return;
			BlockState old = level.getBlockState(pos);
			String id = BuiltInRegistries.BLOCK.getKey(old.getBlock()).getPath();
			String newId = newAir ? "air" : BuiltInRegistries.BLOCK.getKey(newState.getBlock()).getPath();
			BreakCheck.Kind kind = BreakCheck.classify(id, !old.isAir() && old.getFluidState().isEmpty(), newId, newAir, oresLeaveBlock);
			if (kind != BreakCheck.Kind.BROKEN && kind != BreakCheck.Kind.LEFT_BEDROCK) return;
			if (mc.player.getEyePosition().distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH) return;
			if (kind == BreakCheck.Kind.LEFT_BEDROCK) {
				// Not counted (Tige, 2026-12-17), only noted so the no-blocks warning stays quiet in the Dwarven Mines.
				Mod.BREAK_CHECK.onLeftBedrock();
				return;
			}
			if (Mod.BLOCKS.onMined(id, pos.asLong(), now)) {
				Mod.BREAK_CHECK.onCounted(id, pos.asLong(), fromServer, now);
				if (!newAir) Mod.BREAK_CHECK.onLeftStone();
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
