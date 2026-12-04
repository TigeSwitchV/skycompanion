package dev.tige.coaltracker.hud;

/** Where one HUD element sits, how big it is and whether it is shown. Saved in the config file. */
public class HudPlacement {
	public int x;
	public int y;
	public float scale = 1f;
	public boolean visible;

	public HudPlacement() {}

	public HudPlacement(int x, int y, float scale, boolean visible) {
		this.x = x;
		this.y = y;
		this.scale = scale;
		this.visible = visible;
	}
}
