package dev.tige.coaltracker.coleweight;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Coleweight's cost table: how many of each thing equal one Coleweight. Comes from Coleweight's own
 * site (ninjune.dev/api/cwinfo), the same table the Coleweight mod downloads. Pure: no game or network.
 *
 * <p>Coleweight = sum over every counted thing of (amount / cost). The table is matched to the mod's
 * materials by name, so a renamed or new entry on the site lands in {@link #unmatched} instead of
 * being guessed.
 */
public final class CwRates {
	/** Keys for the non-material entries. Material entries use the material key; gemstones share {@link #GEMSTONE}. */
	public static final String GEMSTONE = "GEMSTONE";
	public static final String MITHRIL_POWDER = "POWDER:MITHRIL";
	public static final String GEMSTONE_POWDER = "POWDER:GEMSTONE";
	public static final String GLACITE_POWDER = "POWDER:GLACITE";
	public static final String MINING_XP = "MINING_XP";
	public static final List<String> POWDERS = List.of(MITHRIL_POWDER, GEMSTONE_POWDER, GLACITE_POWDER);
	static final Set<String> GEMS = Set.of("RUBY", "AMBER", "SAPPHIRE", "JADE", "AMETHYST", "TOPAZ", "JASPER", "OPAL", "AQUAMARINE", "CITRINE", "ONYX", "PERIDOT");

	/** One row of the table as the site gave it. {@code key} is null when it matched nothing the mod counts. */
	public record Entry(String category, String name, double cost, String key) {}

	public static final CwRates EMPTY = new CwRates(List.of(), 0);

	private final List<Entry> entries;
	private final Map<String, Double> costs;
	private final long fetchedAt;

	public CwRates(List<Entry> entries, long fetchedAt) {
		this.entries = List.copyOf(entries);
		this.fetchedAt = fetchedAt;
		Map<String, Double> c = new LinkedHashMap<>();
		for (Entry e : entries) if (e.key() != null && e.cost() > 0) c.putIfAbsent(e.key(), e.cost());
		this.costs = Collections.unmodifiableMap(c);
	}

	public boolean isEmpty() {
		return costs.isEmpty();
	}

	public long fetchedAt() {
		return fetchedAt;
	}

	public List<Entry> entries() {
		return entries;
	}

	public List<Entry> unmatched() {
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries) if (e.key() == null) out.add(e);
		return out;
	}

	/** Units of that thing per Coleweight, or 0 when Coleweight does not count it. */
	public double cost(String key) {
		Double c = costs.get(key);
		return c == null ? 0 : c;
	}

	/** Cost of one unit of a tracked material (gemstones use the Gemstone collection), 0 if not counted. */
	public double cost(Material m) {
		return GEMS.contains(m.key) ? cost(GEMSTONE) : cost(m.key);
	}

	/** Coleweight worth of this many base units of a material. */
	public double cw(Material m, double units) {
		double c = cost(m);
		return c <= 0 ? 0 : units / c;
	}

	/** Coleweight worth of a set of material totals (indexed like the registry). */
	public double cw(long[] units) {
		double t = 0;
		for (Material m : MaterialRegistry.ALL) if (m.index < units.length && units[m.index] > 0) t += cw(m, units[m.index]);
		return t;
	}

	/** Coleweight worth of an amount of a non-material entry such as a powder. */
	public double cw(String key, double amount) {
		double c = cost(key);
		return c <= 0 ? 0 : amount / c;
	}

	// ---- parsing ---------------------------------------------------------------------------------

	/**
	 * Reads the site's answer. Accepts the current list form ({@code [{category, cost, nameStringed}, ...]})
	 * and the older form grouped by category ({@code {collection: [{req, ...}], ...}}). Throws if nothing usable is in it.
	 */
	public static CwRates parse(String body, long fetchedAt) {
		JsonElement root = JsonParser.parseString(body);
		List<Entry> out = new ArrayList<>();
		if (root.isJsonArray()) {
			for (JsonElement el : root.getAsJsonArray()) if (el.isJsonObject()) add(out, null, el.getAsJsonObject());
		} else if (root.isJsonObject()) {
			JsonObject o = root.getAsJsonObject();
			for (String wrap : new String[]{"data", "values", "cwinfo"}) {
				if (o.has(wrap) && o.get(wrap).isJsonArray()) return parse(o.get(wrap).toString(), fetchedAt);
			}
			for (Map.Entry<String, JsonElement> cat : o.entrySet()) {
				JsonElement v = cat.getValue();
				if (v.isJsonArray()) {
					for (JsonElement el : v.getAsJsonArray()) if (el.isJsonObject()) add(out, cat.getKey(), el.getAsJsonObject());
				} else if (v.isJsonObject()) {
					add(out, cat.getKey(), v.getAsJsonObject());
				}
			}
		}
		CwRates r = new CwRates(out, fetchedAt);
		if (r.isEmpty()) throw new IllegalArgumentException("No Coleweight costs found");
		return r;
	}

	private static void add(List<Entry> out, String category, JsonObject o) {
		double cost = number(o, "cost", "req", "value", "amount");
		if (cost <= 0) return;
		String cat = category != null ? category : text(o, "category", "type");
		String name = text(o, "nameStringed", "name", "displayName", "id", "item", "collection", "type");
		if (name == null) name = cat;
		if (name == null) return;
		if (cat == null) cat = "";
		String key = text(o, "matchedKey"); // our own cache file keeps what the site's answer matched
		// The site gives the Hypixel field it reads, e.g. "path": ["collection", "GOLD_INGOT"]; match on that first.
		if (o.has("path") && o.get("path").isJsonArray()) {
			JsonArray path = o.getAsJsonArray("path");
			if (key == null && path.size() == 2 && "collection".equals(path.get(0).getAsString())) key = matchCollectionId(path.get(1).getAsString());
		}
		if (key == null) key = match(cat, name);
		out.add(new Entry(cat, name, cost, key));
	}

	private static double number(JsonObject o, String... keys) {
		for (String k : keys) {
			if (!o.has(k) || !o.get(k).isJsonPrimitive()) continue;
			try {
				return o.get(k).getAsDouble();
			} catch (Exception ignored) {}
		}
		return 0;
	}

	private static String text(JsonObject o, String... keys) {
		for (String k : keys) if (o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isString()) return o.get(k).getAsString();
		return null;
	}

	static String norm(String s) {
		return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
	}

	/** A Hypixel collection id ("COAL", "MITHRIL_ORE", "INK_SACK:4", "GEMSTONE_COLLECTION") to a material key, or null. */
	static String matchCollectionId(String id) {
		if ("GEMSTONE_COLLECTION".equals(id)) return GEMSTONE;
		for (Material m : MaterialRegistry.ALL) {
			if (GEMS.contains(m.key)) continue;
			for (dev.tige.coaltracker.data.ItemForm f : m.forms) if (f.units() == 1 && f.id().equals(id)) return m.key;
		}
		return null;
	}

	/** What a table row counts, as one of the keys above or a material key; null if the mod counts no such thing. */
	static String match(String category, String name) {
		String cat = norm(category), n = norm(name);
		if (cat.contains("powder") || n.endsWith("powder")) {
			if (n.contains("mithril")) return MITHRIL_POWDER;
			if (n.contains("gemstone")) return GEMSTONE_POWDER;
			if (n.contains("glacite")) return GLACITE_POWDER;
			return null;
		}
		if (cat.contains("experience") || cat.equals("xp") || n.contains("exp")) return n.contains("mining") || cat.contains("experience") ? MINING_XP : null;
		if (cat.contains("misc")) return null;
		// A collection: "Coal", "coal", "Hard Stone", "hardstone", "Mithril Collection"...
		n = n.replaceAll("collection$", "").replaceAll("ingot$", "");
		if (n.equals("gemstone") || n.equals("gemstones") || n.equals("gem")) return GEMSTONE;
		if (n.equals("lapislazuli")) n = "lapis";
		if (n.equals("cobble")) n = "cobblestone";
		if (n.equals("obby")) n = "obsidian";
		for (Material m : MaterialRegistry.ALL) {
			if (GEMS.contains(m.key)) continue;
			if (n.equals(norm(m.label)) || n.equals(norm(m.key)) || n.equals(norm(m.label) + "s")) return m.key;
		}
		return null;
	}

	// ---- cache form ------------------------------------------------------------------------------

	public JsonObject toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("fetchedAt", fetchedAt);
		JsonArray arr = new JsonArray();
		for (Entry e : entries) {
			JsonObject o = new JsonObject();
			o.addProperty("category", e.category());
			o.addProperty("nameStringed", e.name());
			o.addProperty("cost", e.cost());
			if (e.key() != null) o.addProperty("matchedKey", e.key());
			arr.add(o);
		}
		root.add("data", arr);
		return root;
	}

	public static CwRates fromCache(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		return parse(o.get("data").toString(), o.has("fetchedAt") ? o.get("fetchedAt").getAsLong() : 0);
	}
}
