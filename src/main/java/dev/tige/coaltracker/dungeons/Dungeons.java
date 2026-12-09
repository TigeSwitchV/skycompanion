package dev.tige.coaltracker.dungeons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.LocationService;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.economy.BazaarPrices;
import dev.tige.coaltracker.health.Health;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Game-side glue for the dungeon run log (3.37.0): reads the sidebar, tab list, end-of-run chat and the
 * reward chest menus the player opens; notes which menu button the player clicked (the click itself goes
 * to the game unchanged). Read only: nothing is sent, clicked or changed. Saves dungeon-runs.json.
 */
public final class Dungeons {
	private Dungeons() {}

	private static final int READ_EVERY_TICKS = 10;
	private static final int MENU_LOAD_TICKS = 5;
	/** A Croesus run menu opened this recently is where the chest menu came from. */
	private static final long CROESUS_CONTEXT_MS = 60_000;
	/** A click on "Open Reward Chest" counts once the menu closed or changed and no error line came this long. */
	private static final long CONFIRM_MS = 1_200;
	private static final long PENDING_GIVE_UP_MS = 10_000;

	private static Path file;
	private static volatile List<DungeonRun> loaded = null;
	private static int timer = 0;

	// ---- the chest menu
	private static Screen lastScreen;
	private static int ticksOpen = 0;
	/** What the open reward chest menu shows, read a few ticks after it opened. */
	private static OpenChest open = null;
	private static DungeonText.Floor croesusFloor = null;
	private static long croesusAt = 0;
	private static Pending pending = null;
	private static PendingReroll reroll = null;
	/** Kismet Feathers used on the chest menu that is open now (charged with the chest, or alone if it is not bought). */
	private static int kismetsHere = 0;
	private static DungeonText.Chest kismetChest = null;

	// ---- items used up during the run
	private static Map<String, Long> invAtStart = null;
	private static final Map<String, Long> sackUsed = new LinkedHashMap<>();

	record OpenChest(DungeonText.Chest chest, List<DungeonText.Reward> rewards, DungeonText.Cost cost, DungeonText.Floor croesus, String signature) {}

	record Pending(OpenChest chest, long at, Screen screen, long[] changedAt) {}

	record PendingReroll(DungeonText.Chest chest, String signature, long at) {}

	/** Wires the tracker to the session and loads the run log. Call once at start-up. */
	public static void init(Path dataDir) {
		DungeonTracker t = Mod.DUNGEONS;
		t.endMinutes = () -> Mod.cfg.dungeonEndMinutes;
		t.onLoot = v -> {
			if (v > 0 && Mod.sessions != null && Mod.sessions.activity() == Activity.DUNGEONS) Mod.TRACKER.addOtherCoins(v);
		};
		t.onCost = v -> {
			if (v > 0 && Mod.sessions != null && Mod.sessions.activity() == Activity.DUNGEONS) Mod.TRACKER.addExpense(v);
		};
		t.onRunEnded = Dungeons::save;
		t.onRunStarted = Dungeons::runStarted;
		t.onRunFinished = Dungeons::runFinished;
		file = dataDir.resolve("dungeon-runs.json");
		IoThread.run(() -> {
			try {
				if (!Files.exists(file)) {
					loaded = List.of();
					return;
				}
				List<DungeonRun> out = new ArrayList<>();
				JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
				if (o.has("runs") && o.get("runs").isJsonArray()) for (JsonElement e : o.getAsJsonArray("runs")) {
					if (!e.isJsonObject()) continue;
					DungeonRun r = DungeonRun.fromJson(e.getAsJsonObject());
					if (r != null) out.add(r);
				}
				loaded = out;
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable dungeon-runs.json", e);
				loaded = List.of();
			}
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
			String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
			if (DungeonText.chestMenu(title) == null) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
				Health.guard("menu.dungeon.buy", title, () -> onClick(acs, e.x(), e.y()));
				return true; // never blocks or changes the click
			});
		});
	}

	/** Every tick on SkyBlock. */
	public static void tick(Minecraft mc, boolean onSkyblock) {
		long now = System.currentTimeMillis();
		if (loaded != null) {
			Mod.DUNGEONS.load(loaded);
			loaded = null;
		}
		if (!onSkyblock || mc.player == null) {
			Mod.DUNGEONS.disconnected(now);
			return;
		}
		if (++timer >= READ_EVERY_TICKS) {
			timer = 0;
			List<String> side = LocationService.sidebarLines(mc);
			DungeonText.Floor floor = DungeonText.floorFromSidebar(side);
			long elapsed = floor == null ? -1 : DungeonText.timeElapsed(side);
			if (floor != null) Health.hit("sidebar.dungeon.floor");
			if (elapsed > 0) Health.hit("sidebar.dungeon.time");
			boolean hub = DungeonText.dungeonHub(Mod.LOCATION.area());
			Mod.DUNGEONS.observe(floor, elapsed, hub, Mod.PROFILE.currentId(), now);
			DungeonRun r = Mod.DUNGEONS.current();
			if (r != null && !r.finished && r.startedAt > 0) {
				List<String> tab = LocationService.tabLines(mc);
				double sec = DungeonText.secretsPercent(tab);
				if (sec >= 0) Health.hit("tab.dungeon.secrets");
				Mod.DUNGEONS.onTab(sec, DungeonText.crypts(tab));
			}
		}
		if (Mod.sessions != null && Mod.sessions.activity() == Activity.DUNGEONS && Mod.DUNGEONS.activeNow(now)) Mod.TRACKER.markActive();
		readMenu(mc, now);
		checkPending(mc, now);
	}

	/** A chat line on SkyBlock. "[Sacks]" lines come with their hover text. Returns true if it was used. */
	public static boolean onChat(String line, String sackHover, long now) {
		if (line.startsWith("[Sacks]")) {
			DungeonRun r = Mod.DUNGEONS.current();
			if (sackHover != null && r != null && !r.finished && Mod.DUNGEONS.inDungeon()) {
				for (var e : DungeonText.sackRemoved(sackHover).entrySet()) {
					String id = dev.tige.coaltracker.slayer.Slayer.idOf(e.getKey());
					if (id != null) sackUsed.merge(id, e.getValue(), Long::sum);
				}
			}
			return false;
		}
		DungeonText.Line l = Mod.DUNGEONS.onChat(line, now);
		if (l == null) return false;
		Health.hit(switch (l) {
			case DungeonText.Started s -> "chat.dungeon.start";
			case DungeonText.Header h -> "chat.dungeon.score";
			case DungeonText.Score s -> "chat.dungeon.score";
			case DungeonText.Defeated d -> "chat.dungeon.defeated";
			case DungeonText.Xp x -> "chat.dungeon.xp";
			case DungeonText.Death d -> "chat.dungeon.death";
			case DungeonText.NotEnough n -> "menu.dungeon.buy";
		});
		if (l instanceof DungeonText.NotEnough && pending != null) {
			DebugCapture.log("dungeons", "chest buy cancelled: " + line);
			pending = null;
		}
		if (l instanceof DungeonText.Score s) DebugCapture.log("dungeons", "run end score " + s.score() + " " + s.grade());
		return true;
	}

	// ---- items used up

	private static void runStarted() {
		Minecraft mc = Minecraft.getInstance();
		invAtStart = mc.player == null ? null : inventory(mc.player.getInventory());
		sackUsed.clear();
		dev.tige.coaltracker.gui.NewDots.mark(dev.tige.coaltracker.gui.Pages.Page.DUNGEON_RUNS, (dev.tige.coaltracker.data.Activity) null); // NV3: the run is on the page from its start
		DungeonRun r = Mod.DUNGEONS.current();
		DebugCapture.log("dungeons", "entered " + (r == null || r.floor == null ? "?" : r.floor.key()));
	}

	private static void runFinished() {
		Minecraft mc = Minecraft.getInstance();
		if (invAtStart == null || mc.player == null) return;
		Map<String, Long> used = new LinkedHashMap<>(DungeonTracker.decreases(invAtStart, inventory(mc.player.getInventory())));
		for (var e : sackUsed.entrySet()) used.merge(e.getKey(), e.getValue(), Long::sum);
		invAtStart = null;
		sackUsed.clear();
		Map<String, Long> byName = new LinkedHashMap<>();
		double cost = 0;
		for (var e : used.entrySet()) {
			double p = costOf(e.getKey());
			if (p <= 0) continue; // soulbound / dungeon-only items have no price and cost nothing
			cost += p * e.getValue();
			byName.merge(nameOf(e.getKey()), e.getValue(), Long::sum);
		}
		Mod.DUNGEONS.consumed(byName, cost);
		if (!byName.isEmpty()) DebugCapture.log("dungeons", "used up " + byName + " = " + Math.round(cost));
	}

	/** Count of every SkyBlock item in the inventory (armor and off hand included), by id. */
	static Map<String, Long> inventory(Inventory inv) {
		Map<String, Long> out = new HashMap<>();
		for (int s = 0; s < inv.getContainerSize(); s++) {
			ItemStack st = inv.getItem(s);
			if (st.isEmpty()) continue;
			String id = InventoryScanner.skyblockId(st);
			if (!id.isEmpty()) out.merge(id, (long) st.getCount(), Long::sum);
		}
		return out;
	}

	// ---- reward chest menus

	private static void readMenu(Minecraft mc, long now) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			if (open != null && kismetsHere > 0 && (pending == null || pending.chest() != open)) chargeLooseKismets();
			lastScreen = screen;
			ticksOpen = 0;
			open = null;
			if (pending != null && pending.changedAt()[0] == 0) pending.changedAt()[0] = now;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
		if (++ticksOpen != MENU_LOAD_TICKS && ticksOpen % 10 != 0) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
		DungeonText.Floor cf = DungeonText.croesusRunMenu(title);
		if (cf != null && !Mod.DUNGEONS.inDungeon()) {
			croesusFloor = cf;
			croesusAt = now;
			Health.hit("menu.dungeon.croesus");
			return;
		}
		DungeonText.Chest chest = DungeonText.chestMenu(title);
		if (chest == null) return;
		List<DungeonText.Reward> rewards = new ArrayList<>();
		DungeonText.Cost cost = null;
		StringBuilder sig = new StringBuilder();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString()).trim();
			List<String> lore = lore(stack);
			if (DungeonText.openButton(name)) {
				cost = DungeonText.cost(lore);
				continue;
			}
			DungeonText.Reward rw = DungeonText.reward(name, lore, InventoryScanner.skyblockId(stack), stack.getCount());
			if (rw == null || DungeonText.rerollButton(name, lore)) continue;
			rewards.add(rw);
			sig.append(rw.name()).append('x').append(rw.count()).append(';');
		}
		DungeonText.Floor from = !Mod.DUNGEONS.inDungeon() && croesusFloor != null && now - croesusAt <= CROESUS_CONTEXT_MS ? croesusFloor : null;
		if (cost == null && rewards.isEmpty()) return;
		Health.hit("menu.dungeon.chest");
		OpenChest oc = new OpenChest(chest, rewards, cost, from, sig.toString());
		if (kismetChest != chest) {
			kismetChest = chest;
			kismetsHere = 0;
		}
		if (reroll != null && reroll.chest() == chest && !reroll.signature().equals(oc.signature())) {
			kismetsHere++;
			DebugCapture.log("dungeons", "reroll seen on " + chest.name + " chest");
			reroll = null;
		}
		if (open == null || !open.signature().equals(oc.signature())) DebugCapture.log("dungeons", chest.name + " chest" + (from != null ? " (Croesus " + from.key() + ")" : "")
				+ " cost " + (cost == null ? "?" : cost.coins() + (cost.key() ? " + key" : "")) + ": " + oc.signature());
		open = oc;
	}

	private static List<String> lore(ItemStack stack) {
		ItemLore il = stack.get(DataComponents.LORE);
		List<String> lore = new ArrayList<>();
		if (il != null) for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
		return lore;
	}

	/** The player clicked in a reward chest menu: note if it was the buy or reroll button. Read only. */
	private static void onClick(AbstractContainerScreen<?> acs, double mx, double my) {
		Slot slot = slotAt(acs, mx, my);
		if (slot == null || slot.getItem().isEmpty()) return;
		String name = TextUtil.strip(slot.getItem().getHoverName().getString()).trim();
		long now = System.currentTimeMillis();
		if (DungeonText.openButton(name) && open != null && pending == null) {
			pending = new Pending(open, now, acs, new long[]{0});
			DebugCapture.log("dungeons", "buy clicked: " + open.chest().name);
		} else if (open != null && DungeonText.rerollButton(name, lore(slot.getItem()))) {
			reroll = new PendingReroll(open.chest(), open.signature(), now);
		}
	}

	private static void checkPending(Minecraft mc, long now) {
		if (reroll != null && now - reroll.at() > PENDING_GIVE_UP_MS) reroll = null;
		Pending p = pending;
		if (p == null) return;
		boolean changed = p.changedAt()[0] > 0;
		// The menu stayed open but the button is gone: Hypixel showed the opened chest instead.
		if (!changed && open != null && open.cost() == null && p.chest().cost() != null) {
			p.changedAt()[0] = now;
			changed = true;
		}
		if (changed && now - p.changedAt()[0] >= CONFIRM_MS) {
			pending = null;
			commit(p.chest(), now);
		} else if (!changed && now - p.at() > PENDING_GIVE_UP_MS) {
			pending = null;
		}
	}

	private static void commit(OpenChest oc, long now) {
		DungeonRun target = Mod.DUNGEONS.runFor(oc.chest(), oc.croesus(), Mod.PROFILE.currentId(), now);
		if (oc.croesus() == null && target != null && target.hasChest(oc.chest())) return; // counted already
		DungeonRun.ChestBuy b = new DungeonRun.ChestBuy();
		b.chest = oc.chest();
		b.at = now;
		b.coinCost = oc.cost() == null ? 0 : oc.cost().coins();
		if (oc.cost() != null && oc.cost().key()) b.keyCost = costOf("DUNGEON_CHEST_KEY");
		if (kismetChest == oc.chest() && kismetsHere > 0) {
			b.kismets = kismetsHere;
			b.kismetCost = kismetsHere * costOf("KISMET_FEATHER");
			kismetsHere = 0;
		}
		for (DungeonText.Reward rw : oc.rewards()) {
			double each = rewardPrice(rw);
			b.items.add(new DungeonRun.Item(rw.name(), rw.count(), each * rw.count()));
			b.value += each * rw.count();
		}
		// A chest bought counts as dungeons: a Croesus visit starts or continues a dungeons session.
		if (Mod.sessions != null && Mod.sessions.activity() != Activity.DUNGEONS) {
			Mod.DUNGEONS.markActive(now);
			Activity act = Mod.detectedActivity();
			if (act == Activity.DUNGEONS) Mod.sessions.switchActivity(act, now);
		}
		DungeonRun r = Mod.DUNGEONS.chestBought(b, oc.croesus(), Mod.PROFILE.currentId(), now);
		Health.hit("menu.dungeon.buy");
		DebugCapture.log("dungeons", "bought " + b.chest.name + " chest: value " + Math.round(b.value) + ", cost " + Math.round(b.cost())
				+ (r == null ? " (no run matched)" : " for run " + (r.floor == null ? "?" : r.floor.key()) + " " + r.id));
	}

	/** Kismet Feathers used on a chest that was then not bought: still a cost of the run. */
	private static void chargeLooseKismets() {
		int n = kismetsHere;
		kismetsHere = 0;
		if (n <= 0) return;
		double p = costOf("KISMET_FEATHER");
		Mod.DUNGEONS.consumed(Map.of("Kismet Feather", (long) n), n * p);
	}

	// ---- slot under the mouse (same reflection as the storage search bar)

	private static final Field[] LEFT = new Field[1], TOP = new Field[1];

	private static Slot slotAt(AbstractContainerScreen<?> s, double mx, double my) {
		int left = field(LEFT, "leftPos", s, -1), top = field(TOP, "topPos", s, -1);
		if (left < 0 || top < 0) return null;
		for (Slot slot : s.getMenu().slots) {
			int x = left + slot.x, y = top + slot.y;
			if (mx >= x - 1 && mx < x + 17 && my >= y - 1 && my < y + 17) return slot;
		}
		return null;
	}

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

	// ---- prices

	/** Value of one reward: Bazaar by the price setting, else lowest BIN, else NPC. Books also try the ULTIMATE_ id. */
	static double rewardPrice(DungeonText.Reward rw) {
		String id = rw.id();
		if (id == null) id = dev.tige.coaltracker.slayer.Slayer.idOf(rw.name());
		if (id == null) return 0;
		double v = dev.tige.coaltracker.slayer.Slayer.priceOfId(id);
		if (v <= 0 && id.startsWith("ENCHANTMENT_") && !id.startsWith("ENCHANTMENT_ULTIMATE_"))
			v = dev.tige.coaltracker.slayer.Slayer.priceOfId("ENCHANTMENT_ULTIMATE_" + id.substring("ENCHANTMENT_".length()));
		return Math.max(0, v);
	}

	/** What one item costs to buy: Bazaar instant buy, else lowest BIN, else NPC. */
	static double costOf(String id) {
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
		if (q != null && q.buy() > 0) return q.buy();
		Double bin = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.lowestBin(id);
		if (bin != null && bin > 0) return bin;
		return dev.tige.coaltracker.sacks.Sacks.index().npc(id);
	}

	/** Display name of an item id from the item list repo, else the id. */
	static String nameOf(String id) {
		var it = dev.tige.coaltracker.itemlist.ItemList.repo().get(id);
		return it != null && it.plain() != null ? it.plain() : id;
	}

	// ---- saving

	public static void save() {
		if (file == null) return;
		JsonObject o = new JsonObject();
		o.addProperty("formatVersion", 1);
		JsonArray a = new JsonArray();
		for (DungeonRun r : Mod.DUNGEONS.runs()) a.add(r.toJson());
		o.add("runs", a);
		String json = o.toString();
		IoThread.run(() -> {
			try {
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save dungeon-runs.json", e);
			}
		});
	}

	/** True when the dungeons HUD card may show: only in the Dungeon Hub, never inside a dungeon (Tige's choice). */
	public static boolean showCard() {
		return DungeonText.dungeonHub(Mod.LOCATION.area()) && !Mod.DUNGEONS.inDungeon();
	}

	static Config cfg() {
		return Mod.cfg;
	}
}
