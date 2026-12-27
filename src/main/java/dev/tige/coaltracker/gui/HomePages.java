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

/** Home page cards. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class HomePages {
	private HomePages() {}


	// ---- Home (V9, 3.49.0) -------------------------------------------------------------------------

	/** Development only: the Home page shows made-up values (3.49.0 preview, never set in a normal game). */
	public static boolean homePreview = false;

	/** The Home page: the chosen cards, then "Add a card" and Reset. */
	static List<Row> home(long now) {
		List<Row> rows = new ArrayList<>();
		List<HomeCard> cards = HomeLayout.cards(Mod.cfg.homeCards);
		List<Row.Tile> tiles = new ArrayList<>(cards.size());
		for (HomeCard c : cards) tiles.add(homePreview ? previewTile(c) : tile(c, now));
		if (tiles.isEmpty()) rows.add(new Row.Note("No cards on Home. Add one below.", Theme.MUTED));
		else rows.add(new Row.Home(tiles));
		rows.add(new Row.Gap());
		List<HomeCard> missing = HomeLayout.missing(Mod.cfg.homeCards);
		if (!missing.isEmpty()) {
			List<String> names = new ArrayList<>();
			names.add("Pick one");
			for (HomeCard c : missing) names.add(c.title);
			rows.add(new Row.Dropdown("Add a card", names, 0, i -> {
				if (i <= 0 || i > missing.size()) return;
				Mod.cfg.homeCards = HomeLayout.add(Mod.cfg.homeCards, missing.get(i - 1));
				Mod.cfg.save();
			}));
			rows.add(new Row.Note("Cards you can add: " + String.join(", ", titles(missing)) + ".", Theme.MUTED));
		}
		rows.add(new Row.Buttons(List.of(new Row.Button("Reset cards", () -> {
			Mod.cfg.homeCards = null;
			Mod.cfg.save();
		}))));
		rows.add(new Row.Note("Drag a card to move it, click it to open its page, and hover it for the × that removes it. Reset brings back the starting six.", Theme.MUTED));
		return rows;
	}

	static List<String> titles(List<HomeCard> cards) {
		List<String> out = new ArrayList<>();
		for (HomeCard c : cards) out.add(c.title);
		return out;
	}

	static Row.Tile simple(HomeCard c, String value, int color, String sub) {
		return new Row.Tile(c, value, color, sub, Double.NaN, "", null);
	}

	static Row.Tile ringed(HomeCard c, String value, int color, String sub, double fraction) {
		double f = Math.max(0, Math.min(1, fraction));
		return new Row.Tile(c, value, color, sub, f, Math.round(f * 100) + "%", null);
	}

	/** One card's numbers, read from the same shared data its page uses. Never calculates on its own beyond picking. */
	/** One Home card's value, for the SkyCompanion title and pause screens (3.92.0). */
	public static Row.Tile tileFor(HomeCard c, long now) {
		return tile(c, now);
	}

	static Row.Tile tile(HomeCard c, long now) {
		try {
			return switch (c) {
				case COINS_TODAY -> {
					String live = Mod.sessions == null ? null : Mod.sessions.id();
					double coins = HomeLayout.coinsToday(Mod.COMPARE.sessions(), live, live == null ? 0 : Mod.TRACKER.session.coins, now, java.time.ZoneId.systemDefault());
					yield simple(c, TextUtil.fmt(coins), Theme.ACCENT, Mod.COMPARE.loaded() ? "Since midnight, every skill" : "Reading saved sessions...")
							.from(() -> dev.tige.coaltracker.analytics.NumberSource.today(Mod.PRICES.bazaar.fetchedAt(), now));
				}
				case COINS_HOUR -> {
					Stats st = Mod.TRACKER.session;
					String act = Mod.sessions == null ? "" : Mod.sessions.activity().label + " · ";
					yield new Row.Tile(c, TextUtil.fmt(st.perHour(st.coins)), Theme.ACCENT, act + TextUtil.time(st.activeMs) + " tracked",
							Double.NaN, "", dev.tige.coaltracker.hud.HudText.spark()).from(Sources.coins(st, "The session running now.", true, true));
				}
				case GOAL -> {
					Goal g = Goals.pinned(Mod.cfg.goals);
					if (g == null) yield simple(c, "None pinned", Theme.MUTED, "Pin one on the Goals page");
					var p = Goals.progress(g, Goals.live());
					String title = Goals.hudTitle(g);
					if (!p.known()) yield simple(c, "?", Theme.WARN, Goals.unknownHint(g));
					if (p.done()) yield ringed(c, "Reached!", Theme.GOOD, title, 1);
					String date = Goals.date(p, now);
					String value = p.etaMs() >= 0 ? Goals.eta(g, p) : date.isEmpty() ? "No rate yet" : date;
					yield ringed(c, (p.approx() ? "~" : "") + value, Theme.TEXT, title + (p.etaMs() >= 0 && !date.isEmpty() ? " · " + date : ""), p.fraction());
				}
				case COOKIE -> {
					var b = dev.tige.coaltracker.buffs.Buffs.BOOK;
					yield switch (b.cookieState()) {
						case ACTIVE -> {
							long left = b.cookieLeft(now);
							if (left < 0) yield simple(c, "Active", Theme.GOOD, "Open /effects for the time left");
							yield simple(c, dev.tige.coaltracker.buffs.BuffText.shortTime(left), left <= dev.tige.coaltracker.buffs.BuffBook.HOUR ? Theme.BAD : left <= 86_400_000L ? Theme.WARN : Theme.GOOD, "Left on your cookie");
						}
						case NOT_ACTIVE -> simple(c, "Not active", Theme.BAD, "No Booster Cookie running");
						case UNKNOWN -> simple(c, "?", Theme.MUTED, "Shows once you join SkyBlock");
					};
				}
				case NEXT_EVENT -> {
					var office = dev.tige.coaltracker.calendar.EventCalendar.office();
					var list = dev.tige.coaltracker.calendar.Schedule.upcoming(now, office);
					dev.tige.coaltracker.calendar.Schedule.Occurrence pick = null, first = null;
					for (var o : list) {
						if (o.event().wholeTerm()) continue;
						if (first == null) first = o;
						if (Mod.cfg.eventLeads.containsKey(o.event().name())) {
							pick = o;
							break;
						}
					}
					if (pick == null) pick = first;
					if (pick == null) yield simple(c, "–", Theme.MUTED, "No events coming up");
					String name = TextUtil.strip(dev.tige.coaltracker.calendar.EventCalendar.describe(pick, now));
					String when = pick.ongoing(now) ? "Now, ends in " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(pick.end() - now)
							: "In " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(pick.start() - now) + " · " + dev.tige.coaltracker.calendar.EventCalendar.localTime(pick.start(), now);
					yield simple(c, name, pick.ongoing(now) ? Theme.GOOD : Theme.TEXT, when);
				}
				case DAILIES -> {
					var all = dev.tige.coaltracker.dailies.Dailies.statuses(now);
					if (all.isEmpty()) yield simple(c, "–", Theme.MUTED, "All dailies are switched off");
					int done = 0;
					for (var s : all) if (s.done()) done++;
					String reset = "Reset in " + dev.tige.coaltracker.dailies.DailyBook.shortTime(dev.tige.coaltracker.dailies.DailyText.nextReset(now) - now);
					yield ringed(c, done + " of " + all.size() + " done", done == all.size() ? Theme.GOOD : Theme.TEXT, reset, done / (double) all.size());
				}
				case SESSION -> {
					Row.Card st = status();
					yield simple(c, TextUtil.time(Mod.TRACKER.session.activeMs), Theme.TEXT, st.value());
				}
				case LIFETIME -> simple(c, TextUtil.fmt(Mod.lifetimeView().coins), Theme.ACCENT, Mod.lifetimeView() == Mod.TRACKER.profileLifetime ? "This profile, all time" : "All time");
				case EFFICIENCY -> {
					if (!Mod.miningSession()) yield simple(c, "–", Theme.MUTED, "Shows while you mine");
					var t = Mod.ACTIVITY;
					long[] ms = t.msByType(now);
					long total = 0;
					for (long v : ms) total += v;
					long active = ms[dev.tige.coaltracker.efficiency.ActivityType.ACTIVE_MINING.ordinal()];
					var mm = t.method.get();
					Double eff = dev.tige.coaltracker.efficiency.EfficiencyCalculator.methodEfficiencyPercent(t.methodMs(mm), total, mm);
					Double up = dev.tige.coaltracker.efficiency.EfficiencyCalculator.share(active, total);
					yield simple(c, dev.tige.coaltracker.efficiency.EfficiencyText.pct(eff), Theme.GOOD, "Uptime " + dev.tige.coaltracker.efficiency.EfficiencyText.pct(up));
				}
				case COLEWEIGHT -> {
					if (!dev.tige.coaltracker.coleweight.CwLive.known()) yield simple(c, "Not synced", Theme.WARN, "Run /skycompanion cw sync");
					Stats st = Mod.TRACKER.session;
					double session = dev.tige.coaltracker.coleweight.CwLive.rates.isEmpty() ? 0 : dev.tige.coaltracker.coleweight.CwLive.session(st.units);
					yield simple(c, String.format(java.util.Locale.ROOT, "%,.2f", dev.tige.coaltracker.coleweight.CwLive.total()), 0xFFD58CFF,
							String.format(java.util.Locale.ROOT, "%,.2f", st.perHour(session)) + " per hour");
				}
				case PET -> {
					var pt = dev.tige.coaltracker.pets.Pets.TRACKER;
					var r = pt.current();
					if (r == null) yield simple(c, "No pet out", Theme.MUTED, "Shows once the tab list names it");
					String head = r.name() + " " + r.level();
					if (pt.currentMax()) yield simple(c, head, Theme.TEXT, "Max level");
					double f = pt.levelFraction();
					String sub = r.hasXp() ? "Next level " + dev.tige.coaltracker.pets.Pets.eta(pt.msFor(pt.xpToNext())) : "No XP line in the tab list";
					yield f >= 0 ? ringed(c, head, Theme.TEXT, sub, f) : simple(c, head, Theme.TEXT, sub);
				}
				case MAYOR -> {
					var s = dev.tige.coaltracker.mayor.Mayors.shown(now);
					if (s.mayor() == null) yield simple(c, "?", Theme.MUTED, "Shows once you join SkyBlock");
					yield simple(c, s.mayor(), Theme.ACCENT, s.minister() == null ? "Minister not known" : "Minister " + s.minister());
				}
				case SACKS -> {
					String profile = Mod.PROFILE.currentId();
					int n = dev.tige.coaltracker.sacks.Sacks.STORE.sacks(profile).size();
					if (n == 0) yield simple(c, "–", Theme.MUTED, "Open a sack to read it");
					yield simple(c, TextUtil.fmt(dev.tige.coaltracker.sacks.Sacks.overall(profile)), Theme.ACCENT, n + " sack" + (n == 1 ? "" : "s") + " read");
				}
				case MINIONS -> {
					var all = dev.tige.coaltracker.minions.Minions.all(Mod.PROFILE.currentId());
					if (all.isEmpty()) yield simple(c, "–", Theme.MUTED, "Open a minion to read it");
					int full = 0;
					long soonest = Long.MAX_VALUE;
					String name = "";
					for (var m : all.values()) {
						var n = dev.tige.coaltracker.minions.Minions.now(m, now);
						if (n == null) continue;
						if (n.full() || (n.fillsAt() > 0 && n.fillsAt() <= now)) full++;
						else if (n.fillsAt() > now && n.fillsAt() < soonest) {
							soonest = n.fillsAt();
							name = m.type + " " + roman(m.tier);
						}
					}
					if (full > 0) yield simple(c, full + " full", Theme.BAD, soonest == Long.MAX_VALUE ? "Empty them on your island" : "Next: " + name + " in " + until(soonest - now));
					if (soonest == Long.MAX_VALUE) yield simple(c, "–", Theme.MUTED, "Fill times not known yet");
					yield simple(c, until(soonest - now), Theme.TEXT, name);
				}
				case MINE_NOW -> {
					List<dev.tige.coaltracker.analytics.MineNow.Entry> rank = mineNowRanking();
					if (rank.isEmpty()) yield simple(c, "–", Theme.MUTED, Mod.HISTORY.loaded() ? "Mine for 10 minutes to rank it" : "Reading saved sessions...");
					var top = rank.get(0);
					yield simple(c, top.label(), Theme.ACCENT, TextUtil.fmt(top.todayPerHour()) + "/h at today's prices");
				}
				case WHAT_NOW -> WhatNowPages.tile(c, now);
				case RESETS -> {
					var list = dev.tige.coaltracker.calendar.Resets.upcoming(now, dev.tige.coaltracker.buffs.Buffs.BOOK.cookieLeft(now));
					var first = list.get(0);
					String sub = first.kind().label;
					if (list.size() > 1) sub += " · then " + list.get(1).kind().label + " in " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(list.get(1).at() - now);
					long left = first.at() - now;
					yield simple(c, dev.tige.coaltracker.calendar.EventCalendar.shortTime(left), left <= 3_600_000L ? Theme.WARN : Theme.TEXT, sub);
				}
			};
		} catch (RuntimeException e) {
			// A card must never break the page: show it empty instead.
			return simple(c, "–", Theme.MUTED, "Not available");
		}
	}

	/** Made-up values for the preview client. */
	static Row.Tile previewTile(HomeCard c) {
		return switch (c) {
			case COINS_TODAY -> simple(c, "38.4M", Theme.ACCENT, "Since midnight, every skill");
			case COINS_HOUR -> new Row.Tile(c, "4.21M", Theme.ACCENT, "Mining · 1h 42m tracked", Double.NaN, "",
					new double[]{3.1, 3.6, 3.4, 4.0, 3.9, 4.3, 4.1, 4.6, 4.2, 4.4, 4.21});
			case GOAL -> ringed(c, "41h 12m", Theme.TEXT, "1.00B Coal · Dec 9", 0.62);
			case COOKIE -> simple(c, "3d 4h", Theme.GOOD, "Left on your cookie");
			case NEXT_EVENT -> simple(c, "Mining Fiesta", Theme.TEXT, "In 2h 10m · 7:20 PM");
			case DAILIES -> ringed(c, "3 of 5 done", Theme.TEXT, "Reset in 6h 48m", 0.6);
			case SESSION -> simple(c, "1h 42m", Theme.TEXT, "Tracking");
			case LIFETIME -> simple(c, "2.94B", Theme.ACCENT, "All time");
			case EFFICIENCY -> simple(c, "71.5%", Theme.GOOD, "Uptime 88.0%");
			case COLEWEIGHT -> simple(c, "2,418.33", 0xFFD58CFF, "12.40 per hour");
			case PET -> ringed(c, "Scatha 87", Theme.TEXT, "Next level 1h 5m", 0.35);
			case MAYOR -> simple(c, "Cole", Theme.ACCENT, "Minister Diana");
			case SACKS -> simple(c, "212M", Theme.ACCENT, "14 sacks read");
			case MINIONS -> simple(c, "5h 20m", Theme.TEXT, "Snow XI");
			case MINE_NOW -> simple(c, "Ruby", Theme.ACCENT, "8.42M/h at today's prices");
			case RESETS -> simple(c, "6h 48m", Theme.TEXT, "Daily reset · then Election over in 1d 2h");
			case WHAT_NOW -> simple(c, "Collect 3 forges", Theme.ACCENT, "2.5M · then mine Ruby");
		};
	}

	static Stats stats() {
		return Mod.cfg.showLifetime ? Mod.lifetimeView() : Mod.TRACKER.session;
	}
}
