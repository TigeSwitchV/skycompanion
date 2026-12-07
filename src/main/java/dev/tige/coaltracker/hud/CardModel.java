package dev.tige.coaltracker.hud;

import java.util.List;

/**
 * Ready-to-draw content of a HUD card (3.0.0 card style). Built a few times a second on the game
 * tick from the shared tracker, so drawing a frame builds no strings.
 */
public sealed interface CardModel {
	/** Width and height in GUI units. */
	int width();

	int height();

	/** One line of a simple card: text, or a progress bar ({@code fraction} 0..1) when {@code bar}. */
	/**
	 * One card line. Audit U5 (3.62.0+): a "Label: value" line keeps its {@code label} apart so the card can draw
	 * it like the tracker card (muted label on the left, value on the right); {@code label} is null otherwise.
	 */
	record Line(String text, boolean bar, double fraction, int color, String label) {
		public Line(String text, boolean bar, double fraction, int color) {
			this(text, bar, fraction, color, null);
		}
	}

	/**
	 * Any element as a card: a title and its lines. V28 (3.107.0): {@code spark} is the card's own per-hour line,
	 * drawn under the text, or null for none.
	 */
	record Simple(String title, List<Line> lines, int width, int height, String icon, double[] spark) implements CardModel {
		public Simple(String title, List<Line> lines, int width, int height) {
			this(title, lines, width, height, null, null);
		}

		public Simple(String title, List<Line> lines, int width, int height, String icon) {
			this(title, lines, width, height, icon, null);
		}
	}

	/** The Spotify Now playing card (3.22.0). The bar's position is worked out when drawn, so it moves smoothly. */
	record Music(String title, String artist, String coverUrl, String time, boolean playing, int width, int height) implements CardModel {}

	/** One item of the Server card (3.60.0): a muted label, a value and the colour of its status dot. */
	record Pill(String label, String value, int color) {}

	/** The Server card (3.60.0): FPS, ping, TPS and day in one pill-shaped row. */
	record Pills(List<Pill> pills, int width, int height) implements CardModel {}

	/** One row of the tracker card's drop table. */
	record Drop(String name, String qty, String coins, int color) {}

	/** The main tracker as a card (the coins/hour headline, a graph, a stat row and the drops). */
	record Tracker(String title, String sub, String status, int statusColor,
			String rate, String trend, int trendColor, String total,
			double[] spark,
			List<String> statLabels, List<String> statValues, List<Integer> statColors,
			List<Drop> drops,
			String profitLabel, String profit,
			String goalLabel, String goalRight, double goalFraction,
			List<String> warnings,
			String footLeft, String footRight,
			int width, int height) implements CardModel {}
}
