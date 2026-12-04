package dev.tige.coaltracker.goals;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.data.Material;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The player's own current total in a Hypixel collection: the last collection menu reading plus
 * what the tracker counted afterwards (the same rule the analytics website uses). Pure maths.
 */
public final class CollectionTotals {
	private CollectionTotals() {}

	/**
	 * One menu reading, as saved in collections.json under "latest". {@code counterAt} (3.16.0) is what the
	 * pickup counter had counted for that collection at the reading (null for older readings, which were all
	 * taken before the counter began). {@code approx} marks a reading from a skill's overview menu.
	 */
	public record Reading(long readAt, long total, Double yourShare, Map<String, Double> shares, String sessionUuid, long sessionUnits,
			Long counterAt, boolean approx) {
		public Reading(long readAt, long total, Double yourShare, Map<String, Double> shares, String sessionUuid, long sessionUnits) {
			this(readAt, total, yourShare, shares, sessionUuid, sessionUnits, null, false);
		}

		public static Reading fromJson(JsonObject o) {
			if (o == null || !o.has("total")) return null;
			long readAt = 0;
			try {
				readAt = Instant.parse(o.get("readAt").getAsString()).toEpochMilli();
			} catch (Exception ignored) {}
			Map<String, Double> shares = new LinkedHashMap<>();
			if (o.has("shares") && o.get("shares").isJsonObject()) {
				for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("shares").entrySet()) shares.put(e.getKey(), e.getValue().getAsDouble());
			}
			return new Reading(readAt, o.get("total").getAsLong(), o.has("yourShare") ? o.get("yourShare").getAsDouble() : null, shares,
					o.has("sessionUuid") ? o.get("sessionUuid").getAsString() : null, o.has("sessionUnits") ? o.get("sessionUnits").getAsLong() : 0,
					o.has("counterAt") ? Long.valueOf(o.get("counterAt").getAsLong()) : null, o.has("approx") && o.get("approx").getAsBoolean());
		}
	}

	/**
	 * The player's own share at the reading. Hypixel rounds each member's share (253.6M), so the exact
	 * total minus the other members' shares is used when the player is listed. Null if unknown.
	 */
	public static Double ownShare(Reading r, String player) {
		if (player != null && r.shares().containsKey(player)) {
			double others = 0;
			for (Map.Entry<String, Double> e : r.shares().entrySet()) if (!e.getKey().equals(player)) others += e.getValue();
			return (double) Math.max(0, Math.round(r.total() - others));
		}
		return r.yourShare();
	}

	/**
	 * Own share plus everything counted for these materials since the reading: the rest of the session
	 * the reading was taken in, and every later session. The live session is passed separately because
	 * its saved file lags behind. Null when the player's share is unknown.
	 */
	public static Double current(Reading r, String player, List<Material> mats, List<SessionSummary> history,
			String liveUuid, long liveStartedAt, long[] liveUnits) {
		if (r == null) return null;
		Double base = ownShare(r, player);
		if (base == null) return null;
		if (mats.isEmpty()) return base; // not a tracked item: see counted()
		double since = 0;
		for (SessionSummary s : history) {
			String uuid = uuid(s);
			if (uuid != null && uuid.equals(liveUuid)) continue;
			since += sinceReading(r, uuid, s.startedAt(), sum(mats, s.units()));
		}
		if (liveUuid != null && liveUnits != null) since += sinceReading(r, liveUuid, liveStartedAt, sum(mats, liveUnits));
		return base + since;
	}

	/**
	 * For a collection the pickup counter counts (3.16.0): own share at the reading plus what the counter
	 * added after it. Null when the player's share is unknown.
	 */
	public static Double counted(Reading r, String player, long counterNow) {
		if (r == null) return null;
		Double base = ownShare(r, player);
		if (base == null) return null;
		long at = r.counterAt() == null ? 0 : r.counterAt();
		return base + Math.max(0, counterNow - at);
	}

	private static double sinceReading(Reading r, String uuid, long startedAt, long units) {
		if (uuid != null && uuid.equals(r.sessionUuid())) return Math.max(0, units - r.sessionUnits());
		return startedAt > r.readAt() ? units : 0;
	}

	static long sum(List<Material> mats, long[] units) {
		long t = 0;
		for (Material m : mats) t += units[m.index];
		return t;
	}

	static String uuid(SessionSummary s) {
		JsonObject raw = s.raw();
		return raw != null && raw.has("uuid") && !raw.get("uuid").isJsonNull() ? raw.get("uuid").getAsString() : null;
	}
}
