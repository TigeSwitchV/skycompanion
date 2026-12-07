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

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** The /skycompanion command and its sub-commands. */
public final class Commands {
	private Commands() {}

	/** Set by "/skycompanion edit"; the editor opens on the next tick, after the chat screen closes. */
	public static boolean openEditorRequested = false;
	/** Set by "/skycompanion gui", "/skycompanion" and "/miningsuite"; the dashboard opens on the next tick. */
	public static boolean openItemListRequested;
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
			for (String root : new String[]{"skycompanion", "coaltracker"}) dispatcher.register(
				literal(root)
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
						.then(literal("edit").executes(c -> {
							openEditorRequested = true;
							return 1;
						}))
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
							// First-run setup (UX1, 3.98.0): skills you play, HUD, prices.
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
						.then(literal("spotify")
								.executes(c -> say(c.getSource(), "Spotify: " + dev.tige.coaltracker.spotify.Spotify.status()
										+ ". Set up on the Spotify page of /skycompanion gui, or /skycompanion spotify clientid <id> then /skycompanion spotify login."))
								.then(literal("clientid").then(argument("id", StringArgumentType.word()).executes(c ->
										dev.tige.coaltracker.spotify.Spotify.setClientId(StringArgumentType.getString(c, "id"))
												? say(c.getSource(), "Client ID saved. Now run /skycompanion spotify login.")
												: say(c.getSource(), "That is not a Client ID (32 letters and digits). Copy it from your Spotify app's Settings, not the secret."))))
								.then(literal("login").executes(c -> {
									if (dev.tige.coaltracker.spotify.Spotify.clientId().isEmpty()) return say(c.getSource(), "Set your Client ID first: /skycompanion spotify clientid <id>");
									dev.tige.coaltracker.gui.InventoryPages.spotifyLogin();
									return say(c.getSource(), dev.tige.coaltracker.spotify.Spotify.loggingIn()
											? "Your browser opened Spotify's login. Click Agree, then come back." : dev.tige.coaltracker.spotify.Spotify.status());
								}))
								.then(literal("logout").executes(c -> {
									dev.tige.coaltracker.spotify.Spotify.logout();
									return say(c.getSource(), "Logged out of Spotify. Your login was removed from this PC.");
								})))
						.then(literal("items").executes(c -> {
							openItemListRequested = true;
							return 1;
						}))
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
						.then(literal("dailies").executes(c -> dailies(c.getSource())))
						.then(literal("calendar").executes(c -> calendar(c.getSource())))
						.then(literal("mayor").executes(c -> mayor(c.getSource())))
						.then(literal("buffs").executes(c -> {
							for (String line : dev.tige.coaltracker.buffs.Buffs.hud()) c.getSource().sendFeedback(Component.literal(" " + line));
							return 1;
						}))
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
						.then(literal("discord")
								.executes(c -> say(c.getSource(), "Discord summary: " + dev.tige.coaltracker.discord.Discord.status() + ". /skycompanion help discord for the commands."))
								.then(literal("set")
										.executes(c -> discordSet(c.getSource(), net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard()))
										.then(argument("url", StringArgumentType.greedyString())
												.executes(c -> discordSet(c.getSource(), StringArgumentType.getString(c, "url")))))
								.then(literal("clear").executes(c -> {
									Mod.cfg.discordWebhook = "";
									Mod.cfg.discordEnabled = false;
									Mod.cfg.save();
									return say(c.getSource(), "Discord webhook removed and summaries switched off.");
								}))
								.then(literal("test").executes(c -> {
									dev.tige.coaltracker.discord.Discord.test(t -> say(c.getSource(), t));
									return say(c.getSource(), "Sending a test message to Discord...");
								}))
								.then(literal("on").executes(c -> {
									if (!dev.tige.coaltracker.discord.DiscordText.validWebhook(Mod.cfg.discordWebhook))
										return say(c.getSource(), "Set a webhook first: copy its link in Discord, then /skycompanion discord set");
									Mod.cfg.discordEnabled = true;
									Mod.cfg.save();
									dev.tige.coaltracker.discord.Discord.changed();
									return say(c.getSource(), "Discord summaries on: sessions over " + Mod.cfg.discordMinMinutes + " min" + (Mod.cfg.discordWeekly ? " and a weekly summary." : "."));
								}))
								.then(literal("off").executes(c -> {
									Mod.cfg.discordEnabled = false;
									Mod.cfg.save();
									return say(c.getSource(), "Discord summaries off. The webhook stays saved.");
								}))
								.then(literal("min").then(argument("minutes", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 240)).executes(c -> {
									Mod.cfg.discordMinMinutes = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "minutes");
									Mod.cfg.save();
									return say(c.getSource(), "Sessions shorter than " + Mod.cfg.discordMinMinutes + " min will not be posted.");
								})))
								.then(literal("weekly")
										.then(literal("on").executes(c -> {
											Mod.cfg.discordWeekly = true;
											Mod.cfg.save();
											return say(c.getSource(), "Weekly summary on: last week is posted after Monday 00:00.");
										}))
										.then(literal("off").executes(c -> {
											Mod.cfg.discordWeekly = false;
											Mod.cfg.save();
											return say(c.getSource(), "Weekly summary off.");
										}))
										.then(literal("now").executes(c -> {
											if (!dev.tige.coaltracker.discord.DiscordText.validWebhook(Mod.cfg.discordWebhook))
												return say(c.getSource(), "Set a webhook first: /skycompanion discord set");
											if (!Mod.cfg.discordEnabled) return say(c.getSource(), "Switch summaries on first: /skycompanion discord on");
											return say(c.getSource(), dev.tige.coaltracker.discord.Discord.weeklyNow()
													? "Posting last week's summary to Discord." : "No sessions saved on this PC last week.");
										}))))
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
								}))))
						.then(literal("export")
								.executes(c -> export(c.getSource(), true))
								.then(literal("csv").executes(c -> export(c.getSource(), true)))
								.then(literal("json").executes(c -> export(c.getSource(), false))))
						.then(literal("area")
								.executes(c -> areaList(c.getSource()))
								.then(literal("list").executes(c -> areaList(c.getSource())))
								.then(literal("here").executes(c -> {
									String area = Mod.LOCATION.area();
									if (area == null) return say(c.getSource(), "I can't tell which area this is. Turn on the Area widget in your tab list.");
									return areaAdd(c.getSource(), area);
								}))
								.then(literal("add").then(argument("name", StringArgumentType.greedyString())
										.executes(c -> areaAdd(c.getSource(), StringArgumentType.getString(c, "name")))))
								.then(literal("remove").then(argument("name", StringArgumentType.greedyString())
										.executes(c -> {
											String name = StringArgumentType.getString(c, "name").trim();
											boolean removed = Mod.cfg.extraAreas.removeIf(a -> a.equalsIgnoreCase(name));
											if (removed) Mod.cfg.save();
											return say(c.getSource(), removed ? "No longer tracking in " + name + "." : name + " was not on the list.");
										}))))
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
						.then(literal("toggle").executes(c -> {
							Mod.cfg.enabled = !Mod.cfg.enabled;
							Mod.cfg.save();
							return say(c.getSource(), "HUD " + (Mod.cfg.enabled ? "shown." : "hidden."));
						}))
						.then(literal("hollowsonly").executes(c -> {
							Mod.cfg.hollowsOnly = !Mod.cfg.hollowsOnly;
							Mod.cfg.save();
							return say(c.getSource(), "Crystal Hollows-only mode " + (Mod.cfg.hollowsOnly ? "on." : "off."));
						}))
						.then(literal("miningislands").executes(c -> {
							Mod.cfg.miningIslands = !Mod.cfg.miningIslands;
							Mod.cfg.save();
							return say(c.getSource(), "Mining islands " + (Mod.cfg.miningIslands ? "on: also tracking in " + String.join(", ", Mod.MINING_ISLANDS) + "." : "off: only the Crystal Hollows and your added areas."));
						}))
						.then(literal("skyblockonly").executes(c -> {
							Mod.cfg.skyblockOnly = !Mod.cfg.skyblockOnly;
							Mod.cfg.save();
							return say(c.getSource(), "SkyBlock-only mode " + (Mod.cfg.skyblockOnly ? "on." : "off."));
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
						.then(literal("upgrade").executes(c -> upgradeHelp(c.getSource()))
								.then(argument("change", StringArgumentType.greedyString()).executes(c -> {
									try {
										dev.tige.coaltracker.upgrade.Upgrades.run(dev.tige.coaltracker.upgrade.UpgradeSpec.parse(StringArgumentType.getString(c, "change")));
										return 1;
									} catch (dev.tige.coaltracker.upgrade.UpgradeSpec.ParseError e) {
										return say(c.getSource(), e.getMessage() + " Example: /skycompanion upgrade gems speed 400 item TOPAZ_DRILL");
									}
								})))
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
						}))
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
								})))
						.then(literal("hud")
								.executes(c -> hudList(c.getSource()))
								.then(literal("reset").executes(c -> {
									for (HudElement e : HudManager.ELEMENTS) HudManager.reset(e);
									Mod.cfg.save();
									return say(c.getSource(), "The " + dev.tige.coaltracker.hud.HudLayouts.label(HudManager.layoutKey())
											+ " HUD layout is reset to the default places.");
								}))
								.then(literal("layout").executes(c -> hudLayout(c.getSource())))
								.then(argument("element", StringArgumentType.word())
										.then(literal("show").executes(c -> hudVisible(c, true)))
										.then(literal("hide").executes(c -> hudVisible(c, false)))
										.then(literal("scale").then(argument("percent", IntegerArgumentType.integer(50, 300)).executes(c -> {
											HudElement e = HudManager.byId(StringArgumentType.getString(c, "element"));
											if (e == null) return hudList(c.getSource());
											HudManager.placement(e).scale = HudLayout.clampScale(IntegerArgumentType.getInteger(c, "percent") / 100f);
											Mod.cfg.save();
											return say(c.getSource(), e.title + " is now " + Math.round(HudManager.placement(e).scale * 100) + "% size.");
										})))))
						.then(literal("pos")
								.then(argument("x", IntegerArgumentType.integer(0))
										.then(argument("y", IntegerArgumentType.integer(0)).executes(c -> {
											HudManager.moveTo(HudManager.SUMMARY, IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "y"));
											Mod.cfg.save();
											return say(c.getSource(), "HUD moved to " + Mod.cfg.hudX + ", " + Mod.cfg.hudY + ".");
										}))))
						.then(literal("idle")
								.then(argument("seconds", IntegerArgumentType.integer(10, 3600)).executes(c -> {
									Mod.cfg.idleSeconds = IntegerArgumentType.getInteger(c, "seconds");
									Mod.cfg.save();
									return say(c.getSource(), "Clock pauses after " + Mod.cfg.idleSeconds + "s without mining.");
								})))
		);
		});
	}

	/** "/skycompanion hud layout": which HUD layout is live and why (3.34.0). */
	private static int hudLayout(FabricClientCommandSource src) {
		if (!Mod.cfg.hudPerActivity) return say(src, "HUD layout per activity is off, so the Anywhere layout is used everywhere. Turn it on in Settings > Look.");
		String live = HudManager.liveLayout();
		String why = dev.tige.coaltracker.hud.HudLayouts.ANYWHERE.equals(live) ? "no mining, fishing, foraging, slayer, dungeons or Diana session is being tracked here"
				: "a " + dev.tige.coaltracker.hud.HudLayouts.label(live).toLowerCase(java.util.Locale.ROOT) + " session is running";
		return say(src, "HUD layout in use: " + dev.tige.coaltracker.hud.HudLayouts.label(live) + " (" + why + "). Edit any layout with /skycompanion edit.");
	}

	private static int hudList(FabricClientCommandSource src) {
		say(src, "HUD elements in the " + dev.tige.coaltracker.hud.HudLayouts.label(HudManager.layoutKey()) + " layout (use /skycompanion hud <name> show|hide|scale <percent>, or /skycompanion edit):");
		for (HudElement e : HudManager.ELEMENTS) {
			HudPlacement p = HudManager.placement(e);
			say(src, " " + e.id + " §7(" + e.title + "): " + (p.visible ? "§ashown" : "§chidden") + "§7, "
					+ Math.round(p.scale * 100) + "%, at " + p.x + ", " + p.y);
		}
		return 1;
	}

	private static int hudVisible(com.mojang.brigadier.context.CommandContext<FabricClientCommandSource> c, boolean visible) {
		HudElement e = HudManager.byId(StringArgumentType.getString(c, "element"));
		if (e == null) return hudList(c.getSource());
		HudManager.placement(e).visible = visible;
		Mod.cfg.save();
		return say(c.getSource(), e.title + " is now " + (visible ? "shown." : "hidden."));
	}

	/** "/skycompanion profile": the profile being tracked and every profile seen on this PC (2.21.0). */
	private static int profileInfo(FabricClientCommandSource src) {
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

	private static int setScope(FabricClientCommandSource src, Config.LifetimeScope scope) {
		Mod.cfg.lifetimeScope = scope;
		Mod.cfg.save();
		return say(src, "Lifetime totals now show " + (scope == Config.LifetimeScope.ALL ? "all profiles on this PC." : "the current profile only"
				+ (Mod.PROFILE.current() == null ? " (none seen yet, so all profiles until Hypixel names one)." : " (" + Mod.PROFILE.label(Mod.PROFILE.current()) + ").")));
	}

	private static int setView(FabricClientCommandSource src, boolean lifetime) {
		Mod.cfg.showLifetime = lifetime;
		Mod.cfg.save();
		return say(src, "Showing " + (lifetime ? "lifetime" : "session") + " totals.");
	}

	/** "/skycompanion price <mode>" for everything, or "/skycompanion price <mode> <material>" for one material. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> priceMode(String name, Config.PriceMode mode) {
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

	private static String label(Config.PriceMode mode) {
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

	/** Compares the selling methods for every material collected this session (and the pinned ones). */
	private static int prices(FabricClientCommandSource src) {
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
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> alertRule(boolean above, boolean offer) {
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

	private static int alertList(FabricClientCommandSource src) {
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
	private static int sellAsList(FabricClientCommandSource src) {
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
	private static int sellAs(FabricClientCommandSource src, String name) {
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

	private static int setPrice(FabricClientCommandSource src, Config.PriceMode mode) {
		Mod.cfg.priceMode = mode;
		Mod.cfg.save();
		return say(src, "Price source: " + Mod.priceLabel());
	}

	private static int areaList(FabricClientCommandSource src) {
		if (!Mod.cfg.hollowsOnly) {
			return say(src, "Tracking everywhere" + (Mod.cfg.skyblockOnly ? " on SkyBlock" : "")
					+ ". Run /skycompanion hollowsonly to limit it to chosen areas.");
		}
		String here = Mod.LOCATION.area();
		java.util.List<String> in = new java.util.ArrayList<>(java.util.List.of("Crystal Hollows"));
		if (Mod.cfg.miningIslands) in.addAll(Mod.MINING_ISLANDS);
		in.addAll(Mod.cfg.extraAreas);
		return say(src, "Tracking in: " + String.join(", ", in)
				+ ". You are in: " + (here == null ? "unknown" : here) + ". Add this area with /skycompanion area here.");
	}

	private static int areaAdd(FabricClientCommandSource src, String name) {
		String area = name.trim();
		if (area.isEmpty()) return say(src, "Give an area name, as shown after \"Area:\" in the tab list.");
		if (area.equalsIgnoreCase("Crystal Hollows") || Mod.isExtraArea(area) || (Mod.cfg.miningIslands && Mod.isMiningIsland(area))) return say(src, area + " is already tracked.");
		Mod.cfg.extraAreas.add(area);
		Mod.cfg.save();
		return say(src, "Now also tracking in " + area + ".");
	}

	/** "/skycompanion goal add 55 farming skill" (a level, or next) and "/skycompanion goal add 600m mining xp" (3.29.0). */
	private static int addSkillGoal(FabricClientCommandSource src, String amountText, double amount, String name, boolean level) {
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
	private static int goalList(FabricClientCommandSource src) {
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


	private static int waypointList(FabricClientCommandSource src) {
		if (Mod.ROUTES.waypoints().isEmpty()) return say(src, "No waypoints. Add one where you stand with /skycompanion waypoint add <name>.");
		for (dev.tige.coaltracker.routes.Waypoint w : Mod.ROUTES.waypoints()) {
			say(src, w.name + " §7at " + w.x + ", " + w.y + ", " + w.z + (w.area.isEmpty() ? "" : " in " + w.area));
		}
		return 1;
	}

	private static int waypointAdd(FabricClientCommandSource src, String name) {
		int[] b = dev.tige.coaltracker.CoalTrackerClient.lookedAtBlock(net.minecraft.client.Minecraft.getInstance());
		double[] pos = Mod.playerPos;
		if (b == null && pos == null) return say(src, "I can't tell where you are yet.");
		// The block you look at (3.4.0), else the block under your feet.
		if (b == null) b = new int[]{(int) Math.floor(pos[0]), (int) Math.floor(pos[1]) - 1, (int) Math.floor(pos[2])};
		dev.tige.coaltracker.routes.Waypoint w = Mod.ROUTES.addWaypoint(name, Mod.LOCATION.area(), b[0], b[1], b[2]);
		return say(src, "Waypoint " + w.name + " saved at " + w.x + ", " + w.y + ", " + w.z + ".");
	}

	private static int routeList(FabricClientCommandSource src) {
		if (Mod.ROUTES.routes().isEmpty()) return say(src, "No routes. Make one with /skycompanion route new <name> or import one with /skycompanion route import.");
		for (Route r : Mod.ROUTES.routes()) {
			say(src, r.name + " §7" + r.points.size() + " waypoints, " + r.laps + " laps, " + TextUtil.time(r.activeMs) + ", §6"
					+ TextUtil.fmt(r.coinsPerHour()) + " coins/hr");
		}
		return 1;
	}

	private static int routeNew(FabricClientCommandSource src, String name) {
		Route r = Mod.ROUTES.newRoute(name, Mod.LOCATION.area());
		return say(src, "Made " + r.name + " and following it. Look at a block and run /skycompanion route add (or use the add key) for each waypoint.");
	}

	private static int routeAdd(FabricClientCommandSource src) {
		int[] b = dev.tige.coaltracker.CoalTrackerClient.lookedAtBlock(net.minecraft.client.Minecraft.getInstance());
		if (b == null) return say(src, "Look at a block first.");
		dev.tige.coaltracker.routes.RouteBook.Toggled t = Mod.ROUTES.toggleBlock(b[0], b[1], b[2], Mod.LOCATION.area());
		if (t.number() < 0) return say(src, t.route().name + " is full.");
		return say(src, (t.added() ? "Added waypoint " + t.number() + " to " : "Removed waypoint " + t.number() + " from ") + t.route().name
				+ " §7(" + b[0] + ", " + b[1] + ", " + b[2] + ")");
	}

	private static int routeStep(FabricClientCommandSource src, int by) {
		Route r = Mod.ROUTES.following();
		if (r == null || r.points.isEmpty()) return say(src, "Not following a route.");
		if (by > 0) Mod.ROUTES.next();
		else Mod.ROUTES.previous();
		return say(src, r.name + ": waypoint " + (Mod.ROUTES.current() + 1) + " of " + r.points.size() + ".");
	}

	private static int routeImport(FabricClientCommandSource src) {
		java.util.List<int[]> pts = dev.tige.coaltracker.routes.ColeweightFormat.parse(net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard());
		if (pts == null) return say(src, "The clipboard doesn't hold a Coleweight route.");
		Route r = Mod.ROUTES.importRoute(pts, Mod.LOCATION.area());
		return say(src, "Imported " + pts.size() + " waypoints as " + r.name + " and following it.");
	}

	private static int routeExport(FabricClientCommandSource src) {
		Route r = Mod.ROUTES.following();
		if (r == null) return say(src, "Follow the route you want to copy first, or use Copy to clipboard on the Routes page.");
		net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(dev.tige.coaltracker.routes.ColeweightFormat.write(r.points));
		return say(src, "Copied " + r.name + " (" + r.points.size() + " waypoints) in Coleweight format.");
	}

	/** Writes the whole session history to config/coaltracker/exports and says where. */
	private static int export(FabricClientCommandSource src, boolean asCsv) {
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

	private static int history(FabricClientCommandSource src) {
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

	/** The efficiency analyzer's numbers for this session. */
	/** /skycompanion method: the current session's mining method and why. */
	private static int methodShow(FabricClientCommandSource src) {
		if (Mod.sessions == null) return say(src, "No session yet.");
		var m = Mod.sessions.method();
		return say(src, "This session's mining method: " + m.label + (Mod.sessions.methodIsManual() ? " (set by hand; /skycompanion method auto to undo)"
				: " (from what dropped: the group with at least 60% of the coins, Hard Stone counts only when nothing else dropped)"));
	}

	/** /skycompanion method <name|auto>: sets the current session's mining method by hand. */
	private static int methodSet(FabricClientCommandSource src, String name) {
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

	private static int upgradeHelp(FabricClientCommandSource src) {
		for (dev.tige.coaltracker.data.MiningMethod m : new dev.tige.coaltracker.data.MiningMethod[]{dev.tige.coaltracker.data.MiningMethod.COAL, dev.tige.coaltracker.data.MiningMethod.GEMSTONES}) {
			dev.tige.coaltracker.upgrade.UpgradeMath.Baseline b = dev.tige.coaltracker.upgrade.Upgrades.baseline(m);
			say(src, "§e" + m.label + "§f: " + (b.sessions() == 0 ? "§7no sessions yet" : TextUtil.fmt(b.coinsPerHour()) + " coins/hr over " + b.sessions()
					+ " session(s); Fortune " + num(b.fortune()) + ", Speed " + num(b.speed()) + ", Pristine " + num(b.pristine())));
		}
		say(src, "§7Try a change: /skycompanion upgrade <coal|gems> [fortune N] [speed N] [pristine N] [cost 12m | item ITEM_ID [x2]]");
		return say(src, "§7Results and speed breakpoints are on the Upgrades page of /skycompanion gui.");
	}

	private static String num(double v) {
		return Double.isNaN(v) ? "?" : TextUtil.fmt(v);
	}

	private static int efficiency(FabricClientCommandSource src) {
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
	private static int fiesta(FabricClientCommandSource src) {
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
	private static int sources(FabricClientCommandSource src) {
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

	private static int cwStatus(FabricClientCommandSource src) {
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

	private static int cwRates(FabricClientCommandSource src) {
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

	/** Bare /skycompanion and /skycompanion help: one clickable line per section (G25). */
	private static int help(FabricClientCommandSource src) {
		say(src, "Commands and keys. Click a section (it types the command into chat, press Enter), or /skycompanion help <word> to search.");
		for (String section : CommandDocs.SECTIONS) {
			int n = section.equals(CommandDocs.KEYS) ? CommandDocs.KEY_LIST.size() : CommandDocs.section(section).size();
			String cmd = "/skycompanion help " + section.toLowerCase(java.util.Locale.ROOT);
			src.sendFeedback(clickable(Component.literal(" \u00a7e" + section + " \u00a77(" + n + ")"), cmd));
		}
		return 1;
	}

	/** /skycompanion help <word>: a section by name, "all", or a search of commands and keys. */
	private static int help(FabricClientCommandSource src, String word) {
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

	private static void printSection(FabricClientCommandSource src, String section) {
		src.sendFeedback(Component.literal("\u00a76[SkyCompanion] \u00a7e" + section));
		if (section.equals(CommandDocs.KEYS)) {
			for (CommandDocs.Key k : CommandDocs.KEY_LIST) src.sendFeedback(keyLine(k));
			src.sendFeedback(Component.literal(" \u00a77Change keybinds in Options > Controls > Key Binds, SkyCompanion."));
		} else {
			for (CommandDocs.Cmd c : CommandDocs.section(section)) src.sendFeedback(cmdLine(c));
		}
	}

	private static Component cmdLine(CommandDocs.Cmd c) {
		return clickable(Component.literal(" \u00a7f" + c.usage() + " \u00a77" + c.help()), c.suggestion());
	}

	private static Component keyLine(CommandDocs.Key k) {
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
	private static Component clickable(net.minecraft.network.chat.MutableComponent text, String suggestion) {
		return text.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand(suggestion))
				.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal("Click to type " + suggestion.trim() + " into chat"))));
	}

	private static int recap(FabricClientCommandSource src) {
		var s = dev.tige.coaltracker.analytics.RecapLive.lastFinished();
		if (s == null) return say(src, Mod.HISTORY.loaded() ? "No finished session saved yet." : "Still reading saved sessions, try again in a moment.");
		for (String line : dev.tige.coaltracker.analytics.RecapLive.lines("Last session", s)) src.sendFeedback(Component.literal(line));
		return 1;
	}

	/** Dailies checklist (3.7.0): every item that is switched on, done or not. */
	private static int dailies(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		java.util.List<dev.tige.coaltracker.dailies.DailyBook.Status> all = dev.tige.coaltracker.dailies.Dailies.statuses(now);
		if (all.isEmpty()) return say(src, "Every dailies item is switched off (dashboard, Dailies page).");
		say(src, "Dailies, resets in " + dev.tige.coaltracker.dailies.DailyBook.shortTime(dev.tige.coaltracker.dailies.DailyText.nextReset(now) - now) + ":");
		for (dev.tige.coaltracker.dailies.DailyBook.Status st : all)
			src.sendFeedback(Component.literal((st.done() ? " §a✔ " : " §c✖ ") + "§f" + st.daily().label + " §7" + st.detail()));
		return 1;
	}

	private static int calendar(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		long day = dev.tige.coaltracker.calendar.SkyblockClock.day(now);
		say(src, "SkyBlock " + dev.tige.coaltracker.calendar.SkyblockClock.date(day) + ", " + dev.tige.coaltracker.calendar.SkyblockClock.clock(now) + ". Coming up:");
		for (dev.tige.coaltracker.calendar.Schedule.Occurrence o : dev.tige.coaltracker.calendar.Schedule.upcoming(now, dev.tige.coaltracker.calendar.EventCalendar.office())) {
			boolean bell = Mod.cfg.eventLeads.containsKey(o.event().name()) && !o.event().wholeTerm();
			src.sendFeedback(Component.literal((bell ? " §e● §f" : " §8○ §f") + dev.tige.coaltracker.calendar.EventCalendar.describe(o, now) + " §7" + dev.tige.coaltracker.calendar.EventCalendar.when(o, now)));
		}
		src.sendFeedback(Component.literal("§7 ● = chat reminder on. Set reminders on the dashboard, Calendar page."));
		return 1;
	}

	/** Mayor perks (3.42.0): the mayor and minister with their perks, and the running election. */
	private static int mayor(FabricClientCommandSource src) {
		long now = System.currentTimeMillis();
		dev.tige.coaltracker.mayor.Mayors.Shown s = dev.tige.coaltracker.mayor.Mayors.shown(now);
		if (s.mayor() == null) return say(src, "The mayor is not known yet: join SkyBlock and the election data is read in a few seconds.");
		say(src, "Mayor §e" + s.mayor() + (s.exact() ? "" : " §7(perks not read yet, every perk they can have:)"));
		for (dev.tige.coaltracker.mayor.ElectionData.ActivePerk p : s.mayorPerks())
			src.sendFeedback(Component.literal(" §e● §f" + p.name() + " §8" + dev.tige.coaltracker.mayor.Mayors.tagText(p)));
		if (s.minister() != null) {
			var mp = s.ministerPerk();
			src.sendFeedback(Component.literal("§fMinister §b" + s.minister() + (mp != null ? " §7● §f" + mp.name() + " §8" + dev.tige.coaltracker.mayor.Mayors.tagText(mp) : " §7(perk not known)")));
		}
		var e = dev.tige.coaltracker.mayor.Mayors.election();
		if (e.runningYear() > 0 && !e.running().isEmpty() && now < e.runningEnds()) {
			long total = Math.max(1, e.runningVotes());
			StringBuilder b = new StringBuilder("§7Election ends in " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(e.runningEnds() - now) + ": ");
			boolean first = true;
			for (var c : e.runningByVotes()) {
				if (!first) b.append("§7, ");
				first = false;
				b.append("§f").append(c.name()).append(" §7").append(Math.round(c.votes() * 100.0 / total)).append("%");
			}
			src.sendFeedback(Component.literal(b.toString()));
		}
		src.sendFeedback(Component.literal("§7 Details on the dashboard, Calendar page. Predictions on the website, Mayor predictions."));
		return 1;
	}

	/** Feature health (3.18.0): counts, then every reader with errors or never seen. */
	private static int health(FabricClientCommandSource src) {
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

	/** Saves the webhook link without ever printing it (DS5). */
	private static int discordSet(FabricClientCommandSource src, String url) {
		String u = url == null ? "" : url.trim();
		if (!dev.tige.coaltracker.discord.DiscordText.validWebhook(u))
			return say(src, "That is not a Discord webhook link. In Discord: channel settings, Integrations, Webhooks, New Webhook, Copy Webhook URL. Then run /skycompanion discord set (it reads the copied link).");
		Mod.cfg.discordWebhook = u;
		Mod.cfg.discordEnabled = true;
		Mod.cfg.save();
		dev.tige.coaltracker.discord.Discord.changed();
		return say(src, "Webhook saved and Discord summaries switched on. Try /skycompanion discord test");
	}

	private interface UpdaterJob {
		String run(java.nio.file.Path dir) throws Exception;
	}

	/** Loader file work runs off the client thread (rule 4); the answer comes back to chat on it. */
	private static int updater(FabricClientCommandSource src, UpdaterJob job) {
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

	private static String modVersion() {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("coaltracker")
				.map(c -> dev.tige.coaltracker.updater.UpdaterInfo.clean(c.getMetadata().getVersion().getFriendlyString())).orElse("?");
	}

	private static int say(FabricClientCommandSource src, String msg) {
		src.sendFeedback(Component.literal("§6[SkyCompanion] §f" + msg));
		return 1;
	}
}
