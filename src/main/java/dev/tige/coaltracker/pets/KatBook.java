package dev.tige.coaltracker.pets;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The pet with Kat, per SkyBlock profile (4.0.0-beta.35, idea G40). Kat looks after one pet at a time, so a
 * profile has at most one {@link Care}. Fed by {@link KatText}; the ready time is always the last time Kat
 * gave, so nothing is guessed from a table. A Kat Flower or Bouquet moves it forward by the wiki's 1 or 5
 * days and marks it an estimate until Kat names a time again.
 * <p>Saved in pet-upgrade.json. Unknown fields are kept on save, so a newer version's fields survive.
 * Pure, unit tested.
 */
public final class KatBook {
	public static final int FORMAT = 1;

	/** The pet with Kat. {@code readyAt} is -1 until a time is known; {@code target} is a rarity name or "". */
	public static final class Care {
		public String pet = "";
		public String target = "";
		public long readyAt = -1;
		/** The smallest unit Kat gave the time in (a "1 day" answer may be rounded). */
		public long unitMs;
		/** When a time was last read, and from where ("chat", "menu", "flower"). */
		public long readAt;
		public String source = "";
		/** True after a Kat Flower or Bouquet, until Kat names a time again. */
		public boolean estimate;
		/** The ready notice was shown for this ready time. */
		public boolean notified;
		final JsonObject extra = new JsonObject();

		public boolean ready(long now) {
			return readyAt > 0 && now >= readyAt;
		}

		/** "Scatha to Uncommon", "Scatha", "Your pet". */
		public String label() {
			String p = pet.isEmpty() ? "Your pet" : pet;
			return target.isEmpty() ? p : p + " to " + rarityLabel(target);
		}
	}

	private final Map<String, Care> cares = new LinkedHashMap<>();
	private final Map<String, JsonObject> keptProfiles = new LinkedHashMap<>();
	private JsonObject keptRoot = new JsonObject();
	/** Set by STARTED: the next time Kat names is for a pet just handed over. */
	private final Map<String, Long> startedAt = new LinkedHashMap<>();

	public static String rarityLabel(String r) {
		if (r == null || r.isEmpty()) return "";
		String l = r.toLowerCase(Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(l.charAt(0)) + l.substring(1);
	}

	public synchronized Care care(String profile) {
		return cares.get(profile);
	}

	/** One Kat chat line. True when something changed (save). */
	public synchronized boolean onLine(String profile, KatText.Line l, long now) {
		if (l == null) return false;
		Care c = cares.get(profile);
		switch (l.kind()) {
			case STARTED -> {
				c = new Care();
				c.pet = l.pet();
				c.target = l.rarity();
				cares.put(profile, c);
				startedAt.put(profile, now);
				return true;
			}
			case CARING -> {
				if (c == null) {
					c = new Care();
					cares.put(profile, c);
				}
				if (!l.pet().isEmpty() && !l.pet().equals(c.pet)) {
					if (!c.pet.isEmpty()) c.target = ""; // another pet than we thought: its target is not known
					c.pet = l.pet();
				}
				return true;
			}
			case TIME -> {
				if (c == null) {
					c = new Care();
					cares.put(profile, c);
				}
				setTime(c, now, l.ms(), l.unitMs(), "chat");
				return true;
			}
			case FLOWER, BOUQUET -> {
				if (c == null || c.readyAt <= 0) return false;
				c.readyAt = Math.max(now, c.readyAt - l.ms());
				c.readAt = now;
				c.source = "flower";
				c.estimate = true;
				return true;
			}
			case DONE -> {
				startedAt.remove(profile);
				return cares.remove(profile) != null;
			}
		}
		return false;
	}

	/** Kat's Pet Sitter menu, read once it has loaded. True when something changed (save). */
	public synchronized boolean onMenu(String profile, KatText.Menu m, long now) {
		if (m == null) return false;
		Care c = cares.get(profile);
		switch (m.state()) {
			case EMPTY -> {
				// The menu says Kat has no pet, so there is nothing to wait for. A pet handed over a moment
				// ago is kept: its menu may still show the empty slot for a tick.
				Long s = startedAt.get(profile);
				if (s != null && now - s < 10_000L) return false;
				return cares.remove(profile) != null;
			}
			case IN_CARE -> {
				if (c == null) {
					c = new Care();
					cares.put(profile, c);
				}
				if (!m.pet().isEmpty() && c.pet.isEmpty()) c.pet = m.pet();
				setTime(c, now, m.ms(), m.unitMs(), "menu");
				return true;
			}
			default -> {
				if (c == null || m.pet().isEmpty() || !c.pet.isEmpty()) return false;
				c.pet = m.pet();
				return true;
			}
		}
	}

	private static void setTime(Care c, long now, long ms, long unitMs, String source) {
		long at = now + Math.max(0, ms);
		if (at > now && (c.readyAt <= 0 || at > c.readyAt + 60_000L)) c.notified = false; // a later time: notify again
		c.readyAt = at;
		c.unitMs = unitMs;
		c.readAt = now;
		c.source = source;
		c.estimate = false;
	}

	/**
	 * The ready notice, once per ready time: the text, or null when nothing is due. Marks it shown, so the
	 * caller should save when it is not null.
	 */
	public synchronized String dueNotice(String profile, long now) {
		Care c = cares.get(profile);
		if (c == null || c.notified || !c.ready(now)) return null;
		c.notified = true;
		String who = c.pet.isEmpty() ? "Your pet" : c.pet;
		return "§aPet upgrade ready: §f" + who + (c.target.isEmpty() ? "" : " §7(to " + rarityLabel(c.target) + ")") + "§f is ready to pick up at Kat.";
	}

	// ---- saving

	public synchronized String toJson() {
		JsonObject root = keptRoot.deepCopy();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, JsonObject> e : keptProfiles.entrySet()) if (!cares.containsKey(e.getKey())) ps.add(e.getKey(), e.getValue().deepCopy());
		for (Map.Entry<String, Care> e : cares.entrySet()) {
			JsonObject po = keptProfiles.containsKey(e.getKey()) ? keptProfiles.get(e.getKey()).deepCopy() : new JsonObject();
			Care c = e.getValue();
			JsonObject o = c.extra.deepCopy();
			o.addProperty("pet", c.pet);
			o.addProperty("target", c.target);
			o.addProperty("readyAt", c.readyAt);
			o.addProperty("unitMs", c.unitMs);
			o.addProperty("readAt", c.readAt);
			o.addProperty("source", c.source);
			o.addProperty("estimate", c.estimate);
			o.addProperty("notified", c.notified);
			po.add("care", o);
			ps.add(e.getKey(), po);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		cares.clear();
		keptProfiles.clear();
		startedAt.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		keptRoot = root.deepCopy();
		keptRoot.remove("profiles");
		keptRoot.remove("formatVersion");
		if (!(root.get("profiles") instanceof JsonObject ps)) return;
		for (Map.Entry<String, JsonElement> pe : ps.entrySet()) {
			if (!(pe.getValue() instanceof JsonObject po)) continue;
			JsonObject kept = po.deepCopy();
			kept.remove("care");
			keptProfiles.put(pe.getKey(), kept);
			if (!(po.get("care") instanceof JsonObject o)) continue;
			Care c = new Care();
			c.pet = str(o, "pet");
			c.target = str(o, "target");
			c.readyAt = num(o, "readyAt", -1);
			c.unitMs = num(o, "unitMs", 0);
			c.readAt = num(o, "readAt", 0);
			c.source = str(o, "source");
			c.estimate = o.has("estimate") && o.get("estimate").getAsBoolean();
			c.notified = o.has("notified") && o.get("notified").getAsBoolean();
			for (Map.Entry<String, JsonElement> f : o.entrySet())
				if (!KNOWN.contains(f.getKey())) c.extra.add(f.getKey(), f.getValue().deepCopy());
			cares.put(pe.getKey(), c);
		}
	}

	private static final java.util.Set<String> KNOWN = java.util.Set.of("pet", "target", "readyAt", "unitMs", "readAt", "source", "estimate", "notified");

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	private static long num(JsonObject o, String k, long def) {
		try {
			return o.has(k) ? o.get(k).getAsLong() : def;
		} catch (RuntimeException e) {
			return def;
		}
	}
}
