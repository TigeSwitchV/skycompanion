package dev.tige.skycompanion.loader;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LoaderLogicTest {
	@Test
	void versions() {
		assertEquals("3.67.0", Versions.clean("v3.67.0+26.2"));
		assertTrue(Versions.compare("3.67.0", "3.66.9") > 0);
		assertTrue(Versions.compare("3.9.0", "3.10.0") < 0);
		assertEquals(0, Versions.compare("v3.67", "3.67.0"));
		assertEquals("skycompanion-3.67.0+26.2.jar", Versions.jarName("v3.67.0", "26.2"));
	}

	private static final String SHA = "a".repeat(64);

	private static String release(String tag, String name, String digest) {
		return "{\"tag_name\":\"" + tag + "\",\"draft\":false,\"assets\":["
				+ "{\"name\":\"skycompanion-loader-1.0.0+26.2.jar\",\"url\":\"https://api.github.com/x/1\",\"size\":5,\"digest\":\"sha256:" + SHA + "\"},"
				+ "{\"name\":\"" + name + "\",\"url\":\"https://api.github.com/repos/o/r/releases/assets/2\",\"size\":1234"
				+ (digest == null ? "" : ",\"digest\":\"" + digest + "\"") + "}]}";
	}

	@Test
	void picksTheModJarForThisMinecraft() {
		Releases.Build b = Releases.pick(release("v3.67.0", "skycompanion-3.67.0+26.2.jar", "sha256:" + SHA), "26.2");
		assertNotNull(b);
		assertEquals("3.67.0", b.version());
		assertEquals(1234, b.size());
		assertEquals(SHA, b.sha256());
		assertTrue(b.assetUrl().endsWith("/assets/2"));
	}

	/** Beta builds (decision BV3): loader 1.2.0 already handles them, since it never compares versions. */
	@Test
	void picksABetaBuild() {
		Releases.Build b = Releases.pick(release("v4.0.0-beta.1", "skycompanion-4.0.0-beta.1+26.2.jar", "sha256:" + SHA), "26.2");
		assertNotNull(b);
		assertEquals("4.0.0-beta.1", b.version());
		assertEquals("skycompanion-4.0.0-beta.1+26.2.jar", b.assetName());
		assertEquals("4.0.0-beta.1", Versions.clean("4.0.0-beta.1+26.2"));
		assertTrue(Files2.isOldModJar("skycompanion-4.0.0-beta.1+26.2.jar"));
		assertTrue(CrashGuard.skip("4.0.0-beta.1", "4.0.0-beta.1", ""));
		assertFalse(CrashGuard.skip("4.0.0-beta.1", "4.0.0-beta.2", ""));
	}

	@Test
	void refusesUncheckedOrOtherMinecraft() {
		assertNull(Releases.pick(release("v3.67.0", "skycompanion-3.67.0+26.2.jar", null), "26.2"));
		assertNull(Releases.pick(release("v3.67.0", "skycompanion-3.67.0+26.2.jar", "sha1:abc"), "26.2"));
		assertNull(Releases.pick(release("v3.67.0", "skycompanion-3.67.0+26.3.jar", "sha256:" + SHA), "26.2"));
		assertNull(Releases.pick("{\"tag_name\":\"v1\",\"draft\":true,\"assets\":[]}", "26.2"));
	}

	@Test
	void oldJarNames() {
		assertTrue(Files2.isOldModJar("coaltracker-3.39.0+26.2.jar"));
		assertTrue(Files2.isOldModJar("skycompanion-3.66.0+26.2.jar"));
		assertFalse(Files2.isOldModJar("skycompanion-loader-1.0.0+26.2.jar"));
		assertFalse(Files2.isOldModJar("fabric-api-0.161.0.jar"));
		assertFalse(Files2.isOldModJar("skycompanion-notes.txt"));
	}

	@Test
	void cacheInstallsChecksAndRollsBack(@TempDir Path dir) throws Exception {
		JsonObject state = new JsonObject();
		Cache c = new Cache(dir, state);
		assertNull(c.current());

		Path a = dir.resolve("a.part");
		Files.writeString(a, "build one");
		c.install(a, "3.66.0", "skycompanion-3.66.0+26.2.jar", Files2.sha256(a));
		assertEquals("3.66.0", c.currentVersion());
		assertNotNull(c.current());

		Path b = dir.resolve("b.part");
		Files.writeString(b, "build two");
		c.install(b, "3.67.0", "skycompanion-3.67.0+26.2.jar", Files2.sha256(b));
		assertEquals("3.67.0", c.currentVersion());
		assertEquals("3.66.0", c.previousVersion());
		assertNotNull(c.previous());

		// A third build prunes the oldest.
		Path d = dir.resolve("d.part");
		Files.writeString(d, "build three");
		c.install(d, "3.68.0", "skycompanion-3.68.0+26.2.jar", Files2.sha256(d));
		assertFalse(Files.exists(dir.resolve("skycompanion-3.66.0+26.2.jar")));

		assertTrue(c.swap());
		assertEquals("3.67.0", c.currentVersion());
		assertEquals("3.68.0", c.previousVersion());

		// A changed jar is never loaded.
		Files.writeString(c.current(), "tampered");
		assertNull(c.current());
	}

	@Test
	void settingsDefaultsAndUnknownFieldsSurvive(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve(UpdaterFiles.SETTINGS), "{\"token\":\"t\",\"extra\":7}");
		JsonObject s = UpdaterFiles.settings(dir);
		assertTrue(UpdaterFiles.bool(s, "enabled", false));
		assertEquals(5, UpdaterFiles.integer(s, "maxWaitSeconds", 0));
		assertEquals(UpdaterFiles.DEFAULT_REPO, UpdaterFiles.str(s, "repo"));
		UpdaterFiles.write(dir.resolve(UpdaterFiles.SETTINGS), s);
		assertEquals(7, UpdaterFiles.read(dir.resolve(UpdaterFiles.SETTINGS)).get("extra").getAsInt());
	}
}
