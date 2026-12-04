package dev.tige.coaltracker.slayer;

import dev.tige.coaltracker.core.TextUtil;

import java.util.Locale;

/** Small text helpers shared by the HUD card, dashboard pages and recap (3.36.0). */
public final class SlayerView {
	private SlayerView() {}

	/** "RNG: 43.2% Warden Heart · 17 bosses · ~1.4 h", or null when no meter goal is known for this slayer. */
	public static String meterLine(SlayerTracker t, SlayerText.Quest q, double bossesPerHour) {
		if (q == null) return null;
		SlayerText.Meter m = t.meters().get(q.type());
		double pct = t.meterPercent(q.type());
		if (m == null || pct < 0) {
			Long stored = t.rngStored().get(q.type());
			return stored == null ? null : "§7RNG meter: §d" + TextUtil.fmt(stored) + " XP §8(open the RNG Meter menu once for the goal)";
		}
		StringBuilder s = new StringBuilder("§7RNG: §d").append(String.format(Locale.ROOT, "%.1f%%", pct)).append(" §f").append(m.drop());
		long left = t.bossesToMeter(q);
		if (left >= 0) {
			s.append(" §8· §f").append(TextUtil.fmt(left)).append(" bosses");
			if (bossesPerHour > 0 && left > 0) s.append(" §8· ~").append(hours(left / bossesPerHour));
		}
		return s.toString();
	}

	/** "1.4 h" or "35 min" or "2.1 days". */
	public static String hours(double h) {
		if (h < 1) return Math.max(1, Math.round(h * 60)) + " min";
		if (h < 48) return String.format(Locale.ROOT, "%.1f h", h);
		return String.format(Locale.ROOT, "%.1f days", h / 24);
	}

	/** "LVL 9 (max)" or "LVL 7, 79,750 XP to 8". */
	public static String level(SlayerText.Level l) {
		if (l == null) return "?";
		if (l.maxed()) return "LVL " + l.level() + " (max)";
		return "LVL " + l.level() + ", " + TextUtil.fmt(l.xpToNext()) + " XP to " + (l.level() + 1);
	}
}
