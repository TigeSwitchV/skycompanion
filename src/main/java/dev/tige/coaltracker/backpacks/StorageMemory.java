package dev.tige.coaltracker.backpacks;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.health.Health;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Storage memory and search (3.20.0, Tige's pick of idea G3 on 2026-11-27). While the player has
 * an Ender Chest page, a backpack or the Personal Vault open, the mod copies what is on screen
 * (and the player's own inventory every few seconds) into {@code storage.json}, so the dashboard
 * Storage page can show every page without opening it. Storage menus also get a search bar under
 * the chest that highlights matching slots.
 * <p>
 * Read-only: it never opens a menu, clicks a slot or sends anything. The search bar only takes
 * typing and clicks on itself, and while it is focused it keeps keys away from the menu, so
 * number keys cannot move items by accident.
 */
public final class StorageMemory {
	private StorageMemory() {}

	public static final StorageStore STORE = new StorageStore();

	private static final int LOAD_TICKS = 6, RECHECK_TICKS = 10, INVENTORY_TICKS = 60;
	private static final long SAVE_EVERY_MS = 20_000;
	private static final int BAR_H = 16;

	private static Path storeFile;
	private static boolean dirty;
	private static long lastSave;
	private static Screen lastScreen;
	private static int ticksOpen, invTicks;

	// Search bar state: the query stays between pages so you can flick through backpacks.
	static String query = "";
	static boolean focused;
	private static int caretTicks;
	/** Menu slots (by menu index) that match the query, worked out on the screen tick. */
	private static final BitSet matchSlots = new BitSet();
	private static final BitSet filledSlots = new BitSet();
	private static String hereText = "", elsewhereText = "";

	/** Stacks already rebuilt from their saved JSON (or copied from the open menu). */
	private static final Map<StorageStore.Slot, ItemStack> stacks = new IdentityHashMap<>();

	public static void init(Path dataDir) {
		storeFile = dataDir.resolve("storage.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(storeFile)) STORE.load(Files.readString(storeFile));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable storage.json", e);
			}
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
			String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
			String key = StorageText.key(title);
			boolean overview = StorageText.isOverview(title);
			if (key == null && !overview) return;
			if (overview) StorageOverlay.opened();
			ScreenEvents.afterTick(screen).register(s -> updateMatches(acs, key, overview));
			ScreenEvents.afterBackground(screen).register((s, g, mx, my, d) -> {
				if (!(overview && StorageOverlay.active(s))) drawHighlights(g, acs, true);
			});
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> {
				if (overview && StorageOverlay.active(s)) {
					StorageOverlay.draw(g, acs, mx, my);
					return;
				}
				drawHighlights(g, acs, false);
				drawBar(g, acs, mx, my);
				if (overview) StorageOverlay.draw(g, acs, mx, my); // the "Storage preview" button
			});
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> overview && StorageOverlay.active(s) ? StorageOverlay.key(s, e) : allowKey(s, e));
			ScreenKeyboardEvents.allowCharType(screen).register(StorageMemory::allowChar);
			ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
				if (overview && StorageOverlay.enabled()) {
					if (StorageOverlay.active(s)) return StorageOverlay.click(acs, e); // never reaches the menu
					if (!StorageOverlay.click(acs, e)) return false; // the "Storage preview" button
				}
				return allowClick(acs, e);
			});
			if (overview) {
				ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> !StorageOverlay.active(s));
				ScreenMouseEvents.allowMouseDrag(screen).register((s, e, dx, dy) -> !StorageOverlay.active(s));
				ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, sx, sy) -> StorageOverlay.scroll(s, sy));
			}
			ScreenEvents.remove(screen).register(s -> {
				focused = false;
				if (key != null) Health.guard("menu.storage", title, () -> readOpen(mc, acs, key, title));
				flush(true);
			});
		});
	}

	/** True while the Storage preview covers this screen (other menu add-ons stay hidden then). */
	public static boolean previewCovers(Screen s) {
		return s != null && StorageOverlay.active(s) && StorageText.isOverview(dev.tige.coaltracker.core.Menus.title(s));
	}

	// ---- reading ---------------------------------------------------------------------------------

	/** Called every client tick. Reads an open storage page twice a second and the inventory every few seconds. */
	public static void tick(Minecraft mc, String profileId) {
		if (!Mod.cfg.storageMemory || mc.player == null) return;
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
		}
		if (screen instanceof AbstractContainerScreen<?> acs) {
			ticksOpen++;
			if (ticksOpen >= LOAD_TICKS && (ticksOpen - LOAD_TICKS) % RECHECK_TICKS == 0) {
				String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
				String key = StorageText.key(title);
				if (key != null) readOpen(mc, acs, key, title);
			}
		}
		if (Mod.cfg.storageInventory && Mod.LOCATION.onSkyblock() && ++invTicks >= INVENTORY_TICKS) {
			invTicks = 0;
			readInventory(mc, profileId);
		}
		flush(false);
	}

	private static void readOpen(Minecraft mc, AbstractContainerScreen<?> acs, String key, String title) {
		if (!Mod.cfg.storageMemory || mc.player == null || mc.level == null) return;
		AbstractContainerMenu menu = acs.getMenu();
		Inventory inv = mc.player.getInventory();
		List<ItemStack> own = new ArrayList<>();
		for (Slot slot : menu.slots) if (slot.container != inv) own.add(slot.getItem());
		int rows = own.size() / 9;
		if (rows == 0) return;
		List<StorageText.Cell> cells = new ArrayList<>();
		for (int i = 0; i < rows * 9; i++) {
			ItemStack st = own.get(i);
			cells.add(new StorageText.Cell(st.isEmpty(), !InventoryScanner.skyblockId(st).isEmpty()));
		}
		boolean[] chrome = StorageText.chromeRows(cells);
		HolderLookup.Provider reg = mc.level.registryAccess();
		List<StorageStore.Slot> slots = new ArrayList<>();
		List<ItemStack> live = new ArrayList<>();
		int kept = 0;
		for (int r = 0; r < rows; r++) {
			if (chrome[r]) continue;
			for (int c = 0; c < 9; c++) {
				ItemStack st = own.get(r * 9 + c);
				if (st.isEmpty()) continue;
				slots.add(slotOf(kept * 9 + c, st, reg));
				live.add(st.copy());
			}
			kept++;
		}
		Health.hit("menu.storage");
		record(mc, key, title, Math.max(1, kept), slots, live);
	}

	/** Last read of each inventory slot (audit P1): the stack as it was and its encoded slot. */
	private static final ItemStack[] invCopies = new ItemStack[36];
	private static final StorageStore.Slot[] invSlots = new StorageStore.Slot[36];

	private static void readInventory(Minecraft mc, String profileId) {
		if (mc.level == null) return;
		Inventory inv = mc.player.getInventory();
		HolderLookup.Provider reg = mc.level.registryAccess();
		List<StorageStore.Slot> slots = new ArrayList<>();
		List<ItemStack> live = new ArrayList<>();
		// Shown like the game does: three rows of the main inventory, then the hotbar.
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			int display = i < 9 ? 27 + i : i - 9;
			// Audit P1 (3.62.0): an unchanged stack keeps its already encoded slot instead of a full item encode every 3 s.
			StorageStore.Slot slot;
			ItemStack copy;
			if (invCopies[i] != null && ItemStack.matches(st, invCopies[i])) {
				slot = invSlots[i];
				copy = invCopies[i];
			} else {
				slot = slotOf(display, st, reg);
				copy = st.copy();
				invSlots[i] = slot;
				invCopies[i] = copy;
			}
			if (slot.id().equals("SKYBLOCK_MENU")) continue;
			slots.add(slot);
			live.add(copy);
		}
		// Display order, so pages compare equal when nothing moved.
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < slots.size(); i++) order.add(i);
		order.sort((a, b) -> Integer.compare(slots.get(a).index(), slots.get(b).index()));
		List<StorageStore.Slot> s2 = new ArrayList<>();
		List<ItemStack> l2 = new ArrayList<>();
		for (int i : order) {
			s2.add(slots.get(i));
			l2.add(live.get(i));
		}
		record(mc, StorageText.INVENTORY, "Inventory", 4, s2, l2);
	}

	private static void record(Minecraft mc, String key, String title, int rows, List<StorageStore.Slot> slots, List<ItemStack> live) {
		String profile = Mod.PROFILE.currentId();
		StorageStore.Page page = new StorageStore.Page(key, title, System.currentTimeMillis(), rows, List.copyOf(slots));
		boolean changed = STORE.record(profile, page);
		synchronized (stacks) {
			if (stacks.size() > 6000) stacks.clear();
			for (int i = 0; i < slots.size(); i++) stacks.put(slots.get(i), live.get(i));
		}
		// Audit P1 (3.62.0): the inventory is read every 3 s; only a real change is worth rewriting storage.json.
		// Menu pages are opened rarely, so their new "seen" time is always saved.
		if (changed || !key.equals(StorageText.INVENTORY)) dirty = true;
		if (changed && !key.equals(StorageText.INVENTORY)) DebugCapture.log("storage", key + ": " + slots.size() + " stacks");
	}

	static StorageStore.Slot slotOf(int index, ItemStack st, HolderLookup.Provider reg) {
		String id = InventoryScanner.skyblockId(st);
		String name = TextUtil.strip(st.getHoverName().getString());
		List<String> extra = new ArrayList<>();
		if (id.equals("ENCHANTED_BOOK") || id.isEmpty()) {
			ItemLore lore = st.get(DataComponents.LORE);
			if (lore != null) for (Component l : lore.lines()) {
				String t = TextUtil.strip(l.getString()).trim();
				if (!t.isEmpty()) extra.add(t);
				if (extra.size() >= 3) break;
			}
		}
		JsonElement json = null;
		try {
			json = ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, reg), st).result().orElse(null);
		} catch (RuntimeException ignored) {
		}
		String vanilla = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
		return new StorageStore.Slot(index, id, name, st.getCount(), StorageText.searchText(name, id, extra), vanilla, json);
	}

	/** The stack to draw for a remembered slot: the full saved item when it can be read back, else the plain Minecraft item. */
	public static ItemStack stack(StorageStore.Slot s) {
		synchronized (stacks) {
			ItemStack have = stacks.get(s);
			if (have != null) return have;
		}
		ItemStack out = null;
		Minecraft mc = Minecraft.getInstance();
		if (s.item() != null && mc.level != null) {
			try {
				out = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess()), s.item()).result().orElse(null);
			} catch (RuntimeException ignored) {
			}
		}
		if (out == null) {
			try {
				var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(s.vanilla().isEmpty() ? "minecraft:barrier" : s.vanilla()));
				out = new ItemStack(item, Math.max(1, Math.min(99, s.count())));
			} catch (RuntimeException e) {
				out = ItemStack.EMPTY;
			}
			// Only kept when no world is loaded yet; in a world the full item is tried again next time.
			if (mc.level != null) synchronized (stacks) { stacks.put(s, out); }
			return out;
		}
		synchronized (stacks) { stacks.put(s, out); }
		return out;
	}

	// ---- prices ----------------------------------------------------------------------------------

	/** Today's price of one item: Bazaar or NPC as for sacks, else the last Auction House lowest BIN read; 0 when unknown. */
	public static double price(String id) {
		return dev.tige.coaltracker.economy.ItemPricer.each(id); // one rule everywhere (audit A7)
	}

	public record Value(double coins, int unpriced) {}

	public static Value value(StorageStore.Page p) {
		double t = 0;
		int none = 0;
		for (StorageStore.Slot s : p.slots()) {
			double each = price(s.id());
			if (each > 0) t += each * s.count();
			else none++;
		}
		return new Value(t, none);
	}

	// ---- saving ----------------------------------------------------------------------------------

	private static void flush(boolean now) {
		if (!dirty || storeFile == null) return;
		long t = System.currentTimeMillis();
		if (!now && t - lastSave < SAVE_EVERY_MS) return;
		dirty = false;
		lastSave = t;
		String json = STORE.toJson();
		Path f = storeFile;
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save storage.json", e);
			}
		});
	}

	public static void forgetAll(String profile) {
		if (STORE.forgetAll(profile)) {
			dirty = true;
			flush(true);
		}
	}

	public static void forget(String profile, String key) {
		if (STORE.forget(profile, key)) {
			dirty = true;
			flush(true);
		}
	}

	// ---- search bar on open storage menus ----------------------------------------------------------

	private static int field(Field[] cache, String name, AbstractContainerScreen<?> s, int fallback) {
		try {
			if (cache[0] == null) {
				cache[0] = AbstractContainerScreen.class.getDeclaredField(name);
				cache[0].setAccessible(true);
			}
			return cache[0].getInt(s);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return fallback;
		}
	}

	private static final Field[] LEFT = new Field[1], TOP = new Field[1], IMG_W = new Field[1], IMG_H = new Field[1];

	/** {left, top, imageWidth, imageHeight} of a container screen. */
	private static int[] frame(AbstractContainerScreen<?> s) {
		int w = field(IMG_W, "imageWidth", s, 176);
		int h = field(IMG_H, "imageHeight", s, s.getMenu() instanceof ChestMenu cm ? 114 + cm.getRowCount() * 18 : 166);
		int left = field(LEFT, "leftPos", s, (s.width - w) / 2);
		int top = field(TOP, "topPos", s, (s.height - h) / 2);
		return new int[]{left, top, w, h};
	}

	/** The bar: {x0, y0, x1, y1}. Under the chest when there is room, else at the bottom of the screen. */
	private static int[] bar(AbstractContainerScreen<?> s) {
		int[] f = frame(s);
		int x0 = f[0], x1 = f[0] + f[2];
		int y0 = f[1] + f[3] + 4;
		if (y0 + BAR_H + 12 > s.height) y0 = s.height - BAR_H - 14;
		return new int[]{x0, y0, x1, y0 + BAR_H};
	}

	private static boolean barOn() {
		return Mod.cfg.storageSearchBar;
	}

	private static void updateMatches(AbstractContainerScreen<?> acs, String key, boolean overview) {
		caretTicks++;
		matchSlots.clear();
		filledSlots.clear();
		hereText = "";
		elsewhereText = "";
		if (!barOn() || query.isBlank()) return;
		Minecraft mc = Minecraft.getInstance();
		String profile = Mod.PROFILE.currentId();
		List<StorageStore.Hit> hits = STORE.search(profile, query);
		Set<String> pagesWithHits = new LinkedHashSet<>();
		for (StorageStore.Hit h : hits) pagesWithHits.add(h.key());
		List<Slot> slots = acs.getMenu().slots;
		int here = 0;
		for (int i = 0; i < slots.size(); i++) {
			ItemStack st = slots.get(i).getItem();
			if (st.isEmpty()) continue;
			filledSlots.set(i);
			boolean m;
			if (overview && mc.player != null && slots.get(i).container != mc.player.getInventory()) {
				String pk = StorageText.overviewKey(TextUtil.strip(st.getHoverName().getString()));
				m = pk != null && pagesWithHits.contains(pk);
			} else {
				String name = TextUtil.strip(st.getHoverName().getString());
				String id = InventoryScanner.skyblockId(st);
				List<String> extra = new ArrayList<>();
				if (id.equals("ENCHANTED_BOOK")) {
					ItemLore lore = st.get(DataComponents.LORE);
					if (lore != null) for (Component l : lore.lines()) {
						String t = TextUtil.strip(l.getString()).trim();
						if (!t.isEmpty()) extra.add(t);
						if (extra.size() >= 3) break;
					}
				}
				m = StorageText.matches(StorageText.searchText(name, id, extra), query);
				if (m) here += st.getCount();
			}
			if (m) matchSlots.set(i);
		}
		if (overview) {
			hereText = pagesWithHits.isEmpty() ? "no page" : pagesWithHits.size() + (pagesWithHits.size() == 1 ? " page" : " pages");
		} else {
			hereText = here == 0 ? "none here" : TextUtil.fmt(here) + " here";
		}
		List<String> others = new ArrayList<>();
		for (String pk : pagesWithHits) {
			// The inventory is on screen in every menu, and the Storage menu already highlights its own pages.
			if (pk.equals(key) || pk.equals(StorageText.INVENTORY) || (overview && !pk.equals(StorageText.VAULT))) continue;
			others.add(StorageText.label(pk));
		}
		if (!others.isEmpty()) {
			StringBuilder sb = new StringBuilder(overview ? "Also: " : "Also in: ");
			for (int i = 0; i < others.size() && i < 4; i++) sb.append(i == 0 ? "" : ", ").append(others.get(i));
			if (others.size() > 4) sb.append(" +").append(others.size() - 4);
			elsewhereText = sb.toString();
		}
	}

	private static void drawHighlights(GuiGraphicsExtractor g, AbstractContainerScreen<?> acs, boolean behind) {
		if (!barOn() || query.isBlank()) return;
		int[] f = frame(acs);
		List<Slot> slots = acs.getMenu().slots;
		for (int i = 0; i < slots.size(); i++) {
			Slot sl = slots.get(i);
			int x = f[0] + sl.x, y = f[1] + sl.y;
			if (behind) {
				if (matchSlots.get(i)) g.fill(x - 1, y - 1, x + 17, y + 17, Theme.alpha(Theme.ACCENT, 0x90));
			} else if (matchSlots.get(i)) {
				Paint.outline(g, x - 1, y - 1, x + 17, y + 17, 1.5f, Theme.ACCENT);
			} else if (filledSlots.get(i)) {
				g.fill(x, y, x + 16, y + 16, 0xB0101216);
			}
		}
	}

	private static void drawBar(GuiGraphicsExtractor g, AbstractContainerScreen<?> acs, int mx, int my) {
		if (!barOn()) return;
		int[] b = bar(acs);
		boolean hover = mx >= b[0] && mx < b[2] && my >= b[1] && my < b[3];
		drawSearch(g, b[0], b[1], b[2], b[3], hover, hereText);
		if (!elsewhereText.isEmpty()) {
			String t = Ui.fit(elsewhereText, Ui.Weight.REGULAR, Ui.Size.SMALL, b[2] - b[0]);
			Ui.text(g, t, b[0] + 2, b[3] + 3, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL, true);
		}
	}

	/** The search box itself, shared by the bar under storage menus and the Storage preview. */
	static void drawSearch(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, boolean hover, String count) {
		int[] b = {x0, y0, x1, y1};
		Paint.panel(g, b[0], b[1], b[2], b[3], 4f, Theme.PANEL, focused ? Theme.alpha(Theme.ACCENT, 0xC0) : hover ? Theme.DIM : Theme.BORDER);
		Paint.magnifier(g, b[0] + 9, b[1] + 7.5f, focused ? Theme.ACCENT : Theme.MUTED, Theme.PANEL);
		int textX = b[0] + 18;
		int right = b[2] - 6;
		if (!query.isEmpty()) {
			// Clear button
			Paint.cross(g, right - 3, b[1] + 8, 2.5f, Theme.MUTED);
			right -= 12;
			if (!count.isEmpty()) {
				Ui.right(g, count, right, b[1] + 4, Theme.ACCENT, Ui.Weight.SEMIBOLD);
				right -= Ui.width(count, Ui.Weight.SEMIBOLD) + 6;
			}
		}
		if (query.isEmpty() && !focused) {
			Ui.text(g, "Search items…", textX, b[1] + 4, Theme.DIM, Ui.Weight.REGULAR);
		} else {
			String q = Ui.fit(query, Ui.Weight.REGULAR, Math.max(10, right - textX));
			Ui.text(g, q, textX, b[1] + 4, Theme.TEXT, Ui.Weight.REGULAR);
			if (focused && (caretTicks / 10) % 2 == 0) {
				int cx = textX + Ui.width(q, Ui.Weight.REGULAR) + 1;
				g.fill(cx, b[1] + 3, cx + 1, b[3] - 3, Theme.ACCENT);
			}
		}
	}

	private static final int KEY_ESCAPE = 256, KEY_ENTER = 257, KEY_BACKSPACE = 259, KEY_KP_ENTER = 335, KEY_F = 70, MOD_CONTROL = 2;

	private static boolean allowKey(Screen s, KeyEvent e) {
		if (!barOn()) return true;
		if (!focused) {
			if (e.key() == KEY_F && (e.modifiers() & MOD_CONTROL) != 0) {
				focused = true;
				return false;
			}
			return true;
		}
		return searchKey(e);
	}

	/** A key while the search box has focus: it stays with the box, so nothing reaches the menu (no hotbar swaps, no closing with E). */
	static boolean searchKey(KeyEvent e) {
		switch (e.key()) {
			case KEY_ESCAPE, KEY_ENTER, KEY_KP_ENTER -> focused = false;
			case KEY_BACKSPACE -> {
				if (!query.isEmpty()) query = (e.modifiers() & MOD_CONTROL) != 0 ? "" : query.substring(0, query.length() - 1);
			}
			default -> {}
		}
		return false;
	}

	private static boolean allowChar(Screen s, CharacterEvent e) {
		if (!focused || !(barOn() || StorageOverlay.active(s))) return true;
		if (e.isAllowedChatCharacter() && query.length() < 40) query += e.codepointAsString();
		return false;
	}

	private static boolean allowClick(AbstractContainerScreen<?> acs, MouseButtonEvent e) {
		if (!barOn()) return true;
		int[] b = bar(acs);
		boolean in = e.x() >= b[0] && e.x() < b[2] && e.y() >= b[1] && e.y() < b[3];
		if (in) {
			// Clicks on the bar never reach the menu (a click outside the chest would drop the held item).
			if (e.button() == 1 || (!query.isEmpty() && e.x() >= b[2] - 14)) query = "";
			focused = true;
			return false;
		}
		focused = false;
		return true;
	}

	/** Development only (Preview): example pages so the Storage page can be looked at without Hypixel. */
	public static void preview() {
		String prof = Mod.PROFILE.currentId();
		long now = System.currentTimeMillis();
		Object[][] ec1 = {{0, "ENCHANTED_COAL", "Enchanted Coal", 64, "minecraft:coal"}, {1, "ENCHANTED_COAL", "Enchanted Coal", 64, "minecraft:coal"},
				{2, "ENCHANTED_COAL_BLOCK", "Enchanted Block of Coal", 12, "minecraft:coal_block"}, {9, "DIVAN_DRILL", "Divan's Drill", 1, "minecraft:prismarine_shard"},
				{10, "TITANIUM_DRILL_4", "Titanium Drill DR-X655", 1, "minecraft:prismarine_shard"}, {18, "CONCENTRATED_STONE", "Concentrated Stone", 3, "minecraft:stone"},
				{27, "ENCHANTED_BOOK", "Enchanted Book", 1, "minecraft:enchanted_book"}, {35, "MITHRIL_ORE", "Mithril", 64, "minecraft:prismarine_crystals"}};
		Object[][] bp6 = {{0, "ENCHANTED_COAL", "Enchanted Coal", 40, "minecraft:coal"}, {4, "ASPECT_OF_THE_END", "Aspect of the End", 1, "minecraft:diamond_sword"},
				{5, "GRAPPLING_HOOK", "Grappling Hook", 1, "minecraft:fishing_rod"}, {13, "ROUGH_RUBY_GEM", "Rough Ruby Gemstone", 64, "minecraft:red_dye"},
				{22, "SUPERBOOM_TNT", "Superboom TNT", 32, "minecraft:tnt"}, {30, "COAL", "Coal", 64, "minecraft:coal"}};
		Object[][] inv = {{27, "DIVAN_DRILL", "Divan's Drill", 1, "minecraft:prismarine_shard"}, {28, "ASPECTS_OF_THE_VOID", "Aspect of the Void", 1, "minecraft:diamond_shovel"},
				{29, "ROYAL_PIGEON", "Royal Pigeon", 1, "minecraft:feather"}, {0, "COAL", "Coal", 64, "minecraft:coal"}, {1, "COAL", "Coal", 64, "minecraft:coal"},
				{2, "HARD_STONE", "Hard Stone", 64, "minecraft:stone"}};
		STORE.record(prof, page(StorageText.INVENTORY, "Inventory", 4, now - 60_000, inv));
		STORE.record(prof, page("ec:1", "Ender Chest (1/9)", 5, now - 2 * 3_600_000, ec1));
		STORE.record(prof, page("bp:6", "Jumbo Backpack (Slot #6)", 5, now - 26 * 3_600_000, bp6));
		STORE.record(prof, page("bp:2", "Large Backpack (Slot #2)", 4, now - 12 * 60_000, new Object[][]{{0, "ENCHANTED_COAL", "Enchanted Coal", 8, "minecraft:coal"},
				{1, "HARD_STONE", "Hard Stone", 64, "minecraft:stone"}, {2, "HARD_STONE", "Hard Stone", 64, "minecraft:stone"}}));
		Map<String, dev.tige.coaltracker.economy.BazaarPrices.Quote> q = new java.util.HashMap<>();
		q.put("ENCHANTED_COAL", new dev.tige.coaltracker.economy.BazaarPrices.Quote(430, 470));
		q.put("ENCHANTED_COAL_BLOCK", new dev.tige.coaltracker.economy.BazaarPrices.Quote(70_000, 72_000));
		q.put("CONCENTRATED_STONE", new dev.tige.coaltracker.economy.BazaarPrices.Quote(41_000, 44_000));
		q.put("MITHRIL_ORE", new dev.tige.coaltracker.economy.BazaarPrices.Quote(9, 11));
		q.put("ROUGH_RUBY_GEM", new dev.tige.coaltracker.economy.BazaarPrices.Quote(3, 4));
		q.put("SUPERBOOM_TNT", new dev.tige.coaltracker.economy.BazaarPrices.Quote(1_900, 2_100));
		Mod.PRICES.bazaar.set(q, now);
	}

	/** Development only (Preview STORAGEBAR): a made-up backpack screen with the search bar filled in, in a singleplayer world. */
	public static Screen previewBar(Inventory inv) {
		preview();
		query = "coal";
		inv.setItem(0, new ItemStack(net.minecraft.world.item.Items.COAL, 64));
		inv.setItem(1, new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
		inv.setItem(9, new ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 12));
		var box = new net.minecraft.world.SimpleContainer(54);
		for (int i = 0; i < 9; i++) box.setItem(i, new ItemStack(net.minecraft.world.item.Items.GLASS_PANE));
		box.setItem(9, new ItemStack(net.minecraft.world.item.Items.COAL, 64));
		box.setItem(10, new ItemStack(net.minecraft.world.item.Items.COAL, 40));
		box.setItem(13, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
		box.setItem(20, new ItemStack(net.minecraft.world.item.Items.TNT, 32));
		box.setItem(22, new ItemStack(net.minecraft.world.item.Items.COAL_BLOCK, 9));
		box.setItem(31, new ItemStack(net.minecraft.world.item.Items.REDSTONE, 64));
		var menu = ChestMenu.sixRows(0, inv, box);
		return new net.minecraft.client.gui.screens.inventory.ContainerScreen(menu, inv, Component.literal("Jumbo Backpack (Slot #6)"));
	}

	/** Development only (Preview STORAGEMENU_W): a made-up Storage menu, so the preview covering it can be looked at. */
	public static Screen previewMenu(Inventory inv) {
		preview();
		var box = new net.minecraft.world.SimpleContainer(54);
		for (int i = 0; i < 54; i++) box.setItem(i, new ItemStack(net.minecraft.world.item.Items.GLASS_PANE));
		for (int i = 0; i < 3; i++) box.setItem(9 + i, named(net.minecraft.world.item.Items.ENDER_CHEST, "Ender Chest Page " + (i + 1)));
		for (int i = 0; i < 6; i++) box.setItem(27 + i, named(net.minecraft.world.item.Items.CHEST, "Backpack Slot " + (i + 1)));
		var menu = ChestMenu.sixRows(0, inv, box);
		return new net.minecraft.client.gui.screens.inventory.ContainerScreen(menu, inv, Component.literal("Storage"));
	}

	private static ItemStack named(net.minecraft.world.item.Item item, String name) {
		ItemStack st = new ItemStack(item);
		st.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return st;
	}

	private static StorageStore.Page page(String key, String title, int rows, long seen, Object[][] items) {
		List<StorageStore.Slot> s = new ArrayList<>();
		for (Object[] o : items) {
			String name = (String) o[2], id = (String) o[1];
			s.add(new StorageStore.Slot((int) o[0], id, name, (int) o[3], StorageText.searchText(name, id, List.of()), (String) o[4], null));
		}
		s.sort((a, b) -> Integer.compare(a.index(), b.index()));
		return new StorageStore.Page(key, title, seen, rows, s);
	}
}
