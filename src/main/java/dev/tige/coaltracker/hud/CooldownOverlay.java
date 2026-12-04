package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;

/**
 * Pickaxe ability cooldown on the drill's hotbar slot (2.22.0, idea G8, drill only by Tige's
 * choice). A grey sweep shrinks as the cooldown runs, like vanilla item cooldowns, with the
 * seconds left. Read-only: the slot is found from the player's own right-click (the chat line
 * Hypixel sends for it) and the item's SkyBlock id; nothing is sent or pressed.
 *
 * <p>The slot and text are worked out on the game tick; the frame only paints them.
 */
public final class CooldownOverlay {
	private CooldownOverlay() {}

	private static final int CHECK_EVERY_TICKS = 5;
	private static int countdown = 0;
	/** Hotbar slot (0 to 8) holding the drill, or -1 when not known or not in the hotbar. */
	private static volatile int slot = -1;
	/** Share of the cooldown still to run (see MiningUtils.cooldownFraction). */
	private static volatile double fraction = 0;
	/** Seconds left as drawn on the slot, "" when nothing to show. */
	private static volatile String label = "";
	private static int heldSlot = -1;
	private static volatile boolean heldPending = false;

	/** True where the cooldown display shows: the tracked mining areas, or anywhere on SkyBlock if switched on. */
	public static boolean inScope() {
		if (!Mod.cfg.enabled) return false;
		if (Mod.miningNowForDraw()) return true;
		return Mod.cfg.cooldownEverywhere && Mod.LOCATION.onSkyblock();
	}

	/** Hypixel just answered a drill right-click (chat thread): note the held slot on the next tick. */
	public static void onDrillHeld() {
		heldPending = true;
	}

	/** Called every client tick. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) return;
		Inventory inv = mc.player.getInventory();
		if (heldPending) {
			heldPending = false;
			int s = inv.getSelectedSlot();
			String id = InventoryScanner.skyblockId(inv.getItem(s));
			if (s >= 0 && s < 9 && !id.isEmpty()) {
				heldSlot = s;
				if (!id.equals(Mod.cfg.cooldownItemId)) {
					Mod.cfg.cooldownItemId = id;
					Mod.cfg.save();
				}
			}
		}
		if (--countdown > 0) return;
		countdown = CHECK_EVERY_TICKS;
		String id = Mod.cfg.cooldownItemId;
		int found = -1;
		if (!id.isEmpty()) {
			if (heldSlot >= 0 && id.equals(InventoryScanner.skyblockId(inv.getItem(heldSlot)))) found = heldSlot;
			for (int s = 0; s < 9 && found < 0; s++) if (id.equals(InventoryScanner.skyblockId(inv.getItem(s)))) found = s;
		}
		long now = System.currentTimeMillis();
		double f = Mod.UTILS.cooldownFraction(now);
		long left = Mod.UTILS.abilitySecondsLeft(now);
		slot = found;
		fraction = f;
		label = f == 0 || left <= 0 ? "" : (Mod.UTILS.readyAtEstimated() ? "~" : "") + left;
	}

	/** Paints the sweep over the drill's slot. Hotbar layout as vanilla: centred, 20 px per slot. */
	public static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !Mod.cfg.cooldownHotbar) return;
		int s = slot;
		double f = fraction;
		if (s < 0 || f == 0 || !inScope()) return;
		int x = g.guiWidth() / 2 - 90 + s * 20 + 2, y = g.guiHeight() - 16 - 3;
		if (f < 0) {
			g.fill(x, y, x + 16, y + 16, 0x7FFFFFFF); // on cooldown, length unknown: whole slot
		} else {
			int h = (int) Math.ceil(16 * f);
			g.fill(x, y + 16 - h, x + 16, y + 16, 0x7FFFFFFF);
		}
		String text = label;
		if (!text.isEmpty()) {
			g.pose().pushMatrix();
			g.pose().translate(x + 17 - mc.font.width(text) * 0.75f, y + 10);
			g.pose().scale(0.75f, 0.75f);
			g.text(mc.font, text, 0, 0, 0xFFFFFF55, true);
			g.pose().popMatrix();
		}
	}
}
