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
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Fishing and foraging pages. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class SkillPages {
	private SkillPages() {}


	// ---- History per skill (3.13.0, Tige's request of 2026-11-26) -------------------------------
	// Fishing earns far less per hour than mining, so every average is worked out inside one skill.
	// Only the Account History page puts skills side by side, and it never blends their rates.

	static final dev.tige.coaltracker.data.Activity FISH = dev.tige.coaltracker.data.Activity.FISHING;

	/** Saved sessions of one skill other than the one running now, newest first. */
	static List<SessionSummary> pastOf(dev.tige.coaltracker.data.Activity a) {
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		List<SessionSummary> list = new ArrayList<>();
		for (SessionSummary s : Mod.HISTORY.sessionsOf(a)) if (!s.id().equals(current)) list.add(s);
		return list;
	}

	static List<Row> fishingAnalytics() {
		List<Row> rows = new ArrayList<>();
		boolean fishingNow = Mod.sessions != null && Mod.sessions.activity() == FISH;
		List<SessionSummary> past = pastOf(FISH);
		Analytics.Bests bests = Analytics.bests(past);
		Stats st = Mod.TRACKER.session;
		if (fishingNow) {
			List<SessionManager.Sample> samples = Mod.sessions.samples();
			long[] t = new long[samples.size()];
			double[] coins = new double[samples.size()];
			for (int i = 0; i < t.length; i++) {
				t[i] = samples.get(i).activeMs();
				coins[i] = samples.get(i).coins();
			}
			double[] rate = Analytics.rateSeries(t, coins);
			rows.add(new Row.Cards(List.of(
					new Row.Card("Coins/hr, last 2 min", TextUtil.fmt(rate.length == 0 ? 0 : rate[rate.length - 1]), Theme.ACCENT),
					new Row.Card("Coins/hr, session", TextUtil.fmt(st.perHour(st.coins)), Theme.ACCENT),
					new Row.Card("Sea creatures/hr", TextUtil.fmt(st.perHour(Mod.FISHING.seaCreatures())), Theme.BLUE),
					new Row.Card("Best coins/hr", bests.coinsPerHour() == null ? "none yet" : TextUtil.fmt(bests.coinsPerHour().coinsPerHour()), Theme.GOOD))));
			double top = 0;
			for (double d : rate) top = Math.max(top, d);
			rows.add(new Row.Gap());
			rows.add(new Row.Graph("Coins per hour over this fishing session (two-minute average)", "peak " + TextUtil.fmt(top), rate, ProfitPages.skillColor(dev.tige.coaltracker.data.Activity.FISHING)).at(walls(samples, 1), tail(t, 1)));
		} else {
			rows.add(new Row.Note("You are not fishing right now. Live numbers show here while a fishing session runs.", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Compared with earlier fishing sessions"));
		float[] cols = {0.5f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"", "Coins/hr", "Items/hr", "Sea creatures/hr"}, cols, true));
		if (fishingNow) {
			long items = 0;
			for (long u : st.units) items += u;
			rows.add(new Row.Table(new String[]{"This session", "§6" + TextUtil.fmt(st.perHour(st.coins)), TextUtil.fmt(st.perHour(items)), "§b" + TextUtil.fmt(st.perHour(Mod.FISHING.seaCreatures()))}, cols, false));
		}
		if (!past.isEmpty()) {
			SessionSummary prev = past.get(0);
			rows.add(new Row.Table(new String[]{"Previous (" + prev.when() + ")", "§6" + TextUtil.fmt(prev.coinsPerHour()), TextUtil.fmt(prev.itemsPerHour()),
					"§b" + TextUtil.fmt(prev.fishingPerHour("seaCreatures"))}, cols, false));
			List<SessionSummary> last = past.subList(0, Math.min(10, past.size()));
			Analytics.Average avg = Analytics.average(last);
			long sc = 0, ms = 0;
			for (SessionSummary x : last) {
				sc += x.fishing("seaCreatures");
				ms += x.activeMs();
			}
			rows.add(new Row.Table(new String[]{"Average of last " + avg.sessions(), "§6" + TextUtil.fmt(avg.coinsPerHour()), TextUtil.fmt(avg.itemsPerHour()),
					"§b" + TextUtil.fmt(ms < 10_000 ? 0 : sc / (ms / 3_600_000.0))}, cols, false));
		} else {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No earlier fishing sessions saved yet." : "Reading saved sessions...", Theme.MUTED));
		}

		SkillTotals t = totals(Mod.HISTORY.sessionsOf(FISH));
		if (t.sessions() > 0) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title("All fishing sessions"));
			rows.add(new Row.KeyValue("Fishing time", TextUtil.time(t.activeMs())));
			rows.add(new Row.KeyValue("Coins", "§6" + TextUtil.fmt(t.coins()) + " §7(" + TextUtil.fmt(t.perHour()) + "/hr)"));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Fishing personal bests"));
		addBest(rows, "Highest coins per hour", bests.coinsPerHour(), s -> TextUtil.fmt(s.coinsPerHour()) + "/hr");
		addBest(rows, "Most coins in a session", bests.coins(), s -> TextUtil.fmt(s.coins()));
		addBest(rows, "Most items in a session", bests.items(), s -> TextUtil.fmt(s.items()));
		addBest(rows, "Longest session", bests.longest(), s -> TextUtil.time(s.activeMs()));
		rows.add(new Row.Note("Only fishing sessions count here. Rate records need at least five minutes of fishing; the running session counts once saved.", Theme.MUTED));
		return rows;
	}

	/** A method name with a colour. */
	static String methodText(dev.tige.coaltracker.data.MiningMethod m) {
		return switch (m) {
			case COAL -> "§f" + m.label;
			case GEMSTONES -> "§d" + m.label;
			case MITHRIL -> "§b" + m.label;
			case GLACITE -> "§3" + m.label;
			case OTHER -> "§a" + m.label;
			case MIXED -> "§e" + m.label;
			case UNLABELED -> "§7" + m.label;
		};
	}

	// ---- Foraging (3.14.0, Tige's request of 2026-11-26, idea S5) --------------------------------

	static final dev.tige.coaltracker.data.Activity FORAGE = dev.tige.coaltracker.data.Activity.FORAGING;

	/** Units of foraging logs in a units array (logs only, not gift items or honeycomb). */
	static long logUnits(long[] units) {
		long n = 0;
		for (Material m : MaterialRegistry.ALL) if (m.activity == FORAGE && m.key.endsWith("_LOG")) n += units[m.index];
		return n;
	}

	static List<Row> foragingAnalytics() {
		List<Row> rows = new ArrayList<>();
		boolean foragingNow = Mod.sessions != null && Mod.sessions.activity() == FORAGE;
		List<SessionSummary> past = pastOf(FORAGE);
		Analytics.Bests bests = Analytics.bests(past);
		Stats st = Mod.TRACKER.session;
		dev.tige.coaltracker.foraging.ForagingTracker f = Mod.FORAGING;
		if (foragingNow) {
			List<SessionManager.Sample> samples = Mod.sessions.samples();
			long[] t = new long[samples.size()];
			double[] coins = new double[samples.size()];
			for (int i = 0; i < t.length; i++) {
				t[i] = samples.get(i).activeMs();
				coins[i] = samples.get(i).coins();
			}
			double[] rate = Analytics.rateSeries(t, coins);
			rows.add(new Row.Cards(List.of(
					new Row.Card("Coins/hr, last 2 min", TextUtil.fmt(rate.length == 0 ? 0 : rate[rate.length - 1]), Theme.ACCENT),
					new Row.Card("Coins/hr, session", TextUtil.fmt(st.perHour(st.coins)), Theme.ACCENT),
					new Row.Card("Logs/hr", TextUtil.fmt(st.perHour(logUnits(st.units))), Theme.GOOD),
					new Row.Card("Trees/hr", TextUtil.fmt(st.perHour(f.trees())), Theme.GOOD))));
			if (f.trees() > 0) {
				rows.add(new Row.KeyValue("Trees this session", TextUtil.fmt(f.trees()) + " §7(" + countList(f.byTree(), 4) + ")"));
				rows.add(new Row.KeyValue("Your share of each tree", String.format(java.util.Locale.ROOT, "%.0f%% on average", f.averagePercent())));
			}
			if (f.whispers() > 0) rows.add(new Row.KeyValue("Whispers", TextUtil.fmt(f.whispers()) + " §7(" + TextUtil.fmt(st.perHour(f.whispers())) + "/hr)"));
			if (f.reward("Forest Essence") > 0) rows.add(new Row.KeyValue("Forest Essence", TextUtil.fmt(f.reward("Forest Essence")) + " §7(" + TextUtil.fmt(st.perHour(f.reward("Forest Essence"))) + "/hr)"));
			if (!f.bonusDrops().isEmpty()) rows.add(new Row.KeyValue("Bonus drops", countList(f.bonusDrops(), 4)));
			if (!f.creatures().isEmpty()) rows.add(new Row.KeyValue("Creatures that appeared", countList(f.creatures(), 4)));
			double top = 0;
			for (double d : rate) top = Math.max(top, d);
			rows.add(new Row.Gap());
			rows.add(new Row.Graph("Coins per hour over this foraging session (two-minute average)", "peak " + TextUtil.fmt(top), rate, ProfitPages.skillColor(dev.tige.coaltracker.data.Activity.FORAGING)).at(walls(samples, 1), tail(t, 1)));
		} else {
			rows.add(new Row.Note("You are not foraging right now. Live numbers show here once you break a log on Galatea or in Torrhus Canyon.", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Compared with earlier foraging sessions"));
		float[] cols = {0.5f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"", "Coins/hr", "Logs/hr", "Trees/hr"}, cols, true));
		if (foragingNow) {
			rows.add(new Row.Table(new String[]{"This session", "§6" + TextUtil.fmt(st.perHour(st.coins)), TextUtil.fmt(st.perHour(logUnits(st.units))), "§a" + TextUtil.fmt(st.perHour(f.trees()))}, cols, false));
		}
		if (!past.isEmpty()) {
			SessionSummary prev = past.get(0);
			rows.add(new Row.Table(new String[]{"Previous (" + prev.when() + ")", "§6" + TextUtil.fmt(prev.coinsPerHour()),
					TextUtil.fmt(prev.hours() > 0 ? logUnits(prev.units()) / prev.hours() : 0), "§a" + TextUtil.fmt(prev.foragingPerHour("trees"))}, cols, false));
			List<SessionSummary> last = past.subList(0, Math.min(10, past.size()));
			Analytics.Average avg = Analytics.average(last);
			long tr = 0, lg = 0, ms = 0;
			for (SessionSummary x : last) {
				tr += x.foraging("trees");
				lg += logUnits(x.units());
				ms += x.activeMs();
			}
			double h = ms / 3_600_000.0;
			rows.add(new Row.Table(new String[]{"Average of last " + avg.sessions(), "§6" + TextUtil.fmt(avg.coinsPerHour()),
					TextUtil.fmt(ms < 10_000 ? 0 : lg / h), "§a" + TextUtil.fmt(ms < 10_000 ? 0 : tr / h)}, cols, false));
		} else {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No earlier foraging sessions saved yet." : "Reading saved sessions...", Theme.MUTED));
		}

		SkillTotals t = totals(Mod.HISTORY.sessionsOf(FORAGE));
		if (t.sessions() > 0) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title("All foraging sessions"));
			rows.add(new Row.KeyValue("Foraging time", TextUtil.time(t.activeMs())));
			rows.add(new Row.KeyValue("Coins", "§6" + TextUtil.fmt(t.coins()) + " §7(" + TextUtil.fmt(t.perHour()) + "/hr)"));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Foraging personal bests"));
		addBest(rows, "Highest coins per hour", bests.coinsPerHour(), s -> TextUtil.fmt(s.coinsPerHour()) + "/hr");
		addBest(rows, "Most coins in a session", bests.coins(), s -> TextUtil.fmt(s.coins()));
		addBest(rows, "Most items in a session", bests.items(), s -> TextUtil.fmt(s.items()));
		addBest(rows, "Longest session", bests.longest(), s -> TextUtil.time(s.activeMs()));
		rows.add(new Row.Note("Only foraging sessions count here. Rate records need at least five minutes of foraging; the running session counts once saved.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Foraging settings"));
		rows.add(settingsLink(SystemPages.TAB_TRACKING, "When the session ends"));
		rows.add(new Row.Note("Tracked on: " + String.join(", ", Mod.cfg.foragingAreas) + ". Only logs you break there start foraging; warping does not end it.", Theme.MUTED));
		return rows;
	}

	static String since(dev.tige.coaltracker.fishing.FishingBook.TrophyRow r, int tier) {
		long n = r.since()[tier];
		if (r.known()[tier]) return TextUtil.fmt(n);
		if (n == 0) return "–";
		return TextUtil.fmt(n) + "+";
	}

	/** Rare creatures offered as switches on the Fishing Luck page, besides any creature already caught. */
	static final List<String> LUCK_CANDIDATES = List.of("Lord Jawbus", "Thunder", "Plhlegblast", "Ragnarok", "Fiery Scuttler", "Taurus", "Fire Eel");

	static List<Row> fishingLuck(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		String p = dev.tige.coaltracker.fishing.FishingLuck.profile();
		dev.tige.coaltracker.fishing.FishingBook book = dev.tige.coaltracker.fishing.FishingLuck.BOOK;
		long total = book.seaCreatures(p);
		long started = book.startedAt(p);
		boolean fishingNow = Mod.sessions != null && Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.FISHING;
		long sessionSc = fishingNow ? Mod.FISHING.seaCreatures() : 0;
		rows.add(new Row.Cards(List.of(
				new Row.Card("Sea creatures", TextUtil.fmt(total), Theme.ACCENT),
				new Row.Card("This session", fishingNow ? TextUtil.fmt(sessionSc) : "–", Theme.TEXT),
				new Row.Card("Tracking since", started == 0 ? "–" : dev.tige.coaltracker.fishing.FishingLuck.ago(started, now), Theme.MUTED))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Rare creatures you follow"));
		float[] edges = {0.42f, 0.61f, 0.80f, 1f};
		rows.add(new Row.Table(new String[]{"Creature", "Caught", "Your rate", "Since last", "Last, ago"}, edges, true));
		for (String name : cfg.luckCreatures) {
			var l = book.creature(p, name);
			String rate = l.count() > 0 ? (l.count() < 3 ? "§7" : "") + "1 in " + TextUtil.fmt(l.average()) : "§7–";
			double d = l.dryness();
			String vc = Double.isNaN(d) ? "§7" : d < 1 ? "§a" : d < 2 ? "§e" : "§c";
			rows.add(new Row.Table(new String[]{"§d" + name, TextUtil.fmt(l.count()), rate, vc + TextUtil.fmt(l.since()) + (l.count() == 0 && total > 0 ? "+" : ""),
					l.lastAt() <= 0 ? "–" : dev.tige.coaltracker.dailies.DailyBook.shortTime(now - l.lastAt())}, edges, false));
		}
		rows.add(new Row.Note("\"Since last\" counts sea creatures (a double hook counts 2). \"Your rate\" is your own lifetime average since tracking began, not the wiki's odds, "
				+ "because those change with Sea Creature Chance, bait, area and events (grey = fewer than 3 caught, so still rough). "
				+ "Since last is green while under your average, yellow up to 2x, red beyond: a dry streak.", Theme.MUTED));

		rows.addAll(hubChallenge(book.hub(p), now));

		List<dev.tige.coaltracker.fishing.FishingBook.Luck> creatures = book.creatures(p);
		if (!creatures.isEmpty()) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title("Every sea creature" + (fishingNow ? " (this session against your average)" : "")));
			float[] e2 = {0.60f, 0.76f, 1f};
			rows.add(new Row.Table(new String[]{"Creature", "Caught", "Share", fishingNow ? "Session · expected" : "Since last"}, e2, true));
			for (var l : creatures) {
				String last;
				if (fishingNow) {
					long got = Mod.FISHING.byCreature().getOrDefault(l.name(), 0L);
					double exp = l.average() > 0 ? sessionSc / l.average() : 0;
					last = TextUtil.fmt(got) + " · " + String.format(java.util.Locale.ROOT, "%.1f", exp);
				} else {
					last = TextUtil.fmt(l.since());
				}
				rows.add(new Row.Table(new String[]{l.name(), TextUtil.fmt(l.count()), String.format(java.util.Locale.ROOT, "%.1f%%", 100.0 * l.count() / Math.max(1, total)), last}, e2, false));
			}
		}

		List<dev.tige.coaltracker.fishing.FishingBook.Luck> drops = book.drops(p);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Rare drops while fishing"));
		if (drops.isEmpty()) {
			rows.add(new Row.Note("None yet. Every RARE DROP line while you fish is listed here, with sea creatures since the last one.", Theme.MUTED));
		} else {
			float[] e3 = {0.64f, 0.82f, 1f};
			rows.add(new Row.Table(new String[]{"Drop", "Count", "Since last", "Last one"}, e3, true));
			for (var l : drops)
				rows.add(new Row.Table(new String[]{l.name(), TextUtil.fmt(l.count()), TextUtil.fmt(l.since()), dev.tige.coaltracker.fishing.FishingLuck.ago(l.lastAt(), now)}, e3, false));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Settings"));
		rows.add(settingsLink(SystemPages.TAB_NOTICES, "The notice when a followed creature is caught"));
		java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>(LUCK_CANDIDATES);
		names.addAll(cfg.luckCreatures);
		for (var l : creatures) names.add(l.name());
		for (String name : names) {
			boolean on = dev.tige.coaltracker.fishing.FishingLuck.tracked(name);
			rows.add(new Row.Toggle("Follow: " + name, on, saving(() -> {
				if (!cfg.luckCreatures.removeIf(s -> s.equalsIgnoreCase(name))) cfg.luckCreatures.add(name);
			})));
		}
		rows.add(new Row.Note("The \"Fishing Luck\" HUD line is off by default: switch it on in Settings → HUD (or the HUD editor).", Theme.MUTED));
		return rows;
	}

	/** Hub Fishing Challenge (idea S25): Angler Marvin's menu as last read, plus first catches from chat. */
	static List<Row> hubChallenge(dev.tige.coaltracker.fishing.FishingBook.HubProgress h, long now) {
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Hub Fishing Challenge"));
		String open = "Talk to Angler Marvin at the Fishing Outpost in the Hub once, and his menu's progress shows here.";
		if (h.creatures().isEmpty()) {
			rows.add(new Row.Note(open, Theme.MUTED));
			return rows;
		}
		String read = h.readAt() == 0 ? "From chat so far. " + open
				: "From Angler Marvin's menu, read " + dev.tige.coaltracker.fishing.FishingLuck.ago(h.readAt(), now) + ", plus first catches from chat since. Talk to him again to update it.";
		if (h.done()) {
			rows.add(new Row.Note("Complete: all " + h.creatures().size() + " Hub Sea Creatures caught.", Theme.GOOD));
			rows.add(new Row.Note(read, Theme.MUTED));
			return rows;
		}
		var next = h.next();
		rows.add(new Row.Cards(List.of(
				new Row.Card("Caught", h.readAt() == 0 ? String.valueOf(h.caught()) : h.caught() + " / " + h.creatures().size(), Theme.ACCENT),
				new Row.Card("Rewards to claim", String.valueOf(h.toClaim()), h.toClaim() > 0 ? Theme.GOOD : Theme.MUTED),
				new Row.Card("Next reward", next == null || next.mainReward().isEmpty() ? "–" : next.mainReward(), Theme.TEXT))));
		float[] edges = {0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Hub Sea Creature", "Reward", "Status"}, edges, true));
		for (var c : h.creatures()) {
			String status = switch (c.state()) {
				case MISSING -> "§7Not caught";
				case READY -> "§6Claim at Marvin";
				case CAUGHT -> "§aCaught";
				case CLAIMED -> "§aClaimed";
				case UNKNOWN -> "§7Not read";
			};
			rows.add(new Row.Table(new String[]{dev.tige.coaltracker.accessories.AccessoryCatalog.tierColor(c.rarity()) + c.name(),
					c.mainReward().isEmpty() ? "§7–" : c.mainReward(), status}, edges, false));
		}
		if (next != null && next.rewards().size() > 1) rows.add(new Row.Note("The next reward in full: " + String.join(", ", next.rewards()) + ".", Theme.MUTED));
		rows.add(new Row.Note(read, Theme.MUTED));
		return rows;
	}

	static List<Row> dailies(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		List<dev.tige.coaltracker.dailies.DailyBook.Status> all = dev.tige.coaltracker.dailies.Dailies.statuses(now);
		int open = dev.tige.coaltracker.dailies.DailyBook.open(all).size();
		rows.add(new Row.Cards(List.of(
				new Row.Card("Open", all.isEmpty() ? "–" : String.valueOf(open), open > 0 ? Theme.BAD : Theme.GOOD),
				new Row.Card("Done", all.isEmpty() ? "–" : String.valueOf(all.size() - open), Theme.TEXT),
				new Row.Card("Resets in", dev.tige.coaltracker.dailies.DailyBook.shortTime(dev.tige.coaltracker.dailies.DailyText.nextReset(now) - now), Theme.ACCENT))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Today (click a row to tick or untick it by hand)"));
		float[] edges = {1f};
		rows.add(new Row.Table(new String[]{"Daily", "State"}, edges, true));
		for (dev.tige.coaltracker.dailies.DailyBook.Status st : all) {
			dev.tige.coaltracker.dailies.DailyBook.Daily d = st.daily();
			String state = (st.done() ? "§a✔ done" : "§c✖ open") + (st.detail().isEmpty() ? "" : " §7" + st.detail()) + (st.manual() ? " §8(by hand)" : "");
			rows.add(new Row.Pick(new String[]{d.label, state}, edges, st.done(), () -> dev.tige.coaltracker.dailies.Dailies.toggle(d)));
		}
		if (all.isEmpty()) rows.add(new Row.Note("Every item is switched off below.", Theme.MUTED));
		rows.add(new Row.Note("Commissions tick when you open the Commissions menu and the daily bonus is gone from the rewards. Forge and faction quests come from the tab list "
				+ "(Forges widget; Daily Quests widget on the Crimson Isle). The Experimentation Table is ticked by hand until a capture shows Hypixel's text for it.", Theme.MUTED));
		rows.add(new Row.Note("Days follow Hypixel's reset at midnight US Eastern (11 PM Chicago time).", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Settings"));
		rows.add(settingsLink(SystemPages.TAB_NOTICES, "The join reminder"));
		rows.add(settingsLink(SystemPages.TAB_HUD, "Where the Dailies card shows"));
		for (dev.tige.coaltracker.dailies.DailyBook.Daily d : dev.tige.coaltracker.dailies.DailyBook.Daily.values()) {
			boolean on = !cfg.dailiesOff.contains(d.name());
			rows.add(new Row.Toggle("Track: " + d.label, on, saving(() -> {
				if (!cfg.dailiesOff.remove(d.name())) cfg.dailiesOff.add(d.name());
			})));
		}
		return rows;
	}
}
