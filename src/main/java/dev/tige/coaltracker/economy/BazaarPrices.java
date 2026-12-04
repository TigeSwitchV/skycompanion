package dev.tige.coaltracker.economy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.ItemForm;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bazaar prices for the tracked items, from Hypixel's public Bazaar endpoint (no API key).
 * Fetched off the game thread at a configurable interval, never more often than every 10 s,
 * and kept in a small file so prices are available as soon as the game starts.
 */
public final class BazaarPrices {
	private static final String URL = "https://api.hypixel.net/v2/skyblock/bazaar";
	public static final int MIN_REFRESH_SECONDS = 10;
	private static final long RETRY_AFTER_FAILURE_MS = 10_000;

	/**
	 * @param sell coins received per item when selling instantly
	 * @param buy  coins instant buyers pay per item (roughly what a sell offer earns)
	 */
	public record Quote(double sell, double buy) {}

	/**
	 * Items traded on the Bazaar in the last 7 days (3.31.0, craft profit volume filter), from the same response.
	 * @param sellWeek items instasold (filled buy orders)
	 * @param buyWeek  items instabought (filled sell offers)
	 */
	public record Volume(long sellWeek, long buyWeek) {}

	private final HttpClient http = dev.tige.coaltracker.core.Net.HTTP;
	private final AtomicBoolean inFlight = new AtomicBoolean(false);
	private volatile long lastAttemptAt = 0;
	private volatile boolean lastAttemptOk = false;
	private volatile Map<String, Quote> quotes = Map.of();
	private volatile Map<String, Volume> volumes = Map.of();
	/** When the prices in {@link #quotes} were fetched (wall clock), or 0 if there are none. */
	private volatile long fetchedAt = 0;
	private Path cacheFile = null;

	/** The item ids worth keeping from the response: every form of every tracked material. */
	static Set<String> trackedIds() {
		Set<String> ids = new HashSet<>();
		for (Material m : MaterialRegistry.ALL) for (ItemForm f : m.priceForms) ids.add(f.id());
		return ids;
	}

	public Quote quote(String itemId) {
		return quotes.get(itemId);
	}

	/** Weekly volume, or null when unknown (not on the Bazaar, or an old cache). */
	public Volume volume(String itemId) {
		return volumes.get(itemId);
	}

	public void setVolumes(Map<String, Volume> v) {
		volumes = Map.copyOf(v);
	}

	public long fetchedAt() {
		return fetchedAt;
	}

	/** Replaces the prices. Used by the fetch, the cache and tests. */
	public void set(Map<String, Quote> newQuotes, long when) {
		quotes = Map.copyOf(newQuotes);
		fetchedAt = when;
	}

	/** Called on the game tick; starts a fetch when one is due. Never blocks. */
	public void tick(int refreshSeconds) {
		long now = System.currentTimeMillis();
		long wait = lastAttemptOk ? Math.max(MIN_REFRESH_SECONDS, refreshSeconds) * 1000L : RETRY_AFTER_FAILURE_MS;
		if (now - lastAttemptAt < wait || !inFlight.compareAndSet(false, true)) return;
		lastAttemptAt = now;
		dev.tige.coaltracker.jobs.Jobs.startQuiet(dev.tige.coaltracker.jobs.Jobs.BAZAAR, "Updating Bazaar prices");
		HttpRequest req = HttpRequest.newBuilder(URI.create(URL))
				.timeout(Duration.ofSeconds(15))
				.header("User-Agent", "coaltracker-mod")
				.GET().build();
		http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((resp, err) -> {
			try {
				if (err != null || resp.statusCode() != 200) {
					lastAttemptOk = false;
					dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.BAZAAR, "Bazaar prices could not be updated");
					dev.tige.coaltracker.health.Health.odd("web.bazaar", "fetch failed: " + (err != null ? err : "HTTP " + resp.statusCode()));
					return;
				}
				// Every product is kept (2.19.0) so the upgrade calculator can price Bazaar items such as gemstones.
				// Audit P6 (3.62.0): one JSON tree for quotes and volumes, not two.
				JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
				Map<String, Quote> parsed = parse(root, null);
				setVolumes(parseVolumes(root));
				set(parsed, System.currentTimeMillis());
				lastAttemptOk = true;
				dev.tige.coaltracker.jobs.Jobs.finish(dev.tige.coaltracker.jobs.Jobs.BAZAAR);
				dev.tige.coaltracker.health.Health.hit("web.bazaar");
				// The cache only matters at the next start, so it is written at most every 5 minutes (audit P6).
				if (System.currentTimeMillis() - cacheSavedAt >= CACHE_EVERY_MS) saveCache();
			} catch (Exception e) {
				lastAttemptOk = false;
				dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.BAZAAR, "Bazaar prices could not be read");
				Mod.LOG.warn("Bazaar price parse failed", e);
				dev.tige.coaltracker.health.Health.error("web.bazaar", e, "Bazaar response");
			} finally {
				inFlight.set(false);
			}
		});
	}

	/** Reads the wanted products (null = all) out of a Bazaar response body. */
	static Map<String, Quote> parse(String body, Set<String> wanted) {
		return parse(JsonParser.parseString(body).getAsJsonObject(), wanted);
	}

	static Map<String, Quote> parse(JsonObject root, Set<String> wanted) {
		if (root.has("success") && !root.get("success").getAsBoolean()) throw new IllegalStateException("Bazaar reported failure");
		JsonObject products = root.getAsJsonObject("products");
		Map<String, Quote> out = new HashMap<>();
		for (String id : wanted == null ? products.keySet() : wanted) {
			if (!products.has(id)) continue;
			JsonObject q = products.getAsJsonObject(id).getAsJsonObject("quick_status");
			if (q == null || !q.has("sellPrice") || !q.has("buyPrice")) continue;
			out.put(id, new Quote(q.get("sellPrice").getAsDouble(), q.get("buyPrice").getAsDouble()));
		}
		return out;
	}

	/** Weekly volumes of every product (quick_status sellMovingWeek / buyMovingWeek). */
	static Map<String, Volume> parseVolumes(String body) {
		return parseVolumes(JsonParser.parseString(body).getAsJsonObject());
	}

	static Map<String, Volume> parseVolumes(JsonObject root) {
		JsonObject products = root.getAsJsonObject("products");
		Map<String, Volume> out = new HashMap<>();
		if (products == null) return out;
		for (String id : products.keySet()) {
			JsonObject q = products.getAsJsonObject(id).getAsJsonObject("quick_status");
			if (q == null || !q.has("sellMovingWeek") || !q.has("buyMovingWeek")) continue;
			out.put(id, new Volume(q.get("sellMovingWeek").getAsLong(), q.get("buyMovingWeek").getAsLong()));
		}
		return out;
	}

	// ---- small on-disk cache -------------------------------------------------------------------

	/** Reads cached prices, if any. Called once at startup. */
	public void loadCache(Path file) {
		cacheFile = file;
		try {
			if (!Files.exists(file)) return;
			JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			Map<String, Quote> loaded = new HashMap<>();
			Map<String, Volume> vols = new HashMap<>();
			JsonObject items = root.getAsJsonObject("items");
			for (String id : items.keySet()) {
				JsonObject q = items.getAsJsonObject(id);
				loaded.put(id, new Quote(q.get("sell").getAsDouble(), q.get("buy").getAsDouble()));
				if (q.has("sw") && q.has("bw")) vols.put(id, new Volume(q.get("sw").getAsLong(), q.get("bw").getAsLong()));
			}
			setVolumes(vols);
			set(loaded, root.get("fetchedAt").getAsLong());
			cacheSavedAt = fetchedAt;
		} catch (Exception e) {
			Mod.LOG.warn("Ignoring unreadable price cache", e);
		}
	}

	private static final long CACHE_EVERY_MS = 5 * 60_000L;
	private volatile long cacheSavedAt = 0;

	/** Writes the price cache now if prices came in since the last write (on quit). */
	public void flushCache() {
		if (fetchedAt > cacheSavedAt) saveCache();
	}

	private void saveCache() {
		Path file = cacheFile;
		if (file == null) return;
		cacheSavedAt = System.currentTimeMillis();
		JsonObject root = new JsonObject();
		root.addProperty("fetchedAt", fetchedAt);
		JsonObject items = new JsonObject();
		for (Map.Entry<String, Quote> e : quotes.entrySet()) {
			JsonObject q = new JsonObject();
			q.addProperty("sell", e.getValue().sell());
			q.addProperty("buy", e.getValue().buy());
			Volume v = volumes.get(e.getKey());
			if (v != null) {
				q.addProperty("sw", v.sellWeek());
				q.addProperty("bw", v.buyWeek());
			}
			items.add(e.getKey(), q);
		}
		root.add("items", items);
		String json = root.toString();
		IoThread.run(() -> {
			try {
				Files.createDirectories(file.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save price cache", e);
			}
		});
	}
}
