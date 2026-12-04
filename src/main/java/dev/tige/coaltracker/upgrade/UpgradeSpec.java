package dev.tige.coaltracker.upgrade;

import dev.tige.coaltracker.data.MiningMethod;

import java.util.Locale;

/**
 * Parses what the player types after /skycompanion upgrade, for example
 * "gems speed 400 pristine 1 item TOPAZ_DRILL" or "coal fortune +60 cost 12m".
 * Words: fortune, speed, pristine (amount, may start with + or -), cost (coins, 12m style),
 * item (a SkyBlock item id, priced from the Bazaar or Auction House) with an optional x2 count,
 * basefortune / basespeed / basepristine (use this instead of the measured stat).
 */
public record UpgradeSpec(MiningMethod method, double fortune, double speed, double pristine, double cost,
		String item, int count, double baseFortune, double baseSpeed, double basePristine) {

	public static final class ParseError extends Exception {
		public ParseError(String message) {
			super(message);
		}
	}

	public static UpgradeSpec parse(String text) throws ParseError {
		String[] w = text.trim().split("\\s+");
		if (w.length == 0 || w[0].isEmpty()) throw new ParseError("Name a method first: coal or gems.");
		MiningMethod m = MiningMethod.parse(w[0]);
		if (m != MiningMethod.COAL && m != MiningMethod.GEMSTONES) throw new ParseError("Method must be coal or gems, not \"" + w[0] + "\".");
		double f = 0, s = 0, p = 0, cost = 0, bf = Double.NaN, bs = Double.NaN, bp = Double.NaN;
		String item = null;
		int count = 1;
		for (int i = 1; i < w.length; i++) {
			String key = w[i].toLowerCase(Locale.ROOT);
			if (key.matches("x\\d+")) {
				count = Math.max(1, Integer.parseInt(key.substring(1)));
				continue;
			}
			if (i + 1 >= w.length) throw new ParseError("\"" + w[i] + "\" needs a value after it.");
			String val = w[++i];
			switch (key) {
				case "fortune", "f" -> f = signed(val, key);
				case "speed", "s" -> s = signed(val, key);
				case "pristine", "p" -> p = signed(val, key);
				case "cost", "price" -> cost = amount(val, key);
				case "item" -> item = val.toUpperCase(Locale.ROOT);
				case "basefortune" -> bf = amount(val, key);
				case "basespeed" -> bs = amount(val, key);
				case "basepristine" -> bp = amount(val, key);
				default -> throw new ParseError("Unknown word \"" + w[i - 1] + "\". Use fortune, speed, pristine, cost or item.");
			}
		}
		if (f == 0 && s == 0 && p == 0) throw new ParseError("Give at least one stat change: fortune, speed or pristine.");
		return new UpgradeSpec(m, f, s, p, cost, item, count, bf, bs, bp);
	}

	private static double signed(String v, String key) throws ParseError {
		boolean neg = v.startsWith("-");
		String t = v.startsWith("+") || neg ? v.substring(1) : v;
		double a = amount(t, key);
		return neg ? -a : a;
	}

	private static double amount(String v, String key) throws ParseError {
		String t = v.trim().toLowerCase(Locale.ROOT).replace(",", "");
		double scale = 1;
		if (t.endsWith("k")) scale = 1e3;
		else if (t.endsWith("m")) scale = 1e6;
		else if (t.endsWith("b")) scale = 1e9;
		if (scale != 1) t = t.substring(0, t.length() - 1);
		try {
			double d = Double.parseDouble(t) * scale;
			if (d < 0 || Double.isNaN(d) || Double.isInfinite(d)) throw new NumberFormatException();
			return d;
		} catch (NumberFormatException e) {
			throw new ParseError("\"" + v + "\" is not a number for " + key + ".");
		}
	}
}
