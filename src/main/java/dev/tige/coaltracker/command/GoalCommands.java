package dev.tige.coaltracker.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.routes.Route;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;
import static dev.tige.coaltracker.command.Commands.*;

/** Goal and route commands: goals, Coleweight, waypoints, routes. Part of the /skycompanion tree built in {@link Commands} (split out in 3.100.0, CH2). */
final class GoalCommands {
	private GoalCommands() {}

	static void attach(LiteralArgumentBuilder<FabricClientCommandSource> root) {
		root
			.then(literal("goal")
					.executes(c -> goalList(c.getSource()))
					.then(literal("list").executes(c -> goalList(c.getSource())))
					.then(literal("pin").then(argument("number", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1)).executes(c -> {
						int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "number");
						if (n > Mod.cfg.goals.size()) return say(c.getSource(), "There is no goal " + n + ". See /skycompanion goal list.");
						Goal g = Mod.cfg.goals.get(n - 1);
						Goals.togglePin(Mod.cfg.goals, g);
						Mod.cfg.save();
						return say(c.getSource(), g.pinned ? "Goal " + n + " is now on the HUD." : "Goal " + n + " unpinned.");
					})))
					.then(literal("clear").executes(c -> {
						Mod.cfg.goals.clear();
						Mod.cfg.save();
						return say(c.getSource(), "All goals removed.");
					}))
					.then(literal("add").then(argument("amount", StringArgumentType.word())
							.then(argument("what", StringArgumentType.greedyString()).executes(c -> {
								String amountText = StringArgumentType.getString(c, "amount").trim().toLowerCase();
								boolean tierAmount = amountText.equals("next") || amountText.equals("max");
								double amount = tierAmount ? 1 : TextUtil.parseAmount(amountText);
								if (amount <= 0) return say(c.getSource(), "Give an amount such as 500000, 500k or 2.5m (or next / max for a collection tier).");
								String what = StringArgumentType.getString(c, "what").trim();
								String lower = what.toLowerCase();
								if (lower.endsWith(" skill") || lower.endsWith(" xp")) return addSkillGoal(c.getSource(), amountText, amount,
										what.substring(0, what.lastIndexOf(' ')).trim(), lower.endsWith(" skill"));
								boolean lifetime = lower.endsWith(" lifetime");
								boolean collection = lower.endsWith(" collection");
								if (lifetime) what = what.substring(0, what.length() - 9).trim();
								if (collection) what = what.substring(0, what.length() - 11).trim();
								if (what.equalsIgnoreCase("coleweight") || what.equalsIgnoreCase("cw")) {
									Goal cg = Goal.coleweight(amount);
									if (Goals.pinned(Mod.cfg.goals) == null) cg.pinned = true;
									Mod.cfg.goals.add(cg);
									Mod.cfg.save();
									return say(c.getSource(), "Goal added: " + TextUtil.fmt(amount) + " Coleweight" + (dev.tige.coaltracker.coleweight.CwLive.known() ? "." : " (run /skycompanion cw sync once to load your current Coleweight).")
											+ (cg.pinned ? " It is pinned to the HUD." : ""));
								}
								Material m = findMaterial(what);
								var entry = collection ? dev.tige.coaltracker.collections.CollectionCatalog.byName(what) : null;
								if (tierAmount && !collection) return say(c.getSource(), "next and max work for collections, for example: /skycompanion goal add next wheat collection");
								if (m == null && entry == null && !what.equalsIgnoreCase("coins")) return say(c.getSource(), collection
										? "No Hypixel collection called \"" + what + "\". Use the name its menu shows, for example: /skycompanion goal add 50m wheat collection"
										: "Use coins or a material I track, for example: /skycompanion goal add 2.5m coal or 1b coal collection");
								Goal g;
								if (collection) {
									String id = entry != null ? entry.id() : m == null ? null : Goals.collectionIdFor(m);
									if (id == null) return say(c.getSource(), "That has no Hypixel collection. Try for example: /skycompanion goal add 1b coal collection");
									if (tierAmount) {
										var e = dev.tige.coaltracker.collections.CollectionCatalog.byId(id);
										if (e == null || e.tiers().length == 0) return say(c.getSource(), "I don't know the tiers of that collection; give an amount instead.");
										var now = Goals.progress(Goal.collection(id, 1), Goals.live());
										amount = amountText.equals("max") ? e.maxTier() : e.nextTier(now.known() ? now.have() : 0);
										if (amount <= 0) return say(c.getSource(), "That collection is already maxed.");
									}
									g = Goal.collection(id, amount);
								} else {
									g = new Goal(m == null ? Goal.COINS : m.key, amount, lifetime);
								}
								if (Goals.pinned(Mod.cfg.goals) == null) g.pinned = true;
								Mod.cfg.goals.add(g);
								Mod.cfg.save();
								return say(c.getSource(), "Goal added: " + TextUtil.fmt(amount) + " " + Goals.label(g)
										+ (collection ? " (your own share; open /collection → " + Goals.collectionName(g.collectionId()) + " once if you haven't)."
										: lifetime ? " over your lifetime totals." : " this session.") + (g.pinned ? " It is pinned to the HUD." : ""));
							})))))
			.then(literal("cw")
					.executes(c -> cwStatus(c.getSource()))
					.then(literal("sync").executes(c -> {
						if (!Mod.cfg.coleweightOnline) return say(c.getSource(), "Coleweight downloads are off. Turn them on with /skycompanion cw online.");
						String id = dev.tige.coaltracker.CoalTrackerClient.playerId(Minecraft.getInstance());
						if (id == null) return say(c.getSource(), "Could not tell who you are.");
						say(c.getSource(), "Reading your Coleweight from Coleweight's site...");
						Mod.CW.sync(id, msg -> say(c.getSource(), msg));
						return 1;
					}))
					.then(literal("rates")
							.executes(c -> cwRates(c.getSource()))
							.then(literal("update").executes(c -> {
								if (!Mod.cfg.coleweightOnline) return say(c.getSource(), "Coleweight downloads are off. Turn them on with /skycompanion cw online.");
								Mod.CW.fetchRates(msg -> say(c.getSource(), msg));
								return say(c.getSource(), "Downloading the Coleweight rates...");
							})))
					.then(literal("online").executes(c -> {
						Mod.cfg.coleweightOnline = !Mod.cfg.coleweightOnline;
						Mod.cfg.save();
						return say(c.getSource(), Mod.cfg.coleweightOnline ? "Coleweight downloads on (rates daily, your Coleweight every 6 hours)." : "Coleweight downloads off. Totals keep counting from the last sync.");
					})))
			.then(literal("waypoint")
					.executes(c -> waypointList(c.getSource()))
					.then(literal("list").executes(c -> waypointList(c.getSource())))
					.then(literal("add").executes(c -> waypointAdd(c.getSource(), null))
							.then(argument("name", StringArgumentType.greedyString()).executes(c -> waypointAdd(c.getSource(), StringArgumentType.getString(c, "name")))))
					.then(literal("remove").then(argument("name", StringArgumentType.greedyString()).executes(c -> {
						String name = StringArgumentType.getString(c, "name");
						return say(c.getSource(), Mod.ROUTES.removeWaypoint(name) ? "Waypoint removed." : "No waypoint called " + name.trim() + ".");
					}))))
			.then(literal("route")
					.executes(c -> routeList(c.getSource()))
					.then(literal("list").executes(c -> routeList(c.getSource())))
					.then(literal("new").executes(c -> routeNew(c.getSource(), null))
							.then(argument("name", StringArgumentType.greedyString()).executes(c -> routeNew(c.getSource(), StringArgumentType.getString(c, "name")))))
					.then(literal("add").executes(c -> routeAdd(c.getSource())))
					.then(literal("next").executes(c -> routeStep(c.getSource(), 1)))
					.then(literal("previous").executes(c -> routeStep(c.getSource(), -1)))
					.then(literal("import").executes(c -> routeImport(c.getSource())))
					.then(literal("export").executes(c -> routeExport(c.getSource())))
					.then(literal("stop").executes(c -> {
						Mod.ROUTES.follow(null);
						return say(c.getSource(), "No longer following a route.");
					}))
					.then(literal("follow").then(argument("name", StringArgumentType.greedyString()).executes(c -> {
						Route r = Mod.ROUTES.route(StringArgumentType.getString(c, "name"));
						if (r == null) return routeList(c.getSource());
						Mod.ROUTES.follow(r);
						return say(c.getSource(), "Following " + r.name + " (" + r.points.size() + " waypoints). What you earn is added to its statistics.");
					})))
					.then(literal("delete").then(argument("name", StringArgumentType.greedyString()).executes(c -> {
						String name = StringArgumentType.getString(c, "name");
						return say(c.getSource(), Mod.ROUTES.removeRoute(name) ? "Route deleted." : "No route called " + name.trim() + ".");
					}))));
	}

	/** "/skycompanion goal add 55 farming skill" (a level, or next) and "/skycompanion goal add 600m mining xp" (3.29.0). */
	static int addSkillGoal(FabricClientCommandSource src, String amountText, double amount, String name, boolean level) {
		var sk = dev.tige.coaltracker.skills.SkillTable.byName(name);
		if (sk == null) return say(src, "No skill called \"" + name + "\". For example: /skycompanion goal add 55 farming skill, or 600m mining xp");
		var pt = dev.tige.coaltracker.skills.Skills.BOOK.latest(Mod.PROFILE.currentId(), sk);
		double target;
		if (level) {
			int lv = amountText.equals("next") ? (pt == null ? 1 : sk.levelAt(pt.xp()) + 1) : amountText.equals("max") ? sk.maxLevel() : (int) Math.round(amount);
			if (lv < 1 || lv > sk.maxLevel()) return say(src, sk.label + " levels go from 1 to " + sk.maxLevel() + ". For more, give an XP total: /skycompanion goal add 600m " + sk.label.toLowerCase() + " xp");
			target = sk.xpFor(lv);
		} else {
			if (amountText.equals("next") || amountText.equals("max")) return say(src, "Give an XP total, for example 600m.");
			target = amount;
		}
		Goal g = Goal.skill(sk.name(), target);
		if (Goals.pinned(Mod.cfg.goals) == null) g.pinned = true;
		Mod.cfg.goals.add(g);
		Mod.cfg.save();
		return say(src, "Goal added: " + Goals.title(g) + "." + (pt == null ? " Open /skills once so I know your XP." : "")
				+ " Time left uses the XP you gain per day between visits to /skills." + (g.pinned ? " It is pinned to the HUD." : ""));
	}

	/** Prints the most recent saved sessions. The files are read on the background thread. */
	static int goalList(FabricClientCommandSource src) {
		if (Mod.cfg.goals.isEmpty()) return say(src, "No goals. Add one with /skycompanion goal add <amount> <material or coins> [lifetime|collection].");
		Goals.Context ctx = Goals.live();
		for (int i = 0; i < Mod.cfg.goals.size(); i++) {
			Goal g = Mod.cfg.goals.get(i);
			Goals.Progress p = Goals.progress(g, ctx);
			String date = Goals.date(p, ctx.now());
			String rate = Goals.rateText(p);
			say(src, (i + 1) + ". " + (g.pinned ? "★ " : "") + Goals.title(g)
					+ (g.isTotal() ? "" : g.lifetime ? " (lifetime)" : " (session)") + ": "
					+ (p.known() ? (p.approx() ? "~" : "") + TextUtil.fmt(p.have()) + ", " + Math.round(p.fraction() * 100) + "%, " : "")
					+ Goals.eta(g, p) + (p.etaMs() > 0 ? (p.rate().byDays() ? " of collecting" : " of mining") : "") + (date.isEmpty() ? "" : " (" + date + ")")
					+ (p.approx() ? " §e(about: open its collection menu for the exact number)§r" : "")
					+ (rate.isEmpty() || p.done() ? "" : " §8at " + rate));
		}
		return say(src, "§7Pin one to the HUD with /skycompanion goal pin <number>.");
	}

	static int waypointList(FabricClientCommandSource src) {
		if (Mod.ROUTES.waypoints().isEmpty()) return say(src, "No waypoints. Add one where you stand with /skycompanion waypoint add <name>.");
		for (dev.tige.coaltracker.routes.Waypoint w : Mod.ROUTES.waypoints()) {
			say(src, w.name + " §7at " + w.x + ", " + w.y + ", " + w.z + (w.area.isEmpty() ? "" : " in " + w.area));
		}
		return 1;
	}

	static int waypointAdd(FabricClientCommandSource src, String name) {
		int[] b = dev.tige.coaltracker.CoalTrackerClient.lookedAtBlock(net.minecraft.client.Minecraft.getInstance());
		double[] pos = Mod.playerPos;
		if (b == null && pos == null) return say(src, "I can't tell where you are yet.");
		// The block you look at (3.4.0), else the block under your feet.
		if (b == null) b = new int[]{(int) Math.floor(pos[0]), (int) Math.floor(pos[1]) - 1, (int) Math.floor(pos[2])};
		dev.tige.coaltracker.routes.Waypoint w = Mod.ROUTES.addWaypoint(name, Mod.LOCATION.area(), b[0], b[1], b[2]);
		return say(src, "Waypoint " + w.name + " saved at " + w.x + ", " + w.y + ", " + w.z + ".");
	}

	static int routeList(FabricClientCommandSource src) {
		if (Mod.ROUTES.routes().isEmpty()) return say(src, "No routes. Make one with /skycompanion route new <name> or import one with /skycompanion route import.");
		for (Route r : Mod.ROUTES.routes()) {
			say(src, r.name + " §7" + r.points.size() + " waypoints, " + r.laps + " laps, " + TextUtil.time(r.activeMs) + ", §6"
					+ TextUtil.fmt(r.coinsPerHour()) + " coins/hr");
		}
		return 1;
	}

	static int routeNew(FabricClientCommandSource src, String name) {
		Route r = Mod.ROUTES.newRoute(name, Mod.LOCATION.area());
		return say(src, "Made " + r.name + " and following it. Look at a block and run /skycompanion route add (or use the add key) for each waypoint.");
	}

	static int routeAdd(FabricClientCommandSource src) {
		int[] b = dev.tige.coaltracker.CoalTrackerClient.lookedAtBlock(net.minecraft.client.Minecraft.getInstance());
		if (b == null) return say(src, "Look at a block first.");
		dev.tige.coaltracker.routes.RouteBook.Toggled t = Mod.ROUTES.toggleBlock(b[0], b[1], b[2], Mod.LOCATION.area());
		if (t.number() < 0) return say(src, t.route().name + " is full.");
		return say(src, (t.added() ? "Added waypoint " + t.number() + " to " : "Removed waypoint " + t.number() + " from ") + t.route().name
				+ " §7(" + b[0] + ", " + b[1] + ", " + b[2] + ")");
	}

	static int routeStep(FabricClientCommandSource src, int by) {
		Route r = Mod.ROUTES.following();
		if (r == null || r.points.isEmpty()) return say(src, "Not following a route.");
		if (by > 0) Mod.ROUTES.next();
		else Mod.ROUTES.previous();
		return say(src, r.name + ": waypoint " + (Mod.ROUTES.current() + 1) + " of " + r.points.size() + ".");
	}

	static int routeImport(FabricClientCommandSource src) {
		java.util.List<int[]> pts = dev.tige.coaltracker.routes.ColeweightFormat.parse(net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard());
		if (pts == null) return say(src, "The clipboard doesn't hold a Coleweight route.");
		Route r = Mod.ROUTES.importRoute(pts, Mod.LOCATION.area());
		return say(src, "Imported " + pts.size() + " waypoints as " + r.name + " and following it.");
	}

	static int routeExport(FabricClientCommandSource src) {
		Route r = Mod.ROUTES.following();
		if (r == null) return say(src, "Follow the route you want to copy first, or use Copy to clipboard on the Routes page.");
		net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(dev.tige.coaltracker.routes.ColeweightFormat.write(r.points));
		return say(src, "Copied " + r.name + " (" + r.points.size() + " waypoints) in Coleweight format.");
	}

	static int cwStatus(FabricClientCommandSource src) {
		var of = dev.tige.coaltracker.coleweight.CwLive.official;
		var rates = dev.tige.coaltracker.coleweight.CwLive.rates;
		if (dev.tige.coaltracker.coleweight.CwLive.known()) {
			say(src, "§5Coleweight: §d" + String.format(java.util.Locale.ROOT, "%,.2f", dev.tige.coaltracker.coleweight.CwLive.total())
					+ " §7(" + String.format(java.util.Locale.ROOT, "%,.2f", of.coleweight()) + " at sync " + TextUtil.time(System.currentTimeMillis() - of.syncedAt())
					+ " ago, +" + String.format(java.util.Locale.ROOT, "%,.2f", dev.tige.coaltracker.coleweight.CwLive.gainedSinceSync) + " counted since)"
					+ (of.rank() > 0 ? " §7rank §f#" + of.rank() : ""));
			say(src, "§7At sync: experience " + String.format(java.util.Locale.ROOT, "%,.1f", of.experience()) + ", powder " + String.format(java.util.Locale.ROOT, "%,.1f", of.powder())
					+ ", collections " + String.format(java.util.Locale.ROOT, "%,.1f", of.collection()) + ", misc " + String.format(java.util.Locale.ROOT, "%,.1f", of.miscellaneous()));
		} else {
			say(src, "§7No official Coleweight yet. Run /skycompanion cw sync.");
		}
		double session = dev.tige.coaltracker.coleweight.CwLive.session(Mod.TRACKER.session.units);
		say(src, "§7This session: §d+" + String.format(java.util.Locale.ROOT, "%,.2f", session) + " §7(§d" + String.format(java.util.Locale.ROOT, "%,.2f", Mod.TRACKER.session.perHour(session)) + "/hr§7)");
		say(src, "§8Mining XP, Scatha/Worm kills and Nucleus runs are not shown in game, so they only update when you sync.");
		if (!Mod.CW.powderSeen()) say(src, "§7Powder: the Powders widget is not on your tab list (turn it on in /tablist), so powder is not counted live.");
		say(src, rates.isEmpty() ? "§cNo Coleweight rates yet." + (Mod.CW.lastError().isEmpty() ? "" : " Last error: " + Mod.CW.lastError())
				: "§7Rates from " + TextUtil.time(System.currentTimeMillis() - rates.fetchedAt()) + " ago. See /skycompanion cw rates.");
		if (!Mod.cfg.coleweightOnline) say(src, "§eColeweight downloads are off (/skycompanion cw online).");
		return 1;
	}

	static int cwRates(FabricClientCommandSource src) {
		var rates = dev.tige.coaltracker.coleweight.CwLive.rates;
		if (rates.isEmpty()) return say(src, "No Coleweight rates yet. Try /skycompanion cw rates update.");
		StringBuilder counted = new StringBuilder("§7Counted live (amount per 1 Coleweight): ");
		StringBuilder other = new StringBuilder("§7From sync only: ");
		int a = 0, b = 0;
		for (var e : rates.entries()) {
			String part = e.name() + " §f" + TextUtil.fmt(e.cost()) + "§7";
			boolean live = e.key() != null && !e.key().equals(dev.tige.coaltracker.coleweight.CwRates.MINING_XP);
			if (live) counted.append(a++ > 0 ? ", " : "").append(part);
			else other.append(b++ > 0 ? ", " : "").append(part);
		}
		say(src, counted.toString());
		if (b > 0) say(src, other.toString());
		return 1;
	}
}
