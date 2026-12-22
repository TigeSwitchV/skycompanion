package dev.tige.coaltracker.slayer;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.LocationService;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.ItemForm;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.economy.BazaarPrices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Game-side glue for the slayer tracker (3.36.0): reads the sidebar, tab list and RNG meter menu each
 * tick, prices drop lines, and charges the quest cost as a session expense. Read only; nothing is sent.
 */
public final class Slayer {
	private Slayer() {}

	private static final int READ_EVERY_TICKS = 10;
	private static final int MENU_LOAD_TICKS = 5;
	private static int timer = 0;
	private static Screen lastScreen;
	private static int ticksOpen = 0;
	private static Object namesFor = null;
	private static Map<String, String> nameToId = Map.of();
	private static boolean auctionsAsked = false;

	/** Wires the tracker to the config, prices and session tracker. Call once at start-up. */
	public static void init() {
		SlayerTracker t = Mod.SLAYER;
		t.endMinutes = () -> Mod.cfg.slayerEndMinutes;
		t.priceOf = Slayer::price;
		t.petPriceOf = item -> dev.tige.coaltracker.pets.PetDrops.value(item, Slayer::priceOfId);
		t.countedElsewhere = Slayer::isTrackedItem;
		t.onDropCoins = v -> {
			if (Mod.sessions != null && Mod.sessions.activity() == Activity.SLAYER) Mod.TRACKER.addOtherCoins(v);
		};
		t.load(Mod.cfg.slayerLevels, Mod.cfg.slayerMeters);
	}

	/** True when Aatrox is mayor (his Slashed Pricing perk halves slayer quest costs). */
	public static boolean aatrox() {
		String m = Mod.FIESTA.mayor();
		return m != null && m.toLowerCase(Locale.ROOT).contains("aatrox");
	}

	/** Every tick on SkyBlock. */
	public static void tick(Minecraft mc, boolean onSkyblock) {
		if (!onSkyblock || mc.player == null) return;
		long now = System.currentTimeMillis();
		if (++timer >= READ_EVERY_TICKS) {
			timer = 0;
			List<String> side = LocationService.sidebarLines(mc);
			SlayerText.Quest q = SlayerText.quest(side);
			if (q != null) dev.tige.coaltracker.health.Health.hit("sidebar.slayer");
			if (q == null && Mod.SLAYER.questActive(now)) {
				q = SlayerText.quest(LocationService.tabLines(mc));
				if (q != null) dev.tige.coaltracker.health.Health.hit("tab.slayer");
			}
			boolean up = SlayerText.bossUp(side);
			boolean wasUp = Mod.SLAYER.bossUp();
			long cost = Mod.SLAYER.observe(q, up, aatrox(), now);
			if (cost > 0 && Mod.sessions != null && Mod.sessions.activity() == Activity.SLAYER) {
				Mod.TRACKER.addExpense(cost);
				DebugCapture.log("slayer", "quest cost " + cost + (aatrox() ? " (Aatrox)" : "") + " for " + (Mod.SLAYER.quest() == null ? "?" : Mod.SLAYER.quest().label()));
			}
			if (!wasUp && Mod.SLAYER.bossUp()) DebugCapture.log("slayer", "boss up after " + (now - Mod.SLAYER.bossUpAt()) + " ms");
		}
		if (Mod.sessions != null && Mod.sessions.activity() == Activity.SLAYER && Mod.SLAYER.activeNow(now)) Mod.TRACKER.markActive();
		readMeterMenu(mc);
	}

	/** A slayer session began: get Auction House prices if they are old, so AH-only drops get a value. */
	public static void onSessionStart() {
		if (!auctionsAsked && !dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fresh(System.currentTimeMillis())) {
			auctionsAsked = true;
			dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.refresh(ok -> auctionsAsked = false);
		}
	}

	/** A chat line was used: remember levels and meters across restarts. */
	public static void saveIfChanged() {
		Map<String, String> lv = Mod.SLAYER.savedLevels(), mt = Mod.SLAYER.savedMeters();
		if (!lv.equals(Mod.cfg.slayerLevels) || !mt.equals(Mod.cfg.slayerMeters)) {
			Mod.cfg.slayerLevels = new java.util.LinkedHashMap<>(lv);
			Mod.cfg.slayerMeters = new java.util.LinkedHashMap<>(mt);
			Mod.cfg.save();
		}
	}

	private static void readMeterMenu(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
		if (++ticksOpen != MENU_LOAD_TICKS && ticksOpen % 40 != 0) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
		SlayerText.Type type = SlayerText.meterMenu(title);
		if (type == null) return;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			ItemLore il = stack.get(DataComponents.LORE);
			if (il == null) continue;
			List<String> lore = new ArrayList<>();
			for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			SlayerText.Meter m = SlayerText.meterItem(TextUtil.strip(stack.getHoverName().getString()), lore);
			if (m == null) continue;
			SlayerText.Meter old = Mod.SLAYER.meters().get(type);
			Mod.SLAYER.onMeter(type, m);
			if (!m.equals(old)) {
				DebugCapture.log("slayer", "rng meter " + type.key + ": " + m.drop() + " " + m.stored() + "/" + m.goal());
				saveIfChanged();
			}
			return;
		}
	}

	// ---- prices

	/** True for an item the sack / inventory reader counts as a slayer material (its drop line is not valued again). */
	static boolean isTrackedItem(String name) {
		for (Material m : MaterialRegistry.ALL) {
			if (!m.countsIn(Activity.SLAYER)) continue;
			for (ItemForm f : m.forms) if (f.name().equalsIgnoreCase(name)) return true;
		}
		return false;
	}

	/** Coins one item is worth now, by its chat name: Bazaar (by the price setting), else lowest BIN, else NPC. */
	public static double price(String name) {
		if (name == null) return 0;
		Fragments.Kind fragment = Fragments.Kind.of(name); // S26: priced without waiting for the item list
		String id = fragment != null ? fragment.id : idOf(name);
		double v = id == null ? 0 : priceOfId(id);
		if (v > 0) return v;
		// Enchanted book drops ("Enchanted Book (Chimera I)", "Chimera I"): priced by their book id (beta.15).
		for (String book : SlayerText.bookIds(name)) {
			v = priceOfId(book);
			if (v > 0) return v;
		}
		// Attribute shards (Packmaster Shard, Paragon Shard) are on the Bazaar as SHARD_<name> (U7).
		String shard = SlayerText.shardId(name);
		return shard == null ? 0 : priceOfId(shard);
	}

	/** Coins one item is worth now, by its SkyBlock id: Bazaar (by the price setting), else lowest BIN, else NPC (3.37.0). */
	public static double priceOfId(String id) {
		return dev.tige.coaltracker.economy.ItemPricer.each(id); // one rule everywhere (audit A7)
	}

	/** SkyBlock id of an item by the name Hypixel shows, from the item list repo (cached per repo version). */
	public static String idOf(String name) {
		var repo = dev.tige.coaltracker.itemlist.ItemList.repo();
		if (repo != namesFor) {
			Map<String, String> map = new HashMap<>();
			for (var it : repo.all()) {
				if (it.plain() == null || it.id() == null) continue;
				map.putIfAbsent(it.plain().trim().toLowerCase(Locale.ROOT), it.priceId());
			}
			nameToId = map;
			namesFor = repo;
		}
		String key = name.trim().toLowerCase(Locale.ROOT);
		String id = nameToId.get(key);
		if (id == null && key.startsWith("enchanted book")) return null;
		return id;
	}
}
