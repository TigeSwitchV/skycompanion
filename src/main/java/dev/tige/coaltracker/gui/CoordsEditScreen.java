package dev.tige.coaltracker.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Small form for typing a waypoint's name and X, Y, Z (3.4.0). Opened from the Routes page;
 * Done saves through the callback and goes back to the dashboard.
 */
public final class CoordsEditScreen extends Screen {
	/** Receives the typed values when Done is pressed. Name is null when the form has no name box. */
	public interface Save { void save(String name, int x, int y, int z); }

	private final Screen parent;
	private final String heading, startName;
	private final int[] start;
	private final Save onSave;
	private EditBox nameBox, xBox, yBox, zBox;
	private String error = "";

	public CoordsEditScreen(Screen parent, String heading, String name, int[] xyz, Save onSave) {
		super(Component.literal(heading));
		this.parent = parent;
		this.heading = heading;
		this.startName = name;
		this.start = xyz == null ? null : xyz.clone();
		this.onSave = onSave;
	}

	@Override
	protected void init() {
		int cx = width / 2, y = height / 2 - 50;
		if (startName != null) {
			nameBox = new EditBox(font, cx - 100, y, 200, 20, Component.literal("Name"));
			nameBox.setMaxLength(40);
			nameBox.setValue(startName);
			addRenderableWidget(nameBox);
		}
		y += 34;
		if (start != null) {
			xBox = number(cx - 100, y, start[0], "X");
			yBox = number(cx - 32, y, start[1], "Y");
			zBox = number(cx + 36, y, start[2], "Z");
		}
		y += 34;
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> save()).bounds(cx - 100, y, 98, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(cx + 2, y, 98, 20).build());
		setInitialFocus(startName != null ? nameBox : xBox);
	}

	private EditBox number(int x, int y, int value, String label) {
		EditBox box = new EditBox(font, x, y, 64, 20, Component.literal(label));
		box.setMaxLength(9);
		box.setValue(String.valueOf(value));
		box.setResponder(s -> error = "");
		return addRenderableWidget(box);
	}

	private void save() {
		Integer x = start == null ? 0 : parse(xBox), y = start == null ? 0 : parse(yBox), z = start == null ? 0 : parse(zBox);
		if (x == null || y == null || z == null) {
			error = "X, Y and Z must be whole numbers.";
			return;
		}
		String name = nameBox == null ? null : nameBox.getValue().trim();
		if (name != null && name.isEmpty()) {
			error = "The name can't be empty.";
			return;
		}
		onSave.save(name, x, y, z);
		onClose();
	}

	private static Integer parse(EditBox box) {
		try {
			return Integer.parseInt(box.getValue().trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		int cx = width / 2, y = height / 2 - 50;
		g.centeredText(font, heading, cx, y - 22, 0xFFFFFFFF);
		if (startName != null) g.text(font, "Name", cx - 100, y - 10, 0xFFA0A0A0, false);
		if (start != null) {
			g.text(font, "X", cx - 100, y + 24, 0xFFA0A0A0, false);
			g.text(font, "Y", cx - 32, y + 24, 0xFFA0A0A0, false);
			g.text(font, "Z", cx + 36, y + 24, 0xFFA0A0A0, false);
		}
		if (!error.isEmpty()) g.centeredText(font, error, cx, y + 96, 0xFFFF6060);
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
