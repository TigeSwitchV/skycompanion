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
import dev.tige.coaltracker.analytics.RateChange;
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
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Mining history, analytics, coach and export. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class MiningHistoryPages {
	private MiningHistoryPages() {}


	/** Pickaxe ability usage this session and the recent average (2.18.0). */
	static void abilityRows(List<Row> rows) {
		var a = Mod.ABILITY;
		var u = dev.tige.coaltracker.hud.HudText.liveAbility();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Pickaxe ability (this session)"));
		if (!a.hasData()) {
			rows.add(new Row.Note("Nothing yet. This fills in once you mine with your pickaxe ability seen in chat or the tab list.", Theme.MUTED));
			return;
		}
		rows.add(new Row.Cards(List.of(
				new Row.Card("Casts", u.castsText(), Theme.TEXT),
				new Row.Card("Ready unused", dev.tige.coaltracker.utilities.AbilityText.dur(u.readyUnusedMs()), u.readyUnusedMs() >= 60_000 ? Theme.ACCENT : Theme.GOOD),
				new Row.Card("Est. blocks lost", u.blocksLost() == null ? "–" : "~" + TextUtil.fmt(Math.round(u.blocksLost())), Theme.BAD),
				new Row.Card("Est. coins lost", u.coinsLost() == null ? "–" : "~" + TextUtil.fmt(Math.round(u.coinsLost())), Theme.BAD))));
		rows.add(new Row.KeyValue("Longest wait while ready", dev.tige.coaltracker.utilities.AbilityText.dur(u.longestWaitMs())));
		rows.add(new Row.KeyValue("\"Not enough mana\" while ready", String.valueOf(u.notEnoughMana())));
		rows.add(new Row.KeyValue("Blocks/min with ability on", a.abilityMs() <= 0 ? "–" : TextUtil.fmt(a.abilityBlocks() * 60_000.0 / a.abilityMs())));
		rows.add(new Row.KeyValue("Blocks/min without", a.otherMs() <= 0 ? "–" : TextUtil.fmt(a.otherBlocks() * 60_000.0 / a.otherMs())));
		var avg = dev.tige.coaltracker.utilities.AbilityText.recent(Mod.HISTORY.miningSessions(), Mod.sessions == null ? null : Mod.sessions.id());
		if (avg.sessions() > 0) {
			Double per = avg.unusedPerHourMs(), share = avg.castShare(), clh = avg.coinsLostPerHour();
			rows.add(new Row.KeyValue("Last " + avg.sessions() + " sessions: ready unused per mining hour", per == null ? "–" : dev.tige.coaltracker.utilities.AbilityText.dur(Math.round(per))));
			rows.add(new Row.KeyValue("Last " + avg.sessions() + " sessions: casts of max", share == null ? "–" : Math.round(share * 100) + "%"));
			rows.add(new Row.KeyValue("Last " + avg.sessions() + " sessions: est. coins lost per mining hour", clh == null ? "–" : "~" + TextUtil.fmt(Math.round(clh))));
		}
		rows.add(new Row.Note("Ready unused counts only while you mine, after " + dev.tige.coaltracker.utilities.AbilityUsage.GRACE_MS / 1000
				+ " s of reaction time each time it becomes ready. Max casts uses your measured cooldown. Blocks and coins lost are estimates from"
				+ " your block rate with the ability on vs off this session (needs 20 s of each).", Theme.MUTED));
	}

	static List<Row> analytics(long now) {
		Stats st = Mod.TRACKER.session;
		List<Row> rows = new ArrayList<>();
		List<SessionManager.Sample> samples = Mod.sessions == null ? List.of() : Mod.sessions.samples();
		long[] t = new long[samples.size()];
		double[] coins = new double[samples.size()];
		for (int i = 0; i < t.length; i++) {
			t[i] = samples.get(i).activeMs();
			coins[i] = samples.get(i).coins();
		}
		long started = Mod.sessions == null ? 0 : Mod.sessions.startedAt();
		double uptime = started == 0 ? 0 : Analytics.uptime(st.activeMs, now - started);
		long items = 0;
		for (long u : st.units) items += u;
		List<SessionSummary> past = past();
		Analytics.Bests bests = Analytics.bests(past);
		double[] rate = Analytics.rateSeries(t, coins);

		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins/hr, last 2 min", TextUtil.fmt(rate.length == 0 ? 0 : rate[rate.length - 1]), Theme.ACCENT),
				new Row.Card("Coins/hr, session", TextUtil.fmt(st.perHour(st.coins)), Theme.ACCENT).from(Sources.coins(st, "The session running now.", true, true)),
				new Row.Card("Uptime", pct(uptime), uptime >= 0.8 ? Theme.GOOD : Theme.TEXT),
				bestCard(bests.coinsPerHour()))));
		rows.add(new Row.Note("This page always shows the current session. Uptime is time spent mining out of time since the session started.", Theme.MUTED));
		rows.add(new Row.Gap());
		double top = 0;
		for (double d : rate) top = Math.max(top, d);
		rows.add(new Row.Graph("Coins per hour over this session (two-minute average)", "peak " + TextUtil.fmt(top), rate, ProfitPages.skillColor(dev.tige.coaltracker.data.Activity.MINING)).at(walls(samples, 1), tail(t, 1)));
		rows.add(new Row.Graph("Coins earned over this session", TextUtil.fmt(st.coins), coins, Theme.GOOD).at(walls(samples, 0), t));

		efficiencyRows(rows, items, st.coins);
		abilityRows(rows);

		rows.add(new Row.Title("Compared with earlier sessions"));
		float[] cols = {0.5f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"", "Coins/hr", "Items/hr", "Uptime"}, cols, true));
		rows.add(new Row.Table(new String[]{"This session", "§6" + TextUtil.fmt(st.perHour(st.coins)), TextUtil.fmt(st.perHour(items)), pct(uptime)}, cols, false)
				.from(Sources.coins(st, "The session running now.", true, true)));
		if (!past.isEmpty()) {
			SessionSummary prev = past.get(0);
			rows.add(new Row.Table(new String[]{"Previous (" + prev.when() + ")", "§6" + TextUtil.fmt(prev.coinsPerHour()),
					TextUtil.fmt(prev.itemsPerHour()), pct(prev.uptime())}, cols, false).from(Sources.session(prev)));
			List<SessionSummary> last = past.subList(0, Math.min(10, past.size()));
			Analytics.Average avg = Analytics.average(last);
			rows.add(new Row.Table(new String[]{"Average of last " + avg.sessions(), "§6" + TextUtil.fmt(avg.coinsPerHour()),
					TextUtil.fmt(avg.itemsPerHour()), pct(avg.uptime())}, cols, false)
					.from(Sources.average("Coins/hr: all coins ÷ all active time of your last " + last.size() + " saved mining sessions.", last)));
		} else {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No earlier sessions saved yet." : "Reading saved sessions...", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Personal bests"));
		addBest(rows, "Highest coins per hour", bests.coinsPerHour(), s -> TextUtil.fmt(s.coinsPerHour()) + "/hr");
		addBest(rows, "Most coins in a session", bests.coins(), s -> TextUtil.fmt(s.coins()));
		addBest(rows, "Most items in a session", bests.items(), s -> TextUtil.fmt(s.items()));
		addBest(rows, "Longest session", bests.longest(), s -> TextUtil.time(s.activeMs()));
		rows.add(new Row.Note("Only mining sessions count here. Rate records need at least five minutes of mining. The running session is not counted until it is saved.", Theme.MUTED));

		Material priced = null;
		for (Material m : shown(st)) if (priced == null) priced = m;
		if (priced != null && Mod.PRICE_HISTORY.samples().size() >= 2) {
			List<PriceHistory.Sample> ph = new ArrayList<>(Mod.PRICE_HISTORY.samples());
			double[] v = new double[ph.size()];
			for (int i = 0; i < v.length; i++) v[i] = ph.get(i).perUnit()[priced.index];
			rows.add(new Row.Gap());
			rows.add(new Row.Graph(priced.label + " price recorded by the mod (" + ph.size() + " readings, half-hourly while on SkyBlock)",
					String.format("%.2f", v[v.length - 1]) + " now", v, Theme.legacy(priced.color))
					.at(priceTimes(ph), null).formatted(d -> String.format("%.2f", d) + " each"));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Blocks mined"));
		dev.tige.coaltracker.tracking.BlockCounter blocks = Mod.BLOCKS;
		if (!blocks.hookSeen()) {
			rows.add(new Row.Note("The block counter has not seen any block change yet. If this stays after mining, the hook did not load.", Theme.MUTED));
		} else {
			rows.add(new Row.KeyValue("Blocks mined this session", TextUtil.fmt(blocks.total()) + " §7(" + TextUtil.fmt(st.perHour(blocks.total())) + "/hr)"));
			rows.add(new Row.KeyValue("Items per block, all materials", blocks.total() > 0 ? String.format("%.1f", (double) items / blocks.total()) : "§7none yet"));
			List<java.util.Map.Entry<String, Long>> kinds = new ArrayList<>(blocks.byBlock().entrySet());
			kinds.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
			for (int i = 0; i < Math.min(6, kinds.size()); i++) {
				rows.add(new Row.KeyValue("§7  " + kinds.get(i).getKey().replace('_', ' '), TextUtil.fmt(kinds.get(i).getValue())));
			}
			rows.add(new Row.Note("Counted: blocks that vanished within 8 blocks of you while you were mining. Someone mining right beside you adds to it.", Theme.MUTED));
			List<dev.tige.coaltracker.tracking.BlockCounter.Estimate> est = blocks.estimates(st, 20);
			rows.add(new Row.Gap());
			rows.add(new Row.Title("Fortune estimates"));
			if (est.isEmpty()) {
				rows.add(new Row.Note("Needs at least 20 ore blocks of one kind this session.", Theme.MUTED));
			} else {
				float[] fc = {0.45f, 0.62f, 0.8f, 1f};
				rows.add(new Row.Table(new String[]{"Material", "Blocks", "Items", "Per block", "Implied fortune"}, fc, true));
				for (dev.tige.coaltracker.tracking.BlockCounter.Estimate e : est) {
					rows.add(new Row.Table(new String[]{e.material().color + e.material().label, TextUtil.fmt(e.blocks()), TextUtil.fmt(e.items()),
							String.format("%.1f", e.itemsPerBlock()), "§e~" + Math.round(e.impliedFortune())}, fc, false));
				}
				String shown = Mod.UTILS.tabStats().get("Mining Fortune");
				if (shown != null) rows.add(new Row.KeyValue("Mining Fortune on your tab list", shown));
			}
			rows.add(new Row.Note("Estimates only: items counted for a material divided by its ore blocks seen, assuming one item per block", Theme.MUTED));
			rows.add(new Row.Note("at no fortune. Hard Stone has no estimate because many different blocks drop it. Mining XP is not shown at Mining 60.", Theme.MUTED));
		}
		return rows;
	}

	static void addBest(List<Row> rows, String label, SessionSummary s, java.util.function.Function<SessionSummary, String> value) {
		Row.KeyValue kv = new Row.KeyValue(label, s == null ? "§7none yet" : "§6" + value.apply(s) + " §7on " + s.when());
		rows.add(s == null ? kv : kv.from(Sources.session(s)));
	}

	/** The "Best coins/hr" card, with the session behind it on Shift (AC2). */
	static Row.Card bestCard(SessionSummary best) {
		Row.Card c = new Row.Card("Best coins/hr", best == null ? "none yet" : TextUtil.fmt(best.coinsPerHour()), Theme.GOOD);
		return best == null ? c : c.from(Sources.session(best));
	}

	// ---- Session history -----------------------------------------------------------------------

	/** The session picked in the history list, by id. */
	static String selectedSession = null;
	/** A short message about the last export, shown on the history page. */
	static volatile String exportNotice = "";

	/** Mining method shown in the history list, the Profit Tracker and Collection (3.108.0); null = all (Tige, 2026-11-20). */
	static dev.tige.coaltracker.data.MiningMethod historyMethod = null;

	/** Recap card (2.17.0): the clicked session, or the last finished one when none is clicked. */
	static void recapRows(List<Row> rows, List<SessionSummary> shown) {
		String live = Mod.sessions == null ? null : Mod.sessions.id();
		SessionSummary pick = null;
		for (SessionSummary x : shown) if (x.id().equals(selectedSession) && !x.id().equals(live)) pick = x;
		if (pick == null) pick = dev.tige.coaltracker.analytics.Recap.lastFinished(shown, live);
		if (pick == null) return;
		List<String> lines = dev.tige.coaltracker.analytics.RecapLive.lines(pick.id().equals(selectedSession) ? "Session recap" : "Last session", pick);
		rows.add(new Row.Title(TextUtil.strip(lines.get(0))));
		for (int i = 1; i < lines.size(); i++) rows.add(new Row.Note(lines.get(i), Theme.TEXT));
		RateChange.Result change = change(pick);
		coachRows(rows, pick, change != null);
		if (change != null) changeRows(rows, change);
		com.google.gson.JsonObject raw = pick.raw();
		if (raw != null && raw.has("events") && raw.get("events").isJsonObject())
			eventRows(rows, dev.tige.coaltracker.events.EventLog.fromJson(raw.getAsJsonObject("events")), "Buffs and events");
		rows.add(new Row.Gap());
	}

	/** Coach tips (3.26.0, idea M22) of the last session shown, so the page rebuild does not redo them. */
	static String coachKey = "";
	static List<dev.tige.coaltracker.analytics.Coach.Tip> coachTips = List.of();

	/** Up to three coach tips for a finished mining session, the same ones the website shows. {@code changed}: its rate was clearly off. */
	static void coachRows(List<Row> rows, SessionSummary pick, boolean changed) {
		if (pick.activeMs() < dev.tige.coaltracker.analytics.Coach.MIN_SESSION_MS) return;
		String key = pick.id() + "#" + Mod.HISTORY.version() + "#" + dev.tige.coaltracker.analytics.OddSessions.stamp();
		if (!key.equals(coachKey)) {
			List<dev.tige.coaltracker.analytics.Coach.Tip> t;
			try {
				t = dev.tige.coaltracker.analytics.Coach.forSession(pick, Mod.HISTORY.miningSessions());
			} catch (RuntimeException e) {
				t = List.of();
			}
			coachTips = t;
			coachKey = key;
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Coach"));
		if (coachTips.isEmpty()) {
			rows.add(new Row.Note(changed ? "No tips: ability use, idle and inventory time, warps and fading were as usual."
					: "Nothing stood out. This session was in line with your usual numbers.", Theme.MUTED));
			return;
		}
		int n = 1;
		for (dev.tige.coaltracker.analytics.Coach.Tip t : coachTips) {
			rows.add(new Row.KeyValue("§e" + n++ + ". " + t.title(), t.coinsLost() == null ? "§7no coin estimate" : "§6about " + TextUtil.fmt(t.coinsLost()) + " lost"));
			rows.add(new Row.Note(t.text(), Theme.TEXT));
		}
		rows.add(new Row.Note("Compared with your last 10 earlier sessions of the same mining method. The website's Coach page shows tips that keep coming back.", Theme.MUTED));
	}

	/** The rate change (4.0.0-beta.46, idea A20) of the last session shown, so the page rebuild does not redo it. */
	private static String changeKey = "";
	private static RateChange.Result change;

	/** What made this session's coins per hour different, or null when it was in line or can't be split. */
	private static RateChange.Result change(SessionSummary pick) {
		String key = pick.id() + "#" + Mod.HISTORY.version() + "#" + dev.tige.coaltracker.analytics.OddSessions.stamp() + "#" + dev.tige.coaltracker.mayor.Terms.stamp();
		if (!key.equals(changeKey)) {
			try {
				change = RateChange.of(pick, Mod.HISTORY.miningSessions());
			} catch (RuntimeException e) {
				change = null;
			}
			changeKey = key;
		}
		return change;
	}

	/** "Why 22% below the 10 sessions before it?" */
	static void changeRows(List<Row> rows, RateChange.Result r) {
		String item = dev.tige.coaltracker.analytics.OreYield.itemName(r.method());
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Why " + RateChange.percent(r.change()) + (r.change() < 0 ? " below" : " above") + " the " + r.sessions() + " sessions before it?"));
		RateChange.Part big = r.biggest();
		rows.add(new Row.Note("Mostly §f" + changeName(big.id(), item).toLowerCase(java.util.Locale.ROOT) + "§7: " + changeValue(big.id(), big.now()) + " instead of "
				+ changeValue(big.id(), big.usual()) + ".", Theme.MUTED));
		float[] cols = {0.55f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"", "This session", "Usual", "Changed coins/hr by"}, cols, true));
		for (RateChange.Part p : r.parts()) rows.add(new Row.Table(new String[]{changeName(p.id(), item), changeValue(p.id(), p.now()),
				"§7" + changeValue(p.id(), p.usual()), signed(p.coinsPerHour())}, cols, false));
		rows.add(new Row.Table(new String[]{"§fCoins per hour", "§6" + TextUtil.fmt(r.now()), "§6" + TextUtil.fmt(r.usual()), signed(r.now() - r.usual())}, cols, false));
		if (!r.others().isEmpty()) {
			List<String> o = new ArrayList<>();
			for (RateChange.Other x : r.others()) o.add(x.what() + " §f" + x.now() + "§7 (before: " + x.usual() + ")");
			rows.add(new Row.Note("Also different: " + String.join(", ", o) + ". That doesn't prove it was the cause.", Theme.MUTED));
		}
		rows.add(new Row.Note("Usual = those " + r.sessions() + " sessions of the same mining method, at the prices of their days. The parts add up to the whole change.", Theme.MUTED));
	}

	private static String changeName(String id, String item) {
		return switch (id) {
			case "blocks" -> "Blocks broken per hour";
			case "share" -> "Share of blocks that were ore";
			case "yield" -> item + " per ore block";
			case "price" -> item.equals("Gems") ? "Price per gem, and which gems" : item.equals("Items") ? "Price per item, and which items" : "Price per " + item.toLowerCase(java.util.Locale.ROOT);
			default -> "Hard Stone and other drops per hour";
		};
	}

	private static String changeValue(String id, double v) {
		return switch (id) {
			case "share" -> Math.round(v * 100) + "%";
			case "yield" -> MayorRows.perBlock(v);
			case "price" -> v >= 1000 ? TextUtil.fmt(v) : String.format(java.util.Locale.ROOT, "%.2f", v);
			default -> TextUtil.fmt(v);
		};
	}

	/** "+1.2M" green, "-300.0k" red, grey when it rounds to nothing. */
	private static String signed(double v) {
		return Math.abs(v) < 1 ? "§70" : (v > 0 ? "§a+" : "§c-") + TextUtil.fmt(Math.abs(v));
	}

	// ---- graph hover times (3.45.0, idea V3) ----------------------------------------------------

	/** Clock times of the samples from index {@code from} on (0 where unknown). */
	static long[] walls(List<SessionManager.Sample> samples, int from) {
		long[] out = new long[Math.max(0, samples.size() - from)];
		for (int i = 0; i < out.length; i++) out[i] = samples.get(i + from).wallMs();
		return out;
	}

	/** {@code a} without its first {@code from} entries. */
	static long[] tail(long[] a, int from) {
		return java.util.Arrays.copyOfRange(a, Math.min(from, a.length), a.length);
	}

	/** When each price reading was taken. */
	static long[] priceTimes(List<PriceHistory.Sample> ph) {
		long[] out = new long[ph.size()];
		for (int i = 0; i < out.length; i++) out[i] = ph.get(i).at();
		return out;
	}

	/** A saved session's coins graph with its points' times; clock times only exist in files from 3.6.0 on. */
	static Row.Graph sessionGraph(SessionSummary s) {
		long[] wall = new long[s.sampleCoins().length];
		var arr = s.raw().has("samples") && s.raw().get("samples").isJsonArray() ? s.raw().getAsJsonArray("samples") : null;
		for (int i = 0; arr != null && i < wall.length && i < arr.size(); i++) {
			var p = arr.get(i);
			if (p.isJsonObject() && p.getAsJsonObject().has("w")) {
				try {
					wall[i] = p.getAsJsonObject().get("w").getAsLong();
				} catch (RuntimeException ignored) {
				}
			}
		}
		return new Row.Graph("Coins earned over that session", TextUtil.fmt(s.coins()), s.sampleCoins(), Theme.GOOD).at(wall, s.sampleTimes());
	}

	static final java.time.format.DateTimeFormatter CLOCK = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH);

	static String clock(long wall) {
		return java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(wall), java.time.ZoneId.systemDefault()).format(CLOCK);
	}

	/** Sky Mall buffs and mining events (3.6.0) as a table: when, what, how long. */
	static void eventRows(List<Row> rows, List<dev.tige.coaltracker.events.EventLog.Stretch> all, String title) {
		if (all.isEmpty()) return;
		rows.add(new Row.Gap());
		rows.add(new Row.Title(title));
		float[] cols = {0.32f, 0.82f, 1f};
		rows.add(new Row.Table(new String[]{"Time", "What", "Length"}, cols, true));
		boolean unknownMall = false;
		for (dev.tige.coaltracker.events.EventLog.Stretch x : all) {
			String what, from = (x.startSeen() ? "" : "§7before ") + clock(x.start()) + " §7to §f" + clock(x.end()) + (x.endSeen() ? "" : "§7?");
			if (x.kind().equals("SKY_MALL")) {
				if (x.name() == null) unknownMall = true;
				what = x.name() == null ? "§8Sky Mall: unknown" : "§bSky Mall: " + dev.tige.coaltracker.events.EventText.buffLabel(x.name());
			} else {
				what = "§d" + x.name() + (x.nearbyAvg() >= 0 ? String.format(java.util.Locale.ROOT, " §7(%.1f nearby)", x.nearbyAvg()) : "");
			}
			rows.add(new Row.Table(new String[]{from, what, TextUtil.time(x.ms())}, cols, false));
		}
		if (unknownMall) rows.add(new Row.Note("Sky Mall shows as unknown until its buff is read: open /hotm once in that SkyBlock day (20 minutes).", Theme.MUTED));
	}

	static List<Row> history() {
		List<Row> rows = new ArrayList<>();
		List<SessionSummary> all = Mod.HISTORY.miningSessions(); // other activities are on the website (2.23.0)
		if (historyMethod != null) {
			List<SessionSummary> f = new ArrayList<>();
			for (SessionSummary x : all) if (x.method() == historyMethod) f.add(x);
			all = f;
		}
		rows.add(new Row.Buttons(List.of(
				new Row.Button("Export CSV", () -> export(true)),
				new Row.Button("Export JSON", () -> export(false)),
				new Row.Button("Reload", () -> {
					if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, true);
				}))));
		if (!exportNotice.isEmpty()) rows.add(new Row.Note(exportNotice, Theme.GOOD));
		rows.add(ProfitPages.methodDropdown());
		if (all.isEmpty() && historyMethod != null && !Mod.HISTORY.miningSessions().isEmpty()) {
			rows.add(new Row.Note("No saved " + historyMethod.label + " sessions.", Theme.MUTED));
			return rows;
		}
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No saved sessions yet. A session is saved when you stop it, disconnect or quit." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		recapRows(rows, all);
		rows.addAll(MayorRows.block(dev.tige.coaltracker.data.Activity.MINING, historyMethod)); // above the list: 200 sessions would bury it
		rows.add(new Row.Gap());
		float[] cols = {0.4f, 0.58f, 0.76f, 1f};
		rows.add(new Row.Table(new String[]{"Started", "Mining time", "Coins", "Coins/hr", "Method"}, cols, true));
		SessionSummary selected = null;
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		for (SessionSummary s : all) {
			boolean isSelected = s.id().equals(selectedSession);
			if (isSelected) selected = s;
			rows.add(new Row.Pick(new String[]{s.when() + OddRows.mark(s) + (s.id().equals(current) ? " §a(now)" : s.inProgress() ? (s.raw().has("status") && "interrupted".equals(s.raw().get("status").getAsString()) ? " §7(interrupted)" : " §7(unfinished)") : ""),
					TextUtil.time(s.activeMs()), "§6" + TextUtil.fmt(s.coins()), "§6" + TextUtil.fmt(s.coinsPerHour()),
					methodText(s.id().equals(current) && Mod.sessions != null ? Mod.sessions.method() : s.method())}, cols, isSelected, () -> selectedSession = s.id())
					.from(Sources.session(s)));
		}
		rows.add(new Row.Note(all.size() + " sessions" + (all.size() >= dev.tige.coaltracker.analytics.History.LIMIT ? " (the newest " + all.size() + ")" : "")
				+ ". Click one for its details.", Theme.MUTED));
		OddRows.listNote(rows, all);
		if (selected == null) return rows;

		SessionSummary s = selected;
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Session of " + s.when()));
		OddRows.detail(rows, s);
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins", TextUtil.fmt(s.coins()), Theme.ACCENT).from(Sources.session(s)),
				new Row.Card("Coins per hour", TextUtil.fmt(s.coinsPerHour()), Theme.ACCENT).from(Sources.session(s)),
				new Row.Card("Mining time", TextUtil.time(s.activeMs()), Theme.TEXT),
				new Row.Card("Uptime", pct(s.uptime()), Theme.TEXT))));
		if (s.expenses() > 0) rows.add(new Row.KeyValue("Expenses and profit", "§c" + TextUtil.fmt(s.expenses()) + " §7spent, §a" + TextUtil.fmt(s.profit()) + " §7profit"));
		if (!s.priceMode().isEmpty()) rows.add(new Row.KeyValue("Prices used", s.priceMode()));
		rows.add(new Row.KeyValue("Mining method", methodText(s.method()) + (s.raw().has("miningMethodSource") && "manual".equals(s.raw().get("miningMethodSource").getAsString()) ? " §7(set by hand)" : "")));
		Material topM = s.topMaterial();
		if (topM != null) rows.add(new Row.KeyValue("Top material", topM.color + topM.label));
		float[] mc = {0.55f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Material", "Collected", "Per hour", "Coins"}, mc, true));
		for (Material m : MaterialRegistry.ALL) {
			if (s.units()[m.index] <= 0) continue;
			rows.add(new Row.Table(new String[]{m.color + m.label, TextUtil.fmt(s.units()[m.index]),
					TextUtil.fmt(s.hours() > 0 ? s.units()[m.index] / s.hours() : 0), "§6" + TextUtil.fmt(s.coinsByMaterial()[m.index])}, mc, false));
		}
		rows.add(sessionGraph(s));
		Stats now = Mod.TRACKER.session;
		if (!s.id().equals(current) && now.activeMs >= 10_000) {
			double diff = now.perHour(now.coins) - s.coinsPerHour();
			rows.add(new Row.Note("Your current session is " + TextUtil.fmt(Math.abs(diff)) + " coins per hour "
					+ (diff >= 0 ? "ahead of" : "behind") + " this one.", diff >= 0 ? Theme.GOOD : Theme.BAD));
		}
		return rows;
	}

	/** Writes every loaded session to a file in config/coaltracker/exports, on the background thread. */
	public static void export(boolean asCsv) {
		if (!(Mod.sessionSink instanceof SessionStorage st)) return;
		List<SessionSummary> sessions = Mod.HISTORY.sessions();
		if (sessions.isEmpty()) {
			exportNotice = "Nothing to export yet.";
			return;
		}
		String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		exportNotice = "Exporting...";
		IoThread.run(() -> {
			try {
				exportNotice = "Exported " + sessions.size() + " sessions to " + Exporter.write(st.dir().resolveSibling("exports"), stamp, asCsv, sessions);
			} catch (Exception e) {
				exportNotice = "Export failed: " + e.getMessage();
				Mod.LOG.warn("Session export failed", e);
			}
		});
	}
}
