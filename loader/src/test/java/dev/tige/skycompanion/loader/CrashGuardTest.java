package dev.tige.skycompanion.loader;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import static org.junit.jupiter.api.Assertions.*;

class CrashGuardTest {
	private static JsonObject settings(int after, boolean onCrash) {
		JsonObject s = new JsonObject();
		s.addProperty("rollbackAfterStarts", after);
		s.addProperty("rollbackOnCrashReport", onCrash);
		return s;
	}

	@Test
	void goodStartResetsAndNewStateIsQuiet() {
		JsonObject st = new JsonObject();
		assertEquals(CrashGuard.Verdict.NOTHING, CrashGuard.judge(settings(2, true), st, "3.117.0", true));
		CrashGuard.starting(st, "3.117.0", 1000);
		st.addProperty("launchReached", true);
		assertEquals(CrashGuard.Verdict.NOTHING, CrashGuard.judge(settings(2, true), st, "3.117.0", true));
		assertEquals(0, UpdaterFiles.integer(st, "launchFailures", -1));
	}

	@Test
	void crashReportRollsBackAtOnceElseAfterTwo() {
		JsonObject st = new JsonObject();
		CrashGuard.starting(st, "3.117.0", 1000);
		assertEquals(CrashGuard.Verdict.ROLL_BACK, CrashGuard.judge(settings(2, true), st, "3.117.0", true));

		st = new JsonObject();
		CrashGuard.starting(st, "3.117.0", 1000);
		assertEquals(CrashGuard.Verdict.FAILED_WAIT, CrashGuard.judge(settings(2, true), st, "3.117.0", false));
		CrashGuard.starting(st, "3.117.0", 2000);
		assertEquals(1, UpdaterFiles.integer(st, "launchFailures", 0), "the same build keeps its count");
		assertEquals(CrashGuard.Verdict.ROLL_BACK, CrashGuard.judge(settings(2, true), st, "3.117.0", false));
	}

	@Test
	void settingsChangeTheRule() {
		JsonObject st = new JsonObject();
		CrashGuard.starting(st, "3.117.0", 1000);
		assertEquals(CrashGuard.Verdict.FAILED_WAIT, CrashGuard.judge(settings(2, false), st.deepCopy(), "3.117.0", true));
		assertEquals(CrashGuard.Verdict.ROLL_BACK, CrashGuard.judge(settings(1, false), st.deepCopy(), "3.117.0", false));
		assertEquals(CrashGuard.Verdict.NOTHING, CrashGuard.judge(settings(0, true), st.deepCopy(), "3.117.0", true), "0 = off");
		// Another build is current now (an update landed): the old failure says nothing about it.
		assertEquals(CrashGuard.Verdict.NOTHING, CrashGuard.judge(settings(1, true), st.deepCopy(), "3.118.0", true));
	}

	@Test
	void badBuildIsSkippedUnlessPinned() {
		JsonObject st = new JsonObject();
		CrashGuard.starting(st, "3.117.0", 1000);
		CrashGuard.rolledBack(st, "3.117.0", 5000);
		String bad = UpdaterFiles.str(st, "badVersion");
		assertTrue(CrashGuard.skip(bad, "3.117.0", ""));
		assertFalse(CrashGuard.skip(bad, "3.118.0", ""));
		assertFalse(CrashGuard.skip(bad, "3.117.0", "3.117.0"));
		assertEquals(CrashGuard.Verdict.NOTHING, CrashGuard.judge(settings(1, true), st, "3.116.0", true));
	}

	@Test
	void findsCrashFilesWrittenSinceTheStart(@TempDir Path game) throws Exception {
		assertFalse(CrashGuard.crashSince(game, 1000));
		Path dir = Files.createDirectories(game.resolve("crash-reports"));
		Path old = Files.writeString(dir.resolve("crash-2026-12-01_10.00.00-client.txt"), "x");
		Files.setLastModifiedTime(old, FileTime.fromMillis(500));
		assertFalse(CrashGuard.crashSince(game, 1000));
		Path jvm = Files.writeString(game.resolve("hs_err_pid123.log"), "x");
		Files.setLastModifiedTime(jvm, FileTime.fromMillis(1500));
		assertTrue(CrashGuard.crashSince(game, 1000));
		assertFalse(CrashGuard.crashSince(game, 0), "no recorded start");
	}
}
