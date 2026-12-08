package dev.tige.coaltracker.updater;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * The mod's side of the art pack (PF1): big pictures (the menu backdrop) are not in the mod jar; the
 * SkyCompanion Loader unpacks them into config/coaltracker/updater/art/ and names the folder and each
 * file's SHA-256 in art/current.json. Keep these keys in step with the loader's {@code Art}.
 * Every file is checked against its SHA-256 before use, so a damaged copy is never read: the caller
 * then falls back (the menus draw a plain colour). Pure (no Minecraft classes), tested.
 */
public final class ArtFiles {
	private ArtFiles() {}

	public static final String DIR = "art";
	public static final String CURRENT = "current.json";
	/** Development only: the dev client has no loader, so build.gradle points this at src/art. */
	public static final String DEV_PROPERTY = "coaltracker.artDir";

	/** The checked file for {@code name} (like "menus/backdrop.png"), or null when it is missing or damaged. */
	public static Path find(Path updaterDir, String name) {
		if (!safeName(name)) return null;
		Path art = updaterDir.resolve(DIR);
		JsonObject cur = UpdaterInfo.read(art.resolve(CURRENT));
		String folder = str(cur, "dir");
		if (!folder.matches("[0-9a-f]{12}")) return null;
		JsonElement files = cur.get("files");
		if (files == null || !files.isJsonObject()) return null;
		String sha = str(files.getAsJsonObject(), name);
		Path p = art.resolve(folder).resolve(name);
		return matches(p, sha) ? p : null;
	}

	/** The development copy from {@value #DEV_PROPERTY}, or null. */
	public static Path dev(String name) {
		String d = System.getProperty(DEV_PROPERTY, "");
		if (d.isEmpty() || !safeName(name)) return null;
		Path p = Path.of(d).resolve(name);
		return Files.isRegularFile(p) ? p : null;
	}

	static boolean safeName(String name) {
		if (name == null || name.isEmpty() || name.startsWith("/") || !name.matches("[A-Za-z0-9_./-]+")) return false;
		for (String part : name.split("/")) if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
		return true;
	}

	static boolean matches(Path p, String sha) {
		if (sha == null || !sha.matches("[0-9a-fA-F]{64}") || !Files.isRegularFile(p)) return false;
		try (InputStream in = Files.newInputStream(p)) {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] buf = new byte[65536];
			int n;
			while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
			return sha.equalsIgnoreCase(HexFormat.of().formatHex(md.digest()));
		} catch (IOException | NoSuchAlgorithmException e) {
			return false;
		}
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? "" : e.getAsString();
	}
}
