package dev.tige.coaltracker.menus;

import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.gui.Ui.Weight;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The look shared by the SkyCompanion title, pause and options screens (3.92.0): the game's own
 * buttons (and those other mods add) stay where they are in the screen's widget list and keep
 * working exactly as before; this only draws them as rounded dark buttons in the theme's colours.
 * Small icon buttons, plain text buttons and anything that is not a button draw as usual.
 */
public final class MenuSkin {
	private MenuSkin() {}

	public enum Style { NORMAL, PRIMARY, DANGER, NAV, NAV_ACCENT }

	public static final int BUTTON_H = 20;
	static final float RADIUS = 4f;

	/** Button text, cached by message object so a frame builds no strings. */
	private static final Map<Component, String> TEXT = new IdentityHashMap<>();
	private static java.lang.reflect.Field sliderValue;
	private static boolean sliderLookedUp;

	/** The translation key of a widget's message ("menu.options"), or null for literal text. */
	public static String key(AbstractWidget w) {
		return w.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : null;
	}

	/** True for widgets drawn in the SkyCompanion style: text buttons and sliders. */
	public static boolean styled(AbstractWidget w) {
		if (w instanceof PlainTextButton || w instanceof SpriteIconButton) return false;
		if (w.getWidth() <= 24) return false; // icon buttons (friends, language, accessibility...)
		return w instanceof AbstractButton || w instanceof AbstractSliderButton;
	}

	/** True for small icon buttons that keep their own look and go in the icon row. */
	public static boolean icon(AbstractWidget w) {
		return !(w instanceof StringWidget) && !(w instanceof PlainTextButton) && w.getWidth() <= 24 && w.getHeight() <= 24;
	}

	static String text(Component c) {
		String s = TEXT.get(c);
		if (s == null) {
			if (TEXT.size() > 256) TEXT.clear();
			s = c.getString();
			TEXT.put(c, s);
		}
		return s;
	}

	/**
	 * Draws every visible widget of a screen: styled ones our way, the rest as the game draws them.
	 * {@code styles} picks a style per widget (missing = NORMAL); {@code hidden} widgets are skipped.
	 */
	public static void widgets(GuiGraphicsExtractor g, List<? extends GuiEventListener> children, Map<AbstractWidget, Style> styles,
			int mx, int my, float a) {
		for (GuiEventListener l : children) {
			if (!(l instanceof AbstractWidget w) || !w.visible) continue;
			if (styled(w)) draw(g, w, styles.getOrDefault(w, Style.NORMAL), mx, my);
			else if (w instanceof PlainTextButton) plainText(g, w, mx, my);
			else w.extractRenderState(g, mx, my, a);
		}
	}

	static void draw(GuiGraphicsExtractor g, AbstractWidget w, Style style, int mx, int my) {
		boolean on = w.active;
		boolean hover = on && (w.isFocused() || mx >= w.getX() && my >= w.getY() && mx < w.getRight() && my < w.getBottom());
		float x0 = w.getX(), y0 = w.getY(), x1 = w.getRight(), y1 = w.getBottom();
		String label = Ui.fit(text(w.getMessage()), Weight.SEMIBOLD, Math.max(10, w.getWidth() - 8));
		int ty = Math.round(y0 + (w.getHeight() - 8) / 2f);
		if (style == Style.NAV || style == Style.NAV_ACCENT) {
			if (hover) Paint.box(g, x0, y0, x1, y1, RADIUS, Theme.PANEL_HOVER);
			int colour = !on ? Theme.DIM : style == Style.NAV_ACCENT ? Theme.ACCENT : Theme.TEXT;
			Ui.text(g, label, x0 + 8, ty, colour, Weight.SEMIBOLD);
			return;
		}
		if (style == Style.PRIMARY && on) {
			// Soft accent glow under the main button, stronger on hover, and a light top edge.
			Paint.shadow(g, x0, y0 + 1, x1, y1 + 1, RADIUS, hover ? 7 : 5, Theme.alpha(Theme.ACCENT, hover ? 0x70 : 0x40));
			Paint.box(g, x0, y0, x1, y1, RADIUS, hover ? lighter(Theme.ACCENT) : Theme.ACCENT);
			Paint.box(g, x0 + RADIUS, y0 + 0.5f, x1 - RADIUS, y0 + 1.5f, 0.5f, 0x40FFFFFF);
			Ui.centered(g, label, (x0 + x1) / 2f, ty, Theme.NAV | 0xFF000000, Weight.SEMIBOLD);
			return;
		}
		// Glass: a see-through dark fill, a faint light border and top edge; the accent shows on hover.
		if (hover) Paint.shadow(g, x0, y0, x1, y1, RADIUS, 5, Theme.alpha(Theme.ACCENT, 0x30));
		int fill = !on ? Theme.alpha(Theme.PANEL, 0x80) : hover ? Theme.alpha(Theme.PANEL_HOVER, 0xE0) : Theme.alpha(Theme.PANEL, 0xB8);
		Paint.panel(g, x0, y0, x1, y1, RADIUS, fill, hover ? Theme.alpha(Theme.ACCENT, 0xC0) : GLASS_EDGE);
		if (on) Paint.box(g, x0 + RADIUS, y0 + 1f, x1 - RADIUS, y0 + 2f, 0.5f, GLASS_TOP);
		if (w instanceof AbstractSliderButton s) {
			double v = sliderValue(s);
			if (v >= 0) {
				float fx = x0 + 1 + (float) ((x1 - x0 - 2) * v);
				Paint.box(g, x0 + 1, y0 + 1, Math.max(x0 + 1 + 2 * RADIUS, fx), y1 - 1, RADIUS - 1, Theme.ACCENT_SOFT);
				// The value as a thin accent line along the bottom edge, so it never crosses the label.
				Paint.box(g, x0 + 3, y1 - 3, Math.max(x0 + 5, fx), y1 - 1.5f, 0.75f, on ? Theme.ACCENT : Theme.DIM);
			}
		}
		int colour = !on ? Theme.DIM : style == Style.DANGER ? Theme.BAD : Theme.TEXT;
		Ui.centered(g, label, (x0 + x1) / 2f, ty, colour, Weight.SEMIBOLD);
	}

	/** Faint white edges of the glass buttons and cards. */
	static final int GLASS_EDGE = 0x24FFFFFF, GLASS_TOP = 0x10FFFFFF;

	/** Plain text links (the title screen's copyright line): small muted Inter, lighter on hover. */
	static void plainText(GuiGraphicsExtractor g, AbstractWidget w, int mx, int my) {
		boolean hover = mx >= w.getX() && my >= w.getY() && mx < w.getRight() && my < w.getBottom();
		String label = text(w.getMessage());
		float tw = Ui.width(label, Weight.REGULAR, Ui.Size.SMALL);
		float x = w.getRight() - tw - 1, y = w.getY() + (w.getHeight() - 6) / 2f;
		Ui.text(g, label, x, y, hover ? Theme.TEXT : Theme.MUTED, Weight.REGULAR, Ui.Size.SMALL);
		if (hover) Paint.box(g, x, y + 7.5f, x + tw, y + 8.25f, 0, Theme.alpha(Theme.TEXT, 0x90));
	}

	/** The colour a little lighter, for a hovered accent button. */
	static int lighter(int argb) {
		return (argb & 0xFF000000) | (mix(argb & 0xFFFFFF, 0xFFFFFF, 0.15) & 0xFFFFFF);
	}

	/** A slider's position (0 to 1), or -1 if it cannot be read. */
	static double sliderValue(AbstractSliderButton s) {
		if (!sliderLookedUp) {
			sliderLookedUp = true;
			try {
				sliderValue = AbstractSliderButton.class.getDeclaredField("value");
				sliderValue.setAccessible(true);
			} catch (ReflectiveOperationException | RuntimeException e) {
				sliderValue = null;
			}
		}
		if (sliderValue == null) return -1;
		try {
			return Math.max(0, Math.min(1, sliderValue.getDouble(s)));
		} catch (ReflectiveOperationException | RuntimeException e) {
			return -1;
		}
	}

	/** A card: dark rounded box with a thin border and a soft shadow. */
	public static void card(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1) {
		Paint.shadow(g, x0, y0 + 2, x1, y1 + 2, 6, 12, 0x60000000);
		Paint.panel(g, x0, y0, x1, y1, 6, Theme.alpha(Theme.PANEL, 0xC8), GLASS_EDGE);
		Paint.box(g, x0 + 6, y0 + 1f, x1 - 6, y0 + 2f, 0.5f, GLASS_TOP);
	}

	/** A card's small heading with the accent dot. */
	public static void heading(GuiGraphicsExtractor g, String text, float x, float y, int dot) {
		Paint.circle(g, x + 1.5f, y + 3f, 1.5f, dot);
		Ui.text(g, text, x + 6, y, Theme.MUTED, Weight.SEMIBOLD, Ui.Size.SMALL);
	}

	/** Mixes two RGB colours, t = 0 gives a and 1 gives b. */
	static int mix(int a, int b, double t) {
		t = Math.max(0, Math.min(1, t));
		int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
		int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
		int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return (r << 16) | (g << 8) | bl;
	}
}
