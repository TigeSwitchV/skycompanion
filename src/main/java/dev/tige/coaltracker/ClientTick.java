package dev.tige.coaltracker;

import dev.tige.coaltracker.command.Commands;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.efficiency.GameSignals;
import dev.tige.coaltracker.gui.DashboardScreen;
import net.minecraft.network.chat.Component;
import dev.tige.coaltracker.core.LocationService;
import dev.tige.coaltracker.goals.Goal;
import net.minecraft.sounds.SoundEvents;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudEditScreen;
import dev.tige.coaltracker.tracking.StashMenu;
import dev.tige.coaltracker.health.Health;
import dev.tige.coaltracker.health.TickGuard;

import static dev.tige.coaltracker.CoalTrackerClient.*;

/** Everything the mod does each client tick, in order: input, trackers, mining utilities, notices, menu readers and the activity switch. Registration stays in CoalTrackerClient. Split out of {@link CoalTrackerClient} in 3.115.0 (CH2). */
final class ClientTick {
	private ClientTick() {}

	static final int SAVE_EVERY_TICKS = 20 * 30;

	static final StashMenu stashMenu = new StashMenu();
	static final dev.tige.coaltracker.tracking.CollectionMenu collectionMenu = new dev.tige.coaltracker.tracking.CollectionMenu();

	/** Account page (3.0.0): SkyBlock level from the tab list, skill average from the SkyBlock Menu. */
	static final dev.tige.coaltracker.profile.AccountReader accountReader = new dev.tige.coaltracker.profile.AccountReader();

	static int saveTimer = 0;
	static int goalTimer = 0;

	static int tabTimer = 0;
	static String utilsSession = null;

	static int priceHistoryTimer = 0;
	static long ahAlertTryAt = 0;

	static int effSettingsTimer = 0;

	static int gearTimer = 0;
	static final dev.tige.coaltracker.collections.CollectionScanner collectionScanner = new dev.tige.coaltracker.collections.CollectionScanner();

	static Object counterLevel = null;

	/** Collections are not gained in dungeons or Kuudra, so nothing is counted there. */
	static boolean countsCollectionsHere() {
		String area = Mod.LOCATION.area();
		if (area == null) return true;
		String a = area.toLowerCase(java.util.Locale.ROOT);
		return !(a.contains("catacombs") || a.contains("dungeon") || a.contains("kuudra"));
	}

	static void tickCollectionCounter(net.minecraft.client.Minecraft mc) {
		if (mc.player == null || mc.level == null || !Mod.LOCATION.onSkyblock() || !countsCollectionsHere()) {
			collectionStore.counter.onWorldChange();
			counterLevel = null;
			return;
		}
		if (mc.level != counterLevel) {
			counterLevel = mc.level;
			collectionStore.counter.onWorldChange();
		}
		collectionStore.counter.onInventory(collectionScanner.totals(mc.player.getInventory()), mc.gui.screen() != null, System.currentTimeMillis());
	}

	/**
	 * One client tick, in a fixed order (audit A1: was one 215-line lambda). Since 3.117.0 (RT4) every
	 * step runs through {@link TickGuard}: an exception never leaves this method, so it cannot crash the
	 * game. Side features inside use {@code TickGuard.run} (paused after repeated errors); each group below
	 * is wrapped in {@code TickGuard.core} as the last net, so a failing core step only skips the rest of
	 * its group for that one tick.
	 */
	static void onTick(net.minecraft.client.Minecraft mc) {
		TickGuard.core("tick.save", "Saving", () -> {
			Mod.nextTick();
			if (Mod.lifetimeStore.consumeReset()) {
				Mod.TRACKER.lifetime.clear();
				Mod.TRACKER.profileLifetime.clear();
				for (dev.tige.coaltracker.tracking.Stats st : Mod.TRACKER.activityLifetime.values()) st.clear();
			}
			if (++saveTimer >= SAVE_EVERY_TICKS) {
				saveTimer = 0;
				if (Mod.TRACKER.dirty) Mod.saveLifetime();
				collectionStore.saveCounterIfDirty();
			}
		});
		TickGuard.core("tick.input", "Keys and commands", () -> tickInput(mc));
		TickGuard.core("tick.trackers", "Location and trackers", () -> tickTrackers(mc));
		TickGuard.core("tick.mining", "Mining utilities", () -> tickMiningUtilities(mc));
		TickGuard.core("tick.notices", "Notices", () -> tickNotices(mc));
		TickGuard.core("tick.menus", "Menu readers", () -> tickMenuReaders(mc));
		TickGuard.core("tick.activity", "Activity and sessions", () -> tickActivity(mc));
		TickGuard.core("tick.guard", "Paused feature notice", () -> {
			if (mc.player == null) return;
			for (String line : TickGuard.drainNotices()) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.PAUSED, line);
			// DS1: once per start, after joining a world, if the save doctor moved a broken file aside.
			String saves = dev.tige.coaltracker.backup.Backups.takeDoctorNotice();
			if (saves != null) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.SAVES, saves);
		});
	}

	/** Preview, Discord, key presses and screens asked for by commands. */
	static void tickInput(net.minecraft.client.Minecraft mc) {
		TickGuard.run("preview", "Preview", () -> dev.tige.coaltracker.debug.Preview.tick(mc));
		TickGuard.run("discord", "Discord", dev.tige.coaltracker.discord.Discord::tick);
		while (dashboardKey.consumeClick()) {
			if (mc.gui.screen() == null) mc.gui.setScreen(new DashboardScreen());
		}
		while (nextWaypointKey.consumeClick()) waypointKey(mc, 1);
		while (previousWaypointKey.consumeClick()) waypointKey(mc, -1);
		while (addWaypointKey.consumeClick()) waypointKey(mc, 0);
		while (hitboxKey.consumeClick()) {
			Mod.cfg.hitboxes = !Mod.cfg.hitboxes;
			Mod.cfg.save();
			// Action bar, like vanilla's F3+B message; client only.
			if (mc.player != null) mc.player.sendOverlayMessage(net.minecraft.network.chat.Component.literal("Hitboxes: " + (Mod.cfg.hitboxes ? "§ashown" : "§chidden")));
		}
		while (fullbrightKey.consumeClick()) dev.tige.coaltracker.light.Fullbright.toggle(mc);
		while (dev.tige.coaltracker.kit.Kit.key.consumeClick()) {
			if (mc.gui.screen() == null) dev.tige.coaltracker.kit.Kit.open(mc, null);
		}
		if (Commands.openKitRequested) {
			Commands.openKitRequested = false;
			dev.tige.coaltracker.kit.Kit.open(mc, null);
		}
		if (Commands.openItemListRequested) {
			Commands.openItemListRequested = false;
			mc.gui.setScreen(new dev.tige.coaltracker.itemlist.ItemBrowserScreen(null));
		}
		if (Commands.openDashboardRequested) {
			Commands.openDashboardRequested = false;
			mc.gui.setScreen(new DashboardScreen());
		}
		if (Commands.openEditorRequested) {
			Commands.openEditorRequested = false;
			mc.gui.setScreen(new HudEditScreen(Mod.cfg));
		}
	}

	/** Location, then the skill trackers, efficiency, HUD and route following. */
	static void tickTrackers(net.minecraft.client.Minecraft mc) {
		Mod.LOCATION.tick(mc);
		TickGuard.run("hitboxes", "Hitbox outlines", () -> dev.tige.coaltracker.hitbox.HitboxRenderer.tick(mc));
		TickGuard.run("wisp", "Will-o'-wisp sphere", () -> dev.tige.coaltracker.wisp.WispSphere.tick(mc));
		if (mc.player != null && Mod.LOCATION.onSkyblock()) {
			// Fishing (2.23.0): only whether the player's own bobber is in the world. Nothing is sent.
			long nowF = System.currentTimeMillis();
			Mod.FISHING.tickHook(mc.player.fishing != null, nowF);
			if (Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.FISHING && Mod.FISHING.activeNow(nowF)) Mod.TRACKER.markActive();
			if (Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.DIANA && Mod.DIANA.activeNow(nowF)) Mod.TRACKER.markActive();
		}
		// Slayer (3.36.0): quest sidebar, tab widget and RNG meter menu. Read only.
		Health.guard("sidebar.slayer", () -> "slayer tick", () -> dev.tige.coaltracker.slayer.Slayer.tick(mc, Mod.LOCATION.onSkyblock()));
		// Hours to Afford (3.41.0): the purse line of the sidebar. Read only.
		Health.guard("sidebar.purse", () -> "purse tick", () -> dev.tige.coaltracker.afford.Afford.tick(mc, Mod.LOCATION.onSkyblock()));
		// Dungeons (3.37.0): floor sidebar, tab secrets and reward chest menus. Read only.
		Health.guard("sidebar.dungeon.floor", () -> "dungeon tick", () -> dev.tige.coaltracker.dungeons.Dungeons.tick(mc, Mod.LOCATION.onSkyblock()));
		// Rare drop log (3.54.0): action counters for "since last", and a screenshot if one is wanted. Read only.
		if (Mod.LOCATION.onSkyblock()) Health.guard("chat.drop", () -> "drop log tick", () -> dev.tige.coaltracker.drops.RareDrops.tick(mc));
		TickGuard.run("coleweight", "Coleweight", () -> Mod.CW.tick(Mod.cfg.coleweightOnline, mc.player != null && Mod.LOCATION.onSkyblock(), () -> mc.player == null ? null : playerId(mc)));
		if (--effSettingsTimer <= 0) {
			effSettingsTimer = 20;
			effSettings = Mod.cfg.efficiency();
		}
		// The efficiency tracker must never be able to break the game or the other features.
		TickGuard.run("efficiency", "Efficiency tracker", () -> {
			Mod.ACTIVITY.tick(GameSignals.read(mc, GameSignals.now()));
			Mod.ABILITY.tick(GameSignals.now(), Mod.UTILS.ability(), Mod.ACTIVITY.isRunning(), Mod.UTILS.abilityName());
		});
		TickGuard.run("capture", "Debug capture", () -> DebugCapture.tick(mc));
		TickGuard.run("ping", "Server card ping", () -> dev.tige.coaltracker.server.ServerStats.tickPing(mc, HudManager.serverCardShows()));
		TickGuard.run("lowfps", "Low-FPS mode", () -> dev.tige.coaltracker.health.LowFps.tick(mc));
		TickGuard.run("hud", "HUD", () -> HudManager.tick(mc));
		TickGuard.run("spotify", "Spotify", () -> {
			if (mc.player != null) for (String line : dev.tige.coaltracker.spotify.Spotify.drainMessages()) mc.player.sendSystemMessage(Component.literal("§6[SkyCompanion] §f" + line));
		});
		TickGuard.run("cooldowns", "Cooldown overlay", () -> dev.tige.coaltracker.hud.CooldownOverlay.tick(mc));
		Mod.playerPos = mc.player == null ? null : new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()};
		TickGuard.run("routes", "Routes", () -> {
			if (mc.player != null && Mod.ROUTES.following() != null) {
				net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition();
				Mod.ROUTES.advance(eye.x, eye.y, eye.z, Mod.cfg.waypointReach);
			}
		});
		TickGuard.run("blockwatch", "Blocks mined", () -> dev.tige.coaltracker.tracking.BlockWatch.tick(mc));
	}

	/** Mining utilities and the tab list readers (every 2 s), on SkyBlock only. */
	static void tickMiningUtilities(net.minecraft.client.Minecraft mc) {
		if (mc.player != null && Mod.LOCATION.onSkyblock()) {
			long nowMs = System.currentTimeMillis();
			Mod.UTILS.notifyAbility = Mod.cfg.notifyAbility;
			Mod.UTILS.notifyFuel = Mod.cfg.notifyFuel;
			Mod.UTILS.notifyForge = Mod.cfg.notifyForge;
			TickGuard.run("utils", "Mining utilities", () -> Mod.UTILS.tick(nowMs));
			if (++tabTimer >= 40) {
				tabTimer = 0;
				java.util.List<String> tab = LocationService.tabLines(mc);
				// Feature health (3.18.0): a reader that throws is recorded and skipped, the others still run.
				Health.guard("tab.stats", "tab list", () -> Mod.UTILS.onTabLines(tab, nowMs));
				Health.guard("tab.quests", "tab list", () -> dev.tige.coaltracker.dailies.Dailies.onTab(tab, nowMs));
				Health.guard("tab.forge", "tab list", () -> dev.tige.coaltracker.forge.Forge.onTab(tab, nowMs));
				Health.guard("footer.cookie", "tab list footer", () -> dev.tige.coaltracker.buffs.Buffs.onTab(mc, tab, nowMs));
				Health.guard("tab.pet", "tab list", () -> dev.tige.coaltracker.gear.Gear.onTab(tab));
				Health.guard("tab.progression", "tab list", () -> dev.tige.coaltracker.progression.Progression.onTab(tab));
				Health.guard("tab.petxp", "tab list", () -> dev.tige.coaltracker.pets.Pets.onTab(tab, nowMs));
				TickGuard.run("petupgrade", "Pet upgrade timer", () -> dev.tige.coaltracker.pets.PetUpgrades.onTab(mc, nowMs));
				dev.tige.coaltracker.fiesta.FiestaTracker.State before = Mod.FIESTA.state();
				Health.guard("tab.mayor", "tab list", () -> Mod.FIESTA.onTab(tab, nowMs));
				Health.guard("tab.jacob", "tab list", () -> dev.tige.coaltracker.calendar.EventCalendar.onTab(tab, Mod.FIESTA.mayor(), Mod.FIESTA.minister(), nowMs));
				Health.guard("tab.powder", "tab list", () -> Mod.CW.onTab(tab, Mod.miningNow() && !Mod.TRACKER.stopped && !Mod.TRACKER.paused));
				if (Mod.FIESTA.state() != before) DebugCapture.log("fiesta", Mod.FIESTA.state() + " mayor=" + Mod.FIESTA.mayor() + " minister=" + Mod.FIESTA.minister());
				if (!Mod.cfg.fiestaConfirmedTerm.isEmpty() && Mod.FIESTA.coleGone()) {
					// Cole left office: the confirmation was for his term only.
					Mod.cfg.fiestaConfirmedTerm = "";
					Mod.FIESTA.confirmedTerm = "";
					Mod.cfg.save();
				}
			}
			String sessionId = Mod.sessions.id();
			if (sessionId != null && !sessionId.equals(utilsSession)) {
				utilsSession = sessionId;
				Mod.UTILS.newSession();
				Mod.BLOCKS.reset();
				Mod.BREAK_CHECK.reset();
				Mod.HEATMAP.reset();
			}
			if (++gearTimer >= 20) {
				gearTimer = 0;
				TickGuard.run("upgrades", "Upgrade advisor", () -> {
					String tool = TextUtil.strip(mc.player.getMainHandItem().getHoverName().getString());
					dev.tige.coaltracker.upgrade.Upgrades.GEAR.sample(Mod.TRACKER.session.activeMs, Mod.UTILS.tabStats(),
							Mod.UTILS.ability() == dev.tige.coaltracker.utilities.MiningUtils.Ability.ACTIVE, tool);
				});
			}
			TickGuard.run("notices.mining", "Mining notices", () -> {
				for (String line : dev.tige.coaltracker.upgrade.Upgrades.drainMessages()) mc.player.sendSystemMessage(Component.literal("§6[SkyCompanion] §f" + line));
				java.util.List<String> notices = Mod.UTILS.drainNotices();
				for (String notice : notices) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.ofUtilityNotice(notice), notice);
				if (!notices.isEmpty() && Mod.cfg.notifySound) mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
			});
		}
	}

	/** Profile toast, last-session recap and goal toasts. */
	static void tickNotices(net.minecraft.client.Minecraft mc) {
		if (pendingProfileMessage != null && mc.player != null) {
			String m = pendingProfileMessage;
			pendingProfileMessage = null;
			dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.PROFILE, m);
		}
		if (lastRecapTicks > 0 && mc.player != null && Mod.LOCATION.onSkyblock() && --lastRecapTicks == 0) {
			TickGuard.run("recap", "Last session recap", () -> {
				showLastRecap(mc);
				setupHint(mc);
			});
		}
		if (mc.player != null) {
			if (++goalTimer >= 20) {
				goalTimer = 0;
				TickGuard.run("goals", "Goal notices", () -> {
					for (Goal goal : Goals.newlyReached(Mod.cfg.goals, Goals.live())) {
						dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.GOAL, "§aGoal reached: §f" + TextUtil.fmt(goal.target) + " "
								+ Goals.label(goal) + (goal.isTotal() ? "" : goal.lifetime ? " (lifetime)" : " (this session)"));
						Mod.cfg.save();
					}
				});
			}
		}
	}

	/** Menu readers and their notices. Each reader is guarded so one failure cannot stop the rest. */
	static void tickMenuReaders(net.minecraft.client.Minecraft mc) {
		// Collection menus can be opened anywhere in SkyBlock, so they are read before the area check.
		Health.guard("menu.collection", () -> screenTitle(mc), () -> collectionMenu.tick(mc, collectionStore));
		// Pickups for every other collection (3.16.0), anywhere on SkyBlock except dungeons and Kuudra.
		TickGuard.core("collections", "Collection counter", () -> tickCollectionCounter(mc));
		Health.guard("menu.accessories", () -> screenTitle(mc), () -> dev.tige.coaltracker.accessories.Accessories.tick(mc, Mod.PROFILE.currentId()));
		Health.guard("menu.sacks", () -> screenTitle(mc), () -> dev.tige.coaltracker.sacks.Sacks.tick(mc, Mod.PROFILE.currentId()));
		// Minion snapshot (3.28.0): minion menus the player opens.
		Health.guard("menu.minions", () -> screenTitle(mc), () -> dev.tige.coaltracker.minions.Minions.tick(mc, Mod.PROFILE.currentId()));
		// Skill goals (3.29.0): the Skills menu the player opens.
		Health.guard("menu.skills", () -> screenTitle(mc), () -> dev.tige.coaltracker.skills.Skills.tick(mc, Mod.PROFILE.currentId()));
		Health.guard("menu.storage", () -> screenTitle(mc), () -> dev.tige.coaltracker.backpacks.StorageMemory.tick(mc, Mod.PROFILE.currentId()));
		// Dailies checklist (3.7.0): Commissions menu, daily reset notice and the join reminder.
		boolean onSb = mc.player != null && Mod.LOCATION.onSkyblock();
		Health.guard("menu.commissions", () -> screenTitle(mc), () -> dev.tige.coaltracker.dailies.Dailies.tick(mc, onSb));
		// Forge profit ledger (3.25.0): Quick Forge from the HotM menu, ranking for the website.
		Health.guard("menu.quickforge", () -> screenTitle(mc), () -> dev.tige.coaltracker.forge.Forge.tick(mc, onSb));
		// Mayor perks (3.42.0): Hypixel's public election resource, at most hourly on SkyBlock. No key, nothing sent about the player.
		Health.guard("web.election", () -> "election tick", () -> dev.tige.coaltracker.mayor.Mayors.tick(onSb));
		// Event calendar (3.10.0): Jacob crops from open menus, chat reminders.
		Health.guard("menu.calendar", () -> screenTitle(mc), () -> dev.tige.coaltracker.calendar.EventCalendar.tick(mc, onSb));
		if (onSb) Health.guard("menu.trophy", () -> screenTitle(mc), () -> dev.tige.coaltracker.fishing.FishingLuck.tick(mc));
		// Hub Fishing Challenge (S25): Angler Marvin's menu the player opens.
		if (onSb) Health.guard("menu.hubfishing", () -> screenTitle(mc), () -> dev.tige.coaltracker.fishing.HubChallenge.tick(mc));
		// Buff expiry and Booster Cookie warning (3.11.0).
		Health.guard("menu.effects", () -> screenTitle(mc), () -> dev.tige.coaltracker.buffs.Buffs.tick(mc, onSb));
		// Wrong gear warning (3.17.0).
		Health.guard("menu.equipment", () -> screenTitle(mc), () -> dev.tige.coaltracker.gear.Gear.tick(mc, onSb));
		if (onSb) Health.guard("menu.loadout", () -> screenTitle(mc), () -> dev.tige.coaltracker.loadout.Loadouts.tick(mc));
		// Pet upgrade timer (G40, 4.0.0-beta.36): Kat's Pet Sitter menu the player opens.
		if (onSb) Health.guard("menu.kat", () -> screenTitle(mc), () -> dev.tige.coaltracker.pets.PetUpgrades.tick(mc));
		// Progression guide (3.58.0): worn, inventory, /equipment, pets, HotM and attributes menus.
		Health.guard("menu.progression", () -> screenTitle(mc), () -> dev.tige.coaltracker.progression.Progression.tick(mc, onSb));
		// Kit viewer (4.0.0-beta.48): equipment and pets from the menus the player opens.
		if (onSb) Health.guard("menu.kit", () -> screenTitle(mc), () -> dev.tige.coaltracker.kit.Kit.tick(mc));
		if (onSb) TickGuard.run("notices.menus", "Dailies, forge and event notices", () -> {
			if (dailiesReminderTicks > 0 && --dailiesReminderTicks == 0 && Mod.cfg.dailiesReminder) {
				String r = dev.tige.coaltracker.dailies.Dailies.reminder(System.currentTimeMillis());
				if (r != null) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.DAILIES, r);
			}
			for (String line : dev.tige.coaltracker.dailies.Dailies.drainNotices()) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.DAILIES, line);
			for (String line : dev.tige.coaltracker.forge.Forge.drainNotices()) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.FORGE, line);
			for (String line : dev.tige.coaltracker.calendar.EventCalendar.drainNotices()) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.EVENT, line);
			for (String line : dev.tige.coaltracker.fishing.FishingLuck.drainNotices()) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.FISHING, line);
		});
		Health.guard("menu.sbmenu", () -> screenTitle(mc), () -> accountReader.tick(mc, Mod.cfg, Mod.PROFILE.currentId(), Mod.LOCATION.onSkyblock()));
		Health.guard("menu.hotm", () -> screenTitle(mc), () -> tickReader.tick(mc, Mod.cfg, Mod.PROFILE.currentId(), Mod.LOCATION.onSkyblock()));
		TickGuard.run("health", "Reader broke check", () -> Health.tick(mc.player != null && Mod.LOCATION.onSkyblock(), Mod.lastActivity(),
				t -> dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.READER, t)));
		if (mc.player != null && Mod.LOCATION.onSkyblock()) TickGuard.run("events", "Mining events", () -> dev.tige.coaltracker.events.MiningEvents.tick(mc, System.currentTimeMillis()));
	}

	/** Activity switch, prices and alerts, then the tracker and session for a tracked activity. */
	static void tickActivity(net.minecraft.client.Minecraft mc) {
		dev.tige.coaltracker.data.Activity activityNow = Mod.detectedActivity();
		Mod.rememberActivity(activityNow);
		boolean tracked = activityNow != null;
		// Activity framework (2.23.0): a different activity ends the session and starts a new one.
		if (tracked) switchActivity(activityNow, System.currentTimeMillis());
		if (tracked || (mc.player != null && Mod.LOCATION.onSkyblock())) TickGuard.run("prices", "Prices and price alerts", () -> {
			// Prices, price history and price alerts run anywhere on SkyBlock (2.20.0), with a
			// slower Bazaar refresh outside the tracked areas. Same public endpoint as before.
			Mod.PRICES.tick(tracked);
			if (++priceHistoryTimer >= 20 * 60) {
				priceHistoryTimer = 0;
				long freshFor = Math.max(dev.tige.coaltracker.economy.PriceManager.STALE_MS, Mod.PRICES.refreshSeconds(tracked) * 1000L + 60_000);
				Mod.PRICE_HISTORY.maybeRecord(System.currentTimeMillis(), Mod.PRICES, freshFor);
			}
			// Auction House alerts (3.52.0, E16): keep the public lowest-BIN listing about an hour fresh,
			// only while such an alert exists. A failed read waits 10 minutes before the next try.
			if (dev.tige.coaltracker.economy.PriceAlerts.anyAh(Mod.cfg.priceAlerts) && Mod.cfg.priceAlertsAuctions) {
				var ah = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS;
				long nowMs = System.currentTimeMillis();
				if (!ah.fresh(nowMs) && !ah.running() && nowMs - ahAlertTryAt > 10 * 60_000L) {
					ahAlertTryAt = nowMs;
					ah.refresh(ok -> {});
				}
			}
			java.util.List<String> alerts = Mod.PRICE_ALERTS.check(Mod.cfg.priceAlerts, Mod.PRICES.bazaar, dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS);
			if (mc.player != null) for (String line : alerts) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.PRICE, line);
		});
		if (!tracked) return;
		TickGuard.core("tracker", "Tracker", () -> Mod.TRACKER.tick(mc, Mod.cfg));
		Health.guard("menu.stash", () -> screenTitle(mc), () -> stashMenu.tick(mc, Mod.TRACKER));
		TickGuard.core("sessions", "Sessions", () -> Mod.sessions.tick(System.currentTimeMillis(), Mod.LOCATION.area()));
		TickGuard.run("routes.follow", "Route stats", () -> {
			if (mc.player != null && Mod.ROUTES.following() != null) {
				long items = 0;
				for (long u : Mod.TRACKER.session.units) items += u;
				Mod.HEATMAP.route(Mod.ROUTES.following().name, Mod.ROUTES.following().points);
				Mod.ROUTES.tickFollowing(Mod.TRACKER.session.activeMs, Mod.TRACKER.session.coins, items);
			}
		});
	}

	/** Route waypoint keys (3.4.0): 1 next, -1 previous, 0 add or remove the looked-at block. Purely local. */
	static void waypointKey(net.minecraft.client.Minecraft mc, int what) {
		if (mc.player == null) return;
		if (what == 0) {
			int[] b = lookedAtBlock(mc);
			if (b == null) {
				mc.player.sendOverlayMessage(Component.literal("§cLook at a block to add it as a waypoint."));
				return;
			}
			dev.tige.coaltracker.routes.RouteBook.Toggled t = Mod.ROUTES.toggleBlock(b[0], b[1], b[2], Mod.LOCATION.area());
			mc.player.sendOverlayMessage(Component.literal(t.number() < 0 ? "§c" + t.route().name + " is full."
					: t.added() ? "§aAdded waypoint " + t.number() + " to " + t.route().name + " §7(" + b[0] + ", " + b[1] + ", " + b[2] + ")"
					: "§eRemoved waypoint " + t.number() + " from " + t.route().name));
			return;
		}
		dev.tige.coaltracker.routes.Route r = Mod.ROUTES.following();
		if (r == null || r.points.isEmpty()) {
			mc.player.sendOverlayMessage(Component.literal("§7Not following a route."));
			return;
		}
		if (what > 0) Mod.ROUTES.next();
		else Mod.ROUTES.previous();
		mc.player.sendOverlayMessage(Component.literal("§f" + r.name + ": waypoint " + (Mod.ROUTES.current() + 1) + " of " + r.points.size()));
	}
}
