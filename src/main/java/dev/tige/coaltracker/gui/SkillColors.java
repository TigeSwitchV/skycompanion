package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.data.Activity;

/**
 * Hypixel's skill colours (V25, 3.87.0, Tige's pick of 2026-12-06): each activity's chip, its slice in the
 * All-skills split, its name in the skill drop-down and its coins-per-hour line use the colour Hypixel gives
 * the matching skill, as a Minecraft chat colour code, so the mod matches the game. Slayer, Dungeons and
 * Diana are not Hypixel skills: Slayer takes Combat, Dungeons takes Dungeoneering, Diana takes the free
 * yellow. With a skill picked in the sidebar the whole dashboard accent becomes that skill's colour
 * (Tige's choice, SKC1); under All skills and on the HUD the player's own accent stays. Off
 * ({@code Config.skillColors}), the 3.86.0 colours and accent come back.
 *
 * <p>V33 (contrast test): where a skill colour is text or the dashboard accent it goes through
 * {@link #hypixelText}, which lightens a colour too dark to read (only Dungeons' dark red today, 1.9:1 on a
 * hovered row) just enough for 4.5:1. Chips, pie slices and graph lines keep Hypixel's exact colour.
 */
public final class SkillColors {
	private SkillColors() {}

	/** Minecraft chat colours (§6 gold, §b aqua, §2 dark green, §c red, §4 dark red, §e yellow). */
	public static final int GOLD = 0xFFFFAA00, AQUA = 0xFF55FFFF, DARK_GREEN = 0xFF00AA00,
			RED = 0xFFFF5555, DARK_RED = 0xFFAA0000, YELLOW = 0xFFFFFF55;

	/** Hypixel's colour for an activity. */
	public static int hypixel(Activity a) {
		return a.hypixelColor;
	}

	private static Theme.Base textFor;
	private static final int[] TEXT = new int[Activity.values().length];

	/**
	 * Hypixel's colour for an activity, lightened just enough to read as text on the current base theme
	 * (V33). Worked out once per base theme, so the per-frame accent check stays one array read.
	 */
	public static int hypixelText(Activity a) {
		if (textFor != Theme.base()) {
			for (Activity x : Activity.values()) TEXT[x.ordinal()] = Theme.readable(x.hypixelColor);
			textFor = Theme.base();
		}
		return TEXT[a.ordinal()];
	}

	/** The colours before 3.87.0: mining in the accent colour, the others from the theme. */
	public static int classic(Activity a, int accent) {
		return switch (a) {
			case MINING -> accent;
			case FISHING -> Theme.BLUE;
			case FORAGING -> Theme.GOOD;
			case SLAYER -> Theme.BAD;
			case DUNGEONS -> 0xFFB98CFF;
			case DIANA -> Theme.WARN;
		};
	}

	/**
	 * The dashboard accent as RGB: the sidebar skill's colour (made readable, V33) when on and a skill is picked,
	 * else the player's accent.
	 */
	public static int dashboardAccent(boolean hypixel, Activity sidebarSkill, int ownAccentRgb) {
		if (!hypixel || sidebarSkill == null) return ownAccentRgb & 0xFFFFFF;
		return hypixelText(sidebarSkill) & 0xFFFFFF;
	}

	/** The colour of an activity; null (All skills or not a skill) is the accent. For fills: chips, slices, lines. */
	public static int of(Activity a, boolean hypixel, int accent) {
		if (a == null) return accent;
		return hypixel ? hypixel(a) : classic(a, accent);
	}

	/** The colour of an activity's name or label text (V33): like {@link #of}, but always readable. */
	public static int textOf(Activity a, boolean hypixel, int accent) {
		if (a == null) return accent;
		return hypixel ? hypixelText(a) : classic(a, accent);
	}
}
