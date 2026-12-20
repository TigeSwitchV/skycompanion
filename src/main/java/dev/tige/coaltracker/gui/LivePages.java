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
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.SystemPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Utilities, buffs, rare drops, pets, gear, chests, dailies, calendar and mayor pages. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class LivePages {
	private LivePages() {}


	// ---- Buffs & Alerts (3.12.0: moved off the Utilities page so it shows for every skill) -------

	static List<Row> buffs(long now) {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Buffs: Booster Cookie, God Potion, Filet O' Fortune"));
		{
			dev.tige.coaltracker.buffs.BuffBook b = dev.tige.coaltracker.buffs.Buffs.BOOK;
			long cl = b.cookieLeft(now), gl = b.godLeft(now), fl = b.filetLeft(now);
			rows.add(new Row.KeyValue("Booster Cookie", switch (b.cookieState()) {
				case ACTIVE -> cl < 0 ? "§aActive" : "§a" + dev.tige.coaltracker.buffs.BuffText.shortTime(cl) + " left";
				case NOT_ACTIVE -> "§cNot active";
				case UNKNOWN -> "§7Not read yet (tab list footer)";
			}));
			rows.add(new Row.KeyValue("God Potion", gl < 0 ? "§7Not seen" : "§a" + dev.tige.coaltracker.buffs.BuffText.shortTime(gl) + " left"));
			rows.add(new Row.KeyValue("Filet O' Fortune", fl > 0 ? "§a" + (b.filetPrecise() ? "" : "~") + dev.tige.coaltracker.buffs.BuffText.shortTime(fl) + " left"
					: b.filetKnownOff() ? "§cNot active" : "§7Not seen (open /effects)"));
		}
		rows.add(settingsLink(SystemPages.TAB_NOTICES, "Cookie, God Potion and Filet warnings"));
		rows.add(new Row.Note("Cookie and God Potion come from the tab list footer; the Filet from the tab list or the /effects menu when you open it.", Theme.MUTED));

		priceAlerts(rows);
		return rows;
	}

	// ---- Wrong gear warning (3.17.0, idea G21) --------------------------------------------------

	static String gearMessage = "";

	/** Rare drop log page: which activity is shown (null = all), kept while the game runs. */
	/** The skill whose drops show: follows the sidebar skill switch since 3.77.0 (it had its own drop-down). */
	static String dropActivity() {
		dev.tige.coaltracker.data.Activity a = ProfitPages.activityOf(skillFilter());
		return a == null ? null : a.key;
	}
	static final long[] DROP_HIDE = {0, 100_000, 1_000_000, 10_000_000};
	static final long[] DROP_TOAST = {0, 100_000, 1_000_000, 10_000_000, -1};
	static final long[] DROP_SHOT = {1_000_000, 10_000_000, 50_000_000, 100_000_000};

	static String dropActLabel(String key) {
		if (key == null) return "All";
		if (key.equals(dev.tige.coaltracker.drops.DropLog.OTHER)) return "Other";
		return dev.tige.coaltracker.data.Activity.of(key).label;
	}

	static int indexOf(long[] values, long v, int fallback) {
		for (int i = 0; i < values.length; i++) if (values[i] == v) return i;
		return fallback;
	}

	/** Rare drop log (3.54.0, idea G23): RD1 every drop, RD2 by item, RD5 toast and screenshot settings. */
	static List<Row> rareDrops(long now) {
		List<Row> rows = new ArrayList<>();
		dev.tige.coaltracker.drops.DropLog log = dev.tige.coaltracker.drops.RareDrops.LOG;
		String profile = Mod.PROFILE.currentId();
		List<dev.tige.coaltracker.drops.DropLog.Entry> shown;
		List<dev.tige.coaltracker.drops.DropLog.ItemStat> items;
		List<dev.tige.coaltracker.drops.DropLog.Entry> all;
		synchronized (log) {
			shown = log.view(profile, dropActivity(), Mod.cfg.rareDropHideUnder);
			all = log.view(profile, dropActivity(), 0);
			items = log.byItem(profile, dropActivity());
		}
		double total = 0;
		dev.tige.coaltracker.drops.DropLog.Entry best = null;
		long today = 0;
		long dayStart = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
		for (dev.tige.coaltracker.drops.DropLog.Entry e : all) {
			if (e.value > 0) total += e.value;
			if (e.value > 0 && (best == null || e.value > best.value)) best = e;
			if (!e.old && e.at >= dayStart) today++;
		}
		rows.add(new Row.Cards(List.of(
				new Row.Card("Drops logged", TextUtil.fmt(all.size()), Theme.TEXT),
				new Row.Card("Worth", total > 0 ? TextUtil.fmt(total) : "–", Theme.ACCENT),
				new Row.Card("Today", TextUtil.fmt(today), Theme.TEXT))));
		if (best != null) rows.add(new Row.KeyValue("Best drop", best.item + " §6" + TextUtil.fmt(best.value)));

		rows.add(new Row.Dropdown("Hide drops under", List.of("Show all", "100k", "1M", "10M"), indexOf(DROP_HIDE, Mod.cfg.rareDropHideUnder, 0),
				saving(i -> Mod.cfg.rareDropHideUnder = DROP_HIDE[i])));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Every drop"));
		float[] edges = {0.22f, 0.58f, 0.70f, 0.80f, 1f};
		rows.add(new Row.Table(new String[]{"When", "Drop", "Skill", "Value", "Since last"}, edges, true));
		java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm a", java.util.Locale.ENGLISH);
		int n = 0;
		for (dev.tige.coaltracker.drops.DropLog.Entry e : shown) {
			if (++n > 200) {
				rows.add(new Row.Note("Showing the newest 200. Older ones are kept in rare-drops.json.", Theme.MUTED));
				break;
			}
			String name = dev.tige.coaltracker.drops.RareDrops.rarityColor(e.rarity) + (e.count > 1 ? e.count + "x " : "") + e.item
					+ (e.magicFind >= 0 ? " §7(" + TextUtil.fmt(e.magicFind) + " MF)" : "");
			rows.add(new Row.Table(new String[]{
					(e.old ? "§7~" : "") + fmt.format(java.time.Instant.ofEpochMilli(e.at).atZone(java.time.ZoneId.systemDefault())),
					name, dropActLabel(e.activity),
					e.value > 0 ? "§6" + TextUtil.fmt(e.value) : "§7–",
					"§7" + dev.tige.coaltracker.drops.RareDrops.sinceText(e).replace(" since last", "")}, edges, false));
		}
		if (shown.isEmpty()) rows.add(new Row.Note(all.isEmpty()
				? "None yet. Every RARE, VERY RARE, CRAZY RARE, INSANE, RNGesus and PET DROP line is logged here, from any skill."
				: "Every drop here is under the value you hide.", Theme.MUTED));

		if (!items.isEmpty()) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title("By item"));
			float[] e2 = {0.46f, 0.58f, 0.76f, 1f};
			rows.add(new Row.Table(new String[]{"Item", "Drops", "Worth", "Average since last"}, e2, true));
			int k = 0;
			for (dev.tige.coaltracker.drops.DropLog.ItemStat st : items) {
				if (++k > 40) break;
				rows.add(new Row.Table(new String[]{st.item(), TextUtil.fmt(st.drops()), st.value() > 0 ? "§6" + TextUtil.fmt(st.value()) : "§7–",
						st.avgSince() >= 0 && st.unit() != null ? TextUtil.fmt(Math.round(st.avgSince())) + " " + st.unit() : "§7–"}, e2, false));
			}
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Notices"));
		rows.add(settingsLink(SystemPages.TAB_NOTICES, "Drop toasts and screenshots"));
		rows.add(new Row.Note("Value is the price when the drop happened. \"Since last\" counts bosses (slayer), sea creatures (fishing), burrows (Diana), runs (dungeons), blocks (mining) or logs (foraging) since your last drop of the same item, from 3.54.0 on. Drops outside a tracked skill show the time since the last one. Unpriced drops (most pets) show –; their toast still shows unless they are plain RARE drops. ~ marks drops copied from older sessions.", Theme.MUTED));
		return rows;
	}

	/** Pet tracker (3.38.0, idea G7): PT1 live pet, PT2 time per pet, PT3 level-ups. */
	static List<Row> pets(long now) {
		List<Row> rows = new ArrayList<>();
		dev.tige.coaltracker.pets.PetTracker t = dev.tige.coaltracker.pets.Pets.TRACKER;
		String profile = dev.tige.coaltracker.pets.Pets.profile();
		dev.tige.coaltracker.pets.PetText.Reading r = t.current();
		dev.tige.coaltracker.pets.PetLevels.Rarity rar = t.rarity();
		boolean max = t.currentMax();
		rows.add(new Row.Cards(List.of(
				new Row.Card("Pet out", r == null ? "none" : r.name(), Theme.TEXT),
				new Row.Card("Level", r == null ? "–" : r.level() + (max ? " (max)" : "") + (rar == null ? "" : " " + rar.label()), max ? Theme.GOOD : Theme.ACCENT),
				new Row.Card("XP/hr", max ? "MAX" : dev.tige.coaltracker.pets.Pets.rate(), Theme.ACCENT))));
		if (r != null && !max) {
			rows.add(new Row.Cards(List.of(
					new Row.Card("Next level in", dev.tige.coaltracker.pets.Pets.eta(t.msFor(t.xpToNext())), Theme.TEXT),
					new Row.Card("XP to next", t.xpToNext() < 0 ? "–" : TextUtil.fmt(t.xpToNext()), Theme.TEXT),
					new Row.Card("Max (Lvl " + dev.tige.coaltracker.pets.PetLevels.maxLevel(r.name()) + ") in", dev.tige.coaltracker.pets.Pets.eta(t.msFor(t.xpToMax())), Theme.TEXT))));
			double f = t.levelFraction();
			if (f >= 0) rows.add(new Row.Bar("Level " + r.level() + " to " + (r.level() + 1), String.format(java.util.Locale.ROOT, "%.1f%%", f * 100),
					new double[]{f}, new int[]{Theme.GOOD}));
		}
		if (r == null) rows.add(new Row.Note("No pet line in the tab list. Summon a pet and keep the Pet tab widget on (/tab).", Theme.MUTED));
		else if (!max && !r.hasXp()) rows.add(new Row.Note("The tab list shows your pet but no XP line. Turn on the XP line of the Pet widget in /tab.", Theme.MUTED));
		rows.add(new Row.Note("XP/hr is over the last 10 minutes, from the XP line under your pet in the tab list. Times assume you keep that rate.", Theme.MUTED));

		rows.addAll(katRows(now, r, rar));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("This session"));
		java.util.Map<String, dev.tige.coaltracker.pets.PetTracker.SessionStat> ses = t.sessionStats();
		float[] e3 = {0.70f, 1f};
		rows.add(new Row.Table(new String[]{"Pet", "Time out", "XP gained"}, e3, true));
		for (java.util.Map.Entry<String, dev.tige.coaltracker.pets.PetTracker.SessionStat> e : ses.entrySet())
			rows.add(new Row.Table(new String[]{e.getKey(), TextUtil.time(e.getValue().ms), e.getValue().xp > 0 ? TextUtil.fmt(e.getValue().xp) : "–"}, e3, false));
		if (ses.isEmpty()) rows.add(new Row.Note("Counts while a session is running.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("All time on this profile"));
		float[] edges = {0.40f, 0.85f, 1f};
		rows.add(new Row.Table(new String[]{"Pet", "Time out", "Used most for", "XP gained"}, edges, true));
		List<java.util.Map.Entry<String, dev.tige.coaltracker.pets.PetTracker.PetStat>> all = t.pets(profile);
		for (java.util.Map.Entry<String, dev.tige.coaltracker.pets.PetTracker.PetStat> e : all) {
			dev.tige.coaltracker.pets.PetTracker.PetStat st = e.getValue();
			List<java.util.Map.Entry<String, Long>> split = new ArrayList<>(st.msBy.entrySet());
			split.sort((x, y) -> Long.compare(y.getValue(), x.getValue()));
			StringBuilder used = new StringBuilder();
			for (int i = 0; i < Math.min(2, split.size()); i++) {
				if (split.get(i).getValue() < 60_000L) continue;
				if (used.length() > 0) used.append(", ");
				String k = split.get(i).getKey();
				used.append(k.equals(dev.tige.coaltracker.pets.PetTracker.OTHER) ? "Other" : dev.tige.coaltracker.data.Activity.of(k).label).append(" ").append(petHours(split.get(i).getValue()));
			}
			rows.add(new Row.Table(new String[]{e.getKey() + " §7Lvl " + st.level, petHours(st.totalMs()), used.length() == 0 ? "–" : used.toString(),
					st.xp > 0 ? TextUtil.fmt(st.xp) : "–"}, edges, false));
		}
		if (all.isEmpty()) rows.add(new Row.Note("Nothing yet. Time counts from 3.38.0 on.", Theme.MUTED));
		rows.add(new Row.Note("Skill columns count time while that skill's session runs. Other is time on SkyBlock with no session running.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Level-ups"));
		List<dev.tige.coaltracker.pets.PetTracker.LevelUpEntry> ups = t.levelUps(profile);
		float[] e2 = {0.55f, 1f};
		rows.add(new Row.Table(new String[]{"When", "Pet", "Level"}, e2, true));
		java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("MMM d, h:mm a", java.util.Locale.ENGLISH);
		int shown = 0;
		for (dev.tige.coaltracker.pets.PetTracker.LevelUpEntry u : ups) {
			if (++shown > 50) break;
			rows.add(new Row.Table(new String[]{fmt.format(java.time.Instant.ofEpochMilli(u.at()).atZone(java.time.ZoneId.systemDefault())), u.pet(), String.valueOf(u.level())}, e2, false));
		}
		if (ups.isEmpty()) rows.add(new Row.Note("None yet.", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Note("The \"Pet\" HUD card is off by default: switch it on in Settings → HUD (or the HUD editor). It hides while your pet is max level.", Theme.MUTED));
		return rows;
	}

	/** Pet upgrade at Kat (4.0.0-beta.33, idea G40): the pet with her and what the pet you have out would cost. */
	static List<Row> katRows(long now, dev.tige.coaltracker.pets.PetText.Reading out, dev.tige.coaltracker.pets.PetLevels.Rarity rar) {
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Pet upgrade at Kat"));
		dev.tige.coaltracker.pets.KatBook.Care c = dev.tige.coaltracker.pets.PetUpgrades.care();
		if (c == null) {
			rows.add(new Row.Note("No pet with Kat. Give her one in the Hub's Pet Care (or call her on the Abiphone) and the time she gives shows here.", Theme.MUTED));
		} else {
			boolean about = c.estimate || c.unitMs >= 3_600_000L;
			String when, at;
			int color;
			if (c.readyAt <= 0) {
				when = "not known";
				at = "–";
				color = Theme.MUTED;
			} else if (c.ready(now)) {
				when = "Ready";
				at = "pick it up";
				color = Theme.GOOD;
			} else {
				when = (about ? "~" : "") + dev.tige.coaltracker.calendar.EventCalendar.shortTime(c.readyAt - now);
				at = dev.tige.coaltracker.calendar.EventCalendar.localTime(c.readyAt, now);
				color = Theme.TEXT;
			}
			rows.add(new Row.Cards(List.of(
					new Row.Card("With Kat", c.label(), Theme.ACCENT),
					new Row.Card("Ready in", when, color),
					new Row.Card("Ready at", at, Theme.TEXT))));
			String src = switch (c.source) {
				case "menu" -> "Kat's menu";
				case "flower" -> "a Kat Flower or Bouquet (1 or 5 days off, from the wiki)";
				default -> "Kat's chat";
			};
			if (c.readAt > 0) rows.add(new Row.Note("From " + src + ", " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(now - c.readAt) + " ago."
					+ (about && !c.estimate ? " Kat gave the time in whole hours or days, so it may be a little early or late." : "")
					+ " Talk to Kat again to update it.", Theme.MUTED));
			else rows.add(new Row.Note("Kat hasn't said when it is ready yet. Talk to her once and the time shows here.", Theme.MUTED));
		}

		if (out != null) {
			dev.tige.coaltracker.itemlist.ItemRepo repo = dev.tige.coaltracker.itemlist.ItemList.repo();
			dev.tige.coaltracker.pets.KatCost.Cost cost = rar == null ? null : dev.tige.coaltracker.pets.KatCost.next(repo, out.name(), rar, out.level(), id -> {
				dev.tige.coaltracker.economy.BazaarPrices.Quote q = Mod.PRICES.bazaar.quote(id);
				return q == null ? Double.NaN : q.buy();
			});
			if (cost != null) {
				rows.add(new Row.Gap());
				rows.add(new Row.Title("Next rarity for " + out.name() + ": " + cost.from().label() + " to " + cost.to().label()));
				float[] edges = {0.55f, 0.75f, 1f};
				rows.add(new Row.Table(new String[]{"Cost", "Amount", "Bazaar buy"}, edges, true));
				for (dev.tige.coaltracker.pets.KatCost.Part p : cost.items())
					rows.add(new Row.Table(new String[]{p.name(), TextUtil.fmt(p.amount()),
							p.priced() ? "§6" + TextUtil.fmt(p.each() * p.amount()) : "§7no price"}, edges, false));
				if (cost.baseCoins() > 0) {
					String off = cost.coins() < cost.baseCoins() ? " §7(" + Math.round(dev.tige.coaltracker.pets.KatCost.discount(out.level()) * 1000) / 10.0 + "% off at level " + out.level() + ")" : "";
					rows.add(new Row.Table(new String[]{"Coins" + off, "", "§6" + TextUtil.fmt(cost.coins())}, edges, false));
				}
				rows.add(new Row.Table(new String[]{"§fTotal", "", "§6" + TextUtil.fmt(cost.total()) + (cost.complete() ? "" : " §7+ unpriced")}, edges, false));
				if (cost.seconds() > 0) rows.add(new Row.KeyValue("Wait at Kat", dev.tige.coaltracker.calendar.EventCalendar.shortTime(cost.seconds() * 1000L)
						+ " §7(less with a Kat Flower, Bouquet or Kiwi Shard)"));
				rows.add(new Row.Note("From the NEU item list's Kat recipes, priced at today's Bazaar buy price. Kat's own menu has the final word.", Theme.MUTED));
			} else if (rar != null && repo.size() == 0) {
				rows.add(new Row.Note("Kat's cost for " + out.name() + " shows once the item list has loaded.", Theme.MUTED));
			} else if (rar != null) {
				rows.add(new Row.Note("The item list has no Kat upgrade for " + rar.label() + " " + out.name() + ": it may be its top rarity, or Kat can't upgrade it.", Theme.MUTED));
			}
		}
		rows.add(settingsLink(SystemPages.TAB_NOTICES, "Pet upgrade ready notice"));
		return rows;
	}

	/** "12.5h", "40m" or "–". */
	static String petHours(long ms) {
		if (ms <= 0) return "–";
		if (ms < 3_600_000L) return Math.max(1, ms / 60_000L) + "m";
		return String.format(java.util.Locale.ROOT, "%.1fh", ms / 3_600_000.0);
	}

	static List<Row> wrongGear() {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		String profile = Mod.PROFILE.currentId();
		rows.add(new Row.Title("Wrong gear warning"));
		rows.add(new Row.Note("On a skill's first block, cast or log, the mod checks what you wear. With saved gear for that skill it compares", Theme.MUTED));
		rows.add(new Row.Note("with the closest saved set; without, it warns about items whose stats only boost another skill. Nothing is ever swapped.", Theme.MUTED));
		rows.add(new Row.Toggle("Also show a short on-screen title", cfg.gearWarnTitle, saving(() -> cfg.gearWarnTitle = !cfg.gearWarnTitle)));
		if (!gearMessage.isEmpty()) rows.add(new Row.Note(gearMessage, Theme.ACCENT));
		Group f = skillFilter();
		for (dev.tige.coaltracker.data.Activity a : dev.tige.coaltracker.data.Activity.values()) {
			if (f != null && !f.name().equals(a.name())) continue;
			rows.add(new Row.Gap());
			rows.add(new Row.Title(a.label));
			rows.add(new Row.Toggle("Warn when my " + a.label + " gear is wrong", dev.tige.coaltracker.gear.Gear.enabled(a),
					saving(() -> dev.tige.coaltracker.gear.Gear.toggle(a))));
			List<dev.tige.coaltracker.gear.GearCheck.Saved> sets = dev.tige.coaltracker.gear.Gear.STORE.sets(profile, a);
			if (sets.isEmpty()) rows.add(new Row.Note("No saved " + a.label + " gear: the automatic rule is used.", Theme.MUTED));
			List<Row.Button> forget = new ArrayList<>();
			for (int i = 0; i < sets.size(); i++) {
				rows.add(new Row.KeyValue("Set " + (i + 1), gearSummary(sets.get(i).pieces())));
				int index = i;
				forget.add(new Row.Button("Forget set " + (i + 1), () -> {
					dev.tige.coaltracker.gear.Gear.forget(a, index);
					gearMessage = "Forgot " + a.label + " set " + (index + 1) + ".";
				}));
			}
			rows.add(new Row.Buttons(List.of(new Row.Button("Save what I'm wearing as " + a.label + " gear",
					() -> gearMessage = dev.tige.coaltracker.gear.Gear.saveCurrent(a)))));
			if (!forget.isEmpty()) rows.add(new Row.Buttons(forget));
			// Loadout awareness (3.84.0): Hypixel loadouts marked as right are checked by name instead of every piece.
			List<String> exp = dev.tige.coaltracker.loadout.Loadouts.STORE.expected(profile, a);
			rows.add(new Row.KeyValue("Right loadouts", exp.isEmpty() ? "§7none marked: the pieces are checked" : String.join(", ", exp)));
			List<Row.Button> lb = new ArrayList<>();
			String hyp = dev.tige.coaltracker.loadout.Loadouts.hypixelNow();
			if (hyp != null && !exp.contains(hyp)) lb.add(new Row.Button("Mark loadout " + hyp + " as right for " + a.label,
					() -> gearMessage = dev.tige.coaltracker.loadout.Loadouts.expectCurrent(a)));
			for (String n : exp) lb.add(new Row.Button("Unmark " + n, () -> {
				dev.tige.coaltracker.loadout.Loadouts.forgetExpected(a, n);
				gearMessage = "Unmarked loadout " + n + " for " + a.label + ".";
			}));
			if (!lb.isEmpty()) rows.add(new Row.Buttons(lb));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Wearing now"));
		var lp = dev.tige.coaltracker.loadout.Loadouts.now();
		rows.add(new Row.KeyValue("Loadout", lp == null ? "§7not known (swap loadout, open /loadout, or wear a saved set)"
				: lp.name() + (lp.source() == dev.tige.coaltracker.loadout.LoadoutName.Source.HYPIXEL ? " §7(Hypixel loadout)" : " §7(matches saved gear)")));
		var worn = dev.tige.coaltracker.gear.Gear.wornNow();
		for (String slot : dev.tige.coaltracker.gear.GearCheck.SLOTS) {
			var pc = worn.get(slot);
			String label = Character.toUpperCase(slot.charAt(0)) + slot.substring(1);
			if (pc == null) {
				rows.add(new Row.KeyValue(label, slot.equals(dev.tige.coaltracker.gear.GearCheck.PET) ? "§7not known (tab list Pet widget)" : "§7not known (open /equipment)"));
				continue;
			}
			String skills = pc.skills().isEmpty() ? "" : " §7(" + String.join(", ", pc.skills().stream().map(s -> s.label).toList()) + ")";
			rows.add(new Row.KeyValue(label, (pc.isEmpty() ? "§7nothing" : pc.name()) + skills));
		}
		String last = dev.tige.coaltracker.gear.Gear.lastWarning();
		if (!last.isEmpty()) rows.add(new Row.Note("Last warning: " + last, Theme.MUTED));
		return rows;
	}

	static String gearSummary(java.util.Map<String, dev.tige.coaltracker.gear.GearCheck.Piece> pieces) {
		List<String> names = new ArrayList<>();
		for (String slot : dev.tige.coaltracker.gear.GearCheck.SLOTS) {
			var pc = pieces.get(slot);
			if (pc == null || pc.isEmpty()) continue;
			names.add(slot.equals(dev.tige.coaltracker.gear.GearCheck.PET) ? "pet " + pc.name() : pc.name());
		}
		String s = String.join(", ", names);
		return s.length() > 90 ? s.substring(0, 87) + "..." : s;
	}

	/** Trophy Fish page: show only fish with a tier still missing. */
	static boolean trophyMissingOnly = false;

	static List<Row> trophyFish(long now) {
		List<Row> rows = new ArrayList<>();
		String p = dev.tige.coaltracker.fishing.FishingLuck.profile();
		dev.tige.coaltracker.fishing.FishingBook book = dev.tige.coaltracker.fishing.FishingLuck.BOOK;
		List<dev.tige.coaltracker.fishing.FishingBook.TrophyRow> all = book.trophies(p);
		int owned = book.tiersOwned(p), complete = 0, diamonds = 0;
		for (var r : all) {
			if (r.has(dev.tige.coaltracker.fishing.TrophyFish.Tier.DIAMOND)) diamonds++;
			boolean full = true;
			for (long c : r.counts()) full &= c > 0;
			if (full) complete++;
		}
		long read = book.odgerReadAt(p);
		rows.add(new Row.Cards(List.of(
				new Row.Card("Tiers owned", owned + " / 72", Theme.ACCENT),
				new Row.Card("Fish complete", complete + " / 18", complete == 18 ? Theme.GOOD : Theme.TEXT),
				new Row.Card("Diamonds", diamonds + " / 18", Theme.BLUE),
				new Row.Card("Odger read", read == 0 ? "never" : dev.tige.coaltracker.fishing.FishingLuck.ago(read, now), read == 0 ? Theme.BAD : Theme.MUTED))));
		if (read == 0) rows.add(new Row.Note("Open Odger's Trophy Fish menu once (Crimson Isle, or his Abiphone contact) so the page knows what you caught before. Until then it only counts catches from now on.", Theme.WARN));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Your trophy fish (counts per tier)"));
		float[] edges = {0.42f, 0.53f, 0.63f, 0.79f, 1f};
		rows.add(new Row.Table(new String[]{"Fish", "Bronze", "Silver", "§6Gold", "§bDiamond", "Since G · D"}, edges, true));
		int shown = 0;
		for (var r : all) {
			boolean full = true;
			for (long c : r.counts()) full &= c > 0;
			if (trophyMissingOnly && full) continue;
			shown++;
			String[] cells = new String[6];
			cells[0] = (full ? "§a" : r.total() == 0 ? "§7" : "§f") + r.fish();
			for (int i = 0; i < 4; i++) cells[i + 1] = r.counts()[i] > 0 ? "§f" + TextUtil.fmt(r.counts()[i]) : "§c✖";
			cells[5] = "§7" + since(r, 2) + " · " + since(r, 3);
			rows.add(new Row.Table(cells, edges, false));
		}
		if (shown == 0) rows.add(new Row.Note("Every fish has every tier. Well done.", Theme.GOOD));
		rows.add(new Row.Toggle("Show only fish with a tier missing", trophyMissingOnly, () -> trophyMissingOnly = !trophyMissingOnly));
		rows.add(new Row.Note("Counts come from Odger's menu when you open it, plus every TROPHY FISH line in chat since. \"Since G · D\" counts your catches of that fish since its last Gold and since its last Diamond, "
				+ "from when this version was installed; \"+\" means it has not happened since then, so the real number may be higher.", Theme.MUTED));
		return rows;
	}

	static List<Row> calendar(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		dev.tige.coaltracker.calendar.Schedule.Office office = dev.tige.coaltracker.calendar.EventCalendar.office();
		List<dev.tige.coaltracker.calendar.Schedule.Occurrence> list = dev.tige.coaltracker.calendar.Schedule.upcoming(now, office);
		long day = dev.tige.coaltracker.calendar.SkyblockClock.day(now);
		long nextFire = Long.MAX_VALUE;
		for (dev.tige.coaltracker.calendar.SbEvent e : dev.tige.coaltracker.calendar.SbEvent.values()) {
			Integer lead = cfg.eventLeads.get(e.name());
			if (lead == null || e.wholeTerm()) continue;
			for (dev.tige.coaltracker.calendar.Schedule.Occurrence o : dev.tige.coaltracker.calendar.Schedule.nextN(e, now, office, 2)) {
				long fire = o.start() - lead * 60_000L;
				if (fire > now) {
					nextFire = Math.min(nextFire, fire);
					break;
				}
			}
		}
		boolean known = office.known(now);
		rows.addAll(mayorPerks(now));
		rows.add(new Row.Gap());
		rows.add(new Row.Cards(List.of(
				new Row.Card(dev.tige.coaltracker.calendar.SkyblockClock.MONTHS[dev.tige.coaltracker.calendar.SkyblockClock.month(day) - 1].replace("Early ", "E. ").replace("Late ", "L. ") + " "
						+ dev.tige.coaltracker.calendar.SkyblockClock.dayOfMonth(day), dev.tige.coaltracker.calendar.SkyblockClock.clock(now), Theme.TEXT),
				new Row.Card("Mayor", known ? (office.mayor() == null ? "?" : office.mayor()) : "–", Theme.ACCENT),
				new Row.Card("Minister", known ? (office.minister() == null ? "?" : office.minister()) : "–", Theme.TEXT),
				new Row.Card("Next reminder", nextFire == Long.MAX_VALUE ? "–" : dev.tige.coaltracker.calendar.EventCalendar.shortTime(nextFire - now), Theme.TEXT))));
		if (!known) rows.add(new Row.Note("Mayor not read this term yet: join SkyBlock and the tab list shows it.", Theme.MUTED));
		rows.addAll(resets(now));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Coming up"));
		float[] edges = {1f};
		rows.add(new Row.Table(new String[]{"Event", "When"}, edges, true));
		for (dev.tige.coaltracker.calendar.Schedule.Occurrence o : list) {
			boolean bell = cfg.eventLeads.containsKey(o.event().name()) && !o.event().wholeTerm();
			rows.add(new Row.Table(new String[]{(bell ? "§e● §f" : "§8○ §f") + dev.tige.coaltracker.calendar.EventCalendar.describe(o, now),
					"§7" + dev.tige.coaltracker.calendar.EventCalendar.when(o, now)}, edges, false));
		}
		List<dev.tige.coaltracker.calendar.Schedule.Occurrence> jacob = dev.tige.coaltracker.calendar.Schedule.nextN(dev.tige.coaltracker.calendar.SbEvent.JACOB, now, office, 6);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Next Jacob's contests"));
		for (dev.tige.coaltracker.calendar.Schedule.Occurrence o : jacob) {
			List<String> crops = dev.tige.coaltracker.calendar.EventCalendar.JACOB.crops(dev.tige.coaltracker.calendar.SkyblockClock.day(o.start()));
			rows.add(new Row.Table(new String[]{crops.isEmpty() ? "§7crops not known yet" : "§f" + String.join(", ", crops),
					"§7" + dev.tige.coaltracker.calendar.EventCalendar.when(o, now)}, edges, false));
		}
		rows.add(new Row.Note("Crops come from the Jacob's Contest lines of the tab list (Garden) and from the Calendar or Jacob's menu when you open them.", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Chat reminders"));
		List<String> leadNames = new ArrayList<>();
		for (int m : dev.tige.coaltracker.calendar.Reminders.LEADS) leadNames.add(dev.tige.coaltracker.calendar.Reminders.leadLabel(m));
		for (dev.tige.coaltracker.calendar.SbEvent e : dev.tige.coaltracker.calendar.SbEvent.values()) {
			if (e.wholeTerm()) continue;
			rows.add(new Row.Dropdown(e.fullLabel(), leadNames, dev.tige.coaltracker.calendar.Reminders.leadIndex(cfg.eventLeads.get(e.name())), saving(i -> {
				int m = dev.tige.coaltracker.calendar.Reminders.LEADS[i];
				if (m < 0) cfg.eventLeads.remove(e.name());
				else cfg.eventLeads.put(e.name(), m);
				dev.tige.coaltracker.calendar.EventCalendar.save();
			})));
		}
		rows.add(new Row.Note("Mining Fiesta, Mythological Ritual and Carnival run the whole term of their mayor, so they are listed above but have no reminder.", Theme.MUTED));
		rows.add(new Row.Note("Times come from the SkyBlock clock, nothing is fetched. Mayor events count only while the tab list showed that mayor (or minister) this term; a \"?\" means it has not been read yet. Reminders show only while you are on SkyBlock.", Theme.MUTED));
		return rows;
	}

	/** Reset clock block on the Calendar page (4.0.0-beta.7, idea G36). */
	static List<Row> resets(long now) {
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Resets"));
		float[] edges = {0.45f, 1f};
		rows.add(new Row.Table(new String[]{"Reset", "What", "When"}, edges, true));
		for (dev.tige.coaltracker.calendar.Resets.Reset r : upcomingResets(now))
			rows.add(new Row.Table(new String[]{"§f" + r.kind().label, "§7" + r.note(),
					"§7in " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(r.at() - now) + " §8" + dev.tige.coaltracker.calendar.EventCalendar.localTime(r.at(), now)}, edges, false));
		rows.add(new Row.Note("The daily reset is midnight US Eastern. The cookie line shows once the tab list gives its time left. The pet upgrade line shows while Kat has a pet and has said when it is ready. The free Rift infusion and Experimentation Table charges run on your own timers, so they are not listed yet.", Theme.MUTED));
		return rows;
	}

	/** The Resets list with the pet at Kat (G40), for the Calendar block and the Home card. */
	static List<dev.tige.coaltracker.calendar.Resets.Reset> upcomingResets(long now) {
		dev.tige.coaltracker.pets.KatBook.Care kat = dev.tige.coaltracker.pets.PetUpgrades.care();
		return dev.tige.coaltracker.calendar.Resets.upcoming(now, dev.tige.coaltracker.buffs.Buffs.BOOK.cookieLeft(now),
				kat == null ? -1 : kat.readyAt, kat == null ? null : kat.label() + (kat.estimate || kat.unitMs >= 3_600_000L ? " (about)" : ""));
	}

	/** Mayor perks block at the top of the Calendar page (3.42.0, idea G29). */
	static List<Row> mayorPerks(long now) {
		List<Row> rows = new ArrayList<>();
		Config cfg = Mod.cfg;
		dev.tige.coaltracker.mayor.Mayors.Shown s = dev.tige.coaltracker.mayor.Mayors.shown(now);
		String skill = cfg.menuSkill;
		rows.add(new Row.Title("Mayor perks"));
		if (s.mayor() == null) {
			rows.add(new Row.Note(cfg.mayorOnline ? "Not read yet: join SkyBlock and the election data is read within a few seconds." : "Election data is off below, and the tab list has not shown the mayor this term yet.", Theme.MUTED));
		} else {
			float[] edges = {0.70f, 1f};
			rows.add(new Row.Table(new String[]{"Mayor " + s.mayor() + (dev.tige.coaltracker.mayor.PerkBook.special(s.mayor()) ? " (special)" : ""), "Helps", ""}, edges, true));
			int hidden = 0;
			for (dev.tige.coaltracker.mayor.ElectionData.ActivePerk p : s.mayorPerks()) {
				if (!dev.tige.coaltracker.mayor.PerkBook.forSkill(dev.tige.coaltracker.mayor.Mayors.withTags(p), skill)) {
					hidden++;
					continue;
				}
				perkRows(rows, p, edges, "§e● §f");
			}
			if (!s.exact()) rows.add(new Row.Note("These are every perk " + s.mayor() + " can have; which ones won this term is not known until the election data is read.", Theme.WARN));
			if (s.minister() != null) {
				dev.tige.coaltracker.mayor.ElectionData.ActivePerk mp = s.ministerPerk();
				rows.add(new Row.Table(new String[]{"Minister " + s.minister(), "Helps", ""}, edges, true));
				if (mp == null) rows.add(new Row.Table(new String[]{"§7one perk, not known yet", "", ""}, edges, false));
				else if (dev.tige.coaltracker.mayor.PerkBook.forSkill(dev.tige.coaltracker.mayor.Mayors.withTags(mp), skill)) perkRows(rows, mp, edges, "§b● §f");
				else hidden++;
			}
			if (hidden > 0) rows.add(new Row.Note(hidden + " perk" + (hidden == 1 ? "" : "s") + " for other skills hidden by the skill switch (pick All skills to see every perk).", Theme.MUTED));
		}
		dev.tige.coaltracker.mayor.ElectionData.Election e = dev.tige.coaltracker.mayor.Mayors.election();
		if (e.runningYear() > 0 && !e.running().isEmpty() && now < e.runningEnds()) {
			rows.add(new Row.Gap());
			rows.add(new Row.Title("Election for year " + (e.runningYear() + 1) + " · ends in " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(e.runningEnds() - now)));
			long total = Math.max(1, e.runningVotes());
			float[] edges = {0.58f, 0.74f, 1f};
			rows.add(new Row.Table(new String[]{"Candidate", "Votes", "Share", ""}, edges, true));
			for (dev.tige.coaltracker.mayor.ElectionData.Candidate c : e.runningByVotes()) {
				StringBuilder perks = new StringBuilder();
				for (dev.tige.coaltracker.mayor.ElectionData.ActivePerk p : c.perks()) {
					if (perks.length() > 0) perks.append(", ");
					perks.append(p.minister() ? "§b" + p.name() + "§7" : p.name());
				}
				rows.add(new Row.Table(new String[]{"§f" + c.name() + (dev.tige.coaltracker.mayor.PerkBook.special(c.name()) ? " §d(special)" : ""),
						"§7" + String.format(java.util.Locale.ROOT, "%,d", c.votes()), "§f" + Math.round(c.votes() * 100.0 / total) + "%", ""}, edges, false));
				rows.add(new Row.Note("   " + perks, Theme.MUTED));
			}
			rows.add(new Row.Note("Votes are live from Hypixel at the last read. The winner gets all their perks; the runner-up becomes minister with the perk in blue.", Theme.MUTED));
		}
		rows.add(settingsLink(SystemPages.TAB_CONNECTIONS, "Election data"));
		rows.add(settingsLink(SystemPages.TAB_HUD, "Where the Mayor card shows"));
		long at = dev.tige.coaltracker.mayor.Mayors.fetchedAt();
		String err = dev.tige.coaltracker.mayor.Mayors.lastError();
		rows.add(new Row.Note("Perks from Hypixel's public election resource" + (at > 0 ? ", read " + dev.tige.coaltracker.calendar.EventCalendar.shortTime(Math.max(0, now - at)) + " ago" : "")
				+ (err.isEmpty() ? "" : " (last try failed: " + err + ")") + ". The website's Mayor predictions page uses the same data.", Theme.MUTED));
		return rows;
	}

	static void perkRows(List<Row> rows, dev.tige.coaltracker.mayor.ElectionData.ActivePerk p, float[] edges, String bullet) {
		rows.add(new Row.Table(new String[]{bullet + p.name(), "§7" + dev.tige.coaltracker.mayor.Mayors.tagText(p), ""}, edges, false));
		String desc = dev.tige.coaltracker.mayor.ElectionData.plain(p.description());
		String used = p.perk().usedBy();
		String note = desc + (used != null ? (desc.isEmpty() ? "" : " ") + "§aSkyCompanion: " + used + "." : "");
		if (!note.isEmpty()) rows.add(new Row.Note("   " + note, Theme.MUTED));
	}

	static List<Row> sacks(long now) {
		List<Row> rows = new ArrayList<>();
		String profile = Mod.PROFILE.currentId();
		List<java.util.Map.Entry<String, dev.tige.coaltracker.sacks.SackValue.Result>> sacks = dev.tige.coaltracker.sacks.Sacks.valued(profile);
		java.util.Map<String, dev.tige.coaltracker.sacks.SackStore.Reading> readings = dev.tige.coaltracker.sacks.Sacks.STORE.sacks(profile);
		dev.tige.coaltracker.sacks.ItemIndex idx = dev.tige.coaltracker.sacks.Sacks.index();
		double total = 0;
		long items = 0;
		int unpriced = 0;
		long oldest = Long.MAX_VALUE;
		for (java.util.Map.Entry<String, dev.tige.coaltracker.sacks.SackValue.Result> e : sacks) {
			total += e.getValue().total();
			items += e.getValue().items();
			unpriced += e.getValue().unpriced().size();
			oldest = Math.min(oldest, readings.get(e.getKey()).readAt());
		}
		rows.add(new Row.Cards(List.of(
				new Row.Card("All sacks", sacks.isEmpty() ? "–" : TextUtil.fmt(total), Theme.ACCENT),
				new Row.Card("Sacks read", String.valueOf(sacks.size()), Theme.TEXT),
				new Row.Card("Items", sacks.isEmpty() ? "–" : TextUtil.fmt(items), Theme.TEXT),
				new Row.Card("Oldest reading", sacks.isEmpty() ? "–" : ago(now - oldest), Theme.TEXT))));
		rows.add(new Row.Note(priceNote() + ". Tracked materials use their own selling setting; other items the Bazaar or NPC price, whichever pays more.", priceNoteColor()));
		if (sacks.isEmpty()) {
			rows.add(new Row.Note("Open a sack (Sack of Sacks, or the sack item itself) and its value shows here and beside the menu.", Theme.BAD));
			rows.add(new Row.Gap());
		} else {
			if (unpriced > 0) rows.add(new Row.Note(unpriced + (unpriced == 1 ? " item has" : " items have") + " no price right now and count as 0.", Theme.MUTED));
			rows.add(new Row.Gap());
			rows.add(new Row.Title("Sacks (click for items)"));
			float[] edges = {0.62f, 0.82f, 1f};
			rows.add(new Row.Table(new String[]{"Sack", "Items", "Value", "Read"}, edges, true));
			for (java.util.Map.Entry<String, dev.tige.coaltracker.sacks.SackValue.Result> e : sacks) {
				String key = e.getKey();
				dev.tige.coaltracker.sacks.SackValue.Result r = e.getValue();
				dev.tige.coaltracker.sacks.SackStore.Reading rd = readings.get(key);
				boolean open = sackOpen.contains(key);
				rows.add(new Row.Pick(new String[]{key, TextUtil.fmt(r.items()), TextUtil.fmt(r.total()), ago(now - rd.readAt())}, edges, open, () -> {
					if (!sackOpen.remove(key)) sackOpen.add(key);
				}));
				if (!open) continue;
				for (dev.tige.coaltracker.sacks.SackValue.Line l : r.lines())
					rows.add(new Row.Table(new String[]{"    " + idx.nameOf(l.id()) + " §7(" + l.source() + ")", TextUtil.fmt(l.amount()), TextUtil.fmt(l.coins()), ""}, edges, false));
				for (dev.tige.coaltracker.sacks.SackValue.Line l : r.unpriced())
					rows.add(new Row.Table(new String[]{"    §7" + idx.nameOf(l.id()) + " (no price)", TextUtil.fmt(l.amount()), "§7–", ""}, edges, false));
				for (String u : rd.unknown()) rows.add(new Row.Note("    Not recognised: " + u, Theme.MUTED));
				rows.add(new Row.Buttons(List.of(new Row.Button("Forget " + key, () -> {
					dev.tige.coaltracker.sacks.Sacks.forget(profile, key);
					sackOpen.remove(key);
				}))));
			}
			rows.add(new Row.Gap());
		}
		rows.add(new Row.Title("Settings"));
		rows.add(new Row.Toggle("Value panel beside open sacks", Mod.cfg.sackPanel, saving(() -> Mod.cfg.sackPanel = !Mod.cfg.sackPanel)));
		rows.add(new Row.Note("Readings are amounts only and are valued at today's prices. A sack you have not opened since adding items shows its old amounts.", Theme.MUTED));
		String age = dev.tige.coaltracker.sacks.Sacks.fetching() ? "§eupdating" : idx.fetchedAt > 0 ? ago(now - idx.fetchedAt) : "§7not read yet";
		rows.add(new Row.KeyValue("NPC prices and item names (" + idx.size() + " items)", age));
		String err = dev.tige.coaltracker.sacks.Sacks.lastError();
		if (!err.isEmpty()) rows.add(new Row.Note("Last update failed: " + err + ".", Theme.BAD));
		rows.add(new Row.Note("From Hypixel's public item list, read at most once a day, only after you open a sack.", Theme.MUTED));
		return rows;
	}
}
