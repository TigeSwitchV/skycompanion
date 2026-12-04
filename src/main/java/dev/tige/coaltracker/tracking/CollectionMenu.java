package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.storage.CollectionStore;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's per-item collection menu (for example "Coal Collection", opened from /collection)
 * whenever the player has it open. The top item's lore holds the exact co-op total
 * ("Total Collected: 255,018,267") and each member's rounded share under "Co-op Contributions:".
 * The mod never opens the menu itself and sends nothing.
 */
public final class CollectionMenu {
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;
	private static final Pattern TOTAL = Pattern.compile("^Total Collected: ([\\d,]+)$");
	/** "[MVP+] KoleeMC: 253.6M" or "uhKaido: 0" */
	private static final Pattern MEMBER = Pattern.compile("^(?:\\[[^\\]]+\\] )?([A-Za-z0-9_]{1,16}): ([\\d.,]+[kKmMbB]?)$");

	/**
	 * One reading of a collection menu. Shares are Hypixel's rounded figures. {@code approx} (3.16.0) marks a
	 * reading from a skill's overview menu ("Farming Collections"), which only shows the player's rounded
	 * share; {@code band} is how far off that rounding can be.
	 */
	public record Reading(String collectionId, String name, long total, Map<String, Double> shares, boolean approx, double band) {
		public Reading(String collectionId, String name, long total, Map<String, Double> shares) {
			this(collectionId, name, total, shares, false, 0);
		}
	}

	private static final Pattern TIER = Pattern.compile("^(.*?) [IVXLCDM]+$");
	private static final Pattern AMOUNT = Pattern.compile("^([\\d,]+)(?:\\.(\\d+))?([kKmMbB]?)$");

	private Screen lastScreen = null;
	private int ticksOpen = 0;
	private String lastKey = null;

	/**
	 * Parses one menu item. Returns null unless the title is a single collection's menu
	 * ("Coal Collection", not "Collections" or "Mining Collections") and the lore has a total.
	 */
	public static Reading parse(String title, String itemId, String itemName, List<String> lore) {
		title = title.trim();
		if (!title.endsWith(" Collection") || itemId == null || itemId.isEmpty()) return null;
		long total = -1;
		Map<String, Double> shares = new LinkedHashMap<>();
		boolean inShares = false;
		for (String raw : lore) {
			String line = raw.trim();
			Matcher t = TOTAL.matcher(line);
			if (t.matches()) {
				try {
					total = Long.parseLong(t.group(1).replace(",", ""));
				} catch (NumberFormatException e) {
					return null;
				}
				continue;
			}
			if (line.equals("Co-op Contributions:")) {
				inShares = true;
				continue;
			}
			if (inShares) {
				Matcher m = MEMBER.matcher(line);
				if (m.matches()) {
					double v = TextUtil.parseAmount(m.group(2));
					if (v >= 0) shares.put(m.group(1), v);
				} else if (line.isEmpty()) inShares = false;
			}
		}
		if (total < 0) return null;
		String name = title.substring(0, title.length() - " Collection".length());
		return new Reading(dev.tige.coaltracker.collections.CollectionCatalog.idForMenu(name, itemId), name, total, shares);
	}

	/**
	 * Parses one item of a skill's collection overview ("Farming Collections", 3.16.0): "Sand VII" with the
	 * co-op shares in its lore. Gives an approximate reading of the player's own share, or an exact one when
	 * the lore has the total or the share is a plain number. Null for anything else.
	 */
	public static Reading parseOverview(String title, String itemId, String itemName, List<String> lore, String player) {
		title = title.trim();
		if (!title.endsWith(" Collections") || itemId == null || itemId.isEmpty() || itemName == null) return null;
		String name = itemName.trim();
		var entry = dev.tige.coaltracker.collections.CollectionCatalog.byName(name);
		Matcher tm = TIER.matcher(name);
		if (entry == null && tm.matches()) {
			entry = dev.tige.coaltracker.collections.CollectionCatalog.byName(tm.group(1));
			if (entry != null) name = tm.group(1);
		}
		if (entry == null) return null;
		Reading exact = parse(name + " Collection", itemId, itemName, lore);
		if (exact != null) return new Reading(entry.id(), entry.name(), exact.total(), exact.shares());
		if (player == null) return null;
		boolean inShares = false;
		for (String raw : lore) {
			String line = raw.trim();
			if (line.equals("Co-op Contributions:")) {
				inShares = true;
				continue;
			}
			if (!inShares) continue;
			if (line.isEmpty()) break;
			Matcher m = MEMBER.matcher(line);
			if (!m.matches() || !m.group(1).equals(player)) continue;
			double v = TextUtil.parseAmount(m.group(2));
			if (v < 0) return null;
			double band = band(m.group(2));
			return new Reading(entry.id(), entry.name(), Math.round(v), Map.of(player, v), band > 0, band);
		}
		return null;
	}

	/** How far a rounded Hypixel amount can be from the real one: "8.6M" 50,000, "4k" 500, "200" 0. */
	static double band(String text) {
		Matcher m = AMOUNT.matcher(text.trim());
		if (!m.matches() || m.group(3).isEmpty()) return 0;
		double mult = switch (Character.toLowerCase(m.group(3).charAt(0))) {
			case 'k' -> 1e3;
			case 'm' -> 1e6;
			default -> 1e9;
		};
		int decimals = m.group(2) == null ? 0 : m.group(2).length();
		return 0.5 * Math.pow(10, -decimals) * mult;
	}

	public void tick(Minecraft mc, CollectionStore store) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen);
		if (title.trim().endsWith(" Collections")) {
			readOverview(mc, acs, title, store);
			return;
		}
		if (!title.trim().endsWith(" Collection")) return;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String id = InventoryScanner.skyblockId(stack);
			if (id.isEmpty()) continue;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			List<String> lines = new ArrayList<>();
			for (Component l : lore.lines()) lines.add(TextUtil.strip(l.getString()));
			Reading r = parse(title, id, TextUtil.strip(stack.getHoverName().getString()), lines);
			if (r == null) continue;
			dev.tige.coaltracker.health.Health.hit("menu.collection");
			String key = r.collectionId() + ":" + r.total();
			if (key.equals(lastKey)) return; // same reading as last time
			lastKey = key;
			store.record(r, mc.player.getGameProfile().name(), System.currentTimeMillis());
			return;
		}
	}

	private void readOverview(Minecraft mc, AbstractContainerScreen<?> acs, String title, CollectionStore store) {
		String player = mc.player.getGameProfile().name();
		List<Reading> found = new ArrayList<>();
		StringBuilder key = new StringBuilder(title);
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String id = InventoryScanner.skyblockId(stack);
			if (id.isEmpty()) continue;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			List<String> lines = new ArrayList<>();
			for (Component l : lore.lines()) lines.add(TextUtil.strip(l.getString()));
			Reading r = parseOverview(title, id, TextUtil.strip(stack.getHoverName().getString()), lines, player);
			if (r == null) continue;
			found.add(r);
			key.append('|').append(r.collectionId()).append(':').append(r.total());
		}
		if (!found.isEmpty()) dev.tige.coaltracker.health.Health.hit("menu.collection.overview");
		if (found.isEmpty() || key.toString().equals(lastKey)) return;
		lastKey = key.toString();
		long now = System.currentTimeMillis();
		for (Reading r : found) {
			if (r.approx()) store.recordApprox(r, player, now);
			else store.record(r, player, now);
		}
	}
}
