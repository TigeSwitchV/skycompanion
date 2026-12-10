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
import dev.tige.coaltracker.analytics.ProfitScope;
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
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Mining live pages: overview, profit, collection, upgrades and break ticks. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class MiningPages {
	private MiningPages() {}


	/** Other drops (3.48.0): untracked sack items valued by name; one line, listed when Misc is opened. */
	static void otherDropRows(List<Row> rows, Stats st, float[] cols) {
		if (st.other.isEmpty()) return;
		double[] t = st.otherTotals();
		rows.add(new Row.Table(new String[]{"§7Other drops (" + st.other.size() + ")", TextUtil.fmt(t[0]), TextUtil.fmt(st.perHour(t[0])),
				"§6" + TextUtil.fmt(t[1])}, cols, false));
		if (!Mod.cfg.showMiscItems) return;
		List<java.util.Map.Entry<String, double[]>> list = new ArrayList<>(st.other.entrySet());
		list.sort(Comparator.comparingDouble((java.util.Map.Entry<String, double[]> e) -> -e.getValue()[1]));
		for (java.util.Map.Entry<String, double[]> e : list)
			rows.add(new Row.Table(new String[]{"  §f" + e.getKey(), TextUtil.fmt(e.getValue()[0]), TextUtil.fmt(st.perHour(e.getValue()[0])),
					"§6" + TextUtil.fmt(e.getValue()[1])}, cols, false));
	}

	static Row.Table materialLine(Stats st, Material m, String indent, float[] cols) {
		long n = st.units[m.index];
		return new Row.Table(new String[]{indent + m.color + m.label, TextUtil.fmt(n), TextUtil.fmt(st.perHour(n)),
				"§6" + TextUtil.fmt(st.coinsByMaterial[m.index])}, cols, false);
	}

	// ---- Profit --------------------------------------------------------------------------------

	static String coinShare(Stats st, double coins) {
		double share = st.coins > 0 ? Math.min(1, coins / st.coins) : 0;
		return "§6" + TextUtil.fmt(coins) + " §7(" + Math.round(share * 100) + "%)";
	}

	static List<Row> profit() {
		ProfitScope.Result scope = ProfitPages.scope();
		Stats st = scope.stats();
		Group skill = skillFilter();
		List<Row> rows = new ArrayList<>();
		if (skillFilter() == Group.MINING) rows.add(ProfitPages.methodDropdown());
		rows.add(new Row.Note(ProfitPages.scopeText(scope, System.currentTimeMillis()), Theme.MUTED));
		if (scope.kind() == ProfitScope.Kind.NONE) return rows;
		String sign = st.profit() < 0 ? "-" : "";
		int pc = st.profit() < 0 ? Theme.BAD : Theme.GOOD;
		// AC2: Shift over a coin number shows where it comes from.
		String said = ProfitPages.scopeText(scope, System.currentTimeMillis());
		boolean live = scope.kind() == ProfitScope.Kind.RUNNING;
		Row.Source total = Sources.coins(st, said, false, live), rate = Sources.coins(st, said, true, live);
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins earned", TextUtil.fmt(st.coins), Theme.ACCENT).from(total),
				new Row.Card("Expenses", TextUtil.fmt(st.expenses), st.expenses > 0 ? Theme.BAD : Theme.MUTED),
				new Row.Card("Profit", sign + TextUtil.fmt(Math.abs(st.profit())), pc).from(total),
				new Row.Card("Profit per hour", sign + TextUtil.fmt(st.perHour(Math.abs(st.profit()))), pc).from(rate))));
		long items = 0;
		for (long u : st.units) items += u;
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins per hour", TextUtil.fmt(st.perHour(st.coins)), Theme.ACCENT).from(rate),
				new Row.Card("Items per hour", TextUtil.fmt(st.perHour(items)), Theme.TEXT),
				new Row.Card("Active time", TextUtil.time(st.activeMs), Theme.TEXT))));
		boolean running = scope.kind() == ProfitScope.Kind.RUNNING;
		if (skill == null) {
			ProfitPages.bySkill(rows, scope);
			rows.add(new Row.Gap());
			rows.add(new Row.Note(priceNote(), priceNoteColor()));
			ProfitPages.expenseRows(rows);
			return rows;
		}
		dev.tige.coaltracker.chests.ChestValue.Result chestLoot = dev.tige.coaltracker.chests.ChestLoot.valued();
		if (running && skill == Group.MINING && chestLoot.extra() > 0)
			rows.add(new Row.KeyValue("Chest loot (Treasure Chests page)", TextUtil.fmt(chestLoot.extra()) + "  §7(" + TextUtil.fmt(st.perHour(chestLoot.extra())) + "/hr)"));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Profit by item"));
		rows.add(chartSwitch());
		List<Material> top = top(st), misc = misc(st);
		boolean pie = Mod.cfg.chartStyle == Config.ChartStyle.PIE;
		List<Row.Slice> slices = new ArrayList<>();
		for (int i = 0; i < top.size(); i++) {
			Material m = top.get(i);
			double c = st.coinsByMaterial[m.index];
			double share = st.coins > 0 ? Math.min(1, c / st.coins) : 0;
			if (pie) slices.add(new Row.Slice(m.color + m.label, coinShare(st, c), share, sliceColor(i)));
			else rows.add(new Row.Bar(m.color + m.label, coinShare(st, c), new double[]{share}, new int[]{Theme.legacy(m.color)}));
		}
		if (!misc.isEmpty()) {
			double c = coins(st, misc);
			double share = st.coins > 0 ? Math.min(1, c / st.coins) : 0;
			if (pie) slices.add(new Row.Slice("§7Misc (" + misc.size() + " drops)", coinShare(st, c), share, MISC_COLOR));
			else rows.add(new Row.Bar("§7Misc (" + misc.size() + " drops)", coinShare(st, c), new double[]{share}, new int[]{MISC_COLOR}));
		}
		if (!st.other.isEmpty()) {
			double c = st.otherTotals()[1];
			double share = st.coins > 0 ? Math.min(1, c / st.coins) : 0;
			String label = "§7Other drops (" + st.other.size() + ")";
			if (pie) slices.add(new Row.Slice(label, coinShare(st, c), share, 0xFF7A8290));
			else rows.add(new Row.Bar(label, coinShare(st, c), new double[]{share}, new int[]{0xFF7A8290}));
		}
		if (pie) rows.add(new Row.Pie(slices));
		rows.add(miscSwitch());
		if (Mod.cfg.showMiscItems && !misc.isEmpty()) {
			float[] mc = {0.7f, 1f};
			rows.add(new Row.Table(new String[]{"Inside Misc", "Collected", "Coins"}, mc, true));
			for (Material m : misc) {
				rows.add(new Row.Table(new String[]{"  " + m.color + m.label, TextUtil.fmt(st.units[m.index]), coinShare(st, st.coinsByMaterial[m.index])}, mc, false));
			}
		}
		ProfitPages.skillExtras(rows, skill, running);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Selling methods, coins per item"));
		float[] cols = {0.42f, 0.6f, 0.76f, 1f};
		rows.add(new Row.Table(new String[]{"Material", "Instasell", "Sell offer", "NPC", "Best"}, cols, true));
		List<Material> priced = new ArrayList<>(top);
		if (Mod.cfg.showMiscItems) priced.addAll(misc);
		for (Material m : priced) {
			PriceManager.Valuation best = Mod.PRICES.bestOfAll(m);
			rows.add(new Row.Table(new String[]{m.color + m.label,
					String.format("%.2f", Mod.PRICES.value(m, PriceMode.INSTASELL).perUnit()),
					String.format("%.2f", Mod.PRICES.value(m, PriceMode.SELL_OFFER).perUnit()),
					String.format("%.2f", Mod.PRICES.value(m, PriceMode.NPC).perUnit()),
					(best.mode() == Mod.PRICES.modeFor(m) ? "§a" : "§e") + modeName(best.mode())}, cols, false).from(Sources.price(m)));
		}
		for (Material m : priced) rows.add(sellAsDropdown(m));
		for (Material m : priced) {
			dev.tige.coaltracker.data.ItemForm from = Mod.PRICES.sellFrom(m);
			if (from == null || Mod.PRICES.fixed(m) != null) continue;
			rows.add(new Row.Note(m.label + " is sold as " + from.name() + " or bigger (now " + Mod.PRICES.bestSource(m)
					+ "), never NPC. /skycompanion sellas any " + m.label + " to undo.", Theme.MUTED));
		}
		rows.add(new Row.Note(priceNote(), priceNoteColor()));
		rows.add(new Row.Note("Coins are valued when collected. Yellow in the Best column means another method pays more than yours. Hold Shift over a number to see where it comes from.", Theme.MUTED));
		rows.add(new Row.Gap());
		ProfitPages.expenseRows(rows);
		return rows;
	}

	/**
	 * "Ruby sells as" drop-down (3.56.0): Automatic, or one Bazaar item with instasell or sell
	 * offer, or NPC. Each choice shows its coins per item now so the pick is easy to compare.
	 */
	private static final String AUTO = "AUTO:";

	static Row sellAsDropdown(Material m) {
		List<String> names = new ArrayList<>();
		List<String> keys = new ArrayList<>();
		// 3.81.0: one row per item. "Automatic" follows the Prices tab; "Best item, <method>" is the
		// per-item method (also set by /skycompanion price <method> <item>); the rest are hand picks.
		PriceMode general = Mod.cfg.priceMode;
		PriceManager.Valuation gen = Mod.PRICES.value(m, general);
		names.add("Automatic (" + modeName(general) + ", " + gen.source() + ")");
		keys.add(null);
		for (PriceMode mode : PriceMode.values()) {
			if (mode == general) continue;
			PriceManager.Valuation v = Mod.PRICES.value(m, mode);
			names.add("Best item, " + modeName(mode).toLowerCase(java.util.Locale.ROOT) + " (" + v.source() + ")");
			keys.add(AUTO + mode.name());
		}
		double keep = 1 - Math.max(0, Math.min(100, Mod.cfg.bazaarTaxPercent)) / 100.0;
		for (dev.tige.coaltracker.data.ItemForm f : m.priceForms) {
			dev.tige.coaltracker.economy.BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(f.id());
			if (q == null) continue;
			names.add(f.name() + ", instasell (" + String.format("%.2f", q.sell() * keep / f.units()) + ")");
			keys.add(PriceManager.choiceKey(PriceMode.INSTASELL, f));
			names.add(f.name() + ", sell offer (" + String.format("%.2f", q.buy() * keep / f.units()) + ")");
			keys.add(PriceManager.choiceKey(PriceMode.SELL_OFFER, f));
		}
		if (Mod.PRICES.npcPerUnit(m) > 0) {
			names.add("NPC (" + String.format("%.2f", Mod.PRICES.npcPerUnit(m)) + ")");
			keys.add("NPC");
		}
		String cur = Mod.PRICES.fixedChoice(m);
		if (cur == null || cur.isBlank()) {
			PriceMode own = Mod.cfg.priceModeByMaterial.get(m.key);
			cur = own == null || own == general ? null : AUTO + own.name();
		}
		int sel = 0;
		if (cur != null) {
			sel = keys.indexOf(cur);
			if (sel < 0) { // saved item has no price right now: keep showing it
				names.add(cur + " (no price now, using automatic)");
				keys.add(cur);
				sel = keys.size() - 1;
			}
		}
		return new Row.Dropdown(m.color + m.label + "§f sells as", names, sel, saving(i -> {
			String k = keys.get(i);
			Mod.cfg.sellExactByMaterial.remove(m.key);
			if (k == null) Mod.cfg.priceModeByMaterial.remove(m.key);
			else if (k.startsWith(AUTO)) Mod.cfg.priceModeByMaterial.put(m.key, PriceMode.valueOf(k.substring(AUTO.length())));
			else Mod.cfg.sellExactByMaterial.put(m.key, k);
		}));
	}

	static String modeName(PriceMode mode) {
		return switch (mode) {
			case INSTASELL -> "Instasell";
			case SELL_OFFER -> "Sell offer";
			case NPC -> "NPC";
		};
	}

	// ---- Collection ----------------------------------------------------------------------------

	static final int INVENTORY_COLOR = 0xFF6FA8FF, SACKS_COLOR = 0xFF5BD68A, STASH_COLOR = 0xFFFFB02E;
	static final int[] SOURCE_COLORS = {INVENTORY_COLOR, SACKS_COLOR, STASH_COLOR};

	/** Units by source {inventory, sacks, stash} added up over some materials. */
	static long[] bySource(Stats st, List<Material> list) {
		long[] out = new long[Events.Source.values().length];
		for (Material m : list) for (int s = 0; s < out.length; s++) out[s] += st.bySource[m.index][s];
		return out;
	}

	static Row.Bar sourceBar(Stats st, String label, long n, long[] by) {
		double[] parts = new double[by.length];
		for (int s = 0; s < by.length; s++) parts[s] = n > 0 ? Math.max(0, (double) by[s] / n) : 0;
		return new Row.Bar(label, "§f" + TextUtil.fmt(n) + " §7(" + TextUtil.fmt(st.perHour(n)) + "/hr)", parts, SOURCE_COLORS);
	}

	static Row.Table sourceLine(String label, long n, long[] by, float[] cols) {
		return new Row.Table(new String[]{label, TextUtil.fmt(n), TextUtil.fmt(by[Events.Source.INVENTORY.ordinal()]),
				TextUtil.fmt(by[Events.Source.SACKS.ordinal()]), TextUtil.fmt(by[Events.Source.MATERIAL_STASH.ordinal()])}, cols, false);
	}

	static List<Row> collection() {
		ProfitScope.Result scope = ProfitPages.scope();
		Stats st = scope.stats();
		List<Row> rows = new ArrayList<>();
		if (skillFilter() == Group.MINING) rows.add(ProfitPages.methodDropdown());
		rows.add(new Row.Note(ProfitPages.scopeText(scope, System.currentTimeMillis()), Theme.MUTED));
		if (scope.kind() == ProfitScope.Kind.NONE) return rows;
		if (!scope.sources()) return collectionTotals(rows, st);
		List<Material> everything = new ArrayList<>(List.of(MaterialRegistry.ALL));
		long[] totals = bySource(st, everything);
		long all = units(st, everything);
		long unresolved = scope.kind() == ProfitScope.Kind.RUNNING || scope.kind() == ProfitScope.Kind.TODAY ? Mod.TRACKER.unresolvedStashItems() : 0;
		rows.add(new Row.Cards(List.of(
				new Row.Card("Inventory", TextUtil.fmt(totals[Events.Source.INVENTORY.ordinal()]), INVENTORY_COLOR),
				new Row.Card("Sacks", TextUtil.fmt(totals[Events.Source.SACKS.ordinal()]), SACKS_COLOR),
				new Row.Card("Material stash", TextUtil.fmt(totals[Events.Source.MATERIAL_STASH.ordinal()]), STASH_COLOR),
				new Row.Card("Unresolved", TextUtil.fmt(unresolved), unresolved > 0 ? Theme.BAD : Theme.MUTED))));
		rows.add(new Row.Note("All amounts are in base items (one Enchanted Coal counts as 160 Coal). Every counted item is confirmed; nothing is estimated.", Theme.MUTED));
		rows.add(new Row.Gap());
		boolean pie = Mod.cfg.chartStyle == Config.ChartStyle.PIE;
		rows.add(new Row.Title(pie ? "Items by material" : "Where each material was collected"));
		rows.add(chartSwitch());
		List<Material> top = top(st), misc = misc(st);
		String miscLabel = "§7Misc (" + misc.size() + " drops)";
		long miscUnits = units(st, misc);
		if (pie) {
			List<Row.Slice> slices = new ArrayList<>();
			for (int i = 0; i < top.size(); i++) {
				Material m = top.get(i);
				long n = st.units[m.index];
				double share = all > 0 ? (double) n / all : 0;
				slices.add(new Row.Slice(m.color + m.label, "§f" + TextUtil.fmt(n) + " §7(" + Math.round(share * 100) + "%, " + TextUtil.fmt(st.perHour(n)) + "/hr)", share, sliceColor(i)));
			}
			if (!misc.isEmpty()) {
				double share = all > 0 ? (double) miscUnits / all : 0;
				slices.add(new Row.Slice(miscLabel, "§f" + TextUtil.fmt(miscUnits) + " §7(" + Math.round(share * 100) + "%, " + TextUtil.fmt(st.perHour(miscUnits)) + "/hr)", share, MISC_COLOR));
			}
			rows.add(new Row.Pie(slices));
			rows.add(new Row.Title("Where items were collected"));
			String[] names = {"Inventory", "Sacks", "Material stash"};
			List<Row.Slice> sources = new ArrayList<>();
			for (int s = 0; s < totals.length && s < names.length; s++) {
				double share = all > 0 ? Math.max(0, (double) totals[s] / all) : 0;
				sources.add(new Row.Slice(names[s], "§f" + TextUtil.fmt(totals[s]) + " §7(" + Math.round(share * 100) + "%)", share, SOURCE_COLORS[s]));
			}
			rows.add(new Row.Pie(sources));
		} else {
			for (Material m : top) rows.add(sourceBar(st, m.color + m.label, st.units[m.index], st.bySource[m.index]));
			if (!misc.isEmpty()) rows.add(sourceBar(st, miscLabel, miscUnits, bySource(st, misc)));
			rows.add(new Row.Note("Bar colours: blue inventory, green sacks, gold material stash.", Theme.MUTED));
		}
		rows.add(miscSwitch());
		rows.add(new Row.Gap());
		float[] cols = {0.46f, 0.64f, 0.82f, 1f};
		rows.add(new Row.Table(new String[]{"Material", "Total", "Inventory", "Sacks", "Stash"}, cols, true));
		for (Material m : top) rows.add(sourceLine(m.color + m.label, st.units[m.index], st.bySource[m.index], cols));
		if (!misc.isEmpty()) {
			rows.add(sourceLine(miscLabel, miscUnits, bySource(st, misc), cols));
			if (Mod.cfg.showMiscItems) for (Material m : misc) rows.add(sourceLine("  " + m.color + m.label, st.units[m.index], st.bySource[m.index], cols));
		}
		if (unresolved > 0) {
			rows.add(new Row.Gap());
			rows.add(new Row.Note(TextUtil.fmt(unresolved) + " stash items are unresolved: the mod knows they arrived but not which material. Open /viewstash material to resolve them.", Theme.ACCENT));
		} else if (scope.kind() == ProfitScope.Kind.RUNNING && !Mod.TRACKER.hasStashBaseline()) {
			rows.add(new Row.Gap());
			rows.add(new Row.Note("Stash not read yet this session. Open /viewstash material once so overflow can be counted.", Theme.MUTED));
		}
		return rows;
	}

	/**
	 * Collection from saved sessions (3.77.0): their files keep totals but not where each item went
	 * (inventory, sacks, stash), so only amounts and rates show.
	 */
	static List<Row> collectionTotals(List<Row> rows, Stats st) {
		List<Material> top = top(st), misc = misc(st);
		long all = units(st, new ArrayList<>(List.of(MaterialRegistry.ALL)));
		rows.add(new Row.Cards(List.of(
				new Row.Card("Items", TextUtil.fmt(all), Theme.ACCENT),
				new Row.Card("Items per hour", TextUtil.fmt(st.perHour(all)), Theme.TEXT),
				new Row.Card("Active time", TextUtil.time(st.activeMs), Theme.TEXT))));
		rows.add(new Row.Note("Saved sessions keep totals only, so the inventory / sacks / stash split shows for the running session and lifetime.", Theme.MUTED));
		rows.add(new Row.Gap());
		float[] cols = {0.55f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Material", "Collected", "Per hour", "Coins"}, cols, true));
		for (Material m : top) rows.add(materialLine(st, m, "", cols));
		if (!misc.isEmpty()) {
			long n = units(st, misc);
			rows.add(new Row.Table(new String[]{"§7Misc (" + misc.size() + " drops)", TextUtil.fmt(n), TextUtil.fmt(st.perHour(n)),
					"§6" + TextUtil.fmt(coins(st, misc))}, cols, false));
			if (Mod.cfg.showMiscItems) for (Material m : misc) rows.add(materialLine(st, m, "  ", cols));
		}
		rows.add(miscSwitch());
		return rows;
	}

	/** Break Ticks page (3.2.0, Tige's request of 2026-11-22): every common block, at max Flow State. */
	static List<Row> breakTicks(long now) {
		dev.tige.coaltracker.profile.AccountSnapshot snap = dev.tige.coaltracker.profile.AccountReader.peek(Mod.cfg, Mod.PROFILE.currentId());
		return breakTicks(snap, now);
	}

	static List<Row> breakTicks(dev.tige.coaltracker.profile.AccountSnapshot snap, long now) {
		List<Row> rows = new ArrayList<>();
		double speed = snap == null ? -1 : snap.tickSpeed;
		double prof = snap == null ? -1 : snap.professionalSpeed;
		double arm = snap == null ? -1 : snap.strongArmSpeed;
		int flowLevel = snap == null ? -1 : snap.flowStateLevel;
		double flow = dev.tige.coaltracker.ticks.BreakTicks.flowStateMax(flowLevel);

		List<Row.Card> cards = new ArrayList<>();
		cards.add(new Row.Card("Speed", speed > 0 ? whole(speed) : "?", speed > 0 ? Theme.ACCENT : Theme.MUTED));
		cards.add(new Row.Card("Professional", prof >= 0 ? "+" + whole(prof) : "?", prof >= 0 ? Theme.TEXT : Theme.MUTED));
		cards.add(new Row.Card("Strong Arm", arm >= 0 ? "+" + whole(arm) : "?", arm >= 0 ? Theme.TEXT : Theme.MUTED));
		cards.add(new Row.Card("Flow State", flowLevel < 0 ? "?" : flowLevel == 0 ? "none" : "+" + whole(flow), flowLevel > 0 ? Theme.TEXT : Theme.MUTED));
		rows.add(new Row.Cards(cards));
		if (speed > 0) rows.add(new Row.Note("Speed read " + ago(now - snap.tickSpeedAt) + " holding " + snap.tickSpeedTool + ".", Theme.MUTED));
		else {
			rows.add(new Row.Note("Hold your drill for a few seconds without mining.", Theme.BAD));
			rows.add(new Row.Note("Mining Speed must be in the tab list Stats widget.", Theme.BAD));
		}
		if (snap == null || snap.hotmAt == 0) rows.add(new Row.Note("Open your HotM menu once to read Professional and Strong Arm.", Theme.BAD));
		else rows.add(new Row.Note("HotM read " + ago(now - snap.hotmAt) + (snap.professionalLevel > 0 ? ", Professional " + snap.professionalLevel : "")
				+ (snap.strongArmLevel > 0 ? ", Strong Arm " + snap.strongArmLevel : "") + ". Reopen the menu after upgrading.", Theme.MUTED));
		if (flowLevel < 0) rows.add(new Row.Note("Hold your mining tool to read its Flow State level.", Theme.BAD));

		dev.tige.coaltracker.ticks.BreakTicks.Bonus bonus = new dev.tige.coaltracker.ticks.BreakTicks.Bonus(prof, arm, flow);
		float[] edges = {0.48f, 0.62f, 0.82f, 1f}; // cell i is right-aligned at edges[i-1]
		for (String group : dev.tige.coaltracker.ticks.BreakTicks.GROUPS) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title(group));
			rows.add(new Row.Table(new String[]{"Block", "Strength", "Speed", "Ticks", "Next tick"}, edges, true));
			for (dev.tige.coaltracker.ticks.BreakTicks.Line l : dev.tige.coaltracker.ticks.BreakTicks.lines(group, speed, bonus)) {
				String ticks = l.ticks() < 0 ? "§7?" : l.ticks() == 1 ? "§ainstant" : (l.ticks() == 4 ? "§e" : "§f") + l.ticks() + " §7(" + String.format("%.2fs", l.seconds()) + ")";
				String next = l.ticks() < 0 ? "§7?" : l.speedToNext() < 0 ? "§7-" : "§7+" + whole(Math.ceil(l.speedToNext()));
				rows.add(new Row.Table(new String[]{l.block().name(), whole(l.block().strength()),
						Double.isNaN(l.speed()) ? "§7?" : whole(l.speed()), ticks, next}, edges, false));
			}
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Gem value per block"));
		gemValueRows(rows, snap, Integer.MAX_VALUE);
		rows.add(new Row.Gap());
		rows.add(new Row.Note("Speed: tab list + Professional (gems) + Strong Arm (metals) + full Flow State.", Theme.MUTED));
		rows.add(new Row.Note("Next tick: extra speed for one tick less. 4 ticks is the minimum before instant.", Theme.MUTED));
		rows.add(new Row.Note("Not added: Front Loaded, pets, Mining Speed Boost.", Theme.MUTED));
		rows.add(new Row.Note("Block strengths: SkyHanni repo, matching the wiki.", Theme.MUTED));
		return rows;
	}

	/**
	 * Gem value per block (idea M26, 4.0.0-beta.8, decisions GV1 to GV6): every gem ranked by coins
	 * per hour of nothing but breaking, with the Break Ticks speed, the tab list's fortune and
	 * Pristine, and today's price under the player's selling methods. An estimate: it is shown
	 * beside What to Mine's measured ranking, never inside it.
	 */
	static void gemValueRows(List<Row> rows, dev.tige.coaltracker.profile.AccountSnapshot snap, int limit) {
		double speed = snap == null ? -1 : snap.tickSpeed;
		double prof = snap == null ? -1 : snap.professionalSpeed;
		double arm = snap == null ? -1 : snap.strongArmSpeed;
		int flowLevel = snap == null ? -1 : snap.flowStateLevel;
		dev.tige.coaltracker.ticks.BreakTicks.Bonus bonus = new dev.tige.coaltracker.ticks.BreakTicks.Bonus(prof, arm,
				dev.tige.coaltracker.ticks.BreakTicks.flowStateMax(flowLevel));
		java.util.Map<String, String> tab = Mod.UTILS.tabStats();
		double mf = dev.tige.coaltracker.upgrade.GearSampler.read(tab, "Mining Fortune");
		double gf = dev.tige.coaltracker.upgrade.GearSampler.read(tab, "Gemstone Fortune");
		double pristine = dev.tige.coaltracker.upgrade.GearSampler.read(tab, "Pristine");
		double fortune = Double.isNaN(mf) && Double.isNaN(gf) ? Double.NaN : (Double.isNaN(mf) ? 0 : mf) + (Double.isNaN(gf) ? 0 : gf);
		List<dev.tige.coaltracker.ticks.GemValue.Line> lines = dev.tige.coaltracker.ticks.GemValue.ranked(speed, bonus, fortune, pristine, key -> {
			dev.tige.coaltracker.data.Material m = dev.tige.coaltracker.data.MaterialRegistry.byKey(key);
			return m == null ? 0 : Mod.PRICES.perUnit(m);
		});

		float[] edges = {0.42f, 0.60f, 0.78f, 1f}; // cell i is right-aligned at edges[i-1]
		rows.add(new Row.Table(new String[]{"Gem", "Per Rough", "Per block", "Break", "Coins/hr"}, edges, true));
		int shown = 0;
		for (dev.tige.coaltracker.ticks.GemValue.Line l : lines) {
			if (shown++ >= limit) break;
			int t = l.ticks().ticks();
			String brk = t < 0 ? "§7?" : t == 1 ? "§ainstant" : String.format("%.2fs", l.ticks().seconds());
			String perHour = Double.isNaN(l.perHour()) ? "§7?" : (shown == 1 ? "§a" : "§f") + TextUtil.fmt(l.perHour());
			rows.add(new Row.Table(new String[]{"§f" + shown + ". " + l.name(), l.price() > 0 ? String.format("%.2f", l.price()) : "§7?",
					Double.isNaN(l.perBlock()) ? "§7?" : TextUtil.fmt(l.perBlock()), brk, perHour}, edges, false));
		}
		String fortuneText = Double.isNaN(fortune) ? "no fortune in the tab list (counted as 0)"
				: "fortune " + whole(fortune) + (Double.isNaN(gf) ? " (Mining Fortune only; add Gemstone Fortune to the tab list Stats widget)" : " (Mining + Gemstone Fortune)");
		String pristineText = Double.isNaN(pristine) ? "no Pristine in the tab list (counted as 0)" : "Pristine " + String.format("%.1f", pristine);
		rows.add(new Row.Note("Per block: 4 Rough (3 to 5) x fortune x Pristine, " + fortuneText + ", " + pristineText + ".", Theme.MUTED));
		rows.add(new Row.Note("Only breaking time counts: walking, finding a vein and regrowth are not, so real rates are lower. Fortune and Pristine never change the order.", Theme.MUTED));
		rows.add(new Row.Note("Prices: today's, with your selling methods (" + Mod.priceLabel() + " unless a gem has its own). NPC prices follow Hypixel's items list.", Theme.MUTED));
		if (speed <= 0) rows.add(new Row.Note("No Mining Speed read yet: hold your drill for a few seconds without mining to rank by time.", Theme.BAD));
	}

	static void upgradeMethodRows(List<Row> rows, dev.tige.coaltracker.upgrade.UpgradeMath.Baseline b, boolean gems) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title(b.method()));
		if (b.sessions() == 0) {
			rows.add(new Row.Note("No " + b.method() + " sessions of a minute or more saved yet.", Theme.MUTED));
			return;
		}
		List<Row.Card> cards = new ArrayList<>();
		cards.add(new Row.Card("Coins/hr (" + b.sessions() + " sessions)", TextUtil.fmt(b.coinsPerHour()), Theme.ACCENT));
		cards.add(new Row.Card("Fortune", Double.isNaN(b.fortune()) ? "?" : TextUtil.fmt(b.fortune()), Theme.TEXT));
		cards.add(new Row.Card("Speed", Double.isNaN(b.speed()) ? "?" : TextUtil.fmt(b.speed()), Theme.TEXT));
		if (gems) cards.add(new Row.Card("Pristine", Double.isNaN(b.pristine()) ? "?" : String.format("%.1f", b.pristine()), Theme.TEXT));
		rows.add(new Row.Cards(cards));
		rows.add(new Row.Note("Fortune: " + b.fortuneSource() + ". Speed: " + b.speedSource() + (gems ? ". Pristine: " + b.pristineSource() : "") + ".", Theme.MUTED));

		if (!Double.isNaN(b.speed()) && !b.blockMix().isEmpty()) {
			float[] edges = {0.45f, 0.60f, 0.78f, 1f};
			rows.add(new Row.Table(new String[]{"Block", "Share", "Ticks now", "Next speed step"}, edges, true));
			List<dev.tige.coaltracker.upgrade.UpgradeMath.BlockLine> lines = dev.tige.coaltracker.upgrade.UpgradeMath.blockLines(b.blockMix(), b.speed(), 5);
			for (dev.tige.coaltracker.upgrade.UpgradeMath.BlockLine l : lines) {
				rows.add(new Row.Table(new String[]{l.name() + (l.confirmed() ? "" : " §8(unconfirmed)"),
						b.blockMixGuessed() ? "§7guess" : Math.round(l.share() * 100) + "%",
						l.ticks() == 1 ? "§ainstant" : String.valueOf(l.ticks()),
						l.nextSpeed() < 0 ? "§7none" : TextUtil.fmt(l.nextSpeed()) + " §7(+" + TextUtil.fmt(l.nextSpeed() - b.speed()) + ")"}, edges, false));
			}
			if (!lines.isEmpty() && lines.get(0).ticks() == 1) {
				rows.add(new Row.Note("You already break " + lines.get(0).name() + " instantly: more speed adds nothing for it.", Theme.GOOD));
			} else if (!lines.isEmpty() && lines.get(0).nextSpeed() > 0) {
				dev.tige.coaltracker.upgrade.UpgradeMath.Result r = dev.tige.coaltracker.upgrade.UpgradeMath.evaluate(b,
						new dev.tige.coaltracker.upgrade.UpgradeMath.Candidate(0, Math.ceil(lines.get(0).nextSpeed() - b.speed()), 0, 0));
				rows.add(new Row.KeyValue("Reaching the next " + lines.get(0).name() + " step", "§a+" + TextUtil.fmt(r.gainPerHour()) + " coins/hr"));
			}
		}
		if (!Double.isNaN(b.fortune())) {
			dev.tige.coaltracker.upgrade.UpgradeMath.Result r = dev.tige.coaltracker.upgrade.UpgradeMath.evaluate(b,
					new dev.tige.coaltracker.upgrade.UpgradeMath.Candidate(10, 0, 0, 0));
			rows.add(new Row.KeyValue("Each +10 Fortune", "§a+" + TextUtil.fmt(r.gainPerHour()) + " coins/hr"));
		}
		if (gems && !Double.isNaN(b.pristine()) && b.gemCoinShare() > 0) {
			dev.tige.coaltracker.upgrade.UpgradeMath.Result r = dev.tige.coaltracker.upgrade.UpgradeMath.evaluate(b,
					new dev.tige.coaltracker.upgrade.UpgradeMath.Candidate(0, 0, 1, 0));
			rows.add(new Row.KeyValue("Each +1 Pristine", "§a+" + TextUtil.fmt(r.gainPerHour()) + " coins/hr"));
		}
	}
}
