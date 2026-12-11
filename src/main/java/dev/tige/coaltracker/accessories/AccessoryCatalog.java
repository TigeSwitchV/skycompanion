package dev.tige.coaltracker.accessories;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Every SkyBlock accessory, from Hypixel's public items resource (name, rarity, soulbound flag and
 * Hypixel's own "how to get it" text) plus the upgrade families and the discontinued list from the
 * NotEnoughUpdates repo (MIT licence). Tige's request of 2026-11-22. Pure data: no game classes,
 * so it is unit tested.
 *
 * <p>The catalog file (bundled {@code coaltracker/accessory-catalog.json}, and the daily copy
 * {@code accessory-catalog.json} in the mod's data folder) keeps the trimmed source fields; on save
 * each item also gets its rendered {@code how} text for the website.
 */
public final class AccessoryCatalog {
	public static final int FORMAT = 1;
	public static final String SOURCE = "api.hypixel.net/v2/resources/skyblock/items + NotEnoughUpdates-REPO constants/misc.json (MIT)";
	private static final String[] KEEP = {"id", "name", "tier", "soulbound", "obtainment", "rift_obtainment", "origin", "requirements", "can_auction", "can_trade", "can_recombobulate"};

	/** One accessory. {@code soulbound} is "SOLO", "COOP" or null. {@code how} is plain text, possibly empty. */
	public record Accessory(String id, String name, String tier, String soulbound, String how, boolean rift, int mp, boolean canRecomb) {
		public boolean isSoulbound() { return soulbound != null; }

		/** Rarity once recombobulated, or null when it cannot be raised. */
		public String recombTier() { return canRecomb ? nextTier(tier) : null; }
	}

	private final Map<String, Accessory> byId;
	/** Lower tier -> every higher tier of its family (NEU's talisman_upgrades). */
	private final Map<String, Set<String>> upgrades;
	private final Set<String> ignored;
	private final Map<String, String> family;
	public final long hypixelLastUpdated;
	public final long fetchedAt;
	private final JsonObject raw;

	private AccessoryCatalog(Map<String, Accessory> byId, Map<String, Set<String>> upgrades, Set<String> ignored, long hypixelLastUpdated, long fetchedAt, JsonObject raw) {
		this.byId = byId;
		this.upgrades = upgrades;
		this.ignored = ignored;
		this.hypixelLastUpdated = hypixelLastUpdated;
		this.fetchedAt = fetchedAt;
		this.raw = raw;
		this.family = families(byId.keySet(), upgrades);
	}

	public Map<String, Accessory> all() { return Collections.unmodifiableMap(byId); }
	public Accessory get(String id) { return byId.get(id); }
	public boolean contains(String id) { return byId.containsKey(id); }
	public boolean discontinued(String id) { return ignored.contains(id); }
	/** Higher tiers of {@code id}'s family (empty for the top tier or a standalone accessory). */
	public Set<String> higher(String id) { return upgrades.getOrDefault(id, Set.of()); }
	/** A key shared by every tier of one family. */
	public String family(String id) { return family.getOrDefault(id, id); }
	public int size() { return byId.size(); }

	// ---- Magical Power -----------------------------------------------------------------------------

	/** Accessory Power (called Magical Power before SkyBlock 0.27.3) of one accessory of this rarity. Since 0.27.3 the Rift Prism sits in the bag like any other accessory (3.69.0). */
	public static int magicalPower(String id, String tier) {
		if ("HEGEMONY_ARTIFACT".equals(id)) return 2 * magicalPower("", tier); // counts its rarity twice
		if (tier == null) return 0;
		return switch (tier) {
			case "COMMON", "SPECIAL" -> 3;
			case "UNCOMMON", "VERY_SPECIAL" -> 5;
			case "RARE" -> 8;
			case "EPIC" -> 12;
			case "LEGENDARY" -> 16;
			case "MYTHIC", "SUPREME" -> 22;
			case "DIVINE" -> 28;
			default -> 0;
		};
	}

	/** The rarity a Recombobulator 3000 raises this one to, or null at the top. */
	public static String nextTier(String tier) {
		if (tier == null) return null;
		return switch (tier) {
			case "COMMON" -> "UNCOMMON";
			case "UNCOMMON" -> "RARE";
			case "RARE" -> "EPIC";
			case "EPIC" -> "LEGENDARY";
			case "LEGENDARY" -> "MYTHIC";
			case "MYTHIC" -> "DIVINE";
			case "SPECIAL" -> "VERY_SPECIAL";
			default -> null;
		};
	}

	// ---- reading -----------------------------------------------------------------------------------

	public static AccessoryCatalog parse(String json) {
		return parse(JsonParser.parseString(json).getAsJsonObject());
	}

	public static AccessoryCatalog parse(JsonObject root) {
		Map<String, String> names = new HashMap<>();
		if (root.has("names")) for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("names").entrySet()) names.put(e.getKey(), e.getValue().getAsString());
		JsonArray items = root.getAsJsonArray("items");
		for (JsonElement e : items) {
			JsonObject o = e.getAsJsonObject();
			names.put(str(o, "id"), str(o, "name"));
		}
		Map<String, Accessory> byId = new LinkedHashMap<>();
		for (JsonElement e : items) {
			JsonObject o = e.getAsJsonObject();
			String id = str(o, "id");
			if (id == null || id.isEmpty() || id.contains("PLEASE_IGNORE")) continue; // Hypixel's TEST_BUCKET_PLEASE_IGNORE test item
			String tier = str(o, "tier");
			if (tier == null) tier = "COMMON"; // Hypixel leaves the field out for Common items
			byId.put(id, new Accessory(id, TextFormat.strip(nz(str(o, "name"), id)), tier, str(o, "soulbound"), how(o, names),
					"RIFT".equals(str(o, "origin")), magicalPower(id, tier),
					!(o.has("can_recombobulate") && !o.get("can_recombobulate").getAsBoolean())));
		}
		Map<String, Set<String>> upgrades = new HashMap<>();
		if (root.has("upgrades")) for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("upgrades").entrySet()) {
			Set<String> up = new HashSet<>();
			for (JsonElement u : e.getValue().getAsJsonArray()) up.add(u.getAsString());
			upgrades.put(e.getKey(), up);
		}
		upgrades = complete(byId, upgrades);
		Set<String> ignored = new HashSet<>();
		if (root.has("ignored")) for (JsonElement e : root.getAsJsonArray("ignored")) ignored.add(e.getAsString());
		return new AccessoryCatalog(byId, upgrades, ignored, lng(root, "hypixelLastUpdated"), lng(root, "fetchedAt"), root);
	}

	/**
	 * Builds the catalog file's contents from the two downloaded sources: Hypixel's full items resource
	 * (about 5 MB, all items) and NEU's misc.json. Keeps only accessories and the names their text refers to.
	 */
	public static JsonObject trim(String hypixelItems, String neuMisc, long now) {
		JsonObject src = JsonParser.parseString(hypixelItems).getAsJsonObject();
		if (src.has("success") && !src.get("success").getAsBoolean()) throw new IllegalStateException("Hypixel items resource reported failure");
		JsonObject misc = JsonParser.parseString(neuMisc).getAsJsonObject();
		Map<String, String> allNames = new HashMap<>();
		JsonArray acc = new JsonArray();
		Set<String> refs = new HashSet<>();
		Set<String> accIds = new HashSet<>();
		Pattern ref = Pattern.compile("\\{(?:item|recipe_unlock):([A-Z0-9_]+)");
		for (JsonElement e : src.getAsJsonArray("items")) {
			JsonObject o = e.getAsJsonObject();
			String id = str(o, "id");
			if (id == null) continue;
			allNames.put(id, nz(str(o, "name"), id));
			if (!"ACCESSORY".equals(str(o, "category"))) continue;
			JsonObject t = new JsonObject();
			for (String k : KEEP) if (o.has(k)) t.add(k, o.get(k));
			acc.add(t);
			accIds.add(id);
			for (String f : new String[]{"obtainment", "rift_obtainment"}) {
				Matcher m = ref.matcher(nz(str(o, f), ""));
				while (m.find()) refs.add(m.group(1));
			}
		}
		if (acc.isEmpty()) throw new IllegalStateException("No accessories in the Hypixel items resource");
		JsonObject names = new JsonObject();
		refs.stream().sorted().filter(r -> !accIds.contains(r) && allNames.containsKey(r)).forEach(r -> names.addProperty(r, allNames.get(r)));
		JsonObject out = new JsonObject();
		out.addProperty("formatVersion", FORMAT);
		out.addProperty("source", SOURCE);
		out.addProperty("hypixelLastUpdated", lng(src, "lastUpdated"));
		out.addProperty("fetchedAt", now);
		out.add("items", acc);
		out.add("names", names);
		out.add("upgrades", misc.has("talisman_upgrades") ? misc.getAsJsonObject("talisman_upgrades") : new JsonObject());
		out.add("ignored", misc.has("ignored_talisman") ? misc.getAsJsonArray("ignored_talisman") : new JsonArray());
		return out;
	}

	/** The catalog file to save: the source fields plus each item's rendered {@code how}, rarity colour-free name and MP. */
	public String toCacheJson() {
		JsonObject copy = raw.deepCopy();
		for (JsonElement e : copy.getAsJsonArray("items")) {
			JsonObject o = e.getAsJsonObject();
			Accessory a = byId.get(str(o, "id"));
			if (a == null) continue;
			o.addProperty("how", a.how());
			o.addProperty("mp", a.mp());
		}
		return copy.toString();
	}

	// ---- how-to-get text ---------------------------------------------------------------------------

	private static final Map<String, String> SLAYER = Map.of("zombie", "Revenant", "spider", "Tarantula", "wolf", "Sven",
			"enderman", "Voidgloom", "blaze", "Inferno", "vampire", "Riftstalker");

	static String how(JsonObject o, Map<String, String> names) {
		StringBuilder sb = new StringBuilder();
		String ob = str(o, "obtainment");
		if (ob != null) sb.append(TextFormat.render(ob, names, str(o, "id")));
		String rift = str(o, "rift_obtainment");
		if (rift != null) {
			String r = TextFormat.render(rift, names, str(o, "id"));
			if (!r.equals(sb.toString())) {
				if (!sb.isEmpty()) sb.append(' ');
				sb.append("In the Rift: ").append(r);
			}
		}
		if (o.has("requirements")) {
			List<String> req = new ArrayList<>();
			for (JsonElement e : o.getAsJsonArray("requirements")) {
				JsonObject r = e.getAsJsonObject();
				String type = nz(str(r, "type"), "");
				switch (type) {
					case "SLAYER" -> req.add(SLAYER.getOrDefault(nz(str(r, "slayer_boss_type"), ""), TextFormat.title(nz(str(r, "slayer_boss_type"), ""))) + " Slayer " + lng(r, "level"));
					case "HEART_OF_THE_MOUNTAIN" -> req.add("Heart of the Mountain tier " + lng(r, "tier"));
					case "TROPHY_FISHING" -> req.add(TextFormat.title(nz(str(r, "reward"), "")) + " " + TextFormat.title(nz(str(r, "trophy_type"), "")) + " trophy fish");
					case "SKILL" -> req.add(TextFormat.title(nz(str(r, "skill"), "")) + " " + lng(r, "level"));
					case "COLLECTION" -> req.add(TextFormat.title(nz(str(r, "collection"), "")) + " collection " + lng(r, "tier"));
					case "DUNGEON_SKILL" -> req.add("Catacombs " + lng(r, "level"));
					default -> { }
				}
			}
			if (!req.isEmpty()) {
				if (!sb.isEmpty()) sb.append(' ');
				sb.append("Needs ").append(String.join(", ", req)).append('.');
			}
		}
		return sb.toString().replaceAll("\\s+", " ").trim();
	}

	// ---- filling gaps in NEU's upgrade list (4.0.0-beta.13) -----------------------------------------

	/** Name ladder of the usual tiers: X_TALISMAN, X_RING, X_ARTIFACT, X_RELIC, X_HEIRLOOM. */
	private static final Pattern LADDER = Pattern.compile("(.+)_(TALISMAN|RING|ARTIFACT|RELIC|HEIRLOOM)");
	private static final List<String> LADDER_STEPS = List.of("TALISMAN", "RING", "ARTIFACT", "RELIC", "HEIRLOOM");

	/**
	 * NEU's talisman_upgrades misses newer families (Fish Affinity, Haste Talisman, Wolf Artifact, Bingo, Pesthunter Artifact to Relic)
	 * and does not always list every higher tier (A to B and B to C but not A to C). Without the links each tier looked like its own
	 * accessory: "Max tier only" listed several tiers, and lower tiers of an owned one showed as missing (Tige, 2026-12-11).
	 * Adds: (1) links between ids that share a stem along the name ladder, only when Hypixel's rarity rises at every step;
	 * (2) every tier reachable through the links (transitive closure). Mirrored by the website's {@code completeUpgrades}.
	 */
	static Map<String, Set<String>> complete(Map<String, Accessory> byId, Map<String, Set<String>> upgrades) {
		Map<String, Set<String>> out = new HashMap<>();
		for (Map.Entry<String, Set<String>> e : upgrades.entrySet()) out.put(e.getKey(), new HashSet<>(e.getValue()));
		Map<String, String[]> stems = new HashMap<>();
		for (String id : byId.keySet()) {
			Matcher m = LADDER.matcher(id);
			if (!m.matches()) continue;
			stems.computeIfAbsent(m.group(1), k -> new String[LADDER_STEPS.size()])[LADDER_STEPS.indexOf(m.group(2))] = id;
		}
		for (String[] row : stems.values()) {
			List<String> ids = new ArrayList<>();
			for (String id : row) if (id != null) ids.add(id);
			if (ids.size() < 2) continue;
			boolean rising = true;
			for (int i = 1; i < ids.size(); i++) if (byId.get(ids.get(i)).mp() <= byId.get(ids.get(i - 1)).mp()) rising = false;
			if (!rising) continue;
			for (int i = 0; i < ids.size() - 1; i++) out.computeIfAbsent(ids.get(i), k -> new HashSet<>()).addAll(ids.subList(i + 1, ids.size()));
		}
		Map<String, Set<String>> closed = new HashMap<>();
		for (String id : out.keySet()) {
			Set<String> seen = new HashSet<>();
			List<String> todo = new ArrayList<>(out.get(id));
			while (!todo.isEmpty()) {
				String x = todo.remove(todo.size() - 1);
				if (!seen.add(x)) continue;
				todo.addAll(out.getOrDefault(x, Set.of()));
			}
			seen.remove(id);
			if (!seen.isEmpty()) closed.put(id, seen);
		}
		return closed;
	}

	// ---- families ----------------------------------------------------------------------------------

	/** Union-find over the upgrade links: every tier of a family gets the same key (its lowest id alphabetically). */
	static Map<String, String> families(Set<String> ids, Map<String, Set<String>> upgrades) {
		Map<String, String> parent = new HashMap<>();
		for (String id : ids) parent.put(id, id);
		for (Map.Entry<String, Set<String>> e : upgrades.entrySet()) {
			parent.putIfAbsent(e.getKey(), e.getKey());
			for (String u : e.getValue()) {
				parent.putIfAbsent(u, u);
				String a = find(parent, e.getKey()), b = find(parent, u);
				if (!a.equals(b)) {
					if (a.compareTo(b) < 0) parent.put(b, a);
					else parent.put(a, b);
				}
			}
		}
		Map<String, String> out = new HashMap<>();
		for (String id : parent.keySet()) out.put(id, find(parent, id));
		return out;
	}

	private static String find(Map<String, String> parent, String x) {
		String p = parent.get(x);
		while (!p.equals(x)) {
			String gp = parent.get(p);
			parent.put(x, gp);
			x = p;
			p = gp;
		}
		return x;
	}

	// ---- json helpers ------------------------------------------------------------------------------

	static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
	}

	static long lng(JsonObject o, String k) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static String nz(String s, String d) {
		return s == null ? d : s;
	}

	public static String tierColor(String tier) {
		if (tier == null) return "§7";
		return switch (tier.toUpperCase(Locale.ROOT)) {
			case "COMMON" -> "§f";
			case "UNCOMMON" -> "§a";
			case "RARE" -> "§9";
			case "EPIC" -> "§5";
			case "LEGENDARY" -> "§6";
			case "MYTHIC" -> "§d";
			case "DIVINE", "SUPREME" -> "§b";
			case "SPECIAL", "VERY_SPECIAL" -> "§c";
			default -> "§7";
		};
	}
}
