package dev.tige.coaltracker.analytics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.mayor.Terms;
import dev.tige.coaltracker.profile.ProfileInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * "Why did my rate change?" (idea A20, Tige's pick of 2026-12-27). When a finished mining session's coins per
 * hour are clearly above or below usual, the difference is split into the four things that make the rate:
 * blocks per hour x share that was ore x items per ore block x price per item, plus everything else (Hard
 * Stone, other drops). The parts are measured from saved numbers and add up to the whole difference. What else
 * was different that day (Fiesta, pet, loadout...) is listed apart and never called the cause.
 *
 * <p>Usual = the same baseline as the {@link Coach}: up to ten earlier sessions of the same mining method and
 * profile, ten minutes or longer. Coins keep the prices they were saved with. Pure: no Minecraft classes.
 */
public final class RateChange {
	private RateChange() {}

	/** Smaller differences than this are normal ups and downs. */
	public static final double MIN_CHANGE = 0.15;
	static final int BASELINE = 10, MIN_BASELINE = 3;

	/** One part: its value this session and usually, and the coins per hour the difference made. */
	public record Part(String id, double now, double usual, double coinsPerHour) {
		/** 0.12 = 12% more than usual. */
		public double change() {
			return usual > 0 ? now / usual - 1 : Double.NaN;
		}
	}

	/** Something that was different that day: "Mining Fiesta", "off", and before "on in 8 of 10". The mod version isn't listed: it changes almost daily. */
	public record Other(String what, String now, String usual) {}

	/** {@code now} and {@code usual} are coins per hour; the parts' coins add up to now - usual. */
	public record Result(MiningMethod method, double now, double usual, int sessions, List<Part> parts, List<Other> others) {
		public double change() {
			return now / usual - 1;
		}

		/** The part that moved the rate the most in the direction it went. */
		public Part biggest() {
			double sign = Math.signum(now - usual);
			return parts.stream().max(Comparator.comparingDouble(p -> p.coinsPerHour() * sign)).orElseThrow();
		}
	}

	/** Null when the session was in line with usual, or there is not enough counted to split it honestly. */
	public static Result of(SessionSummary pick, List<SessionSummary> all) {
		return of(pick, all, MayorRates::fiesta);
	}

	static Result of(SessionSummary pick, List<SessionSummary> all, Function<SessionSummary, Terms.Fiesta> fiesta) {
		if (pick.raw() == null || pick.inProgress() || pick.activeMs() < Coach.MIN_SESSION_MS) return null;
		MiningMethod m = pick.method();
		OreYield now = usable(pick, m);
		if (now == null) return null;
		String profile = ProfileInfo.idOf(pick.raw(), "");
		List<SessionSummary> base = new ArrayList<>();
		for (SessionSummary s : all) {
			if (s == pick || s.raw() == null || OddSessions.left(s.id()) || s.startedAt() >= pick.startedAt() || s.activeMs() < Coach.MIN_SESSION_MS) continue;
			if (s.method() == m && ProfileInfo.idOf(s.raw(), "").equals(profile)) base.add(s);
		}
		base.sort(Comparator.comparingLong(SessionSummary::startedAt).reversed());
		if (base.size() > BASELINE) base = base.subList(0, BASELINE);
		base = base.stream().filter(s -> usable(s, m) != null).toList();
		if (base.size() < MIN_BASELINE) return null;
		OreYield usual = null;
		for (SessionSummary s : base) usual = usable(s, m).plus(usual);
		double c1 = perHour(now.allCoins(), now), c0 = perHour(usual.allCoins(), usual);
		if (c0 <= 0 || Math.abs(c1 / c0 - 1) < MIN_CHANGE) return null;
		return new Result(m, c1, c0, base.size(), split(now, usual), others(pick, base, fiesta));
	}

	private static OreYield usable(SessionSummary s, MiningMethod m) {
		OreYield y = OreYield.of(s, m);
		return y != null && y.oreBlocks() >= OreYield.MIN_ORE_BLOCKS && y.items() > 0 && y.oreCoins() > 0 ? y : null;
	}

	private static double perHour(double amount, OreYield y) {
		return amount / (y.activeMs() / 3_600_000.0);
	}

	/**
	 * Splits the difference so the parts add up exactly: each factor gets the share its logarithm has of the ore
	 * coins' change (logarithmic mean, so the order of the factors does not matter).
	 */
	static List<Part> split(OreYield a, OreYield b) {
		double[] n = {perHour(a.blocks(), a), a.oreBlocks() / a.blocks(), a.items() / a.oreBlocks(), a.oreCoins() / a.items()};
		double[] u = {perHour(b.blocks(), b), b.oreBlocks() / b.blocks(), b.items() / b.oreBlocks(), b.oreCoins() / b.items()};
		double o1 = perHour(a.oreCoins(), a), o0 = perHour(b.oreCoins(), b);
		double weight = Math.abs(o1 / o0 - 1) < 1e-9 ? o0 : (o1 - o0) / Math.log(o1 / o0);
		String[] ids = {"blocks", "share", "yield", "price"};
		List<Part> out = new ArrayList<>();
		for (int i = 0; i < ids.length; i++) out.add(new Part(ids[i], n[i], u[i], weight * Math.log(n[i] / u[i])));
		double r1 = perHour(a.allCoins() - a.oreCoins(), a), r0 = perHour(b.allCoins() - b.oreCoins(), b);
		out.add(new Part("other", r1, r0, r1 - r0));
		return List.copyOf(out);
	}

	// ---- what else was different ------------------------------------------------------------------

	/**
	 * Values that half or more of the usual sessions (with a known value) didn't have. The Mining Fiesta is listed
	 * sooner, from a quarter: a few Fiesta sessions already lift "usual" a lot.
	 */
	private static List<Other> others(SessionSummary pick, List<SessionSummary> base, Function<SessionSummary, Terms.Fiesta> fiesta) {
		List<Other> out = new ArrayList<>();
		add(out, "Mining Fiesta", 0.25, pick, base, s -> switch (fiesta.apply(s)) {
			case ON -> "on";
			case OFF -> "off";
			case UNKNOWN -> null;
		});
		add(out, "Fiesta Flask", 0.5, pick, base, RateChange::flask);
		add(out, "Pet", 0.5, pick, base, s -> most(part(s.raw(), "pets", "byPet"), "ms"));
		add(out, "Loadout", 0.5, pick, base, s -> most(part(s.raw(), "loadouts", null), "activeMs"));
		add(out, "Island", 0.5, pick, base, s -> text(s.raw(), "primaryArea"));
		add(out, "Tool", 0.5, pick, base, s -> text(part(s.raw(), "gear", null), "heldTool"));
		return List.copyOf(out);
	}

	private static void add(List<Other> out, String what, double minDiffer, SessionSummary pick, List<SessionSummary> base, Function<SessionSummary, String> value) {
		String now = value.apply(pick);
		if (now == null) return;
		Map<String, Integer> seen = new LinkedHashMap<>();
		int known = 0;
		for (SessionSummary s : base) {
			String v = value.apply(s);
			if (v == null) continue;
			known++;
			seen.merge(v, 1, Integer::sum);
		}
		int same = seen.getOrDefault(now, 0);
		if (known < MIN_BASELINE || known - same < known * minDiffer) return;
		Map.Entry<String, Integer> top = null;
		for (Map.Entry<String, Integer> e : seen.entrySet()) if (!e.getKey().equals(now) && (top == null || e.getValue() > top.getValue())) top = e;
		out.add(new Other(what, now, top.getKey() + " in " + top.getValue() + " of " + known));
	}

	/** "on" / "off" while the player's flask switch was used at all in this file; null in files without the Fiesta part. */
	private static String flask(SessionSummary s) {
		JsonObject f = part(s.raw(), "fiesta", null);
		if (f == null || !f.has("intervals") || !f.get("intervals").isJsonArray()) return null;
		for (JsonElement e : f.getAsJsonArray("intervals"))
			if (e.isJsonObject() && e.getAsJsonObject().has("flask") && e.getAsJsonObject().get("flask").getAsBoolean()) return "on";
		return "off";
	}

	/** The name with the most time in {name: {ms}}, or null. */
	private static String most(JsonObject by, String msKey) {
		String best = null;
		double bestMs = 0;
		if (by != null) for (Map.Entry<String, JsonElement> e : by.entrySet()) {
			if (e.getKey().isBlank() || !e.getValue().isJsonObject() || !e.getValue().getAsJsonObject().has(msKey)) continue;
			double ms = e.getValue().getAsJsonObject().get(msKey).getAsDouble();
			if (ms > bestMs) {
				bestMs = ms;
				best = e.getKey();
			}
		}
		return best;
	}

	private static JsonObject part(JsonObject raw, String a, String b) {
		JsonObject o = raw != null && raw.has(a) && raw.get(a).isJsonObject() ? raw.getAsJsonObject(a) : null;
		return b == null || o == null ? o : o.has(b) && o.get(b).isJsonObject() ? o.getAsJsonObject(b) : null;
	}

	private static String text(JsonObject raw, String k) {
		if (raw == null || !raw.has(k) || !raw.get(k).isJsonPrimitive()) return null;
		String v = raw.get(k).getAsString();
		return v.isBlank() ? null : v;
	}

	/** "22%" for a change, without its sign. */
	public static String percent(double f) {
		return String.format(Locale.ROOT, "%d%%", Math.round(Math.abs(f) * 100));
	}
}
