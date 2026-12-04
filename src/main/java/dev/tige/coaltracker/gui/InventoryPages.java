package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.hud.HudElement;
import dev.tige.coaltracker.routes.Route;
import dev.tige.coaltracker.routes.Waypoint;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.economy.PriceHistory;
import dev.tige.coaltracker.storage.Exporter;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;

import static dev.tige.coaltracker.gui.CombatPages.*;
import static dev.tige.coaltracker.gui.ForgePages.*;
import static dev.tige.coaltracker.gui.GoalPages.*;
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Sacks, minions, storage and item list pages. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class InventoryPages {
	private InventoryPages() {}


	// ---- minion snapshot (3.28.0) ----------------------------------------------------------------------

	static final java.util.Set<String> minionOpen = new java.util.HashSet<>();

	static String until(long ms) {
		long min = Math.max(0, ms / 60_000);
		return min < 60 ? min + " min" : min < 48 * 60 ? (min / 60) + " h " + (min % 60) + " min" : (min / 1440) + " d " + ((min % 1440) / 60) + " h";
	}

	static List<Row> minions(long now) {
		List<Row> rows = new ArrayList<>();
		String profile = Mod.PROFILE.currentId();
		java.util.Map<String, dev.tige.coaltracker.minions.MinionBook.Minion> all = dev.tige.coaltracker.minions.Minions.all(profile);
		dev.tige.coaltracker.sacks.ItemIndex idx = dev.tige.coaltracker.sacks.Sacks.index();
		double perDay = 0, worth = 0;
		long soonest = Long.MAX_VALUE;
		String soonestName = "";
		int measured = 0;
		List<java.util.Map.Entry<String, dev.tige.coaltracker.minions.MinionBook.Minion>> list = new ArrayList<>(all.entrySet());
		java.util.Map<String, Double> dayOf = new java.util.HashMap<>();
		for (var e : list) {
			var m = e.getValue();
			var rate = dev.tige.coaltracker.minions.Minions.rate(m);
			var n = dev.tige.coaltracker.minions.Minions.now(m, now);
			double d = rate == null ? 0 : rate.perDay();
			dayOf.put(e.getKey(), d);
			perDay += d;
			if (rate != null && rate.measured()) measured++;
			if (n != null) {
				worth += n.worth();
				if (n.fillsAt() > now && n.fillsAt() < soonest) {
					soonest = n.fillsAt();
					soonestName = m.type + " Minion " + roman(m.tier);
				}
			}
		}
		list.sort((a, b) -> Double.compare(dayOf.get(b.getKey()), dayOf.get(a.getKey())));
		rows.add(new Row.Cards(List.of(
				new Row.Card("Coins per day", list.isEmpty() ? "–" : TextUtil.fmt(perDay), Theme.ACCENT),
				new Row.Card("Waiting now", list.isEmpty() ? "–" : TextUtil.fmt(worth), Theme.TEXT),
				new Row.Card("Minions read", String.valueOf(list.size()), Theme.TEXT),
				new Row.Card("Fills next", soonest == Long.MAX_VALUE ? "–" : until(soonest - now), Theme.TEXT))));
		rows.add(new Row.Note(priceNote() + ". Storage is valued at that price; once a minion is full only its hopper earns, at its share of the NPC price.", priceNoteColor()));
		if (list.isEmpty()) {
			rows.add(new Row.Note("Open a minion on your island (right-click it) and it shows here. Nothing is clicked or collected for you.", Theme.BAD));
			rows.add(new Row.Gap());
		} else {
			rows.add(new Row.Note(measured + " of " + list.size() + " measured so far." + (soonestName.isEmpty() ? "" : " Next to fill: " + soonestName + ".") + " Waiting now is what they probably hold at this moment.", Theme.MUTED));
			rows.add(new Row.Gap());
			rows.add(new Row.Title("Minions (click for details)"));
			float[] edges = {0.38f, 0.54f, 0.70f, 0.86f, 1f};
			rows.add(new Row.Table(new String[]{"Minion", "Est./day", "Real/day", "Full in", "Read"}, edges, true));
			for (var e : list) {
				String key = e.getKey();
				var m = e.getValue();
				var est = dev.tige.coaltracker.minions.Minions.estimate(m);
				var mea = dev.tige.coaltracker.minions.Minions.measured(m);
				var n = dev.tige.coaltracker.minions.Minions.now(m, now);
				String full = n == null ? "–" : n.full() ? "§cfull" : n.fillsAt() > 0 ? until(n.fillsAt() - now) : m.last != null && m.last.compacts() ? "§7compacts" : "–";
				boolean open = minionOpen.contains(key);
				rows.add(new Row.Pick(new String[]{m.type + " Minion " + roman(m.tier), est == null ? "§7–" : TextUtil.fmt(est.perDay()),
						mea == null ? "§7–" : TextUtil.fmt(mea.perDay()), full, ago(now - m.readAt)}, edges, open, () -> {
					if (!minionOpen.remove(key)) minionOpen.add(key);
				}));
				if (!open || m.last == null) continue;
				var r = m.last;
				long cap = dev.tige.coaltracker.minions.Minions.capacity(m);
				rows.add(new Row.KeyValue("    At", key + "  (first seen " + ago(now - m.firstSeen) + ")"));
				rows.add(new Row.KeyValue("    Storage when read", TextUtil.fmt(r.count()) + " / " + TextUtil.fmt(cap) + " items, " + r.freeSlots() + " of " + r.slots() + " slots free"));
				for (var it : r.items().entrySet())
					rows.add(new Row.KeyValue("      " + idx.nameOf(it.getKey()), TextUtil.fmt(it.getValue()) + "  (" + TextUtil.fmt(it.getValue() * dev.tige.coaltracker.minions.Minions.sell(it.getKey())) + ")"));
				for (String u : r.unknown()) rows.add(new Row.Note("      Not recognised: " + u, Theme.MUTED));
				if (n != null) rows.add(new Row.KeyValue("    Worth now (est.)", TextUtil.fmt(n.worth())));
				rows.add(new Row.KeyValue("    Fuel", r.fuel() == null ? "§7none" : r.fuel().name() + (r.fuel().speedPercent() > 0 ? " +" + trim(r.fuel().speedPercent()) + "%" : "")
						+ (r.fuel().timeLeft().isEmpty() ? "" : ", " + r.fuel().timeLeft())));
				StringBuilder up = new StringBuilder();
				for (var u : r.upgrades()) up.append(up.length() == 0 ? "" : ", ").append(u.name()).append(u.speedPercent() > 0 ? " +" + trim(u.speedPercent()) + "%" : "");
				rows.add(new Row.KeyValue("    Upgrades", up.length() == 0 ? "§7none" : up.toString()));
				rows.add(new Row.KeyValue("    Hopper", r.hopper() == null ? "§7none" : r.hopper().name() + ", holds " + TextUtil.fmt(r.hopper().heldCoins())
						+ (est != null && est.hopperCoins() > 0 ? ", " + TextUtil.fmt(est.hopperPerDay()) + "/day once full" : "")));
				var ce = dev.tige.coaltracker.minions.Minions.catalog().get(m.type);
				double tba = dev.tige.coaltracker.minions.MinionMath.tba(r, ce);
				rows.add(new Row.KeyValue("    Speed", tba <= 0 ? "§7unknown" : trim(tba) + " s between actions" + (r.loreTba() > 0 ? " (menu)" : " (wiki)")
						+ (r.speedPercent() > 0 ? ", +" + trim(r.speedPercent()) + "% from fuel and upgrades" : "")));
				rows.add(new Row.KeyValue("    Measured over", m.samples.isEmpty() ? "§7not yet (open it again later, before it fills)" : until(m.sampleMs()) + " (" + m.samples.size() + (m.samples.size() == 1 ? " visit)" : " visits)")));
				rows.add(new Row.KeyValue("    Emptied", m.emptiedAt <= 0 ? "§7not seen" : ago(now - m.emptiedAt)));
				rows.add(new Row.Buttons(List.of(new Row.Button("Forget this minion", () -> {
					dev.tige.coaltracker.minions.Minions.forget(profile, key);
					minionOpen.remove(key);
				}))));
			}
			rows.add(new Row.Gap());
		}
		rows.add(new Row.Title("Settings"));
		rows.add(new Row.Toggle("Panel beside open minion menus", Mod.cfg.minionPanel, saving(() -> Mod.cfg.minionPanel = !Mod.cfg.minionPanel)));
		rows.add(new Row.Note("Est./day: from the minion's tier, fuel and upgrades with the wiki's drop rates. Real/day: what it really made between two of your visits (counts beacons, pets and everything else), when it was not full and nothing was taken in between. Totals use Real/day when there is one.", Theme.MUTED));
		rows.add(new Row.Note("A minion's place is where it stands, so moving it starts a new row. Global boosts (beacon, Derpy, crystals) only show in Real/day.", Theme.MUTED));
		return rows;
	}

	static String roman(int n) {
		String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};
		return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
	}

	// ---- storage memory (3.20.0) -----------------------------------------------------------------

	static List<Row> storage(Actions actions, long now) {
		List<Row> rows = new ArrayList<>();
		String profile = Mod.PROFILE.currentId();
		String q = actions == null ? "" : actions.query().trim();
		List<dev.tige.coaltracker.backpacks.StorageStore.Page> pages = Mod.cfg.storageMemory
				? dev.tige.coaltracker.backpacks.StorageMemory.STORE.pages(profile) : List.of();
		if (!Mod.cfg.storageInventory) pages = pages.stream().filter(pg -> !pg.key().equals(dev.tige.coaltracker.backpacks.StorageText.INVENTORY)).toList();
		if (!q.isEmpty()) {
			List<dev.tige.coaltracker.backpacks.StorageStore.Page> found = new ArrayList<>();
			long stacks = 0, count = 0;
			double coins = 0;
			for (dev.tige.coaltracker.backpacks.StorageStore.Page pg : pages) {
				java.util.Set<Integer> m = new java.util.HashSet<>();
				for (dev.tige.coaltracker.backpacks.StorageStore.Slot sl : pg.slots())
					if (dev.tige.coaltracker.backpacks.StorageText.matches(sl.search(), q)) {
						m.add(sl.index());
						stacks++;
						count += sl.count();
						coins += dev.tige.coaltracker.backpacks.StorageMemory.price(sl.id()) * sl.count();
					}
				if (!m.isEmpty()) found.add(pg);
			}
			rows.add(new Row.Cards(List.of(
					new Row.Card("Matching items", count == 0 ? "–" : TextUtil.fmt(count), Theme.ACCENT),
					new Row.Card("Stacks", String.valueOf(stacks), Theme.TEXT),
					new Row.Card("Pages", String.valueOf(found.size()), Theme.TEXT),
					new Row.Card("Worth", coins <= 0 ? "–" : TextUtil.fmt(coins), Theme.TEXT))));
			if (found.isEmpty()) {
				rows.add(new Row.Note("Nothing matching \"" + q + "\" in the pages you have opened. Pages you have not opened since adding items show their old contents.", Theme.MUTED));
				rows.add(new Row.Gap());
			}
			for (dev.tige.coaltracker.backpacks.StorageStore.Page pg : found) rows.add(storageGrid(pg, q, now));
			return rows;
		}
		double total = 0;
		long items = 0, oldest = Long.MAX_VALUE;
		int unpriced = 0;
		for (dev.tige.coaltracker.backpacks.StorageStore.Page pg : pages) {
			dev.tige.coaltracker.backpacks.StorageMemory.Value v = dev.tige.coaltracker.backpacks.StorageMemory.value(pg);
			total += v.coins();
			unpriced += v.unpriced();
			items += pg.items();
			if (!pg.key().equals(dev.tige.coaltracker.backpacks.StorageText.INVENTORY)) oldest = Math.min(oldest, pg.seen());
		}
		rows.add(new Row.Cards(List.of(
				new Row.Card("Total worth", pages.isEmpty() ? "–" : TextUtil.fmt(total), Theme.ACCENT),
				new Row.Card("Pages", String.valueOf(pages.size()), Theme.TEXT),
				new Row.Card("Items", pages.isEmpty() ? "–" : TextUtil.fmt(items), Theme.TEXT),
				new Row.Card("Oldest page", oldest == Long.MAX_VALUE ? "–" : ago(oldest, now), Theme.TEXT))));
		for (dev.tige.coaltracker.backpacks.StorageStore.Page pg : pages) rows.add(storageGrid(pg, "", now));
		if (!Mod.cfg.storageMemory) {
			rows.add(new Row.Note("Storage memory is off. Turn it on below and open your pages once.", Theme.BAD));
		} else if (pages.isEmpty()) {
			rows.add(new Row.Note("Open your Ender Chest pages and backpacks once each (/storage, then a page) and they show here. Nothing is opened for you.", Theme.BAD));
		} else {
			rows.add(new Row.Note(priceNote() + ". Items with no Bazaar or NPC price use the last Auction House read" + (unpriced > 0 ? "; " + unpriced + " stacks have no price and count as 0" : "") + ". Hover an item for its tooltip.", priceNoteColor()));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Settings"));
		rows.add(new Row.Toggle("Remember storage pages", Mod.cfg.storageMemory, saving(() -> Mod.cfg.storageMemory = !Mod.cfg.storageMemory)));
		rows.add(new Row.Note("Ender Chest pages, backpacks and the Personal Vault are copied when you open them, and updated every time you open them again.", Theme.MUTED));
		rows.add(new Row.Toggle("Remember inventory", Mod.cfg.storageInventory, saving(() -> Mod.cfg.storageInventory = !Mod.cfg.storageInventory)));
		rows.add(new Row.Note("Your own inventory, read every few seconds on SkyBlock.", Theme.MUTED));
		rows.add(new Row.Toggle("Storage preview in the /storage menu", Mod.cfg.storageOverlay, saving(() -> Mod.cfg.storageOverlay = !Mod.cfg.storageOverlay)));
		rows.add(new Row.Note("Covers Hypixel's Storage menu with every page and its items. Click a page to open it: your click is passed to that page's icon, one click for one click. \"Hypixel menu\" shows the real menu.", Theme.MUTED));
		rows.add(new Row.Toggle("Search bar on storage menus", Mod.cfg.storageSearchBar, saving(() -> Mod.cfg.storageSearchBar = !Mod.cfg.storageSearchBar)));
		rows.add(new Row.Note("Under Ender Chest, backpack, vault and Storage menus. Highlights matching slots and names other pages that have the item. Ctrl+F focuses it; it only reads, it never clicks.", Theme.MUTED));
		dev.tige.coaltracker.economy.AuctionPrices ah = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS;
		String ahAge = ah.running() ? "§e" + ah.progress() : ah.fetchedAt() > 0 ? ago(ah.fetchedAt(), now) : "§7not read yet";
		rows.add(new Row.KeyValue("Auction House prices", ahAge));
		List<Row.Button> buttons = new ArrayList<>();
		if (!ah.running()) buttons.add(new Row.Button("Read Auction House prices", () -> ah.refresh(ok -> {})));
		if (!pages.isEmpty()) buttons.add(new Row.Button("Forget all pages", () -> dev.tige.coaltracker.backpacks.StorageMemory.forgetAll(profile)));
		if (!buttons.isEmpty()) rows.add(new Row.Buttons(buttons));
		return rows;
	}

	static Row.Grid storageGrid(dev.tige.coaltracker.backpacks.StorageStore.Page pg, String q, long now) {
		dev.tige.coaltracker.backpacks.StorageMemory.Value v = dev.tige.coaltracker.backpacks.StorageMemory.value(pg);
		java.util.Set<Integer> match = new java.util.HashSet<>();
		if (!q.isEmpty()) for (dev.tige.coaltracker.backpacks.StorageStore.Slot sl : pg.slots())
			if (dev.tige.coaltracker.backpacks.StorageText.matches(sl.search(), q)) match.add(sl.index());
		String seen = pg.key().equals(dev.tige.coaltracker.backpacks.StorageText.INVENTORY) ? "live" : "seen " + ago(pg.seen(), now);
		int rowsShown = Math.max(1, pg.rows());
		for (dev.tige.coaltracker.backpacks.StorageStore.Slot sl : pg.slots()) rowsShown = Math.max(rowsShown, sl.index() / 9 + 1);
		return new Row.Grid(dev.tige.coaltracker.backpacks.StorageText.label(pg.key()), v.coins() > 0 ? TextUtil.fmt(v.coins()) : "–",
				seen + " · " + pg.slots().size() + " stacks", rowsShown, pg.slots(), match, !q.isEmpty());
	}

	// ---- Item list (3.21.0) --------------------------------------------------------------------

	static List<Row> itemList(Actions actions) {
		List<Row> rows = new ArrayList<>();
		dev.tige.coaltracker.itemlist.ItemRepo repo = dev.tige.coaltracker.itemlist.ItemList.repo();
		long checked = dev.tige.coaltracker.itemlist.ItemList.checkedAt();
		rows.add(new Row.Cards(List.of(
				new Row.Card("Items", repo.size() == 0 ? "–" : TextUtil.fmt(repo.size()), Theme.ACCENT),
				new Row.Card("Last checked", checked <= 0 ? "never" : ago(checked, System.currentTimeMillis()), Theme.TEXT))));
		rows.add(new Row.KeyValue("Status", dev.tige.coaltracker.itemlist.ItemList.busy() ? "§eWorking…" : dev.tige.coaltracker.itemlist.ItemList.status()));
		List<Row.Button> buttons = new ArrayList<>();
		buttons.add(new Row.Button("Open item list", actions::openItemList));
		if (!dev.tige.coaltracker.itemlist.ItemList.busy()) buttons.add(new Row.Button("Check for updates now", () -> dev.tige.coaltracker.itemlist.ItemList.refresh(true)));
		rows.add(new Row.Buttons(buttons));
		rows.add(new Row.Note("Items, recipes and wiki links come from the NotEnoughUpdates item repo (MIT licence) on GitHub, checked at most once a day and kept on disk. Prices and \"You have\" use what the mod already reads (Bazaar, NPC, last Auction House read, Storage and Sacks).", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("How to use"));
		rows.add(new Row.Note("Beside any menu or your inventory. Click an item for its recipes, right-click for what it is used in. Hover any item, also in the menu, and press R (recipes), U (uses) or W (wiki). Backspace or Esc goes back. The list key (O by default, see Controls) shows or hides it.", Theme.MUTED));
		rows.add(new Row.Note("Search matches names first, then lore. r:legendary filters rarity, t:drill the item type, -word leaves a word out, \"two words\" stay together.", Theme.MUTED));
		rows.add(new Row.Note("It only displays: it never clicks, crafts, buys or sends /viewrecipe. Clicks on the list never reach the menu.", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Settings"));
		rows.add(new Row.Toggle("Show beside menus", Mod.cfg.itemList, saving(() -> Mod.cfg.itemList = !Mod.cfg.itemList)));
		rows.add(new Row.Toggle("Also in your own inventory", Mod.cfg.itemListInventory, saving(() -> Mod.cfg.itemListInventory = !Mod.cfg.itemListInventory)));
		rows.add(new Row.Toggle("Show cosmetics", Mod.cfg.itemListCosmetics, saving(() -> Mod.cfg.itemListCosmetics = !Mod.cfg.itemListCosmetics)));
		rows.add(new Row.Note("Skins, pet skins, dyes and furniture. Off hides them from the list; recipes that use them still show them.", Theme.MUTED));
		rows.add(new Row.Toggle("Prices and owned count in tooltips", Mod.cfg.itemListPrices, saving(() -> Mod.cfg.itemListPrices = !Mod.cfg.itemListPrices)));
		return rows;
	}

	/** Opens the Spotify login in the browser (3.22.0). */
	public static void spotifyLogin() {
		String url = dev.tige.coaltracker.spotify.Spotify.startLogin();
		if (url == null) return;
		try {
			net.minecraft.util.Util.getPlatform().openUri(java.net.URI.create(url));
		} catch (RuntimeException ignored) {
		}
	}
}
