package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * V33: every text colour against everything it is drawn on, in every base theme with every accent preset.
 * Reading text needs 4.5:1, hints, disabled text and badge symbols 3:1 ({@link Contrast}). One failure lists
 * every pair that is too faint, so a colour change shows all it breaks at once.
 *
 * <p>Adding a colour to {@link Theme}: put its name in one of the lists below ({@link #KNOWN}), and if text is
 * drawn in it or on it, check it here. The test fails until you do.
 */
class ThemeContrastTest {
	/** Names for {@link Theme.Base#surfaces()}, in its order. */
	private static final String[] SURFACE_NAMES = {"window", "sidebar", "panel", "inner panel", "hovered row"};
	/** The HUD at its default 85 % opacity (HudCards.DEFAULT_OPACITY) over a mid-grey world (decision CT4). */
	private static final int HUD_ALPHA = Math.round(255 * 0.85f);
	private static final int GREY_WORLD = 0x808080;
	/** The dark mark drawn on the loadout status badges (DashboardWidgets.drawSlot). */
	private static final int BADGE_MARK = 0xFF111111;

	/** Every int field of Theme, sorted by what it is. A new one must be added here (and checked if it is text). */
	private static final Set<String> TEXT_COLOURS = Set.of("TEXT", "MUTED", "DIM", "GOOD", "BAD", "WARN", "BLUE", "ACCENT", "ACCENT_ON_SOFT", "DEFAULT_ACCENT");
	private static final Set<String> SURFACES = Set.of("WINDOW", "NAV", "PANEL", "PANEL_2", "PANEL_HOVER", "HUD_CARD", "ACCENT_SOFT");
	private static final Set<String> NOT_TEXT = Set.of("BACKDROP", "LINE", "BORDER", "TRACK", "KNOB", "SHADOW", "HUD_BORDER", "HUD_LINE");
	private static final Set<String> NOT_COLOURS = Set.of("NAV_WIDTH", "HEADER_HEIGHT", "PAD", "MIN_ACCENT_LIGHTNESS");
	private static final Set<String> KNOWN = union(TEXT_COLOURS, SURFACES, NOT_TEXT, NOT_COLOURS);

	@AfterEach
	void reset() {
		Theme.apply(Theme.Base.DARK, Theme.DEFAULT_ACCENT);
	}

	@Test
	void ratioMatchesTheWcagFormula() {
		assertEquals(21.0, Contrast.ratio(0xFFFFFF, 0x000000), 1e-9);
		assertEquals(1.0, Contrast.ratio(0x777777, 0x777777), 1e-9);
		assertEquals(Contrast.ratio(0xFFB02E, 0x171A21), Contrast.ratio(0x171A21, 0xFFB02E), 1e-12);
		// Known values: mid grey #767676 is the darkest grey that passes 4.5:1 on white.
		assertTrue(Contrast.ratio(0x767676, 0xFFFFFF) >= 4.5);
		assertTrue(Contrast.ratio(0x777777, 0xFFFFFF) < 4.5);
		assertEquals(0x808080, Contrast.over(0x80FFFFFF, 0x000000));
		assertEquals(0x123456, Contrast.over(0xFF123456, 0xFFFFFF));
	}

	@Test
	void liftOnlyLightensWhatIsTooDark() {
		assertEquals(0xFFFFB02E, Contrast.lift(0xFFB02E, 0x232835, Contrast.TEXT), "amber already reads");
		int red = Contrast.lift(0xAA0000, 0x232835, Contrast.TEXT);
		assertTrue(Contrast.ratio(red, 0x232835) >= Contrast.TEXT);
		assertTrue(((red >> 16) & 0xFF) > ((red >> 8) & 0xFF), "still reads as red");
		// Just enough: one step less would not pass.
		assertTrue(Contrast.ratio(red, 0x232835) < Contrast.TEXT + 0.2);
	}

	@Test
	void everyThemeColourIsSorted() {
		Set<String> unknown = new TreeSet<>();
		for (Field f : Theme.class.getDeclaredFields()) {
			int m = f.getModifiers();
			if (!Modifier.isStatic(m) || !Modifier.isPublic(m) || f.getType() != int.class) continue;
			if (!KNOWN.contains(f.getName())) unknown.add(f.getName());
		}
		assertTrue(unknown.isEmpty(), "New Theme colours " + unknown + ": add them to ThemeContrastTest (text colours get a contrast check)");
	}

	@Test
	void everyTextColourReadsInEveryThemeWithEveryAccent() {
		List<String> bad = new ArrayList<>();
		for (Theme.Base b : Theme.Base.values()) {
			for (int a = 0; a < Theme.ACCENT_PRESETS.length; a++) {
				Theme.apply(b, Theme.ACCENT_PRESETS[a]);
				String where = b.label + " + " + Theme.ACCENT_NAMES[a];
				int[] s = b.surfaces();
				for (int i = 0; i < s.length; i++) {
					String on = SURFACE_NAMES[i];
					check(bad, where, "TEXT", Theme.TEXT, on, s[i], Contrast.TEXT);
					check(bad, where, "MUTED", Theme.MUTED, on, s[i], Contrast.TEXT);
					check(bad, where, "GOOD", Theme.GOOD, on, s[i], Contrast.TEXT);
					check(bad, where, "BAD", Theme.BAD, on, s[i], Contrast.TEXT);
					check(bad, where, "WARN", Theme.WARN, on, s[i], Contrast.TEXT);
					check(bad, where, "BLUE", Theme.BLUE, on, s[i], Contrast.TEXT);
					check(bad, where, "ACCENT", Theme.ACCENT, on, s[i], Contrast.TEXT);
					check(bad, where, "DIM (hints, disabled)", Theme.DIM, on, s[i], Contrast.HINT);
				}
				// Accent text on an accent tint (selected drop-down row, selected tab, version pill: 0x30;
				// the item list's active tab: 0x40) uses ACCENT_ON_SOFT.
				for (int i = 0; i < s.length; i++) {
					check(bad, where, "ACCENT_ON_SOFT", Theme.ACCENT_ON_SOFT, "soft accent on " + SURFACE_NAMES[i], Contrast.over(Theme.ACCENT_SOFT, s[i]), Contrast.TEXT);
					check(bad, where, "ACCENT_ON_SOFT", Theme.ACCENT_ON_SOFT, "0x40 accent tint on " + SURFACE_NAMES[i], Contrast.over(Theme.alpha(Theme.ACCENT, 0x40), s[i]), Contrast.TEXT);
				}
				// Main buttons (MenuSkin PRIMARY): sidebar-dark text on an accent fill.
				check(bad, where, "button text (NAV)", Theme.NAV, "accent button", Theme.ACCENT, Contrast.TEXT);
			}
		}
		assertTrue(bad.isEmpty(), "Too faint to read:\n" + String.join("\n", bad));
	}

	@Test
	void kitViewerHeadingsReadOnTheBackdrop() {
		List<String> bad = new ArrayList<>();
		int veil = dev.tige.coaltracker.kit.KitScreen.VEIL_ALPHA;
		for (Theme.Base b : Theme.Base.values()) {
			Theme.apply(b, Theme.DEFAULT_ACCENT);
			int bg = Contrast.over(Theme.alpha(Theme.NAV, veil), 0xFFFFFF); // the picture's brightest spot
			check(bad, b.label, "TEXT", Theme.TEXT, "veiled backdrop", bg, Contrast.TEXT);
			check(bad, b.label, "MUTED (veiled)", Theme.veiled(Theme.MUTED, veil), "veiled backdrop", bg, Contrast.TEXT);
			// Item tooltips keep the game's sixteen colours, lightened where they have to be.
			for (char c : "0123456789abcdef".toCharArray())
				for (int i = 0; i < b.surfaces().length; i++)
					check(bad, b.label, "tooltip §" + c, Theme.readable(Theme.legacy("§" + c)), SURFACE_NAMES[i], b.surfaces()[i], Contrast.TEXT);
		}
		assertTrue(bad.isEmpty(), "Kit viewer text too faint:\n" + String.join("\n", bad));
	}

	@Test
	void hudTextReadsAtDefaultOpacityOverAGreyWorld() {
		List<String> bad = new ArrayList<>();
		for (Theme.Base b : Theme.Base.values()) {
			for (int a = 0; a < Theme.ACCENT_PRESETS.length; a++) {
				Theme.apply(b, Theme.ACCENT_PRESETS[a]);
				String where = b.label + " + " + Theme.ACCENT_NAMES[a];
				int card = Contrast.over(Theme.alpha(Theme.HUD_CARD, HUD_ALPHA), GREY_WORLD);
				String on = "HUD card over grey world";
				check(bad, where, "TEXT", Theme.TEXT, on, card, Contrast.TEXT);
				check(bad, where, "MUTED", Theme.MUTED, on, card, Contrast.TEXT);
				check(bad, where, "GOOD", Theme.GOOD, on, card, Contrast.TEXT);
				check(bad, where, "BAD", Theme.BAD, on, card, Contrast.TEXT);
				check(bad, where, "WARN", Theme.WARN, on, card, Contrast.TEXT);
				check(bad, where, "BLUE", Theme.BLUE, on, card, Contrast.TEXT);
				check(bad, where, "ACCENT", Theme.ACCENT, on, card, Contrast.TEXT);
			}
		}
		assertTrue(bad.isEmpty(), "Too faint to read on the HUD:\n" + String.join("\n", bad));
	}

	@Test
	void skillColoursReadAsTextAndAsTheDashboardAccent() {
		List<String> bad = new ArrayList<>();
		for (Theme.Base b : Theme.Base.values()) {
			Theme.apply(b, Theme.DEFAULT_ACCENT);
			int[] s = b.surfaces();
			for (Activity act : Activity.values()) {
				int hyp = SkillColors.textOf(act, true, Theme.ACCENT);
				int classic = SkillColors.textOf(act, false, Theme.ACCENT);
				assertEquals(hyp & 0xFFFFFF, SkillColors.dashboardAccent(true, act, 0x5B9DFF), act + " accent is its readable colour");
				for (int i = 0; i < s.length; i++) {
					check(bad, b.label, act.label + " (Hypixel colour)", hyp, SURFACE_NAMES[i], s[i], Contrast.TEXT);
					check(bad, b.label, act.label + " (classic colour)", classic, SURFACE_NAMES[i], s[i], Contrast.TEXT);
				}
				// The heading chip: the chip text (Theme.onTint) on the skill colour at 0x30, on every surface.
				int chipText = Theme.onTint(hyp, 0x30);
				for (int i = 0; i < s.length; i++)
					check(bad, b.label, act.label + " chip text", chipText, "its chip on " + SURFACE_NAMES[i], Contrast.over(Theme.alpha(hyp, 0x30), s[i]), Contrast.TEXT);
				// With the skill as the dashboard accent, its selected rows use ACCENT_ON_SOFT.
				Theme.useAccent(SkillColors.dashboardAccent(true, act, Theme.DEFAULT_ACCENT));
				for (int i = 0; i < s.length; i++)
					check(bad, b.label, act.label + " selected row", Theme.ACCENT_ON_SOFT, "its tint on " + SURFACE_NAMES[i], Contrast.over(Theme.ACCENT_SOFT, s[i]), Contrast.TEXT);
				Theme.useAccent(Theme.DEFAULT_ACCENT);
				// With the skill as accent, main buttons put sidebar-dark text on it.
				check(bad, b.label, "button text (NAV)", Theme.NAV, act.label + " accent button", hyp, Contrast.TEXT);
			}
		}
		assertTrue(bad.isEmpty(), "Skill colours too faint to read:\n" + String.join("\n", bad));
	}

	@Test
	void fillsKeepHypixelsExactColour() {
		// Only text is lightened: chips, pie slices and graph lines stay Hypixel's colour (decision CT2).
		for (Activity act : Activity.values()) assertEquals(act.hypixelColor, SkillColors.of(act, true, Theme.ACCENT));
		Theme.apply(Theme.Base.DARK, Theme.DEFAULT_ACCENT);
		assertNotEquals(Activity.DUNGEONS.hypixelColor, SkillColors.hypixelText(Activity.DUNGEONS), "Dungeons' dark red is lightened for text");
		assertEquals(Activity.MINING.hypixelColor, SkillColors.hypixelText(Activity.MINING), "gold already reads");
	}

	@Test
	void badgeMarksReadOnEveryStatusColour() {
		List<String> bad = new ArrayList<>();
		for (Theme.Base b : Theme.Base.values()) {
			Theme.apply(b, Theme.DEFAULT_ACCENT);
			for (int state = 0; state <= 4; state++) {
				int fill = DashboardWidgets.stateColor(state);
				check(bad, b.label, "badge mark", BADGE_MARK, "status " + state + " badge", fill, Contrast.HINT);
			}
		}
		assertTrue(bad.isEmpty(), "Badge marks too faint:\n" + String.join("\n", bad));
	}

	@Test
	void typedColoursKeepTheOldRule() {
		// Tige's answer (2026-12-17, CT3): typed colours are not refused for contrast, only near-black ones.
		assertFalse(Theme.tooDark(0x0000FF));
		assertTrue(Theme.tooDark(0x101010));
		for (int c : Theme.ACCENT_PRESETS) assertFalse(Theme.tooDark(c));
	}

	private static void check(List<String> bad, String where, String what, int fg, String on, int bg, double min) {
		double r = Contrast.ratio(fg, bg);
		if (r < min) bad.add(String.format(Locale.ROOT, "  %s: %s %s on %s %s is %.2f:1, needs %.1f:1",
				where, what, Theme.hex(fg), on, Theme.hex(bg), r, min));
	}

	@SafeVarargs
	private static Set<String> union(Set<String>... sets) {
		Set<String> all = new TreeSet<>();
		for (Set<String> s : sets) all.addAll(s);
		return all;
	}
}
