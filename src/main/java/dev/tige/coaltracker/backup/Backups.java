package dev.tige.coaltracker.backup;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Runs save backups in the game (3.27.0, idea G26). File work is in {@link BackupCore}.
 *
 * At startup, before any save is loaded: apply a staged restore (with a pre-restore backup), then make
 * a pre-update backup when the mod version changed, or a daily backup when none exists for today.
 * These run on the startup thread on purpose, so the zip holds the files exactly as the last run left
 * them before this run changes anything. They take well under a second (a ~220 KB zip).
 * Everything later ("Back up now", staging a restore, the list) runs on the IO thread.
 */
public final class Backups {
	private Backups() {}

	private static BackupCore.Dirs dirs;
	private static String version = "?";
	private static volatile List<BackupCore.Entry> entries = List.of();
	private static volatile BackupCore.Lifetime current;
	private static volatile BackupCore.Pending pending;
	private static volatile BackupCore.Result result;
	private static volatile long refreshedAt;
	private static volatile boolean busy;
	private static volatile SaveDoctor.State doctor;
	private static volatile boolean doctorNotice;

	/** Called first thing in client init. */
	public static void startup(Path gameDir, Path configDir, String modVersion) {
		dirs = new BackupCore.Dirs(gameDir, configDir);
		version = modVersion == null ? "?" : modVersion;
		ZoneId zone = ZoneId.systemDefault();
		long t0 = System.currentTimeMillis();
		try {
			BackupCore.Result r = BackupCore.applyPending(dirs, version, t0, zone);
			if (r != null) {
				if (r.ok()) Mod.LOG.info("Backup restore: {}", r.message());
				else Mod.LOG.warn("Backup restore: {}", r.message());
				// A save doctor restore closes its findings.
				if (r.ok() && r.only() != null) SaveDoctor.resolve(dirs.backups(), r.only());
			}
		} catch (Exception e) {
			Mod.LOG.warn("Backup restore failed; the game continues without it", e);
		}
		// DS1: check every save before anything loads, and move broken ones aside instead of letting their
		// owners write an empty file over them. Startup thread on purpose, like the restore above.
		try {
			SaveDoctor.State s = SaveDoctor.run(dirs, System.currentTimeMillis(), zone);
			doctor = s;
			if (s.newThisStart() > 0) {
				doctorNotice = true;
				for (SaveDoctor.Finding f : s.findings()) {
					if (f.at() == s.checkedAt()) Mod.LOG.warn("Save doctor: {} was {}; moved it to {}/{}", f.file(), f.problem(), BackupCore.DIR_NAME, f.movedTo());
				}
			}
			Mod.LOG.info("Save doctor checked {} files in {} ms, {} broken", s.checked(), s.tookMs(), s.newThisStart());
		} catch (Exception e) {
			Mod.LOG.warn("Save doctor failed; the game continues without it", e);
		}
		// Audit A9 (3.62.0): the zip is made on the IO thread, not during game start. It is queued before
		// any save, so it still holds the files exactly as they were when the game started.
		IoThread.run(() -> {
			try {
				Path dir = dirs.backups();
				String last = BackupCore.lastVersion(dir);
				BackupCore.Reason why = BackupCore.startupReason(last, version, BackupCore.list(dir), LocalDate.now(zone), zone);
				if (why != null) {
					long t1 = System.currentTimeMillis();
					Path made = BackupCore.create(dirs, version, why, t1, zone);
					Mod.LOG.info("Saved {} backup {} in {} ms", why.id, made.getFileName(), System.currentTimeMillis() - t1);
					BackupCore.prune(dir);
				}
				if (!version.equals(last)) BackupCore.writeLastVersion(dir, version);
			} catch (Exception e) {
				Mod.LOG.warn("Startup backup failed; the game continues without it", e);
			}
		});
		refresh();
	}

	/** What the save doctor found at this start (null before it ran). Open findings include earlier starts'. */
	public static SaveDoctor.State doctor() {
		return doctor;
	}

	/** The toast text for files found broken at this start, once; null when there is nothing to say. */
	public static String takeDoctorNotice() {
		if (!doctorNotice) return null;
		doctorNotice = false;
		SaveDoctor.State s = doctor;
		if (s == null || s.newThisStart() == 0) return null;
		return s.newThisStart() == 1 ? "A save file was broken and moved aside. See Backups." : s.newThisStart() + " save files were broken and moved aside. See Backups.";
	}

	/** Restores one broken file from its pinned backup on the next game start. */
	public static void restoreFinding(SaveDoctor.Finding f, java.util.function.Consumer<String> done) {
		if (dirs == null || f.goodBackup() == null) return;
		IoThread.run(() -> {
			try {
				BackupCore.stageFileRestore(dirs.backups(), dirs.backups().resolve(f.goodBackup()), List.of(f.file()), System.currentTimeMillis());
				done.accept("Restore set. Close the game and start it again to apply it.");
			} catch (Exception e) {
				done.accept("Could not set the restore: " + e.getMessage());
			} finally {
				reload();
			}
		});
	}

	/** Forgets a finding: the broken copy stays in the broken folder, its backup is no longer pinned. */
	public static void dismissFinding(SaveDoctor.Finding f, java.util.function.Consumer<String> done) {
		if (dirs == null) return;
		IoThread.run(() -> {
			try {
				SaveDoctor.resolve(dirs.backups(), List.of(f.file()));
				doctor = SaveDoctor.read(dirs.backups());
				done.accept("Dismissed. The broken copy is still in the broken folder.");
			} catch (Exception e) {
				done.accept("Could not dismiss it: " + e.getMessage());
			}
		});
	}

	public static Path folder() {
		return dirs == null ? null : dirs.backups();
	}

	public static List<BackupCore.Entry> entries() {
		if (System.currentTimeMillis() - refreshedAt > 15_000) refresh();
		return entries;
	}

	public static BackupCore.Lifetime currentLifetime() {
		return current;
	}

	public static BackupCore.Pending pending() {
		return pending;
	}

	public static BackupCore.Result result() {
		return result;
	}

	public static boolean busy() {
		return busy;
	}

	/** Re-reads the folder on the IO thread. */
	public static void refresh() {
		if (dirs == null) return;
		refreshedAt = System.currentTimeMillis();
		IoThread.run(Backups::reload);
	}

	private static void reload() {
		Path dir = dirs.backups();
		entries = BackupCore.list(dir);
		current = BackupCore.Lifetime.readFile(dirs.lifetime());
		pending = BackupCore.pending(dir);
		result = BackupCore.lastResult(dir);
		refreshedAt = System.currentTimeMillis();
	}

	/** "Back up now". Runs after any save already queued on the IO thread, so it holds the newest files. */
	public static void backupNow(java.util.function.Consumer<String> done) {
		if (dirs == null) return;
		busy = true;
		dev.tige.coaltracker.jobs.Jobs.start(dev.tige.coaltracker.jobs.Jobs.BACKUP, "Saving backup");
		IoThread.run(() -> {
			try {
				Path p = BackupCore.create(dirs, version, BackupCore.Reason.MANUAL, System.currentTimeMillis(), ZoneId.systemDefault());
				BackupCore.prune(dirs.backups());
				dev.tige.coaltracker.jobs.Jobs.finish(dev.tige.coaltracker.jobs.Jobs.BACKUP);
				done.accept("Backup saved: " + p.getFileName());
			} catch (Exception e) {
				dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.BACKUP, "Backup failed");
				Mod.LOG.warn("Manual backup failed", e);
				done.accept("Backup failed: " + e.getMessage());
			} finally {
				busy = false;
				reload();
			}
		});
	}

	/**
	 * Zip of the saves as they are now, before a settings import (G32). Call on the IO thread, so it holds
	 * every save already queued. Returns the zip, or throws when it could not be made.
	 */
	public static Path backupBeforeImport() throws java.io.IOException {
		if (dirs == null) throw new java.io.IOException("backups are not set up");
		Path p = BackupCore.create(dirs, version, BackupCore.Reason.IMPORT, System.currentTimeMillis(), ZoneId.systemDefault());
		BackupCore.prune(dirs.backups());
		reload();
		return p;
	}

	public static void stageRestore(BackupCore.Entry e, boolean lifetime, java.util.function.Consumer<String> done) {
		if (dirs == null) return;
		IoThread.run(() -> {
			try {
				BackupCore.stageRestore(dirs.backups(), e.file(), lifetime, System.currentTimeMillis());
				done.accept("Restore set for the next game start. Close the game and start it again to apply it.");
			} catch (Exception ex) {
				done.accept("Could not set the restore: " + ex.getMessage());
			}
			reload();
		});
	}

	public static void cancelRestore(java.util.function.Consumer<String> done) {
		if (dirs == null) return;
		IoThread.run(() -> {
			try {
				BackupCore.cancelRestore(dirs.backups());
				done.accept("Restore cancelled. Nothing will change.");
			} catch (Exception ex) {
				done.accept("Could not cancel: " + ex.getMessage());
			}
			reload();
		});
	}

	public static void dismissResult() {
		if (dirs == null) return;
		result = null;
		IoThread.run(() -> BackupCore.clearResult(dirs.backups()));
	}
}
