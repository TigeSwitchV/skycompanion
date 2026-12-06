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
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;

/** Account, accessories and progression pages. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class YouPages {
	private YouPages() {}


	// ---- Accessories (3.1.0, Tige's request of 2026-11-22) -------------------------------------------

	/** Rows whose how-to-get text is toggled away from its default (open for unpriced rows, closed for priced ones). */
	static final java.util.Set<String> accessoryFlipped = new java.util.HashSet<>();

	static String titleTier(String tier) {
		if (tier == null) return "?";
		String t = tier.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
		return Character.toUpperCase(t.charAt(0)) + t.substring(1);
	}

	static List<Row> accessories(long now, Actions actions) {
		List<Row> rows = new ArrayList<>();
		dev.tige.coaltracker.accessories.AccessoryCatalog cat = dev.tige.coaltracker.accessories.Accessories.catalog();
		if (cat == null) {
			rows.add(new Row.Note("The accessory list could not be loaded. See the game log.", Theme.BAD));
			return rows;
		}
		String profile = Mod.PROFILE.currentId();
		dev.tige.coaltracker.accessories.AccessoryStore.Bag bag = dev.tige.coaltracker.accessories.Accessories.STORE.bag(profile);
		java.util.Set<String> owned = bag == null ? java.util.Set.of() : bag.owned();
		Config c = Mod.cfg;
		dev.tige.coaltracker.accessories.MissingList.Options opt = new dev.tige.coaltracker.accessories.MissingList.Options(c.accessorySort,
				c.accessoryMaxTierOnly, c.accessorySoulboundFree, c.accessoryHideSoulbound, c.accessoryHideRift, c.accessoryShowDiscontinued, c.accessoryShowRecombs);
		java.util.Set<String> recombed = bag == null ? java.util.Set.of() : bag.recombed();
		dev.tige.coaltracker.economy.BazaarPrices.Quote rq = Mod.PRICES.bazaar.quote(dev.tige.coaltracker.accessories.MissingList.RECOMBOBULATOR);
		Double recombPrice = rq == null || rq.buy() <= 0 ? null : rq.buy();
		dev.tige.coaltracker.economy.AuctionPrices ah = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS;
		dev.tige.coaltracker.accessories.MissingList.Result res = dev.tige.coaltracker.accessories.MissingList.compute(cat, owned, recombed, ah::lowestBin, recombPrice, opt);

		rows.add(new Row.Cards(List.of(
				new Row.Card("Owned", bag == null ? "–" : res.ownedCount() + " / " + res.activeCount(), Theme.TEXT),
				new Row.Card("Missing", String.valueOf(res.missingCount()), Theme.ACCENT),
				new Row.Card("AP to max", "+" + res.mpToMax(), Theme.ACCENT),
				new Row.Card("Cost to buy", res.pricedCount() == 0 ? "–" : TextUtil.fmt(res.pricedCost()), Theme.TEXT))));
		if (bag == null || bag.pagesRead() == 0) {
			rows.add(new Row.Note("Open your Accessory Bag (SkyBlock Menu, Your Bags) and flip through every page. Until then everything shows as missing.", Theme.BAD));
		} else if (bag.pagesRead() < bag.totalPages) {
			rows.add(new Row.Note("Read " + bag.pagesRead() + " of " + bag.totalPages + " bag pages. Flip through the rest so nothing you own shows as missing.", Theme.BAD));
		} else {
			rows.add(new Row.Note("Accessory Bag read " + ago(now - bag.oldestRead()) + " (" + (bag.totalPages == 1 ? "its only page" : "all " + bag.totalPages + " pages") + "). Open it again after adding accessories.", Theme.MUTED));
		}
		rows.add(new Row.Note("AP to max: every accessory at its best tier" + (c.accessoryShowRecombs ? ", recombobulated" : "") + " (follows the filters below). "
				+ "The list below shows only the " + (c.accessoryMaxTierOnly ? "top tier" : "next tier") + " of each, worth +" + res.mpToGain() + " AP.", Theme.MUTED));
		if (res.recombCount() > 0)
			rows.add(new Row.Note(res.recombCount() + (res.recombCount() == 1 ? " accessory you own is" : " accessories you own are")
					+ " not recombobulated yet; they are in the list as \"Recomb\" rows. Tiers of one accessory count once in Owned.", Theme.MUTED));
		rows.add(new Row.Gap());
		accessoryTarget(rows, cat, profile, bag, owned, recombed, ah, recombPrice, opt, actions);

		rows.add(new Row.Title("Show"));
		var sorts = dev.tige.coaltracker.accessories.MissingList.Sort.values();
		rows.add(new Row.Dropdown("Sort", labels(sorts, so -> so.label), c.accessorySort.ordinal(), saving(i -> c.accessorySort = sorts[i])));
		rows.add(new Row.Note("Coins per Accessory Power puts the most AP for your coins first.", Theme.MUTED));
		rows.add(new Row.Dropdown("Tiers", List.of("Next tier", "Max tier only"), c.accessoryMaxTierOnly ? 1 : 0, saving(i -> c.accessoryMaxTierOnly = i == 1)));
		rows.add(new Row.Note("Next tier: the tier above the one you own. Max tier only: each family's best tier.", Theme.MUTED));
		rows.add(new Row.Toggle("Soulbound counts as free", c.accessorySoulboundFree, saving(() -> c.accessorySoulboundFree = !c.accessorySoulboundFree)));
		rows.add(new Row.Note("Soulbound ones cost no coins but can take a while to earn.", Theme.MUTED));
		rows.add(new Row.Toggle("Hide soulbound", c.accessoryHideSoulbound, saving(() -> c.accessoryHideSoulbound = !c.accessoryHideSoulbound)));
		rows.add(new Row.Toggle("Hide Rift accessories", c.accessoryHideRift, saving(() -> c.accessoryHideRift = !c.accessoryHideRift)));
		rows.add(new Row.Toggle("Recombobulator upgrades", c.accessoryShowRecombs, saving(() -> c.accessoryShowRecombs = !c.accessoryShowRecombs)));
		rows.add(new Row.Note("List accessories you own that are not recombobulated yet, priced at a Recombobulator 3000.", Theme.MUTED));
		rows.add(new Row.Toggle("Show discontinued", c.accessoryShowDiscontinued, saving(() -> c.accessoryShowDiscontinued = !c.accessoryShowDiscontinued)));
		rows.add(new Row.Note("Old event and removed accessories you can no longer get.", Theme.MUTED));
		rows.add(new Row.Gap());

		rows.add(new Row.Title("Missing accessories"));
		if (res.entries().isEmpty()) {
			rows.add(new Row.Note(bag == null ? "Nothing to show yet." : "Nothing missing with these filters.", Theme.GOOD));
		} else {
			float[] edges = {0.64f, 0.82f, 1f};
			rows.add(new Row.Table(new String[]{"Accessory (click for details)", "AP", "Price", "Coins/AP"}, edges, true));
			for (dev.tige.coaltracker.accessories.MissingList.Entry e : res.entries()) {
				dev.tige.coaltracker.accessories.AccessoryCatalog.Accessory a = e.acc();
				String id = a.id();
				String tag = switch (e.kind()) {
					case SOULBOUND, FREE_SOULBOUND -> "Soulbound. ";
					case NO_LISTING -> e.recomb() ? "" : "No Auction House listing right now. ";
					case PRICED -> "";
				};
				String name = e.recomb()
						? "§6Recomb §r" + dev.tige.coaltracker.accessories.AccessoryCatalog.tierColor(e.tier()) + a.name()
						: dev.tige.coaltracker.accessories.AccessoryCatalog.tierColor(a.tier()) + a.name() + (a.rift() ? " §5Rift" : "");
				String price = switch (e.kind()) {
					case PRICED -> TextUtil.fmt(e.price());
					case FREE_SOULBOUND -> "§afree";
					default -> "§7–";
				};
				double cpm = e.coinsPerMp();
				boolean unpriced = e.price() == null;
				String key = (e.recomb() ? "R:" : "") + id;
				boolean open = unpriced != accessoryFlipped.contains(key);
				rows.add(new Row.Pick(new String[]{name, e.mpGain() > 0 ? "+" + e.mpGain() : "§70", price, Double.isNaN(cpm) ? "§7–" : TextUtil.fmt(cpm)},
						edges, false, () -> {
							if (!accessoryFlipped.remove(key)) accessoryFlipped.add(key);
						}));
				if (open) {
					String how = e.recomb() ? "Apply a Recombobulator 3000 to the one you own: " + titleTier(a.tier()) + " to " + titleTier(e.tier()) + "."
							+ (e.price() == null ? " No Bazaar price for the Recombobulator yet." : "")
							: a.how().isEmpty() ? "No how-to-get text from Hypixel for this one." : a.how();
					rows.add(new Row.Note("    " + (e.recomb() ? "" : tag) + (!e.recomb() && e.upgradeFrom() != null ? "Upgrades your " + e.upgradeFrom() + ". " : "") + how, Theme.MUTED));
				}
			}
		}
		rows.add(new Row.Gap());

		rows.add(new Row.Title("Data"));
		rows.add(new Row.KeyValue("Auction House prices (lowest BIN)", ah.running() ? "§ereading " + ah.progress()
				: ah.fetchedAt() > 0 ? ago(now - ah.fetchedAt()) : "§7not read yet"));
		String catAge = dev.tige.coaltracker.accessories.Accessories.fetching() ? "§eupdating"
				: cat.fetchedAt > 0 ? ago(now - cat.fetchedAt) : "§7built-in copy";
		rows.add(new Row.KeyValue("Accessory list (" + cat.size() + " items)", catAge));
		String err = dev.tige.coaltracker.accessories.Accessories.lastError();
		if (!err.isEmpty()) rows.add(new Row.Note("Last update failed: " + err + ". Using the copy you have.", Theme.BAD));
		rows.add(new Row.Note("Prices are re-read when you open this page and they are over an hour old; the list at most once a day.", Theme.MUTED));
		rows.add(new Row.Note("Accessory Power assumes base rarity (no Recombobulator). Sources: Hypixel's public item list, upgrade families from the NotEnoughUpdates repo (MIT).", Theme.MUTED));
		return rows;
	}

	// ---- Progression guide (3.58.0, Tige's request of 2026-12-02) -----------------------------------

	/** A line shown at the top of the Progression page after a button (copied command, goal added). */
	static String progressionNote = "";

	static List<Row> progression(Actions actions, long now) {
		List<Row> rows = new ArrayList<>();
		List<dev.tige.coaltracker.progression.Guide> guides = dev.tige.coaltracker.progression.Progression.guides();
		if (guides.isEmpty()) {
			rows.add(new Row.Note("No progression guides are loaded.", Theme.MUTED));
			return rows;
		}
		int gi = Math.max(0, Math.min(dev.tige.coaltracker.progression.Progression.guideIndex, guides.size() - 1));
		var guide = guides.get(gi);
		List<String> names = new ArrayList<>();
		for (var g : guides) names.add(g.title());
		rows.add(new Row.Dropdown("Guide", names, gi, i -> {
			dev.tige.coaltracker.progression.Progression.guideIndex = i;
			dev.tige.coaltracker.progression.Progression.stageIndex = -1;
			dev.tige.coaltracker.progression.Progression.slotKey = "";
		}));
		rows.add(new Row.Note("Which mining method to show. Each one has its own stages and loadout.", Theme.MUTED));
		if (!progressionNote.isEmpty()) rows.add(new Row.Note(progressionNote, Theme.GOOD));
		var cx = dev.tige.coaltracker.progression.Progression.context();
		if (guide.stages().isEmpty()) {
			rows.add(new Row.Title(guide.title()));
			rows.add(new Row.Note("This guide has no stages yet: it is waiting for the Mining Cult guide text. What the mod reads is below, so you can check it already.", Theme.WARN));
		} else {
			int suggested = dev.tige.coaltracker.progression.Match.suggested(guide, cx);
			int si = dev.tige.coaltracker.progression.Progression.stageIndex;
			if (si < 0 || si >= guide.stages().size()) si = suggested;
			int[] states = new int[guide.stages().size()];
			List<String> stageNames = new ArrayList<>();
			for (int k = 0; k < states.length; k++) {
				var sv = dev.tige.coaltracker.progression.Match.stage(guide, k, cx);
				states[k] = k == suggested && !sv.complete() ? 1 : sv.complete() ? 0 : 2;
				stageNames.add(guide.stages().get(k).name());
			}
			rows.add(new Row.Stepper(stageNames, states, si, k -> {
				dev.tige.coaltracker.progression.Progression.stageIndex = k;
				dev.tige.coaltracker.progression.Progression.slotKey = "";
			}));
			var view = dev.tige.coaltracker.progression.Match.stage(guide, si, cx);
			rows.add(progressionLoadout(view, actions));
			rows.add(new Row.Title("Step " + (si + 1) + ": " + view.stage().name()));
			for (var s : view.steps()) {
				String mark = s.done() == null ? "?" : s.done() ? "✓" : "○";
				String text = mark + "  " + s.step().text();
				String right = s.manual() ? (Boolean.TRUE.equals(s.done()) ? "ticked by you · click to untick" : "click to tick") : s.now();
				String key = s.key();
				boolean manual = s.manual();
				rows.add(new Row.Pick(new String[]{text, right}, new float[]{1f}, Boolean.TRUE.equals(s.done()),
						() -> { if (manual) dev.tige.coaltracker.progression.Progression.toggleManual(key); }));
			}
			if (!view.stage().goal().isEmpty()) rows.add(new Row.KeyValue("Goal", view.stage().goal()));
		}
		rows.add(new Row.Title("Guide credit"));
		rows.add(new Row.Note(guide.credit().line() + ".", Theme.TEXT));
		if (!guide.credit().note().isEmpty()) rows.add(new Row.Note(guide.credit().note(), Theme.MUTED));
		String url = guide.credit().url();
		if (url.startsWith("https://")) rows.add(new Row.Buttons(List.of(new Row.Button("Open guide", () -> {
			try {
				net.minecraft.util.Util.getPlatform().openUri(java.net.URI.create(url));
			} catch (RuntimeException ignored) {}
		}))));
		progressionRead(rows, cx, now);
		return rows;
	}

	static Row.Loadout progressionLoadout(dev.tige.coaltracker.progression.Match.StageView view, Actions actions) {
		String sel = dev.tige.coaltracker.progression.Progression.slotKey;
		List<dev.tige.coaltracker.progression.Match.SlotView> slots = view.slots();
		if (sel.isEmpty()) {
			for (int i = 0; i < slots.size() && sel.isEmpty(); i++)
				if (slots.get(i).state() != dev.tige.coaltracker.progression.Match.State.HAVE) sel = "p" + i;
			if (sel.isEmpty() && !slots.isEmpty()) sel = "p0";
		}
		List<Row.LoadSlot> armor = new ArrayList<>(), equip = new ArrayList<>(), pets = new ArrayList<>(), tools = new ArrayList<>();
		dev.tige.coaltracker.progression.Match.SlotView chosen = null;
		for (String slotName : dev.tige.coaltracker.progression.Guide.ARMOR) armor.add(progressionSlot(slots, slotName, sel));
		for (String slotName : dev.tige.coaltracker.progression.Guide.EQUIPMENT) equip.add(progressionSlot(slots, slotName, sel));
		for (int i = 0; i < slots.size(); i++) {
			var v = slots.get(i);
			String s = v.pick().slot();
			if (s.equals("pet")) pets.add(loadSlot(v, "p" + i, sel));
			else if (!dev.tige.coaltracker.progression.Guide.ARMOR.contains(s) && !dev.tige.coaltracker.progression.Guide.EQUIPMENT.contains(s)) tools.add(loadSlot(v, "p" + i, sel));
			if (("p" + i).equals(sel)) chosen = v;
		}
		List<String[]> summary = new ArrayList<>();
		summary.add(new String[]{"Items", view.itemsOwned() + " of " + view.items()});
		summary.add(new String[]{"Item enchants", view.enchantsDone() + " of " + view.enchants()});
		summary.add(new String[]{"Item upgrades", view.upgradesDone() + " of " + view.upgrades()});
		summary.add(new String[]{"To finish", view.cost() > 0 ? dev.tige.coaltracker.progression.Match.compact(view.cost()) + (view.unpriced() > 0 ? "+" : "") : view.unpriced() > 0 ? "?" : "nothing"});
		summary.add(new String[]{"Next upgrade", view.cheapest().isEmpty() ? "–" : view.cheapest()});
		return new Row.Loadout(armor, equip, pets, tools, summary, chosen == null ? null : progressionDetail(chosen, actions), k -> dev.tige.coaltracker.progression.Progression.slotKey = k);
	}

	static Row.LoadSlot progressionSlot(List<dev.tige.coaltracker.progression.Match.SlotView> slots, String slotName, String sel) {
		for (int i = 0; i < slots.size(); i++) if (slots.get(i).pick().slot().equals(slotName)) return loadSlot(slots.get(i), "p" + i, sel);
		return new Row.LoadSlot("", "", "No pick for " + slotName, 4, false);
	}

	static Row.LoadSlot loadSlot(dev.tige.coaltracker.progression.Match.SlotView v, String key, String sel) {
		return new Row.LoadSlot(key, v.pick().item(), dev.tige.coaltracker.progression.Match.display(v.pick()), v.state().ordinal(), key.equals(sel));
	}

	static Row.Detail progressionDetail(dev.tige.coaltracker.progression.Match.SlotView v, Actions actions) {
		String name = dev.tige.coaltracker.progression.Match.display(v.pick());
		String id = v.pick().item();
		int color = Theme.ACCENT;
		var repo = dev.tige.coaltracker.itemlist.ItemList.repo();
		var ri = repo == null ? null : repo.get(id);
		if (ri != null && ri.name() != null && ri.name().startsWith("§") && ri.name().length() > 1) color = Theme.legacy(ri.name().substring(0, 2));
		List<Row.Chip> pills = new ArrayList<>();
		String slot = v.pick().slot();
		pills.add(new Row.Chip(Character.toUpperCase(slot.charAt(0)) + slot.substring(1), -1));
		pills.add(new Row.Chip(v.state().label, v.state().ordinal() >= 3 ? (v.state().ordinal() == 3 ? 3 : 4) : v.state().ordinal()));
		if (!v.pick().gain().isEmpty()) pills.add(new Row.Chip(v.pick().gain(), 0));
		if (!v.isOwned() && !Double.isNaN(v.price())) pills.add(new Row.Chip(dev.tige.coaltracker.progression.Match.compact(v.price()) + " coins", -1));
		StringBuilder why = new StringBuilder(v.pick().note());
		if (!v.hint().isEmpty()) why.append(why.isEmpty() ? "" : " ").append(v.hint());
		List<Row.Chip> en = new ArrayList<>(), up = new ArrayList<>();
		for (var c : v.enchants()) en.add(progressionChip(c));
		for (var c : v.upgrades()) up.add(progressionChip(c));
		List<Row.Button> buttons = new ArrayList<>();
		if (!v.isOwned()) buttons.add(new Row.Button("Copy buy command", () -> {
			String cmd = dev.tige.coaltracker.progression.Progression.copyBuy(id, name);
			progressionNote = "Copied " + cmd + ". Paste it in chat to search. The mod sends nothing.";
		}));
		if (ri != null) buttons.add(new Row.Button("Recipe", () -> {
			dev.tige.coaltracker.itemlist.ItemPanel.showRecipe(id);
			progressionNote = "";
			actions.openItemList();
		}));
		if (!v.isOwned()) buttons.add(new Row.Button(dev.tige.coaltracker.afford.Afford.find(id) == null ? "Set as goal" : "Remove goal", () -> {
			boolean added = dev.tige.coaltracker.afford.Afford.toggle(id, name);
			progressionNote = added ? name + " added to Hours to Afford." : name + " removed from Hours to Afford.";
		}));
		return new Row.Detail(id, name, color, pills, why.toString(), en, up, buttons);
	}

	static Row.Chip progressionChip(dev.tige.coaltracker.progression.Match.ChipView c) {
		String t = (c.done() ? "✓ " : "") + c.chip().label();
		if (!c.now().isEmpty()) t += " (" + c.now() + ")";
		else if (!c.done() && !Double.isNaN(c.price()) && c.price() > 0) t += " · " + dev.tige.coaltracker.progression.Match.compact(c.price());
		return new Row.Chip(t, c.done() ? 0 : c.now().isEmpty() ? 1 : 2);
	}

	/** What the mod has read for the guide, and what to open when something is missing. */
	static void progressionRead(List<Row> rows, dev.tige.coaltracker.progression.Match.Context cx, long now) {
		var o = cx.owned();
		rows.add(new Row.Title("What the mod has read"));
		rows.add(new Row.KeyValue("Armor and inventory", o.armorAt == 0 ? "join SkyBlock" : o.armor.size() + " armor pieces, " + o.inventory.size() + " items · live"));
		rows.add(new Row.KeyValue("Equipment", o.equipmentAt == 0 ? "open /equipment once" : o.equipment.size() + " pieces · " + ago(o.equipmentAt, now)));
		rows.add(new Row.KeyValue("Pets", o.petsAt == 0 ? (o.activePet.isEmpty() ? "open your pets menu once" : o.activePet + " out · open your pets menu for the rest") : o.pets.size() + " pets · " + ago(o.petsAt, now)));
		rows.add(new Row.KeyValue("Storage", cx.storage().size() + " SkyBlock items from Storage memory"));
		rows.add(new Row.KeyValue("Heart of the Mountain", o.hotmTier < 0 ? "open /hotm once" : "Tier " + o.hotmTier + " · " + ago(o.hotmAt, now)));
		StringBuilder pw = new StringBuilder();
		o.powder.forEach((k, v) -> pw.append(pw.isEmpty() ? "" : ", ").append(dev.tige.coaltracker.progression.Match.compact(v)).append(' ').append(dev.tige.coaltracker.progression.Guide.pretty(k)));
		rows.add(new Row.KeyValue("Powder", pw.isEmpty() ? "turn on the Powders tab widget" : pw.toString()));
		rows.add(new Row.KeyValue("Attributes", o.attributesAt == 0 ? "open the attributes menu once" : o.attributes.size() + " read · " + ago(o.attributesAt, now)));
		rows.add(new Row.KeyValue("Accessory Power", cx.mp() < 0 ? "open your Accessory Bag once" : cx.mp() + " AP"));
		rows.add(new Row.Note("The mod only reads what you open. It never opens a menu, clicks or sends anything for you.", Theme.MUTED));
	}

	/** Steps of the Accessory Power plan shown before "show all" (3.30.0). */
	static final int MP_PLAN_ROWS = 40;
	static boolean mpPlanAll = false;

	/** The Accessory Power target section (3.30.0, Tige's request of 2026-11-28): cheapest coins to reach a typed MP. */
	static void accessoryTarget(List<Row> rows, dev.tige.coaltracker.accessories.AccessoryCatalog cat, String profile,
										dev.tige.coaltracker.accessories.AccessoryStore.Bag bag, java.util.Set<String> owned, java.util.Set<String> recombed,
										dev.tige.coaltracker.economy.AuctionPrices ah, Double recombPrice,
										dev.tige.coaltracker.accessories.MissingList.Options opt, Actions actions) {
		var store = dev.tige.coaltracker.accessories.Accessories.STORE;
		int bagMp = dev.tige.coaltracker.accessories.MpPlan.currentMp(cat, owned, recombed);
		int typed = bag == null ? 0 : bag.mpOverride;
		int target = bag == null ? 0 : bag.mpTarget;
		int start = typed > 0 ? typed : bagMp;
		rows.add(new Row.Title("Accessory Power target"));
		rows.add(new Row.Buttons(List.of(
				new Row.Button(target > 0 ? "Change target" : "Set a target", () -> actions.editNumber("Accessory Power target", "Target AP", target, v -> {
					store.bagOrNew(profile).mpTarget = v;
					dev.tige.coaltracker.accessories.Accessories.saveSoon();
				})),
				new Row.Button(typed > 0 ? "Change my AP" : "Type my AP", () -> actions.editNumber("Your Accessory Power now", "Your AP (from the Accessory Bag menu)", typed, v -> {
					store.bagOrNew(profile).mpOverride = v;
					dev.tige.coaltracker.accessories.Accessories.saveSoon();
				})))));
		if (target <= 0) {
			rows.add(new Row.KeyValue("Your Accessory Power", (bag == null ? "§7–" : String.valueOf(start)) + (typed > 0 ? " (typed)" : " (added up from your bag)")));
			rows.add(new Row.Note("Set a target, like 1500, to see the cheapest coins to reach it: each step is the lowest coins per AP, counting recombs and tier upgrades.", Theme.MUTED));
			rows.add(new Row.Gap());
			return;
		}
		Config c = Mod.cfg;
		int slots = bag == null ? 0 : bag.bagSlots;
		double slotPrice = bag == null || bag.slotPrice <= 0 ? dev.tige.coaltracker.accessories.MpPlan.DEFAULT_SLOT_PRICE : bag.slotPrice;
		var ex = new dev.tige.coaltracker.accessories.MpPlan.Extras(c.accessoryPlanTopTierOnly, c.accessoryPlanSellOldTier, slots, slotPrice);
		var plan = dev.tige.coaltracker.accessories.MpPlan.plan(cat, owned, recombed, ah::lowestBin, recombPrice, opt, start, target, ex);
		rows.add(new Row.Cards(List.of(
				new Row.Card(typed > 0 ? "Your AP (typed)" : "Your AP", bag == null && typed <= 0 ? "–" : String.valueOf(start), Theme.TEXT),
				new Row.Card("Target", String.valueOf(target), Theme.ACCENT),
				new Row.Card("Still needed", start >= target ? "0" : "+" + (target - start), Theme.ACCENT),
				new Row.Card(plan.reached() ? "Cost to reach" : "Cost (can't reach)", plan.steps().isEmpty() ? (plan.reached() ? "0" : "–") : TextUtil.fmt(plan.cost()),
						plan.reached() ? Theme.GOOD : Theme.BAD))));
		double multNow = dev.tige.coaltracker.accessories.MpPlan.statMultiplier(start);
		int endAp = Math.max(start, plan.endMp());
		double multEnd = dev.tige.coaltracker.accessories.MpPlan.statMultiplier(endAp);
		String slotsText = slots <= 0 ? "not set" : plan.slotsBought() > 0 ? "buy " + plan.slotsBought() + " × +2" : plan.freeSlotsLeft() + " free after";
		rows.add(new Row.Cards(List.of(
				new Row.Card("Stat multiplier", String.format(java.util.Locale.ROOT, "%.1f → %.1f", multNow, multEnd), Theme.TEXT),
				new Row.Card("Stats from AP", multNow > 0 ? String.format(java.util.Locale.ROOT, "+%.1f%%", (multEnd / multNow - 1) * 100) : "–", Theme.ACCENT),
				new Row.Card("Tuning Points", "+" + (dev.tige.coaltracker.accessories.MpPlan.tuningPoints(endAp) - dev.tige.coaltracker.accessories.MpPlan.tuningPoints(start)), Theme.ACCENT),
				new Row.Card("Bag slots", slotsText, slots <= 0 ? Theme.MUTED : plan.slotsBought() > 0 ? Theme.BAD : Theme.TEXT))));
		rows.add(new Row.Buttons(List.of(
				new Row.Button(slots > 0 ? "Bag slots: " + slots : "Type my bag slots", () -> actions.editNumber("Accessory Bag slots", "Total slots (the 121 in 119/121; 0 = don't count slots)", slots, v -> {
					store.bagOrNew(profile).bagSlots = v;
					dev.tige.coaltracker.accessories.Accessories.saveSoon();
				})),
				new Row.Button("Jacobus +2 slots: " + TextUtil.fmt(slotPrice), () -> actions.editNumber("Jacobus price for +2 slots", "Coins (like 10m; 0 = the 10m maximum)", (int) slotPrice, v -> {
					store.bagOrNew(profile).slotPrice = v;
					dev.tige.coaltracker.accessories.Accessories.saveSoon();
				})))));
		rows.add(new Row.Toggle("Plan: highest tier only", c.accessoryPlanTopTierOnly, saving(() -> c.accessoryPlanTopTierOnly = !c.accessoryPlanTopTierOnly)));
		rows.add(new Row.Toggle("Plan: sell the old tier", c.accessoryPlanSellOldTier, saving(() -> c.accessoryPlanSellOldTier = !c.accessoryPlanSellOldTier)));
		rows.add(new Row.Note("Highest tier only: buy each accessory's top tier straight away instead of a lower one you would upgrade later. "
				+ "Sell the old tier: a new tier costs its price minus what the tier it replaces sells for on the AH (lowest BIN after AH fees).", Theme.MUTED));
		if (typed <= 0) rows.add(new Row.Note("Your AP is added up from your bag (best tier of each accessory, recombs counted). Abicase contacts aren't in it: use Type my AP if it differs from the game.", Theme.MUTED));
		if (start >= target) {
			rows.add(new Row.Note("You already have " + start + " AP, at or above the target.", Theme.GOOD));
		} else {
			if (plan.reached())
				rows.add(new Row.Note(plan.steps().size() + (plan.steps().size() == 1 ? " buy" : " buys") + " reach " + plan.endMp() + " AP for about " + TextUtil.fmt(plan.cost()) + " coins"
						+ (plan.slotCoins() > 0 ? ", " + TextUtil.fmt(plan.slotCoins()) + " of it for bag slots" : "")
						+ (plan.resale() > 0 ? ", after " + TextUtil.fmt(plan.resale()) + " back from selling old tiers" : "") + ".", Theme.GOOD));
			else
				rows.add(new Row.Note("Everything with a price only gets you to " + plan.endMp() + " AP (" + plan.stillNeeded() + " short)"
						+ (plan.steps().isEmpty() ? "." : ", for about " + TextUtil.fmt(plan.cost()) + " coins."), Theme.BAD));
			if (plan.dropped() > 0)
				rows.add(new Row.Note("Skipped " + plan.dropped() + (plan.dropped() == 1 ? " buy" : " buys") + " of a tier the plan would replace later: it buys the higher tier straight away.", Theme.MUTED));
			if (slots <= 0)
				rows.add(new Row.Note("Bag slots aren't counted yet. Type your total slots (the second number in the bag, like 121 in 119/121) so new accessories add Jacobus's slot price when the bag is full.", Theme.MUTED));
			if (plan.notCountedCount() > 0)
				rows.add(new Row.Note("Not counted: +" + plan.notCountedMp() + " AP from " + plan.notCountedCount() + (plan.notCountedCount() == 1 ? " accessory" : " accessories")
						+ " with no price (" + (opt.soulboundFree() ? "" : "soulbound or ") + "no Auction House listing). They are in the list below.", Theme.MUTED));
			if (!plan.steps().isEmpty()) {
				float[] edges = {0.56f, 0.66f, 0.79f, 0.9f, 1f};
				rows.add(new Row.Table(new String[]{"Step", "+AP", "Price", "Spent", "Total", "Stats"}, edges, true));
				int n = mpPlanAll ? plan.steps().size() : Math.min(MP_PLAN_ROWS, plan.steps().size());
				for (int i = 0; i < n; i++) {
					var st = plan.steps().get(i);
					var a = st.acc();
					String nm = a.name().length() > 22 ? a.name().substring(0, 21) + "…" : a.name();
					String name = st.recomb()
							? "§6R §r" + dev.tige.coaltracker.accessories.AccessoryCatalog.tierColor(st.tier()) + nm
							: dev.tige.coaltracker.accessories.AccessoryCatalog.tierColor(a.tier()) + nm + (st.upgradeFrom() != null ? " §7*" : "") + (st.slotCoins() > 0 ? " §e+2" : "");
					double gainPct = multNow > 0 ? (dev.tige.coaltracker.accessories.MpPlan.statMultiplier(st.mpAfter()) / multNow - 1) * 100 : 0;
					rows.add(new Row.Table(new String[]{"§7" + (i + 1) + ". §r" + name, "+" + st.mpGain(), st.price() == 0 ? "§afree" : TextUtil.fmt(st.price()),
							TextUtil.fmt(st.coinsAfter()), "§7" + st.mpAfter(), String.format(java.util.Locale.ROOT, "§7+%.1f%%", gainPct)}, edges, false));
				}
				if (plan.steps().size() > MP_PLAN_ROWS)
					rows.add(new Row.Buttons(List.of(new Row.Button(mpPlanAll ? "Show first " + MP_PLAN_ROWS : "Show all " + plan.steps().size() + " steps", () -> mpPlanAll = !mpPlanAll))));
				rows.add(new Row.Note("§6R§r = apply a Recombobulator 3000 to it. * = a higher tier of one you own (the old one stops counting). §e+2§r = the bag is full, so the price includes +2 slots from Jacobus. "
						+ "Spent = coins so far, Total = your AP after that step, Stats = how much more the AP stat multiplier gives than now (AP gives less the more you have). "
						+ "Prices move: it's an estimate from lowest BINs and the Recombobulator's Bazaar price. Follows the filters below (soulbound free, Rift, recombs, discontinued).", Theme.MUTED));
			}
		}
		rows.add(new Row.Gap());
	}

	static final java.util.Set<String> sackOpen = new java.util.HashSet<>();

	static List<Row> chests() {
		dev.tige.coaltracker.chests.ChestTracker t = dev.tige.coaltracker.chests.ChestLoot.TRACKER;
		Stats st = Mod.TRACKER.session;
		List<Row> rows = new ArrayList<>();
		long gem = t.powder("gemstone"), mith = t.powder("mithril"), gla = t.powder("glacite");
		dev.tige.coaltracker.chests.ChestValue.Result v = dev.tige.coaltracker.chests.ChestLoot.valued();
		rows.add(new Row.Cards(List.of(
				new Row.Card("Opened", TextUtil.fmt(t.opened()) + " / " + TextUtil.fmt(t.uncovered()), Theme.TEXT),
				new Row.Card("Chests/hr", TextUtil.fmt(st.perHour(t.opened())), Theme.TEXT),
				new Row.Card("Powder/hr", TextUtil.fmt(st.perHour(gem)), Theme.ACCENT),
				new Row.Card("Loot/hr", TextUtil.fmt(st.perHour(v.extra())), Theme.GOOD))));
		if (!t.hasData()) {
			rows.add(new Row.Note("No treasure chest yet this session. Mine in the Crystal Hollows and open the chests you uncover; their rewards show here.", Theme.MUTED));
			return rows;
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Powder from chests"));
		rows.add(new Row.KeyValue("Gemstone Powder", TextUtil.fmt(gem) + "  §7(" + TextUtil.fmt(st.perHour(gem)) + "/hr)"));
		if (mith > 0) rows.add(new Row.KeyValue("Mithril Powder", TextUtil.fmt(mith) + "  §7(" + TextUtil.fmt(st.perHour(mith)) + "/hr)"));
		if (gla > 0) rows.add(new Row.KeyValue("Glacite Powder", TextUtil.fmt(gla) + "  §7(" + TextUtil.fmt(st.perHour(gla)) + "/hr)"));
		if (t.opened() > 0) rows.add(new Row.KeyValue("Gemstone Powder per chest", TextUtil.fmt((double) gem / t.opened())));
		if (t.serendipity() > 0) rows.add(new Row.KeyValue("Chests doubled by Crystal Serendipity", TextUtil.fmt(t.serendipity())));
		rows.add(new Row.KeyValue("Chests left unopened", TextUtil.fmt(Math.max(0, t.uncovered() - t.opened()))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Profit"));
		rows.add(new Row.KeyValue("Chest loot (not counted elsewhere)", TextUtil.fmt(v.extra()) + "  §7(" + TextUtil.fmt(st.perHour(v.extra())) + "/hr)"));
		rows.add(new Row.KeyValue("Chest items already in the tracker", TextUtil.fmt(v.inTracker())));
		rows.add(new Row.KeyValue("Mining + chest loot per hour", TextUtil.fmt(st.perHour(st.coins + v.extra()))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Items from chests"));
		float[] edges = {0.62f, 0.8f, 1f};
		rows.add(new Row.Table(new String[]{"Item", "Amount", "Coins", "Price"}, edges, true));
		for (dev.tige.coaltracker.chests.ChestValue.Line l : v.lines()) {
			String name = (l.inTracker() ? "§7" : "") + l.name() + (l.inTracker() ? " (in tracker)" : "");
			rows.add(new Row.Table(new String[]{name, TextUtil.fmt(l.amount()), l.source() == null ? "§7–" : TextUtil.fmt(l.coins()), l.source() == null ? "§7no price" : l.source()}, edges, false));
		}
		rows.add(new Row.Note(priceNote() + ". Gemstones and other tracked materials from chests already count in the tracker (they go to your sacks), so they are listed but not added twice. Items with no Bazaar or NPC price use the last Auction House read, if any.", priceNoteColor()));
		rows.add(new Row.Note("Read from the chat lines Hypixel shows when a chest opens. Nothing is highlighted and the lockpick is all yours.", Theme.MUTED));
		return rows;
	}
}
