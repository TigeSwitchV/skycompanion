package dev.tige.coaltracker.efficiency;

import dev.tige.coaltracker.core.TextUtil;

import java.util.ArrayList;
import java.util.List;

/** Text for the efficiency command (and later the HUD). Formatting only: no tracking, no maths. */
public final class EfficiencyText {
	private EfficiencyText() {}

	public static String pct(Double v) {
		return v == null ? "–" : String.format("%.1f%%", v);
	}

	public static String num(Double v) {
		return v == null ? "–" : TextUtil.fmt(v);
	}

	/** 1h 05m, 4m 12s, 38s. */
	public static String dur(long ms) {
		long s = Math.max(0, ms) / 1000;
		if (s >= 3600) return String.format("%dh %02dm", s / 3600, (s / 60) % 60);
		if (s >= 60) return String.format("%dm %02ds", s / 60, s % 60);
		return s + "s";
	}

	public static String dur(Double ms) {
		return ms == null ? "–" : ms < 10_000 ? String.format("%.1fs", ms / 1000) : dur(Math.round(ms));
	}

	/** Lines the Efficiency HUD element can show. Names are saved in the config: never rename them. */
	public enum HudLine {
		CURRENT("Current activity"),
		EFFICIENCY("Efficiency % (time breaking your method's blocks)"),
		ACTIVE_PERCENT("Uptime (active mining %)"),
		BLOCKS_PER_ACTIVE_MINUTE("Blocks per active minute"),
		BURST("Current mining burst"),
		PROFIT_PER_ACTIVE_HOUR("Profit per active hour"),
		PROFIT_PER_TOTAL_HOUR("Profit per total hour");

		public final String label;

		HudLine(String label) {
			this.label = label;
		}
	}

	/**
	 * The Efficiency HUD element's text. Uses the tracker's running totals (no copies), so it is
	 * cheap enough to rebuild a few times a second.
	 */
	public static List<String> hud(ActivityTracker t, long now, double coins, java.util.Collection<String> shown) {
		List<String> out = new ArrayList<>();
		long[] ms = t.msByType(now);
		long total = 0;
		for (long v : ms) total += v;
		long active = ms[ActivityType.ACTIVE_MINING.ordinal()];
		out.add("§6§lEfficiency" + (t.isRunning() ? "" : " §7(paused)"));
		for (HudLine l : HudLine.values()) {
			if (!shown.contains(l.name())) continue;
			switch (l) {
				case CURRENT -> {
					ActivityClassifier.Result c = t.current();
					out.add("§7Now: " + (c == null ? "§8not mining" : (c.type() == ActivityType.ACTIVE_MINING ? "§a" : "§f") + c.type().label
							+ (c.confidence() == Confidence.CONFIRMED ? "" : " §8(" + c.confidence().name().toLowerCase() + ")")));
				}
				case EFFICIENCY -> {
					dev.tige.coaltracker.data.MiningMethod mm = t.method.get();
					out.add("§7Efficiency: §a" + pct(EfficiencyCalculator.methodEfficiencyPercent(t.methodMs(mm), total, mm)) + " §8(" + mm.label + ")");
				}
				case ACTIVE_PERCENT -> out.add("§7Uptime: §f" + pct(EfficiencyCalculator.share(active, total)) + " §8of " + dur(total));
				case BLOCKS_PER_ACTIVE_MINUTE -> out.add("§7Blocks/active min: §f" + num(EfficiencyCalculator.rate(t.blocks(), active, 60_000.0)));
				case BURST -> {
					long b = t.currentBurstMs(now);
					out.add("§7Burst: §f" + (b > 0 ? dur(b) : "§8none"));
				}
				case PROFIT_PER_ACTIVE_HOUR -> out.add("§7Profit/active h: §6" + num(EfficiencyCalculator.rate(coins, active, 3_600_000.0)));
				case PROFIT_PER_TOTAL_HOUR -> out.add("§7Profit/total h: §6" + num(EfficiencyCalculator.rate(coins, total, 3_600_000.0)));
			}
		}
		return out;
	}

	/** Chat line with the method efficiency, for /skycompanion efficiency. */
	public static String coalLine(ActivityTracker t, long now) {
		long[] ms = t.msByType(now);
		long total = 0;
		for (long v : ms) total += v;
		dev.tige.coaltracker.data.MiningMethod mm = t.method.get();
		if (mm == dev.tige.coaltracker.data.MiningMethod.UNLABELED) return "§7Efficiency % needs a mining method: nothing has dropped yet this session.";
		if (t.blocks() <= 0) return "§7Efficiency % needs counted blocks (the block hook has not counted any yet).";
		long m = t.methodMs(mm);
		return "§aEfficiency " + pct(EfficiencyCalculator.methodEfficiencyPercent(m, total, mm)) + " §7(" + mm.label + ")"
				+ " = " + dur(m) + " breaking " + (mm == dev.tige.coaltracker.data.MiningMethod.MIXED ? "method" : mm.label.toLowerCase()) + " blocks of " + dur(total) + " tracked"
				+ " §8(" + TextUtil.fmt(t.methodBlocks(mm)) + " of " + TextUtil.fmt(t.blocks()) + " blocks)";
	}

	/** Chat lines for /skycompanion efficiency. */
	public static List<String> report(EfficiencyStats st, ActivityClassifier.Result now, boolean running, boolean hookActive, long burstMs) {
		List<String> out = new ArrayList<>();
		String state = !running ? "§7paused (starts when you mine)" : now == null ? "§7running"
				: "§a" + now.type().label + " §7(" + now.confidence().name().toLowerCase() + (now.label() == null ? "" : ", " + now.label()) + ")";
		out.add("§eEfficiency this session §7· now: " + state);
		if (st.totalMs() <= 0) {
			out.add("§7Nothing tracked yet. The tracker starts when you mine in a tracked area.");
		} else {
			out.add("§fTracked " + dur(st.totalMs()) + " §7(not counted: " + dur(st.awayMs()) + " outside the area or paused)");
			StringBuilder sb = new StringBuilder();
			for (ActivityType t : ActivityType.values()) {
				if (sb.length() > 0) sb.append("§7 | ");
				sb.append("§f").append(t.label).append(' ').append(pct(st.percent(t))).append(" §7").append(dur(st.ms(t)));
			}
			out.add(sb.toString());
			out.add("§fDowntime " + pct(st.downtimePercent()) + " §7· classified with confidence: " + pct(st.coveragePercent()));
			out.add("§fBlocks " + TextUtil.fmt(st.blocks()) + " §7· " + num(st.blocksPerActiveMinute()) + "/active min · "
					+ num(st.blocksPerTotalMinute()) + "/total min");
			out.add("§6Profit " + num(st.profitPerActiveHour()) + "/active h §7· " + num(st.profitPerTotalHour()) + "/total h");
			out.add("§fBursts " + st.burstCount() + " §7· longest " + dur(st.longestBurstMs()) + " · average " + dur(st.avgBurstMs())
					+ " · gap between " + dur(st.avgGapBetweenBurstsMs()) + " · per block " + dur(st.avgBreakIntervalMs())
					+ (burstMs > 0 ? " · current " + dur(burstMs) : ""));
			out.add("§fTravel " + String.format("%.0f", st.travelDistance()) + " blocks §7· inventory opened " + st.inventoryOpens() + " times");
		}
		out.add(hookActive ? "§7Block hook: working (mining comes from blocks you break)"
				: "§eBlock hook: no block changes seen yet. Mining is estimated from holding attack until it reports one.");
		return out;
	}
}
