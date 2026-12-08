package dev.tige.coaltracker.analytics;

import dev.tige.coaltracker.data.Activity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Odd session flag (idea DS3, 4.0.0-beta.4): sessions whose numbers can't be right, or are far above
 * the player's usual rate, are left out of averages, records, ETAs, the Coach baseline, What to Mine,
 * Hours to Afford and Compare Skills until the player says they're fine. Nothing is deleted and no
 * session file changes: totals still count them. {@link #judge} is pure and unit tested; the rest is
 * the live state the dashboard and the averages read.
 */
public final class OddSessions {
	/** Rate rule: flagged when coins/hr is more than this many times the group's median. */
	public static final double RATE_FACTOR = 5.0;
	/** Rate rule: needs at least this many other normal sessions in the group. */
	public static final int MIN_PEERS = 5;
	/** Only sessions at least this long count as peers for the median. */
	public static final long PEER_MIN_MS = 10 * 60_000L;
	/** Active time may run this far past the clock time before it counts as impossible (rounding, autosaves). */
	public static final long CLOCK_SLACK_MS = 60_000L;
	public static final long DAY_MS = 24 * 3_600_000L;

	private OddSessions() {}

	/** What the rules need from one saved session. {@code group} = activity, plus the mining method for mining. */
	public record Facts(String id, String group, long startedAt, long endedAt, long activeMs, double coins,
			boolean negative, boolean inProgress) {
		double coinsPerHour() {
			return activeMs < 10_000 ? 0 : coins / (activeMs / 3_600_000.0);
		}
	}

	public static Facts of(SessionSummary s) {
		Activity a = s.activity();
		String group = a == Activity.MINING ? a.key + "/" + s.method().name() : a.key;
		boolean neg = s.coins() < 0 || s.activeMs() < 0 || s.expenses() < 0;
		for (long u : s.units()) neg |= u < 0;
		return new Facts(s.id(), group, s.startedAt(), s.endedAt(), s.activeMs(), s.coins(), neg, s.inProgress());
	}

	/** Why one session looks wrong on its own, or null. Running and unfinished sessions are never judged. */
	public static String selfReason(Facts f) {
		if (f.inProgress()) return null;
		if (f.negative()) return "It has negative numbers.";
		if (f.startedAt() > 0 && f.endedAt() > 0 && f.endedAt() < f.startedAt()) return "It ends before it starts.";
		if (f.activeMs() > DAY_MS) return "It has more than 24 hours of active time.";
		if (f.startedAt() > 0 && f.endedAt() > 0 && f.activeMs() > f.endedAt() - f.startedAt() + CLOCK_SLACK_MS)
			return "Its active time is longer than the time between its start and end.";
		return null;
	}

	/** Every flagged session: id to a one-line reason. */
	public static Map<String, String> judge(List<Facts> sessions) {
		Map<String, String> out = new LinkedHashMap<>();
		for (Facts f : sessions) {
			String r = selfReason(f);
			if (r != null) out.put(f.id(), r);
		}
		// Rate rule: compare with the median of the other normal sessions of the same group.
		Map<String, List<Facts>> groups = new HashMap<>();
		for (Facts f : sessions) {
			if (f.inProgress() || out.containsKey(f.id())) continue;
			groups.computeIfAbsent(f.group(), k -> new ArrayList<>()).add(f);
		}
		for (List<Facts> g : groups.values()) {
			for (Facts f : g) {
				double rate = f.coinsPerHour();
				if (rate <= 0) continue;
				List<Double> peers = new ArrayList<>();
				for (Facts p : g) if (p != f && p.activeMs() >= PEER_MIN_MS && p.coinsPerHour() > 0) peers.add(p.coinsPerHour());
				if (peers.size() < MIN_PEERS) continue;
				double med = median(peers);
				if (med > 0 && rate > med * RATE_FACTOR)
					out.put(f.id(), "Its coins/hr is " + Math.round(rate / med) + "x your usual for this kind of session."
							+ " A tracking error or a very lucky drop.");
			}
		}
		return out;
	}

	static double median(List<Double> values) {
		double[] v = new double[values.size()];
		for (int i = 0; i < v.length; i++) v[i] = values.get(i);
		Arrays.sort(v);
		int n = v.length;
		return n % 2 == 1 ? v[n / 2] : (v[n / 2 - 1] + v[n / 2]) / 2;
	}

	// ---- live state ------------------------------------------------------------------------------

	private static volatile Map<String, String> flagged = Map.of();
	private static volatile Set<String> fine = Set.of();
	private static volatile int stamp = 0;

	/** Goes up whenever the flags or the fine list change, for page caches. Includes the switch. */
	public static int stamp() {
		return stamp * 2 + (on.getAsBoolean() ? 1 : 0);
	}
	/** Settings > Tracking switch (Config.oddSessions); off = every session counts, as before. */
	public static volatile java.util.function.BooleanSupplier on = () -> true;

	/** Judges the saved sessions again (History calls this whenever its list changes). */
	public static void update(List<SessionSummary> sessions) {
		List<Facts> facts = new ArrayList<>(sessions.size());
		for (SessionSummary s : sessions) facts.add(of(s));
		flagged = Map.copyOf(judge(facts));
		stamp++;
	}

	/** The sessions the player marked as fine. */
	public static void setFine(Set<String> ids) {
		fine = Set.copyOf(ids);
		stamp++;
	}

	public static Set<String> fine() {
		return fine;
	}

	/** Why the session looks odd (even when marked fine), or null. */
	public static String reason(String id) {
		return id == null ? null : flagged.get(id);
	}

	/** True when this session is left out of averages now. */
	public static boolean left(String id) {
		return on.getAsBoolean() && id != null && flagged.containsKey(id) && !fine.contains(id);
	}

	/** How many sessions are left out now. */
	public static int leftCount() {
		if (!on.getAsBoolean()) return 0;
		int n = 0;
		for (String id : flagged.keySet()) if (!fine.contains(id)) n++;
		return n;
	}

	/** {@code list} without the sessions left out of averages. */
	public static List<SessionSummary> counted(List<SessionSummary> list) {
		if (!on.getAsBoolean() || flagged.isEmpty()) return list;
		List<SessionSummary> out = new ArrayList<>(list.size());
		for (SessionSummary s : list) if (!left(s.id())) out.add(s);
		return out;
	}

	/** Same for the Compare Skills list. */
	public static List<SkillCompare.Lite> countedLite(List<SkillCompare.Lite> list) {
		if (!on.getAsBoolean() || flagged.isEmpty()) return list;
		List<SkillCompare.Lite> out = new ArrayList<>(list.size());
		for (SkillCompare.Lite s : list) if (!left(s.id())) out.add(s);
		return out;
	}

	/** For tests: back to nothing flagged. */
	static void reset() {
		flagged = Map.of();
		fine = Set.of();
		on = () -> true;
	}

	/** For tests. */
	static void setFlagged(Map<String, String> m) {
		flagged = Map.copyOf(m);
	}
}
