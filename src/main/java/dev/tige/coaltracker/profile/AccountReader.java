package dev.tige.coaltracker.profile;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.LocationService;
import dev.tige.coaltracker.core.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fills the Account page (3.0.0) by reading what the game already shows: the SkyBlock level from
 * the tab list, and the skill average from the SkyBlock Menu whenever the player opens it. Never
 * opens a menu, sends nothing and asks no website.
 */
public final class AccountReader {
	private static final Pattern SB_LEVEL = Pattern.compile("^SB Level: \\[(\\d+)\\](?:\\s+([\\d,]+)\\s*/\\s*([\\d,]+)\\s*XP)?.*$");
	/** "54.8 Skill Avg. (non-cosmetic)" in the lore of the "Your Skills" item. */
	private static final Pattern SKILL_AVG = Pattern.compile("([\\d,]+(?:\\.\\d+)?)\\s+Skill Avg");

	private static final int TAB_EVERY_TICKS = 100;
	private static final int MENU_LOAD_TICKS = 10;
	private static final int MENU_RECHECK_TICKS = 20;

	private int tabCountdown = 0;
	private Screen lastScreen = null;
	private int ticksOpen = 0;

	/** {level, xp, xpNeeded} from a tab list line, or null. xp parts are -1 when missing. */
	public static int[] parseSbLevel(String line) {
		Matcher m = SB_LEVEL.matcher(line.trim());
		if (!m.matches()) return null;
		try {
			int level = Integer.parseInt(m.group(1));
			int xp = m.group(2) == null ? -1 : Integer.parseInt(m.group(2).replace(",", ""));
			int need = m.group(3) == null ? -1 : Integer.parseInt(m.group(3).replace(",", ""));
			return new int[]{level, xp, need};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** The skill average in one lore line, or -1. */
	public static double parseSkillAverage(String line) {
		Matcher m = SKILL_AVG.matcher(line);
		if (!m.find()) return -1;
		try {
			return Double.parseDouble(m.group(1).replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** The snapshot for the current profile, made when missing. */
	public static AccountSnapshot snapshot(Config cfg, String profileId) {
		return cfg.account.computeIfAbsent(profileId == null ? "" : profileId, k -> new AccountSnapshot());
	}

	/** The snapshot for the current profile, or null when nothing was read for it yet. */
	public static AccountSnapshot peek(Config cfg, String profileId) {
		return cfg.account.get(profileId == null ? "" : profileId);
	}

	public void tick(Minecraft mc, Config cfg, String profileId, boolean onSkyblock) {
		if (mc.player == null || !onSkyblock) return;
		if (--tabCountdown <= 0) {
			tabCountdown = TAB_EVERY_TICKS;
			for (String line : LocationService.tabLines(mc)) {
				int[] lv = parseSbLevel(line);
				if (lv == null) continue;
				dev.tige.coaltracker.health.Health.hit("tab.sblevel");
				AccountSnapshot s = snapshot(cfg, profileId);
				int xp = lv[1] >= 0 && lv[2] > 0 ? (int) Math.round(lv[1] * 100.0 / lv[2]) : -1;
				boolean changed = s.sbLevel != lv[0] || s.sbLevelXp != xp;
				s.sbLevel = lv[0];
				s.sbLevelXp = xp;
				s.sbLevelAt = System.currentTimeMillis();
				if (changed) cfg.save();
				break;
			}
		}
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
		ticksOpen++;
		if (ticksOpen < MENU_LOAD_TICKS || (ticksOpen - MENU_LOAD_TICKS) % MENU_RECHECK_TICKS != 0) return;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			if (!TextUtil.strip(stack.getHoverName().getString()).contains("Skills")) continue;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			List<String> lines = new ArrayList<>();
			for (Component l : lore.lines()) lines.add(TextUtil.strip(l.getString()));
			for (String line : lines) {
				double avg = parseSkillAverage(line);
				if (avg < 0) continue;
				dev.tige.coaltracker.health.Health.hit("menu.sbmenu");
				AccountSnapshot s = snapshot(cfg, profileId);
				boolean changed = Math.abs(s.skillAverage - avg) > 1e-9;
				s.skillAverage = avg;
				s.skillAverageAt = System.currentTimeMillis();
				if (changed) cfg.save();
				return;
			}
		}
	}
}
