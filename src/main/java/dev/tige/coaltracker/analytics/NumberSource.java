package dev.tige.coaltracker.analytics;

import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.List;

/**
 * "Where does this number come from?" (idea AC2, 4.0.0-beta.12): the tooltip lines shown while the player
 * holds Shift over a coin, rate, average or ETA on the dashboard. Pure text building from data the page
 * already has; it never calculates a number of its own, so the tooltip can only explain, not disagree.
 * Lines carry legacy colour codes and stay short, because Minecraft tooltips do not wrap.
 */
public final class NumberSource {
	private NumberSource() {}

	/** Items listed with their own price, the biggest earners first (Tige's pick, AC2). */
	public static final int TOP_ITEMS = 5;
	/** Visible characters per tooltip line before it wraps. */
	static final int WIDTH = 52;

	/** Today's price of one unit and how it was picked; the dashboard passes {@code Mod.PRICES::chosen}. */
	public interface Prices {
		PriceManager.Valuation now(Material m);
	}

	/** Header line of every tooltip. */
	public static final String HEAD = "§fWhere this number comes from";

	/**
	 * A coin total or coin rate built from one {@link Stats}: what is counted, how items were priced, today's
	 * price of the top items, units by where they were seen, and anything left out.
	 *
	 * @param scope      what the page counts, in words (the page's own scope line)
	 * @param perHour    true when the number is per hour of active time
	 * @param prices     today's price per material, or null where prices are not loaded
	 * @param pricesAt   when Bazaar prices last loaded (0: never)
	 * @param unresolved stash items seen but not counted yet (rule 3), 0 when none or unknown
	 */
	public static List<String> coins(Stats st, String scope, boolean perHour, Prices prices, long pricesAt, long unresolved, long now) {
		List<String> out = new ArrayList<>();
		out.add(HEAD);
		if (scope != null && !scope.isBlank()) wrap(out, "§7", scope);
		if (perHour) wrap(out, "§7", "Per hour = coins ÷ active time (§f" + TextUtil.time(st.activeMs) + "§7). Idle time is not counted.");
		wrap(out, "§7", "Each item is valued at its price when you picked it up. Saved sessions are never revalued at today's prices.");
		out.add(priceAge(pricesAt, now));
		long items = 0;
		long[] by = new long[Events.Source.values().length];
		for (Material m : MaterialRegistry.ALL) {
			items += st.units[m.index];
			for (int s = 0; s < by.length; s++) by[s] += st.bySource[m.index][s];
		}
		out.add("§7Items counted: §f" + TextUtil.fmt(items) + sourceSplit(by));
		if (unresolved > 0) out.add("§eUnresolved: " + TextUtil.fmt(unresolved) + " stash items, not counted yet");
		List<Material> top = top(st);
		if (!top.isEmpty()) {
			out.add("§7Top items: §fcoins§7, earned each" + (prices == null ? "" : " → today each"));
			for (Material m : top) out.add(itemLine(st, m, prices));
		}
		if (!st.other.isEmpty()) {
			double[] t = st.otherTotals();
			out.add("§7Other drops (" + st.other.size() + "): §6" + TextUtil.fmt(t[1]) + "§7, priced by item name");
		}
		if (st.expenses > 0) out.add("§7Expenses you entered: §c" + TextUtil.fmt(st.expenses) + "§7 (profit only)");
		return out;
	}

	/** One top-item line: "  Coal 1.2M · 2.31 → 2.40 (Instasell, Enchanted Coal)". */
	static String itemLine(Stats st, Material m, Prices prices) {
		long n = st.units[m.index];
		double c = st.coinsByMaterial[m.index];
		String line = " " + m.color + m.label + " §6" + TextUtil.fmt(c) + "§7 · " + each(n > 0 ? c / n : 0);
		if (prices == null) return line;
		PriceManager.Valuation v = prices.now(m);
		if (v == null) return line;
		return line + " → " + each(v.perUnit()) + " (" + rule(v) + ")";
	}

	/** The selling method and item of a price: "Instasell, Enchanted Coal", or "NPC". */
	public static String rule(PriceManager.Valuation v) {
		if (v == null) return "no price";
		String mode = modeName(v.mode());
		if (v.source() == null || v.source().equals("NPC") || v.mode() == PriceMode.NPC) return v.source() == null ? mode : "NPC";
		return mode + ", " + v.source();
	}

	static String modeName(PriceMode mode) {
		return mode == null ? "?" : switch (mode) {
			case INSTASELL -> "Instasell";
			case SELL_OFFER -> "Sell offer";
			case NPC -> "NPC";
		};
	}

	/** The Home "coins today" card: a sum of sessions, each at its own prices. */
	public static List<String> today(long pricesAt, long now) {
		List<String> out = new ArrayList<>();
		out.add(HEAD);
		wrap(out, "§7", "Every session of every skill started since local midnight, plus the one running now.");
		wrap(out, "§7", "Each item is valued at its price when you picked it up. Saved sessions are never revalued at today's prices.");
		out.add(priceAge(pricesAt, now));
		wrap(out, "§7", "The Profit Tracker under All skills shows the same day split by skill and item.");
		return out;
	}

	/** One material's price today: the rule in use, whether it was picked by hand, and the data's age. */
	public static List<String> price(Material m, PriceManager.Valuation v, boolean byHand, long pricesAt, long now) {
		List<String> out = new ArrayList<>();
		out.add(HEAD);
		out.add("§7" + m.color + m.label + "§7 now: §f" + each(v == null ? 0 : v.perUnit()) + "§7 each, " + rule(v));
		out.add("§7" + (byHand ? "Picked by hand in \"sells as\" below" : "Automatic: the best item under your selling method"));
		out.add(priceAge(pricesAt, now));
		wrap(out, "§7", "Bazaar prices are per base item after your Bazaar tax setting. Only new pickups use today's price.");
		return out;
	}

	/** How old today's Bazaar prices are. */
	public static String priceAge(long pricesAt, long now) {
		if (pricesAt <= 0) return "§cBazaar prices not loaded yet: NPC prices used";
		long age = Math.max(0, now - pricesAt);
		String c = age > PriceManager.STALE_MS ? "§e" : "§f";
		return "§7Today's prices: Bazaar, loaded " + c + ago(age) + "§7 ago";
	}

	static String ago(long ms) {
		if (ms < 60_000) return (ms / 1000) + " s";
		if (ms < 3_600_000) return (ms / 60_000) + " min";
		if (ms < 86_400_000) return (ms / 3_600_000) + " h";
		return (ms / 86_400_000) + " days";
	}

	static String each(double v) {
		return v >= 1000 ? TextUtil.fmt(v) : String.format(java.util.Locale.ROOT, "%.2f", v);
	}

	static String sourceSplit(long[] by) {
		String[] names = {"inventory", "sacks", "stash"};
		StringBuilder sb = new StringBuilder();
		for (int s = 0; s < by.length && s < names.length; s++) {
			if (by[s] <= 0) continue;
			sb.append(sb.isEmpty() ? "§7 (" : "§7, ").append(names[s]).append(" §f").append(TextUtil.fmt(by[s]));
		}
		return sb.isEmpty() ? "" : sb.append("§7)").toString();
	}

	/** The materials that earned most, at most {@link #TOP_ITEMS}. */
	static List<Material> top(Stats st) {
		List<Material> list = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) if (st.coinsByMaterial[m.index] > 0) list.add(m);
		list.sort((a, b) -> Double.compare(st.coinsByMaterial[b.index], st.coinsByMaterial[a.index]));
		return list.size() > TOP_ITEMS ? list.subList(0, TOP_ITEMS) : list;
	}

	/**
	 * An average over saved sessions: how many sessions and hours are behind it, and which were left out.
	 *
	 * @param oddLeft   odd sessions left out (DS3)
	 * @param shortLeft sessions left out for being too short
	 * @param shortRule the "too short" rule in words ("under 10 s"), or null
	 */
	public static List<String> average(String what, int used, long activeMs, int oddLeft, int shortLeft, String shortRule) {
		List<String> out = new ArrayList<>();
		out.add(HEAD);
		if (what != null && !what.isBlank()) wrap(out, "§7", what);
		out.add("§7Based on §f" + used + "§7 session" + (used == 1 ? "" : "s") + ", §f" + TextUtil.time(activeMs) + "§7 active");
		if (used < 3 && used > 0) out.add("§eFewer than 3 sessions: one lucky run moves it a lot");
		if (oddLeft > 0) out.add("§7Left out: §f" + oddLeft + "§7 odd session" + (oddLeft == 1 ? "" : "s") + " (mark fine on History)");
		if (shortLeft > 0 && shortRule != null) out.add("§7Left out: §f" + shortLeft + "§7 " + shortRule);
		wrap(out, "§7", "Each session's coins are at the prices of the day it was played.");
		return out;
	}

	/** One saved session's coins or rate: when it was valued, how long it ran, and whether it is left out of averages. */
	public static List<String> session(SessionSummary s, boolean odd) {
		List<String> out = new ArrayList<>();
		out.add(HEAD);
		out.add("§7Session of " + s.when() + ", §f" + TextUtil.time(s.activeMs()) + "§7 active");
		wrap(out, "§7", "Coins at the prices when played (" + priceModeName(s.priceMode()) + "), kept as saved.");
		long items = s.items();
		out.add("§7Items counted: §f" + TextUtil.fmt(items));
		List<Material> top = new ArrayList<>();
		for (Material m : MaterialRegistry.ALL) if (m.index < s.coinsByMaterial().length && s.coinsByMaterial()[m.index] > 0) top.add(m);
		top.sort((a, b) -> Double.compare(s.coinsByMaterial()[b.index], s.coinsByMaterial()[a.index]));
		if (!top.isEmpty()) out.add("§7Top items: §fcoins§7, earned each");
		for (int i = 0; i < Math.min(TOP_ITEMS, top.size()); i++) {
			Material m = top.get(i);
			long n = m.index < s.units().length ? s.units()[m.index] : 0;
			double c = s.coinsByMaterial()[m.index];
			out.add(" " + m.color + m.label + " §6" + TextUtil.fmt(c) + "§7 · " + each(n > 0 ? c / n : 0));
		}
		if (s.expenses() > 0) out.add("§7Expenses you entered: §c" + TextUtil.fmt(s.expenses()));
		if (s.inProgress()) out.add("§eStill running, or not closed cleanly");
		if (odd) out.add("§eOdd session: left out of averages, records and ETAs");
		return out;
	}

	static String priceModeName(String saved) {
		if (saved == null || saved.isBlank()) return "method not saved";
		try {
			return modeName(PriceMode.valueOf(saved)).toLowerCase(java.util.Locale.ROOT);
		} catch (IllegalArgumentException e) {
			return saved.toLowerCase(java.util.Locale.ROOT);
		}
	}

	/**
	 * A What to Mine row: today's coins per hour from the player's own amounts per hour at today's prices.
	 *
	 * @param parts per material: label, units per hour, today's coins per hour, today's price rule
	 */
	public static List<String> mineNow(String label, int sessions, long activeMs, List<String[]> parts, double otherPerHour, double expensesPerHour, long pricesAt, long now) {
		List<String> out = new ArrayList<>();
		out.add(HEAD);
		wrap(out, "§7", label + ": your own amounts per hour, priced at today's prices with your selling methods.");
		out.add("§7Based on §f" + sessions + "§7 session" + (sessions == 1 ? "" : "s") + ", §f" + TextUtil.time(activeMs) + "§7 active (odd ones left out)");
		out.add(priceAge(pricesAt, now));
		int n = 0;
		for (String[] p : parts) {
			if (n++ >= TOP_ITEMS) break;
			out.add(" §f" + p[0] + " §7" + p[1] + "/h → §6" + p[2] + "§7/h (" + p[3] + ")");
		}
		if (otherPerHour > 0) out.add("§7Other drops: §6" + TextUtil.fmt(otherPerHour) + "§7/h at their old value");
		if (expensesPerHour > 0) out.add("§7Costs taken off: §c" + TextUtil.fmt(expensesPerHour) + "§7/h");
		return out;
	}

	/** Word-wraps a sentence into tooltip lines of about {@link #WIDTH} visible characters, each starting with {@code color}. */
	static void wrap(List<String> out, String color, String text) {
		StringBuilder line = new StringBuilder();
		int visible = 0;
		for (String word : text.split(" ")) {
			int w = visibleLength(word);
			if (visible > 0 && visible + 1 + w > WIDTH) {
				out.add(color + line);
				line.setLength(0);
				visible = 0;
			}
			if (visible > 0) {
				line.append(' ');
				visible++;
			}
			line.append(word);
			visible += w;
		}
		if (!line.isEmpty()) out.add(color + line);
	}

	static int visibleLength(String s) {
		int n = 0;
		for (int i = 0; i < s.length(); i++) {
			if (s.charAt(i) == '§' && i + 1 < s.length()) i++;
			else n++;
		}
		return n;
	}
}
