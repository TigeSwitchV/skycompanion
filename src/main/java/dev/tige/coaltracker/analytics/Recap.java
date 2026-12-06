package dev.tige.coaltracker.analytics;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.data.MiningMethod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The short recap of a finished session (Tige, 2026-11-21): coins and coins/hr against the average
 * for the same mining method, mining time, efficiency, top two drops, best two-minute stretch and
 * goal progress. Pure text building over saved session data, so it is the same in chat, the
 * command and the dashboard. Lines carry Minecraft colour codes; strip them for plain text.
 */
public final class Recap {
	private Recap() {}

	/** Sessions with less mining than this get no automatic recap in chat (the command still shows it). */
	public static final long MIN_CHAT_MS = 60_000;
	/** Sessions the method average needs before "vs your average" is shown. */
	public static final int MIN_AVERAGE_SESSIONS = 1;

	/** One goal's line: what the session added and where the goal stands now. */
	public record GoalLine(String label, double target, double gained, Double fractionNow) {}

	/**
	 * The recap lines for a session.
	 * @param heading "Session recap" or "Last session"
	 * @param history saved sessions to average over (the session itself is skipped if it is in there)
	 * @param goals goal lines worked out by the caller (may be empty)
	 */
	public static List<String> lines(String heading, SessionSummary s, List<SessionSummary> history, List<GoalLine> goals) {
		List<String> out = new ArrayList<>();
		if (s.activity() != dev.tige.coaltracker.data.Activity.MINING) return otherActivity(heading, s, history, goals);
		MiningMethod method = s.method();
		out.add("§6§l" + heading + " §7" + s.when() + " · " + method.label);

		StringBuilder coins = new StringBuilder("§fCoins §6" + TextUtil.fmt(s.coins()));
		if (s.activeMs() >= 10_000) coins.append(" §7· §6").append(TextUtil.fmt(s.coinsPerHour())).append("/hr");
		Analytics.Average avg = methodAverage(s, history, method);
		if (avg.sessions() >= MIN_AVERAGE_SESSIONS && avg.coinsPerHour() > 0 && s.activeMs() >= 10_000) {
			double pct = (s.coinsPerHour() / avg.coinsPerHour() - 1) * 100;
			coins.append(pct >= 0 ? " §a+" : " §c").append(String.format(Locale.ROOT, "%.0f%%", pct))
					.append(" §7vs your ").append(method.isGroup() ? method.label + " " : "").append("average");
		}
		out.add(coins.toString());

		StringBuilder time = new StringBuilder("§fMining §b" + TextUtil.time(s.activeMs()));
		Double eff = efficiencyPercent(s.raw());
		if (eff != null) time.append(" §7· Efficiency §b").append(String.format(Locale.ROOT, "%.0f%%", eff));
		if (s.endedAt() > s.startedAt()) time.append(" §7· Uptime ").append(String.format(Locale.ROOT, "%.0f%%", s.uptime() * 100));
		double cw = coleweightGained(s.raw());
		if (cw > 0) time.append(" §7· Coleweight §d+").append(String.format(Locale.ROOT, "%.2f", cw));
		out.add(time.toString());
		String loadout = dev.tige.coaltracker.loadout.LoadoutStats.recapLine(s.raw());
		if (loadout != null) out.add(loadout);

		String ability = dev.tige.coaltracker.utilities.AbilityText.recapLine(s.raw());
		if (ability != null) out.add(ability);

		String buffs = dev.tige.coaltracker.events.MiningEvents.recapLine(s.raw());
		if (buffs != null) out.add(buffs);

		List<Material> top = topDrops(s, 2);
		if (!top.isEmpty()) {
			StringBuilder drops = new StringBuilder("§fTop drops ");
			for (int i = 0; i < top.size(); i++) {
				Material m = top.get(i);
				if (i > 0) drops.append("§7, ");
				drops.append("§f").append(m.label).append(" §7").append(TextUtil.fmt(s.units()[m.index]))
						.append(" (§6").append(TextUtil.fmt(s.coinsByMaterial()[m.index])).append("§7)");
			}
			out.add(drops.toString());
		}

		double best = bestStretch(s);
		if (best > 0) out.add("§fBest 2 min §6" + TextUtil.fmt(best) + "/hr");

		for (GoalLine g : goals) {
			StringBuilder line = new StringBuilder("§fGoal §e" + TextUtil.fmt(g.target()) + " " + g.label() + " §a+" + TextUtil.fmt(g.gained()));
			if (g.fractionNow() != null) line.append(" §7· now ").append(String.format(Locale.ROOT, "%.1f%%", g.fractionNow() * 100));
			out.add(line.toString());
		}
		return out;
	}

	/** Recap of a session of another activity (2.23.0): compared only with sessions of the same activity. */
	static List<String> otherActivity(String heading, SessionSummary s, List<SessionSummary> history, List<GoalLine> goals) {
		List<String> out = new ArrayList<>();
		dev.tige.coaltracker.data.Activity a = s.activity();
		out.add("§6§l" + heading + " §7" + s.when() + " · " + a.label);
		StringBuilder coins = new StringBuilder("§fCoins §6" + TextUtil.fmt(s.coins()));
		if (s.activeMs() >= 10_000) coins.append(" §7· §6").append(TextUtil.fmt(s.coinsPerHour())).append("/hr");
		List<SessionSummary> same = new ArrayList<>();
		for (SessionSummary h : history) if (h.activity() == a && !h.id().equals(s.id())) same.add(h);
		Analytics.Average avg = Analytics.average(same);
		if (avg.sessions() >= MIN_AVERAGE_SESSIONS && avg.coinsPerHour() > 0 && s.activeMs() >= 10_000) {
			double pct = (s.coinsPerHour() / avg.coinsPerHour() - 1) * 100;
			coins.append(pct >= 0 ? " §a+" : " §c").append(String.format(Locale.ROOT, "%.0f%%", pct)).append(" §7vs your average");
		}
		out.add(coins.toString());
		StringBuilder time = new StringBuilder("§f" + a.label + " §b" + TextUtil.time(s.activeMs()));
		com.google.gson.JsonObject part = s.raw() != null && s.raw().has(a.key) && s.raw().get(a.key).isJsonObject() ? s.raw().getAsJsonObject(a.key) : null;
		if (part != null && part.has("seaCreatures")) {
			long sc = part.get("seaCreatures").getAsLong();
			time.append(" §7· Sea creatures §b").append(TextUtil.fmt(sc));
			if (s.activeMs() >= 60_000) time.append(" §7(").append(TextUtil.fmt(sc / s.hours())).append("/hr)");
		}
		if (part != null && part.has("trees")) {
			long trees = part.get("trees").getAsLong();
			time.append(" §7· Trees §a").append(TextUtil.fmt(trees));
			if (s.activeMs() >= 60_000) time.append(" §7(").append(TextUtil.fmt(trees / s.hours())).append("/hr)");
		}
		out.add(time.toString());
		String loadout = dev.tige.coaltracker.loadout.LoadoutStats.recapLine(s.raw());
		if (loadout != null) out.add(loadout);
		if (a == dev.tige.coaltracker.data.Activity.SLAYER && part != null) {
			// Slayer (3.36.0): bosses, profit after quest cost, average kill time.
			long bosses = part.has("bosses") ? part.get("bosses").getAsLong() : 0;
			StringBuilder b = new StringBuilder("§fBosses §c" + TextUtil.fmt(bosses));
			if (s.activeMs() >= 60_000) b.append(" §7(").append(TextUtil.fmt(bosses / s.hours())).append("/hr)");
			if (part.has("mainQuest")) b.append(" §7· ").append(part.get("mainQuest").getAsString());
			if (part.has("avgKillMs") && part.get("avgKillMs").getAsLong() > 0) b.append(" §7· avg kill §f").append(TextUtil.time(part.get("avgKillMs").getAsLong()));
			out.add(b.toString());
			StringBuilder p = new StringBuilder("§fProfit §6" + TextUtil.fmt(s.profit()));
			if (s.activeMs() >= 10_000) p.append(" §7· §6").append(TextUtil.fmt(s.profit() / s.hours())).append("/hr");
			if (bosses > 0) p.append(" §7· §6").append(TextUtil.fmt(s.profit() / bosses)).append("/boss");
			p.append(" §7(after §c").append(TextUtil.fmt(s.expenses())).append(" §7quest cost)");
			out.add(p.toString());
		}
		if (a == dev.tige.coaltracker.data.Activity.DIANA && part != null) {
			// Diana (3.50.0): burrows, mobs, Inquisitors, coins dug and profit per burrow.
			long burrows = part.has("burrows") ? part.get("burrows").getAsLong() : 0;
			StringBuilder b = new StringBuilder("§fBurrows §e" + TextUtil.fmt(burrows));
			if (s.activeMs() >= 60_000) b.append(" §7(").append(TextUtil.fmt(burrows / s.hours())).append("/hr)");
			if (part.has("mobsTotal")) b.append(" §7· Mobs §c").append(TextUtil.fmt(part.get("mobsTotal").getAsLong()));
			if (part.has("inquisitors") && part.get("inquisitors").getAsLong() > 0) b.append(" §7· Inquisitors §d").append(TextUtil.fmt(part.get("inquisitors").getAsLong()));
			out.add(b.toString());
			StringBuilder p = new StringBuilder("§fProfit §6" + TextUtil.fmt(s.profit()));
			if (s.activeMs() >= 10_000) p.append(" §7· §6").append(TextUtil.fmt(s.profit() / s.hours())).append("/hr");
			if (burrows > 0) p.append(" §7· §6").append(TextUtil.fmt(s.profit() / burrows)).append("/burrow");
			if (part.has("coinsDug") && part.get("coinsDug").getAsLong() > 0) p.append(" §7(").append(TextUtil.fmt(part.get("coinsDug").getAsLong())).append(" coins dug)");
			out.add(p.toString());
		}
		if (a == dev.tige.coaltracker.data.Activity.DUNGEONS && part != null) {
			// Dungeons (3.37.0): runs, floor, average time, profit after chest, Kismet and used-up costs.
			long runs = part.has("finished") ? part.get("finished").getAsLong() : 0;
			StringBuilder b = new StringBuilder("§fRuns §d" + TextUtil.fmt(runs));
			if (s.activeMs() >= 60_000) b.append(" §7(").append(TextUtil.fmt(runs / s.hours())).append("/hr)");
			if (part.has("mainFloor")) b.append(" §7· ").append(part.get("mainFloor").getAsString());
			if (part.has("avgRunMs") && part.get("avgRunMs").getAsLong() > 0) b.append(" §7· avg §f").append(TextUtil.time(part.get("avgRunMs").getAsLong()));
			if (part.has("sPlus") && runs > 0) b.append(" §7· §a").append(part.get("sPlus").getAsLong()).append(" S+");
			out.add(b.toString());
			StringBuilder p = new StringBuilder("§fProfit §6" + TextUtil.fmt(s.profit()));
			if (s.activeMs() >= 10_000) p.append(" §7· §6").append(TextUtil.fmt(s.profit() / s.hours())).append("/hr");
			if (runs > 0) p.append(" §7· §6").append(TextUtil.fmt(s.profit() / runs)).append("/run");
			p.append(" §7(after §c").append(TextUtil.fmt(s.expenses())).append(" §7chests and items used)");
			out.add(p.toString());
			long best = 0;
			String bestFloor = null;
			if (part.has("byFloor") && part.get("byFloor").isJsonObject()) for (var e : part.getAsJsonObject("byFloor").entrySet()) {
				if (!e.getValue().isJsonObject()) continue;
				long ms = e.getValue().getAsJsonObject().has("bestMs") ? e.getValue().getAsJsonObject().get("bestMs").getAsLong() : 0;
				if (ms > 0 && (bestFloor == null || ms < best)) { best = ms; bestFloor = e.getKey(); }
			}
			if (bestFloor != null) out.add("§fBest run §f" + bestFloor + " §b" + TextUtil.time(best));
		}
		if (part != null && part.has("bonusDrops") && part.get("bonusDrops").isJsonObject() && !part.getAsJsonObject("bonusDrops").isEmpty()) {
			StringBuilder bd = new StringBuilder("§fBonus drops §d");
			int i = 0;
			for (var e : part.getAsJsonObject("bonusDrops").entrySet()) {
				if (i++ == 3) break;
				bd.append(i > 1 ? "§7, §d" : "").append(e.getKey()).append(" x").append(e.getValue().getAsLong());
			}
			out.add(bd.toString());
		}
		if (part != null && part.has("rareDrops") && part.getAsJsonArray("rareDrops").size() > 0) {
			StringBuilder rd = new StringBuilder("§fRare drops §d");
			var arr = part.getAsJsonArray("rareDrops");
			for (int i = 0; i < Math.min(3, arr.size()); i++) rd.append(i > 0 ? "§7, §d" : "").append(arr.get(i).getAsString());
			if (arr.size() > 3) rd.append(" §7+").append(arr.size() - 3).append(" more");
			out.add(rd.toString());
		}
		List<Material> top = topDrops(s, 2);
		if (!top.isEmpty()) {
			StringBuilder drops = new StringBuilder("§fTop drops ");
			for (int i = 0; i < top.size(); i++) {
				Material m = top.get(i);
				if (i > 0) drops.append("§7, ");
				drops.append("§f").append(m.label).append(" §7").append(TextUtil.fmt(s.units()[m.index]))
						.append(" (§6").append(TextUtil.fmt(s.coinsByMaterial()[m.index])).append("§7)");
			}
			out.add(drops.toString());
		}
		for (GoalLine g : goals) out.add("§fGoal §e" + TextUtil.fmt(g.target()) + " " + g.label() + " §a+" + TextUtil.fmt(g.gained()));
		return out;
	}

	/** Time-weighted average of the other sessions with the same mining method. */
	public static Analytics.Average methodAverage(SessionSummary s, List<SessionSummary> history, MiningMethod method) {
		List<SessionSummary> same = new ArrayList<>();
		for (SessionSummary h : history) {
			if (h.id().equals(s.id())) continue;
			if (h.raw() != null && h.raw().has("uuid") && s.raw() != null && s.raw().has("uuid")
					&& h.raw().get("uuid").getAsString().equals(s.raw().get("uuid").getAsString())) continue;
			if (h.activity() == dev.tige.coaltracker.data.Activity.MINING && h.method() == method) same.add(h);
		}
		return Analytics.average(same);
	}

	/** The best coins/hr over any two minutes of mining, from the saved timeline (0 when too short). */
	public static double bestStretch(SessionSummary s) {
		double[] r = Analytics.rateSeries(s.sampleTimes(), s.sampleCoins());
		double best = 0;
		for (double v : r) best = Math.max(best, v);
		return best;
	}

	/** The drops that earned the most coins, highest first. */
	public static List<Material> topDrops(SessionSummary s, int n) {
		List<Material> mats = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) if (s.units()[m.index] > 0) mats.add(m);
		mats.sort((a, b) -> {
			int c = Double.compare(s.coinsByMaterial()[b.index], s.coinsByMaterial()[a.index]);
			return c != 0 ? c : Long.compare(s.units()[b.index], s.units()[a.index]);
		});
		return mats.subList(0, Math.min(n, mats.size()));
	}

	public static Double efficiencyPercent(JsonObject raw) {
		try {
			if (raw == null || !raw.has("efficiency")) return null;
			JsonObject m = raw.getAsJsonObject("efficiency").getAsJsonObject("metrics");
			if (m == null || !m.has("efficiencyPercent") || m.get("efficiencyPercent").isJsonNull()) return null;
			return m.get("efficiencyPercent").getAsDouble();
		} catch (Exception e) {
			return null;
		}
	}

	public static double coleweightGained(JsonObject raw) {
		try {
			if (raw == null || !raw.has("coleweight")) return 0;
			JsonObject c = raw.getAsJsonObject("coleweight");
			return c.has("gained") ? c.get("gained").getAsDouble() : 0;
		} catch (Exception e) {
			return 0;
		}
	}

	/** The newest finished session that is not the live one, or null. */
	public static SessionSummary lastFinished(List<SessionSummary> newestFirst, String liveId) {
		for (SessionSummary s : newestFirst) {
			if (s.id().equals(liveId)) continue;
			if (s.inProgress() && !(s.raw() != null && s.raw().has("status") && "interrupted".equals(s.raw().get("status").getAsString()))) continue;
			return s;
		}
		return null;
	}
}
