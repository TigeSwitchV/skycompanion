package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's "View Stash" menu (/viewstash material) whenever the player has it open.
 * Each entry is named like "Hard Stone x5,845,134", which gives the exact amount held.
 * The mod never opens the menu itself.
 */
public final class StashMenu {
	private static final String TITLE = "View Stash";
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;
	private static final Pattern ENTRY = Pattern.compile("^(.*) x([\\d,]+)$");

	private Screen lastScreen = null;
	private int ticksOpen = 0;
	private long lastFingerprint = Long.MIN_VALUE;

	/** The amount in an entry name such as "Coal x68,148", or -1 if the name has no amount. */
	public static long amountIn(String entryName) {
		Matcher m = ENTRY.matcher(entryName.trim());
		if (!m.matches()) return -1;
		try {
			return Long.parseLong(m.group(2).replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public void tick(Minecraft mc, Tracker tracker) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			lastFingerprint = Long.MIN_VALUE;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		if (!dev.tige.coaltracker.core.Menus.title(screen).trim().equals(TITLE)) return;

		long[] units = new long[MaterialRegistry.size()];
		long total = 0, fingerprint = 17;
		boolean any = false;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String id = InventoryScanner.skyblockId(stack);
			if (id.isEmpty()) continue; // menu buttons
			long amount = amountIn(TextUtil.strip(stack.getHoverName().getString()));
			if (amount < 0) amount = stack.getCount();
			any = true;
			total += amount;
			fingerprint = fingerprint * 31 + id.hashCode() * 131L + amount;
			for (Material m : MaterialRegistry.ALL) {
				long u = m.unitsFor(id);
				if (u > 0) units[m.index] += u * amount;
			}
		}
		// An empty stash still counts as a reading, but only once the menu has had time to fill.
		if (!any && ticksOpen < LOAD_TICKS + RECHECK_TICKS) return;
		dev.tige.coaltracker.health.Health.hit("menu.stash");
		if (fingerprint == lastFingerprint) return;
		lastFingerprint = fingerprint;
		tracker.onStashSnapshot(units, total);
	}
}
