package dev.tige.coaltracker.backup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SaveDoctorTest {
	static final ZoneId Z = ZoneId.of("America/Chicago");
	static final long T = 1_764_000_000_000L;

	BackupCore.Dirs setup(Path root) throws Exception {
		BackupCore.Dirs d = new BackupCore.Dirs(root, root.resolve("config"));
		Files.createDirectories(d.data().resolve("sessions"));
		Files.createDirectories(d.data().resolve("item-repo"));
		Files.writeString(d.data().resolve("sessions/20261127-1.json"), "{\"s\":1}");
		Files.writeString(d.data().resolve("sacks.json"), "{\"c\":1}");
		Files.writeString(d.data().resolve("prices.json"), "{}");
		Files.writeString(d.data().resolve("item-repo/x.json"), "not json");
		Files.writeString(d.data().resolve("feature-health-report.txt"), "plain text");
		Files.writeString(d.settings(), "{\"hud\":true}");
		Files.writeString(d.lifetime(), "{\"formatVersion\":1,\"units\":{\"COAL\":1000},\"coins\":2500.0,\"activeMs\":60000}");
		return d;
	}

	byte[] b(String s) {
		return s.getBytes(StandardCharsets.UTF_8);
	}

	@Test
	void judgesFiles() {
		assertNull(SaveDoctor.problem(b("{\"a\":[1,2,{\"b\":NaN}]}")));
		assertNull(SaveDoctor.problem(b("[]")));
		assertNull(SaveDoctor.problem(b("null")));
		assertEquals("empty file", SaveDoctor.problem(new byte[0]));
		assertEquals("file holds no data", SaveDoctor.problem(new byte[]{0, 0, 0, 0}));
		assertEquals("file holds no data", SaveDoctor.problem(b("  \n ")));
		assertNotNull(SaveDoctor.problem(b("{\"a\":1,\"b\":")));
		assertNotNull(SaveDoctor.problem(b("{\"a\":12")));
		assertNotNull(SaveDoctor.problem(b("{\"a\":1}\u0000\u0000garbage")));
	}

	@Test
	void cleanSavesAreLeftAlone(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		SaveDoctor.State s = SaveDoctor.run(d, T, Z);
		assertEquals(0, s.newThisStart());
		assertTrue(s.findings().isEmpty());
		assertEquals(4, s.checked()); // session, sacks, settings, lifetime; caches, item repo and .txt skipped
		assertTrue(Files.exists(d.data().resolve("item-repo/x.json")));
		assertFalse(Files.exists(d.backups().resolve(SaveDoctor.BROKEN_DIR)));
	}

	@Test
	void brokenFileIsMovedNotDeletedAndGoodBackupPinned(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		BackupCore.create(d, "4.0.0-beta.5", BackupCore.Reason.DAILY, T - 86_400_000L, Z);
		String broken = "{\"formatVersion\":1,\"units\":{\"CO";
		Files.writeString(d.lifetime(), broken);
		Files.writeString(d.data().resolve("sacks.json"), "");
		SaveDoctor.State s = SaveDoctor.run(d, T, Z);
		assertEquals(2, s.newThisStart());
		assertFalse(Files.exists(d.lifetime()));
		assertFalse(Files.exists(d.data().resolve("sacks.json")));
		SaveDoctor.Finding life = s.findings().stream().filter(f -> f.file().equals(BackupCore.LIFETIME)).findFirst().orElseThrow();
		assertEquals(broken, Files.readString(d.backups().resolve(life.movedTo())));
		assertNotNull(life.goodBackup());
		assertEquals(T - 86_400_000L, life.goodBackupAt());
		assertEquals(java.util.Set.of(life.goodBackup()), SaveDoctor.pinned(d.backups()));

		// The pinned backup survives pruning even when it is the oldest of many.
		for (int i = 1; i <= 10; i++) BackupCore.create(d, "4.0.0-beta.6", BackupCore.Reason.DAILY, T + i * 86_400_000L, Z);
		BackupCore.prune(d.backups());
		assertTrue(Files.exists(d.backups().resolve(life.goodBackup())));
		assertEquals(BackupCore.KEEP_REGULAR + 1, BackupCore.list(d.backups()).size());

		// Findings survive the next start.
		Files.writeString(d.lifetime(), "{}");
		SaveDoctor.State next = SaveDoctor.run(d, T + 100, Z);
		assertEquals(0, next.newThisStart());
		assertEquals(2, next.findings().size());
	}

	@Test
	void fileRestorePutsBackOnlyThatFileAndClosesTheFinding(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		BackupCore.create(d, "4.0.0-beta.5", BackupCore.Reason.DAILY, T - 1000, Z);
		Files.writeString(d.lifetime(), "{\"units\":");
		Files.writeString(d.settings(), "{\"hud\":false}");
		SaveDoctor.State s = SaveDoctor.run(d, T, Z);
		SaveDoctor.Finding f = s.findings().get(0);
		// The game then starts a fresh lifetime file.
		Files.writeString(d.lifetime(), "{\"units\":{\"COAL\":5}}");
		BackupCore.stageFileRestore(d.backups(), d.backups().resolve(f.goodBackup()), List.of(f.file()), T + 10);
		BackupCore.Pending p = BackupCore.pending(d.backups());
		assertTrue(p.lifetime());
		assertEquals(List.of(BackupCore.LIFETIME), p.only());
		BackupCore.Result r = BackupCore.applyPending(d, "4.0.0-beta.6", T + 20, Z);
		assertTrue(r.ok(), r.message());
		assertEquals(List.of(BackupCore.LIFETIME), r.only());
		assertTrue(Files.readString(d.lifetime()).contains("1000"));
		assertEquals("{\"hud\":false}", Files.readString(d.settings())); // other files untouched
		SaveDoctor.resolve(d.backups(), r.only());
		assertTrue(SaveDoctor.read(d.backups()).findings().isEmpty());
		assertTrue(SaveDoctor.pinned(d.backups()).isEmpty());
		// The result file still reads back with its file list.
		assertEquals(List.of(BackupCore.LIFETIME), BackupCore.lastResult(d.backups()).only());
	}

	@Test
	void noGoodCopyWhenEveryBackupHasItBroken(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		Files.writeString(d.data().resolve("sacks.json"), "{\"a\"");
		BackupCore.create(d, "4.0.0-beta.5", BackupCore.Reason.DAILY, T - 1000, Z);
		SaveDoctor.State s = SaveDoctor.run(d, T, Z);
		assertEquals(1, s.newThisStart());
		assertNull(s.findings().get(0).goodBackup());
		assertTrue(SaveDoctor.pinned(d.backups()).isEmpty());
	}

	@Test
	void oldPendingWithoutOnlyStillRestoresEverything(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		Path zip = BackupCore.create(d, "4.0.0-beta.5", BackupCore.Reason.DAILY, T - 1000, Z);
		Files.writeString(d.settings(), "{\"hud\":false}");
		Files.createDirectories(d.backups());
		Files.writeString(d.backups().resolve(BackupCore.PENDING), "{\"file\":\"" + zip.getFileName() + "\",\"lifetime\":false,\"requestedAt\":1}");
		assertNull(BackupCore.pending(d.backups()).only());
		assertTrue(BackupCore.applyPending(d, "4.0.0-beta.6", T, Z).ok());
		assertEquals("{\"hud\":true}", Files.readString(d.settings()));
	}

	@Test
	void shortNames() {
		assertEquals("sacks.json", SaveDoctor.shortName("config/coaltracker/sacks.json"));
		assertEquals("lifetime totals", SaveDoctor.shortName(BackupCore.LIFETIME));
	}
}
