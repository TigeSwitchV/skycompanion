package dev.tige.coaltracker.diana;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.ItemForm;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.debug.DebugCapture;

/**
 * Game-side glue for the Diana tracker (3.50.0): config, prices and the session's coins. Read only;
 * nothing is sent and nothing points at burrows.
 */
public final class Diana {
	private Diana() {}

	private static boolean auctionsAsked = false;

	/** Wires the tracker to the config, prices and session tracker. Call once at start-up. */
	public static void init() {
		DianaTracker t = Mod.DIANA;
		t.endMinutes = () -> Mod.cfg.dianaEndMinutes;
		t.priceOf = name -> dev.tige.coaltracker.slayer.Slayer.price(name);
		t.countedElsewhere = Diana::isTrackedItem;
		t.shardPriceOf = Diana::shardPrice;
		t.onCoins = v -> {
			if (Mod.sessions != null && Mod.sessions.activity() == Activity.DIANA) Mod.TRACKER.addOtherCoins(v);
		};
		t.load(Mod.cfg.dianaSince);
	}

	/** A shard by name: its Bazaar id (SHARD_X) first, then the item repo's name lookup (3.70.0). */
	static double shardPrice(String name) {
		double v = dev.tige.coaltracker.economy.ItemPricer.each(DianaText.shardId(name));
		return v > 0 ? v : dev.tige.coaltracker.slayer.Slayer.price(name + " Shard");
	}

	/** A Diana line was used: log it and remember the "mobs since" counters across restarts. */
	public static void onLine(String line) {
		DebugCapture.log("diana", line);
		java.util.Map<String, Long> s = Mod.DIANA.saved();
		if (!s.equals(Mod.cfg.dianaSince)) {
			Mod.cfg.dianaSince = new java.util.LinkedHashMap<>(s);
			Mod.cfg.save();
		}
	}

	/** A Diana session began: get Auction House prices if they are old, so AH-only drops get a value. */
	public static void onSessionStart() {
		if (!auctionsAsked && !dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fresh(System.currentTimeMillis())) {
			auctionsAsked = true;
			dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.refresh(ok -> auctionsAsked = false);
		}
	}

	/** True for an item the sack / inventory reader counts in Diana sessions (its chat line is not valued again). */
	public static boolean isTrackedItem(String name) {
		for (Material m : MaterialRegistry.ALL) {
			if (!m.countsIn(Activity.DIANA)) continue;
			for (ItemForm f : m.forms) if (f.name().equalsIgnoreCase(name)) return true;
		}
		return false;
	}
}
