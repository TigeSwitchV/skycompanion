package dev.tige.coaltracker.ticks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Gem value per block (idea M26, mod 4.0.0-beta.8, decisions GV1 to GV6). Pure maths, no game
 * classes, unit tested in GemValueTest.
 *
 * <p>Wiki (Gemstone page, read 2026-12-09): every gemstone block drops 3 to 5 Rough gems (4 on
 * average); Mining Fortune plus Gemstone Fortune multiply that (each 100 = one more set);
 * Pristine turns Rough drops into Flawed (80 Rough each). So value per block is
 * {@code 4 x (1 + fortune/100) x (1 + pristine% x 79) x price per Rough}, and coins per second of
 * breaking divides that by the break time from {@link BreakTicks}.
 *
 * <p>Fortune and Pristine scale every gem the same way, so they never change the order, only the
 * size of the numbers. Only breaking time is counted: walking, finding a vein and the 5 minute
 * regrowth are not, so this is an estimate and is never mixed with the measured What to Mine ranking.
 */
public final class GemValue {
	private GemValue() {}

	/** Average Rough gems per block before fortune (3 to 5). */
	public static final double BASE_DROPS = 4.0;
	/** One Flawed gem is 80 Rough, so a Pristine proc adds 79 Rough worth of units. */
	public static final double PRISTINE_EXTRA = 79.0;

	/**
	 * @param price    coins per Rough gem (base unit) under the player's selling method, 0 or less when unknown
	 * @param units    Rough gems (base units) per block after fortune and Pristine
	 * @param perBlock coins per block, NaN when price unknown
	 * @param perHour  coins per hour of pure breaking, NaN when speed or price unknown
	 */
	public record Line(BreakTicks.Line ticks, double price, double units, double perBlock, double perHour) {
		public String key() { return ticks.block().key(); }
		public String name() { return ticks.block().name(); }
	}

	/** Rough gems (base units) per block. NaN fortune or Pristine counts as 0. */
	public static double unitsPerBlock(double fortune, double pristine) {
		double f = Double.isNaN(fortune) || fortune < 0 ? 0 : fortune;
		double p = Double.isNaN(pristine) || pristine < 0 ? 0 : Math.min(100, pristine);
		return BASE_DROPS * (1 + f / 100.0) * (1 + p / 100.0 * PRISTINE_EXTRA);
	}

	/** Coins per hour of nothing but breaking that block, NaN when unknown. */
	public static double perHour(double perBlock, int ticks) {
		if (!(perBlock >= 0) || ticks <= 0) return Double.NaN;
		return perBlock * 20.0 * 3600.0 / ticks;
	}

	public static Line line(BreakTicks.Block b, double baseSpeed, BreakTicks.Bonus bonus, double fortune, double pristine, double price) {
		BreakTicks.Line t = BreakTicks.line(b, baseSpeed, bonus);
		double units = unitsPerBlock(fortune, pristine);
		double perBlock = price > 0 ? units * price : Double.NaN;
		return new Line(t, price, units, perBlock, perHour(perBlock, t.ticks()));
	}

	/**
	 * Every gem, best coins per hour of breaking first; gems without a speed fall back to coins per
	 * block, and gems without a price go last.
	 *
	 * @param priceOf coins per Rough gem for a gem key (RUBY, TOPAZ...)
	 */
	public static List<Line> ranked(double baseSpeed, BreakTicks.Bonus bonus, double fortune, double pristine, ToDoubleFunction<String> priceOf) {
		List<Line> out = new ArrayList<>();
		for (BreakTicks.Block b : BreakTicks.BLOCKS) {
			if (b.category() != BreakTicks.Category.GEM) continue;
			out.add(line(b, baseSpeed, bonus, fortune, pristine, priceOf.applyAsDouble(b.key())));
		}
		out.sort(Comparator.comparingDouble((Line l) -> sortValue(l)).reversed().thenComparing(Line::name));
		return out;
	}

	private static double sortValue(Line l) {
		if (!Double.isNaN(l.perHour())) return l.perHour();
		if (!Double.isNaN(l.perBlock())) return l.perBlock() / 1e9; // below every timed gem, still by value
		return -1;
	}
}
