package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.core.Mod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.HashMap;
import java.util.Map;

/**
 * Text for the dashboard and HUD. By default it uses the bundled Inter font (Tige's choice of
 * 2026-11-22); the Minecraft font is a setting. The game draws font glyphs without smoothing, so
 * the bundled font comes in one copy per sharpness (1 to 8 pixels per GUI unit), and text picks
 * the copy that matches the screen, which keeps it sharp at every GUI scale and HUD size.
 * Finished text is cached, so drawing a frame builds no strings.
 */
public final class Ui {
	private Ui() {}

	public enum Weight {
		REGULAR("regular"), SEMIBOLD("semibold"), BOLD("bold");

		final String file;

		Weight(String file) {
			this.file = file;
		}
	}

	/**
	 * Text sizes. Each is its own copy of the font, so bigger or smaller text is drawn at its real
	 * size and stays sharp. {@code scale} is the size relative to normal text, used for the
	 * Minecraft font (which only has one size) and for layout.
	 */
	public enum Size {
		SMALL("s", 0.75f), NORMAL("n", 1f), MEDIUM("m", 1.35f), LARGE("l", 2f);

		final String file;
		public final float scale;

		Size(String file, float scale) {
			this.file = file;
			this.scale = scale;
		}
	}

	public static final int MAX_SHARPNESS = 8;
	private static final int CACHE_LIMIT = 4096;
	private static final int W = Weight.values().length, S = Size.values().length;

	private static final Style[][][] STYLES = new Style[W][S][MAX_SHARPNESS + 1];
	@SuppressWarnings("unchecked")
	private static final Map<String, FormattedCharSequence>[][][] CACHE = new Map[W][S][MAX_SHARPNESS + 1];

	static {
		for (Weight w : Weight.values()) {
			for (Size z : Size.values()) {
				// Slot 0 is the Minecraft font; bold text there uses its usual fake bold.
				STYLES[w.ordinal()][z.ordinal()][0] = w == Weight.REGULAR ? Style.EMPTY : Style.EMPTY.withBold(true);
				for (int k = 1; k <= MAX_SHARPNESS; k++) {
					STYLES[w.ordinal()][z.ordinal()][k] = Style.EMPTY.withFont(new FontDescription.Resource(
							Identifier.fromNamespaceAndPath("coaltracker", "inter_" + w.file + "_" + z.file + k)));
				}
				for (int k = 0; k <= MAX_SHARPNESS; k++) CACHE[w.ordinal()][z.ordinal()][k] = new HashMap<>();
			}
		}
	}

	private static String version;

	/** The mod's version without the Minecraft suffix, for example "3.0.0". */
	public static String version() {
		if (version == null) {
			version = FabricLoader.getInstance().getModContainer("coaltracker")
					.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
			int plus = version.indexOf('+');
			if (plus > 0) version = version.substring(0, plus);
		}
		return version;
	}

	private static String label;

	/** The version as the player sees it: "4.0.0 Beta 1" for a beta, else the same as {@link #version()}. */
	public static String versionLabel() {
		if (label == null) label = dev.tige.coaltracker.updater.UpdaterInfo.label(version());
		return label;
	}

	public static boolean smooth() {
		return Mod.cfg == null || Mod.cfg.smoothFont;
	}

	public static Font font() {
		return Minecraft.getInstance().font;
	}

	/** Screen pixels per GUI unit where the pose currently is (GUI scale times any extra scaling). */
	public static float pixelScale(GuiGraphicsExtractor g) {
		return Math.max(0.25f, Minecraft.getInstance().getWindow().getGuiScale() * Math.abs(g.pose().m00()));
	}

	static int sharpness(float pixelScale) {
		if (!smooth()) return 0;
		return Math.max(1, Math.min(MAX_SHARPNESS, Math.round(pixelScale)));
	}

	/** The text ready to draw. Legacy colour codes (§a and so on) still work. */
	static FormattedCharSequence seq(String s, Weight w, Size z, int sharpness) {
		Map<String, FormattedCharSequence> cache = CACHE[w.ordinal()][z.ordinal()][sharpness];
		FormattedCharSequence seq = cache.get(s);
		if (seq == null) {
			if (cache.size() > CACHE_LIMIT) cache.clear();
			seq = Component.literal(s).withStyle(STYLES[w.ordinal()][z.ordinal()][sharpness]).getVisualOrderText();
			cache.put(s, seq);
		}
		return seq;
	}

	/**
	 * A line of an item's tooltip in the mod's normal font, keeping its own styles (KV4, 4.0.0-beta.48). Its colours
	 * are lightened where they would not read on a panel (V33): the game's dark grey, dark blue and dark purple.
	 */
	public static Component itemText(Component c) {
		int k = sharpness(Minecraft.getInstance().getWindow().getGuiScale());
		net.minecraft.network.chat.MutableComponent out = Component.empty();
		c.visit((Style style, String text) -> {
			Style now = style;
			int from = 0;
			for (int i = 0; i + 1 < text.length(); i++) {
				if (text.charAt(i) != '§') continue;
				net.minecraft.ChatFormatting f = net.minecraft.ChatFormatting.getByCode(text.charAt(i + 1));
				if (f == null) continue;
				if (i > from) out.append(part(text.substring(from, i), now, k));
				now = f == net.minecraft.ChatFormatting.RESET ? style : now.applyLegacyFormat(f);
				from = i + 2;
				i++;
			}
			if (from < text.length()) out.append(part(text.substring(from), now, k));
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	private static Component part(String text, Style s, int k) {
		if (s.getColor() != null) s = s.withColor(Theme.readable(s.getColor().getValue()) & 0xFFFFFF);
		// The game makes bold by drawing text twice, which smears a smooth font; that one has its own bold.
		boolean bold = k > 0 && s.isBold();
		if (bold) s = s.withBold(false);
		return Component.literal(text).setStyle(s.applyTo(STYLES[(bold ? Weight.BOLD : Weight.REGULAR).ordinal()][Size.NORMAL.ordinal()][k]));
	}

	/** Draws normal-size text with its top-left corner at (x, y). */
	public static void text(GuiGraphicsExtractor g, String s, float x, float y, int color, Weight w) {
		text(g, s, x, y, color, w, Size.NORMAL, false);
	}

	public static void text(GuiGraphicsExtractor g, String s, float x, float y, int color, Weight w, boolean shadow) {
		text(g, s, x, y, color, w, Size.NORMAL, shadow);
	}

	public static void text(GuiGraphicsExtractor g, String s, float x, float y, int color, Weight w, Size z) {
		text(g, s, x, y, color, w, z, false);
	}

	public static void text(GuiGraphicsExtractor g, String s, float x, float y, int color, Weight w, Size z, boolean shadow) {
		if (s == null || s.isEmpty()) return;
		boolean vanilla = !smooth();
		boolean scaled = vanilla && z != Size.NORMAL;
		if (!scaled && x == (int) x && y == (int) y) {
			g.text(font(), seq(s, w, z, sharpness(pixelScale(g))), (int) x, (int) y, color, shadow);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		if (scaled) g.pose().scale(z.scale, z.scale);
		g.text(font(), seq(s, w, z, sharpness(pixelScale(g))), 0, 0, color, shadow);
		g.pose().popMatrix();
	}

	public static void right(GuiGraphicsExtractor g, String s, float rightX, float y, int color, Weight w) {
		text(g, s, rightX - width(s, w), y, color, w);
	}

	public static void right(GuiGraphicsExtractor g, String s, float rightX, float y, int color, Weight w, Size z) {
		text(g, s, rightX - width(s, w, z), y, color, w, z);
	}

	public static void centered(GuiGraphicsExtractor g, String s, float cx, float y, int color, Weight w) {
		text(g, s, cx - width(s, w) / 2f, y, color, w);
	}

	/** Width of normal-size text in GUI units. */
	public static int width(String s, Weight w) {
		return width(s, w, Size.NORMAL);
	}

	/** Width of text in GUI units at the current GUI scale. */
	public static int width(String s, Weight w, Size z) {
		if (s == null || s.isEmpty()) return 0;
		int k = sharpness(Minecraft.getInstance().getWindow().getGuiScale());
		int raw = font().width(seq(s, w, z, k));
		return k == 0 && z != Size.NORMAL ? Math.round(raw * z.scale) : raw;
	}

	/** Cuts text to fit a width, adding "…" when anything was cut. */
	public static String fit(String s, Weight w, int maxWidth) {
		return fit(s, w, Size.NORMAL, maxWidth);
	}

	public static String fit(String s, Weight w, Size z, int maxWidth) {
		if (s == null || width(s, w, z) <= maxWidth) return s;
		String dots = "…";
		int lo = 0, hi = s.length();
		while (lo < hi) {
			int mid = (lo + hi + 1) / 2;
			if (width(s.substring(0, mid) + dots, w, z) <= maxWidth) lo = mid;
			else hi = mid - 1;
		}
		return s.substring(0, lo).stripTrailing() + dots;
	}

	/** Forgets cached text, after the font setting changes. */
	public static void clearCache() {
		for (Map<String, FormattedCharSequence>[][] a : CACHE) for (Map<String, FormattedCharSequence>[] b : a) for (Map<String, FormattedCharSequence> m : b) m.clear();
	}
}
