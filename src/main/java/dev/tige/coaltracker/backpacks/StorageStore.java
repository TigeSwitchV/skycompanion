package dev.tige.coaltracker.backpacks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The remembered storage pages (3.20.0, idea G3), per SkyBlock profile, saved as
 * {@code storage.json}. Each slot keeps the whole item as the game's own JSON form so it can be
 * drawn and hovered exactly as in game, plus plain text for search and prices. Only what the
 * player saw in a menu they opened is ever stored.
 */
public final class StorageStore {
	public static final int VERSION = 1;

	/**
	 * One remembered stack. {@code index} is its place on the page (row * 9 + column, glass rows
	 * already removed); {@code vanilla} is the Minecraft item id, used to draw something when the
	 * full item cannot be read back; {@code item} is the full item JSON, may be null.
	 */
	public record Slot(int index, String id, String name, int count, String search, String vanilla, JsonElement item) {}

	public record Page(String key, String title, long seen, int rows, List<Slot> slots) {
		public long items() {
			long n = 0;
			for (Slot s : slots) n += s.count();
			return n;
		}
	}

	public record Hit(String key, Slot slot) {}

	private final Map<String, Map<String, Page>> profiles = new LinkedHashMap<>();

	private static String p(String profile) {
		return profile == null ? "" : profile;
	}

	/** Stores a reading. Returns true when the contents differ from what was remembered (the seen time is always updated). */
	public synchronized boolean record(String profile, Page page) {
		Map<String, Page> pages = profiles.computeIfAbsent(p(profile), k -> new HashMap<>());
		Page old = pages.put(page.key(), page);
		return old == null || old.rows() != page.rows() || !sameSlots(old.slots(), page.slots());
	}

	static boolean sameSlots(List<Slot> a, List<Slot> b) {
		if (a.size() != b.size()) return false;
		for (int i = 0; i < a.size(); i++) {
			Slot x = a.get(i), y = b.get(i);
			if (x.index() != y.index() || x.count() != y.count() || !x.id().equals(y.id()) || !x.name().equals(y.name())
					|| !java.util.Objects.equals(x.item(), y.item())) return false;
		}
		return true;
	}

	public synchronized Page get(String profile, String key) {
		Map<String, Page> pages = profiles.get(p(profile));
		return pages == null ? null : pages.get(key);
	}

	/** Every remembered page of a profile, inventory first, then the vault, Ender Chest pages and backpacks. */
	public synchronized List<Page> pages(String profile) {
		Map<String, Page> pages = profiles.get(p(profile));
		if (pages == null) return List.of();
		List<Page> out = new ArrayList<>(pages.values());
		out.sort(Comparator.comparingInt((Page pg) -> StorageText.order(pg.key())).thenComparing(Page::key));
		return out;
	}

	/** Every remembered stack matching the query, in page order. */
	public List<Hit> search(String profile, String query) {
		List<Hit> out = new ArrayList<>();
		if (query == null || query.isBlank()) return out;
		for (Page pg : pages(profile))
			for (Slot s : pg.slots()) if (StorageText.matches(s.search(), query)) out.add(new Hit(pg.key(), s));
		return out;
	}

	public synchronized boolean forget(String profile, String key) {
		Map<String, Page> pages = profiles.get(p(profile));
		return pages != null && pages.remove(key) != null;
	}

	public synchronized boolean forgetAll(String profile) {
		Map<String, Page> pages = profiles.remove(p(profile));
		return pages != null && !pages.isEmpty();
	}

	// ---- file ------------------------------------------------------------------------------------

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("version", VERSION);
		JsonObject profs = new JsonObject();
		for (Map.Entry<String, Map<String, Page>> e : profiles.entrySet()) {
			JsonObject pages = new JsonObject();
			for (Page pg : e.getValue().values()) {
				JsonObject o = new JsonObject();
				o.addProperty("title", pg.title());
				o.addProperty("seen", pg.seen());
				o.addProperty("rows", pg.rows());
				JsonArray slots = new JsonArray();
				for (Slot s : pg.slots()) {
					JsonObject so = new JsonObject();
					so.addProperty("i", s.index());
					so.addProperty("id", s.id());
					so.addProperty("name", s.name());
					so.addProperty("n", s.count());
					so.addProperty("s", s.search());
					so.addProperty("v", s.vanilla());
					if (s.item() != null) so.add("item", s.item());
					slots.add(so);
				}
				o.add("slots", slots);
				pages.add(pg.key(), o);
			}
			profs.add(e.getKey(), pages);
		}
		root.add("profiles", profs);
		return root.toString();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles")) return;
		for (Map.Entry<String, JsonElement> pe : root.getAsJsonObject("profiles").entrySet()) {
			Map<String, Page> pages = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : pe.getValue().getAsJsonObject().entrySet()) {
				try {
					JsonObject o = e.getValue().getAsJsonObject();
					List<Slot> slots = new ArrayList<>();
					for (JsonElement se : o.getAsJsonArray("slots")) {
						JsonObject so = se.getAsJsonObject();
						slots.add(new Slot(so.get("i").getAsInt(), str(so, "id"), str(so, "name"), so.has("n") ? so.get("n").getAsInt() : 1,
								str(so, "s"), str(so, "v"), so.has("item") ? so.get("item") : null));
					}
					pages.put(e.getKey(), new Page(e.getKey(), str(o, "title"), o.has("seen") ? o.get("seen").getAsLong() : 0,
							o.has("rows") ? o.get("rows").getAsInt() : 1, slots));
				} catch (RuntimeException ignored) {
					// one unreadable page does not lose the others
				}
			}
			profiles.put(pe.getKey(), pages);
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}
}
