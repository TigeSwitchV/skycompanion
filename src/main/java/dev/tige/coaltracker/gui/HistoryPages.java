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
import static dev.tige.coaltracker.gui.GoalPages.*;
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

/** Cross-skill history and skill comparison. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class HistoryPages {
	private HistoryPages() {}


	/** One skill's totals: sessions, active time, coins, and coins per hour from those sessions only. */
	record SkillTotals(int sessions, long activeMs, double coins) {
		double perHour() {
			return activeMs < 10_000 ? 0 : coins / (activeMs / 3_600_000.0);
		}
	}

	static SkillTotals totals(List<SessionSummary> list) {
		long ms = 0;
		double coins = 0;
		for (SessionSummary s : list) {
			ms += s.activeMs();
			coins += s.coins();
		}
		return new SkillTotals(list.size(), ms, coins);
	}

	static List<Row> accountHistory() {
		List<Row> rows = new ArrayList<>();
		List<SessionSummary> all = Mod.HISTORY.sessions();
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No saved sessions yet." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		SkillTotals sum = totals(all);
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins, all skills", TextUtil.fmt(sum.coins()), Theme.ACCENT),
				new Row.Card("Time tracked", TextUtil.time(sum.activeMs()), Theme.TEXT),
				new Row.Card("Sessions", TextUtil.fmt(sum.sessions()), Theme.TEXT))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("By skill"));
		float[] cols = {0.3f, 0.5f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"Skill", "Sessions", "Time", "Coins", "Coins/hr"}, cols, true));
		for (dev.tige.coaltracker.data.Activity a : dev.tige.coaltracker.data.Activity.values()) {
			SkillTotals t = totals(Mod.HISTORY.sessionsOf(a));
			if (t.sessions() == 0) continue;
			rows.add(new Row.Table(new String[]{a.label, TextUtil.fmt(t.sessions()), TextUtil.time(t.activeMs()), "§6" + TextUtil.fmt(t.coins()), "§6" + TextUtil.fmt(t.perHour())}, cols, false));
		}
		rows.add(new Row.Table(new String[]{"§7All skills", "§7" + TextUtil.fmt(sum.sessions()), "§7" + TextUtil.time(sum.activeMs()), "§6" + TextUtil.fmt(sum.coins()), "§7" + TextUtil.fmt(sum.perHour())}, cols, false));
		rows.add(new Row.Note("Each skill's coins per hour only uses that skill's sessions, so fishing never lowers your mining rate. The All skills rate is only shown here.", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Recent sessions, every skill"));
		float[] rc = {0.3f, 0.5f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"Started", "Skill", "Time", "Coins", "Coins/hr"}, rc, true));
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		for (int i = 0; i < Math.min(30, all.size()); i++) {
			SessionSummary s = all.get(i);
			rows.add(new Row.Table(new String[]{s.when() + OddRows.mark(s) + (s.id().equals(current) ? " §a(now)" : ""), s.activity().label, TextUtil.time(s.activeMs()),
					"§6" + TextUtil.fmt(s.coins()), "§6" + TextUtil.fmt(s.coinsPerHour())}, rc, false));
		}
		rows.add(new Row.Note("Details for a session are on its skill's history page." + (all.size() >= dev.tige.coaltracker.analytics.History.LIMIT
				? " Totals cover the newest " + all.size() + " sessions." : ""), Theme.MUTED));
		return rows;
	}

	// ---- Loadout awareness (idea G35, 3.84.0) --------------------------------------------------

	/** "By loadout" block for a skill's history page: coins/hr per loadout from saved sessions. */
	static List<Row> loadoutBlock(dev.tige.coaltracker.data.Activity a) {
		List<Row> rows = new ArrayList<>();
		List<com.google.gson.JsonObject> raws = new ArrayList<>();
		for (SessionSummary s : Mod.HISTORY.sessionsOf(a)) if (s.raw() != null) raws.add(s.raw());
		if (raws.isEmpty()) return rows;
		var ranked = dev.tige.coaltracker.loadout.LoadoutStats.rank(raws, 60_000);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("By loadout"));
		if (ranked.stream().allMatch(dev.tige.coaltracker.loadout.LoadoutStats.Row::untagged)) {
			rows.add(new Row.Note("No loadout recorded yet. Swap loadout or open /loadout, or save your gear on the Wrong Gear page; sessions from then on are split by loadout.", Theme.MUTED));
			return rows;
		}
		float[] cols = {0.35f, 0.5f, 0.7f, 0.85f};
		rows.add(new Row.Table(new String[]{"Loadout", "Sessions", "Time", "Coins", "Coins/hr"}, cols, true));
		for (var r : ranked) {
			String c = r.untagged() ? "§7" : "";
			rows.add(new Row.Table(new String[]{c + r.name(), c + TextUtil.fmt(r.sessions()), c + TextUtil.time(r.activeMs()),
					"§6" + TextUtil.fmt(r.coins()), (r.untagged() ? "§7" : "§6") + TextUtil.fmt(r.perHour())}, cols, false));
		}
		rows.add(new Row.Note("A session that swapped loadout is split at the swap. Untagged is time before any loadout was known, never spread over the others. Loadouts worn under a minute are left out.", Theme.MUTED));
		return rows;
	}

	// ---- Compare skills (idea A10, 3.15.0, Tige's answers of 2026-11-26) ------------------------

	static dev.tige.coaltracker.analytics.SkillCompare.Window compareWindow = dev.tige.coaltracker.analytics.SkillCompare.Window.WEEK;

	static String signedPct(double f) {
		if (Double.isNaN(f)) return "§7-";
		long p = Math.round(f * 100);
		return (p > 0 ? "§a+" : p < 0 ? "§c" : "§7") + p + "%";
	}

	static List<Row> compare(long now, java.time.ZoneId zone) {
		List<Row> rows = new ArrayList<>();
		var W = dev.tige.coaltracker.analytics.SkillCompare.Window.values();
		List<String> names = new ArrayList<>();
		for (var w : W) names.add(w.label);
		rows.add(new Row.Dropdown("Period", names, compareWindow.ordinal(), i -> compareWindow = W[i]));
		List<dev.tige.coaltracker.analytics.SkillCompare.Lite> all = dev.tige.coaltracker.analytics.OddSessions.countedLite(Mod.COMPARE.sessions());
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.COMPARE.loaded() ? "No saved sessions yet." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		var r = dev.tige.coaltracker.analytics.SkillCompare.compare(all, compareWindow, now, zone);
		boolean any = false;
		for (var l : r.lines()) any |= l.now().sessions() > 0;
		if (!any) {
			rows.add(new Row.Note("Nothing tracked " + compareWindow.label.toLowerCase() + " yet." + (compareWindow.previousLabel != null ? " Pick another period to see " + compareWindow.previousLabel + "." : ""), Theme.MUTED));
			return rows;
		}
		if (r.best() != null) {
			var b = r.best();
			rows.add(new Row.Cards(List.of(
					new Row.Card("Best " + compareWindow.label.toLowerCase(), b.activity().label, Theme.ACCENT),
					new Row.Card("Its coins per hour", TextUtil.fmt(b.now().perHour()), Theme.ACCENT),
					new Row.Card("Over", TextUtil.time(b.now().activeMs()), Theme.TEXT))));
		} else {
			rows.add(new Row.Note("No skill has 30 minutes " + compareWindow.label.toLowerCase() + " yet, so none is called best.", Theme.MUTED));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Side by side"));
		boolean prev = compareWindow.previousLabel != null;
		float[] cols = prev ? new float[]{0.4f, 0.62f, 0.8f, 1f} : new float[]{0.5f, 0.75f, 1f};
		List<String> head = new ArrayList<>(List.of("Skill", "Time", "Coins/hr"));
		if (prev) head.add("Change");
		head.add("Last 10/hr");
		rows.add(new Row.Table(head.toArray(new String[0]), cols, true));
		for (var l : r.lines()) {
			if (l.now().sessions() == 0 && !prev) continue;
			String g = l.enough() ? "" : "§8";
			List<String> c = new ArrayList<>(List.of(g + l.activity().label, g + TextUtil.time(l.now().activeMs()),
					(l.enough() ? "§6" : g) + TextUtil.fmt(l.now().perHour())));
			if (prev) c.add(signedPct(l.change()));
			c.add(g + (l.recent().sessions() == 0 ? "-" : TextUtil.fmt(l.recent().perHour())));
			rows.add(new Row.Table(c.toArray(new String[0]), cols, false));
		}
		if (prev) rows.add(new Row.Note("Change = coins per hour against " + compareWindow.previousLabel + ".", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Each skill's own numbers"));
		float[] oc = {0.45f, 0.65f, 1f};
		rows.add(new Row.Table(new String[]{"Skill", "Coins", "Sessions", "Own rate"}, oc, true));
		for (var l : r.lines()) {
			if (l.now().sessions() == 0) continue;
			rows.add(new Row.Table(new String[]{l.activity().label, "§6" + TextUtil.fmt(l.now().coins()), TextUtil.fmt(l.now().sessions()),
					"§b" + TextUtil.fmt(l.now().mainPerHour()) + " §7" + dev.tige.coaltracker.analytics.SkillCompare.mainLabel(l.activity())}, oc, false));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Best session (15 min or more)"));
		float[] bc = {0.6f, 1f};
		rows.add(new Row.Table(new String[]{"Skill", "Coins/hr", "Started"}, bc, true));
		for (var l : r.lines()) {
			var b = l.best();
			if (b == null) continue;
			rows.add(new Row.Table(new String[]{l.activity().label, "§6" + TextUtil.fmt(b.coinsPerHour()), b.when()}, bc, false));
		}
		rows.add(new Row.Note("Weeks start on Monday. A session counts in the period it started in. Grey = under 30 minutes, never called best. "
				+ "Coins per hour uses active time only, and each skill pauses a bit differently (mining after 30 s, fishing and foraging after 3 min), so rates are close but not exactly like for like.", Theme.MUTED));
		return rows;
	}

	static List<Row> fishingHistory() {
		List<Row> rows = new ArrayList<>();
		List<SessionSummary> all = Mod.HISTORY.sessionsOf(FISH);
		rows.add(new Row.Buttons(List.of(new Row.Button("Reload", () -> {
			if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, true);
		}))));
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No saved fishing sessions yet. A session is saved when you stop fishing, warp, disconnect or quit." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		float[] cols = {0.32f, 0.52f, 0.72f, 1f};
		rows.add(new Row.Table(new String[]{"Started", "Fishing time", "Coins", "Coins/hr", "Sea creatures/hr"}, cols, true));
		SessionSummary selected = null;
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		for (SessionSummary s : all) {
			boolean isSelected = s.id().equals(selectedSession);
			if (isSelected) selected = s;
			rows.add(new Row.Pick(new String[]{s.when() + OddRows.mark(s) + (s.id().equals(current) ? " §a(now)" : ""), TextUtil.time(s.activeMs()), "§6" + TextUtil.fmt(s.coins()),
					"§6" + TextUtil.fmt(s.coinsPerHour()), "§b" + TextUtil.fmt(s.fishingPerHour("seaCreatures"))}, cols, isSelected, () -> selectedSession = s.id()));
		}
		rows.add(new Row.Note(all.size() + " fishing sessions. Click one for its details.", Theme.MUTED));
		OddRows.listNote(rows, all);
		if (selected == null) return rows;

		SessionSummary s = selected;
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Fishing session of " + s.when()));
		OddRows.detail(rows, s);
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins", TextUtil.fmt(s.coins()), Theme.ACCENT),
				new Row.Card("Coins per hour", TextUtil.fmt(s.coinsPerHour()), Theme.ACCENT),
				new Row.Card("Fishing time", TextUtil.time(s.activeMs()), Theme.TEXT),
				new Row.Card("Sea creatures", TextUtil.fmt(s.fishing("seaCreatures")), Theme.BLUE))));
		rows.add(new Row.KeyValue("Casts", TextUtil.fmt(s.fishing("casts"))));
		rows.add(new Row.KeyValue("Double hooks", TextUtil.fmt(s.fishing("doubleHooks"))));
		com.google.gson.JsonObject f = s.raw() != null && s.raw().has("fishing") && s.raw().get("fishing").isJsonObject() ? s.raw().getAsJsonObject("fishing") : null;
		if (f != null && f.has("byCreature") && f.get("byCreature").isJsonObject()) {
			List<java.util.Map.Entry<String, com.google.gson.JsonElement>> kinds = new ArrayList<>(f.getAsJsonObject("byCreature").entrySet());
			kinds.sort((a, b) -> Long.compare(b.getValue().getAsLong(), a.getValue().getAsLong()));
			if (!kinds.isEmpty()) {
				float[] cc = {0.6f, 1f};
				rows.add(new Row.Table(new String[]{"Sea creature", "Caught", "Per hour"}, cc, true));
				for (int i = 0; i < Math.min(8, kinds.size()); i++) {
					long n = kinds.get(i).getValue().getAsLong();
					rows.add(new Row.Table(new String[]{kinds.get(i).getKey(), TextUtil.fmt(n), TextUtil.fmt(s.hours() > 0 ? n / s.hours() : 0)}, cc, false));
				}
			}
		}
		float[] mc = {0.55f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Item", "Collected", "Per hour", "Coins"}, mc, true));
		for (Material m : MaterialRegistry.ALL) {
			if (s.units()[m.index] <= 0) continue;
			rows.add(new Row.Table(new String[]{m.color + m.label, TextUtil.fmt(s.units()[m.index]),
					TextUtil.fmt(s.hours() > 0 ? s.units()[m.index] / s.hours() : 0), "§6" + TextUtil.fmt(s.coinsByMaterial()[m.index])}, mc, false));
		}
		rows.add(sessionGraph(s));
		return rows;
	}
}
