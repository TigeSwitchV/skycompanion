package dev.tige.coaltracker.gear;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Wrong gear warning (3.17.0, Tige's pick of idea G21 on 2026-11-27). Game glue around
 * {@link GearCheck}. Reads only what the client already has: the player's own armor slots and held
 * item, the pet from the tab list or the summon chat line, and the /equipment menu while the
 * player has it open. When a skill's first action happens (a block mined, a cast, a log broken)
 * and something does not fit, one chat line and a short on-screen title. Never swaps gear, opens
 * a menu, clicks or sends anything.
 */
public final class Gear {
	private Gear() {}

	public static final GearStore STORE = new GearStore();
	private static final int READ_EVERY_TICKS = 20;
	private static final int MENU_LOAD_TICKS = 10;
	private static final long TITLE_MS = 4_000;

	private static Path file;
	private static int readTimer;
	private static Screen lastScreen;
	private static int ticksOpen;

	/** The pet from the tab list (null = no pet line) and from chat (null = no line seen, "" = despawned). */
	private static volatile String tabPet, chatPet;
	private static volatile Map<String, GearCheck.Piece> worn = new LinkedHashMap<>();

	/** Per session: problems already warned about, and whether the first check (with the tool) happened. */
	private static String checkedSession = "";
	private static Activity checkedActivity = null;
	private static final Set<String> warned = new HashSet<>();
	private static boolean firstDone;

	private static volatile String titleText, titleSub;
	private static volatile long titleUntil;
	private static volatile String lastWarning = "";

	public static void init(Path dataDir) {
		file = dataDir.resolve("gear.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) STORE.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable gear.json", e);
			}
		});
	}

	private static void save() {
		if (file == null) return;
		String json = STORE.toJson();
		IoThread.run(() -> {
			try {
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save gear.json", e);
			}
		});
	}

	public static boolean enabled(Activity a) {
		return switch (a) {
			case MINING -> Mod.cfg.gearWarnMining;
			case FISHING -> Mod.cfg.gearWarnFishing;
			case FORAGING -> Mod.cfg.gearWarnForaging;
			case SLAYER -> Mod.cfg.gearWarnSlayer;
			case DUNGEONS -> Mod.cfg.gearWarnDungeons;
			case DIANA -> Mod.cfg.gearWarnDiana;
		};
	}

	public static void toggle(Activity a) {
		switch (a) {
			case MINING -> Mod.cfg.gearWarnMining = !Mod.cfg.gearWarnMining;
			case FISHING -> Mod.cfg.gearWarnFishing = !Mod.cfg.gearWarnFishing;
			case FORAGING -> Mod.cfg.gearWarnForaging = !Mod.cfg.gearWarnForaging;
			case SLAYER -> Mod.cfg.gearWarnSlayer = !Mod.cfg.gearWarnSlayer;
			case DUNGEONS -> Mod.cfg.gearWarnDungeons = !Mod.cfg.gearWarnDungeons;
			case DIANA -> Mod.cfg.gearWarnDiana = !Mod.cfg.gearWarnDiana;
		}
	}

	/** Every 2 s on SkyBlock with the tab list lines. */
	public static void onTab(List<String> tab) {
		tabPet = GearText.petFromTab(tab);
		if (tabPet != null) dev.tige.coaltracker.health.Health.hit("tab.pet");
	}

	public static void onChat(String line) {
		String p = GearText.petFromChat(line);
		if (p != null) {
			dev.tige.coaltracker.health.Health.hit("chat.pet");
			chatPet = p;
			DebugCapture.log("gear", "pet from chat: " + (p.isEmpty() ? "none" : p));
		}
	}

	/** Every client tick. */
	public static void tick(Minecraft mc, boolean onSkyblock) {
		if (!onSkyblock || mc.player == null) return;
		readMenu(mc);
		if (++readTimer < READ_EVERY_TICKS) return;
		readTimer = 0;
		worn = readWorn(mc);
		dev.tige.coaltracker.loadout.Loadouts.onWorn(worn);

		long now = System.currentTimeMillis();
		Activity a = Mod.sessions == null ? null : Mod.sessions.activity();
		if (a == null || !acting(a, now)) return;
		String session = Mod.sessions.id();
		if (!session.equals(checkedSession) || a != checkedActivity) {
			checkedSession = session;
			checkedActivity = a;
			warned.clear();
			firstDone = false;
		}
		boolean withTool = !firstDone;
		firstDone = true;
		if (!enabled(a)) return;
		// Loadout awareness (3.84.0): a known Hypixel loadout is checked by name when loadouts are marked for this skill.
		List<GearCheck.Problem> problems = GearCheck.checkLoadout(dev.tige.coaltracker.loadout.Loadouts.hypixelNow(),
				dev.tige.coaltracker.loadout.Loadouts.STORE.expected(Mod.PROFILE.currentId(), a));
		if (problems == null) problems = GearCheck.check(a, worn, STORE.sets(Mod.PROFILE.currentId(), a), withTool);
		List<GearCheck.Problem> fresh = new ArrayList<>();
		for (GearCheck.Problem p : problems) if (warned.add(p.key())) fresh.add(p);
		if (fresh.isEmpty()) return;
		String line = GearCheck.chatLine(a, fresh);
		lastWarning = line;
		dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.GEAR, line);
		if (Mod.cfg.notifySound) mc.player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f, 0.8f);
		if (Mod.cfg.gearWarnTitle) {
			titleText = "Wrong gear for " + a.label;
			StringBuilder sub = new StringBuilder();
			for (GearCheck.Problem p : fresh) {
				if (sub.length() > 0) sub.append(", ");
				String t = p.text();
				int cut = t.indexOf(" §7(");
				sub.append(cut > 0 ? t.substring(0, cut) : t);
			}
			titleSub = sub.toString();
			titleUntil = now + TITLE_MS;
		}
		DebugCapture.log("gear", "warning: " + TextUtil.strip(line));
	}

	/** The skill's first action: the mining clock running, a cast, a log broken. */
	private static boolean acting(Activity a, long now) {
		return switch (a) {
			case MINING -> Mod.miningNow() && Mod.miningSession() && !Mod.TRACKER.paused && !Mod.TRACKER.stopped && !Mod.TRACKER.isIdle(Mod.cfg);
			case FISHING -> Mod.FISHING.activeNow(now);
			case FORAGING -> Mod.FORAGING.brokeRecently(now);
			case SLAYER -> Mod.SLAYER.activeNow(now);
			case DUNGEONS -> Mod.DUNGEONS.inDungeon();
			case DIANA -> Mod.DIANA.activeNow(now);
		};
	}

	/** What the player wears now. Slots that are not known (no pet line, /equipment never opened) are left out. */
	static Map<String, GearCheck.Piece> readWorn(Minecraft mc) {
		Map<String, GearCheck.Piece> out = new LinkedHashMap<>();
		out.put(GearCheck.HELMET, piece(mc.player.getItemBySlot(EquipmentSlot.HEAD)));
		out.put(GearCheck.CHESTPLATE, piece(mc.player.getItemBySlot(EquipmentSlot.CHEST)));
		out.put(GearCheck.LEGGINGS, piece(mc.player.getItemBySlot(EquipmentSlot.LEGS)));
		out.put(GearCheck.BOOTS, piece(mc.player.getItemBySlot(EquipmentSlot.FEET)));
		String pet = tabPet != null ? tabPet : chatPet;
		if (pet != null) {
			Activity ps = GearText.skillOfPet(pet);
			out.put(GearCheck.PET, pet.isEmpty() ? GearCheck.Piece.empty()
					: new GearCheck.Piece(pet, pet, ps == null ? EnumSet.noneOf(Activity.class) : EnumSet.of(ps)));
		}
		out.putAll(STORE.equipment(Mod.PROFILE.currentId()));
		out.put(GearCheck.TOOL, piece(mc.player.getMainHandItem()));
		return out;
	}

	private static GearCheck.Piece piece(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return GearCheck.Piece.empty();
		String id = InventoryScanner.skyblockId(stack);
		String name = TextUtil.strip(stack.getHoverName().getString()).trim();
		if (id.isEmpty()) id = name;
		return new GearCheck.Piece(id, name, GearText.skillsOfLore(lore(stack)));
	}

	private static List<String> lore(ItemStack stack) {
		List<String> lines = new ArrayList<>();
		ItemLore il = stack.get(DataComponents.LORE);
		if (il != null) for (Component l : il.lines()) lines.add(TextUtil.strip(l.getString()));
		return lines;
	}

	/** The /equipment menu while open: whatever necklace, cloak, belt and gloves it shows. */
	private static void readMenu(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
		if (++ticksOpen != MENU_LOAD_TICKS) return;
		if (!GearText.isEquipmentMenu(dev.tige.coaltracker.core.Menus.title(screen))) return;
		Map<String, GearCheck.Piece> eq = new LinkedHashMap<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			List<String> lore = lore(stack);
			String s = GearText.equipmentSlot(lore);
			if (s == null || eq.containsKey(s)) continue;
			String id = InventoryScanner.skyblockId(stack);
			String name = TextUtil.strip(stack.getHoverName().getString()).trim();
			eq.put(s, new GearCheck.Piece(id.isEmpty() ? name : id, name, GearText.skillsOfLore(lore)));
		}
		if (eq.isEmpty()) {
			DebugCapture.log("gear", "equipment menu open but no necklace, cloak, belt or gloves recognised");
			dev.tige.coaltracker.health.Health.odd("menu.equipment", "equipment menu with no necklace, cloak, belt or gloves recognised");
			return; // nothing recognised: keep the last reading rather than guess
		}
		dev.tige.coaltracker.health.Health.hit("menu.equipment");
		// Empty slots show a placeholder with no rarity line; mark them empty so a missing piece is known.
		for (String s : List.of(GearCheck.NECKLACE, GearCheck.CLOAK, GearCheck.BELT, GearCheck.GLOVES)) eq.putIfAbsent(s, GearCheck.Piece.empty());
		if (STORE.setEquipment(Mod.PROFILE.currentId(), eq, System.currentTimeMillis())) save();
		DebugCapture.log("gear", "equipment menu: " + eq.values().stream().map(GearCheck.Piece::name).toList());
	}

	// ---- dashboard -------------------------------------------------------------------------

	/** What the player wears now, as last read (once a second on SkyBlock). */
	public static Map<String, GearCheck.Piece> wornNow() {
		return new LinkedHashMap<>(worn);
	}

	public static String lastWarning() { return lastWarning; }

	/** Saves what the player wears now as gear for a skill. Returns a message for the page. */
	public static String saveCurrent(Activity a) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return "Join SkyBlock first.";
		Map<String, GearCheck.Piece> now = readWorn(mc);
		worn = now;
		boolean added = STORE.addSet(Mod.PROFILE.currentId(), a, now);
		if (added) save();
		return added ? "Saved as " + a.label + " gear." : "That gear is already saved for " + a.label + ".";
	}

	public static void forget(Activity a, int index) {
		if (STORE.removeSet(Mod.PROFILE.currentId(), a, index)) save();
	}

	/** Paints the short title. Hidden while any menu or chat is open. */
	public static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		String t = titleText, sub = titleSub;
		if (t == null || mc.player == null || mc.gui.screen() != null) return;
		if (System.currentTimeMillis() > titleUntil) {
			titleText = null;
			return;
		}
		int y = g.guiHeight() / 3;
		big(g, mc, t, y, 2.5f, 0xFFFF5555);
		if (sub != null && !sub.isEmpty()) big(g, mc, sub, y + 28, 1.25f, 0xFFFFFFFF);
	}

	private static void big(GuiGraphicsExtractor g, Minecraft mc, String text, int y, float scale, int color) {
		float w = mc.font.width(text) * scale;
		if (w > g.guiWidth() - 16) {
			scale *= (g.guiWidth() - 16) / w;
			w = mc.font.width(text) * scale;
		}
		g.pose().pushMatrix();
		g.pose().translate((g.guiWidth() - w) / 2f, y);
		g.pose().scale(scale, scale);
		g.text(mc.font, text, 0, 0, color, true);
		g.pose().popMatrix();
	}
}
