package dev.tige.coaltracker.dungeons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One dungeon run (3.37.0): floor, result, XP, the chests bought for it (in the end room or later at
 * Croesus) and what was used up during it. Stored in dungeon-runs.json and in the session file's
 * "dungeons" part. Fields are add-only: never rename one.
 */
public final class DungeonRun {
	/** Entry time in ms; also the run's id. */
	public long id;
	public String profile;
	public DungeonText.Floor floor;
	/** When the run timer began (Mort's line or the sidebar timer), 0 if never seen. */
	public long startedAt;
	/** When the score line came, or when the dungeon was left without one. */
	public long endedAt;
	/** The score line was seen: the run reached its end summary. */
	public boolean finished;
	/** The "Defeated ... in mm:ss" line was seen. */
	public boolean bossKilled;
	/** Run time from the Defeated line (Hypixel's own timer), else 0. */
	public long bossMs;
	public int score = -1;
	public String grade;
	public int deaths, ownDeaths;
	public double cataXp, classXp;
	public String className;
	public double secretsPct = -1;
	public int crypts = -1;
	public final List<ChestBuy> chests = new ArrayList<>();
	/** Items used up during the run, by name, and what they cost. */
	public final Map<String, Long> consumed = new LinkedHashMap<>();
	public double consumedCost;

	/** One chest bought for this run. */
	public static final class ChestBuy {
		public DungeonText.Chest chest;
		public long at;
		public boolean croesus;
		public long coinCost;
		public double keyCost;
		public int kismets;
		public double kismetCost;
		public double value;
		public final List<Item> items = new ArrayList<>();

		public double cost() {
			return coinCost + keyCost + kismetCost;
		}

		public double profit() {
			return value - cost();
		}
	}

	/** One reward: name shown, how many, its value when bought (0 = no price found). */
	public record Item(String name, long count, double value) {}

	public DungeonRun(long id, DungeonText.Floor floor) {
		this.id = id;
		this.floor = floor;
	}

	/** Run time: Hypixel's boss line, else start to end, else 0. */
	public long runMs() {
		if (bossMs > 0) return bossMs;
		if (startedAt > 0 && endedAt > startedAt) return endedAt - startedAt;
		return 0;
	}

	public double lootValue() {
		double v = 0;
		for (ChestBuy c : chests) v += c.value;
		return v;
	}

	public double chestCost() {
		double v = 0;
		for (ChestBuy c : chests) v += c.coinCost + c.keyCost;
		return v;
	}

	public double kismetCost() {
		double v = 0;
		for (ChestBuy c : chests) v += c.kismetCost;
		return v;
	}

	public double costs() {
		return chestCost() + kismetCost() + consumedCost;
	}

	public double profit() {
		return lootValue() - costs();
	}

	public boolean hasChest(DungeonText.Chest c) {
		for (ChestBuy b : chests) if (b.chest == c) return true;
		return false;
	}

	public boolean sPlus() {
		return "S+".equals(grade);
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		if (profile != null) o.addProperty("profile", profile);
		if (floor != null) o.addProperty("floor", floor.key());
		o.addProperty("startedAt", startedAt);
		o.addProperty("endedAt", endedAt);
		o.addProperty("finished", finished);
		o.addProperty("bossKilled", bossKilled);
		o.addProperty("runMs", runMs());
		if (score >= 0) o.addProperty("score", score);
		if (grade != null) o.addProperty("grade", grade);
		o.addProperty("deaths", deaths);
		o.addProperty("ownDeaths", ownDeaths);
		o.addProperty("cataXp", Math.round(cataXp));
		if (className != null) o.addProperty("class", className);
		o.addProperty("classXp", Math.round(classXp));
		if (secretsPct >= 0) o.addProperty("secretsPct", secretsPct);
		if (crypts >= 0) o.addProperty("crypts", crypts);
		JsonArray ch = new JsonArray();
		for (ChestBuy c : chests) {
			JsonObject j = new JsonObject();
			j.addProperty("chest", c.chest == null ? "?" : c.chest.name);
			j.addProperty("at", c.at);
			j.addProperty("croesus", c.croesus);
			j.addProperty("coinCost", c.coinCost);
			if (c.keyCost > 0) j.addProperty("keyCost", Math.round(c.keyCost));
			if (c.kismets > 0) {
				j.addProperty("kismets", c.kismets);
				j.addProperty("kismetCost", Math.round(c.kismetCost));
			}
			j.addProperty("value", Math.round(c.value));
			JsonArray it = new JsonArray();
			for (Item i : c.items) {
				JsonObject x = new JsonObject();
				x.addProperty("name", i.name());
				x.addProperty("count", i.count());
				x.addProperty("value", Math.round(i.value()));
				it.add(x);
			}
			j.add("items", it);
			ch.add(j);
		}
		o.add("chests", ch);
		JsonObject co = new JsonObject();
		for (var e : consumed.entrySet()) co.addProperty(e.getKey(), e.getValue());
		o.add("consumed", co);
		o.addProperty("consumedCost", Math.round(consumedCost));
		o.addProperty("lootValue", Math.round(lootValue()));
		o.addProperty("costs", Math.round(costs()));
		o.addProperty("profit", Math.round(profit()));
		return o;
	}

	public static DungeonRun fromJson(JsonObject o) {
		if (o == null || !o.has("id")) return null;
		DungeonRun r = new DungeonRun(o.get("id").getAsLong(), DungeonText.Floor.of(str(o, "floor")));
		r.profile = str(o, "profile");
		r.startedAt = num(o, "startedAt");
		r.endedAt = num(o, "endedAt");
		r.finished = bool(o, "finished");
		r.bossKilled = bool(o, "bossKilled");
		if (r.bossKilled) r.bossMs = num(o, "runMs");
		r.score = o.has("score") ? (int) num(o, "score") : -1;
		r.grade = str(o, "grade");
		r.deaths = (int) num(o, "deaths");
		r.ownDeaths = (int) num(o, "ownDeaths");
		r.cataXp = num(o, "cataXp");
		r.className = str(o, "class");
		r.classXp = num(o, "classXp");
		r.secretsPct = o.has("secretsPct") ? o.get("secretsPct").getAsDouble() : -1;
		r.crypts = o.has("crypts") ? (int) num(o, "crypts") : -1;
		if (o.has("chests") && o.get("chests").isJsonArray()) for (JsonElement e : o.getAsJsonArray("chests")) {
			if (!e.isJsonObject()) continue;
			JsonObject j = e.getAsJsonObject();
			ChestBuy c = new ChestBuy();
			c.chest = DungeonText.Chest.of(str(j, "chest"));
			c.at = num(j, "at");
			c.croesus = bool(j, "croesus");
			c.coinCost = num(j, "coinCost");
			c.keyCost = num(j, "keyCost");
			c.kismets = (int) num(j, "kismets");
			c.kismetCost = num(j, "kismetCost");
			c.value = num(j, "value");
			if (j.has("items") && j.get("items").isJsonArray()) for (JsonElement ie : j.getAsJsonArray("items")) {
				if (!ie.isJsonObject()) continue;
				JsonObject x = ie.getAsJsonObject();
				c.items.add(new Item(str(x, "name"), num(x, "count"), num(x, "value")));
			}
			r.chests.add(c);
		}
		if (o.has("consumed") && o.get("consumed").isJsonObject())
			for (var e : o.getAsJsonObject("consumed").entrySet()) if (e.getValue().isJsonPrimitive()) r.consumed.put(e.getKey(), e.getValue().getAsLong());
		r.consumedCost = num(o, "consumedCost");
		return r;
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
	}

	private static long num(JsonObject o, String k) {
		try {
			return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : 0;
		} catch (NumberFormatException e) {
			return Math.round(o.get(k).getAsDouble());
		}
	}

	private static boolean bool(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
	}
}
