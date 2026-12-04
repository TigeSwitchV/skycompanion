package dev.tige.coaltracker.analytics;

import dev.tige.coaltracker.data.Activity;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * Activity comparison (idea A10, mod 3.15.0, Tige's answers of 2026-11-26): every skill side by side
 * for this week (from Monday), this month, this year or all time. Each skill's numbers only use its
 * own sessions (SK6); there is never a blended rate here. Pure maths, so it is unit tested.
 */
public final class SkillCompare {
	private SkillCompare() {}

	/** Under this much time in the period a skill is shown grey and can never be called best. */
	public static final long MIN_FOR_BEST_MS = 30 * 60_000L;
	/** A session needs this much active time to be a skill's best session, so a short fluke never wins. */
	public static final long MIN_BEST_SESSION_MS = 15 * 60_000L;
	public static final int RECENT = 10;

	/** One saved session, reduced to what the comparison needs. */
	public record Lite(String id, Activity activity, long startedAt, long activeMs, double coins, long main) {
		public double coinsPerHour() {
			return activeMs < 10_000 ? 0 : coins / (activeMs / 3_600_000.0);
		}

		/** "11/14 12:55" from the id, which is the local start time. */
		public String when() {
			return id != null && id.length() >= 13 ? id.substring(4, 6) + "/" + id.substring(6, 8) + " " + id.substring(9, 11) + ":" + id.substring(11, 13) : String.valueOf(id);
		}
	}

	public enum Window {
		WEEK("This week", "last week"), MONTH("This month", "last month"), YEAR("This year", "last year"), ALL("All time", null);

		public final String label;
		/** How the period before is named, or null when there is none. */
		public final String previousLabel;

		Window(String label, String previousLabel) {
			this.label = label;
			this.previousLabel = previousLabel;
		}

		/** Start of the period that contains now, local time. Weeks start on Monday (Tige). */
		public long start(long now, ZoneId zone) {
			LocalDate d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
			LocalDate s = switch (this) {
				case WEEK -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
				case MONTH -> d.withDayOfMonth(1);
				case YEAR -> d.withDayOfYear(1);
				case ALL -> null;
			};
			return s == null ? Long.MIN_VALUE : s.atStartOfDay(zone).toInstant().toEpochMilli();
		}

		/** Start of the period before this one, or Long.MIN_VALUE for all time. */
		public long previousStart(long now, ZoneId zone) {
			if (this == ALL) return Long.MIN_VALUE;
			ZonedDateTime s = Instant.ofEpochMilli(start(now, zone)).atZone(zone);
			ZonedDateTime p = switch (this) {
				case WEEK -> s.minusWeeks(1);
				case MONTH -> s.minusMonths(1);
				default -> s.minusYears(1);
			};
			return p.toInstant().toEpochMilli();
		}
	}

	/** Totals of a list of sessions. */
	public record Totals(int sessions, long activeMs, double coins, long main) {
		public double perHour() {
			return activeMs < 10_000 ? 0 : coins / (activeMs / 3_600_000.0);
		}

		public double mainPerHour() {
			return activeMs < 10_000 ? 0 : main / (activeMs / 3_600_000.0);
		}

		static Totals of(List<Lite> list) {
			long ms = 0, main = 0;
			double coins = 0;
			for (Lite l : list) {
				ms += l.activeMs();
				coins += l.coins();
				main += l.main();
			}
			return new Totals(list.size(), ms, coins, main);
		}
	}

	/**
	 * One skill's line. previous is null for all time or when nothing was done in the period before.
	 * best is the best coins/hr session in the period with at least 15 minutes, or null.
	 * recent covers that skill's last 10 sessions in the period.
	 */
	public record Line(Activity activity, Totals now, Totals previous, Lite best, Totals recent) {
		public boolean enough() {
			return now.activeMs() >= MIN_FOR_BEST_MS;
		}

		/** Coins/hr change against the period before, as a fraction (0.12 = +12 %), or NaN. */
		public double change() {
			if (previous == null || previous.activeMs() < 10_000 || previous.perHour() <= 0 || now.activeMs() < 10_000) return Double.NaN;
			return now.perHour() / previous.perHour() - 1;
		}
	}

	public record Result(Window window, List<Line> lines, Line best) {}

	/** Sessions are counted in the period they started in. Sessions must be newest first. */
	public static Result compare(List<Lite> sessions, Window w, long now, ZoneId zone) {
		long start = w.start(now, zone), prevStart = w.previousStart(now, zone);
		List<Line> lines = new ArrayList<>();
		Line best = null;
		for (Activity a : Activity.values()) {
			List<Lite> in = new ArrayList<>(), before = new ArrayList<>();
			for (Lite l : sessions) {
				if (l.activity() != a) continue;
				if (l.startedAt() >= start) in.add(l);
				else if (w != Window.ALL && l.startedAt() >= prevStart) before.add(l);
			}
			if (in.isEmpty() && before.isEmpty()) continue;
			Lite top = null;
			for (Lite l : in) if (l.activeMs() >= MIN_BEST_SESSION_MS && (top == null || l.coinsPerHour() > top.coinsPerHour())) top = l;
			Line line = new Line(a, Totals.of(in), before.isEmpty() ? null : Totals.of(before), top,
					Totals.of(in.subList(0, Math.min(RECENT, in.size()))));
			lines.add(line);
			if (line.enough() && (best == null || line.now().perHour() > best.now().perHour())) best = line;
		}
		return new Result(w, lines, best);
	}

	/** What each skill's own rate counts. */
	public static String mainLabel(Activity a) {
		return switch (a) {
			case MINING -> "Coal/hr";
			case FISHING -> "Sea creatures/hr";
			case FORAGING -> "Logs/hr";
			case SLAYER -> "Bosses/hr";
			case DUNGEONS -> "Runs/hr";
			case DIANA -> "Burrows/hr";
		};
	}

	/** The skill's own count from a saved session record. */
	public static long mainOf(SessionSummary s) {
		return switch (s.activity()) {
			case MINING -> s.units()[dev.tige.coaltracker.data.MaterialRegistry.byKey("COAL").index];
			case FISHING -> s.fishing("seaCreatures");
			case FORAGING -> s.foraging("blocks");
			case SLAYER -> s.slayer("bosses");
			case DUNGEONS -> s.dungeons("finished");
			case DIANA -> s.diana("burrows");
		};
	}

	public static Lite lite(SessionSummary s) {
		return new Lite(s.id(), s.activity(), s.startedAt(), s.activeMs(), s.coins(), mainOf(s));
	}
}
