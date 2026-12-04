package dev.tige.coaltracker.itemlist;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Every SkyBlock item from the NotEnoughUpdates repo (MIT licence, github.com/NotEnoughUpdates/
 * NotEnoughUpdates-REPO), with recipe and usage lookups (3.21.0, Tige's request of 2026-11-27).
 * Pure data, no game classes, so it is unit tested. The repo is read from the zip GitHub serves
 * (one {@code items/<ID>.json} per item) or, for tests and previews, from a folder.
 */
public final class ItemRepo {
	private final Map<String, RepoItem> items;
	private final List<RepoItem> listed;
	private final Map<String, List<Recipe>> made = new HashMap<>();
	private final Map<String, List<Recipe>> used = new HashMap<>();
	/** Which file each recipe came from (the NPC that sells it, the mob that drops it). */
	private final Map<Recipe, String> owner = new java.util.IdentityHashMap<>();
	public final String version;
	public final int unreadable;

	private ItemRepo(Map<String, RepoItem> items, String version, int unreadable) {
		this.items = items;
		this.version = version;
		this.unreadable = unreadable;
		List<RepoItem> l = new ArrayList<>();
		for (RepoItem it : items.values()) {
			if (!it.hidden()) l.add(it);
			for (Recipe r : it.recipes()) {
				owner.put(r, it.id());
				for (String o : r.outputs()) made.computeIfAbsent(o, k -> new ArrayList<>()).add(r);
				for (String in : r.inputs()) used.computeIfAbsent(in, k -> new ArrayList<>()).add(r);
			}
		}
		l.sort((a, b) -> a.plain().compareToIgnoreCase(b.plain()));
		this.listed = Collections.unmodifiableList(l);
	}

	public static final ItemRepo EMPTY = new ItemRepo(Map.of(), "", 0);

	public RepoItem get(String id) { return id == null ? null : items.get(id); }
	public int size() { return listed.size(); }
	/** Items shown in the list, by name (NPCs and mobs left out). */
	public List<RepoItem> listed() { return listed; }
	public Collection<RepoItem> all() { return items.values(); }
	/** Ways to get this item. */
	public List<Recipe> recipesFor(String id) { return made.getOrDefault(id, List.of()); }
	/** Recipes this item is used in. */
	public List<Recipe> usagesOf(String id) { return used.getOrDefault(id, List.of()); }
	/** Repo id of the item file a recipe came from. */
	public String ownerOf(Recipe r) { return owner.get(r); }

	// ---- loading -----------------------------------------------------------------------------------

	private static final Pattern ZIP_ITEM = Pattern.compile("^(?:[^/]+/)?items/([^/]+)\\.json$");

	/** Reads the repo zip as GitHub serves it ("NotEnoughUpdates-REPO-&lt;sha&gt;/items/X.json"). */
	public static ItemRepo fromZip(InputStream zip, String version) throws IOException {
		Map<String, String> files = new LinkedHashMap<>();
		try (ZipInputStream in = new ZipInputStream(zip)) {
			ZipEntry e;
			while ((e = in.getNextEntry()) != null) {
				if (e.isDirectory()) continue;
				Matcher m = ZIP_ITEM.matcher(e.getName());
				if (m.matches()) files.put(m.group(1), new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
		return parse(files, version);
	}

	/** Reads a folder with an {@code items} folder in it (tests and previews). */
	public static ItemRepo fromFolder(Path dir, String version) throws IOException {
		Path itemsDir = Files.isDirectory(dir.resolve("items")) ? dir.resolve("items") : dir;
		Map<String, String> files = new LinkedHashMap<>();
		try (Stream<Path> s = Files.list(itemsDir)) {
			for (Path p : (Iterable<Path>) s::iterator) {
				String n = p.getFileName().toString();
				if (n.endsWith(".json")) files.put(n.substring(0, n.length() - 5), Files.readString(p));
			}
		}
		return parse(files, version);
	}

	/** File name (without .json) to file contents. */
	public static ItemRepo parse(Map<String, String> files, String version) {
		Map<String, RepoItem> items = new LinkedHashMap<>();
		int bad = 0;
		for (Map.Entry<String, String> f : files.entrySet()) {
			try {
				JsonElement el = JsonParser.parseString(f.getValue());
				if (!el.isJsonObject()) {
					bad++;
					continue;
				}
				RepoItem it = item(el.getAsJsonObject(), f.getKey());
				if (it == null) bad++;
				else items.put(it.id(), it);
			} catch (RuntimeException e) {
				bad++;
			}
		}
		return new ItemRepo(items, version, bad);
	}

	// ---- one item ----------------------------------------------------------------------------------

	private static final Pattern MODEL = Pattern.compile("ItemModel:\"([^\"]+)\"");
	private static final Pattern TEXTURE = Pattern.compile("Value:\"([A-Za-z0-9+/=]+)\"");
	private static final Pattern COLOR = Pattern.compile("[{,]color:(\\d+)");
	private static final Pattern GLINT = Pattern.compile("[{,]ench:\\[");
	private static final Pattern HIDDEN_ID = Pattern.compile("_(NPC|MONSTER|MINIBOSS|BOSS|ANIMAL|SEA_CREATURE|MOB)$");
	private static final Pattern HIDDEN_NAME = Pattern.compile("\\((NPC|Monster|Miniboss|Boss|Animal|Sea Creature|Mob|Rift NPC)\\)$");
	private static final Pattern MINION = Pattern.compile("_GENERATOR_\\d+$");

	static RepoItem item(JsonObject o, String fileName) {
		String id = str(o, "internalname");
		if (id.isEmpty()) id = fileName.replace('-', ':');
		String name = str(o, "displayname");
		if (name.isEmpty()) return null;
		List<String> lore = new ArrayList<>();
		if (o.get("lore") instanceof JsonArray la) for (JsonElement e : la) lore.add(e.isJsonPrimitive() ? e.getAsString() : "");
		String nbt = str(o, "nbttag");
		boolean pet = nbt.contains("petInfo");
		name = name.replace("{LVL}", "100");
		String plain = strip(name).trim();

		String legacy = str(o, "itemid");
		if (legacy.startsWith("minecraft:")) legacy = legacy.substring(10);
		int damage = o.has("damage") && o.get("damage").isJsonPrimitive() ? o.get("damage").getAsInt() : 0;
		String model = find(MODEL, nbt);
		String texture = nbt.contains("SkullOwner") ? find(TEXTURE, nbt) : null;
		String col = find(COLOR, nbt);
		int color = -1;
		if (col != null) {
			try {
				color = Integer.parseInt(col);
			} catch (NumberFormatException ignored) {
			}
		}
		boolean glint = GLINT.matcher(nbt).find();

		String wiki = null;
		if (o.get("info") instanceof JsonArray info) for (JsonElement e : info) {
			String u = e.isJsonPrimitive() ? e.getAsString() : "";
			if (u.startsWith("https://")) {
				if (wiki == null || u.contains("hypixelskyblock.minecraft.wiki")) wiki = u;
			}
		}

		String[] rt = rarityAndType(lore);
		String rarity = rt[0], type = rt[1];
		RepoItem.Category cat;
		int semi = id.indexOf(';');
		if (pet) {
			cat = RepoItem.Category.PET;
			if (semi > 0) {
				try {
					int t = Integer.parseInt(id.substring(semi + 1));
					if (t >= 0 && t <= 5) rarity = RepoItem.RARITIES.get(t);
				} catch (NumberFormatException ignored) {
				}
			}
		} else if (legacy.equals("enchanted_book") && semi > 0) cat = RepoItem.Category.BOOK;
		else if (MINION.matcher(id).find()) cat = RepoItem.Category.MINION;
		else cat = category(type);

		boolean hidden = HIDDEN_ID.matcher(id).find() || HIDDEN_NAME.matcher(plain).find();
		boolean cosmetic = cosmetic(type, lore);
		String where = "";
		if (o.has("x") && o.has("z")) {
			String island = str(o, "island");
			where = (island.isEmpty() ? "" : islandName(island) + " ") + (long) num(o, "x") + ", " + (long) num(o, "y") + ", " + (long) num(o, "z");
		}

		StringBuilder search = new StringBuilder(plain.toLowerCase(Locale.ROOT));
		for (String l : lore) search.append('\n').append(strip(l).toLowerCase(Locale.ROOT));

		List<Recipe> recipes = new ArrayList<>();
		String self = id;
		if (o.get("recipes") instanceof JsonArray ra) for (JsonElement e : ra) {
			if (!(e instanceof JsonObject r)) continue;
			try {
				Recipe rec = recipe(r, self, plain, str(o, "crafttext"));
				if (rec != null) recipes.add(rec);
			} catch (RuntimeException ignored) {
				// one odd recipe does not lose the item
			}
		}
		// Older files keep their crafting grid in "recipe"; newer ones repeat it in "recipes".
		if (o.get("recipe") instanceof JsonObject old && recipes.stream().noneMatch(r -> r instanceof Recipe.Crafting)) {
			Recipe r = crafting(old, self, str(o, "crafttext"));
			if (r != null) recipes.add(0, r);
		}
		return new RepoItem(id, name, plain, List.copyOf(lore), search.toString(), legacy, damage, model, texture, color, glint,
				wiki, str(o, "crafttext"), rarity, type, cat, hidden, cosmetic, where, List.copyOf(recipes));
	}

	static Recipe recipe(JsonObject r, String self, String selfName, String craftText) {
		String type = str(r, "type");
		switch (type) {
			case "", "crafting" -> {
				return crafting(r, self, craftText);
			}
			case "forge" -> {
				List<Recipe.Ingredient> in = new ArrayList<>();
				if (r.get("inputs") instanceof JsonArray a) for (JsonElement e : a) addIf(in, Recipe.Ingredient.parse(e.getAsString()));
				String out = str(r, "overrideOutputId");
				return new Recipe.Forge(List.copyOf(in), out.isEmpty() ? self : out, Math.max(1, (int) num(r, "count")), (long) num(r, "duration"));
			}
			case "npc_shop" -> {
				List<Recipe.Ingredient> cost = new ArrayList<>();
				if (r.get("cost") instanceof JsonArray a) for (JsonElement e : a) addIf(cost, Recipe.Ingredient.parse(e.getAsString()));
				Recipe.Ingredient res = Recipe.Ingredient.parse(str(r, "result"));
				return res == null ? null : new Recipe.Shop(self, List.copyOf(cost), res);
			}
			case "trade" -> {
				Recipe.Ingredient cost = Recipe.Ingredient.parse(str(r, "cost"));
				Recipe.Ingredient res = Recipe.Ingredient.parse(str(r, "result"));
				if (res == null) res = new Recipe.Ingredient(self, 1);
				return cost == null ? null : new Recipe.Trade(cost, res);
			}
			case "drops" -> {
				List<Recipe.Drop> drops = new ArrayList<>();
				if (r.get("drops") instanceof JsonArray a) for (JsonElement e : a) {
					if (!(e instanceof JsonObject d)) continue;
					Recipe.Ingredient it = Recipe.Ingredient.parse(str(d, "id"));
					if (it == null) continue;
					List<String> extra = new ArrayList<>();
					if (d.get("extra") instanceof JsonArray x) for (JsonElement l : x) extra.add(l.getAsString());
					drops.add(new Recipe.Drop(it, str(d, "chance"), List.copyOf(extra)));
				}
				String mobName = strip(str(r, "name")).trim();
				return new Recipe.Drops(self, mobName.isEmpty() ? selfName : mobName, (int) num(r, "level"), List.copyOf(drops),
						(int) num(r, "coins"), (int) num(r, "combat_xp"));
			}
			case "katgrade" -> {
				List<Recipe.Ingredient> items = new ArrayList<>();
				if (r.get("items") instanceof JsonArray a) for (JsonElement e : a) addIf(items, Recipe.Ingredient.parse(e.getAsString()));
				String in = str(r, "input"), out = str(r, "output");
				if (in.isEmpty() || out.isEmpty()) return null;
				return new Recipe.Kat(in, out, List.copyOf(items), (long) num(r, "coins"), (long) num(r, "time"));
			}
			default -> {
				return null;
			}
		}
	}

	private static final String[] CELLS = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};

	static Recipe crafting(JsonObject r, String self, String craftText) {
		List<Recipe.Ingredient> grid = new ArrayList<>(9);
		boolean any = false;
		for (String c : CELLS) {
			Recipe.Ingredient i = Recipe.Ingredient.parse(str(r, c));
			grid.add(i);
			any |= i != null;
		}
		if (!any) return null;
		String out = str(r, "overrideOutputId");
		int count = r.has("count") ? Math.max(1, (int) num(r, "count")) : 1;
		return new Recipe.Crafting(Collections.unmodifiableList(grid), out.isEmpty() ? self : out, count, craftText);
	}

	// ---- rarity and type ---------------------------------------------------------------------------

	/** {rarity, type} from the item's rarity line ("§6§lLEGENDARY ACCESSORY", "§d§l§ka§r §d§lMYTHIC DRILL §ka"). */
	static String[] rarityAndType(List<String> lore) {
		for (int i = lore.size() - 1; i >= 0 && i >= lore.size() - 3; i--) {
			String raw = lore.get(i);
			// Obfuscated "a" decorations around recombobulated rarities.
			String line = strip(raw.replaceAll("§k.", "")).trim();
			if (line.isEmpty()) continue;
			String[] w = line.split("\\s+");
			int start = 0;
			String rarity = null;
			if (w.length >= 2 && w[0].equals("VERY") && w[1].equals("SPECIAL")) {
				rarity = "VERY_SPECIAL";
				start = 2;
			} else if (RepoItem.RARITIES.contains(w[0])) {
				rarity = w[0];
				start = 1;
			}
			if (rarity == null) continue;
			StringBuilder t = new StringBuilder();
			for (int k = start; k < w.length; k++) {
				if (!w[k].equals(w[k].toUpperCase(Locale.ROOT))) break;
				if (t.length() > 0) t.append(' ');
				t.append(w[k]);
			}
			return new String[]{rarity, t.toString()};
		}
		return new String[]{"", ""};
	}

	/** Skins and pet skins ("... COSMETIC"), dyes ("... DYE") and furniture ("Furniture" / "... Cosmetic" in the first lore lines). */
	static boolean cosmetic(String type, List<String> lore) {
		if (type.equals("COSMETIC") || type.equals("DYE")) return true;
		for (int i = 0; i < lore.size() && i < 2; i++) {
			String l = strip(lore.get(i)).trim();
			if (l.equals("Furniture") || l.endsWith(" Cosmetic") || l.equals("Cosmetic")) return true;
		}
		return false;
	}

	static RepoItem.Category category(String type) {
		String t = type.startsWith("DUNGEON ") ? type.substring(8) : type;
		return switch (t) {
			case "SWORD", "LONGSWORD", "BOW", "SHORTBOW", "WAND", "FISHING WEAPON", "DEPLOYABLE" -> t.equals("DEPLOYABLE") ? RepoItem.Category.OTHER : RepoItem.Category.WEAPON;
			case "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "NECKLACE", "CLOAK", "BELT", "GLOVES", "BRACELET", "CARNIVAL MASK" -> RepoItem.Category.ARMOR;
			case "PICKAXE", "DRILL", "AXE", "HOE", "SHOVEL", "SHEARS", "FISHING ROD", "GAUNTLET", "CHISEL", "LASSO", "VACUUM" -> RepoItem.Category.TOOL;
			case "ACCESSORY", "HATCESSORY" -> RepoItem.Category.ACCESSORY;
			default -> RepoItem.Category.OTHER;
		};
	}

	private static String islandName(String island) {
		return switch (island) {
			case "hub" -> "Hub";
			case "mining_3" -> "Dwarven Mines";
			case "crystal_hollows" -> "Crystal Hollows";
			case "mining_1" -> "Gold Mine";
			case "mining_2" -> "Deep Caverns";
			case "combat_1" -> "Spider's Den";
			case "combat_3" -> "The End";
			case "crimson_isle" -> "Crimson Isle";
			case "foraging_1" -> "The Park";
			case "farming_1" -> "The Barn";
			case "dungeon_hub" -> "Dungeon Hub";
			case "garden" -> "Garden";
			case "rift" -> "The Rift";
			case "fishing_1" -> "Backwater Bayou";
			case "foraging_2" -> "Galatea";
			default -> island.replace('_', ' ');
		};
	}

	// ---- helpers -----------------------------------------------------------------------------------

	static String strip(String s) {
		return s == null ? "" : s.replaceAll("§.", "");
	}

	private static String find(Pattern p, String s) {
		Matcher m = p.matcher(s);
		return m.find() ? m.group(1) : null;
	}

	private static void addIf(List<Recipe.Ingredient> l, Recipe.Ingredient i) {
		if (i != null) l.add(i);
	}

	static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	static double num(JsonObject o, String k) {
		JsonElement e = o.get(k);
		if (e == null || !e.isJsonPrimitive()) return 0;
		try {
			return e.getAsDouble();
		} catch (NumberFormatException ex) {
			return 0;
		}
	}
}
