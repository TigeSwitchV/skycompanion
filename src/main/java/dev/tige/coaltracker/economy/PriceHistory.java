package dev.tige.coaltracker.economy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A local record of what each material was worth over time. Hypixel has no price history
 * endpoint, so the mod notes its own prices every half hour.
 *
 * Since 2.20.0 (Tige's E2 request, 2026-11-22) it records anywhere on SkyBlock, keeps 90 days, and
 * also saves the raw Bazaar instasell and sell offer prices of the items Tige sells
 * ({@link #TIMING_IDS}) under a new "quotes" field, for the website's sell-timing chart. Older
 * versions ignore that field; files written by older versions load with no quotes.
 */
public final class PriceHistory {
	public static final long SAMPLE_EVERY_MS = 30 * 60_000L;
	public static final int MAX_SAMPLES = 90 * 48;
	/** Bazaar items whose raw prices are kept for the sell-timing chart (Tige's choice, 2026-11-22). */
	public static final java.util.List<String> TIMING_IDS = java.util.List.of("ENCHANTED_COAL", "CONCENTRATED_STONE", "SIL_EX");

	/**
	 * One reading: when, coins per base unit for each material (0 where unknown), and the raw Bazaar
	 * quotes of {@link #TIMING_IDS} (empty for readings made before 2.20.0).
	 */
	public record Sample(long at, double[] perUnit, java.util.Map<String, BazaarPrices.Quote> quotes) {
		public Sample(long at, double[] perUnit) {
			this(at, perUnit, java.util.Map.of());
		}
	}

	private final Deque<Sample> samples = new ArrayDeque<>();
	private Path file = null;

	public Deque<Sample> samples() {
		return samples;
	}

	/** Reads the saved history. Called once at startup. */
	public void load(Path path) {
		file = path;
		try {
			if (!Files.exists(path)) return;
			JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
			for (JsonElement e : root.getAsJsonArray("samples")) {
				JsonObject o = e.getAsJsonObject();
				double[] perUnit = new double[MaterialRegistry.size()];
				JsonObject prices = o.getAsJsonObject("prices");
				for (Material m : MaterialRegistry.ALL) if (prices.has(m.key)) perUnit[m.index] = prices.get(m.key).getAsDouble();
				java.util.Map<String, BazaarPrices.Quote> quotes = new java.util.LinkedHashMap<>();
				if (o.has("quotes")) {
					JsonObject qs = o.getAsJsonObject("quotes");
					for (String id : qs.keySet()) {
						JsonObject q = qs.getAsJsonObject(id);
						quotes.put(id, new BazaarPrices.Quote(q.get("sell").getAsDouble(), q.get("buy").getAsDouble()));
					}
				}
				samples.addLast(new Sample(o.get("at").getAsLong(), perUnit, quotes));
			}
			while (samples.size() > MAX_SAMPLES) samples.pollFirst();
		} catch (Exception e) {
			Mod.LOG.warn("Ignoring unreadable price history", e);
			samples.clear();
		}
	}

	/** Adds a reading if half an hour has passed since the last one, and only when prices are real Bazaar data. */
	public boolean maybeRecord(long now, PriceManager prices) {
		return maybeRecord(now, prices, PriceManager.STALE_MS);
	}

	/**
	 * As above, with the age at which Bazaar data no longer counts as fresh. Outside tracked areas the
	 * mod refreshes prices less often, so the caller allows older data there.
	 */
	public boolean maybeRecord(long now, PriceManager prices, long freshForMs) {
		if (prices.bazaar.fetchedAt() == 0 || now - prices.bazaar.fetchedAt() > freshForMs) return false;
		if (!samples.isEmpty() && now - samples.peekLast().at() < SAMPLE_EVERY_MS) return false;
		double[] perUnit = new double[MaterialRegistry.size()];
		for (Material m : MaterialRegistry.ALL) perUnit[m.index] = prices.missingFromBazaar(m) ? 0 : prices.perUnit(m);
		java.util.Map<String, BazaarPrices.Quote> quotes = new java.util.LinkedHashMap<>();
		for (String id : TIMING_IDS) {
			BazaarPrices.Quote q = prices.bazaar.quote(id);
			if (q != null && (q.sell() > 0 || q.buy() > 0)) quotes.put(id, q);
		}
		samples.addLast(new Sample(now, perUnit, quotes));
		while (samples.size() > MAX_SAMPLES) samples.pollFirst();
		save();
		return true;
	}

	private void save() {
		Path path = file;
		if (path == null) return;
		JsonObject root = new JsonObject();
		JsonArray arr = new JsonArray();
		for (Sample s : samples) {
			JsonObject o = new JsonObject();
			o.addProperty("at", s.at());
			JsonObject prices = new JsonObject();
			for (Material m : MaterialRegistry.ALL) if (s.perUnit()[m.index] > 0) prices.addProperty(m.key, s.perUnit()[m.index]);
			o.add("prices", prices);
			if (!s.quotes().isEmpty()) {
				JsonObject qs = new JsonObject();
				for (java.util.Map.Entry<String, BazaarPrices.Quote> e : s.quotes().entrySet()) {
					JsonObject q = new JsonObject();
					q.addProperty("sell", e.getValue().sell());
					q.addProperty("buy", e.getValue().buy());
					qs.add(e.getKey(), q);
				}
				o.add("quotes", qs);
			}
			arr.add(o);
		}
		root.add("samples", arr);
		String json = root.toString();
		IoThread.run(() -> {
			try {
				Files.createDirectories(path.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(path, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save price history", e);
			}
		});
	}
}
