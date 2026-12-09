package dev.tige.coaltracker.forge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.dailies.DailyText;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.economy.BazaarPrices;
import dev.tige.coaltracker.itemlist.ItemList;
import dev.tige.coaltracker.itemlist.ItemRepo;
import dev.tige.coaltracker.sacks.Sacks;
import dev.tige.coaltracker.upgrade.Upgrades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Forge profit ledger (3.25.0, idea E3). Game glue around {@link ForgeBook} and {@link ForgePrices}:
 * reads the tab list "Forges:" widget (already read for the dailies and the ready notice) and the
 * Quick Forge perk from the Heart of the Mountain menu the player opens. Never opens a menu, clicks
 * or sends anything. Prices are the ones the mod already fetches (Bazaar, Auction House BIN, NPC).
 */
public final class Forge {
	private Forge() {}

	public static final ForgeBook BOOK = new ForgeBook();
	/** How often the "What to forge" ranking is redone and written for the website. */
	private static final long RANK_EVERY_MS = 10 * 60_000L;
	private static final Pattern QUICK_FORGE = Pattern.compile("forge\\s+by\\s+([\\d.]+)%", Pattern.CASE_INSENSITIVE);

	private static Path file;
	private static final List<String> notices = new ArrayList<>();
	private static ForgePrices cached;
	private static ItemRepo cachedRepo;
	private static String cachedKey = "";
	private static long rankedAt;
	private static Screen lastScreen;
	private static int ticksOpen;

	public static void init(Path dataDir) {
		file = dataDir.resolve("forge-ledger.json");
		Path f = file;
		IoThread.run(() -> {
			try {
				if (Files.exists(f)) BOOK.load(Files.readString(f));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable forge-ledger.json", e);
			}
		});
	}

	private static void save() {
		Path f = file;
		if (f == null) return;
		String json = BOOK.toJson();
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
				Files.writeString(tmp, json);
				Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save forge-ledger.json", e);
			}
		});
	}

	public static ForgePrices.Buy buyMode() {
		return "INSTABUY".equals(Mod.cfg.forgeBuy) ? ForgePrices.Buy.INSTABUY : ForgePrices.Buy.BUY_ORDER;
	}

	public static ForgePrices.Sell sellMode() {
		Config.PriceMode m = Mod.cfg.priceMode;
		return m == Config.PriceMode.SELL_OFFER ? ForgePrices.Sell.SELL_OFFER : m == Config.PriceMode.NPC ? ForgePrices.Sell.NPC : ForgePrices.Sell.INSTASELL;
	}

	/** The pricer for the current settings; rebuilt only when the repo or a setting changes. */
	public static synchronized ForgePrices prices() {
		ItemRepo repo = ItemList.repo();
		String key = buyMode() + "|" + sellMode() + "|" + Mod.cfg.forgeQuickPct;
		if (cached == null || repo != cachedRepo || !key.equals(cachedKey)) {
			cached = new ForgePrices(repo, Forge::quote, id -> Upgrades.AUCTIONS.lowestBin(id), id -> Sacks.index().npc(id),
					buyMode(), sellMode(), Mod.cfg.forgeQuickPct);
			cachedRepo = repo;
			cachedKey = key;
		}
		return cached;
	}

	private static ForgePrices.Quote quote(String id) {
		BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
		return q == null ? null : new ForgePrices.Quote(q.sell(), q.buy());
	}

	public static String profile() {
		return Mod.PROFILE.currentId();
	}

	/** The tab list (read every 2 s on SkyBlock). */
	public static void onTab(List<String> tab, long now) {
		if (tab.isEmpty() || !Mod.cfg.forgeLedger) return;
		List<DailyText.ForgeSlot> slots = DailyText.forge(tab);
		if (slots == null) return;
		if (ItemList.repo().size() == 0) ItemList.refresh(false); // recipes and names; at most one check a day
		int before = BOOK.version();
		List<ForgeBook.Entry> done = BOOK.onSlots(profile(), slots, now, prices());
		if (BOOK.version() != before) {
			DebugCapture.log("forge", "slots " + slots);
			save();
		}
		if (!done.isEmpty()) dev.tige.coaltracker.gui.NewDots.mark(dev.tige.coaltracker.gui.Pages.Page.FORGE_LEDGER, (dev.tige.coaltracker.data.Activity) null); // NV3
		if (Mod.cfg.forgeChat) for (ForgeBook.Entry e : done) notices.add(collectLine(e));
	}

	static String collectLine(ForgeBook.Entry e) {
		StringBuilder b = new StringBuilder("§fForge: collected §e").append(e.item());
		if (e.priced()) {
			double p = e.profit();
			b.append("§7, profit ").append(p >= 0 ? "§a" : "§c").append(TextUtil.fmt(p));
			if (!e.costComplete()) b.append("§7 (an input had no price)");
			if (!Double.isNaN(e.perHour())) b.append("§7, ").append(TextUtil.fmt(e.perHour())).append("/slot-hour");
		} else {
			b.append("§7 (no price for it)");
		}
		return b.append("§7.").toString();
	}

	public static List<String> drainNotices() {
		if (notices.isEmpty()) return List.of();
		List<String> out = new ArrayList<>(notices);
		notices.clear();
		return out;
	}

	/** Every client tick: Quick Forge from an open HotM menu, and the ranking for the website. */
	public static void tick(Minecraft mc, boolean onSkyblock) {
		long now = System.currentTimeMillis();
		if (onSkyblock && Mod.cfg.forgeLedger && now - rankedAt > RANK_EVERY_MS && ItemList.repo().size() > 0 && Mod.PRICES.bazaar.fetchedAt() > 0) {
			rankedAt = now;
			BOOK.setRanking(rankingJson(now));
			save();
		}
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null) return;
		if (++ticksOpen != 10) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen);
		if (!title.contains("Heart of the Mountain")) return;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty() || !TextUtil.strip(stack.getHoverName().getString()).trim().equals("Quick Forge")) continue;
			ItemLore il = stack.get(DataComponents.LORE);
			if (il == null) return;
			StringBuilder lore = new StringBuilder();
			boolean disabled = false;
			for (Component l : il.lines()) {
				String s = TextUtil.strip(l.getString()).trim();
				lore.append(s).append(' ');
				if (s.equals("DISABLED")) disabled = true;
			}
			double pct = quickForge(lore.toString(), disabled);
			if (Double.isNaN(pct)) {
				dev.tige.coaltracker.health.Health.odd("menu.quickforge", "Quick Forge lore without a percent");
				return;
			}
			dev.tige.coaltracker.health.Health.hit("menu.quickforge");
			if (pct != Mod.cfg.forgeQuickPct) {
				Mod.cfg.forgeQuickPct = pct;
				Mod.cfg.save();
				DebugCapture.log("forge", "Quick Forge " + pct + "%");
			}
			return;
		}
	}

	/** "Decreases the time it takes to forge by 30%." (capture-20261123-164226); 0 when switched off. NaN when not found. */
	static double quickForge(String lore, boolean disabled) {
		Matcher m = QUICK_FORGE.matcher(lore);
		if (!m.find()) return Double.NaN;
		return disabled ? 0 : Double.parseDouble(m.group(1));
	}

	/** Top of the ranking, as saved for the website. */
	static JsonObject rankingJson(long now) {
		ForgePrices fp = prices();
		JsonObject r = new JsonObject();
		r.addProperty("at", now);
		r.addProperty("buy", buyMode().name());
		r.addProperty("sell", sellMode().name());
		r.addProperty("quickForge", Mod.cfg.forgeQuickPct);
		JsonArray rows = new JsonArray();
		int n = 0;
		for (ForgePrices.Rank k : fp.rank(false, false)) {
			if (n++ >= 200) break;
			JsonObject o = new JsonObject();
			o.addProperty("id", k.id());
			o.addProperty("name", k.name());
			o.addProperty("cost", Math.round(k.cost()));
			o.addProperty("costComplete", k.costComplete());
			o.addProperty("value", Math.round(k.value()));
			o.addProperty("source", k.sellSource().name());
			o.addProperty("durationMs", k.durationMs());
			o.addProperty("profit", Math.round(k.profit()));
			if (!Double.isNaN(k.perHour())) o.addProperty("perHour", Math.round(k.perHour()));
			rows.add(o);
		}
		r.add("rows", rows);
		return r;
	}

	private static List<ForgePrices.Rank> rankCache = List.of();
	private static String rankKey = "";

	/** The ranking for the page, redone only when prices or settings changed. */
	public static synchronized List<ForgePrices.Rank> ranking() {
		ForgePrices fp = prices();
		String key = System.identityHashCode(fp) + "|" + Mod.PRICES.bazaar.fetchedAt() + "|" + Upgrades.AUCTIONS.fetchedAt() + "|" + Mod.cfg.forgeRankBazaarOnly + "|" + Mod.cfg.forgeRankByForge;
		if (!key.equals(rankKey)) {
			rankCache = fp.rank(Mod.cfg.forgeRankBazaarOnly, false, Mod.cfg.forgeRankByForge);
			rankKey = key;
		}
		return rankCache;
	}

	public static void removeEntry(long collectedAt, int slot) {
		if (BOOK.remove(profile(), collectedAt, slot)) save();
	}

	/** Redo the ranking now (settings changed). */
	public static void rerank() {
		rankedAt = 0;
	}
}
