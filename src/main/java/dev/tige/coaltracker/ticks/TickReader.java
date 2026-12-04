package dev.tige.coaltracker.ticks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.profile.AccountReader;
import dev.tige.coaltracker.profile.AccountSnapshot;
import dev.tige.coaltracker.tracking.BlockWatch;
import dev.tige.coaltracker.utilities.MiningUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gathers what the Break Ticks page needs (3.2.0), read-only, from what the game already shows:
 * <ul>
 * <li>Mining Speed from the tab list Stats widget, only while a mining tool is held, no pickaxe
 * ability is running and no block broke in the last 10 s (so a Flow State streak or Mining Speed
 * Boost never inflates it).</li>
 * <li>Flow State level from the held mining tool's enchantments.</li>
 * <li>Professional and Strong Arm from the Heart of the Mountain menu when the player opens it.</li>
 * </ul>
 * Never opens a menu, clicks or sends anything. Also writes break-ticks.json for the website.
 */
public final class TickReader {
	private static final int HELD_EVERY_TICKS = 20;
	private static final int MENU_LOAD_TICKS = 10;
	private static final int MENU_RECHECK_TICKS = 20;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private int heldCountdown = 0;
	private Screen lastScreen = null;
	private int ticksOpen = 0;
	private Path file;
	/** The tab list refreshes every 2 s, so a reading only counts once the same tool was held for a while. */
	private static final long HELD_SETTLE_MS = 4_000;
	private String heldTool = "";
	private long heldSince = 0;

	public void init(Path dataDir) {
		file = dataDir.resolve("break-ticks.json");
	}

	public void tick(Minecraft mc, Config cfg, String profileId, boolean onSkyblock) {
		if (mc.player == null || !onSkyblock) return;
		boolean changed = false;
		if (--heldCountdown <= 0) {
			heldCountdown = HELD_EVERY_TICKS;
			changed |= readHeld(mc, cfg, profileId);
		}
		changed |= readMenu(mc, cfg, profileId);
		if (changed) {
			cfg.save();
			writeFile(cfg);
		}
	}

	private boolean readHeld(Minecraft mc, Config cfg, String profileId) {
		ItemStack stack = mc.player.getMainHandItem();
		if (stack.isEmpty() || !isMiningTool(lore(stack))) {
			heldTool = "";
			return false;
		}
		long now = System.currentTimeMillis();
		AccountSnapshot s = AccountReader.snapshot(cfg, profileId);
		boolean changed = false;
		int flow = flowStateLevel(stack);
		if (flow > 0) dev.tige.coaltracker.health.Health.hit("item.flowstate");
		if (flow != s.flowStateLevel) {
			s.flowStateLevel = flow;
			changed = true;
			DebugCapture.log("ticks", "Flow State level " + flow + " on " + TextUtil.strip(stack.getHoverName().getString()));
		}
		s.flowStateAt = now;
		String held = TextUtil.strip(stack.getHoverName().getString());
		if (!held.equals(heldTool)) {
			heldTool = held;
			heldSince = now;
		}
		boolean quiet = now - heldSince >= HELD_SETTLE_MS && now - BlockWatch.lastBlockAt() > BreakTicks.FLOW_RESET_MS && Mod.UTILS.ability() != MiningUtils.Ability.ACTIVE;
		if (quiet) {
			double speed = tabSpeed(Mod.UTILS.tabStats());
			if (speed > 0) {
				String tool = TextUtil.strip(stack.getHoverName().getString());
				if (Math.abs(speed - s.tickSpeed) > 1e-6 || !tool.equals(s.tickSpeedTool)) {
					s.tickSpeed = speed;
					s.tickSpeedTool = tool;
					changed = true;
					DebugCapture.log("ticks", "Mining Speed " + speed + " holding " + tool);
				}
				s.tickSpeedAt = now;
			}
		}
		return changed;
	}

	private boolean readMenu(Minecraft mc, Config cfg, String profileId) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return false;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs)) return false;
		ticksOpen++;
		if (ticksOpen < MENU_LOAD_TICKS || (ticksOpen - MENU_LOAD_TICKS) % MENU_RECHECK_TICKS != 0) return false;
		if (!dev.tige.coaltracker.core.Menus.title(screen).toLowerCase(java.util.Locale.ROOT).contains("heart of the mountain")) return false;
		boolean changed = false, anyPerk = false;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString());
			// Sky Mall's current buff (3.6.0, mining event log).
			if (name.equals("Sky Mall")) dev.tige.coaltracker.events.MiningEvents.onSkyMallLore(lore(stack));
			HotmText.Reading r = HotmText.read(name, lore(stack));
			if (r == null) continue;
			anyPerk = true;
			AccountSnapshot s = AccountReader.snapshot(cfg, profileId);
			s.hotmAt = System.currentTimeMillis();
			if (r.perk() == HotmText.Perk.PROFESSIONAL && (s.professionalLevel != r.level() || s.professionalSpeed != r.speed())) {
				s.professionalLevel = r.level();
				s.professionalSpeed = r.speed();
				changed = true;
			} else if (r.perk() == HotmText.Perk.STRONG_ARM && (s.strongArmLevel != r.level() || s.strongArmSpeed != r.speed())) {
				s.strongArmLevel = r.level();
				s.strongArmSpeed = r.speed();
				changed = true;
			} else {
				continue;
			}
			DebugCapture.log("ticks", "HotM " + r.perk().title + " level " + r.level() + " = +" + r.speed() + " speed"
					+ (r.fromLore() ? " (from lore)" : " (from level)") + (r.disabled() ? " DISABLED" : ""));
		}
		if (anyPerk) dev.tige.coaltracker.health.Health.hit("menu.hotm");
		return changed;
	}

	static List<String> lore(ItemStack stack) {
		List<String> lines = new ArrayList<>();
		ItemLore il = stack.get(DataComponents.LORE);
		if (il != null) for (Component l : il.lines()) lines.add(TextUtil.strip(l.getString()));
		return lines;
	}

	/** Pickaxes, drills and gauntlets show their Breaking Power in the lore. */
	static boolean isMiningTool(List<String> lore) {
		for (String l : lore) if (l.contains("Breaking Power")) return true;
		return false;
	}

	static int flowStateLevel(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) return 0;
		CompoundTag ench = data.copyTag().getCompoundOrEmpty("enchantments");
		return ench.getIntOr("ultimate_flowstate", 0);
	}

	static double tabSpeed(Map<String, String> tab) {
		String v = tab == null ? null : tab.get("Mining Speed");
		if (v == null) return -1;
		try {
			return Double.parseDouble(v.replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** break-ticks.json for the website: what the page uses, per SkyBlock profile. Fields are only ever added. */
	public static JsonObject toJson(Map<String, AccountSnapshot> account, long now) {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", 1);
		root.addProperty("tickVersion", BreakTicks.VERSION);
		root.addProperty("updatedAt", now);
		JsonObject profiles = new JsonObject();
		for (Map.Entry<String, AccountSnapshot> e : account.entrySet()) {
			AccountSnapshot s = e.getValue();
			if (s.tickSpeed < 0 && s.hotmAt == 0 && s.flowStateLevel < 0) continue;
			JsonObject p = new JsonObject();
			p.addProperty("speed", s.tickSpeed);
			p.addProperty("speedAt", s.tickSpeedAt);
			p.addProperty("speedTool", s.tickSpeedTool);
			p.addProperty("professionalLevel", s.professionalLevel);
			p.addProperty("professionalSpeed", s.professionalSpeed);
			p.addProperty("strongArmLevel", s.strongArmLevel);
			p.addProperty("strongArmSpeed", s.strongArmSpeed);
			p.addProperty("hotmAt", s.hotmAt);
			p.addProperty("flowStateLevel", s.flowStateLevel);
			p.addProperty("flowStateAt", s.flowStateAt);
			profiles.add(e.getKey(), p);
		}
		root.add("profiles", profiles);
		return root;
	}

	private void writeFile(Config cfg) {
		Path f = file;
		if (f == null) return;
		String json = GSON.toJson(toJson(cfg.account, System.currentTimeMillis()));
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save break-ticks.json", e);
			}
		});
	}
}
