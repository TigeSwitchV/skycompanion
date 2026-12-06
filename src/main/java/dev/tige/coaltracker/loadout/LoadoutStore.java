package dev.tige.coaltracker.loadout;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.data.Activity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * config/coaltracker/loadouts.json (idea G35, 3.84.0): per SkyBlock profile, the last Hypixel
 * loadout read (name + armor worn then, so it survives a restart) and the loadouts that are right
 * for each skill (Wrong Gear checks the name instead of every piece). Pure, unit tested.
 * <pre>{"formatVersion":1,"profiles":{"&lt;id&gt;":{"current":{"name":"Mining","armor":["..",".."],"at":123},
 *   "expected":{"mining":["Mining"]}}}}</pre>
 */
public final class LoadoutStore {
	public static final int FORMAT = 1;
	public static final String NO_PROFILE = "unknown";
	public static final int MAX_EXPECTED = 5;

	private static final class Profile {
		String name;
		List<String> armor = new ArrayList<>();
		long at;
		final Map<Activity, List<String>> expected = new LinkedHashMap<>();
	}

	private final Map<String, Profile> profiles = new HashMap<>();

	private Profile p(String profile) {
		return profiles.computeIfAbsent(profile == null ? NO_PROFILE : profile, k -> new Profile());
	}

	public synchronized String currentName(String profile) {
		return p(profile).name;
	}

	public synchronized List<String> currentArmor(String profile) {
		return List.copyOf(p(profile).armor);
	}

	/** Remembers a Hypixel loadout read now. Returns true if anything changed. */
	public synchronized boolean setCurrent(String profile, String name, List<String> armor, long now) {
		Profile pr = p(profile);
		List<String> a = armor == null ? List.of() : armor;
		if (name != null && name.equals(pr.name) && pr.armor.equals(a)) return false;
		pr.name = name;
		pr.armor = new ArrayList<>(a);
		pr.at = now;
		return true;
	}

	public synchronized List<String> expected(String profile, Activity skill) {
		return List.copyOf(p(profile).expected.getOrDefault(skill, List.of()));
	}

	public synchronized boolean addExpected(String profile, Activity skill, String name) {
		if (name == null || name.isBlank()) return false;
		List<String> l = p(profile).expected.computeIfAbsent(skill, k -> new ArrayList<>());
		if (l.contains(name) || l.size() >= MAX_EXPECTED) return false;
		l.add(name);
		return true;
	}

	public synchronized boolean removeExpected(String profile, Activity skill, String name) {
		List<String> l = p(profile).expected.get(skill);
		return l != null && l.remove(name);
	}

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (var e : profiles.entrySet()) {
			Profile pr = e.getValue();
			JsonObject po = new JsonObject();
			if (pr.name != null) {
				JsonObject c = new JsonObject();
				c.addProperty("name", pr.name);
				JsonArray a = new JsonArray();
				pr.armor.forEach(a::add);
				c.add("armor", a);
				c.addProperty("at", pr.at);
				po.add("current", c);
			}
			JsonObject ex = new JsonObject();
			for (var x : pr.expected.entrySet()) {
				if (x.getValue().isEmpty()) continue;
				JsonArray a = new JsonArray();
				x.getValue().forEach(a::add);
				ex.add(x.getKey().key, a);
			}
			po.add("expected", ex);
			ps.add(e.getKey(), po);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles")) return;
		for (var e : root.getAsJsonObject("profiles").entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			JsonObject po = e.getValue().getAsJsonObject();
			Profile pr = p(e.getKey());
			if (po.has("current") && po.get("current").isJsonObject()) {
				JsonObject c = po.getAsJsonObject("current");
				pr.name = c.has("name") ? c.get("name").getAsString() : null;
				if (c.has("armor")) for (JsonElement a : c.getAsJsonArray("armor")) pr.armor.add(a.getAsString());
				pr.at = c.has("at") ? c.get("at").getAsLong() : 0;
			}
			if (po.has("expected") && po.get("expected").isJsonObject()) {
				for (var x : po.getAsJsonObject("expected").entrySet()) {
					if (!x.getValue().isJsonArray() || !Activity.of(x.getKey()).key.equals(x.getKey())) continue; // unknown skill from a newer version
					List<String> l = new ArrayList<>();
					for (JsonElement n : x.getValue().getAsJsonArray()) l.add(n.getAsString());
					pr.expected.put(Activity.of(x.getKey()), l);
				}
			}
		}
	}
}
