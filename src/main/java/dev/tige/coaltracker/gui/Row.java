package dev.tige.coaltracker.gui;

import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/**
 * One line of a dashboard page. Pages are plain lists of rows built from the shared tracker
 * data; the screen only draws them and passes clicks on. Rows hold finished text, so drawing
 * a frame builds no strings.
 */
public sealed interface Row {
	int height();

	record Title(String text) implements Row {
		public int height() { return 16; }
	}

	/**
	 * Where a number comes from (AC2, 4.0.0-beta.12): tooltip lines, built only while the player holds Shift
	 * over the number, so a page that is merely shown builds nothing extra. Null: the number has none yet.
	 */
	@FunctionalInterface
	interface Source extends java.util.function.Supplier<List<String>> {}

	record Card(String label, String value, int color, Source source) {
		public Card(String label, String value, int color) { this(label, value, color, null); }

		/** This card with a "where does this number come from" tooltip (AC2). */
		public Card from(Source s) { return new Card(label, value, color, s); }
	}

	/** A strip of up to four big-number tiles. */
	record Cards(List<Card> cards) implements Row {
		public int height() { return 36; }
	}

	/** Label on the left, value on the right. */
	record KeyValue(String key, String value, Source source) implements Row {
		public KeyValue(String key, String value) { this(key, value, null); }

		public int height() { return 12; }

		public KeyValue from(Source s) { return new KeyValue(key, value, s); }
	}

	/** A table line. The first cell is left-aligned, the others right-aligned at the given fractions of the width. */
	record Table(String[] cells, float[] rightEdges, boolean header, Source source) implements Row {
		public Table(String[] cells, float[] rightEdges, boolean header) { this(cells, rightEdges, header, null); }

		public int height() { return 12; }

		public Table from(Source s) { return new Table(cells, rightEdges, header, s); }
	}

	/** A labelled bar made of coloured parts (fractions of the full width, summing to at most 1). */
	record Bar(String label, String value, double[] parts, int[] colors) implements Row {
		public int height() { return 16; }
	}

	record Note(String text, int color) implements Row {
		public int height() { return 12; }
	}

	record Toggle(String label, boolean on, Runnable flip) implements Row {
		public int height() { return 18; }
	}

	/**
	 * A setting with a few choices. Clicking it opens a drop-down list of the options (3.9.0;
	 * before that it stepped to the next one on every click). {@code choose} gets the index of
	 * the option picked.
	 */
	record Dropdown(String label, List<String> options, int selected, IntConsumer choose) implements Row {
		public int height() { return 18; }

		/** The text shown on the closed control. */
		public String value() {
			return selected >= 0 && selected < options.size() ? options.get(selected) : "";
		}
	}

	/**
	 * A row of colour dots to pick from (V1 accent picker, 3.43.0). {@code colors} are RGB;
	 * {@code selected} is -1 when none of them is the current colour. {@code choose} gets the index.
	 */
	record Swatches(String label, int[] colors, int selected, IntConsumer choose) implements Row {
		public int height() { return 18; }
	}

	record Slider(String label, String valueText, double fraction, DoubleConsumer setFraction) implements Row {
		public int height() { return 18; }
	}

	record Button(String label, Runnable action) {}

	record Buttons(List<Button> buttons) implements Row {
		public int height() { return 22; }
	}

	/**
	 * A filled line graph of values from zero, with a caption and its top value named. Hovering it
	 * (3.45.0) shows the point's exact value ({@code format}) and when it happened: {@code wall}
	 * holds clock times and {@code mined} time into the session, one per value; either may be null.
	 */
	record Graph(String caption, String topLabel, double[] values, int color, long[] wall, long[] mined,
			java.util.function.DoubleFunction<String> format) implements Row {
		public Graph(String caption, String topLabel, double[] values, int color) {
			this(caption, topLabel, values, color, null, null, null);
		}

		public int height() { return 64; }

		/** The same graph with its points' times, for the hover box. */
		public Graph at(long[] wall, long[] mined) {
			return new Graph(caption, topLabel, values, color, wall, mined, format);
		}

		/** The same graph with its own number format in the hover box (coins by default). */
		public Graph formatted(java.util.function.DoubleFunction<String> f) {
			return new Graph(caption, topLabel, values, color, wall, mined, f);
		}
	}

	/** A table line that can be clicked, shown highlighted when it is the chosen one. */
	record Pick(String[] cells, float[] rightEdges, boolean selected, Runnable click, Source source) implements Row {
		public Pick(String[] cells, float[] rightEdges, boolean selected, Runnable click) { this(cells, rightEdges, selected, click, null); }

		public int height() { return 13; }

		public Pick from(Source s) { return new Pick(cells, rightEdges, selected, click, s); }
	}

	record Slice(String label, String value, double fraction, int color) {}

	/** A pie chart with its legend beside it. Fractions are shares of the whole pie. */
	record Pie(List<Slice> slices) implements Row {
		public int height() { return Math.max(108, 8 + slices.size() * 11); }
	}

	/**
	 * A remembered storage page drawn as a chest (3.20.0). {@code match} holds slot indexes that
	 * match the search; when {@code filtering} is on, other filled slots are dimmed.
	 */
	record Grid(String title, String right, String sub, int rows, List<dev.tige.coaltracker.backpacks.StorageStore.Slot> slots,
			java.util.Set<Integer> match, boolean filtering) implements Row {
		public int height() { return 32 + rows * 18 + 6; }
	}

	/**
	 * One card of the Home page (V9, 3.49.0): an item icon, a title, one big value and a line under
	 * it. {@code ring} is 0..1 for a progress ring on the right (NaN: none); {@code spark} is a
	 * small graph instead (null: none).
	 */
	record Tile(HomeCard card, String value, int color, String sub, double ring, String ringText, double[] spark, Source source) {
		public Tile(HomeCard card, String value, int color, String sub, double ring, String ringText, double[] spark) {
			this(card, value, color, sub, ring, ringText, spark, null);
		}

		public Tile from(Source s) { return new Tile(card, value, color, sub, ring, ringText, spark, s); }
	}

	/**
	 * The Account page header (PM1, 4.0.0-beta.17): the player's own character, as the inventory draws it,
	 * wearing what they wear now, with the account cards in a 2 x 2 grid beside it. Drawn only while the
	 * page is on screen; nothing is read or sent beyond the local player the game already has.
	 */
	record Avatar(List<Card> cards) implements Row {
		public int height() { return 2 * 38 + 8 + 8 + 18; }
	}

	/** The Home page grid: cards the player picked, in their order; drag to move, click to open (V9, 3.49.0). */
	record Home(List<Tile> tiles) implements Row {
		public int height() { return 64; }
	}

	/**
	 * One slot of the progression loadout panel (3.58.0). {@code itemId} is drawn from the item list
	 * (pets: the pet type); {@code state}: 0 have, 1 needs upgrades, 2 in storage, 3 missing, 4 not read yet.
	 */
	record LoadSlot(String key, String itemId, String name, int state, boolean selected) {}

	/** A chip on the item card: {@code state} 0 done, 1 missing, 2 partly there. */
	record Chip(String text, int state) {}

	/** The clicked slot's card: name, small pills, the guide's note, enchants and upgrades to apply, buttons. */
	record Detail(String itemId, String name, int nameColor, List<Chip> pills, String why, List<Chip> enchants, List<Chip> upgrades,
				  List<Button> buttons) {}

	/**
	 * The progression guide's loadout (3.58.0, Tige's request of 2026-12-02): armor and equipment as two upright
	 * columns of four, pets and tools under them, a summary, and the clicked item's card on the right.
	 */
	record Loadout(List<LoadSlot> armor, List<LoadSlot> equipment, List<LoadSlot> pets, List<LoadSlot> tools,
				   List<String[]> summary, Detail detail, java.util.function.Consumer<String> pick) implements Row {
		public int height() { return 240; }
	}

	/** Stage steps across the page (3.58.0). {@code states}: 0 finished, 1 the one you are on, 2 ahead. */
	record Stepper(List<String> names, int[] states, int selected, IntConsumer pick) implements Row {
		public int height() { return 34; }
	}

	/** A row of tabs across the page (3.78.0, the Settings tabs); {@code selected} is highlighted. */
	record Tabs(List<String> names, int selected, IntConsumer pick) implements Row {
		public int height() { return 24; }
	}

	record Gap() implements Row {
		public int height() { return 6; }
	}
}
