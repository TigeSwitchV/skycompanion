package dev.tige.coaltracker.efficiency;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Splits tracked mining time into activity intervals. No game classes: it is fed one
 * {@link ActivitySignals} per tick, block breaks and drops, so it is unit tested.
 *
 * <p>When it runs (Tige's decision of 2026-11-16): it starts on the first mining of a session
 * and whenever mining resumes after a pause. It pauses when the player leaves the tracked area
 * for longer than {@link EfficiencySettings#AREA_GRACE_MS} (the warp out's loading screen is not
 * counted), when the player pauses or stops the session, and after {@code pauseMs} without mining
 * (idle time just before that pause is not counted: it was the start of a break). Time while
 * paused is "away" and is not part of any percentage.
 *
 * <p>Invariants: intervals never overlap, have no gaps inside a running stretch, and add up
 * exactly to {@link #trackedMs}. Short estimated blips are absorbed: an estimated activity must
 * last {@code transitionMs} before the tracker switches to it, and the switch is backdated to
 * when it began, so no time is lost. Confirmed signals (a block broke, a menu opened) switch at once.
 */
public final class ActivityTracker {
	/** Above this many intervals the shortest are folded into a neighbour, to keep saved files small. */
	public static final int MAX_INTERVALS = 5_000;

	public Supplier<EfficiencySettings> settings = () -> EfficiencySettings.DEFAULTS;
	/** Told about every change of activity and every start and pause, for the debug capture. */
	public Consumer<String> log = s -> {};
	/** The session's mining method right now, for the efficiency % (set by Mod). */
	public Supplier<dev.tige.coaltracker.data.MiningMethod> method = () -> dev.tige.coaltracker.data.MiningMethod.UNLABELED;

	private boolean sessionActive = false;
	private long sessionStartMono = 0, sessionStartWall = 0, sessionEndMono = -1;
	private boolean running = false;
	private long spanStart = 0;
	private long spansMs = 0;
	private int spans = 0;
	private long lastStopAt = 0;

	private final List<ActivityInterval> closed = new ArrayList<>();
	private ActivityInterval open = null;
	private ActivityClassifier.Result candidate = null;
	private long candidateSince = 0;

	private long lastBreak = 0, lastAttack = 0, attackSince = 0, lastStir = 0, lastMining = 0;
	private long outOfAreaSince = 0;
	private boolean hookActive = false;
	private ScreenKind lastScreen = ScreenKind.NONE;
	private long inventoryOpens = 0;
	private long blocks = 0;
	/** Of {@link #blocks}, how many were coal ore (route quality, 2.13.0). */
	private long coalBlocks = 0;
	/** Time spent breaking each mining method's blocks, and how many (Tige, 2026-11-20), by MiningMethod ordinal. */
	private final long[] methodMs = new long[dev.tige.coaltracker.data.MiningMethod.values().length];
	private final long[] methodBlocks = new long[dev.tige.coaltracker.data.MiningMethod.values().length];
	private int folded = 0;
	private double lastX, lastY, lastZ;
	private boolean havePos = false;
	/** Recent movement as {time, blocks}. */
	private final ArrayDeque<double[]> moves = new ArrayDeque<>();
	private double movedInWindow = 0;
	private final BurstDetector bursts = new BurstDetector();
	private ActivityClassifier.Result current = null;

	// ------------------------------------------------------------------------------------------
	// Session life

	/** A new session began. Everything is cleared; the tracker waits for mining to start. */
	public void startSession(long mono, long wallMs) {
		sessionActive = true;
		sessionStartMono = mono;
		sessionStartWall = wallMs;
		sessionEndMono = -1;
		running = false;
		spanStart = 0;
		spansMs = 0;
		spans = 0;
		lastStopAt = mono;
		closed.clear();
		open = null;
		candidate = null;
		lastBreak = lastAttack = attackSince = lastMining = 0;
		lastStir = mono;
		outOfAreaSince = 0;
		lastScreen = ScreenKind.NONE;
		inventoryOpens = 0;
		blocks = 0;
		coalBlocks = 0;
		java.util.Arrays.fill(methodMs, 0);
		java.util.Arrays.fill(methodBlocks, 0);
		folded = 0;
		havePos = false;
		moves.clear();
		movedInWindow = 0;
		bursts.reset();
		current = null;
	}

	/** The session ended: the running stretch is closed and nothing more is recorded. */
	public void endSession(long mono) {
		if (!sessionActive) return;
		if (running) stop(mono, mono, EnumSet.noneOf(ActivityType.class), "session ended");
		sessionActive = false;
		sessionEndMono = mono;
	}

	// ------------------------------------------------------------------------------------------
	// Inputs

	/** Called once per client tick. Must stay cheap. */
	public void tick(ActivitySignals s) {
		if (!sessionActive) return;
		EfficiencySettings cfg = settings.get();
		long now = s.now();
		hookActive = s.hookActive();
		trackMovement(s, cfg, now);
		if (s.attackOnBlock() && s.screen() == ScreenKind.NONE) {
			if (attackSince == 0) attackSince = now;
			lastAttack = now;
			lastStir = now;
			if (!s.hookActive()) lastMining = now;
		} else {
			attackSince = 0;
		}
		if (s.screen() != ScreenKind.NONE) lastStir = now;
		if (s.screen() != lastScreen) {
			if (running && s.screen() == ScreenKind.INVENTORY) inventoryOpens++;
			lastScreen = s.screen();
		}

		boolean eligible = s.inArea() && !s.paused();
		if (!running) {
			// Without the block hook, holding attack on a block starts the tracker; with it, only a break does.
			if (eligible && !s.hookActive() && s.attackOnBlock() && s.screen() == ScreenKind.NONE) {
				start(now, new ActivityClassifier.Result(ActivityType.ACTIVE_MINING, Confidence.ESTIMATED, "Block hook not active"));
			}
			return;
		}
		if (s.paused()) {
			stop(now, now, EnumSet.noneOf(ActivityType.class), "paused by player");
			return;
		}
		if (!s.inArea() && s.screen() != ScreenKind.LOADING) {
			if (outOfAreaSince == 0) outOfAreaSince = now;
			if (now - outOfAreaSince >= EfficiencySettings.AREA_GRACE_MS) {
				stop(now, outOfAreaSince, EnumSet.of(ActivityType.WAITING), "left the mining area");
				return;
			}
		} else {
			outOfAreaSince = 0;
		}
		if (now - lastMining >= cfg.pauseMs()) {
			stop(now, now, EnumSet.of(ActivityType.IDLE), "no mining for " + cfg.pauseMs() / 60_000 + " min");
			return;
		}
		open.end = now;
		apply(ActivityClassifier.classify(s, cfg, lastBreak, lastAttack, movedInWindow, lastStir), now, cfg);
	}

	/** The block hook saw a block the player mined break. Only called while tracking is allowed. */
	public void onBlockBroken(long now) {
		onBlockBroken(now, false);
	}

	/** A counted block break; {@code coal} when the block was coal ore. */
	public void onBlockBroken(long now, boolean coal) {
		onBlockBroken(now, coal, coal ? dev.tige.coaltracker.data.MiningMethod.COAL : null);
	}

	/** A counted block break by vanilla block id. */
	public void onBlockBroken(long now, String blockId) {
		onBlockBroken(now, EfficiencyCalculator.isCoalOre(blockId), dev.tige.coaltracker.data.MiningMethod.ofBlock(blockId));
	}

	/**
	 * A counted block break. {@code method} is the mining method the block belongs to (null for none).
	 * The time since the previous break of the same burst (or since the burst began) is the time spent
	 * breaking this block, and is added to that method's time.
	 */
	public void onBlockBroken(long now, boolean coal, dev.tige.coaltracker.data.MiningMethod method) {
		if (!sessionActive) return;
		EfficiencySettings cfg = settings.get();
		hookActive = true;
		boolean newBurst = lastBreak == 0 || now - lastBreak > cfg.burstTimeoutMs();
		long startHint = now;
		if (newBurst && attackSince > 0 && now - attackSince <= cfg.burstTimeoutMs()) startHint = Math.max(attackSince, lastStopAt);
		ActivityClassifier.Result mining = new ActivityClassifier.Result(ActivityType.ACTIVE_MINING, Confidence.CONFIRMED, null);
		if (!running) {
			start(startHint, mining);
		} else if (!open.sameKind(ActivityType.ACTIVE_MINING, Confidence.CONFIRMED)) {
			switchAt(newBurst ? startHint : now, now, mining);
		}
		open.end = Math.max(open.end, now);
		open.blocks++;
		blocks++;
		if (coal) coalBlocks++;
		if (method != null) {
			long from = newBurst ? startHint : lastBreak;
			from = Math.max(from, lastStopAt);
			methodMs[method.ordinal()] += Math.max(0, now - from);
			methodBlocks[method.ordinal()]++;
		}
		bursts.onBreak(now, startHint, cfg.burstTimeoutMs());
		lastBreak = now;
		lastMining = now;
		lastStir = now;
	}

	/** Drops were credited to the session. Used for burst estimates only. */
	public void onGain(long now, long items, double coins) {
		if (!sessionActive) return;
		bursts.onGain(now, items, coins, settings.get().burstTimeoutMs());
	}

	// ------------------------------------------------------------------------------------------
	// State machine

	private void apply(ActivityClassifier.Result c, long now, EfficiencySettings cfg) {
		if (open.sameKind(c.type(), c.confidence())) {
			candidate = null;
			current = c;
			return;
		}
		if (open.type == ActivityType.ACTIVE_MINING && c.type() != ActivityType.ACTIVE_MINING) {
			// Mining ended at the last block (or last attack without the hook), not when the timeout ran out.
			long end = open.confidence == Confidence.CONFIRMED ? lastBreak : lastAttack;
			switchAt(end, now, c);
			return;
		}
		if (c.confidence() == Confidence.CONFIRMED || c.type() == ActivityType.ACTIVE_MINING) {
			switchAt(now, now, c);
			return;
		}
		if (candidate == null || candidate.type() != c.type() || candidate.confidence() != c.confidence()) {
			candidate = c;
			candidateSince = now;
		}
		if (now - candidateSince >= cfg.transitionMs()) switchAt(candidateSince, now, c);
	}

	private void start(long at, ActivityClassifier.Result c) {
		running = true;
		spanStart = at;
		open = new ActivityInterval(c.type(), c.confidence(), at, c.label());
		candidate = null;
		current = c;
		outOfAreaSince = 0;
		lastMining = Math.max(lastMining, at);
		log.accept("tracker started: " + c.type().label);
	}

	/** Ends the open interval at {@code at} (never before it began) and opens a new one there. */
	private void switchAt(long at, long now, ActivityClassifier.Result c) {
		at = Math.max(open.start, Math.min(at, now));
		ActivityInterval old = open;
		old.end = at;
		pushClosed(old);
		ActivityInterval last = closed.isEmpty() ? null : closed.get(closed.size() - 1);
		if (last != null && last.end == at && last.sameKind(c.type(), c.confidence())) {
			closed.remove(closed.size() - 1); // a zero-length blip vanished: carry on with the earlier interval
			open = last;
		} else {
			open = new ActivityInterval(c.type(), c.confidence(), at, c.label());
		}
		open.end = now;
		candidate = null;
		current = c;
		log.accept(old.type.label + " -> " + c.type().label + " (" + c.confidence().name().toLowerCase() + ")"
				+ (c.label() == null ? "" : " " + c.label()));
	}

	private void pushClosed(ActivityInterval i) {
		if (i.duration() <= 0) {
			ActivityInterval last = closed.isEmpty() ? null : closed.get(closed.size() - 1);
			if (last != null) { last.blocks += i.blocks; last.distance += i.distance; }
			return;
		}
		ActivityInterval last = closed.isEmpty() ? null : closed.get(closed.size() - 1);
		if (last != null && last.end == i.start && last.sameKind(i.type, i.confidence)) {
			last.end = i.end;
			last.blocks += i.blocks;
			last.distance += i.distance;
			return;
		}
		closed.add(i);
		if (closed.size() > MAX_INTERVALS) foldShortest();
	}

	/** Merges the shortest closed interval into its longer neighbour (keeps totals exact). */
	private void foldShortest() {
		int best = -1;
		for (int i = 0; i < closed.size(); i++) if (best < 0 || closed.get(i).duration() < closed.get(best).duration()) best = i;
		ActivityInterval x = closed.get(best);
		ActivityInterval prev = best > 0 ? closed.get(best - 1) : null;
		ActivityInterval next = best + 1 < closed.size() ? closed.get(best + 1) : null;
		ActivityInterval into = prev != null && prev.end == x.start && (next == null || next.start != x.end || prev.duration() >= next.duration()) ? prev
				: next != null && next.start == x.end ? next : null;
		if (into == null) return;
		if (into == prev) prev.end = x.end;
		else next.start = x.start;
		into.blocks += x.blocks;
		into.distance += x.distance;
		closed.remove(best);
		folded++;
	}

	/**
	 * Pauses tracking. Everything after {@code cutAt} is dropped (it happened outside the area),
	 * then trailing intervals of the given types are dropped too (the warp out, or the start of a break).
	 */
	private void stop(long now, long cutAt, Set<ActivityType> trimTrailing, String why) {
		open.end = Math.max(open.start, now);
		pushClosed(open);
		open = null;
		cutAt = Math.max(spanStart, cutAt);
		while (!closed.isEmpty()) {
			ActivityInterval last = closed.get(closed.size() - 1);
			if (last.end <= cutAt) break;
			if (last.start >= cutAt && last.start >= spanStart) closed.remove(closed.size() - 1);
			else { last.end = cutAt; break; }
		}
		while (!closed.isEmpty()) {
			ActivityInterval last = closed.get(closed.size() - 1);
			if (last.start < spanStart || !trimTrailing.contains(last.type)) break;
			closed.remove(closed.size() - 1);
		}
		long spanEnd = spanStart;
		if (!closed.isEmpty()) {
			ActivityInterval last = closed.get(closed.size() - 1);
			if (last.end > spanStart) spanEnd = last.end;
		}
		if (spanEnd > spanStart) {
			spansMs += spanEnd - spanStart;
			spans++;
		}
		running = false;
		candidate = null;
		current = null;
		outOfAreaSince = 0;
		lastStopAt = now;
		bursts.close();
		log.accept("tracker paused: " + why);
	}

	private void trackMovement(ActivitySignals s, EfficiencySettings cfg, long now) {
		if (s.hasPos()) {
			if (havePos) {
				double dx = s.x() - lastX, dy = s.y() - lastY, dz = s.z() - lastZ;
				double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
				if (d > EfficiencySettings.TELEPORT_BLOCKS) {
					// A teleport is travel, but its length is not distance walked.
					moves.addLast(new double[]{now, cfg.moveBlocks()});
					movedInWindow += cfg.moveBlocks();
					lastStir = now;
				} else if (d > 0.01) {
					moves.addLast(new double[]{now, d});
					movedInWindow += d;
					if (d > 0.05) lastStir = now;
					if (running && open != null) open.distance += d;
				}
			}
			lastX = s.x();
			lastY = s.y();
			lastZ = s.z();
			havePos = true;
		} else {
			havePos = false;
		}
		while (!moves.isEmpty() && now - moves.peekFirst()[0] > EfficiencySettings.MOVE_WINDOW_MS) movedInWindow -= moves.pollFirst()[1];
		if (moves.isEmpty()) movedInWindow = 0;
	}

	// ------------------------------------------------------------------------------------------
	// Outputs

	public boolean isRunning() { return running; }
	public boolean sessionActive() { return sessionActive; }
	public boolean hookActive() { return hookActive; }
	public long blocks() { return blocks; }
	public long coalBlocks() { return coalBlocks; }
	/** Time spent breaking this method's blocks. For MIXED: every method's blocks; for UNLABELED: 0. */
	public long methodMs(dev.tige.coaltracker.data.MiningMethod m) {
		if (m == dev.tige.coaltracker.data.MiningMethod.UNLABELED) return 0;
		if (m != dev.tige.coaltracker.data.MiningMethod.MIXED) return methodMs[m.ordinal()];
		long t = 0;
		for (long v : methodMs) t += v;
		return t;
	}
	public long methodBlocks(dev.tige.coaltracker.data.MiningMethod m) { return m.isGroup() ? methodBlocks[m.ordinal()] : 0; }
	public long inventoryOpens() { return inventoryOpens; }
	public int folded() { return folded; }
	public int spans() { return spans + (running ? 1 : 0); }
	public long sessionStartWall() { return sessionStartWall; }
	public long sessionStartMono() { return sessionStartMono; }

	/** What the player is doing now, or null while paused. */
	public ActivityClassifier.Result current() {
		return running ? current : null;
	}

	/** Length of the burst in progress, or 0. */
	public long currentBurstMs(long now) {
		Burst b = bursts.current();
		if (!running || b == null || now - b.end > settings.get().burstTimeoutMs()) return 0;
		return b.end - b.start;
	}

	/** Tracked time: the total of all running stretches so far. */
	public long trackedMs(long now) {
		return spansMs + (running ? Math.max(0, now - spanStart) : 0);
	}

	/** Session time that was not tracked (outside the area, paused, before the first mining). */
	public long awayMs(long now) {
		if (!sessionActive && sessionEndMono < 0) return 0;
		long end = sessionEndMono >= 0 ? Math.min(now, sessionEndMono) : now;
		return Math.max(0, (end - sessionStartMono) - trackedMs(now));
	}

	/** Milliseconds per activity (indexed by ordinal) without copying anything; cheap enough for the HUD. */
	public long[] msByType(long now) {
		long[] ms = new long[ActivityType.values().length];
		for (ActivityInterval i : closed) ms[i.type.ordinal()] += i.duration();
		if (running && open != null) ms[open.type.ordinal()] += Math.max(0, now - open.start);
		return ms;
	}

	/** Copies of all intervals so far, the open one ending at {@code now}. */
	public List<ActivityInterval> intervals(long now) {
		List<ActivityInterval> out = new ArrayList<>(closed.size() + 1);
		for (ActivityInterval i : closed) out.add(i.copy());
		if (running && open != null) {
			ActivityInterval o = open.copy();
			o.end = Math.max(o.start, now);
			if (o.duration() > 0) out.add(o);
		}
		return out;
	}

	public List<Burst> bursts() {
		return bursts.all();
	}
}
