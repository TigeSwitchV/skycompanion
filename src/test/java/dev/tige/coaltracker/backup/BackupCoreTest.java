package dev.tige.coaltracker.backup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class BackupCoreTest {
	static final ZoneId Z = ZoneId.of("America/Chicago");

	BackupCore.Dirs setup(Path root) throws Exception {
		BackupCore.Dirs d = new BackupCore.Dirs(root, root.resolve("config"));
		Files.createDirectories(d.data().resolve("sessions"));
		Files.createDirectories(d.data().resolve("item-repo"));
		Files.writeString(d.data().resolve("sessions/20261127-1.json"), "{\"s\":1}");
		Files.writeString(d.data().resolve("collections.json"), "{\"c\":1}");
		Files.writeString(d.data().resolve("prices.json"), "{}");
		Files.writeString(d.data().resolve("ah-prices.json"), "{}");
		Files.writeString(d.data().resolve("item-repo/neu-repo.zip"), "big");
		Files.writeString(d.settings(), "{\"hud\":true}");
		Files.writeString(d.lifetime(), "{\"formatVersion\":1,\"units\":{\"COAL\":1000,\"HARD_STONE\":50},\"coins\":2500.0,\"activeMs\":60000,\"future\":7}");
		return d;
	}

	@Test
	void backupHoldsSavesButNotCachesOrRepo(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		Path zip = BackupCore.create(d, "3.27.0", BackupCore.Reason.MANUAL, 1_764_000_000_000L, Z);
		try (ZipFile z = new ZipFile(zip.toFile())) {
			assertNotNull(z.getEntry("config/coaltracker/sessions/20261127-1.json"));
			assertNotNull(z.getEntry("config/coaltracker/collections.json"));
			assertNotNull(z.getEntry("config/coaltracker.json"));
			assertNotNull(z.getEntry("coaltracker-lifetime.json"));
			assertNull(z.getEntry("config/coaltracker/prices.json"));
			assertNull(z.getEntry("config/coaltracker/ah-prices.json"));
			assertNull(z.getEntry("config/coaltracker/item-repo/neu-repo.zip"));
		}
		BackupCore.Entry e = BackupCore.read(zip);
		assertEquals("3.27.0", e.version());
		assertEquals(BackupCore.Reason.MANUAL, e.reason());
		assertEquals(1, e.sessions());
		assertEquals(4, e.files());
		assertEquals(1000, e.lifetime().coal());
		assertEquals(2500.0, e.lifetime().coins());
		assertFalse(Files.list(d.backups()).anyMatch(p -> p.toString().endsWith(".tmp")));
	}

	@Test
	void pruneKeepsSevenRegularAndThreeOfEachSpecial(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		long t = 1_764_000_000_000L;
		for (int i = 0; i < 10; i++) BackupCore.create(d, "3.27.0", BackupCore.Reason.DAILY, t + i * 86_400_000L, Z);
		for (int i = 0; i < 5; i++) BackupCore.create(d, "3.27.0", BackupCore.Reason.UPDATE, t + i * 1000L, Z);
		for (int i = 0; i < 4; i++) BackupCore.create(d, "3.27.0", BackupCore.Reason.RESTORE, t + i * 2000L, Z);
		assertEquals(10 - 7 + 5 - 3 + 4 - 3, BackupCore.prune(d.backups()));
		List<BackupCore.Entry> left = BackupCore.list(d.backups());
		assertEquals(13, left.size());
		// The newest daily ones survive.
		assertEquals(t + 9 * 86_400_000L, left.get(0).createdAt());
		assertEquals(7, left.stream().filter(e -> e.reason() == BackupCore.Reason.DAILY).count());
	}

	@Test
	void startupReasonDailyUpdateAndFirst() {
		LocalDate today = LocalDate.of(2026, 11, 28);
		assertEquals(BackupCore.Reason.FIRST, BackupCore.startupReason(null, "3.27.0", List.of(), today, Z));
		assertEquals(BackupCore.Reason.UPDATE, BackupCore.startupReason("3.27.0", "3.28.0", List.of(), today, Z));
		long todayNoon = today.atTime(12, 0).atZone(Z).toInstant().toEpochMilli();
		var e = new BackupCore.Entry(Path.of("x.zip"), "x.zip", todayNoon, "3.27.0", BackupCore.Reason.DAILY, 1, 1, 0, null);
		assertNull(BackupCore.startupReason("3.27.0", "3.27.0", List.of(e), today, Z));
		assertEquals(BackupCore.Reason.DAILY, BackupCore.startupReason("3.27.0", "3.27.0", List.of(e), today.plusDays(1), Z));
	}

	@Test
	void restoreLeavesLifetimeUnlessTicked(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		Path zip = BackupCore.create(d, "3.27.0", BackupCore.Reason.DAILY, 1_764_000_000_000L, Z);
		String lifeAfter = "{\"formatVersion\":1,\"units\":{\"COAL\":9999},\"coins\":1.0,\"activeMs\":1}";
		Files.writeString(d.lifetime(), lifeAfter);
		Files.writeString(d.data().resolve("collections.json"), "{\"broken\":true}");
		Files.writeString(d.data().resolve("sessions/20261128-2.json"), "{\"s\":2}");
		Files.writeString(d.data().resolve("prices.json"), "{\"fresh\":1}");

		BackupCore.stageRestore(d.backups(), zip, false, 5);
		assertNotNull(BackupCore.pending(d.backups()));
		BackupCore.Result r = BackupCore.applyPending(d, "3.27.0", 1_764_100_000_000L, Z);
		assertTrue(r.ok(), r.message());
		assertEquals("{\"c\":1}", Files.readString(d.data().resolve("collections.json")));
		assertEquals(lifeAfter, Files.readString(d.lifetime()), "lifetime must not be touched");
		assertTrue(Files.exists(d.data().resolve("sessions/20261128-2.json")), "newer sessions kept");
		assertEquals("{\"fresh\":1}", Files.readString(d.data().resolve("prices.json")), "caches untouched");
		assertNull(BackupCore.pending(d.backups()));
		assertNotNull(BackupCore.lastResult(d.backups()));
		// A pre-restore backup of the broken state was made first.
		assertTrue(BackupCore.list(d.backups()).stream().anyMatch(e -> e.reason() == BackupCore.Reason.RESTORE));
		assertNull(BackupCore.applyPending(d, "3.27.0", 1, Z), "nothing staged any more");

		BackupCore.stageRestore(d.backups(), zip, true, 6);
		assertTrue(BackupCore.applyPending(d, "3.27.0", 1_764_200_000_000L, Z).ok());
		assertTrue(Files.readString(d.lifetime()).contains("\"future\":7"), "lifetime restored byte for byte when ticked");
	}

	@Test
	void damagedOrMissingBackupChangesNothing(@TempDir Path root) throws Exception {
		BackupCore.Dirs d = setup(root);
		Path zip = BackupCore.create(d, "3.27.0", BackupCore.Reason.DAILY, 1_764_000_000_000L, Z);
		BackupCore.stageRestore(d.backups(), zip, true, 5);
		Files.delete(zip);
		Files.writeString(d.data().resolve("collections.json"), "{\"now\":1}");
		BackupCore.Result r = BackupCore.applyPending(d, "3.27.0", 1_764_100_000_000L, Z);
		assertFalse(r.ok());
		assertEquals("{\"now\":1}", Files.readString(d.data().resolve("collections.json")));
		assertNull(BackupCore.pending(d.backups()));
	}

	@Test
	void entryTargetsRejectEscapesAndCaches(@TempDir Path root) {
		BackupCore.Dirs d = new BackupCore.Dirs(root, root.resolve("config"));
		assertNull(BackupCore.target(d, "config/coaltracker/../../evil.txt", true));
		assertNull(BackupCore.target(d, "config/coaltracker/prices.json", true));
		assertNull(BackupCore.target(d, "config/coaltracker/item-repo/x", true));
		assertNull(BackupCore.target(d, "coaltracker-lifetime.json", false));
		assertEquals(d.lifetime(), BackupCore.target(d, "coaltracker-lifetime.json", true));
		assertEquals(d.data().resolve("sessions/a.json"), BackupCore.target(d, "config/coaltracker/sessions/a.json", false));
	}
}
