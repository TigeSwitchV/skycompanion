package dev.tige.coaltracker.progression;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the progression guide needs to know about one item the player owns (3.58.0): its SkyBlock id,
 * enchants, reforge, recomb, gems, hot potato books, stars and drill parts. Read from the item's own
 * custom data, which the game already sent. Pure (Gson only), so it is unit tested.
 *
 * <p>{@code where} says where it was seen: {@link #WORN}, {@link #EQUIPMENT}, {@link #INVENTORY} or
 * {@link #STORAGE}. Pets use {@link #petType}, {@link #petTier} and {@link #petLevel}.
 */
public record ItemFacts(String id, String name, Map<String, Integer> enchants, String reforge, boolean recomb,
						List<String> gems, int potatoBooks, int stars, List<String> parts,
						String petType, String petTier, int petLevel, String petItem, String where) {

	public static final String WORN = "worn", EQUIPMENT = "equipment", INVENTORY = "inventory", STORAGE = "storage", PETS = "pets";

	/** Gem qualities, worst first. */
	public static final List<String> QUALITIES = List.of("ROUGH", "FLAWED", "FINE", "FLAWLESS", "PERFECT");

	public static ItemFacts of(String id, String name, String where) {
		return new ItemFacts(id, name, Map.of(), "", false, List.of(), 0, 0, List.of(), "", "", 0, "", where);
	}

	public ItemFacts withWhere(String w) {
		return new ItemFacts(id, name, enchants, reforge, recomb, gems, potatoBooks, stars, parts, petType, petTier, petLevel, petItem, w);
	}

	public boolean isPet() {
		return !petType.isEmpty();
	}

	/**
	 * Reads the facts from an item's custom data (the {@code minecraft:custom_data} component as JSON).
	 * {@code name} is the item's shown name without colour codes. Returns null when there is no SkyBlock id
	 * and no pet info.
	 */
	public static ItemFacts fromCustomData(JsonObject cd, String name, String where) {
		if (cd == null) return null;
		String id = str(cd, "id");
		String petType = "", petTier = "", petItem = "";
		if (cd.has("petInfo")) {
			try {
				JsonElement pe = cd.get("petInfo");
				JsonObject pi = pe.isJsonObject() ? pe.getAsJsonObject() : JsonParser.parseString(pe.getAsString()).getAsJsonObject();
				petType = str(pi, "type").toUpperCase(Locale.ROOT);
				petTier = str(pi, "tier").toUpperCase(Locale.ROOT);
				petItem = str(pi, "heldItem").toUpperCase(Locale.ROOT);
			} catch (Exception ignored) {}
		}
		if (id.isEmpty() && petType.isEmpty()) return null;
		Map<String, Integer> ench = new LinkedHashMap<>();
		if (cd.has("enchantments") && cd.get("enchantments").isJsonObject())
			for (Map.Entry<String, JsonElement> e : cd.getAsJsonObject("enchantments").entrySet()) {
				int lvl = num(e.getValue());
				if (lvl > 0) ench.put(e.getKey().toLowerCase(Locale.ROOT), lvl);
			}
		List<String> gems = new ArrayList<>();
		if (cd.has("gems") && cd.get("gems").isJsonObject()) {
			JsonObject g = cd.getAsJsonObject("gems");
			for (Map.Entry<String, JsonElement> e : g.entrySet()) {
				String k = e.getKey();
				if (k.equals("unlocked_slots") || k.endsWith("_gem")) continue;
				String quality = e.getValue().isJsonObject() ? str(e.getValue().getAsJsonObject(), "quality") : prim(e.getValue());
				if (quality.isEmpty()) continue;
				int cut = k.lastIndexOf('_');
				String slot = cut > 0 ? k.substring(0, cut) : k;
				// Universal slots (COMBAT_0, OFFENSIVE_0, MINING_0 ...) name their gem in "<key>_gem".
				String type = g.has(k + "_gem") ? prim(g.get(k + "_gem")) : slot;
				gems.add(quality.toUpperCase(Locale.ROOT) + "_" + type.toUpperCase(Locale.ROOT));
			}
		}
		List<String> parts = new ArrayList<>();
		for (String k : List.of("drill_part_engine", "drill_part_fuel_tank", "drill_part_upgrade_module")) {
			String v = str(cd, k);
			if (!v.isEmpty()) parts.add(v.toUpperCase(Locale.ROOT));
		}
		int stars = Math.max(num(cd.get("upgrade_level")), num(cd.get("dungeon_item_level")));
		return new ItemFacts(id, name == null ? id : name, ench, str(cd, "modifier").toLowerCase(Locale.ROOT),
				num(cd.get("rarity_upgrades")) > 0, gems, num(cd.get("hot_potato_count")), stars, parts,
				petType, petTier, petType.isEmpty() ? 0 : petLevel(name), petItem, where);
	}

	/** From an item saved by Storage memory (the ItemStack codec's JSON): its custom data component. */
	public static ItemFacts fromStackJson(JsonElement stack, String name, String where) {
		if (stack == null || !stack.isJsonObject()) return null;
		JsonObject o = stack.getAsJsonObject();
		JsonObject comps = o.has("components") && o.get("components").isJsonObject() ? o.getAsJsonObject("components") : null;
		if (comps == null) return null;
		JsonElement cd = comps.get("minecraft:custom_data");
		return cd != null && cd.isJsonObject() ? fromCustomData(cd.getAsJsonObject(), name, where) : null;
	}

	/** "[Lvl 100] Scatha" -> 100; 0 when the name has no level. */
	public static int petLevel(String name) {
		if (name == null) return 0;
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[Lvl (\\d+)]").matcher(name);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** Gems of a type at or above a quality ("PERFECT_AMBER" needs PERFECT; "FLAWLESS_AMBER" accepts PERFECT too). */
	public int gemsAtLeast(String wanted) {
		int cut = wanted.indexOf('_');
		if (cut < 0) return 0;
		int q = QUALITIES.indexOf(wanted.substring(0, cut));
		String type = wanted.substring(cut + 1);
		int n = 0;
		for (String g : gems) {
			int c = g.indexOf('_');
			if (c < 0 || !g.substring(c + 1).equals(type)) continue;
			if (QUALITIES.indexOf(g.substring(0, c)) >= q) n++;
		}
		return n;
	}

	// ---- saving (progression.json) -------------------------------------------------------

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		o.addProperty("name", name);
		if (!enchants.isEmpty()) {
			JsonObject e = new JsonObject();
			enchants.forEach(e::addProperty);
			o.add("enchants", e);
		}
		if (!reforge.isEmpty()) o.addProperty("reforge", reforge);
		if (recomb) o.addProperty("recomb", true);
		if (!gems.isEmpty()) o.add("gems", arr(gems));
		if (potatoBooks > 0) o.addProperty("potatoBooks", potatoBooks);
		if (stars > 0) o.addProperty("stars", stars);
		if (!parts.isEmpty()) o.add("parts", arr(parts));
		if (!petType.isEmpty()) {
			o.addProperty("petType", petType);
			o.addProperty("petTier", petTier);
			o.addProperty("petLevel", petLevel);
			if (!petItem.isEmpty()) o.addProperty("petItem", petItem);
		}
		o.addProperty("where", where);
		return o;
	}

	public static ItemFacts fromJson(JsonObject o) {
		Map<String, Integer> ench = new LinkedHashMap<>();
		if (o.has("enchants")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("enchants").entrySet()) ench.put(e.getKey(), num(e.getValue()));
		return new ItemFacts(str(o, "id"), str(o, "name"), ench, str(o, "reforge"), o.has("recomb") && o.get("recomb").getAsBoolean(),
				list(o, "gems"), num(o.get("potatoBooks")), num(o.get("stars")), list(o, "parts"),
				str(o, "petType"), str(o, "petTier"), num(o.get("petLevel")), str(o, "petItem"), str(o, "where"));
	}

	private static com.google.gson.JsonArray arr(List<String> l) {
		com.google.gson.JsonArray a = new com.google.gson.JsonArray();
		l.forEach(a::add);
		return a;
	}

	private static List<String> list(JsonObject o, String k) {
		List<String> out = new ArrayList<>();
		if (o.has(k) && o.get(k).isJsonArray()) for (JsonElement e : o.getAsJsonArray(k)) out.add(e.getAsString());
		return out;
	}

	static String str(JsonObject o, String k) {
		return o != null && o.has(k) ? prim(o.get(k)) : "";
	}

	private static String prim(JsonElement e) {
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	static int num(JsonElement e) {
		if (e == null || !e.isJsonPrimitive()) return 0;
		try {
			return (int) Math.round(Double.parseDouble(e.getAsString().replaceAll("[bsilfdBSILFD]$", "")));
		} catch (NumberFormatException ex) {
			return 0;
		}
	}
}
