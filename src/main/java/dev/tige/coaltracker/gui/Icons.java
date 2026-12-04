package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.core.Mod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the small item icons beside sidebar pages, section titles and HUD card titles (V7,
 * 3.47.0) with the game's own item renderer. Stacks are made once per name and cached, and the
 * title-to-icon lookups are cached too, so a frame does no string work. Icons follow the theme
 * through the accent chip drawn behind them; the item itself keeps its game colours.
 */
public final class Icons {
	private Icons() {}

	private static final Map<String, ItemStack> STACKS = new HashMap<>();
	/** Title -> item, one map per fallback item, so a lookup builds no string. */
	private static final Map<String, Map<String, String>> TITLES = new HashMap<>();

	/** The Icons switch in Settings > Look (on by default). */
	public static boolean on() {
		return Mod.cfg == null || Mod.cfg.icons;
	}

	/** The cached stack for {@code id}, or null while the game is still loading (item components not bound yet). */
	public static ItemStack stack(String id) {
		ItemStack st = STACKS.get(id);
		if (st == null) {
			var item = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(id)).filter(x -> x != Items.AIR).orElse(Items.PAPER);
			if (!item.builtInRegistryHolder().areComponentsBound()) return null;
			STACKS.put(id, st = new ItemStack(item));
		}
		return st;
	}

	/** The item id for a section title, worked out once per title. */
	public static String forTitle(String title, String fallback) {
		Map<String, String> m = TITLES.computeIfAbsent(fallback, k -> new HashMap<>());
		String id = m.get(title);
		if (id == null) {
			if (m.size() > 512) m.clear(); // titles with dates in them never repeat forever
			m.put(title, id = IconBook.title(title, fallback));
		}
		return id;
	}

	/** Draws the item {@code id} as a {@code size}-pixel square with its top-left at x, y. */
	public static void draw(GuiGraphicsExtractor g, String id, float x, float y, float size) {
		ItemStack st = stack(id);
		if (st == null) return;
		float s = size / 16f;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(s, s);
		g.item(st, 0, 0);
		g.pose().popMatrix();
	}

	/** The icon on a small rounded chip in the accent's soft colour, {@code box} pixels square. */
	public static void chip(GuiGraphicsExtractor g, String id, float x, float y, float box, int chipColor) {
		Paint.box(g, x, y, x + box, y + box, 3f, chipColor);
		float pad = box >= 12 ? 1.5f : 1f;
		draw(g, id, x + pad, y + pad, box - 2 * pad);
	}
}
