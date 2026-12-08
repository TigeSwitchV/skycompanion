package dev.tige.skycompanion.loader;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ArtTest {
	private static final String SHA = "b".repeat(64);

	private static Path zip(Path at, String... namesAndBodies) throws IOException {
		try (OutputStream os = Files.newOutputStream(at); ZipOutputStream z = new ZipOutputStream(os)) {
			for (int i = 0; i < namesAndBodies.length; i += 2) {
				z.putNextEntry(new ZipEntry(namesAndBodies[i]));
				z.write(namesAndBodies[i + 1].getBytes());
				z.closeEntry();
			}
		}
		return at;
	}

	@Test
	void picksTheArtPackOnlyWithADigest() {
		String rel = "{\"tag_name\":\"v4.0.0-beta.2\",\"assets\":[{\"name\":\"skycompanion-4.0.0-beta.2+26.2.jar\",\"url\":\"https://api.github.com/a/1\",\"size\":9,\"digest\":\"sha256:" + "a".repeat(64) + "\"},"
				+ "{\"name\":\"skycompanion-art.zip\",\"url\":\"https://api.github.com/a/2\",\"size\":77,\"digest\":\"sha256:" + SHA + "\"}]}";
		Releases.Build a = Art.pick(rel);
		assertNotNull(a);
		assertEquals(SHA, a.sha256());
		assertEquals(77, a.size());
		assertTrue(a.assetUrl().endsWith("/a/2"));
		assertNull(Art.pick("{\"assets\":[{\"name\":\"skycompanion-art.zip\",\"url\":\"u\"}]}"), "no digest, never used");
		assertNull(Art.pick("{\"tag_name\":\"v3.117.0\",\"assets\":[]}"), "older releases have no pack");
		// The mod jar picker never takes the art pack.
		assertEquals("skycompanion-4.0.0-beta.2+26.2.jar", Releases.pick(rel, "26.2").assetName());
	}

	@Test
	void installsChecksAndReplacesPacks(@TempDir Path dir) throws IOException {
		Path z1 = zip(dir.resolve("one.zip"), "menus/backdrop.png", "picture one");
		String sha1 = Files2.sha256(z1);
		assertFalse(Art.upToDate(dir, sha1));
		Art.install(dir, z1, sha1);
		assertTrue(Art.upToDate(dir, sha1));
		assertFalse(Files.exists(z1), "download removed after unpacking");
		Path pic = dir.resolve("art").resolve(sha1.substring(0, 12)).resolve("menus/backdrop.png");
		assertEquals("picture one", Files.readString(pic));

		// A damaged file means the pack is downloaded again.
		Files.writeString(pic, "damaged");
		assertFalse(Art.upToDate(dir, sha1));

		Path z2 = zip(dir.resolve("two.zip"), "menus/backdrop.png", "picture two");
		String sha2 = Files2.sha256(z2);
		Art.install(dir, z2, sha2);
		assertTrue(Art.upToDate(dir, sha2));
		assertFalse(Files.exists(pic.getParent().getParent()), "old pack pruned");
		JsonObject cur = UpdaterFiles.read(dir.resolve("art").resolve("current.json"));
		assertEquals(sha2.substring(0, 12), UpdaterFiles.str(cur, "dir"));
	}

	@Test
	void badPackKeepsTheOldOne(@TempDir Path dir) throws IOException {
		Path z1 = zip(dir.resolve("one.zip"), "menus/backdrop.png", "good");
		String sha1 = Files2.sha256(z1);
		Art.install(dir, z1, sha1);
		Path evil = zip(dir.resolve("evil.zip"), "../../mods/evil.jar", "x");
		assertThrows(IOException.class, () -> Art.install(dir, evil, Files2.sha256(evil)));
		Path notZip = dir.resolve("broken.zip");
		Files.writeString(notZip, "not a zip");
		assertThrows(IOException.class, () -> Art.install(dir, notZip, Files2.sha256(notZip)));
		assertTrue(Art.upToDate(dir, sha1), "current pack untouched");
		assertFalse(Files.exists(dir.getParent().resolve("mods")));
	}

	@Test
	void safeNames() {
		assertTrue(Art.safeName("menus/backdrop.png"));
		for (String bad : new String[]{"", "/abs.png", "../x", "a/../b", "a//b", "a\\b", "c:x", "a/"}) assertFalse(Art.safeName(bad), bad);
	}
}
