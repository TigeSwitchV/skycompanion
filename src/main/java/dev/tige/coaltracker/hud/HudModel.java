package dev.tige.coaltracker.hud;

/**
 * Ready-to-draw HUD content: the text lines and their size in GUI pixels, and in the card style
 * (3.0.0) the card to draw instead. Immutable.
 */
public record HudModel(String[] lines, int width, int height, CardModel card) {
	public static final HudModel EMPTY = new HudModel(new String[0], 0, 0, null);

	public HudModel(String[] lines, int width, int height) {
		this(lines, width, height, null);
	}
}
