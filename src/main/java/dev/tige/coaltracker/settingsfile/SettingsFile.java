package dev.tige.coaltracker.settingsfile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Settings export / import file (G32, 3.53.0): one JSON file with the HUD layouts, look, goals, routes,
 * alerts and other settings, to copy between PCs by hand. Pure JSON logic with no game classes, so it is
 * unit tested. It never holds tracking data: no sessions, no lifetime totals, no collections, nothing the
 * mod read from the game, and never the Discord webhook (a secret).
 *
 * The file works on the JSON form of {@code config/coaltracker.json}: every key belongs to one section,
 * a key not listed below falls into OTHER, so settings added in later versions travel without a change here.
 */
public final class SettingsFile {
	private SettingsFile() {}

	public static final String FORMAT = "skycompanion-settings";
	public static final int FORMAT_VERSION = 1;
	public static final String FILE_NAME = "skycompanion-settings.json";

	public enum Section {
		HUD("hud", "HUD layouts", "Where each HUD card sits, its size and which are shown, per activity"),
		LOOK("look", "Look", "Theme, accent colour, font, animations, icons, Home cards, toasts"),
		GOALS("goals", "Goals", "Collection, coin and skill goals for each profile, and the Hours to Afford list"),
		ROUTES("routes", "Routes and waypoints", "Saved routes, saved waypoints and how they are drawn"),
		ALERTS("alerts", "Alerts and reminders", "Price alerts, event reminders, buff and cookie notices, wrong gear switches, chat notices"),
		OTHER("other", "Other settings", "Everything else on the Settings pages (prices, areas, timeouts, item list, crafts, forge...)");

		public final String id, label, help;

		Section(String id, String label, String help) {
			this.id = id;
			this.label = label;
			this.help = help;
		}

		public static Section of(String id) {
			for (Section s : values()) if (s.id.equals(id)) return s;
			return null;
		}
	}

	/**
	 * Never exported or imported: secrets, things tied to one PC, and things the mod read from the game
	 * (they would be wrong on the other PC until the game is read again there).
	 */
	public static final Set<String> NEVER = Set.of(
			"discordWebhook", "discordPcName", "discordLastWeekPosted", "lastRecapShownId",
			"legacyProfileId", "lastProfile", "knownProfiles", "account", "affordPurse",
			"slayerLevels", "slayerMeters", "dianaSince", "fiestaConfirmedTerm",
			"abilityCooldownMs", "cooldownItemId", "forgeQuickPct", "configVersion",
			// UX1 (3.111.0): whether this PC has been through the first-run setup.
			"setupDone", "setupHintShown",
			// DR4 (4.0.0-beta.18): pages opened lately on this PC.
			"recentPages",
			// Goals are moved by profile in their own way (see goalsByProfile).
			"goals", "profileGoals", "goalsProfile");

	private static final Set<String> HUD_KEYS = Set.of("hud", "cardSparklines", "lowFpsMode", "hudLayouts", "hudPerActivity", "hudStyle", "hudOpacity", "hudX", "hudY",
			"showLifetime", "effHudLines", "cooldownHotbar", "cooldownEverywhere", "dailiesEverywhere", "mayorEverywhere",
			"spotifyOnlyPickedIslands", "spotifyIslands");
	private static final Set<String> LOOK_KEYS = Set.of("themeBase", "accentColor", "smoothFont", "animations", "icons", "homeCards",
			"chartStyle", "showMiscItems", "menuSkill", "hiddenSkills", "pinnedPages", "sidebarRecent", "toasts", "toastSeconds", "toastMax", "toastAlsoChat");
	private static final Set<String> GOAL_KEYS = Set.of("goalsSoonestFirst", "affordList", "affordTooltip");
	private static final Set<String> ALERT_KEYS = Set.of("priceAlerts", "priceAlertsAuctions", "eventLeads", "luckChat", "luckCreatures",
			"dailiesReminder", "dailiesOff", "recapInChat", "gearWarnTitle", "rareDropToastMin", "rareDropScreenshot", "rareDropScreenshotMin");
	private static final List<String> ALERT_PREFIXES = List.of("notify", "cookie", "godPotion", "filet", "gearWarn");

	/** The section a config key belongs to, or null when it never travels. */
	public static Section sectionOf(String key) {
		if (NEVER.contains(key)) return null;
		if (HUD_KEYS.contains(key)) return Section.HUD;
		if (LOOK_KEYS.contains(key)) return Section.LOOK;
		if (GOAL_KEYS.contains(key)) return Section.GOALS;
		if (key.equals("showWaypoints") || key.startsWith("waypoint")) return Section.ROUTES;
		if (ALERT_KEYS.contains(key)) return Section.ALERTS;
		for (String p : ALERT_PREFIXES) if (key.startsWith(p)) return Section.ALERTS;
		return Section.OTHER;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Who made a file. */
	public record Meta(String version, long madeAt, String pc) {}

	/**
	 * Builds the file. {@code config} is the JSON of coaltracker.json, {@code routes} the JSON of
	 * routes.json (null when there is none).
	 */
	public static JsonObject export(JsonObject config, JsonElement routes, Meta meta) {
		JsonObject out = new JsonObject();
		out.addProperty("format", FORMAT);
		out.addProperty("formatVersion", FORMAT_VERSION);
		out.addProperty("madeBy", meta.version());
		out.addProperty("madeAt", meta.madeAt());
		if (meta.pc() != null && !meta.pc().isBlank()) out.addProperty("pc", meta.pc());
		Map<Section, JsonObject> settings = new LinkedHashMap<>();
		for (Section s : Section.values()) settings.put(s, new JsonObject());
		for (var e : config.entrySet()) {
			Section s = sectionOf(e.getKey());
			if (s != null) settings.get(s).add(e.getKey(), e.getValue().deepCopy());
		}
		JsonObject sections = new JsonObject();
		for (Section s : Section.values()) {
			JsonObject sec = new JsonObject();
			sec.add("settings", settings.get(s));
			if (s == Section.GOALS) {
				String owner = goalOwner(config);
				if (owner != null) sec.addProperty("owner", owner);
				sec.add("byProfile", goalsByProfile(config));
			}
			if (s == Section.ROUTES) {
				JsonObject r = routes != null && routes.isJsonObject() ? routes.getAsJsonObject().deepCopy() : new JsonObject();
				if (!r.has("waypoints")) r.add("waypoints", new JsonArray());
				if (!r.has("routes")) r.add("routes", new JsonArray());
				sec.add("file", r);
			}
			sections.add(s.id, sec);
		}
		out.add("sections", sections);
		return out;
	}

	public static String toText(JsonObject file) {
		return GSON.toJson(file);
	}

	/** The profile the plain {@code goals} list belongs to: goalsProfile, else the legacy profile, else null. */
	static String goalOwner(JsonObject config) {
		String g = str(config, "goalsProfile");
		return g != null ? g : str(config, "legacyProfileId");
	}

	/** Every profile's goals in one map; "" = goals of a profile not known yet. */
	static JsonObject goalsByProfile(JsonObject config) {
		JsonObject out = new JsonObject();
		if (config.has("profileGoals") && config.get("profileGoals").isJsonObject()) {
			for (var e : config.getAsJsonObject("profileGoals").entrySet()) {
				if (e.getValue().isJsonArray() && !e.getKey().isEmpty()) out.add(e.getKey(), e.getValue().deepCopy());
			}
		}
		String owner = goalOwner(config);
		JsonArray mine = config.has("goals") && config.get("goals").isJsonArray() ? config.getAsJsonArray("goals").deepCopy() : new JsonArray();
		out.add(owner == null ? "" : owner, mine);
		return out;
	}

	/** What a read file holds, for the import preview. */
	public record Preview(Meta meta, Map<Section, Integer> counts, int routes, int waypoints, int goals, int priceAlerts) {}

	/** A file that was read: its JSON and the preview, or the reason it cannot be used. */
	public record Read(JsonObject file, Preview preview, String error) {
		public boolean ok() {
			return error == null;
		}
	}

	public static Read read(String text) {
		JsonObject o;
		try {
			JsonElement e = JsonParser.parseString(text);
			if (!e.isJsonObject()) return new Read(null, null, "This is not a SkyCompanion settings file.");
			o = e.getAsJsonObject();
		} catch (Exception ex) {
			return new Read(null, null, "The file is damaged (not valid JSON).");
		}
		if (!FORMAT.equals(str(o, "format")) || !o.has("sections") || !o.get("sections").isJsonObject()) {
			return new Read(null, null, "This is not a SkyCompanion settings file.");
		}
		int fv = o.has("formatVersion") && o.get("formatVersion").isJsonPrimitive() ? o.get("formatVersion").getAsInt() : 0;
		if (fv > FORMAT_VERSION) return new Read(null, null, "This file was made by a newer SkyCompanion (" + str(o, "madeBy") + "). Update the mod on this PC first.");
		long madeAt = o.has("madeAt") && o.get("madeAt").isJsonPrimitive() ? o.get("madeAt").getAsLong() : 0;
		Meta meta = new Meta(str(o, "madeBy"), madeAt, str(o, "pc"));
		JsonObject secs = o.getAsJsonObject("sections");
		Map<Section, Integer> counts = new LinkedHashMap<>();
		for (Section s : Section.values()) {
			JsonObject sec = obj(secs, s.id);
			if (sec == null) continue;
			JsonObject st = obj(sec, "settings");
			counts.put(s, st == null ? 0 : st.size());
		}
		int routes = 0, waypoints = 0, goals = 0, alerts = 0;
		JsonObject r = obj(secs, Section.ROUTES.id);
		JsonObject rf = r == null ? null : obj(r, "file");
		if (rf != null) {
			routes = arr(rf, "routes");
			waypoints = arr(rf, "waypoints");
		}
		JsonObject g = obj(secs, Section.GOALS.id);
		JsonObject gp = g == null ? null : obj(g, "byProfile");
		if (gp != null) for (var e : gp.entrySet()) if (e.getValue().isJsonArray()) goals += e.getValue().getAsJsonArray().size();
		JsonObject a = obj(secs, Section.ALERTS.id);
		JsonObject as = a == null ? null : obj(a, "settings");
		if (as != null) alerts = arr(as, "priceAlerts");
		return new Read(o, new Preview(meta, counts, routes, waypoints, goals, alerts), null);
	}

	/** The result of an import: the new config JSON and, when routes were picked, the new routes.json. */
	public record Applied(JsonObject config, JsonObject routes, List<String> changed) {}

	/**
	 * Puts the picked sections of {@code file} over {@code config} (the JSON of this PC's coaltracker.json).
	 * Each picked section replaces this PC's values for its keys; keys the file does not have stay as they
	 * are. Keys in {@link #NEVER} are never taken from the file, even a hand-edited one.
	 */
	public static Applied apply(JsonObject config, JsonObject file, Set<Section> picked) {
		JsonObject out = config.deepCopy();
		JsonObject routes = null;
		List<String> changed = new ArrayList<>();
		JsonObject secs = obj(file, "sections");
		if (secs == null) return new Applied(out, null, changed);
		for (Section s : picked) {
			JsonObject sec = obj(secs, s.id);
			if (sec == null) continue;
			JsonObject st = obj(sec, "settings");
			if (st != null) {
				for (var e : st.entrySet()) {
					if (sectionOf(e.getKey()) != s) continue; // NEVER keys, or a key filed under another section
					out.add(e.getKey(), e.getValue().deepCopy());
				}
			}
			if (s == Section.GOALS) {
				JsonObject gp = obj(sec, "byProfile");
				if (gp != null) applyGoals(out, gp, str(sec, "owner"));
			}
			if (s == Section.ROUTES) {
				JsonObject rf = obj(sec, "file");
				if (rf != null) routes = rf.deepCopy();
			}
			changed.add(s.label);
		}
		return new Applied(out, routes, changed);
	}

	/**
	 * Replaces every profile's goals with the file's. The goals of this PC's current goal owner go to
	 * {@code goals}, the rest to {@code profileGoals}. Goals saved under "" (made before a profile was known)
	 * belong to this PC's owner. On a PC that never saw a profile, the file's owner becomes the owner.
	 */
	static void applyGoals(JsonObject config, JsonObject byProfile, String fileOwner) {
		String owner = goalOwner(config);
		JsonObject map = byProfile.deepCopy();
		if (owner == null) {
			owner = fileOwner;
			if (owner != null) config.addProperty("goalsProfile", owner);
		}
		String key = owner == null ? "" : owner;
		if (!key.isEmpty() && map.has("")) {
			JsonElement unknown = map.remove("");
			if (!map.has(key)) map.add(key, unknown);
		}
		JsonElement mine = map.remove(key);
		config.add("goals", mine != null && mine.isJsonArray() ? mine : new JsonArray());
		JsonObject others = new JsonObject();
		for (var e : map.entrySet()) if (!e.getKey().isEmpty() && e.getValue().isJsonArray()) others.add(e.getKey(), e.getValue());
		config.add("profileGoals", others);
	}

	/** Sections picked by default in the import preview: all of them. */
	public static Set<Section> all() {
		return EnumSet.allOf(Section.class);
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	private static JsonObject obj(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	private static int arr(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonArray() ? e.getAsJsonArray().size() : 0;
	}
}
