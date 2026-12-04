package dev.tige.coaltracker.progression;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One progression guide (3.58.0): stages, each with the loadout per slot and the other steps of that
 * stage, plus who wrote it. Loaded from a JSON file shipped in the jar
 * ({@code assets/coaltracker/progression/<id>.json}). Pure, unit tested.
 *
 * <p>Slots: helmet, chestplate, leggings, boots, necklace, cloak, belt, gloves, pet (up to 3), tool
 * (up to 4). Chip types: enchant, reforge, recomb, gem, potato, stars, part, pet_level, pet_item.
 * Step checks: hotm, powder, attribute, mp, item, manual.
 */
public record Guide(String id, String activity, String method, String title, Credit credit, List<Stage> stages) {

	public static final List<String> ARMOR = List.of("helmet", "chestplate", "leggings", "boots");
	public static final List<String> EQUIPMENT = List.of("necklace", "cloak", "belt", "gloves");

	public record Credit(String guide, List<String> authors, String source, String url, String note) {
		/** "Based on the X by A, B and C". */
		public String line() {
			StringBuilder sb = new StringBuilder("Based on the ").append(guide);
			if (!authors.isEmpty()) {
				sb.append(" by ");
				for (int i = 0; i < authors.size(); i++) {
					if (i > 0) sb.append(i == authors.size() - 1 ? " and " : ", ");
					sb.append(authors.get(i));
				}
			}
			if (!source.isEmpty()) sb.append(" (").append(source).append(")");
			return sb.toString();
		}
	}

	/** An enchant, reforge, gem ... the guide wants on an item. {@code level} doubles as count for gems and stars. */
	public record Chip(String type, String id, int level, String name) {
		public String label() {
			if (!name.isEmpty()) return name;
			return switch (type) {
				case "recomb" -> "Recombobulated";
				case "reforge" -> "Reforge: " + pretty(id);
				case "gem" -> (level > 1 ? level + "x " : "") + pretty(id);
				case "potato" -> level + " Hot Potato Books";
				case "stars" -> level + " stars";
				case "pet_level" -> "Level " + level;
				default -> pretty(id) + (level > 0 ? " " + roman(level) : "");
			};
		}
	}

	/** The guide's pick for one slot. {@code item} is a SkyBlock id; for pets the pet type (SCATHA). */
	public record Pick(String slot, String item, List<String> alts, String name, String note, String gain,
					   List<Chip> enchants, List<Chip> upgrades) {}

	public record Step(String text, String check, String key, double min) {}

	public record Stage(String id, String name, String goal, List<Pick> picks, List<Step> steps) {}

	public static Guide parse(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		JsonObject c = o.has("credit") ? o.getAsJsonObject("credit") : new JsonObject();
		Credit credit = new Credit(s(c, "guide"), strings(c, "authors"), s(c, "source"), s(c, "url"), s(c, "note"));
		List<Stage> stages = new ArrayList<>();
		for (JsonElement se : arr(o, "stages")) {
			JsonObject so = se.getAsJsonObject();
			List<Pick> picks = new ArrayList<>();
			for (JsonElement pe : arr(so, "picks")) {
				JsonObject po = pe.getAsJsonObject();
				picks.add(new Pick(s(po, "slot").toLowerCase(Locale.ROOT), s(po, "item").toUpperCase(Locale.ROOT), strings(po, "alts"),
						s(po, "name"), s(po, "note"), s(po, "gain"), chips(po, "enchants", "enchant"), chips(po, "upgrades", null)));
			}
			List<Step> steps = new ArrayList<>();
			for (JsonElement te : arr(so, "steps")) {
				JsonObject to = te.getAsJsonObject();
				String check = to.has("check") ? s(to, "check") : "manual";
				steps.add(new Step(s(to, "text"), check, s(to, "key"), to.has("min") ? to.get("min").getAsDouble() : 0));
			}
			stages.add(new Stage(s(so, "id"), s(so, "name"), s(so, "goal"), picks, steps));
		}
		return new Guide(s(o, "id"), s(o, "activity"), s(o, "method"), s(o, "title"), credit, stages);
	}

	private static List<Chip> chips(JsonObject o, String key, String defType) {
		List<Chip> out = new ArrayList<>();
		for (JsonElement e : arr(o, key)) {
			JsonObject co = e.getAsJsonObject();
			String type = co.has("type") ? s(co, "type") : defType == null ? "" : defType;
			int level = co.has("level") ? co.get("level").getAsInt() : co.has("count") ? co.get("count").getAsInt() : 0;
			String id = s(co, "id");
			out.add(new Chip(type, type.equals("enchant") ? id.toLowerCase(Locale.ROOT) : id.toUpperCase(Locale.ROOT), level, s(co, "name")));
		}
		return out;
	}

	private static JsonArray arr(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonArray() ? o.getAsJsonArray(k) : new JsonArray();
	}

	private static List<String> strings(JsonObject o, String k) {
		List<String> out = new ArrayList<>();
		for (JsonElement e : arr(o, k)) out.add(e.getAsString());
		return out;
	}

	private static String s(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	/** "PERFECT_AMBER" -> "Perfect Amber", "ultimate_flowstate" -> "Flow State" style best effort. */
	public static String pretty(String id) {
		if (id == null || id.isEmpty()) return "";
		String t = id.toLowerCase(Locale.ROOT).replace("ultimate_", "");
		StringBuilder sb = new StringBuilder();
		for (String w : t.split("_")) {
			if (w.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return sb.toString();
	}

	public static String roman(int n) {
		String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
		return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
	}
}
