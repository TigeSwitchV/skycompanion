package dev.tige.coaltracker.toasts;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Size;
import dev.tige.coaltracker.gui.Ui.Weight;
import dev.tige.coaltracker.hud.HudPlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Toast notifications (V2, 3.44.0): the mod's own notices as small cards that slide in at the
 * "Toasts" HUD element's place, with an item icon, the notice text, a timer bar, at most a few
 * stacked. Drawn only on this client from the notices the mod already makes: nothing is sent.
 *
 * <p>Every notice goes through {@link #notify}. Toasts on (the default): the toast shows, and the
 * chat line too only when that kind's "Also in chat" switch is on. Toasts off: chat, as before.
 */
public final class Toasts {
	private Toasts() {}

	public static final int WIDTH = 180;
	static final int PAD = 6;
	static final int ICON = 16;
	static final int GAP = 4;
	static final int LINE = 10;
	static final int MAX_LINES = 2;
	static final int TEXT_X = PAD + 2 + ICON + 6;

	static final ToastQueue QUEUE = new ToastQueue();

	private static final Map<ToastKind, ItemStack> ICONS = new EnumMap<>(ToastKind.class);

	private static ItemStack icon(ToastKind k) {
		return ICONS.computeIfAbsent(k, kind -> new ItemStack(switch (kind) {
			case ABILITY -> Items.DIAMOND_PICKAXE;
			case FUEL -> Items.LAVA_BUCKET;
			case FORGE -> Items.ANVIL;
			case GOAL -> Items.NETHER_STAR;
			case BUFF -> Items.COOKIE;
			case GEAR -> Items.IRON_CHESTPLATE;
			case PRICE -> Items.GOLD_INGOT;
			case EVENT -> Items.CLOCK;
			case DAILIES -> Items.WRITABLE_BOOK;
			case FISHING -> Items.FISHING_ROD;
			case PROFILE -> Items.NAME_TAG;
			case DROP -> Items.DIAMOND;
			case READER -> Items.SPYGLASS;
			case PAUSED -> Items.BARRIER;
			case SAVES -> Items.PAPER;
			case WISP -> Items.SOUL_LANTERN;
			case BREAKS -> Items.STONE_PICKAXE;
			case BAZAAR -> Items.CHEST;
			case PET_UPGRADE -> Items.LEAD;
		}));
	}

	public static int color(ToastKind.Tone tone) {
		return switch (tone) {
			case ACCENT -> Theme.ACCENT;
			case GOOD -> Theme.GOOD;
			case WARN -> Theme.WARN;
			case BAD -> Theme.BAD;
			case BLUE -> Theme.BLUE;
			case MUTED -> Theme.MUTED;
		};
	}

	// ---- routing --------------------------------------------------------------------------------

	/** Whether a kind's notice also goes to chat while toasts are on. Default off (toast only). */
	/**
	 * Whether a kind of notice is on (3.81.0). Five kinds also have an older switch that their
	 * feature checks itself; both must be on.
	 */
	public static boolean on(ToastKind kind) {
		if (Mod.cfg == null) return true;
		if (Mod.cfg.noticesOff.contains(kind.name())) return false;
		return switch (kind) {
			case ABILITY -> Mod.cfg.notifyAbility;
			case FUEL -> Mod.cfg.notifyFuel;
			case FORGE -> Mod.cfg.notifyForge;
			case DAILIES -> Mod.cfg.dailiesReminder;
			case FISHING -> Mod.cfg.luckChat;
			default -> true;
		};
	}

	/** Turns a kind on or off, keeping the older switch of the five kinds that have one in step. */
	public static void setOn(ToastKind kind, boolean on) {
		if (on) Mod.cfg.noticesOff.remove(kind.name());
		else Mod.cfg.noticesOff.add(kind.name());
		switch (kind) {
			case ABILITY -> Mod.cfg.notifyAbility = on;
			case FUEL -> Mod.cfg.notifyFuel = on;
			case FORGE -> Mod.cfg.notifyForge = on;
			case DAILIES -> Mod.cfg.dailiesReminder = on;
			case FISHING -> Mod.cfg.luckChat = on;
			default -> { }
		}
	}

	public static boolean alsoChat(ToastKind kind) {
		return Mod.cfg != null && Boolean.TRUE.equals(Mod.cfg.toastAlsoChat.get(kind.name()));
	}

	/**
	 * Shows a mod notice: as a toast, in chat, or both, by the settings. {@code text} may hold colour
	 * codes; the chat line gets the usual "[SkyCompanion]" prefix.
	 */
	public static void notify(Minecraft mc, ToastKind kind, String text) {
		if (text == null || text.isBlank()) return;
		if (Mod.cfg != null && Mod.cfg.noticesOff.contains(kind.name())) return;
		// A skill hidden in the first-run setup (UX1, 3.111.0) sends no notices.
		if (Mod.cfg != null && !dev.tige.coaltracker.setup.FirstRun.noticeShown(Mod.cfg.hiddenSkills, kind)) return;
		boolean toasts = (Mod.cfg == null || Mod.cfg.toasts) && dev.tige.coaltracker.hud.HudManager.placement(dev.tige.coaltracker.hud.HudManager.TOASTS).visible;
		if (toasts) {
			long ms = Math.max(2, Math.min(30, Mod.cfg == null ? 5 : Mod.cfg.toastSeconds)) * 1000L;
			int max = Math.max(1, Math.min(5, Mod.cfg == null ? 3 : Mod.cfg.toastMax));
			QUEUE.add(kind, text, System.currentTimeMillis(), ms, max);
		}
		if ((!toasts || alsoChat(kind)) && mc != null && mc.player != null) {
			mc.player.sendSystemMessage(Component.literal("§6[SkyCompanion] " + (text.startsWith("§") ? "" : "§f") + text));
		}
	}

	/** A sample toast for the settings page. */
	public static void test(Minecraft mc) {
		QUEUE.add(ToastKind.ABILITY, "Pickaxe ability is ready. This is how notices look.", System.currentTimeMillis(),
				Math.max(2, Math.min(30, Mod.cfg.toastSeconds)) * 1000L, Math.max(1, Math.min(5, Mod.cfg.toastMax)));
	}

	/** Development only (-Dcoaltracker.preview=TOASTS_W): example toasts that stay for 10 minutes. */
	public static void preview() {
		long now = System.currentTimeMillis(), ms = 600_000;
		QUEUE.add(ToastKind.BUFF, "§eBooster Cookie §fruns out in §c58m§f.", now - 4000, ms, 4);
		QUEUE.add(ToastKind.PRICE, "§fEnchanted Coal instasell rose above §6180§f (now §6184.2§f).", now - 3000, ms, 4);
		QUEUE.add(ToastKind.PRICE, "§fEnchanted Coal instasell rose above §6180§f (now §6184.2§f).", now - 3000, ms, 4);
		QUEUE.add(ToastKind.GEAR, "§cWrong gear for Mining: §fwearing §eDivan's Chestplate§f missing, §eScatha pet§f expected.", now - 2000, ms, 4);
		QUEUE.add(ToastKind.ABILITY, "Pickaxe ability is ready.", now - 1000, ms, 4);
	}

	public static boolean any() {
		return !QUEUE.isEmpty();
	}

	/** Called every client tick: timers hold still while a menu covers the HUD (not chat or the HUD editor). */
	public static void tick(Minecraft mc) {
		var screen = mc.gui.screen();
		if (screen == null || screen instanceof net.minecraft.client.gui.screens.ChatScreen
				|| screen instanceof dev.tige.coaltracker.hud.HudEditScreen) return;
		QUEUE.hold(50, System.currentTimeMillis());
	}

	// ---- layout ---------------------------------------------------------------------------------

	/** Height of a toast with {@code lines} text lines. */
	public static int height(int lines) {
		return Math.max(ICON + 2 * PAD + 2, PAD + lines * LINE + 6 + PAD);
	}

	/** Splits text into at most two lines that fit {@code width}, carrying colour codes to the next line. */
	static List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		String[] words = text.split(" ");
		StringBuilder line = new StringBuilder();
		String carry = "";
		int i = 0;
		while (i < words.length) {
			String next = line.length() == 0 ? carry + words[i] : line + " " + words[i];
			if (line.length() == 0 || Ui.width(next, Weight.REGULAR) <= width) {
				line.setLength(0);
				line.append(next);
				i++;
				continue;
			}
			if (out.size() == MAX_LINES - 1) break;
			out.add(Ui.fit(line.toString(), Weight.REGULAR, width));
			carry = lastColour(line.toString());
			line.setLength(0);
		}
		if (i < words.length) {
			StringBuilder rest = new StringBuilder(line);
			for (; i < words.length; i++) rest.append(' ').append(words[i]);
			out.add(Ui.fit(rest.toString(), Weight.REGULAR, width));
		} else if (line.length() > 0) {
			out.add(Ui.fit(line.toString(), Weight.REGULAR, width));
		}
		return out;
	}

	static String lastColour(String s) {
		for (int k = s.length() - 2; k >= 0; k--) {
			if (s.charAt(k) == '§') {
				char c = Character.toLowerCase(s.charAt(k + 1));
				if ("0123456789abcdef".indexOf(c) >= 0) return "§" + c;
			}
		}
		return "";
	}

	private static double ease(double t) {
		double u = 1 - t;
		return 1 - u * u * u;
	}

	private static int fade(int argb, double f) {
		int a = (int) Math.round((argb >>> 24) * f);
		return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0xFFFFFF);
	}

	// ---- drawing --------------------------------------------------------------------------------

	/**
	 * Draws the stack at the Toasts element's place. On the right half of the screen toasts slide in
	 * from the right, on the left half from the left; in the top half newer toasts push older ones
	 * down, in the bottom half up.
	 */
	public static void draw(GuiGraphicsExtractor g, HudPlacement p) {
		List<ToastQueue.Toast> list = QUEUE.visible(System.currentTimeMillis());
		if (list.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
		float scale = p.scale;
		boolean right = p.x + WIDTH * scale / 2f > sw / 2f;
		int oneLine = height(1);
		boolean down = p.y + oneLine * scale / 2f < sh / 2f;
		long now = System.currentTimeMillis();
		float body = WIDTH - TEXT_X - PAD;
		boolean slide = !dev.tige.coaltracker.health.LowFps.on(); // PF6: no slide while FPS is low

		g.pose().pushMatrix();
		g.pose().translate(p.x, p.y);
		g.pose().scale(scale, scale);
		float cursor = down ? 0 : oneLine;
		for (ToastQueue.Toast t : list) {
			double shown = t.shown(now);
			double e = slide ? ease(shown) : shown > 0 ? 1 : 0;
			if (e <= 0.001) continue;
			// Wrapped once per toast and count, not every frame (PF6)
			if (t.lines == null || t.linesCount != t.count) {
				String count = t.count > 1 ? "x" + t.count : "";
				int countW = count.isEmpty() ? 0 : Ui.width(count, Weight.SEMIBOLD, Size.SMALL) + 4;
				t.countText = count;
				t.lines = wrap(t.text, (int) body - countW);
				t.linesCount = t.count;
			}
			String count = t.countText;
			List<String> lines = t.lines;
			int h = height(lines.size());
			float y = down ? cursor : cursor - h;
			float dx = (float) ((1 - e) * (WIDTH + 12) * (right ? 1 : -1));
			g.pose().pushMatrix();
			g.pose().translate(dx, y);
			drawOne(g, t, lines, count, h, e, now);
			g.pose().popMatrix();
			float step = (float) ((h + GAP) * e);
			cursor += down ? step : -step;
		}
		g.pose().popMatrix();
	}

	private static void drawOne(GuiGraphicsExtractor g, ToastQueue.Toast t, List<String> lines, String count, int h, double f, long now) {
		int tone = color(t.kind.tone);
		float o = Math.max(0.35f, Mod.cfg == null ? 0.85f : Mod.cfg.hudOpacity / 100f); // stays readable at low HUD opacity
		Paint.shadow(g, 0, 0, WIDTH, h, 5f, 4f, fade(Theme.SHADOW, 0.5 * f));
		Paint.box(g, 0, 0, WIDTH, h, 5f, fade(Theme.alpha(Theme.HUD_CARD, Math.round(255 * o)), f));
		Paint.outline(g, 0, 0, WIDTH, h, 5f, fade(Theme.HUD_BORDER, f));
		Paint.box(g, 1, 4, 3, h - 4, 1f, fade(tone, f));
		// Icon on a soft ring of the kind's colour
		float cx = PAD + 2 + ICON / 2f, cy = (h - 3) / 2f;
		Paint.circle(g, cx, cy, ICON / 2f + 2, fade(Theme.alpha(tone, 0x2C), f));
		if (f > 0.6) g.item(icon(t.kind), Math.round(cx - ICON / 2f), Math.round(cy - ICON / 2f));
		int text = fade(Theme.TEXT, f);
		float ty = (h - 3 - lines.size() * LINE) / 2f + 1;
		for (int i = 0; i < lines.size(); i++) Ui.text(g, lines.get(i), TEXT_X, Math.round(ty + i * LINE), text, Weight.REGULAR);
		if (!count.isEmpty()) Ui.right(g, count, WIDTH - PAD, Math.round(ty) + 1, fade(tone, f), Weight.SEMIBOLD, Size.SMALL);
		// Timer bar along the bottom
		float x0 = PAD, x1 = WIDTH - PAD, by = h - 4;
		Paint.box(g, x0, by, x1, by + 2, 1f, fade(Theme.TRACK, f));
		float end = x0 + (x1 - x0) * (float) t.timeLeft(now);
		if (end > x0 + 1) Paint.box(g, x0, by, end, by + 2, 1f, fade(tone, f));
	}
}
