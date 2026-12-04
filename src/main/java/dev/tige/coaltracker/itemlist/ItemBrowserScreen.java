package dev.tige.coaltracker.itemlist;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The item list on its own, full size (3.21.0): opened with /skycompanion items or from the
 * dashboard's Item List page, for browsing without a menu open. The panel and recipe view are
 * the same ones shown beside menus ({@link ItemPanel}).
 */
public final class ItemBrowserScreen extends Screen {
	private final Screen parent;

	public ItemBrowserScreen(Screen parent) {
		super(Component.literal("Item List"));
		this.parent = parent;
	}

	int[] area() {
		int w = Math.min(width - 16, 26 * 18 + 8), h = Math.min(height - 28, 16 * 18 + 60);
		int x0 = (width - w) / 2, y0 = 22 + (height - 28 - h) / 2;
		return new int[]{x0, y0, x0 + w, y0 + h};
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		int[] a = area();
		Ui.text(g, "Item List", a[0] + 2, a[1] - 14, Theme.TEXT, Ui.Weight.BOLD);
		Ui.right(g, Ui.fit(ItemList.status() + (Mod.cfg.itemList ? "" : " · hidden beside menus"), Ui.Weight.REGULAR, Ui.Size.SMALL, a[2] - a[0] - 80),
				a[2] - 2, a[1] - 12, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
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
