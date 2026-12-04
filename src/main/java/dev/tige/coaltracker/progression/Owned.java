package dev.tige.coaltracker.progression;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the mod last saw of one SkyBlock profile for the progression guide (3.58.0). Each part has the
 * time it was read (0 = never): armor and inventory are read all the time, equipment, pets, Heart of the
 * Mountain and attributes only when the player opens those menus, powder from the tab list.
 * Storage items are not kept here; they come from Storage memory when the page is built.
 * Pure, saved in progression.json. Fields are only ever added.
 */
public final class Owned {
	public final Map<String, ItemFacts> armor = new LinkedHashMap<>();
	public long armorAt;
	public final Map<String, ItemFacts> equipment = new LinkedHashMap<>();
	public long equipmentAt;
	public final List<ItemFacts> inventory = new ArrayList<>();
	public long inventoryAt;
	public final List<ItemFacts> pets = new ArrayList<>();
	public long petsAt;
	/** The pet out now, from the tab list: name ("Scatha") and level; empty when none is shown. */
	public String activePet = "";
	public int activePetLevel;
	public final Map<String, Long> powder = new LinkedHashMap<>();
	public long powderAt;
	public int hotmTier = -1;
	public long hotmAt;
	public final Map<String, Integer> attributes = new LinkedHashMap<>();
	public long attributesAt;
	/** Steps ticked by hand: "guide|stage|step index". */
	public final Set<String> manual = new LinkedHashSet<>();

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.add("armor", map(armor));
		o.addProperty("armorAt", armorAt);
		o.add("equipment", map(equipment));
		o.addProperty("equipmentAt", equipmentAt);
		o.add("inventory", list(inventory));
		o.addProperty("inventoryAt", inventoryAt);
		o.add("pets", list(pets));
		o.addProperty("petsAt", petsAt);
		o.addProperty("activePet", activePet);
		o.addProperty("activePetLevel", activePetLevel);
		JsonObject pw = new JsonObject();
		powder.forEach(pw::addProperty);
		o.add("powder", pw);
		o.addProperty("powderAt", powderAt);
		o.addProperty("hotmTier", hotmTier);
		o.addProperty("hotmAt", hotmAt);
		JsonObject at = new JsonObject();
		attributes.forEach(at::addProperty);
		o.add("attributes", at);
		o.addProperty("attributesAt", attributesAt);
		JsonArray m = new JsonArray();
		manual.forEach(m::add);
		o.add("manual", m);
		return o;
	}

	public static Owned fromJson(JsonObject o) {
		Owned w = new Owned();
		readMap(o, "armor", w.armor);
		w.armorAt = l(o, "armorAt");
		readMap(o, "equipment", w.equipment);
		w.equipmentAt = l(o, "equipmentAt");
		readList(o, "inventory", w.inventory);
		w.inventoryAt = l(o, "inventoryAt");
		readList(o, "pets", w.pets);
		w.petsAt = l(o, "petsAt");
		w.activePet = o.has("activePet") ? o.get("activePet").getAsString() : "";
		w.activePetLevel = (int) l(o, "activePetLevel");
		if (o.has("powder")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("powder").entrySet()) w.powder.put(e.getKey(), e.getValue().getAsLong());
		w.powderAt = l(o, "powderAt");
		w.hotmTier = o.has("hotmTier") ? o.get("hotmTier").getAsInt() : -1;
		w.hotmAt = l(o, "hotmAt");
		if (o.has("attributes")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("attributes").entrySet()) w.attributes.put(e.getKey(), e.getValue().getAsInt());
		w.attributesAt = l(o, "attributesAt");
		if (o.has("manual")) for (JsonElement e : o.getAsJsonArray("manual")) w.manual.add(e.getAsString());
		return w;
	}

	private static JsonObject map(Map<String, ItemFacts> m) {
		JsonObject o = new JsonObject();
		m.forEach((k, v) -> o.add(k, v.toJson()));
		return o;
	}

	private static JsonArray list(List<ItemFacts> l) {
		JsonArray a = new JsonArray();
		for (ItemFacts f : l) a.add(f.toJson());
		return a;
	}

	private static void readMap(JsonObject o, String k, Map<String, ItemFacts> into) {
		if (o.has(k) && o.get(k).isJsonObject())
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject(k).entrySet()) into.put(e.getKey(), ItemFacts.fromJson(e.getValue().getAsJsonObject()));
	}

	private static void readList(JsonObject o, String k, List<ItemFacts> into) {
		if (o.has(k) && o.get(k).isJsonArray()) for (JsonElement e : o.getAsJsonArray(k)) into.add(ItemFacts.fromJson(e.getAsJsonObject()));
	}

	private static long l(JsonObject o, String k) {
		return o.has(k) ? o.get(k).getAsLong() : 0;
	}
}
