package dev.tige.coaltracker.collections;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.Mod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every Hypixel SkyBlock collection (3.16.0, Tige's pick of idea S9 on 2026-11-26): name, skill, tier
 * amounts and the item forms that count towards it (Enchanted Wheat = 160 Wheat). Bundled in the jar as
 * {@code coaltracker/collection-catalog.json}, built from Hypixel's public collections resource and the
 * NEU repo's recipes (tools/genforms.py). Keys are Hypixel's collection ids ("WHEAT", "INK_SACK:4" for
 * Lapis, "GEMSTONE_COLLECTION").
 */
public final class CollectionCatalog {
	private CollectionCatalog() {}

	public record Form(String id, String name, long units) {}

	public record Entry(String id, String name, String category, String categoryName, long[] tiers, List<Form> forms) {
		/** Hypixel tier number reached with this amount (0 = none). */
		public int tierAt(double have) {
			int t = 0;
			for (long need : tiers) if (have >= need) t++;
			return t;
		}

		/** Amount of the first tier not reached yet, or -1 when maxed. */
		public long nextTier(double have) {
			for (long need : tiers) if (have < need) return need;
			return -1;
		}

		public long maxTier() {
			return tiers.length == 0 ? -1 : tiers[tiers.length - 1];
		}
	}

	/** A form of one collection's item, found by its SkyBlock id or sack name. */
	public record Hit(Entry entry, long units) {}

	private static final Map<String, Entry> BY_ID = new LinkedHashMap<>();
	private static final Map<String, Entry> BY_NAME = new HashMap<>();
	private static final Map<String, Hit> BY_FORM_ID = new HashMap<>();
	private static final Map<String, Hit> BY_FORM_NAME = new HashMap<>();
	/** Category id ("FARMING") to display name ("Farming"), in Hypixel's order. */
	private static final Map<String, String> CATEGORIES = new LinkedHashMap<>();

	static {
		try (InputStream in = CollectionCatalog.class.getResourceAsStream("/coaltracker/collection-catalog.json")) {
			if (in != null) load(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (Exception e) {
			Mod.LOG.warn("Could not read the bundled collection list", e);
		}
	}

	static void load(JsonObject root) {
		JsonObject cats = root.getAsJsonObject("categories");
		for (Map.Entry<String, JsonElement> ce : cats.entrySet()) {
			JsonObject cat = ce.getValue().getAsJsonObject();
			String catName = title(cat.has("name") ? cat.get("name").getAsString() : ce.getKey());
			CATEGORIES.put(ce.getKey(), catName);
			for (Map.Entry<String, JsonElement> e : cat.getAsJsonObject("collections").entrySet()) {
				JsonObject c = e.getValue().getAsJsonObject();
				var t = c.getAsJsonArray("tiers");
				long[] tiers = new long[t == null ? 0 : t.size()];
				for (int i = 0; i < tiers.length; i++) tiers[i] = t.get(i).getAsLong();
				List<Form> forms = new ArrayList<>();
				if (c.has("forms")) for (JsonElement f : c.getAsJsonArray("forms")) {
					JsonObject o = f.getAsJsonObject();
					forms.add(new Form(o.get("id").getAsString(), o.get("name").getAsString(), o.get("units").getAsLong()));
				}
				Entry entry = new Entry(e.getKey(), c.get("name").getAsString(), ce.getKey(), catName, tiers, List.copyOf(forms));
				BY_ID.put(entry.id(), entry);
				BY_NAME.put(entry.name().toLowerCase(Locale.ROOT), entry);
				for (Form f : forms) {
					BY_FORM_ID.putIfAbsent(f.id(), new Hit(entry, f.units()));
					BY_FORM_NAME.putIfAbsent(f.name(), new Hit(entry, f.units()));
				}
			}
		}
	}

	private static String title(String s) {
		if (s.isEmpty()) return s;
		String low = s.toLowerCase(Locale.ROOT);
		return Character.toUpperCase(low.charAt(0)) + low.substring(1);
	}

	public static Entry byId(String id) {
		return id == null ? null : BY_ID.get(id);
	}

	/** A collection by the name its menu shows ("Lapis Lazuli", "Raw Salmon"), any case. */
	public static Entry byName(String name) {
		return name == null ? null : BY_NAME.get(name.trim().toLowerCase(Locale.ROOT));
	}

	public static Hit formById(String itemId) {
		return BY_FORM_ID.get(itemId);
	}

	public static Hit formByName(String itemName) {
		return BY_FORM_NAME.get(itemName);
	}

	public static Map<String, String> categories() {
		return Collections.unmodifiableMap(CATEGORIES);
	}

	public static List<Entry> all() {
		return List.copyOf(BY_ID.values());
	}

	/** The collections of one skill, sorted by name. */
	public static List<Entry> inCategory(String category) {
		List<Entry> out = new ArrayList<>();
		for (Entry e : BY_ID.values()) if (e.category().equals(category)) out.add(e);
		out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
		return out;
	}

	/**
	 * The catalog id for a collection menu: by the name in its title first (the Lapis menu's item is plain
	 * INK_SACK, the same id as the Ink Sac collection), then by the item id, else the item id as it is.
	 */
	public static String idForMenu(String name, String itemId) {
		Entry e = byName(name);
		if (e != null) return e.id();
		if (itemId != null && BY_ID.containsKey(itemId)) return itemId;
		return itemId;
	}

	/** "IX" for 9; "0" for none. */
	public static String roman(int n) {
		if (n <= 0) return "0";
		String[] r = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
		int[] v = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < v.length; i++) while (n >= v[i]) {
			sb.append(r[i]);
			n -= v[i];
		}
		return sb.toString();
	}
}
