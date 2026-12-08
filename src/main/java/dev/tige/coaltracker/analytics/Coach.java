package dev.tige.coaltracker.analytics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Session coach (3.26.0, idea M22, Tige's pick of 2026-11-28). Up to three plain tips per finished mining
 * session, from what its saved file already holds (samples, efficiency timeline, ability part), compared
 * with the same mining method's last ten earlier sessions.
 *
 * <p>The same rules live in the website (backend/src/services/coach.ts). Both are tested against
 * {@code coach-golden.json}, so the mod's history page and the website give the same tips. Pure: no
 * Minecraft classes.
 */
public final class Coach {
	private Coach() {}

	static final long MIN = 60_000, HOUR = 3_600_000;
	/** Rule ids in tie-break order (fixed; shared with the website). */
	public static final List<String> IDS = List.of("ability", "fade", "warps", "coalShare", "inventory", "idle", "mana");
	public static final Map<String, String> TITLES = Map.of(
			"ability", "Ability ready but unused",
			"fade", "Coins per hour faded",
			"warps", "Slow restart after warps",
			"coalShare", "Coal share below usual",
			"inventory", "Lots of inventory time",
			"idle", "Lots of idle time",
			"mana", "Ability blocked by low mana");

	static final int BASELINE_SESSIONS = 10, MIN_BASELINE = 3, MAX_TIPS = 3, MANA_MIN = 3, WARP_MIN_COUNT = 2;
	public static final long MIN_SESSION_MS = 10 * MIN;
	static final long ABILITY_MIN_UNUSED_MS = 5 * MIN, FADE_MIN_SESSION_MS = 30 * MIN, FADE_START_MS = 10 * MIN, FADE_STEP_MS = 5 * MIN,
			FADE_MIN_TAIL_MS = 10 * MIN, WARP_WINDOW_MS = 3 * MIN, WARP_MIN_WINDOW_MS = 2 * MIN;
	static final double ABILITY_OVER_USUAL = 1.25, FADE_DROP = 0.2, WARP_GAP = 0.15, COAL_MIN_BLOCKS = 200, COAL_FALLBACK = 0.7, COAL_GAP = 0.08,
			INVENTORY_FALLBACK = 0.04, INVENTORY_GAP = 0.03, INVENTORY_MIN = 0.05, IDLE_FALLBACK = 0.05, IDLE_GAP = 0.05, IDLE_MIN = 0.08;

	/** Time after loading screens vs the rest of the timeline. */
	public record Warps(int count, double afterMs, double afterMiningMs, double otherMs, double otherMiningMs) {}

	/** The numbers the coach reads from one session file. Null = the session has no such data. */
	public record Facts(double activeMs, double coins, Double trackedMs, Double miningMs, Double inventoryMs, Double idleMs,
			Double blocks, Double coalBlocks, double coalCoins, double hardStoneCoins, Double abilityUnusedMs, Double abilityMiningMs,
			Double abilityCoinsLost, Double mana, double[][] samples, Warps warps) {}

	/** One tip: values are the numbers behind it (same keys as the website). */
	public record Tip(String id, String title, String text, Long coinsLost, Map<String, Long> values) {}

	// ---- reading ----------------------------------------------------------------------------------

	private static Double num(JsonObject o, String k) {
		if (o == null || !o.has(k)) return null;
		JsonElement e = o.get(k);
		if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return null;
		double d = e.getAsDouble();
		return Double.isFinite(d) ? d : null;
	}

	private static JsonObject obj(JsonObject o, String k) {
		return o != null && o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : null;
	}

	private static double or0(Double d) {
		return d == null ? 0 : d;
	}

	public static Facts facts(JsonObject raw) {
		JsonObject eff = obj(raw, "efficiency");
		JsonObject am = obj(eff, "activityMs");
		JsonObject ab = obj(raw, "ability");
		JsonObject mats = obj(raw, "materials");
		List<double[]> s = new ArrayList<>();
		if (raw != null && raw.has("samples") && raw.get("samples").isJsonArray()) {
			for (JsonElement e : raw.getAsJsonArray("samples")) {
				if (!e.isJsonObject()) continue;
				Double t = num(e.getAsJsonObject(), "t"), c = num(e.getAsJsonObject(), "coins");
				if (t != null && c != null) s.add(new double[]{t, c});
			}
			s.sort(Comparator.comparingDouble(a -> a[0]));
		}
		Warps warps = null;
		if (eff != null && eff.has("timelineStored") && eff.get("timelineStored").isJsonPrimitive() && eff.get("timelineStored").getAsBoolean())
			warps = warpSplit(eff.has("timeline") && eff.get("timeline").isJsonArray() ? eff.getAsJsonArray("timeline") : null, WARP_WINDOW_MS);
		return new Facts(
				or0(num(raw, "activeMs")), or0(num(raw, "coins")),
				am != null ? num(eff, "trackedMs") : null,
				am != null ? or0(num(am, "ACTIVE_MINING")) : null,
				am != null ? or0(num(am, "INVENTORY_MANAGEMENT")) : null,
				am != null ? or0(num(am, "IDLE")) : null,
				eff != null ? num(eff, "blocks") : null,
				eff != null ? num(eff, "coalBlocks") : null,
				or0(num(obj(mats, "COAL"), "coins")), or0(num(obj(mats, "HARD_STONE"), "coins")),
				ab != null ? Math.max(0, or0(num(ab, "readyUnusedMs"))) : null,
				ab != null ? or0(num(ab, "abilityMiningMs")) + or0(num(ab, "otherMiningMs")) : null,
				ab != null ? num(ab, "coinsLostEstimate") : null,
				ab != null ? Math.max(0, or0(num(ab, "notEnoughMana"))) : null,
				s.toArray(new double[0][]), warps);
	}

	/** Loading-screen windows ("W" rows) from a saved timeline ([code, start, duration, confidence, label] rows). */
	public static Warps warpSplit(JsonArray timeline, long windowMs) {
		if (timeline == null) return null;
		record R(String c, double s, double e) {}
		List<R> rows = new ArrayList<>();
		for (JsonElement e : timeline) {
			if (!e.isJsonArray() || e.getAsJsonArray().size() < 3) continue;
			JsonArray a = e.getAsJsonArray();
			Double st = numAt(a, 1), d = numAt(a, 2);
			if (st == null || d == null || d <= 0) continue;
			rows.add(new R(a.get(0).isJsonNull() ? "null" : a.get(0).getAsString(), st, st + d));
		}
		rows.sort(Comparator.comparingDouble(R::s));
		List<R> waits = new ArrayList<>();
		for (R r : rows) if (r.c.equals("W")) waits.add(r);
		List<double[]> windows = new ArrayList<>();
		for (int i = 0; i < waits.size(); i++) {
			double start = waits.get(i).e;
			double nextWait = i + 1 < waits.size() ? waits.get(i + 1).s : Double.POSITIVE_INFINITY;
			double end = Math.min(start + windowMs, nextWait);
			if (end > start) windows.add(new double[]{start, end});
		}
		double after = 0, afterMining = 0, total = 0, totalMining = 0;
		for (R r : rows) {
			if (r.c.equals("W")) continue;
			double len = r.e - r.s;
			total += len;
			if (r.c.equals("M")) totalMining += len;
			for (double[] w : windows) {
				double o = Math.max(0, Math.min(r.e, w[1]) - Math.max(r.s, w[0]));
				after += o;
				if (r.c.equals("M")) afterMining += o;
			}
		}
		return new Warps(windows.size(), after, afterMining, total - after, totalMining - afterMining);
	}

	private static Double numAt(JsonArray a, int i) {
		JsonElement e = a.get(i);
		if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return null;
		double d = e.getAsDouble();
		return Double.isFinite(d) ? d : null;
	}

	// ---- rules ------------------------------------------------------------------------------------

	static double coinsAt(double[][] samples, double t) {
		if (t <= 0 || samples.length == 0) return 0;
		double prevT = 0, prevC = 0;
		for (double[] p : samples) {
			if (p[0] >= t) return p[0] == prevT ? p[1] : prevC + ((p[1] - prevC) * (t - prevT)) / (p[0] - prevT);
			prevT = p[0];
			prevC = p[1];
		}
		return prevC;
	}

	/** Sharpest lasting drop in coins per hour, checked every 5 min from minute 10; null when none. {atMs, before, after, drop, lost}. */
	static double[] fade(double[][] samples, double endMs) {
		if (endMs < FADE_MIN_SESSION_MS || samples.length < 4) return null;
		double endCoins = coinsAt(samples, endMs);
		double[] best = null;
		for (long s = FADE_START_MS; endMs - s >= FADE_MIN_TAIL_MS; s += FADE_STEP_MS) {
			double c = coinsAt(samples, s);
			double before = (c / s) * HOUR;
			double after = ((endCoins - c) / (endMs - s)) * HOUR;
			if (before <= 0 || after > before * (1 - FADE_DROP)) continue;
			double drop = 1 - after / before;
			if (best == null || drop > best[3]) best = new double[]{s, before, after, drop, ((before - after) * (endMs - s)) / HOUR};
		}
		return best;
	}

	private static double share(double part, double whole) {
		return whole > 0 ? part / whole : 0;
	}

	private static Double pooled(List<Facts> base, java.util.function.Function<Facts, Double> part, java.util.function.Function<Facts, Double> whole, double minWhole) {
		double p = 0, w = 0;
		int n = 0;
		for (Facts f : base) {
			Double a = part.apply(f), b = whole.apply(f);
			if (a == null || b == null || b < minWhole) continue;
			p += a;
			w += b;
			n++;
		}
		return n >= MIN_BASELINE && w > 0 ? p / w : null;
	}

	private static long pc(double x) {
		return Math.round(x * 100);
	}

	private static long mins(double ms) {
		return Math.round(ms / MIN);
	}

	/** Short coins text, same as the website: 1.2m, 850k, 640. */
	public static String shortCoins(double n) {
		double a = Math.abs(n);
		if (a >= 1e9) return String.format(Locale.ROOT, "%.1fb", n / 1e9);
		if (a >= 999_500) return String.format(Locale.ROOT, "%.1fm", n / 1e6);
		if (a >= 1e3) return Math.round(n / 1e3) + "k";
		return String.valueOf(Math.round(n));
	}

	private record Raw(String id, String text, Double lost, Map<String, Long> values) {}

	/** Tips for one session; {@code base} = up to ten earlier sessions of the same mining method; {@code method} = its label ("Coal"...). */
	public static List<Tip> tips(Facts f, List<Facts> base, String method) {
		List<Raw> out = new ArrayList<>();
		if (f.activeMs() < MIN_SESSION_MS) return List.of();
		double perMiningMs = f.miningMs() != null && f.miningMs() > 0 ? f.coins() / f.miningMs() : f.activeMs() > 0 ? f.coins() / f.activeMs() : 0;

		// 1. Ability ready but unused.
		if (f.abilityUnusedMs() != null && f.abilityUnusedMs() >= ABILITY_MIN_UNUSED_MS) {
			Double usual = pooled(base, Facts::abilityUnusedMs, Facts::abilityMiningMs, MIN);
			Double rate = f.abilityMiningMs() != null && f.abilityMiningMs() > 0 ? f.abilityUnusedMs() / f.abilityMiningMs() : null;
			if (usual == null || rate == null || rate >= usual * ABILITY_OVER_USUAL) {
				Map<String, Long> v = new LinkedHashMap<>();
				v.put("unusedMin", mins(f.abilityUnusedMs()));
				if (usual != null) v.put("usualMinPerHour", mins(usual * HOUR));
				String usualText = usual == null ? "" : " Usually about " + mins(usual * HOUR) + " min per hour of mining.";
				out.add(new Raw("ability", "Your pickaxe ability sat ready for " + mins(f.abilityUnusedMs()) + " min without being used." + usualText,
						f.abilityCoinsLost() != null && f.abilityCoinsLost() > 0 ? f.abilityCoinsLost() : null, v));
			}
		}

		// 2. Coins per hour faded.
		double[] fd = fade(f.samples(), f.activeMs());
		if (fd != null) {
			long drop = pc(1 - fd[2] / fd[1]);
			Map<String, Long> v = new LinkedHashMap<>();
			v.put("atMin", mins(fd[0]));
			v.put("dropPercent", drop);
			out.add(new Raw("fade", "Coins/hr fell " + drop + "% after " + mins(fd[0]) + " min of mining (" + shortCoins(fd[1]) + "/hr to " + shortCoins(fd[2])
					+ "/hr). Try a new lobby around then.", fd[4], v));
		}

		// 3. Slow restart after warps.
		Warps w = f.warps();
		if (w != null && w.count() >= WARP_MIN_COUNT && w.afterMs() >= WARP_MIN_WINDOW_MS && w.otherMs() > 0) {
			double after = share(w.afterMiningMs(), w.afterMs()), other = share(w.otherMiningMs(), w.otherMs());
			if (other - after >= WARP_GAP) {
				Map<String, Long> v = new LinkedHashMap<>();
				v.put("warps", (long) w.count());
				v.put("afterPercent", pc(after));
				v.put("otherPercent", pc(other));
				out.add(new Raw("warps", "In the first " + mins(WARP_WINDOW_MS) + " min after " + w.count() + " loading screens you were mining " + pc(after)
						+ "% of the time, vs " + pc(other) + "% the rest of the session.", (other - after) * w.afterMs() * perMiningMs, v));
			}
		}

		// 4. Coal share (Coal sessions only).
		if ("Coal".equals(method) && f.blocks() != null && f.coalBlocks() != null && f.blocks() >= COAL_MIN_BLOCKS) {
			double s = share(f.coalBlocks(), f.blocks());
			Double usual = pooled(base, Facts::coalBlocks, b -> b.blocks() != null && b.blocks() >= COAL_MIN_BLOCKS ? b.blocks() : null, 1);
			double ref = usual != null ? usual : COAL_FALLBACK;
			if (s <= ref - COAL_GAP) {
				double other = f.blocks() - f.coalBlocks();
				Double perCoal = f.coalBlocks() > 0 ? f.coalCoins() / f.coalBlocks() : null;
				Double perOther = other > 0 ? f.hardStoneCoins() / other : null;
				Double lost = perCoal != null && perOther != null && perCoal > perOther ? (ref - s) * f.blocks() * (perCoal - perOther) : null;
				Map<String, Long> v = new LinkedHashMap<>();
				v.put("sharePercent", pc(s));
				v.put("usualPercent", pc(ref));
				out.add(new Raw("coalShare", pc(s) + "% of the blocks you broke were coal, vs " + (usual == null ? "a typical" : "your usual") + " " + pc(ref)
						+ "%. The route hit more Hard Stone than normal.", lost, v));
			}
		}

		// 5 and 6. Inventory and idle time.
		timeShare(out, f, base, perMiningMs, "inventory", Facts::inventoryMs, INVENTORY_FALLBACK, INVENTORY_GAP, INVENTORY_MIN, "spent in menus and your inventory");
		timeShare(out, f, base, perMiningMs, "idle", Facts::idleMs, IDLE_FALLBACK, IDLE_GAP, IDLE_MIN, "idle in a mining area");

		// 7. Ability blocked by low mana.
		if (f.mana() != null && f.mana() >= MANA_MIN) {
			long times = Math.round(f.mana());
			out.add(new Raw("mana", "Your pickaxe ability failed " + times + " times from not enough mana. More mana or Intelligence would let it fire on time.", null,
					Map.of("times", times)));
		}

		out.sort((a, b) -> {
			int c = Double.compare(b.lost() == null ? -1 : b.lost(), a.lost() == null ? -1 : a.lost());
			return c != 0 ? c : Integer.compare(IDS.indexOf(a.id()), IDS.indexOf(b.id()));
		});
		List<Tip> tips = new ArrayList<>();
		for (int i = 0; i < Math.min(MAX_TIPS, out.size()); i++) {
			Raw r = out.get(i);
			tips.add(new Tip(r.id(), TITLES.get(r.id()), r.text(), r.lost() == null ? null : Math.round(r.lost()), r.values()));
		}
		return tips;
	}

	private static void timeShare(List<Raw> out, Facts f, List<Facts> base, double perMiningMs, String id, java.util.function.Function<Facts, Double> part,
			double fallback, double gap, double min, String what) {
		Double p = part.apply(f);
		if (p == null || f.trackedMs() == null || f.trackedMs() < MIN_SESSION_MS) return;
		double s = share(p, f.trackedMs());
		Double usual = pooled(base, part, Facts::trackedMs, MIN);
		double ref = usual != null ? usual : fallback;
		if (s < min || s < ref + gap) return;
		Map<String, Long> v = new LinkedHashMap<>();
		v.put("sharePercent", pc(s));
		v.put("usualPercent", pc(ref));
		out.add(new Raw(id, pc(s) + "% of your time (" + mins(p) + " min) was " + what + ", vs " + (usual == null ? "a typical" : "your usual") + " " + pc(ref) + "%.",
				(s - ref) * f.trackedMs() * perMiningMs, v));
	}

	// ---- sessions ---------------------------------------------------------------------------------

	/**
	 * Tips for {@code pick} from the saved history: baseline = up to ten earlier mining sessions with the same
	 * mining method and SkyBlock profile, at least ten minutes long. Empty for running or short sessions.
	 */
	public static List<Tip> forSession(SessionSummary pick, List<SessionSummary> all) {
		if (pick.raw() == null || pick.inProgress() || pick.activeMs() < MIN_SESSION_MS) return List.of();
		dev.tige.coaltracker.data.MiningMethod m = pick.method();
		String profile = dev.tige.coaltracker.profile.ProfileInfo.idOf(pick.raw(), "");
		List<SessionSummary> earlier = new ArrayList<>();
		for (SessionSummary s : all) {
			if (s == pick || s.raw() == null || OddSessions.left(s.id()) || s.startedAt() >= pick.startedAt() || s.activeMs() < MIN_SESSION_MS) continue;
			if (s.method() != m || !dev.tige.coaltracker.profile.ProfileInfo.idOf(s.raw(), "").equals(profile)) continue;
			earlier.add(s);
		}
		earlier.sort((a, b) -> Long.compare(b.startedAt(), a.startedAt()));
		List<Facts> base = new ArrayList<>();
		for (int i = 0; i < Math.min(BASELINE_SESSIONS, earlier.size()); i++) base.add(facts(earlier.get(i).raw()));
		return tips(facts(pick.raw()), base, m == null ? "" : m.label);
	}
}
