package dev.tige.coaltracker.coleweight;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Talks to Coleweight's site (ninjune.dev), which Tige approved on 2026-11-18: the cost table once a
 * day and the player's official Coleweight when asked or at most every {@link #AUTO_SYNC_MS}. Both are
 * plain read-only GET requests on a background thread. Nothing goes to Hypixel and no API key is used.
 * Keeps coleweight-rates.json (cost table) and coleweight.json (last official reading + counted gains).
 */
public final class CwService {
	public static final String RATES_URL = "https://ninjune.dev/api/cwinfo?new=true";
	public static final String PLAYER_URL = "https://ninjune.dev/api/coleweight?username=";
	static final long RATES_EVERY_MS = 24 * 3_600_000L;
	static final long RETRY_MS = 10 * 60_000L;
	public static final long AUTO_SYNC_MS = 6 * 3_600_000L;

	private final HttpClient http = dev.tige.coaltracker.core.Net.HTTP;
	private final AtomicBoolean ratesInFlight = new AtomicBoolean(false), syncInFlight = new AtomicBoolean(false);
	private final java.util.Queue<Runnable> onGameThread = new java.util.concurrent.ConcurrentLinkedQueue<>();
	private final PowderWatch powder = new PowderWatch();
	private volatile long ratesAttemptAt = 0, syncAttemptAt = 0;
	private volatile String lastError = "";
	private Path ratesFile, stateFile;
	private int saveTimer = 0;
	/** The whole coleweight.json; per-profile parts as {@link dev.tige.coaltracker.profile.ProfileSlots} describes (2.21.0). Game thread. */
	private JsonObject stateRoot = new JsonObject();
	private String viewProfile = null, viewLegacy = null;

	public String lastError() {
		return lastError;
	}

	public boolean powderSeen() {
		return powder.seen();
	}

	public void load(Path dataDir) {
		ratesFile = dataDir.resolve("coleweight-rates.json");
		stateFile = dataDir.resolve("coleweight.json");
		try {
			if (Files.exists(ratesFile)) CwLive.rates = CwRates.fromCache(Files.readString(ratesFile));
		} catch (Exception e) {
			Mod.LOG.warn("Ignoring unreadable Coleweight rates file", e);
		}
		try {
			if (Files.exists(stateFile)) {
				stateRoot = JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject();
				loadSlot();
			}
		} catch (Exception e) {
			Mod.LOG.warn("Ignoring unreadable Coleweight state file", e);
		}
	}

	/** Puts the Coleweight of the slot being viewed into {@link CwLive} (never synced = unknown). */
	private void loadSlot() {
		JsonObject o = dev.tige.coaltracker.profile.ProfileSlots.read(stateRoot, viewProfile, viewLegacy);
		CwLive.official = o == null ? CwLive.Official.NONE : officialFromState(o);
		CwLive.gainedSinceSync = o != null && o.has("gainedSinceSync") ? o.get("gainedSinceSync").getAsDouble() : 0;
	}

	/** Writes one profile's reading into {@link #stateRoot}, keeping fields this version does not know. */
	private void storeSlot(String profile, CwLive.Official of, double gained) {
		JsonObject slot = dev.tige.coaltracker.profile.ProfileSlots.write(stateRoot, profile, viewLegacy);
		for (var e : stateJson(of, gained).entrySet()) {
			if (slot == stateRoot || !e.getKey().equals("formatVersion")) slot.add(e.getKey(), e.getValue());
		}
	}

	/**
	 * Follows the current SkyBlock profile (2.21.0, Tige's choice): the reading and counted gains of the
	 * old profile are stored, and the new profile's come out (unknown until it is synced once). Game thread.
	 */
	public void setProfile(String profileId, String legacyId) {
		if (java.util.Objects.equals(profileId, viewProfile) && java.util.Objects.equals(legacyId, viewLegacy)) return;
		String before = viewProfile;
		boolean wasKnown = before != null || CwLive.known();
		viewLegacy = legacyId;
		if (wasKnown) storeSlot(before != null ? before : legacyId, CwLive.official, CwLive.gainedSinceSync);
		viewProfile = profileId;
		loadSlot();
		powder.forget();
		CwLive.sessionPowder.clear();
		syncAttemptAt = 0;
		saveState();
	}

	/** Game tick. {@code online}: the feature may use the network. {@code onSkyblock}: auto-sync may run. */
	public void tick(boolean online, boolean onSkyblock, java.util.function.Supplier<String> playerId) {
		Runnable r;
		while ((r = onGameThread.poll()) != null) r.run();
		long now = System.currentTimeMillis();
		if (online) {
			CwRates rates = CwLive.rates;
			boolean due = rates.isEmpty() || now - rates.fetchedAt() > RATES_EVERY_MS;
			if (due && now - ratesAttemptAt > RETRY_MS) fetchRates(null);
			if (onSkyblock && now - CwLive.official.syncedAt() > AUTO_SYNC_MS && now - syncAttemptAt > RETRY_MS) {
				String id = playerId.get();
				if (id != null) sync(id, null);
			}
		}
		if (++saveTimer >= 20 * 30) {
			saveTimer = 0;
			if (CwLive.dirty) saveState();
		}
	}

	/** Tab list reading (every 2 s): powder gains while {@code counting}. */
	public void onTab(List<String> tab, boolean counting) {
		var read = PowderWatch.read(tab);
		if (!read.isEmpty()) dev.tige.coaltracker.health.Health.hit("tab.powder");
		Map<String, Long> gains = powder.update(read, counting);
		for (Map.Entry<String, Long> e : gains.entrySet()) CwLive.onPowderGain(e.getKey(), e.getValue());
	}

	public void forgetPowder() {
		powder.forget();
	}

	/** Downloads the cost table now. {@code done} is told the result (on the game thread), may be null. */
	public void fetchRates(Consumer<String> done) {
		if (!ratesInFlight.compareAndSet(false, true)) {
			if (done != null) done.accept("Already downloading the Coleweight rates.");
			return;
		}
		ratesAttemptAt = System.currentTimeMillis();
		get(RATES_URL, (body, err) -> {
			String msg;
			try {
				if (err != null) throw new IllegalStateException(err);
				CwRates r = CwRates.parse(body, System.currentTimeMillis());
				CwLive.rates = r;
				saveRates(r);
				dev.tige.coaltracker.health.Health.hit("web.coleweight");
				lastError = "";
				msg = "Coleweight rates updated (" + r.entries().size() + " entries" + (r.unmatched().isEmpty() ? "" : ", " + r.unmatched().size() + " not tracked by the mod") + ").";
			} catch (Exception e) {
				lastError = "rates: " + e.getMessage();
				dev.tige.coaltracker.health.Health.odd("web.coleweight", "rates download failed: " + e.getMessage());
				msg = "Could not download the Coleweight rates: " + e.getMessage();
			} finally {
				ratesInFlight.set(false);
			}
			post(done, msg);
		});
	}

	/** Reads the player's official Coleweight. {@code playerId}: UUID without dashes, or a name. */
	public void sync(String playerId, Consumer<String> done) {
		if (!syncInFlight.compareAndSet(false, true)) {
			if (done != null) done.accept("Already syncing.");
			return;
		}
		syncAttemptAt = System.currentTimeMillis();
		final String forProfile = viewProfile;
		get(PLAYER_URL + URLEncoder.encode(playerId, StandardCharsets.UTF_8), (body, err) -> {
			try {
				if (err != null) throw new IllegalStateException(err);
				CwLive.Official o = parsePlayer(body, System.currentTimeMillis());
				lastError = "";
				onGameThread.add(() -> {
					if (java.util.Objects.equals(forProfile, viewProfile)) CwLive.applySync(o);
					else storeSlot(forProfile, o, 0); // the profile changed while the site answered
					saveState();
					if (done != null) done.accept("Coleweight synced: " + dev.tige.coaltracker.core.TextUtil.fmt(o.coleweight())
							+ (o.rank() > 0 ? " (#" + o.rank() + ")" : "") + ".");
				});
			} catch (Exception e) {
				lastError = "sync: " + e.getMessage();
				post(done, "Could not read your Coleweight: " + e.getMessage());
			} finally {
				syncInFlight.set(false);
			}
		});
	}

	private void post(Consumer<String> done, String msg) {
		if (done == null) return;
		onGameThread.add(() -> done.accept(msg));
	}

	private interface Result {
		void accept(String body, String err);
	}

	private void get(String url, Result result) {
		HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
				.header("User-Agent", "coaltracker-mod").GET().build();
		http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((resp, err) -> {
			if (err != null) result.accept(null, "site not reachable");
			else if (resp.statusCode() != 200) result.accept(null, "site answered " + resp.statusCode());
			else result.accept(resp.body(), null);
		});
	}

	/** The site's answer for one player. Throws with the site's message when it reports an error. */
	static CwLive.Official parsePlayer(String body, long now) {
		JsonObject o = JsonParser.parseString(body).getAsJsonObject();
		if (o.has("code") || (o.has("error") && !o.has("coleweight"))) {
			String err = o.has("error") ? o.get("error").getAsString() : "error";
			throw new IllegalStateException(err + (o.has("code") ? " (code " + o.get("code").getAsString() + ")" : ""));
		}
		if (!o.has("coleweight")) throw new IllegalStateException("no Coleweight in the answer");
		return new CwLive.Official(now, num(o.get("coleweight")), (long) num(o.get("rank")), num(o.get("percentile")),
				part(o, "experience"), part(o, "powder"), part(o, "collection"), part(o, "miscellaneous"));
	}

	private static double part(JsonObject o, String key) {
		if (!o.has(key)) return 0;
		JsonElement e = o.get(key);
		if (e.isJsonObject()) return num(e.getAsJsonObject().get("total"));
		return num(e);
	}

	private static double num(JsonElement e) {
		if (e == null || e.isJsonNull() || !e.isJsonPrimitive()) return 0;
		try {
			return Double.parseDouble(e.getAsString().replace(",", ""));
		} catch (Exception ex) {
			return 0;
		}
	}

	static CwLive.Official officialFromState(JsonObject o) {
		if (!o.has("syncedAt")) return CwLive.Official.NONE;
		return new CwLive.Official(o.get("syncedAt").getAsLong(), num(o.get("coleweight")), (long) num(o.get("rank")),
				num(o.get("percentile")), num(o.get("experience")), num(o.get("powder")), num(o.get("collection")), num(o.get("miscellaneous")));
	}

	static JsonObject stateJson(CwLive.Official of, double gained) {
		JsonObject o = new JsonObject();
		o.addProperty("formatVersion", 1);
		o.addProperty("syncedAt", of.syncedAt());
		o.addProperty("coleweight", of.coleweight());
		o.addProperty("rank", of.rank());
		o.addProperty("percentile", of.percentile());
		o.addProperty("experience", of.experience());
		o.addProperty("powder", of.powder());
		o.addProperty("collection", of.collection());
		o.addProperty("miscellaneous", of.miscellaneous());
		o.addProperty("gainedSinceSync", gained);
		return o;
	}

	/** Queues a save of coleweight.json. Game thread. */
	public void saveState() {
		CwLive.dirty = false;
		Path file = stateFile;
		if (file == null) return;
		storeSlot(viewProfile, CwLive.official, CwLive.gainedSinceSync);
		String json = stateRoot.toString();
		write(file, json);
	}

	private void saveRates(CwRates r) {
		if (ratesFile != null) write(ratesFile, r.toJson().toString());
	}

	private static void write(Path file, String json) {
		IoThread.run(() -> {
			try {
				Files.createDirectories(file.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save " + file.getFileName(), e);
			}
		});
	}
}
