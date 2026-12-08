package dev.tige.skycompanion.loader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The art pack (PF1, loader 1.3.0): the big pictures live in their own release asset,
 * {@value #ASSET}, instead of inside every mod jar. The loader keeps one unpacked copy in
 * config/coaltracker/updater/art/ and downloads it again only when its SHA-256 on GitHub changes, so
 * most updates are only the small mod jar.
 * <p>
 * Layout: art/&lt;first 12 hex of the zip's SHA-256&gt;/&lt;files&gt; plus art/current.json naming that folder and
 * each file's SHA-256. A new pack goes into a new folder and current.json is swapped last, so the mod
 * never reads half a pack, and a file the mod has open is never overwritten (Windows refuses that).
 * The mod reads current.json through its own copy of these keys (updater/ArtFiles); keep them in step.
 * Files only, no game classes, so it is tested.
 */
public final class Art {
	private Art() {}

	public static final String ASSET = "skycompanion-art.zip";
	public static final String DIR = "art";
	public static final String CURRENT = "current.json";
	/** Limits for unpacking: the pack is a few pictures, so anything bigger is refused. */
	static final int MAX_FILES = 64;
	static final long MAX_BYTES = 64L << 20;

	/** The art pack of a release, or null when the release has none (older releases kept the art in the jar). */
	public static Releases.Build pick(String releaseJson) {
		JsonObject rel = JsonParser.parseString(releaseJson).getAsJsonObject();
		JsonArray assets = rel.has("assets") && rel.get("assets").isJsonArray() ? rel.getAsJsonArray("assets") : new JsonArray();
		for (JsonElement e : assets) {
			if (!e.isJsonObject()) continue;
			JsonObject a = e.getAsJsonObject();
			if (!ASSET.equals(str(a, "name"))) continue;
			String digest = str(a, "digest");
			if (!digest.startsWith("sha256:")) return null;
			String sha = digest.substring(7).toLowerCase();
			if (!sha.matches("[0-9a-f]{64}")) return null;
			long size = a.has("size") ? a.get("size").getAsLong() : -1;
			return new Releases.Build("", ASSET, str(a, "url"), size, sha);
		}
		return null;
	}

	/** True when the unpacked pack with this SHA-256 is in place and every file still matches. */
	public static boolean upToDate(Path updaterDir, String sha256) {
		JsonObject cur = UpdaterFiles.read(updaterDir.resolve(DIR).resolve(CURRENT));
		if (!sha256.equalsIgnoreCase(UpdaterFiles.str(cur, "sha256"))) return false;
		return intact(updaterDir.resolve(DIR), cur);
	}

	/** Every file current.json lists is there with its recorded SHA-256. */
	static boolean intact(Path artDir, JsonObject cur) {
		String folder = UpdaterFiles.str(cur, "dir");
		if (!folder.matches("[0-9a-f]{12}") || !cur.has("files") || !cur.get("files").isJsonObject()) return false;
		JsonObject files = cur.getAsJsonObject("files");
		if (files.isEmpty()) return false;
		for (String name : files.keySet()) {
			if (!safeName(name)) return false;
			if (!Files2.matches(artDir.resolve(folder).resolve(name), UpdaterFiles.str(files, name))) return false;
		}
		return true;
	}

	/**
	 * Unpacks a downloaded zip whose SHA-256 was already checked against GitHub's, then makes it current
	 * and removes older packs. A bad zip throws and leaves the current pack as it was.
	 */
	public static void install(Path updaterDir, Path verifiedZip, String sha256) throws IOException {
		Path artDir = updaterDir.resolve(DIR);
		Files.createDirectories(artDir);
		String folder = sha256.toLowerCase().substring(0, 12);
		Path tmp = artDir.resolve(folder + ".part");
		deleteTree(tmp);
		JsonObject files = new JsonObject();
		try (ZipFile zip = new ZipFile(verifiedZip.toFile())) {
			long total = 0;
			int count = 0;
			Enumeration<? extends ZipEntry> en = zip.entries();
			while (en.hasMoreElements()) {
				ZipEntry e = en.nextElement();
				if (e.isDirectory()) continue;
				String name = e.getName();
				if (!safeName(name)) throw new IOException("Art pack has a bad file name: " + name);
				if (++count > MAX_FILES) throw new IOException("Art pack has too many files.");
				Path out = tmp.resolve(name);
				Files.createDirectories(out.getParent());
				try (InputStream in = zip.getInputStream(e); OutputStream os = Files.newOutputStream(out)) {
					byte[] buf = new byte[65536];
					int n;
					while ((n = in.read(buf)) > 0) {
						total += n;
						if (total > MAX_BYTES) throw new IOException("Art pack is too big.");
						os.write(buf, 0, n);
					}
				}
				files.addProperty(name, Files2.sha256(out));
			}
		} catch (IOException e) {
			deleteTree(tmp);
			throw e;
		}
		if (files.isEmpty()) {
			deleteTree(tmp);
			throw new IOException("Art pack is empty.");
		}
		Path target = artDir.resolve(folder);
		deleteTree(target);
		Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
		JsonObject cur = new JsonObject();
		cur.addProperty("sha256", sha256.toLowerCase());
		cur.addProperty("dir", folder);
		cur.add("files", files);
		UpdaterFiles.write(artDir.resolve(CURRENT), cur);
		Files.deleteIfExists(verifiedZip);
		prune(updaterDir);
	}

	/** Removes every pack folder and leftover download except the current one. Never throws. */
	public static void prune(Path updaterDir) {
		Path artDir = updaterDir.resolve(DIR);
		String keep = UpdaterFiles.str(UpdaterFiles.read(artDir.resolve(CURRENT)), "dir");
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(artDir)) {
			for (Path p : ds) {
				String n = p.getFileName().toString();
				if (n.equals(CURRENT) || n.equals(keep)) continue;
				try {
					deleteTree(p);
				} catch (IOException ignored) {
					// Still open (the mod reading a picture); next start tries again.
				}
			}
		} catch (IOException ignored) {
			// No art folder yet.
		}
	}

	/** Plain relative names only: letters, digits, - _ . and /, no "..", no leading slash. */
	static boolean safeName(String name) {
		if (name == null || name.isEmpty() || name.length() > 200 || name.startsWith("/") || name.endsWith("/")) return false;
		if (!name.matches("[A-Za-z0-9_./-]+")) return false;
		for (String part : name.split("/")) if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
		return true;
	}

	static void deleteTree(Path p) throws IOException {
		if (!Files.exists(p)) return;
		if (!Files.isDirectory(p)) {
			Files.deleteIfExists(p);
			return;
		}
		try (Stream<Path> s = Files.walk(p)) {
			for (Path q : s.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(q);
		}
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}
}
