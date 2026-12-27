package dev.tige.coaltracker.analytics;

import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.mayor.Terms;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * "What should I do now?" (idea G37, 4.0.0-beta.47): jobs that are waiting, then the skill that pays the
 * player most per hour. Every rate is the player's own, from saved sessions; nothing here is a wiki number.
 * It only suggests: session files, averages and goal times never change because of it.
 * No game classes, so it is unit tested; {@code gui/WhatNowPages} fills it from the shared data.
 */
public final class WhatNow {
	private WhatNow() {}

	/** Newest sessions of a skill that count, and the shortest one that does (same as What to Mine's defaults). */
	public static final int SESSIONS = 10;
	public static final long MIN_SESSION_MS = 10 * 60_000L;
	/** A job worth less than this many minutes of the best skill can wait: getting there takes about that long. */
	public static final double WORTH_MINUTES = 2;

	/** Kinds of waiting jobs. Jobs without a coin value are listed in this order, after the ones with one. */
	public enum JobKind { FORGE, REFILL, MINIONS, PET, DAILIES }

	/** Something that is waiting. {@code coins} is NaN when it has no coin value; {@code estimate}: worked out, not read. */
	public record Job(JobKind kind, String title, String detail, double coins, boolean estimate) {
		public boolean valued() {
			return !Double.isNaN(coins) && coins > 0;
		}
	}

	/** Can this skill be done right now? Only Diana depends on the mayor. */
	public enum Open { YES, NO, UNKNOWN }

	/** One skill's row. {@code perHour} is after costs; {@code note} says what is special about the number, or "". */
	public record Skill(Activity activity, String title, double perHour, int sessions, long activeMs, long lastAt, Open open, String note) {
		public double coinsIn(long ms) {
			return perHour * ms / 3_600_000.0;
		}
	}

	/** Something that happens while the player is on. */
	public record Soon(String text, long at) {}

	/** The answer: {@code first} jobs are worth doing before the skill, {@code later} ones pay less than the trip. */
	public record Plan(List<Job> first, List<Job> later, List<Skill> skills, List<Soon> soon) {
		/** The best skill that is known to be open now, or null when there is none. */
		public Skill best() {
			for (Skill s : skills) if (s.open() == Open.YES && s.perHour() > 0) return s;
			return null;
		}
	}

	/** Minutes of {@code best} that pay as much as this job; NaN when either has no value. */
	public static double minutes(Job j, Skill best) {
		return best == null || best.perHour() <= 0 || !j.valued() ? Double.NaN : j.coins() / best.perHour() * 60;
	}

	/**
	 * Puts it together: skills not known to be open go last (never suggest an event that may not be on), then by coins per hour; jobs with a value go by
	 * value, then the others; what happens within {@code budgetMs} is listed soonest first.
	 */
	public static Plan plan(List<Job> jobs, List<Skill> skills, List<Soon> soon, long now, long budgetMs) {
		List<Skill> sk = new ArrayList<>(skills);
		sk.sort(Comparator.comparing((Skill s) -> s.open() != Open.YES).thenComparing(Comparator.comparingDouble(Skill::perHour).reversed()));
		Skill best = new Plan(List.of(), List.of(), sk, List.of()).best();
		List<Job> js = new ArrayList<>(jobs);
		js.sort(Comparator.comparing((Job j) -> !j.valued()).thenComparingDouble(j -> j.valued() ? -j.coins() : 0).thenComparing(Job::kind));
		List<Job> first = new ArrayList<>(), later = new ArrayList<>();
		for (Job j : js) {
			double m = minutes(j, best);
			(!Double.isNaN(m) && m < WORTH_MINUTES ? later : first).add(j);
		}
		List<Soon> so = new ArrayList<>();
		for (Soon s : soon) if (s.at() > now && s.at() <= now + budgetMs) so.add(s);
		so.sort(Comparator.comparingLong(Soon::at));
		return new Plan(List.copyOf(first), List.copyOf(later), List.copyOf(sk), List.copyOf(so));
	}

	/** What to call doing a skill. Mining names what to mine instead ("Mine Coal"). */
	public static String verb(Activity a) {
		return switch (a) {
			case MINING -> "Go mining";
			case FISHING -> "Go fishing";
			case FORAGING -> "Go foraging";
			case SLAYER -> "Do slayers";
			case DUNGEONS -> "Run dungeons";
			case DIANA -> "Dig Diana burrows";
		};
	}

	/** A skill from its newest sessions, at the prices they were saved with and after their costs; null when none counts. */
	public static Skill skill(Activity a, List<SessionSummary> newestFirst, Open open) {
		double coins = 0;
		long ms = 0, last = 0;
		int n = 0;
		for (SessionSummary s : newestFirst) {
			if (n >= SESSIONS) break;
			if (s.activity() != a || s.activeMs() < MIN_SESSION_MS) continue;
			coins += s.coins() - Math.max(0, s.expenses());
			ms += s.activeMs();
			last = Math.max(last, s.startedAt());
			n++;
		}
		if (n == 0) return null;
		String note = open == Open.NO ? "no Mythological Ritual this term" : open == Open.UNKNOWN ? "only with the Mythological Ritual, and the mayor is not read yet" : "";
		return new Skill(a, verb(a), coins / (ms / 3_600_000.0), n, ms, last, open, note);
	}

	/** The mining row and the What to Mine entry behind it. */
	public record Mining(Skill skill, MineNow.Entry entry) {}

	/**
	 * What to mine now, priced like What to Mine, but only from sessions that match the Mining Fiesta being on or
	 * off today: a rate from Cole's term is too hopeful once he has left. What was only ever mined in the other
	 * state counts just when nothing matches, and the note says so. With today's state unknown every session counts.
	 */
	public static Mining mining(List<SessionSummary> newestFirst, ToDoubleFunction<Material> priceToday, MineNow.Settings st,
			Terms.Fiesta today, Function<SessionSummary, Terms.Fiesta> fiestaOf) {
		List<SessionSummary> match = newestFirst;
		if (today != Terms.Fiesta.UNKNOWN) {
			match = new ArrayList<>();
			for (SessionSummary s : newestFirst) if (fiestaOf.apply(s) == today) match.add(s);
		}
		List<MineNow.Entry> rank = MineNow.rank(match, priceToday, st, s -> fiestaOf.apply(s) == Terms.Fiesta.ON);
		String note = "";
		if (rank.isEmpty() && today != Terms.Fiesta.UNKNOWN) {
			rank = MineNow.rank(newestFirst, priceToday, st, s -> fiestaOf.apply(s) == Terms.Fiesta.ON);
			note = today == Terms.Fiesta.ON ? "no Mining Fiesta sessions yet, so expect more" : "no sessions without the Mining Fiesta yet, so expect less";
		} else if (today == Terms.Fiesta.ON) {
			note = "from Mining Fiesta sessions";
		} else if (today == Terms.Fiesta.OFF) {
			for (SessionSummary s : newestFirst) {
				if (s.activity() != Activity.MINING || fiestaOf.apply(s) != Terms.Fiesta.ON) continue;
				note = "Mining Fiesta sessions left out";
				break;
			}
		}
		if (rank.isEmpty()) return null;
		MineNow.Entry e = rank.get(0);
		return new Mining(new Skill(Activity.MINING, "Mine " + e.label(), e.todayPerHour(), e.sessions(), e.activeMs(), e.lastStartedAt(), Open.YES, note), e);
	}
}
