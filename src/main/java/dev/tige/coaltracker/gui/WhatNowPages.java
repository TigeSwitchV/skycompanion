package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.MineNow;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.analytics.WhatNow;
import dev.tige.coaltracker.analytics.WhatNow.Job;
import dev.tige.coaltracker.analytics.WhatNow.JobKind;
import dev.tige.coaltracker.analytics.WhatNow.Open;
import dev.tige.coaltracker.analytics.WhatNow.Plan;
import dev.tige.coaltracker.analytics.WhatNow.Skill;
import dev.tige.coaltracker.analytics.WhatNow.Soon;
import dev.tige.coaltracker.buffs.Buffs;
import dev.tige.coaltracker.calendar.EventCalendar;
import dev.tige.coaltracker.calendar.Resets;
import dev.tige.coaltracker.calendar.SbEvent;
import dev.tige.coaltracker.calendar.Schedule;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.dailies.Dailies;
import dev.tige.coaltracker.dailies.DailyBook;
import dev.tige.coaltracker.dailies.DailyText;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.forge.Forge;
import dev.tige.coaltracker.forge.ForgeBook;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.mayor.Terms;
import dev.tige.coaltracker.minions.MinionBook;
import dev.tige.coaltracker.minions.MinionMath;
import dev.tige.coaltracker.minions.Minions;
import dev.tige.coaltracker.pets.KatBook;
import dev.tige.coaltracker.pets.PetUpgrades;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "What should I do now?" (idea G37, 4.0.0-beta.47): the What Now page, its Home card and
 * {@code /skycompanion now}. Collects what the mod already knows (forge slots, minions, dailies, Kat, saved
 * sessions, the calendar) and lets {@link WhatNow} put it in order. Reads only; nothing is opened or fetched.
 */
public final class WhatNowPages {
	private WhatNowPages() {}

	static final List<Integer> BUDGETS = List.of(15, 30, 60, 120, 180, 240);
	/** Empty forge slots and dailies only count for someone who used them this recently. */
	private static final int USED_DAYS = 14, DAILIES_DAYS = 7;
	private static final long DAY_MS = 86_400_000L;

	private static long budgetMs() {
		return Math.max(1, Mod.cfg.whatNowMinutes) * 60_000L;
	}

	/** "15 minutes", "1 hour", "3 hours". */
	static String budgetName(int minutes) {
		return minutes < 60 ? minutes + " minutes" : minutes == 60 ? "1 hour" : TextUtil.fmt(minutes / 60.0) + " hours";
	}

	// ---- what is waiting ----------------------------------------------------------------------------

	static List<Job> jobs(long now) {
		List<Job> out = new ArrayList<>();
		if (Mod.cfg.forgeLedger && !Pages.hiddenSkill(Pages.Group.FORGE)) forgeJobs(out, now);
		minionJob(out, now);
		KatBook.Care care = PetUpgrades.care();
		if (care != null && care.ready(now)) out.add(new Job(JobKind.PET, "Get your pet from Kat", care.label() + (care.estimate ? ", about ready" : ", ready"), Double.NaN, false));
		dailiesJob(out, now);
		return out;
	}

	private static void forgeJobs(List<Job> out, long now) {
		String profile = Forge.profile();
		Map<String, Integer> items = new LinkedHashMap<>();
		int ready = 0, unpriced = 0;
		long since = Long.MAX_VALUE;
		double worth = 0;
		for (ForgeBook.Live l : Forge.BOOK.live(profile)) {
			boolean done = l.ready() || (l.endAt > 0 && l.endAt <= now);
			if (!done) continue;
			ready++;
			items.merge(l.item, 1, Integer::sum);
			since = Math.min(since, l.readyAt > 0 ? l.readyAt : l.endAt);
			double v = l.id == null ? Double.NaN : Forge.prices().value(l.id);
			if (Double.isNaN(v)) unpriced++;
			else worth += v;
		}
		if (ready > 0) {
			StringBuilder d = new StringBuilder();
			for (Map.Entry<String, Integer> e : items.entrySet()) d.append(d.isEmpty() ? "" : ", ").append(e.getValue()).append("x ").append(e.getKey());
			d.append(", ready for ").append(EventCalendar.shortTime(now - since));
			if (unpriced > 0) d.append(unpriced == ready ? ", no price" : ", " + unpriced + " without a price");
			out.add(new Job(JobKind.FORGE, "Collect " + ready + (ready == 1 ? " forge" : " forges"), d.toString(), unpriced == ready ? Double.NaN : worth, false));
		}
		int empty = Forge.BOOK.emptySlots(profile).size();
		List<ForgeBook.Entry> history = Forge.BOOK.history(profile);
		if (empty == 0 || history.isEmpty() || now - history.get(0).collectedAt() > USED_DAYS * DAY_MS) return;
		ForgeBook.Entry last = history.get(0);
		boolean pays = last.priced() && last.profit() > 0;
		out.add(new Job(JobKind.REFILL, "Fill " + empty + " forge slot" + (empty == 1 ? "" : "s"),
				pays ? "profit if you forge " + last.item() + " again" : "last forged: " + last.item(), pays ? empty * last.profit() : Double.NaN, true));
	}

	private static void minionJob(List<Job> out, long now) {
		int full = 0;
		double worth = 0;
		long oldest = Long.MAX_VALUE;
		for (MinionBook.Minion m : Minions.all(Mod.PROFILE.currentId()).values()) {
			MinionMath.Now n = Minions.now(m, now);
			if (n == null || !(n.full() || (n.fillsAt() > 0 && n.fillsAt() <= now))) continue;
			full++;
			worth += n.worth();
			oldest = Math.min(oldest, m.readAt);
		}
		if (full > 0) out.add(new Job(JobKind.MINIONS, "Empty " + full + " full minion" + (full == 1 ? "" : "s"),
				"worked out from your visit " + Pages.ago(oldest, now), worth > 0 ? worth : Double.NaN, true));
	}

	private static void dailiesJob(List<Job> out, long now) {
		if (!Dailies.BOOK.doneWithin(Mod.PROFILE.currentId(), DAILIES_DAYS, now)) return;
		List<String> open = new ArrayList<>();
		for (DailyBook.Status s : DailyBook.open(Dailies.statuses(now))) if (s.daily() != DailyBook.Daily.FORGE) open.add(s.daily().shortLabel);
		if (open.isEmpty()) return;
		out.add(new Job(JobKind.DAILIES, "Do " + open.size() + (open.size() == 1 ? " daily" : " dailies"),
				String.join(", ", open) + ", reset in " + EventCalendar.shortTime(DailyText.nextReset(now) - now), Double.NaN, false));
	}

	// ---- your own rates -----------------------------------------------------------------------------

	/** Every skill's rate and the mining entry behind it, kept until something it reads changes. */
	private record Rates(List<Skill> skills, MineNow.Entry mining) {}

	private static Rates rates = new Rates(List.of(), null);
	private static String ratesKey = "";
	private static long ratesAt = 0;

	private static synchronized Rates rates(long now) {
		Config cfg = Mod.cfg;
		Open diana = diana(now);
		Terms.Fiesta fiesta = Terms.fiesta(now, now);
		String k = Mod.HISTORY.version() + "|" + dev.tige.coaltracker.analytics.OddSessions.stamp() + "|" + Terms.stamp() + "|" + Mod.PRICES.bazaar.fetchedAt() + "|" + Mod.PROFILE.currentId()
				+ "|" + cfg.hiddenSkills + "|" + cfg.mineNowSessions + "|" + cfg.mineNowMinMinutes + "|" + cfg.mineNowByMethod + "|" + cfg.priceMode + "|" + diana + "|" + fiesta;
		if (k.equals(ratesKey) && now - ratesAt < 60_000) return rates;
		List<SessionSummary> mine = Goals.forProfile(Mod.HISTORY.sessions(), Mod.PROFILE.currentId(), Mod.PROFILE.legacyId());
		List<Skill> out = new ArrayList<>();
		MineNow.Entry entry = null;
		for (Activity a : Activity.values()) {
			if (Pages.hiddenSkill(Pages.Group.valueOf(a.name()))) continue;
			if (a == Activity.MINING) {
				WhatNow.Mining m = WhatNow.mining(mine, Mod.PRICES::perUnit, new MineNow.Settings(cfg.mineNowSessions, cfg.mineNowMinMinutes * 60_000L,
						cfg.mineNowByMethod ? MineNow.GroupBy.METHOD : MineNow.GroupBy.MATERIAL), fiesta, MayorRows::fiesta);
				if (m == null) continue;
				entry = m.entry();
				out.add(m.skill());
			} else {
				Skill s = WhatNow.skill(a, mine, a == Activity.DIANA ? diana : Open.YES);
				if (s != null) out.add(s);
			}
		}
		rates = new Rates(List.copyOf(out), entry);
		ratesKey = k;
		ratesAt = now;
		return rates;
	}

	/** Is the Mythological Ritual on this term? */
	private static Open diana(long now) {
		Schedule.Occurrence o = Schedule.next(SbEvent.MYTHOLOGICAL, now, EventCalendar.office());
		if (o == null) return Open.NO;
		return switch (o.sure()) {
			case YES, MAYOR, MINISTER_PERK -> Open.YES;
			case MINISTER, UNKNOWN -> Open.UNKNOWN;
		};
	}

	// ---- while you are on -----------------------------------------------------------------------------

	static List<Soon> soon(long now) {
		List<Soon> out = new ArrayList<>();
		long firstForge = Long.MAX_VALUE;
		int forges = 0;
		if (Mod.cfg.forgeLedger && !Pages.hiddenSkill(Pages.Group.FORGE)) {
			for (ForgeBook.Live l : Forge.BOOK.live(Forge.profile())) {
				if (l.ready() || l.endAt <= now || l.endAt > now + budgetMs()) continue;
				forges++;
				firstForge = Math.min(firstForge, l.endAt);
			}
		}
		if (forges > 0) out.add(new Soon(forges == 1 ? "A forge finishes" : forges + " forges finish, the first", firstForge));
		KatBook.Care care = PetUpgrades.care();
		if (care != null && !care.ready(now) && care.readyAt > 0) out.add(new Soon("Your pet is ready at Kat", care.readyAt));
		boolean dailies = Dailies.BOOK.doneWithin(Mod.PROFILE.currentId(), DAILIES_DAYS, now);
		for (Resets.Reset r : Resets.upcoming(now, Buffs.BOOK.cookieLeft(now)))
			if (r.kind() != Resets.Kind.DAILY || dailies) out.add(new Soon(r.kind().label, r.at()));
		Schedule.Office office = EventCalendar.office();
		for (SbEvent e : SbEvent.values()) {
			if (e.wholeTerm() || !Mod.cfg.eventLeads.containsKey(e.name())) continue; // only events you asked to be reminded of
			for (Schedule.Occurrence o : Schedule.nextN(e, now, office, 2))
				if (o.start() > now) {
					out.add(new Soon(TextUtil.strip(EventCalendar.describe(o, now)) + " starts", o.start()));
					break;
				}
		}
		return out;
	}

	// ---- the plan ----------------------------------------------------------------------------------

	private static Plan plan;
	private static String planKey = "";

	/** Worked out at most every 2 seconds, however many places show it. */
	static synchronized Plan plan(long now) {
		String k = now / 2000 + "|" + Mod.cfg.whatNowMinutes + "|" + Mod.PROFILE.currentId() + "|" + Mod.HISTORY.version();
		if (plan == null || !k.equals(planKey)) {
			plan = WhatNow.plan(jobs(now), rates(now).skills(), soon(now), now, budgetMs());
			planKey = k;
		}
		return plan;
	}

	// ---- text --------------------------------------------------------------------------------------

	private static String coins(Job j) {
		return j.valued() ? (j.estimate() ? "~" : "") + TextUtil.fmt(j.coins()) : "";
	}

	/** "6 min of Coal", "<1 min of Coal", or "" when there is nothing to compare with. */
	static String minutesText(Job j, Skill best) {
		double m = WhatNow.minutes(j, best);
		if (Double.isNaN(m)) return "";
		String what = " of " + shortTitle(best);
		if (m < 1) return "<1 min" + what;
		return m < 120 ? Math.round(m) + " min" + what : TextUtil.fmt(m / 60) + " h" + what;
	}

	/** "Coal" for "Mine Coal", "Fishing" for fishing. */
	private static String shortTitle(Skill s) {
		return s.activity() == Activity.MINING && s.title().startsWith("Mine ") ? s.title().substring(5) : s.activity().label;
	}

	/** "mine Coal" for "Mine Coal". */
	private static String inSentence(Skill s) {
		return Character.toLowerCase(s.title().charAt(0)) + s.title().substring(1);
	}

	static Row.Tile tile(HomeCard c, long now) {
		if (!Mod.HISTORY.loaded()) return HomePages.simple(c, "–", Theme.MUTED, "Reading saved sessions...");
		Plan p = plan(now);
		Skill best = p.best();
		if (!p.first().isEmpty()) {
			Job j = p.first().get(0);
			String next = p.first().size() > 1 ? p.first().size() - 1 + " more" + (best == null ? "" : ", then " + inSentence(best)) : best == null ? "" : "then " + inSentence(best);
			String worth = coins(j);
			return HomePages.simple(c, j.title(), Theme.ACCENT, worth.isEmpty() ? (next.isEmpty() ? j.detail() : next) : next.isEmpty() ? worth : worth + " · " + next);
		}
		if (best == null) return HomePages.simple(c, "–", Theme.MUTED, "Play a skill for 10 minutes to rank it");
		return HomePages.simple(c, best.title(), Theme.ACCENT, TextUtil.fmt(best.perHour()) + "/h, your best skill now");
	}

	private static Runnable open(Pages.Page p) {
		return () -> {
			if (Pages.lastActions != null) Pages.lastActions.openPage(p);
		};
	}

	private static Pages.Page pageOf(JobKind k) {
		return switch (k) {
			case FORGE -> Pages.Page.FORGE_LEDGER;
			case REFILL -> Pages.Page.WHAT_TO_FORGE;
			case MINIONS -> Pages.Page.MINIONS;
			case PET -> Pages.Page.PETS;
			case DAILIES -> Pages.Page.DAILIES;
		};
	}

	private static void jobRows(List<Row> rows, List<Job> jobs, Skill best, float[] edges, boolean dim) {
		for (Job j : jobs) {
			String worth = coins(j), min = minutesText(j, best);
			rows.add(new Row.Pick(new String[]{(dim ? "§7" : "§f") + j.title(), worth.isEmpty() ? "§7no coin value" : (dim ? "§7" : "§6") + worth,
					min.isEmpty() ? "" : (dim ? "§7" : "") + min}, edges, false, open(pageOf(j.kind()))));
			rows.add(new Row.Note(j.detail(), Theme.MUTED));
		}
	}

	static List<Row> page(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		String budget = budgetName(cfg.whatNowMinutes);
		List<String> names = new ArrayList<>();
		for (int m : BUDGETS) names.add(budgetName(m));
		rows.add(new Row.Dropdown("I have", names, Math.max(0, BUDGETS.indexOf(cfg.whatNowMinutes)), Pages.saving((int i) -> cfg.whatNowMinutes = BUDGETS.get(i))));
		Plan p = plan(now);
		Skill best = p.best();

		// Two cards at most: job names in the big font need half the width at the smallest window.
		List<Row.Card> cards = new ArrayList<>();
		if (!p.first().isEmpty()) cards.add(new Row.Card("First", p.first().get(0).title(), Theme.ACCENT));
		if (best != null) cards.add(new Row.Card((cards.isEmpty() ? "Now, ~" : "Then, ~") + TextUtil.fmt(best.coinsIn(budgetMs())) + " in " + budget, best.title(), cards.isEmpty() ? Theme.ACCENT : Theme.GOOD));
		if (!cards.isEmpty()) {
			rows.add(new Row.Cards(cards));
			rows.add(new Row.Gap());
		}

		float[] jobEdges = {0.64f, 1f};
		rows.add(new Row.Title("Waiting for you"));
		if (p.first().isEmpty()) {
			rows.add(new Row.Note(p.later().isEmpty() ? "Nothing is waiting, as far as the mod has seen." : "Nothing worth a trip right now.", Theme.MUTED));
		} else {
			rows.add(new Row.Table(new String[]{"Job (click to open its page)", "Worth", "Same as"}, jobEdges, true));
			jobRows(rows, p.first(), best, jobEdges, false);
		}
		if (!p.later().isEmpty()) {
			rows.add(new Row.Table(new String[]{"Can wait, under " + Math.round(WhatNow.WORTH_MINUTES) + " min of " + shortTitle(best), "Worth", "Same as"}, jobEdges, true));
			jobRows(rows, p.later(), best, jobEdges, true);
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Your best skill right now"));
		skillRows(rows, p, now, budget);
		goalRow(rows, budget);

		if (!p.soon().isEmpty()) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title("In the next " + budget));
			for (Soon s : p.soon()) rows.add(new Row.KeyValue(s.text(), "§7in §f" + EventCalendar.shortTime(s.at() - now) + " §8" + EventCalendar.localTime(s.at(), now)));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Note("The mod only knows jobs it has seen: forge slots from the tab list, minions you opened, a pet you gave Kat. Dailies count if you did one this week. ~ means worked out, not read.", Theme.MUTED));
		return rows;
	}

	private static void skillRows(List<Row> rows, Plan p, long now, String budget) {
		if (!Mod.HISTORY.loaded()) {
			rows.add(new Row.Note("Reading saved sessions...", Theme.MUTED));
			return;
		}
		if (p.skills().isEmpty()) {
			rows.add(new Row.Note("Play a skill for 10 minutes and it is ranked here.", Theme.MUTED));
			return;
		}
		boolean hour = Mod.cfg.whatNowMinutes == 60; // then "in 1 hour" and "per hour" are the same number
		float[] edges = hour ? new float[]{0.56f, 0.76f, 1f} : new float[]{0.50f, 0.66f, 0.82f, 1f};
		rows.add(new Row.Table(hour ? new String[]{"Skill", "Per hour", "Sessions", "Last"} : new String[]{"Skill", "In " + budget, "Per hour", "Sessions", "Last"}, edges, true));
		for (Skill s : p.skills()) {
			boolean off = s.open() != Open.YES;
			String c = off ? "§7" : "";
			String name = (off ? "§7" : "§f") + s.title() + (s.sessions() < 3 ? " §7*" : ""), in = (off ? "§7" : "§a") + TextUtil.fmt(s.coinsIn(budgetMs()));
			String last = "§7" + Pages.ago(s.lastAt(), now);
			Row.Pick row = new Row.Pick(hour ? new String[]{name, in, c + s.sessions(), last} : new String[]{name, in, c + TextUtil.fmt(s.perHour()), c + s.sessions(), last}, edges, false, open(s.activity() == Activity.MINING ? Pages.Page.MINE_NOW : Pages.analyticsOf(s.activity())));
			MineNow.Entry e = rates.mining();
			rows.add(s.activity() == Activity.MINING && e != null ? row.from(Sources.mineNow(e)) : row);
		}
		boolean few = false;
		for (Skill s : p.skills()) few |= s.sessions() < 3;
		for (Skill s : p.skills()) if (!s.note().isEmpty()) rows.add(new Row.Note(s.title() + ": " + s.note() + ".", Theme.MUTED));
		if (few) rows.add(new Row.Note("* fewer than 3 sessions: one lucky or bad session moves this a lot.", Theme.MUTED));
		rows.add(new Row.Note("From your own last sessions, after costs. Mining is at today's prices, like What to Mine; the other skills keep the prices of the day you played.", Theme.MUTED));
	}

	/** What the time brings for the pinned goal, at the rate the Goals page uses. */
	private static void goalRow(List<Row> rows, String budget) {
		Goal g = Goals.pinned(Mod.cfg.goals);
		if (g == null || g.isSkill()) return;
		var gp = Goals.progress(g, Goals.live());
		if (!gp.known() || gp.done() || gp.perHour() <= 0) return;
		double gain = Math.min(gp.remaining(), gp.perHour() * budgetMs() / 3_600_000.0);
		rows.add(new Row.KeyValue("Pinned goal: " + Goals.title(g), "§a+" + TextUtil.fmt(gain) + " §7in " + budget + ", " + Goals.eta(g, gp) + " left"));
	}

	/** Chat lines for /skycompanion now. */
	public static List<String> lines() {
		long now = System.currentTimeMillis();
		List<String> out = new ArrayList<>();
		if (!Mod.HISTORY.loaded()) {
			out.add("§7[SkyCompanion] Still reading your saved sessions. Try again in a moment.");
			return out;
		}
		Plan p = plan(now);
		Skill best = p.best();
		out.add("§6[SkyCompanion] §fWhat should I do now?");
		int i = 0;
		for (Job j : p.first()) {
			String worth = coins(j), min = minutesText(j, best);
			out.add(" §e" + ++i + ". §f" + j.title() + (worth.isEmpty() ? "" : " §6" + worth + (min.isEmpty() ? "" : " §7(" + min + ")")) + " §7" + j.detail());
		}
		if (best != null) out.add(" §e" + ++i + ". §f" + best.title() + " §a" + TextUtil.fmt(best.perHour()) + "/h" + (best.note().isEmpty() ? "" : " §7" + best.note()));
		if (i == 0) out.add(" §7Nothing is waiting, and no skill has 10 minutes saved yet.");
		out.add("§7More: /skycompanion > Now > What Now");
		return out;
	}
}
