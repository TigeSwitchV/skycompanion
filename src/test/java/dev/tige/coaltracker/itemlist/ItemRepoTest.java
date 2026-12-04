package dev.tige.coaltracker.itemlist;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ItemRepoTest {
	// Trimmed copies of real NotEnoughUpdates-REPO files (2026-11-27).
	static final String COAL = """
			{"itemid":"minecraft:coal","displayname":"§aEnchanted Coal",
			 "nbttag":"{ExtraAttributes:{id:\\"ENCHANTED_COAL\\"},HideFlags:254,ItemModel:\\"minecraft:coal\\",display:{Lore:[0:\\"§8Minion Fuel\\"],Name:\\"§aEnchanted Coal\\"},ench:[]}",
			 "damage":0,"lore":["§8Minion Fuel","§8Collection Item","","§7Increases the speed of","§7your minion by §a10%§7 for 24","§7hours!","","§a§lUNCOMMON ORE"],
			 "internalname":"ENCHANTED_COAL","crafttext":"Requires: Coal III","infoType":"WIKI_URL","info":["https://hypixelskyblock.minecraft.wiki/w/Enchanted_Coal"],
			 "recipes":[{"type":"crafting","A1":"","A2":"COAL:32","A3":"","B1":"COAL:32","B2":"COAL:32","B3":"COAL:32","C1":"","C2":"COAL:32","C3":"","count":1}]}
			""";
	static final String DRILL = """
			{"itemid":"minecraft:diamond_pickaxe","displayname":"§9Ruby Drill TX-15",
			 "nbttag":"{ExtraAttributes:{id:\\"GEMSTONE_DRILL_1\\"},ItemModel:\\"hypixel_skyblock:item/uncategorized/ruby_drill_tx_15\\",Unbreakable:1B,display:{Lore:[0:\\"x\\"],Name:\\"§9Ruby Drill TX-15\\"},ench:[]}",
			 "damage":0,"lore":["§8Breaking Power 7","","§7Mining Speed: §6+150","§9§lRARE DRILL"],"internalname":"GEMSTONE_DRILL_1",
			 "recipe":{"A1":"","A2":"","A3":"","B1":"","B2":"","B3":"","C1":"","C2":"","C3":""},
			 "recipes":[{"type":"forge","inputs":["DRILL_ENGINE:1","FUEL_TANK:1","ENCHANTED_COAL:5"],"count":1,"duration":3600}]}
			""";
	static final String BAL = """
			{"itemid":"minecraft:skull","displayname":"§7[Lvl {LVL}] §6Bal","damage":3,
			 "nbttag":"{ExtraAttributes:{id:\\"BAL;4\\",petInfo:\\"{}\\"},ItemModel:\\"minecraft:player_head\\",SkullOwner:{Id:\\"704396fb\\",Properties:{textures:[0:{Name:\\"textures\\",Signature:\\"sig+/=\\",Value:\\"ewogIHRleHR1cmU=\\"}]}}}",
			 "lore":["§8Mining Pet","§6§lLEGENDARY"],"internalname":"BAL;4",
			 "recipes":[{"type":"katgrade","coins":2000000,"time":864000,"input":"BAL;3","output":"BAL;4","items":["YOGGIE:100"]}]}
			""";
	static final String NPC = """
			{"itemid":"minecraft:skull","displayname":"§9Combat Merchant (NPC)","damage":3,"nbttag":"{SkullOwner:{Properties:{textures:[0:{Value:\\"abc=\\"}]}}}",
			 "lore":[],"internalname":"ADVENTURER_NPC","island":"hub","x":-42,"y":70,"z":-68,
			 "recipes":[{"type":"npc_shop","cost":["SKYBLOCK_COIN:8.0"],"result":"ROTTEN_FLESH:1"},{"type":"npc_shop","cost":["SKYBLOCK_COIN:2.5","ENCHANTED_COAL:2"],"result":"COAL:1"}]}
			""";
	static final String ZEALOT = """
			{"itemid":"minecraft:ender_chest","displayname":"§dZealot §7(§cMonster§7)","damage":0,"nbttag":"{}","lore":[],"internalname":"ZEALOT_MONSTER",
			 "recipes":[{"level":73,"coins":24,"combat_xp":109,"name":"§dZealot","type":"drops",
			   "drops":[{"id":"ENDER_PEARL:4","chance":"100%"},{"id":"SUMMONING_EYE","chance":"0.08%","extra":["§7Only on hit"]}]}]}
			""";
	static final String ACC = """
			{"itemid":"minecraft:skull","displayname":"§dTitanium Relic","damage":3,"nbttag":"{}","internalname":"TITANIUM_RELIC",
			 "lore":["§7Grants §6+20☘ Mining Fortune§7.","","§d§l§ka§r §d§l§dMYTHIC ACCESSORY §d§l§ka"]}
			""";

	static ItemRepo repo() {
		Map<String, String> f = new LinkedHashMap<>();
		f.put("ENCHANTED_COAL", COAL);
		f.put("GEMSTONE_DRILL_1", DRILL);
		f.put("BAL;4", BAL);
		f.put("ADVENTURER_NPC", NPC);
		f.put("ZEALOT_MONSTER", ZEALOT);
		f.put("TITANIUM_RELIC", ACC);
		f.put("BROKEN", "{not json");
		return ItemRepo.parse(f, "test");
	}

	@Test
	void readsItems() {
		ItemRepo r = repo();
		assertEquals(1, r.unreadable);
		RepoItem coal = r.get("ENCHANTED_COAL");
		assertEquals("Enchanted Coal", coal.plain());
		assertEquals("minecraft:coal", coal.model());
		assertTrue(coal.glint());
		assertEquals("UNCOMMON", coal.rarity());
		assertEquals("ORE", coal.type());
		assertEquals("https://hypixelskyblock.minecraft.wiki/w/Enchanted_Coal", coal.wiki());
		assertEquals("Requires: Coal III", coal.craftText());

		RepoItem drill = r.get("GEMSTONE_DRILL_1");
		assertEquals("RARE", drill.rarity());
		assertEquals(RepoItem.Category.TOOL, drill.category());
		assertEquals("hypixel_skyblock:item/uncategorized/ruby_drill_tx_15", drill.model());
		assertEquals("diamond_pickaxe", drill.legacyId());
		// The empty old-style grid is ignored; the forge recipe is kept.
		assertEquals(1, drill.recipes().size());
		assertInstanceOf(Recipe.Forge.class, drill.recipes().get(0));

		RepoItem bal = r.get("BAL;4");
		assertEquals("[Lvl 100] Bal", bal.plain());
		assertEquals(RepoItem.Category.PET, bal.category());
		assertEquals("LEGENDARY", bal.rarity());
		assertEquals("ewogIHRleHR1cmU=", bal.texture());
		assertEquals("PET:BAL:LEGENDARY", bal.priceId());

		RepoItem relic = r.get("TITANIUM_RELIC");
		assertEquals("MYTHIC", relic.rarity());
		assertEquals(RepoItem.Category.ACCESSORY, relic.category());
	}

	@Test
	void npcsAndMobsAreHiddenButKeepTheirRecipes() {
		ItemRepo r = repo();
		assertTrue(r.get("ADVENTURER_NPC").hidden());
		assertTrue(r.get("ZEALOT_MONSTER").hidden());
		assertEquals("Hub -42, 70, -68", r.get("ADVENTURER_NPC").where());
		assertEquals(4, r.size());
		assertEquals(List.of("[Lvl 100] Bal", "Enchanted Coal", "Ruby Drill TX-15", "Titanium Relic"), r.listed().stream().map(RepoItem::plain).toList());
	}

	@Test
	void recipesAndUsages() {
		ItemRepo r = repo();
		// Enchanted Coal: crafted from Coal; used in the drill forge recipe and the NPC's coal trade.
		assertEquals(1, r.recipesFor("ENCHANTED_COAL").size());
		Recipe.Crafting c = (Recipe.Crafting) r.recipesFor("ENCHANTED_COAL").get(0);
		assertEquals(new Recipe.Ingredient("COAL", 32), c.grid().get(1));
		assertNull(c.grid().get(0));
		assertEquals(2, r.usagesOf("ENCHANTED_COAL").size());
		// Coal: one usage (Enchanted Coal) and one way to get it (the NPC shop).
		assertEquals(1, r.usagesOf("COAL").size());
		Recipe.Shop shop = (Recipe.Shop) r.recipesFor("COAL").get(0);
		assertEquals("ADVENTURER_NPC", shop.npc());
		assertEquals("ADVENTURER_NPC", r.ownerOf(shop));
		assertTrue(shop.cost().get(0).coins());
		assertEquals("2.5", shop.cost().get(0).amountText());
		// Coins are not an item usage.
		assertTrue(r.usagesOf(Recipe.Ingredient.COINS).isEmpty());
		// Mob drops.
		Recipe.Drops d = (Recipe.Drops) r.recipesFor("SUMMONING_EYE").get(0);
		assertEquals("Zealot", d.mobName());
		assertEquals(73, d.level());
		assertEquals("0.08%", d.drops().get(1).chance());
		// Kat: Bal 3 is used to make Bal 4.
		assertInstanceOf(Recipe.Kat.class, r.usagesOf("BAL;3").get(0));
		assertEquals("Kat upgrade · 10d", r.recipesFor("BAL;4").get(0).label());
		assertEquals("Forge · 1h", r.recipesFor("GEMSTONE_DRILL_1").get(0).label());
	}

	@Test
	void search() {
		List<RepoItem> all = repo().listed();
		assertEquals(List.of("ENCHANTED_COAL"), ids(ItemSearch.filter(all, "coal", null, null, ItemSearch.Sort.NAME, null)));
		// "mining" is only in lore: Bal (Mining Pet), the drill (Mining Speed), the relic (Mining Fortune).
		assertEquals(List.of("BAL;4", "GEMSTONE_DRILL_1", "TITANIUM_RELIC"), ids(ItemSearch.filter(all, "mining", null, null, ItemSearch.Sort.NAME, null)));
		// Name matches come before lore matches: "speed" is in the drill's lore only, "coal" in a name.
		assertEquals(List.of("GEMSTONE_DRILL_1"), ids(ItemSearch.filter(all, "mining speed", null, null, ItemSearch.Sort.NAME, null)));
		assertEquals(List.of("TITANIUM_RELIC"), ids(ItemSearch.filter(all, "r:myth", null, null, ItemSearch.Sort.NAME, null)));
		assertEquals(List.of("GEMSTONE_DRILL_1"), ids(ItemSearch.filter(all, "t:drill", null, null, ItemSearch.Sort.NAME, null)));
		assertEquals(List.of("BAL;4", "TITANIUM_RELIC"), ids(ItemSearch.filter(all, "mining -ruby", null, null, ItemSearch.Sort.NAME, null)));
		assertEquals(List.of("TITANIUM_RELIC"), ids(ItemSearch.filter(all, "\"mining fortune\"", null, null, ItemSearch.Sort.NAME, null)));
		assertEquals(List.of("BAL;4"), ids(ItemSearch.filter(all, "", RepoItem.Category.PET, null, ItemSearch.Sort.NAME, null)));
		assertEquals(List.of("TITANIUM_RELIC", "BAL;4", "GEMSTONE_DRILL_1", "ENCHANTED_COAL"), ids(ItemSearch.filter(all, "", null, null, ItemSearch.Sort.RARITY, null)));
		// Price: highest first, unpriced last.
		Map<String, Double> price = Map.of("ENCHANTED_COAL", 400.0, "GEMSTONE_DRILL_1", 90_000.0);
		assertEquals(List.of("GEMSTONE_DRILL_1", "ENCHANTED_COAL", "BAL;4", "TITANIUM_RELIC"),
				ids(ItemSearch.filter(all, "", null, null, ItemSearch.Sort.PRICE, it -> price.getOrDefault(it.id(), 0.0))));
	}

	@Test
	void zipAsGitHubServesIt() throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream z = new ZipOutputStream(bytes)) {
			z.putNextEntry(new ZipEntry("NotEnoughUpdates-REPO-abc123/"));
			z.putNextEntry(new ZipEntry("NotEnoughUpdates-REPO-abc123/items/ENCHANTED_COAL.json"));
			z.write(COAL.getBytes(StandardCharsets.UTF_8));
			z.putNextEntry(new ZipEntry("NotEnoughUpdates-REPO-abc123/constants/misc.json"));
			z.write("{}".getBytes(StandardCharsets.UTF_8));
		}
		ItemRepo r = ItemRepo.fromZip(new ByteArrayInputStream(bytes.toByteArray()), "abc123");
		assertEquals(1, r.size());
		assertEquals("abc123", r.version);
	}

	@Test
	void cosmetics() {
		assertTrue(ItemRepo.cosmetic("COSMETIC", List.of("§8Consumed on use")));         // PET_SKIN_RABBIT_ROSE
		assertTrue(ItemRepo.cosmetic("DYE", List.of("§8Combinable in Anvil")));          // DYE_PEARLESCENT
		assertTrue(ItemRepo.cosmetic("", List.of("§8Furniture", "§8Holiday Cosmetic"))); // SNOWGLOBE
		assertFalse(ItemRepo.cosmetic("HELMET", List.of("§7Speed: §f+1")));              // PIG_MASK
		assertFalse(repo().get("ENCHANTED_COAL").cosmetic());
	}

	@Test
	void legacyNames() {
		assertEquals("player_head", LegacyItems.modern("skull", 3));
		assertEquals("purple_dye", LegacyItems.modern("dye", 5));
		assertEquals("lime_dye", LegacyItems.modern("dye", 10));
		assertEquals("lapis_lazuli", LegacyItems.modern("dye", 4));
		assertEquals("orange_banner", LegacyItems.modern("banner", 14));
		assertEquals("red_terracotta", LegacyItems.modern("stained_hardened_clay", 14));
		assertEquals("allium", LegacyItems.modern("red_flower", 2));
		assertEquals("salmon", LegacyItems.modern("fish", 1));
		assertEquals("diamond_pickaxe", LegacyItems.modern("diamond_pickaxe", 0));
	}

	/** Reads every file of a real repo copy when -Dneu.dir is set (not in normal builds). */
	@Test
	void wholeRepo() throws Exception {
		String dir = System.getProperty("neu.dir");
		Assumptions.assumeTrue(dir != null && !dir.isEmpty() && Files.isDirectory(Path.of(dir)));
		ItemRepo r = ItemRepo.fromFolder(Path.of(dir), "local");
		System.out.println("items " + r.all().size() + " listed " + r.size() + " unreadable " + r.unreadable);
		long noRarity = r.listed().stream().filter(i -> i.rarity().isEmpty()).count();
		System.out.println("no rarity " + noRarity);
		for (RepoItem.Category c : RepoItem.Category.values())
			System.out.println(c + " " + r.listed().stream().filter(i -> i.category() == c).count());
		assertTrue(r.size() > 1000);
	}

	private static List<String> ids(List<RepoItem> l) {
		return l.stream().map(RepoItem::id).toList();
	}
}
