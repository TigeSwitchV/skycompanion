package dev.tige.coaltracker.gear;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.data.Activity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Saved gear per skill and the last equipment read from the /equipment menu, per SkyBlock profile
 * (3.17.0, idea G21). Saved as {@code gear.json}:
 * <pre>{"formatVersion":1,"profiles":{"&lt;id&gt;":{"equipment":{"necklace":{"id":..,"name":..,"skills":["mining"]}},
 *   "sets":{"mining":[{"helmet":{"id":..,"name":..}}]}}}}</pre>
 */
public final class GearStore {
	public static final int FORMAT = 1;
	public static final int MAX_SETS = 5;
	public static final String NO_PROFILE = "unknown";

	private static final class Profile {
		final Map<String, GearCheck.Piece> equipment = new LinkedHashMap<>();
		long equipmentReadAt;
		final Map<Activity, List<GearCheck.Saved>> sets = new LinkedHashMap<>();
	}

	private final Map<String, Profile> profiles = new LinkedHashMap<>();

	private Profile p(String profile) {
		return profiles.computeIfAbsent(profile == null || profile.isEmpty() ? NO_PROFILE : profile, k -> new Profile());
	}

	public synchronized List<GearCheck.Saved> sets(String profile, Activity skill) {
		List<GearCheck.Saved> l = p(profile).sets.get(skill);
		return l == null ? List.of() : List.copyOf(l);
	}

	/**
	 * Adds a saved set for a skill. An identical one is not added twice; the oldest goes when
	 * there are {@link #MAX_SETS}. Returns false when it was already saved.
	 */
	public synchronized boolean addSet(String profile, Activity skill, Map<String, GearCheck.Piece> pieces) {
		List<GearCheck.Saved> l = p(profile).sets.computeIfAbsent(skill, k -> new ArrayList<>());
		Map<String, String> ids = ids(pieces);
		for (GearCheck.Saved s : l) if (ids(s.pieces()).equals(ids)) return false;
		l.add(new GearCheck.Saved(new LinkedHashMap<>(pieces)));
		while (l.size() > MAX_SETS) l.remove(0);
		return true;
	}

	private static Map<String, String> ids(Map<String, GearCheck.Piece> pieces) {
		Map<String, String> out = new LinkedHashMap<>();
		for (String slot : GearCheck.SLOTS) {
			GearCheck.Piece pc = pieces.get(slot);
			if (pc != null) out.put(slot, pc.id().toUpperCase());
		}
		return out;
	}

	public synchronized boolean removeSet(String profile, Activity skill, int index) {
		List<GearCheck.Saved> l = p(profile).sets.get(skill);
		if (l == null || index < 0 || index >= l.size()) return false;
		l.remove(index);
		return true;
	}

	public synchronized Map<String, GearCheck.Piece> equipment(String profile) {
		return new LinkedHashMap<>(p(profile).equipment);
	}

	public synchronized long equipmentReadAt(String profile) {
		return p(profile).equipmentReadAt;
	}

	/** Replaces the equipment reading. Returns true when it changed. */
	public synchronized boolean setEquipment(String profile, Map<String, GearCheck.Piece> eq, long now) {
		Profile pr = p(profile);
		boolean changed = !ids(pr.equipment).equals(ids(eq));
		pr.equipment.clear();
		pr.equipment.putAll(eq);
		pr.equipmentReadAt = now;
		return changed;
	}

	// ---- JSON ---------------------------------------------------------------------------------

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Profile> e : profiles.entrySet()) {
			Profile pr = e.getValue();
			JsonObject o = new JsonObject();
			o.add("equipment", pieces(pr.equipment));
			o.addProperty("equipmentReadAt", pr.equipmentReadAt);
			JsonObject sets = new JsonObject();
			for (Map.Entry<Activity, List<GearCheck.Saved>> se : pr.sets.entrySet()) {
				JsonArray a = new JsonArray();
				for (GearCheck.Saved s : se.getValue()) a.add(pieces(s.pieces()));
				sets.add(se.getKey().key, a);
			}
			o.add("sets", sets);
			ps.add(e.getKey(), o);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	private static JsonObject pieces(Map<String, GearCheck.Piece> m) {
		JsonObject o = new JsonObject();
		for (Map.Entry<String, GearCheck.Piece> e : m.entrySet()) {
			JsonObject pc = new JsonObject();
			pc.addProperty("id", e.getValue().id());
			pc.addProperty("name", e.getValue().name());
			JsonArray sk = new JsonArray();
			for (Activity a : e.getValue().skills()) sk.add(a.key);
			pc.add("skills", sk);
			o.add(e.getKey(), pc);
		}
		return o;
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles")) return;
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("profiles").entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			Profile pr = p(e.getKey());
			if (o.has("equipment")) pr.equipment.putAll(readPieces(o.getAsJsonObject("equipment")));
			if (o.has("equipmentReadAt")) pr.equipmentReadAt = o.get("equipmentReadAt").getAsLong();
			if (o.has("sets")) for (Map.Entry<String, JsonElement> se : o.getAsJsonObject("sets").entrySet()) {
				Activity a = known(se.getKey());
				if (a == null) continue;
				List<GearCheck.Saved> l = pr.sets.computeIfAbsent(a, k -> new ArrayList<>());
				for (JsonElement s : se.getValue().getAsJsonArray()) l.add(new GearCheck.Saved(readPieces(s.getAsJsonObject())));
			}
		}
	}

	private static Activity known(String key) {
		for (Activity a : Activity.values()) if (a.key.equalsIgnoreCase(key)) return a;
		return null;
	}

	private static Map<String, GearCheck.Piece> readPieces(JsonObject o) {
		Map<String, GearCheck.Piece> out = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : o.entrySet()) {
			JsonObject pc = e.getValue().getAsJsonObject();
			Set<Activity> sk = EnumSet.noneOf(Activity.class);
			if (pc.has("skills")) for (JsonElement s : pc.getAsJsonArray("skills")) {
				Activity a = known(s.getAsString());
				if (a != null) sk.add(a);
			}
			out.put(e.getKey(), new GearCheck.Piece(pc.has("id") ? pc.get("id").getAsString() : "",
					pc.has("name") ? pc.get("name").getAsString() : "", sk));
		}
		return out;
	}
}
