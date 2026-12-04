package dev.tige.coaltracker.economy;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Lowest Buy It Now price per item on the Auction House, from Hypixel's public auctions endpoint
 * (no API key, no player data; Tige chose a public price source on 2026-11-21). The listing is about
 * 40 pages of 2 MB, so it is read only when the player asks to price an item and the last read is
 * more than {@link #MAX_AGE_MS} old, never on a timer. Runs on its own background thread and keeps
 * the result in ah-prices.json, which the website also reads.
 */
public final class AuctionPrices {
	private static final String URL = "https://api.hypixel.net/v2/skyblock/auctions?page=";
	public static final long MAX_AGE_MS = 60 * 60_000;
	private static final int MAX_PAGES = 200;

	private final HttpClient http = dev.tige.coaltracker.core.Net.HTTP;
	private final AtomicBoolean running = new AtomicBoolean(false);
	private volatile Map<String, Double> lowest = Map.of();
	private volatile long fetchedAt = 0;
	private volatile String progress = "";
	private Path cacheFile;

	public long fetchedAt() { return fetchedAt; }
	public boolean running() { return running.get(); }
	/** "page 12 of 43" while a read runs. */
	public String progress() { return progress; }
	public boolean fresh(long now) { return fetchedAt > 0 && now - fetchedAt < MAX_AGE_MS; }

	/** Lowest BIN per single item, or null when none is listed (or no read has been done). */
	public Double lowestBin(String id) {
		return lowest.get(id);
	}

	public void set(Map<String, Double> prices, long when) {
		lowest = Map.copyOf(prices);
		fetchedAt = when;
	}

	/** Adds the BIN auctions of one page to {@code into} (lowest price per single item). Returns the page count. */
	public static int parsePage(String body, Map<String, Double> into) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		if (root.has("success") && !root.get("success").getAsBoolean()) throw new IllegalStateException("Auction House reported failure");
		for (JsonElement e : root.getAsJsonArray("auctions")) {
			JsonObject a = e.getAsJsonObject();
			if (!a.has("bin") || !a.get("bin").getAsBoolean() || !a.has("item_bytes") || !a.has("starting_bid")) continue;
			NbtLite.Item item = NbtLite.item(a.get("item_bytes").getAsString());
			if (item == null) continue;
			double each = a.get("starting_bid").getAsDouble() / item.count();
			into.merge(item.id(), each, Math::min);
		}
		return root.has("totalPages") ? root.get("totalPages").getAsInt() : 1;
	}

	/** Reads the whole listing in the background, then calls {@code done} with true on success (on that thread). */
	public void refresh(Consumer<Boolean> done) {
		if (!running.compareAndSet(false, true)) return;
		Thread t = new Thread(() -> {
			boolean ok = false;
			dev.tige.coaltracker.jobs.Jobs.start(dev.tige.coaltracker.jobs.Jobs.AUCTIONS, "Reading Auction House prices");
			try {
				Map<String, Double> found = new HashMap<>();
				int pages = 1;
				for (int page = 0; page < pages && page < MAX_PAGES; page++) {
					progress = "page " + (page + 1) + (pages > 1 ? " of " + pages : "");
					HttpRequest req = HttpRequest.newBuilder(URI.create(URL + page)).timeout(Duration.ofSeconds(30))
							.header("User-Agent", "coaltracker-mod").GET().build();
					HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
					if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode());
					pages = parsePage(resp.body(), found);
					dev.tige.coaltracker.jobs.Jobs.progress(dev.tige.coaltracker.jobs.Jobs.AUCTIONS, page + 1, Math.min(pages, MAX_PAGES));
				}
				set(found, System.currentTimeMillis());
				saveCache();
				ok = true;
				dev.tige.coaltracker.jobs.Jobs.finish(dev.tige.coaltracker.jobs.Jobs.AUCTIONS);
				dev.tige.coaltracker.health.Health.hit("web.auctions");
			} catch (Exception e) {
				dev.tige.coaltracker.jobs.Jobs.fail(dev.tige.coaltracker.jobs.Jobs.AUCTIONS, "Auction House prices could not be read");
				Mod.LOG.warn("Auction House price read failed", e);
				dev.tige.coaltracker.health.Health.odd("web.auctions", "read failed: " + e.getMessage());
			} finally {
				progress = "";
				running.set(false);
			}
			done.accept(ok);
		}, "coaltracker-auctions");
		t.setDaemon(true);
		t.start();
	}

	public void loadCache(Path file) {
		cacheFile = file;
		try {
			if (!Files.exists(file)) return;
			JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			Map<String, Double> loaded = new HashMap<>();
			JsonObject items = root.getAsJsonObject("lowestBin");
			for (String id : items.keySet()) loaded.put(id, items.get(id).getAsDouble());
			set(loaded, root.get("fetchedAt").getAsLong());
		} catch (Exception e) {
			Mod.LOG.warn("Ignoring unreadable auction price cache", e);
		}
	}

	private void saveCache() {
		Path file = cacheFile;
		if (file == null) return;
		JsonObject root = new JsonObject();
		root.addProperty("fetchedAt", fetchedAt);
		root.addProperty("source", "api.hypixel.net/v2/skyblock/auctions, lowest Buy It Now per single item");
		JsonObject items = new JsonObject();
		for (Map.Entry<String, Double> e : lowest.entrySet()) items.addProperty(e.getKey(), e.getValue());
		root.add("lowestBin", items);
		String json = root.toString();
		IoThread.run(() -> {
			try {
				Files.createDirectories(file.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save auction price cache", e);
			}
		});
	}
}
