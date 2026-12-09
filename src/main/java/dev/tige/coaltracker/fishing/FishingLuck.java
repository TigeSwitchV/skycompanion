package dev.tige.coaltracker.fishing;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.dailies.DailyBook;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Trophy fish collection and fishing luck (3.8.0, Tige's picks S13 + S14 of 2026-11-25). Game glue around
 * {@link FishingBook}: takes catches the fishing tracker accepted, and reads Odger's "Trophy Fish" menu
 * while the player has it open. Never opens a menu, clicks or sends anything.
 */
public final class FishingLuck {
	private FishingLuck() {}

	public static final FishingBook BOOK = new FishingBook();
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;

	private static Path file;
	private static Screen lastScreen;
	private static int ticksOpen;
	private static final List<String> notices = new ArrayList<>();

	public static void init(Path dataDir) {
		file = dataDir.resolve("fishing-book.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) {
					String json = Files.readString(file);
					synchronized (BOOK) {
						BOOK.load(json);
					}
				}
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable fishing-book.json", e);
			}
		});
		Mod.FISHING.onCatch = FishingLuck::onCatch;
	}

	private static void save() {
		Path f = file;
		if (f == null) return;
		String json;
		synchronized (BOOK) {
			json = BOOK.toJson();
		}
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save fishing-book.json", e);
			}
		});
	}

	public static String profile() {
		return Mod.PROFILE.currentId();
	}

	/** A catch the fishing tracker counted (bobber out recently; rare drops only while fishing). */
	static void onCatch(FishingText.Event e) {
		long now = System.currentTimeMillis();
		String p = profile();
		switch (e) {
			case FishingText.SeaCreature c -> {
				FishingBook.Luck before = BOOK.creature(p, c.name());
				synchronized (BOOK) {
					BOOK.onSeaCreature(p, c.name(), c.doubleHook() ? 2 : 1, now);
				}
				if (Mod.cfg.luckChat && tracked(c.name())) {
					StringBuilder b = new StringBuilder("§d").append(c.name()).append(c.doubleHook() ? " x2" : "");
					if (before.count() > 0) {
						b.append(" §7after §f").append(TextUtil.fmt(before.since())).append(" §7sea creatures (your average 1 in ")
								.append(TextUtil.fmt(before.average())).append(")");
					} else {
						b.append(" §7- your first since tracking began (").append(TextUtil.fmt(before.since())).append(" sea creatures)");
					}
					notices.add(b.toString());
				}
			}
			case FishingText.Trophy t -> {
				boolean first;
				synchronized (BOOK) {
					first = BOOK.onTrophy(p, t.fish(), TrophyFish.Tier.of(t.tier()), now);
				}
				dev.tige.coaltracker.gui.NewDots.mark(dev.tige.coaltracker.gui.Pages.Page.TROPHY_FISH, (dev.tige.coaltracker.data.Activity) null); // NV3
				if (first && Mod.cfg.luckChat) {
					String f = TrophyFish.canonical(t.fish());
					TrophyFish.Tier tier = TrophyFish.Tier.of(t.tier());
					notices.add("§6New trophy fish: §f" + f + " " + tier.color + tier.name() + " §7(" + BOOK.tiersOwned(p) + "/72)");
				}
			}
			case FishingText.RareDrop r -> {
				synchronized (BOOK) {
					BOOK.onDrop(p, r.item(), now);
				}
			}
			case FishingText.Treasure ignored -> {
				return;
			}
		}
		save();
	}

	/** The rare creatures named in settings (case-insensitive). */
	public static boolean tracked(String name) {
		for (String s : Mod.cfg.luckCreatures) if (s.equalsIgnoreCase(name)) return true;
		return false;
	}

	/** Called every client tick: reads Odger's menu while it is open. */
	public static void tick(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		if (!TrophyFish.MENU_TITLE.equals(dev.tige.coaltracker.core.Menus.title(screen).trim())) return;
		Map<String, long[]> read = new LinkedHashMap<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String fish = TrophyFish.canonical(TextUtil.strip(stack.getHoverName().getString()));
			if (fish == null) continue;
			List<String> lore = new ArrayList<>();
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			long[] counts = TrophyFish.odgerCounts(lore);
			if (counts != null) read.put(fish, counts);
		}
		if (read.isEmpty()) {
			dev.tige.coaltracker.health.Health.odd("menu.trophy", "Trophy Fish menu with no fish counts read");
			return;
		}
		dev.tige.coaltracker.health.Health.hit("menu.trophy");
		boolean changed;
		synchronized (BOOK) {
			changed = BOOK.onOdger(profile(), read, System.currentTimeMillis());
		}
		if (changed) {
			DebugCapture.log("trophy", "Odger menu read: " + read.size() + " fish, " + BOOK.tiersOwned(profile()) + "/72 tiers");
			notices.add("§fTrophy fish read from Odger: §6" + BOOK.tiersOwned(profile()) + "/72 §7tiers. /skycompanion dashboard → Trophy Fish");
			save();
		}
	}

	/** Chat lines waiting to be shown. */
	public static List<String> drainNotices() {
		if (notices.isEmpty()) return List.of();
		List<String> out = new ArrayList<>(notices);
		notices.clear();
		return out;
	}

	/** Shortest useful name for the HUD ("Lord Jawbus" -> "Jawbus"). */
	static String shortName(String name) {
		return name.startsWith("Lord ") ? name.substring(5) : name;
	}

	/** "Fishing Luck" HUD element (off by default): the tracked creatures' dry streaks, while fishing. */
	public static List<String> hud() {
		if (Mod.sessions == null || Mod.sessions.activity() != dev.tige.coaltracker.data.Activity.FISHING) return List.of();
		String p = profile();
		List<String> lines = new ArrayList<>();
		lines.add("§3§lFishing Luck");
		for (String name : Mod.cfg.luckCreatures) {
			FishingBook.Luck l = BOOK.creature(p, name);
			StringBuilder b = new StringBuilder("§7").append(shortName(name)).append(": §f").append(TextUtil.fmt(l.since())).append(" §7since");
			if (l.count() > 0) b.append(" §8· avg 1 in ").append(TextUtil.fmt(l.average()));
			else b.append(" §8· none yet");
			lines.add(b.toString());
		}
		return lines;
	}

	/** One recap line on the tracked creatures, for fishing sessions; null when nothing is known yet. */
	public static String recapLine() {
		String p = profile();
		if (BOOK.seaCreatures(p) == 0) return null;
		StringBuilder b = new StringBuilder("§fLuck ");
		int n = 0;
		for (String name : Mod.cfg.luckCreatures) {
			FishingBook.Luck l = BOOK.creature(p, name);
			if (l.count() == 0) continue;
			if (n++ > 0) b.append("§7, ");
			b.append("§d").append(shortName(name)).append(" §7").append(TextUtil.fmt(l.since())).append(" since (")
					.append(FishingBook.verdict(l)).append(")");
		}
		return n == 0 ? null : b.toString();
	}

	/** "3h ago", "2d 4h ago", or "–". */
	public static String ago(long at, long now) {
		return at <= 0 ? "–" : DailyBook.shortTime(now - at) + " ago";
	}

	static String pct(double v) {
		return String.format(Locale.ROOT, "%.0f%%", v * 100);
	}
}
