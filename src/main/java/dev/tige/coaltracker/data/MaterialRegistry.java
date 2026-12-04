package dev.tige.coaltracker.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** All tracked materials, loaded once from the bundled {@code coaltracker/materials.json}. */
public final class MaterialRegistry {
	private MaterialRegistry() {}

	public static final Material[] ALL = load();

	public static int size() {
		return ALL.length;
	}

	/** The material with this key, or null. */
	public static Material byKey(String key) {
		for (Material m : ALL) if (m.key.equals(key)) return m;
		return null;
	}

	private static Material[] load() {
		try (InputStream in = MaterialRegistry.class.getResourceAsStream("/coaltracker/materials.json")) {
			if (in == null) throw new IllegalStateException("materials.json is missing from the mod jar");
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			return parse(root);
		} catch (java.io.IOException e) {
			throw new IllegalStateException("Could not read materials.json", e);
		}
	}

	static Material[] parse(JsonObject root) {
		List<Material> out = new ArrayList<>();
		for (JsonElement me : root.getAsJsonArray("materials")) {
			JsonObject mo = me.getAsJsonObject();
			List<ItemForm> forms = parseForms(mo.getAsJsonArray("forms"));
			List<ItemForm> sellForms = mo.has("sellForms") ? parseForms(mo.getAsJsonArray("sellForms")) : List.of();
			out.add(new Material(out.size(), mo.get("key").getAsString(), mo.get("label").getAsString(),
					mo.has("color") ? mo.get("color").getAsString() : "§f",
					mo.has("pinned") && mo.get("pinned").getAsBoolean(), forms.toArray(new ItemForm[0]),
					sellForms.toArray(new ItemForm[0]), Activity.of(mo.has("activity") ? mo.get("activity").getAsString() : null), alsoIn(mo)));
		}
		if (out.isEmpty()) throw new IllegalStateException("materials.json lists no materials");
		return out.toArray(new Material[0]);
	}

	private static java.util.Set<Activity> alsoIn(JsonObject mo) {
		java.util.Set<Activity> out = java.util.EnumSet.noneOf(Activity.class);
		if (mo.has("alsoIn")) for (JsonElement e : mo.getAsJsonArray("alsoIn")) out.add(Activity.of(e.getAsString()));
		return out;
	}

	private static List<ItemForm> parseForms(JsonArray arr) {
		List<ItemForm> forms = new ArrayList<>();
		for (JsonElement fe : arr) {
			JsonObject fo = fe.getAsJsonObject();
			List<String> aliases = new ArrayList<>();
			if (fo.has("aliases")) {
				for (JsonElement a : fo.getAsJsonArray("aliases")) aliases.add(a.getAsString());
			}
			long units = fo.get("units").getAsLong();
			if (units <= 0) throw new IllegalStateException("units must be positive for " + fo.get("id"));
			forms.add(new ItemForm(fo.get("id").getAsString(), fo.get("name").getAsString(),
					aliases.toArray(new String[0]), units, fo.has("npc") ? fo.get("npc").getAsDouble() : 0));
		}
		return forms;
	}
}
