package dev.tige.coaltracker.goals;

import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.storage.CollectionStore;
import dev.tige.coaltracker.tracking.Stats;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Progress and time-to-goal maths. Reads the shared totals and the saved sessions; keeps no
 * numbers of its own.
 *
 * <p>Time left (2.11.0, Tige's choice of 2026-11-16) uses the average rate over the last
 * {@link #RATE_SESSIONS} sessions that collected that goal's item (the live session counts as one),
 * per hour of active mining. A rough calendar date is added from how many hours a day the player
 * mined over the last {@link #DAY_WINDOW_DAYS} days.
 */
public final class Goals {
	private Goals() {}

	public static final int RATE_SESSIONS = 10;
	/** Sessions with less mining time than this are too short to say anything about the rate. */
	public static final long MIN_SESSION_MS = 60_000;
	public static final int DAY_WINDOW_DAYS = 14;
	private static final long DAY_MS = 86_400_000L, HOUR_MS = 3_600_000L;

	/** Everything the maths needs. History is newest first and may include the live session's saved file. */
	public record Context(Stats session, Stats lifetime, List<SessionSummary> history, String liveId, String liveUuid,
			long liveStartedAt, Map<String, CollectionTotals.Reading> readings, String player, long now,
			dev.tige.coaltracker.data.MiningMethod liveMethod, dev.tige.coaltracker.collections.CollectionCounter counter) {
		public Context(Stats session, Stats lifetime, List<SessionSummary> history, String liveId, String liveUuid,
				long liveStartedAt, Map<String, CollectionTotals.Reading> readings, String player, long now,
				dev.tige.coaltracker.data.MiningMethod liveMethod) {
			this(session, lifetime, history, liveId, liveUuid, liveStartedAt, readings, player, now, liveMethod, null);
		}

		/** Without a live method given, it is worked out from the live session's drops. */
		public Context(Stats session, Stats lifetime, List<SessionSummary> history, String liveId, String liveUuid,
				long liveStartedAt, Map<String, CollectionTotals.Reading> readings, String player, long now) {
			this(session, lifetime, history, liveId, liveUuid, liveStartedAt, readings, player, now,
					dev.tige.coaltracker.data.MiningMethod.classify(session.coinsByMaterial, session.units));
		}

		/** Only the live numbers: no saved sessions and no collection readings. */
		public static Context of(Stats session, Stats lifetime) {
			return new Context(session, lifetime, List.of(), null, null, 0, Map.of(), null, System.currentTimeMillis());
		}
	}

	/** The rate used for time left: amount per active hour over {@code sessions} sessions. */
	public record Rate(double perHour, int sessions, dev.tige.coaltracker.data.MiningMethod method, double perDay, int days) {
		public Rate(double perHour, int sessions) {
			this(perHour, sessions, null);
		}

		public Rate(double perHour, int sessions, dev.tige.coaltracker.data.MiningMethod method) {
			this(perHour, sessions, method, 0, 0);
		}

		/** True for a rate from the pickup counter (per day of collecting), not from mining sessions. */
		public boolean byDays() {
			return days > 0;
		}
	}

	/**
	 * Where a goal stands. {@code known} is false for a collection goal whose collection menu has not been
	 * read yet (have is then 0). {@code etaMs} is active mining time left, -1 without a rate.
	 * {@code dateMs} is the rough calendar date it would be reached, -1 when there is none.
	 */
	public record Progress(boolean known, double have, double fraction, double remaining, Rate rate, long etaMs,
			double hoursPerDay, long dateMs, boolean approx) {
		public Progress(boolean known, double have, double fraction, double remaining, Rate rate, long etaMs, double hoursPerDay, long dateMs) {
			this(known, have, fraction, remaining, rate, etaMs, hoursPerDay, dateMs, false);
		}

		public boolean done() { return known && remaining <= 0; }
		public double perHour() { return rate.perHour(); }
	}

	public static String label(Goal g) {
		if (Goal.COINS.equals(g.what)) return g.note == null || g.note.isBlank() ? "Coins" : "Coins for " + g.note;
		if (g.isSkill()) {
			var sk = skillOf(g);
			if (sk == null) return g.skillKey();
			int level = levelGoal(g);
			return level > 0 ? sk.label + " " + level : sk.label + " XP";
		}
		if (g.isColeweight()) return "Coleweight";
		if (g.isCollection()) return collectionName(g.collectionId()) + " collection";
		Material m = MaterialRegistry.byKey(g.what);
		return m == null ? g.what : m.label;
	}

	/** The goal with its amount, as shown in lists: "1B Coal", "Farming 55", "600M Mining XP". */
	public static String title(Goal g) {
		if (g.isSkill() && levelGoal(g) > 0) return label(g);
		return dev.tige.coaltracker.core.TextUtil.fmt(g.target) + " " + label(g);
	}

	/** Shorter title for the HUD: a collection goal leaves out the word "collection". */
	public static String hudTitle(Goal g) {
		if (g.isCollection()) return dev.tige.coaltracker.core.TextUtil.fmt(g.target) + " " + collectionName(g.collectionId());
		return title(g);
	}

	/** What to do so a goal whose total is not known yet gets one. */
	public static String unknownHint(Goal g) {
		if (g.isColeweight()) return "run /skycompanion cw sync";
		if (g.isSkill()) return "open /skills once";
		if (g.isCollection()) return "open /collection → " + collectionName(g.collectionId()) + " once";
		return "no rate yet";
	}

	// ---- skill goals (3.29.0, idea A11) -------------------------------------------------------------

	/** The profile whose skill readings are used (set by the game; null in tests). */
	public static java.util.function.Supplier<String> skillProfile = () -> null;

	public static dev.tige.coaltracker.skills.SkillTable.Skill skillOf(Goal g) {
		return dev.tige.coaltracker.skills.SkillTable.byKey(g.skillKey());
	}

	/** The level a skill goal's target is exactly the total XP of, or 0 for a plain XP target. */
	public static int levelGoal(Goal g) {
		var sk = skillOf(g);
		if (sk == null) return 0;
		for (int l = 1; l <= sk.maxLevel(); l++) if (Math.abs(sk.xpFor(l) - g.target) < 0.5) return l;
		return 0;
	}

	/**
	 * A skill goal: total XP from the last Skills menu read; the date from the XP gained per day between
	 * menu reads. There is no hourly rate (skill XP is not tracked live).
	 */
	static Progress skillProgress(Goal g, Context c) {
		var sk = skillOf(g);
		var book = dev.tige.coaltracker.skills.Skills.BOOK;
		String profile = skillProfile.get();
		var last = sk == null ? null : book.latest(profile, sk);
		if (last == null) return new Progress(false, 0, 0, g.target, new Rate(0, 0), -1, 0, -1, false);
		double have = last.xp();
		double remaining = Math.max(0, g.target - have);
		var r = book.rate(profile, sk, c.now());
		double perDay = r == null ? 0 : r.perDay();
		int days = r == null ? 0 : Math.max(1, (int) Math.round(r.days()));
		long date = remaining <= 0 || perDay <= 0 ? -1 : Math.max(c.now(), last.at() + (long) (remaining / perDay * DAY_MS));
		double fraction = g.target <= 0 ? 1 : Math.min(1, have / g.target);
		return new Progress(true, have, fraction, remaining, new Rate(0, 0, null, perDay, days), -1, 0, date, !last.exact());
	}

	/** "Level 50, 3.98M into 51 (needs 4.3M)" or "Maxed at 60" for a skill goal, or "". */
	public static String skillText(Goal g, Progress p) {
		var sk = skillOf(g);
		if (sk == null || !p.known()) return "";
		int lv = sk.levelAt(p.have());
		if (lv >= sk.maxLevel()) return "Level " + lv + " (top of the XP table), " + dev.tige.coaltracker.core.TextUtil.fmt(p.have()) + " XP in total";
		return "Level " + lv + ", " + dev.tige.coaltracker.core.TextUtil.fmt(p.have() - sk.xpFor(lv)) + " / "
				+ dev.tige.coaltracker.core.TextUtil.fmt(sk.step(lv + 1)) + " XP into " + (lv + 1);
	}

	/** "Coal", "Wheat", "Gemstone"... from the collection id (Hypixel's name, else the tracked material's). */
	public static String collectionName(String id) {
		var e = dev.tige.coaltracker.collections.CollectionCatalog.byId(id);
		if (e != null) return e.name();
		if (CollectionStore.GEMSTONE.equals(id)) return "Gemstone";
		List<Material> mats = CollectionStore.materialsFor(id);
		return mats.isEmpty() ? id : mats.get(0).label;
	}

	/** The Hypixel collection a tracked material feeds (its 1-unit item id; every gemstone feeds Gemstone). */
	public static String collectionIdFor(Material m) {
		for (Material g : CollectionStore.materialsFor(CollectionStore.GEMSTONE)) if (g == m) return CollectionStore.GEMSTONE;
		for (dev.tige.coaltracker.data.ItemForm f : m.forms) if (f.units() == 1) return f.id();
		return null;
	}

	/** What a goal counts in one period's totals. */
	static double amount(Goal g, Stats st) {
		if (Goal.COINS.equals(g.what)) return st.coins;
		if (g.isSkill()) return 0;
		if (g.isColeweight()) return dev.tige.coaltracker.coleweight.CwLive.session(st.units);
		if (g.isCollection()) return CollectionTotals.sum(CollectionStore.materialsFor(g.collectionId()), st.units);
		Material m = MaterialRegistry.byKey(g.what);
		return m == null ? 0 : st.units[m.index];
	}

	static double amount(Goal g, SessionSummary s) {
		if (Goal.COINS.equals(g.what)) return s.coins();
		if (g.isSkill()) return 0;
		if (g.isColeweight()) return dev.tige.coaltracker.coleweight.CwLive.session(s);
		if (g.isCollection()) return CollectionTotals.sum(CollectionStore.materialsFor(g.collectionId()), s.units());
		Material m = MaterialRegistry.byKey(g.what);
		return m == null ? 0 : s.units()[m.index];
	}

	private static boolean isLive(SessionSummary s, Context c) {
		String uuid = CollectionTotals.uuid(s);
		return (c.liveUuid() != null && c.liveUuid().equals(uuid)) || (c.liveId() != null && c.liveId().equals(s.id()));
	}

	/** Average per active hour over the last sessions that collected this goal's item, the live one first. */
	public static Rate rate(Goal g, Context c) {
		dev.tige.coaltracker.data.MiningMethod m = methodFor(g, c);
		if (m != null) {
			Rate r = rate(g, c, m);
			if (r.sessions() > 0) return r;
		}
		return rate(g, c, null);
	}

	/**
	 * The mining method whose sessions a goal's rate averages (Tige, 2026-11-20), or null for every
	 * session: an item or collection goal uses its item's method (Hard Stone is Coal); coins and
	 * Coleweight use the live session's method when it has a single one.
	 */
	public static dev.tige.coaltracker.data.MiningMethod methodFor(Goal g, Context c) {
		if (Goal.COINS.equals(g.what) || g.isColeweight()) {
			dev.tige.coaltracker.data.MiningMethod m = c.liveMethod();
			return m != null && m.isGroup() ? m : null;
		}
		if (g.isSkill()) return null;
		if (g.isCollection()) {
			List<Material> mats = CollectionStore.materialsFor(g.collectionId());
			return mats.isEmpty() ? null : dev.tige.coaltracker.data.MiningMethod.ofMaterial(mats.get(0).key);
		}
		return dev.tige.coaltracker.data.MiningMethod.ofMaterial(g.what);
	}

	/** Average over the last sessions of this method (null = any) that collected the goal's item. */
	static Rate rate(Goal g, Context c, dev.tige.coaltracker.data.MiningMethod method) {
		return rate(g, c, method, s -> true, true);
	}

	/** The same average over only the saved sessions {@code keep} takes; {@code keepLive}: the running one counts too. */
	private static Rate rate(Goal g, Context c, dev.tige.coaltracker.data.MiningMethod method, java.util.function.Predicate<SessionSummary> keep, boolean keepLive) {
		double total = 0;
		long ms = 0;
		int n = 0;
		double live = keepLive ? amount(g, c.session()) : 0;
		if (c.session().activeMs >= MIN_SESSION_MS && live > 0 && (method == null || method == c.liveMethod())) {
			total += live;
			ms += c.session().activeMs;
			n++;
		}
		for (SessionSummary s : c.history()) {
			if (n >= RATE_SESSIONS) break;
			if (isLive(s, c) || s.activeMs() < MIN_SESSION_MS) continue;
			if (method != null && s.method() != method) continue;
			double a = amount(g, s);
			if (a <= 0 || !keep.test(s)) continue;
			total += a;
			ms += s.activeMs();
			n++;
		}
		return new Rate(ms <= 0 ? 0 : total / (ms / (double) HOUR_MS), n, method);
	}

	/**
	 * Hours of mining per calendar day over the last {@link #DAY_WINDOW_DAYS} days. When the history is
	 * younger than that, only the days since the first saved session count (at least one day).
	 */
	public static double hoursPerDay(Context c) {
		long from = c.now() - DAY_WINDOW_DAYS * DAY_MS;
		long first = c.session().activeMs > 0 && c.liveStartedAt() > 0 ? c.liveStartedAt() : Long.MAX_VALUE;
		long ms = c.session().activeMs;
		for (SessionSummary s : c.history()) {
			if (isLive(s, c)) continue;
			if (s.startedAt() > 0) first = Math.min(first, s.startedAt());
			if (s.startedAt() >= from) ms += s.activeMs();
		}
		if (ms <= 0 || first == Long.MAX_VALUE) return 0;
		double days = Math.max(1, Math.min(DAY_WINDOW_DAYS, (c.now() - first) / (double) DAY_MS));
		return ms / (double) HOUR_MS / days;
	}

	/** Where a goal stands, with the time left at the recent average rate. */
	public static Progress progress(Goal g, Context c) {
		if (g.isSkill()) return skillProgress(g, c);
		boolean known = true;
		double have;
		if (g.isColeweight()) {
			known = dev.tige.coaltracker.coleweight.CwLive.known();
			have = known ? dev.tige.coaltracker.coleweight.CwLive.total() : 0;
		} else if (g.isCollection() && dev.tige.coaltracker.collections.CollectionCounter.counts(g.collectionId())) {
			return countedProgress(g, c);
		} else if (g.isCollection()) {
			String id = g.collectionId();
			Double cur = CollectionTotals.current(c.readings().get(id), c.player(), CollectionStore.materialsFor(id), c.history(),
					c.liveUuid(), c.liveStartedAt(), c.session().units);
			known = cur != null;
			have = known ? cur : 0;
		} else {
			have = amount(g, g.lifetime ? c.lifetime() : c.session());
		}
		double remaining = Math.max(0, g.target - have);
		Rate rate = rate(g, c);
		long eta = !known ? -1 : remaining <= 0 ? 0 : rate.perHour() <= 0 ? -1 : (long) (remaining / rate.perHour() * HOUR_MS);
		double perDay = hoursPerDay(c);
		long date = eta <= 0 || perDay <= 0 ? -1 : c.now() + (long) (eta / (double) HOUR_MS / perDay * DAY_MS);
		double fraction = g.target <= 0 ? 1 : Math.min(1, have / g.target);
		var reading = g.isCollection() ? c.readings().get(g.collectionId()) : null;
		return new Progress(known, have, fraction, remaining, rate, eta, perDay, date, reading != null && reading.approx());
	}

	/**
	 * A second time left for a mining goal, at the average of only some of its sessions (idea A19: with or without
	 * the Mining Fiesta). The main time never changes. Null when there is nothing to add: the goal is done or not
	 * known, it isn't mined, no such session was saved, or the rate is the main one's anyway (within 2%).
	 */
	public static Progress alternative(Goal g, Context c, Progress main, java.util.function.Predicate<SessionSummary> keep, boolean keepLive) {
		if (g.isSkill() || !main.known() || main.remaining() <= 0 || main.rate().byDays()) return null;
		if (g.isCollection() && dev.tige.coaltracker.collections.CollectionCounter.counts(g.collectionId())) return null;
		dev.tige.coaltracker.data.MiningMethod m = methodFor(g, c);
		if (m == null) return null; // coins over every skill: the Mining Fiesta is only part of that rate
		if (!Goal.COINS.equals(g.what) && !g.isColeweight() && !mined(g)) return null;
		Rate r = rate(g, c, m, keep, keepLive);
		if (r.perHour() <= 0 || (main.perHour() > 0 && Math.abs(r.perHour() / main.perHour() - 1) < 0.02)) return null;
		long eta = (long) (main.remaining() / r.perHour() * HOUR_MS);
		long date = main.hoursPerDay() <= 0 ? -1 : c.now() + (long) (eta / (double) HOUR_MS / main.hoursPerDay() * DAY_MS);
		return new Progress(true, main.have(), main.fraction(), main.remaining(), r, eta, main.hoursPerDay(), date, main.approx());
	}

	/** True when the goal's item is mined (not fished, chopped...). */
	private static boolean mined(Goal g) {
		List<Material> mats = g.isCollection() ? CollectionStore.materialsFor(g.collectionId()) : List.of();
		Material m = g.isCollection() ? (mats.isEmpty() ? null : mats.get(0)) : MaterialRegistry.byKey(g.what);
		return m != null && m.activity == dev.tige.coaltracker.data.Activity.MINING;
	}

	/**
	 * A collection the pickup counter counts (3.16.0): reading plus counted pickups; time left from the
	 * counter's per hour (hours of collecting) and per day averages (calendar date).
	 */
	static Progress countedProgress(Goal g, Context c) {
		String id = g.collectionId();
		var reading = c.readings().get(id);
		var counter = c.counter();
		Double cur = CollectionTotals.counted(reading, c.player(), counter == null ? 0 : counter.units(id));
		boolean known = cur != null;
		double have = known ? cur : 0;
		double remaining = Math.max(0, g.target - have);
		var cr = counter == null ? new dev.tige.coaltracker.collections.CollectionCounter.Rate(0, 0, 0) : counter.rate(id, c.now());
		Rate rate = new Rate(cr.perHour(), 0, null, cr.perDay(), cr.days());
		long eta = !known ? -1 : remaining <= 0 ? 0 : cr.perHour() <= 0 ? -1 : (long) (remaining / cr.perHour() * HOUR_MS);
		long date = !known || remaining <= 0 || cr.perDay() <= 0 ? -1 : c.now() + (long) (remaining / cr.perDay() * DAY_MS);
		double hoursPerDay = cr.perHour() > 0 ? cr.perDay() / cr.perHour() : 0;
		double fraction = g.target <= 0 ? 1 : Math.min(1, have / g.target);
		return new Progress(known, have, fraction, remaining, rate, eta, hoursPerDay, date, reading != null && reading.approx());
	}

	/** "Tier IX, next X at 100k" for a collection goal, or "" (3.16.0). */
	public static String tierText(Goal g, Progress p) {
		if (!g.isCollection() || !p.known()) return "";
		var e = dev.tige.coaltracker.collections.CollectionCatalog.byId(g.collectionId());
		if (e == null || e.tiers().length == 0) return "";
		int tier = e.tierAt(p.have());
		long next = e.nextTier(p.have());
		return "Tier " + dev.tige.coaltracker.collections.CollectionCatalog.roman(tier)
				+ (next < 0 ? " (maxed)" : ", next " + dev.tige.coaltracker.collections.CollectionCatalog.roman(tier + 1) + " at " + dev.tige.coaltracker.core.TextUtil.fmt(next));
	}

	/** Shown with an approximate total: the overview menu only gives a rounded share. */
	public static final String APPROX_HINT = "about: open its own collection menu for the exact number";

	/** Progress from the live numbers only (no saved sessions). */
	public static Progress progress(Goal g, Stats session, Stats lifetime) {
		return progress(g, Context.of(session, lifetime));
	}

	/** "41h 12m of mining" style time left, or a short reason there is none. */
	public static String eta(Progress p) {
		return eta(null, p);
	}

	/** Time left text; the "not known yet" hint depends on the goal kind. */
	public static String eta(Goal g, Progress p) {
		if (!p.known()) return g == null ? "open its collection menu once" : g.isCollection() ? "open its collection menu once" : unknownHint(g);
		if (p.done()) return "done";
		if (g != null && g.isSkill()) return p.dateMs() > 0 ? days(p.dateMs() - System.currentTimeMillis()) : "no rate yet";
		if (p.etaMs() < 0) return p.dateMs() > 0 ? "no hourly rate yet" : "no rate yet";
		return hours(p.etaMs());
	}

	/** "about 12 days", "under a day". */
	public static String days(long ms) {
		long d = Math.round(ms / (double) DAY_MS);
		if (d < 1) return "under a day";
		return String.format(Locale.ROOT, "about %,d day%s", d, d == 1 ? "" : "s");
	}

	/** "41h 12m", "12m", "1,240h". */
	public static String hours(long ms) {
		long totalMin = Math.max(1, Math.round(ms / 60_000.0));
		long h = totalMin / 60, m = totalMin % 60;
		if (h == 0) return m + "m";
		if (h >= 100) return String.format(Locale.ROOT, "%,dh", h);
		return h + "h " + m + "m";
	}

	/** "~Dec 3" (or "~Dec 3 2027" when not this year), "over a year", or "" when there is no date. */
	public static String date(Progress p, long now) {
		if (p.dateMs() < 0) return "";
		if (p.dateMs() - now > 365 * DAY_MS) return "over a year";
		ZoneId zone = ZoneId.systemDefault();
		var d = Instant.ofEpochMilli(p.dateMs()).atZone(zone).toLocalDate();
		var today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
		if (d.equals(today)) return "today";
		String pattern = d.getYear() == today.getYear() ? "MMM d" : "MMM d yyyy";
		return "~" + d.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
	}

	/** "1.2M/hr over 10 sessions" or "" without a rate. */
	public static String rateText(Progress p) {
		if (p.rate().byDays()) {
			if (p.perHour() <= 0 && p.rate().perDay() <= 0) return "";
			String fmtH = p.perHour() > 0 ? dev.tige.coaltracker.core.TextUtil.fmt(p.perHour()) + "/hr, " : "";
			return fmtH + dev.tige.coaltracker.core.TextUtil.fmt(p.rate().perDay()) + "/day over " + p.rate().days() + (p.rate().days() == 1 ? " day" : " days");
		}
		if (p.perHour() <= 0) return "";
		var m = p.rate().method();
		return dev.tige.coaltracker.core.TextUtil.fmt(p.perHour()) + "/hr over " + p.rate().sessions() + (m == null ? "" : " " + m.label)
				+ (p.rate().sessions() == 1 ? " session" : " sessions");
	}

	/** Goals that have just been met; each is marked so it is reported once. */
	public static List<Goal> newlyReached(List<Goal> goals, Context c) {
		List<Goal> out = new ArrayList<>();
		for (Goal g : goals) {
			Progress p = progress(g, c);
			if (!p.known()) continue;
			boolean done = p.done();
			if (done && !g.reached) {
				g.reached = true;
				out.add(g);
			} else if (!done && g.reached && !g.lifetime) {
				g.reached = false; // a new session started: the session goal can be met again
			}
		}
		return out;
	}

	public static List<Goal> newlyReached(List<Goal> goals, Stats session, Stats lifetime) {
		return newlyReached(goals, Context.of(session, lifetime));
	}

	/**
	 * Recap lines for the goals a session moved (pinned first, at most {@code max}): what the session
	 * added and, for totals and lifetime goals, where the goal stands now. A session-only goal shows
	 * the share of it that session reached.
	 */
	public static List<dev.tige.coaltracker.analytics.Recap.GoalLine> recapLines(List<Goal> goals, SessionSummary s, Context c, int max) {
		List<Goal> order = new ArrayList<>();
		for (Goal g : goals) if (g.pinned) order.add(g);
		for (Goal g : goals) if (!g.pinned) order.add(g);
		List<dev.tige.coaltracker.analytics.Recap.GoalLine> out = new ArrayList<>();
		for (Goal g : order) {
			if (out.size() >= max) break;
			double gained = amount(g, s);
			if (gained <= 0 || g.target <= 0) continue;
			Double fraction;
			if (!g.isTotal() && !g.lifetime) fraction = Math.min(1, gained / g.target);
			else {
				Progress p = progress(g, c);
				fraction = p.known() ? p.fraction() : null;
			}
			out.add(new dev.tige.coaltracker.analytics.Recap.GoalLine(label(g) + (g.isTotal() ? "" : g.lifetime ? " (lifetime)" : " (session)"),
					g.target, gained, fraction));
		}
		return out;
	}

	/**
	 * Goal indexes soonest first (3.29.0, idea A11): goals with a date by date, then goals with only
	 * hours left by hours, then goals with no time yet (unknown total or no rate), then reached goals.
	 * Ties keep the order the goals were added.
	 */
	public static List<Integer> soonestFirst(List<Goal> goals, List<Progress> progress) {
		List<Integer> idx = new ArrayList<>();
		for (int i = 0; i < goals.size(); i++) idx.add(i);
		idx.sort(java.util.Comparator.<Integer>comparingInt(i -> bucket(progress.get(i))).thenComparingLong(i -> sortKey(progress.get(i))));
		return idx;
	}

	private static int bucket(Progress p) {
		if (p.done()) return 3;
		if (!p.known()) return 2;
		if (p.dateMs() > 0) return 0;
		if (p.etaMs() > 0) return 1;
		return 2;
	}

	private static long sortKey(Progress p) {
		return switch (bucket(p)) {
			case 0 -> p.dateMs();
			case 1 -> p.etaMs();
			default -> 0;
		};
	}

	/** The pinned goal, or null. */
	public static Goal pinned(List<Goal> goals) {
		for (Goal g : goals) if (g.pinned) return g;
		return null;
	}

	/** Pins one goal (unpins the rest), or unpins it if it was the pinned one. */
	public static void togglePin(List<Goal> goals, Goal g) {
		boolean was = g.pinned;
		for (Goal o : goals) o.pinned = false;
		g.pinned = !was;
	}

	/** The context from the game's live state: tracker totals, saved sessions and collection readings. */
	public static Context live() {
		var s = Mod.sessions;
		CollectionStore cs = Mod.collections;
		return new Context(Mod.TRACKER.session, Mod.lifetimeView(), forProfile(Mod.HISTORY.sessions(), Mod.PROFILE.currentId(), Mod.PROFILE.legacyId()),
				s == null ? null : s.id(), s == null ? null : s.uuid(), s == null ? 0 : s.startedAt(),
				cs == null ? Map.of() : cs.readings(), cs == null ? null : cs.player(), System.currentTimeMillis(),
				s == null ? dev.tige.coaltracker.data.MiningMethod.classify(Mod.TRACKER.session.coinsByMaterial, Mod.TRACKER.session.units) : s.method(),
				cs == null ? null : cs.counter);
	}

	/**
	 * Saved sessions of one profile, for time-left averages (2.21.0). Sessions saved before profiles were
	 * tracked count as the legacy profile's. With no profile known, all sessions are used.
	 */
	public static List<SessionSummary> forProfile(List<SessionSummary> all, String profileId, String legacyId) {
		if (profileId == null) return dev.tige.coaltracker.analytics.OddSessions.counted(all);
		List<SessionSummary> out = new ArrayList<>();
		for (SessionSummary s : all) {
			if (dev.tige.coaltracker.analytics.OddSessions.left(s.id())) continue; // idea DS3
			if (profileId.equals(dev.tige.coaltracker.profile.ProfileInfo.idOf(s.raw(), legacyId))) out.add(s);
		}
		return out;
	}
}
