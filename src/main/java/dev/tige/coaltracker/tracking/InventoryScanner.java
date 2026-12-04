package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Reads SkyBlock item ids from stacks and totals the tracked materials in the player's inventory. */
public final class InventoryScanner {
	// Reading an id means copying the item's data, so the last answer is remembered per slot and
	// reused while the slot still holds the very same data object.
	private CustomData[] cachedData = new CustomData[0];
	private String[] cachedId = new String[0];

	/** SkyBlock stores its item id in custom_data "id". Empty string when there is none. */
	public static String skyblockId(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) return "";
		// Audit A3 (3.62.0): reading the id copies the item's whole data, so it is remembered per data object.
		synchronized (IDS) {
			String id = IDS.get(data);
			if (id != null) return id;
		}
		String id = data.copyTag().getStringOr("id", "");
		synchronized (IDS) {
			if (IDS.size() > 2048) IDS.clear();
			IDS.put(data, id);
		}
		return id;
	}

	/** Ids by item data object (identity: unchanged stacks keep the same object). */
	private static final java.util.Map<CustomData, String> IDS = new java.util.IdentityHashMap<>();

	/** Base units of each tracked material currently in the inventory. */
	public long[] totals(Inventory inv) {
		int size = inv.getContainerSize();
		if (cachedData.length != size) {
			cachedData = new CustomData[size];
			cachedId = new String[size];
		}
		long[] total = new long[MaterialRegistry.size()];
		for (int s = 0; s < size; s++) {
			ItemStack stack = inv.getItem(s);
			if (stack.isEmpty()) continue;
			CustomData data = stack.get(DataComponents.CUSTOM_DATA);
			if (data == null) continue;
			String id;
			if (data == cachedData[s]) {
				id = cachedId[s];
			} else {
				id = data.copyTag().getStringOr("id", "");
				cachedData[s] = data;
				cachedId[s] = id;
			}
			if (id.isEmpty()) continue;
			for (Material m : MaterialRegistry.ALL) {
				long u = m.unitsFor(id);
				if (u > 0) total[m.index] += u * stack.getCount();
			}
		}
		return total;
	}
}
