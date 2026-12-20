package dev.tige.coaltracker.pets;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.health.Health;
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

/**
 * Pet upgrade timer (4.0.0-beta.33, idea G40): game glue for {@link KatBook}. Reads Kat's chat lines and
 * her Pet Sitter menu when the player opens it, saves pet-upgrade.json, and shows one notice when the pet
 * is ready. Never opens Kat's menu, clicks, claims or sends anything.
 */
public final class PetUpgrades {
	private PetUpgrades() {}

	public static final KatBook BOOK = new KatBook();
	private static final int MENU_LOAD_TICKS = 10;
	private static Path file;
	private static Screen lastScreen;
	private static int ticksOpen;

	public static void init(Path dataDir) {
		file = dataDir.resolve("pet-upgrade.json");
		Path f = file;
		IoThread.run(() -> {
			try {
				if (Files.exists(f)) BOOK.load(Files.readString(f));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable pet-upgrade.json", e);
			}
		});
	}

	static void save() {
		Path f = file;
		if (f == null) return;
		String json = BOOK.toJson();
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save pet-upgrade.json", e);
			}
		});
	}

	public static String profile() {
		return Mod.PROFILE.currentId();
	}

	/** The pet with Kat on this profile, or null. */
	public static KatBook.Care care() {
		return BOOK.care(profile());
	}

	/** The ready time for the Calendar's Resets list, or -1 when no pet is with Kat or its time is not known. */
	public static long readyAt() {
		KatBook.Care c = care();
		return c == null ? -1 : c.readyAt;
	}

	/** Chat on SkyBlock. */
	public static void onChat(String line) {
		if (!KatText.isKat(line)) return;
		KatText.Line l = KatText.parse(line);
		if (l == null) return; // greetings and other Kat lines
		Health.hit("chat.kat");
		long now = System.currentTimeMillis();
		if (BOOK.onLine(profile(), l, now)) {
			KatBook.Care c = care();
			DebugCapture.log("kat", l.kind() + " -> " + (c == null ? "no pet with Kat" : c.label() + " ready " + (c.readyAt > 0 ? (c.readyAt - now) / 1000 + "s" : "unknown")));
			save();
		}
	}

	/** Every 2 s on SkyBlock, with the tab list readers: the ready notice. */
	public static void onTab(Minecraft mc, long now) {
		String notice = BOOK.dueNotice(profile(), now);
		if (notice == null) return;
		save();
		dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.PET_UPGRADE, notice);
	}

	/** Every client tick: Kat's Pet Sitter menu once it has loaded. */
	public static void tick(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		if (++ticksOpen != MENU_LOAD_TICKS) return;
		if (!KatText.isMenu(dev.tige.coaltracker.core.Menus.title(screen))) return;
		List<KatText.MenuItem> items = new ArrayList<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			List<String> lore = new ArrayList<>();
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component c : il.lines()) lore.add(TextUtil.strip(c.getString()));
			items.add(new KatText.MenuItem(TextUtil.strip(stack.getHoverName().getString()).trim(), lore));
		}
		KatText.Menu m = KatText.menu(items);
		// The "pet in care" shape is a guess until a capture shows it, so a menu it does not understand is only
		// logged for the debug capture, not reported as a broken reader.
		if (m.state() == KatText.MenuState.UNKNOWN) DebugCapture.log("kat", "Pet Sitter menu not understood");
		else Health.hit("menu.kat");
		long now = System.currentTimeMillis();
		if (BOOK.onMenu(profile(), m, now)) {
			DebugCapture.log("kat", "menu " + m.state() + (m.ms() > 0 ? " " + m.ms() / 1000 + "s" : ""));
			save();
		}
	}
}
