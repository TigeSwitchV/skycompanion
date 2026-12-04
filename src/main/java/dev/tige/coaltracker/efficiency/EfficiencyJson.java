package dev.tige.coaltracker.efficiency;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * The {@code efficiency} object saved in each session file (session format 2, added in 2.9.0;
 * older readers ignore it). Times in the timeline and bursts are milliseconds from the session's
 * {@code startedAt} (UTC), so every interval has an exact UTC time without storing it twice.
 *
 * <pre>
 * timeline: [[type code, startOffsetMs, durationMs, confidence code, label or null], ...]
 *   type codes M T I W D O U (ActivityType), confidence c e u
 * bursts.list: [[startOffsetMs, durationMs, blocks, items, coins], ...]
 * </pre>
 */
public final class EfficiencyJson {
	private EfficiencyJson() {}

	public static final int VERSION = 1;
	/** Bursts saved one by one, at most; all of them always count in the burst totals. */
	public static final int MAX_BURSTS_LISTED = 2_000;

	public static JsonObject build(ActivityTracker t, long now, long items, double coins, EfficiencySettings cfg, boolean storeTimeline) {
		List<ActivityInterval> intervals = t.intervals(now);
		List<Burst> bursts = t.bursts();
		EfficiencyStats st = EfficiencyCalculator.compute(intervals, bursts, t.blocks(), items, coins, t.awayMs(now), t.inventoryOpens());
		long base = t.sessionStartMono();

		JsonObject o = new JsonObject();
		o.addProperty("efficiencyVersion", VERSION);
		JsonObject s = new JsonObject();
		s.addProperty("idleSeconds", cfg.idleMs() / 1000);
		s.addProperty("moveBlocks", cfg.moveBlocks());
		s.addProperty("burstTimeoutSeconds", cfg.burstTimeoutMs() / 1000);
		s.addProperty("transitionSeconds", cfg.transitionMs() / 1000);
		s.addProperty("pauseMinutes", cfg.pauseMs() / 60_000);
		s.addProperty("waitingOnLoading", cfg.waitingOnLoading());
		o.add("settings", s);

		o.addProperty("trackedMs", st.totalMs());
		o.addProperty("awayMs", st.awayMs());
		o.addProperty("stretches", t.spans());
		JsonObject ms = new JsonObject(), count = new JsonObject();
		for (ActivityType a : ActivityType.values()) {
			ms.addProperty(a.name(), st.ms(a));
			count.addProperty(a.name(), st.intervalsByType().getOrDefault(a, 0));
		}
		o.add("activityMs", ms);
		o.add("activityIntervals", count);
		JsonObject conf = new JsonObject();
		for (Confidence c : Confidence.values()) conf.addProperty(c.name().toLowerCase(), st.msByConfidence().get(c));
		o.add("confidenceMs", conf);

		JsonObject m = new JsonObject();
		num(m, "activeMiningPercent", st.percent(ActivityType.ACTIVE_MINING));
		num(m, "coalSharePercent", EfficiencyCalculator.coalSharePercent(t.blocks(), t.coalBlocks()));
		dev.tige.coaltracker.data.MiningMethod method = t.method.get();
		num(m, "efficiencyPercent", EfficiencyCalculator.methodEfficiencyPercent(t.methodMs(method), st.totalMs(), method));
		// The 2.13.0 formula (uptime x coal share), kept for comparison with older sessions.
		num(m, "coalEfficiencyPercentOld", EfficiencyCalculator.efficiencyPercent(st.ms(ActivityType.ACTIVE_MINING), st.totalMs(), t.blocks(), t.coalBlocks()));
		num(m, "travelPercent", st.percent(ActivityType.TRAVELING));
		num(m, "inventoryPercent", st.percent(ActivityType.INVENTORY_MANAGEMENT));
		num(m, "downtimePercent", st.downtimePercent());
		num(m, "coveragePercent", st.coveragePercent());
		num(m, "blocksPerTotalMinute", st.blocksPerTotalMinute());
		num(m, "blocksPerActiveMinute", st.blocksPerActiveMinute());
		num(m, "itemsPerTotalHour", st.itemsPerTotalHour());
		num(m, "itemsPerActiveHour", st.itemsPerActiveHour());
		num(m, "profitPerTotalHour", st.profitPerTotalHour());
		num(m, "profitPerActiveHour", st.profitPerActiveHour());
		o.add("metrics", m);

		o.addProperty("blocks", t.blocks());
		o.addProperty("coalBlocks", t.coalBlocks());
		// Time spent breaking each mining method's blocks (2.16.0). efficiencyPercent = methodMs[method] / trackedMs.
		o.addProperty("efficiencyMethod", "time breaking the method's blocks");
		o.addProperty("miningMethod", method.label);
		JsonObject mms = new JsonObject(), mbl = new JsonObject();
		for (dev.tige.coaltracker.data.MiningMethod mm : dev.tige.coaltracker.data.MiningMethod.values()) {
			if (!mm.isGroup()) continue;
			mms.addProperty(mm.label, t.methodMs(mm));
			mbl.addProperty(mm.label, t.methodBlocks(mm));
		}
		o.add("methodMs", mms);
		o.add("methodBlocks", mbl);
		o.addProperty("blocksSource", t.hookActive() ? "block hook" : "unavailable");
		o.addProperty("items", items);
		o.addProperty("coins", coins);
		o.addProperty("inventoryOpens", t.inventoryOpens());
		o.addProperty("travelDistance", Math.round(st.travelDistance()));

		JsonObject b = new JsonObject();
		b.addProperty("count", st.burstCount());
		b.addProperty("longestMs", st.longestBurstMs());
		num(b, "avgMs", st.avgBurstMs());
		num(b, "avgGapMs", st.avgGapBetweenBurstsMs());
		num(b, "avgBreakIntervalMs", st.avgBreakIntervalMs());
		num(b, "blocksPerMinute", st.avgBurstBlocksPerMinute());
		b.addProperty("dropsAre", "estimated");
		JsonArray list = new JsonArray();
		for (int i = 0; i < bursts.size() && i < MAX_BURSTS_LISTED; i++) {
			Burst x = bursts.get(i);
			JsonArray row = new JsonArray();
			row.add(x.start - base);
			row.add(x.duration());
			row.add(x.blocks);
			row.add(x.items);
			row.add(Math.round(x.coins * 100) / 100.0);
			list.add(row);
		}
		b.add("list", list);
		o.add("bursts", b);

		o.addProperty("timelineStored", storeTimeline);
		o.addProperty("timelineFolded", t.folded());
		if (storeTimeline) {
			JsonArray tl = new JsonArray();
			for (ActivityInterval i : intervals) {
				JsonArray row = new JsonArray();
				row.add(String.valueOf(i.type.code));
				row.add(i.start - base);
				row.add(i.duration());
				row.add(String.valueOf(i.confidence.code));
				if (i.label == null) row.add(JsonNull.INSTANCE);
				else row.add(i.label);
				tl.add(row);
			}
			o.add("timeline", tl);
		}
		JsonArray notes = new JsonArray();
		notes.add("Tracked time is time spent mining in a tracked area; time outside it, paused, or after " + cfg.pauseMs() / 60_000
				+ " min without mining is awayMs and is not in any percentage");
		notes.add("Burst drops are estimates: sack messages arrive up to 30 s late");
		if (!t.hookActive()) notes.add("Block hook not active: mining was estimated from holding attack on a block");
		o.add("notes", notes);
		return o;
	}

	private static void num(JsonObject o, String key, Double v) {
		if (v == null || v.isNaN() || v.isInfinite()) o.add(key, JsonNull.INSTANCE);
		else o.addProperty(key, Math.round(v * 1000) / 1000.0);
	}
}
