package dev.tige.coaltracker.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/**
 * Small form for typing one whole number (3.30.0: the Accessories page's Magical Power target and typed MP).
 * Accepts "1500", "1,500" or "1.5k". 0 clears. Done saves through the callback and goes back to the dashboard.
 */
public final class NumberEditScreen extends Screen {
	private final Screen parent;
	private final String heading, label;
	private final int start;
	private final IntConsumer onSave;
	private EditBox box;
	private String error = "";

	public NumberEditScreen(Screen parent, String heading, String label, int value, IntConsumer onSave) {
		super(Component.literal(heading));
		this.parent = parent;
		this.heading = heading;
		this.label = label;
		this.start = value;
		this.onSave = onSave;
	}

	@Override
	protected void init() {
		int cx = width / 2, y = height / 2 - 30;
		box = new EditBox(font, cx - 100, y, 200, 20, Component.literal(label));
		box.setMaxLength(12);
		box.setValue(start > 0 ? String.valueOf(start) : "");
		box.setResponder(s -> error = "");
		addRenderableWidget(box);
		y += 34;
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> save()).bounds(cx - 100, y, 98, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(cx + 2, y, 98, 20).build());
		setInitialFocus(box);
	}

	/** "1500", "1,500", "1.5k" -> 1500; blank -> 0; anything else -> null. */
	public static Integer parse(String s) {
		String t = s.trim().replace(",", "").replace("_", "").toLowerCase(java.util.Locale.ROOT);
		if (t.isEmpty()) return 0;
		double mult = 1;
		if (t.endsWith("k")) {
			mult = 1000;
			t = t.substring(0, t.length() - 1);
		} else if (t.endsWith("m")) { // 3.72.0: Jacobus slot prices like 10m
			mult = 1_000_000;
			t = t.substring(0, t.length() - 1);
		}
		try {
			double v = Double.parseDouble(t) * mult;
			if (v < 0 || v > 1_000_000_000) return null;
			return (int) Math.round(v);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void save() {
		Integer v = parse(box.getValue());
		if (v == null) {
			error = "Type a whole number, like 1500.";
			return;
		}
		onSave.accept(v);
		onClose();
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent key) {
		if (key.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
			save();
			return true;
		}
		return super.keyPressed(key);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		int cx = width / 2, y = height / 2 - 30;
		g.centeredText(font, heading, cx, y - 26, 0xFFFFFFFF);
		g.text(font, label + " (blank or 0 clears it)", cx - 100, y - 11, 0xFFA0A0A0, false);
		if (!error.isEmpty()) g.centeredText(font, error, cx, y + 62, 0xFFFF6060);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
