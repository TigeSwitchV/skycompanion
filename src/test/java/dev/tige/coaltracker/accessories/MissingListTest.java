package dev.tige.coaltracker.accessories;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Checked against accessories-golden.json, which the website's tests read too. */
class MissingListTest {
	private static JsonObject golden() throws Exception {
		try (InputStream in = MissingListTest.class.getResourceAsStream("/accessories-golden.json")) {
			return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@Test
	void matchesTheGoldenCases() throws Exception {
		JsonObject g = golden();
		AccessoryCatalog cat = AccessoryCatalog.parse(g.getAsJsonObject("catalog"));
		Set<String> owned = new HashSet<>();
		for (JsonElement e : g.getAsJsonArray("owned")) owned.add(e.getAsString());
		Map<String, Double> bin = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : g.getAsJsonObject("lowestBin").entrySet()) bin.put(e.getKey(), e.getValue().getAsDouble());
		for (JsonElement ce : g.getAsJsonArray("cases")) {
			JsonObject c = ce.getAsJsonObject();
			JsonObject o = c.getAsJsonObject("options");
			MissingList.Options opt = new MissingList.Options(MissingList.Sort.valueOf(o.get("sort").getAsString()), o.get("maxTierOnly").getAsBoolean(),
					o.get("soulboundFree").getAsBoolean(), o.get("hideSoulbound").getAsBoolean(), o.get("hideRift").getAsBoolean(), o.get("showDiscontinued").getAsBoolean(), o.get("showRecombs").getAsBoolean());
			Set<String> recombed = new HashSet<>();
			for (JsonElement e : c.getAsJsonArray("recombed")) recombed.add(e.getAsString());
			MissingList.Result r = MissingList.compute(cat, owned, recombed, bin::get, g.get("recombPrice").getAsDouble(), opt);
			String name = c.get("name").getAsString();
			List<JsonElement> exp = c.getAsJsonArray("expect").asList();
			assertEquals(exp.size(), r.entries().size(), name + ": " + r.entries().stream().map(e -> e.acc().id()).toList());
			for (int i = 0; i < exp.size(); i++) {
				JsonObject x = exp.get(i).getAsJsonObject();
				MissingList.Entry e = r.entries().get(i);
				assertEquals(x.get("id").getAsString(), e.acc().id(), name + " row " + i);
				assertEquals(x.get("kind").getAsString(), e.kind().name(), name + " row " + i);
				assertEquals(x.get("mpGain").getAsInt(), e.mpGain(), name + " row " + i);
				if (x.get("price").isJsonNull()) assertNull(e.price());
				else assertEquals(x.get("price").getAsDouble(), e.price(), 1e-9);
				if (x.get("upgradeFrom").isJsonNull()) assertNull(e.upgradeFrom());
				else assertEquals(x.get("upgradeFrom").getAsString(), e.upgradeFrom());
				assertEquals(x.get("recomb").getAsBoolean(), e.recomb(), name + " row " + i);
			}
			assertEquals(c.get("ownedCount").getAsInt(), r.ownedCount(), name);
			assertEquals(c.get("activeCount").getAsInt(), r.activeCount(), name);
			assertEquals(c.get("missingCount").getAsInt(), r.missingCount(), name);
			assertEquals(c.get("recombCount").getAsInt(), r.recombCount(), name);
			assertEquals(c.get("mpToGain").getAsInt(), r.mpToGain(), name);
			assertEquals(c.get("mpToMax").getAsInt(), r.mpToMax(), name);
			assertEquals(c.get("pricedCost").getAsDouble(), r.pricedCost(), 1e-6, name);
		}
	}

	@Test
	void rendersHowToGetText() throws Exception {
		JsonObject g = golden();
		AccessoryCatalog cat = AccessoryCatalog.parse(g.getAsJsonObject("catalog"));
		for (Map.Entry<String, JsonElement> e : g.getAsJsonObject("how").entrySet())
			assertEquals(e.getValue().getAsString(), cat.get(e.getKey()).how(), e.getKey());
	}

	@Test
	void familiesAndMagicalPower() throws Exception {
		AccessoryCatalog cat = AccessoryCatalog.parse(golden().getAsJsonObject("catalog"));
		assertEquals(cat.family("FEATHER_TALISMAN"), cat.family("FEATHER_ARTIFACT"));
		assertNotEquals(cat.family("FEATHER_TALISMAN"), cat.family("WOLF_RING"));
		assertEquals(32, cat.get("HEGEMONY_ARTIFACT").mp());
		assertEquals(8, cat.get("WOLF_RING").mp());
		assertTrue(MissingList.covered(cat, "FEATHER_TALISMAN", Set.of("FEATHER_ARTIFACT")));
		assertFalse(MissingList.covered(cat, "FEATHER_ARTIFACT", Set.of("FEATHER_TALISMAN")));
	}

	@Test
	void bundledCatalogLoadsAndCacheRoundTrips() throws Exception {
		String json;
		try (InputStream in = MissingListTest.class.getResourceAsStream("/coaltracker/accessory-catalog.json")) {
			json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		AccessoryCatalog cat = AccessoryCatalog.parse(json);
		assertTrue(cat.size() > 400, "accessories: " + cat.size());
		assertTrue(cat.discontinued("CRUX_TALISMAN_1"));
		assertEquals("SOLO", cat.get("ARCHAEOLOGIST_COMPASS").soulbound());
		assertEquals(3, cat.get("FEATHER_TALISMAN").mp()); // no tier field in Hypixel's list = Common
		assertFalse(cat.get("ARCHAEOLOGIST_COMPASS").how().contains("{"));
		for (AccessoryCatalog.Accessory a : cat.all().values()) {
			assertFalse(a.how().contains("{") || a.how().contains("%%"), a.id() + ": " + a.how());
		}
		// SkyBlock 0.28 (U9): Hunter Talisman / Ring became Ethologist Talisman / Ring (same ids) with a new Ethologist Artifact on top.
		assertEquals("Ethologist Talisman", cat.get("HUNTER_TALISMAN").name());
		assertEquals("Ethologist Ring", cat.get("HUNTER_RING").name());
		assertEquals("EPIC", cat.get("ETHOLOGIST_ARTIFACT").tier());
		assertTrue(cat.higher("HUNTER_TALISMAN").containsAll(java.util.Set.of("HUNTER_RING", "ETHOLOGIST_ARTIFACT")));
		assertEquals(cat.family("ETHOLOGIST_ARTIFACT"), cat.family("HUNTER_TALISMAN"));
		AccessoryCatalog again = AccessoryCatalog.parse(cat.toCacheJson());
		assertEquals(cat.size(), again.size());
		assertEquals(cat.get("WOLF_RING").how(), again.get("WOLF_RING").how());
	}

	@Test
	void trimKeepsOnlyAccessories() {
		String items = "{\"success\":true,\"lastUpdated\":5,\"items\":[{\"id\":\"A\",\"name\":\"A Ring\",\"category\":\"ACCESSORY\",\"tier\":\"RARE\",\"skin\":{\"value\":\"x\"},"
				+ "\"obtainment\":\"Crafted from {item:B}.\"},{\"id\":\"B\",\"name\":\"Bee\",\"category\":\"MATERIAL\"},{\"id\":\"C\",\"name\":\"Sword\",\"category\":\"SWORD\"}]}";
		String misc = "{\"talisman_upgrades\":{},\"ignored_talisman\":[\"Z\"],\"other\":1}";
		JsonObject t = AccessoryCatalog.trim(items, misc, 99);
		assertEquals(1, t.getAsJsonArray("items").size());
		assertFalse(t.getAsJsonArray("items").get(0).getAsJsonObject().has("skin"));
		assertEquals("Bee", t.getAsJsonObject("names").get("B").getAsString());
		AccessoryCatalog cat = AccessoryCatalog.parse(t);
		assertEquals("Crafted from Bee.", cat.get("A").how());
		assertEquals(99, cat.fetchedAt);
		assertEquals(5, cat.hypixelLastUpdated);
	}

	@Test
	void bagStoreKeepsPagesPerProfile() {
		AccessoryStore s = new AccessoryStore();
		assertTrue(s.recordPage("p1", 1, 2, List.of("A", "B"), 1000));
		assertFalse(s.recordPage("p1", 1, 2, List.of("A", "B"), 2000));
		assertTrue(s.recordPage("p1", 2, 2, List.of("C"), 3000));
		assertEquals(Set.of("A", "B", "C"), s.owned("p1"));
		assertEquals(Set.of(), s.owned("p2"));
		// bag shrank to one page: page 2 is dropped
		assertTrue(s.recordPage("p1", 1, 1, List.of("A"), 4000));
		assertEquals(Set.of("A"), s.owned("p1"));
		AccessoryStore back = new AccessoryStore();
		back.load(s.toJson());
		assertEquals(Set.of("A"), back.owned("p1"));
		assertEquals(1, back.bag("p1").totalPages);
	}

	@Test
	void recombobulatedFromLoreOrMark() {
		assertEquals("LEGENDARY", Accessories.loreRarity(List.of("Some text", "", "a LEGENDARY ACCESSORY a")));
		assertEquals("VERY_SPECIAL", Accessories.loreRarity(List.of("VERY SPECIAL ACCESSORY")));
		assertEquals("UNCOMMON", Accessories.loreRarity(List.of("UNCOMMON DUNGEON ACCESSORY")));
		assertNull(Accessories.loreRarity(List.of("Click to view!")));
		assertTrue(Accessories.isRecombed(1, null, null));
		assertTrue(Accessories.isRecombed(0, "LEGENDARY", "EPIC"));
		assertFalse(Accessories.isRecombed(0, "EPIC", "EPIC"));
		AccessoryStore s = new AccessoryStore();
		s.recordPage("p", 1, 1, List.of("A", "B"), List.of("B"), 1);
		AccessoryStore back = new AccessoryStore();
		back.load(s.toJson());
		assertEquals(Set.of("B"), back.recombed("p"));
		assertTrue(back.recordPage("p", 1, 1, List.of("A", "B"), List.of("A", "B"), 2));
	}

	@Test
	void readsTheBagTitle() {
		assertArrayEquals(new int[]{3, 6}, Accessories.parseTitle("(3/6) Accessory Bag"));
		assertNull(Accessories.parseTitle("Your Bags"));
		assertNull(Accessories.parseTitle("Accessory Bag Thaumaturgy"));
	}

	/** 4.0.0-beta.13: gaps in NEU's upgrade list filled by the name ladder and transitive links (Tige's max-tier bug, 2026-12-11). */
	@Test
	void fillsGapsInTheUpgradeList() throws Exception {
		JsonObject l = golden().getAsJsonObject("ladder");
		AccessoryCatalog cat = AccessoryCatalog.parse(l.getAsJsonObject("catalog"));
		assertFalse(cat.contains("TEST_BUCKET_PLEASE_IGNORE"));
		for (String id : cat.all().keySet()) {
			Set<String> want = new java.util.TreeSet<>();
			if (l.getAsJsonObject("expectHigher").has(id)) for (JsonElement e : l.getAsJsonObject("expectHigher").getAsJsonArray(id)) want.add(e.getAsString());
			assertEquals(want, new java.util.TreeSet<>(cat.higher(id)), id);
		}
		assertEquals(cat.family("FISH_AFFINITY_TALISMAN"), cat.family("FISH_AFFINITY_HEIRLOOM"));
		assertNotEquals(cat.family("ODD_TALISMAN"), cat.family("ODD_RING"));
		Set<String> owned = new HashSet<>();
		for (JsonElement e : l.getAsJsonArray("owned")) owned.add(e.getAsString());
		MissingList.Options opt = new MissingList.Options(MissingList.Sort.CHEAPEST, true, false, false, false, false, false);
		Set<String> got = new java.util.TreeSet<>();
		for (MissingList.Entry e : MissingList.compute(cat, owned, Set.of(), id -> null, null, opt).entries()) got.add(e.acc().id());
		Set<String> want = new java.util.TreeSet<>();
		for (JsonElement e : l.getAsJsonArray("maxTierIds")) want.add(e.getAsString());
		assertEquals(want, got);
	}
}
