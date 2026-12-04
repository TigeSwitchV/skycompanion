package dev.tige.coaltracker.sacks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Every SkyBlock item's id, name and NPC sell price, from Hypixel's public items resource (3.3.0).
 * Sack value uses it for items with no Bazaar price and to turn a menu name into an id when the
 * slot carries none. Saved trimmed as {@code item-index.json}:
 * <pre>{"formatVersion":1,"fetchedAt":0,"items":[["COAL","Coal",2.0], ...]}</pre>
 */
public final class ItemIndex {
	public static final int FORMAT = 1;

	public final long fetchedAt;
	private final Map<String, String> idByName = new HashMap<>();
	private final Map<String, String> nameById = new HashMap<>();
	private final Map<String, Double> npcById = new HashMap<>();

	private ItemIndex(long fetchedAt) {
		this.fetchedAt = fetchedAt;
	}

	private static String key(String name) {
		return name.replaceAll("§.", "").trim().toLowerCase(Locale.ROOT);
	}

	private void add(String id, String name, double npc) {
		if (id == null || id.isEmpty()) return;
		if (name != null && !name.isEmpty()) {
			idByName.putIfAbsent(key(name), id);
			nameById.put(id, name.replaceAll("§.", "").trim());
		}
		if (npc > 0) npcById.put(id, npc);
	}

	public String idFor(String name) { return idByName.get(key(name)); }

	/** The item's name, or a readable form of the id when the item is unknown. */
	public String nameOf(String id) {
		String n = nameById.get(id);
		if (n != null) return n;
		StringBuilder sb = new StringBuilder();
		for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
			if (w.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return sb.toString();
	}

	/** NPC sell price per item, or 0 when NPCs do not buy it. */
	public double npc(String id) { return npcById.getOrDefault(id, 0.0); }

	public int size() { return nameById.size(); }

	/** An empty index (before the first download): names come from ids, no NPC prices. */
	public static ItemIndex empty() { return new ItemIndex(0); }

	/** Builds the index from Hypixel's full items resource body. */
	public static ItemIndex fromHypixel(String body, long now) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		if (root.has("success") && !root.get("success").getAsBoolean()) throw new IllegalStateException("Hypixel items resource reported failure");
		ItemIndex idx = new ItemIndex(now);
		for (JsonElement e : root.getAsJsonArray("items")) {
			JsonObject o = e.getAsJsonObject();
			idx.add(str(o, "id"), str(o, "name"), o.has("npc_sell_price") ? o.get("npc_sell_price").getAsDouble() : 0);
		}
		if (idx.size() == 0) throw new IllegalStateException("No items in the Hypixel items resource");
		return idx;
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
	}

	public String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		root.addProperty("fetchedAt", fetchedAt);
		JsonArray items = new JsonArray();
		for (Map.Entry<String, String> e : nameById.entrySet()) {
			JsonArray row = new JsonArray();
			row.add(e.getKey());
			row.add(e.getValue());
			row.add(npc(e.getKey()));
			items.add(row);
		}
		root.add("items", items);
		return root.toString();
	}

	public static ItemIndex parse(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		ItemIndex idx = new ItemIndex(root.has("fetchedAt") ? root.get("fetchedAt").getAsLong() : 0);
		for (JsonElement e : root.getAsJsonArray("items")) {
			JsonArray row = e.getAsJsonArray();
			idx.add(row.get(0).getAsString(), row.get(1).getAsString(), row.size() > 2 ? row.get(2).getAsDouble() : 0);
		}
		return idx;
	}
}
