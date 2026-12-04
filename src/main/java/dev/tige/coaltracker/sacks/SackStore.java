package dev.tige.coaltracker.sacks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The last reading of every sack the player opened, per SkyBlock profile (3.3.0). Amounts only;
 * values are worked out at today's prices when shown. Saved as {@code sacks.json}:
 * <pre>{"formatVersion":1,"profiles":{"&lt;id&gt;":{"Mining Sack":{"readAt":0,"items":{"COAL":123},"unknown":[]}}}}</pre>
 */
public final class SackStore {
	public static final int FORMAT = 1;
	public static final String NO_PROFILE = "unknown";

	public record Reading(long readAt, Map<String, Long> items, List<String> unknown) {}

	private final Map<String, TreeMap<String, Reading>> profiles = new LinkedHashMap<>();

	private static String p(String profile) {
		return profile == null || profile.isEmpty() ? NO_PROFILE : profile;
	}

	/** Every sack read on this profile, by sack name (sorted). Empty if none. */
	public synchronized Map<String, Reading> sacks(String profile) {
		TreeMap<String, Reading> m = profiles.get(p(profile));
		return m == null ? Map.of() : new TreeMap<>(m);
	}

	public synchronized Reading get(String profile, String sack) {
		TreeMap<String, Reading> m = profiles.get(p(profile));
		return m == null ? null : m.get(sack);
	}

	/** Stores a reading. Returns true if the contents changed (so the file should be saved). */
	public synchronized boolean record(String profile, String sack, SackText.Contents c, long now) {
		TreeMap<String, Reading> m = profiles.computeIfAbsent(p(profile), k -> new TreeMap<>());
		Reading old = m.get(sack);
		boolean changed = old == null || !old.items().equals(c.items()) || !old.unknown().equals(c.unknown());
		m.put(sack, new Reading(now, new LinkedHashMap<>(c.items()), new ArrayList<>(c.unknown())));
		return changed;
	}

	public synchronized boolean forget(String profile, String sack) {
		TreeMap<String, Reading> m = profiles.get(p(profile));
		return m != null && m.remove(sack) != null;
	}

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, TreeMap<String, Reading>> pe : profiles.entrySet()) {
			JsonObject sacks = new JsonObject();
			for (Map.Entry<String, Reading> se : pe.getValue().entrySet()) {
				Reading r = se.getValue();
				JsonObject o = new JsonObject();
				o.addProperty("readAt", r.readAt());
				JsonObject items = new JsonObject();
				r.items().forEach(items::addProperty);
				o.add("items", items);
				JsonArray unk = new JsonArray();
				r.unknown().forEach(unk::add);
				o.add("unknown", unk);
				sacks.add(se.getKey(), o);
			}
			ps.add(pe.getKey(), sacks);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles")) return;
		for (Map.Entry<String, JsonElement> pe : root.getAsJsonObject("profiles").entrySet()) {
			TreeMap<String, Reading> sacks = new TreeMap<>();
			for (Map.Entry<String, JsonElement> se : pe.getValue().getAsJsonObject().entrySet()) {
				JsonObject o = se.getValue().getAsJsonObject();
				Map<String, Long> items = new LinkedHashMap<>();
				if (o.has("items")) for (Map.Entry<String, JsonElement> ie : o.getAsJsonObject("items").entrySet()) items.put(ie.getKey(), ie.getValue().getAsLong());
				List<String> unk = new ArrayList<>();
				if (o.has("unknown")) for (JsonElement u : o.getAsJsonArray("unknown")) unk.add(u.getAsString());
				sacks.put(se.getKey(), new Reading(o.has("readAt") ? o.get("readAt").getAsLong() : 0, items, unk));
			}
			profiles.put(pe.getKey(), sacks);
		}
	}
}
