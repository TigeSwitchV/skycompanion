package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import dev.tige.coaltracker.gui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Owns the HUD elements: rebuilds their text a few times a second on the game tick, and
 * paints the ready-made models each frame at each element's saved place and size.
 */
public final class HudManager {
	private HudManager() {}

	public static final HudElement SUMMARY = new HudElement("summary", "Tracker", 4, 4, true, HudText::summary);
	/** Pickaxe ability cooldown (2.22.0). Can show outside the mining areas when "everywhere" is on. */
	/** Dailies checklist (3.7.0). Shows anywhere on SkyBlock while Config.dailiesEverywhere is on, else only on the private island. */
	public static final HudElement DAILIES = new HudElement("dailies", "Dailies", 4, 280, true, dev.tige.coaltracker.dailies.Dailies::hud);
	/** Buff timers (3.11.0). Shows anywhere on SkyBlock, like the dailies. */
	public static final HudElement BUFFS = new HudElement("buffs", "Buffs", 300, 290, true, dev.tige.coaltracker.buffs.Buffs::hud);
	public static final HudElement COOLDOWN = new HudElement("cooldown", "Ability Cooldown", 160, 260, true, HudText::cooldown);
	/** Spotify Now playing (3.22.0). Shows anywhere, on the islands picked in the Spotify page, while a song plays. */
	public static final HudElement SPOTIFY = new HudElement("spotify", "Spotify", 160, 4, true, dev.tige.coaltracker.spotify.SpotifyHud::lines);
	/** Pet tracker (3.38.0). Off by default; shows anywhere on SkyBlock while a pet below max level is out. */
	public static final HudElement PETS = new HudElement("pets", "Pet", 300, 330, false, dev.tige.coaltracker.pets.Pets::hud);
	/** Mayor perks (3.42.0). On by default, but only on the private island unless Config.mayorEverywhere is on (Tige's choice). */
	public static final HudElement MAYOR = new HudElement("mayor", "Mayor", 300, 4, true, dev.tige.coaltracker.mayor.Mayors::hud);
	/** Toast notifications (V2, 3.44.0). The placement is where the stack sits; the editor shows a sample toast there. */
	/** Server card (3.60.0): FPS, ping, TPS and lobby day in one row. On by default; shows anywhere on SkyBlock. */
	public static final HudElement SERVER = new HudElement("server", "Server", -1, 4, true, dev.tige.coaltracker.server.ServerHud::lines);
	public static final HudElement TOASTS = new HudElement("toasts", "Toasts", -1, 36, true, () -> List.of());
	public static final List<HudElement> ELEMENTS = List.of(
			SUMMARY,
			new HudElement("collection", "Collection", 4, 120, false, HudText::collection),
			new HudElement("profit", "Profit", 4, 170, false, HudText::profit),
			new HudElement("stats", "Mining Stats", 160, 120, false, HudText::stats_),
			new HudElement("timer", "Session Timer", 160, 170, false, HudText::timer),
			new HudElement("utilities", "Utilities", 160, 190, false, HudText::utilities),
			new HudElement("efficiency", "Efficiency", 300, 120, false, HudText::efficiency),
			new HudElement("goal", "Pinned Goal", 300, 200, false, HudText::goal),
			new HudElement("coleweight", "Coleweight", 300, 230, false, HudText::coleweight),
			new HudElement("ability", "Ability Usage", 160, 230, false, HudText::abilityUsage),
			new HudElement("fishing", "Fishing", 4, 230, true, HudText::fishing),
			new HudElement("foraging", "Foraging", 4, 230, true, HudText::foraging),
			new HudElement("slayer", "Slayer", 4, 230, true, HudText::slayer),
			new HudElement("dungeons", "Dungeons", 4, 230, true, HudText::dungeons),
			new HudElement("diana", "Diana", 4, 230, true, HudText::diana),
			new HudElement("luck", "Fishing Luck", 160, 290, false, dev.tige.coaltracker.fishing.FishingLuck::hud),
			new HudElement("chests", "Treasure Chests", 300, 260, true, dev.tige.coaltracker.chests.ChestLoot::hud),
			DAILIES,
			BUFFS,
			PETS,
			MAYOR,
			COOLDOWN,
			SPOTIFY,
			SERVER,
			TOASTS);

	/** Elements that only make sense in a mining session; they stay empty in other activities (2.23.0). */
	private static final java.util.Set<String> MINING_ONLY = java.util.Set.of("stats", "utilities", "efficiency", "coleweight", "ability", "chests");

	private static final int REBUILD_EVERY_TICKS = 5;
	/** Low-FPS mode (PF6): once a second instead of four times. */
	private static final int REBUILD_LOW_FPS_TICKS = 20;
	private static volatile Map<String, HudModel> models = Map.of();
	private static int countdown = 0;

	/** True for a card of a skill the player hid in the first-run setup (UX1, 3.111.0). */
	static boolean hiddenBySetup(HudElement e) {
		return dev.tige.coaltracker.gui.Pages.hiddenSkill(dev.tige.coaltracker.gui.Pages.hudSkill(e.id));
	}

	public static HudElement byId(String id) {
		for (HudElement e : ELEMENTS) if (e.id.equalsIgnoreCase(id)) return e;
		return null;
	}

	/** The layout the HUD editor is working on (3.34.0), or null outside the editor. */
	static String editLayout = null;
	private static String lastLive = HudLayouts.ANYWHERE;

	/** The layout that should be live now: the running session's activity while one is tracked here, else Anywhere (3.34.0). */
	public static String liveLayout() {
		dev.tige.coaltracker.data.Activity running = null;
		if (Mod.cfg.enabled && Mod.shouldRun()) running = Mod.sessions != null ? Mod.sessions.activity() : Mod.detectedActivity();
		return HudLayouts.liveKey(Mod.cfg.hudPerActivity, running);
	}

	/** The layout placements are read from and written to: the one being edited, else the live one. */
	public static String layoutKey() {
		return editLayout != null ? editLayout : lastLive;
	}

	/** The saved placement of an element in the current layout, created from its defaults the first time. */
	public static HudPlacement placement(HudElement e) {
		Config cfg = Mod.cfg;
		String key = layoutKey();
		java.util.Map<String, HudPlacement> layout = HudLayouts.layout(cfg, key);
		HudPlacement p = layout.get(e.id);
		if (p == null) {
			// In Anywhere the tracker keeps the position it had before elements existed.
			p = e == SUMMARY && HudLayouts.ANYWHERE.equals(key) ? new HudPlacement(cfg.hudX, cfg.hudY, 1f, true)
					: new HudPlacement(e.defaultX, e.defaultY, 1f, e.defaultVisible);
			if (e == TOASTS && p.x < 0) p.x = toastsDefaultX(); // top right
			if (e == SERVER && p.x < 0) p.x = serverDefaultX(); // top centre
			layout.put(e.id, p);
		}
		return p;
	}

	/** Top right: the Toasts element's first place, from the screen width (a 1280x720 window at GUI scale 3 before the game is up). */
	static int toastsDefaultX() {
		Minecraft mc = Minecraft.getInstance();
		int w = mc == null ? 427 : mc.getWindow().getGuiScaledWidth();
		return Math.max(4, w - dev.tige.coaltracker.toasts.Toasts.WIDTH - 4);
	}

	/** Top centre for the Server card, from the screen width and the card's sample width. */
	static int serverDefaultX() {
		Minecraft mc = Minecraft.getInstance();
		int w = mc == null ? 427 : mc.getWindow().getGuiScaledWidth();
		int card;
		try {
			card = dev.tige.coaltracker.server.ServerHud.card(true).width();
		} catch (RuntimeException | LinkageError e) {
			card = 200; // no font yet (tests)
		}
		return Math.max(4, (w - card) / 2);
	}

	/** True while the Server card is switched on and would draw (on SkyBlock); only then is ping asked (3.110.0). */
	public static boolean serverCardShows() {
		return Mod.cfg.enabled && Mod.LOCATION.onSkyblock() && placement(SERVER).visible;
	}

	/** Moves an element. The tracker's Anywhere place is also kept in the old settings, for older versions. */
	public static void moveTo(HudElement e, int x, int y) {
		HudPlacement p = placement(e);
		p.x = x;
		p.y = y;
		if (e == SUMMARY && HudLayouts.ANYWHERE.equals(layoutKey())) {
			Mod.cfg.hudX = x;
			Mod.cfg.hudY = y;
		}
	}

	/** Puts an element of the current layout back at its default place. */
	public static void reset(HudElement e) {
		String key = layoutKey();
		if (e == TOASTS) {
			HudPlacement p = placement(e);
			p.x = toastsDefaultX();
			p.y = e.defaultY;
			p.scale = 1f;
			return;
		}
		HudLayouts.layout(Mod.cfg, key).remove(e.id);
		if (e == SERVER) placement(e); // comes back at top centre
		if (e == SUMMARY && HudLayouts.ANYWHERE.equals(key)) {
			Mod.cfg.hudX = e.defaultX;
			Mod.cfg.hudY = e.defaultY;
		}
	}

	private static boolean editing(Minecraft mc) {
		return mc.gui.screen() instanceof HudEditScreen;
	}

	/** Called every client tick. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) {
			dev.tige.coaltracker.spotify.Spotify.setWanted(false);
			return;
		}
		dev.tige.coaltracker.toasts.Toasts.tick(mc);
		// Spotify is only asked while its card could show
		dev.tige.coaltracker.spotify.Spotify.setWanted(placement(SPOTIFY).visible && dev.tige.coaltracker.spotify.SpotifyHud.inScope());
		String live = liveLayout();
		if (!live.equals(lastLive)) {
			// Activity changed: switch layout and rebuild at once, so cards hidden in the new layout vanish now
			lastLive = live;
			countdown = 0;
		}
		if (--countdown > 0) return;
		countdown = dev.tige.coaltracker.health.LowFps.on() ? REBUILD_LOW_FPS_TICKS : REBUILD_EVERY_TICKS;
		rebuild(mc);
	}

	/** Rebuilds the HUD text now (after a setting changes, so the change shows at once). */
	public static void rebuild(Minecraft mc) {
		boolean all = editing(mc);
		boolean cards = Mod.cfg.hudStyle == Config.HudStyle.CARDS;
		int step = mc.font.lineHeight + 1;
		Map<String, HudModel> next = new HashMap<>();
		for (HudElement e : ELEMENTS) {
			if (!all && !placement(e).visible) continue;
			if (hiddenBySetup(e)) continue; // a skill hidden in the first-run setup (UX1, 3.111.0), editor included
			boolean hidden = !all && MINING_ONLY.contains(e.id) && !Mod.miningSession();
			if (e == TOASTS) {
				// Live toasts are drawn by Toasts itself; the editor gets a sample card of the same size to drag
				if (all) {
					CardModel.Simple card = new CardModel.Simple("Toasts", List.of(new CardModel.Line("§7Notices slide in here", false, 0, 0)),
							dev.tige.coaltracker.toasts.Toasts.WIDTH, dev.tige.coaltracker.toasts.Toasts.height(1));
					next.put(e.id, new HudModel(new String[]{"Toasts", "§7Notices slide in here"}, card.width(), card.height(), card));
				}
				continue;
			}
			if (e == SPOTIFY) {
				if (cards) {
					CardModel.Music card = dev.tige.coaltracker.spotify.SpotifyHud.card(all);
					if (card != null) next.put(e.id, new HudModel(new String[]{""}, card.width(), card.height(), card));
					continue;
				}
				if (all && e.lines().isEmpty()) {
					next.put(e.id, new HudModel(new String[]{"§aNow playing", "§7Shows while Spotify plays"}, Ui.width("Shows while Spotify plays", Ui.Weight.REGULAR), 2 * step));
					continue;
				}
			}
			if (cards && e == SERVER) {
				CardModel.Pills card = dev.tige.coaltracker.server.ServerHud.card(all && !Mod.LOCATION.onSkyblock());
				next.put(e.id, new HudModel(new String[]{""}, card.width(), card.height(), card));
				continue;
			}
			if (cards && e == SUMMARY && !hidden) {
				CardModel.Tracker card = HudText.trackerCard();
				next.put(e.id, new HudModel(new String[]{""}, card.width(), card.height(), card));
				continue;
			}
			List<String> lines = hidden ? List.of() : e.lines();
			if (cards && !lines.isEmpty()) {
				CardModel.Simple card = HudCards.simple(lines, dev.tige.coaltracker.gui.Icons.on() ? dev.tige.coaltracker.gui.IconBook.hud(e.id, lines.get(0)) : null,
						HudText.cardSpark(e.id));
				next.put(e.id, new HudModel(lines.toArray(new String[0]), card.width(), card.height(), card));
				continue;
			}
			int w = 0;
			for (String l : lines) w = Math.max(w, Ui.width(l, Ui.Weight.REGULAR));
			next.put(e.id, new HudModel(lines.toArray(new String[0]), w, lines.size() * step));
		}
		models = next;
	}

	static HudModel model(HudElement e) {
		return models.getOrDefault(e.id, HudModel.EMPTY);
	}

	/** An element's rectangle {x0, y0, x1, y1} on screen, after scaling. */
	static int[] box(HudElement e) {
		HudModel m = model(e);
		HudPlacement p = placement(e);
		return new int[]{p.x, p.y, p.x + Math.round(m.width() * p.scale), p.y + Math.round(m.height() * p.scale)};
	}

	/** Dailies card scope (3.39.0, DL8): anywhere on SkyBlock while Config.dailiesEverywhere is on, else only on the private island. */
	static boolean dailiesInScope() {
		return dailiesInScope(Mod.LOCATION.onSkyblock(), Mod.LOCATION.area(), Mod.cfg.dailiesEverywhere);
	}

	static boolean dailiesInScope(boolean onSkyblock, String area, boolean everywhere) {
		if (!onSkyblock) return false;
		return everywhere || (area != null && area.contains("Private Island"));
	}

	public static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		boolean editing = editing(mc);
		boolean area = Mod.cfg.enabled && Mod.shouldRunForDraw();
		boolean dailiesOut = dailiesInScope();
		boolean mayorOut = dailiesInScope(Mod.LOCATION.onSkyblock(), Mod.LOCATION.area(), Mod.cfg.mayorEverywhere);
		boolean onSb = Mod.cfg.enabled && Mod.LOCATION.onSkyblock();
		boolean spotify = dev.tige.coaltracker.spotify.SpotifyHud.inScope();
		boolean toasts = dev.tige.coaltracker.toasts.Toasts.any();
		if (!editing && !area && !CooldownOverlay.inScope() && !dailiesOut && !mayorOut && !onSb && !spotify && !toasts) return;

		int step = mc.font.lineHeight + 1;
		for (HudElement e : ELEMENTS) {
			HudPlacement p = placement(e);
			if (!p.visible && !editing) continue;
			if (hiddenBySetup(e)) continue;
			if (e == TOASTS && !editing) {
				if (toasts) dev.tige.coaltracker.toasts.Toasts.draw(g, p);
				continue;
			}
			if (e == SERVER) {
				if (!editing && !onSb) continue; // anywhere on SkyBlock (3.60.0)
			} else if (e == SPOTIFY) {
				if (!editing && !spotify) continue;
			} else if (e == DAILIES) {
				if (!editing && !dailiesOut) continue; // own scope: everywhere, or only the private island (3.39.0)
			} else if (e == MAYOR) {
				if (!editing && !mayorOut) continue; // private island only unless "everywhere" is on (3.42.0)
			} else if (!editing && !area && !(e == COOLDOWN && CooldownOverlay.inScope()) && !(e == DAILIES && dailiesOut) && !(e == BUFFS && onSb) && !(e == PETS && onSb)) continue; // outside the mining areas only the cooldown and dailies may show
			long t0 = dev.tige.coaltracker.health.Costs.begin();
			try {
				drawCard(g, e, p, step);
			} finally {
				dev.tige.coaltracker.health.Costs.end(t0, e.id, e.title, dev.tige.coaltracker.health.CostBook.Kind.HUD);
			}
		}
	}

	/** One card (timed per card for Feature Health, idea PF2). */
	private static void drawCard(GuiGraphicsExtractor g, HudElement e, HudPlacement p, int step) {
		{
			HudModel m = model(e);
			if (m.lines().length == 0) return;
			g.pose().pushMatrix();
			g.pose().translate(p.x, p.y);
			g.pose().scale(p.scale, p.scale);
			switch (m.card()) {
				case CardModel.Tracker t -> HudCards.drawTracker(g, t, !p.visible);
				case CardModel.Simple c -> HudCards.drawSimple(g, c, !p.visible);
				case CardModel.Music c -> HudCards.drawMusic(g, c, !p.visible);
				case CardModel.Pills c -> HudCards.drawPills(g, c, !p.visible);
				case null -> {
					g.fill(-2, -2, m.width() + 2, m.height() + 1, HudCards.classicFill(p.visible));
					int color = p.visible ? 0xFFFFFFFF : 0x66FFFFFF;
					for (int i = 0; i < m.lines().length; i++) Ui.text(g, m.lines()[i], 0, i * step, color, Ui.Weight.REGULAR, true);
				}
			}
			g.pose().popMatrix();
		}
	}
}
