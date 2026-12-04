package dev.tige.coaltracker.dailies;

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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Dailies checklist (3.7.0, Tige's pick of idea G20 on 2026-11-24): first daily commission per mining
 * island, forge slots, Crimson Isle faction quests and the Experimentation Table. Game glue around
 * {@link DailyBook}: reads the tab list, and the Commissions menu while the player has it open. Never
 * opens a menu, clicks or sends anything. Shows a HUD card, a dashboard page and a chat reminder.
 */
public final class Dailies {
	private Dailies() {}

	public static final DailyBook BOOK = new DailyBook();
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;

	private static Path file;
	private static Screen lastScreen;
	private static int ticksOpen;
	private static LocalDate seenDay;
	private static final List<String> notices = new ArrayList<>();

	public static void init(Path dataDir) {
		file = dataDir.resolve("dailies.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) BOOK.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable dailies.json", e);
			}
		});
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
				Mod.LOG.warn("Could not save dailies.json", e);
			}
		});
	}

	private static String profile() {
		return Mod.PROFILE.currentId();
	}

	public static List<DailyBook.Status> statuses(long now) {
		return BOOK.statuses(profile(), Mod.cfg.dailiesOff, now);
	}

	// ---- readings ------------------------------------------------------------------------------------

	/** The tab list (read every 2 s on SkyBlock). */
	public static void onTab(List<String> tab, long now) {
		if (tab.isEmpty()) return;
		String p = profile();
		boolean changed = false;
		List<DailyText.ForgeSlot> forge = DailyText.forge(tab);
		if (forge != null) {
			dev.tige.coaltracker.health.Health.hit("tab.forge");
			changed |= BOOK.onForge(p, forge, now);
		}
		DailyText.Quests q = DailyText.quests(tab);
		if (q != null) dev.tige.coaltracker.health.Health.hit("tab.quests");
		if (q != null && BOOK.onQuests(p, q, now)) {
			changed = true;
			DebugCapture.log("dailies", "faction quests: " + q.open() + " open " + q.openNames() + ", " + q.done() + " done");
		}
		if (changed) save();
	}

	/** Called every client tick: reads the Commissions menu while it is open, and watches for the daily reset. */
	public static void tick(Minecraft mc, boolean onSkyblock) {
		long now = System.currentTimeMillis();
		LocalDate today = DailyText.day(now);
		if (seenDay != null && !today.equals(seenDay) && onSkyblock && Mod.cfg.dailiesReminder) {
			int open = DailyBook.open(statuses(now)).size();
			if (open > 0) notices.add("§fNew day: dailies reset. §e" + open + " open§7. /skycompanion dailies");
		}
		if (onSkyblock) seenDay = today;

		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		if (!DailyText.isCommissionsTitle(dev.tige.coaltracker.core.Menus.title(screen))) return;
		List<List<String>> lores = new ArrayList<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty() || !DailyText.isCommissionSlot(TextUtil.strip(stack.getHoverName().getString()))) continue;
			List<String> lore = new ArrayList<>();
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			lores.add(lore);
		}
		if (lores.isEmpty()) {
			dev.tige.coaltracker.health.Health.odd("menu.commissions", "Commissions menu with no commission items");
			return;
		}
		dev.tige.coaltracker.health.Health.hit("menu.commissions");
		Map<DailyText.Island, Boolean> bonus = DailyText.commissionBonus(lores);
		if (BOOK.onCommissions(profile(), bonus, now)) {
			DebugCapture.log("dailies", "commissions menu: daily bonus listed " + bonus);
			save();
		}
	}

	/** Hand tick or untick (dashboard row, command). */
	public static void toggle(DailyBook.Daily d) {
		if (BOOK.toggle(profile(), d, System.currentTimeMillis())) save();
	}

	/** Chat lines waiting to be shown. */
	public static List<String> drainNotices() {
		if (notices.isEmpty()) return List.of();
		List<String> out = new ArrayList<>(notices);
		notices.clear();
		return out;
	}

	// ---- text ------------------------------------------------------------------------------------

	/** The join reminder, or null when everything is done. */
	public static String reminder(long now) {
		List<DailyBook.Status> open = DailyBook.open(statuses(now));
		if (open.isEmpty()) return null;
		StringBuilder b = new StringBuilder("§fDailies: §e").append(open.size()).append(" open §7(");
		for (int i = 0; i < open.size(); i++) {
			if (i > 0) b.append(", ");
			DailyBook.Status s = open.get(i);
			b.append(s.daily().shortLabel);
			if (s.seen() && (s.daily() == DailyBook.Daily.QUESTS || s.daily() == DailyBook.Daily.FORGE)) b.append(" ").append(s.detail());
		}
		b.append(") · resets in ").append(DailyBook.shortTime(DailyText.nextReset(now) - now));
		return b.toString();
	}

	/** HUD card lines: open items only, or one line when all are done. */
	public static List<String> hud() {
		long now = System.currentTimeMillis();
		List<DailyBook.Status> all = statuses(now);
		if (all.isEmpty()) return List.of();
		List<DailyBook.Status> open = DailyBook.open(all);
		List<String> lines = new ArrayList<>();
		String reset = DailyBook.shortTime(DailyText.nextReset(now) - now);
		if (open.isEmpty()) {
			lines.add("§fDailies §a✔ all done §7· reset " + reset);
			return lines;
		}
		lines.add("§fDailies §7· " + open.size() + " open · reset " + reset);
		for (DailyBook.Status s : open)
			lines.add("§c✖ §f" + s.daily().shortLabel + (s.seen() ? " §7" + s.detail() : ""));
		return lines;
	}
}
