package dev.tige.coaltracker.command;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.tige.coaltracker.config.Config;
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
import dev.tige.coaltracker.hud.HudLayout;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.Stats;
import net.minecraft.client.Minecraft;
import dev.tige.coaltracker.debug.DebugCapture;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** The /skycompanion command and its sub-commands. */
public final class Commands {
	private Commands() {}

	/** Set by "/skycompanion edit"; the editor opens on the next tick, after the chat screen closes. */
	public static boolean openEditorRequested = false;
	/** Set by "/skycompanion gui", "/skycompanion" and "/miningsuite"; the dashboard opens on the next tick. */
	public static boolean openItemListRequested;
	public static boolean openKitRequested;
	public static boolean openDashboardRequested = false;

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
				literal("miningsuite").executes(c -> {
					openDashboardRequested = true;
					return 1;
				})));
		// 3.33.0: /skycompanion is the main command; /skycompanion is the same tree under its old name (Tige, 2026-11-29).
		// Bare /skycompanion opens the dashboard (as since 3.24.0); bare /skycompanion shows the help.
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> {
			for (String root : new String[]{"skycompanion", "coaltracker"}) {
				LiteralArgumentBuilder<FabricClientCommandSource> tree = literal(root)
						.executes(c -> {
							if (root.equals("coaltracker")) return help(c.getSource());
							openDashboardRequested = true;
							return 1;
						})
						.then(literal("help").executes(c -> help(c.getSource()))
								.then(argument("word", StringArgumentType.greedyString())
										.suggests((c, b) -> {
											for (String sec : CommandDocs.SECTIONS) b.suggest(sec.toLowerCase(java.util.Locale.ROOT));
											b.suggest("all");
											return b.buildFuture();
										})
										.executes(c -> help(c.getSource(), StringArgumentType.getString(c, "word")))))
						.then(literal("gui").executes(c -> {
							openDashboardRequested = true;
							return 1;
						}))
						.then(literal("health")
								.executes(c -> health(c.getSource()))
								.then(literal("export").executes(c -> {
									FabricClientCommandSource src = c.getSource();
									dev.tige.coaltracker.health.Health.export(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir(),
											path -> Minecraft.getInstance().execute(() -> say(src, path == null ? "Could not write the report (see the log)."
													: "Feature health report written to coaltracker-debug/" + path.getFileName() + ".")));
									return 1;
								})))
						.then(literal("setup").executes(c -> {
							// First-run setup (UX1, 3.111.0): skills you play, HUD, prices.
							dev.tige.coaltracker.gui.DashboardScreen.openSetup();
							openDashboardRequested = true;
							return 1;
						}))
						.then(literal("settings")
								.executes(c -> {
									dev.tige.coaltracker.gui.DashboardScreen.openOn(dev.tige.coaltracker.gui.Pages.Page.BACKUPS);
									openDashboardRequested = true;
									return 1;
								})
								.then(literal("export").executes(c -> {
									FabricClientCommandSource src = c.getSource();
									dev.tige.coaltracker.settingsfile.SettingsShare.export(m -> Minecraft.getInstance().execute(() -> say(src, m)));
									return 1;
								}))
								.then(literal("import").executes(c -> {
									dev.tige.coaltracker.settingsfile.SettingsShare.refresh();
									dev.tige.coaltracker.gui.DashboardScreen.openOn(dev.tige.coaltracker.gui.Pages.Page.BACKUPS);
									openDashboardRequested = true;
									return say(c.getSource(), "Pick what to import on the Backups page, under Settings file.");
								})))
						.then(literal("update")
								.executes(c -> updater(c.getSource(), d -> String.join("\n", dev.tige.coaltracker.updater.UpdaterInfo.status(d, modVersion(), System.currentTimeMillis()))))
								.then(literal("on").executes(c -> updater(c.getSource(), d -> dev.tige.coaltracker.updater.UpdaterInfo.setEnabled(d, true))))
								.then(literal("off").executes(c -> updater(c.getSource(), d -> dev.tige.coaltracker.updater.UpdaterInfo.setEnabled(d, false))))
								.then(literal("unpin").executes(c -> updater(c.getSource(), d -> dev.tige.coaltracker.updater.UpdaterInfo.pin(d, ""))))
								.then(literal("rollback").executes(c -> updater(c.getSource(), dev.tige.coaltracker.updater.UpdaterInfo::rollback)))
								.then(literal("pin").then(argument("version", StringArgumentType.word())
										.executes(c -> {
											String v = StringArgumentType.getString(c, "version");
											return updater(c.getSource(), d -> dev.tige.coaltracker.updater.UpdaterInfo.pin(d, v));
										})))
								.then(literal("token").executes(c -> {
									// Read from the clipboard so the token is never typed into chat or the command history.
									String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
									return updater(c.getSource(), d -> dev.tige.coaltracker.updater.UpdaterInfo.token(d, clip));
								})))
						.then(literal("debug")
								.executes(c -> {
									if (DebugCapture.isOn()) {
										java.nio.file.Path f = DebugCapture.stop();
										return say(c.getSource(), "Capture stopped. File: " + f);
									}
									java.nio.file.Path f = DebugCapture.start();
									if (f == null) return say(c.getSource(), "Could not start the capture (see the game log).");
									return say(c.getSource(), "Capture started. It only writes to a file on this PC: " + f
											+ " Run /skycompanion debug again to stop.");
								})
								.then(literal("snapshot").executes(c -> {
									if (!DebugCapture.isOn()) return say(c.getSource(), "Capture is off. Run /skycompanion debug first.");
									DebugCapture.requestSnapshot();
									return say(c.getSource(), "Tab list and sidebar written to the capture file.");
								})));
				SessionCommands.attach(tree);
				HudCommands.attach(tree);
				MoneyCommands.attach(tree);
				GoalCommands.attach(tree);
				FeatureCommands.attach(tree);
				dispatcher.register(tree);
			}
		});
	}








	static String label(Config.PriceMode mode) {
		return switch (mode) {
			case INSTASELL -> "Bazaar instasell";
			case SELL_OFFER -> "Bazaar sell offer";
			case NPC -> "NPC";
		};
	}

	/** A material by its label or key, ignoring case ("hard stone", "HARD_STONE"). */
	public static Material findMaterial(String name) {
		String n = name.trim();
		for (Material m : MaterialRegistry.ALL) {
			if (m.label.equalsIgnoreCase(n) || m.key.equalsIgnoreCase(n) || m.key.equalsIgnoreCase(n.replace(' ', '_'))) return m;
		}
		return null;
	}























	/** One line about a saved session: when, how long, coins, and the biggest materials. */
	public static String describe(JsonObject s) {
		String id = s.has("id") ? s.get("id").getAsString() : "?";
		String when = id.length() >= 13 ? id.substring(4, 6) + "/" + id.substring(6, 8) + " " + id.substring(9, 11) + ":" + id.substring(11, 13) : id;
		long active = s.has("activeMs") ? s.get("activeMs").getAsLong() : 0;
		double coins = s.has("coins") ? s.get("coins").getAsDouble() : 0;
		StringBuilder sb = new StringBuilder(when + "  " + TextUtil.time(active) + "  " + TextUtil.fmt(coins) + " coins");
		if (s.has("materials")) {
			java.util.List<java.util.Map.Entry<String, com.google.gson.JsonElement>> list =
					new java.util.ArrayList<>(s.getAsJsonObject("materials").entrySet());
			list.sort((a, b) -> Long.compare(b.getValue().getAsJsonObject().get("units").getAsLong(),
					a.getValue().getAsJsonObject().get("units").getAsLong()));
			for (int i = 0; i < Math.min(3, list.size()); i++) {
				Material m = MaterialRegistry.byKey(list.get(i).getKey());
				sb.append(i == 0 ? "  " : ", ").append(m == null ? list.get(i).getKey() : m.label).append(' ')
						.append(TextUtil.fmt(list.get(i).getValue().getAsJsonObject().get("units").getAsLong()));
			}
		}
		if (s.has("inProgress") && s.get("inProgress").getAsBoolean()) sb.append("  (not closed properly)");
		return sb.toString();
	}










	/** Bare /skycompanion and /skycompanion help: one clickable line per section (G25). */
	static int help(FabricClientCommandSource src) {
		say(src, "Commands and keys. Click a section (it types the command into chat, press Enter), or /skycompanion help <word> to search.");
		for (String section : CommandDocs.SECTIONS) {
			int n = section.equals(CommandDocs.KEYS) ? CommandDocs.KEY_LIST.size() : CommandDocs.section(section).size();
			String cmd = "/skycompanion help " + section.toLowerCase(java.util.Locale.ROOT);
			src.sendFeedback(clickable(Component.literal(" \u00a7e" + section + " \u00a77(" + n + ")"), cmd));
		}
		return 1;
	}

	/** /skycompanion help <word>: a section by name, "all", or a search of commands and keys. */
	static int help(FabricClientCommandSource src, String word) {
		String w = word.trim();
		if (w.equalsIgnoreCase("all")) {
			for (String section : CommandDocs.SECTIONS) printSection(src, section);
			return 1;
		}
		String section = CommandDocs.sectionNamed(w);
		if (section != null) {
			printSection(src, section);
			return 1;
		}
		java.util.List<CommandDocs.Cmd> cmds = CommandDocs.search(w);
		java.util.List<CommandDocs.Key> keys = CommandDocs.searchKeys(w);
		if (cmds.isEmpty() && keys.isEmpty()) return say(src, "Nothing matches \"" + w + "\". /skycompanion help lists the sections.");
		say(src, (cmds.size() + keys.size()) + " match" + (cmds.size() + keys.size() == 1 ? "" : "es") + " for \"" + w + "\":");
		for (CommandDocs.Cmd c : cmds) src.sendFeedback(cmdLine(c));
		for (CommandDocs.Key k : keys) src.sendFeedback(keyLine(k));
		return 1;
	}

	static void printSection(FabricClientCommandSource src, String section) {
		src.sendFeedback(Component.literal("\u00a76[SkyCompanion] \u00a7e" + section));
		if (section.equals(CommandDocs.KEYS)) {
			for (CommandDocs.Key k : CommandDocs.KEY_LIST) src.sendFeedback(keyLine(k));
			src.sendFeedback(Component.literal(" \u00a77Change keybinds in Options > Controls > Key Binds, SkyCompanion."));
		} else {
			for (CommandDocs.Cmd c : CommandDocs.section(section)) src.sendFeedback(cmdLine(c));
		}
	}

	static Component cmdLine(CommandDocs.Cmd c) {
		return clickable(Component.literal(" \u00a7f" + c.usage() + " \u00a77" + c.help()), c.suggestion());
	}

	static Component keyLine(CommandDocs.Key k) {
		String key = k.mapping() == null ? k.key() : boundKey(k.mapping(), k.key());
		return Component.literal(" \u00a7b" + key + " \u00a78(" + k.where() + ") \u00a77" + k.help());
	}

	/** The key a keybind is bound to right now, so a rebind in Controls shows here. */
	static String boundKey(String mapping, String fallback) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.options == null) return fallback;
		for (net.minecraft.client.KeyMapping km : mc.options.keyMappings) {
			if (!km.getName().equals(mapping)) continue;
			if (km.isUnbound()) return "not set";
			return km.getTranslatedKeyMessage().getString();
		}
		return fallback;
	}

	/** Clicking types {@code suggestion} into the chat box; nothing is sent until the player presses Enter. */
	static Component clickable(net.minecraft.network.chat.MutableComponent text, String suggestion) {
		return text.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand(suggestion))
				.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal("Click to type " + suggestion.trim() + " into chat"))));
	}





	/** Feature health (3.18.0): counts, then every reader with errors or never seen. */
	static int health(FabricClientCommandSource src) {
		var rows = dev.tige.coaltracker.health.Health.rows();
		int[] n = dev.tige.coaltracker.health.Health.counts(rows);
		say(src, "Feature health: §a" + n[0] + " seen§f, §7" + n[1] + " never seen§f, " + (n[2] > 0 ? "§c" : "§7") + n[2] + " with errors§f.");
		for (var r : rows) {
			var e = r.entry();
			if (e.errors > 0) src.sendFeedback(Component.literal(" §c" + r.reader().label() + "§7: " + e.errors + " errors, last: " + e.lastError));
		}
		for (var r : rows) {
			var e = r.entry();
			if (e.errors == 0 && e.odd > 0) src.sendFeedback(Component.literal(" §e" + r.reader().label() + "§7: couldn't read " + e.odd + "x"));
		}
		java.util.List<String> never = new java.util.ArrayList<>();
		for (var r : rows) if (!r.entry().seen()) never.add(r.reader().label());
		if (!never.isEmpty()) src.sendFeedback(Component.literal(" §7Never seen: " + String.join(", ", never)));
		src.sendFeedback(Component.literal(" §7Details on the dashboard's Feature Health page. §f/skycompanion health export§7 writes a report file."));
		return 1;
	}


	interface UpdaterJob {
		String run(java.nio.file.Path dir) throws Exception;
	}

	/** Loader file work runs off the client thread (rule 4); the answer comes back to chat on it. */
	static int updater(FabricClientCommandSource src, UpdaterJob job) {
		java.nio.file.Path dir = dev.tige.coaltracker.updater.UpdaterInfo.dir(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir());
		Thread t = new Thread(() -> {
			String msg;
			try {
				msg = job.run(dir);
			} catch (Exception e) {
				msg = "Could not change the loader settings: " + e.getMessage();
			}
			String out = msg;
			Minecraft.getInstance().execute(() -> {
				for (String line : out.split("\n")) say(src, line);
			});
		}, "SkyCompanion update command");
		t.setDaemon(true);
		t.start();
		return 1;
	}

	static String modVersion() {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("coaltracker")
				.map(c -> dev.tige.coaltracker.updater.UpdaterInfo.clean(c.getMetadata().getVersion().getFriendlyString())).orElse("?");
	}

	static int say(FabricClientCommandSource src, String msg) {
		src.sendFeedback(Component.literal("§6[SkyCompanion] §f" + msg));
		return 1;
	}
}
