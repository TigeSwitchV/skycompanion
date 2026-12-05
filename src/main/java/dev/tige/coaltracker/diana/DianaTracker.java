package dev.tige.coaltracker.diana;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Diana (Mythological Ritual) profit tracker (3.50.0, Tige's request of 2026-12-01). Read-only: it reads
 * the burrow, treasure, creature and drop chat lines Hypixel shows. It never guesses burrows, draws
 * waypoints, alerts a party or sends anything.
 *
 * Detection (recommended defaults, plan DIANA_PLAN.md): a Diana session starts with the first burrow
 * line and ends {@code endMinutes} (5) after the last one. Profit = coins dug + drops (no cost side).
 */
public final class DianaTracker {
	/** The clock keeps running this long after the last Diana line (walking to the next burrow, fighting). */
	static final long ACTIVE_MS = 2 * 60_000L;
	/** Lines this soon before the session began still belong to it (the line that started it). */
	static final long CARRY_MS = 60_000;
	static final int MAX_RARE = 200;

	public java.util.function.IntSupplier endMinutes = () -> 5;
	/** Coins one item is worth now, by its chat name (0 when unknown). */
	public ToDoubleFunction<String> priceOf = name -> 0;
	/** True for items the normal sack / inventory reader already counts (their chat lines are not valued twice). */
	public Predicate<String> countedElsewhere = name -> false;
	/** Called with the coins of a valued line (coins dug and valued drops), so the session's coins include it. */
	public java.util.function.DoubleConsumer onCoins = v -> {};
	/** Coins one shard is worth now, by its name ("Minotaur"), 0 when unknown (3.70.0). */
	public ToDoubleFunction<String> shardPriceOf = name -> 0;

	private long lastAt = 0;
	private long firstPendingAt = 0;

	// ---- remembered between sessions (filled from the config by the caller)
	/** Mobs dug since the last one of each rare kind. */
	private final Map<DianaText.Mob, Long> since = new EnumMap<>(DianaText.Mob.class);

	// ---- this session
	private long sessionStart = Long.MAX_VALUE;
	private long burrows = 0, chains = 0, treasures = 0, coinsDug = 0;
	private double dropCoins = 0;
	private final Map<DianaText.Mob, Long> mobs = new EnumMap<>(DianaText.Mob.class);
	private final Map<String, Long> drops = new LinkedHashMap<>();
	private final Map<String, Double> dropValue = new LinkedHashMap<>();
	private final List<String> rareDrops = new ArrayList<>();
	// Shards charmed, captured, loot-shared or caught while digging (3.70.0). They go to the Hunting Box, so
	// only their chat lines see them.
	private final Map<String, Long> shards = new LinkedHashMap<>();
	private final Map<String, Double> shardValue = new LinkedHashMap<>();
	private double shardCoins = 0;
	// Lines seen in the minute before the session started (the line that starts it arrives first).
	private final List<Object[]> pending = new ArrayList<>();

	private boolean inSession(long now) {
		return now >= sessionStart;
	}

	/** True while the player counts as doing Diana. */
	public boolean isDigging(long now) {
		long end = Math.max(1, endMinutes.getAsInt()) * 60_000L;
		return lastAt > 0 && now - lastAt <= end;
	}

	/** True shortly after a Diana line: keeps the session clock going. */
	public boolean activeNow(long now) {
		return lastAt > 0 && now - lastAt <= ACTIVE_MS;
	}

	public long lastActiveAt() {
		return lastAt;
	}

	/**
	 * A chat line. Returns true if it was a Diana line that was used. Drop lines ("RARE DROP! Chimera I")
	 * count only while digging.
	 */
	public boolean onChat(String line, long now) {
		DianaText.Line d = DianaText.parse(line);
		if (d != null) {
			dev.tige.coaltracker.health.Health.hit(switch (d.kind()) {
				case BURROW, CHAIN_DONE -> "chat.diana.burrow";
				case COINS, TREASURE -> "chat.diana.treasure";
				case MOB -> "chat.diana.mob";
			});
			lastAt = now;
			apply(d, null, now);
			return true;
		}
		if (!isDigging(now)) return false;
		DianaText.Shard shard = DianaText.shard(line);
		if (shard != null) {
			dev.tige.coaltracker.health.Health.hit("chat.diana.shard");
			lastAt = now;
			if (!inSession(now)) remember(new Object[]{null, null, shard}, now);
			else addShard(shard);
			return true;
		}
		dev.tige.coaltracker.slayer.SlayerText.Drop drop = dev.tige.coaltracker.slayer.SlayerText.drop(line);
		if (drop == null) return false;
		dev.tige.coaltracker.health.Health.hit("chat.diana.drop");
		lastAt = now;
		apply(null, drop, now);
		return true;
	}

	private void apply(DianaText.Line d, dev.tige.coaltracker.slayer.SlayerText.Drop drop, long now) {
		if (!inSession(now)) {
			remember(new Object[]{d, drop, null}, now);
			// "mobs since" counts every mob, inside a session or not.
			if (d != null && d.kind() == DianaText.Kind.MOB) countSince(d.mob());
			return;
		}
		if (drop != null) {
			addItem(drop.item(), drop.count(), true);
			return;
		}
		switch (d.kind()) {
			case BURROW -> burrows++;
			case CHAIN_DONE -> {
				burrows++;
				chains++;
			}
			// 3.66.0: a burrow that gives treasure or a creature is dug twice (the second dig prints the
			// "You dug out a Griffin Burrow!" or "chain finished" line), so only those lines count a burrow.
			case COINS -> {
				treasures++;
				coinsDug += d.coins();
				onCoins.accept(d.coins());
			}
			case TREASURE -> {
				treasures++;
				addItem(d.item(), d.count(), false);
			}
			case MOB -> {
				mobs.merge(d.mob(), 1L, Long::sum);
				countSince(d.mob());
			}
		}
	}

	private void remember(Object[] line, long now) {
		if (pending.isEmpty()) firstPendingAt = now;
		if (now - firstPendingAt > CARRY_MS) {
			pending.clear();
			firstPendingAt = now;
		}
		pending.add(line);
	}

	private void addShard(DianaText.Shard sh) {
		shards.merge(sh.name(), (long) sh.count(), Long::sum);
		double v = Math.max(0, shardPriceOf.applyAsDouble(sh.name())) * sh.count();
		if (v <= 0) return;
		shardValue.merge(sh.name(), v, Double::sum);
		shardCoins += v;
		onCoins.accept(v);
	}

	private void countSince(DianaText.Mob mob) {
		for (DianaText.Mob r : DianaText.Mob.values()) {
			if (!r.rare) continue;
			if (r == mob) since.put(r, 0L);
			else since.merge(r, 1L, Long::sum);
		}
	}

	private void addItem(String item, int count, boolean rare) {
		drops.merge(item, (long) count, Long::sum);
		if (rare && rareDrops.size() < MAX_RARE) rareDrops.add(count > 1 ? count + "x " + item : item);
		if (countedElsewhere.test(item)) return;
		double v = Math.max(0, priceOf.applyAsDouble(item)) * count;
		if (v <= 0) return;
		dropValue.merge(item, v, Double::sum);
		dropCoins += v;
		onCoins.accept(v);
	}

	/** A Diana session began. Lines from the last minute (the one that started it) are counted in it. */
	public void startSession(long now) {
		clear();
		sessionStart = now;
		List<Object[]> carry = new ArrayList<>(pending);
		pending.clear();
		if (now - firstPendingAt > CARRY_MS) return;
		for (Object[] p : carry) {
			if (p[2] != null) {
				addShard((DianaText.Shard) p[2]);
				continue;
			}
			DianaText.Line d = (DianaText.Line) p[0];
			// "mobs since" was already counted when the line came in.
			if (d != null && d.kind() == DianaText.Kind.MOB) {
				mobs.merge(d.mob(), 1L, Long::sum);
			} else apply(d, (dev.tige.coaltracker.slayer.SlayerText.Drop) p[1], now);
		}
	}

	public void endSession() {
		clear();
		sessionStart = Long.MAX_VALUE;
	}

	private void clear() {
		burrows = chains = treasures = coinsDug = 0;
		dropCoins = 0;
		mobs.clear();
		drops.clear();
		dropValue.clear();
		rareDrops.clear();
		shards.clear();
		shardValue.clear();
		shardCoins = 0;
	}

	// ---- reading

	public long burrows() { return burrows; }
	public long chains() { return chains; }
	public long treasures() { return treasures; }
	public long coinsDug() { return coinsDug; }
	public double dropCoins() { return dropCoins; }
	public Map<DianaText.Mob, Long> mobs() { return mobs; }
	public Map<String, Long> drops() { return drops; }
	public Map<String, Double> dropValue() { return dropValue; }
	public List<String> rareDrops() { return rareDrops; }
	public Map<DianaText.Mob, Long> since() { return since; }
	public Map<String, Long> shards() { return shards; }
	public Map<String, Double> shardValue() { return shardValue; }
	public double shardCoins() { return shardCoins; }

	public long shardCount() {
		long n = 0;
		for (long v : shards.values()) n += v;
		return n;
	}

	public long mobCount() {
		long n = 0;
		for (long v : mobs.values()) n += v;
		return n;
	}

	public long mob(DianaText.Mob m) {
		return mobs.getOrDefault(m, 0L);
	}

	/** Mobs dug since the last of this rare kind, or -1 when none has been seen yet. */
	public long sinceLast(DianaText.Mob m) {
		Long v = since.get(m);
		return v == null ? -1 : v;
	}

	/** The session file's "diana" part. */
	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("version", 1);
		o.addProperty("detection", "Griffin burrow, treasure and creature chat lines");
		o.addProperty("burrows", burrows);
		o.addProperty("chains", chains);
		o.addProperty("treasures", treasures);
		o.addProperty("mobsTotal", mobCount());
		o.addProperty("coinsDug", coinsDug);
		o.addProperty("dropCoins", Math.round(dropCoins));
		o.addProperty("inquisitors", mob(DianaText.Mob.MINOS_INQUISITOR));
		JsonObject mb = new JsonObject();
		for (var e : mobs.entrySet()) mb.addProperty(e.getKey().key, e.getValue());
		o.add("mobs", mb);
		JsonObject dr = new JsonObject();
		for (var e : drops.entrySet()) dr.addProperty(e.getKey(), e.getValue());
		o.add("drops", dr);
		JsonObject dv = new JsonObject();
		for (var e : dropValue.entrySet()) dv.addProperty(e.getKey(), Math.round(e.getValue()));
		o.add("dropValue", dv);
		JsonArray rd = new JsonArray();
		for (String r : rareDrops) rd.add(r);
		o.add("rareDrops", rd);
		JsonObject sn = new JsonObject();
		for (var e : since.entrySet()) sn.addProperty(e.getKey().key, e.getValue());
		o.add("mobsSince", sn);
		o.addProperty("shardsTotal", shardCount());
		o.addProperty("shardCoins", Math.round(shardCoins));
		JsonObject sh = new JsonObject();
		for (var e : shards.entrySet()) sh.addProperty(e.getKey(), e.getValue());
		o.add("shards", sh);
		JsonObject sv = new JsonObject();
		for (var e : shardValue.entrySet()) sv.addProperty(e.getKey(), Math.round(e.getValue()));
		o.add("shardValue", sv);
		return o;
	}

	// ---- remembered state (config)

	public void load(Map<String, Long> saved) {
		if (saved == null) return;
		for (var e : saved.entrySet()) {
			DianaText.Mob m = DianaText.Mob.of(e.getKey());
			if (m != null && m.rare && e.getValue() != null && e.getValue() >= 0) since.put(m, e.getValue());
		}
	}

	public Map<String, Long> saved() {
		Map<String, Long> out = new LinkedHashMap<>();
		for (var e : since.entrySet()) out.put(e.getKey().key, e.getValue());
		return out;
	}
}
