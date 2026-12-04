package dev.tige.coaltracker.accessories;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Missing accessories finder (Tige's request of 2026-11-22). Holds the accessory catalog (bundled,
 * replaced at most once a day by a fresh copy from Hypixel's public items resource and the NEU repo,
 * both public files with no player data) and reads the Accessory Bag menu while the player has it open.
 * Never opens a menu, clicks or sends anything.
 */
public final class Accessories {
	private Accessories() {}

	public static final String ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items";
	public static final String NEU_URL = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/misc.json";
	public static final long MAX_AGE_MS = 24 * 3600_000L;
	/** "(1/6) Accessory Bag", seen in Tige's capture of 2026-11-22. */
	static final Pattern TITLE = Pattern.compile("^\\((\\d+)/(\\d+)\\) Accessory Bag$");
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;

	public static final AccessoryStore STORE = new AccessoryStore();
	private static volatile AccessoryCatalog catalog;
	private static final AtomicBoolean fetching = new AtomicBoolean(false);
	private static volatile String lastError = "";
	private static Path catalogFile, storeFile;
	private static final HttpClient HTTP = dev.tige.coaltracker.core.Net.HTTP;

	private static Screen lastScreen;
	private static int ticksOpen;

	public static AccessoryCatalog catalog() { return catalog; }
	public static boolean fetching() { return fetching.get(); }
	public static String lastError() { return lastError; }

	/** Page number and page count from a menu title, or null when it is not the Accessory Bag. */
	public static int[] parseTitle(String title) {
		Matcher m = TITLE.matcher(title.trim());
		if (!m.matches()) return null;
		try {
			return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static final Pattern RARITY = Pattern.compile("\\b(VERY SPECIAL|SPECIAL|UNCOMMON|COMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE)\\b(?: DUNGEON)? ACCESSORY\\b");

	/** Rarity from the item's last "… ACCESSORY" lore line ("a LEGENDARY ACCESSORY a" when recombobulated), or null. */
	public static String loreRarity(List<String> lore) {
		for (int i = lore.size() - 1; i >= 0; i--) {
			Matcher m = RARITY.matcher(lore.get(i));
			if (m.find()) return m.group(1).replace(' ', '_');
		}
		return null;
	}

	/** Recombobulated: Hypixel's rarity_upgrades mark, or a lore rarity one step above the item's normal rarity. */
	public static boolean isRecombed(int rarityUpgrades, String loreTier, String baseTier) {
		if (rarityUpgrades > 0) return true;
		return loreTier != null && baseTier != null && loreTier.equals(AccessoryCatalog.nextTier(baseTier));
	}

	/** Loads the bundled catalog at once, then the saved copy and the bag file in the background. */
	public static void init(Path dataDir) {
		catalogFile = dataDir.resolve("accessory-catalog.json");
		storeFile = dataDir.resolve("accessories.json");
		try (InputStream in = Accessories.class.getResourceAsStream("/coaltracker/accessory-catalog.json")) {
			if (in != null) catalog = AccessoryCatalog.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		} catch (Exception e) {
			Mod.LOG.warn("Bundled accessory catalog unreadable", e);
		}
		IoThread.run(() -> {
			try {
				if (Files.exists(catalogFile)) {
					AccessoryCatalog saved = AccessoryCatalog.parse(Files.readString(catalogFile));
					AccessoryCatalog bundled = catalog;
					if (bundled == null || saved.hypixelLastUpdated >= bundled.hypixelLastUpdated) catalog = saved;
				}
				// The website reads this file, so keep one there even before the first download.
				if (!Files.exists(catalogFile) && catalog != null) {
					Files.createDirectories(catalogFile.getParent());
					dev.tige.coaltracker.core.SafeFiles.write(catalogFile, catalog.toCacheJson());
				}
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable accessory catalog file", e);
			}
			try {
				if (Files.exists(storeFile)) STORE.load(Files.readString(storeFile));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable accessories.json", e);
			}
		});
	}

	/** Downloads a fresh catalog in the background when the current one is over a day old. */
	public static void refreshIfStale(long now) {
		AccessoryCatalog c = catalog;
		if (c != null && now - c.fetchedAt < MAX_AGE_MS) return;
		if (!fetching.compareAndSet(false, true)) return;
		Thread t = new Thread(() -> {
			dev.tige.coaltracker.jobs.Jobs.startQuiet(dev.tige.coaltracker.jobs.Jobs.ACCESSORIES, "Downloading accessory list");
			try {
				String items = get(ITEMS_URL);
				dev.tige.coaltracker.jobs.Jobs.progress(dev.tige.coaltracker.jobs.Jobs.ACCESSORIES, 1, 2);
				String misc = get(NEU_URL);
				AccessoryCatalog fresh = AccessoryCatalog.parse(AccessoryCatalog.trim(items, misc, System.currentTimeMillis()));
				catalog = fresh;
				lastError = "";
				dev.tige.coaltracker.jobs.Jobs.finish(dev.tige.coaltracker.jobs.Jobs.ACCESSORIES);
				String json = fresh.toCacheJson();
				Path f = catalogFile;
				if (f != null) IoThread.run(() -> {
					try {
						Files.createDirectories(f.getParent());
						dev.tige.coaltracker.core.SafeFiles.write(f, json);
					} catch (Exception e) {
						Mod.LOG.warn("Could not save accessory catalog", e);
					}
				});
			} catch (Exception e) {
				lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
				dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.ACCESSORIES, "Accessory list download failed");
				Mod.LOG.warn("Accessory catalog download failed", e);
			} finally {
				fetching.set(false);
			}
		}, "coaltracker-accessories");
		t.setDaemon(true);
		t.start();
	}

	private static String get(String url) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", "coaltracker-mod").GET().build();
		HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
		if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode() + " from " + URI.create(url).getHost());
		return resp.body();
	}

	/** Reads the open Accessory Bag page, if any. Called every client tick; does work twice a second at most while a menu is open. */
	public static void tick(Minecraft mc, String profileId) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		int[] page = parseTitle(dev.tige.coaltracker.core.Menus.title(screen));
		if (page == null) return;
		List<String> ids = new ArrayList<>(), recombed = new ArrayList<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String id = InventoryScanner.skyblockId(stack);
			if (id.isEmpty()) continue;
			ids.add(id);
			net.minecraft.world.item.component.CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
			int upgrades = data == null ? 0 : data.copyTag().getIntOr("rarity_upgrades", 0);
			List<String> lore = new ArrayList<>();
			net.minecraft.world.item.component.ItemLore il = stack.get(net.minecraft.core.component.DataComponents.LORE);
			if (il != null) for (net.minecraft.network.chat.Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			AccessoryCatalog cat = catalog;
			AccessoryCatalog.Accessory a = cat == null ? null : cat.get(id);
			if (isRecombed(upgrades, loreRarity(lore), a == null ? null : a.tier())) recombed.add(id);
		}
		if (ids.isEmpty()) dev.tige.coaltracker.health.Health.odd("menu.accessories", "Accessory Bag page " + page[0] + " with no item ids");
		else dev.tige.coaltracker.health.Health.hit("menu.accessories");
		long now = System.currentTimeMillis();
		if (STORE.recordPage(profileId, page[0], page[1], ids, recombed, now)) {
			DebugCapture.log("accessories", "page " + page[0] + "/" + page[1] + ": " + ids.size() + " items " + String.join(",", ids)
					+ " | recombobulated: " + String.join(",", recombed));
			save();
		}
		if (page[0] == 1 && ticksOpen == LOAD_TICKS) refreshIfStale(now);
	}

	/** Saves accessories.json in the background (3.30.0: the dashboard's MP target and typed MP). */
	public static void saveSoon() {
		save();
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
				Mod.LOG.warn("Could not save accessories.json", e);
			}
		});
	}
}
