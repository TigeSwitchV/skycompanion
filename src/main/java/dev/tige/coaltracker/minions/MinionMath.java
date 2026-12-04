package dev.tige.coaltracker.minions;

import java.util.Map;

/**
 * Rates and value of one minion (3.28.0, idea E12). Pure. Tige's price rule: what sits in storage is
 * worth the normal sell price (Bazaar mostly); once the storage is full only a hopper earns, at its
 * share of the NPC price.
 */
public final class MinionMath {
	private MinionMath() {}

	public interface Pricer { double price(String id); }

	/** Per second: coins at the sell price, items into storage, and hopper coins once full. */
	public record Rate(double coins, double items, double hopperCoins, boolean measured) {
		public double perDay() { return coins * 86_400; }
		public double hopperPerDay() { return hopperCoins * 86_400; }
	}

	/** Diamond Spreading: one extra Diamond for every ten items made. */
	public static final double SPREADING = 0.1;

	/** Seconds between actions: the menu's own number if it showed one, else the wiki's for this tier. */
	public static double tba(MinionText.Reading r, MinionCatalog.Entry e) {
		if (r.loreTba() > 0) return r.loreTba();
		return e == null ? 0 : e.tba(r.tier());
	}

	/** Items the storage holds: unlocked slots x 64 when read, else the wiki's number for this tier. */
	public static long capacity(MinionText.Reading r, MinionCatalog.Entry e) {
		if (r.slots() > 0) return r.slots() * 64L;
		if (r.loreStorage() > 0) return r.loreStorage();
		return e == null ? 0 : e.storage(r.tier());
	}

	/** Estimate from tier, fuel and upgrades and the wiki's drops, or null when the minion is not in the catalog. */
	public static Rate estimate(MinionText.Reading r, MinionCatalog.Entry e, Pricer sell, Pricer npc) {
		double tba = tba(r, e);
		if (e == null || tba <= 0 || e.drops().isEmpty()) return null;
		double harvests = (1 + r.speedPercent() / 100.0) / (2 * tba);
		double coins = 0, items = 0, hop = 0;
		double share = r.hopper() == null ? 0 : r.hopper().sellShare();
		for (MinionCatalog.Drop d : e.drops()) {
			double n = d.avg() * harvests;
			items += n;
			coins += n * sell.price(d.id());
			hop += n * npc.price(d.id()) * share;
		}
		if (r.spreads()) {
			double dia = items * SPREADING;
			items += dia;
			coins += dia * sell.price("DIAMOND");
			hop += dia * npc.price("DIAMOND") * share;
		}
		return new Rate(coins, items, hop, false);
	}

	/** Measured from gains between visits, at today's prices, or null without samples. */
	public static Rate measured(MinionBook.Minion m, Pricer sell, Pricer npc) {
		long ms = m.sampleMs();
		if (ms <= 0) return null;
		double secs = ms / 1000.0, coins = 0, items = 0, npcValue = 0;
		for (MinionBook.Sample s : m.samples) {
			for (Map.Entry<String, Long> e : s.delta().entrySet()) {
				coins += e.getValue() * sell.price(e.getKey());
				npcValue += e.getValue() * npc.price(e.getKey());
				items += e.getValue();
			}
		}
		double share = m.last == null || m.last.hopper() == null ? 0 : m.last.hopper().sellShare();
		return new Rate(Math.max(0, coins) / secs, Math.max(0, items) / secs, Math.max(0, npcValue) * share / secs, true);
	}

	public static double value(Map<String, Long> items, Pricer sell) {
		double v = 0;
		for (Map.Entry<String, Long> e : items.entrySet()) v += e.getValue() * sell.price(e.getKey());
		return v;
	}

	/**
	 * Where the minion is probably at now. {@code fillsAt}: when the storage fills (0 = unknown, or it
	 * compacts); {@code worth}: storage value plus held hopper coins, grown at {@code rate} since the
	 * reading: sell price until full, then hopper coins only.
	 */
	public record Now(double worth, double storedNow, long fillsAt, boolean full) {}

	public static Now now(MinionText.Reading r, long readAt, long capacity, Rate rate, Pricer sell, long now) {
		double stored = value(r.items(), sell);
		double held = r.hopper() == null ? 0 : r.hopper().heldCoins();
		if (rate == null) return new Now(stored + held, stored, 0, r.full());
		double secs = Math.max(0, (now - readAt) / 1000.0);
		long fillsAt = 0;
		double fillSecs = Double.POSITIVE_INFINITY;
		if (r.full()) fillSecs = 0;
		else if (!r.compacts() && rate.items() > 0 && capacity > 0) fillSecs = Math.max(0, (capacity - r.count()) / rate.items());
		if (Double.isFinite(fillSecs)) fillsAt = readAt + (long) (fillSecs * 1000);
		double filling = Math.min(secs, fillSecs);
		double after = Math.max(0, secs - fillSecs);
		double grown = stored + rate.coins() * filling;
		return new Now(grown + held + rate.hopperCoins() * after, grown, fillsAt, secs >= fillSecs);
	}
}
