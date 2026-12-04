package dev.tige.coaltracker.afford;

import dev.tige.coaltracker.analytics.SkillCompare;
import dev.tige.coaltracker.data.Activity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hours to afford (idea E10, mod 3.41.0, Tige's answers of 2026-11-30): how many hours of each skill
 * pay for an item at the player's own coins per hour. Pure maths, so it is unit tested.
 */
public final class AffordMath {
	private AffordMath() {}

	/** Sessions per skill the rate averages (same as Goal ETA). */
	public static final int SESSIONS = 10;
	/** Shorter sessions are left out of the rate (Tige: 15 minutes or more). */
	public static final long MIN_SESSION_MS = 15 * 60_000L;

	/** One skill's coins per active hour over its last {@link #SESSIONS} sessions of 15 min+. */
	public record Rate(Activity activity, double perHour, int sessions, long activeMs) {}

	/** Every skill with a rate above 0, fastest first. Sessions must be newest first. */
	public static List<Rate> rates(List<SkillCompare.Lite> newestFirst) {
		List<Rate> out = new ArrayList<>();
		for (Activity a : Activity.values()) {
			double coins = 0;
			long ms = 0;
			int n = 0;
			for (SkillCompare.Lite l : newestFirst) {
				if (n >= SESSIONS) break;
				if (l.activity() != a || l.activeMs() < MIN_SESSION_MS) continue;
				coins += l.coins();
				ms += l.activeMs();
				n++;
			}
			if (n == 0 || ms <= 0) continue;
			double perHour = coins / (ms / 3_600_000.0);
			if (perHour > 0) out.add(new Rate(a, perHour, n, ms));
		}
		out.sort(Comparator.comparingDouble(Rate::perHour).reversed());
		return out;
	}

	/** Coins still needed after the purse. A purse of null or below 0 counts as nothing. */
	public static double needed(double price, Double purse) {
		double p = purse == null || purse < 0 ? 0 : purse;
		return Math.max(0, price - p);
	}

	/** Active hours at this rate, 0 when nothing is needed, NaN when there is no rate. */
	public static double hours(double needed, double perHour) {
		if (needed <= 0) return 0;
		return perHour > 0 ? needed / perHour : Double.NaN;
	}

	/** "12m", "3h 24m", "1,240h". */
	public static String hoursText(double hours) {
		if (Double.isNaN(hours)) return "-";
		long totalMin = Math.max(1, Math.round(hours * 60));
		long h = totalMin / 60, m = totalMin % 60;
		if (h == 0) return m + "m";
		if (h >= 100) return String.format(Locale.ROOT, "%,dh", h);
		return h + "h " + m + "m";
	}

	private static final Pattern PURSE = Pattern.compile("^\\s*(?:Purse|Piggy):\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)");

	/** The purse from the SkyBlock sidebar ("Purse: 19,354,333", "Piggy: 53,370,196" on Stranded), or null. */
	public static Double purse(List<String> sidebar) {
		for (String line : sidebar) {
			Double v = purseLine(line);
			if (v != null) return v;
		}
		return null;
	}

	public static Double purseLine(String line) {
		if (line == null) return null;
		Matcher m = PURSE.matcher(line);
		if (!m.find()) return null;
		try {
			return Double.parseDouble(m.group(1).replace(",", ""));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
