package dev.tige.skycompanion.loader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Reads GitHub's release JSON and picks the mod jar out of it. Pure, tested. */
public final class Releases {
	private Releases() {}

	/** One downloadable build: its version, the asset's API url, size and expected SHA-256 (lower-case hex). */
	public record Build(String version, String assetName, String assetUrl, long size, String sha256) {}

	/**
	 * The mod jar of a release for this Minecraft version, or null when the release has none.
	 * The loader jar and anything for another Minecraft version are skipped. GitHub gives each asset a
	 * "digest" ("sha256:..."); a release without one is refused, so nothing unchecked is ever loaded.
	 */
	public static Build pick(String releaseJson, String mcVersion) {
		JsonObject rel = JsonParser.parseString(releaseJson).getAsJsonObject();
		if (rel.has("draft") && rel.get("draft").getAsBoolean()) return null;
		String version = Versions.clean(str(rel, "tag_name"));
		if (version.isEmpty()) return null;
		String want = Versions.jarName(version, mcVersion);
		JsonArray assets = rel.has("assets") && rel.get("assets").isJsonArray() ? rel.getAsJsonArray("assets") : new JsonArray();
		for (JsonElement e : assets) {
			if (!e.isJsonObject()) continue;
			JsonObject a = e.getAsJsonObject();
			if (!want.equals(str(a, "name"))) continue;
			String digest = str(a, "digest");
			if (!digest.startsWith("sha256:")) return null;
			String sha = digest.substring(7).toLowerCase();
			if (!sha.matches("[0-9a-f]{64}")) return null;
			long size = a.has("size") ? a.get("size").getAsLong() : -1;
			return new Build(version, want, str(a, "url"), size, sha);
		}
		return null;
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}
}
