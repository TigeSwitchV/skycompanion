package dev.tige.coaltracker.chests;

import dev.tige.coaltracker.sacks.SackValue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Coin value of chest items (3.5.0). Pure. Items the main tracker already counts (gemstones and other
 * tracked mining materials that go to your sacks) are valued but flagged, so they are never added twice.
 */
public final class ChestValue {
	private ChestValue() {}

	/** {@code id} null when the name is unknown; {@code source} null when unpriced. */
	public record Line(String name, String id, long amount, double coins, String source, boolean inTracker) {}

	/** {@code extra}: coins not already in the tracker (the "Chest loot" income); {@code inTracker}: coins already counted. */
	public record Result(double extra, double inTracker, List<Line> lines) {
		public double total() { return extra + inTracker; }
	}

	public static Result of(Map<String, Long> items, Function<String, String> idFor, SackValue.Pricer pricer, Predicate<String> trackedId) {
		List<Line> lines = new ArrayList<>();
		double extra = 0, tracked = 0;
		for (Map.Entry<String, Long> e : items.entrySet()) {
			String id = idFor.apply(e.getKey());
			SackValue.Price p = id == null ? null : pricer.price(id);
			boolean in = id != null && trackedId.test(id);
			double c = p == null || !(p.each() > 0) ? 0 : p.each() * e.getValue();
			if (in) tracked += c;
			else extra += c;
			lines.add(new Line(e.getKey(), id, e.getValue(), c, p == null ? null : p.source(), in));
		}
		lines.sort(Comparator.comparingDouble(Line::coins).reversed().thenComparing(Line::name));
		return new Result(extra, tracked, lines);
	}
}
