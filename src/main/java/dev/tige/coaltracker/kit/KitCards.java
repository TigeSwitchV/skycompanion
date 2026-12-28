package dev.tige.coaltracker.kit;

import dev.tige.coaltracker.gear.Gear;
import dev.tige.coaltracker.gear.GearCheck;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.loadout.LoadoutName;
import dev.tige.coaltracker.loadout.Loadouts;
import dev.tige.coaltracker.progression.Progression;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What the kit viewer shows right now (KV1, KV4 to KV6): one card per armor piece, equipment piece, tool, weapon
 * and the pet, built twice a second while the screen is open. Cards hold finished text; the screen only draws them.
 */
final class KitCards {
	private KitCards() {}

	/** Development preview only: the loadout name to show ({@link KitPreview}). */
	static String previewLoadout = "";

	/**
	 * One card. {@code id} says which slot it is ("helmet", "cloak", "hand", "hotbar3", "pet"). An empty {@code stack}
	 * is a slot with nothing to open; {@code hint} then says why.
	 */
	record Card(String id, ItemStack stack, String name, int nameColor, String kind, List<KitText.Stat> stats, String hint, boolean fromMenu) {
		boolean opens() { return !stack.isEmpty(); }
	}

	/** @param equipmentAt when the equipment menu was last read, 0 = never */
	record All(List<Card> armor, List<Card> equipment, List<Card> tools, Card pet, long equipmentAt, String loadout) {}

	private static final List<String> ARMOR = List.of(GearCheck.HELMET, GearCheck.CHESTPLATE, GearCheck.LEGGINGS, GearCheck.BOOTS);
	private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final List<String> EQUIPMENT = List.of(GearCheck.NECKLACE, GearCheck.CLOAK, GearCheck.BELT, GearCheck.GLOVES);

	static All read(Minecraft mc, long now) {
		String profile = Kit.profile();
		List<Card> armor = new ArrayList<>(), equipment = new ArrayList<>(), tools = new ArrayList<>();
		for (int i = 0; i < ARMOR.size(); i++) {
			ItemStack st = mc.player.getItemBySlot(ARMOR_SLOTS[i]);
			armor.add(st.isEmpty() ? empty(ARMOR.get(i), "No " + ARMOR.get(i), "Nothing worn here.")
					: card(ARMOR.get(i), st, title(ARMOR.get(i)), "", false));
		}
		long at = Kit.STORE.equipmentAt(profile);
		for (String slot : EQUIPMENT) {
			ItemStack st = Kit.stack(mc, Kit.STORE.equipment(profile, slot));
			equipment.add(!st.isEmpty() ? card(slot, st, title(slot), "", true)
					: at == 0 ? empty(slot, title(slot), "Open /equipment once to see it here.")
					: empty(slot, "No " + slot, "Empty when you last looked."));
		}

		// The held item first, whatever it is, then the hotbar's drills, other tools and weapons.
		var inv = mc.player.getInventory();
		int held = inv.getSelectedSlot();
		ItemStack hand = mc.player.getMainHandItem();
		if (shown(hand)) tools.add(card("hand", hand, "Item", ", in hand", false));
		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (i == held || !shown(st) || !KitText.isToolOrWeapon(KitText.kind(Kit.lore(st)))) continue;
			tools.add(card("hotbar" + i, st, "Item", "", false));
		}
		if (tools.isEmpty()) tools.add(empty("hand", "Nothing in hand", "Tools in your hotbar show here."));

		LoadoutName.Pick loadout = Loadouts.now();
		return new All(armor, equipment, tools, pet(mc, profile, now), at, loadout == null ? previewLoadout : loadout.name());
	}

	private static boolean shown(ItemStack st) {
		return !st.isEmpty() && !InventoryScanner.skyblockId(st).equals("SKYBLOCK_MENU");
	}

	/** The pet out now by the tab list or chat, with the item last seen in the pets menu; else the one marked as out there. */
	private static Card pet(Minecraft mc, String profile, long now) {
		GearCheck.Piece out = Gear.wornNow().get(GearCheck.PET);
		if (out != null && out.isEmpty()) return empty("pet", "No pet out", "Summon one and it shows here.");
		KitStore.SeenPet seen;
		int level = 0;
		if (out == null) {
			seen = Kit.STORE.activePet(profile);
		} else {
			var owned = Progression.owned();
			if (out.name().equalsIgnoreCase(owned.activePet)) level = owned.activePetLevel;
			seen = Kit.STORE.pet(profile, out.name(), level);
		}
		ItemStack st = seen == null ? ItemStack.EMPTY : Kit.stack(mc, seen.pet());
		if (!st.isEmpty()) return card("pet", st, "Pet", ", seen " + ago(seen.at(), now), true);
		if (out == null) return empty("pet", "Pet", "Open your pets menu once to see it here.");
		return empty("pet", (level > 0 ? "[Lvl " + level + "] " : "") + out.name(), "Open your pets menu once for its stats.");
	}

	private static Card card(String id, ItemStack st, String slotName, String after, boolean fromMenu) {
		List<String> lore = Kit.lore(st);
		KitText.Kind kind = KitText.kind(lore);
		String label = kind == null || kind.label().isEmpty() ? slotName : kind.label();
		// A pet's name starts with a grey level, so its card takes the rarity's colour.
		int rgb = id.equals("pet") ? -1 : color(st.getHoverName());
		if (rgb < 0 && kind != null) rgb = KitText.rarityColor(kind.rarity());
		return new Card(id, st, Kit.name(st), rgb < 0 ? Theme.TEXT : 0xFF000000 | Theme.readable(rgb), label + after, KitText.stats(lore), "", fromMenu);
	}

	private static Card empty(String id, String name, String hint) {
		return new Card(id, ItemStack.EMPTY, name, Theme.MUTED, "", List.of(), hint, false);
	}

	/** The colour the game shows a name in: the first coloured part, or a § code inside the text. -1 when it has none. */
	private static int color(Component name) {
		return name.visit((Style style, String text) -> {
			if (text.isBlank()) return Optional.<Integer>empty();
			int at = text.indexOf('§');
			if (at >= 0 && at + 1 < text.length() && "0123456789abcdef".indexOf(Character.toLowerCase(text.charAt(at + 1))) >= 0)
				return Optional.of(Theme.legacy(text.substring(at, at + 2)) & 0xFFFFFF);
			TextColor c = style.getColor();
			return c == null ? Optional.<Integer>empty() : Optional.of(c.getValue());
		}, Style.EMPTY).orElse(-1);
	}

	static String title(String slot) {
		return Character.toUpperCase(slot.charAt(0)) + slot.substring(1);
	}

	/** "just now", "5 min ago", "2 h ago", "3 days ago". */
	static String ago(long then, long now) {
		return dev.tige.coaltracker.gui.Pages.ago(then, now);
	}
}
