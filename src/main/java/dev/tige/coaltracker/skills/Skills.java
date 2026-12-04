package dev.tige.coaltracker.skills;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Skill goals (3.29.0, Tige's pick of idea A11 on 2026-11-28): reads the "Your Skills" menu while the
 * player has it open and keeps each skill's total XP in {@code skills.json}. Never opens a menu, clicks
 * or sends anything.
 */
public final class Skills {
	private Skills() {}

	public static final String MENU = "Your Skills";
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;

	public static final SkillBook BOOK = new SkillBook();
	private static Path file;
	private static Screen lastScreen;
	private static int ticksOpen;

	public static void init(Path dataDir) {
		file = dataDir.resolve("skills.json");
		dev.tige.coaltracker.goals.Goals.skillProfile = () -> Mod.PROFILE.currentId();
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) BOOK.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable skills.json", e);
			}
		});
	}

	/** Called every client tick. Works once a second at most, and only while the Skills menu is open. */
	public static void tick(Minecraft mc, String profileId) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		if (!MENU.equals(dev.tige.coaltracker.core.Menus.title(screen).trim())) return;
		long now = System.currentTimeMillis();
		boolean changed = false;
		int read = 0;
		StringBuilder log = new StringBuilder();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			ItemLore il = stack.get(DataComponents.LORE);
			if (il == null) continue;
			List<String> lore = new ArrayList<>();
			for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			SkillText.Reading r = SkillText.read(TextUtil.strip(stack.getHoverName().getString()), lore);
			if (r == null) continue;
			read++;
			if (!r.exact()) dev.tige.coaltracker.health.Health.odd("menu.skills", r.skill().label + " " + r.level() + ": XP needed does not match the table");
			if (BOOK.record(profileId, r, now)) {
				changed = true;
				log.append(' ').append(r.skill().label).append('=').append(r.level()).append('/').append(Math.round(r.totalXp())).append(r.maxed() ? "max" : "");
			}
		}
		if (read > 0) dev.tige.coaltracker.health.Health.hit("menu.skills");
		if (changed) {
			DebugCapture.log("skills", "read" + log);
			save();
		}
	}

	private static void save() {
		Path f = file;
		if (f == null) return;
		String json = BOOK.toJson();
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save skills.json", e);
			}
		});
	}
}
