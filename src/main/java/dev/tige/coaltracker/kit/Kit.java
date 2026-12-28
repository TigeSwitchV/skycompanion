package dev.tige.coaltracker.kit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Menus;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.SafeFiles;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.gear.GearText;
import dev.tige.coaltracker.health.Health;
import dev.tige.coaltracker.progression.MenuText;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Game glue of the kit viewer (KV1 to KV9, 4.0.0-beta.48, Tige's request of 2026-12-28). Armor and tools are the
 * local player's own items, read when the screen is open. Equipment and pets are only sent while their menus are
 * open, so whatever the player opens is copied into {@link KitStore}. Read-only: it never opens a menu, clicks a
 * slot, changes gear or sends anything, and it never looks at another player.
 */
public final class Kit {
	private Kit() {}

	public static final KitStore STORE = new KitStore();
	/** Opens the viewer; unbound until set in Controls. */
	public static KeyMapping key;

	private static final int MENU_LOAD_TICKS = 10, RECHECK_TICKS = 10;

	private static Path file;
	private static Screen lastScreen;
	private static int ticksOpen;
	/** The open menu's items as last read, by slot, so an unchanged menu is not encoded again. */
	private static final Map<Integer, ItemStack> seen = new HashMap<>();
	/** Items rebuilt from their saved form. Client thread only. */
	private static final Map<JsonElement, ItemStack> built = new IdentityHashMap<>();

	public static void init(Path dataDir) {
		file = dataDir.resolve("kit.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) STORE.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable kit.json", e);
			}
		});
	}

	private static void save() {
		if (file == null) return;
		IoThread.run(() -> {
			try {
				SafeFiles.write(file, STORE.toJson());
			} catch (Exception e) {
				Mod.LOG.warn("Could not save kit.json", e);
			}
		});
	}

	public static void open(Minecraft mc, Screen parent) {
		if (mc.player != null) mc.gui.setScreen(new KitScreen(parent));
	}

	static String profile() {
		String p = Mod.PROFILE.currentId();
		return p == null ? "" : p;
	}

	// ---- reading the menus the player opens -------------------------------------------------------

	/** Every client tick on SkyBlock. Looks at the equipment and pets menus twice a second while one is open. */
	public static void tick(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			seen.clear();
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null || mc.level == null) return;
		if (++ticksOpen < MENU_LOAD_TICKS || (ticksOpen - MENU_LOAD_TICKS) % RECHECK_TICKS != 0) return;
		String title = Menus.title(screen);
		boolean equipment = GearText.isEquipmentMenu(title), pets = !equipment && MenuText.isPetsMenu(title);
		if (!equipment && !pets) return;

		List<Slot> slots = new ArrayList<>();
		boolean changed = false;
		for (Slot s : acs.getMenu().slots) {
			if (s.container == mc.player.getInventory()) continue;
			slots.add(s);
			ItemStack before = seen.get(s.index);
			if (before != null && ItemStack.matches(before, s.getItem())) continue;
			seen.put(s.index, s.getItem().copy());
			changed = true;
		}
		if (!changed) return;
		if (equipment ? readEquipment(mc, slots) : readPets(mc, slots)) {
			Health.hit("menu.kit");
			save();
		}
	}

	private static boolean readEquipment(Minecraft mc, List<Slot> slots) {
		Map<String, KitStore.Saved> eq = new LinkedHashMap<>();
		for (Slot s : slots) {
			ItemStack st = s.getItem();
			if (st.isEmpty()) continue;
			String slot = KitText.equipmentSlot(KitText.kind(lore(st)));
			if (slot != null) eq.putIfAbsent(slot, saved(mc, st, name(st), 0));
		}
		// Nothing recognised: keep the last reading rather than guess that everything was taken off.
		if (eq.isEmpty()) return false;
		STORE.setEquipment(profile(), eq, System.currentTimeMillis());
		DebugCapture.log("kit", "equipment: " + eq.keySet());
		return true;
	}

	private static boolean readPets(Minecraft mc, List<Slot> slots) {
		long now = System.currentTimeMillis();
		int n = 0;
		// The pet that is out goes last, so of two pets that can't be told apart its tooltip is the one kept.
		for (boolean out : new boolean[]{false, true}) for (Slot s : slots) {
			ItemStack st = s.getItem();
			KitText.Pet pet = st.isEmpty() ? null : KitText.pet(name(st));
			if (pet == null) continue;
			List<String> lore = lore(st);
			KitText.Kind kind = KitText.kind(lore);
			if (kind == null || KitText.isActivePet(lore) != out) continue;
			STORE.putPet(profile(), petKey(st, pet, kind), saved(mc, st, pet.name(), pet.level()), out, now);
			n++;
		}
		if (n > 0) DebugCapture.log("kit", "pets: " + n);
		return n > 0;
	}

	/** The pet's own id, or its name, rarity and level when it carries none. */
	private static String petKey(ItemStack st, KitText.Pet pet, KitText.Kind kind) {
		CustomData data = st.get(DataComponents.CUSTOM_DATA);
		if (data != null) {
			var tag = data.copyTag();
			String id = tag.getStringOr("uuid", "");
			if (id.isEmpty()) try {
				JsonObject info = JsonParser.parseString(tag.getStringOr("petInfo", "{}")).getAsJsonObject();
				for (String k : List.of("uuid", "uniqueId")) if (id.isEmpty() && info.has(k)) id = info.get(k).getAsString();
			} catch (RuntimeException ignored) {
			}
			if (!id.isEmpty()) return id;
		}
		return pet.name() + "|" + kind.rarity() + "|" + pet.level();
	}

	static KitStore.Saved saved(Minecraft mc, ItemStack st, String name, int level) {
		JsonElement json = null;
		try {
			json = ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess()), st).result().orElse(null);
		} catch (RuntimeException e) {
			Mod.LOG.warn("Could not copy an item for the kit viewer", e);
		}
		return new KitStore.Saved(name, level, json);
	}

	// ---- items ------------------------------------------------------------------------------------

	/** The saved item as the game's own item again, or empty when it cannot be read back. */
	static ItemStack stack(Minecraft mc, KitStore.Saved s) {
		if (s == null || s.item() == null || mc.level == null) return ItemStack.EMPTY;
		if (built.size() > 64) built.clear();
		return built.computeIfAbsent(s.item(), j -> {
			try {
				return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess()), j).result().orElse(ItemStack.EMPTY);
			} catch (RuntimeException e) {
				return ItemStack.EMPTY;
			}
		});
	}

	static String name(ItemStack st) {
		return TextUtil.strip(st.getHoverName().getString()).trim();
	}

	static List<String> lore(ItemStack st) {
		List<String> out = new ArrayList<>();
		ItemLore il = st.get(DataComponents.LORE);
		if (il != null) for (Component l : il.lines()) out.add(TextUtil.strip(l.getString()));
		return out;
	}
}
