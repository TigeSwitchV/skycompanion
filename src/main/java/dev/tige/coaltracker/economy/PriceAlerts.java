package dev.tige.coaltracker.economy;

import dev.tige.coaltracker.data.ItemForm;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Checks the player's price alerts against each new price read (2.20.0; any item since 3.52.0, E16).
 * Read-only: it only looks at prices the mod already downloads (public Bazaar and Auction House
 * endpoints) and shows a notice on the player's own screen. Never buys, sells or opens anything.
 *
 * An alert fires once when its condition becomes true (also on the first read after the game
 * starts, if it is already true) and is ready again after the price goes back across the line.
 */
public final class PriceAlerts {
	private final Map<String, Boolean> wasMet = new HashMap<>();
	private long lastFetch = 0, lastAhFetch = 0;

	/** The price an alert watches, or -1 if there is none. */
	public static double priceOf(PriceAlert a, BazaarPrices bazaar, Function<String, Double> lowestBin) {
		if (a.ah) {
			Double bin = lowestBin == null ? null : lowestBin.apply(a.item);
			return bin != null && bin > 0 ? bin : -1;
		}
		BazaarPrices.Quote q = bazaar.quote(a.item);
		if (q == null) return -1;
		double p = a.offer ? q.buy() : q.sell();
		return p > 0 ? p : -1;
	}

	/** Bazaar only (AH alerts give -1). */
	public static double priceOf(PriceAlert a, BazaarPrices bazaar) {
		return priceOf(a, bazaar, (Function<String, Double>) null);
	}

	public static double priceOf(PriceAlert a, BazaarPrices bazaar, AuctionPrices auctions) {
		return priceOf(a, bazaar, auctions == null ? null : (Function<String, Double>) auctions::lowestBin);
	}

	public static boolean met(PriceAlert a, double price) {
		return price >= 0 && (a.above ? price >= a.price : price <= a.price);
	}

	public static boolean anyAh(List<PriceAlert> alerts) {
		if (alerts == null) return false;
		for (PriceAlert a : alerts) if (a.ah) return true;
		return false;
	}

	/** Bazaar alerts only. */
	public List<String> check(List<PriceAlert> alerts, BazaarPrices bazaar) {
		return check(alerts, bazaar, null);
	}

	/**
	 * Notice lines for alerts that just became true. Bazaar alerts are looked at after a new Bazaar
	 * fetch, Auction House alerts after a new AH read; nothing happens in between.
	 */
	public List<String> check(List<PriceAlert> alerts, BazaarPrices bazaar, AuctionPrices auctions) {
		List<String> out = new ArrayList<>();
		if (alerts == null) return out;
		long fetched = bazaar.fetchedAt();
		boolean newBazaar = fetched != 0 && fetched != lastFetch;
		long ahAt = auctions == null ? 0 : auctions.fetchedAt();
		boolean newAh = ahAt != 0 && ahAt != lastAhFetch;
		if (!newBazaar && !newAh) return out;
		if (newBazaar) lastFetch = fetched;
		if (newAh) lastAhFetch = ahAt;
		for (PriceAlert a : alerts) {
			if (a.ah ? !newAh : !newBazaar) continue;
			double p = priceOf(a, bazaar, auctions);
			if (p < 0) continue;
			boolean now = met(a, p);
			Boolean before = wasMet.put(a.key(), now);
			if (now && !Boolean.TRUE.equals(before)) out.add(message(a, p));
		}
		return out;
	}

	static String message(PriceAlert a, double price) {
		return "§ePrice alert: §f" + name(a) + " " + market(a) + " is §e" + coins(price)
				+ "§f, " + (a.above ? "above" : "below") + " your " + coins(a.price) + ".";
	}

	/** "instasell", "sell offer" or "lowest BIN". */
	public static String market(PriceAlert a) {
		return a.ah ? "lowest BIN" : a.offer ? "sell offer" : "instasell";
	}

	/** Short description of an alert for lists. */
	public static String describe(PriceAlert a) {
		return name(a) + " " + market(a) + (a.above ? " ≥ " : " ≤ ") + coins(a.price);
	}

	/** Coins with enough precision for Bazaar prices of a few hundred coins. */
	public static String coins(double v) {
		if (v >= 1e9) return String.format(Locale.ROOT, "%.2fB", v / 1e9);
		if (v >= 1e6) return String.format(Locale.ROOT, "%.2fM", v / 1e6);
		if (v >= 1e4) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
		return v == Math.rint(v) ? String.format(Locale.ROOT, "%.0f", v) : String.format(Locale.ROOT, "%.1f", v);
	}

	/** The name saved with the alert, else a tracked form's name, else the id made readable. */
	public static String name(PriceAlert a) {
		if (a.name != null && !a.name.isBlank()) return a.name;
		return name(a.item);
	}

	/** Display name of a Bazaar item the mod knows, else the id made readable ("ENCHANTED_DIAMOND" -> "Enchanted Diamond"). */
	public static String name(String id) {
		ItemForm f = form(id);
		return f != null ? f.name() : readable(id);
	}

	static String readable(String id) {
		if (id == null || id.isEmpty()) return "?";
		StringBuilder b = new StringBuilder();
		for (String w : id.toLowerCase(Locale.ROOT).split("[_:]")) {
			if (w.isEmpty()) continue;
			if (b.length() > 0) b.append(' ');
			b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return b.toString();
	}

	static ItemForm form(String id) {
		for (Material m : MaterialRegistry.ALL) for (ItemForm f : m.priceForms) if (f.id().equals(id)) return f;
		return null;
	}

	/** Bazaar id of a tracked material form for a typed name or id ("enchanted coal", "SIL_EX", "silex"), or null. */
	public static String resolve(String typed) {
		String t = typed.trim();
		String squash = squash(t);
		for (Material m : MaterialRegistry.ALL) {
			for (ItemForm f : m.priceForms) {
				if (f.name().equalsIgnoreCase(t) || f.id().equalsIgnoreCase(t.replace(' ', '_'))
						|| squash(f.name()).equals(squash) || squash(f.id()).equals(squash)) return f.id();
				for (String alias : f.aliases()) if (alias.equalsIgnoreCase(t)) return f.id();
			}
		}
		return null;
	}

	/**
	 * Any item (3.52.0): a tracked form first, then an exact item id, then an exact item-list name,
	 * then the only name that starts with what was typed. {@code names} maps price id to plain name.
	 * Returns null when nothing or more than one item matches.
	 */
	public static String resolveAny(String typed, Map<String, String> names) {
		String own = resolve(typed);
		if (own != null) return own;
		String t = typed.trim();
		if (t.isEmpty() || names == null) return null;
		String asId = t.toUpperCase(Locale.ROOT).replace(' ', '_');
		if (names.containsKey(asId)) return asId;
		String sq = squash(t);
		String prefix = null;
		int prefixCount = 0;
		for (Map.Entry<String, String> e : names.entrySet()) {
			String n = squash(e.getValue());
			if (n.equals(sq)) return e.getKey();
			if (n.startsWith(sq)) {
				prefix = e.getKey();
				prefixCount++;
			}
		}
		return prefixCount == 1 ? prefix : null;
	}

	/** Lower case with spaces, dashes, underscores and apostrophes removed. */
	static String squash(String s) {
		return s.toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "").replace("-", "").replace("'", "");
	}

	/**
	 * Default alert from the item list key (3.52.0): a price at or above now means "tell me when it
	 * rises to it" (watching instasell, for selling); lower means "when it drops to it" (watching the
	 * sell offer price, what you pay to buy). {@code onBazaar} false makes an Auction House alert.
	 */
	public static PriceAlert fromTarget(String id, String name, boolean onBazaar, double now, double target) {
		boolean above = now <= 0 || target >= now;
		return new PriceAlert(id, name, !onBazaar, above, target, onBazaar && !above);
	}
}
