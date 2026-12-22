package dev.tige.coaltracker.slayer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The Slayer Fragments log (idea S26), per SkyBlock profile: every fragment that dropped, the quest time behind
 * the hourly rates, and the upgraded slayer items seen so far. Kept in its own file because the dashboard only
 * reads the last 200 sessions and the rare drop log drops its oldest entries, so a total from either would
 * shrink again. Pure, unit tested; saved as slayer-fragments.json by {@link SlayerFragments}. Unknown fields are
 * kept on save, so a newer version's fields survive.
 */
public final class FragmentBook {
	public static final int FORMAT = 1;
	/** No hourly rate with less quest time than this. */
	static final long MIN_RATE_MS = 10 * 60_000L;

	/** One drop line. {@code quest} is the running quest ("wolf5"), "" when it was not known. */
	public record Drop(long at, Fragments.Kind kind, int count, String quest) {}

	private static final class Profile {
		final List<Drop> drops = new ArrayList<>();
		final Map<Fragments.Kind, Long> questMs = new EnumMap<>(Fragments.Kind.class);
		final Set<String> upgraded = new TreeSet<>();
		JsonObject kept = new JsonObject();
	}

	private final Map<String, Profile> profiles = new LinkedHashMap<>();
	private JsonObject kept = new JsonObject();

	private Profile of(String profile) {
		return profiles.computeIfAbsent(profile == null ? "" : profile, k -> new Profile());
	}

	private Profile peek(String profile) {
		return profiles.get(profile == null ? "" : profile);
	}

	/** A fragment dropped. */
	public synchronized void onDrop(String profile, Fragments.Kind kind, int count, SlayerText.Quest quest, long now) {
		if (kind == null || count <= 0) return;
		of(profile).drops.add(new Drop(now, kind, count, quest == null ? "" : quest.key()));
	}

	/**
	 * Time spent on a quest that ended {@code now}. Only tier IV and V count (lower ones never drop fragments), and
	 * only from the first fragment (of any boss) on: the mod cannot see when the Fragment Extract attribute was
	 * switched on, and quests from before it would only drag the rate down. True when it was counted.
	 */
	public synchronized boolean onQuestTime(String profile, SlayerText.Quest quest, long ms, long now) {
		if (quest == null || quest.tier() < Fragments.MIN_TIER || ms <= 0) return false;
		Profile p = peek(profile);
		if (p == null || p.drops.isEmpty()) return false;
		ms = Math.min(ms, now - p.drops.get(0).at());
		if (ms <= 0) return false;
		for (Fragments.Kind k : Fragments.Kind.values()) if (k.type == quest.type()) {
			p.questMs.merge(k, ms, Long::sum);
			return true;
		}
		return false;
	}

	/** Remembers upgraded items among these ids, so armor put back in the wardrobe still counts. True when one was new. */
	public synchronized boolean sawItems(String profile, Collection<String> ids) {
		boolean changed = false;
		for (String id : ids) if (Fragments.isUpgraded(id)) changed |= of(profile).upgraded.add(id);
		return changed;
	}

	public synchronized Set<String> upgraded(String profile) {
		Profile p = peek(profile);
		return p == null ? Set.of() : Set.copyOf(p.upgraded);
	}

	public synchronized long dropped(String profile, Fragments.Kind kind) {
		Profile p = peek(profile);
		long n = 0;
		if (p != null) for (Drop d : p.drops) if (d.kind() == kind) n += d.count();
		return n;
	}

	/**
	 * Fragments per hour of tier IV and V quests at this boss, or -1 with under ten minutes of them. The very first
	 * fragment starts the clock, so it is not in the rate (counting it would show every rate too high).
	 */
	public synchronized double perHour(String profile, Fragments.Kind kind) {
		long ms = questMs(profile, kind);
		if (ms < MIN_RATE_MS) return -1;
		Drop first = of(profile).drops.isEmpty() ? null : of(profile).drops.get(0);
		long n = dropped(profile, kind) - (first != null && first.kind() == kind ? first.count() : 0);
		return n / (ms / 3_600_000.0);
	}

	public synchronized long questMs(String profile, Fragments.Kind kind) {
		Profile p = peek(profile);
		return p == null ? 0 : p.questMs.getOrDefault(kind, 0L);
	}

	/** Drops of one fragment, newest first. */
	public synchronized List<Drop> drops(String profile, Fragments.Kind kind) {
		List<Drop> out = new ArrayList<>();
		Profile p = peek(profile);
		if (p != null) for (int i = p.drops.size() - 1; i >= 0; i--) if (p.drops.get(i).kind() == kind) out.add(p.drops.get(i));
		return out;
	}

	// ---- file ------------------------------------------------------------------------------------

	public synchronized String toJson() {
		JsonObject root = kept.deepCopy();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Profile> e : profiles.entrySet()) {
			Profile p = e.getValue();
			JsonObject o = p.kept.deepCopy();
			// Drops this version does not know (a newer fragment) stay in front of the ones it does.
			JsonArray drops = o.has("drops") && o.get("drops").isJsonArray() ? o.getAsJsonArray("drops") : new JsonArray();
			for (Drop d : p.drops) {
				JsonObject j = new JsonObject();
				j.addProperty("at", d.at());
				j.addProperty("item", d.kind().id);
				if (d.count() != 1) j.addProperty("n", d.count());
				if (!d.quest().isEmpty()) j.addProperty("quest", d.quest());
				drops.add(j);
			}
			o.add("drops", drops);
			JsonObject ms = o.has("questMs") && o.get("questMs").isJsonObject() ? o.getAsJsonObject("questMs") : new JsonObject();
			p.questMs.forEach((k, v) -> ms.addProperty(k.type.key, v));
			o.add("questMs", ms);
			JsonArray up = new JsonArray();
			p.upgraded.forEach(up::add);
			o.add("upgraded", up);
			ps.add(e.getKey(), o);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	/** Reads the file. Anything recorded before it was read (a drop in the first moments) is kept. */
	public synchronized void load(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (root.has("profiles") && root.get("profiles").isJsonObject()) for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("profiles").entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			JsonObject o = e.getValue().getAsJsonObject();
			Profile p = of(e.getKey());
			List<Drop> read = new ArrayList<>();
			JsonArray unknown = new JsonArray();
			if (o.has("drops") && o.get("drops").isJsonArray()) for (JsonElement d : o.getAsJsonArray("drops")) {
				Drop x = drop(d);
				if (x == null) unknown.add(d);
				else read.add(x);
			}
			p.drops.addAll(0, read);
			JsonObject otherMs = new JsonObject();
			if (o.has("questMs") && o.get("questMs").isJsonObject()) for (Map.Entry<String, JsonElement> m : o.getAsJsonObject("questMs").entrySet()) {
				Fragments.Kind k = kind(m.getKey());
				if (k == null) otherMs.add(m.getKey(), m.getValue());
				else p.questMs.merge(k, m.getValue().getAsLong(), Long::sum);
			}
			if (o.has("upgraded") && o.get("upgraded").isJsonArray()) for (JsonElement u : o.getAsJsonArray("upgraded")) p.upgraded.add(u.getAsString());
			p.kept = o.deepCopy();
			p.kept.remove("drops");
			p.kept.remove("questMs");
			p.kept.remove("upgraded");
			if (!unknown.isEmpty()) p.kept.add("drops", unknown);
			if (!otherMs.isEmpty()) p.kept.add("questMs", otherMs);
		}
		kept = root.deepCopy();
		kept.remove("profiles");
	}

	private static Drop drop(JsonElement e) {
		if (!e.isJsonObject()) return null;
		JsonObject o = e.getAsJsonObject();
		String item = o.has("item") ? o.get("item").getAsString() : "";
		for (Fragments.Kind k : Fragments.Kind.values()) if (k.id.equals(item))
			return new Drop(o.has("at") ? o.get("at").getAsLong() : 0, k, o.has("n") ? o.get("n").getAsInt() : 1, o.has("quest") ? o.get("quest").getAsString() : "");
		return null;
	}

	private static Fragments.Kind kind(String slayer) {
		for (Fragments.Kind k : Fragments.Kind.values()) if (k.type.key.equals(slayer)) return k;
		return null;
	}
}
