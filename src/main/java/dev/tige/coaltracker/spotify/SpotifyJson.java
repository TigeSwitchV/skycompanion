package dev.tige.coaltracker.spotify;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Reads the Web API's "currently playing" answer. No game classes, so it is tested directly. */
public final class SpotifyJson {
	private SpotifyJson() {}

	/**
	 * The song or podcast episode in {@code body}, or null when nothing is playing (no item, an ad,
	 * or a private session). Songs: artists joined by ", ". Episodes: the show's name as the artist.
	 */
	public static NowPlaying parse(String body, long now) {
		if (body == null || body.isBlank()) return null;
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		JsonObject item = obj(root, "item");
		if (item == null) return null;
		String type = str(item, "type");
		String artist;
		JsonArray images;
		if ("episode".equals(type)) {
			JsonObject show = obj(item, "show");
			artist = show == null ? "" : str(show, "name");
			images = arr(item, "images");
			if ((images == null || images.isEmpty()) && show != null) images = arr(show, "images");
		} else {
			StringBuilder sb = new StringBuilder();
			JsonArray artists = arr(item, "artists");
			if (artists != null) for (JsonElement a : artists) {
				if (!a.isJsonObject()) continue;
				String n = str(a.getAsJsonObject(), "name");
				if (n.isEmpty()) continue;
				if (!sb.isEmpty()) sb.append(", ");
				sb.append(n);
			}
			artist = sb.toString();
			JsonObject album = obj(item, "album");
			images = album == null ? null : arr(album, "images");
		}
		String id = str(item, "id");
		if (id.isEmpty()) id = str(item, "uri");
		if (id.isEmpty()) id = str(item, "name");
		return new NowPlaying(id, str(item, "name"), artist, cover(images),
				num(root, "progress_ms"), num(item, "duration_ms"), bool(root, "is_playing"), now);
	}

	/** The smallest image at least 64 px wide (Spotify lists 640, 300 and 64), else the largest. */
	static String cover(JsonArray images) {
		if (images == null) return "";
		String best = "", biggest = "";
		int bestW = Integer.MAX_VALUE, biggestW = -1;
		for (JsonElement e : images) {
			if (!e.isJsonObject()) continue;
			JsonObject o = e.getAsJsonObject();
			String url = str(o, "url");
			if (url.isEmpty()) continue;
			int w = (int) num(o, "width");
			if (w >= 64 && w < bestW) { best = url; bestW = w; }
			if (w > biggestW) { biggest = url; biggestW = w; }
		}
		return best.isEmpty() ? biggest : best;
	}

	private static JsonObject obj(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	private static JsonArray arr(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
	}

	static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	private static long num(JsonObject o, String k) {
		JsonElement e = o.get(k);
		try {
			return e != null && e.isJsonPrimitive() ? e.getAsLong() : 0;
		} catch (NumberFormatException ex) {
			return 0;
		}
	}

	private static boolean bool(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() && e.getAsBoolean();
	}
}
