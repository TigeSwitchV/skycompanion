package dev.tige.coaltracker.afford;

import dev.tige.coaltracker.core.LocationService;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.economy.BazaarPrices;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.upgrade.Upgrades;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Hours to afford (idea E10, mod 3.41.0): the wishlist, the purse read from the sidebar, and the
 * item list tooltip line. Everything is read only: the purse comes from the sidebar the game
 * already shows, prices from the Bazaar and Auction House data the mod already loads.
 */
public final class Afford {
	private Afford() {}

	private static final int READ_EVERY_TICKS = 40;
	private static final long SAVE_EVERY_MS = 60_000;
	private static int timer = 0;
	private static long savedAt = 0;
	private static boolean dirty = false;
	/** Shown on the page after "Make coin goal" until the dashboard is reopened. */
	public static String lastGoalNote = null;

	/** Last purse seen, per profile. */
	public static class Purse {
		public double coins;
		public long at;

		public Purse() {}

		public Purse(double coins, long at) {
			this.coins = coins;
			this.at = at;
		}
	}

	public static void tick(Minecraft mc, boolean onSkyblock) {
		if (!onSkyblock || mc.player == null || ++timer < READ_EVERY_TICKS) return;
		timer = 0;
		Double coins = AffordMath.purse(LocationService.sidebarLines(mc));
		if (coins == null) return;
		dev.tige.coaltracker.health.Health.hit("sidebar.purse");
		long now = System.currentTimeMillis();
		Purse old = Mod.cfg.affordPurse.get(profileKey());
		if (old == null || old.coins != coins) dirty = true;
		Mod.cfg.affordPurse.put(profileKey(), new Purse(coins, now));
		if (dirty && now - savedAt >= SAVE_EVERY_MS) {
			savedAt = now;
			dirty = false;
			Mod.cfg.save();
		}
	}

	private static String profileKey() {
		String p = Mod.PROFILE.currentId();
		return p == null ? "" : p;
	}

	/** The current profile's purse as last seen, or null. */
	public static Purse purse() {
		return Mod.cfg.affordPurse.get(profileKey());
	}

	public static Double purseCoins() {
		Purse p = purse();
		return p == null ? null : p.coins;
	}

	/** What buying it costs: Bazaar instant-buy, else Auction House lowest BIN; NaN when unknown. */
	public static double price(String id) {
		if (id == null) return Double.NaN;
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
		if (q != null && q.buy() > 0) return q.buy();
		Double bin = Upgrades.AUCTIONS.lowestBin(id);
		return bin != null && bin > 0 ? bin : Double.NaN;
	}

	/** Where {@link #price} came from: "Bazaar", "AH" or "" (unknown). */
	public static String priceSource(String id) {
		if (id == null) return "";
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
		if (q != null && q.buy() > 0) return "Bazaar";
		Double bin = Upgrades.AUCTIONS.lowestBin(id);
		return bin != null && bin > 0 ? "AH" : "";
	}

	/** An entry's cost: typed amount, live price, or the last price seen. Updates the saved price. */
	public static double cost(AffordItem e) {
		if (e.isAmount()) return e.coins;
		double p = price(e.id);
		if (!Double.isNaN(p)) {
			e.coins = p;
			return p;
		}
		return e.coins > 0 ? e.coins : Double.NaN;
	}

	/** Every skill's rate, fastest first; asks for the saved sessions to be (re)read in the background. */
	public static List<AffordMath.Rate> rates() {
		if (Mod.sessionSink instanceof SessionStorage st) Mod.COMPARE.reload(st.dir(), false);
		return AffordMath.rates(dev.tige.coaltracker.analytics.OddSessions.countedLite(Mod.COMPARE.sessions()));
	}

	public static AffordItem find(String id) {
		if (id == null) return null;
		for (AffordItem e : Mod.cfg.affordList) if (id.equals(e.id)) return e;
		return null;
	}

	/** Adds an item, or removes it when it is already on the list. Returns true when added. */
	public static boolean toggle(String id, String name) {
		AffordItem old = find(id);
		if (old != null) {
			Mod.cfg.affordList.remove(old);
			Mod.cfg.save();
			return false;
		}
		double p = price(id);
		Mod.cfg.affordList.add(new AffordItem(id, name, Double.isNaN(p) ? 0 : p, System.currentTimeMillis()));
		Mod.cfg.save();
		return true;
	}

	public static void addAmount(double coins) {
		Mod.cfg.affordList.add(new AffordItem(null, TextUtil.fmt(coins) + " coins", coins, System.currentTimeMillis()));
		Mod.cfg.save();
	}

	/**
	 * Turns an entry into a lifetime coin goal for what is still needed (on top of lifetime coins so far),
	 * pinned to the HUD. Returns the goal, or null when nothing is needed or the cost is unknown.
	 */
	public static Goal makeGoal(AffordItem e) {
		double c = cost(e);
		if (Double.isNaN(c)) return null;
		double need = AffordMath.needed(c, purseCoins());
		if (need <= 0) return null;
		Goal g = new Goal(Goal.COINS, Math.ceil(Mod.lifetimeView().coins + need), true);
		g.note = TextUtil.strip(e.name);
		for (Goal o : Mod.cfg.goals) o.pinned = false;
		g.pinned = true;
		Mod.cfg.goals.add(g);
		Mod.cfg.save();
		return g;
	}

	/** Item list tooltip line(s), or none when the switch is off or the price is unknown. */
	public static List<String> tooltip(String id) {
		List<String> out = new ArrayList<>();
		if (!Mod.cfg.affordTooltip) return out;
		double p = price(id);
		if (Double.isNaN(p)) return out;
		double need = AffordMath.needed(p, purseCoins());
		if (need <= 0) {
			out.add("§7Afford: §aalready in your purse");
		} else {
			List<AffordMath.Rate> rates = rates();
			if (rates.isEmpty()) out.add("§7Afford: §8no saved sessions of 15 min+ yet");
			else {
				StringBuilder s = new StringBuilder("§7Afford: ");
				for (int i = 0; i < Math.min(3, rates.size()); i++) {
					AffordMath.Rate r = rates.get(i);
					if (i > 0) s.append(" §8· ");
					s.append(i == 0 ? "§e" : "§f").append(AffordMath.hoursText(AffordMath.hours(need, r.perHour()))).append(" §7").append(r.activity().label);
				}
				out.add(s.toString());
			}
		}
		out.add("§8A: " + (find(id) != null ? "remove from" : "add to") + " Hours to Afford");
		return out;
	}

	/** Chat answer for {@code /skycompanion afford <amount>}. */
	public static List<String> answer(double coins) {
		List<String> out = new ArrayList<>();
		Double purse = purseCoins();
		double need = AffordMath.needed(coins, purse);
		out.add("§fHours to afford §6" + TextUtil.fmt(coins) + "§f" + (purse == null ? "" : " §7(purse " + TextUtil.fmt(purse) + ", still need §6" + TextUtil.fmt(need) + "§7)") + ":");
		if (need <= 0) {
			out.add("§a  Already in your purse.");
			return out;
		}
		List<AffordMath.Rate> rates = rates();
		if (rates.isEmpty()) out.add("§7  No saved sessions of 15 min or more yet.");
		for (AffordMath.Rate r : rates)
			out.add("§7  " + r.activity().label + ": §e" + AffordMath.hoursText(AffordMath.hours(need, r.perHour())) + " §8(" + TextUtil.fmt(r.perHour()) + "/h)");
		return out;
	}

	/** Chat lines for bare {@code /skycompanion afford}: each wishlist entry and its fastest skill. */
	public static List<String> listLines() {
		List<String> out = new ArrayList<>();
		if (Mod.cfg.affordList.isEmpty()) {
			out.add("§7Your Hours to Afford list is empty. Hover an item in the item list and press A, or use /skycompanion afford <amount>.");
			return out;
		}
		Double purse = purseCoins();
		List<AffordMath.Rate> rates = rates();
		out.add("§fHours to afford" + (purse == null ? "" : " §7(purse " + TextUtil.fmt(purse) + ")") + ":");
		for (AffordItem e : Mod.cfg.affordList) {
			double c = cost(e);
			if (Double.isNaN(c)) {
				out.add("§7  " + e.name + "§7: §8no price yet");
				continue;
			}
			double need = AffordMath.needed(c, purse);
			String when = need <= 0 ? "§aalready in your purse" : rates.isEmpty() ? "§8no rate yet"
					: "§e" + AffordMath.hoursText(AffordMath.hours(need, rates.get(0).perHour())) + " §7" + rates.get(0).activity().label;
			out.add("§7  " + e.name + " §6" + TextUtil.fmt(c) + "§7: " + when);
		}
		return out;
	}

	static boolean pendingSave() {
		return dirty;
	}
}
