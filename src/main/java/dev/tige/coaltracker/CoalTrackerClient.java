package dev.tige.coaltracker;

import dev.tige.coaltracker.command.Commands;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.efficiency.GameSignals;
import net.minecraft.network.chat.Component;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.routes.RouteRenderer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import dev.tige.coaltracker.storage.LifetimeStore;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.SessionManager;
import net.fabricmc.loader.api.FabricLoader;
import dev.tige.coaltracker.tracking.SackMessages;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import dev.tige.coaltracker.health.Health;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.tige.coaltracker.ClientTick.*;

/** Entry point. Loads settings and totals, then connects game events to the mod's services. */
public class CoalTrackerClient implements ClientModInitializer {
	// Chat lines about the material stash (seen in Tige's captures, 2026-11-14).
	static final Pattern STASH_COUNT = Pattern.compile("You have ([\\d,]+) materials? stashed away!");
	static final Pattern STASH_STILL = Pattern.compile("You still have ([\\d,]+) materials? totalling");
	static final Pattern STASH_PICKUP = Pattern.compile("You picked up ([\\d,]+) items? from your material stash!");
	static final String STASH_PICKUP_ALL = "You picked up all items from your material stash!";
	static final dev.tige.coaltracker.ticks.TickReader tickReader = new dev.tige.coaltracker.ticks.TickReader();
	static dev.tige.coaltracker.storage.CollectionStore collectionStore;
	static final int GLFW_KEY_M = 77;
	static KeyMapping dashboardKey, nextWaypointKey, previousWaypointKey, addWaypointKey, hitboxKey, fullbrightKey;
	/** True until the first world join after connecting; that join starts a new session. */
	static boolean freshConnection = true;
	/** Efficiency thresholds from the config, refreshed once a second. */
	static volatile dev.tige.coaltracker.efficiency.EfficiencySettings effSettings = dev.tige.coaltracker.efficiency.EfficiencySettings.DEFAULTS;

	@Override
	public void onInitializeClient() {
		// Save backups (3.27.0): a staged restore and the daily / pre-update backup run before any save is read.
		dev.tige.coaltracker.backup.Backups.startup(FabricLoader.getInstance().getGameDir(), FabricLoader.getInstance().getConfigDir(),
				FabricLoader.getInstance().getModContainer("coaltracker").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
		Mod.cfg = Config.load();
		Mod.cfg.applyTheme();
		dev.tige.coaltracker.menus.CursorKeeper.init(); // before Menus, which swaps some screens as they open
		dev.tige.coaltracker.menus.Menus.init(); // SkyCompanion menus (3.92.0)
		Mod.PROFILE.load(Mod.cfg);
		Mod.TRACKER.price = Mod.PRICES::perUnit;
		java.nio.file.Path dataDir = FabricLoader.getInstance().getConfigDir().resolve("coaltracker");
		Mod.PRICES.bazaar.loadCache(dataDir.resolve("prices.json"));
		dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.loadCache(dataDir.resolve("ah-prices.json"));
		dev.tige.coaltracker.accessories.Accessories.init(dataDir);
		dev.tige.coaltracker.sacks.Sacks.init(dataDir);
		dev.tige.coaltracker.minions.Minions.init(dataDir);
		dev.tige.coaltracker.skills.Skills.init(dataDir);
		dev.tige.coaltracker.backpacks.StorageMemory.init(dataDir);
		// Item list (3.21.0): registered after storage memory so its search bar gets Ctrl+F first on storage menus.
		dev.tige.coaltracker.itemlist.ItemList.init(dataDir);
		dev.tige.coaltracker.itemlist.ItemPanel.init();
		dev.tige.coaltracker.spotify.Spotify.init(dataDir);
		dev.tige.coaltracker.gear.Gear.init(dataDir);
		dev.tige.coaltracker.analytics.OddSessionFile.init(dataDir);
		dev.tige.coaltracker.loadout.Loadouts.init(dataDir);
		dev.tige.coaltracker.progression.Progression.init(dataDir);
		dev.tige.coaltracker.kit.Kit.init(dataDir);
		dev.tige.coaltracker.dailies.Dailies.init(dataDir);
		dev.tige.coaltracker.pets.Pets.init(dataDir);
		dev.tige.coaltracker.pets.PetUpgrades.init(dataDir);
		dev.tige.coaltracker.slayer.SlayerFragments.init(dataDir);
		dev.tige.coaltracker.drops.RareDrops.init(dataDir);
		dev.tige.coaltracker.gui.NewDots.init(dataDir);
		dev.tige.coaltracker.gui.PageMemory.init(dataDir);
		dev.tige.coaltracker.forge.Forge.init(dataDir);
		dev.tige.coaltracker.calendar.EventCalendar.init(dataDir);
		dev.tige.coaltracker.mayor.Mayors.init(dataDir);
		Mod.FIESTA.electionSaysFiesta = () -> dev.tige.coaltracker.mayor.Mayors.fiestaThisTerm(System.currentTimeMillis());
		dev.tige.coaltracker.fishing.FishingLuck.init(dataDir);
		tickReader.init(dataDir);
		Health.init(dataDir, FabricLoader.getInstance().getModContainer("coaltracker")
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
		dev.tige.coaltracker.health.CheckList.init(dataDir, Health.version());
		Mod.PRICE_HISTORY.load(dataDir.resolve("price-history.json"));
		collectionStore = new dev.tige.coaltracker.storage.CollectionStore(dataDir.resolve("collections.json"));
		collectionStore.sessionUuid = () -> Mod.sessions == null ? null : Mod.sessions.uuid();
		collectionStore.sessionUnits = () -> Mod.sessions == null || Mod.sessions.uuid() == null ? null : Mod.TRACKER.session.units.clone();
		collectionStore.setProfile(Mod.PROFILE.currentId(), Mod.PROFILE.legacyId());
		collectionStore.loadAsync();
		Mod.collections = collectionStore;
		Mod.CW.setProfile(Mod.PROFILE.currentId(), Mod.PROFILE.legacyId());
		Mod.CW.load(dataDir);
		Mod.ROUTES.load(dataDir.resolve("routes.json"));
		Mod.UTILS.learnedCooldownMs = Mod.cfg.abilityCooldownMs;
		Mod.UTILS.onCooldownLearned = () -> {
			Mod.cfg.abilityCooldownMs = Mod.UTILS.learnedCooldownMs;
			Mod.cfg.save();
		};
		Mod.UTILS.onCast = Mod.ABILITY::onCast;
		Mod.UTILS.onNoMana = Mod.ABILITY::onNoMana;
		Mod.UTILS.onDrillHeld = dev.tige.coaltracker.hud.CooldownOverlay::onDrillHeld;
		Mod.TRACKER.onGain = Mod.BUS::post;
		Mod.lifetimeStore = new LifetimeStore(LifetimeStore.defaultPath());
		Mod.lifetimeStore.load(Mod.TRACKER.lifetime);
		Mod.lifetimeStore.loadActivities(Mod.TRACKER.activityLifetime);
		if (Mod.PROFILE.current() != null) {
			String pid = Mod.PROFILE.currentId();
			Mod.lifetimeStore.loadProfile(pid, Mod.TRACKER.profileLifetime, pid.equals(Mod.PROFILE.legacyId()), Mod.TRACKER.lifetime);
		}
		String version = FabricLoader.getInstance().getModContainer("coaltracker")
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
		Mod.sessionSink = new SessionStorage(FabricLoader.getInstance().getConfigDir().resolve("coaltracker").resolve("sessions"));
		Mod.sessions = new SessionManager(Mod.TRACKER, Mod.sessionSink, version);
		Mod.sessions.blocksMined = Mod.BLOCKS::total;
		Mod.sessions.heatmap = Mod.HEATMAP::toJson;
		Mod.sessions.chests = dev.tige.coaltracker.chests.ChestLoot::toJson;
		Mod.sessions.events = () -> dev.tige.coaltracker.events.MiningEvents.toJson(Mod.sessions.startedAt(), System.currentTimeMillis());
		Mod.sessions.currentProfile = () -> Mod.PROFILE.current() == null ? null : Mod.PROFILE.current().toJson();
		// Efficiency analyzer: follows the session's life, reads signals each tick, logs changes to captures.
		Mod.FISHING.endMinutes = () -> Mod.cfg.fishingEndMinutes;
		Mod.FORAGING.endMinutes = () -> Mod.cfg.foragingEndMinutes;
		Mod.FORAGING.areas = () -> Mod.cfg.foragingAreas;
		dev.tige.coaltracker.slayer.Slayer.init();
		dev.tige.coaltracker.dungeons.Dungeons.init(dataDir);
		dev.tige.coaltracker.diana.Diana.init();
		Mod.sessions.activityPart = a -> a == dev.tige.coaltracker.data.Activity.FISHING ? Mod.FISHING.toJson()
				: a == dev.tige.coaltracker.data.Activity.FORAGING ? Mod.FORAGING.toJson()
				: a == dev.tige.coaltracker.data.Activity.SLAYER ? Mod.SLAYER.toJson()
				: a == dev.tige.coaltracker.data.Activity.DIANA ? Mod.DIANA.toJson()
				: a == dev.tige.coaltracker.data.Activity.DUNGEONS ? Mod.DUNGEONS.toJson() : null;
		Mod.sessions.onBegin = wall -> {
			if (Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.FISHING) Mod.FISHING.startSession(wall);
			else Mod.FISHING.endSession();
			if (Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.FORAGING) Mod.FORAGING.startSession(wall);
			else Mod.FORAGING.endSession();
			if (Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.SLAYER) {
				Mod.SLAYER.startSession(wall);
				dev.tige.coaltracker.slayer.Slayer.onSessionStart();
			} else Mod.SLAYER.endSession();
			if (Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.DUNGEONS) Mod.DUNGEONS.startSession(wall);
			else Mod.DUNGEONS.endSession();
			if (Mod.sessions.activity() == dev.tige.coaltracker.data.Activity.DIANA) {
				Mod.DIANA.startSession(wall);
				dev.tige.coaltracker.diana.Diana.onSessionStart();
			} else Mod.DIANA.endSession();
			// Goal time-left averages read the saved sessions; the one that just ended was queued for saving first.
			if (Mod.sessionSink instanceof SessionStorage st) Mod.HISTORY.reload(st, true);
			Mod.ACTIVITY.startSession(GameSignals.now(), wall);
			Mod.ABILITY.startSession(GameSignals.now());
			Mod.FIESTA.startSession(wall);
			dev.tige.coaltracker.chests.ChestLoot.TRACKER.reset();
			dev.tige.coaltracker.coleweight.CwLive.newSession();
			dev.tige.coaltracker.upgrade.Upgrades.GEAR.reset();
			dev.tige.coaltracker.pets.Pets.newSession();
		};
		Mod.sessions.onEnd = wall -> {
			Mod.ACTIVITY.endSession(GameSignals.now());
			Mod.ABILITY.endSession(GameSignals.now());
			Mod.FIESTA.endSession(wall);
		};
		Mod.FIESTA.confirmedTerm = Mod.cfg.fiestaConfirmedTerm;
		Mod.sessions.fiesta = () -> Mod.FIESTA.toJson(System.currentTimeMillis(), Mod.cfg.fiestaAnalyzer);
		Mod.sessions.ability = () -> Mod.ABILITY.hasData()
				? Mod.ABILITY.toJson(Mod.UTILS.learnedCooldownMs, Mod.TRACKER.session.coins, Mod.ACTIVITY.blocks()) : null;
		// Pet tracker (3.38.0): time and XP per pet in this session, any activity.
		Mod.sessions.pets = dev.tige.coaltracker.pets.Pets.TRACKER::sessionJson;
		Mod.sessions.gear = () -> dev.tige.coaltracker.upgrade.Upgrades.GEAR.toJson(new java.util.LinkedHashMap<>(Mod.BLOCKS.byBlock()));
		Mod.ACTIVITY.settings = () -> effSettings;
		Mod.ACTIVITY.log = line -> DebugCapture.log("activity", line);
		Mod.ACTIVITY.method = () -> Mod.sessions == null ? dev.tige.coaltracker.data.MiningMethod.UNLABELED : Mod.sessions.method();
		Mod.sessions.efficiency = () -> {
			long items = 0;
			for (long u : Mod.TRACKER.session.units) items += u;
			return dev.tige.coaltracker.efficiency.EfficiencyJson.build(Mod.ACTIVITY, GameSignals.now(), items, Mod.TRACKER.session.coins,
					Mod.cfg.efficiency(), Mod.cfg.effStoreTimeline);
		};
		Mod.BUS.subscribe(dev.tige.coaltracker.core.Events.CollectionGain.class,
				g -> Mod.ACTIVITY.onGain(GameSignals.now(), g.units(), g.coins()));
		Mod.BUS.subscribe(dev.tige.coaltracker.core.Events.CollectionGain.class,
				g -> Mod.FIESTA.onGain(g.material(), g.units(), g.coins(), System.currentTimeMillis()));
		Mod.BUS.subscribe(dev.tige.coaltracker.core.Events.CollectionGain.class,
				g -> dev.tige.coaltracker.coleweight.CwLive.onMaterialGain(g.material(), g.units()));
		Mod.sessions.coleweight = () -> dev.tige.coaltracker.coleweight.CwLive.sessionJson(Mod.TRACKER.session.units, Mod.TRACKER.session.activeMs);
		Mod.sessions.priceMode = () -> Mod.cfg.priceMode.name();
		Mod.sessions.priceSourceOf = m -> Mod.PRICES.modeFor(m).name();
		Mod.sessions.bazaarTaxPercent = () -> Mod.cfg.bazaarTaxPercent;
		Mod.sessions.pricesFetchedAt = Mod.PRICES.bazaar::fetchedAt;
		// M26: NPC prices from the items list already downloaded for sacks (no new request).
		Mod.PRICES.setLiveNpc(id -> dev.tige.coaltracker.sacks.Sacks.index().npc(id));
		Mod.sessions.npcPerUnitOf = Mod.PRICES::npcPerUnit;
		Mod.sessions.followingRoute = () -> Mod.ROUTES.following() == null ? null : Mod.ROUTES.following().name;
		// Sessions left "in progress" by a crash are marked interrupted before anything new is saved.
		((SessionStorage) Mod.sessionSink).recoverInterrupted();
		Mod.HISTORY.reload((SessionStorage) Mod.sessionSink, true); // goals need the saved sessions for their average rate
		// Session recap (2.17.0): straight to chat when you stopped the session or it idled out while you
		// were there; a session ended by leaving is shown as "Last session" the next time you join.
		Mod.sessions.onFinished = (record, seen) -> {
			dev.tige.coaltracker.gui.NewDots.mark(dev.tige.coaltracker.gui.Pages.Page.HISTORY, record.has("activity") ? record.get("activity").getAsString() : null); // NV3
			dev.tige.coaltracker.discord.Discord.onSessionFinished(record); // Discord summary (3.35.0)
			if (!seen || !Mod.cfg.recapInChat) return;
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (mc.player == null) return;
			dev.tige.coaltracker.analytics.SessionSummary s = dev.tige.coaltracker.analytics.SessionSummary.fromJson(record);
			if (s.activeMs() < dev.tige.coaltracker.analytics.Recap.MIN_CHAT_MS) return;
			for (String line : dev.tige.coaltracker.analytics.RecapLive.lines("Session recap", s)) mc.player.sendSystemMessage(Component.literal(line));
			Mod.cfg.lastRecapShownId = s.id();
			Mod.cfg.save();
		};
		Mod.sessions.autoStartAfterStop = () -> Mod.cfg.autoStartAfterStop;
		dev.tige.coaltracker.discord.Discord.init();
		Mod.sessions.idleEndMinutes = () -> Mod.cfg.sessionIdleEndMinutes;
		Mod.sessions.start(System.currentTimeMillis());

		// Hypixel fires JOIN on every warp and lobby swap, and DISCONNECT only when you really leave.
		// A session starts when you connect and survives warps (unless resetSessionOnWarp is on).
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			if (freshConnection) {
				lastRecapAfterVersion = Mod.HISTORY.version();
				lastRecapTicks = LAST_RECAP_DELAY_TICKS;
				dailiesReminderTicks = DAILIES_REMINDER_DELAY_TICKS;
			}
			Mod.FISHING.stopFishing(); // a warp or island change ends fishing (2.23.1)
			dev.tige.coaltracker.events.MiningEvents.onJoin(System.currentTimeMillis()); // events belong to one lobby (3.6.0)
			if (freshConnection || Mod.cfg.resetSessionOnWarp) Mod.sessions.start(System.currentTimeMillis());
			freshConnection = false;
			DebugCapture.log("connection", "JOIN");
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			freshConnection = true;
			Mod.CW.forgetPowder();
			Mod.sessions.end(System.currentTimeMillis());
			Mod.saveLifetime();
			collectionStore.saveCounterIfDirty();
			DebugCapture.log("connection", "DISCONNECT");
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			Mod.sessions.end(System.currentTimeMillis());
			Mod.saveLifetime();
			Mod.ROUTES.save();
			Mod.CW.saveState();
			collectionStore.saveCounterIfDirty();
			Mod.PRICES.bazaar.flushCache();
			DebugCapture.stop();
			Health.save();
			IoThread.flush(5000); // let the last save reach the disk before the game exits
		});

		ClientTickEvents.END_CLIENT_TICK.register(ClientTick::onTick);

		// Skill XP check (3.21.2): other mods may rewrite or hide the action bar before GAME sees it,
		// so the capture also reads it first, in an early ALLOW phase. Always allows; never changes anything.
		Identifier earlyRead = Identifier.fromNamespaceAndPath("coaltracker", "early_read");
		ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(earlyRead, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
		ClientReceiveMessageEvents.ALLOW_GAME.register(earlyRead, (message, overlay) -> {
			if (overlay) DebugCapture.onRawActionBar(message);
			return true;
		});

		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			DebugCapture.onMessage(message, overlay);
			// Audit A5 (3.62.0): the text is stripped once and the hover text joined and parsed at most once per message.
			final String stripped = TextUtil.strip(message.getString());
			final String trimmed = stripped.trim();
			final Hovers hovers = new Hovers(message);
			if (!overlay) {
				// Profile awareness (2.21.0): Hypixel names the profile in chat when you join SkyBlock.
				net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
				String pl = trimmed;
				var change = Health.guard("chat.profile", pl, () -> Mod.PROFILE.onChat(pl, playerId(mc), mc.getUser().getName(), System.currentTimeMillis()), null);
				if (change != null) onProfileChange(mc, change);
			}
			if (Mod.LOCATION.onSkyblock()) {
				String line = trimmed;
				if (overlay) Health.guard("bar.fuel", line, () -> Mod.UTILS.onActionBar(line));
				else Health.guard("chat.ability.used", line, () -> Mod.UTILS.onChat(line, System.currentTimeMillis()));
			}
			if (overlay) return;
			if (Mod.LOCATION.onSkyblock()) {
				// Fishing (2.23.0): catch lines, and fishing-only items going into sacks, can start fishing in any area.
				long nowF = System.currentTimeMillis();
				// Sky Mall and mining events (3.6.0): logged anywhere on SkyBlock, cut to sessions when saved.
				String raw = stripped;
				String line = trimmed;
				Health.guard("chat.events", line, () -> dev.tige.coaltracker.events.MiningEvents.onChat(raw, nowF));
				Health.guard("chat.filet.end", line, () -> dev.tige.coaltracker.buffs.Buffs.onChat(line));
				Health.guard("chat.pet", line, () -> dev.tige.coaltracker.gear.Gear.onChat(line));
				Health.guard("chat.loadout", line, () -> dev.tige.coaltracker.loadout.Loadouts.onChat(line));
				Health.guard("chat.petlevel", line, () -> dev.tige.coaltracker.pets.Pets.onChat(line));
				Health.guard("chat.kat", line, () -> dev.tige.coaltracker.pets.PetUpgrades.onChat(line));
				Health.guard("chat.hubfishing", line, () -> dev.tige.coaltracker.fishing.HubChallenge.onChat(line));
				// Bazaar-to-sack guard (AC5, 4.0.0-beta.35): a claimed buy order is remembered, and its items are
				// taken out of the next [Sacks] messages before sack health, trackers or collections read them.
				if (Health.guard("chat.bazaar.claim", line, () -> Mod.BAZAAR_CLAIMS.onChat(line, nowF), false)) {
					Health.hit("chat.bazaar.claim");
					DebugCapture.log("bazaar-claim", line);
				}
				if (line.startsWith("[Sacks]")) Health.guard("chat.bazaar.claim", line, () -> skipBazaarClaims(hovers, nowF));
				if (line.startsWith("[Sacks]")) Health.guard("chat.sacks", line, () -> sackHealth(trimmed, hovers));
				boolean caught = Health.guard("chat.fish.creature", line, () -> Mod.FISHING.onChat(line, nowF), false);
				// Foraging (3.14.0): tree gifts and the bonus drop / creature line after them.
				if (!caught && Mod.FORAGING.isForaging(nowF)) {
					boolean gift = line.contains("Tree Gift.");
					Health.guard("chat.forage.gift", line, () -> Mod.FORAGING.onChat(line, gift ? hovers.text() : null, nowF), false);
				}
				if (line.startsWith("[Sacks]") && countsCollectionsHere()) Health.guard("chat.sacks", line, () -> collectionStore.counter.onSackMessage(hovers.text(), nowF));
				if (!caught && line.startsWith("[Sacks]")) {
					long[] added = hovers.sacks().added();
					for (dev.tige.coaltracker.data.Material fm : dev.tige.coaltracker.data.MaterialRegistry.ALL) {
						if (fm.activity == dev.tige.coaltracker.data.Activity.FISHING && added[fm.index] > 0) {
							Mod.FISHING.onFishingItems(nowF);
							break;
						}
					}
				}
				// Slayer (3.36.0): quest start / slain / complete / failed, level, RNG meter and drop lines.
				// Diana (3.50.0): burrow, treasure, creature lines, and drop lines while digging. Read before slayer
				// so a "RARE DROP! You dug out ..." line is not also taken as a slayer drop.
				boolean dianaLine = Health.guard("chat.diana.burrow", line, () -> Mod.DIANA.onChat(line, nowF), false);
				if (dianaLine) dev.tige.coaltracker.diana.Diana.onLine(line);
				boolean slayerLine = !dianaLine && Health.guard("chat.slayer.start", line, () -> Mod.SLAYER.onChat(raw, nowF), false);
				if (slayerLine) dev.tige.coaltracker.slayer.Slayer.saveIfChanged();
				// Dungeons (3.37.0): end-of-run summary, deaths, and sack refills during a run.
				String sackHover = line.startsWith("[Sacks]") ? hovers.text() : null;
				Health.guard("chat.dungeon.score", line, () -> dev.tige.coaltracker.dungeons.Dungeons.onChat(line, sackHover, nowF), false);
				// Scatha pet luck (G41, 4.0.0-beta.39): a Stoneworm or Scatha spawned near you in the Crystal Hollows.
				if (Health.guard("chat.worm", line, () -> dev.tige.coaltracker.drops.RareDrops.onWormLine(line, nowF), false)) Health.hit("chat.worm");
				// Rare drop log (3.54.0): every RARE / CRAZY RARE / PET DROP line, after the trackers above counted the kill.
				if (Health.guard("chat.drop", line, () -> dev.tige.coaltracker.drops.RareDrops.onChat(line, nowF), false)) Health.hit("chat.drop");
				// Switch now, so this line's items already count in the right session.
				dev.tige.coaltracker.data.Activity act = Mod.detectedActivity();
				if (act != null) switchActivity(act, nowF);
			}
			if (!Mod.shouldRun()) return;
			// Treasure chests (3.5.0): read with leading spaces kept, since reward lines are indented.
			if (Mod.miningNow() && Mod.miningSession()) Health.guard("chat.chest", trimmed, () -> dev.tige.coaltracker.chests.ChestLoot.onChat(stripped, System.currentTimeMillis()));
			String text = trimmed;
			Matcher m;
			if ((m = STASH_PICKUP.matcher(text)).find()) {
				Health.hit("chat.stash");
				Mod.TRACKER.onStashPickup(number(m.group(1)));
				return;
			}
			if (text.contains(STASH_PICKUP_ALL)) {
				Health.hit("chat.stash");
				Mod.TRACKER.onStashPickupAll();
				return;
			}
			if ((m = STASH_STILL.matcher(text)).find() || (m = STASH_COUNT.matcher(text)).find()) {
				Health.hit("chat.stash");
				Mod.TRACKER.onStashTotal(number(m.group(1)));
				return;
			}
			if (!text.startsWith("[Sacks]")) return;
			// Added and removed items sit in separate hovers; read them together so sack
			// auto-compaction (-160 Coal, +1 Enchanted Coal) cancels out instead of counting twice.
			SackMessages.Parsed parsed = hovers.sacks();
			Mod.TRACKER.onSackGain(parsed.added());
			Mod.TRACKER.onSackRemoval(parsed.removed());
			Mod.TRACKER.onUntrackedSackItems(parsed.untracked());
			if (Mod.miningNow() && Mod.miningSession()) valueOtherDrops(parsed.untracked());
		});

		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath("coaltracker", "hud"), (g, d) -> dev.tige.coaltracker.health.Costs.draw("draw.hud", "HUD (outside cards)", () -> HudManager.draw(g, d)));
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.BEFORE_GIZMOS.register(ctx -> dev.tige.coaltracker.health.Costs.draw("draw.routes", "Route lines", () -> RouteRenderer.render(ctx)));
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.BEFORE_GIZMOS.register(ctx -> dev.tige.coaltracker.health.Costs.draw("draw.hitboxes", "Hitbox outlines", () -> dev.tige.coaltracker.hitbox.HitboxRenderer.render(ctx)));
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.BEFORE_GIZMOS.register(ctx -> dev.tige.coaltracker.health.Costs.draw("draw.wisp", "Will-o'-wisp sphere", () -> dev.tige.coaltracker.wisp.WispSphere.render(ctx)));
		dev.tige.coaltracker.wisp.WispSphere.init();
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents.END_EXTRACTION.register(dev.tige.coaltracker.light.Fullbright::onExtracted);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
				Identifier.fromNamespaceAndPath("coaltracker", "cooldown"), (g, d) -> dev.tige.coaltracker.health.Costs.draw("draw.cooldown", "Cooldown overlay", () -> dev.tige.coaltracker.hud.CooldownOverlay.draw(g, d)));
		// Booster Cookie warning and Filet countdown (3.11.0): drawn over the HUD, under menus.
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath("coaltracker", "buffs"), (g, d) -> dev.tige.coaltracker.health.Costs.draw("draw.buffs", "Cookie and buff warnings", () -> dev.tige.coaltracker.buffs.Buffs.draw(g, d)));
		// Wrong gear title (3.17.0).
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath("coaltracker", "gear"), (g, d) -> dev.tige.coaltracker.health.Costs.draw("draw.gear", "Wrong gear warning", () -> dev.tige.coaltracker.gear.Gear.draw(g, d)));

		KeyMapping.Category keys = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("coaltracker", "main"));
		dashboardKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.dashboard", GLFW_KEY_M, keys));
		// Route waypoint keys (3.4.0): ] next, [ previous, add/remove looked-at block unbound until set in Controls.
		nextWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.waypoint_next", 93, keys));
		previousWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.waypoint_previous", 91, keys));
		addWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.waypoint_add", -1, keys));
		// Hitbox outlines on/off (3.114.0): unbound until set in Controls.
		hitboxKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.hitboxes", -1, keys));
		// Fullbright on/off (FB4, 4.0.0-beta.43): unbound until set in Controls.
		fullbrightKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.fullbright", -1, keys));
		// Kit viewer (KV8, 4.0.0-beta.48): unbound until set in Controls.
		dev.tige.coaltracker.kit.Kit.key = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.kit", -1, keys));
		// Item list (3.21.0): only read inside menus, where it shows or hides the list. O by default.
		dev.tige.coaltracker.itemlist.ItemPanel.toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.coaltracker.item_list", 79, keys));

		dev.tige.coaltracker.gui.RoutePages.lookedAt = () -> lookedAtBlock(net.minecraft.client.Minecraft.getInstance());
		dev.tige.coaltracker.gui.RoutePages.clipboardIn = () -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
		dev.tige.coaltracker.gui.RoutePages.clipboardOut = t -> net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(t);
		Commands.register();

		Mod.LOG.info("SkyCompanion loaded");
	}

	/** Reach for picking waypoint blocks with the add key or the Routes page. */
	public static final double PICK_RANGE = 30;

	/** The block the player is looking at (client-side ray, up to {@link #PICK_RANGE}), or null. */
	public static int[] lookedAtBlock(net.minecraft.client.Minecraft mc) {
		if (mc.player == null) return null;
		net.minecraft.world.phys.HitResult hit = mc.player.pick(PICK_RANGE, 1.0f, false);
		if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bh) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
		net.minecraft.core.BlockPos p = bh.getBlockPos();
		return new int[]{p.getX(), p.getY(), p.getZ()};
	}

	/** Changes the session's activity (2.23.0) and notes the change in a running capture. */
	static void switchActivity(dev.tige.coaltracker.data.Activity act, long now) {
		dev.tige.coaltracker.data.Activity before = Mod.sessions.activity();
		Mod.sessions.switchActivity(act, now);
		if (before != act) DebugCapture.log("activity-switch", before.key + " -> " + act.key + " area=" + Mod.LOCATION.area());
	}

	/** Ticks after joining SkyBlock before the last-session recap, so it is not buried by join messages. */
	static final int LAST_RECAP_DELAY_TICKS = 100;
	/** The dailies reminder waits 10 s after joining, so the tab list and profile have been read. */
	static final int DAILIES_REMINDER_DELAY_TICKS = 200;
	static int dailiesReminderTicks = 0;
	static int lastRecapTicks = 0;
	static int lastRecapAfterVersion = 0;

	/** UX1 (3.111.0): one chat line, once, pointing at the first-run setup until it is done or skipped. */
	static void setupHint(net.minecraft.client.Minecraft mc) {
		if (Mod.cfg.setupDone || Mod.cfg.setupHintShown || mc.player == null) return;
		String key = dashboardKey == null ? "M" : dashboardKey.getTranslatedKeyMessage().getString();
		mc.player.sendSystemMessage(Component.literal("§6[SkyCompanion] §fPress §e" + key + "§f (or §e/skycompanion setup§f) to pick the skills you play. It takes a minute."));
		Mod.cfg.setupHintShown = true;
		Mod.cfg.save();
	}

	/** Shows the session that ended while you were away (disconnect or quit), once. */
	static void showLastRecap(net.minecraft.client.Minecraft mc) {
		if (!Mod.cfg.recapInChat) return;
		if (Mod.HISTORY.version() <= lastRecapAfterVersion) {
			lastRecapTicks = 20; // the saved sessions are still being read; look again in a second
			return;
		}
		dev.tige.coaltracker.analytics.SessionSummary s = dev.tige.coaltracker.analytics.RecapLive.lastFinished();
		if (s == null || s.id().equals(Mod.cfg.lastRecapShownId) || s.activeMs() < dev.tige.coaltracker.analytics.Recap.MIN_CHAT_MS) return;
		if (System.currentTimeMillis() - s.endedAt() > 7L * 24 * 3_600_000) return; // too old to be news
		for (String line : dev.tige.coaltracker.analytics.RecapLive.lines("Last session", s)) mc.player.sendSystemMessage(Component.literal(line));
		Mod.cfg.lastRecapShownId = s.id();
		Mod.cfg.save();
	}

	/**
	 * Moves everything kept per profile to the profile Hypixel just named (2.21.0): the running session
	 * ends and a new one starts if it belonged to another profile, and the profile's lifetime totals,
	 * goals, collection readings and Coleweight come out. A session that began before any profile was
	 * known simply takes this one.
	 */
	static void onProfileChange(net.minecraft.client.Minecraft mc, dev.tige.coaltracker.profile.ProfileService.Change change) {
		long now = System.currentTimeMillis();
		var after = change.after();
		String legacy = Mod.PROFILE.legacyId();
		String running = Mod.sessions.profileId();
		boolean restart = running != null && !running.equals(after.id);
		if (restart) Mod.sessions.end(now);
		if (change.before() != null) Mod.lifetimeStore.saveAsync(Mod.TRACKER.lifetime, change.before(), Mod.TRACKER.profileLifetime);
		Mod.lifetimeStore.loadProfile(after.id, Mod.TRACKER.profileLifetime, after.id.equals(legacy), Mod.TRACKER.lifetime);
		dev.tige.coaltracker.profile.ProfileService.switchGoals(Mod.cfg, after.id);
		collectionStore.setProfile(after.id, legacy);
		Mod.CW.setProfile(after.id, legacy);
		if (restart) Mod.sessions.start(now);
		else Mod.sessions.adoptProfile(after.toJson());
		Mod.cfg.save();
		Mod.saveLifetime();
		DebugCapture.log("profile", (change.before() == null ? "first " : "switch ") + after.id + " " + after.name + " account=" + after.accountName);
		String name = Mod.PROFILE.label(after);
		String msg;
		if (change.before() == null && after.id.equals(legacy) && Mod.cfg.knownProfiles.size() == 1) {
			msg = "Tracking profile §e" + name + "§f. Your sessions, goals and totals from before are counted as this profile's.";
		} else if (after.firstSeen == after.lastSeen) {
			msg = "New profile §e" + name + "§f: its goals, collections, Coleweight and profile totals are kept separately.";
		} else {
			msg = "Now tracking profile §e" + name + "§f.";
		}
		if (mc.player != null) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.PROFILE, msg);
		else pendingProfileMessage = msg;
	}

	/** A profile message that arrived before the player existed, shown on the next tick that has one. */
	static String pendingProfileMessage = null;

	/** The open menu's title, for the feature health record when a menu reader fails. */
	static String screenTitle(net.minecraft.client.Minecraft mc) {
		var sc = mc.gui.screen();
		return sc == null ? "no menu open" : "menu \"" + dev.tige.coaltracker.core.Menus.title(sc).trim() + "\"";
	}

	/**
	 * Other drops (3.48.0): items in a [Sacks] message that are not tracked materials (Starfall, Sludge Juice,
	 * Treasurite, Glacite Jewel...) are valued by name at today's Bazaar (or NPC) price and counted as session
	 * coins. Names the item list does not know, or items with no price, are left as they were (untracked).
	 */
	static void valueOtherDrops(java.util.Map<String, Long> items) {
		for (java.util.Map.Entry<String, Long> e : items.entrySet()) {
			String id = dev.tige.coaltracker.sacks.Sacks.index().idFor(e.getKey());
			if (id == null) id = dev.tige.coaltracker.slayer.Slayer.idOf(e.getKey());
			if (id == null) continue;
			double each = dev.tige.coaltracker.slayer.Slayer.priceOfId(id);
			if (each > 0) Mod.TRACKER.addOtherDrop(e.getKey(), e.getValue(), each * e.getValue());
		}
	}

	/**
	 * Bazaar-to-sack guard (AC5): takes items claimed from Bazaar orders out of this [Sacks] message, so
	 * every reader after this sees only what was collected, and says what was left out.
	 */
	static void skipBazaarClaims(Hovers hovers, long now) {
		dev.tige.coaltracker.tracking.BazaarClaims.Result r = hovers.skipClaims(now);
		if (!r.any()) return;
		String items = dev.tige.coaltracker.tracking.BazaarClaims.describe(r.skipped());
		DebugCapture.log("bazaar-skip", "not counted: " + items);
		dev.tige.coaltracker.toasts.Toasts.notify(net.minecraft.client.Minecraft.getInstance(), dev.tige.coaltracker.toasts.ToastKind.BAZAAR,
				"Not counted: " + items + " claimed from the Bazaar into your sacks");
	}

	/** Feature health (3.18.0): a [Sacks] line counts as read when its hover gives at least one item. */
	static void sackHealth(String line, Hovers hovers) {
		SackMessages.Parsed p = hovers.sacks();
		// A message that held only a Bazaar claim (AC5) was still read correctly.
		boolean any = !p.untracked().isEmpty() || hovers.claimsSkipped();
		for (long v : p.added()) any |= v != 0;
		for (long v : p.removed()) any |= v != 0;
		if (any) Health.hit("chat.sacks");
		else Health.odd("chat.sacks", line + " | hover: " + hovers.text());
	}

	/** A chat message's hover text, joined and [Sacks]-parsed only when first asked for (audit A5). */
	static final class Hovers {
		private final Component message;
		private String text;
		private SackMessages.Parsed sacks;
		private dev.tige.coaltracker.tracking.BazaarClaims.Result claims;

		Hovers(Component message) {
			this.message = message;
		}

		String text() {
			if (text == null) text = String.join("\n", TextUtil.distinctHovers(message));
			return text;
		}

		/**
		 * Takes Bazaar-claimed items out of this [Sacks] message's hover (AC5), once; {@link #text()} and
		 * {@link #sacks()} give the rest from then on.
		 */
		dev.tige.coaltracker.tracking.BazaarClaims.Result skipClaims(long now) {
			if (claims == null) {
				claims = Mod.BAZAAR_CLAIMS.strip(text(), now);
				text = claims.text();
				sacks = null;
			}
			return claims;
		}

		/** True when Bazaar-claimed items were taken out of this message. */
		boolean claimsSkipped() {
			return claims != null && claims.any();
		}

		SackMessages.Parsed sacks() {
			if (sacks == null) sacks = SackMessages.parse(text());
			return sacks;
		}
	}

	/** The player's UUID without dashes, the id Coleweight's site looks players up by. */
	public static String playerId(net.minecraft.client.Minecraft mc) {
		java.util.UUID id = mc.getUser().getProfileId();
		return id == null ? null : id.toString().replace("-", "");
	}

	static long number(String digits) {
		return Long.parseLong(digits.replace(",", ""));
	}
}
