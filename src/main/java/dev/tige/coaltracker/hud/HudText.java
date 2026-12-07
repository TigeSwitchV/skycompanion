package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.List;

/** The text of every HUD element. Kept apart from drawing so it can be checked on its own. */
public final class HudText {
	private HudText() {}

	private static Stats stats() {
		if (!Mod.cfg.showLifetime) return Mod.TRACKER.session;
		return Mod.miningSession() ? Mod.lifetimeView() : Mod.TRACKER.activityLifetime(activity());
	}

	/** The running session's activity (2.23.0). */
	private static dev.tige.coaltracker.data.Activity activity() {
		return Mod.sessions == null ? dev.tige.coaltracker.data.Activity.MINING : Mod.sessions.activity();
	}

	private static String view() {
		if (!Mod.cfg.showLifetime) return "§a[Session]";
		if (!Mod.miningSession()) return "§b[Lifetime]";
		return Mod.lifetimeView() == Mod.TRACKER.profileLifetime ? "§b[Profile lifetime]" : "§b[Lifetime]";
	}

	private static String status() {
		return Mod.TRACKER.stopped ? " §c(stopped)" : Mod.TRACKER.paused ? " §c(paused)"
				: Mod.TRACKER.isIdle(Mod.cfg) ? " §7(idle)" : "";
	}

	/** How many drops the on-screen tracker lists by name; the rest are added up as "Misc". */
	public static final int TOP_DROPS = 2;

	/**
	 * The drops to name on screen: the ones earning the most coins, at most {@link #TOP_DROPS}.
	 * Before anything has earned coins this is Coal and Hard Stone, as it always was.
	 */
	public static List<Material> topDrops(Stats st) {
		return topDrops(st, activity());
	}

	/** As above for one activity: only its items, and the pinned ones (Coal, Hard Stone) only for mining. */
	public static List<Material> topDrops(Stats st, dev.tige.coaltracker.data.Activity a) {
		List<Material> list = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) {
			if (!m.countsIn(a)) continue;
			if ((m.pinned && a == dev.tige.coaltracker.data.Activity.MINING) || st.units[m.index] > 0) list.add(m);
		}
		list.sort(java.util.Comparator.comparingDouble((Material m) -> -st.coinsByMaterial[m.index])
				.thenComparing(m -> !m.pinned).thenComparingInt(m -> m.index));
		List<Material> top = new ArrayList<>(list.subList(0, Math.min(TOP_DROPS, list.size())));
		top.sort(java.util.Comparator.comparingInt(m -> m.index));
		return top;
	}

	private static void materialLines(List<String> lines, Stats st) {
		List<Material> top = topDrops(st);
		long misc = 0;
		for (Material m : MaterialRegistry.ALL) if (!top.contains(m)) misc += st.units[m.index];
		for (Material m : top) {
			long n = st.units[m.index];
			lines.add("§7" + m.label + "/hr: " + m.color + TextUtil.fmt(st.perHour(n)) + " §8(" + TextUtil.fmt(n) + ")");
		}
		if (misc > 0) lines.add("§7Misc/hr: §f" + TextUtil.fmt(st.perHour(misc)) + " §8(" + TextUtil.fmt(misc) + ")");
		long unresolved = Mod.cfg.showLifetime ? 0 : Mod.TRACKER.unresolvedStashItems();
		if (unresolved > 0) lines.add("§7Stash: §e+" + TextUtil.fmt(unresolved) + " unresolved §8(/viewstash material)");
	}

	private static void profitLine(List<String> lines, Stats st) {
		if (st.expenses <= 0) return;
		lines.add("§7Profit: §6" + TextUtil.fmt(Math.max(0, st.profit())) + (st.profit() < 0 ? " §c(-" + TextUtil.fmt(-st.profit()) + ")" : "")
				+ " §8(§6" + TextUtil.fmt(Math.max(0, st.perHour(st.profit()))) + "/hr§8) §7after §c" + TextUtil.fmt(st.expenses) + " §7spent");
	}

	private static String pricesLine() {
		String warn = Mod.cfg.priceMode == Config.PriceMode.NPC ? "" : Mod.PRICES.warning();
		return "§7Prices: " + Mod.priceLabel() + (warn.isEmpty() ? "" : " §c(" + warn + ")");
	}

	/** The original all-in-one tracker. Reads exactly as it did before the HUD was split up. */
	public static List<String> summary() {
		List<String> lines = new ArrayList<>();
		Stats st = stats();
		lines.add("§6§l" + trackerTitle() + " " + view() + status());
		materialLines(lines, st);
		lines.add("§7Coins/hr: §6" + TextUtil.fmt(st.perHour(st.coins)));
		lines.add("§7Coins: §6" + TextUtil.fmt(st.coins) + " §8| §7Time: §f" + TextUtil.time(st.activeMs));
		profitLine(lines, st);
		lines.add(pricesLine());
		String goal = goalLine();
		if (goal != null) lines.add(goal);
		for (Material m : topDrops(st)) {
			lines.add("§7 " + m.label + ": " + String.format("%.2f", Mod.PRICES.perUnit(m))
					+ " each (" + Mod.PRICES.bestSource(m) + ")");
		}
		return lines;
	}

	/** Materials and their rates only. */
	public static List<String> collection() {
		List<String> lines = new ArrayList<>();
		lines.add("§6§lCollection " + view());
		materialLines(lines, stats());
		return lines;
	}

	/** Coins, coins per hour, expenses and profit. */
	public static List<String> profit() {
		List<String> lines = new ArrayList<>();
		Stats st = stats();
		lines.add("§6§lProfit " + view());
		lines.add("§7Coins/hr: §6" + TextUtil.fmt(st.perHour(st.coins)));
		lines.add("§7Coins: §6" + TextUtil.fmt(st.coins));
		profitLine(lines, st);
		lines.add(pricesLine());
		return lines;
	}

	/**
	 * The pinned goal in one line: "Goal 1.00B Coal: 41h 12m (~Dec 3, 42%)". The time is hours of
	 * mining at the recent average rate; the date assumes the usual hours a day. Null without a pinned goal.
	 */
	public static String goalLine() {
		dev.tige.coaltracker.goals.Goal g = dev.tige.coaltracker.goals.Goals.pinned(Mod.cfg.goals);
		if (g == null) return null;
		var p = dev.tige.coaltracker.goals.Goals.progress(g, dev.tige.coaltracker.goals.Goals.live());
		String head = "§7Goal §f" + dev.tige.coaltracker.goals.Goals.hudTitle(g) + "§7: " + (p.approx() ? "§e~ " : "");
		if (!p.known()) return head + "§e" + dev.tige.coaltracker.goals.Goals.unknownHint(g);
		if (p.done()) return head + "§areached!";
		if (p.etaMs() < 0) {
			String d = dev.tige.coaltracker.goals.Goals.date(p, System.currentTimeMillis());
			return head + (d.isEmpty() ? "§8no rate yet" : "§e" + d) + " §8(" + Math.round(p.fraction() * 100) + "%)";
		}
		String date = dev.tige.coaltracker.goals.Goals.date(p, System.currentTimeMillis());
		return head + "§e" + dev.tige.coaltracker.goals.Goals.eta(g, p) + " §8(" + (date.isEmpty() ? "" : date + ", ") + Math.round(p.fraction() * 100) + "%)";
	}

	/** The pinned goal on its own, with the rate it uses. */
	public static List<String> goal() {
		String line = goalLine();
		if (line == null) return List.of();
		List<String> lines = new ArrayList<>();
		lines.add(line);
		var g = dev.tige.coaltracker.goals.Goals.pinned(Mod.cfg.goals);
		var p = dev.tige.coaltracker.goals.Goals.progress(g, dev.tige.coaltracker.goals.Goals.live());
		String rate = dev.tige.coaltracker.goals.Goals.rateText(p);
		if (!rate.isEmpty()) lines.add("§8 " + rate + (p.hoursPerDay() > 0 ? String.format(", %.1fh a day", p.hoursPerDay()) : ""));
		return lines;
	}

	/**
	 * Coleweight (2.15.0): live total (official total at the last sync plus what was counted since),
	 * CW per hour this session, and warnings when something it needs is missing. Always the session.
	 */
	public static List<String> coleweight() {
		List<String> lines = new ArrayList<>();
		Stats st = Mod.TRACKER.session;
		var rates = dev.tige.coaltracker.coleweight.CwLive.rates;
		lines.add("§5§lColeweight" + status());
		if (dev.tige.coaltracker.coleweight.CwLive.known()) {
			long rank = dev.tige.coaltracker.coleweight.CwLive.official.rank();
			lines.add("§7Total: §d" + cw(dev.tige.coaltracker.coleweight.CwLive.total()) + (rank > 0 ? " §8(#" + rank + " at sync)" : ""));
		} else {
			lines.add("§7Total: §erun /skycompanion cw sync");
		}
		if (rates.isEmpty()) {
			lines.add("§cNo Coleweight rates yet");
			return lines;
		}
		double session = dev.tige.coaltracker.coleweight.CwLive.session(st.units);
		lines.add("§7CW/hr: §d" + cw(st.perHour(session)) + " §8(+" + cw(session) + ")");
		if (!Mod.CW.powderSeen()) lines.add("§8Powder not counted: turn on Powders in /tablist");
		long age = System.currentTimeMillis() - rates.fetchedAt();
		if (age > 3 * 86_400_000L) lines.add("§eRates " + age / 86_400_000L + " days old");
		return lines;
	}

	/** "1,234.56" */
	private static String cw(double v) {
		return String.format(java.util.Locale.ROOT, "%,.2f", v);
	}

	/** Active time and whether the clock is running. */
	public static List<String> timer() {
		return List.of("§7Time: §f" + TextUtil.time(stats().activeMs) + status());
	}

	/** Pickaxe ability, drill fuel and forge, as far as the game has shown them. */
	public static List<String> utilities() {
		dev.tige.coaltracker.utilities.MiningUtils u = Mod.UTILS;
		List<String> lines = new ArrayList<>();
		lines.add(abilityLine(System.currentTimeMillis()));
		if (u.fuelFraction() >= 0) {
			lines.add("§7Drill fuel: " + (u.fuelFraction() < 0.10 ? "§c" : "§f") + TextUtil.fmt(u.fuel()) + "§7/" + TextUtil.fmt(u.fuelMax())
					+ " §8(" + Math.round(u.fuelFraction() * 100) + "%)");
		}
		if (!u.forgeReady().isEmpty()) lines.add("§7Forge: §a" + u.forgeReady().size() + " ready");
		return lines;
	}

	/** One line on the pickaxe ability: ready, active, or how long is left. */
	public static String abilityLine(long now) {
		dev.tige.coaltracker.utilities.MiningUtils u = Mod.UTILS;
		String name = u.abilityName().isEmpty() ? "Pickaxe ability" : u.abilityName();
		long left = u.abilitySecondsLeft(now);
		String time = left < 0 ? "" : " " + (u.readyAtEstimated() ? "~" : "") + left + "s";
		return switch (u.ability()) {
			case UNKNOWN -> "§7" + name + ": §8not seen yet";
			case READY -> "§7" + name + ": §aREADY";
			case ACTIVE -> "§7" + name + ": §bactive§7" + (left < 0 ? "" : ", ready in" + time);
			case COOLDOWN -> "§7" + name + ": §e" + (left < 0 ? "on cooldown" : "ready in" + time);
		};
	}

	/** Pickaxe ability cooldown (2.22.0): the ability line and a bar that empties as the cooldown runs. */
	public static List<String> cooldown() {
		long now = System.currentTimeMillis();
		return cooldownLines(abilityLine(now), Mod.UTILS.cooldownFraction(now));
	}

	static final int BAR_CELLS = 20;

	/** The ability line, plus a bar of {@link #BAR_CELLS} cells while the cooldown length is known. */
	public static List<String> cooldownLines(String abilityLine, double fraction) {
		if (fraction <= 0) return List.of(abilityLine);
		int left = (int) Math.ceil(fraction * BAR_CELLS);
		return List.of(abilityLine, "§a" + "|".repeat(BAR_CELLS - left) + "§8" + "|".repeat(left));
	}

	/** Pickaxe ability usage this session (2.18.0): casts vs max, ready-unused time, estimated loss. Off by default. */
	public static List<String> abilityUsage() {
		return dev.tige.coaltracker.utilities.AbilityText.hud(Mod.ABILITY, liveAbility());
	}

	public static dev.tige.coaltracker.utilities.AbilityText.Usage liveAbility() {
		return dev.tige.coaltracker.utilities.AbilityText.Usage.live(Mod.ABILITY, Mod.UTILS.learnedCooldownMs,
				Mod.TRACKER.session.coins, Mod.ACTIVITY.blocks());
	}

	/** The efficiency analyzer, with the lines chosen in Settings. Always the current session. */
	public static List<String> efficiency() {
		return dev.tige.coaltracker.efficiency.EfficiencyText.hud(Mod.ACTIVITY, dev.tige.coaltracker.efficiency.GameSignals.now(),
				Mod.TRACKER.session.coins, Mod.cfg.effHudLines);
	}

	/** Fishing (2.23.0): sea creatures, double hooks, trophy fish, treasure and rare drops this session. */
	public static List<String> fishing() {
		if (activity() != dev.tige.coaltracker.data.Activity.FISHING) return List.of();
		dev.tige.coaltracker.fishing.FishingTracker f = Mod.FISHING;
		Stats st = Mod.TRACKER.session;
		List<String> lines = new ArrayList<>();
		FISH_LINE.observe(st.activeMs, f.seaCreatures());
		lines.add("§3§lFishing" + status());
		lines.add("§7Sea creatures/hr: §b" + TextUtil.fmt(st.perHour(f.seaCreatures())) + " §8(" + TextUtil.fmt(f.seaCreatures()) + ")");
		if (f.doubleHooks() > 0) lines.add("§7Double hooks: §f" + TextUtil.fmt(f.doubleHooks()));
		if (f.trophyCount() > 0) lines.add("§7Trophy fish: §6" + TextUtil.fmt(f.trophyCount()));
		if (f.treasureCount() > 0) lines.add("§7Treasure catches: §e" + TextUtil.fmt(f.treasureCount()));
		if (!f.rareDrops().isEmpty()) lines.add("§7Rare drops: §d" + f.rareDrops().size() + " §8(last: " + f.rareDrops().get(f.rareDrops().size() - 1) + ")");
		return lines;
	}

	/** Foraging (3.14.0): logs and trees per hour, tree gift rewards and bonus drops this session. */
	public static List<String> foraging() {
		if (activity() != dev.tige.coaltracker.data.Activity.FORAGING) return List.of();
		dev.tige.coaltracker.foraging.ForagingTracker f = Mod.FORAGING;
		Stats st = Mod.TRACKER.session;
		long logs = 0;
		for (Material m : MaterialRegistry.ALL) if (m.activity == dev.tige.coaltracker.data.Activity.FORAGING && m.key.endsWith("_LOG")) logs += st.units[m.index];
		FORAGE_LINE.observe(st.activeMs, logs);
		List<String> lines = new ArrayList<>();
		lines.add("§2§lForaging" + status());
		lines.add("§7Logs/hr: §a" + TextUtil.fmt(st.perHour(logs)) + " §8(" + TextUtil.fmt(logs) + ")");
		lines.add("§7Trees/hr: §a" + TextUtil.fmt(st.perHour(f.trees())) + " §8(" + TextUtil.fmt(f.trees()) + " felled)");
		if (f.lastTree() != null) lines.add("§7Last tree: §f" + f.lastTree() + " §8(" + String.format(java.util.Locale.ROOT, "%.0f%%", f.lastPercent()) + " yours)");
		if (f.whispers() > 0) lines.add("§7Whispers/hr: §b" + TextUtil.fmt(st.perHour(f.whispers())));
		if (f.bonusDropCount() > 0) lines.add("§7Bonus drops: §d" + TextUtil.fmt(f.bonusDropCount()));
		return lines;
	}

	/**
	 * Slayer (3.36.0, Tige's lines of 2026-11-29): bosses/hr, profit/hr, profit per boss, average kill time
	 * and the RNG meter.
	 */
	public static List<String> slayer() {
		if (activity() != dev.tige.coaltracker.data.Activity.SLAYER) return List.of();
		dev.tige.coaltracker.slayer.SlayerTracker t = Mod.SLAYER;
		Stats st = Mod.TRACKER.session;
		long now = System.currentTimeMillis();
		List<String> lines = new ArrayList<>();
		SLAYER_LINE.observe(st.activeMs, t.slain());
		dev.tige.coaltracker.slayer.SlayerText.Quest q = t.currentOrLast();
		lines.add("§4§lSlayer" + (q != null ? " §7" + q.label() : "") + status());
		if (t.questActive(now)) lines.add(t.bossUp() ? "§cBoss up §7" + TextUtil.time(now - t.bossUpAt()) : "§7Spawning boss...");
		lines.add("§7Bosses/hr: §c" + TextUtil.fmt(st.perHour(t.slain())) + " §8(" + TextUtil.fmt(t.slain()) + ")");
		lines.add("§7Profit/hr: §6" + TextUtil.fmt(st.perHour(st.profit())) + " §8(" + TextUtil.fmt(st.profit()) + ")");
		if (t.slain() > 0) lines.add("§7Profit/boss: §6" + TextUtil.fmt(st.profit() / t.slain()));
		if (t.avgKillMs() > 0) lines.add("§7Avg kill: §f" + TextUtil.time(t.avgKillMs()));
		String rng = dev.tige.coaltracker.slayer.SlayerView.meterLine(t, q, st.perHour(t.slain()));
		if (rng != null) lines.add(rng);
		return lines;
	}

	/**
	 * Diana (3.50.0, recommended lines): profit/hr, burrows/hr, mobs, Inquisitors and mobs since the last
	 * one, and the best drops. Only while a Diana session runs.
	 */
	public static List<String> diana() {
		if (activity() != dev.tige.coaltracker.data.Activity.DIANA) return List.of();
		dev.tige.coaltracker.diana.DianaTracker t = Mod.DIANA;
		Stats st = Mod.TRACKER.session;
		List<String> lines = new ArrayList<>();
		DIANA_LINE.observe(st.activeMs, t.burrows());
		lines.add("§6§lDiana" + status());
		lines.add("§7Profit/hr: §6" + TextUtil.fmt(st.perHour(st.profit())) + " §8(" + TextUtil.fmt(st.profit()) + ")");
		lines.add("§7Burrows/hr: §e" + TextUtil.fmt(st.perHour(t.burrows())) + " §8(" + TextUtil.fmt(t.burrows()) + ", " + TextUtil.fmt(t.chains()) + " chains)");
		if (t.burrows() > 0) lines.add("§7Profit/burrow: §6" + TextUtil.fmt(st.profit() / t.burrows()));
		lines.add("§7Mobs: §c" + TextUtil.fmt(t.mobCount()) + " §8· §7Inquisitors: §d" + TextUtil.fmt(t.mob(dev.tige.coaltracker.diana.DianaText.Mob.MINOS_INQUISITOR)));
		long since = t.sinceLast(dev.tige.coaltracker.diana.DianaText.Mob.MINOS_INQUISITOR);
		if (since >= 0) lines.add("§7Since Inquisitor: §f" + TextUtil.fmt(since) + " mobs");
		if (t.coinsDug() > 0) lines.add("§7Coins dug: §6" + TextUtil.fmt(t.coinsDug()));
		if (t.shardCount() > 0) lines.add("§7Shards: §b" + TextUtil.fmt(t.shardCount()) + " §8(§6" + TextUtil.fmt(t.shardCoins()) + "§8)");
		return lines;
	}

	/**
	 * Dungeons (3.37.0, Tige's lines of 2026-11-29): runs, runs/hr, average run time, profit/hr and the last
	 * run's score and profit. Shown only in the Dungeon Hub, never inside a dungeon (Tige's choice).
	 */
	public static List<String> dungeons() {
		if (activity() != dev.tige.coaltracker.data.Activity.DUNGEONS || !dev.tige.coaltracker.dungeons.Dungeons.showCard()) return List.of();
		dev.tige.coaltracker.dungeons.DungeonTracker t = Mod.DUNGEONS;
		Stats st = Mod.TRACKER.session;
		long fin = t.sessionFinished();
		List<String> lines = new ArrayList<>();
		dev.tige.coaltracker.dungeons.DungeonText.Floor main = t.mainFloor();
		lines.add("§5§lDungeons" + (main != null ? " §7" + main.key() : "") + status());
		lines.add("§7Runs: §d" + TextUtil.fmt(fin) + " §8· §7" + TextUtil.fmt(st.perHour(fin)) + "/hr");
		if (t.avgRunMs() > 0) lines.add("§7Avg run: §f" + TextUtil.time(t.avgRunMs()));
		lines.add("§7Profit/hr: §6" + TextUtil.fmt(st.perHour(st.profit())) + " §8(" + TextUtil.fmt(st.profit()) + ")");
		dev.tige.coaltracker.dungeons.DungeonRun last = t.lastFinished();
		if (last != null && t.sessionRuns().contains(last))
			lines.add("§7Last: §f" + (last.floor == null ? "" : last.floor.key() + " ") + (last.grade == null ? "" : (last.sPlus() ? "§a" : "§e") + last.grade + " §7" + last.score)
					+ " §8· " + (last.profit() >= 0 ? "§6" : "§c") + TextUtil.fmt(last.profit()));
		return lines;
	}

	/** Totals across every material, and the best earner. */
	public static List<String> stats_() {
		List<String> lines = new ArrayList<>();
		Stats st = stats();
		long total = 0;
		Material top = null;
		for (Material m : MaterialRegistry.ALL) {
			total += st.units[m.index];
			if (st.coinsByMaterial[m.index] > 0 && (top == null || st.coinsByMaterial[m.index] > st.coinsByMaterial[top.index])) top = m;
		}
		lines.add("§6§lMining Stats " + view());
		lines.add("§7Items/hr: §f" + TextUtil.fmt(st.perHour(total)) + " §8(" + TextUtil.fmt(total) + ")");
		if (Mod.BLOCKS.total() > 0) {
			lines.add("§7Blocks/hr: §f" + TextUtil.fmt(st == Mod.TRACKER.session ? st.perHour(Mod.BLOCKS.total()) : 0) + " §8(" + TextUtil.fmt(Mod.BLOCKS.total()) + " this session)");
		}
		if (top != null) {
			lines.add("§7Top earner: " + top.color + top.label + " §6" + TextUtil.fmt(st.coinsByMaterial[top.index])
					+ " §8(" + Math.round(100 * st.coinsByMaterial[top.index] / Math.max(1, st.coins)) + "%)");
		}
		return lines;
	}

	// ---- card style (3.0.0) --------------------------------------------------------------------

	// V28 (3.107.0): each activity card's own per-hour line, fed by the card's text builder above (a few times a second).
	static final CountSeries FISH_LINE = new CountSeries();
	static final CountSeries FORAGE_LINE = new CountSeries();
	static final CountSeries SLAYER_LINE = new CountSeries();
	static final CountSeries DIANA_LINE = new CountSeries();

	/** Whether cards draw sparklines (V28, {@code Config.cardSparklines}). */
	public static boolean sparklinesOn() {
		return Mod.cfg == null || Mod.cfg.cardSparklines;
	}

	/**
	 * V28: the per-hour line for HUD element {@code id}'s card: sea creatures (fishing), logs (foraging), bosses
	 * (slayer), burrows (Diana). Null for other elements, with the switch off or in the lifetime view.
	 */
	public static double[] cardSpark(String id) {
		if (!sparklinesOn() || Mod.cfg.showLifetime) return null;
		CountSeries s = switch (id) {
			case "fishing" -> FISH_LINE;
			case "foraging" -> FORAGE_LINE;
			case "slayer" -> SLAYER_LINE;
			case "diana" -> DIANA_LINE;
			default -> null;
		};
		return s == null ? null : s.perHour();
	}

	private static int sparkKey = -1;
	private static double[] sparkCache = new double[0];

	/** Coins per hour through the session, at most 40 points (recomputed only when a sample is added). */
	public static double[] spark() {
		var samples = Mod.sessions == null ? List.<dev.tige.coaltracker.tracking.SessionManager.Sample>of() : Mod.sessions.samples();
		int key = samples.size() * 31 + (samples.isEmpty() ? 0 : (int) samples.get(samples.size() - 1).activeMs());
		if (key == sparkKey) return sparkCache;
		long[] t = new long[samples.size()];
		double[] coins = new double[samples.size()];
		for (int i = 0; i < t.length; i++) {
			t[i] = samples.get(i).activeMs();
			coins[i] = samples.get(i).coins();
		}
		sparkCache = dev.tige.coaltracker.analytics.Analytics.downsample(dev.tige.coaltracker.analytics.Analytics.rateSeries(t, coins), 40);
		sparkKey = key;
		return sparkCache;
	}

	/** Coins per hour over the last 10 minutes of mining, or -1 before there are 10 minutes. */
	static double recentRate() {
		var samples = Mod.sessions == null ? List.<dev.tige.coaltracker.tracking.SessionManager.Sample>of() : Mod.sessions.samples();
		long[] t = new long[samples.size()];
		double[] coins = new double[samples.size()];
		for (int i = 0; i < t.length; i++) {
			t[i] = samples.get(i).activeMs();
			coins[i] = samples.get(i).coins();
		}
		return dev.tige.coaltracker.analytics.Analytics.windowRate(t, coins, 600_000);
	}

	/** "▲ 6% last 10 min vs average", or "" when there is nothing to compare. */
	public static String trend(double recent, double average) {
		if (recent < 0 || average <= 0) return "";
		long pct = Math.round((recent / average - 1) * 100);
		if (pct == 0) return "Last 10 min: same as average";
		return (pct > 0 ? "▲ " : "▼ ") + Math.abs(pct) + "% last 10 min vs average";
	}

	/**
	 * The tracker's title. A mining session is named after what earned it the most coins (3.107.0, Tige's
	 * request of 2026-12-06: "Gemstone Session", "Coal Session"...); the Lifetime view is "Mining Tracker".
	 */
	static String trackerTitle() {
		if (!Mod.miningSession()) return activity().label + " Tracker";
		if (Mod.cfg.showLifetime) return "Mining Tracker";
		if (Mod.sessions != null) return Mod.sessions.method().sessionTitle();
		Stats s = Mod.TRACKER.session;
		return dev.tige.coaltracker.data.MiningMethod.classify(s.coinsByMaterial, s.units).sessionTitle();
	}

	/** The tracker element as a card: headline rate, graph, stat row, top drops plus Misc, profit, goal. */
	public static CardModel.Tracker trackerCard() {
		Stats st = stats();
		boolean session = !Mod.cfg.showLifetime;
		dev.tige.coaltracker.data.Activity act = activity();
		String title = trackerTitle();
		String area = Mod.LOCATION.area() == null ? "" : Mod.LOCATION.area();
		String sub = (area.isEmpty() ? "" : area + " · ") + dev.tige.coaltracker.gui.Pages.viewName();
		if (Mod.cfg.loadoutChip && Mod.sessions != null && !Mod.sessions.loadoutNow().isEmpty()) {
			sub += " · " + Mod.sessions.loadoutNow();
			sub = dev.tige.coaltracker.gui.Ui.fit(sub, dev.tige.coaltracker.gui.Ui.Weight.REGULAR, dev.tige.coaltracker.gui.Ui.Size.SMALL, HudCards.TRACKER_WIDTH - 2 * HudCards.PAD);
		}
		String status;
		int statusColor;
		if (Mod.TRACKER.stopped) { status = "Stopped"; statusColor = dev.tige.coaltracker.gui.Theme.BAD; }
		else if (Mod.TRACKER.paused) { status = "Paused"; statusColor = dev.tige.coaltracker.gui.Theme.BAD; }
		else if (Mod.TRACKER.isIdle(Mod.cfg)) { status = "Idle"; statusColor = dev.tige.coaltracker.gui.Theme.WARN; }
		else { status = act.label; statusColor = dev.tige.coaltracker.gui.Theme.GOOD; }

		double avg = st.perHour(st.coins);
		String trend = "";
		int trendColor = dev.tige.coaltracker.gui.Theme.GOOD;
		double[] spark = new double[0];
		if (session) {
			double recent = recentRate();
			trend = trend(recent, avg);
			if (recent >= 0 && recent < avg) trendColor = 0xFFF0A050;
			if (sparklinesOn()) spark = spark();
		}

		List<Material> top = topDrops(st);
		List<String> labels = new ArrayList<>(), values = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		for (Material m : top) {
			String name = m.label.length() > 10 && m.label.contains(" ") ? m.label.substring(m.label.lastIndexOf(' ') + 1) : m.label;
			labels.add(name.toUpperCase(java.util.Locale.ROOT) + "/HR");
			values.add(TextUtil.fmt(st.perHour(st.units[m.index])));
			colors.add(dev.tige.coaltracker.gui.Theme.TEXT);
		}
		labels.add("TIME");
		values.add(TextUtil.time(st.activeMs));
		colors.add(dev.tige.coaltracker.gui.Theme.BLUE);

		List<CardModel.Drop> drops = new ArrayList<>();
		long miscUnits = 0;
		double miscCoins = 0;
		int miscKinds = 0;
		for (Material m : MaterialRegistry.ALL) {
			if (top.contains(m) || st.units[m.index] <= 0) continue;
			miscUnits += st.units[m.index];
			miscCoins += st.coinsByMaterial[m.index];
			miscKinds++;
		}
		for (Material m : top) {
			int c = dev.tige.coaltracker.gui.Theme.legacy(m.color);
			if (c == 0xFF000000 || c == 0xFF555555) c = 0xFF9AA0AA; // black or dark grey (coal) would vanish on the card
			drops.add(new CardModel.Drop(m.label, TextUtil.fmt(st.units[m.index]), TextUtil.fmt(st.coinsByMaterial[m.index]), c));
		}
		double[] other = st.otherTotals();
		if (!st.other.isEmpty()) {
			miscUnits += (long) other[0];
			miscCoins += other[1];
			miscKinds += st.other.size();
		}
		if (miscKinds > 0) drops.add(new CardModel.Drop("Misc (" + miscKinds + ")", TextUtil.fmt(miscUnits), TextUtil.fmt(miscCoins), 0xFF9AA4B2));

		String profitLabel = "", profit = "";
		if (st.expenses > 0) {
			profitLabel = "Profit after " + TextUtil.fmt(st.expenses) + " spent";
			profit = (st.profit() < 0 ? "-" : "") + TextUtil.fmt(Math.abs(st.profit()));
		}

		String goalLabel = "", goalRight = "";
		double goalFraction = -1;
		dev.tige.coaltracker.goals.Goal g = dev.tige.coaltracker.goals.Goals.pinned(Mod.cfg.goals);
		if (g != null) {
			var p = dev.tige.coaltracker.goals.Goals.progress(g, dev.tige.coaltracker.goals.Goals.live());
			goalLabel = "Goal " + dev.tige.coaltracker.goals.Goals.hudTitle(g);
			if (!p.known()) goalRight = g.isCollection() ? "open /collection once" : dev.tige.coaltracker.goals.Goals.unknownHint(g);
			else if (p.done()) { goalRight = "reached!"; goalFraction = 1; }
			else {
				goalFraction = p.fraction();
				String date = p.etaMs() < 0 ? "" : dev.tige.coaltracker.goals.Goals.date(p, System.currentTimeMillis());
				String d2 = p.etaMs() < 0 ? dev.tige.coaltracker.goals.Goals.date(p, System.currentTimeMillis()) : "";
				goalRight = (p.approx() ? "~ " : "") + (p.etaMs() < 0 ? (d2.isEmpty() ? "no rate yet" : d2) : dev.tige.coaltracker.goals.Goals.eta(g, p) + (date.isEmpty() ? "" : " · " + date)) + " · " + Math.round(p.fraction() * 100) + "%";
			}
		}

		List<String> warnings = new ArrayList<>();
		long unresolved = Mod.cfg.showLifetime ? 0 : Mod.TRACKER.unresolvedStashItems();
		if (unresolved > 0) warnings.add("Stash: +" + TextUtil.fmt(unresolved) + " unresolved (/viewstash material)");
		String warn = Mod.cfg.priceMode == Config.PriceMode.NPC ? "" : Mod.PRICES.warning();
		if (!warn.isEmpty()) warnings.add("Prices: " + warn);

		int inner = HudCards.TRACKER_WIDTH - 2 * HudCards.PAD;
		warnings.replaceAll(w -> dev.tige.coaltracker.gui.Ui.fit(w, dev.tige.coaltracker.gui.Ui.Weight.REGULAR, dev.tige.coaltracker.gui.Ui.Size.SMALL, inner));
		String footLeft = Mod.priceLabel().replaceAll("§.", "");
		String footRight = ""; // audit U6 (3.62.0): the version is on the dashboard, not the in-game HUD
		int width = HudCards.TRACKER_WIDTH;
		// V7 (3.47.0): with the icon in front, a long title ("Foraging Tracker") must still clear the status pill.
		int titleRoom = inner - (dev.tige.coaltracker.gui.Ui.width(status, dev.tige.coaltracker.gui.Ui.Weight.SEMIBOLD) + 16) - 4
				- (dev.tige.coaltracker.gui.Icons.on() ? HudCards.ICON_SPACE : 0);
		title = dev.tige.coaltracker.gui.Ui.fit(title, dev.tige.coaltracker.gui.Ui.Weight.SEMIBOLD, titleRoom);
		CardModel.Tracker probe = new CardModel.Tracker(title, sub, status, statusColor, TextUtil.fmt(avg), trend, trendColor, TextUtil.fmt(st.coins),
				spark, labels, values, colors, drops, profitLabel, profit, goalLabel, goalRight, goalFraction, warnings, footLeft, footRight, width, 0);
		int height = HudCards.trackerHeight(probe);
		return new CardModel.Tracker(title, sub, status, statusColor, TextUtil.fmt(avg), trend, trendColor, TextUtil.fmt(st.coins),
				spark, labels, values, colors, drops, profitLabel, profit, goalLabel, goalRight, goalFraction, warnings, footLeft, footRight, width, height);
	}
}
