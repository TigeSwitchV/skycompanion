package dev.tige.coaltracker.gui;

/**
 * Colours and sizes shared by the dashboard and the HUD. The 3.0.0 look (Tige's choices of
 * 2026-11-22): dark rounded cards, the mod's amber accent, smooth font. Since 3.43.0 (V1) the base
 * theme (Dark, Midnight, OLED black) and the accent colour are settings, applied by {@link #apply}.
 */
public final class Theme {
	private Theme() {}

	// Colours are not final since 3.43.0 (V1): apply() swaps them for the picked base theme and accent.
	// Status colours (GOOD, BAD, WARN, BLUE) and TEXT never change, so up/down numbers read the same in every theme.
	public static int BACKDROP = 0x70000000;
	public static int WINDOW = 0xF7111318;
	public static int NAV = 0xFF0D0E12;
	public static int PANEL = 0xFF171A21;
	public static int PANEL_2 = 0xFF1D212A;
	public static int PANEL_HOVER = 0xFF232835;
	public static int LINE = 0xFF262A34;
	public static int BORDER = 0xFF2B303C;
	public static int ACCENT = 0xFFFFB02E;
	public static int ACCENT_SOFT = 0x30FFB02E;
	/**
	 * Accent text on an accent tint (V33): a selected drop-down row, the selected tab, the version pill. The
	 * accent lightened just enough to read on its own tint up to {@link #TINT_ALPHA}; set by apply / useAccent.
	 */
	public static int ACCENT_ON_SOFT = 0xFFFFB02E;
	public static final int TEXT = 0xFFE9E9EC;
	public static int MUTED = 0xFF8D929C;
	public static int DIM = 0xFF6F737D;
	public static final int GOOD = 0xFF5BD68A;
	/** A hair lighter since V33 (was 0xFFE0605E, 4.1:1 on a hovered row). */
	public static final int BAD = 0xFFE26B69;
	public static final int WARN = 0xFFE6B450;
	public static final int BLUE = 0xFF6AA8FF;
	public static int TRACK = 0xFF2A2E38;
	public static final int KNOB = 0xFFF4F4F6;
	public static final int SHADOW = 0x90000000;

	/** HUD cards: see-through so the game shows a little behind them. */
	public static int HUD_CARD = 0xD90E1015;
	public static int HUD_BORDER = 0x1FFFFFFF;
	public static final int HUD_LINE = 0x22FFFFFF;

	/**
	 * The base themes (V1, 3.43.0). Dark is the 3.0.0 look. V33 (contrast test): DIM is lighter in every base
	 * (was 0xFF5D626D, 0xFF5A647C, 0xFF5E5E64, about 2.4:1 on a hovered row) and Midnight's hover row a hair
	 * darker (was 0xFF1D2944), so every pair in ThemeContrastTest reads.
	 */
	public enum Base {
		DARK("Dark", 0x70000000, 0xF7111318, 0xFF0D0E12, 0xFF171A21, 0xFF1D212A, 0xFF232835, 0xFF262A34, 0xFF2B303C,
				0xFF8D929C, 0xFF6F737D, 0xFF2A2E38, 0xD90E1015, 0x1FFFFFFF),
		MIDNIGHT("Midnight", 0x78000008, 0xF80A0F1C, 0xFF070B16, 0xFF101727, 0xFF162036, 0xFF1B2640, 0xFF1C2740, 0xFF24314F,
				0xFF8A94AB, 0xFF697288, 0xFF212C45, 0xD9080D1A, 0x24A0B4FF),
		OLED("OLED black", 0x90000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF0B0B0C, 0xFF141416, 0xFF1A1A1C, 0xFF242427,
				0xFF8E8E94, 0xFF64646A, 0xFF26262A, 0xE6000000, 0x26FFFFFF);

		public final String label;
		final int backdrop, window, nav, panel, panel2, panelHover, line, border, muted, dim, track, hudCard, hudBorder;

		Base(String label, int backdrop, int window, int nav, int panel, int panel2, int panelHover, int line, int border,
				int muted, int dim, int track, int hudCard, int hudBorder) {
			this.label = label;
			this.backdrop = backdrop;
			this.window = window;
			this.nav = nav;
			this.panel = panel;
			this.panel2 = panel2;
			this.panelHover = panelHover;
			this.line = line;
			this.border = border;
			this.muted = muted;
			this.dim = dim;
			this.track = track;
			this.hudCard = hudCard;
			this.hudBorder = hudBorder;
		}

		/**
		 * The opaque colours text is drawn on in this base (V33): the window (as seen over a white world, its
		 * worst case), the sidebar, panels, inner panels and a hovered row. A new surface for text goes here, so
		 * ThemeContrastTest and the typed accent check cover it.
		 */
		public int[] surfaces() {
			return new int[]{Contrast.over(window, 0xFFFFFF), nav & 0xFFFFFF, panel & 0xFFFFFF, panel2 & 0xFFFFFF, panelHover & 0xFFFFFF};
		}

		/** The surface with the most light, where light text has the least contrast. */
		public int lightestSurface() {
			int best = 0;
			for (int s : surfaces()) if (Contrast.luminance(s) > Contrast.luminance(best)) best = s;
			return best;
		}
	}

	/** The accent presets (V1): name and RGB. Amber is the 3.0.0 accent and the default. */
	public static final String[] ACCENT_NAMES = {"Amber", "Blue", "Green", "Purple", "Red", "Pink"};
	public static final int[] ACCENT_PRESETS = {0xFFB02E, 0x5B9DFF, 0x4CCB7E, 0xA77BFF, 0xF0605A, 0xFF6FB5};
	public static final int DEFAULT_ACCENT = 0xFFB02E;

	private static Base base = Base.DARK;

	public static Base base() {
		return base;
	}

	/** Switches every themed colour to {@code b} with accent {@code rgb} (alpha ignored). Null means Dark. */
	public static void apply(Base b, int rgb) {
		if (b == null) b = Base.DARK;
		base = b;
		BACKDROP = b.backdrop;
		WINDOW = b.window;
		NAV = b.nav;
		PANEL = b.panel;
		PANEL_2 = b.panel2;
		PANEL_HOVER = b.panelHover;
		LINE = b.line;
		BORDER = b.border;
		MUTED = b.muted;
		DIM = b.dim;
		TRACK = b.track;
		HUD_CARD = b.hudCard;
		HUD_BORDER = b.hudBorder;
		useAccent(rgb);
	}

	/** Changes only the accent (V25: the dashboard takes the sidebar skill's colour). Alpha ignored. */
	public static void useAccent(int rgb) {
		ACCENT = 0xFF000000 | (rgb & 0xFFFFFF);
		ACCENT_SOFT = alpha(ACCENT, 0x30);
		ACCENT_ON_SOFT = onTint(ACCENT, TINT_ALPHA);
	}

	/** The strongest accent tint text is drawn on (the item list's active tab, 0x40); ACCENT_SOFT is 0x30. */
	private static final int TINT_ALPHA = 0x40;

	/**
	 * {@code rgb} lightened just enough to read on a tint of itself ({@code rgb} at {@code tintAlpha}) over the
	 * lightest surface of the current base (V33). For coloured text on its own coloured chip or highlight.
	 */
	public static int onTint(int rgb, int tintAlpha) {
		int bg = Contrast.over(alpha(rgb, tintAlpha), base.lightestSurface());
		return Contrast.lift(rgb, bg, Contrast.TEXT);
	}

	/** Index of {@code rgb} in ACCENT_PRESETS, or -1 for a custom colour. */
	public static int presetIndex(int rgb) {
		for (int i = 0; i < ACCENT_PRESETS.length; i++) if (ACCENT_PRESETS[i] == (rgb & 0xFFFFFF)) return i;
		return -1;
	}

	/** "#FFB02E" for an RGB colour. */
	public static String hex(int rgb) {
		return String.format(java.util.Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	/**
	 * Reads a typed colour: "#FFB02E", "ffb02e", "0xFFB02E" or the short "#FB2". Null if it is not
	 * a colour. The colour box refuses accents that are {@link #hardToRead} and world colours (hitboxes,
	 * the wisp sphere) that are {@link #tooDark}.
	 */
	public static Integer parseHex(String s) {
		if (s == null) return null;
		String t = s.trim().toLowerCase(java.util.Locale.ROOT);
		if (t.startsWith("#")) t = t.substring(1);
		else if (t.startsWith("0x")) t = t.substring(2);
		if (t.length() == 3) t = "" + t.charAt(0) + t.charAt(0) + t.charAt(1) + t.charAt(1) + t.charAt(2) + t.charAt(2);
		if (t.length() != 6) return null;
		for (char c : t.toCharArray()) if (Character.digit(c, 16) < 0) return null;
		return Integer.parseInt(t, 16);
	}

	/** Lowest allowed lightness (max of R, G, B, 0..255) for a typed world colour (hitbox outline, wisp sphere). */
	public static final int MIN_ACCENT_LIGHTNESS = 90;

	/** True for a world colour too dark to see (every channel under {@link #MIN_ACCENT_LIGHTNESS}). */
	public static boolean tooDark(int rgb) {
		return Math.max((rgb >> 16) & 0xFF, Math.max((rgb >> 8) & 0xFF, rgb & 0xFF)) < MIN_ACCENT_LIGHTNESS;
	}

	/**
	 * True when a typed accent would be hard to read as text: under {@link Contrast#TEXT} (4.5:1) on the
	 * lightest surface of any base theme, so it still reads after a theme switch (V33). Before, accents had
	 * only the {@link #tooDark} rule, which let pure blue (1.7:1) through. Only typing is checked: an accent
	 * saved by an older version keeps working.
	 */
	public static boolean hardToRead(int rgb) {
		for (Base b : Base.values()) if (Contrast.ratio(rgb, b.lightestSurface()) < Contrast.TEXT) return true;
		return false;
	}

	/**
	 * {@code rgb} lightened just enough to read as text on the current base theme (V33), for colours the
	 * player did not pick, such as Hypixel's dark red for Dungeons. Unchanged when it already reads.
	 */
	public static int readable(int rgb) {
		return Contrast.lift(rgb, base.lightestSurface(), Contrast.TEXT);
	}

	public static final int NAV_WIDTH = 118;
	public static final int HEADER_HEIGHT = 28;
	public static final int PAD = 10;
	public static final float RADIUS = 6f;
	public static final float CARD_RADIUS = 5f;

	private static final int[] LEGACY = {
			0xFF000000, 0xFF0000AA, 0xFF00AA00, 0xFF00AAAA, 0xFFAA0000, 0xFFAA00AA, 0xFFFFAA00, 0xFFAAAAAA,
			0xFF555555, 0xFF5555FF, 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55, 0xFFFFFFFF};

	/** The colour of a chat colour code such as "§b", for drawing bars in a material's colour. */
	public static int legacy(String code) {
		if (code == null || code.length() < 2) return TEXT;
		int i = "0123456789abcdef".indexOf(Character.toLowerCase(code.charAt(code.length() - 1)));
		return i < 0 ? TEXT : LEGACY[i];
	}

	/** A colour with a new alpha (0..255). */
	public static int alpha(int argb, int alpha) {
		return (alpha << 24) | (argb & 0x00FFFFFF);
	}
}
