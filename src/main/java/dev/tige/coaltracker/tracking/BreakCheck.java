package dev.tige.coaltracker.tracking;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-side breaking check (idea M30, 4.0.0-beta.31). Pure rules, no Minecraft classes, so they are unit tested.
 * <p>Hypixel is moving some blocks (Hard Stone in mineshafts, ores in the Crystal Hollows) to client-side breaking: the
 * client removes the block itself and the server confirms it afterwards. The read-only hook already sees both sides:
 * the client's own change ({@code ClientLevel.setBlock}) and the server's ({@code setServerVerifiedBlockState}).
 * This class decides what each change means and keeps the evidence for Feature Health:
 * <ul>
 * <li>A block turning to air is a break. A block turning to bedrock (Dwarven Mines and Glacite Tunnels leave bedrock
 * behind) is not counted (Tige, 2026-12-17), but it shows mining works, so it resets the warning timer.</li>
 * <li>On the Golemforge and in the Deep Caverns ({@code Islands.oresLeaveBlock}) a mined ore turns into stone until it
 * grows back, so there an ore turning into any block that is not an ore is a break too (4.0.0-beta.42).</li>
 * <li>A break the client made counts at once. If the client then puts the <i>same</i> block back within
 * {@link #GHOST_MS} (the server refused the break: a ghost block), the count is taken back so mining it again
 * is not counted twice. Rule 3: never invent quantities.</li>
 * <li>Time spent hitting a block on a mining island with nothing counted adds up; after {@link #WARN_MS} the
 * player gets one notice per session, so counting can never drop to zero silently.</li>
 * </ul>
 */
public final class BreakCheck {
	/** A block the client broke and put back within this time was refused by the server. */
	public static final long GHOST_MS = 2_000;
	/** Hitting blocks this long with nothing counted shows the warning. */
	public static final long WARN_MS = 60_000;
	/** Longest gap between two hitting ticks that still adds up (a lag spike must not add a minute at once). */
	static final long MAX_STEP_MS = 250;

	/** What a block change means. */
	public enum Kind {
		/** A solid block turned to air (or an ore to stone, where ores do that): a break. */
		BROKEN,
		/** A solid block turned to bedrock: mined, but not counted. */
		LEFT_BEDROCK,
		/** Air or bedrock turned back into a block. */
		PUT_BACK,
		/** Anything else (a block turning into another block, air staying air). */
		OTHER
	}

	/** Block ids are registry paths ("hard_stone" is "stone" etc.); {@code oldSolid} is false for air and fluids. */
	public static Kind classify(String oldId, boolean oldSolid, String newId, boolean newAir) {
		return classify(oldId, oldSolid, newId, newAir, false);
	}

	/** {@code oresLeaveBlock}: this island's ores turn into another block when mined ({@code Islands.oresLeaveBlock}). */
	public static Kind classify(String oldId, boolean oldSolid, String newId, boolean newAir, boolean oresLeaveBlock) {
		if (oresLeaveBlock && !newAir && isOre(oldId) && !isOre(newId)) return Kind.BROKEN;
		boolean newBedrock = "bedrock".equals(newId);
		boolean oldGone = !oldSolid || "bedrock".equals(oldId);
		if (newAir && !oldGone) return Kind.BROKEN;
		if (newBedrock && !oldGone) return Kind.LEFT_BEDROCK;
		if (oldGone && !newAir && !newBedrock) return Kind.PUT_BACK;
		return Kind.OTHER;
	}

	/** True for ore blocks and the pure ore blocks (vanilla ids), the blocks that can turn into stone when mined. */
	static boolean isOre(String id) {
		return id.endsWith("_ore") || switch (id) {
			case "coal_block", "iron_block", "gold_block", "lapis_block", "redstone_block", "diamond_block", "emerald_block",
					"copper_block", "raw_copper_block", "raw_iron_block", "raw_gold_block" -> true;
			default -> false;
		};
	}

	private record Predicted(String block, long at) {}

	private final Map<Long, Predicted> predicted = new HashMap<>();
	private long clientBreaks, serverBreaks, bedrockBreaks, stoneBreaks, ghosts;
	private long lastClientBreakAt, lastGhostAt;
	private long hitMs, lastHitAt, lastTotal = -1, warnedAt;

	/** A counted break. {@code fromServer} says which side removed the block. */
	public void onCounted(String block, long posKey, boolean fromServer, long now) {
		if (fromServer) {
			serverBreaks++;
			return;
		}
		clientBreaks++;
		lastClientBreakAt = now;
		if (predicted.size() > 256) predicted.values().removeIf(p -> now - p.at >= GHOST_MS);
		predicted.put(posKey, new Predicted(block, now));
	}

	/** A counted break that left another block in the ore's place. */
	public void onLeftStone() {
		stoneBreaks++;
	}

	/** A block next to the player turned to bedrock: not counted, but mining works, so the warning timer starts again. */
	public void onLeftBedrock() {
		bedrockBreaks++;
		hitMs = 0;
	}

	/**
	 * The client put a block back. Returns the block id to take off the count when it is the same block the client
	 * broke there less than {@link #GHOST_MS} ago (a refused break), otherwise null.
	 */
	public String onClientPutBack(String block, long posKey, long now) {
		if (predicted.isEmpty()) return null;
		Predicted p = predicted.remove(posKey);
		if (p == null || now - p.at >= GHOST_MS || !p.block.equals(block)) return null;
		ghosts++;
		lastGhostAt = now;
		return p.block;
	}

	/**
	 * Called every tick while the player is on a mining island and tracking. Returns true once per session, when the
	 * player has spent {@link #WARN_MS} hitting blocks while the block count stayed the same.
	 */
	public boolean onTick(boolean hittingBlock, long blocksTotal, long now) {
		if (blocksTotal != lastTotal) {
			lastTotal = blocksTotal;
			hitMs = 0;
		}
		if (hittingBlock && lastHitAt > 0) hitMs += Math.min(MAX_STEP_MS, Math.max(0, now - lastHitAt));
		lastHitAt = hittingBlock ? now : 0;
		if (hitMs >= WARN_MS && warnedAt == 0) {
			warnedAt = now;
			return true;
		}
		return false;
	}

	/** New session: counts and the one warning start again. */
	public void reset() {
		predicted.clear();
		clientBreaks = serverBreaks = bedrockBreaks = stoneBreaks = ghosts = 0;
		lastClientBreakAt = lastGhostAt = 0;
		hitMs = lastHitAt = warnedAt = 0;
		lastTotal = -1;
	}

	/** Breaks the client made itself (client-side breaking is live where this grows). */
	public long clientBreaks() { return clientBreaks; }
	/** Breaks the server reported. */
	public long serverBreaks() { return serverBreaks; }
	/** Blocks that turned to bedrock (not counted). */
	public long bedrockBreaks() { return bedrockBreaks; }
	/** Ores that turned into stone or another block (counted; part of the client and server numbers). */
	public long stoneBreaks() { return stoneBreaks; }
	/** Client breaks the server refused, taken back off the count. */
	public long ghosts() { return ghosts; }
	public long lastClientBreakAt() { return lastClientBreakAt; }
	public long lastGhostAt() { return lastGhostAt; }
	/** Time hitting blocks since the last counted block. */
	public long hitWithoutCountMs() { return hitMs; }
	/** When the warning showed this session, or 0. */
	public long warnedAt() { return warnedAt; }
}
