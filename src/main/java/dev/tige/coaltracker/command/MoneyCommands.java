package dev.tige.coaltracker.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;
import static dev.tige.coaltracker.command.Commands.*;

/** Money commands: prices, alerts, sell forms, tax, expenses, upgrades, hours to afford, what to mine. Part of the /skycompanion tree built in {@link Commands} (split out in 3.100.0, CH2). */
final class MoneyCommands {
	private MoneyCommands() {}

	static void attach(LiteralArgumentBuilder<FabricClientCommandSource> root) {
		root
			.then(literal("afford")
					.executes(c -> {
						for (String line : dev.tige.coaltracker.afford.Afford.listLines()) c.getSource().sendFeedback(Component.literal(line));
						return 1;
					})
					.then(argument("amount", StringArgumentType.greedyString()).executes(c -> {
						double v = dev.tige.coaltracker.core.TextUtil.parseAmount(StringArgumentType.getString(c, "amount"));
						if (v <= 0) return say(c.getSource(), "Give a coin amount, e.g. /skycompanion afford 250m");
						for (String line : dev.tige.coaltracker.afford.Afford.answer(v)) c.getSource().sendFeedback(Component.literal(line));
						return 1;
					})))
			.then(literal("mine").executes(c -> {
				for (String line : dev.tige.coaltracker.gui.MoneyPages.mineNowLines()) c.getSource().sendFeedback(Component.literal(line));
				return 1;
			}))
			.then(literal("now").executes(c -> {
				for (String line : dev.tige.coaltracker.gui.WhatNowPages.lines()) c.getSource().sendFeedback(Component.literal(line));
				return 1;
			}))
			.then(literal("price")
					.then(priceMode("instasell", Config.PriceMode.INSTASELL))
					.then(priceMode("selloffer", Config.PriceMode.SELL_OFFER))
					.then(priceMode("npc", Config.PriceMode.NPC))
					.then(literal("default").then(argument("material", StringArgumentType.greedyString()).executes(c -> {
						Material m = findMaterial(StringArgumentType.getString(c, "material"));
						if (m == null) return say(c.getSource(), "I don't track a material by that name.");
						Mod.cfg.priceModeByMaterial.remove(m.key);
						Mod.cfg.save();
						return say(c.getSource(), m.label + " now follows the general price source (" + Mod.priceLabel() + ").");
					}))))
			.then(literal("prices").executes(c -> prices(c.getSource())))
			.then(literal("alert")
					.executes(c -> alertList(c.getSource()))
					.then(literal("clear").executes(c -> {
						Mod.cfg.priceAlerts.clear();
						Mod.cfg.save();
						return say(c.getSource(), "All price alerts removed.");
					}))
					.then(literal("remove").then(argument("number", IntegerArgumentType.integer(1)).executes(c -> {
						int n = IntegerArgumentType.getInteger(c, "number");
						if (n > Mod.cfg.priceAlerts.size()) return say(c.getSource(), "There is no alert " + n + ". /skycompanion alert lists them.");
						dev.tige.coaltracker.economy.PriceAlert a = Mod.cfg.priceAlerts.remove(n - 1);
						Mod.cfg.save();
						return say(c.getSource(), "Removed: " + dev.tige.coaltracker.economy.PriceAlerts.describe(a));
					})))
					.then(alertRule(true, false)).then(alertRule(false, false))
					.then(literal("offer").then(alertRule(true, true)).then(alertRule(false, true))))
			.then(literal("sellas")
					.executes(c -> sellAsList(c.getSource()))
					.then(literal("any").then(argument("material", StringArgumentType.greedyString()).executes(c -> {
						Material m = findMaterial(StringArgumentType.getString(c, "material"));
						if (m == null) return say(c.getSource(), "I don't track a material by that name.");
						Mod.cfg.sellFromByMaterial.remove(m.key);
						Mod.cfg.save();
						return say(c.getSource(), m.label + " is valued at its best-paying item again, NPC included. This applies to gains from now on.");
					})))
					.then(argument("item", StringArgumentType.greedyString()).executes(c -> sellAs(c.getSource(), StringArgumentType.getString(c, "item")))))
			.then(literal("tax").then(argument("percent", DoubleArgumentType.doubleArg(0, 100)).executes(c -> {
				Mod.cfg.bazaarTaxPercent = DoubleArgumentType.getDouble(c, "percent");
				Mod.cfg.save();
				return say(c.getSource(), "Bazaar tax set to " + Mod.cfg.bazaarTaxPercent + "%. It applies to gains from now on.");
			})))
			.then(literal("refresh").then(argument("seconds", IntegerArgumentType.integer(10, 3600)).executes(c -> {
				Mod.cfg.priceRefreshSeconds = IntegerArgumentType.getInteger(c, "seconds");
				Mod.cfg.save();
				return say(c.getSource(), "Bazaar prices now refresh every " + Mod.cfg.priceRefreshSeconds + "s.");
			})))
			.then(literal("expense")
					.then(literal("clear").executes(c -> {
						Mod.TRACKER.addExpense(-Mod.TRACKER.session.expenses);
						return say(c.getSource(), "Session expenses cleared.");
					}))
					.then(argument("amount", StringArgumentType.word()).executes(c -> {
						double amount = TextUtil.parseAmount(StringArgumentType.getString(c, "amount"));
						if (amount <= 0) return say(c.getSource(), "Give an amount such as 250000, 250k or 1.5m.");
						Mod.TRACKER.addExpense(amount);
						return say(c.getSource(), "Added " + TextUtil.fmt(amount) + " coins of expenses. Session profit: "
								+ TextUtil.fmt(Mod.TRACKER.session.profit()) + ".");
					})))
			.then(literal("upgrade").executes(c -> upgradeHelp(c.getSource()))
					.then(argument("change", StringArgumentType.greedyString()).executes(c -> {
						try {
							dev.tige.coaltracker.upgrade.Upgrades.run(dev.tige.coaltracker.upgrade.UpgradeSpec.parse(StringArgumentType.getString(c, "change")));
							return 1;
						} catch (dev.tige.coaltracker.upgrade.UpgradeSpec.ParseError e) {
							return say(c.getSource(), e.getMessage() + " Example: /skycompanion upgrade gems speed 400 item TOPAZ_DRILL");
						}
					})));
	}

	/** "/skycompanion price <mode>" for everything, or "/skycompanion price <mode> <material>" for one material. */
	static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> priceMode(String name, Config.PriceMode mode) {
		return literal(name)
				.executes(c -> setPrice(c.getSource(), mode))
				.then(argument("material", StringArgumentType.greedyString()).executes(c -> {
					Material m = findMaterial(StringArgumentType.getString(c, "material"));
					if (m == null) return say(c.getSource(), "I don't track a material by that name.");
					Mod.cfg.priceModeByMaterial.put(m.key, mode);
					Mod.cfg.sellExactByMaterial.remove(m.key); // 3.81.0: one "sells as" choice per item
					Mod.cfg.save();
					return say(c.getSource(), m.label + " is now valued by " + label(mode) + ".");
				}));
	}

	/** Compares the selling methods for every material collected this session (and the pinned ones). */
	static int prices(FabricClientCommandSource src) {
		String warn = Mod.PRICES.warning();
		say(src, "Coins per item, after " + Mod.cfg.bazaarTaxPercent + "% Bazaar tax"
				+ (warn.isEmpty() ? "" : " §c(Bazaar prices " + warn + ")") + ":");
		for (Material m : MaterialRegistry.ALL) {
			if (!m.pinned && Mod.TRACKER.session.units[m.index] <= 0) continue;
			PriceManager.Valuation is = Mod.PRICES.value(m, Config.PriceMode.INSTASELL);
			PriceManager.Valuation so = Mod.PRICES.value(m, Config.PriceMode.SELL_OFFER);
			PriceManager.Valuation npc = Mod.PRICES.value(m, Config.PriceMode.NPC);
			PriceManager.Valuation best = Mod.PRICES.bestOfAll(m);
			dev.tige.coaltracker.data.ItemForm from = Mod.PRICES.sellFrom(m);
			say(src, m.color + m.label + "§f: instasell " + String.format("%.2f", is.perUnit()) + " (" + is.source() + "), sell offer "
					+ String.format("%.2f", so.perUnit()) + " (" + so.source() + "), NPC " + String.format("%.2f", npc.perUnit())
					+ (from == null ? "" : " §7| sold as " + from.name() + " or bigger")
					+ " §7| using " + label(Mod.PRICES.modeFor(m)) + ", best is " + label(best.mode())
					+ (best.source().equals("NPC") ? "" : " as " + best.source())
					+ (Mod.PRICES.missingFromBazaar(m) ? " §c(no Bazaar price)" : ""));
		}
		return 1;
	}

	/** "/skycompanion alert [offer] <above|below> <price> <item>". */
	static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> alertRule(boolean above, boolean offer) {
		return literal(above ? "above" : "below").then(argument("price", StringArgumentType.word())
				.then(argument("item", StringArgumentType.greedyString()).executes(c -> {
					double price = TextUtil.parseAmount(StringArgumentType.getString(c, "price"));
					if (price <= 0) return say(c.getSource(), "Give a price such as 520, 1.2k or 2.9m.");
					String typed = StringArgumentType.getString(c, "item");
					java.util.Map<String, String> names = alertItemNames();
					String id = dev.tige.coaltracker.economy.PriceAlerts.resolveAny(typed, names);
					String asId = typed.trim().toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
					if (id == null && Mod.PRICES.bazaar.quote(asId) != null) id = asId; // a Bazaar id, even before the item list has downloaded
					if (id == null) return say(c.getSource(), "I don't know one item by that name. Use the full name or the item id (e.g. ENCHANTED_DIAMOND), or press P over it in the item list.");
					boolean bazaar = Mod.PRICES.bazaar.quote(id) != null;
					if (!bazaar && offer) return say(c.getSource(), names.getOrDefault(id, id) + " is not on the Bazaar, so there is no sell offer price. Drop \"offer\" for a lowest BIN alert.");
					dev.tige.coaltracker.economy.PriceAlert a = new dev.tige.coaltracker.economy.PriceAlert(id, names.getOrDefault(id, ""), !bazaar, above, price, offer);
					Mod.cfg.priceAlerts.add(a);
					Mod.cfg.save();
					double now = dev.tige.coaltracker.economy.PriceAlerts.priceOf(a, Mod.PRICES.bazaar, dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS);
					return say(c.getSource(), "Alert added: " + dev.tige.coaltracker.economy.PriceAlerts.describe(a)
							+ (now < 0 ? (bazaar ? "" : ". §7No Auction House price yet; it reads the listing within a few minutes.") : ". Now " + dev.tige.coaltracker.economy.PriceAlerts.coins(now) + ".")
							+ " §7You get one notice when it crosses, and another after it goes back and crosses again.");
				})));
	}

	static int alertList(FabricClientCommandSource src) {
		java.util.List<dev.tige.coaltracker.economy.PriceAlert> list = Mod.cfg.priceAlerts;
		if (list.isEmpty()) say(src, "No price alerts.");
		for (int i = 0; i < list.size(); i++) {
			dev.tige.coaltracker.economy.PriceAlert a = list.get(i);
			double now = dev.tige.coaltracker.economy.PriceAlerts.priceOf(a, Mod.PRICES.bazaar, dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS);
			say(src, (i + 1) + ". " + dev.tige.coaltracker.economy.PriceAlerts.describe(a) + " §7(now " + (now < 0 ? "unknown" : dev.tige.coaltracker.economy.PriceAlerts.coins(now)) + ")");
		}
		return say(src, "§7Add: /skycompanion alert [offer] <above|below> <price> <item>, e.g. alert above 520 enchanted coal or alert below 800m hyperion. Any item works; items not on the Bazaar use the Auction House lowest BIN. In the item list, P over an item sets one. Remove: alert remove <number>.");
	}

	/** Price id to plain name for every item in the item list (3.52.0). Empty until the list has downloaded. */
	static java.util.Map<String, String> alertItemNames() {
		java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
		for (dev.tige.coaltracker.itemlist.RepoItem it : dev.tige.coaltracker.itemlist.ItemList.repo().listed()) names.putIfAbsent(it.priceId(), it.plain());
		return names;
	}

	/** "/skycompanion sellas": lists the materials that are only sold as big items. */
	static int sellAsList(FabricClientCommandSource src) {
		boolean any = false;
		for (Material m : MaterialRegistry.ALL) {
			dev.tige.coaltracker.data.ItemForm f = Mod.PRICES.sellFrom(m);
			if (f == null) continue;
			any = true;
			say(src, m.color + m.label + "§f: sold as " + f.name() + " or bigger, never NPC. Now best: "
					+ Mod.PRICES.bestSource(m) + ", " + String.format("%.3f", Mod.PRICES.perUnit(m)) + " per " + m.label + ".");
		}
		if (!any) say(src, "Every material is valued at its best-paying item, NPC included.");
		return say(src, "§7Change with /skycompanion sellas <item name>, undo with /skycompanion sellas any <material>.");
	}

	/** "/skycompanion sellas <item>": value that item's material at this item or bigger ones only. */
	static int sellAs(FabricClientCommandSource src, String name) {
		String n = name.trim();
		for (Material m : MaterialRegistry.ALL) {
			for (dev.tige.coaltracker.data.ItemForm f : m.priceForms) {
				if (!f.name().equalsIgnoreCase(n) && !f.id().equalsIgnoreCase(n.replace(' ', '_'))) continue;
				Mod.cfg.sellFromByMaterial.put(m.key, f.id());
				Mod.cfg.sellExactByMaterial.remove(m.key); // 3.81.0: a hand pick would hide it
				Mod.cfg.save();
				return say(src, m.label + " is now valued as " + f.name() + " or bigger on the Bazaar, never NPC. This applies to gains from now on.");
			}
		}
		return say(src, "I don't know an item by that name. Use a Bazaar item name, for example Concentrated Stone.");
	}

	static int setPrice(FabricClientCommandSource src, Config.PriceMode mode) {
		Mod.cfg.priceMode = mode;
		Mod.cfg.save();
		return say(src, "Price source: " + Mod.priceLabel());
	}

	static int upgradeHelp(FabricClientCommandSource src) {
		for (dev.tige.coaltracker.data.MiningMethod m : new dev.tige.coaltracker.data.MiningMethod[]{dev.tige.coaltracker.data.MiningMethod.COAL, dev.tige.coaltracker.data.MiningMethod.GEMSTONES}) {
			dev.tige.coaltracker.upgrade.UpgradeMath.Baseline b = dev.tige.coaltracker.upgrade.Upgrades.baseline(m);
			say(src, "§e" + m.label + "§f: " + (b.sessions() == 0 ? "§7no sessions yet" : TextUtil.fmt(b.coinsPerHour()) + " coins/hr over " + b.sessions()
					+ " session(s); Fortune " + num(b.fortune()) + ", Speed " + num(b.speed()) + ", Pristine " + num(b.pristine())));
		}
		say(src, "§7Try a change: /skycompanion upgrade <coal|gems> [fortune N] [speed N] [pristine N] [cost 12m | item ITEM_ID [x2]]");
		return say(src, "§7Results and speed breakpoints are on the Upgrades page of /skycompanion gui.");
	}

	static String num(double v) {
		return Double.isNaN(v) ? "?" : TextUtil.fmt(v);
	}
}
