package dev.tige.coaltracker.dungeons;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.DoubleConsumer;

/**
 * Dungeon run log (3.37.0, Tige's request of 2026-11-29, idea S6). Pure state, unit tested; the game glue
 * is {@link Dungeons}. Read only: it is fed sidebar lines, chat lines and menus the player opens.
 *
 * Tige's answers of 2026-11-29: F7 now, M5 and M7 soon (Master Mode floors are their own floors); loot =
 * every chest bought, minus its cost; Croesus claims are matched back to their run; costs = chest price,
 * Kismet Feathers and everything used up in the run; the session ends 5 min after the last run.
 */
public final class DungeonTracker {
	/** Not seen in a dungeon for this long = left it. */
	static final long LEFT_MS = 4_000;
	/** XP lines this long after the score line still belong to that run. */
	static final long SUMMARY_MS = 15_000;
	/** Croesus keeps unclaimed chests for 2 days. */
	static final long CROESUS_MS = 48 * 3_600_000L;
	/** At most this many runs are kept in the log file. */
	public static final int MAX_RUNS = 3000;

	public java.util.function.IntSupplier endMinutes = () -> 5;
	/** Loot coins of a chest bought (added to the session's coins). */
	public DoubleConsumer onLoot = v -> {};
	/** Coins spent (chest, key, Kismet, used-up items; added to the session's expenses). */
	public DoubleConsumer onCost = v -> {};
	/** Called when a run ends (finished or left), so the caller can save the log. */
	public Runnable onRunEnded = () -> {};

	// ---- where the player is
	private long lastInDungeonAt = 0;
	private boolean inDungeon = false;
	private boolean inHub = false;
	private long lastActiveAt = 0;
	private DungeonRun run = null;

	/** Every run known, oldest first (from dungeon-runs.json plus new ones). */
	private final List<DungeonRun> runs = new ArrayList<>();

	// ---- this session
	private long sessionStart = Long.MAX_VALUE;
	private final List<Long> sessionRuns = new ArrayList<>();
	private double loot, chestCost, kismetCost, consumedCost;
	private long chestsBought;
	/** Croesus chests bought this session for runs of an earlier session. */
	private final List<JsonObject> laterClaims = new ArrayList<>();

	// ---- where we are

	/**
	 * Every half second on SkyBlock. {@code floor} is the sidebar's floor (null outside a dungeon),
	 * {@code elapsedMs} the sidebar timer (-1 before the run starts).
	 */
	public void observe(DungeonText.Floor floor, long elapsedMs, boolean hub, String profile, long now) {
		inHub = hub;
		if (floor != null) {
			if (!inDungeon || run == null) {
				// A new dungeon instance: a new run.
				run = new DungeonRun(now, floor);
				run.profile = profile;
				runs.add(run);
				trim();
				if (inSession(now)) sessionRuns.add(run.id);
				onRunStarted.run();
			}
			inDungeon = true;
			lastInDungeonAt = now;
			lastActiveAt = now;
			if (run.floor == null) run.floor = floor;
			if (elapsedMs > 0 && run.startedAt == 0 && !run.finished) run.startedAt = now - elapsedMs;
		} else if (inDungeon && now - lastInDungeonAt > LEFT_MS) {
			leave(now);
		}
	}

	/** Called when a new run begins (the caller takes its inventory snapshot). */
	public Runnable onRunStarted = () -> {};
	/** Called when the run reaches its score line, or is left without one, while {@link #current()} is still that run. */
	public Runnable onRunFinished = () -> {};

	private void leave(long now) {
		inDungeon = false;
		if (run != null && run.endedAt == 0) {
			run.endedAt = lastInDungeonAt;
			onRunFinished.run();
			onRunEnded.run();
		}
		lastActiveAt = Math.max(lastActiveAt, lastInDungeonAt);
		run = null;
	}

	/** The player left SkyBlock or the server. */
	public void disconnected(long now) {
		if (inDungeon) leave(now);
		inHub = false;
	}

	/** One chat line. Returns the line read, or null. */
	public DungeonText.Line onChat(String raw, long now) {
		DungeonText.Line l = DungeonText.line(raw);
		if (l == null) return null;
		DungeonRun r = run;
		switch (l) {
			case DungeonText.Started s -> {
				if (r != null && r.startedAt == 0) r.startedAt = now;
			}
			case DungeonText.Header h -> {
				if (r != null && h.floor() != null) r.floor = h.floor();
			}
			case DungeonText.Score s -> {
				if (r != null && !r.finished) {
					r.score = s.score();
					r.grade = s.grade();
					r.finished = true;
					r.endedAt = now;
					lastActiveAt = now;
					onRunFinished.run();
					onRunEnded.run();
				}
			}
			case DungeonText.Defeated d -> {
				if (r != null) {
					r.bossKilled = true;
					r.bossMs = d.ms();
				}
			}
			case DungeonText.Xp x -> {
				DungeonRun target = r != null && r.finished && now - r.endedAt <= SUMMARY_MS ? r : null;
				if (target != null) {
					if (x.skill().equals("Catacombs")) target.cataXp += x.xp();
					else {
						target.className = x.skill();
						target.classXp += x.xp();
					}
				}
			}
			case DungeonText.Death d -> {
				if (r != null && !r.finished) {
					r.deaths++;
					if (d.own()) r.ownDeaths++;
				}
			}
			case DungeonText.NotEnough n -> {
				// handled by the caller (cancels a pending chest buy)
			}
		}
		return l;
	}

	/** Tab list numbers at the end of the run. */
	public void onTab(double secretsPct, int crypts) {
		if (run == null || run.finished) return;
		if (secretsPct >= 0) run.secretsPct = secretsPct;
		if (crypts >= 0) run.crypts = crypts;
	}

	// ---- chests

	/**
	 * The run a chest belongs to. In a dungeon: the run there. At Croesus ({@code croesusFloor} set): the
	 * newest finished run of that floor in the last 2 days that has no chest of this kind yet.
	 */
	public DungeonRun runFor(DungeonText.Chest chest, DungeonText.Floor croesusFloor, String profile, long now) {
		if (croesusFloor == null) return run;
		for (int i = runs.size() - 1; i >= 0; i--) {
			DungeonRun r = runs.get(i);
			if (now - r.id > CROESUS_MS) break;
			if (r == run && inDungeon) continue;
			if (!croesusFloor.equals(r.floor) || !r.finished) continue;
			if (profile != null && r.profile != null && !profile.equals(r.profile)) continue;
			if (chest != null && r.hasChest(chest)) continue;
			return r;
		}
		return null;
	}

	/**
	 * A chest was bought. Returns the run it was matched to (null when no run could be found: the chest is
	 * still counted in the session, as an unmatched Croesus claim).
	 */
	public DungeonRun chestBought(DungeonRun.ChestBuy buy, DungeonText.Floor croesusFloor, String profile, long now) {
		buy.croesus = croesusFloor != null;
		DungeonRun r = runFor(buy.chest, croesusFloor, profile, now);
		if (r != null) r.chests.add(buy);
		lastActiveAt = now;
		if (inSession(now)) {
			chestsBought++;
			loot += buy.value;
			chestCost += buy.coinCost + buy.keyCost;
			kismetCost += buy.kismetCost;
			if (r == null || !sessionRuns.contains(r.id)) {
				JsonObject c = new JsonObject();
				c.addProperty("runId", r == null ? 0 : r.id);
				c.addProperty("floor", r != null && r.floor != null ? r.floor.key() : croesusFloor != null ? croesusFloor.key() : "?");
				c.addProperty("chest", buy.chest == null ? "?" : buy.chest.name);
				c.addProperty("value", Math.round(buy.value));
				c.addProperty("cost", Math.round(buy.cost()));
				c.addProperty("matched", r != null);
				laterClaims.add(c);
			}
		}
		onLoot.accept(buy.value);
		if (buy.cost() > 0) onCost.accept(buy.cost());
		onRunEnded.run();
		return r;
	}

	/** Items used up during the current run (inventory drop between entry and the score, plus sack refills). */
	public void consumed(Map<String, Long> items, double cost) {
		DungeonRun r = run != null ? run : last();
		if (r == null || items.isEmpty()) return;
		for (var e : items.entrySet()) r.consumed.merge(e.getKey(), e.getValue(), Long::sum);
		r.consumedCost += cost;
		if (inSession(System.currentTimeMillis())) consumedCost += cost;
		if (cost > 0) onCost.accept(cost);
	}

	/** Items whose count went down between two snapshots (by id), and by how much. */
	public static Map<String, Long> decreases(Map<String, Long> before, Map<String, Long> after) {
		Map<String, Long> out = new TreeMap<>();
		for (var e : before.entrySet()) {
			long now = after.getOrDefault(e.getKey(), 0L);
			if (now < e.getValue()) out.put(e.getKey(), e.getValue() - now);
		}
		return out;
	}

	// ---- activity

	public boolean inDungeon() {
		return inDungeon;
	}

	public boolean inHub() {
		return inHub;
	}

	/** True while the player counts as doing dungeons: in one, or within the end time of the last run or chest. */
	public boolean isDungeoning(long now) {
		if (inDungeon) return true;
		long end = Math.max(1, endMinutes.getAsInt()) * 60_000L;
		return lastActiveAt > 0 && now - lastActiveAt <= end;
	}

	/** Keeps the session clock going: in a dungeon, or in the Dungeon Hub between runs. */
	public boolean activeNow(long now) {
		return inDungeon || (inHub && isDungeoning(now));
	}

	/** Something dungeon-like happened now (a chest bought at Croesus). */
	public void markActive(long now) {
		lastActiveAt = now;
	}

	public long lastActiveAt(long now) {
		return inDungeon ? now : lastActiveAt;
	}

	// ---- session

	private boolean inSession(long now) {
		return now >= sessionStart;
	}

	/** A dungeons session began. The run going on now (if any) belongs to it. */
	public void startSession(long now) {
		clear();
		sessionStart = now;
		if (run != null) sessionRuns.add(run.id);
	}

	public void endSession() {
		clear();
		sessionStart = Long.MAX_VALUE;
	}

	private void clear() {
		sessionRuns.clear();
		laterClaims.clear();
		loot = chestCost = kismetCost = consumedCost = 0;
		chestsBought = 0;
	}

	// ---- reading

	public DungeonRun current() {
		return run;
	}

	/** The newest run, or null. */
	public DungeonRun last() {
		return runs.isEmpty() ? null : runs.get(runs.size() - 1);
	}

	public List<DungeonRun> runs() {
		return runs;
	}

	/** This session's runs, oldest first. */
	public List<DungeonRun> sessionRuns() {
		List<DungeonRun> out = new ArrayList<>();
		for (DungeonRun r : runs) if (sessionRuns.contains(r.id)) out.add(r);
		return out;
	}

	public long sessionRunCount() {
		return sessionRuns.size();
	}

	public long sessionFinished() {
		long n = 0;
		for (DungeonRun r : sessionRuns()) if (r.finished) n++;
		return n;
	}

	/** Average run time of this session's finished runs, 0 when none. */
	public long avgRunMs() {
		return avgMs(sessionRuns());
	}

	public static long avgMs(List<DungeonRun> list) {
		long ms = 0, n = 0;
		for (DungeonRun r : list) if (r.finished && r.runMs() > 0) {
			ms += r.runMs();
			n++;
		}
		return n == 0 ? 0 : ms / n;
	}

	/** The last finished run, or null. */
	public DungeonRun lastFinished() {
		for (int i = runs.size() - 1; i >= 0; i--) if (runs.get(i).finished) return runs.get(i);
		return null;
	}

	public double loot() { return loot; }
	public double chestCost() { return chestCost; }
	public double kismetCost() { return kismetCost; }
	public double consumedCost() { return consumedCost; }
	public long chestsBought() { return chestsBought; }

	/** Per floor numbers over a list of runs. */
	public static final class FloorStats {
		public final DungeonText.Floor floor;
		public long runs, finished, sPlus, timed, timedMs, bestMs, scoreSum, scored, deaths;
		public double profit, loot, costs, cataXp;

		FloorStats(DungeonText.Floor f) {
			floor = f;
		}

		public long avgMs() { return timed == 0 ? 0 : timedMs / timed; }
		public double avgScore() { return scored == 0 ? 0 : (double) scoreSum / scored; }
		public double sPlusRate() { return finished == 0 ? 0 : sPlus * 100.0 / finished; }
		public double profitPerRun() { return finished == 0 ? 0 : profit / finished; }
	}

	/** Runs grouped by floor (Entrance, F1..F7, M1..M7 order). */
	public static Map<String, FloorStats> byFloor(List<DungeonRun> list) {
		TreeMap<Integer, FloorStats> sorted = new TreeMap<>();
		for (DungeonRun r : list) {
			if (r.floor == null) continue;
			FloorStats f = sorted.computeIfAbsent(r.floor.order(), k -> new FloorStats(r.floor));
			f.runs++;
			f.deaths += r.deaths;
			f.profit += r.profit();
			f.loot += r.lootValue();
			f.costs += r.costs();
			f.cataXp += r.cataXp;
			if (!r.finished) continue;
			f.finished++;
			if (r.sPlus()) f.sPlus++;
			if (r.score >= 0) {
				f.scoreSum += r.score;
				f.scored++;
			}
			long ms = r.runMs();
			if (ms > 0) {
				f.timed++;
				f.timedMs += ms;
				if (f.bestMs == 0 || ms < f.bestMs) f.bestMs = ms;
			}
		}
		Map<String, FloorStats> out = new LinkedHashMap<>();
		for (FloorStats f : sorted.values()) out.put(f.floor.key(), f);
		return out;
	}

	/** The floor run most this session, or null. */
	public DungeonText.Floor mainFloor() {
		Map<String, FloorStats> m = byFloor(sessionRuns());
		FloorStats best = null;
		for (FloorStats f : m.values()) if (best == null || f.runs > best.runs) best = f;
		return best == null ? (run != null ? run.floor : null) : best.floor;
	}

	// ---- files

	/** The session file's "dungeons" part. */
	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("version", 1);
		o.addProperty("detection", "dungeon sidebar, end-of-run chat summary and reward chest menus");
		List<DungeonRun> mine = sessionRuns();
		long sPlus = 0;
		double xp = 0;
		for (DungeonRun r : mine) {
			if (r.finished && r.sPlus()) sPlus++;
			xp += r.cataXp;
		}
		o.addProperty("runs", mine.size());
		o.addProperty("finished", sessionFinished());
		o.addProperty("sPlus", sPlus);
		o.addProperty("avgRunMs", avgRunMs());
		o.addProperty("cataXp", Math.round(xp));
		o.addProperty("chestsBought", chestsBought);
		o.addProperty("lootValue", Math.round(loot));
		o.addProperty("chestCost", Math.round(chestCost));
		o.addProperty("kismetCost", Math.round(kismetCost));
		o.addProperty("consumedCost", Math.round(consumedCost));
		DungeonText.Floor main = mainFloor();
		if (main != null) o.addProperty("mainFloor", main.key());
		JsonObject bf = new JsonObject();
		for (var e : byFloor(mine).entrySet()) {
			FloorStats f = e.getValue();
			JsonObject j = new JsonObject();
			j.addProperty("label", f.floor.label());
			j.addProperty("runs", f.runs);
			j.addProperty("finished", f.finished);
			j.addProperty("sPlus", f.sPlus);
			j.addProperty("avgMs", f.avgMs());
			j.addProperty("bestMs", f.bestMs);
			j.addProperty("avgScore", Math.round(f.avgScore()));
			j.addProperty("profit", Math.round(f.profit));
			bf.add(e.getKey(), j);
		}
		o.add("byFloor", bf);
		JsonArray rs = new JsonArray();
		for (DungeonRun r : mine) rs.add(r.toJson());
		o.add("runList", rs);
		JsonArray lc = new JsonArray();
		for (JsonObject c : laterClaims) lc.add(c);
		o.add("croesusLater", lc);
		return o;
	}

	/** Adds runs read from dungeon-runs.json (oldest first). Runs already known are skipped. */
	public void load(List<DungeonRun> saved) {
		java.util.Set<Long> have = new java.util.HashSet<>();
		for (DungeonRun r : runs) have.add(r.id);
		List<DungeonRun> add = new ArrayList<>();
		for (DungeonRun r : saved) if (r != null && have.add(r.id)) add.add(r);
		runs.addAll(0, add);
		runs.sort(java.util.Comparator.comparingLong(r -> r.id));
		trim();
	}

	private void trim() {
		while (runs.size() > MAX_RUNS) runs.remove(0);
	}
}
