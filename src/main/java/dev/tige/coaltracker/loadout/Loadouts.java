package dev.tige.coaltracker.loadout;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.gear.Gear;
import dev.tige.coaltracker.gear.GearCheck;
import dev.tige.coaltracker.health.Health;
import dev.tige.coaltracker.tracking.SessionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Loadout awareness (Tige's pick of idea G35 on 2026-12-06, mod 3.84.0). Game glue around
 * {@link LoadoutText}, {@link LoadoutName}, {@link LoadoutStore} and {@link LoadoutTally}.
 * Reads only the swap chat line and the /loadout menu while the player has it open; never opens
 * a menu, swaps a loadout, clicks or sends anything. Once a second (with Wrong Gear's reading of
 * what is worn) it decides the loadout worn now and tells the running session, which splits its
 * time and coins at each change.
 */
public final class Loadouts {
	private Loadouts() {}

	public static final LoadoutStore STORE = new LoadoutStore();
	private static final int MENU_LOAD_TICKS = 10;
	/** Wait this long after a swap before noting the armor, so the new armor is on. */
	private static final long ARMOR_SETTLE_MS = 1_500;

	private static Path file;
	private static Screen lastScreen;
	private static int ticksOpen;
	private static volatile String pending;
	private static volatile long pendingAt;
	private static volatile LoadoutName.Pick now;
	private static volatile boolean hypixelValid;

	public static void init(Path dataDir) {
		file = dataDir.resolve("loadouts.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) STORE.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable loadouts.json", e);
			}
		});
		SessionManager.LOADOUT_AT_START = () -> {
			LoadoutName.Pick p = now;
			return p != null && p.source() == LoadoutName.Source.HYPIXEL ? p.name() : null;
		};
	}

	private static void save() {
		if (file == null) return;
		String json = STORE.toJson();
		IoThread.run(() -> {
			try {
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save loadouts.json", e);
			}
		});
	}

	public static void onChat(String line) {
		String n = LoadoutText.fromChat(line);
		if (n == null) return;
		Health.hit("chat.loadout");
		note(n, "chat");
	}

	private static void note(String name, String from) {
		pending = name;
		pendingAt = System.currentTimeMillis();
		DebugCapture.log("loadout", "loadout from " + from + ": " + name);
	}

	/** Every client tick on SkyBlock: the /loadout menu while it is open. */
	public static void tick(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		if (++ticksOpen != MENU_LOAD_TICKS) return;
		if (!LoadoutText.isLoadoutMenu(dev.tige.coaltracker.core.Menus.title(screen))) return;
		List<LoadoutText.MenuItem> items = new ArrayList<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			List<String> lore = new ArrayList<>();
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			items.add(new LoadoutText.MenuItem(TextUtil.strip(stack.getHoverName().getString()).trim(), lore));
		}
		String n = LoadoutText.selected(items);
		if (n == null) {
			DebugCapture.log("loadout", "loadout menu open but no single loadout marked as in use");
			Health.odd("menu.loadout", "loadout menu with no single loadout marked as in use");
			return;
		}
		Health.hit("menu.loadout");
		note(n, "menu");
	}

	/** Once a second, after Wrong Gear has read what is worn. */
	public static void onWorn(Map<String, GearCheck.Piece> worn) {
		String profile = Mod.PROFILE.currentId();
		long t = System.currentTimeMillis();
		String p = pending;
		if (p != null && t - pendingAt >= ARMOR_SETTLE_MS) {
			pending = null;
			if (STORE.setCurrent(profile, p, LoadoutName.armorIds(worn), t)) save();
		}
		String hyp = STORE.currentName(profile);
		hypixelValid = hyp != null && LoadoutName.stillWorn(STORE.currentArmor(profile), worn);
		SessionManager sm = Mod.sessions;
		Activity a = sm == null ? null : sm.activity();
		now = LoadoutName.pick(hyp, STORE.currentArmor(profile), worn, a, a == null ? List.of() : Gear.STORE.sets(profile, a));
		if (sm != null) sm.wearLoadout(now == null ? null : now.name());
	}

	/** Hypixel's loadout name if it is still worn, else null. */
	public static String hypixelNow() {
		return hypixelValid ? STORE.currentName(Mod.PROFILE.currentId()) : null;
	}

	/** The loadout worn now (Hypixel name or matching saved gear), or null. */
	public static LoadoutName.Pick now() {
		return now;
	}

	/** Marks the Hypixel loadout worn now as right for a skill. Returns a message for the page. */
	public static String expectCurrent(Activity a) {
		String n = hypixelNow();
		if (n == null) return "No Hypixel loadout known yet: swap loadout or open /loadout once.";
		boolean added = STORE.addExpected(Mod.PROFILE.currentId(), a, n);
		if (added) save();
		return added ? n + " is now a right loadout for " + a.label + "." : n + " is already listed for " + a.label + " (or the list is full).";
	}

	public static void forgetExpected(Activity a, String name) {
		if (STORE.removeExpected(Mod.PROFILE.currentId(), a, name)) save();
	}
}
