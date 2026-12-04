package dev.tige.coaltracker.utilities;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

/**
 * Pickaxe ability usage for one session (Tige, 2026-11-21): how long the ability sat ready while
 * you were mining, casts against the most the mining time allowed, and an estimate of the blocks
 * and coins the waiting cost. Read-only: it only watches the ability state that {@link MiningUtils}
 * reads from Hypixel's chat and tab list, the efficiency tracker's "mining" flag and counted
 * block breaks. It never casts or presses anything. No game classes, so it is unit tested.
 *
 * <p>Time counts only while the efficiency tracker is running (mining in a tracked area, not paused,
 * not idle out). Each stretch of "ready" gets {@link #GRACE_MS} of reaction time that is not counted
 * as waste. Blocks lost = wasted time x (blocks per ms while the ability is active minus blocks per
 * ms without it), from this session's own block counts; coins lost = blocks lost x coins per block.
 * Both are estimates and are saved apart from the confirmed numbers.
 */
public final class AbilityUsage {
	public static final int VERSION = 1;
	/** Reaction time after the ability becomes ready that is not counted as waste (Tige: 3 s is fine). */
	public static final long GRACE_MS = 3_000;
	/** Mining time needed with and without the ability before the blocks-lost estimate is shown. */
	public static final long MIN_RATE_MS = 20_000;
	/** A gap between ticks longer than this (game frozen, alt-tab) adds no time. */
	private static final long MAX_TICK_GAP_MS = 5_000;

	private boolean sessionActive = false;
	private long lastTick = 0;
	private MiningUtils.Ability state = MiningUtils.Ability.UNKNOWN;
	private boolean mining = false;
	private String name = "";

	private int casts = 0, noMana = 0;
	private long wastedMs = 0, episodeMs = 0, longestWaitMs = 0;
	private long abilityMs = 0, abilityBlocks = 0, otherMs = 0, otherBlocks = 0;

	public void startSession(long now) {
		sessionActive = true;
		lastTick = now;
		casts = 0;
		noMana = 0;
		wastedMs = episodeMs = longestWaitMs = 0;
		abilityMs = abilityBlocks = otherMs = otherBlocks = 0;
		mining = false;
	}

	public void endSession(long now) {
		if (!sessionActive) return;
		tick(now, state, mining, name);
		closeEpisode();
		sessionActive = false;
	}

	/**
	 * Called every client tick with the ability state now and whether the efficiency tracker is running.
	 * The time since the last tick is booked to the state and mining flag that held during it.
	 */
	public void tick(long now, MiningUtils.Ability st, boolean miningNow, String abilityName) {
		if (abilityName != null && !abilityName.isEmpty()) name = abilityName;
		if (!sessionActive) {
			state = st;
			mining = miningNow;
			return;
		}
		long dt = now - lastTick;
		lastTick = now;
		if (dt > 0 && dt <= MAX_TICK_GAP_MS && mining) {
			switch (state) {
				case ACTIVE -> abilityMs += dt;
				case READY -> { otherMs += dt; episodeMs += dt; }
				case COOLDOWN -> otherMs += dt;
				case UNKNOWN -> { }
			}
		}
		if (state == MiningUtils.Ability.READY && st != MiningUtils.Ability.READY) closeEpisode();
		state = st;
		mining = miningNow;
	}

	private void closeEpisode() {
		wastedMs += Math.max(0, episodeMs - GRACE_MS);
		longestWaitMs = Math.max(longestWaitMs, episodeMs);
		episodeMs = 0;
	}

	/** Hypixel confirmed a cast. */
	public void onCast() {
		if (sessionActive) casts++;
	}

	/** "Not enough mana!" Counted only while the ability is ready and you are mining, the case that delays a cast. */
	public void onNoMana() {
		if (sessionActive && mining && state == MiningUtils.Ability.READY) noMana++;
	}

	/** A counted block break while the tracker runs. */
	public void onBlock() {
		if (!sessionActive || !mining) return;
		if (state == MiningUtils.Ability.ACTIVE) abilityBlocks++;
		else if (state != MiningUtils.Ability.UNKNOWN) otherBlocks++;
	}

	// ---- outputs ----------------------------------------------------------------------------

	public String name() { return name; }
	public int casts() { return casts; }
	public int noMana() { return noMana; }
	/** Ready-but-unused time while mining, after the grace, including the stretch going on now. */
	public long wastedMs() { return wastedMs + Math.max(0, episodeMs - GRACE_MS); }
	public long longestWaitMs() { return Math.max(longestWaitMs, episodeMs); }
	public long abilityMs() { return abilityMs; }
	public long otherMs() { return otherMs; }
	public long abilityBlocks() { return abilityBlocks; }
	public long otherBlocks() { return otherBlocks; }
	public long miningMs() { return abilityMs + otherMs; }
	/** True once there is anything to show. */
	public boolean hasData() { return casts > 0 || miningMs() > 0; }

	/** The most casts the mining time allowed with this cooldown (never fewer than the real casts), or null when the cooldown is unknown. */
	public Integer maxCasts(long cooldownMs) {
		return maxCasts(miningMs(), cooldownMs, casts);
	}

	static Integer maxCasts(long miningMs, long cooldownMs, int casts) {
		if (cooldownMs <= 0 || miningMs <= 0) return null;
		long possible = (miningMs + cooldownMs - 1) / cooldownMs;
		return (int) Math.max(casts, possible);
	}

	/** Estimated blocks lost to waiting, or null when there is too little mining on either side to tell. */
	public Double blocksLost() {
		return blocksLost(wastedMs(), abilityMs, abilityBlocks, otherMs, otherBlocks);
	}

	static Double blocksLost(long wastedMs, long abilityMs, long abilityBlocks, long otherMs, long otherBlocks) {
		if (abilityMs < MIN_RATE_MS || otherMs < MIN_RATE_MS) return null;
		double gain = (double) abilityBlocks / abilityMs - (double) otherBlocks / otherMs;
		return Math.max(0, gain) * wastedMs;
	}

	/** Estimated coins lost: blocks lost x the session's coins per counted block; null when unknown. */
	public static Double coinsLost(Double blocksLost, double coins, long blocks) {
		if (blocksLost == null || blocks <= 0) return null;
		return blocksLost * coins / blocks;
	}

	/** The {@code ability} object saved in the session file (add-only; older readers ignore it). */
	public JsonObject toJson(long cooldownMs, double sessionCoins, long sessionBlocks) {
		JsonObject o = new JsonObject();
		o.addProperty("abilityVersion", VERSION);
		o.addProperty("name", name);
		o.addProperty("casts", casts);
		Integer max = maxCasts(cooldownMs);
		if (max == null) o.add("maxCasts", JsonNull.INSTANCE);
		else o.addProperty("maxCasts", max);
		o.addProperty("cooldownMs", cooldownMs);
		o.addProperty("readyUnusedMs", wastedMs());
		o.addProperty("longestWaitMs", longestWaitMs());
		o.addProperty("graceSeconds", GRACE_MS / 1000);
		o.addProperty("notEnoughMana", noMana);
		o.addProperty("abilityMiningMs", abilityMs);
		o.addProperty("abilityBlocks", abilityBlocks);
		o.addProperty("otherMiningMs", otherMs);
		o.addProperty("otherBlocks", otherBlocks);
		Double bl = blocksLost();
		Double cl = coinsLost(bl, sessionCoins, sessionBlocks);
		if (bl == null) o.add("blocksLostEstimate", JsonNull.INSTANCE);
		else o.addProperty("blocksLostEstimate", Math.round(bl * 10) / 10.0);
		if (cl == null) o.add("coinsLostEstimate", JsonNull.INSTANCE);
		else o.addProperty("coinsLostEstimate", Math.round(cl));
		o.addProperty("estimates", "blocksLostEstimate and coinsLostEstimate are estimates from this session's block rates with and without the ability");
		return o;
	}
}
