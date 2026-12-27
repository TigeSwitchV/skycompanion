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
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Afford, what to mine now and craft profit. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class MoneyPages {
	private MoneyPages() {}


	/** Wishlist entry clicked on the Hours to Afford page, or -1. */
	public static int selectedAfford = -1;

	/** Hours to Afford (idea E10, 3.41.0): wishlist, each skill's hours after the purse, and adding items from the search box. */
	static List<Row> afford(Actions actions) {
		List<Row> rows = new ArrayList<>();
		String q = actions == null ? "" : actions.query().trim();
		Double purse = dev.tige.coaltracker.afford.Afford.purseCoins();
		var pv = dev.tige.coaltracker.afford.Afford.purse();
		List<dev.tige.coaltracker.afford.AffordMath.Rate> rates = dev.tige.coaltracker.afford.Afford.rates();
		var fast = rates.isEmpty() ? null : rates.get(0);
		rows.add(new Row.Cards(List.of(
				new Row.Card("Purse", purse == null ? "–" : TextUtil.fmt(purse), Theme.ACCENT),
				new Row.Card("Fastest skill", fast == null ? "–" : fast.activity().label, Theme.TEXT),
				new Row.Card("Its coins per hour", fast == null ? "–" : TextUtil.fmt(fast.perHour()), Theme.TEXT))));
		if (purse == null) rows.add(new Row.Note("Purse not seen yet: join SkyBlock with the sidebar showing and it is read from the Purse line.", Theme.MUTED));
		else if (pv != null && System.currentTimeMillis() - pv.at > 10 * 60_000L) rows.add(new Row.Note("Purse as last seen " + agoText(System.currentTimeMillis() - pv.at) + ".", Theme.MUTED));
		if (!q.isEmpty()) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title("Add to the list"));
			double amount = TextUtil.parseAmount(q);
			if (amount > 0) {
				rows.add(new Row.Pick(new String[]{"§a+ §f" + TextUtil.fmt(amount) + " coins", "§6" + TextUtil.fmt(amount), ""}, new float[]{0.75f, 1f}, false, () -> {
					dev.tige.coaltracker.afford.Afford.addAmount(amount);
					if (actions != null) actions.clearQuery();
				}));
			}
			var repo = dev.tige.coaltracker.itemlist.ItemList.repo();
			List<dev.tige.coaltracker.itemlist.RepoItem> found = amount > 0 ? List.of()
					: dev.tige.coaltracker.itemlist.ItemSearch.filter(repo.listed(), q, null, null, dev.tige.coaltracker.itemlist.ItemSearch.Sort.NAME,
					it -> 0, false);
			int shown = 0;
			for (var it : found) {
				if (shown >= 8) break;
				double price = dev.tige.coaltracker.afford.Afford.price(it.priceId());
				if (Double.isNaN(price)) continue;
				shown++;
				double need = dev.tige.coaltracker.afford.AffordMath.needed(price, purse);
				boolean on = dev.tige.coaltracker.afford.Afford.find(it.priceId()) != null;
				rows.add(new Row.Pick(new String[]{(on ? "§a✔ " : "§a+ ") + it.name(), "§6" + TextUtil.fmt(price),
						fast == null ? "" : "§e" + dev.tige.coaltracker.afford.AffordMath.hoursText(dev.tige.coaltracker.afford.AffordMath.hours(need, fast.perHour()))},
						new float[]{0.75f, 1f}, false, () -> {
					if (!on) dev.tige.coaltracker.afford.Afford.toggle(it.priceId(), it.name());
					if (actions != null) actions.clearQuery();
				}));
			}
			if (amount <= 0 && shown == 0) rows.add(new Row.Note(repo.size() == 0 ? "The item list is still loading." : "No priced item matches \"" + q + "\". Only Bazaar and Auction House items have a price.", Theme.MUTED));
			else rows.add(new Row.Note("Click one to add it. Type a number like 250m to add a coin amount instead.", Theme.MUTED));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Your list"));
		List<dev.tige.coaltracker.afford.AffordItem> list = Mod.cfg.affordList;
		if (list.isEmpty()) {
			rows.add(new Row.Note("Nothing on the list yet. Type an item name or a coin amount in the search box above, or hover an item in the item list and press A.", Theme.MUTED));
		} else {
			float[] cols = {0.56f, 0.78f, 1f};
			rows.add(new Row.Table(new String[]{"Item", "Price", "Still need", fast == null ? "Hours" : fast.activity().label}, cols, true));
			if (selectedAfford >= list.size()) selectedAfford = -1;
			for (int i = 0; i < list.size(); i++) {
				var e = list.get(i);
				int index = i;
				double cost = dev.tige.coaltracker.afford.Afford.cost(e);
				boolean known = !Double.isNaN(cost);
				double need = known ? dev.tige.coaltracker.afford.AffordMath.needed(cost, purse) : Double.NaN;
				String fastest = !known ? "§8no price" : need <= 0 ? "§ain purse" : fast == null ? "§8no rate"
						: "§e" + dev.tige.coaltracker.afford.AffordMath.hoursText(dev.tige.coaltracker.afford.AffordMath.hours(need, fast.perHour()));
				rows.add(new Row.Pick(new String[]{e.name, known ? "§6" + TextUtil.fmt(cost) : "§8?", known ? (need <= 0 ? "§a0" : "§f" + TextUtil.fmt(need)) : "", fastest},
						cols, i == selectedAfford, () -> selectedAfford = selectedAfford == index ? -1 : index));
				if (i == selectedAfford) {
					if (known && need > 0) {
						if (rates.isEmpty()) rows.add(new Row.Note("No saved session of 15 minutes or more yet, so there is no rate.", Theme.MUTED));
						for (var r : rates)
							rows.add(new Row.KeyValue("  " + r.activity().label + " §8(" + TextUtil.fmt(r.perHour()) + "/h, " + r.sessions() + (r.sessions() == 1 ? " session)" : " sessions)"),
									"§e" + dev.tige.coaltracker.afford.AffordMath.hoursText(dev.tige.coaltracker.afford.AffordMath.hours(need, r.perHour()))));
					}
					String src = dev.tige.coaltracker.afford.Afford.priceSource(e.id);
					if (!e.isAmount()) rows.add(new Row.Note(src.isEmpty() ? "No live price right now: showing the last price seen." : src.equals("Bazaar") ? "Price: Bazaar instant-buy." : "Price: lowest BIN on the Auction House.", Theme.MUTED));
					List<Row.Button> btns = new ArrayList<>();
					if (known && need > 0) btns.add(new Row.Button("Make coin goal", saving(() -> {
						var g = dev.tige.coaltracker.afford.Afford.makeGoal(e);
						if (g != null) dev.tige.coaltracker.afford.Afford.lastGoalNote = "Added a pinned coin goal: " + Goals.title(g) + ". It shows on the HUD and the Goals page.";
					})));
					btns.add(new Row.Button("Remove", saving(() -> {
						Mod.cfg.affordList.remove(index);
						selectedAfford = -1;
					})));
					rows.add(new Row.Buttons(btns));
				}
			}
			if (dev.tige.coaltracker.afford.Afford.lastGoalNote != null) rows.add(new Row.Note("§a" + dev.tige.coaltracker.afford.Afford.lastGoalNote, Theme.MUTED));
			rows.add(new Row.Note("Last column: hours of your fastest skill. Click an entry to see every skill, make a coin goal or remove it.", Theme.MUTED));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Toggle("\"Afford\" line in item list tooltips", Mod.cfg.affordTooltip, saving(() -> Mod.cfg.affordTooltip = !Mod.cfg.affordTooltip)));
		rows.add(new Row.Note("Hours are active hours at each skill's average coins per hour over its last " + dev.tige.coaltracker.afford.AffordMath.SESSIONS
				+ " sessions of 15 minutes or more. Still need = price minus your purse (your bank is not counted). Prices: Bazaar instant-buy, else lowest BIN.", Theme.MUTED));
		rows.add(new Row.Note("A coin goal counts coins the mod tracks from now on, and its time left uses mining sessions like other coin goals.", Theme.MUTED));
		return rows;
	}

	static String agoText(long ms) {
		long m = ms / 60_000;
		if (m < 60) return m + " min ago";
		if (m < 48 * 60) return m / 60 + " h ago";
		return m / 1440 + " days ago";
	}

	/** The second goal time (A19, MR2): the same goal at your rate from only the sessions with, or without, the Mining Fiesta. */
	private static void fiestaTime(List<Row> rows, Goal g, Goals.Context ctx, Goals.Progress p, dev.tige.coaltracker.mayor.Terms.Fiesta want, String label) {
		Goals.Progress alt = Goals.alternative(g, ctx, p, s -> MayorRows.fiesta(s) == want, dev.tige.coaltracker.mayor.Terms.fiesta(ctx.now(), ctx.now()) == want);
		if (alt == null) return;
		String date = Goals.date(alt, ctx.now());
		int n = alt.rate().sessions();
		rows.add(new Row.Note(label + ": §f" + Goals.eta(g, alt) + (date.isEmpty() ? "" : " §7" + date) + " §7(" + TextUtil.fmt(alt.perHour()) + "/hr, your last "
				+ (n == 1 ? "session" : n + " sessions") + " like that)", Theme.MUTED));
	}

	static List<Row> goals() {
		List<Row> rows = new ArrayList<>();
		List<Goal> goals = Mod.cfg.goals;
		rows.add(new Row.Title("Your goals"));
		if (goals.isEmpty()) rows.add(new Row.Note("No goals yet. Set one below, or with /skycompanion goal add <amount> <material or coins> [lifetime|collection].", Theme.MUTED));
		float[] cols = {0.5f, 0.6f, 1f};
		Goals.Context ctx = Goals.live();
		long now = ctx.now();
		List<Goals.Progress> progress = new ArrayList<>(goals.size());
		for (Goal g : goals) progress.add(Goals.progress(g, ctx));
		if (goals.size() > 1) rows.add(new Row.Dropdown("Order", List.of("Soonest first", "Order added"), Mod.cfg.goalsSoonestFirst ? 0 : 1,
				i -> {
					Mod.cfg.goalsSoonestFirst = i == 0;
					Mod.cfg.save();
				}));
		List<Integer> order = new ArrayList<>();
		if (Mod.cfg.goalsSoonestFirst) order.addAll(Goals.soonestFirst(goals, progress));
		else for (int i = 0; i < goals.size(); i++) order.add(i);
		dev.tige.coaltracker.data.Activity goalSkill = ProfitPages.activityOf(skillFilter());
		int hiddenGoals = 0;
		for (int i : order) {
			Goal g = goals.get(i);
			if (!ProfitPages.goalShown(g, goalSkill)) {
				hiddenGoals++;
				continue;
			}
			Goals.Progress p = progress.get(i);
			int index = i;
			String date = Goals.date(p, now);
			boolean skill = g.isSkill();
			rows.add(new Row.Pick(new String[]{(g.pinned ? "§e★ §f" : "") + Goals.title(g) + scopeTag(g),
					p.known() ? (p.approx() ? "§e~" : "") + TextUtil.fmt(p.have()) : "§e?", p.known() ? Math.round(p.fraction() * 100) + "%" : "",
					(p.done() ? "§a" : p.known() ? "§f" : "§e") + Goals.eta(g, p) + (date.isEmpty() || skill ? "" : " §7" + date)},
					cols, i == selectedGoal, () -> selectedGoal = selectedGoal == index ? -1 : index));
			rows.add(new Row.Bar("", "", new double[]{p.fraction()}, new int[]{p.done() ? Theme.GOOD : Theme.ACCENT}));
			fiestaTime(rows, g, ctx, p, dev.tige.coaltracker.mayor.Terms.Fiesta.OFF, "Without Mining Fiesta");
			if (i == selectedGoal) fiestaTime(rows, g, ctx, p, dev.tige.coaltracker.mayor.Terms.Fiesta.ON, "With Mining Fiesta");
			if (i == selectedGoal) {
				String rate = Goals.rateText(p);
				if (skill) {
					rows.add(new Row.Note(rate.isEmpty() ? "No average yet: open /skills again after you play (time left uses the XP you gain per day between visits)."
							: "Average " + rate + " (between your visits to /skills)." + (date.isEmpty() ? "" : " Reached " + date + "."), Theme.MUTED));
					String st = Goals.skillText(g, p);
					if (!st.isEmpty()) rows.add(new Row.Note(st + ".", Theme.MUTED));
					if (p.approx()) rows.add(new Row.Note("§eThe XP needed shown in the menu did not match the XP table, so the total may be a little off.", Theme.MUTED));
					continue;
				}
				boolean byDays = p.rate().byDays() || (g.isCollection() && dev.tige.coaltracker.collections.CollectionCounter.counts(g.collectionId()));
				rows.add(new Row.Note(rate.isEmpty() ? (byDays ? "No average yet: pick some up and it starts counting." : "No average yet: mine some of it for at least a minute.") : "Average " + rate + ".", Theme.MUTED));
				if (p.hoursPerDay() > 0) rows.add(new Row.Note(String.format(byDays ? "You spend about %.1fh a day collecting it lately." : "You mine about %.1fh a day lately.", p.hoursPerDay()), Theme.MUTED));
				String tier = Goals.tierText(g, p);
				if (!tier.isEmpty()) rows.add(new Row.Note(tier + ".", Theme.MUTED));
				if (p.approx()) rows.add(new Row.Note("§e~ The total is " + Goals.APPROX_HINT + ".", Theme.MUTED));
			}
		}
		if (hiddenGoals > 0) rows.add(new Row.Note(hiddenGoals + (hiddenGoals == 1 ? " goal belongs" : " goals belong") + " to another skill. Pick All skills at the top of the sidebar to see every goal.", Theme.MUTED));
		if (selectedGoal >= 0 && selectedGoal < goals.size()) {
			int index = selectedGoal;
			Goal sel = goals.get(index);
			rows.add(new Row.Buttons(List.of(
					new Row.Button(sel.pinned ? "Unpin from HUD" : "Pin to HUD", saving(() -> Goals.togglePin(Mod.cfg.goals, sel))),
					new Row.Button("Remove goal", saving(() -> {
						Mod.cfg.goals.remove(index);
						selectedGoal = -1;
					})))));
		}
		if (!goals.isEmpty()) {
			rows.add(new Row.Note("Columns: amount so far, progress, hours of mining left, rough date (skills: days left).", Theme.MUTED));
			rows.add(new Row.Note("Time left uses your average over your last " + Goals.RATE_SESSIONS + " sessions that mined it (other collections: last "
					+ dev.tige.coaltracker.collections.CollectionCounter.RATE_DAYS + " days you collected it).", Theme.MUTED));
			rows.add(new Row.Note("Mining goals show a second time without Cole's Mining Fiesta when some of those sessions had it on.", Theme.MUTED));
			rows.add(new Row.Note("§e~§7 = rounded total from a skill's collection overview: open the item's own menu for the exact number.", Theme.MUTED));
			rows.add(new Row.Note("The date assumes your usual hours a day (last " + Goals.DAY_WINDOW_DAYS + " days). Click a goal to pin or remove it.", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Add a goal"));
		List<Integer> choices = goalChoices();
		if (!choices.contains(draftWhat)) draftWhat = -1;
		if (draftWhat < 0 && draftScope == 2) draftScope = 0;
		List<String> whatNames = new ArrayList<>(choices.size());
		for (int c : choices) whatNames.add(c < 0 ? "Coins" : MaterialRegistry.ALL[c].label);
		rows.add(new Row.Dropdown("What", whatNames, choices.indexOf(draftWhat), i -> {
			draftWhat = choices.get(i);
			if (draftWhat < 0 && draftScope == 2) draftScope = 0;
		}));
		List<String> amounts = new ArrayList<>(GOAL_AMOUNTS.length);
		for (double a : GOAL_AMOUNTS) amounts.add(TextUtil.fmt(a));
		rows.add(new Row.Dropdown("How much", amounts, draftAmount, i -> draftAmount = i));
		if (draftScope > 1) draftScope = 0;
		rows.add(new Row.Dropdown("Counted as", List.of(SCOPES).subList(0, 2), draftScope, i -> draftScope = i));
		rows.add(new Row.Buttons(List.of(new Row.Button("Add goal", saving(() -> {
			Goal g;
			if (draftScope == 2 && draftWhat >= 0) {
				String id = Goals.collectionIdFor(MaterialRegistry.ALL[draftWhat]);
				if (id == null) return;
				g = Goal.collection(id, GOAL_AMOUNTS[draftAmount]);
			} else {
				g = new Goal(draftWhat < 0 ? Goal.COINS : MaterialRegistry.ALL[draftWhat].key, GOAL_AMOUNTS[draftAmount], draftScope == 1);
			}
			if (Goals.pinned(Mod.cfg.goals) == null) g.pinned = true; // the first goal goes on the HUD
			Mod.cfg.goals.add(g);
		})))));
		collectionGoalRows(rows);
		skillGoalRows(rows);
		return rows;
	}

	// ---- What to mine (3.57.0, idea M19) -----------------------------------------------------------

	static final java.util.Set<String> mineNowOpen = new java.util.HashSet<>();
	static final List<Integer> MINE_NOW_SESSIONS = List.of(3, 5, 10, 20, 50);
	static final List<Integer> MINE_NOW_MINUTES = List.of(1, 5, 10, 20, 30);

	/** The ranking for the page, the Home card and the chat command, worked out again only when something it reads changes. */
	public static List<dev.tige.coaltracker.analytics.MineNow.Entry> mineNowRanking() {
		return MineNowCache.get();
	}

	static List<Row> mineNow(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		rows.add(new Row.Note("Your own amounts per hour from your last " + cfg.mineNowSessions + " sessions of each, priced at today's prices with your selling methods ("
				+ Mod.priceLabel() + " unless a material has its own). Other drops keep the value they had; drill fuel and other costs are taken off. This profile only.", Theme.MUTED));
		rows.add(new Row.Dropdown("Rows", List.of("Main material (Ruby, Coal, Mithril...)", "Mining method (Gemstones, Coal...)"), cfg.mineNowByMethod ? 1 : 0,
				saving(i -> cfg.mineNowByMethod = i == 1)));
		rows.add(new Row.Dropdown("Sessions per row", labelsOf(MINE_NOW_SESSIONS, n -> "Last " + n), Math.max(0, MINE_NOW_SESSIONS.indexOf(cfg.mineNowSessions)),
				saving(i -> cfg.mineNowSessions = MINE_NOW_SESSIONS.get(i))));
		rows.add(new Row.Dropdown("Leave out sessions under", labelsOf(MINE_NOW_MINUTES, n -> n + " min"), Math.max(0, MINE_NOW_MINUTES.indexOf(cfg.mineNowMinMinutes)),
				saving(i -> cfg.mineNowMinMinutes = MINE_NOW_MINUTES.get(i))));
		if (Mod.PRICES.bazaar.fetchedAt() == 0) {
			rows.add(new Row.Note("No Bazaar prices yet. Join SkyBlock and they load within a minute.", Theme.BAD));
			return rows;
		}
		if (!Mod.HISTORY.loaded()) {
			rows.add(new Row.Note("Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		List<dev.tige.coaltracker.analytics.MineNow.Entry> rank = mineNowRanking();
		rows.add(new Row.Gap());
		if (rank.isEmpty()) {
			rows.add(new Row.Note("No mining sessions of " + cfg.mineNowMinMinutes + " minutes or more saved on this profile yet.", Theme.MUTED));
			gemEstimate(rows);
			return rows;
		}
		var top = rank.get(0);
		rows.add(new Row.Cards(List.of(
				new Row.Card("Best right now", top.label(), Theme.ACCENT),
				new Row.Card("Today per hour", TextUtil.fmt(top.todayPerHour()), Theme.GOOD).from(Sources.mineNow(top)),
				new Row.Card(rank.size() > 1 ? "Ahead of " + rank.get(1).label() : "Only one ranked", rank.size() > 1 ? "+" + TextUtil.fmt(top.todayPerHour() - rank.get(1).todayPerHour()) + "/h" : "–", Theme.TEXT))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Ranked by coins per hour today (click for what each one drops)"));
		float[] edges = {0.30f, 0.45f, 0.57f, 0.73f, 1f};
		rows.add(new Row.Table(new String[]{"What", "Today /h", "When mined /h", "Change", "Sessions", "Usually on"}, edges, true));
		boolean few = false, unpriced = false, fiesta = false;
		int i = 0;
		for (var e : rank) {
			i++;
			boolean open = mineNowOpen.contains(e.key());
			few |= e.sessions() < 3;
			unpriced |= e.unpriced();
			fiesta |= e.fiesta() > 0;
			String name = "§f" + i + ". " + e.label() + (e.sessions() < 3 ? " §7*" : "") + (e.unpriced() ? " §e!" : "") + (e.fiesta() > 0 ? " §dF" : "");
			rows.add(new Row.Pick(new String[]{name, profitText(e.todayPerHour()), "§7" + TextUtil.fmt(e.thenPerHour()), changeText(e.change()),
					e.sessions() + " §7(" + petHours(e.activeMs()) + ")", e.island() == null ? "§7–" : e.island()}, edges, open, () -> {
				if (!mineNowOpen.remove(e.key())) mineNowOpen.add(e.key());
			}).from(Sources.mineNow(e)));
			if (!open) continue;
			int shown = 0;
			for (var p : e.parts()) {
				if (shown++ >= 8) break;
				rows.add(new Row.Table(new String[]{"    " + p.material().label + " §7" + TextUtil.fmt(p.unitsPerHour()) + "/h",
						TextUtil.fmt(p.todayPerHour()), "§7" + TextUtil.fmt(p.thenPerHour()), changeText(p.thenPerHour() > 0 ? p.todayPerHour() / p.thenPerHour() - 1 : Double.NaN),
						"§7" + Mod.PRICES.bestSource(p.material()), ""}, edges, false));
			}
			if (e.otherPerHour() > 0) rows.add(new Row.Table(new String[]{"    Other drops §7(old value)", TextUtil.fmt(e.otherPerHour()), "§7" + TextUtil.fmt(e.otherPerHour()), "", "", ""}, edges, false));
			if (e.expensesPerHour() > 0) rows.add(new Row.Table(new String[]{"    Costs (fuel...)", "§c-" + TextUtil.fmt(e.expensesPerHour()), "§7-" + TextUtil.fmt(e.expensesPerHour()), "", "", ""}, edges, false));
			if (e.fiesta() > 0) rows.add(new Row.Note("    §dF§7 " + (e.fiesta() == e.sessions() ? "All " + e.sessions() : e.fiesta() + " of the " + e.sessions())
					+ (e.sessions() == 1 ? " session" : " sessions") + " had the Mining Fiesta on.", Theme.MUTED));
			rows.add(new Row.Note("    Last mined " + ago(e.lastStartedAt(), now) + ".", Theme.MUTED));
		}
		rows.add(new Row.Gap());
		if (few) rows.add(new Row.Note("* fewer than 3 sessions: one lucky or bad session moves this a lot.", Theme.MUTED));
		if (unpriced) rows.add(new Row.Note("! something it drops has no price today, so it counts at the value it had when mined.", Theme.MUTED));
		if (fiesta) rows.add(new Row.Note("F some of its sessions had the Mining Fiesta on (more items per block), so without it expect less. Click the row for how many; History has your rates by mayor.", Theme.MUTED));
		rows.add(new Row.Note("Your rates come from your gear and buffs when you mined it, so an upgrade since then is not counted. Events (Mining Fiesta, Sky Mall) in those sessions are, so a group mined mostly during an event can look better than it usually is.", Theme.MUTED));
		gemEstimate(rows);
		return rows;
	}

	/** M26 (decision GV1): gems by breaking speed, kept apart from the measured ranking above and labelled an estimate. */
	private static void gemEstimate(List<Row> rows) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Gems by breaking speed (estimate, not your sessions)"));
		MiningPages.gemValueRows(rows, dev.tige.coaltracker.profile.AccountReader.peek(Mod.cfg, Mod.PROFILE.currentId()), 5);
		rows.add(new Row.Note("All 12 gems are on the Break Ticks page.", Theme.MUTED));
	}

	static List<String> labelsOf(List<Integer> values, java.util.function.IntFunction<String> label) {
		List<String> out = new ArrayList<>(values.size());
		for (int v : values) out.add(label.apply(v));
		return out;
	}

	static String changeText(double f) {
		if (Double.isNaN(f)) return "§7–";
		return (f >= 0 ? "§a+" : "§c") + String.format("%.0f%%", f * 100);
	}

	/** Holds the ranking so the page does not work it out every frame. */
	static final class MineNowCache {
		private static List<dev.tige.coaltracker.analytics.MineNow.Entry> list = List.of();
		private static String key = "";
		private static long at = 0;

		static synchronized List<dev.tige.coaltracker.analytics.MineNow.Entry> get() {
			Config cfg = Mod.cfg;
			long now = System.currentTimeMillis();
			String k = Mod.HISTORY.version() + "|" + dev.tige.coaltracker.analytics.OddSessions.stamp() + "|" + dev.tige.coaltracker.mayor.Terms.stamp() + "|" + Mod.PRICES.bazaar.fetchedAt() + "|" + cfg.mineNowSessions + "|" + cfg.mineNowMinMinutes + "|"
					+ cfg.mineNowByMethod + "|" + Mod.PROFILE.currentId() + "|" + cfg.priceMode + "|" + cfg.priceModeByMaterial + "|" + cfg.sellExactByMaterial
					+ "|" + cfg.sellFromByMaterial + "|" + cfg.skipFlawedGems + "|" + cfg.bazaarTaxPercent;
			if (k.equals(key) && now - at < 60_000) return list;
			List<dev.tige.coaltracker.analytics.SessionSummary> mine = dev.tige.coaltracker.goals.Goals.forProfile(Mod.HISTORY.sessions(), Mod.PROFILE.currentId(), Mod.PROFILE.legacyId());
			list = dev.tige.coaltracker.analytics.MineNow.rank(mine, Mod.PRICES::perUnit, new dev.tige.coaltracker.analytics.MineNow.Settings(
					cfg.mineNowSessions, cfg.mineNowMinMinutes * 60_000L,
					cfg.mineNowByMethod ? dev.tige.coaltracker.analytics.MineNow.GroupBy.METHOD : dev.tige.coaltracker.analytics.MineNow.GroupBy.MATERIAL),
					s -> MayorRows.fiesta(s) == dev.tige.coaltracker.mayor.Terms.Fiesta.ON);
			key = k;
			at = now;
			return list;
		}
	}

	/** Chat lines for /skycompanion mine: the top five and their change. */
	public static List<String> mineNowLines() {
		List<String> out = new ArrayList<>();
		if (Mod.PRICES.bazaar.fetchedAt() == 0) {
			out.add("§7[SkyCompanion] No Bazaar prices yet. Join SkyBlock and try again in a minute.");
			return out;
		}
		if (!Mod.HISTORY.loaded()) {
			out.add("§7[SkyCompanion] Still reading your saved sessions. Try again in a moment.");
			return out;
		}
		List<dev.tige.coaltracker.analytics.MineNow.Entry> rank = mineNowRanking();
		if (rank.isEmpty()) {
			out.add("§7[SkyCompanion] No mining sessions of " + Mod.cfg.mineNowMinMinutes + " minutes or more saved on this profile yet.");
			return out;
		}
		out.add("§6[SkyCompanion] §fWhat to mine now §7(your rates x today's prices)");
		int i = 0;
		for (var e : rank) {
			if (i++ >= 5) break;
			out.add(" §e" + i + ". §f" + e.label() + " §a" + TextUtil.fmt(e.todayPerHour()) + "/h " + changeText(e.change()) + " §7vs when mined, "
					+ e.sessions() + " session" + (e.sessions() == 1 ? "" : "s") + (e.island() == null ? "" : ", " + e.island()));
		}
		out.add("§7Full list: /skycompanion > Mining > What to Mine");
		return out;
	}

	// ---- craft profit (3.31.0, idea E13) -----------------------------------------------------------

	static final java.util.Set<String> craftOpen = new java.util.HashSet<>();

	/** Preview only (S27): the Bait Boxes list opened. */
	public static void previewBaitBoxes() {
		craftOpen.add("bait");
		craftOpen.add("bait:BOX_OF_FISHING_BAIT_WHALE");
	}
	static final List<Long> CRAFT_VOLUMES = List.of(0L, 100L, 1_000L, 10_000L, 100_000L);

	static String craftSrc(dev.tige.coaltracker.crafts.CraftPrices.Source s) {
		return switch (s) {
			case AUCTION -> " §7(AH)";
			case NPC -> " §7(NPC)";
			case CRAFT -> " §b(craft)";
			case SHOP -> " §b(NPC shop)";
			default -> "";
		};
	}

	static List<Row> craftProfit(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		boolean stock = cfg.craftFromStock;
		String buy = "INSTABUY".equals(cfg.craftBuy) ? "Bazaar instabuy" : "Bazaar buy order";
		rows.add(new Row.Note((stock ? "From your stock: ingredients count at what they would sell for (" + Mod.priceLabel() + "), so profit says whether crafting beats selling them. "
				: "Ingredients at " + buy + (cfg.craftSubCraft ? ", or crafted / bought from an NPC when that is cheaper" : "") + ". ")
				+ "Output at " + Mod.priceLabel() + " after " + trim(cfg.bazaarTaxPercent) + "% Bazaar tax"
				+ (cfg.craftBazaarOnly ? "" : "; Auction House items use the lowest BIN after AH fees"
				+ (dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fetchedAt() > 0 ? " (" + ago(now - dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fetchedAt()) + ")" : " (not read yet)"))
				+ "; the NPC price wins when it pays more.", Theme.MUTED));
		rows.add(new Row.Dropdown("Show", List.of("Best crafts to buy and make", "What I can make from my stock"), stock ? 1 : 0, saving(i -> {
			cfg.craftFromStock = i == 1;
			dev.tige.coaltracker.crafts.Crafts.rerank();
		})));
		if (dev.tige.coaltracker.itemlist.ItemList.repo().size() == 0) {
			rows.add(new Row.Note("Recipes come from the item list, which is not downloaded yet (" + dev.tige.coaltracker.itemlist.ItemList.status() + ").", Theme.BAD));
			craftSettings(rows, stock);
			return rows;
		}
		if (Mod.PRICES.bazaar.fetchedAt() == 0) {
			rows.add(new Row.Note("No Bazaar prices yet. Join SkyBlock and they load within a minute.", Theme.BAD));
			craftSettings(rows, stock);
			return rows;
		}
		List<dev.tige.coaltracker.crafts.CraftPrices.Rank> rank = dev.tige.coaltracker.crafts.Crafts.ranking();
		dev.tige.coaltracker.crafts.CraftPrices cp = dev.tige.coaltracker.crafts.Crafts.prices();
		rows.add(new Row.Gap());
		if (stock) {
			double total = 0;
			for (var k : rank) if (k.profit() > 0) total += k.profit() * k.stockCrafts();
			rows.add(new Row.Cards(List.of(
					new Row.Card("Craftable recipes", String.valueOf(rank.size()), Theme.TEXT),
					new Row.Card("Gain if all crafted", rank.isEmpty() ? "–" : TextUtil.fmt(total), Theme.ACCENT))));
			if (dev.tige.coaltracker.backpacks.StorageMemory.STORE.pages(Mod.PROFILE.currentId()).isEmpty() && dev.tige.coaltracker.sacks.Sacks.STORE.sacks(Mod.PROFILE.currentId()).isEmpty())
				rows.add(new Row.Note("Nothing remembered yet. Open your sacks, Ender Chest and backpacks once so the mod knows what you own.", Theme.BAD));
		}
		if (!stock) baitBoxes(rows);
		rows.add(new Row.Title(stock ? "Made from your stock (click for ingredients)" : "Best crafts right now (click for ingredients)"));
		float[] edges = stock ? new float[]{0.46f, 0.58f, 0.70f, 0.80f, 0.89f, 1f} : new float[]{0.46f, 0.58f, 0.70f, 0.80f, 0.89f, 1f};
		rows.add(new Row.Table(stock ? new String[]{"Item", "Ingredients", "Sells for", "Gain", "Times", "Total"}
				: new String[]{"Item", "Cost", "Sells for", "Profit", "Margin", "Sold/wk"}, edges, true));
		int shown = 0;
		for (var k : rank) {
			if (shown++ >= 60) break;
			String key = "craft:" + k.kind() + ":" + k.id();
			boolean open = craftOpen.contains(key);
			String name = (k.count() > 1 ? TextUtil.fmt(k.count()) + "x " : "") + k.name() + craftSrc(k.sellSource())
					+ (k.kind() == dev.tige.coaltracker.crafts.CraftPrices.Kind.SHOP ? " §e[shop]" : "")
					+ (k.unlock() == dev.tige.coaltracker.crafts.CraftPrices.Unlock.UNKNOWN ? " §7?" : k.unlock() == dev.tige.coaltracker.crafts.CraftPrices.Unlock.LOCKED ? " §c(locked)" : "");
			String last;
			if (stock) last = profitText(k.profit() * k.stockCrafts());
			else {
				long w = cp.weekly(k.volume());
				last = w < 0 ? "§7–" : TextUtil.fmt(w);
			}
			rows.add(new Row.Pick(new String[]{name, TextUtil.fmt(k.cost()), TextUtil.fmt(k.value()), profitText(k.profit()),
					stock ? TextUtil.fmt(k.stockCrafts()) : (Double.isNaN(k.margin()) ? "§7–" : (k.margin() >= 0 ? "§a" : "§c") + Math.round(k.margin() * 100) + "%"), last}, edges, open, () -> {
				if (!craftOpen.remove(key)) craftOpen.add(key);
			}));
			if (!open) continue;
			if (k.shopNpc() != null) rows.add(new Row.KeyValue("    Sold by", k.shopNpc()));
			for (var l : k.lines()) {
				String what = l.source() == dev.tige.coaltracker.crafts.CraftPrices.Source.COINS ? "    Coins" : "    " + TextUtil.fmt(l.amount()) + "x " + l.name() + craftSrc(l.source());
				rows.add(new Row.Table(new String[]{what, TextUtil.fmt(l.coins()), "", "", "", ""}, edges, false));
			}
			var need = k.kind() == dev.tige.coaltracker.crafts.CraftPrices.Kind.CRAFT ? craftNeed(k.id()) : null;
			if (need != null) rows.add(new Row.Note("    Needs " + need.collection() + " " + dev.tige.coaltracker.collections.CollectionCatalog.roman(need.tier())
					+ (k.unlock() == dev.tige.coaltracker.crafts.CraftPrices.Unlock.UNKNOWN ? " (open that collection menu once so the mod knows your tier)" : ""), Theme.MUTED));
		}
		if (rank.isEmpty()) rows.add(new Row.Note(stock ? "Nothing you own makes a recipe with a price on both sides." : "No recipe has a price on both sides with these settings.", Theme.MUTED));
		rows.add(new Row.Note("(craft) = cheaper to craft than to buy, (NPC shop) = cheaper from an NPC, (AH) = Auction House lowest BIN (thin, slow to sell), "
				+ "(NPC) = sells best to an NPC. ? = the recipe needs a collection tier the mod has not read. Sold/wk = items sold on the Bazaar last week on your selling side. "
				+ "NPC shops limit how many you can buy a day. Read only: nothing is crafted, bought or clicked.", Theme.MUTED));
		craftSettings(rows, stock);
		return rows;
	}

	/** Bait Boxes (S27, 4.0.0-beta.38): craft a box, or buy the bait in it? One line, a click lists every box. */
	private static void baitBoxes(List<Row> rows) {
		var order = dev.tige.coaltracker.crafts.Crafts.baitBoxes(dev.tige.coaltracker.crafts.CraftPrices.Buy.BUY_ORDER);
		var insta = dev.tige.coaltracker.crafts.Crafts.baitBoxes(dev.tige.coaltracker.crafts.CraftPrices.Buy.INSTABUY);
		if (order.isEmpty()) return;
		boolean instabuy = dev.tige.coaltracker.crafts.Crafts.buyMode() == dev.tige.coaltracker.crafts.CraftPrices.Buy.INSTABUY;
		float[] edges = {0.46f, 0.62f, 0.81f, 1f};
		boolean all = craftOpen.contains("bait");
		rows.add(new Row.Title("Bait Boxes: craft one or buy the bait? (click for every box)"));
		rows.add(new Row.Pick(new String[]{"Crafting is cheaper for", "", "", "",
				"§f" + dev.tige.coaltracker.crafts.BaitBoxes.craftWins(order) + " of " + order.size() + " §7with buy orders, §f"
						+ dev.tige.coaltracker.crafts.BaitBoxes.craftWins(insta) + " of " + insta.size() + " §7with instabuy"}, edges, all, () -> {
			if (!craftOpen.remove("bait")) craftOpen.add("bait");
		}));
		if (all) {
			rows.add(new Row.Table(new String[]{"Bait in the box", "Craft the box", "Buy the bait", "Crafting saves", "Buy the box"}, edges, true));
			for (var b : instabuy ? insta : order) {
				String key = "bait:" + b.id();
				boolean open = craftOpen.contains(key), locked = b.unlock() == dev.tige.coaltracker.crafts.CraftPrices.Unlock.LOCKED;
				rows.add(new Row.Pick(new String[]{TextUtil.fmt(b.count()) + "x " + b.bait() + (b.unlock() == dev.tige.coaltracker.crafts.CraftPrices.Unlock.UNKNOWN ? " §7?" : ""),
						locked ? "§clocked" : coinsOr(b.craft()), coinsOr(b.buyBait()), profitText(b.saves()), coinsOr(b.buyBox())}, edges, open, () -> {
					if (!craftOpen.remove(key)) craftOpen.add(key);
				}));
				if (!open) continue;
				for (var l : b.lines())
					rows.add(new Row.Table(new String[]{"    " + TextUtil.fmt(l.amount()) + "x " + l.name() + craftSrc(l.source()), coinsOr(l.coins()), "", "", ""}, edges, false));
				var need = craftNeed(b.id());
				if (need != null && b.unlock() != dev.tige.coaltracker.crafts.CraftPrices.Unlock.OPEN)
					rows.add(new Row.Note("    Needs " + need.collection() + " " + dev.tige.coaltracker.collections.CollectionCatalog.roman(need.tier())
							+ (locked ? "" : " (open that collection menu once so the mod knows your tier)"), Theme.MUTED));
			}
			rows.add(new Row.Note("At " + (instabuy ? "Bazaar instabuy" : "Bazaar buy order") + " prices (\"Buy ingredients with\" in the settings below). – = no price"
					+ (Mod.cfg.craftMinWeekly > 0 ? ", or fewer than " + TextUtil.fmt(Mod.cfg.craftMinWeekly) + " a week traded" : "") + ".", Theme.MUTED));
		}
		rows.add(new Row.Gap());
	}

	static void craftSettings(List<Row> rows, boolean stock) {
		Config cfg = Mod.cfg;
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Settings"));
		rows.add(new Row.Dropdown("Recipes", List.of("Crafting and NPC shops", "Crafting only", "NPC shops only"),
				cfg.craftCrafts && cfg.craftShops ? 0 : cfg.craftCrafts ? 1 : 2, saving(i -> {
			cfg.craftCrafts = i != 2;
			cfg.craftShops = i != 1;
			dev.tige.coaltracker.crafts.Crafts.rerank();
		})));
		if (!stock) rows.add(new Row.Dropdown("Buy ingredients with", List.of("Bazaar buy order", "Bazaar instabuy"), "INSTABUY".equals(cfg.craftBuy) ? 1 : 0, saving(i -> {
			cfg.craftBuy = i == 1 ? "INSTABUY" : "BUY_ORDER";
			dev.tige.coaltracker.crafts.Crafts.rerank();
		})));
		int vi = Math.max(0, CRAFT_VOLUMES.indexOf(cfg.craftMinWeekly));
		rows.add(new Row.Dropdown("Hide Bazaar items selling under", List.of("Off", "100 a week", "1,000 a week", "10,000 a week", "100,000 a week"), vi, saving(i -> {
			cfg.craftMinWeekly = CRAFT_VOLUMES.get(i);
			dev.tige.coaltracker.crafts.Crafts.rerank();
		})));
		if (!stock) rows.add(new Row.Toggle("Craft ingredients when that is cheaper than buying them", cfg.craftSubCraft, saving(() -> cfg.craftSubCraft = !cfg.craftSubCraft)));
		rows.add(new Row.Toggle("Include Auction House items (lowest BIN, often misleading)", !cfg.craftBazaarOnly, saving(() -> cfg.craftBazaarOnly = !cfg.craftBazaarOnly)));
		rows.add(new Row.Dropdown("Locked recipes", List.of("Show", "Hide", "Hide, and unknown ones too"),
				!cfg.craftHideLocked ? 0 : cfg.craftHideUnknown ? 2 : 1, saving(i -> {
					cfg.craftHideLocked = i > 0;
					cfg.craftHideUnknown = i == 2;
				})));
		rows.add(new Row.Note("Unknown: recipes whose collection the mod has never read from the Collections menu.", Theme.MUTED));
		rows.add(new Row.Toggle("Craft cost and profit in item list tooltips", cfg.craftTooltip, saving(() -> cfg.craftTooltip = !cfg.craftTooltip)));
	}

	static dev.tige.coaltracker.crafts.CraftUnlock.Need craftNeed(String id) {
		for (var r : dev.tige.coaltracker.itemlist.ItemList.repo().recipesFor(id))
			if (r instanceof dev.tige.coaltracker.itemlist.Recipe.Crafting c) {
				var n = dev.tige.coaltracker.crafts.CraftUnlock.parse(c.text());
				if (n != null) return n;
			}
		return null;
	}
}
