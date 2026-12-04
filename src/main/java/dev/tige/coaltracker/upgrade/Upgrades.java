package dev.tige.coaltracker.upgrade;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.economy.AuctionPrices;
import dev.tige.coaltracker.economy.BazaarPrices;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Runs upgrade checks for the command and the dashboard: builds the baseline from the saved
 * sessions and the tab list, prices a named item (Bazaar instant-buy, else lowest Auction House
 * BIN), and keeps the last few results. Chat lines go through {@link #drainMessages()} so the
 * background price read never touches the game from its own thread.
 */
public final class Upgrades {
	private Upgrades() {}

	public static final GearSampler GEAR = new GearSampler();
	public static final AuctionPrices AUCTIONS = new AuctionPrices();
	public static final int KEEP = 8;

	public record Check(long at, UpgradeSpec spec, double cost, String costSource, UpgradeMath.Baseline baseline, UpgradeMath.Result result) {}

	private static final List<Check> recent = new ArrayList<>();
	private static final ConcurrentLinkedQueue<String> messages = new ConcurrentLinkedQueue<>();

	public static synchronized List<Check> recent() {
		return List.copyOf(recent);
	}

	public static List<String> drainMessages() {
		List<String> out = new ArrayList<>();
		String s;
		while ((s = messages.poll()) != null) out.add(s);
		return out;
	}

	public static UpgradeBaseline.Live live() {
		Map<String, String> tab = Mod.UTILS.tabStats();
		return new UpgradeBaseline.Live(GearSampler.read(tab, "Mining Fortune"), GearSampler.read(tab, "Mining Speed"), GearSampler.read(tab, "Pristine"));
	}

	public static UpgradeMath.Baseline baseline(MiningMethod method) {
		return UpgradeBaseline.build(method, Mod.HISTORY.miningSessions(), live());
	}

	/** The baseline with any stat the player typed (basefortune and so on) put in place of the measured one. */
	static UpgradeMath.Baseline withOverrides(UpgradeMath.Baseline b, UpgradeSpec s) {
		return new UpgradeMath.Baseline(b.method(), b.sessions(), b.activeHours(), b.coinsPerHour(), b.gemCoinShare(),
				Double.isNaN(s.baseFortune()) ? b.fortune() : s.baseFortune(), Double.isNaN(s.baseFortune()) ? b.fortuneSource() : "typed",
				Double.isNaN(s.baseSpeed()) ? b.speed() : s.baseSpeed(), Double.isNaN(s.baseSpeed()) ? b.speedSource() : "typed",
				Double.isNaN(s.basePristine()) ? b.pristine() : s.basePristine(), Double.isNaN(s.basePristine()) ? b.pristineSource() : "typed",
				b.blockMix(), b.blockMixGuessed(), b.blocks(), b.blockSeconds());
	}

	/** Starts a check. Results arrive as chat lines (at once, or after an Auction House read). */
	public static void run(UpgradeSpec spec) {
		if (spec.item() == null) {
			finish(spec, spec.cost(), spec.cost() > 0 ? "typed" : "");
			return;
		}
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(spec.item());
		if (q != null && q.buy() > 0) {
			finish(spec, q.buy() * spec.count(), "Bazaar instant-buy");
			return;
		}
		long now = System.currentTimeMillis();
		if (AUCTIONS.fresh(now)) {
			finishFromAuctions(spec);
			return;
		}
		if (AUCTIONS.running()) {
			messages.add("Auction House prices are already being read (" + AUCTIONS.progress() + "). Try again in a moment.");
			return;
		}
		messages.add("Reading Auction House prices for " + spec.item() + " (about 40 pages, under a minute)...");
		AUCTIONS.refresh(ok -> {
			if (!ok) {
				messages.add("Could not read Auction House prices. Add cost <coins> to price it yourself.");
				return;
			}
			finishFromAuctions(spec);
		});
	}

	private static void finishFromAuctions(UpgradeSpec spec) {
		Double each = AUCTIONS.lowestBin(spec.item());
		if (each == null) {
			messages.add("No Bazaar product or Buy It Now auction found for " + spec.item() + ". Check the item id, or add cost <coins>.");
			return;
		}
		finish(spec, each * spec.count(), "lowest Auction House BIN");
	}

	private static void finish(UpgradeSpec spec, double cost, String costSource) {
		UpgradeMath.Baseline b = withOverrides(baseline(spec.method()), spec);
		if (b.sessions() == 0) {
			messages.add("No saved " + spec.method().label + " sessions of a minute or more yet, so there is nothing to scale from.");
			return;
		}
		UpgradeMath.Result r = UpgradeMath.evaluate(b, new UpgradeMath.Candidate(spec.fortune(), spec.speed(), spec.pristine(), cost));
		Check c = new Check(System.currentTimeMillis(), spec, cost, costSource, b, r);
		synchronized (Upgrades.class) {
			recent.add(0, c);
			while (recent.size() > KEEP) recent.remove(recent.size() - 1);
		}
		messages.addAll(lines(c));
	}

	public static String describe(UpgradeSpec s) {
		StringBuilder sb = new StringBuilder();
		if (s.fortune() != 0) sb.append(signed(s.fortune())).append(" Fortune ");
		if (s.speed() != 0) sb.append(signed(s.speed())).append(" Speed ");
		if (s.pristine() != 0) sb.append(signed(s.pristine())).append(" Pristine ");
		if (s.item() != null) sb.append("(").append(s.count() > 1 ? s.count() + "x " : "").append(s.item()).append(")");
		return sb.toString().trim();
	}

	private static String signed(double v) {
		String n = v == Math.rint(v) ? String.valueOf((long) Math.abs(v)) : String.valueOf(Math.abs(v));
		return (v < 0 ? "-" : "+") + n;
	}

	public static List<String> lines(Check c) {
		UpgradeMath.Result r = c.result();
		UpgradeMath.Baseline b = c.baseline();
		List<String> out = new ArrayList<>();
		out.add("§eUpgrade check (" + b.method() + "): §f" + describe(c.spec()));
		out.add("§7Coins/hr now §f" + TextUtil.fmt(r.coinsPerHourNow()) + " §7-> §a" + TextUtil.fmt(r.coinsPerHourNew())
				+ " §7(" + (r.gainPerHour() >= 0 ? "+" : "-") + TextUtil.fmt(Math.abs(r.gainPerHour())) + ", "
				+ String.format("%+.1f%%", r.gainPercent()) + ") from your last " + b.sessions() + " session(s)");
		List<String> parts = new ArrayList<>();
		if (r.fortuneFactor() != 1) parts.add("fortune x" + String.format("%.3f", r.fortuneFactor()));
		if (c.spec().speed() != 0) parts.add("speed x" + String.format("%.3f", r.speedFactor()));
		if (r.pristineFactor() != 1) parts.add("pristine x" + String.format("%.3f", r.pristineFactor()) + " on " + Math.round(b.gemCoinShare() * 100) + "% gem coins");
		if (!parts.isEmpty()) out.add("§7" + String.join(", ", parts));
		if (c.cost() > 0) {
			out.add("§7Cost §f" + TextUtil.fmt(c.cost()) + " §7(" + c.costSource() + "). Pays for itself in "
					+ (Double.isNaN(r.paybackHours()) ? "§cnever at this gain" : "§f" + hours(r.paybackHours()) + " of mining"));
		}
		for (String n : r.notes()) out.add("§8" + n);
		return out;
	}

	public static String hours(double h) {
		if (h < 1) return Math.max(1, Math.round(h * 60)) + " min";
		if (h < 100) return String.format("%.1f h", h);
		return TextUtil.fmt(h) + " h";
	}
}
