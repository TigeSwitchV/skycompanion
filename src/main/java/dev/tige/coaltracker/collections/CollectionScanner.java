package dev.tige.coaltracker.collections;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.HashMap;
import java.util.Map;

/** Totals, per counted collection, of the matching items in the player's inventory (base units). */
public final class CollectionScanner {
	// Reading an id copies the item's data, so the answer is remembered per slot while the data object stays the same.
	private CustomData[] cachedData = new CustomData[0];
	private String[] cachedId = new String[0];

	public Map<String, Long> totals(Inventory inv) {
		int size = inv.getContainerSize();
		if (cachedData.length != size) {
			cachedData = new CustomData[size];
			cachedId = new String[size];
		}
		Map<String, Long> out = new HashMap<>();
		for (int s = 0; s < size; s++) {
			ItemStack stack = inv.getItem(s);
			if (stack.isEmpty()) continue;
			CustomData data = stack.get(DataComponents.CUSTOM_DATA);
			if (data == null) continue;
			String id;
			if (data == cachedData[s]) id = cachedId[s];
			else {
				id = data.copyTag().getStringOr("id", "");
				cachedData[s] = data;
				cachedId[s] = id;
			}
			if (id.isEmpty()) continue;
			CollectionCatalog.Hit h = CollectionCounter.countedForm(id);
			if (h != null) out.merge(h.entry().id(), h.units() * stack.getCount(), Long::sum);
		}
		return out;
	}
}
