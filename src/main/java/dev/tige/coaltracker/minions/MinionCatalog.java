package dev.tige.coaltracker.minions;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Speed, storage and drops of every minion (3.28.0, idea E12). Built from the Hypixel SkyBlock Wiki's
 * Module:Minion/Data by {@code tools/genminions.py} into the resource {@code minion-catalog.json}.
 * One harvest takes two actions (place, then break). Pure data, unit tested.
 */
public final class MinionCatalog {
	public record Drop(String id, double avg) {}

	public record Entry(String name, double[] tba, int[] storage, List<Drop> drops) {
		public int maxTier() { return tba.length; }
		/** Seconds between actions at this tier (1-based), or 0 when the tier is unknown. */
		public double tba(int tier) { return tier >= 1 && tier <= tba.length ? tba[tier - 1] : 0; }
		/** Items the storage holds at this tier without storage chests, or 0 when unknown. */
		public int storage(int tier) { return tier >= 1 && tier <= storage.length ? storage[tier - 1] : 0; }
	}

	private final Map<String, Entry> byName;

	private MinionCatalog(Map<String, Entry> byName) { this.byName = byName; }

	public static final MinionCatalog EMPTY = new MinionCatalog(Map.of());

	public static MinionCatalog parse(String json) {
		Map<String, Entry> m = new LinkedHashMap<>();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		for (JsonElement e : root.getAsJsonArray("minions")) {
			JsonObject o = e.getAsJsonObject();
			var ta = o.getAsJsonArray("tba");
			var sa = o.getAsJsonArray("storage");
			double[] tba = new double[ta.size()];
			int[] st = new int[sa.size()];
			for (int i = 0; i < tba.length; i++) tba[i] = ta.get(i).getAsDouble();
			for (int i = 0; i < st.length; i++) st[i] = sa.get(i).getAsInt();
			List<Drop> drops = new ArrayList<>();
			for (JsonElement d : o.getAsJsonArray("drops")) {
				JsonObject dob = d.getAsJsonObject();
				drops.add(new Drop(dob.get("id").getAsString(), dob.get("avg").getAsDouble()));
			}
			String name = o.get("name").getAsString();
			m.put(key(name), new Entry(name, tba, st, Collections.unmodifiableList(drops)));
		}
		return new MinionCatalog(m);
	}

	public static MinionCatalog load(InputStream in) throws java.io.IOException {
		try (InputStreamReader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
			StringBuilder sb = new StringBuilder();
			char[] buf = new char[8192];
			int n;
			while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
			return parse(sb.toString());
		}
	}

	private static String key(String name) { return name.toLowerCase(Locale.ROOT).trim(); }

	/** The minion type by its menu name without "Minion" ("Coal", "Cocoa Beans"), or null. */
	public Entry get(String type) { return type == null ? null : byName.get(key(type)); }
	public int size() { return byName.size(); }
}
