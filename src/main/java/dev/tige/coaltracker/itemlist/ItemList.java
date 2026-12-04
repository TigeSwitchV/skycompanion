package dev.tige.coaltracker.itemlist;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.jobs.Jobs;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.health.Health;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Keeps a copy of the NotEnoughUpdates item repo (MIT) on disk and in memory (3.21.0, Tige's
 * request of 2026-11-27). The zip is checked at most once a day: one small request asks GitHub for
 * the newest commit, and the zip (about 15 MB) is only downloaded when that changed. Nothing about
 * the player is sent. Works offline from the saved copy.
 */
public final class ItemList {
	private ItemList() {}

	public static final String REPO = "NotEnoughUpdates/NotEnoughUpdates-REPO";
	static final String COMMIT_URL = "https://api.github.com/repos/" + REPO + "/commits/master";
	static final String ZIP_URL = "https://github.com/" + REPO + "/archive/%s.zip";
	public static final long CHECK_EVERY_MS = 24 * 3_600_000L;

	private static final HttpClient HTTP = dev.tige.coaltracker.core.Net.HTTP;
	private static final AtomicBoolean busy = new AtomicBoolean();

	private static volatile ItemRepo repo = ItemRepo.EMPTY;
	private static volatile String status = "Not loaded";
	private static volatile long checkedAt, loadedAt;
	private static Path dir;

	public static ItemRepo repo() { return repo; }
	public static String status() { return status; }
	public static boolean busy() { return busy.get(); }
	public static long checkedAt() { return checkedAt; }

	public static void init(Path dataDir) {
		dir = dataDir.resolve("item-repo");
		String dev = System.getProperty("coaltracker.itemRepoDir", "");
		IoThread.run(() -> {
			if (!dev.isEmpty()) { // development previews: a local copy, never downloaded
				try {
					set(ItemRepo.fromFolder(Path.of(dev), "local"));
				} catch (Exception e) {
					status = "Could not read " + dev;
				}
				checkedAt = System.currentTimeMillis();
				return;
			}
			try {
				Path meta = dir.resolve("repo.json");
				if (Files.exists(meta)) {
					JsonObject m = JsonParser.parseString(Files.readString(meta)).getAsJsonObject();
					checkedAt = m.has("checkedAt") ? m.get("checkedAt").getAsLong() : 0;
				}
				Path zip = dir.resolve("neu-repo.zip");
				if (Files.exists(zip)) {
					Jobs.start(Jobs.ITEM_REPO, "Loading item list");
					try (InputStream in = Files.newInputStream(zip)) {
						set(ItemRepo.fromZip(in, version()));
					}
					Jobs.finish(Jobs.ITEM_REPO);
				}
			} catch (Exception e) {
				Jobs.fail(Jobs.ITEM_REPO, "Saved item list unreadable");
				Mod.LOG.warn("Ignoring unreadable item repo copy", e);
				status = "Saved copy unreadable, will download again";
				checkedAt = 0;
			}
		});
	}

	private static String version() {
		try {
			Path meta = dir.resolve("repo.json");
			if (!Files.exists(meta)) return "";
			JsonObject m = JsonParser.parseString(Files.readString(meta)).getAsJsonObject();
			return m.has("version") ? m.get("version").getAsString() : "";
		} catch (Exception e) {
			return "";
		}
	}

	private static void set(ItemRepo r) {
		repo = r;
		loadedAt = System.currentTimeMillis();
		status = r.size() + " items" + (r.version.length() >= 7 ? " (repo " + r.version.substring(0, 7) + ")" : "");
	}

	/** Checks GitHub in the background when the last check is over a day old (or always when {@code force}). */
	public static void refresh(boolean force) {
		if (dir == null || !System.getProperty("coaltracker.itemRepoDir", "").isEmpty()) return;
		long now = System.currentTimeMillis();
		if (!force && now - checkedAt < CHECK_EVERY_MS && repo.size() > 0) return;
		if (!busy.compareAndSet(false, true)) return;
		checkedAt = now; // no retry storm if GitHub is down
		Thread t = new Thread(() -> {
			Jobs.start(Jobs.ITEM_REPO, "Checking item list");
			try {
				String sha = latestCommit();
				ItemRepo have = repo;
				if (sha != null && sha.equals(have.version) && have.size() > 0) {
					status = have.size() + " items, up to date";
				} else {
					status = "Downloading item list…";
					String ref = sha != null ? sha : "master";
					Files.createDirectories(dir);
					Path tmp = dir.resolve("neu-repo.zip.part");
					HttpRequest req = HttpRequest.newBuilder(URI.create(String.format(ZIP_URL, ref))).timeout(Duration.ofMinutes(3))
							.header("User-Agent", "coaltracker-mod").GET().build();
					Jobs.label(Jobs.ITEM_REPO, "Downloading item list");
					HttpResponse<InputStream> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
					if (resp.statusCode() != 200) {
						resp.body().close();
						throw new IllegalStateException("HTTP " + resp.statusCode() + " from github.com");
					}
					long size = resp.headers().firstValueAsLong("Content-Length").orElse(-1);
					copyWithProgress(resp.body(), tmp, size);
					Jobs.label(Jobs.ITEM_REPO, "Reading item list");
					Jobs.progress(Jobs.ITEM_REPO, 0, 0);
					ItemRepo fresh;
					try (InputStream in = Files.newInputStream(tmp)) {
						fresh = ItemRepo.fromZip(in, sha != null ? sha : "");
					}
					if (fresh.size() < 1000) throw new IllegalStateException("Only " + fresh.size() + " items in the download");
					Files.move(tmp, dir.resolve("neu-repo.zip"), StandardCopyOption.REPLACE_EXISTING);
					set(fresh);
				}
				Health.hit("web.itemrepo");
				Jobs.finish(Jobs.ITEM_REPO);
				saveMeta(repo.version);
			} catch (Exception e) {
				Health.odd("web.itemrepo", "download failed: " + e.getMessage());
				Jobs.fail(Jobs.ITEM_REPO, "Item list download failed");
				status = (repo.size() > 0 ? repo.size() + " items (saved copy). " : "") + "Download failed: "
						+ (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
				Mod.LOG.warn("Item repo download failed", e);
			} finally {
				busy.set(false);
			}
		}, "coaltracker-itemrepo");
		t.setDaemon(true);
		t.start();
	}

	/** Saves the download to {@code to}, reporting bytes to the progress bar ({@code size} -1 when unknown). */
	private static void copyWithProgress(InputStream body, Path to, long size) throws java.io.IOException {
		try (InputStream in = body; var out = Files.newOutputStream(to)) {
			byte[] buf = new byte[64 * 1024];
			long got = 0, shownAt = 0;
			int n;
			while ((n = in.read(buf)) > 0) {
				out.write(buf, 0, n);
				got += n;
				if (got - shownAt >= 256 * 1024) {
					shownAt = got;
					if (size > 0) Jobs.progress(Jobs.ITEM_REPO, got, size);
					else Jobs.label(Jobs.ITEM_REPO, "Downloading item list · " + String.format(java.util.Locale.ROOT, "%.1f MB", got / 1_048_576.0));
				}
			}
		}
	}

	/** The newest commit id of the repo's master branch, or null when GitHub did not say. */
	private static String latestCommit() {
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create(COMMIT_URL)).timeout(Duration.ofSeconds(20))
					.header("User-Agent", "coaltracker-mod").header("Accept", "application/vnd.github.sha").GET().build();
			HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
			String body = resp.body() == null ? "" : resp.body().trim();
			return resp.statusCode() == 200 && body.matches("[0-9a-f]{40}") ? body : null;
		} catch (Exception e) {
			return null;
		}
	}

	private static void saveMeta(String version) {
		long when = checkedAt;
		IoThread.run(() -> {
			try {
				JsonObject m = new JsonObject();
				m.addProperty("version", version);
				m.addProperty("checkedAt", when);
				m.addProperty("source", "github.com/" + REPO + " (MIT)");
				Files.createDirectories(dir);
				dev.tige.coaltracker.core.SafeFiles.write(dir.resolve("repo.json"), m.toString());
			} catch (Exception e) {
				Mod.LOG.warn("Could not save item repo info", e);
			}
		});
	}
}
