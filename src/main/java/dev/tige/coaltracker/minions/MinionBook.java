package dev.tige.coaltracker.minions;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Every minion the player opened, per SkyBlock profile, keyed by where it stands (3.28.0, idea E12).
 * Keeps the last reading, when it was emptied, and up to {@link #MAX_SAMPLES} measured gains between
 * visits. Saved as {@code minions.json}. Pure, unit tested.
 */
public final class MinionBook {
	public static final int FORMAT = 1;
	public static final String NO_PROFILE = "unknown";
	/** Readings further apart than this are separate visits. */
	public static final long VISIT_GAP_MS = 20_000;
	/** A gain over less time than this is too noisy to measure. */
	public static final long MIN_SAMPLE_MS = 10 * 60_000L;
	public static final int MAX_SAMPLES = 5;

	/** Items gained (can be negative for compacted items) and hopper coins over {@code ms}. */
	public record Sample(long ms, Map<String, Long> delta, double coins) {}

	public static final class Minion {
		public String type;
		public int tier;
		public long firstSeen, readAt, emptiedAt;
		/** The last reading of the latest visit: what the minion held when the player walked away. */
		public MinionText.Reading last;
		public final List<Sample> samples = new ArrayList<>();

		public long sampleMs() {
			long t = 0;
			for (Sample s : samples) t += s.ms();
			return t;
		}
	}

	private final Map<String, TreeMap<String, Minion>> profiles = new LinkedHashMap<>();

	private static String p(String profile) { return profile == null || profile.isEmpty() ? NO_PROFILE : profile; }

	public synchronized Map<String, Minion> minions(String profile) {
		TreeMap<String, Minion> m = profiles.get(p(profile));
		return m == null ? Map.of() : new TreeMap<>(m);
	}

	public synchronized Minion get(String profile, String key) {
		TreeMap<String, Minion> m = profiles.get(p(profile));
		return m == null ? null : m.get(key);
	}

	public synchronized boolean forget(String profile, String key) {
		TreeMap<String, Minion> m = profiles.get(p(profile));
		return m != null && m.remove(key) != null;
	}

	/** What {@link #record} did, for the debug capture. */
	public enum Result { NEW, SAME, CHANGED, SAMPLED, EMPTIED, RESET }

	/**
	 * Stores a reading. A reading after a gap starts a visit: the gain since the last visit becomes a
	 * sample when nothing was taken meanwhile, the storage is not full and the tier did not change.
	 */
	public synchronized Result record(String profile, String key, MinionText.Reading r, long now) {
		TreeMap<String, Minion> m = profiles.computeIfAbsent(p(profile), k -> new TreeMap<>());
		Minion mi = m.get(key);
		if (mi == null) {
			mi = new Minion();
			mi.type = r.type();
			mi.tier = r.tier();
			mi.firstSeen = now;
			mi.readAt = now;
			mi.last = r;
			m.put(key, mi);
			return Result.NEW;
		}
		MinionText.Reading prev = mi.last;
		Result res;
		if (!mi.type.equals(r.type())) {
			// A different minion stands here now.
			mi.type = r.type();
			mi.samples.clear();
			mi.emptiedAt = 0;
			mi.firstSeen = now;
			res = Result.RESET;
		} else if (now - mi.readAt > VISIT_GAP_MS) {
			res = Result.CHANGED;
			long ms = now - mi.readAt;
			boolean taken = prev != null && !r.compacts() && r.count() < prev.count();
			if (prev != null && r.tier() == mi.tier && !prev.full() && !r.full() && !taken && ms >= MIN_SAMPLE_MS) {
				Map<String, Long> delta = new LinkedHashMap<>();
				for (Map.Entry<String, Long> e : r.items().entrySet()) delta.merge(e.getKey(), e.getValue(), Long::sum);
				for (Map.Entry<String, Long> e : prev.items().entrySet()) delta.merge(e.getKey(), -e.getValue(), Long::sum);
				delta.values().removeIf(v -> v == 0);
				double coins = 0;
				if (r.hopper() != null && prev.hopper() != null && r.hopper().heldCoins() >= prev.hopper().heldCoins())
					coins = r.hopper().heldCoins() - prev.hopper().heldCoins();
				mi.samples.add(new Sample(ms, delta, coins));
				while (mi.samples.size() > MAX_SAMPLES) mi.samples.remove(0);
				res = Result.SAMPLED;
			} else if (taken) {
				mi.emptiedAt = now; // collected without this menu (another player or another mod's view)
			}
			if (r.tier() != mi.tier) mi.samples.clear();
		} else {
			// Same visit: notice the player taking items.
			res = prev != null && prev.equals(r) ? Result.SAME : Result.CHANGED;
			if (prev != null && r.count() < prev.count() && !r.compacts() || prev != null && prev.count() > 0 && r.count() == 0) {
				mi.emptiedAt = now;
				res = Result.EMPTIED;
			}
		}
		mi.tier = r.tier();
		mi.readAt = now;
		mi.last = r;
		return res;
	}

	// ---- json ---------------------------------------------------------------------------------------

	private static JsonObject longs(Map<String, Long> m) {
		JsonObject o = new JsonObject();
		m.forEach(o::addProperty);
		return o;
	}

	private static Map<String, Long> longs(JsonObject o) {
		Map<String, Long> m = new LinkedHashMap<>();
		if (o != null) for (Map.Entry<String, JsonElement> e : o.entrySet()) m.put(e.getKey(), e.getValue().getAsLong());
		return m;
	}

	private static JsonObject part(MinionText.Part p) {
		JsonObject o = new JsonObject();
		o.addProperty("name", p.name());
		o.addProperty("speed", p.speedPercent());
		o.addProperty("left", p.timeLeft());
		return o;
	}

	private static MinionText.Part part(JsonObject o) {
		return new MinionText.Part(o.get("name").getAsString(), o.has("speed") ? o.get("speed").getAsDouble() : 0,
				o.has("left") ? o.get("left").getAsString() : "");
	}

	static JsonObject reading(MinionText.Reading r) {
		JsonObject o = new JsonObject();
		o.addProperty("type", r.type());
		o.addProperty("tier", r.tier());
		o.add("items", longs(r.items()));
		JsonArray unk = new JsonArray();
		r.unknown().forEach(unk::add);
		o.add("unknown", unk);
		o.addProperty("slots", r.slots());
		o.addProperty("free", r.freeSlots());
		if (r.fuel() != null) o.add("fuel", part(r.fuel()));
		JsonArray up = new JsonArray();
		for (MinionText.Part u : r.upgrades()) up.add(part(u));
		o.add("upgrades", up);
		if (r.hopper() != null) {
			JsonObject h = new JsonObject();
			h.addProperty("name", r.hopper().name());
			h.addProperty("share", r.hopper().sellShare());
			h.addProperty("held", r.hopper().heldCoins());
			o.add("hopper", h);
		}
		o.addProperty("loreTba", r.loreTba());
		o.addProperty("loreStorage", r.loreStorage());
		return o;
	}

	static MinionText.Reading reading(JsonObject o) {
		List<String> unk = new ArrayList<>();
		if (o.has("unknown")) for (JsonElement e : o.getAsJsonArray("unknown")) unk.add(e.getAsString());
		List<MinionText.Part> ups = new ArrayList<>();
		if (o.has("upgrades")) for (JsonElement e : o.getAsJsonArray("upgrades")) ups.add(part(e.getAsJsonObject()));
		MinionText.Hopper h = null;
		if (o.has("hopper")) {
			JsonObject ho = o.getAsJsonObject("hopper");
			String hn = ho.get("name").getAsString();
			// Readings saved before U9 have the Enchanted Hopper at 90%; Hypixel pays 70% since 0.23.5.
			double share = MinionText.hopperShare(hn);
			h = new MinionText.Hopper(hn, share > 0 ? share : ho.get("share").getAsDouble(), ho.get("held").getAsDouble());
		}
		return new MinionText.Reading(o.get("type").getAsString(), o.get("tier").getAsInt(), longs(o.getAsJsonObject("items")), unk,
				o.has("slots") ? o.get("slots").getAsInt() : 0, o.has("free") ? o.get("free").getAsInt() : 0,
				o.has("fuel") ? part(o.getAsJsonObject("fuel")) : null, ups, h,
				o.has("loreTba") ? o.get("loreTba").getAsDouble() : 0, o.has("loreStorage") ? o.get("loreStorage").getAsInt() : 0);
	}

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, TreeMap<String, Minion>> pe : profiles.entrySet()) {
			JsonObject ms = new JsonObject();
			for (Map.Entry<String, Minion> me : pe.getValue().entrySet()) {
				Minion mi = me.getValue();
				JsonObject o = new JsonObject();
				o.addProperty("type", mi.type);
				o.addProperty("tier", mi.tier);
				o.addProperty("firstSeen", mi.firstSeen);
				o.addProperty("readAt", mi.readAt);
				o.addProperty("emptiedAt", mi.emptiedAt);
				if (mi.last != null) o.add("last", reading(mi.last));
				JsonArray sa = new JsonArray();
				for (Sample s : mi.samples) {
					JsonObject so = new JsonObject();
					so.addProperty("ms", s.ms());
					so.add("delta", longs(s.delta()));
					so.addProperty("coins", s.coins());
					sa.add(so);
				}
				o.add("samples", sa);
				ms.add(me.getKey(), o);
			}
			ps.add(pe.getKey(), ms);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles")) return;
		for (Map.Entry<String, JsonElement> pe : root.getAsJsonObject("profiles").entrySet()) {
			TreeMap<String, Minion> ms = new TreeMap<>();
			for (Map.Entry<String, JsonElement> me : pe.getValue().getAsJsonObject().entrySet()) {
				try {
					JsonObject o = me.getValue().getAsJsonObject();
					Minion mi = new Minion();
					mi.type = o.get("type").getAsString();
					mi.tier = o.get("tier").getAsInt();
					mi.firstSeen = o.has("firstSeen") ? o.get("firstSeen").getAsLong() : 0;
					mi.readAt = o.has("readAt") ? o.get("readAt").getAsLong() : 0;
					mi.emptiedAt = o.has("emptiedAt") ? o.get("emptiedAt").getAsLong() : 0;
					if (o.has("last")) mi.last = reading(o.getAsJsonObject("last"));
					if (o.has("samples")) for (JsonElement se : o.getAsJsonArray("samples")) {
						JsonObject so = se.getAsJsonObject();
						mi.samples.add(new Sample(so.get("ms").getAsLong(), longs(so.getAsJsonObject("delta")), so.has("coins") ? so.get("coins").getAsDouble() : 0));
					}
					ms.put(me.getKey(), mi);
				} catch (RuntimeException ignored) {
					// one bad entry must not lose the rest
				}
			}
			profiles.put(pe.getKey(), ms);
		}
	}
}
