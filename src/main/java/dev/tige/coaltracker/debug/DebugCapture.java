package dev.tige.coaltracker.debug;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.io.BufferedWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Diagnostic capture, toggled with /skycompanion debug. Off by default.
 *
 * While on, it records the game text the mod needs to understand (system chat with hover text,
 * action bar, tab list, sidebar, mining-related menus, inventory changes, block changes under the
 * crosshair) to a log file in <game dir>/coaltracker-debug/. Nothing is sent anywhere and nothing
 * here feeds the tracker. All file writing happens on a background thread.
 */
public final class DebugCapture {
	private DebugCapture() {}

	private static final long MAX_BYTES = 20L * 1024 * 1024;
	private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
	private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "coaltracker-debug-io");
		t.setDaemon(true);
		return t;
	});

	private static volatile boolean on = false;
	private static volatile Path file = null;
	// Only touched on the IO thread.
	private static BufferedWriter out = null;
	private static long written = 0;

	// Client-thread state.
	private static boolean snapshotRequested = false;
	private static Object lastLevel = null;
	private static String lastArea = null;
	private static int areaCheck = 0;
	private static Map<String, Integer> lastInv = null;
	private static Screen lastScreen = null;
	private static int screenTicks = 0;
	private static BlockPos watchPos = null;
	private static BlockState watchState = null;
	private static final Set<String> seenActionBars = new LinkedHashSet<>();
	/** Named entities near the player already written (WS1: to see what a placed Will-o'-wisp looks like). */
	private static final Set<Integer> seenEntities = new java.util.HashSet<>();
	private static int entityCheck = 0;
	private static long lastSkillBarAt = 0;

	/** Player chat is left out: "[rank] Name: text", party, guild, co-op and private messages. */
	public static final Pattern PLAYER_CHAT = Pattern.compile(
			"^(?:(?:Party|Guild|Officer|Co-op) > |From |To )|^(?:\\[[^\\]]{1,16}\\] ?|\\S{1,3} )*[A-Za-z0-9_]{1,16}(?: \\[[^\\]]{1,16}\\]| \\S{1,3})*: ");
	private static final Pattern SKILL_BAR = Pattern.compile("\\+[\\d,.]+ [A-Za-z ]+ \\(");
	private static final Pattern TAB_PLAYER = Pattern.compile("^\\[\\d+\\] ");
	private static final String[] MENU_KEYWORDS = {
			"sack", "stash", "collection", "commission", "heart of the mountain", "skill", "mining", "forge",
			"experiment", "superpairs", "chronomatron", "ultrasequencer", "quest", "trophy", "effects", "minion",
			"accessory bag upgrades", "jacobus", "loadout", "pet sitter", "hub fishing challenge"};

	public static boolean isOn() { return on; }

	/** Starts a new capture file. Returns its path, or null if it could not be created. */
	public static Path start() {
		try {
			Path dir = FabricLoader.getInstance().getGameDir().resolve("coaltracker-debug");
			Path f = dir.resolve("capture-" + LocalDateTime.now().format(FILE_TS) + ".log");
			file = f;
			IO.execute(() -> {
				try {
					Files.createDirectories(dir);
					out = Files.newBufferedWriter(f);
					written = 0;
				} catch (Exception e) {
					Mod.LOG.warn("Could not open debug capture file", e);
					on = false;
				}
			});
			lastLevel = null;
			lastArea = null;
			lastInv = null;
			lastScreen = null;
			watchPos = null;
			seenActionBars.clear();
			seenRawBars.clear();
			snapshotRequested = true;
			on = true;
			log("capture", "started, mod " + FabricLoader.getInstance().getModContainer("coaltracker")
					.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?"));
			return f;
		} catch (Exception e) {
			Mod.LOG.warn("Could not start debug capture", e);
			return null;
		}
	}

	/** Stops the capture and returns the file that was written. */
	public static Path stop() {
		if (!on) return file;
		log("capture", "stopped");
		on = false;
		IO.execute(() -> {
			try {
				if (out != null) out.close();
			} catch (Exception ignored) {
			}
			out = null;
		});
		return file;
	}

	public static void requestSnapshot() { snapshotRequested = true; }

	public static void log(String kind, String text) {
		if (!on) return;
		String line = LocalTime.now().format(TS) + " [" + kind + "] " + text + "\n";
		IO.execute(() -> {
			try {
				if (out == null) return;
				out.write(line);
				out.flush();
				written += line.length();
				if (written > MAX_BYTES) {
					out.write("[capture] size limit reached, capture stopped\n");
					out.close();
					out = null;
					on = false;
				}
			} catch (Exception e) {
				on = false;
			}
		});
	}

	// ------------------------------------------------------------------------------------------
	// Chat and action bar
	// ------------------------------------------------------------------------------------------

	public static void onMessage(Component message, boolean overlay) {
		if (!on) return;
		try {
			String text = TextUtil.strip(message.getString());
			if (overlay) {
				onActionBar(text);
				return;
			}
			if (text.isBlank() || PLAYER_CHAT.matcher(text.trim()).find()) return;
			StringBuilder sb = new StringBuilder(oneLine(text));
			// The same hover or click is often attached to many parts of a line; write each once.
			Map<String, Integer> hovers = new java.util.LinkedHashMap<>(), clicks = new java.util.LinkedHashMap<>();
			for (Component part : message.toFlatList()) {
				HoverEvent hover = part.getStyle().getHoverEvent();
				if (hover instanceof HoverEvent.ShowText(Component value)) {
					hovers.merge(TextUtil.strip(value.getString()), 1, Integer::sum);
				}
				ClickEvent click = part.getStyle().getClickEvent();
				if (click instanceof ClickEvent.RunCommand(String command)) clicks.merge(command, 1, Integer::sum);
			}
			for (Map.Entry<String, Integer> h : hovers.entrySet()) {
				sb.append("\n    hover (on ").append(h.getValue()).append(" part").append(h.getValue() == 1 ? "" : "s").append("):");
				for (String l : h.getKey().split("\n")) sb.append("\n      | ").append(l);
			}
			for (Map.Entry<String, Integer> c : clicks.entrySet()) {
				sb.append("\n    click (on ").append(c.getValue()).append(" part").append(c.getValue() == 1 ? "" : "s").append("): ").append(c.getKey());
			}
			log("chat", sb.toString());
		} catch (Exception e) {
			log("error", "chat: " + e);
		}
	}

	private static final Set<String> seenRawBars = new LinkedHashSet<>();
	private static long lastRawSkillAt = 0;
	private static final Pattern SKILL_ANY = Pattern.compile(
			"\\+[\\d,.]+ (?:Mining|Fishing|Foraging|Farming|Combat|Enchanting|Alchemy|Taming|Carpentry|Hunting|Runecrafting|Social)\\b");

	/**
	 * The action bar as the server sent it, read before other mods can rewrite or hide it
	 * (3.21.2, skill XP check). Logged as "actionbar-raw": each new shape once, skill gains once a second.
	 */
	public static void onRawActionBar(Component message) {
		if (!on) return;
		try {
			String text = TextUtil.strip(message.getString());
			String shape = text.replaceAll("[\\d,.]+", "#");
			boolean fresh = seenRawBars.size() < 300 && seenRawBars.add(shape);
			long now = System.currentTimeMillis();
			boolean skill = SKILL_ANY.matcher(text).find() && now - lastRawSkillAt >= 1000;
			if (skill) lastRawSkillAt = now;
			if (fresh || skill) log("actionbar-raw", oneLine(text));
		} catch (Exception e) {
			log("error", "raw action bar: " + e);
		}
	}

	/** The action bar changes constantly, so each distinct shape is logged once, skill gains once a second. */
	private static void onActionBar(String text) {
		String shape = text.replaceAll("[\\d,.]+", "#");
		boolean fresh = seenActionBars.size() < 300 && seenActionBars.add(shape);
		long now = System.currentTimeMillis();
		boolean skill = (SKILL_BAR.matcher(text).find() || SKILL_ANY.matcher(text).find()) && now - lastSkillBarAt >= 1000;
		if (skill) lastSkillBarAt = now;
		if (fresh || skill) log("actionbar", oneLine(text));
	}

	// ------------------------------------------------------------------------------------------
	// Per-tick observation (only while capturing)
	// ------------------------------------------------------------------------------------------

	public static void tick(Minecraft mc) {
		if (!on) return;
		try {
			if (mc.player == null || mc.level == null) {
				lastInv = null;
				watchPos = null;
				return;
			}
			if (mc.level != lastLevel) {
				lastLevel = mc.level;
				lastInv = null;
				watchPos = null;
				seenEntities.clear();
				log("world", "world changed");
				snapshotRequested = true;
				areaCheck = 40; // give the tab list time to fill before the snapshot
			}
			if (--areaCheck <= 0) {
				areaCheck = 20;
				String area = areaLine(mc);
				if (area != null && !area.equals(lastArea)) {
					lastArea = area;
					log("area", area);
					snapshotRequested = true;
				}
				if (snapshotRequested) {
					snapshotRequested = false;
					snapshot(mc);
				}
			}
			inventory(mc);
			menu(mc);
			block(mc);
			entities(mc);
		} catch (Exception e) {
			log("error", "tick: " + e);
		}
	}

	/** Every 10 ticks: each named entity within 8 blocks, once (type, name, position, invisible, head item). */
	private static void entities(Minecraft mc) {
		if (++entityCheck < 10) return;
		entityCheck = 0;
		if (seenEntities.size() > 4096) seenEntities.clear();
		for (net.minecraft.world.entity.Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(8), x -> x.hasCustomName())) {
			if (!seenEntities.add(e.getId())) continue;
			String head = "";
			if (e instanceof net.minecraft.world.entity.LivingEntity le) {
				ItemStack h = le.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
				if (!h.isEmpty()) head = " head=" + h.getItem() + (InventoryScanner.skyblockId(h).isEmpty() ? "" : "/" + InventoryScanner.skyblockId(h));
			}
			log("entity", String.format("%s \"%s\" at %.1f %.1f %.1f (%.1f away)%s%s",
					net.minecraft.world.entity.EntityType.getKey(e.getType()), TextUtil.strip(e.getCustomName().getString()),
					e.getX(), e.getY(), e.getZ(), Math.sqrt(e.distanceToSqr(mc.player)), e.isInvisible() ? " invisible" : "", head));
		}
	}

	private static String areaLine(Minecraft mc) {
		if (mc.getConnection() == null) return null;
		for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
			Component name = info.getTabListDisplayName();
			if (name == null) continue;
			String t = TextUtil.strip(name.getString()).trim();
			if (t.startsWith("Area:") || t.startsWith("Dungeon:")) return t;
		}
		return null;
	}

	private static void snapshot(Minecraft mc) {
		StringBuilder sb = new StringBuilder("tab list:");
		if (mc.getConnection() != null) {
			for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
				Component name = info.getTabListDisplayName();
				if (name == null) continue;
				String t = TextUtil.strip(name.getString()).trim();
				if (t.isEmpty() || TAB_PLAYER.matcher(t).find()) continue;
				sb.append("\n      | ").append(t);
			}
		}
		log("snapshot", sb.toString());

		sb = new StringBuilder("sidebar:");
		Scoreboard board = mc.level.getScoreboard();
		Objective obj = board.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (obj != null) {
			sb.append(" title=\"").append(TextUtil.strip(obj.getDisplayName().getString())).append('"');
			for (PlayerScoreEntry e : board.listPlayerScores(obj)) {
				String owner = e.owner();
				PlayerTeam team = board.getPlayersTeam(owner);
				String line = team == null ? owner
						: team.getPlayerPrefix().getString() + owner + team.getPlayerSuffix().getString();
				sb.append("\n      | ").append(e.value()).append(": ").append(TextUtil.strip(line));
			}
		}
		log("snapshot", sb.toString());
	}

	/** Every change in the count of any SkyBlock item id in the inventory. */
	private static void inventory(Minecraft mc) {
		Inventory inv = mc.player.getInventory();
		Map<String, Integer> now = new HashMap<>();
		for (int s = 0; s < inv.getContainerSize(); s++) {
			ItemStack stack = inv.getItem(s);
			String id = InventoryScanner.skyblockId(stack);
			if (!id.isEmpty()) now.merge(id, stack.getCount(), Integer::sum);
		}
		if (lastInv != null && !now.equals(lastInv)) {
			StringBuilder sb = new StringBuilder();
			Set<String> ids = new java.util.TreeSet<>(now.keySet());
			ids.addAll(lastInv.keySet());
			for (String id : ids) {
				int d = now.getOrDefault(id, 0) - lastInv.getOrDefault(id, 0);
				if (d != 0) sb.append(d > 0 ? " +" : " ").append(d).append(' ').append(id);
			}
			Screen screen = mc.gui.screen();
			log("inventory", sb.toString().trim() + " (screen=" + (screen == null ? "none" : screen.getClass().getSimpleName()) + ")");
		}
		lastInv = now;
	}

	/** Contents of mining-related menus (sacks, stash, collections, commissions...), once they have loaded. */
	private static void menu(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			screenTicks = 0;
			if (screen instanceof AbstractContainerScreen<?>) {
				log("menu", "opened \"" + dev.tige.coaltracker.core.Menus.title(screen) + "\"");
			}
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || ++screenTicks != 10) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen);
		String lower = title.toLowerCase();
		boolean wanted = false;
		for (String k : MENU_KEYWORDS) wanted |= lower.contains(k);
		if (!wanted) return;
		StringBuilder sb = new StringBuilder("contents of \"" + title + "\":");
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString());
			if (name.isBlank()) continue; // filler glass panes
			sb.append("\n      slot ").append(slot.index).append(": ").append(stack.getCount()).append("x \"")
					.append(name).append("\" id=").append(InventoryScanner.skyblockId(stack));
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore != null) {
				for (Component l : lore.lines()) sb.append("\n        | ").append(TextUtil.strip(l.getString()));
			}
		}
		log("menu", sb.toString());
	}

	/** Reports when the block under the crosshair changes, to learn how mined blocks look to the client. */
	private static void block(Minecraft mc) {
		if (watchPos != null) {
			BlockState state = mc.level.getBlockState(watchPos);
			if (state != watchState) {
				boolean attack = mc.options.keyAttack.isDown();
				boolean destroying = mc.gameMode != null && mc.gameMode.isDestroying();
				if (attack || destroying) {
					log("block", watchPos.toShortString() + " " + watchState.getBlock() + " -> " + state.getBlock()
							+ " (attack=" + attack + ", destroying=" + destroying + ")");
				}
			}
		}
		if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			watchPos = hit.getBlockPos().immutable();
			watchState = mc.level.getBlockState(watchPos);
		} else {
			watchPos = null;
		}
	}

	private static String oneLine(String s) {
		return s.replace("\n", "\\n");
	}
}
