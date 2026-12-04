package dev.tige.coaltracker.sacks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Coin value of a sack reading at today's prices (3.3.0). Pure; prices come in through {@link Pricer}. */
public final class SackValue {
	private SackValue() {}

	/** Coins per item and where that price comes from ("Bazaar", "NPC", or a material's sell form). */
	public record Price(double each, String source) {}

	public interface Pricer {
		/** The price of one item with this id, or null when nothing prices it. */
		Price price(String id);
	}

	public record Line(String id, long amount, double coins, String source) {}

	/** {@code lines}: priced items, most valuable first. {@code unpriced}: ids with no price (amount kept). */
	public record Result(double total, List<Line> lines, List<Line> unpriced) {
		public long items() {
			long n = 0;
			for (Line l : lines) n += l.amount();
			for (Line l : unpriced) n += l.amount();
			return n;
		}
	}

	public static Result of(Map<String, Long> items, Pricer pricer) {
		List<Line> lines = new ArrayList<>(), unpriced = new ArrayList<>();
		double total = 0;
		for (Map.Entry<String, Long> e : items.entrySet()) {
			long n = e.getValue();
			if (n <= 0) continue;
			Price p = pricer.price(e.getKey());
			if (p == null || !(p.each() > 0)) {
				unpriced.add(new Line(e.getKey(), n, 0, null));
				continue;
			}
			double c = p.each() * n;
			total += c;
			lines.add(new Line(e.getKey(), n, c, p.source()));
		}
		lines.sort(Comparator.comparingDouble(Line::coins).reversed());
		unpriced.sort(Comparator.comparingLong(Line::amount).reversed());
		return new Result(total, lines, unpriced);
	}

	/**
	 * Price rule for items that are not tracked materials: the Bazaar price for the chosen method
	 * (after tax) or the NPC price, whichever is higher; NPC method uses the NPC price only.
	 * {@code bazaar} is 0 when the item has no Bazaar price.
	 */
	public static Price pick(double bazaarAfterTax, double npc, boolean npcOnly) {
		if (npcOnly) return npc > 0 ? new Price(npc, "NPC") : null;
		if (bazaarAfterTax <= 0 && npc <= 0) return null;
		return bazaarAfterTax >= npc ? new Price(bazaarAfterTax, "Bazaar") : new Price(npc, "NPC");
	}
}
