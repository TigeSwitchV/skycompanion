package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.hud.HudElement;
import dev.tige.coaltracker.routes.Route;
import dev.tige.coaltracker.routes.Waypoint;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.economy.PriceHistory;
import dev.tige.coaltracker.storage.Exporter;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;

import static dev.tige.coaltracker.gui.CombatPages.*;
import static dev.tige.coaltracker.gui.ForgePages.*;
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Goals page. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class GoalPages {
	private GoalPages() {}


	// ---- Goals --------------------------------------------------------------------------------

	static final double[] GOAL_AMOUNTS = {10_000, 50_000, 100_000, 500_000, 1_000_000, 5_000_000, 10_000_000, 50_000_000, 100_000_000,
			250_000_000, 500_000_000, 1_000_000_000, 2_000_000_000, 5_000_000_000d};
	/** The goal being put together with the buttons: -1 means coins, otherwise a material index. */
	static int draftWhat = -1, draftAmount = 4;
	/** 0 = this session, 1 = lifetime counter, 2 = Hypixel collection total. */
	static int draftScope = 0;
	static final String[] SCOPES = {"This session", "Lifetime counter", "Collection total"};
	static int selectedGoal = -1;

	/** Coins, then every material that is pinned or has been collected. */
	static List<Integer> goalChoices() {
		List<Integer> list = new ArrayList<>();
		list.add(-1);
		for (Material m : MaterialRegistry.ALL) {
			if (m.pinned || Mod.TRACKER.session.units[m.index] > 0 || Mod.TRACKER.lifetime.units[m.index] > 0) list.add(m.index);
		}
		return list;
	}

	static String scopeTag(Goal g) {
		// 3.29.0: collection and skill titles already say what they are ("Coal collection", "Farming 55").
		return g.isColeweight() || g.isSkill() || g.isCollection() ? "" : g.lifetime ? " §b(lifetime)" : " §a(session)";
	}

	/** The skill goal being put together: skill and target (3.29.0). */
	static int draftSkill = 1, draftSkillTarget = 0;

	/** "Add a skill goal" (3.29.0, idea A11): a level, or an XP total for a maxed skill. */
	static void skillGoalRows(List<Row> rows) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Add a skill goal"));
		var skills = dev.tige.coaltracker.skills.SkillTable.all();
		if (draftSkill >= skills.size()) draftSkill = 0;
		List<String> names = new ArrayList<>();
		String profile = Mod.PROFILE.currentId();
		for (var sk : skills) {
			var pt = dev.tige.coaltracker.skills.Skills.BOOK.latest(profile, sk);
			names.add(sk.label + (pt == null ? " §7(not read yet)" : " §7(" + sk.levelAt(pt.xp()) + ")"));
		}
		rows.add(new Row.Dropdown("Skill", names, draftSkill, i -> {
			draftSkill = i;
			draftSkillTarget = 0;
		}));
		var sk = skills.get(draftSkill);
		var pt = dev.tige.coaltracker.skills.Skills.BOOK.latest(profile, sk);
		double have = pt == null ? 0 : pt.xp();
		int level = sk.levelAt(have);
		List<String> targets = new ArrayList<>();
		List<Double> amounts = new ArrayList<>();
		for (int l = level + 1; l <= sk.maxLevel(); l++) {
			targets.add("Level " + l + " (" + TextUtil.fmt(sk.xpFor(l)) + " XP)");
			amounts.add((double) sk.xpFor(l));
		}
		for (double a : GOAL_AMOUNTS) {
			if (a <= have || a <= sk.xpFor(sk.maxLevel())) continue;
			targets.add(TextUtil.fmt(a) + " XP");
			amounts.add(a);
		}
		if (draftSkillTarget >= targets.size()) draftSkillTarget = 0;
		if (!targets.isEmpty()) {
			rows.add(new Row.Dropdown("Target", targets, draftSkillTarget, i -> draftSkillTarget = i));
			double target = amounts.get(draftSkillTarget);
			rows.add(new Row.Buttons(List.of(new Row.Button("Add skill goal", saving(() -> {
				Goal g = Goal.skill(sk.name(), target);
				if (Goals.pinned(Mod.cfg.goals) == null) g.pinned = true;
				Mod.cfg.goals.add(g);
			})))));
		}
		if (pt == null) rows.add(new Row.Note("§eOpen /skills once so the mod knows your XP.", Theme.MUTED));
		else rows.add(new Row.Note("You have " + TextUtil.fmt(have) + " " + sk.label + " XP (level " + level + ") as of your last visit to /skills.", Theme.MUTED));
		rows.add(new Row.Note("Time left uses the XP you gained per day between visits to /skills, so open it now and then.", Theme.MUTED));
		rows.add(new Row.Note("Command: /skycompanion goal add 55 farming skill, or 600m mining xp.", Theme.MUTED));
	}

	/** The collection goal being put together: skill, collection in it, target (next tier, max tier, then amounts). */
	static int draftCat = 0, draftColl = 0, draftTarget = 0;

	/** "Add a collection goal" (3.16.0): any Hypixel collection, by skill, with tier targets. */
	static void collectionGoalRows(List<Row> rows) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Add a collection goal"));
		List<String> catIds = new ArrayList<>(dev.tige.coaltracker.collections.CollectionCatalog.categories().keySet());
		if (catIds.isEmpty()) {
			rows.add(new Row.Note("The collection list could not be loaded.", Theme.BAD));
			return;
		}
		if (draftCat >= catIds.size()) draftCat = 0;
		List<String> catNames = new ArrayList<>();
		for (String c : catIds) catNames.add(dev.tige.coaltracker.collections.CollectionCatalog.categories().get(c));
		rows.add(new Row.Dropdown("Skill", catNames, draftCat, i -> {
			draftCat = i;
			draftColl = 0;
			draftTarget = 0;
		}));
		var list = dev.tige.coaltracker.collections.CollectionCatalog.inCategory(catIds.get(draftCat));
		if (list.isEmpty()) return;
		if (draftColl >= list.size()) draftColl = 0;
		var readings = Mod.collections == null ? java.util.Map.<String, dev.tige.coaltracker.goals.CollectionTotals.Reading>of() : Mod.collections.readings();
		List<String> names = new ArrayList<>();
		for (var e : list) names.add(e.name() + (readings.containsKey(e.id()) ? "" : " §7(not read yet)"));
		rows.add(new Row.Dropdown("Collection", names, draftColl, i -> {
			draftColl = i;
			draftTarget = 0;
		}));
		var entry = list.get(draftColl);
		Goals.Progress now = Goals.progress(Goal.collection(entry.id(), 1), Goals.live());
		double have = now.known() ? now.have() : 0;
		long next = entry.nextTier(have), max = entry.maxTier();
		List<String> targets = new ArrayList<>();
		List<Double> amounts = new ArrayList<>();
		if (next > 0) {
			targets.add("Next tier: " + dev.tige.coaltracker.collections.CollectionCatalog.roman(entry.tierAt(have) + 1) + " (" + TextUtil.fmt(next) + ")");
			amounts.add((double) next);
		}
		if (max > 0 && max != next && max > have) {
			targets.add("Max tier: " + dev.tige.coaltracker.collections.CollectionCatalog.roman(entry.tiers().length) + " (" + TextUtil.fmt(max) + ")");
			amounts.add((double) max);
		}
		for (double a : GOAL_AMOUNTS) {
			if (a <= have) continue;
			targets.add(TextUtil.fmt(a));
			amounts.add(a);
		}
		if (targets.isEmpty()) return;
		if (draftTarget >= targets.size()) draftTarget = 0;
		rows.add(new Row.Dropdown("Target", targets, draftTarget, i -> draftTarget = i));
		double target = amounts.get(draftTarget);
		rows.add(new Row.Buttons(List.of(new Row.Button("Add collection goal", saving(() -> {
			Goal g = Goal.collection(entry.id(), target);
			if (Goals.pinned(Mod.cfg.goals) == null) g.pinned = true;
			Mod.cfg.goals.add(g);
		})))));
		if (!now.known()) rows.add(new Row.Note("§eOpen /collection → " + entry.name() + " once so the mod knows your total (tiers count from 0 until then).", Theme.MUTED));
		else rows.add(new Row.Note("You have " + (now.approx() ? "§e~" : "") + TextUtil.fmt(have) + "§7 now" + (now.approx() ? " (" + Goals.APPROX_HINT + ")" : "") + ".", Theme.MUTED));
		rows.add(new Row.Note("Counts your own share, not the co-op total. Opening a skill's overview (e.g. Farming Collections) fills in all of them roughly.", Theme.MUTED));
		rows.add(new Row.Note("Command: /skycompanion goal add 50m wheat collection, or next / max instead of an amount.", Theme.MUTED));
	}
}
