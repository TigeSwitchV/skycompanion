package dev.tige.coaltracker.economy;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.data.ItemForm;
import dev.tige.coaltracker.data.Material;

import java.util.function.Supplier;

/**
 * The one place that answers "what is a unit of this material worth".
 *
 * A material's value is the best-paying way to sell it under the chosen method: every Bazaar
 * form (after Bazaar tax) is compared with the NPC price, and the highest wins. NPC mode uses
 * NPC prices only. A method can be chosen per material; otherwise the general setting applies.
 * A material can also be limited to big items (Config.sellFromByMaterial, 2.12.0): then only that
 * item and bigger ones are compared and the NPC is skipped, because selling millions of raw items
 * to an NPC is not practical.
 */
public final class PriceManager {
	/** Bazaar prices older than this (or three refresh intervals, if longer) are flagged as stale. */
	public static final long STALE_MS = 90_000;

	/** How one unit of a material would best be sold right now. */
	public record Valuation(double perUnit, String source, PriceMode mode) {}

	public final BazaarPrices bazaar = new BazaarPrices();
	public Supplier<Config> config = Config::new;

	public void tick() {
		bazaar.tick(config.get().priceRefreshSeconds);
	}

	/** Seconds between refreshes outside tracked areas (2.20.0): prices keep coming for history and alerts, more slowly. */
	public static final int OFF_AREA_REFRESH_SECONDS = 300;

	/** Refresh interval in use: the setting while tracking, at least {@link #OFF_AREA_REFRESH_SECONDS} elsewhere. */
	public int refreshSeconds(boolean tracking) {
		int s = config.get().priceRefreshSeconds;
		return tracking ? s : Math.max(s, OFF_AREA_REFRESH_SECONDS);
	}

	public void tick(boolean tracking) {
		bazaar.tick(refreshSeconds(tracking));
	}

	/** The selling method used for this material: a hand-picked way first, then its own setting, else the general one. */
	public PriceMode modeFor(Material m) {
		Valuation fixed = fixed(m);
		if (fixed != null) return fixed.mode();
		Config cfg = config.get();
		PriceMode own = cfg.priceModeByMaterial == null ? null : cfg.priceModeByMaterial.get(m.key);
		return own != null ? own : cfg.priceMode;
	}

	/**
	 * NPC sell price per item id from Hypixel's public items list that the mod already downloads
	 * (M26, decision GV2), 0 when unknown. Set at client start; tests leave it empty.
	 */
	private volatile java.util.function.ToDoubleFunction<String> liveNpc = id -> 0;

	public void setLiveNpc(java.util.function.ToDoubleFunction<String> source) {
		liveNpc = source == null ? id -> 0 : source;
	}

	/**
	 * Best NPC coins per base unit: the items list's price for each form when it has one, else
	 * the bundled table (so Hypixel's NPC price changes, such as the gem raise of 2026-10-29, apply
	 * without a mod update). Forms the table never sells to an NPC (price 0, e.g. Hard Stone) stay unsold.
	 */
	public double npcPerUnit(Material m) {
		double best = 0;
		for (ItemForm f : m.forms) {
			if (f.npc() <= 0) continue;
			double live = 0;
			try { live = liveNpc.applyAsDouble(f.id()); } catch (RuntimeException ignored) {}
			best = Math.max(best, (live > 0 ? live : f.npc()) / f.units());
		}
		return best;
	}

	/** Coins per base unit under the material's selling method. */
	public double perUnit(Material m) {
		return chosen(m).perUnit();
	}

	/** Short name of where that price comes from ("NPC" or the item form sold on the Bazaar). */
	public String bestSource(Material m) {
		return chosen(m).source();
	}

	/** How this material is valued: the hand-picked way if it has a price, else the automatic choice. */
	public Valuation chosen(Material m) {
		Valuation fixed = fixed(m);
		return fixed != null ? fixed : automatic(m);
	}

	/** The automatic choice, ignoring any hand pick: best item under the material's method. */
	public Valuation automatic(Material m) {
		Config cfg = config.get();
		PriceMode own = cfg.priceModeByMaterial == null ? null : cfg.priceModeByMaterial.get(m.key);
		return value(m, own != null ? own : cfg.priceMode);
	}

	/** The way picked by hand for this material (3.56.0), as saved, or null for automatic. */
	public String fixedChoice(Material m) {
		Config cfg = config.get();
		return cfg.sellExactByMaterial == null ? null : cfg.sellExactByMaterial.get(m.key);
	}

	/** Saved form of a hand-picked way: "NPC", or method and item id. */
	public static String choiceKey(PriceMode mode, ItemForm f) {
		return mode == PriceMode.NPC || f == null ? "NPC" : mode.name() + ":" + f.id();
	}

	/**
	 * Value under the hand-picked way, or null when there is none or its item has no Bazaar price
	 * right now (then the automatic choice is used so coins are not lost). A hand pick may name a
	 * Flawed gem on purpose, so the Flawed skip does not apply here.
	 */
	public Valuation fixed(Material m) {
		String key = fixedChoice(m);
		if (key == null || key.isBlank()) return null;
		if (key.equals("NPC")) return new Valuation(npcPerUnit(m), "NPC", PriceMode.NPC);
		int colon = key.indexOf(':');
		if (colon < 0) return null;
		PriceMode mode;
		try { mode = PriceMode.valueOf(key.substring(0, colon)); } catch (IllegalArgumentException e) { return null; }
		ItemForm f = m.priceForm(key.substring(colon + 1));
		if (f == null) return null;
		BazaarPrices.Quote q = bazaar.quote(f.id());
		if (q == null) return null;
		double keep = 1 - Math.max(0, Math.min(100, config.get().bazaarTaxPercent)) / 100.0;
		return new Valuation((mode == PriceMode.SELL_OFFER ? q.buy() : q.sell()) * keep / f.units(), f.name(), mode);
	}

	/** True for an item left out of automatic Bazaar choices: Rough and Flawed gemstones while that setting is on (3.56.0, Rough 3.59.0). */
	public boolean skipped(ItemForm f) {
		return config.get().skipFlawedGems && isFlawedGem(f.id());
	}

	/** Rough and Flawed gemstones (Rough added in 3.59.0 at Tige's request, 2026-12-02). */
	public static boolean isFlawedGem(String id) {
		return id != null && (id.startsWith("FLAWED_") || id.startsWith("ROUGH_")) && id.endsWith("_GEM");
	}

	/**
	 * The smallest item this material must be sold as on the Bazaar, or null if any item (and the
	 * NPC) may be used. Unknown item ids in the setting are ignored.
	 */
	public ItemForm sellFrom(Material m) {
		Config cfg = config.get();
		String id = cfg.sellFromByMaterial == null ? null : cfg.sellFromByMaterial.get(m.key);
		return id == null ? null : m.priceForm(id);
	}

	/** Value of one base unit under a given method. */
	public Valuation value(Material m, PriceMode mode) {
		if (mode != PriceMode.NPC) {
			ItemForm from = sellFrom(m);
			if (from != null) {
				// Only that item and bigger ones count, and never the NPC. If none of them has a
				// Bazaar price right now, fall through to the normal choice so coins are not lost.
				Valuation v = bazaarBest(m, mode, from.units(), 0, null);
				if (v.source() != null) return v;
			}
		}
		double npc = npcPerUnit(m);
		if (mode == PriceMode.NPC) return new Valuation(npc, "NPC", mode);
		return bazaarBest(m, mode, 0, npc, "NPC");
	}

	/** Best Bazaar price per base unit among items of at least minUnits, starting from a floor. */
	private Valuation bazaarBest(Material m, PriceMode mode, long minUnits, double floor, String floorSource) {
		double keep = 1 - Math.max(0, Math.min(100, config.get().bazaarTaxPercent)) / 100.0;
		double best = floor;
		String source = floorSource;
		for (ItemForm f : m.priceForms) {
			if (f.units() < minUnits || skipped(f)) continue;
			BazaarPrices.Quote q = bazaar.quote(f.id());
			if (q == null) continue;
			double v = (mode == PriceMode.SELL_OFFER ? q.buy() : q.sell()) * keep / f.units();
			if (source == null || v > best) {
				best = v;
				source = f.name();
			}
		}
		return new Valuation(best, source, mode);
	}

	/** The method that pays most for this material right now (Bazaar methods only when it has a minimum item). */
	public Valuation bestOfAll(Material m) {
		Valuation best = sellFrom(m) != null ? null : value(m, PriceMode.NPC);
		for (PriceMode mode : new PriceMode[]{PriceMode.INSTASELL, PriceMode.SELL_OFFER}) {
			Valuation v = value(m, mode);
			if (best == null || v.perUnit() > best.perUnit()) best = v;
		}
		return best;
	}

	/** True if no form of this material has a Bazaar price at the moment. */
	public boolean missingFromBazaar(Material m) {
		for (ItemForm f : m.priceForms) if (bazaar.quote(f.id()) != null) return false;
		return true;
	}

	/** Empty when Bazaar prices are fresh; otherwise a short warning for the HUD. */
	public String warning() {
		long staleAfter = Math.max(STALE_MS, 3000L * config.get().priceRefreshSeconds);
		return warning(bazaar.fetchedAt(), System.currentTimeMillis(), staleAfter);
	}

	public static String warning(long lastSuccessAt, long now) {
		return warning(lastSuccessAt, now, STALE_MS);
	}

	public static String warning(long lastSuccessAt, long now, long staleAfter) {
		if (lastSuccessAt == 0) return "not loaded, using NPC";
		long age = now - lastSuccessAt;
		if (age <= staleAfter) return "";
		long s = age / 1000;
		return "stale, " + (s >= 86_400 ? (s / 86_400) + "d" : s >= 3600 ? (s / 3600) + "h" : s >= 60 ? (s / 60) + "m" : s + "s") + " old";
	}
}
