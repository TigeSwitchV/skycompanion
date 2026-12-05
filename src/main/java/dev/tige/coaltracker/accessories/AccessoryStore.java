package dev.tige.coaltracker.accessories;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What is in the player's Accessory Bag, per SkyBlock profile, as last read from each page of the
 * bag menu ("(1/6) Accessory Bag"). Saved as {@code accessories.json} in the mod's data folder, which
 * the website also reads. Pure data; the file reading and writing is done by {@link Accessories}.
 *
 * <pre>{"formatVersion":1,"profiles":{"&lt;profile id&gt;":{"totalPages":6,"pages":{"1":{"readAt":0,"ids":["..."]}}}}}</pre>
 */
public final class AccessoryStore {
	public static final String NO_PROFILE = "unknown";

	/** {@code recombed}: ids on the page that are recombobulated (3.1.1, add-only field). */
	public record Page(long readAt, List<String> ids, List<String> recombed) {}

	public static final class Bag {
		public int totalPages;
		public final TreeMap<Integer, Page> pages = new TreeMap<>();
		/** Magical Power target (3.30.0, add-only field "mpTarget"); 0 = none set. */
		public int mpTarget;
		/** Magical Power the player typed in place of the bag sum (3.30.0, "mpOverride"); 0 = use the bag. */
		public int mpOverride;
		/** The bag's total slots as the player typed them (3.72.0, add-only "bagSlots"); 0 = not set, slots not counted. */
		public int bagSlots;
		/** Coins Jacobus asks for +2 slots, typed by the player (3.72.0, add-only "slotPrice"); 0 = the default. */
		public double slotPrice;

		public Set<String> owned() {
			Set<String> s = new HashSet<>();
			for (Map.Entry<Integer, Page> e : pages.entrySet()) if (e.getKey() <= totalPages) s.addAll(e.getValue().ids());
			return s;
		}

		public Set<String> recombed() {
			Set<String> s = new HashSet<>();
			for (Map.Entry<Integer, Page> e : pages.entrySet()) if (e.getKey() <= totalPages) s.addAll(e.getValue().recombed());
			return s;
		}

		public int pagesRead() {
			return (int) pages.keySet().stream().filter(p -> p <= totalPages).count();
		}

		public long oldestRead() {
			long t = Long.MAX_VALUE;
			for (Map.Entry<Integer, Page> e : pages.entrySet()) if (e.getKey() <= totalPages) t = Math.min(t, e.getValue().readAt());
			return t == Long.MAX_VALUE ? 0 : t;
		}

		public long newestRead() {
			long t = 0;
			for (Page p : pages.values()) t = Math.max(t, p.readAt());
			return t;
		}
	}

	private final Map<String, Bag> profiles = new LinkedHashMap<>();
	private JsonObject unknownTop = new JsonObject();

	public synchronized Bag bag(String profile) {
		return profiles.get(key(profile));
	}

	public synchronized Set<String> owned(String profile) {
		Bag b = profiles.get(key(profile));
		return b == null ? Set.of() : b.owned();
	}

	/** Records one page. Returns true when something changed (and the file should be saved). */
	public synchronized boolean recordPage(String profile, int page, int total, List<String> ids, long now) {
		return recordPage(profile, page, total, ids, List.of(), now);
	}

	public synchronized Set<String> recombed(String profile) {
		Bag b = profiles.get(key(profile));
		return b == null ? Set.of() : b.recombed();
	}

	public synchronized boolean recordPage(String profile, int page, int total, List<String> ids, List<String> recombed, long now) {
		if (page < 1 || total < 1 || page > total) return false;
		Bag b = profiles.computeIfAbsent(key(profile), k -> new Bag());
		Page old = b.pages.get(page);
		boolean changed = b.totalPages != total || old == null || !old.ids().equals(ids) || !old.recombed().equals(recombed);
		b.totalPages = total;
		b.pages.keySet().removeIf(p -> p > total);
		b.pages.put(page, new Page(now, List.copyOf(ids), List.copyOf(recombed)));
		return changed || now - old.readAt() > 60_000;
	}

	/** The profile's bag, created empty when missing (for saving a target before the bag is read). */
	public synchronized Bag bagOrNew(String profile) {
		return profiles.computeIfAbsent(key(profile), k -> new Bag());
	}

	private static String key(String profile) {
		return profile == null || profile.isEmpty() ? NO_PROFILE : profile;
	}

	public synchronized String toJson() {
		JsonObject root = unknownTop.deepCopy();
		root.addProperty("formatVersion", 1);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Bag> e : profiles.entrySet()) {
			JsonObject b = new JsonObject();
			b.addProperty("totalPages", e.getValue().totalPages);
			if (e.getValue().mpTarget > 0) b.addProperty("mpTarget", e.getValue().mpTarget);
			if (e.getValue().mpOverride > 0) b.addProperty("mpOverride", e.getValue().mpOverride);
			if (e.getValue().bagSlots > 0) b.addProperty("bagSlots", e.getValue().bagSlots);
			if (e.getValue().slotPrice > 0) b.addProperty("slotPrice", e.getValue().slotPrice);
			JsonObject pages = new JsonObject();
			for (Map.Entry<Integer, Page> p : e.getValue().pages.entrySet()) {
				JsonObject po = new JsonObject();
				po.addProperty("readAt", p.getValue().readAt());
				JsonArray ids = new JsonArray();
				for (String id : p.getValue().ids()) ids.add(id);
				po.add("ids", ids);
				JsonArray rec = new JsonArray();
				for (String id : p.getValue().recombed()) rec.add(id);
				po.add("recombed", rec);
				pages.add(String.valueOf(p.getKey()), po);
			}
			b.add("pages", pages);
			ps.add(e.getKey(), b);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		profiles.clear();
		JsonObject ps = root.has("profiles") ? root.getAsJsonObject("profiles") : new JsonObject();
		for (Map.Entry<String, JsonElement> e : ps.entrySet()) {
			JsonObject b = e.getValue().getAsJsonObject();
			Bag bag = new Bag();
			bag.totalPages = b.has("totalPages") ? b.get("totalPages").getAsInt() : 0;
			bag.mpTarget = b.has("mpTarget") ? b.get("mpTarget").getAsInt() : 0;
			bag.mpOverride = b.has("mpOverride") ? b.get("mpOverride").getAsInt() : 0;
			bag.bagSlots = b.has("bagSlots") ? b.get("bagSlots").getAsInt() : 0;
			bag.slotPrice = b.has("slotPrice") ? b.get("slotPrice").getAsDouble() : 0;
			if (b.has("pages")) for (Map.Entry<String, JsonElement> p : b.getAsJsonObject("pages").entrySet()) {
				JsonObject po = p.getValue().getAsJsonObject();
				List<String> ids = new ArrayList<>();
				if (po.has("ids")) for (JsonElement id : po.getAsJsonArray("ids")) ids.add(id.getAsString());
				List<String> rec = new ArrayList<>();
				if (po.has("recombed")) for (JsonElement id : po.getAsJsonArray("recombed")) rec.add(id.getAsString());
				try {
					bag.pages.put(Integer.parseInt(p.getKey()), new Page(po.has("readAt") ? po.get("readAt").getAsLong() : 0, ids, rec));
				} catch (NumberFormatException ignored) {
				}
			}
			profiles.put(e.getKey(), bag);
		}
		root.remove("profiles");
		root.remove("formatVersion");
		unknownTop = root;
	}
}
