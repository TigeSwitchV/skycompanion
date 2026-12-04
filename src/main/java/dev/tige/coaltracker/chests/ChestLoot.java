package dev.tige.coaltracker.chests;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.sacks.SackValue;
import dev.tige.coaltracker.sacks.Sacks;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Treasure chest loot (3.5.0, idea M11): game glue around {@link ChestTracker}. Reads only chat lines
 * Hypixel prints; never highlights chests or helps with the lockpick.
 */
public final class ChestLoot {
	private ChestLoot() {}

	public static final ChestTracker TRACKER = new ChestTracker();

	private static volatile ChestValue.Result cached = new ChestValue.Result(0, 0, List.of());
	private static long cachedVersion = -1, cachedAt = 0;
	private static final long REVALUE_MS = 30_000;

	/** One chat message (formatting removed, leading spaces kept). Only called in a mining session. */
	public static void onChat(String text, long now) {
		for (String line : text.split("\n")) {
			boolean picked = ChestText.isLockpicked(line);
			boolean counted = TRACKER.onLine(line, now);
			if (counted) dev.tige.coaltracker.health.Health.hit("chat.chest");
			if (counted && picked) {
				DebugCapture.log("chests", "opened #" + TRACKER.opened());
				Sacks.refreshIndexIfStale(now); // item names to ids, at most daily
			}
		}
	}

	/** The session's chest items valued at today's prices; worked out again only when something changed or every 30 s. */
	public static synchronized ChestValue.Result valued() {
		long now = System.currentTimeMillis();
		long v = TRACKER.version();
		if (v != cachedVersion || now - cachedAt > REVALUE_MS) {
			cachedVersion = v;
			cachedAt = now;
			cached = ChestValue.of(TRACKER.items(), ChestLoot::idFor, ChestLoot::price, ChestLoot::tracked);
		}
		return cached;
	}

	static String idFor(String name) {
		String id = Sacks.index().idFor(name);
		if (id != null) return id;
		// "Rough Ruby Gemstone" -> ROUGH_RUBY_GEM, in case the item list is not loaded yet.
		String[] w = name.trim().split(" ");
		if (w.length == 3 && w[2].equals("Gemstone")) return (w[0] + "_" + w[1] + "_GEM").toUpperCase(Locale.ROOT);
		if (w.length == 2 && w[1].equals("Essence")) return "ESSENCE_" + w[0].toUpperCase(Locale.ROOT);
		// Most items' ids are their names in capitals ("Sludge Juice" -> SLUDGE_JUICE); only used to look up a price.
		return name.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
	}

	static SackValue.Price price(String id) {
		return dev.tige.coaltracker.economy.ItemPricer.price(id); // one rule everywhere (audit A7)
	}

	/** True when the main tracker already counts this item as a mining material. */
	static boolean tracked(String id) {
		for (Material m : MaterialRegistry.ALL) if (m.countsIn(Activity.MINING) && m.unitsFor(id) > 0) return true;
		return false;
	}

	// ---- HUD -------------------------------------------------------------------------------------

	public static List<String> hud() {
		ChestTracker t = TRACKER;
		if (t.opened() == 0) return List.of(); // only once a chest has been opened, so walking past chests adds nothing
		Stats st = Mod.TRACKER.session;
		List<String> lines = new ArrayList<>();
		lines.add("§6§lTreasure Chests");
		lines.add("§7Opened: §f" + TextUtil.fmt(t.opened()) + " §8/ " + TextUtil.fmt(t.uncovered()) + " found §8(§f"
				+ TextUtil.fmt(st.perHour(t.opened())) + "§8/hr)");
		long gem = t.powder("gemstone"), mith = t.powder("mithril"), gla = t.powder("glacite");
		if (gem > 0) lines.add("§7Gemstone Powder: §d" + TextUtil.fmt(gem) + " §8(§d" + TextUtil.fmt(st.perHour(gem)) + "§8/hr)");
		if (mith > 0) lines.add("§7Mithril Powder: §2" + TextUtil.fmt(mith) + " §8(§2" + TextUtil.fmt(st.perHour(mith)) + "§8/hr)");
		if (gla > 0) lines.add("§7Glacite Powder: §b" + TextUtil.fmt(gla) + " §8(§b" + TextUtil.fmt(st.perHour(gla)) + "§8/hr)");
		if (t.serendipity() > 0) lines.add("§7Serendipity doubles: §d" + TextUtil.fmt(t.serendipity()));
		if (t.opened() > 0 && gem > 0) lines.add("§7Per chest: §d" + TextUtil.fmt((double) gem / t.opened()) + " §7Gemstone Powder");
		ChestValue.Result v = valued();
		if (v.extra() > 0) lines.add("§7Chest loot: §6" + TextUtil.fmt(v.extra()) + " §8(§6" + TextUtil.fmt(st.perHour(v.extra())) + "§8/hr)");
		if (v.extra() > 0) lines.add("§7With mining: §6" + TextUtil.fmt(st.perHour(st.coins + v.extra())) + "§7/hr");
		return lines;
	}

	// ---- session file ----------------------------------------------------------------------------

	/** The "chests" part of a mining session file (add-only), or null when no chest was seen. */
	public static JsonObject toJson() {
		ChestTracker t = TRACKER;
		if (!t.hasData()) return null;
		JsonObject o = new JsonObject();
		o.addProperty("uncovered", t.uncovered());
		o.addProperty("opened", t.opened());
		o.addProperty("serendipity", t.serendipity());
		JsonObject p = new JsonObject();
		for (Map.Entry<String, Long> e : t.powder().entrySet()) p.addProperty(e.getKey(), e.getValue());
		o.add("powder", p);
		ChestValue.Result v = valued();
		o.addProperty("lootCoins", Math.round(v.extra()));
		o.addProperty("lootCoinsInTracker", Math.round(v.inTracker()));
		JsonArray items = new JsonArray();
		for (ChestValue.Line l : v.lines()) {
			JsonObject i = new JsonObject();
			i.addProperty("name", l.name());
			if (l.id() != null && l.source() != null) i.addProperty("id", l.id());
			i.addProperty("amount", l.amount());
			i.addProperty("coins", Math.round(l.coins()));
			if (l.source() != null) i.addProperty("source", l.source());
			i.addProperty("inTracker", l.inTracker());
			items.add(i);
		}
		o.add("items", items);
		return o;
	}
}
