package dev.tige.coaltracker.settingsfile;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Settings export / import in the game (G32, 3.53.0). JSON work is in {@link SettingsFile}.
 *
 * The file is {@code config/coaltracker/settings-file/skycompanion-settings.json}. Export overwrites it;
 * to import on the other PC, put the copied file in the same folder. Before an import a backup zip of
 * every save is made ("Before import" on the Backups page), so an import can be undone with a restore.
 * An import only changes coaltracker.json and routes.json: sessions, lifetime totals and everything
 * the mod read from the game are never touched.
 */
public final class SettingsShare {
	private SettingsShare() {}

	private static volatile SettingsFile.Read lastRead;
	private static volatile long lastReadModified;
	private static volatile boolean busy;

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("coaltracker").resolve("settings-file");
	}

	public static Path file() {
		return folder().resolve(SettingsFile.FILE_NAME);
	}

	public static boolean busy() {
		return busy;
	}

	/** The file last read for the import preview, or null. */
	public static SettingsFile.Read lastRead() {
		return lastRead;
	}

	/** Writes the file. Call on the client thread; the writing happens on the IO thread. */
	public static void export(Consumer<String> done) {
		String modVersion = FabricLoader.getInstance().getModContainer("coaltracker").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
		if (busy) return;
		busy = true;
		final String text;
		try {
			JsonObject cfg = Mod.cfg.toJsonTree();
			JsonObject routes = com.google.gson.JsonParser.parseString(Mod.ROUTES.toJson()).getAsJsonObject();
			text = SettingsFile.toText(SettingsFile.export(cfg, routes, new SettingsFile.Meta(modVersion, System.currentTimeMillis(), pcName())));
		} catch (Exception e) {
			busy = false;
			Mod.LOG.warn("Settings export failed", e);
			done.accept("Could not export the settings: " + e.getMessage());
			return;
		}
		dev.tige.coaltracker.jobs.Jobs.start(dev.tige.coaltracker.jobs.Jobs.SETTINGS, "Exporting settings");
		IoThread.run(() -> {
			try {
				Files.createDirectories(folder());
				Path tmp = folder().resolve(SettingsFile.FILE_NAME + ".tmp");
				Files.writeString(tmp, text, StandardCharsets.UTF_8);
				Files.move(tmp, file(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
				dev.tige.coaltracker.jobs.Jobs.finish(dev.tige.coaltracker.jobs.Jobs.SETTINGS);
				done.accept("Settings exported to config/coaltracker/settings-file/" + SettingsFile.FILE_NAME + ". Copy it to the same folder on the other PC and import it there.");
			} catch (Exception e) {
				dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.SETTINGS, "Settings export failed");
				Mod.LOG.warn("Settings export failed", e);
				done.accept("Could not write the settings file: " + e.getMessage());
			} finally {
				busy = false;
				readNow();
			}
		});
	}

	/** Re-reads the file for the preview on the IO thread when it changed. */
	public static void refresh() {
		IoThread.run(() -> {
			try {
				long m = Files.exists(file()) ? Files.getLastModifiedTime(file()).toMillis() : -1;
				if (m != lastReadModified || lastRead == null) readNow();
			} catch (Exception ignored) {}
		});
	}

	private static void readNow() {
		try {
			Path f = file();
			if (!Files.exists(f)) {
				lastRead = null;
				lastReadModified = -1;
				return;
			}
			lastReadModified = Files.getLastModifiedTime(f).toMillis();
			lastRead = SettingsFile.read(Files.readString(f, StandardCharsets.UTF_8));
		} catch (Exception e) {
			lastRead = new SettingsFile.Read(null, null, "Could not read the file: " + e.getMessage());
		}
	}

	/**
	 * Imports the picked sections of the file last read: backup zip first (IO thread), then the settings are
	 * put in place on the client thread. Nothing changes when the backup fails.
	 */
	public static void importPicked(Set<SettingsFile.Section> picked, Consumer<String> done) {
		SettingsFile.Read read = lastRead;
		if (busy || read == null || !read.ok() || picked.isEmpty()) return;
		busy = true;
		dev.tige.coaltracker.jobs.Jobs.start(dev.tige.coaltracker.jobs.Jobs.SETTINGS, "Backing up, then importing settings");
		IoThread.run(() -> {
			Path backup;
			try {
				backup = dev.tige.coaltracker.backup.Backups.backupBeforeImport();
			} catch (Exception e) {
				busy = false;
				dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.SETTINGS, "Settings import stopped: backup failed");
				Mod.LOG.warn("Backup before settings import failed; nothing imported", e);
				done.accept("Nothing imported: the backup before import failed (" + e.getMessage() + ").");
				return;
			}
			Minecraft.getInstance().execute(() -> {
				try {
					SettingsFile.Applied a = SettingsFile.apply(Mod.cfg.toJsonTree(), read.file(), picked);
					Config fresh = Config.fromJsonTree(a.config());
					Mod.cfg.copyFrom(fresh);
					Mod.cfg.applyTheme();
					Mod.cfg.save();
					boolean routesOk = a.routes() == null || Mod.ROUTES.replaceAll(a.routes().toString());
					dev.tige.coaltracker.jobs.Jobs.finish(dev.tige.coaltracker.jobs.Jobs.SETTINGS);
					done.accept("Imported " + String.join(", ", a.changed()) + (routesOk ? "" : " (routes could not be read)")
							+ ". Backup made first: " + backup.getFileName() + ".");
				} catch (Exception e) {
					dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.SETTINGS, "Settings import failed");
					Mod.LOG.warn("Settings import failed", e);
					done.accept("Import failed: " + e.getMessage() + ". Your settings are unchanged; the backup " + backup.getFileName() + " is there too.");
				} finally {
					busy = false;
				}
			});
		});
	}

	private static String pcName() {
		String n = System.getenv("COMPUTERNAME");
		if (n == null || n.isBlank()) n = System.getenv("HOSTNAME");
		return n == null ? "" : n;
	}
}
