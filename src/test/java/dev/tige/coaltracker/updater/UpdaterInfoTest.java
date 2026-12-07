package dev.tige.coaltracker.updater;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UpdaterInfoTest {
	@Test
	void betaLabels() {
		assertEquals("4.0.0 Beta 1", UpdaterInfo.label("4.0.0-beta.1+26.2"));
		assertEquals("4.0.0 Beta 10", UpdaterInfo.label("v4.0.0-beta.10"));
		assertEquals("3.117.0", UpdaterInfo.label("3.117.0+26.2"));
		assertEquals("4.0.0", UpdaterInfo.label("4.0.0"));
		assertTrue(UpdaterInfo.isBeta("4.0.0-beta.1+26.2"));
		assertFalse(UpdaterInfo.isBeta("4.0.0+26.2"));
	}

	@Test
	void notInstalled(@TempDir Path dir) {
		List<String> l = UpdaterInfo.status(dir, "3.67.0", 0);
		assertEquals(1, l.size());
		assertTrue(l.get(0).contains("not installed"));
	}

	@Test
	void statusNeverShowsTheToken(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("state.json"), "{\"loadedFrom\":\"loader\",\"lastCheck\":0,\"lastResult\":\"Up to date (3.67.0).\",\"previous\":\"3.66.0\"}");
		Files.writeString(dir.resolve("updater.json"), "{\"token\":\"github_pat_ABCDEFGHIJKLMNOPQRSTUVWXYZ1234\",\"keep\":1}");
		String all = String.join("\n", UpdaterInfo.status(dir, "3.67.0", 10 * 60000));
		assertTrue(all.contains("loaded by the SkyCompanion Loader"));
		assertTrue(all.contains("...1234"));
		assertFalse(all.contains("ABCDEFGH"));
		assertTrue(all.contains("Previous build: 3.66.0"));
	}

	@Test
	void editsKeepOtherFields(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("updater.json"), "{\"token\":\"x\",\"keep\":1}");
		Files.writeString(dir.resolve("state.json"), "{\"previous\":\"3.66.0\"}");
		UpdaterInfo.setEnabled(dir, false);
		assertTrue(UpdaterInfo.rollback(dir).contains("3.66.0"));
		var s = UpdaterInfo.read(dir.resolve("updater.json"));
		assertFalse(s.get("enabled").getAsBoolean());
		assertEquals("3.66.0", s.get("pin").getAsString());
		assertEquals(1, s.get("keep").getAsInt());
		UpdaterInfo.pin(dir, "");
		assertEquals("", UpdaterInfo.read(dir.resolve("updater.json")).get("pin").getAsString());
	}

	@Test
	void tokenMustLookLikeOne(@TempDir Path dir) throws Exception {
		assertTrue(UpdaterInfo.token(dir, "hello world").contains("does not hold"));
		assertFalse(Files.exists(dir.resolve("updater.json")));
		assertTrue(UpdaterInfo.token(dir, " github_pat_11ABCDEFG0123456789_abcdefWXYZ \n").contains("WXYZ"));
		assertEquals("github_pat_11ABCDEFG0123456789_abcdefWXYZ", UpdaterInfo.read(dir.resolve("updater.json")).get("token").getAsString());
	}

	@Test
	void crashGuardLine(@TempDir Path dir) throws Exception {
		java.nio.file.Files.writeString(dir.resolve(UpdaterInfo.STATE), "{\"loadedFrom\":\"loader\",\"badVersion\":\"3.117.0\",\"rolledBackAt\":0}");
		String all = String.join("\n", UpdaterInfo.status(dir, "3.116.0", 10 * 60000));
		assertTrue(all.contains("3.117.0 didn't start"), all);
		assertFalse(String.join("\n", UpdaterInfo.status(dir, "3.117.0", 0)).contains("Crash guard"), "pinned back on purpose");
	}
}
