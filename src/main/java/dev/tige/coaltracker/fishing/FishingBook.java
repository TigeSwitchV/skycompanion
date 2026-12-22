package dev.tige.coaltracker.fishing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Trophy fish collection (idea S13) and fishing luck (idea S14), per SkyBlock profile (3.8.0). Pure: fed
 * catches and menu readings with wall-clock times, no game classes. Saved as {@code fishing-book.json}:
 * <pre>{"formatVersion":1,"profiles":{"&lt;id&gt;":{"startedAt":0,"seaCreatures":0,"odgerReadAt":0,
 * "trophy":{"Gusher":{"counts":[3,1,0,0],"since":[0,2,3,3],"known":[true,true,false,false],"lastAt":0}},
 * "creatures":{"Thunder":{"count":2,"at":140,"lastAt":0}},"drops":{"Magma Core":{"count":1,"at":90,"lastAt":0}}}}}</pre>
 * "since" counts catches of that fish since its last catch of each tier; "known" says a catch of that tier
 * was seen since tracking began (otherwise "since" is only a lower bound). For creatures and drops, "at" is
 * the sea creature total right after the last one, so "since last" = total - at.
 * "hubChallenge" (idea S25) holds the Hub Fishing Challenge as Angler Marvin's menu last showed it:
 * {"readAt":0,"creatures":{"Sea Walker":{"rarity":"COMMON","state":"CLAIMED","rewards":["[Lvl 1] Dolphin"]}}}.
 * Unknown fields are kept when saving, so older and newer versions can share the file.
 */
public final class FishingBook {
	public static final int FORMAT = 1;
	public static final String NO_PROFILE = "unknown";
	private static final int TIERS = 4;

	static final class Trophy {
		final long[] counts = new long[TIERS];
		final long[] since = new long[TIERS];
		final boolean[] known = new boolean[TIERS];
		long lastAt;
		JsonObject extra = new JsonObject();
	}

	static final class Tally {
		long count, at, lastAt;
		JsonObject extra = new JsonObject();
	}

	/** Hub Fishing Challenge (idea S25), in the menu's order. */
	static final class Hub {
		long readAt;
		final Map<String, HubChallengeText.Creature> creatures = new LinkedHashMap<>();
		final Map<String, JsonObject> extras = new LinkedHashMap<>();
		JsonObject extra = new JsonObject();
	}

	static final class Profile {
		long startedAt, seaCreatures, odgerReadAt;
		Hub hub;
		final Map<String, Trophy> trophy = new LinkedHashMap<>();
		final Map<String, Tally> creatures = new LinkedHashMap<>();
		final Map<String, Tally> drops = new LinkedHashMap<>();
		JsonObject extra = new JsonObject();
	}

	private final Map<String, Profile> profiles = new LinkedHashMap<>();
	private JsonObject extra = new JsonObject();

	private Profile profile(String id, long now) {
		return profiles.computeIfAbsent(id == null ? NO_PROFILE : id, k -> {
			Profile p = new Profile();
			p.startedAt = now;
			return p;
		});
	}

	private Profile peek(String id) {
		return profiles.get(id == null ? NO_PROFILE : id);
	}

	// ---- input -------------------------------------------------------------------------------------

	/** A sea creature catch: {@code n} creatures (2 on a double hook). */
	public void onSeaCreature(String profile, String name, int n, long now) {
		Profile p = profile(profile, now);
		p.seaCreatures += n;
		Tally t = p.creatures.computeIfAbsent(name, k -> new Tally());
		t.count += n;
		t.at = p.seaCreatures;
		t.lastAt = now;
	}

	/** A rare drop while fishing. */
	public void onDrop(String profile, String item, long now) {
		Profile p = profile(profile, now);
		Tally t = p.drops.computeIfAbsent(item, k -> new Tally());
		t.count++;
		t.at = p.seaCreatures;
		t.lastAt = now;
	}

	/**
	 * A trophy fish catch. Returns true when this tier is new for the fish, as far as a read of Odger's menu
	 * shows (never true before the menu was read, since unseen tiers may have been caught before tracking).
	 */
	public boolean onTrophy(String profile, String fish, TrophyFish.Tier tier, long now) {
		String f = TrophyFish.canonical(fish);
		if (f == null || tier == null) return false;
		Profile p = profile(profile, now);
		Trophy tr = p.trophy.computeIfAbsent(f, k -> new Trophy());
		boolean first = p.odgerReadAt > 0 && tr.counts[tier.ordinal()] == 0;
		tr.counts[tier.ordinal()]++;
		for (int i = 0; i < TIERS; i++) tr.since[i]++;
		tr.since[tier.ordinal()] = 0;
		tr.known[tier.ordinal()] = true;
		tr.lastAt = now;
		return first;
	}

	/** Odger's menu was read: counts per fish (index = tier, -1 = not shown). Returns true if anything changed. */
	public boolean onOdger(String profile, Map<String, long[]> read, long now) {
		if (read.isEmpty()) return false;
		Profile p = profile(profile, now);
		boolean changed = p.odgerReadAt == 0;
		for (Map.Entry<String, long[]> e : read.entrySet()) {
			String f = TrophyFish.canonical(e.getKey());
			if (f == null) continue;
			Trophy tr = p.trophy.computeIfAbsent(f, k -> new Trophy());
			for (int i = 0; i < TIERS; i++) {
				long v = e.getValue()[i];
				if (v >= 0 && tr.counts[i] != v) {
					tr.counts[i] = v;
					changed = true;
				}
			}
		}
		p.odgerReadAt = now;
		return changed;
	}

	/**
	 * Angler Marvin's challenge menu was read. The menu wins over what was known, except that a menu that does
	 * not say keeps "caught" and "claimed" (see {@link #merged}). Returns true if there is something new to save.
	 */
	public boolean onHubMenu(String profile, List<HubChallengeText.Creature> read, long now) {
		if (read.isEmpty()) return false;
		Profile p = profile(profile, now);
		if (p.hub == null) p.hub = new Hub();
		Map<String, HubChallengeText.Creature> next = new LinkedHashMap<>();
		for (HubChallengeText.Creature c : read) {
			HubChallengeText.Creature had = p.hub.creatures.get(c.name());
			next.put(c.name(), new HubChallengeText.Creature(c.name(), c.rarity(), merged(had == null ? null : had.state(), c.state()),
					c.rewards().isEmpty() && had != null ? had.rewards() : c.rewards()));
		}
		boolean changed = p.hub.readAt == 0 || now - p.hub.readAt > 60_000L || !new ArrayList<>(next.values()).equals(new ArrayList<>(p.hub.creatures.values()));
		p.hub.creatures.clear();
		p.hub.creatures.putAll(next);
		p.hub.readAt = now;
		return changed;
	}

	/**
	 * What to believe after a menu read. Where the menu could not tell, a claimed reward stays claimed, but a
	 * waiting one becomes plain "caught": it may have been claimed since, so it is not called waiting any more.
	 */
	static HubChallengeText.State merged(HubChallengeText.State had, HubChallengeText.State menu) {
		if (had == null || menu != HubChallengeText.State.UNKNOWN && menu != HubChallengeText.State.CAUGHT) return menu;
		if (had == HubChallengeText.State.CLAIMED) return had;
		if (menu == HubChallengeText.State.CAUGHT || had == HubChallengeText.State.READY) return HubChallengeText.State.CAUGHT;
		return had;
	}

	/** Chat said this Hub Sea Creature was caught for the first time: its rewards wait at Angler Marvin. */
	public boolean onHubCatch(String profile, String name, long now) {
		Profile p = profile(profile, now);
		if (p.hub == null) p.hub = new Hub();
		HubChallengeText.Creature had = p.hub.creatures.get(name);
		if (had != null && had.state().caught()) return false;
		p.hub.creatures.put(name, new HubChallengeText.Creature(name, had == null ? "" : had.rarity(), HubChallengeText.State.READY,
				had == null ? List.of() : had.rewards()));
		return true;
	}

	// ---- output ------------------------------------------------------------------------------------

	/** The Hub Fishing Challenge as known now. {@code readAt} is 0 until Angler Marvin's menu was read. */
	public record HubProgress(long readAt, List<HubChallengeText.Creature> creatures) {
		public int caught() {
			int n = 0;
			for (HubChallengeText.Creature c : creatures) if (c.state().caught()) n++;
			return n;
		}

		public int toClaim() {
			int n = 0;
			for (HubChallengeText.Creature c : creatures) if (c.state() == HubChallengeText.State.READY) n++;
			return n;
		}

		/** The first creature in the menu that is not caught yet, or null. */
		public HubChallengeText.Creature next() {
			for (HubChallengeText.Creature c : creatures) if (c.state() == HubChallengeText.State.MISSING) return c;
			return null;
		}

		/** Every creature of the menu caught and nothing known to be waiting. */
		public boolean done() {
			return readAt > 0 && caught() == creatures.size() && toClaim() == 0;
		}
	}

	public HubProgress hub(String profile) {
		Profile p = peek(profile);
		return p == null || p.hub == null ? new HubProgress(0, List.of()) : new HubProgress(p.hub.readAt, List.copyOf(p.hub.creatures.values()));
	}

	/** One trophy fish as known now. {@code since[i]} is a lower bound unless {@code known[i]}. */
	public record TrophyRow(String fish, long[] counts, long[] since, boolean[] known, long lastAt) {
		public long total() {
			long n = 0;
			for (long c : counts) n += c;
			return n;
		}

		public boolean has(TrophyFish.Tier t) {
			return counts[t.ordinal()] > 0;
		}
	}

	/** All 18 fish in Hypixel's order, with zeros for fish never seen. */
	public List<TrophyRow> trophies(String profile) {
		Profile p = peek(profile);
		List<TrophyRow> out = new ArrayList<>();
		for (String f : TrophyFish.ALL) {
			Trophy t = p == null ? null : p.trophy.get(f);
			out.add(t == null ? new TrophyRow(f, new long[TIERS], new long[TIERS], new boolean[TIERS], 0)
					: new TrophyRow(f, t.counts.clone(), t.since.clone(), t.known.clone(), t.lastAt));
		}
		return out;
	}

	/** Fish x tier boxes ticked (of 72). */
	public int tiersOwned(String profile) {
		int n = 0;
		for (TrophyRow r : trophies(profile)) for (long c : r.counts()) if (c > 0) n++;
		return n;
	}

	public long odgerReadAt(String profile) {
		Profile p = peek(profile);
		return p == null ? 0 : p.odgerReadAt;
	}

	public long startedAt(String profile) {
		Profile p = peek(profile);
		return p == null ? 0 : p.startedAt;
	}

	public long seaCreatures(String profile) {
		Profile p = peek(profile);
		return p == null ? 0 : p.seaCreatures;
	}

	/**
	 * A creature or drop as known now. {@code since} = sea creatures since the last one (since tracking
	 * began when count is 0); {@code average} = sea creatures per one, from your own lifetime (0 = none yet).
	 */
	public record Luck(String name, long count, long since, long lastAt, double average) {
		/** since / average: under 1 is on track, above is a dry streak. NaN without an average. */
		public double dryness() {
			return average > 0 ? since / average : Double.NaN;
		}
	}

	private static Luck luck(String name, Tally t, long total) {
		if (t == null) return new Luck(name, 0, total, 0, 0);
		return new Luck(name, t.count, Math.max(0, total - t.at), t.lastAt, t.count > 0 ? (double) total / t.count : 0);
	}

	public Luck creature(String profile, String name) {
		Profile p = peek(profile);
		return p == null ? new Luck(name, 0, 0, 0, 0) : luck(name, p.creatures.get(name), p.seaCreatures);
	}

	/** Every creature caught, most caught first. */
	public List<Luck> creatures(String profile) {
		return all(profile, true);
	}

	/** Every rare drop seen while fishing, newest first. */
	public List<Luck> drops(String profile) {
		return all(profile, false);
	}

	private List<Luck> all(String profile, boolean creatures) {
		Profile p = peek(profile);
		List<Luck> out = new ArrayList<>();
		if (p == null) return out;
		for (Map.Entry<String, Tally> e : (creatures ? p.creatures : p.drops).entrySet()) out.add(luck(e.getKey(), e.getValue(), p.seaCreatures));
		if (creatures) out.sort((a, b) -> Long.compare(b.count(), a.count()));
		else out.sort((a, b) -> Long.compare(b.lastAt(), a.lastAt()));
		return out;
	}

	/** Words for a dry streak. */
	public static String verdict(Luck l) {
		if (l.count() == 0) return "none yet";
		double d = l.dryness();
		if (Double.isNaN(d)) return "";
		if (d < 1) return "on track";
		if (d < 2) return "a bit dry";
		if (d < 3) return "dry";
		return "very dry";
	}

	// ---- file --------------------------------------------------------------------------------------

	public void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		extra = root.deepCopy();
		extra.remove("formatVersion");
		extra.remove("profiles");
		if (!root.has("profiles") || !root.get("profiles").isJsonObject()) return;
		for (Map.Entry<String, JsonElement> pe : root.getAsJsonObject("profiles").entrySet()) {
			if (!pe.getValue().isJsonObject()) continue;
			JsonObject po = pe.getValue().getAsJsonObject();
			Profile p = new Profile();
			p.startedAt = num(po, "startedAt");
			p.seaCreatures = num(po, "seaCreatures");
			p.odgerReadAt = num(po, "odgerReadAt");
			if (po.has("trophy") && po.get("trophy").isJsonObject()) {
				for (Map.Entry<String, JsonElement> te : po.getAsJsonObject("trophy").entrySet()) {
					if (!te.getValue().isJsonObject()) continue;
					JsonObject to = te.getValue().getAsJsonObject();
					Trophy t = new Trophy();
					for (int i = 0; i < TIERS; i++) {
						t.counts[i] = arr(to, "counts", i);
						t.since[i] = arr(to, "since", i);
						t.known[i] = to.has("known") && to.get("known").isJsonArray() && to.getAsJsonArray("known").size() > i
								&& to.getAsJsonArray("known").get(i).getAsBoolean();
					}
					t.lastAt = num(to, "lastAt");
					t.extra = rest(to, "counts", "since", "known", "lastAt");
					p.trophy.put(te.getKey(), t);
				}
			}
			readTallies(po, "creatures", p.creatures);
			readTallies(po, "drops", p.drops);
			if (po.has("hubChallenge") && po.get("hubChallenge").isJsonObject()) p.hub = readHub(po.getAsJsonObject("hubChallenge"));
			p.extra = rest(po, "startedAt", "seaCreatures", "odgerReadAt", "trophy", "creatures", "drops", "hubChallenge");
			profiles.put(pe.getKey(), p);
		}
	}

	private static Hub readHub(JsonObject o) {
		Hub h = new Hub();
		h.readAt = num(o, "readAt");
		if (o.has("creatures") && o.get("creatures").isJsonObject()) {
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("creatures").entrySet()) {
				if (!e.getValue().isJsonObject()) continue;
				JsonObject c = e.getValue().getAsJsonObject();
				List<String> rewards = new ArrayList<>();
				if (c.has("rewards") && c.get("rewards").isJsonArray())
					for (JsonElement r : c.getAsJsonArray("rewards")) if (r.isJsonPrimitive()) rewards.add(r.getAsString());
				HubChallengeText.State st = HubChallengeText.State.UNKNOWN;
				for (HubChallengeText.State v : HubChallengeText.State.values()) if (v.name().equals(text(c, "state"))) st = v;
				h.creatures.put(e.getKey(), new HubChallengeText.Creature(e.getKey(), text(c, "rarity"), st, rewards));
				h.extras.put(e.getKey(), rest(c, "rarity", "state", "rewards"));
			}
		}
		h.extra = rest(o, "readAt", "creatures");
		return h;
	}

	private static JsonObject hubJson(Hub h) {
		JsonObject o = h.extra.deepCopy();
		o.addProperty("readAt", h.readAt);
		JsonObject cs = new JsonObject();
		for (HubChallengeText.Creature c : h.creatures.values()) {
			JsonObject e = h.extras.containsKey(c.name()) ? h.extras.get(c.name()).deepCopy() : new JsonObject();
			e.addProperty("rarity", c.rarity());
			e.addProperty("state", c.state().name());
			com.google.gson.JsonArray r = new com.google.gson.JsonArray();
			for (String x : c.rewards()) r.add(x);
			e.add("rewards", r);
			cs.add(c.name(), e);
		}
		o.add("creatures", cs);
		return o;
	}

	private static String text(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static void readTallies(JsonObject po, String key, Map<String, Tally> into) {
		if (!po.has(key) || !po.get(key).isJsonObject()) return;
		for (Map.Entry<String, JsonElement> e : po.getAsJsonObject(key).entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			JsonObject o = e.getValue().getAsJsonObject();
			Tally t = new Tally();
			t.count = num(o, "count");
			t.at = num(o, "at");
			t.lastAt = num(o, "lastAt");
			t.extra = rest(o, "count", "at", "lastAt");
			into.put(e.getKey(), t);
		}
	}

	public String toJson() {
		JsonObject root = extra.deepCopy();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Profile> pe : profiles.entrySet()) {
			Profile p = pe.getValue();
			JsonObject po = p.extra.deepCopy();
			po.addProperty("startedAt", p.startedAt);
			po.addProperty("seaCreatures", p.seaCreatures);
			po.addProperty("odgerReadAt", p.odgerReadAt);
			JsonObject tr = new JsonObject();
			for (Map.Entry<String, Trophy> te : p.trophy.entrySet()) {
				Trophy t = te.getValue();
				JsonObject to = t.extra.deepCopy();
				com.google.gson.JsonArray c = new com.google.gson.JsonArray(), s = new com.google.gson.JsonArray(), k = new com.google.gson.JsonArray();
				for (int i = 0; i < TIERS; i++) {
					c.add(t.counts[i]);
					s.add(t.since[i]);
					k.add(t.known[i]);
				}
				to.add("counts", c);
				to.add("since", s);
				to.add("known", k);
				to.addProperty("lastAt", t.lastAt);
				tr.add(te.getKey(), to);
			}
			po.add("trophy", tr);
			po.add("creatures", tallies(p.creatures));
			po.add("drops", tallies(p.drops));
			if (p.hub != null) po.add("hubChallenge", hubJson(p.hub));
			ps.add(pe.getKey(), po);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	private static JsonObject tallies(Map<String, Tally> m) {
		JsonObject o = new JsonObject();
		for (Map.Entry<String, Tally> e : m.entrySet()) {
			JsonObject t = e.getValue().extra.deepCopy();
			t.addProperty("count", e.getValue().count);
			t.addProperty("at", e.getValue().at);
			t.addProperty("lastAt", e.getValue().lastAt);
			o.add(e.getKey(), t);
		}
		return o;
	}

	private static long num(JsonObject o, String k) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : 0;
		} catch (RuntimeException e) {
			return 0;
		}
	}

	private static long arr(JsonObject o, String k, int i) {
		try {
			return o.has(k) && o.get(k).isJsonArray() && o.getAsJsonArray(k).size() > i ? o.getAsJsonArray(k).get(i).getAsLong() : 0;
		} catch (RuntimeException e) {
			return 0;
		}
	}

	private static JsonObject rest(JsonObject o, String... known) {
		JsonObject r = o.deepCopy();
		for (String k : known) r.remove(k);
		return r;
	}
}
