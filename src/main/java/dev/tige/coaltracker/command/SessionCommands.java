package dev.tige.coaltracker.command;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.Stats;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;
import static dev.tige.coaltracker.command.Commands.*;

/** Session commands: start, stop, reset, history, export, recap, method, efficiency, Fiesta. Part of the /skycompanion tree built in {@link Commands} (split out in 3.100.0, CH2). */
final class SessionCommands {
	private SessionCommands() {}

	static void attach(LiteralArgumentBuilder<FabricClientCommandSource> root) {
		root
			.then(literal("start").executes(c -> {
				Mod.sessions.start(System.currentTimeMillis());
				return say(c.getSource(), "New session started. The previous one was saved to your history.");
			}))
			.then(literal("stop").executes(c -> {
				if (Mod.sessions.isStopped()) return say(c.getSource(), "The session is already stopped.");
				Mod.sessions.stop(System.currentTimeMillis());
				return say(c.getSource(), "Session stopped and saved. " + (Mod.cfg.autoStartAfterStop
						? "Mining again starts a new one." : "Run /skycompanion start for a new one."));
			}))
			.then(literal("resume").executes(c -> {
				Mod.TRACKER.paused = false;
				return say(c.getSource(), "Resumed.");
			}))
			.then(literal("history").executes(c -> history(c.getSource())))
			.then(literal("heatmap").executes(c -> say(c.getSource(), "Heatmap this session: "
					+ Mod.HEATMAP.blocks() + " blocks in " + Mod.HEATMAP.cells() + " squares. Zone: "
					+ (Mod.LOCATION.zone() == null ? "not read" : Mod.LOCATION.zone()) + ", lobby: "
					+ (Mod.LOCATION.lobby() == null ? "not read" : Mod.LOCATION.lobby()) + ". The map is on the website's session page.")))
			.then(literal("recap")
					.executes(c -> recap(c.getSource()))
					.then(literal("on").executes(c -> {
						Mod.cfg.recapInChat = true;
						Mod.cfg.save();
						return say(c.getSource(), "Session recaps will be posted in chat.");
					}))
					.then(literal("off").executes(c -> {
						Mod.cfg.recapInChat = false;
						Mod.cfg.save();
						return say(c.getSource(), "Session recaps will no longer be posted in chat. /skycompanion recap still shows the last one.");
					})))
			.then(literal("export")
					.executes(c -> export(c.getSource(), true))
					.then(literal("csv").executes(c -> export(c.getSource(), true)))
					.then(literal("json").executes(c -> export(c.getSource(), false))))
			.then(literal("reset").executes(c -> {
				Mod.sessions.reset(System.currentTimeMillis());
				return say(c.getSource(), "Session reset. (Lifetime totals are kept; delete "
						+ Mod.lifetimeStore.path().getFileName() + " in your Minecraft folder to reset those.)");
			}))
			.then(literal("view")
					.executes(c -> setView(c.getSource(), !Mod.cfg.showLifetime))
					.then(literal("session").executes(c -> setView(c.getSource(), false)))
					.then(literal("lifetime").executes(c -> setView(c.getSource(), true))))
			.then(literal("profile").executes(c -> profileInfo(c.getSource())))
			.then(literal("lifetime")
					.executes(c -> setScope(c.getSource(), Mod.cfg.lifetimeScope == Config.LifetimeScope.ALL ? Config.LifetimeScope.PROFILE : Config.LifetimeScope.ALL))
					.then(literal("all").executes(c -> setScope(c.getSource(), Config.LifetimeScope.ALL)))
					.then(literal("profile").executes(c -> setScope(c.getSource(), Config.LifetimeScope.PROFILE))))
			.then(literal("pause").executes(c -> {
				Mod.TRACKER.paused = !Mod.TRACKER.paused;
				return say(c.getSource(), Mod.TRACKER.paused ? "Paused." : "Resumed.");
			}))
			.then(literal("sources").executes(c -> sources(c.getSource())))
			.then(literal("method").executes(c -> methodShow(c.getSource()))
					.then(argument("name", StringArgumentType.word())
							.suggests((c, b) -> {
								for (dev.tige.coaltracker.data.MiningMethod m : dev.tige.coaltracker.data.MiningMethod.values())
									if (m != dev.tige.coaltracker.data.MiningMethod.UNLABELED) b.suggest(m.label);
								b.suggest("auto");
								return b.buildFuture();
							})
							.executes(c -> methodSet(c.getSource(), StringArgumentType.getString(c, "name")))))
			.then(literal("efficiency").executes(c -> efficiency(c.getSource())))
			.then(literal("fiesta").executes(c -> fiesta(c.getSource()))
					.then(literal("confirm").executes(c -> {
						String key = Mod.FIESTA.termKey();
						if (key.isEmpty()) return say(c.getSource(), "Cole is not mayor or minister on your tab list, so there is no Fiesta to confirm.");
						Mod.cfg.fiestaConfirmedTerm = key;
						Mod.FIESTA.confirmedTerm = key;
						Mod.cfg.save();
						return say(c.getSource(), "Mining Fiesta confirmed for " + key.replace(":", " ") + "'s term. It clears itself when Cole leaves office.");
					}))
					.then(literal("unconfirm").executes(c -> {
						Mod.cfg.fiestaConfirmedTerm = "";
						Mod.FIESTA.confirmedTerm = "";
						Mod.cfg.save();
						return say(c.getSource(), "Fiesta confirmation removed.");
					}))
					.then(literal("flask")
							.then(literal("on").executes(c -> {
								Mod.FIESTA.setFlask(true, System.currentTimeMillis());
								return say(c.getSource(), "Fiesta Flask marked as active from now. Use /skycompanion fiesta flask off when it runs out.");
							}))
							.then(literal("off").executes(c -> {
								Mod.FIESTA.setFlask(false, System.currentTimeMillis());
								return say(c.getSource(), "Fiesta Flask marked as off from now.");
							})))
					.then(literal("toggle").executes(c -> {
						Mod.cfg.fiestaAnalyzer = !Mod.cfg.fiestaAnalyzer;
						Mod.cfg.save();
						return say(c.getSource(), "Mining Fiesta Profit Analyzer " + (Mod.cfg.fiestaAnalyzer ? "on." : "off (Fiesta data is still recorded)."));
					})))
			.then(literal("warpreset").executes(c -> {
				Mod.cfg.resetSessionOnWarp = !Mod.cfg.resetSessionOnWarp;
				Mod.cfg.save();
				return say(c.getSource(), Mod.cfg.resetSessionOnWarp
						? "The session now restarts on every warp." : "The session now continues across warps.");
			}));
	}

	/** "/skycompanion profile": the profile being tracked and every profile seen on this PC (2.21.0). */
	static int profileInfo(FabricClientCommandSource src) {
		var cur = Mod.PROFILE.current();
		say(src, cur == null ? "No SkyBlock profile seen yet. Hypixel names it in chat when you join SkyBlock."
				: "Tracking profile " + Mod.PROFILE.label(cur) + (cur.coop ? " (co-op)" : "") + ".");
		for (var p : Mod.cfg.knownProfiles.values()) {
			if (cur != null && p.id.equals(cur.id)) continue;
			say(src, "Also seen: " + Mod.PROFILE.label(p) + (p.id.equals(Mod.PROFILE.legacyId()) ? " (has your data from before 2.21.0)" : ""));
		}
		return say(src, "Lifetime totals show " + (Mod.cfg.lifetimeScope == Config.LifetimeScope.ALL ? "all profiles on this PC" : "the current profile only")
				+ ". /skycompanion lifetime [all|profile] to switch.");
	}

	static int setScope(FabricClientCommandSource src, Config.LifetimeScope scope) {
		Mod.cfg.lifetimeScope = scope;
		Mod.cfg.save();
		return say(src, "Lifetime totals now show " + (scope == Config.LifetimeScope.ALL ? "all profiles on this PC." : "the current profile only"
				+ (Mod.PROFILE.current() == null ? " (none seen yet, so all profiles until Hypixel names one)." : " (" + Mod.PROFILE.label(Mod.PROFILE.current()) + ").")));
	}

	static int setView(FabricClientCommandSource src, boolean lifetime) {
		Mod.cfg.showLifetime = lifetime;
		Mod.cfg.save();
		return say(src, "Showing " + (lifetime ? "lifetime" : "session") + " totals.");
	}

	/** Writes the whole session history to config/coaltracker/exports and says where. */
	static int export(FabricClientCommandSource src, boolean asCsv) {
		SessionStorage storage = (SessionStorage) Mod.sessionSink;
		storage.loadRecent(dev.tige.coaltracker.analytics.History.LIMIT, records -> {
			java.util.List<dev.tige.coaltracker.analytics.SessionSummary> list = new java.util.ArrayList<>();
			for (JsonObject o : records) list.add(dev.tige.coaltracker.analytics.SessionSummary.fromJson(o));
			String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
			String result;
			try {
				result = list.isEmpty() ? "No saved sessions to export yet."
						: "Exported " + list.size() + " sessions to " + dev.tige.coaltracker.storage.Exporter.write(storage.dir().resolveSibling("exports"), stamp, asCsv, list);
			} catch (Exception e) {
				result = "Export failed: " + e.getMessage();
			}
			String message = result;
			Minecraft.getInstance().execute(() -> say(src, message));
		});
		return 1;
	}

	static int history(FabricClientCommandSource src) {
		SessionStorage storage = (SessionStorage) Mod.sessionSink;
		storage.loadRecent(5, sessions -> Minecraft.getInstance().execute(() -> {
			if (sessions.isEmpty()) {
				say(src, "No saved sessions yet.");
				return;
			}
			say(src, "Last " + sessions.size() + " sessions (files are in " + storage.dir() + "):");
			for (JsonObject s : sessions) say(src, "§7" + describe(s));
		}));
		return 1;
	}

	/** The efficiency analyzer's numbers for this session. */
	/** /skycompanion method: the current session's mining method and why. */
	static int methodShow(FabricClientCommandSource src) {
		if (Mod.sessions == null) return say(src, "No session yet.");
		var m = Mod.sessions.method();
		return say(src, "This session's mining method: " + m.label + (Mod.sessions.methodIsManual() ? " (set by hand; /skycompanion method auto to undo)"
				: " (from what dropped: the group with at least 60% of the coins, Hard Stone counts only when nothing else dropped)"));
	}

	/** /skycompanion method <name|auto>: sets the current session's mining method by hand. */
	static int methodSet(FabricClientCommandSource src, String name) {
		if (Mod.sessions == null) return say(src, "No session yet.");
		if (name.equalsIgnoreCase("auto")) {
			Mod.sessions.setMethod(null);
			return say(src, "Mining method is automatic again: " + Mod.sessions.method().label + ".");
		}
		var m = dev.tige.coaltracker.data.MiningMethod.parse(name);
		if (m == null || m == dev.tige.coaltracker.data.MiningMethod.UNLABELED)
			return say(src, "Unknown method. Use Coal, Gemstones, Mithril, Glacite, Other, Mixed or auto.");
		Mod.sessions.setMethod(m);
		return say(src, "This session is now labeled " + m.label + ". It is saved with the session.");
	}

	static int efficiency(FabricClientCommandSource src) {
		long now = dev.tige.coaltracker.efficiency.GameSignals.now();
		long items = 0;
		for (long u : Mod.TRACKER.session.units) items += u;
		var t = Mod.ACTIVITY;
		var st = dev.tige.coaltracker.efficiency.EfficiencyCalculator.of(t, now, items, Mod.TRACKER.session.coins);
		for (String line : dev.tige.coaltracker.efficiency.EfficiencyText.report(st, t.current(), t.isRunning(), t.hookActive(), t.currentBurstMs(now)))
			say(src, line);
		if (st.totalMs() > 0) say(src, dev.tige.coaltracker.efficiency.EfficiencyText.coalLine(t, now));
		if (Mod.ABILITY.hasData()) say(src, "Ability: " + dev.tige.coaltracker.utilities.AbilityText.summary(dev.tige.coaltracker.hud.HudText.liveAbility()));
		return 1;
	}

	/** Mining Fiesta status and this session's estimated bonus. */
	static int fiesta(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		var f = Mod.FIESTA;
		say(src, "Mining Fiesta Profit Analyzer: " + (Mod.cfg.fiestaAnalyzer ? "on" : "off") + ". Fiesta: " + switch (f.state()) {
			case FIESTA -> "active";
			case NOT_FIESTA -> "not active";
			case UNKNOWN -> f.termKey().isEmpty() ? "unknown (mayor/minister not on your tab list)" : "unknown (Cole is in office; use /skycompanion fiesta confirm if Mining Fiesta is on)";
		});
		say(src, "Mayor: " + (f.mayor() == null ? "?" : f.mayor()) + ", Minister: " + (f.minister() == null ? "?" : f.minister())
				+ ". Fiesta Flask: " + (f.flask() ? "on" : "off") + " (set by hand).");
		double fortune = f.fortune(now);
		say(src, fortune > 0 ? "Mining Fortune on your tab list: " + TextUtil.fmt(fortune) : "Mining Fortune: not on your tab list (turn on the Stats widget)");
		if (Mod.cfg.fiestaAnalyzer) {
			double[] b = f.bonusCoins(now);
			say(src, "Estimated extra this session: Fiesta ~" + TextUtil.fmt(b[0]) + " coins, flask ~" + TextUtil.fmt(b[1]) + " coins (from the +25% fortune bonuses).");
		}
		return 1;
	}

	/** Where this session's collection came from, per material. */
	static int sources(FabricClientCommandSource src) {
		Stats st = Mod.TRACKER.session;
		boolean any = false;
		for (Material m : MaterialRegistry.ALL) {
			if (st.units[m.index] <= 0) continue;
			any = true;
			long[] by = st.bySource[m.index];
			say(src, m.color + m.label + "§f: " + TextUtil.fmt(st.units[m.index])
					+ " §7(inventory " + TextUtil.fmt(by[Events.Source.INVENTORY.ordinal()])
					+ ", sacks " + TextUtil.fmt(by[Events.Source.SACKS.ordinal()])
					+ ", stash " + TextUtil.fmt(by[Events.Source.MATERIAL_STASH.ordinal()]) + ") §6"
					+ TextUtil.fmt(st.coinsByMaterial[m.index]) + " coins");
		}
		if (!any) say(src, "Nothing collected this session yet.");
		long unresolved = Mod.TRACKER.unresolvedStashItems();
		if (unresolved > 0) {
			say(src, "§eUnresolved: §f" + TextUtil.fmt(unresolved)
					+ " items went to your material stash and are not counted yet. Open /viewstash material to count them.");
		} else if (!Mod.TRACKER.hasStashBaseline()) {
			say(src, "§7Stash: not read yet this session. Open /viewstash material once before mining and again after, and stash overflow is counted exactly.");
		}
		if (!Mod.TRACKER.untrackedSackItems().isEmpty()) {
			StringBuilder sb = new StringBuilder("§7Went to sacks but not tracked: ");
			int i = 0;
			for (java.util.Map.Entry<String, Long> e : Mod.TRACKER.untrackedSackItems().entrySet()) {
				if (i++ > 0) sb.append(", ");
				sb.append(e.getKey()).append(' ').append(TextUtil.fmt(e.getValue()));
			}
			say(src, sb.toString());
		}
		return 1;
	}

	static int recap(FabricClientCommandSource src) {
		var s = dev.tige.coaltracker.analytics.RecapLive.lastFinished();
		if (s == null) return say(src, Mod.HISTORY.loaded() ? "No finished session saved yet." : "Still reading saved sessions, try again in a moment.");
		for (String line : dev.tige.coaltracker.analytics.RecapLive.lines("Last session", s)) src.sendFeedback(Component.literal(line));
		return 1;
	}
}
