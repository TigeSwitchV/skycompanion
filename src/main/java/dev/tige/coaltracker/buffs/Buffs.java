package dev.tige.coaltracker.buffs;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Buff expiry notices and the Booster Cookie warning (3.11.0, idea G6). Game glue around
 * {@link BuffBook}. Read-only: the tab list footer Hypixel already sent (read from the vanilla
 * tab overlay's field, no Mixin), tab list lines, chat, and the Active Effects menu while the
 * player has it open. Never opens a menu, clicks or sends anything.
 */
public final class Buffs {
	private Buffs() {}

	public static final BuffBook BOOK = new BuffBook();
	private static final int MENU_LOAD_TICKS = 10;

	private static Field footerField;
	private static boolean footerFailed;
	private static Screen lastScreen;
	private static int ticksOpen;
	private static String lastFooterLog = "";
	/** What the frame draws; worked out on the game tick so the frame builds no strings. */
	private static volatile String popupText = null;
	private static volatile String countdownText = null;

	/** The tab list footer, one stripped line per entry, or an empty list. */
	public static List<String> footerLines(Minecraft mc) {
		List<String> out = new ArrayList<>();
		if (footerFailed) return out;
		try {
			PlayerTabOverlay tab = mc.gui.hud.getTabList();
			if (footerField == null) {
				footerField = PlayerTabOverlay.class.getDeclaredField("footer");
				footerField.setAccessible(true);
			}
			Component footer = (Component) footerField.get(tab);
			if (footer == null) return out;
			for (String line : TextUtil.strip(footer.getString()).split("\n")) {
				String t = line.trim();
				if (!t.isEmpty()) out.add(t);
			}
		} catch (Throwable t) {
			footerFailed = true;
			Mod.LOG.warn("Could not read the tab list footer; Booster Cookie and God Potion timers are off", t);
		}
		return out;
	}

	/** Every 2 s on SkyBlock, with the tab list lines just read. */
	public static void onTab(Minecraft mc, List<String> tab, long now) {
		List<String> footer = footerLines(mc);
		if (DebugCapture.isOn()) {
			String joined = String.join("\n      | ", footer);
			if (!joined.equals(lastFooterLog)) {
				lastFooterLog = joined;
				DebugCapture.log("footer", "tab list footer:\n      | " + joined);
			}
		}
		var cookie = BuffText.cookie(footer);
		if (cookie != null) dev.tige.coaltracker.health.Health.hit("footer.cookie");
		BOOK.onCookie(cookie, now);
		BuffText.Left god = BuffText.godPotion(footer);
		if (god == null) god = BuffText.godPotion(tab);
		if (god != null) dev.tige.coaltracker.health.Health.hit("footer.god");
		BOOK.onGodPotion(god, now);
		BuffText.Left filet = BuffText.filet(footer);
		if (filet == null) filet = BuffText.filet(tab);
		if (filet != null) dev.tige.coaltracker.health.Health.hit("footer.filet");
		BOOK.onFilet(filet, now);
	}

	public static void onChat(String line) {
		if (BuffText.filetEnded(line)) {
			dev.tige.coaltracker.health.Health.hit("chat.filet.end");
			BOOK.onFiletEnded();
		}
	}

	/** Every client tick. */
	public static void tick(Minecraft mc, boolean onSkyblock) {
		if (!onSkyblock || mc.player == null) {
			popupText = null;
			countdownText = null;
			return;
		}
		long now = System.currentTimeMillis();
		BOOK.cookieChat = Mod.cfg.cookieChat;
		BOOK.cookieChatLeadHours = Math.max(1, Mod.cfg.cookieChatLeadHours);
		BOOK.godChat = Mod.cfg.godPotionChat;
		BOOK.godLeadMinutes = Math.max(1, Mod.cfg.godPotionLeadMinutes);
		BOOK.filetChat = Mod.cfg.filetChat;
		boolean mining = Mod.miningNow() && Mod.miningSession() && !Mod.TRACKER.paused && !Mod.TRACKER.stopped;
		BOOK.tick(now, mining);
		readMenu(mc, now);

		popupText = Mod.cfg.cookiePopup ? BOOK.popup(now) : null;
		int secs = Mod.cfg.filetCountdown ? BOOK.filetCountdown(now) : 0;
		countdownText = secs > 0 ? "Filet O' Fortune: " + secs : null;

		List<String> notices = BOOK.drainNotices();
		for (String n : notices) dev.tige.coaltracker.toasts.Toasts.notify(mc, dev.tige.coaltracker.toasts.ToastKind.BUFF, n);
		if (!notices.isEmpty() && Mod.cfg.notifySound) mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
	}

	/** The Active Effects menu (/effects) while open: the Filet's time, or that it is not listed. */
	private static void readMenu(Minecraft mc, long now) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs)) return;
		if (++ticksOpen != MENU_LOAD_TICKS) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen).toLowerCase();
		if (!title.contains("effects")) return;
		boolean morePages = false, sawEffect = false;
		BuffText.Left filet = null;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = TextUtil.strip(stack.getHoverName().getString()).trim();
			if (name.isEmpty()) continue;
			String lower = name.toLowerCase();
			if (lower.contains("next page") || lower.contains("previous page")) morePages = true;
			List<String> lines = new ArrayList<>();
			lines.add(name);
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component l : il.lines()) lines.add(TextUtil.strip(l.getString()));
			if (BuffText.duration(String.join(" ", lines)) != null) sawEffect = true;
			if (filet == null && BuffText.isFilet(name)) {
				filet = BuffText.filet(lines);
				if (filet == null) filet = BuffText.duration(String.join(" ", lines.subList(1, lines.size())));
			}
		}
		if (sawEffect || filet != null) dev.tige.coaltracker.health.Health.hit("menu.effects");
		else dev.tige.coaltracker.health.Health.odd("menu.effects", "effects menu with no effect durations read");
		if (filet != null) {
			BOOK.onFilet(filet, now);
			DebugCapture.log("buffs", "Filet O' Fortune read from the effects menu: " + BuffText.shortTime(filet.minMs()) + " left");
		} else if (sawEffect && !morePages) {
			BOOK.filetNotListed();
			DebugCapture.log("buffs", "effects menu has no Filet O' Fortune");
		}
	}

	/** Paints the big cookie warning and the Filet countdown. Hidden while any menu or chat is open. */
	public static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.screen() != null) return;
		String popup = popupText, count = countdownText;
		if (popup != null) big(g, mc, popup, g.guiHeight() / 5, 3f, 0xFFFF3333);
		if (count != null) big(g, mc, count, g.guiHeight() / 5 + 34, 2.5f, 0xFFFFAA00);
	}

	private static void big(GuiGraphicsExtractor g, Minecraft mc, String text, int y, float scale, int color) {
		float w = mc.font.width(text) * scale;
		// Shrink to fit narrow windows.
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

	/** Lines for the "Buffs" HUD element. */
	public static List<String> hud() {
		long now = System.currentTimeMillis();
		List<String> lines = new ArrayList<>();
		switch (BOOK.cookieState()) {
			case ACTIVE -> {
				long left = BOOK.cookieLeft(now);
				lines.add("§fCookie " + (left < 0 ? "§a✔" : (left <= BuffBook.HOUR ? "§c" : left <= 86_400_000L ? "§e" : "§a") + BuffText.shortTime(left)));
			}
			case NOT_ACTIVE -> lines.add("§fCookie §c✖ not active");
			case UNKNOWN -> lines.add("§fCookie §7?");
		}
		long god = BOOK.godLeft(now);
		if (god >= 0) lines.add("§fGod Potion " + (god <= BuffBook.HOUR ? "§e" : "§a") + BuffText.shortTime(god));
		long filet = BOOK.filetLeft(now);
		lines.add("§fFilet O' Fortune " + (filet > 0 ? (filet <= 5 * BuffBook.MINUTE ? "§e" : "§a") + (BOOK.filetPrecise() ? "" : "~") + BuffText.shortTime(filet) : BOOK.filetKnownOff() ? "§c✖ not active" : "§7? (open /effects)"));
		return lines;
	}
}
