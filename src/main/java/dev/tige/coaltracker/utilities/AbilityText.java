package dev.tige.coaltracker.utilities;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.TextUtil;

import java.util.List;

/**
 * Text for the ability usage analysis: the recap line, the optional HUD line and the recent
 * average on the dashboard. Pure, so it is the same everywhere and unit tested.
 */
public final class AbilityText {
	private AbilityText() {}

	/** Sessions the "recent average" looks back over. */
	public static final int RECENT_SESSIONS = 10;

	/** The saved numbers of one session's {@code ability} object, or of the live session. */
	public record Usage(int casts, Integer maxCasts, long readyUnusedMs, long longestWaitMs, int notEnoughMana,
			Double blocksLost, Double coinsLost, long miningMs) {

		public static Usage live(AbilityUsage a, long cooldownMs, double coins, long blocks) {
			Double bl = a.blocksLost();
			return new Usage(a.casts(), a.maxCasts(cooldownMs), a.wastedMs(), a.longestWaitMs(), a.noMana(), bl,
					AbilityUsage.coinsLost(bl, coins, blocks), a.miningMs());
		}

		/** From a saved session; null when the session has no ability data (older than 2.18.0). */
		public static Usage of(JsonObject raw) {
			try {
				if (raw == null || !raw.has("ability") || !raw.get("ability").isJsonObject()) return null;
				JsonObject o = raw.getAsJsonObject("ability");
				return new Usage(i(o, "casts"), nullableInt(o, "maxCasts"), l(o, "readyUnusedMs"), l(o, "longestWaitMs"),
						i(o, "notEnoughMana"), d(o, "blocksLostEstimate"), d(o, "coinsLostEstimate"),
						l(o, "abilityMiningMs") + l(o, "otherMiningMs"));
			} catch (Exception e) {
				return null;
			}
		}

		public String castsText() {
			return maxCasts == null ? String.valueOf(casts) : casts + "/" + maxCasts;
		}
	}

	/** "18/22 casts · ready unused 3m 10s · ~140 blocks, ~45k coins lost". Colour codes included. */
	public static String summary(Usage u) {
		StringBuilder b = new StringBuilder("§b").append(u.castsText()).append(" §7casts · ready unused ")
				.append(u.readyUnusedMs() >= 60_000 ? "§e" : "§f").append(dur(u.readyUnusedMs()));
		if (u.blocksLost() != null) {
			b.append(" §7· ~§c").append(TextUtil.fmt(Math.round(u.blocksLost()))).append(" §7blocks");
			if (u.coinsLost() != null) b.append(", ~§c").append(TextUtil.fmt(Math.round(u.coinsLost()))).append(" §7coins lost");
			else b.append(" lost");
		}
		return b.toString();
	}

	/** The recap line, or null when the session has no ability data or nothing happened. */
	public static String recapLine(JsonObject raw) {
		Usage u = Usage.of(raw);
		if (u == null || (u.casts() == 0 && u.readyUnusedMs() == 0)) return null;
		return "§fAbility " + summary(u);
	}

	/** The HUD element's lines. */
	public static List<String> hud(AbilityUsage a, Usage u) {
		String name = a.name().isEmpty() ? "Ability" : a.name();
		if (!a.hasData()) return List.of("§7" + name + ": §8no data yet");
		return List.of("§7" + name + ": " + summary(u));
	}

	/** Averages over the newest sessions that have ability data. */
	public record Average(int sessions, long miningMs, long readyUnusedMs, int casts, int maxCasts, double coinsLost, long coinsLostMiningMs) {
		/** Wasted ready time per hour of mining. */
		public Double unusedPerHourMs() {
			return miningMs <= 0 ? null : readyUnusedMs * 3_600_000.0 / miningMs;
		}

		public Double castShare() {
			return maxCasts <= 0 ? null : (double) casts / maxCasts;
		}

		/** Estimated coins lost per hour of mining, over the sessions that had an estimate. */
		public Double coinsLostPerHour() {
			return coinsLostMiningMs <= 0 ? null : coinsLost * 3_600_000.0 / coinsLostMiningMs;
		}
	}

	/** The average of the newest {@link #RECENT_SESSIONS} sessions with ability data, skipping {@code skipId}. */
	public static Average recent(List<SessionSummary> newestFirst, String skipId) {
		int n = 0, casts = 0, max = 0;
		long ms = 0, unused = 0, clMs = 0;
		double cl = 0;
		for (SessionSummary s : newestFirst) {
			if (n >= RECENT_SESSIONS) break;
			if (s.id().equals(skipId)) continue;
			Usage u = Usage.of(s.raw());
			if (u == null || u.miningMs() <= 0) continue;
			n++;
			ms += u.miningMs();
			unused += u.readyUnusedMs();
			if (u.maxCasts() != null) {
				casts += u.casts();
				max += u.maxCasts();
			}
			if (u.coinsLost() != null) {
				cl += u.coinsLost();
				clMs += u.miningMs();
			}
		}
		return new Average(n, ms, unused, casts, max, cl, clMs);
	}

	/** 1h 05m, 4m 12s, 38s. */
	public static String dur(long ms) {
		long s = Math.max(0, ms) / 1000;
		if (s >= 3600) return String.format("%dh %02dm", s / 3600, (s / 60) % 60);
		if (s >= 60) return String.format("%dm %02ds", s / 60, s % 60);
		return s + "s";
	}

	private static int i(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? 0 : e.getAsInt();
	}

	private static long l(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? 0 : e.getAsLong();
	}

	private static Integer nullableInt(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? null : e.getAsInt();
	}

	private static Double d(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? null : e.getAsDouble();
	}
}
