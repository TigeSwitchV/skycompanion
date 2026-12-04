package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.hud.HudElement;
import dev.tige.coaltracker.routes.Route;
import dev.tige.coaltracker.routes.Waypoint;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.economy.PriceHistory;
import dev.tige.coaltracker.storage.Exporter;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;

import static dev.tige.coaltracker.gui.CombatPages.*;
import static dev.tige.coaltracker.gui.GoalPages.*;
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Forge ledger and what to forge. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class ForgePages {
	private ForgePages() {}


	// ---- forge profit ledger (3.25.0, idea E3) ----------------------------------------------------

	static final java.util.Set<String> forgeOpen = new java.util.HashSet<>();

	static String coinsOr(double v) {
		return Double.isNaN(v) ? "§7–" : (v < 0 ? "§c" : "") + TextUtil.fmt(v);
	}

	static String profitText(double v) {
		return Double.isNaN(v) ? "§7–" : (v >= 0 ? "§a" : "§c") + TextUtil.fmt(v);
	}

	static String forgeTime(long ms) {
		if (ms <= 0) return "§7–";
		if (ms < 60_000) return Math.max(1, Math.round(ms / 1000.0)) + "s";
		long m = Math.round(ms / 60_000.0);
		if (m < 60) return m + "m";
		long h = m / 60;
		if (h < 48) return h + "h" + (m % 60 > 0 ? " " + (m % 60) + "m" : "");
		return h / 24 + "d" + (h % 24 > 0 ? " " + (h % 24) + "h" : "");
	}

	static long weekStart(long now) {
		java.time.ZonedDateTime z = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
				.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).atStartOfDay(java.time.ZoneId.systemDefault());
		return z.toInstant().toEpochMilli();
	}

	static String forgePriceNote() {
		String buy = dev.tige.coaltracker.forge.Forge.buyMode() == dev.tige.coaltracker.forge.ForgePrices.Buy.INSTABUY ? "Bazaar instabuy" : "Bazaar buy order";
		return "Inputs at " + buy + ", output at " + Mod.priceLabel() + ". Items not on the Bazaar use the Auction House lowest BIN"
				+ (dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fetchedAt() > 0 ? " (" + ago(System.currentTimeMillis() - dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fetchedAt()) + ")" : " (not read yet)") + ".";
	}

	static void forgeSettings(List<Row> rows) {
		Config cfg = Mod.cfg;
		rows.add(new Row.Dropdown("Buy inputs with", List.of("Bazaar buy order", "Bazaar instabuy"), "INSTABUY".equals(cfg.forgeBuy) ? 1 : 0, saving(i -> {
			cfg.forgeBuy = i == 1 ? "INSTABUY" : "BUY_ORDER";
			dev.tige.coaltracker.forge.Forge.rerank();
		})));
	}

	static List<Row> forgeLedger(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		String profile = dev.tige.coaltracker.forge.Forge.profile();
		dev.tige.coaltracker.forge.ForgeBook book = dev.tige.coaltracker.forge.Forge.BOOK;
		List<dev.tige.coaltracker.forge.ForgeBook.Entry> hist = book.history(profile);
		dev.tige.coaltracker.forge.ForgeBook.Totals week = dev.tige.coaltracker.forge.ForgeBook.totals(hist, weekStart(now));
		dev.tige.coaltracker.forge.ForgeBook.Totals all = dev.tige.coaltracker.forge.ForgeBook.totals(hist, 0);
		rows.add(new Row.Cards(List.of(
				new Row.Card("This week", week.priced() == 0 ? "–" : TextUtil.fmt(week.profit()), week.profit() < 0 ? Theme.BAD : Theme.ACCENT),
				new Row.Card("Forges (week)", String.valueOf(week.forges()), Theme.TEXT),
				new Row.Card("All time", all.priced() == 0 ? "–" : TextUtil.fmt(all.profit()), all.profit() < 0 ? Theme.BAD : Theme.TEXT),
				new Row.Card("Per slot-hour", Double.isNaN(all.perHour()) ? "–" : TextUtil.fmt(all.perHour()), Theme.TEXT))));
		rows.add(new Row.Note(forgePriceNote(), Theme.MUTED));
		if (!cfg.forgeLedger) {
			rows.add(new Row.Note("The forge ledger is switched off below.", Theme.BAD));
		}
		dev.tige.coaltracker.forge.ForgePrices fp = dev.tige.coaltracker.forge.Forge.prices();
		if (dev.tige.coaltracker.itemlist.ItemList.repo().size() == 0)
			rows.add(new Row.Note("Forge recipes come from the item list, which is not downloaded yet (" + dev.tige.coaltracker.itemlist.ItemList.status() + "). Costs show once it is.", Theme.BAD));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Forge slots"));
		long readAt = book.readAt(profile);
		List<dev.tige.coaltracker.forge.ForgeBook.Live> live = book.live(profile);
		List<Integer> empty = book.emptySlots(profile);
		if (readAt == 0) {
			rows.add(new Row.Note("Not seen yet. The ledger reads the \"Forges\" widget on your tab list: turn it on in /tablist if it is missing.", Theme.BAD));
		} else {
			float[] edges = {0.62f, 0.81f, 1f};
			rows.add(new Row.Table(new String[]{"Slot and item", "State", "Cost", "Profit now"}, edges, true));
			java.util.TreeMap<Integer, String[]> lines = new java.util.TreeMap<>();
			for (dev.tige.coaltracker.forge.ForgeBook.Live l : live) {
				String state = l.ready() || (l.endAt > 0 && l.endAt <= now) ? "§aReady" : l.endAt > 0 ? forgeTime(l.endAt - now) + " left" : "§7working";
				double v = l.id == null ? Double.NaN : fp.value(l.id);
				double profit = Double.isNaN(v) || Double.isNaN(l.cost) ? Double.NaN : v - l.cost;
				lines.put(l.n, new String[]{l.n + ") " + l.item + (l.startSeen ? "" : " §7(start not seen)"), state,
						coinsOr(l.cost) + (l.costComplete || Double.isNaN(l.cost) ? "" : "§7*"), profitText(profit)});
			}
			for (int n : empty) lines.put(n, new String[]{n + ") §7Empty", "", "", ""});
			for (String[] c : lines.values()) rows.add(new Row.Table(c, edges, false));
			rows.add(new Row.Note("Read " + ago(now - readAt) + ". Cost is priced when the forge started; \"profit now\" uses today's price of the item.", Theme.MUTED));
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("History (click a forge for details)"));
		if (hist.isEmpty()) {
			rows.add(new Row.Note("Nothing collected yet. Start a forge with an empty slot showing on your tab list, then collect it.", Theme.MUTED));
		} else {
			float[] edges = {0.5f, 0.62f, 0.74f, 0.87f, 1f};
			rows.add(new Row.Table(new String[]{"Item", "Collected", "Cost", "Value", "Profit", "/slot-h"}, edges, true));
			java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("MMM d HH:mm");
			java.time.format.DateTimeFormatter day = java.time.format.DateTimeFormatter.ofPattern("MMM d");
			int shown = 0;
			for (dev.tige.coaltracker.forge.ForgeBook.Entry e : hist) {
				if (shown++ >= 60) break;
				String key = e.collectedAt() + ":" + e.slot();
				boolean open = forgeOpen.contains(key);
				String when = java.time.Instant.ofEpochMilli(e.collectedAt()).atZone(java.time.ZoneId.systemDefault()).format(day);
				rows.add(new Row.Pick(new String[]{e.item(), "§7" + when, coinsOr(e.cost()) + (e.costComplete() || Double.isNaN(e.cost()) ? "" : "§7*"), coinsOr(e.value()),
						profitText(e.profit()), Double.isNaN(e.perHour()) ? "§7–" : TextUtil.fmt(e.perHour())}, edges, open, () -> {
					if (!forgeOpen.remove(key)) forgeOpen.add(key);
				}));
				if (!open) continue;
				rows.add(new Row.KeyValue("    Slot", e.slot() + ", collected " + java.time.Instant.ofEpochMilli(e.collectedAt()).atZone(java.time.ZoneId.systemDefault()).format(fmt)));
				rows.add(new Row.KeyValue("    Started", e.startedAt() <= 0 ? "unknown" : java.time.Instant.ofEpochMilli(e.startedAt()).atZone(java.time.ZoneId.systemDefault()).format(fmt)
						+ (e.startSeen() ? "" : " (estimated from the recipe time)")));
				rows.add(new Row.KeyValue("    Ready", java.time.Instant.ofEpochMilli(e.readyAt()).atZone(java.time.ZoneId.systemDefault()).format(fmt)));
				rows.add(new Row.KeyValue("    Slot time", forgeTime(e.durationMs())));
				if (!e.costComplete()) rows.add(new Row.Note("    An input had no price when it started and counts as 0.", Theme.MUTED));
				int slot = e.slot();
				long at = e.collectedAt();
				rows.add(new Row.Buttons(List.of(new Row.Button("Remove this forge", () -> {
					dev.tige.coaltracker.forge.Forge.removeEntry(at, slot);
					forgeOpen.remove(key);
				}))));
			}
			if (hist.size() > 60) rows.add(new Row.Note((hist.size() - 60) + " older forges are counted in the totals and shown on the website.", Theme.MUTED));
			rows.add(new Row.Gap());
			rows.add(new Row.Title("By week"));
			float[] wEdges = {0.6f, 0.8f, 1f};
			rows.add(new Row.Table(new String[]{"Week of", "Forges", "Profit", "/slot-h"}, wEdges, true));
			long ws = weekStart(now);
			for (int w = 0; w < 6; w++) {
				long from = ws - w * 7L * 86_400_000L, to = from + 7L * 86_400_000L;
				List<dev.tige.coaltracker.forge.ForgeBook.Entry> in = hist.stream().filter(x -> x.collectedAt() >= from && x.collectedAt() < to).toList();
				if (in.isEmpty()) continue;
				dev.tige.coaltracker.forge.ForgeBook.Totals t = dev.tige.coaltracker.forge.ForgeBook.totals(in, 0);
				String label = java.time.Instant.ofEpochMilli(from).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MMM d"));
				rows.add(new Row.Table(new String[]{label, String.valueOf(t.forges()), profitText(t.priced() == 0 ? Double.NaN : t.profit()),
						Double.isNaN(t.perHour()) ? "§7–" : TextUtil.fmt(t.perHour())}, wEdges, false));
			}
		}
		rows.add(new Row.Note("* an input had no price and counts as 0. Each PC keeps its own ledger; a forge collected on the other PC shows there.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Settings"));
		rows.add(new Row.Toggle("Forge ledger", cfg.forgeLedger, saving(() -> cfg.forgeLedger = !cfg.forgeLedger)));
		rows.add(new Row.Toggle("Chat line with the profit when you collect", cfg.forgeChat, saving(() -> cfg.forgeChat = !cfg.forgeChat)));
		forgeSettings(rows);
		rows.add(new Row.KeyValue("Quick Forge", trim(cfg.forgeQuickPct) + "% faster (updates when you open /hotm)"));
		rows.add(new Row.Note("Read only: the tab list and menus you open. Nothing is clicked or sent.", Theme.MUTED));
		return rows;
	}

	static List<Row> whatToForge(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		dev.tige.coaltracker.forge.ForgePrices fp = dev.tige.coaltracker.forge.Forge.prices();
		rows.add(new Row.Note(forgePriceNote() + " Times include Quick Forge (" + trim(cfg.forgeQuickPct) + "%).", Theme.MUTED));
		forgeSettings(rows);
		rows.add(new Row.Dropdown("Sort by", List.of("Profit per slot-hour", "Profit per forge"), cfg.forgeRankByForge ? 1 : 0, saving(i -> cfg.forgeRankByForge = i == 1)));
		rows.add(new Row.Toggle("Only items that sell on the Bazaar", cfg.forgeRankBazaarOnly, saving(() -> cfg.forgeRankBazaarOnly = !cfg.forgeRankBazaarOnly)));
		rows.add(new Row.Toggle("Hide recipes under 10 minutes (drill parts and upgrades)", cfg.forgeRankHideQuick, saving(() -> cfg.forgeRankHideQuick = !cfg.forgeRankHideQuick)));
		if (dev.tige.coaltracker.itemlist.ItemList.repo().size() == 0) {
			rows.add(new Row.Note("Forge recipes come from the item list, which is not downloaded yet (" + dev.tige.coaltracker.itemlist.ItemList.status() + ").", Theme.BAD));
			return rows;
		}
		if (Mod.PRICES.bazaar.fetchedAt() == 0) {
			rows.add(new Row.Note("No Bazaar prices yet. Join SkyBlock and they load within a minute.", Theme.BAD));
			return rows;
		}
		List<dev.tige.coaltracker.forge.ForgePrices.Rank> rank = dev.tige.coaltracker.forge.Forge.ranking();
		if (cfg.forgeRankHideQuick) rank = rank.stream().filter(k -> k.durationMs() >= 10 * 60_000L).toList();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Best forges right now (click for inputs)"));
		float[] edges = {0.56f, 0.68f, 0.79f, 0.88f, 1f};
		rows.add(new Row.Table(new String[]{"Item", "Cost", "Sells for", "Profit", "Time", "/slot-h"}, edges, true));
		int shown = 0;
		for (dev.tige.coaltracker.forge.ForgePrices.Rank k : rank) {
			if (shown++ >= 60) break;
			boolean open = forgeOpen.contains("rank:" + k.id());
			String src = k.sellSource() == dev.tige.coaltracker.forge.ForgePrices.Source.AUCTION ? " §7(AH)" : "";
			rows.add(new Row.Pick(new String[]{k.name() + src, TextUtil.fmt(k.cost()) + (k.costComplete() ? "" : "§7*"), TextUtil.fmt(k.value()), profitText(k.profit()),
					forgeTime(k.durationMs()), Double.isNaN(k.perHour()) ? "§7–" : profitText(k.perHour())}, edges, open, () -> {
				if (!forgeOpen.remove("rank:" + k.id())) forgeOpen.add("rank:" + k.id());
			}));
			if (!open) continue;
			for (dev.tige.coaltracker.forge.ForgePrices.Line l : fp.inputs(k.id())) {
				String what = l.source() == dev.tige.coaltracker.forge.ForgePrices.Source.COINS ? "    Coins" : "    " + TextUtil.fmt(l.amount()) + "x " + l.name()
						+ (l.source() == dev.tige.coaltracker.forge.ForgePrices.Source.AUCTION ? " §7(AH)" : "");
				rows.add(new Row.Table(new String[]{what, Double.isNaN(l.coins()) ? "§7no price" : TextUtil.fmt(l.coins()), "", "", "", ""}, edges, false));
			}
		}
		if (rank.isEmpty()) rows.add(new Row.Note("No forge recipe has a price on both sides right now.", Theme.MUTED));
		rows.add(new Row.Note("(AH) = Auction House lowest BIN, which can be thin or slow to sell. * = an input has no price and counts as 0. "
				+ "Very short recipes (drill upgrades) rank far ahead per slot-hour but need costly parts and sell a few at a time, so they are hidden by default. Some recipes need a HotM tier you may not have.", Theme.MUTED));
		return rows;
	}
}
