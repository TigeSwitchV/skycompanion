package dev.tige.coaltracker.analytics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.mayor.ElectionData;
import dev.tige.coaltracker.mayor.Terms;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * "Rates by mayor" (idea A19, Tige's pick of 2026-12-27): saved sessions grouped by the term they started in,
 * and mining sessions split by whether the Mining Fiesta was on. It only compares: no average or main ETA
 * changes with it (CLAUDE.md rule; Tige's answer: a second goal time under the normal one). Coins keep the
 * prices they were saved with.
 */
public final class MayorRates {
	private MayorRates() {}

	/** A group of sessions: {@code yield} is null for skills other than mining or when no blocks were counted. */
	public record Sum(List<SessionSummary> sessions, long activeMs, double coins, long main, OreYield yield) {
		public double coinsPerHour() {
			return activeMs < 10_000 ? 0 : coins / (activeMs / 3_600_000.0);
		}

		public double mainPerHour() {
			return activeMs < 10_000 ? 0 : main / (activeMs / 3_600_000.0);
		}

		/** Items per ore block, NaN when unknown. */
		public double perBlock() {
			return yield == null ? Double.NaN : yield.perBlock();
		}
	}

	/** One term's sessions; {@code term} is null when nobody recorded who was in office in election year {@code year}. */
	public record TermRow(int year, Terms.Term term, Sum sum) {
		public long start() {
			return ElectionData.termStartMs(year);
		}
	}

	/** The page's data. {@code method} is the mining method compared, null for other skills. */
	public record Table(MiningMethod method, List<TermRow> terms, Map<Terms.Fiesta, Sum> fiesta) {}

	/** Sessions with less active time than this are left out, like the averages do. */
	public static final long MIN_SESSION_MS = 60_000;

	/**
	 * Terms newest first. Mining compares one method only ({@code pick}, or the most mined one), because coal
	 * under one mayor against gems under another would say nothing about the mayor.
	 */
	public static Table table(List<SessionSummary> sessions, Activity a, MiningMethod pick, Predicate<SessionSummary> leftOut) {
		List<SessionSummary> use = new ArrayList<>();
		for (SessionSummary s : sessions)
			if (s.activity() == a && s.activeMs() >= MIN_SESSION_MS && s.startedAt() > 0 && !leftOut.test(s)) use.add(s);
		MiningMethod m = null;
		if (a == Activity.MINING) {
			m = pick != null && pick.isGroup() ? pick : mostMined(use);
			MiningMethod only = m;
			use.removeIf(s -> s.method() != only);
		}
		Map<Integer, List<SessionSummary>> byYear = new HashMap<>();
		for (SessionSummary s : use) byYear.computeIfAbsent(ElectionData.officeYearAt(s.startedAt()), k -> new ArrayList<>()).add(s);
		List<TermRow> rows = new ArrayList<>();
		for (Map.Entry<Integer, List<SessionSummary>> e : byYear.entrySet()) rows.add(new TermRow(e.getKey(), Terms.of(e.getKey()), sum(e.getValue(), m)));
		rows.sort(Comparator.comparingInt(TermRow::year).reversed());
		Map<Terms.Fiesta, Sum> fiesta = new EnumMap<>(Terms.Fiesta.class);
		if (a == Activity.MINING) for (Terms.Fiesta f : Terms.Fiesta.values()) {
			List<SessionSummary> in = new ArrayList<>();
			for (SessionSummary s : use) if (fiesta(s) == f) in.add(s);
			if (!in.isEmpty()) fiesta.put(f, sum(in, m));
		}
		return new Table(m, List.copyOf(rows), fiesta);
	}

	private static MiningMethod mostMined(List<SessionSummary> sessions) {
		Map<MiningMethod, Long> ms = new LinkedHashMap<>();
		for (SessionSummary s : sessions) if (s.method().isGroup()) ms.merge(s.method(), s.activeMs(), Long::sum);
		return ms.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
	}

	static Sum sum(List<SessionSummary> list, MiningMethod m) {
		long ms = 0, main = 0;
		double coins = 0;
		OreYield y = null;
		for (SessionSummary s : list) {
			ms += s.activeMs();
			coins += s.coins();
			main += SkillCompare.mainOf(s);
			OreYield o = m == null ? null : OreYield.of(s, m);
			if (o != null) y = o.plus(y);
		}
		return new Sum(List.copyOf(list), ms, coins, main, y);
	}

	/**
	 * Was the Mining Fiesta on during this saved session? The Fiesta analyzer's own reading wins when the session
	 * has one (tab list text, or the player confirmed it); otherwise the term it was played in decides.
	 */
	public static Terms.Fiesta fiesta(SessionSummary s) {
		boolean on = false, off = false;
		JsonObject f = s.raw() != null && s.raw().has("fiesta") && s.raw().get("fiesta").isJsonObject() ? s.raw().getAsJsonObject("fiesta") : null;
		if (f != null && f.has("intervals") && f.get("intervals").isJsonArray()) {
			for (JsonElement e : f.getAsJsonArray("intervals")) {
				if (!e.isJsonObject() || !e.getAsJsonObject().has("state")) continue;
				String st = e.getAsJsonObject().get("state").getAsString();
				on |= st.equals("FIESTA");
				off |= st.equals("NOT_FIESTA");
			}
		}
		if (on != off) return on ? Terms.Fiesta.ON : Terms.Fiesta.OFF;
		if (on) return Terms.Fiesta.UNKNOWN; // both in one session: it can't stand for either
		return Terms.fiesta(s.startedAt(), s.endedAt());
	}
}
