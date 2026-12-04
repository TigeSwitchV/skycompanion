package dev.tige.coaltracker.coleweight;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.analytics.SessionSummary;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Coleweight numbers the HUD, goals and session files read. Pure state and maths, no game or
 * network classes; {@link CwService} fills it. Changed on the game thread only, except the rate table,
 * which is swapped whole.
 *
 * <p>Live total = the official Coleweight from the last sync + what the mod counted since then.
 */
public final class CwLive {
	private CwLive() {}

	public static volatile CwRates rates = CwRates.EMPTY;

	/** The last official reading from Coleweight's site. {@code syncedAt} 0 = never synced. */
	public record Official(long syncedAt, double coleweight, long rank, double percentile,
			double experience, double powder, double collection, double miscellaneous) {
		public static final Official NONE = new Official(0, 0, 0, 0, 0, 0, 0, 0);
	}

	public static volatile Official official = Official.NONE;
	/** Coleweight counted by the mod since {@link #official} was read. */
	public static double gainedSinceSync = 0;
	/** Powder gained this session, by powder key. */
	public static final Map<String, Long> sessionPowder = new LinkedHashMap<>();
	public static boolean dirty = false;

	public static boolean known() {
		return official.syncedAt() > 0;
	}

	public static double total() {
		return official.coleweight() + gainedSinceSync;
	}

	/** Called for every collection gain the tracker credits. */
	public static void onMaterialGain(dev.tige.coaltracker.data.Material m, long units) {
		double cw = rates.cw(m, units);
		if (cw <= 0) return;
		gainedSinceSync += cw;
		dirty = true;
	}

	/** Called for powder the Powders widget shows was gained while tracking. */
	public static void onPowderGain(String key, long amount) {
		if (amount <= 0) return;
		sessionPowder.merge(key, amount, Long::sum);
		gainedSinceSync += rates.cw(key, amount);
		dirty = true;
	}

	public static void newSession() {
		sessionPowder.clear();
	}

	/** Applies a fresh official reading: the counted gains are now inside it. */
	public static void applySync(Official o) {
		official = o;
		gainedSinceSync = 0;
		dirty = true;
	}

	// ---- per-session maths (always at today's rates, so sessions compare fairly) ---------------

	public static double powderCw(CwRates r, Map<String, Long> powder) {
		double t = 0;
		for (Map.Entry<String, Long> e : powder.entrySet()) t += r.cw(e.getKey(), e.getValue());
		return t;
	}

	/** Coleweight of the live session: its materials plus the powder seen this session. */
	public static double session(long[] units) {
		CwRates r = rates;
		return r.cw(units) + powderCw(r, sessionPowder);
	}

	/** Coleweight of a saved session, re-scored at today's rates. Powder counts only if the file has it (2.15.0+). */
	public static double session(SessionSummary s) {
		CwRates r = rates;
		return r.cw(s.units()) + powderCw(r, savedPowder(s.raw()));
	}

	static Map<String, Long> savedPowder(JsonObject raw) {
		Map<String, Long> out = new LinkedHashMap<>();
		if (raw == null || !raw.has("coleweight") || !raw.get("coleweight").isJsonObject()) return out;
		JsonObject cw = raw.getAsJsonObject("coleweight");
		if (!cw.has("powder") || !cw.get("powder").isJsonObject()) return out;
		JsonObject p = cw.getAsJsonObject("powder");
		for (String k : CwRates.POWDERS) {
			String name = jsonName(k);
			if (p.has(name)) out.put(k, p.get(name).getAsLong());
		}
		return out;
	}

	/** "mithril", "gemstone", "glacite". */
	public static String jsonName(String powderKey) {
		return powderKey.substring(powderKey.indexOf(':') + 1).toLowerCase();
	}

	/** The session file's "coleweight" part (add-only field, 2.15.0). Null when there are no rates yet. */
	public static JsonObject sessionJson(long[] units, long activeMs) {
		CwRates r = rates;
		if (r.isEmpty()) return null;
		JsonObject o = new JsonObject();
		double collections = r.cw(units), powder = powderCw(r, sessionPowder);
		o.addProperty("gained", collections + powder);
		o.addProperty("fromCollections", collections);
		o.addProperty("fromPowder", powder);
		o.addProperty("perHour", activeMs <= 0 ? 0 : (collections + powder) / (activeMs / 3_600_000.0));
		JsonObject p = new JsonObject();
		for (Map.Entry<String, Long> e : sessionPowder.entrySet()) p.addProperty(jsonName(e.getKey()), e.getValue());
		o.add("powder", p);
		o.addProperty("ratesFetchedAt", r.fetchedAt());
		return o;
	}
}
