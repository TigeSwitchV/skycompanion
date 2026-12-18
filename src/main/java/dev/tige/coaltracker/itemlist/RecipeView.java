package dev.tige.coaltracker.itemlist;

import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Recipes and uses of one item, drawn as a card over the current menu (3.21.0). Clicking an
 * ingredient opens its own recipes (right-click: its uses), Backspace or Esc goes back. It only
 * shows the repo's data; it never crafts, buys or opens anything in game.
 */
final class RecipeView {
	private static final int W = 236, H = 178;

	private final ItemRepo repo;
	private final String id;
	private final RecipeView parent;
	private boolean usages;
	private int index, scroll;

	private record SlotRef(int x, int y, String id) {}

	private final List<SlotRef> slots = new ArrayList<>();
	private int cx, cy, listTop, listBottom, listRows;

	RecipeView(ItemRepo repo, String id, boolean usages, RecipeView parent) {
		this.repo = repo;
		this.id = id;
		this.parent = parent;
		this.usages = usages;
		if (list().isEmpty()) this.usages = !usages;
	}

	private List<Recipe> list() {
		return usages ? repo.usagesOf(id) : repo.recipesFor(id);
	}

	RecipeView back() {
		return parent;
	}

	private int[] card(int sw, int sh) {
		int w = Math.min(W, sw - 8), h = Math.min(H, sh - 8);
		int x = (sw - w) / 2, y = (sh - h) / 2;
		return new int[]{x, y, x + w, y + h};
	}

	// ---- drawing -----------------------------------------------------------------------------------

	void draw(GuiGraphicsExtractor g, int sw, int sh, int mx, int my) {
		slots.clear();
		listRows = 0;
		Font font = Minecraft.getInstance().font;
		g.fill(0, 0, sw, sh, 0x90000000);
		int[] c = card(sw, sh);
		cx = c[0];
		cy = c[1];
		Paint.shadow(g, c[0], c[1], c[2], c[3], 6, 8, Theme.SHADOW);
		Paint.panel(g, c[0], c[1], c[2], c[3], 6, Theme.WINDOW, Theme.BORDER);

		// Header: the item, its name, back/close.
		RepoItem it = repo.get(id);
		slot(g, c[0] + 7, c[1] + 7, id, null, mx, my);
		String name = it != null ? it.name() : id;
		g.text(font, trim(font, name, c[2] - c[0] - 60), c[0] + 30, c[1] + 8, 0xFFFFFFFF, true);
		String sub = it == null ? "" : (it.rarity().isEmpty() ? "" : ItemPanel.title(it.rarity()) + " ") + (it.type().isEmpty() ? "" : ItemPanel.title(it.type()));
		if (!sub.isEmpty()) Ui.text(g, sub, c[0] + 30, c[1] + 18, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
		ItemPanel.button(g, c[2] - 20, c[1] + 6, c[2] - 6, c[1] + 20, parent != null ? "<" : "x", mx, my, true);

		// Tabs and recipe pager.
		int ty = c[1] + 28;
		int made = repo.recipesFor(id).size(), used = repo.usagesOf(id).size();
		tab(g, c[0] + 7, ty, c[0] + 75, "Recipes " + made, !usages, made > 0, mx, my);
		tab(g, c[0] + 79, ty, c[0] + 140, "Uses " + used, usages, used > 0, mx, my);
		List<Recipe> list = list();
		index = Math.max(0, Math.min(index, list.size() - 1));
		if (list.size() > 1) {
			ItemPanel.button(g, c[2] - 64, ty, c[2] - 50, ty + 14, "<", mx, my, index > 0);
			Ui.centered(g, (index + 1) + "/" + list.size(), c[2] - 35, ty + 3, Theme.TEXT, Ui.Weight.SEMIBOLD);
			ItemPanel.button(g, c[2] - 20, ty, c[2] - 6, ty + 14, ">", mx, my, index < list.size() - 1);
		}
		g.fill(c[0] + 6, ty + 18, c[2] - 6, ty + 19, Theme.LINE);

		int by = ty + 24;
		if (list.isEmpty()) {
			Ui.text(g, "No recipe or use known for this item.", c[0] + 10, by + 4, Theme.MUTED, Ui.Weight.REGULAR);
		} else {
			Recipe r = list.get(index);
			body(g, font, r, c, by, mx, my);
		}
		if (it != null && !it.craftText().isEmpty() && !usages) {
			Ui.text(g, Ui.fit(TextUtil.strip(it.craftText()), Ui.Weight.REGULAR, Ui.Size.SMALL, c[2] - c[0] - 16), c[0] + 8, c[3] - 12, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
		}

		String hover = hoveredId(mx, my);
		RepoItem h = repo.get(hover);
		if (h != null) ItemPanel.tooltip(g, repo, h, mx, my, true);
		else if (hover != null) ItemPanel.drawTooltip(g, List.of(Component.literal(hover.equals(Recipe.Ingredient.COINS) ? "§6Coins" : "§7" + hover)), mx, my);
	}

	private void body(GuiGraphicsExtractor g, Font font, Recipe r, int[] c, int by, int mx, int my) {
		String heading = r.label();
		int left = c[0] + 10;
		switch (r) {
			case Recipe.Crafting cr -> {
				Ui.text(g, heading, left, by, Theme.ACCENT, Ui.Weight.SEMIBOLD);
				int gx = left + 22, gy = by + 14;
				for (int i = 0; i < 9; i++) {
					Recipe.Ingredient in = cr.grid().get(i);
					int x = gx + (i % 3) * 18, y = gy + (i / 3) * 18;
					if (in == null) emptySlot(g, x, y);
					else slot(g, x, y, in.id(), amount(in), mx, my);
				}
				arrow(g, gx + 60, gy + 26, gx + 86);
				slot(g, gx + 94, gy + 18, cr.output(), cr.count() > 1 ? String.valueOf(cr.count()) : null, mx, my);
			}
			case Recipe.Forge f -> {
				Ui.text(g, heading, left, by, Theme.ACCENT, Ui.Weight.SEMIBOLD);
				int y = by + 32;
				int x = left + 4;
				for (int i = 0; i < f.items().size() && i < 6; i++) {
					Recipe.Ingredient in = f.items().get(i);
					slot(g, x, y, in.id(), amount(in), mx, my);
					x += 20;
				}
				arrow(g, x + 4, y + 8, x + 28);
				slot(g, x + 34, y, f.output(), f.count() > 1 ? String.valueOf(f.count()) : null, mx, my);
				if (f.items().size() > 6) Ui.text(g, "+" + (f.items().size() - 6) + " more", left, y + 22, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
			}
			case Recipe.Shop s -> {
				RepoItem npc = repo.get(s.npc());
				String who = npc == null ? s.npc() : npc.plain().replaceAll("\\s*\\((Rift )?NPC\\)$", "");
				Ui.text(g, Ui.fit("Sold by " + who, Ui.Weight.SEMIBOLD, c[2] - c[0] - 20), left, by, Theme.ACCENT, Ui.Weight.SEMIBOLD);
				if (npc != null && !npc.where().isEmpty()) Ui.text(g, npc.where(), left, by + 11, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
				int y = by + 32, x = left + 4;
				for (int i = 0; i < s.cost().size() && i < 6; i++) {
					Recipe.Ingredient in = s.cost().get(i);
					slot(g, x, y, in.id(), amount(in), mx, my);
					x += 20;
				}
				arrow(g, x + 4, y + 8, x + 28);
				slot(g, x + 34, y, s.result().id(), amount(s.result()), mx, my);
				String coins = coinsText(s.cost());
				if (!coins.isEmpty()) Ui.text(g, coins, left, y + 24, Theme.ACCENT, Ui.Weight.REGULAR, Ui.Size.SMALL);
			}
			case Recipe.Trade t -> {
				Ui.text(g, heading, left, by, Theme.ACCENT, Ui.Weight.SEMIBOLD);
				int y = by + 32, x = left + 4;
				slot(g, x, y, t.cost().id(), amount(t.cost()), mx, my);
				arrow(g, x + 24, y + 8, x + 48);
				slot(g, x + 54, y, t.result().id(), amount(t.result()), mx, my);
			}
			case Recipe.Kat k -> {
				Ui.text(g, heading, left, by, Theme.ACCENT, Ui.Weight.SEMIBOLD);
				int y = by + 20, x = left + 4;
				slot(g, x, y, k.input(), null, mx, my);
				int ix = x + 24;
				for (int i = 0; i < k.items().size() && i < 4; i++) {
					slot(g, ix, y, k.items().get(i).id(), amount(k.items().get(i)), mx, my);
					ix += 20;
				}
				arrow(g, ix + 4, y + 8, ix + 28);
				slot(g, ix + 34, y, k.output(), null, mx, my);
				Ui.text(g, "Costs " + TextUtil.fmt(k.coins()) + " coins", left, y + 26, Theme.ACCENT, Ui.Weight.REGULAR, Ui.Size.SMALL);
			}
			case Recipe.Drops d -> {
				String head = d.mobName() + (d.level() > 0 ? " (Lvl " + d.level() + ")" : "");
				Ui.text(g, Ui.fit(head, Ui.Weight.SEMIBOLD, c[2] - c[0] - 20), left, by, Theme.ACCENT, Ui.Weight.SEMIBOLD);
				RepoItem mob = repo.get(d.mob());
				String info = (d.coins() > 0 ? d.coins() + " coins" : "") + (d.combatXp() > 0 ? (d.coins() > 0 ? " · " : "") + d.combatXp() + " Combat XP" : "")
						+ (mob != null && !mob.where().isEmpty() ? (d.coins() > 0 || d.combatXp() > 0 ? " · " : "") + mob.where() : "");
				if (!info.isEmpty()) Ui.text(g, Ui.fit(info, Ui.Weight.REGULAR, Ui.Size.SMALL, c[2] - c[0] - 20), left, by + 11, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
				listTop = by + 22;
				listBottom = c[3] - 6;
				listRows = Math.max(1, (listBottom - listTop) / 18);
				scroll = Math.max(0, Math.min(scroll, Math.max(0, d.drops().size() - listRows)));
				for (int i = 0; i < listRows && scroll + i < d.drops().size(); i++) {
					Recipe.Drop dr = d.drops().get(scroll + i);
					int y = listTop + i * 18;
					if (dr.item().id().equals(id) && !usages) g.fill(c[0] + 6, y - 1, c[2] - 6, y + 17, Theme.ACCENT_SOFT);
					slot(g, left, y, dr.item().id(), amount(dr.item()), mx, my);
					RepoItem di = repo.get(dr.item().id());
					String nm = di != null ? di.name() : dr.item().id();
					int chanceW = Ui.width(dr.chance(), Ui.Weight.SEMIBOLD);
					g.text(font, trim(font, nm, c[2] - c[0] - 50 - chanceW), left + 22, y + 4, 0xFFFFFFFF, true);
					Ui.right(g, dr.chance(), c[2] - 10, y + 4, Theme.TEXT, Ui.Weight.SEMIBOLD);
				}
				if (d.drops().size() > listRows) {
					String more = (scroll + 1) + "–" + Math.min(d.drops().size(), scroll + listRows) + " of " + d.drops().size() + " · scroll";
					Ui.right(g, more, c[2] - 10, by + 11, Theme.DIM, Ui.Weight.REGULAR, Ui.Size.SMALL);
				}
			}
		}
	}

	private static String coinsText(List<Recipe.Ingredient> cost) {
		for (Recipe.Ingredient i : cost) if (i.coins()) return TextUtil.fmt(i.amount()) + " coins";
		return "";
	}

	private static String amount(Recipe.Ingredient in) {
		if (in.amount() == 1 && !in.coins()) return null;
		if (in.amount() >= 10_000) return TextUtil.fmt(in.amount()).replace(".0k", "k");
		return in.amountText();
	}

	private static String trim(Font font, String s, int w) {
		if (font.width(s) <= w) return s;
		String t = s;
		while (t.length() > 1 && font.width(t + "…") > w) t = t.substring(0, t.length() - 1);
		return t + "…";
	}

	private void tab(GuiGraphicsExtractor g, int x0, int y, int x1, String label, boolean active, boolean enabled, int mx, int my) {
		boolean over = enabled && mx >= x0 && mx < x1 && my >= y && my < y + 14;
		Paint.panel(g, x0, y, x1, y + 14, 4f, active ? Theme.alpha(Theme.ACCENT, 0x40) : over ? Theme.PANEL_HOVER : Theme.PANEL, active ? Theme.ACCENT : Theme.BORDER);
		Ui.centered(g, label, (x0 + x1) / 2f, y + 3, !enabled ? Theme.DIM : active ? Theme.ACCENT_ON_SOFT : Theme.TEXT, Ui.Weight.SEMIBOLD);
	}

	private static void emptySlot(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x, y, x + 18, y + 18, 0xFF2A2E38);
		g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF15171C);
	}

	private void slot(GuiGraphicsExtractor g, int x, int y, String itemId, String amount, int mx, int my) {
		boolean over = mx >= x && mx < x + 18 && my >= y && my < y + 18;
		g.fill(x, y, x + 18, y + 18, over ? 0xFF5A5F6B : 0xFF2A2E38);
		g.fill(x + 1, y + 1, x + 17, y + 17, over ? 0xFF2B2F38 : 0xFF15171C);
		ItemStack st = ItemStacks.of(repo, itemId);
		g.item(st, x + 1, y + 1);
		if (amount != null) g.itemDecorations(Minecraft.getInstance().font, st, x + 1, y + 1, amount);
		slots.add(new SlotRef(x, y, itemId));
	}

	private static void arrow(GuiGraphicsExtractor g, int x0, int y, int x1) {
		Paint.line(g, x0, y, x1, y, 2f, Theme.MUTED);
		Paint.line(g, x1 - 5, y - 4, x1, y, 2f, Theme.MUTED);
		Paint.line(g, x1 - 5, y + 4, x1, y, 2f, Theme.MUTED);
	}

	// ---- input -------------------------------------------------------------------------------------

	String hoveredId(double mx, double my) {
		for (SlotRef s : slots) if (mx >= s.x && mx < s.x + 18 && my >= s.y && my < s.y + 18) return s.id;
		return null;
	}

	/** Handles a click and returns the view to show next (null closes it). */
	RecipeView click(double mx, double my, int button, int sw, int sh) {
		int[] c = card(sw, sh);
		if (mx < c[0] || mx >= c[2] || my < c[1] || my >= c[3]) return null;
		if (mx >= c[2] - 20 && mx < c[2] - 6 && my >= c[1] + 6 && my < c[1] + 20) return parent;
		int ty = c[1] + 28;
		if (my >= ty && my < ty + 14) {
			if (mx >= c[0] + 7 && mx < c[0] + 75 && !repo.recipesFor(id).isEmpty()) {
				usages = false;
				index = scroll = 0;
			} else if (mx >= c[0] + 79 && mx < c[0] + 140 && !repo.usagesOf(id).isEmpty()) {
				usages = true;
				index = scroll = 0;
			} else if (mx >= c[2] - 64 && mx < c[2] - 50) {
				index = Math.max(0, index - 1);
				scroll = 0;
			} else if (mx >= c[2] - 20 && mx < c[2] - 6) {
				index = Math.min(list().size() - 1, index + 1);
				scroll = 0;
			}
			return this;
		}
		String hit = hoveredId(mx, my);
		if (hit != null && !hit.equals(id) && !Recipe.Ingredient.COINS.equals(hit)
				&& (!repo.recipesFor(hit).isEmpty() || !repo.usagesOf(hit).isEmpty())) {
			return new RecipeView(repo, hit, button == 1, this);
		}
		if (hit != null && hit.equals(id) && button == 1) {
			usages = !usages;
			if (list().isEmpty()) usages = !usages;
			index = scroll = 0;
		}
		return this;
	}

	void scroll(double mx, double my, double v, int sw, int sh) {
		if (listRows > 0 && my >= listTop && my < listBottom) {
			scroll += v < 0 ? 1 : -1;
			if (scroll < 0) scroll = 0;
			return;
		}
		int n = list().size();
		if (v < 0) index = Math.min(n - 1, index + 1);
		else if (v > 0) index = Math.max(0, index - 1);
		scroll = 0;
	}
}
