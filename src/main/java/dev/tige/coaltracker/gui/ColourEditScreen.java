package dev.tige.coaltracker.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/**
 * Small form for typing a custom colour as hex (V1, 3.43.0), with a live preview dot.
 * Accepts "#FFB02E", "FFB02E", "0xFFB02E" or "#FB2". For the accent, colours under 4.5:1 on the
 * panels are refused because accent text would be hard to read (V33, {@link Theme#hardToRead}); for
 * world colours (hitbox outline, wisp sphere) only very dark ones ({@link Theme#tooDark}). Done saves
 * through the callback and goes back.
 */
public final class ColourEditScreen extends Screen {
	private final Screen parent;
	private final int start;
	private final IntConsumer onSave;
	/** True for the accent colour (text on the panels), false for a world colour. */
	private final boolean accent;
	private EditBox box;
	private String error = "";

	public ColourEditScreen(Screen parent, int rgb, IntConsumer onSave) {
		this(parent, rgb, onSave, false);
	}

	public ColourEditScreen(Screen parent, int rgb, IntConsumer onSave, boolean accent) {
		super(Component.literal(accent ? "Custom accent colour" : "Custom colour"));
		this.parent = parent;
		this.start = rgb;
		this.onSave = onSave;
		this.accent = accent;
	}

	@Override
	protected void init() {
		int cx = width / 2, y = height / 2 - 30;
		box = new EditBox(font, cx - 100, y, 176, 20, Component.literal("Hex colour"));
		box.setMaxLength(9);
		box.setValue(Theme.hex(start));
		box.setResponder(s -> error = "");
		addRenderableWidget(box);
		y += 34;
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> save()).bounds(cx - 100, y, 98, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(cx + 2, y, 98, 20).build());
		setInitialFocus(box);
	}

	private void save() {
		Integer v = Theme.parseHex(box.getValue());
		if (v == null) {
			error = "Type a hex colour, like #FFB02E.";
			return;
		}
		if (accent && Theme.hardToRead(v)) {
			error = "Hard to read on the panels (under 4.5:1). Pick a lighter colour.";
			return;
		}
		if (!accent && Theme.tooDark(v)) {
			error = "Too dark to see. Pick a brighter colour.";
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
		g.centeredText(font, getTitle(), cx, y - 26, 0xFFFFFFFF);
		g.text(font, "Hex colour, like #FFB02E", cx - 100, y - 11, 0xFFA0A0A0, false);
		Integer v = box == null ? null : Theme.parseHex(box.getValue());
		if (v != null) Paint.circle(g, cx + 90, y + 10, 9, 0xFF000000 | v);
		else Paint.circle(g, cx + 90, y + 10, 9, 0xFF303030);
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
