package dev.tige.coaltracker.minions;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.sacks.SackValue;
import dev.tige.coaltracker.sacks.Sacks;
import dev.tige.coaltracker.tracking.InventoryScanner;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.tige.coaltracker.gui.Paint;
import dev.tige.coaltracker.gui.Theme;
import dev.tige.coaltracker.gui.Ui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Minion snapshot (3.28.0, Tige's pick of idea E12 on 2026-11-28). Reads a minion menu while the
 * player has it open and remembers each minion in {@code minions.json}. Never opens a menu, clicks,
 * collects or sends anything; the entity click is only noted (never changed or cancelled) to know
 * which minion the menu belongs to.
 */
public final class Minions {
	private Minions() {}

	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;
	/** The menu belongs to the entity clicked this recently. */
	private static final long CLICK_MS = 5_000;

	public static final MinionBook BOOK = new MinionBook();
	private static volatile MinionCatalog catalog = MinionCatalog.EMPTY;
	private static Path file;
	private static Screen lastScreen;
	private static int ticksOpen;
	private static String openKey;
	private static BlockPos clickedAt;
	/** Panel for the open minion, built on the tick so drawing builds no strings. Null when there is nothing to draw. */
	private static volatile Panel panel;
	static final int PANEL_WIDTH = 170;

	record Panel(String title, String big, List<String[]> lines, String note) {}
	private static long clickedMs;

	public static MinionCatalog catalog() { return catalog; }

	public static void init(Path dataDir) {
		file = dataDir.resolve("minions.json");
		try (InputStream in = Minions.class.getResourceAsStream("/coaltracker/minion-catalog.json")) {
			if (in != null) catalog = MinionCatalog.load(in);
		} catch (Exception e) {
			Mod.LOG.warn("Could not read minion-catalog.json", e);
		}
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) BOOK.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable minions.json", e);
			}
		});
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> && MinionText.title(dev.tige.coaltracker.core.Menus.title(screen).trim()) != null)
				net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(g, panel));
		});
		// Only notes which entity was right-clicked; always passes so the game handles the click as usual.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (entity instanceof ArmorStand) {
				clickedAt = entity.blockPosition();
				clickedMs = System.currentTimeMillis();
			}
			return InteractionResult.PASS;
		});
	}

	// ---- prices -------------------------------------------------------------------------------------

	/** The normal sell price (tracked materials use their own setting; others Bazaar or NPC, whichever pays more). */
	public static double sell(String id) {
		SackValue.Price p = Sacks.price(id);
		return p == null ? 0 : p.each();
	}

	public static double npc(String id) { return Sacks.index().npc(id); }

	public static MinionMath.Rate estimate(MinionBook.Minion m) {
		return m.last == null ? null : MinionMath.estimate(m.last, catalog.get(m.type), Minions::sell, Minions::npc);
	}

	public static MinionMath.Rate measured(MinionBook.Minion m) {
		return MinionMath.measured(m, Minions::sell, Minions::npc);
	}

	/** The rate used for totals: measured when there is one, else the estimate. */
	public static MinionMath.Rate rate(MinionBook.Minion m) {
		MinionMath.Rate r = measured(m);
		return r != null ? r : estimate(m);
	}

	public static long capacity(MinionBook.Minion m) {
		return m.last == null ? 0 : MinionMath.capacity(m.last, catalog.get(m.type));
	}

	public static MinionMath.Now now(MinionBook.Minion m, long now) {
		return m.last == null ? null : MinionMath.now(m.last, m.readAt, capacity(m), rate(m), Minions::sell, now);
	}

	// ---- reading the open menu ------------------------------------------------------------------------

	/** Called every client tick. Works once a second at most, and only while a minion menu is open. */
	public static void tick(Minecraft mc, String profileId) {
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			openKey = null;
			panel = null;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen).trim();
		if (MinionText.title(title) == null) return;
		if (ticksOpen == LOAD_TICKS) Sacks.refreshIndexIfStale(System.currentTimeMillis());

		List<MinionText.Slot> slots = new ArrayList<>();
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) {
				slots.add(new MinionText.Slot(slot.index, "", null, 0, List.of(), false));
				continue;
			}
			String name = TextUtil.strip(stack.getHoverName().getString());
			List<String> lore = new ArrayList<>();
			ItemLore il = stack.get(DataComponents.LORE);
			if (il != null) for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			boolean pane = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().contains("glass_pane");
			slots.add(new MinionText.Slot(slot.index, name, InventoryScanner.skyblockId(stack), stack.getCount(), lore, pane));
		}
		MinionText.Reading r = MinionText.read(title, slots);
		if (r == null) return;
		dev.tige.coaltracker.health.Health.hit("menu.minions");
		if (catalog.get(r.type()) == null) dev.tige.coaltracker.health.Health.odd("menu.minions", title + ": not in the minion list");
		if (!r.unknown().isEmpty()) dev.tige.coaltracker.health.Health.odd("menu.minions", title + ": no item id for " + r.unknown());
		if (ticksOpen == LOAD_TICKS || openKey == null) openKey = key(mc, r);
		if (openKey == null) {
			dev.tige.coaltracker.health.Health.odd("menu.minions", title + ": could not tell which minion this is");
			return;
		}
		long now = System.currentTimeMillis();
		MinionBook.Result res = BOOK.record(profileId, openKey, r, now);
		panel = buildPanel(BOOK.get(profileId, openKey), now);
		if (res != MinionBook.Result.SAME) {
			DebugCapture.log("minions", openKey + " " + res + ": " + title + " items=" + r.items() + " slots=" + r.slots() + "/free " + r.freeSlots()
					+ " fuel=" + r.fuel() + " upgrades=" + r.upgrades() + " hopper=" + r.hopper() + " loreTba=" + r.loreTba()
					+ " loreStorage=" + r.loreStorage() + (r.unknown().isEmpty() ? "" : " unknown=" + r.unknown()));
			save();
		}
	}

	/** Where the minion stands: the armor stand just clicked, else the nearest one within 6 blocks. */
	private static String key(Minecraft mc, MinionText.Reading r) {
		BlockPos at = null;
		if (clickedAt != null && System.currentTimeMillis() - clickedMs < CLICK_MS) at = clickedAt;
		if (at == null && mc.level != null) {
			double best = 36;
			for (Entity e : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(6))) {
				double d = e.distanceToSqr(mc.player);
				if (d < best) {
					best = d;
					at = e.blockPosition();
				}
			}
		}
		return at == null ? null : at.getX() + "," + at.getY() + "," + at.getZ();
	}

	public static void forget(String profileId, String key) {
		if (BOOK.forget(profileId, key)) save();
	}

	private static void save() {
		Path f = file;
		if (f == null) return;
		String json = BOOK.toJson();
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save minions.json", e);
			}
		});
	}

	// ---- panel beside the open menu (3.28.1) -----------------------------------------------------------

	static String until(long ms) {
		long min = Math.max(0, ms / 60_000);
		return min < 60 ? min + " min" : min < 48 * 60 ? (min / 60) + " h " + (min % 60) + " min" : (min / 1440) + " d " + ((min % 1440) / 60) + " h";
	}

	static String ago(long ms) {
		long min = Math.max(0, ms / 60_000);
		return min < 1 ? "just now" : min < 120 ? min + " min ago" : min < 48 * 60 ? (min / 60) + " h ago" : (min / 1440) + " d ago";
	}

	static Panel buildPanel(MinionBook.Minion m, long now) {
		if (m == null || m.last == null) return null;
		MinionText.Reading r = m.last;
		MinionMath.Rate est = estimate(m), mea = measured(m), rate = mea != null ? mea : est;
		MinionMath.Now n = now(m, now);
		int text = PANEL_WIDTH - 14;
		List<String[]> lines = new ArrayList<>();
		lines.add(new String[]{"Est./day", est == null ? "–" : TextUtil.fmt(est.perDay())});
		lines.add(new String[]{"Real/day", mea == null ? "not yet" : TextUtil.fmt(mea.perDay())});
		lines.add(new String[]{"Storage", TextUtil.fmt(r.count()) + " / " + TextUtil.fmt(capacity(m))});
		lines.add(new String[]{"Stored value", TextUtil.fmt(MinionMath.value(r.items(), Minions::sell))});
		String full = r.full() ? "full now" : n != null && n.fillsAt() > now ? until(n.fillsAt() - now) : r.compacts() ? "compacts" : "–";
		lines.add(new String[]{"Full in", full});
		lines.add(new String[]{"Fuel", r.fuel() == null ? "none" : (r.fuel().speedPercent() > 0 ? "+" + trim(r.fuel().speedPercent()) + "% " : "")
				+ (r.fuel().timeLeft().isEmpty() ? "" : r.fuel().timeLeft())});
		if (r.speedPercent() > 0) lines.add(new String[]{"Speed bonus", "+" + trim(r.speedPercent()) + "%"});
		if (r.hopper() != null) {
			lines.add(new String[]{"Hopper holds", TextUtil.fmt(r.hopper().heldCoins())});
			if (rate != null && rate.hopperCoins() > 0) lines.add(new String[]{"Hopper when full", TextUtil.fmt(rate.hopperPerDay()) + "/day"});
		}
		lines.add(new String[]{"Emptied", m.emptiedAt <= 0 ? "not seen" : ago(now - m.emptiedAt)});
		for (String[] l : lines) l[1] = Ui.fit(l[1], Ui.Weight.SEMIBOLD, Ui.Size.SMALL, text - 70);
		String note = mea != null ? "Real/day over " + until(m.sampleMs()) : "Real/day after your next visit";
		return new Panel(Ui.fit(r.type() + " Minion " + roman(r.tier()), Ui.Weight.SEMIBOLD, Ui.Size.SMALL, text),
				rate == null ? "– coins/day" : TextUtil.fmt(rate.perDay()) + " coins/day", lines, Ui.fit(note, Ui.Weight.REGULAR, Ui.Size.SMALL, text));
	}

	static String trim(double v) {
		return v == Math.rint(v) ? String.valueOf((long) v) : String.format("%.1f", v);
	}

	static String roman(int n) {
		String[] rr = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};
		return n >= 0 && n < rr.length ? rr[n] : String.valueOf(n);
	}

	private static void draw(GuiGraphicsExtractor g, Panel p) {
		if (p == null || !Mod.cfg.minionPanel) return;
		int w = PANEL_WIDTH, lineH = 11;
		int h = 6 + 10 + 14 + p.lines().size() * lineH + 4 + 10 + 4;
		float x0 = 6, y0 = 6;
		Paint.box(g, x0, y0, x0 + w, y0 + h, 5, Theme.HUD_CARD);
		Paint.outline(g, x0, y0, x0 + w, y0 + h, 5, Theme.HUD_BORDER);
		float x = x0 + 7, right = x0 + w - 7, y = y0 + 6;
		Ui.text(g, p.title(), x, y, Theme.MUTED, Ui.Weight.SEMIBOLD, Ui.Size.SMALL);
		y += 10;
		Ui.text(g, p.big(), x, y, Theme.ACCENT, Ui.Weight.BOLD);
		y += 14;
		for (String[] l : p.lines()) {
			Ui.text(g, l[0], x, y, Theme.TEXT, Ui.Weight.REGULAR, Ui.Size.SMALL);
			Ui.right(g, l[1], right, y, l[1].equals("full now") ? Theme.BAD : Theme.TEXT, Ui.Weight.SEMIBOLD, Ui.Size.SMALL);
			y += lineH;
		}
		y += 4;
		Ui.text(g, p.note(), x, y, Theme.MUTED, Ui.Weight.REGULAR, Ui.Size.SMALL);
	}

	/** Development preview only: an example minion menu with the panel. */
	public static Screen previewPanel() {
		preview();
		Panel example = buildPanel(BOOK.get(null, "-12,71,30"), System.currentTimeMillis());
		return new Screen(Component.literal("Coal Minion XI")) {
			@Override
			public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
				super.extractRenderState(g, mx, my, pt);
				draw(g, example);
			}
		};
	}

	/** Development preview only: three example minions held in memory (never saved). */
	public static void preview() {
		long now = System.currentTimeMillis(), h = 3_600_000L;
		Mod.PRICES.bazaar.set(Map.of("COAL", new dev.tige.coaltracker.economy.BazaarPrices.Quote(3.1, 3.4),
				"ENCHANTED_COAL", new dev.tige.coaltracker.economy.BazaarPrices.Quote(520, 560),
				"INK_SACK:4", new dev.tige.coaltracker.economy.BazaarPrices.Quote(1.6, 1.9),
				"SNOW_BALL", new dev.tige.coaltracker.economy.BazaarPrices.Quote(1.2, 1.5),
				"ENCHANTED_SNOW_BLOCK", new dev.tige.coaltracker.economy.BazaarPrices.Quote(640, 700)), now);
		MinionText.Part lava = new MinionText.Part("Enchanted Lava Bucket", 25, "Unlimited");
		MinionText.Part comp = new MinionText.Part("Super Compactor 3000", 0, "");
		MinionText.Part exp = new MinionText.Part("Minion Expander", 5, "");
		MinionText.Hopper hop = new MinionText.Hopper("Enchanted Golden Hopper", MinionText.ENCHANTED_HOPPER_SHARE, 12_400);
		MinionText.Reading coal = new MinionText.Reading("Coal", 11, new java.util.LinkedHashMap<>(Map.of("COAL", 512L)), List.of(), 15, 7, lava, List.of(exp), hop, 0, 0);
		MinionText.Reading coalLater = new MinionText.Reading("Coal", 11, new java.util.LinkedHashMap<>(Map.of("COAL", 760L)), List.of(), 15, 3, lava, List.of(exp), hop, 0, 0);
		MinionText.Reading snow = new MinionText.Reading("Snow", 11, new java.util.LinkedHashMap<>(Map.of("ENCHANTED_SNOW_BLOCK", 3L)), List.of(), 15, 14, lava, List.of(comp), null, 0, 0);
		MinionText.Reading lapis = new MinionText.Reading("Lapis", 9, new java.util.LinkedHashMap<>(Map.of("INK_SACK:4", 768L)), List.of(), 12, 0, null, List.of(), null, 0, 0);
		BOOK.record(null, "-12,71,30", coal, now - 6 * h);
		BOOK.record(null, "-12,71,30", coalLater, now - 2 * h);
		BOOK.record(null, "-9,71,30", snow, now - 3 * h);
		BOOK.record(null, "-6,71,30", lapis, now - 26 * h);
	}

	/** Every minion on this profile, for the page. */
	public static Map<String, MinionBook.Minion> all(String profileId) { return BOOK.minions(profileId); }
}
