package dev.tige.coaltracker.fishing;

import dev.tige.coaltracker.core.Menus;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.health.Health;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/**
 * Hub Fishing Challenge progress (idea S25): game glue for {@link HubChallengeText}. Reads Angler Marvin's
 * menu while the player has it open and the chat line for a first catch, and keeps both in
 * {@link FishingLuck#BOOK}. Never talks to Marvin, opens his menu, claims, clicks or sends anything.
 */
public final class HubChallenge {
	private HubChallenge() {}

	private static final int LOAD_TICKS = 10;
	/** Claiming a reward updates the menu in place, so it is read again every second while it is open. */
	private static final int RECHECK_TICKS = 20;
	private static Screen lastScreen;
	private static int ticksOpen;
	private static String lastLogged = "";

	/** Chat on SkyBlock. */
	public static void onChat(String line) {
		String creature = HubChallengeText.firstCatch(line);
		if (creature == null) return;
		Health.hit("chat.hubfishing");
		boolean changed;
		synchronized (FishingLuck.BOOK) {
			changed = FishingLuck.BOOK.onHubCatch(FishingLuck.profile(), creature, System.currentTimeMillis());
		}
		if (changed) FishingLuck.save();
	}

	/** Every client tick on SkyBlock: Angler Marvin's menu while it is open. */
	public static void tick(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			lastLogged = "";
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		if (!HubChallengeText.isMenu(Menus.title(screen))) return;
		List<HubChallengeText.MenuItem> items = new ArrayList<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			List<String> lore = new ArrayList<>();
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component c : il.lines()) lore.add(TextUtil.strip(c.getString()));
			items.add(new HubChallengeText.MenuItem(TextUtil.strip(stack.getHoverName().getString()).trim(),
					BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), lore));
		}
		List<HubChallengeText.Creature> read = HubChallengeText.menu(items);
		if (read.isEmpty()) {
			Health.odd("menu.hubfishing", "Hub Fishing Challenge menu with no sea creature read");
			return;
		}
		Health.hit("menu.hubfishing");
		log(read, items);
		boolean changed;
		synchronized (FishingLuck.BOOK) {
			changed = FishingLuck.BOOK.onHubMenu(FishingLuck.profile(), read, System.currentTimeMillis());
		}
		if (changed) FishingLuck.save();
	}

	/** For the debug capture: what was read, with the pane colours, whenever that changes. */
	private static void log(List<HubChallengeText.Creature> read, List<HubChallengeText.MenuItem> items) {
		if (!DebugCapture.isOn()) return;
		StringBuilder b = new StringBuilder();
		for (HubChallengeText.Creature c : read) {
			b.append(b.isEmpty() ? "" : ", ").append(c.name()).append(' ').append(c.state());
			for (HubChallengeText.MenuItem it : items)
				if (it.item().endsWith("_pane") && it.name().contains(c.name())) b.append(" (").append(it.item()).append(')');
		}
		if (b.toString().equals(lastLogged)) return;
		lastLogged = b.toString();
		DebugCapture.log("hubfishing", lastLogged);
	}
}
