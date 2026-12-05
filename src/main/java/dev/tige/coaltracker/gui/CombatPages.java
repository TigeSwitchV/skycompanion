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
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Slayer, Diana and Dungeons pages. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class CombatPages {
	private CombatPages() {}


	// ---- Slayer (3.36.0, Tige's request of 2026-11-29, idea S4 + S10) -----------------------------

	static final dev.tige.coaltracker.data.Activity SLAY = dev.tige.coaltracker.data.Activity.SLAYER;

	static List<Row> slayerHistory() {
		List<Row> rows = new ArrayList<>();
		List<SessionSummary> all = Mod.HISTORY.sessionsOf(SLAY);
		rows.add(new Row.Buttons(List.of(new Row.Button("Reload", () -> {
			if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, true);
		}))));
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No saved slayer sessions yet. A session starts when you start a slayer quest and is saved "
					+ Mod.cfg.slayerEndMinutes + " minutes after your last boss kill with no new quest, or when you disconnect or quit." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		float[] cols = {0.3f, 0.46f, 0.62f, 0.8f, 1f};
		rows.add(new Row.Table(new String[]{"Started", "Slayer time", "Bosses", "Profit", "Profit/hr", "Bosses/hr"}, cols, true));
		SessionSummary selected = null;
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		for (SessionSummary s : all) {
			boolean isSelected = s.id().equals(selectedSession);
			if (isSelected) selected = s;
			rows.add(new Row.Pick(new String[]{s.when() + (s.id().equals(current) ? " §a(now)" : ""), TextUtil.time(s.activeMs()), TextUtil.fmt(s.slayer("bosses")),
					"§6" + TextUtil.fmt(s.profit()), "§6" + TextUtil.fmt(s.hours() > 0 ? s.profit() / s.hours() : 0), "§c" + TextUtil.fmt(s.slayerPerHour("bosses"))},
					cols, isSelected, () -> selectedSession = s.id()));
		}
		rows.add(new Row.Note(all.size() + " slayer sessions. Click one for its details.", Theme.MUTED));
		if (selected == null) return rows;

		SessionSummary s = selected;
		com.google.gson.JsonObject part = s.slayerPart();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Slayer session of " + s.when() + (part != null && part.has("mainQuest") ? " · " + part.get("mainQuest").getAsString() : "")));
		long bosses = s.slayer("bosses");
		rows.add(new Row.Cards(List.of(
				new Row.Card("Profit", TextUtil.fmt(s.profit()), Theme.ACCENT),
				new Row.Card("Profit per hour", TextUtil.fmt(s.hours() > 0 ? s.profit() / s.hours() : 0), Theme.ACCENT),
				new Row.Card("Bosses per hour", TextUtil.fmt(s.slayerPerHour("bosses")), Theme.GOOD),
				new Row.Card("Profit per boss", bosses > 0 ? TextUtil.fmt(s.profit() / bosses) : "–", Theme.TEXT))));
		rows.add(new Row.KeyValue("Bosses killed", TextUtil.fmt(bosses) + " §7(" + TextUtil.fmt(s.slayer("questsStarted")) + " quests started, "
				+ TextUtil.fmt(s.slayer("questsFailed")) + " failed)"));
		rows.add(new Row.KeyValue("Drops and quest cost", "§6" + TextUtil.fmt(s.coins()) + " §7earned, §c" + TextUtil.fmt(s.expenses()) + " §7quest cost"));
		if (s.slayer("avgKillMs") > 0) rows.add(new Row.KeyValue("Average kill time", TextUtil.time(s.slayer("avgKillMs"))
				+ (s.slayer("avgSpawnMs") > 0 ? " §7(spawning took " + TextUtil.time(s.slayer("avgSpawnMs")) + ")" : "")));
		if (s.slayer("slayerXp") > 0) rows.add(new Row.KeyValue("Slayer XP", TextUtil.fmt(s.slayer("slayerXp"))));
		slayerQuestTable(rows, part, s.hours());
		java.util.Map<String, Long> drops = jsonCounts(part, "drops");
		if (!drops.isEmpty()) {
			java.util.Map<String, Long> value = jsonCounts(part, "dropValue");
			rows.add(new Row.Table(new String[]{"Drop line", "Count", "Coins"}, new float[]{0.65f, 0.82f}, true));
			for (var e : drops.entrySet()) rows.add(new Row.Table(new String[]{"§d" + e.getKey(), TextUtil.fmt(e.getValue()),
					value.containsKey(e.getKey()) ? "§6" + TextUtil.fmt(value.get(e.getKey())) : "§8counted below"}, new float[]{0.65f, 0.82f}, false));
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

	/** Per boss and tier: bosses, failed, average spawn and kill time. */
	static void slayerQuestTable(List<Row> rows, com.google.gson.JsonObject part, double hours) {
		if (part == null || !part.has("byQuest") || !part.get("byQuest").isJsonObject() || part.getAsJsonObject("byQuest").isEmpty()) return;
		float[] qc = {0.42f, 0.56f, 0.7f, 0.85f};
		rows.add(new Row.Table(new String[]{"Boss", "Killed", "Per hour", "Spawn", "Kill"}, qc, true));
		for (var e : part.getAsJsonObject("byQuest").entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			com.google.gson.JsonObject q = e.getValue().getAsJsonObject();
			long slain = q.has("slain") ? q.get("slain").getAsLong() : 0;
			long spawn = q.has("avgSpawnMs") ? q.get("avgSpawnMs").getAsLong() : 0, kill = q.has("avgKillMs") ? q.get("avgKillMs").getAsLong() : 0;
			rows.add(new Row.Table(new String[]{q.has("label") ? q.get("label").getAsString() : e.getKey(), TextUtil.fmt(slain),
					TextUtil.fmt(hours > 0 ? slain / hours : 0), spawn > 0 ? TextUtil.time(spawn) : "–", kill > 0 ? TextUtil.time(kill) : "–"}, qc, false));
		}
	}

	static List<Row> slayerAnalytics() {
		List<Row> rows = new ArrayList<>();
		boolean slayingNow = Mod.sessions != null && Mod.sessions.activity() == SLAY;
		List<SessionSummary> past = pastOf(SLAY);
		Analytics.Bests bests = Analytics.bests(past);
		Stats st = Mod.TRACKER.session;
		dev.tige.coaltracker.slayer.SlayerTracker t = Mod.SLAYER;
		if (slayingNow) {
			rows.add(new Row.Cards(List.of(
					new Row.Card("Bosses/hr", TextUtil.fmt(st.perHour(t.slain())), Theme.GOOD),
					new Row.Card("Profit/hr", TextUtil.fmt(st.perHour(st.profit())), Theme.ACCENT),
					new Row.Card("Profit per boss", t.slain() > 0 ? TextUtil.fmt(st.profit() / t.slain()) : "–", Theme.ACCENT),
					new Row.Card("Average kill", t.avgKillMs() > 0 ? TextUtil.time(t.avgKillMs()) : "–", Theme.TEXT))));
			rows.add(new Row.KeyValue("This session", TextUtil.fmt(t.slain()) + " bosses, " + TextUtil.fmt(t.failed()) + " failed, §c"
					+ TextUtil.fmt(t.questCost()) + " §7quest cost" + (dev.tige.coaltracker.slayer.Slayer.aatrox() ? " (Aatrox: half price)" : "")));
			if (t.dropCoins() > 0) rows.add(new Row.KeyValue("Valued drop lines", "§6" + TextUtil.fmt(t.dropCoins()) + " §7(" + countList(t.drops(), 4) + ")"));
			slayerQuestTable(rows, t.toJson(), st.hours());
		} else {
			rows.add(new Row.Note("You are not doing slayer right now. Live numbers show here once you start a slayer quest.", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("RNG meter and slayer levels"));
		float[] rc = {0.3f, 0.56f, 0.7f, 0.85f};
		rows.add(new Row.Table(new String[]{"Slayer", "Level", "RNG drop", "Meter", "ETA"}, rc, true));
		List<SessionSummary> recent = past.subList(0, Math.min(10, past.size()));
		for (dev.tige.coaltracker.slayer.SlayerText.Type ty : dev.tige.coaltracker.slayer.SlayerText.Type.values()) {
			var lvl = t.levels().get(ty);
			var meter = t.meters().get(ty);
			Long stored = t.rngStored().get(ty);
			if (lvl == null && meter == null && stored == null) continue;
			dev.tige.coaltracker.slayer.SlayerText.Quest q = t.currentOrLast() != null && t.currentOrLast().type() == ty ? t.currentOrLast()
					: new dev.tige.coaltracker.slayer.SlayerText.Quest(ty, ty == dev.tige.coaltracker.slayer.SlayerText.Type.ENDERMAN || ty == dev.tige.coaltracker.slayer.SlayerText.Type.BLAZE ? 4 : 5);
			double bph = slayingNow && t.slain() > 0 ? st.perHour(t.slain()) : bossesPerHour(recent);
			long left = t.bossesToMeter(q);
			String eta = left < 0 ? "–" : left == 0 ? "§aready" : TextUtil.fmt(left) + " bosses" + (bph > 0 ? ", ~" + dev.tige.coaltracker.slayer.SlayerView.hours(left / bph) : "");
			double pct = t.meterPercent(ty);
			rows.add(new Row.Table(new String[]{ty.skill + " (" + ty.boss + ")", dev.tige.coaltracker.slayer.SlayerView.level(lvl), meter == null ? "§8not read" : "§d" + meter.drop(),
					pct >= 0 ? String.format(java.util.Locale.ROOT, "%.1f%%", pct) : stored != null ? TextUtil.fmt(stored) + " XP" : "–", eta}, rc, false));
		}
		rows.add(new Row.Note("Levels and stored RNG XP come from the quest complete message. Open a slayer's RNG Meter menu (at Maddox or /rng) once so the mod knows the drop you picked and its goal. ETA uses " + (slayingNow ? "this session's" : "your last 10 sessions'") + " bosses per hour at the tier you did last.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Compared with earlier slayer sessions"));
		float[] cols = {0.5f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"", "Profit/hr", "Bosses/hr", "Profit/boss"}, cols, true));
		if (slayingNow) rows.add(new Row.Table(new String[]{"This session", "§6" + TextUtil.fmt(st.perHour(st.profit())), "§c" + TextUtil.fmt(st.perHour(t.slain())),
				t.slain() > 0 ? TextUtil.fmt(st.profit() / t.slain()) : "–"}, cols, false));
		if (!past.isEmpty()) {
			SessionSummary prev = past.get(0);
			long pb = prev.slayer("bosses");
			rows.add(new Row.Table(new String[]{"Previous (" + prev.when() + ")", "§6" + TextUtil.fmt(prev.hours() > 0 ? prev.profit() / prev.hours() : 0),
					"§c" + TextUtil.fmt(prev.slayerPerHour("bosses")), pb > 0 ? TextUtil.fmt(prev.profit() / pb) : "–"}, cols, false));
			double profit = 0;
			long ms = 0, b = 0;
			for (SessionSummary x : recent) {
				profit += x.profit();
				ms += x.activeMs();
				b += x.slayer("bosses");
			}
			double h = ms / 3_600_000.0;
			rows.add(new Row.Table(new String[]{"Average of last " + recent.size(), "§6" + TextUtil.fmt(ms < 10_000 ? 0 : profit / h),
					"§c" + TextUtil.fmt(ms < 10_000 ? 0 : b / h), b > 0 ? TextUtil.fmt(profit / b) : "–"}, cols, false));
		} else {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No earlier slayer sessions saved yet." : "Reading saved sessions...", Theme.MUTED));
		}

		SkillTotals tot = totals(Mod.HISTORY.sessionsOf(SLAY));
		if (tot.sessions() > 0) {
			long bosses = 0;
			double profit = 0;
			for (SessionSummary x : Mod.HISTORY.sessionsOf(SLAY)) {
				bosses += x.slayer("bosses");
				profit += x.profit();
			}
			rows.add(new Row.Gap());
			rows.add(new Row.Title("All slayer sessions"));
			rows.add(new Row.KeyValue("Slayer time", TextUtil.time(tot.activeMs())));
			rows.add(new Row.KeyValue("Bosses", TextUtil.fmt(bosses)));
			rows.add(new Row.KeyValue("Profit", "§6" + TextUtil.fmt(profit) + " §7(" + TextUtil.fmt(tot.activeMs() < 10_000 ? 0 : profit / (tot.activeMs() / 3_600_000.0)) + "/hr)"));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Slayer personal bests"));
		addBest(rows, "Highest coins per hour", bests.coinsPerHour(), s -> TextUtil.fmt(s.coinsPerHour()) + "/hr");
		addBest(rows, "Most coins in a session", bests.coins(), s -> TextUtil.fmt(s.coins()));
		addBest(rows, "Longest session", bests.longest(), s -> TextUtil.time(s.activeMs()));
		rows.add(new Row.Note("Only slayer sessions count here. Coins are drops before quest cost; profit takes the quest cost off.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Slayer settings"));
		List<String> mins = List.of("2 minutes", "3 minutes", "5 minutes", "10 minutes", "15 minutes");
		int[] minVals = {2, 3, 5, 10, 15};
		int sel = 2;
		for (int i = 0; i < minVals.length; i++) if (minVals[i] == Mod.cfg.slayerEndMinutes) sel = i;
		rows.add(new Row.Dropdown("End the session after the last boss by", mins, sel, saving(i -> Mod.cfg.slayerEndMinutes = minVals[i])));
		rows.add(new Row.Note("Quest cost is Maddox's price for the tier (half while Aatrox is mayor). Vampire quests cost Motes, which are not counted. Rare drops are valued from their drop line at the Bazaar or lowest BIN when dropped.", Theme.MUTED));
		return rows;
	}

	/** Bosses per hour over these sessions. */
	static double bossesPerHour(List<SessionSummary> list) {
		long b = 0, ms = 0;
		for (SessionSummary x : list) {
			b += x.slayer("bosses");
			ms += x.activeMs();
		}
		return ms < 60_000 ? 0 : b / (ms / 3_600_000.0);
	}

	// ---- Diana (3.50.0, Tige's request of 2026-12-01) --------------------------------------------

	static final dev.tige.coaltracker.data.Activity DIANA = dev.tige.coaltracker.data.Activity.DIANA;

	static List<Row> dianaHistory() {
		List<Row> rows = new ArrayList<>();
		List<SessionSummary> all = Mod.HISTORY.sessionsOf(DIANA);
		rows.add(new Row.Buttons(List.of(new Row.Button("Reload", () -> {
			if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, true);
		}))));
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No saved Diana sessions yet. A session starts when you dig a Griffin burrow and is saved "
					+ Mod.cfg.dianaEndMinutes + " minutes after your last burrow, or when you disconnect or quit." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		float[] cols = {0.3f, 0.46f, 0.62f, 0.8f, 1f};
		rows.add(new Row.Table(new String[]{"Started", "Diana time", "Burrows", "Profit", "Profit/hr", "Inquisitors"}, cols, true));
		SessionSummary selected = null;
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		for (SessionSummary s : all) {
			boolean isSelected = s.id().equals(selectedSession);
			if (isSelected) selected = s;
			rows.add(new Row.Pick(new String[]{s.when() + (s.id().equals(current) ? " §a(now)" : ""), TextUtil.time(s.activeMs()), TextUtil.fmt(s.diana("burrows")),
					"§6" + TextUtil.fmt(s.profit()), "§6" + TextUtil.fmt(s.hours() > 0 ? s.profit() / s.hours() : 0), "§d" + TextUtil.fmt(s.diana("inquisitors"))},
					cols, isSelected, () -> selectedSession = s.id()));
		}
		rows.add(new Row.Note(all.size() + " Diana sessions. Click one for its details.", Theme.MUTED));
		if (selected == null) return rows;

		SessionSummary s = selected;
		com.google.gson.JsonObject part = s.dianaPart();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Diana session of " + s.when()));
		long burrows = s.diana("burrows");
		rows.add(new Row.Cards(List.of(
				new Row.Card("Profit", TextUtil.fmt(s.profit()), Theme.ACCENT),
				new Row.Card("Profit per hour", TextUtil.fmt(s.hours() > 0 ? s.profit() / s.hours() : 0), Theme.ACCENT),
				new Row.Card("Burrows per hour", TextUtil.fmt(s.dianaPerHour("burrows")), Theme.GOOD),
				new Row.Card("Profit per burrow", burrows > 0 ? TextUtil.fmt(s.profit() / burrows) : "–", Theme.TEXT))));
		rows.add(new Row.KeyValue("Burrows dug", TextUtil.fmt(burrows) + " §7(" + TextUtil.fmt(s.diana("chains")) + " chains finished, "
				+ TextUtil.fmt(s.diana("treasures")) + " treasure, " + TextUtil.fmt(s.diana("mobsTotal")) + " mobs)"));
		rows.add(new Row.KeyValue("Coins dug", "§6" + TextUtil.fmt(s.diana("coinsDug"))));
		dianaMobTable(rows, part, s.hours());
		dianaDropTable(rows, part);
		dianaShardTable(rows, part, s.hours());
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

	/** Mythological creatures of a saved or live "diana" part: count, per hour, share. */
	static void dianaMobTable(List<Row> rows, com.google.gson.JsonObject part, double hours) {
		java.util.Map<String, Long> mobs = jsonCounts(part, "mobs");
		if (mobs.isEmpty()) return;
		long total = 0;
		for (long v : mobs.values()) total += v;
		float[] qc = {0.5f, 0.66f, 0.82f};
		rows.add(new Row.Table(new String[]{"Creature", "Dug out", "Per hour", "Share"}, qc, true));
		for (dev.tige.coaltracker.diana.DianaText.Mob m : dev.tige.coaltracker.diana.DianaText.Mob.values()) {
			Long n = mobs.get(m.key);
			if (n == null || n <= 0) continue;
			rows.add(new Row.Table(new String[]{(m.rare ? "§d" : "§f") + m.label, TextUtil.fmt(n), TextUtil.fmt(hours > 0 ? n / hours : 0),
					String.format(java.util.Locale.ROOT, "%.1f%%", n * 100.0 / total)}, qc, false));
		}
	}

	/** Treasure and drop lines of a "diana" part with their coins. */
	static void dianaDropTable(List<Row> rows, com.google.gson.JsonObject part) {
		java.util.Map<String, Long> drops = jsonCounts(part, "drops");
		if (drops.isEmpty()) return;
		java.util.Map<String, Long> value = jsonCounts(part, "dropValue");
		rows.add(new Row.Table(new String[]{"Treasure / drop line", "Count", "Coins"}, new float[]{0.65f, 0.82f}, true));
		for (var e : drops.entrySet()) rows.add(new Row.Table(new String[]{"§d" + e.getKey(), TextUtil.fmt(e.getValue()),
				value.containsKey(e.getKey()) ? "§6" + TextUtil.fmt(value.get(e.getKey())) : "§8counted below"}, new float[]{0.65f, 0.82f}, false));
	}

	/** Shards charmed, loot-shared or caught while digging (3.70.0), with their coins. */
	static void dianaShardTable(List<Row> rows, com.google.gson.JsonObject part, double hours) {
		java.util.Map<String, Long> shards = jsonCounts(part, "shards");
		if (shards.isEmpty()) return;
		java.util.Map<String, Long> value = jsonCounts(part, "shardValue");
		float[] sc = {0.5f, 0.66f, 0.82f};
		rows.add(new Row.Table(new String[]{"Shard", "Got", "Per hour", "Coins"}, sc, true));
		shards.entrySet().stream().sorted((a, b) -> Long.compare(value.getOrDefault(b.getKey(), 0L), value.getOrDefault(a.getKey(), 0L)))
				.forEach(e -> rows.add(new Row.Table(new String[]{"§b" + e.getKey(), TextUtil.fmt(e.getValue()), TextUtil.fmt(hours > 0 ? e.getValue() / hours : 0),
						value.containsKey(e.getKey()) ? "§6" + TextUtil.fmt(value.get(e.getKey())) : "§8no price"}, sc, false)));
	}

	static List<Row> dianaAnalytics() {
		List<Row> rows = new ArrayList<>();
		boolean diggingNow = Mod.sessions != null && Mod.sessions.activity() == DIANA;
		List<SessionSummary> past = pastOf(DIANA);
		Analytics.Bests bests = Analytics.bests(past);
		Stats st = Mod.TRACKER.session;
		dev.tige.coaltracker.diana.DianaTracker t = Mod.DIANA;
		if (diggingNow) {
			rows.add(new Row.Cards(List.of(
					new Row.Card("Profit/hr", TextUtil.fmt(st.perHour(st.profit())), Theme.ACCENT),
					new Row.Card("Burrows/hr", TextUtil.fmt(st.perHour(t.burrows())), Theme.GOOD),
					new Row.Card("Profit per burrow", t.burrows() > 0 ? TextUtil.fmt(st.profit() / t.burrows()) : "–", Theme.ACCENT),
					new Row.Card("Mobs/hr", TextUtil.fmt(st.perHour(t.mobCount())), Theme.TEXT))));
			rows.add(new Row.KeyValue("This session", TextUtil.fmt(t.burrows()) + " burrows, " + TextUtil.fmt(t.chains()) + " chains, "
					+ TextUtil.fmt(t.mobCount()) + " mobs, §6" + TextUtil.fmt(t.coinsDug()) + " §7coins dug"));
			if (t.dropCoins() > 0) rows.add(new Row.KeyValue("Valued treasure and drops", "§6" + TextUtil.fmt(t.dropCoins()) + " §7(" + countList(t.drops(), 4) + ")"));
			com.google.gson.JsonObject live = t.toJson();
			dianaMobTable(rows, live, st.hours());
			dianaDropTable(rows, live);
			dianaShardTable(rows, live, st.hours());
		} else {
			rows.add(new Row.Note("You are not doing Diana right now. Live numbers show here once you dig a Griffin burrow.", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Rare creatures"));
		float[] rc = {0.4f, 0.6f, 0.8f};
		rows.add(new Row.Table(new String[]{"Creature", "Mobs since last", "All sessions", "Per 100 mobs"}, rc, true));
		java.util.Map<String, Long> allMobs = new java.util.HashMap<>();
		long allMobCount = 0;
		for (SessionSummary x : Mod.HISTORY.sessionsOf(DIANA)) {
			for (var e : jsonCounts(x.dianaPart(), "mobs").entrySet()) {
				allMobs.merge(e.getKey(), e.getValue(), Long::sum);
				allMobCount += e.getValue();
			}
		}
		for (dev.tige.coaltracker.diana.DianaText.Mob m : dev.tige.coaltracker.diana.DianaText.Mob.values()) {
			if (!m.rare) continue;
			long since = t.sinceLast(m);
			long n = allMobs.getOrDefault(m.key, 0L);
			rows.add(new Row.Table(new String[]{"§d" + m.label, since < 0 ? "§8none yet" : TextUtil.fmt(since), TextUtil.fmt(n),
					allMobCount > 0 ? String.format(java.util.Locale.ROOT, "%.2f", n * 100.0 / allMobCount) : "–"}, rc, false));
		}
		rows.add(new Row.Note("Counted from the \"You dug out a ...\" creature lines. \"Mobs since last\" counts every creature you dug out since that one, across sessions and restarts.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Compared with earlier Diana sessions"));
		float[] cols = {0.5f, 0.75f, 1f};
		rows.add(new Row.Table(new String[]{"", "Profit/hr", "Burrows/hr", "Profit/burrow"}, cols, true));
		if (diggingNow) rows.add(new Row.Table(new String[]{"This session", "§6" + TextUtil.fmt(st.perHour(st.profit())), "§e" + TextUtil.fmt(st.perHour(t.burrows())),
				t.burrows() > 0 ? TextUtil.fmt(st.profit() / t.burrows()) : "–"}, cols, false));
		List<SessionSummary> recent = past.subList(0, Math.min(10, past.size()));
		if (!past.isEmpty()) {
			SessionSummary prev = past.get(0);
			long pb = prev.diana("burrows");
			rows.add(new Row.Table(new String[]{"Previous (" + prev.when() + ")", "§6" + TextUtil.fmt(prev.hours() > 0 ? prev.profit() / prev.hours() : 0),
					"§e" + TextUtil.fmt(prev.dianaPerHour("burrows")), pb > 0 ? TextUtil.fmt(prev.profit() / pb) : "–"}, cols, false));
			double profit = 0;
			long ms = 0, b = 0;
			for (SessionSummary x : recent) {
				profit += x.profit();
				ms += x.activeMs();
				b += x.diana("burrows");
			}
			double h = ms / 3_600_000.0;
			rows.add(new Row.Table(new String[]{"Average of last " + recent.size(), "§6" + TextUtil.fmt(ms < 10_000 ? 0 : profit / h),
					"§e" + TextUtil.fmt(ms < 10_000 ? 0 : b / h), b > 0 ? TextUtil.fmt(profit / b) : "–"}, cols, false));
		} else {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No earlier Diana sessions saved yet." : "Reading saved sessions...", Theme.MUTED));
		}

		SkillTotals tot = totals(Mod.HISTORY.sessionsOf(DIANA));
		if (tot.sessions() > 0) {
			long burrows = 0, coinsDug = 0;
			double profit = 0;
			for (SessionSummary x : Mod.HISTORY.sessionsOf(DIANA)) {
				burrows += x.diana("burrows");
				coinsDug += x.diana("coinsDug");
				profit += x.profit();
			}
			rows.add(new Row.Gap());
			rows.add(new Row.Title("All Diana sessions"));
			rows.add(new Row.KeyValue("Diana time", TextUtil.time(tot.activeMs())));
			rows.add(new Row.KeyValue("Burrows", TextUtil.fmt(burrows) + " §7(" + TextUtil.fmt(allMobCount) + " mobs)"));
			rows.add(new Row.KeyValue("Coins dug", "§6" + TextUtil.fmt(coinsDug)));
			rows.add(new Row.KeyValue("Profit", "§6" + TextUtil.fmt(profit) + " §7(" + TextUtil.fmt(tot.activeMs() < 10_000 ? 0 : profit / (tot.activeMs() / 3_600_000.0)) + "/hr)"));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Diana personal bests"));
		addBest(rows, "Highest coins per hour", bests.coinsPerHour(), s -> TextUtil.fmt(s.coinsPerHour()) + "/hr");
		addBest(rows, "Most coins in a session", bests.coins(), s -> TextUtil.fmt(s.coins()));
		addBest(rows, "Longest session", bests.longest(), s -> TextUtil.time(s.activeMs()));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Diana settings"));
		List<String> mins = List.of("2 minutes", "3 minutes", "5 minutes", "10 minutes", "15 minutes");
		int[] minVals = {2, 3, 5, 10, 15};
		int sel = 2;
		for (int i = 0; i < minVals.length; i++) if (minVals[i] == Mod.cfg.dianaEndMinutes) sel = i;
		rows.add(new Row.Dropdown("End the session after the last burrow by", mins, sel, saving(i -> Mod.cfg.dianaEndMinutes = minVals[i])));
		rows.add(new Row.Note("Profit = coins dug + treasure and drops (Bazaar, or lowest BIN for Auction House items, at the price when found). Griffin Feathers and Ancient Claws count from your inventory and sacks like other materials. No costs are taken off. Read only: the mod never points at burrows.", Theme.MUTED));
		return rows;
	}

	// ---- Dungeons (3.37.0, Tige's request of 2026-11-29, idea S6) --------------------------------

	static final dev.tige.coaltracker.data.Activity DUNG = dev.tige.coaltracker.data.Activity.DUNGEONS;
	static String selectedRun = null;
	static int dungeonRange = 0;

	static String runLine(dev.tige.coaltracker.dungeons.DungeonRun r) {
		return r.finished ? (r.grade == null ? "?" : (r.sPlus() ? "§a" : "§e") + r.grade) + (r.score >= 0 ? " §7" + r.score : "") : "§8not finished";
	}

	static String floorOf(dev.tige.coaltracker.dungeons.DungeonRun r) {
		return r.floor == null ? "?" : (r.floor.master() ? "§c" : "§f") + r.floor.key();
	}

	/** One run's details: result, XP, chests and what was used up. */
	static void runDetails(List<Row> rows, dev.tige.coaltracker.dungeons.DungeonRun r) {
		rows.add(new Row.Title((r.floor == null ? "Run" : r.floor.label()) + " · " + new java.text.SimpleDateFormat("MMM d, HH:mm").format(new java.util.Date(r.id))));
		rows.add(new Row.Cards(List.of(
				new Row.Card("Profit", TextUtil.fmt(r.profit()), r.profit() >= 0 ? Theme.ACCENT : Theme.BAD),
				new Row.Card("Score", r.score >= 0 ? r.score + " " + (r.grade == null ? "" : r.grade) : "–", Theme.GOOD),
				new Row.Card("Run time", r.runMs() > 0 ? TextUtil.time(r.runMs()) : "–", Theme.TEXT),
				new Row.Card("Deaths", r.deaths + (r.ownDeaths > 0 ? " (" + r.ownDeaths + " you)" : ""), Theme.TEXT))));
		if (!r.finished) rows.add(new Row.Note("This run has no end summary: it was left before the score showed.", Theme.MUTED));
		if (r.cataXp > 0 || r.classXp > 0) rows.add(new Row.KeyValue("XP", "§b" + TextUtil.fmt(r.cataXp) + " §7Catacombs" + (r.className != null ? ", §b" + TextUtil.fmt(r.classXp) + " §7" + r.className : "")));
		if (r.secretsPct >= 0 || r.crypts >= 0) rows.add(new Row.KeyValue("Team", (r.secretsPct >= 0 ? String.format(java.util.Locale.ROOT, "%.1f%% secrets", r.secretsPct) : "")
				+ (r.crypts >= 0 ? (r.secretsPct >= 0 ? ", " : "") + r.crypts + " crypts" : "")));
		rows.add(new Row.KeyValue("Loot and costs", "§6" + TextUtil.fmt(r.lootValue()) + " §7loot, §c" + TextUtil.fmt(r.chestCost()) + " §7chests, §c"
				+ TextUtil.fmt(r.kismetCost()) + " §7Kismet, §c" + TextUtil.fmt(r.consumedCost) + " §7used up"));
		float[] cc = {0.4f, 0.62f, 0.81f, 1f};
		if (r.chests.isEmpty()) rows.add(new Row.Note("No chest bought for this run yet. Chests bought later at Croesus are added here.", Theme.MUTED));
		else {
			rows.add(new Row.Table(new String[]{"Chest", "Where", "Value", "Cost", "Profit"}, cc, true));
			for (dev.tige.coaltracker.dungeons.DungeonRun.ChestBuy c : r.chests) {
				rows.add(new Row.Table(new String[]{(c.chest == null ? "?" : c.chest.name) + (c.kismets > 0 ? " §7(" + c.kismets + " reroll)" : ""), c.croesus ? "Croesus" : "End room",
						"§6" + TextUtil.fmt(c.value), "§c" + TextUtil.fmt(c.cost()), (c.profit() >= 0 ? "§a" : "§c") + TextUtil.fmt(c.profit())}, cc, false));
				for (dev.tige.coaltracker.dungeons.DungeonRun.Item i : c.items)
					rows.add(new Row.Table(new String[]{"  §7" + i.name() + (i.count() > 1 ? " x" + TextUtil.fmt(i.count()) : ""), "", i.value() > 0 ? "§6" + TextUtil.fmt(i.value()) : "§8no price", "", ""}, cc, false));
			}
		}
		if (!r.consumed.isEmpty()) rows.add(new Row.KeyValue("Used up", countList(r.consumed, 6) + " §7(§c" + TextUtil.fmt(r.consumedCost) + "§7)"));
	}

	static List<Row> dungeonRuns() {
		List<Row> rows = new ArrayList<>();
		List<dev.tige.coaltracker.dungeons.DungeonRun> all = new ArrayList<>(Mod.DUNGEONS.runs());
		java.util.Collections.reverse(all);
		if (all.isEmpty()) {
			rows.add(new Row.Note("No dungeon runs yet. A run is logged when you enter a dungeon; its score, time and XP come from the summary at the end, its loot from the chests you buy (in the end room or later at Croesus).", Theme.MUTED));
			return rows;
		}
		String profile = Mod.PROFILE.currentId();
		float[] cols = {0.36f, 0.5f, 0.62f, 0.84f, 1f};
		rows.add(new Row.Table(new String[]{"When", "Floor", "Score", "Time", "Chests", "Profit"}, cols, true));
		dev.tige.coaltracker.dungeons.DungeonRun sel = null;
		int shown = 0;
		for (dev.tige.coaltracker.dungeons.DungeonRun r : all) {
			if (profile != null && r.profile != null && !profile.equals(r.profile)) continue;
			if (shown++ >= 200) break;
			String id = String.valueOf(r.id);
			boolean isSel = id.equals(selectedRun);
			if (isSel) sel = r;
			StringBuilder ch = new StringBuilder();
			for (var c : r.chests) ch.append(ch.isEmpty() ? "" : ", ").append(c.chest == null ? "?" : c.chest.name);
			rows.add(new Row.Pick(new String[]{new java.text.SimpleDateFormat("MMM d HH:mm").format(new java.util.Date(r.id)) + (r == Mod.DUNGEONS.current() ? " §a(now)" : ""), floorOf(r), runLine(r),
					r.runMs() > 0 ? TextUtil.time(r.runMs()) : "–", ch.isEmpty() ? "§8none" : ch.toString(), (r.profit() >= 0 ? "§6" : "§c") + TextUtil.fmt(r.profit())}, cols, isSel, () -> selectedRun = id));
		}
		rows.add(new Row.Note("Newest first (up to 200 of this profile's runs). Click a run for its chests. Profit = loot of chests bought minus their cost, Kismet Feathers and items used up in the run.", Theme.MUTED));
		if (sel != null) {
			rows.add(new Row.Gap());
			runDetails(rows, sel);
		}
		return rows;
	}

	static List<Row> dungeonHistory() {
		List<Row> rows = new ArrayList<>();
		List<SessionSummary> all = Mod.HISTORY.sessionsOf(DUNG);
		rows.add(new Row.Buttons(List.of(new Row.Button("Reload", () -> {
			if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, true);
		}))));
		if (all.isEmpty()) {
			rows.add(new Row.Note(Mod.HISTORY.loaded() ? "No saved dungeon sessions yet. A session starts when you enter a dungeon and is saved "
					+ Mod.cfg.dungeonEndMinutes + " minutes after your last run, or when you disconnect or quit." : "Reading saved sessions...", Theme.MUTED));
			return rows;
		}
		float[] cols = {0.3f, 0.46f, 0.58f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Started", "Time", "Runs", "Profit", "Profit/hr", "Runs/hr"}, cols, true));
		SessionSummary selected = null;
		String current = Mod.sessions == null ? null : Mod.sessions.id();
		for (SessionSummary s : all) {
			boolean isSelected = s.id().equals(selectedSession);
			if (isSelected) selected = s;
			com.google.gson.JsonObject p = s.dungeonsPart();
			rows.add(new Row.Pick(new String[]{s.when() + (s.id().equals(current) ? " §a(now)" : "") + (p != null && p.has("mainFloor") ? " §7" + p.get("mainFloor").getAsString() : ""),
					TextUtil.time(s.activeMs()), TextUtil.fmt(s.dungeons("finished")), "§6" + TextUtil.fmt(s.profit()),
					"§6" + TextUtil.fmt(s.hours() > 0 ? s.profit() / s.hours() : 0), "§d" + TextUtil.fmt(s.dungeonsPerHour("finished"))}, cols, isSelected, () -> selectedSession = s.id()));
		}
		rows.add(new Row.Note(all.size() + " dungeon sessions. Click one for its details.", Theme.MUTED));
		if (selected == null) return rows;
		SessionSummary s = selected;
		com.google.gson.JsonObject part = s.dungeonsPart();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Dungeon session of " + s.when()));
		long fin = s.dungeons("finished");
		rows.add(new Row.Cards(List.of(
				new Row.Card("Profit", TextUtil.fmt(s.profit()), Theme.ACCENT),
				new Row.Card("Profit per hour", TextUtil.fmt(s.hours() > 0 ? s.profit() / s.hours() : 0), Theme.ACCENT),
				new Row.Card("Runs per hour", TextUtil.fmt(s.dungeonsPerHour("finished")), Theme.GOOD),
				new Row.Card("Profit per run", fin > 0 ? TextUtil.fmt(s.profit() / fin) : "–", Theme.TEXT))));
		rows.add(new Row.KeyValue("Runs", TextUtil.fmt(fin) + " finished §7of " + TextUtil.fmt(s.dungeons("runs")) + ", " + TextUtil.fmt(s.dungeons("sPlus")) + " S+"
				+ (s.dungeons("avgRunMs") > 0 ? ", average " + TextUtil.time(s.dungeons("avgRunMs")) : "")));
		rows.add(new Row.KeyValue("Loot and costs", "§6" + TextUtil.fmt(s.dungeons("lootValue")) + " §7loot from " + s.dungeons("chestsBought") + " chests, §c" + TextUtil.fmt(s.dungeons("chestCost"))
				+ " §7chests, §c" + TextUtil.fmt(s.dungeons("kismetCost")) + " §7Kismet, §c" + TextUtil.fmt(s.dungeons("consumedCost")) + " §7used up"));
		if (s.dungeons("cataXp") > 0) rows.add(new Row.KeyValue("Catacombs XP", TextUtil.fmt(s.dungeons("cataXp"))));
		floorTable(rows, part);
		if (part != null && part.has("croesusLater") && part.get("croesusLater").isJsonArray() && part.getAsJsonArray("croesusLater").size() > 0)
			rows.add(new Row.Note(part.getAsJsonArray("croesusLater").size() + " Croesus chest(s) bought in this session were for runs of earlier sessions; their loot counts here too.", Theme.MUTED));
		rows.add(sessionGraph(s));
		return rows;
	}

	/** The per floor table of a saved "dungeons" part. */
	static void floorTable(List<Row> rows, com.google.gson.JsonObject part) {
		if (part == null || !part.has("byFloor") || !part.get("byFloor").isJsonObject() || part.getAsJsonObject("byFloor").isEmpty()) return;
		float[] fc = {0.45f, 0.6f, 0.78f, 1f};
		rows.add(new Row.Table(new String[]{"Floor", "Runs", "S+", "Average", "Profit"}, fc, true));
		for (var e : part.getAsJsonObject("byFloor").entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			com.google.gson.JsonObject f = e.getValue().getAsJsonObject();
			long avg = f.has("avgMs") ? f.get("avgMs").getAsLong() : 0;
			rows.add(new Row.Table(new String[]{e.getKey(), f.has("finished") ? f.get("finished").getAsString() : "0", f.has("sPlus") ? f.get("sPlus").getAsString() : "0",
					avg > 0 ? TextUtil.time(avg) : "–", "§6" + TextUtil.fmt(f.has("profit") ? f.get("profit").getAsDouble() : 0)}, fc, false));
		}
	}

	static List<Row> dungeonAnalytics() {
		List<Row> rows = new ArrayList<>();
		boolean now = Mod.sessions != null && Mod.sessions.activity() == DUNG;
		Stats st = Mod.TRACKER.session;
		dev.tige.coaltracker.dungeons.DungeonTracker t = Mod.DUNGEONS;
		if (now) {
			long fin = t.sessionFinished();
			rows.add(new Row.Cards(List.of(
					new Row.Card("Runs/hr", TextUtil.fmt(st.perHour(fin)), Theme.GOOD),
					new Row.Card("Profit/hr", TextUtil.fmt(st.perHour(st.profit())), Theme.ACCENT),
					new Row.Card("Profit per run", fin > 0 ? TextUtil.fmt(st.profit() / fin) : "–", Theme.ACCENT),
					new Row.Card("Average run", t.avgRunMs() > 0 ? TextUtil.time(t.avgRunMs()) : "–", Theme.TEXT))));
			rows.add(new Row.KeyValue("This session", fin + " runs, §6" + TextUtil.fmt(t.loot()) + " §7loot, §c" + TextUtil.fmt(t.chestCost() + t.kismetCost() + t.consumedCost()) + " §7costs"));
			floorTable(rows, t.toJson());
		} else {
			rows.add(new Row.Note("You are not doing dungeons right now. Live numbers show here once you enter a dungeon.", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		String[] ranges = {"Last 7 days", "Last 30 days", "All time"};
		long[] spans = {7L * 86_400_000, 30L * 86_400_000, Long.MAX_VALUE};
		rows.add(new Row.Dropdown("Floors over", List.of(ranges), dungeonRange, i -> dungeonRange = i));
		long cut = spans[dungeonRange] == Long.MAX_VALUE ? 0 : System.currentTimeMillis() - spans[dungeonRange];
		String profile = Mod.PROFILE.currentId();
		List<dev.tige.coaltracker.dungeons.DungeonRun> list = new ArrayList<>();
		for (var r : t.runs()) if (r.id >= cut && (profile == null || r.profile == null || profile.equals(r.profile))) list.add(r);
		var floors = dev.tige.coaltracker.dungeons.DungeonTracker.byFloor(list);
		if (floors.isEmpty()) rows.add(new Row.Note("No runs in that time.", Theme.MUTED));
		else {
			rows.add(new Row.Title("Per floor, " + ranges[dungeonRange].toLowerCase(java.util.Locale.ROOT)));
			float[] fc = {0.2f, 0.32f, 0.44f, 0.58f, 0.7f, 0.85f, 1f};
			rows.add(new Row.Table(new String[]{"Floor", "Runs", "S+", "Average", "Best", "Score", "Profit/run", "Total"}, fc, true));
			for (var f : floors.values())
				rows.add(new Row.Table(new String[]{(f.floor.master() ? "§c" : "§f") + f.floor.key(), f.finished + (f.runs > f.finished ? " §8+" + (f.runs - f.finished) : ""),
						String.format(java.util.Locale.ROOT, "%.0f%%", f.sPlusRate()), f.avgMs() > 0 ? TextUtil.time(f.avgMs()) : "–", f.bestMs > 0 ? TextUtil.time(f.bestMs) : "–",
						f.scored > 0 ? String.format(java.util.Locale.ROOT, "%.0f", f.avgScore()) : "–", "§6" + TextUtil.fmt(f.profitPerRun()), (f.profit >= 0 ? "§6" : "§c") + TextUtil.fmt(f.profit)}, fc, false));
			rows.add(new Row.Note("Runs counts finished runs (§8+ left early§7). Profit includes Croesus chests bought later for those runs. Master Mode floors are their own rows.", Theme.MUTED));
		}

		List<SessionSummary> past = pastOf(DUNG);
		SkillTotals tot = totals(Mod.HISTORY.sessionsOf(DUNG));
		if (tot.sessions() > 0) {
			long runs = 0;
			double profit = 0;
			for (SessionSummary x : Mod.HISTORY.sessionsOf(DUNG)) {
				runs += x.dungeons("finished");
				profit += x.profit();
			}
			rows.add(new Row.Gap());
			rows.add(new Row.Title("All dungeon sessions"));
			rows.add(new Row.KeyValue("Dungeon time", TextUtil.time(tot.activeMs()) + " §7(" + tot.sessions() + " sessions)"));
			rows.add(new Row.KeyValue("Runs", TextUtil.fmt(runs) + " §7(" + TextUtil.fmt(tot.activeMs() < 60_000 ? 0 : runs / (tot.activeMs() / 3_600_000.0)) + "/hr)"));
			rows.add(new Row.KeyValue("Profit", "§6" + TextUtil.fmt(profit) + " §7(" + TextUtil.fmt(tot.activeMs() < 10_000 ? 0 : profit / (tot.activeMs() / 3_600_000.0)) + "/hr)"));
		}
		Analytics.Bests bests = Analytics.bests(past);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Dungeon personal bests"));
		addBest(rows, "Highest coins per hour", bests.coinsPerHour(), s -> TextUtil.fmt(s.coinsPerHour()) + "/hr");
		addBest(rows, "Most coins in a session", bests.coins(), s -> TextUtil.fmt(s.coins()));
		addBest(rows, "Longest session", bests.longest(), s -> TextUtil.time(s.activeMs()));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Dungeon settings"));
		List<String> mins = List.of("2 minutes", "3 minutes", "5 minutes", "10 minutes", "15 minutes");
		int[] minVals = {2, 3, 5, 10, 15};
		int sel = 2;
		for (int i = 0; i < minVals.length; i++) if (minVals[i] == Mod.cfg.dungeonEndMinutes) sel = i;
		rows.add(new Row.Dropdown("End the session after the last run by", mins, sel, saving(i -> Mod.cfg.dungeonEndMinutes = minVals[i])));
		rows.add(new Row.Note("Only results are read: the score summary after a run, and the chests you open. Time in the Dungeon Hub between runs counts as dungeon time. The HUD card shows only in the Dungeon Hub, never inside a dungeon.", Theme.MUTED));
		return rows;
	}
}
