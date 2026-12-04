package dev.tige.coaltracker.routes;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads and writes routes in the Coleweight waypoint format (3.4.0), the format most Crystal
 * Hollows routes are shared in and which Skyblocker also reads:
 * {@code [{"x":1,"y":2,"z":3,"r":0,"g":1,"b":0,"options":{"name":1}}, ...]}.
 * Pure text handling; the clipboard itself is read and written by the caller.
 */
public final class ColeweightFormat {
	private ColeweightFormat() {}

	/**
	 * The waypoints in the text, in route order, or null when the text is not a Coleweight route.
	 * When every waypoint has a number as its name they are sorted by it, otherwise list order is kept.
	 */
	public static List<int[]> parse(String text) {
		if (text == null) return null;
		String t = text.trim();
		if (t.isEmpty() || t.charAt(0) != '[') return null;
		JsonArray arr;
		try {
			JsonElement root = JsonParser.parseString(t);
			if (!root.isJsonArray()) return null;
			arr = root.getAsJsonArray();
		} catch (Exception e) {
			return null;
		}
		record Entry(int[] pos, double order, int index) {}
		List<Entry> entries = new ArrayList<>();
		boolean allNumbered = true;
		for (int i = 0; i < arr.size(); i++) {
			JsonElement el = arr.get(i);
			if (!el.isJsonObject()) return null;
			JsonObject o = el.getAsJsonObject();
			Double x = num(o, "x"), y = num(o, "y"), z = num(o, "z");
			if (x == null || y == null || z == null) return null;
			double order = Double.NaN;
			if (o.has("options") && o.get("options").isJsonObject()) {
				JsonElement name = o.getAsJsonObject("options").get("name");
				if (name != null && name.isJsonPrimitive()) {
					try {
						order = Double.parseDouble(name.getAsString().trim());
					} catch (NumberFormatException ignored) {
						// a text name: keep the list order
					}
				}
			}
			if (Double.isNaN(order)) allNumbered = false;
			entries.add(new Entry(new int[]{(int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)}, order, i));
		}
		if (entries.isEmpty()) return null;
		if (allNumbered) entries.sort((a, b) -> a.order() != b.order() ? Double.compare(a.order(), b.order()) : Integer.compare(a.index(), b.index()));
		List<int[]> out = new ArrayList<>();
		for (Entry e : entries) out.add(e.pos());
		return out;
	}

	/** The route as Coleweight text, waypoints named 1, 2, 3... in order. */
	public static String write(List<int[]> points) {
		JsonArray arr = new JsonArray();
		for (int i = 0; i < points.size(); i++) {
			int[] p = points.get(i);
			JsonObject o = new JsonObject();
			o.addProperty("x", p[0]);
			o.addProperty("y", p[1]);
			o.addProperty("z", p[2]);
			o.addProperty("r", 0);
			o.addProperty("g", 1);
			o.addProperty("b", 0);
			JsonObject options = new JsonObject();
			options.addProperty("name", i + 1);
			o.add("options", options);
			arr.add(o);
		}
		return arr.toString();
	}

	private static Double num(JsonObject o, String key) {
		JsonElement e = o.get(key);
		if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return null;
		double v = e.getAsDouble();
		return Double.isFinite(v) ? v : null;
	}
}
