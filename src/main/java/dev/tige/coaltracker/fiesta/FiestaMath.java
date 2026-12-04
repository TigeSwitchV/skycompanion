package dev.tige.coaltracker.fiesta;

/**
 * Splits mined drops into the part Mining Fiesta and Fiesta Flasks added, from the known fortune bonus.
 *
 * Hypixel 0.27.2: the Fiesta gives +25% Mining Fortune and each Fiesta Flask stacks another +25% additively.
 * Drops scale with (1 + fortune / 100), and the tab list shows fortune with the bonuses already included, so
 * base fortune = shown / (1 + 0.25 + 0.25 if a flask is on). The Fiesta's share of the drops is the step from base
 * to base x 1.25, the flask's share is the step from there to the shown value. The two steps never overlap, so
 * nothing is counted twice. These are estimates: they assume Hypixel's published numbers.
 */
public final class FiestaMath {
	private FiestaMath() {}

	/** Bump this when the formula changes; it is saved next to every derived number. */
	public static final int METHOD_VERSION = 1;
	public static final double FIESTA_BOOST = 0.25;
	public static final double FLASK_BOOST = 0.25;

	/** Fractions (0 to 1) of the drops that came from each bonus. */
	public record Split(double fiestaShare, double flaskShare) {
		public double total() {
			return fiestaShare + flaskShare;
		}
	}

	public static final Split NONE = new Split(0, 0);

	/** @param shownFortune Mining Fortune as the tab list shows it, bonuses included */
	public static Split split(double shownFortune, boolean fiesta, boolean flask) {
		if (!fiesta || !(shownFortune > 0) || Double.isInfinite(shownFortune)) return NONE;
		double base = shownFortune / (1 + FIESTA_BOOST + (flask ? FLASK_BOOST : 0));
		double withFiesta = base * (1 + FIESTA_BOOST);
		double drops = 1 + shownFortune / 100;
		return new Split((withFiesta - base) / 100 / drops, flask ? (shownFortune - withFiesta) / 100 / drops : 0);
	}
}
