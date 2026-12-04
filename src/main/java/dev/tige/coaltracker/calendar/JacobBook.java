package dev.tige.coaltracker.calendar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Crops of known Jacob's contests by SkyBlock day (3.10.0). Pure: no game classes. */
public final class JacobBook {
	private final TreeMap<Long, List<String>> crops = new TreeMap<>();

	/** True when this changed what is known. */
	public synchronized boolean put(long day, List<String> list) {
		if (list == null || list.isEmpty() || !SbEvent.JACOB.matches(day)) return false;
		List<String> old = crops.get(day);
		// A full set of three replaces a partial one, never the other way round.
		if (old != null && (old.equals(list) || old.size() > list.size())) return false;
		crops.put(day, List.copyOf(list));
		return true;
	}

	public synchronized List<String> crops(long day) {
		return crops.getOrDefault(day, List.of());
	}

	/** Forget contests that ended more than a day ago. */
	public synchronized void prune(long today) {
		crops.headMap(today - 3).clear();
	}

	public synchronized Map<Long, List<String>> all() {
		return new TreeMap<>(crops);
	}

	public synchronized JsonArray toJson() {
		JsonArray a = new JsonArray();
		for (Map.Entry<Long, List<String>> e : crops.entrySet()) {
			JsonObject o = new JsonObject();
			o.addProperty("day", e.getKey());
			o.addProperty("start", SkyblockClock.dayStart(e.getKey()));
			JsonArray c = new JsonArray();
			for (String s : e.getValue()) c.add(s);
			o.add("crops", c);
			a.add(o);
		}
		return a;
	}

	public synchronized void load(JsonArray a) {
		crops.clear();
		if (a == null) return;
		for (JsonElement el : a) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			if (!o.has("day") || !o.has("crops")) continue;
			List<String> list = new ArrayList<>();
			for (JsonElement c : o.getAsJsonArray("crops")) list.add(c.getAsString());
			put(o.get("day").getAsLong(), list);
		}
	}
}
