package dev.tige.coaltracker.gui;

import java.util.Locale;

/**
 * Motion polish (idea V5, 3.46.0): easing, colour blending and the count-up maths for numbers
 * shown as finished text ("4.82M", "12,345", "87%"). Everything here is pure so it can be tested;
 * the screens keep their own small animation state and ask {@link #on()} first, so with the
 * "Animations" setting off they draw exactly what they drew before.
 */
public final class Motion {
	private Motion() {}

	/** Page fade and slide, toggle knob, drop-down reveal. */
	public static final long SHORT_MS = 220;
	/** Big numbers counting up or gliding to a new value. */
	public static final long COUNT_MS = 600;
	/** Coins/hr green or red flash fading back to its normal colour. */
	public static final long FLASH_MS = 1200;

	/** The Animations setting (Settings > Look). True when no config is loaded yet (tests, previews). */
	public static boolean on() {
		var cfg = dev.tige.coaltracker.core.Mod.cfg;
		return cfg == null || cfg.animations;
	}

	public static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** 0..1 progress of an animation that started at {@code start} and lasts {@code ms}. */
	public static float progress(long start, long now, long ms) {
		if (ms <= 0 || now - start >= ms) return 1f;
		if (now <= start) return 0f;
		return (now - start) / (float) ms;
	}

	/** Fast start, gentle stop. */
	public static float easeOut(float t) {
		t = Math.max(0f, Math.min(1f, t));
		float u = 1f - t;
		return 1f - u * u * u;
	}

	/** Mixes two ARGB colours: {@code t} 0 gives {@code a}, 1 gives {@code b}. */
	public static int blend(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int out = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
			out |= (Math.round(ca + (cb - ca) * t) & 0xFF) << shift;
		}
		return out;
	}

	// ---- numbers as text ----------------------------------------------------------------------

	/**
	 * A number read from display text: what comes before it, the digits, an optional k/M/B unit and
	 * what follows ("+", "4.82", "M", "/hr"). {@code value} is the full amount (4.82M = 4,820,000).
	 */
	public record Num(String prefix, double value, int decimals, boolean grouped, char unit, String suffix) {
		/** The same layout showing another amount, in this number's unit and decimals. */
		public String format(double amount) {
			double shown = amount / multiplier(unit);
			String digits = String.format(Locale.ROOT, grouped ? "%,." + decimals + "f" : "%." + decimals + "f", Math.abs(shown));
			String sign = shown < 0 && !prefix.endsWith("-") ? "-" : "";
			return prefix + sign + digits + (unit == 0 ? "" : String.valueOf(unit)) + suffix;
		}
	}

	static double multiplier(char unit) {
		return switch (unit) {
			case 'k', 'K' -> 1e3;
			case 'm', 'M' -> 1e6;
			case 'b', 'B' -> 1e9;
			case 't', 'T' -> 1e12;
			default -> 1;
		};
	}

	/**
	 * Reads text holding exactly one number. Returns null for anything else (times like "0:27:23",
	 * dates, "1h 05m", words), which then simply changes without counting.
	 */
	public static Num parse(String s) {
		if (s == null || s.isEmpty() || s.length() > 40 || s.indexOf('§') >= 0) return null;
		int i = 0, n = s.length();
		while (i < n && !Character.isDigit(s.charAt(i))) i++;
		if (i == n) return null;
		String prefix = s.substring(0, i);
		// A "." right before the digits (".5") or any word before the number ("Dec 3", "T3") is not a plain amount.
		if (prefix.endsWith(".")) return null;
		for (int k = 0; k < prefix.length(); k++) if (Character.isLetter(prefix.charAt(k))) return null;
		int start = i;
		boolean grouped = false;
		while (i < n && (Character.isDigit(s.charAt(i)) || (s.charAt(i) == ',' && groupAt(s, i)))) {
			if (s.charAt(i) == ',') grouped = true;
			i++;
		}
		int decimals = 0;
		if (i + 1 < n && s.charAt(i) == '.' && Character.isDigit(s.charAt(i + 1))) {
			i++;
			while (i < n && Character.isDigit(s.charAt(i))) { i++; decimals++; }
		}
		double base;
		try {
			base = Double.parseDouble(s.substring(start, i).replace(",", ""));
		} catch (NumberFormatException e) {
			return null;
		}
		char unit = 0;
		if (i < n && "kKmMbBT".indexOf(s.charAt(i)) >= 0 && (i + 1 == n || !Character.isLetter(s.charAt(i + 1)))) unit = s.charAt(i++);
		String suffix = s.substring(i);
		for (int k = 0; k < suffix.length(); k++) if (Character.isDigit(suffix.charAt(k))) return null;
		// "-" before the digits is the sign
		double sign = prefix.endsWith("-") || prefix.endsWith("−") ? -1 : 1;
		return new Num(prefix, sign * base * multiplier(unit), decimals, grouped, unit, suffix);
	}

	private static boolean groupAt(String s, int comma) {
		for (int k = 1; k <= 3; k++) if (comma + k >= s.length() || !Character.isDigit(s.charAt(comma + k))) return false;
		return comma + 4 >= s.length() || !Character.isDigit(s.charAt(comma + 4));
	}

	/**
	 * A number gliding from one amount to another, drawn in the target's own layout. Text is only
	 * built when the shown digits change, and none at all once it has arrived.
	 */
	public static final class Count {
		private Num target;
		private String targetText;
		private double from;
		private long start;
		private long ms;
		private String last;
		private int dir;
		private long flashStart = Long.MIN_VALUE / 2;

		/** Starts at {@code text} with no movement, or counting up from zero when {@code fromZero}. */
		public Count(String text, boolean fromZero, long now) {
			targetText = text;
			target = parse(text);
			from = fromZero || target == null ? 0 : target.value();
			start = now;
			ms = fromZero && target != null && target.value() != 0 ? COUNT_MS : 0;
		}

		/** Moves to new text. A different amount glides there from what is shown now; returns +1, -1 or 0 for the change. */
		public int set(String text, long now) {
			if (text.equals(targetText)) return 0;
			Num next = parse(text);
			int change = 0;
			// Starting from nothing (a new session) is not a rise worth flashing.
			boolean wasZero = target == null || target.value() == 0;
			if (next != null && target != null) {
				double shown = shownValue(now);
				change = Double.compare(next.value(), target.value());
				from = shown;
				start = now;
				ms = COUNT_MS;
			} else {
				ms = 0;
			}
			targetText = text;
			target = next;
			last = null;
			if (change != 0 && !wasZero) {
				dir = change;
				flashStart = now;
			}
			return change;
		}

		private double shownValue(long now) {
			if (target == null) return 0;
			float e = easeOut(progress(start, now, ms));
			return from + (target.value() - from) * e;
		}

		public boolean moving(long now) {
			return target != null && now - start < ms;
		}

		/** The text to draw now. */
		public String text(long now) {
			if (!moving(now)) return targetText;
			String s = target.format(shownValue(now));
			if (s.equals(last)) return last;
			last = s;
			return s;
		}

		/** {@code normal} tinted green (went up) or red (went down) right after a change, fading back. */
		public int flash(int normal, long now, int up, int down) {
			if (dir == 0) return normal;
			float t = progress(flashStart, now, FLASH_MS);
			if (t >= 1f) return normal;
			return blend(dir > 0 ? up : down, normal, easeOut(t));
		}
	}
}
