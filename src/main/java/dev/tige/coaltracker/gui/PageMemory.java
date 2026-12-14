package dev.tige.coaltracker.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.SafeFiles;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * NV4 (4.0.0-beta.20, decisions PG1 to PG6): each dashboard page remembers how far it was scrolled, the item
 * pages their search text, and the page filters that are not settings, so coming back to a page (or reopening
 * the dashboard, or restarting the game) lands where you left it. A page whose numbers follow the sidebar skill is
 * remembered per skill, and each Settings tab on its own. Saved in {@code page-memory.json} when the dashboard
 * closes. The instance part is pure, so it is unit tested; the dashboard decides which place it is showing.
 */
public final class PageMemory {

	private final Map<String, Integer> scrolls = new HashMap<>();
	private final Map<String, String> queries = new HashMap<>();
	private final Map<String, String> filters = new HashMap<>();

	/**
	 * The key of one place: the page, plus the sidebar skill when the page shows that skill's numbers
	 * ({@code skill} null for All or a skill-neutral page), plus the Settings tab ({@code tab} below 0 for none).
	 */
	public static String key(String page, String skill, int tab) {
		StringBuilder b = new StringBuilder(page);
		if (skill != null) b.append('|').append(skill);
		if (tab >= 0) b.append('#').append(tab);
		return b.toString();
	}

	/** How far the place was scrolled when last seen; 0 for a place never seen. */
	public synchronized int scroll(String key) {
		return key == null ? 0 : scrolls.getOrDefault(key, 0);
	}

	public synchronized void scroll(String key, int scroll) {
		if (key == null) return;
		if (scroll <= 0) scrolls.remove(key);
		else scrolls.put(key, scroll);
	}

	/** The search text an item page held when last seen; empty for none. */
	public synchronized String query(String page) {
		return page == null ? "" : queries.getOrDefault(page, "");
	}

	public synchronized void query(String page, String query) {
		if (page == null) return;
		if (query == null || query.isBlank()) queries.remove(page);
		else queries.put(page, query);
	}

	/** A page filter by name ("healthFilter"), or null when none was kept. */
	public synchronized String filter(String name) {
		return filters.get(name);
	}

	public synchronized void filter(String name, String value) {
		if (value == null) filters.remove(name);
		else filters.put(name, value);
	}

	/** {"scroll":{"HISTORY|mining":120},"search":{"STORAGE":"drill"},"filters":{"healthFilter":"2"}}. */
	public synchronized String toJson() {
		JsonObject o = new JsonObject(), s = new JsonObject(), q = new JsonObject(), f = new JsonObject();
		scrolls.forEach(s::addProperty);
		queries.forEach(q::addProperty);
		filters.forEach(f::addProperty);
		o.add("scroll", s);
		o.add("search", q);
		o.add("filters", f);
		return o.toString();
	}

	/** Adds what was saved; a broken entry is skipped, unknown sections are ignored. */
	public synchronized void load(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		for (Map.Entry<String, JsonElement> e : section(o, "scroll").entrySet()) {
			try {
				int v = e.getValue().getAsInt();
				if (v > 0) scrolls.put(e.getKey(), v);
			} catch (RuntimeException ex) {
				// not a number: skipped
			}
		}
		for (Map.Entry<String, JsonElement> e : section(o, "search").entrySet())
			if (e.getValue().isJsonPrimitive()) query(e.getKey(), e.getValue().getAsString());
		for (Map.Entry<String, JsonElement> e : section(o, "filters").entrySet())
			if (e.getValue().isJsonPrimitive()) filters.put(e.getKey(), e.getValue().getAsString());
	}

	private static JsonObject section(JsonObject o, String name) {
		JsonElement e = o.get(name);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
	}

	public synchronized void clear() {
		scrolls.clear();
		queries.clear();
		filters.clear();
	}

	// ---- the game's copy, saved in page-memory.json ---------------------------------------------------

	/** The dashboard's memory, kept for the whole game and saved across restarts (PG6). */
	public static final PageMemory SAVED = new PageMemory();
	private static Path file;
	/** Set on the IO thread once the file was read, so the dashboard applies the saved filters once. */
	private static volatile boolean loaded = false;

	public static void init(Path dataDir) {
		file = dataDir.resolve("page-memory.json");
		// The IO thread runs tasks in order, so every save comes after this load.
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) SAVED.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable page-memory.json", e);
			}
			loaded = true;
		});
	}

	/** True once the saved file was read (or there was none). */
	public static boolean loaded() {
		return loaded;
	}

	/** Writes the memory on the IO thread (the dashboard calls it when it closes). */
	public static void save() {
		if (file == null) return;
		Path f = file;
		String json = SAVED.toJson();
		IoThread.run(() -> {
			try {
				SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save page-memory.json", e);
			}
		});
	}
}
