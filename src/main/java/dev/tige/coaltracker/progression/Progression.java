package dev.tige.coaltracker.progression;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.gear.GearCheck;
import dev.tige.coaltracker.gear.GearText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Game glue for the progression guide and loadout page (3.58.0, Tige's request of 2026-12-02). Reads,
 * without clicking or sending anything: worn armor and the inventory all the time, the tab list's pet and
 * Powders lines, and the /equipment, pets, Heart of the Mountain and attributes menus when the player opens
 * them. Saves progression.json per SkyBlock profile, with the matched stages for the website.
 */
public final class Progression {
	private Progression() {}

	private static final Gson GSON = new GsonBuilder().create();
	private static final int READ_EVERY_TICKS = 20;
	private static final int MENU_LOAD_TICKS = 10;
	private static final long SAVE_EVERY_MS = 30_000;

	private static Path file;
	private static final Map<String, Owned> profiles = new HashMap<>();
	private static final List<Guide> guides = new ArrayList<>();
	private static int readTimer;
	private static Screen lastScreen;
	private static int ticksOpen;
	private static boolean dirty;
	private static long savedAt;
	/** Pets seen per pets-menu page title this game, so other pages are kept when one page is read. */
	private static final Map<String, List<ItemFacts>> petPages = new LinkedHashMap<>();

	// Page state (not saved): which guide, stage and slot the page shows.
	public static int guideIndex = 0, stageIndex = -1;
	public static String slotKey = "";

	public static final List<String> GUIDE_IDS = List.of("mining-gemstone", "mining-coal");

	public static void init(Path dataDir) {
		file = dataDir.resolve("progression.json");
		loadGuides();
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable progression.json", e);
			}
		});
	}

	static void loadGuides() {
		guides.clear();
		for (String id : GUIDE_IDS) {
			try (InputStream in = Progression.class.getResourceAsStream("/assets/coaltracker/progression/" + id + ".json")) {
				if (in == null) continue;
				guides.add(Guide.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
			} catch (Exception e) {
				Mod.LOG.warn("Could not read progression guide " + id, e);
			}
		}
	}

	/** Development preview: use these guides instead of the shipped ones. */
	public static void previewGuides(List<Guide> g) {
		guides.clear();
		guides.addAll(g);
	}

	/** Development preview (-Dcoaltracker.preview=W_PROGRESSION): a made-up guide and gear. Never used in a game. */
	public static void preview() {
		String guide = """
				{"id":"preview","activity":"mining","method":"gemstone","title":"Gemstone mining (preview sample)",
				 "credit":{"guide":"Preview sample guide","authors":["Author One","Author Two"],"source":"Mining Cult","url":"https://discord.com","note":"Made-up content to check the layout."},
				 "stages":[
				  {"id":"s1","name":"Start setup","goal":"Ruby in 4 ticks","picks":[{"slot":"pet","item":"SCATHA"}],"steps":[{"text":"Reach HotM 4","check":"hotm","min":4}]},
				  {"id":"s2","name":"Titanium and powder","goal":"","picks":[],"steps":[{"text":"Reach HotM 7","check":"hotm","min":7}]},
				  {"id":"s3","name":"Crystal Hollows gems","goal":"Topaz in 4 ticks with Flow State","picks":[
				   {"slot":"helmet","item":"DIVAN_HELMET","alts":["GLOSSY_MINERAL_HELMET"],"gain":"+30 Mining Fortune","note":"Keep Glossy Mineral until the full Divan set is affordable.","enchants":[{"id":"growth","level":6},{"id":"protection","level":5}],"upgrades":[{"type":"recomb"},{"type":"gem","id":"PERFECT_AMBER","count":2},{"type":"reforge","id":"jaded"}]},
				   {"slot":"chestplate","item":"DIVAN_CHESTPLATE","alts":["GLOSSY_MINERAL_CHESTPLATE"],"enchants":[{"id":"growth","level":6}]},
				   {"slot":"leggings","item":"DIVAN_LEGGINGS","alts":["GLOSSY_MINERAL_LEGGINGS"],"enchants":[{"id":"growth","level":6}]},
				   {"slot":"boots","item":"DIVAN_BOOTS","alts":["GLOSSY_MINERAL_BOOTS"]},
				   {"slot":"necklace","item":"DIVAN_PENDANT"},
				   {"slot":"cloak","item":"TITANIUM_CLOAK"},
				   {"slot":"belt","item":"TITANIUM_BELT"},
				   {"slot":"gloves","item":"DWARVEN_HANDWARMERS","upgrades":[{"type":"recomb"}]},
				   {"slot":"pet","item":"SCATHA","upgrades":[{"type":"pet_level","level":100}]},
				   {"slot":"pet","item":"BAL","note":"Swap to Bal for Topaz."},
				   {"slot":"tool","item":"DIVAN_DRILL","gain":"Best gem drill","note":"Your drill is right; it still needs Pristine V and Perfect Amber gems.","enchants":[{"id":"pristine","level":5},{"id":"compact","level":10},{"id":"efficiency","level":10}],"upgrades":[{"type":"gem","id":"PERFECT_AMBER","count":2},{"type":"part","id":"GOBLIN_OMELETTE_BLUE_CHEESE"}]},
				   {"slot":"tool","item":"GEMSTONE_GAUNTLET"}],
				   "steps":[{"text":"Reach HotM 10 and take Gemstone Infusion","check":"hotm","min":10},{"text":"Have 2M Gemstone Powder to spend","check":"powder","key":"gemstone","min":2000000},{"text":"Build your accessory bag to 1,000 Magical Power","check":"mp","min":1000},{"text":"Learn a gemstone route","check":"manual"}]},
				  {"id":"s4","name":"Endgame","goal":"","picks":[],"steps":[{"text":"Max Professional","check":"manual"}]}]}
				""";
		previewGuides(List.of(Guide.parse(guide)));
		Owned o = new Owned();
		long now = System.currentTimeMillis();
		o.armorAt = o.inventoryAt = o.equipmentAt = o.petsAt = o.hotmAt = now - 600_000;
		o.armor.put("helmet", f("{id:'GLOSSY_MINERAL_HELMET',enchantments:{growth:6,protection:5},rarity_upgrades:1,modifier:'jaded'}", "Glossy Mineral Helmet", ItemFacts.WORN));
		o.armor.put("chestplate", f("{id:'DIVAN_CHESTPLATE',enchantments:{growth:6}}", "Divan's Chestplate", ItemFacts.WORN));
		o.armor.put("leggings", f("{id:'GLOSSY_MINERAL_LEGGINGS',enchantments:{growth:5}}", "Glossy Mineral Leggings", ItemFacts.WORN));
		o.equipment.put("gloves", f("{id:'DWARVEN_HANDWARMERS'}", "Dwarven Handwarmers", ItemFacts.EQUIPMENT));
		o.equipment.put("belt", f("{id:'TITANIUM_BELT'}", "Titanium Belt", ItemFacts.EQUIPMENT));
		o.inventory.add(f("{id:'DIVAN_DRILL',enchantments:{pristine:4,compact:10,efficiency:10},gems:{AMBER_0:'PERFECT'},drill_part_upgrade_module:'goblin_omelette_blue_cheese'}", "Divan's Drill", ItemFacts.INVENTORY));
		o.pets.add(f("{id:'PET',petInfo:'{\"type\":\"SCATHA\",\"tier\":\"LEGENDARY\"}'}", "[Lvl 100] Scatha", ItemFacts.PETS));
		o.hotmTier = 9;
		o.powder.put("gemstone", 2_450_000L);
		o.powder.put("mithril", 830_000L);
		previewOwned(o);
		stageIndex = 2;
		slotKey = "p10";
	}

	private static ItemFacts f(String json, String name, String where) {
		return ItemFacts.fromCustomData(JsonParser.parseString(json).getAsJsonObject(), name, where);
	}

	public static List<Guide> guides() {
		return guides;
	}

	private static synchronized void load(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles")) return;
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("profiles").entrySet())
			profiles.put(e.getKey(), Owned.fromJson(e.getValue().getAsJsonObject()));
	}

	/** The SkyBlock profile id, "" before one is known. */
	static String pid() {
		String p = Mod.PROFILE.currentId();
		return p == null ? "" : p;
	}

	public static synchronized Owned owned() {
		return profiles.computeIfAbsent(pid(), k -> new Owned());
	}

	/** Development preview: a made-up owned snapshot. */
	public static synchronized void previewOwned(Owned o) {
		profiles.put(pid(), o);
	}

	// ---- reading ----------------------------------------------------------------------------

	/** Every 2 s with the tab list lines: the pet out and the Powders widget. */
	public static void onTab(List<String> tab) {
		Owned o = owned();
		Map<String, Long> pw = dev.tige.coaltracker.coleweight.PowderWatch.read(tab);
		if (!pw.isEmpty()) {
			synchronized (Progression.class) {
				Map<String, Long> next = new LinkedHashMap<>();
				pw.forEach((k, v) -> next.put(MenuText.powderKey(k), v));
				if (!next.equals(o.powder)) {
					o.powder.clear();
					o.powder.putAll(next);
					dirty = true;
				}
				o.powderAt = System.currentTimeMillis();
			}
		}
		String pet = GearText.petFromTab(tab);
		if (pet != null) {
			int lvl = 0;
			for (String l : tab) if (l.contains("] " + pet)) lvl = Math.max(lvl, ItemFacts.petLevel(l));
			synchronized (Progression.class) {
				if (!pet.equals(o.activePet) || lvl != o.activePetLevel) dirty = true;
				o.activePet = pet;
				o.activePetLevel = lvl;
			}
		}
		// QA1 (4.0.0-beta.33): this reader never reported a match, so the Check list could never show it as seen.
		if (!pw.isEmpty() || pet != null) dev.tige.coaltracker.health.Health.hit("tab.progression");
	}

	public static void tick(Minecraft mc, boolean onSkyblock) {
		if (!onSkyblock || mc.player == null) return;
		readMenu(mc);
		if (++readTimer < READ_EVERY_TICKS) return;
		readTimer = 0;
		readWornAndInventory(mc);
		long now = System.currentTimeMillis();
		if (dirty && now - savedAt > SAVE_EVERY_MS) save();
	}

	private static void readWornAndInventory(Minecraft mc) {
		Map<String, ItemFacts> armor = new LinkedHashMap<>();
		put(armor, "helmet", mc.player.getItemBySlot(EquipmentSlot.HEAD));
		put(armor, "chestplate", mc.player.getItemBySlot(EquipmentSlot.CHEST));
		put(armor, "leggings", mc.player.getItemBySlot(EquipmentSlot.LEGS));
		put(armor, "boots", mc.player.getItemBySlot(EquipmentSlot.FEET));
		List<ItemFacts> inv = new ArrayList<>();
		var inventory = mc.player.getInventory();
		for (int i = 0; i < 36; i++) {
			ItemFacts f = facts(inventory.getItem(i), ItemFacts.INVENTORY);
			if (f != null && !f.id().equals("SKYBLOCK_MENU")) inv.add(f);
		}
		Owned o = owned();
		synchronized (Progression.class) {
			long now = System.currentTimeMillis();
			if (!armor.equals(o.armor) || !inv.equals(o.inventory)) dirty = true;
			o.armor.clear();
			o.armor.putAll(armor);
			o.armorAt = now;
			o.inventory.clear();
			o.inventory.addAll(inv);
			o.inventoryAt = now;
		}
	}

	private static void put(Map<String, ItemFacts> m, String slot, ItemStack st) {
		ItemFacts f = facts(st, ItemFacts.WORN);
		if (f != null) m.put(slot, f);
	}

	/** An item's facts from its custom data, or null when it is not a SkyBlock item. */
	public static ItemFacts facts(ItemStack stack, String where) {
		if (stack == null || stack.isEmpty()) return null;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) return null;
		String name = TextUtil.strip(stack.getHoverName().getString()).trim();
		// Audit P7 (3.62.0): the same item data (unchanged stack) is not copied and converted again every second.
		synchronized (FACTS) {
			Facted hit = FACTS.get(data);
			if (hit != null && hit.name().equals(name) && hit.where().equals(where)) return hit.facts();
		}
		JsonElement json = NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, data.copyTag());
		if (!json.isJsonObject()) return null;
		ItemFacts f = ItemFacts.fromCustomData(json.getAsJsonObject(), name, where);
		synchronized (FACTS) {
			if (FACTS.size() > 512) FACTS.clear();
			FACTS.put(data, new Facted(name, where, f));
		}
		return f;
	}

	private record Facted(String name, String where, ItemFacts facts) {}

	/** Facts by item data object (identity: an unchanged stack keeps the same object). */
	private static final java.util.Map<CustomData, Facted> FACTS = new java.util.IdentityHashMap<>();

	private static void readMenu(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
		if (++ticksOpen != MENU_LOAD_TICKS) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
		boolean equip = GearText.isEquipmentMenu(title), pets = MenuText.isPetsMenu(title), hotm = MenuText.isHotm(title), attr = MenuText.isAttributes(title);
		if (!equip && !pets && !hotm && !attr) return;
		Map<String, ItemFacts> eq = new LinkedHashMap<>();
		List<ItemFacts> petList = new ArrayList<>();
		Map<String, Integer> attributes = new LinkedHashMap<>();
		int tier = -1;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString()).trim();
			List<String> lore = lore(stack);
			if (equip) {
				String s = GearText.equipmentSlot(lore);
				ItemFacts f = facts(stack, ItemFacts.EQUIPMENT);
				if (s != null && f != null && !eq.containsKey(GearSlot.of(s))) eq.put(GearSlot.of(s), f);
			} else if (pets) {
				ItemFacts f = facts(stack, ItemFacts.PETS);
				if (f != null && f.isPet()) petList.add(f);
			} else if (hotm) {
				tier = Math.max(tier, MenuText.hotmTier(name, lore));
			} else {
				int lvl = MenuText.attributeLevel(lore);
				if (lvl >= 0 && !name.isEmpty() && !name.equalsIgnoreCase("Close") && !name.equalsIgnoreCase("Go Back")) attributes.put(name, lvl);
			}
		}
		Owned o = owned();
		long now = System.currentTimeMillis();
		synchronized (Progression.class) {
			if (equip) {
				o.equipment.clear();
				o.equipment.putAll(eq);
				o.equipmentAt = now;
				DebugCapture.log("progression", "equipment: " + eq.values().stream().map(ItemFacts::id).toList());
			} else if (pets) {
				petPages.put(title, petList);
				Map<String, ItemFacts> merged = new LinkedHashMap<>();
				for (ItemFacts f : o.pets) merged.put(f.petType() + "|" + f.petTier(), f);
				for (List<ItemFacts> page : petPages.values())
					for (ItemFacts f : page) {
						ItemFacts old = merged.get(f.petType() + "|" + f.petTier());
						if (old == null || f.petLevel() >= old.petLevel()) merged.put(f.petType() + "|" + f.petTier(), f);
					}
				o.pets.clear();
				o.pets.addAll(merged.values());
				o.petsAt = now;
				DebugCapture.log("progression", "pets page '" + title + "': " + petList.stream().map(f -> f.petType() + " " + f.petTier() + " " + f.petLevel()).toList());
			} else if (hotm) {
				if (tier >= 0) {
					o.hotmTier = tier;
					o.hotmAt = now;
				}
				DebugCapture.log("progression", "hotm menu '" + title + "' tier " + tier);
				if (tier < 0) dev.tige.coaltracker.health.Health.odd("menu.progression", "HotM menu with no tier recognised");
			} else {
				if (!attributes.isEmpty()) {
					o.attributes.putAll(attributes);
					o.attributesAt = now;
				}
				DebugCapture.log("progression", "attributes menu '" + title + "': " + attributes);
				if (attributes.isEmpty()) dev.tige.coaltracker.health.Health.odd("menu.progression", "attributes menu with no levels recognised");
			}
			dirty = true;
		}
		if (DebugCapture.isOn()) for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory() || slot.getItem().isEmpty()) continue;
			DebugCapture.log("progression", "  item '" + TextUtil.strip(slot.getItem().getHoverName().getString()) + "' lore " + lore(slot.getItem()));
		}
		dev.tige.coaltracker.health.Health.hit("menu.progression");
		save();
	}

	/** Gear's slot names to the guide's. */
	static final class GearSlot {
		static String of(String gear) {
			return switch (gear) {
				case GearCheck.NECKLACE -> "necklace";
				case GearCheck.CLOAK -> "cloak";
				case GearCheck.BELT -> "belt";
				case GearCheck.GLOVES -> "gloves";
				default -> gear.toLowerCase(java.util.Locale.ROOT);
			};
		}
	}

	private static List<String> lore(ItemStack stack) {
		List<String> lines = new ArrayList<>();
		ItemLore il = stack.get(DataComponents.LORE);
		if (il != null) for (Component l : il.lines()) lines.add(TextUtil.strip(l.getString()));
		return lines;
	}

	// ---- matching ---------------------------------------------------------------------------

	private static List<ItemFacts> storageCache = List.of();
	private static String storageKey = "";

	/** Items in Storage memory (ender chest, backpacks, vault) for this profile, as facts. Cached until a page changes. */
	public static List<ItemFacts> storage() {
		String profile = pid();
		var pages = dev.tige.coaltracker.backpacks.StorageMemory.STORE.pages(profile);
		StringBuilder key = new StringBuilder(profile);
		for (var pg : pages) key.append('|').append(pg.key()).append(pg.seen());
		if (key.toString().equals(storageKey)) return storageCache;
		List<ItemFacts> out = new ArrayList<>();
		for (var pg : pages)
			for (var s : pg.slots()) {
				ItemFacts f = ItemFacts.fromStackJson(s.item(), s.name(), ItemFacts.STORAGE);
				if (f != null) out.add(f);
			}
		storageCache = out;
		storageKey = key.toString();
		return out;
	}

	public static Match.Context context() {
		return new Match.Context(owned(), storage(), magicalPower(), Progression::price);
	}

	static Double price(String id) {
		double p = dev.tige.coaltracker.afford.Afford.price(id);
		return Double.isNaN(p) ? null : p;
	}

	/** Magical Power from the Accessories page (typed value wins), or -1 when the bag was never read. */
	public static int magicalPower() {
		try {
			var cat = dev.tige.coaltracker.accessories.Accessories.catalog();
			var bag = dev.tige.coaltracker.accessories.Accessories.STORE.bag(pid());
			if (bag == null) return -1;
			if (bag.mpOverride > 0) return bag.mpOverride;
			if (cat == null) return -1;
			return dev.tige.coaltracker.accessories.MpPlan.currentMp(cat, bag.owned(), bag.recombed());
		} catch (RuntimeException e) {
			return -1;
		}
	}

	public static void toggleManual(String key) {
		Owned o = owned();
		synchronized (Progression.class) {
			if (!o.manual.remove(key)) o.manual.add(key);
			dirty = true;
		}
		save();
	}

	/** Puts the buy command on the clipboard: /bz for Bazaar items, /ahs otherwise. Sends nothing. */
	public static String copyBuy(String id, String name) {
		boolean bz = Mod.PRICES.bazaar.quote(id) != null;
		String cmd = (bz ? "/bz " : "/ahs ") + name;
		Minecraft.getInstance().keyboardHandler.setClipboard(cmd);
		return cmd;
	}

	// ---- saving (progression.json, read by the website) -------------------------------------

	public static void save() {
		Path f = file;
		if (f == null) return;
		dirty = false;
		savedAt = System.currentTimeMillis();
		String json = GSON.toJson(toJson());
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save progression.json", e);
			}
		});
	}

	private static synchronized JsonObject toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", 1);
		root.addProperty("updatedAt", System.currentTimeMillis());
		JsonObject ps = new JsonObject();
		profiles.forEach((k, v) -> ps.add(k, v.toJson()));
		root.add("profiles", ps);
		// The current profile's matched stages, so the website shows the same as the mod.
		try {
			root.addProperty("viewProfile", pid());
			root.add("views", Export.views(guides, context()));
		} catch (RuntimeException e) {
			Mod.LOG.warn("Could not match progression guides for progression.json", e);
		}
		return root;
	}
}
