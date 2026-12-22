package dev.tige.coaltracker.drops;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.fishing.FishingBook;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Scatha pet luck (idea G41, 4.0.0-beta.39): worm spawns since your last Scatha pet against your own average.
 * Pure, unit tested; saved per SkyBlock profile as scatha-luck.json by {@link RareDrops}.
 *
 * <p>The unit is worm spawns, not Scatha kills (decision SO1): the spawn has a chat line, the kill has none.
 * The line is the same for a Stoneworm and a Scatha. Counting starts with this version, after SkyBlock 0.28
 * changed the pet to one COMMON drop, so pets from the old odds are never mixed in (SO3).
 *
 * <pre>{"formatVersion":1,"profiles":{"&lt;id&gt;":{"startedAt":0,"spawns":640,"pets":2,"at":512,"lastAt":0}}}</pre>
 * "at" is the spawn total at the last pet. Unknown fields are kept when saving.
 */
public final class ScathaLuck {
	public static final int FORMAT = 1;
	/** Fewer pets than this and the average is still rough (shown grey, like Fishing Luck). */
	public static final int ROUGH_UNDER = 3;

	/** Wiki wording (2026-12-21), unconfirmed until a capture shows it. */
	private static final Pattern SPAWN = Pattern.compile("^You hear the sound of something approaching[.…!]*$");
	private static final Pattern PET = Pattern.compile("^(?:\\[lvl \\d+] )?(?:(?:common|uncommon|rare|epic|legendary|mythic) )?scatha(?: pet)?$");

	/** The chat line for a Stoneworm or Scatha spawning near you (colour codes already removed). */
	public static boolean isSpawn(String line) {
		return line != null && SPAWN.matcher(line.trim()).matches();
	}

	/** True when a drop line's item is the Scatha pet itself (not the Albino Scatha Skin). */
	public static boolean isPet(String item) {
		return item != null && PET.matcher(item.trim().toLowerCase(Locale.ROOT)).matches();
	}

	private static final class Tally {
		long startedAt, spawns, pets, at, lastAt;
		JsonObject extra = new JsonObject();
	}

	private final Map<String, Tally> profiles = new LinkedHashMap<>();
	private JsonObject extra = new JsonObject();

	private static String key(String profile) {
		return profile == null ? FishingBook.NO_PROFILE : profile;
	}

	private Tally tally(String profile, long now) {
		return profiles.computeIfAbsent(key(profile), k -> {
			Tally t = new Tally();
			t.startedAt = now;
			return t;
		});
	}

	public synchronized void onSpawn(String profile, long now) {
		tally(profile, now).spawns++;
	}

	public synchronized void onPet(String profile, int n, long now) {
		Tally t = tally(profile, now);
		t.pets += Math.max(1, n);
		t.at = t.spawns;
		t.lastAt = now;
	}

	/** When counting began on this profile, or 0 when nothing was seen yet. */
	public synchronized long startedAt(String profile) {
		Tally t = profiles.get(key(profile));
		return t == null ? 0 : t.startedAt;
	}

	public synchronized long spawns(String profile) {
		Tally t = profiles.get(key(profile));
		return t == null ? 0 : t.spawns;
	}

	/**
	 * Pets, spawns since the last one, and spawns per pet. The average only covers spawns up to the last pet,
	 * so a dry streak is compared with what came before it and not with itself. It is 0 while there is no
	 * average: no pet yet, or a pet before the first counted spawn.
	 */
	public synchronized FishingBook.Luck luck(String profile) {
		Tally t = profiles.get(key(profile));
		if (t == null) return new FishingBook.Luck("Scatha", 0, 0, 0, 0);
		return new FishingBook.Luck("Scatha", t.pets, Math.max(0, t.spawns - t.at), t.lastAt, t.pets > 0 ? (double) t.at / t.pets : 0);
	}

	public synchronized String toJson() {
		JsonObject root = extra.deepCopy();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Tally> e : profiles.entrySet()) {
			Tally t = e.getValue();
			JsonObject o = t.extra.deepCopy();
			o.addProperty("startedAt", t.startedAt);
			o.addProperty("spawns", t.spawns);
			o.addProperty("pets", t.pets);
			o.addProperty("at", t.at);
			o.addProperty("lastAt", t.lastAt);
			ps.add(e.getKey(), o);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		profiles.clear();
		extra = root.deepCopy();
		extra.remove("formatVersion");
		extra.remove("profiles");
		if (!root.has("profiles") || !root.get("profiles").isJsonObject()) return;
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("profiles").entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			JsonObject o = e.getValue().getAsJsonObject();
			Tally t = new Tally();
			t.startedAt = num(o, "startedAt");
			t.spawns = num(o, "spawns");
			t.pets = num(o, "pets");
			t.at = num(o, "at");
			t.lastAt = num(o, "lastAt");
			t.extra = o.deepCopy();
			profiles.put(e.getKey(), t);
		}
	}

	private static long num(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber() ? o.get(key).getAsLong() : 0;
	}
}
