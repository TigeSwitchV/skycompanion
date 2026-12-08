package dev.tige.skycompanion.loader;

import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Runs before the game starts (Fabric preLaunch): checks GitHub for a newer SkyCompanion build,
 * downloads and checks it, then loads the newest good build into this same launch. Never throws:
 * any problem is logged, shown as a toast, and the game starts with the last good build.
 * Network work here is on the launch thread on purpose (CLAUDE.md rule 4 exception, Tige 2026-12-05):
 * the game window does not exist yet and the wait is capped by updater.json maxWaitSeconds.
 */
public final class LoaderPreLaunch implements PreLaunchEntrypoint {
	static final Logger LOG = LoggerFactory.getLogger("SkyCompanion Loader");
	static final String MOD_ID = "coaltracker";
	private static final Object LOCK = new Object();
	private static boolean launchMovedOn;
	/** The updater folder and the build this start loaded, for the title screen mark (crash guard). */
	static volatile Path stateDir;
	static volatile String startedVersion = "";
	private static final java.util.concurrent.atomic.AtomicBoolean MARKED = new java.util.concurrent.atomic.AtomicBoolean();

	@Override
	public void onPreLaunch() {
		try {
			run();
		} catch (Throwable t) {
			LOG.error("Loader error", t);
			Messages.add("SkyCompanion Loader", "Error: " + t.getClass().getSimpleName() + ". See the log.");
		}
	}

	private void run() throws IOException {
		FabricLoader fl = FabricLoader.getInstance();
		Path game = fl.getGameDir();
		String testDir = System.getProperty("skycompanion.loader.testDir", "");
		Path dir = testDir.isEmpty() ? game.resolve("config").resolve("coaltracker").resolve("updater") : Path.of(testDir);
		Path modsDir = game.resolve("mods");
		Files.createDirectories(dir);

		boolean firstRun = !Files.exists(dir.resolve(UpdaterFiles.SETTINGS));
		JsonObject settings = UpdaterFiles.settings(dir);
		if (firstRun) UpdaterFiles.write(dir.resolve(UpdaterFiles.SETTINGS), settings);
		JsonObject state = UpdaterFiles.state(dir);
		Cache cache = new Cache(dir, state);
		String mc = fl.getModContainer("minecraft").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("26.2");
		String fabricVersion = FabricLoaderImpl.VERSION;

		// A copy in the mods folder (the old way of installing, or the fallback) is already loaded by Fabric.
		Optional<ModContainer> existing = fl.getModContainer(MOD_ID);
		if (existing.isEmpty()) guard(game, dir, settings, state, cache);

		installPending(dir, cache);

		Path existingJar = existing.map(LoaderPreLaunch::originJar).orElse(null);
		String existingVersion = existing.map(c -> Versions.clean(c.getMetadata().getVersion().getFriendlyString())).orElse("");
		if (cache.current() == null && existingJar != null && Files2.isOldModJar(existingJar.getFileName().toString())) {
			cache.seed(existingJar, existingVersion, Versions.jarName(existingVersion, mc));
			LOG.info("Copied the installed SkyCompanion {} into the loader's cache", existingVersion);
		}

		String result = check(settings, state, cache, mc);
		state.addProperty("lastCheck", System.currentTimeMillis());
		state.addProperty("lastResult", result);
		LOG.info("Update check: {}", result);

		Path jar = cache.current();
		if (jar == null && cache.swap()) jar = cache.current();
		boolean broken = fabricVersion.equals(UpdaterFiles.str(state, "injectBrokenFor"));

		if (existing.isPresent()) {
			CrashGuard.notGuarded(state);
			state.addProperty("loadedFrom", "mods");
			state.addProperty("loaded", existingVersion);
			if (jar != null && existingJar != null && existingJar.startsWith(modsDir)) {
				String want = cache.currentVersion();
				if (broken) {
					if (!want.equals(existingVersion)) {
						deleteOldJars(modsDir);
						ExitSwap.copyOnExit(jar, modsDir.resolve(jar.getFileName()));
						Messages.add("SkyCompanion " + want + " is ready", "It installs when you close the game. Restart to use it.");
					}
				} else {
					deleteOldJars(modsDir);
					Messages.add("SkyCompanion Loader installed", "Old SkyCompanion jars in mods are removed when you close the game.");
				}
			}
			saveState(dir, state);
			return;
		}
		if (jar == null) {
			CrashGuard.notGuarded(state);
			state.addProperty("loadedFrom", "none");
			saveState(dir, state);
			Messages.add("SkyCompanion not loaded", "No build downloaded yet: " + result);
			return;
		}
		if (broken) {
			Files.copy(jar, modsDir.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			CrashGuard.notGuarded(state);
			state.addProperty("loadedFrom", "none");
			saveState(dir, state);
			Messages.add("SkyCompanion needs a restart", "This Fabric Loader can't load it directly. Restart once.");
			return;
		}
		try {
			Inject.add(jar);
			state.addProperty("loadedFrom", "loader");
			state.addProperty("loaded", cache.currentVersion());
			CrashGuard.starting(state, cache.currentVersion(), System.currentTimeMillis());
			stateDir = dir;
			startedVersion = cache.currentVersion();
			LOG.info("Loaded SkyCompanion {} from {}", cache.currentVersion(), jar.getFileName());
			if (!cache.currentVersion().equals(UpdaterFiles.str(state, "lastShown"))) {
				if (!UpdaterFiles.str(state, "lastShown").isEmpty()) Messages.add("SkyCompanion updated", "Now on " + cache.currentVersion() + ".");
				state.addProperty("lastShown", cache.currentVersion());
			}
		} catch (Throwable t) {
			LOG.error("Could not load SkyCompanion directly; falling back to the mods folder", t);
			state.addProperty("injectBrokenFor", fabricVersion);
			CrashGuard.notGuarded(state);
			state.addProperty("loadedFrom", "none");
			Files.copy(jar, modsDir.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			Messages.add("SkyCompanion needs a restart", "This Fabric Loader can't load it directly. Restart once.");
		}
		saveState(dir, state);
	}

	/**
	 * Crash guard (RT3): if the last start of the current build never reached the title screen, count it,
	 * and go back to the previous build when the rule in updater.json says so. Never throws.
	 */
	private static void guard(Path game, Path dir, JsonObject settings, JsonObject state, Cache cache) {
		try {
			String cur = cache.currentVersion();
			boolean crash = CrashGuard.crashSince(game, UpdaterFiles.longValue(state, "launchStartedAt", 0));
			CrashGuard.Verdict v = CrashGuard.judge(settings, state, cur, crash);
			if (v == CrashGuard.Verdict.FAILED_WAIT) {
				LOG.warn("SkyCompanion {} did not reach the title screen last time ({} failed start(s)); trying it again", cur, UpdaterFiles.integer(state, "launchFailures", 0));
				return;
			}
			if (v != CrashGuard.Verdict.ROLL_BACK) return;
			if (!cache.swap()) {
				LOG.warn("SkyCompanion {} did not start last time, and there is no previous build to go back to", cur);
				Messages.add("SkyCompanion " + cur + " may be broken", "It didn't reach the title screen last time and there is no older build to use.");
				state.addProperty("launchFailures", 0);
				return;
			}
			CrashGuard.rolledBack(state, cur, System.currentTimeMillis());
			if (cur.equals(Versions.clean(UpdaterFiles.str(settings, "pin")))) {
				settings.addProperty("pin", "");
				UpdaterFiles.write(dir.resolve(UpdaterFiles.SETTINGS), settings);
			}
			LOG.warn("SkyCompanion {} did not start last time; using {} and skipping {} until a newer build", cur, cache.currentVersion(), cur);
			Messages.add("SkyCompanion " + cur + " didn't start", "Using " + cache.currentVersion() + ". " + cur + " is skipped until a newer build.");
		} catch (Throwable t) {
			LOG.warn("Crash guard failed; starting normally", t);
		}
	}

	static boolean reachedMarked() {
		return MARKED.get() || stateDir == null;
	}

	/** Title screen reached (called by {@link LoaderClient}): this start of the build was good. Off the client thread. */
	static void markReached() {
		Path dir = stateDir;
		String v = startedVersion;
		if (dir == null || v.isEmpty() || !MARKED.compareAndSet(false, true)) return;
		Thread t = new Thread(() -> {
			try {
				JsonObject st = UpdaterFiles.state(dir);
				if (!v.equals(UpdaterFiles.str(st, "launchVersion"))) return;
				st.addProperty("launchReached", true);
				st.addProperty("launchFailures", 0);
				UpdaterFiles.write(dir.resolve(UpdaterFiles.STATE), st);
			} catch (Throwable e) {
				LOG.warn("Could not mark this start as good", e);
			}
		}, "SkyCompanion crash guard");
		t.setDaemon(false);
		t.start();
	}

	/** Settings say what to do; returns a one-line result for the log, state.json and /skycompanion update. */
	private String check(JsonObject settings, JsonObject state, Cache cache, String mc) {
		String pin = Versions.clean(UpdaterFiles.str(settings, "pin"));
		if (!UpdaterFiles.bool(settings, "enabled", true)) return "Updates are off.";
		if (!pin.isEmpty() && pin.equals(cache.currentVersion()) && cache.current() != null) return "Pinned to " + pin + ".";
		if (!pin.isEmpty() && pin.equals(cache.previousVersion()) && cache.swap()) return "Went back to " + pin + ".";
		// The repo is public since 2026-12-05, so no token is needed; one only raises GitHub's limit of 60 checks an hour.
		String token = UpdaterFiles.str(settings, "token").trim();
		String repo = UpdaterFiles.str(settings, "repo");
		int wait = Math.max(1, Math.min(60, UpdaterFiles.integer(settings, "maxWaitSeconds", 5)));
		String bad = UpdaterFiles.str(state, "badVersion");
		String[] out = new String[1];
		java.util.concurrent.CountDownLatch jarDone = new java.util.concurrent.CountDownLatch(1);
		Thread t = new Thread(() -> {
			GitHub gh = new GitHub(repo, token);
			String[] json = new String[1];
			try {
				out[0] = update(gh, pin, bad, cache, mc, json);
			} finally {
				jarDone.countDown();
			}
			// The art pack (PF1) comes after the jar and does not hold up the launch: if it is still
			// downloading when the game moves on, the menus show their plain colour until it lands.
			if (json[0] != null) art(gh, json[0], cacheDir(cache));
		}, "SkyCompanion update check");
		t.setDaemon(true);
		t.start();
		try {
			jarDone.await(wait, java.util.concurrent.TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		synchronized (LOCK) {
			launchMovedOn = true;
			if (out[0] != null) return out[0];
		}
		return "GitHub took over " + wait + " s; using " + (cache.currentVersion().isEmpty() ? "nothing" : cache.currentVersion()) + " this time.";
	}

	/** Runs on the check thread. Downloads to a .part file, checks size and SHA-256, then installs it. */
	private static String update(GitHub gh, String pin, String bad, Cache cache, String mc, String[] jsonOut) {
		try {
			String json = gh.release(pin);
			jsonOut[0] = json;
			Releases.Build b = Releases.pick(json, mc);
			if (b == null) return "The release has no checked jar for Minecraft " + mc + ".";
			if (b.version().equals(cache.currentVersion()) && cache.current() != null) return "Up to date (" + b.version() + ").";
			if (CrashGuard.skip(bad, b.version(), pin)) return "Skipped " + b.version() + " (it didn't start); using " + cache.currentVersion() + ".";
			Path dir = cacheDir(cache);
			Path part = dir.resolve(b.assetName() + ".part");
			gh.download(b, part);
			String sha = Files2.sha256(part);
			if (!sha.equalsIgnoreCase(b.sha256()) || (b.size() >= 0 && Files.size(part) != b.size())) {
				Files.deleteIfExists(part);
				return "The download of " + b.version() + " did not match GitHub's checksum; kept " + cache.currentVersion() + ".";
			}
			synchronized (LOCK) {
				if (launchMovedOn) {
					JsonObject p = new JsonObject();
					p.addProperty("version", b.version());
					p.addProperty("file", b.assetName());
					p.addProperty("sha256", sha);
					UpdaterFiles.write(dir.resolve("pending.json"), p);
					return "Downloaded " + b.version() + " late; it loads next launch.";
				}
				String from = cache.currentVersion();
				cache.install(part, b.version(), b.assetName(), sha);
				return from.isEmpty() ? "Installed " + b.version() + "." : "Updated " + from + " -> " + b.version() + ".";
			}
		} catch (Exception e) {
			return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
		}
	}

	/**
	 * Keeps the art pack (menu pictures) in step with the release: downloads it only when GitHub's
	 * SHA-256 differs from the unpacked copy, checks it, then unpacks it. Runs on the check thread,
	 * never throws; a failure keeps the old pack (or none: the menus then show a plain colour).
	 */
	private static void art(GitHub gh, String releaseJson, Path dir) {
		try {
			Releases.Build a = Art.pick(releaseJson);
			if (a == null) return; // an older release with the art still inside its jar
			if (Art.upToDate(dir, a.sha256())) {
				Art.prune(dir);
				return;
			}
			Path artDir = dir.resolve(Art.DIR);
			Files.createDirectories(artDir);
			Path part = artDir.resolve(Art.ASSET + ".part");
			gh.download(a, part);
			if (!Files2.matches(part, a.sha256()) || (a.size() >= 0 && Files.size(part) != a.size())) {
				Files.deleteIfExists(part);
				LOG.warn("The art pack download did not match GitHub's checksum; kept the old one");
				return;
			}
			Art.install(dir, part, a.sha256());
			LOG.info("Art pack updated ({} KB)", Math.max(1, a.size() / 1024));
		} catch (Exception e) {
			LOG.warn("Could not update the art pack: {}", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
		}
	}

	/** A download that finished after the last launch moved on is installed now, if it still checks out. */
	private static void installPending(Path dir, Cache cache) {
		Path pj = dir.resolve("pending.json");
		if (!Files.exists(pj)) return;
		JsonObject p = UpdaterFiles.read(pj);
		String file = UpdaterFiles.str(p, "file");
		Path part = dir.resolve(file + ".part");
		try {
			if (!file.contains("/") && !file.contains("\\") && Files2.matches(part, UpdaterFiles.str(p, "sha256")))
				cache.install(part, UpdaterFiles.str(p, "version"), file, UpdaterFiles.str(p, "sha256"));
			Files.deleteIfExists(pj);
		} catch (IOException e) {
			LOG.warn("Could not install the pending download", e);
		}
	}

	private static Path cacheDir(Cache cache) {
		String testDir = System.getProperty("skycompanion.loader.testDir", "");
		return testDir.isEmpty() ? FabricLoader.getInstance().getGameDir().resolve("config").resolve("coaltracker").resolve("updater") : Path.of(testDir);
	}

	private static Path originJar(ModContainer c) {
		ModOrigin o = c.getOrigin();
		if (o.getKind() != ModOrigin.Kind.PATH || o.getPaths().isEmpty()) return null;
		Path p = o.getPaths().get(0);
		return Files.isRegularFile(p) ? p : null;
	}

	private static void deleteOldJars(Path modsDir) {
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(modsDir)) {
			for (Path p : ds) if (Files2.isOldModJar(p.getFileName().toString())) ExitSwap.deleteOnExit(p);
		} catch (IOException ignored) {
		}
	}

	private static void saveState(Path dir, JsonObject state) {
		try {
			UpdaterFiles.write(dir.resolve(UpdaterFiles.STATE), state);
		} catch (IOException e) {
			LOG.warn("Could not save state.json", e);
		}
	}
}
