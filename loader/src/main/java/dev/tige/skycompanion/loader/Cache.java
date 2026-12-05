package dev.tige.skycompanion.loader;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * The downloaded builds in config/coaltracker/updater/: the current one and the one before it (for
 * rollback), each checked against the SHA-256 recorded in state.json before it is ever loaded.
 * Works on files only, no game classes, so it is tested.
 */
public final class Cache {
	private final Path dir;
	private final JsonObject state;

	public Cache(Path dir, JsonObject state) {
		this.dir = dir;
		this.state = state;
	}

	public JsonObject state() {
		return state;
	}

	public String currentVersion() {
		return UpdaterFiles.str(state, "current");
	}

	public String previousVersion() {
		return UpdaterFiles.str(state, "previous");
	}

	/** The current build's jar if it is there and unchanged, else null. */
	public Path current() {
		return checked("currentFile", "currentSha256");
	}

	public Path previous() {
		return checked("previousFile", "previousSha256");
	}

	private Path checked(String fileKey, String shaKey) {
		String name = UpdaterFiles.str(state, fileKey);
		if (name.isEmpty() || name.contains("/") || name.contains("\\")) return null;
		Path p = dir.resolve(name);
		return Files2.matches(p, UpdaterFiles.str(state, shaKey)) ? p : null;
	}

	/** Moves a checked download in as the current build; the old current becomes the previous one. */
	public void install(Path verified, String version, String jarName, String sha256) throws IOException {
		Path target = dir.resolve(jarName);
		Files.move(verified, target, StandardCopyOption.REPLACE_EXISTING);
		if (!jarName.equals(UpdaterFiles.str(state, "currentFile"))) {
			state.addProperty("previous", UpdaterFiles.str(state, "current"));
			state.addProperty("previousFile", UpdaterFiles.str(state, "currentFile"));
			state.addProperty("previousSha256", UpdaterFiles.str(state, "currentSha256"));
		}
		state.addProperty("current", version);
		state.addProperty("currentFile", jarName);
		state.addProperty("currentSha256", sha256);
		prune();
	}

	/** Makes the previous build current again (rollback without the network). False when there is none. */
	public boolean swap() {
		if (previous() == null) return false;
		for (String k : new String[]{"", "File", "Sha256"}) {
			String cur = UpdaterFiles.str(state, "current" + k);
			state.addProperty("current" + k, UpdaterFiles.str(state, "previous" + k));
			state.addProperty("previous" + k, cur);
		}
		return true;
	}

	/** Copies a jar the player installed by hand into the cache as the current build. */
	public void seed(Path jar, String version, String jarName) throws IOException {
		Files.createDirectories(dir);
		Path tmp = dir.resolve(jarName + ".part");
		Files.copy(jar, tmp, StandardCopyOption.REPLACE_EXISTING);
		install(tmp, version, jarName, Files2.sha256(tmp));
	}

	/** Deletes any other build jar and leftover partial download in the folder. */
	public void prune() {
		String cur = UpdaterFiles.str(state, "currentFile"), prev = UpdaterFiles.str(state, "previousFile");
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
			for (Path p : ds) {
				String n = p.getFileName().toString();
				boolean build = n.startsWith("skycompanion-") && (n.endsWith(".jar") || n.endsWith(".part"));
				if (build && !n.equals(cur) && !n.equals(prev)) {
					try {
						Files.deleteIfExists(p);
					} catch (IOException ignored) {
						// Still open somewhere; next launch tries again.
					}
				}
			}
		} catch (IOException ignored) {
			// Folder missing: nothing to prune.
		}
	}
}
