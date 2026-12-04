package dev.tige.coaltracker.sacks;

import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.economy.BazaarPrices;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sack value (3.3.0, Tige's pick of idea E7 on 2026-11-23). Reads a sack menu while the player has
 * it open, remembers each sack's last reading in {@code sacks.json}, and draws a small panel beside
 * the open sack with its value. Never opens a menu, clicks or sends anything. Prices are the mod's
 * usual Bazaar prices; NPC prices and item names come from Hypixel's public items resource, read at
 * most once a day and only after a sack was opened.
 */
public final class Sacks {
	private Sacks() {}

	public static final String ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items";
	public static final long INDEX_MAX_AGE_MS = 24 * 3600_000L;
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;
	static final int PANEL_LINES = 8;
	static final int PANEL_WIDTH = 150;

	public static final SackStore STORE = new SackStore();
	private static volatile ItemIndex index = ItemIndex.empty();
	private static final AtomicBoolean fetching = new AtomicBoolean(false);
	private static volatile String lastError = "";
	private static Path indexFile, storeFile;
	private static final HttpClient HTTP = dev.tige.coaltracker.core.Net.HTTP;

	private static Screen lastScreen;
	private static int ticksOpen;
	/** Panel text for the open sack, built on the tick so drawing builds no strings. Null when there is nothing to draw. */
	private static volatile Panel panel;

	record Panel(String title, String total, List<String[]> lines, String note, String overall) {}

	public static ItemIndex index() { return index; }
	public static boolean fetching() { return fetching.get(); }
	public static String lastError() { return lastError; }

	public static void init(Path dataDir) {
		indexFile = dataDir.resolve("item-index.json");
		storeFile = dataDir.resolve("sacks.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(indexFile)) index = ItemIndex.parse(Files.readString(indexFile));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable item-index.json", e);
			}
			try {
				if (Files.exists(storeFile)) STORE.load(Files.readString(storeFile));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable sacks.json", e);
			}
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> && SackText.isSackTitle(dev.tige.coaltracker.core.Menus.title(screen)))
				ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(g, panel));
		});
	}

	// ---- prices ---------------------------------------------------------------------------------

	/** Today's price of one item: tracked materials follow their own selling setting (so Hard Stone stays Concentrated Stone/Silex); others Bazaar or NPC. */
	public static SackValue.Price price(String id) {
		return dev.tige.coaltracker.economy.ItemPricer.price(id); // one rule everywhere (audit A7)
	}

	public static SackValue.Result value(SackStore.Reading r) {
		return SackValue.of(r.items(), Sacks::price);
	}

	// ---- reading the open sack -------------------------------------------------------------------

	/** Called every client tick. Works twice a second at most, and only while a sack menu is open. */
	public static void tick(Minecraft mc, String profileId) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			panel = null;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
		if (!SackText.isSackTitle(title)) return;
		if (ticksOpen == LOAD_TICKS) refreshIndexIfStale(System.currentTimeMillis());

		List<SackText.Slot> slots = new ArrayList<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString());
			if (name.isBlank()) continue;
			List<String> lore = new ArrayList<>();
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			slots.add(new SackText.Slot(name, InventoryScanner.skyblockId(stack), lore));
		}
		ItemIndex idx = index;
		SackText.Contents c = SackText.read(slots, idx::idFor);
		// A sack menu with no item slots read yet is still loading; an empty sack shows "Stored: 0/..." slots.
		boolean anyItemSlot = false;
		for (SackText.Slot s : slots) anyItemSlot |= SackText.stored(s.lore()) >= 0 || SackText.gemType(s.name()) != null;
		if (!anyItemSlot) return;
		dev.tige.coaltracker.health.Health.hit("menu.sacks");
		if (!c.unknown().isEmpty()) dev.tige.coaltracker.health.Health.odd("menu.sacks", title + ": no item id for " + c.unknown());
		String key = SackText.sackKey(title);
		long now = System.currentTimeMillis();
		if (STORE.record(profileId, key, c, now)) {
			DebugCapture.log("sacks", key + ": " + c.items() + (c.unknown().isEmpty() ? "" : " | no id for " + c.unknown()));
			save();
		}
		panel = buildPanel(key, STORE.get(profileId, key));
	}

	static Panel buildPanel(String key, SackStore.Reading r) {
		if (r == null) return null;
		SackValue.Result res = value(r);
		ItemIndex idx = index;
		List<String[]> lines = new ArrayList<>();
		int shown = 0;
		for (SackValue.Line l : res.lines()) {
			if (shown++ >= PANEL_LINES) break;
			lines.add(new String[]{Ui.fit(TextUtil.fmt(l.amount()) + " " + idx.nameOf(l.id()), Ui.Weight.REGULAR, Ui.Size.SMALL, PANEL_WIDTH - 60), TextUtil.fmt(l.coins())});
		}
		int more = res.lines().size() - Math.min(PANEL_LINES, res.lines().size());
		StringBuilder foot = new StringBuilder();
		if (more > 0) foot.append("+").append(more).append(" more. ");
		if (!res.unpriced().isEmpty()) foot.append(res.unpriced().size()).append(" no price. ");
		if (!r.unknown().isEmpty()) foot.append(r.unknown().size()).append(" unknown. ");
		int text = PANEL_WIDTH - 14;
		return new Panel(Ui.fit(key, Ui.Weight.SEMIBOLD, Ui.Size.SMALL, text), TextUtil.fmt(res.total()) + " coins", lines,
				Ui.fit(foot.toString().trim(), Ui.Weight.REGULAR, Ui.Size.SMALL, text),
				Ui.fit("All sacks read: " + TextUtil.fmt(overall(Mod.PROFILE.currentId())), Ui.Weight.REGULAR, Ui.Size.SMALL, text));
	}

	/** Value of every sack read on this profile, at today's prices. */
	public static double overall(String profileId) {
		double t = 0;
		for (SackStore.Reading r : STORE.sacks(profileId).values()) t += value(r).total();
		return t;
	}

	private static void draw(GuiGraphicsExtractor g, Panel p) {
		if (p == null || !Mod.cfg.sackPanel) return;
		int w = PANEL_WIDTH;
		int lineH = 11;
		int h = 6 + 10 + 14 + p.lines().size() * lineH + 4 + (p.note().isEmpty() ? 0 : 10) + 14;
		float x0 = 6, y0 = 6;
		Paint.box(g, x0, y0, x0 + w, y0 + h, 5, Theme.HUD_CARD);
		Paint.outline(g, x0, y0, x0 + w, y0 + h, 5, Theme.HUD_BORDER);
		float x = x0 + 7, right = x0 + w - 7, y = y0 + 6;
		Ui.text(g, p.title(), x, y, Theme.MUTED, Ui.Weight.SEMIBOLD, Ui.Size.SMALL);
		y += 10;
		Ui.text(g, p.total(), x, y, Theme.ACCENT, Ui.Weight.BOLD);
		y += 14;
		for (String[] l : p.lines()) {
			Ui.text(g, l[0], x, y, Theme.TEXT, Ui.Weight.REGULAR, Ui.Size.SMALL);
			Ui.right(g, l[1], right, y, Theme.TEXT, Ui.Weight.SEMIBOLD, Ui.Size.SMALL);
			y += lineH;
		}
		y += 4;
		if (!p.note().isEmpty()) {
			Ui.text(g, p.note(), x, y, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
			y += 10;
		}
		Ui.text(g, p.overall(), x, y, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
	}

	// ---- files and the item index ----------------------------------------------------------------

	public static void forget(String profileId, String sack) {
		if (STORE.forget(profileId, sack)) save();
	}

	private static void save() {
		Path f = storeFile;
		if (f == null) return;
		String json = STORE.toJson();
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save sacks.json", e);
			}
		});
	}

	/** Downloads the item index in the background when it is missing or over a day old. */
	public static void refreshIndexIfStale(long now) {
		if (now - index.fetchedAt < INDEX_MAX_AGE_MS) return;
		if (!fetching.compareAndSet(false, true)) return;
		Thread t = new Thread(() -> {
			dev.tige.coaltracker.jobs.Jobs.startQuiet(dev.tige.coaltracker.jobs.Jobs.ITEM_INDEX, "Downloading item index");
			try {
				HttpRequest req = HttpRequest.newBuilder(URI.create(ITEMS_URL)).timeout(Duration.ofSeconds(30))
						.header("User-Agent", "coaltracker-mod").GET().build();
				HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
				if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode());
				ItemIndex fresh = ItemIndex.fromHypixel(resp.body(), System.currentTimeMillis());
				index = fresh;
				dev.tige.coaltracker.jobs.Jobs.finish(dev.tige.coaltracker.jobs.Jobs.ITEM_INDEX);
				lastError = "";
				String json = fresh.toJson();
				Path f = indexFile;
				if (f != null) IoThread.run(() -> {
					try {
						Files.createDirectories(f.getParent());
						dev.tige.coaltracker.core.SafeFiles.write(f, json);
					} catch (Exception e) {
						Mod.LOG.warn("Could not save item-index.json", e);
					}
				});
			} catch (Exception e) {
				lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
				dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.ITEM_INDEX, "Item index download failed");
				Mod.LOG.warn("Item index download failed", e);
			} finally {
				fetching.set(false);
			}
		}, "coaltracker-item-index");
		t.setDaemon(true);
		t.start();
	}

	/** For the dashboard: each sack read on this profile with its value, most valuable first. */
	public static List<Map.Entry<String, SackValue.Result>> valued(String profileId) {
		List<Map.Entry<String, SackValue.Result>> out = new ArrayList<>();
		for (Map.Entry<String, SackStore.Reading> e : STORE.sacks(profileId).entrySet()) out.add(Map.entry(e.getKey(), value(e.getValue())));
		out.sort((a, b) -> Double.compare(b.getValue().total(), a.getValue().total()));
		return out;
	}

	/** Development only (Preview): example readings, prices and a screen showing the panel. */
	public static Screen preview(boolean withPanel) {
		long now = System.currentTimeMillis();
		String prof = Mod.PROFILE.currentId();
		STORE.record(prof, "Mining Sack", new SackText.Contents(new java.util.LinkedHashMap<>(Map.of("COAL", 68_148L, "ENCHANTED_COAL", 1_204L,
				"HARD_STONE", 512_330L, "MITHRIL_ORE", 9_877L, "TITANIUM_ORE", 41L, "STARFALL", 310L, "GLACITE", 2_550L, "UMBER", 1_120L, "TUNGSTEN", 830L, "SULPHUR_ORE", 12L)), List.of()), now - 5 * 60_000);
		STORE.record(prof, "Gemstone Sack", new SackText.Contents(new java.util.LinkedHashMap<>(Map.of("ROUGH_RUBY_GEM", 12_400L, "FLAWED_RUBY_GEM", 210L,
				"ROUGH_AMBER_GEM", 30_100L, "FLAWED_JADE_GEM", 77L)), List.of("Odd Gem x2")), now - 3 * 3_600_000);
		Map<String, BazaarPrices.Quote> q = new java.util.HashMap<>();
		q.put("ENCHANTED_COAL", new BazaarPrices.Quote(430, 470)); q.put("CONCENTRATED_STONE", new BazaarPrices.Quote(41_000, 44_000));
		q.put("MITHRIL_ORE", new BazaarPrices.Quote(9, 11)); q.put("TITANIUM_ORE", new BazaarPrices.Quote(2_100, 2_400)); q.put("STARFALL", new BazaarPrices.Quote(160, 190));
		q.put("GLACITE", new BazaarPrices.Quote(4, 6)); q.put("UMBER", new BazaarPrices.Quote(3, 5)); q.put("TUNGSTEN", new BazaarPrices.Quote(4, 6));
		q.put("ROUGH_RUBY_GEM", new BazaarPrices.Quote(3, 4)); q.put("FLAWED_RUBY_GEM", new BazaarPrices.Quote(330, 380)); q.put("ROUGH_AMBER_GEM", new BazaarPrices.Quote(3, 4));
		q.put("FLAWED_JADE_GEM", new BazaarPrices.Quote(250, 290));
		Mod.PRICES.bazaar.set(q, now);
		if (!withPanel) return null;
		Panel example = buildPanel("Mining Sack", STORE.get(prof, "Mining Sack"));
		return new Screen(Component.literal("Mining Sack")) {
			@Override
			public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
				super.extractRenderState(g, mx, my, pt);
				draw(g, example);
			}
		};
	}
}
