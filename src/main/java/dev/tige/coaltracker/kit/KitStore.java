package dev.tige.coaltracker.kit;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Equipment and pets as last seen in their own menus, per SkyBlock profile (KV2, 4.0.0-beta.48): the whole item, so
 * the kit viewer can show its full tooltip later. The game only sends these items while the menu is open.
 * Saved as {@code config/coaltracker/kit.json}; unknown fields are kept. Pure (Gson only), so it is unit tested.
 */
public final class KitStore {
	public static final int FORMAT = 1;
	/** Plenty for every pet a player can hold; the ones seen longest ago go first. */
	static final int MAX_PETS = 400;

	/** One item: its name without colour codes, pet level (0 for equipment) and the item stack as JSON (null: could not be saved). */
	public record Saved(String name, int level, JsonElement item) {}

	private static final class Profile {
		long equipmentAt;
		final Map<String, Saved> equipment = new LinkedHashMap<>(); // slot -> item; a slot left out was empty
		final Map<String, Saved> pets = new LinkedHashMap<>(); // key -> pet, oldest reading first
		final Map<String, Long> petSeen = new LinkedHashMap<>();
		String activePet = "";
		JsonObject raw = new JsonObject();
	}

	private final Map<String, Profile> profiles = new LinkedHashMap<>();
	private JsonObject raw = new JsonObject();

	private Profile of(String profile) {
		return profiles.computeIfAbsent(profile == null ? "" : profile, k -> new Profile());
	}

	// ---- equipment ------------------------------------------------------------------------------

	/** Replaces the equipment with what the menu shows now. Slots left out are empty. */
	public synchronized void setEquipment(String profile, Map<String, Saved> equipment, long now) {
		Profile p = of(profile);
		p.equipment.clear();
		p.equipment.putAll(equipment);
		p.equipmentAt = now;
	}

	/** When the equipment menu was last read, 0 = never. */
	public synchronized long equipmentAt(String profile) {
		return of(profile).equipmentAt;
	}

	/** The item in an equipment slot, or null when the slot was empty or never read. */
	public synchronized Saved equipment(String profile, String slot) {
		return of(profile).equipment.get(slot);
	}

	// ---- pets -----------------------------------------------------------------------------------

	/** Adds or replaces one pet. {@code key} is the pet's own id, so two pets of one kind stay apart. */
	public synchronized void putPet(String profile, String key, Saved pet, boolean active, long now) {
		Profile p = of(profile);
		p.pets.remove(key);
		p.pets.put(key, pet);
		p.petSeen.put(key, now);
		if (active) p.activePet = key;
		while (p.pets.size() > MAX_PETS) {
			String oldest = p.pets.keySet().iterator().next();
			p.pets.remove(oldest);
			p.petSeen.remove(oldest);
		}
	}

	/** A saved pet and when it was seen. */
	public record SeenPet(Saved pet, long at) {}

	/** The pet marked as out in the pets menu, as last seen, or null. */
	public synchronized SeenPet activePet(String profile) {
		Profile p = of(profile);
		Saved s = p.pets.get(p.activePet);
		return s == null ? null : new SeenPet(s, p.petSeen.getOrDefault(p.activePet, 0L));
	}

	/**
	 * The saved pet that fits a name and level from the tab list: the same name, then the closest level, then the
	 * one last marked as out, then the newest. {@code level} 0 means it is not known. Null when none has that name.
	 */
	public synchronized SeenPet pet(String profile, String name, int level) {
		Profile p = of(profile);
		List<String> keys = new ArrayList<>();
		for (Map.Entry<String, Saved> e : p.pets.entrySet()) if (e.getValue().name().equalsIgnoreCase(name)) keys.add(e.getKey());
		if (keys.isEmpty()) return null;
		String best = keys.stream().min(Comparator
				.comparingInt((String k) -> level <= 0 ? 0 : Math.abs(p.pets.get(k).level() - level))
				.thenComparing(k -> !k.equals(p.activePet))
				.thenComparing(k -> -p.petSeen.getOrDefault(k, 0L))).orElseThrow();
		return new SeenPet(p.pets.get(best), p.petSeen.getOrDefault(best, 0L));
	}

	// ---- file -----------------------------------------------------------------------------------

	public synchronized void load(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		profiles.clear();
		raw = root;
		JsonElement all = root.remove("profiles"); // what is left are fields this version doesn't know
		if (all == null) return;
		for (Map.Entry<String, JsonElement> e : all.getAsJsonObject().entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			Profile p = of(e.getKey());
			p.raw = o;
			p.equipmentAt = o.has("equipmentAt") ? o.get("equipmentAt").getAsLong() : 0;
			p.activePet = o.has("activePet") ? o.get("activePet").getAsString() : "";
			JsonElement eq = o.remove("equipment"), pets = o.remove("pets");
			if (eq != null) for (Map.Entry<String, JsonElement> i : eq.getAsJsonObject().entrySet())
				p.equipment.put(i.getKey(), saved(i.getValue().getAsJsonObject()));
			if (pets != null) for (JsonElement el : pets.getAsJsonArray()) {
				JsonObject i = el.getAsJsonObject();
				String key = i.get("key").getAsString();
				p.pets.put(key, saved(i));
				p.petSeen.put(key, i.has("at") ? i.get("at").getAsLong() : 0L);
			}
		}
	}

	private static Saved saved(JsonObject o) {
		return new Saved(o.has("name") ? o.get("name").getAsString() : "", o.has("level") ? o.get("level").getAsInt() : 0,
				o.has("item") && !o.get("item").isJsonNull() ? o.get("item") : null);
	}

	private static JsonObject json(Saved s) {
		JsonObject o = new JsonObject();
		o.addProperty("name", s.name());
		if (s.level() > 0) o.addProperty("level", s.level());
		if (s.item() != null) o.add("item", s.item());
		return o;
	}

	public synchronized String toJson() {
		JsonObject root = raw.deepCopy();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Profile> e : profiles.entrySet()) {
			Profile p = e.getValue();
			if (p.equipmentAt == 0 && p.pets.isEmpty()) continue;
			JsonObject o = p.raw.deepCopy();
			o.addProperty("equipmentAt", p.equipmentAt);
			JsonObject eq = new JsonObject();
			p.equipment.forEach((k, v) -> eq.add(k, json(v)));
			o.add("equipment", eq);
			o.addProperty("activePet", p.activePet);
			JsonArray pets = new JsonArray();
			p.pets.forEach((k, v) -> {
				JsonObject j = json(v);
				j.addProperty("key", k);
				j.addProperty("at", p.petSeen.getOrDefault(k, 0L));
				pets.add(j);
			});
			o.add("pets", pets);
			ps.add(e.getKey(), o);
		}
		root.add("profiles", ps);
		return new Gson().toJson(root);
	}
}
