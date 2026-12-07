package dev.tige.coaltracker.analytics;

import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.tracking.Stats;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What the Profit Tracker and Collection pages count (3.77.0, Tige's request of 2026-12-06): the skill
 * picked in the sidebar together with the Session / Lifetime switch. Pure: it only adds up numbers it is
 * given, so it is tested without the game.
 *
 * <ul>
 * <li>All skills, Session: today, from local midnight: saved sessions started since then plus the running one.</li>
 * <li>All skills, Lifetime: every skill's all-time totals added up.</li>
 * <li>One skill, Session: the running session when it is that skill, otherwise that skill's last saved session.</li>
 * <li>One skill, Lifetime: that skill's all-time totals.</li>
 * </ul>
 * Each skill keeps its own time, so a skill's per-hour rate never mixes in another skill's hours.
 */
public final class ProfitScope {
	private ProfitScope() {}

	public enum Kind {
		/** The session running now. */
		RUNNING,
		/** The skill's last saved session (none running for it). */
		LAST,
		/** Nothing saved for that skill yet. */
		NONE,
		/** All skills since local midnight. */
		TODAY,
		/** All-time totals. */
		LIFETIME
	}

	/**
	 * @param stats   the numbers to show (never null; empty for {@link Kind#NONE})
	 * @param bySkill each skill's own part (All skills only; empty otherwise), in {@link Activity} order
	 * @param sources whether {@link Stats#bySource} is filled (saved session files do not keep it)
	 * @param endedAt for {@link Kind#LAST}: when that session ended; 0 otherwise
	 */
	public record Result(Stats stats, Kind kind, Map<Activity, Stats> bySkill, boolean sources, long endedAt) {}

	/** One skill's session: the running one if it is this skill and has started, otherwise its newest saved one. */
	public static Result skillSession(Activity skill, Stats running, Activity runningActivity, boolean runningStarted,
			List<SessionSummary> saved, String runningId) {
		if (runningStarted && runningActivity == skill && running != null) return new Result(running, Kind.RUNNING, Map.of(), true, 0);
		for (SessionSummary s : saved) { // newest first
			if (s.activity() != skill || s.id().equals(runningId)) continue;
			Stats st = new Stats();
			add(st, s);
			return new Result(st, Kind.LAST, Map.of(), false, s.endedAt() > 0 ? s.endedAt() : s.startedAt());
		}
		return new Result(new Stats(), Kind.NONE, Map.of(), true, 0);
	}

	/**
	 * Every skill since {@code midnight}: saved sessions that started at or after it (the running session's own
	 * file is skipped) plus the running session, whenever it started.
	 */
	public static Result today(List<SessionSummary> saved, String runningId, Stats running, Activity runningActivity,
			boolean runningStarted, long midnight) {
		Stats total = new Stats();
		EnumMap<Activity, Stats> by = new EnumMap<>(Activity.class);
		boolean summaries = false;
		for (SessionSummary s : saved) {
			if (s.startedAt() < midnight || s.id().equals(runningId)) continue;
			add(total, s);
			add(by.computeIfAbsent(s.activity(), a -> new Stats()), s);
			summaries = true;
		}
		if (runningStarted && running != null && runningActivity != null) {
			add(total, running);
			add(by.computeIfAbsent(runningActivity, a -> new Stats()), running);
		}
		return new Result(total, Kind.TODAY, by, !summaries, 0);
	}

	/** Every skill's all-time totals added up; {@code mining} is the top-level lifetime (all profiles or this one). */
	public static Result lifetime(Stats mining, Map<Activity, Stats> others) {
		Stats total = new Stats();
		EnumMap<Activity, Stats> by = new EnumMap<>(Activity.class);
		if (mining != null) {
			add(total, mining);
			by.put(Activity.MINING, mining);
		}
		for (Activity a : Activity.values()) {
			if (a == Activity.MINING) continue;
			Stats s = others.get(a);
			if (s == null) continue;
			add(total, s);
			by.put(a, s);
		}
		return new Result(total, Kind.LIFETIME, by, true, 0);
	}

	/** One skill's all-time totals (mining: the top-level lifetime). */
	public static Result skillLifetime(Activity skill, Stats mining, Map<Activity, Stats> others) {
		Stats s = skill == Activity.MINING ? mining : others.get(skill);
		return new Result(s == null ? new Stats() : s, Kind.LIFETIME, Map.of(), true, 0);
	}

	/**
	 * Mining, one method, Session view (3.104.0, Tige's request of 2026-12-06): the running mining session when it
	 * is that method, otherwise the newest saved mining session of that method.
	 */
	public static Result methodSession(MiningMethod method, Stats running, MiningMethod runningMethod, boolean runningIsMining,
			boolean runningStarted, List<SessionSummary> saved, String runningId) {
		if (runningStarted && runningIsMining && running != null && runningMethod == method) return new Result(running, Kind.RUNNING, Map.of(), true, 0);
		for (SessionSummary s : saved) { // newest first
			if (s.activity() != Activity.MINING || s.id().equals(runningId) || s.method() != method) continue;
			Stats st = new Stats();
			add(st, s);
			return new Result(st, Kind.LAST, Map.of(), false, s.endedAt() > 0 ? s.endedAt() : s.startedAt());
		}
		return new Result(new Stats(), Kind.NONE, Map.of(), true, 0);
	}

	/**
	 * Mining, one method, Lifetime view: every saved mining session of that method added up, plus the running one
	 * when it is that method. The lifetime save has no split by method, so this comes from the session files.
	 */
	public static Result methodLifetime(MiningMethod method, Stats running, MiningMethod runningMethod, boolean runningIsMining,
			boolean runningStarted, List<SessionSummary> saved, String runningId) {
		Stats total = new Stats();
		boolean any = false, summaries = false;
		for (SessionSummary s : saved) {
			if (s.activity() != Activity.MINING || s.id().equals(runningId) || s.method() != method) continue;
			add(total, s);
			any = summaries = true;
		}
		if (runningStarted && runningIsMining && running != null && runningMethod == method) {
			add(total, running);
			any = true;
		}
		return new Result(total, any ? Kind.LIFETIME : Kind.NONE, Map.of(), !summaries, 0);
	}

	/** Adds one set of totals to another, sources and other drops included. */
	public static void add(Stats into, Stats s) {
		for (int i = 0; i < into.units.length && i < s.units.length; i++) {
			into.units[i] += s.units[i];
			into.coinsByMaterial[i] += s.coinsByMaterial[i];
			for (int k = 0; k < into.bySource[i].length && k < s.bySource[i].length; k++) into.bySource[i][k] += s.bySource[i][k];
		}
		into.coins += s.coins;
		into.expenses += s.expenses;
		into.activeMs += s.activeMs;
		for (var e : s.other.entrySet()) {
			double[] mine = into.other.computeIfAbsent(e.getKey(), k -> new double[e.getValue().length]);
			for (int k = 0; k < mine.length && k < e.getValue().length; k++) mine[k] += e.getValue()[k];
		}
	}

	/** Adds a saved session (it has no per-source split). */
	public static void add(Stats into, SessionSummary s) {
		for (int i = 0; i < into.units.length && i < s.units().length; i++) {
			into.units[i] += s.units()[i];
			into.coinsByMaterial[i] += s.coinsByMaterial()[i];
		}
		into.coins += s.coins();
		into.expenses += s.expenses();
		into.activeMs += s.activeMs();
	}
}
