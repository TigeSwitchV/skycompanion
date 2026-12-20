package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.ProfitScope;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.List;

import static dev.tige.coaltracker.gui.MiningHistoryPages.eventRows;
import static dev.tige.coaltracker.gui.MiningPages.coinShare;
import static dev.tige.coaltracker.gui.Pages.*;

/**
 * The skill-aware parts of the Profit Tracker and Collection pages (3.77.0, Tige's request of 2026-12-06):
 * which numbers the sidebar skill and the Session / Lifetime switch pick, the per-skill split under All,
 * and the skill chip in the page heading.
 */
public final class ProfitPages {
	private ProfitPages() {}

	/** The activity of a skill section; null for All skills or a section that is not a skill. */
	public static Activity activityOf(Group g) {
		return g == null ? null : g.activity;
	}

	/** The colour that stands for a skill: its chip in the page heading and its slice under All. */
	public static int skillColor(Activity a) {
		return SkillColors.of(a, Mod.cfg == null || Mod.cfg.skillColors, Theme.ACCENT);
	}

	/** A skill's colour for text (V33): Hypixel's colour lightened when it would be hard to read. */
	public static int skillTextColor(Activity a) {
		return SkillColors.textOf(a, Mod.cfg == null || Mod.cfg.skillColors, Theme.ACCENT);
	}

	/** Local midnight today, where "today" starts under All skills (Tige's choice of 2026-12-06). */
	static long midnight(long now, java.time.ZoneId zone) {
		return java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();
	}

	static boolean sessionRunning() {
		return (Mod.sessions == null || Mod.sessions.startedAt() > 0) && !Mod.TRACKER.stopped;
	}

	/** What the Profit Tracker and Collection pages count right now. */
	static ProfitScope.Result scope() {
		Activity skill = activityOf(skillFilter());
		dev.tige.coaltracker.data.MiningMethod mm = miningMethod();
		if (mm != null) {
			boolean started = Mod.sessions == null || Mod.sessions.startedAt() > 0;
			boolean runMining = (Mod.sessions == null ? Mod.TRACKER.activity : Mod.sessions.activity()) == Activity.MINING;
			dev.tige.coaltracker.data.MiningMethod runMethod = Mod.sessions == null ? null : Mod.sessions.method();
			String runId = Mod.sessions == null ? null : Mod.sessions.id();
			return Mod.cfg.showLifetime
					? ProfitScope.methodLifetime(mm, Mod.TRACKER.session, runMethod, runMining, started, Mod.HISTORY.sessions(), runId)
					: ProfitScope.methodSession(mm, Mod.TRACKER.session, runMethod, runMining, started, Mod.HISTORY.sessions(), runId);
		}
		if (Mod.cfg.showLifetime) {
			return skill == null ? ProfitScope.lifetime(Mod.lifetimeView(), Mod.TRACKER.activityLifetime)
					: ProfitScope.skillLifetime(skill, Mod.lifetimeView(), Mod.TRACKER.activityLifetime);
		}
		boolean started = Mod.sessions == null || Mod.sessions.startedAt() > 0; // no session manager = tests and the title screen
		Activity runAct = Mod.sessions == null ? Mod.TRACKER.activity : Mod.sessions.activity();
		String runId = Mod.sessions == null ? null : Mod.sessions.id();
		if (skill == null) {
			long now = System.currentTimeMillis();
			return ProfitScope.today(Mod.HISTORY.sessions(), runId, Mod.TRACKER.session, runAct, started, midnight(now, java.time.ZoneId.systemDefault()));
		}
		return ProfitScope.skillSession(skill, Mod.TRACKER.session, runAct, started, Mod.HISTORY.sessions(), runId);
	}

	/**
	 * The mining method the Profit Tracker, Collection and Session History pages show (3.108.0, Tige's request of
	 * 2026-12-06), or null for every mining session. Only applies with Mining picked in the sidebar.
	 */
	static dev.tige.coaltracker.data.MiningMethod miningMethod() {
		return skillFilter() == Group.MINING ? MiningHistoryPages.historyMethod : null;
	}

	/** The "Mining method" drop-down: All mining sessions, or one method. One choice shared by every mining page. */
	static Row.Dropdown methodDropdown() {
		var methods = dev.tige.coaltracker.data.MiningMethod.values();
		List<String> names = new ArrayList<>();
		names.add("All mining sessions");
		for (var m : methods) if (m != dev.tige.coaltracker.data.MiningMethod.UNLABELED) names.add(m.label);
		var h = MiningHistoryPages.historyMethod;
		return new Row.Dropdown("Mining method", names, h == null || h == dev.tige.coaltracker.data.MiningMethod.UNLABELED ? 0 : h.ordinal() + 1,
				i -> MiningHistoryPages.historyMethod = i == 0 ? null : methods[i - 1]);
	}

	/** One line under the heading saying exactly what is counted. */
	static String scopeText(ProfitScope.Result r, long now) {
		Group g = skillFilter();
		dev.tige.coaltracker.data.MiningMethod mm = miningMethod();
		String skill = g == null ? "All skills" : g.title + (mm == null ? "" : ", " + mm.label + " sessions");
		if (mm != null && r.kind() == ProfitScope.Kind.LIFETIME)
			return skill + ", all time: every saved " + mm.label + " session added up, plus the running one if it is " + mm.label + "."
					+ (Mod.HISTORY.loaded() ? "" : " Reading saved sessions...");
		return switch (r.kind()) {
			case RUNNING -> skill + ": the session running now.";
			case LAST -> skill + ": your last session, ended " + ago(r.endedAt(), now) + ". Nothing of this skill is running now.";
			case NONE -> skill + ": no session saved yet. It shows here once you play it.";
			case TODAY -> "All skills today, since midnight: every session started today plus the one running now."
					+ (Mod.HISTORY.loaded() ? "" : " Reading saved sessions...");
			case LIFETIME -> skill + ", all time" + (g == null ? ": every skill added up." : ".")
					+ (Mod.cfg.lifetimeScope == Config.LifetimeScope.PROFILE && (g == null || g == Group.MINING) ? " Mining counts the current profile only." : "");
		};
	}

	/** Under All skills: coins per skill as a pie or bars, then a table with each skill's own rate. */
	static void bySkill(List<Row> rows, ProfitScope.Result r) {
		Stats st = r.stats();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Profit by skill"));
		if (r.bySkill().isEmpty() || st.coins <= 0 && st.activeMs <= 0) {
			rows.add(new Row.Note("Nothing tracked yet" + (r.kind() == ProfitScope.Kind.TODAY ? " today." : "."), Theme.MUTED));
			return;
		}
		rows.add(chartSwitch());
		boolean pie = Mod.cfg.chartStyle == Config.ChartStyle.PIE;
		List<Row.Slice> slices = new ArrayList<>();
		for (var e : r.bySkill().entrySet()) {
			double c = e.getValue().coins;
			if (c <= 0) continue;
			double share = st.coins > 0 ? Math.min(1, c / st.coins) : 0;
			String label = e.getKey().label;
			if (pie) slices.add(new Row.Slice(label, coinShare(st, c), share, skillColor(e.getKey())));
			else rows.add(new Row.Bar(label, coinShare(st, c), new double[]{share}, new int[]{skillColor(e.getKey())}));
		}
		if (pie && !slices.isEmpty()) rows.add(new Row.Pie(slices));
		float[] cols = {0.26f, 0.46f, 0.66f, 0.84f, 1f};
		rows.add(new Row.Table(new String[]{"Skill", "Time", "Coins", "Coins/hr", "Profit"}, cols, true));
		for (var e : r.bySkill().entrySet()) {
			Stats s = e.getValue();
			if (s.coins <= 0 && s.activeMs <= 0) continue;
			rows.add(new Row.Table(new String[]{e.getKey().label, TextUtil.time(s.activeMs), "§6" + TextUtil.fmt(s.coins), "§6" + TextUtil.fmt(s.perHour(s.coins)),
					(s.profit() < 0 ? "§c-" : "§a") + TextUtil.fmt(Math.abs(s.profit()))}, cols, false)
					.from(Sources.coins(s, e.getKey().label + ", same period as above.", true, false)));
		}
		rows.add(new Row.Note("Each skill's coins per hour uses only its own time. Pick a skill at the top of the sidebar to see what it earned item by item. Hold Shift over a number to see where it comes from.", Theme.MUTED));
	}

	/** Things only one skill has, below its items. */
	static void skillExtras(List<Row> rows, Group skill, boolean running) {
		// Bazaar-to-sack guard (AC5): what this session left out because it was bought, not collected.
		long since = running && Mod.sessions != null ? Mod.sessions.startedAt() : 0;
		java.util.Map<String, Long> claimed = since > 0 ? Mod.BAZAAR_CLAIMS.skippedSince(since) : java.util.Map.of();
		if (!claimed.isEmpty()) {
			rows.add(new Row.Gap());
			rows.add(new Row.Note("Not counted this session: " + dev.tige.coaltracker.tracking.BazaarClaims.describe(claimed)
					+ ", claimed from Bazaar orders into your sacks. Bought items are not collected.", Theme.MUTED));
		}
		switch (skill) {
			case MINING -> {
				if (running && Mod.sessions != null && Mod.miningSession())
					eventRows(rows, dev.tige.coaltracker.events.MiningEvents.LOG.between(Mod.sessions.startedAt(), System.currentTimeMillis()), "Buffs and events this session");
				long unresolved = running ? Mod.TRACKER.unresolvedStashItems() : 0;
				if (unresolved > 0) {
					rows.add(new Row.Gap());
					rows.add(new Row.Note(TextUtil.fmt(unresolved) + " items went to your material stash and are not counted yet. Open /viewstash material to count them.", Theme.ACCENT));
				}
			}
			case SLAYER -> rows.add(new Row.Note("Profit per boss, the RNG meter and slayer levels are on Analytics.", Theme.MUTED));
			case DUNGEONS -> rows.add(new Row.Note("Chest costs and profit per run and floor are on Dungeon Runs and Analytics.", Theme.MUTED));
			case DIANA -> rows.add(new Row.Note("Burrows, mythological creatures and profit per burrow are on Analytics.", Theme.MUTED));
			case FISHING -> rows.add(new Row.Note("Sea creatures, trophy fish and luck are on Analytics, Trophy Fish and Fishing Luck.", Theme.MUTED));
			case FORAGING -> rows.add(new Row.Note("Logs and trees per hour are on Analytics.", Theme.MUTED));
			default -> {}
		}
	}

	/** The expense buttons; they always go on the session running now. */
	static void expenseRows(List<Row> rows) {
		if (!sessionRunning()) return;
		rows.add(new Row.Gap());
		String act = (Mod.sessions == null ? Mod.TRACKER.activity : Mod.sessions.activity()).label.toLowerCase(java.util.Locale.ROOT);
		rows.add(new Row.Title("Expenses, " + act + " session running now"));
		rows.add(new Row.Buttons(List.of(
				new Row.Button("+10k", () -> Mod.TRACKER.addExpense(10_000)),
				new Row.Button("+100k", () -> Mod.TRACKER.addExpense(100_000)),
				new Row.Button("+1m", () -> Mod.TRACKER.addExpense(1_000_000)),
				new Row.Button("Clear", () -> Mod.TRACKER.addExpense(-Mod.TRACKER.session.expenses)))));
		rows.add(new Row.Note("For an exact amount use /skycompanion expense <amount>, for example 250k.", Theme.MUTED));
	}

	/**
	 * Whether a goal shows with the sidebar skill picked (3.77.0). Coin goals count every skill, so they always
	 * show; a material goal shows under each skill that collects it; a collection or skill goal under its skill
	 * (Combat under Slayer); Coleweight under Mining.
	 */
	static boolean goalShown(dev.tige.coaltracker.goals.Goal g, Activity skill) {
		if (skill == null || dev.tige.coaltracker.goals.Goal.COINS.equals(g.what)) return true;
		if (g.isColeweight()) return skill == Activity.MINING;
		String category = null;
		if (g.isSkill()) category = g.skillKey();
		else if (g.isCollection()) {
			var e = dev.tige.coaltracker.collections.CollectionCatalog.byId(g.collectionId());
			category = e == null ? null : e.category();
		} else {
			dev.tige.coaltracker.data.Material m = dev.tige.coaltracker.data.MaterialRegistry.byKey(g.what);
			return m == null || m.countsIn.contains(skill);
		}
		return skill == categorySkill(category);
	}

	/** The tracked skill a Hypixel skill or collection category belongs to; null when none does (Farming, Rift...). */
	static Activity categorySkill(String category) {
		if (category == null) return null;
		return switch (category.toUpperCase(java.util.Locale.ROOT)) {
			case "MINING" -> Activity.MINING;
			case "FISHING" -> Activity.FISHING;
			case "FORAGING" -> Activity.FORAGING;
			case "COMBAT" -> Activity.SLAYER;
			default -> null;
		};
	}

	/** Pages whose numbers follow the sidebar skill switch; their heading shows an "All skills" chip under All. */
	public static final java.util.Set<Page> SKILL_AWARE = java.util.EnumSet.of(Page.PROFIT, Page.COLLECTION, Page.GOALS, Page.RARE_DROPS);
}
