package dev.tige.coaltracker.kit;

import dev.tige.coaltracker.gear.GearCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Development only (-Dcoaltracker.preview=W_KIT, W_KIT_OPEN, W_KIT_EMPTY): a made-up kit on the preview player, so the viewer can be
 * looked at without Hypixel. The numbers are samples, not real items. Never used in a game.
 */
public final class KitPreview {
	private KitPreview() {}

	public static void show(Minecraft mc, String which) {
		if (!which.equals("KIT_EMPTY")) fill(mc);
		KitScreen s = new KitScreen(null);
		mc.gui.setScreen(s);
		String open = System.getProperty("coaltracker.previewKit", which.equals("KIT_OPEN") ? "hand" : "");
		if (!open.isEmpty()) s.previewOpen(open);
	}

	private static void fill(Minecraft mc) {
		KitCards.previewLoadout = "Gemstone mining";
		String gem = GEMS;
		worn(mc, EquipmentSlot.HEAD, item(Items.GOLDEN_HELMET, "§dJaded Helmet of Divan", "§7Health: §a+250", "§7Defense: §a+184", "§7Mining Speed: §a+202 §d(+60)", "§7Mining Fortune: §a+100 §d(+40)", gem, "", "§9Growth VI§9, Protection VI", "", "§d§l§ka§r §d§lMYTHIC HELMET §d§l§ka"));
		worn(mc, EquipmentSlot.CHEST, item(Items.GOLDEN_CHESTPLATE, "§dJaded Chestplate of Divan", "§7Health: §a+350", "§7Defense: §a+184", "§7Mining Speed: §a+202 §d(+60)", "§7Mining Fortune: §a+100 §d(+40)", gem, "", "§9Growth VI§9, Protection VI", "", "§d§l§ka§r §d§lMYTHIC CHESTPLATE §d§l§ka"));
		worn(mc, EquipmentSlot.LEGS, item(Items.GOLDEN_LEGGINGS, "§dJaded Leggings of Divan", "§7Health: §a+280", "§7Defense: §a+224", "§7Mining Speed: §a+202 §d(+60)", "§7Mining Fortune: §a+100 §d(+40)", gem, "", "§d§l§ka§r §d§lMYTHIC LEGGINGS §d§l§ka"));
		worn(mc, EquipmentSlot.FEET, item(Items.GOLDEN_BOOTS, "§dJaded Boots of Divan", "§7Health: §a+230", "§7Defense: §a+164", "§7Mining Speed: §a+202 §d(+60)", "§7Mining Fortune: §a+100 §d(+40)", gem, "", "§d§l§ka§r §d§lMYTHIC BOOTS §d§l§ka"));

		var inv = mc.player.getInventory();
		inv.setItem(inv.getSelectedSlot(), item(Items.PRISMARINE_SHARD, "§dAuspicious Divan's Drill", "§8Breaking Power 10", "", "§7Damage: §c+75", "§7Mining Speed: §a+2,190 §9(+90) §d(+300)", "§7Mining Fortune: §a+285 §9(+35) §d(+100)", "§7Pristine: §a+5",
				gem, "", "§d§lFlowstate III§9, Compact X", "§9Efficiency X, Experience IV", "§9Fortune IV, Lapidary V", "§9Prismatic V, Pristine V", "", "§9Perfectly-Cut Fuel Tank", "§7Fuel Tank Part", "", "§9Amber-Polished Drill Engine", "§7Engine Part", "",
				"§9Blue Cheese Goblin Omelette", "§7Upgrade Module", "", "§7Fuel: §297,430§8/100k", "", "§6Ability: Mining Speed Boost  §e§lRIGHT CLICK", "§7Grants §a+250% §6⸕ Mining Speed §7for §a20s§7.", "§8Cooldown: §a120s", "", "§4❣ §cRequires §5Heart of the Mountain Tier 7§c.", "", "§d§l§ka§r §d§lMYTHIC DRILL §d§l§ka"));
		int at = (inv.getSelectedSlot() + 1) % 9;
		inv.setItem(at, item(Items.BOW, "§dHasty Terminator", "§7Damage: §c+365", "§7Strength: §c+80", "§7Crit Damage: §c+300%", "§7Bonus Attack Speed: §c+40%", "", "§6Shortbow: Instantly shoots!", "", "§d§l§ka§r §d§lMYTHIC BOW §d§l§ka"));
		inv.setItem((at + 1) % 9, item(Items.IRON_SWORD, "§dHeroic Hyperion §6✪✪✪✪✪", "§7Gear Score: §d1,144", "§7Damage: §c+320", "§7Strength: §c+230", "§7Intelligence: §a+525", "§7Ferocity: §a+33", "", "§6Ability: Wither Impact  §e§lRIGHT CLICK", "", "§d§l§ka§r §d§lMYTHIC DUNGEON SWORD §d§l§ka"));
		if (Boolean.getBoolean("coaltracker.previewKitMany")) {
			for (int i = 2; i < 6; i++) inv.setItem((at + i) % 9, item(Items.GOLDEN_AXE, "§6Sample Axe " + i, "§7Sweep: §a+" + 10 * i, "", "§6§lLEGENDARY AXE"));
			inv.setItem((at + 6) % 9, item(Items.COBBLESTONE, "§fCobblestone", "§f§lCOMMON"));
		}

		Map<String, KitStore.Saved> eq = new LinkedHashMap<>();
		eq.put(GearCheck.NECKLACE, saved(mc, necklace(), 0));
		eq.put(GearCheck.CLOAK, saved(mc, cloak(), 0));
		eq.put(GearCheck.GLOVES, saved(mc, gloves(), 0));
		long now = System.currentTimeMillis();
		Kit.STORE.setEquipment(Kit.profile(), eq, now - 2 * 3_600_000L);
		Kit.STORE.putPet(Kit.profile(), "sample", saved(mc, pet("Scatha", 100, true), 100), true, now - 26 * 3_600_000L);
	}

	private static final String GEMS = "§6[§a⸕§6] [§a⸕§6] [§a⸕§6] [§a☘§6] [§a☘§6]";

	private static ItemStack necklace() {
		return item(Items.CHAIN_COMMAND_BLOCK, "§dGlistening Pendant of Divan", "§7Mining Speed: §a+172", "§7Mining Fortune: §a+65", "§7Cold Resistance: §a+10", GEMS, "", "§d§l§ka§r §d§lMYTHIC NECKLACE §d§l§ka", "", "§eClick to unequip!");
	}

	private static ItemStack cloak() {
		return item(Items.LAPIS_LAZULI, "§6Glistening Sapphire Cloak", "§7Mining Speed: §a+30", "§7Mining Fortune: §a+26", "", "§6§lLEGENDARY CLOAK", "", "§eClick to unequip!");
	}

	private static ItemStack gloves() {
		return item(Items.LEATHER, "§5Dwarven Handwarmers", "§7Mining Speed: §a+45", "§7Mining Fortune: §a+30", "§7Cold Resistance: §a+5", "", "§5§lEPIC GLOVES");
	}

	private static ItemStack pet(String name, int level, boolean out) {
		return item(Items.STONE, "§7[Lvl " + level + "] §6" + name, "§8Mining Pet", "", "§7Defense: §a+" + level, "§7Mining Speed: §a+" + level, "", "§6Grounded", "§7Gain §a+200 §6☘ Mining Fortune§7.", "",
				"§6§lLEGENDARY", "", out ? "§cClick to despawn!" : "§eClick to summon!");
	}

	private static int menuTicks;

	/**
	 * Development only (-Dcoaltracker.preview=KITMENU3D): the singleplayer server opens a made-up "Stats & Equipment" menu, then
	 * "(1/2) Equipment Sets", which must not be read, then "Pets", and then the viewer shows what was read from them.
	 */
	public static void menus(Minecraft mc) {
		Kit.tick(mc);
		var server = mc.getSingleplayerServer();
		if (server == null) return;
		int t = ++menuTicks;
		if (t == 1) menu(server, "Stats & Equipment", necklace(), cloak(), gloves());
		else if (t == 60) menu(server, "(1/2) Equipment Sets", item(Items.STICK, "§cWrong Belt", "§6§lLEGENDARY BELT"));
		else if (t == 120) menu(server, "Pets", pet("Bal", 63, false), pet("Scatha", 100, true), pet("Scatha", 12, false));
		else if (t == 180) mc.gui.setScreen(new KitScreen(null));
	}

	private static void menu(net.minecraft.server.MinecraftServer server, String title, ItemStack... items) {
		server.execute(() -> {
			var box = new net.minecraft.world.SimpleContainer(54);
			for (int i = 0; i < items.length; i++) box.setItem(10 + 9 * i, items[i]);
			server.getPlayerList().getPlayers().getFirst().openMenu(new net.minecraft.world.SimpleMenuProvider(
					(id, inv, p) -> net.minecraft.world.inventory.ChestMenu.sixRows(id, inv, box), Component.literal(title)));
		});
	}

	private static KitStore.Saved saved(Minecraft mc, ItemStack st, int level) {
		KitText.Pet p = KitText.pet(Kit.name(st));
		return Kit.saved(mc, st, p == null ? Kit.name(st) : p.name(), level);
	}

	private static void worn(Minecraft mc, EquipmentSlot slot, ItemStack st) {
		mc.player.setItemSlot(slot, st);
	}

	private static ItemStack item(Item base, String name, String... lore) {
		ItemStack st = new ItemStack(base);
		st.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(s -> s.withItalic(false)));
		List<Component> lines = new ArrayList<>();
		for (String l : lore) lines.add(Component.literal(l).withStyle(s -> s.withItalic(false)));
		st.set(DataComponents.LORE, new ItemLore(lines));
		return st;
	}
}
