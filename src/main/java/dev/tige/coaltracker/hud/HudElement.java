package dev.tige.coaltracker.hud;

import java.util.List;
import java.util.function.Supplier;

/**
 * One movable block of HUD text. An element only says what its lines are; where it sits and
 * how it is drawn is the {@link HudManager}'s job, and the numbers come from the shared tracker.
 */
public final class HudElement {
	public final String id;
	public final String title;
	public final int defaultX, defaultY;
	public final boolean defaultVisible;
	private final Supplier<List<String>> text;

	public HudElement(String id, String title, int defaultX, int defaultY, boolean defaultVisible, Supplier<List<String>> text) {
		this.id = id;
		this.title = title;
		this.defaultX = defaultX;
		this.defaultY = defaultY;
		this.defaultVisible = defaultVisible;
		this.text = text;
	}

	public List<String> lines() {
		return text.get();
	}
}
