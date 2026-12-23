package dev.tige.coaltracker;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.collections.CollectionCatalog;
import dev.tige.coaltracker.data.ItemForm;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.storage.CollectionStore;
import dev.tige.coaltracker.tracking.SackMessages;
import dev.tige.coaltracker.upgrade.BlockStrength;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** SkyBlock 0.28's mining items (U2, 4.0.0-beta.42). Values from Hypixel's items and collections lists of 2026-12-23. */
class GolemforgeTest {
	private static Material mat(String key) {
		Material m = MaterialRegistry.byKey(key);
		assertNotNull(m, key);
		return m;
	}

	private static double npc(String key, String id) {
		for (ItemForm f : mat(key).forms) if (f.id().equals(id)) return f.npc();
		return fail(key + " has no " + id);
	}

	@Test
	void copperIsCountedInEveryForm() {
		Material copper = mat("COPPER");
		assertEquals(1, copper.unitsFor("COPPER_INGOT"));
		assertEquals(1, copper.unitsFor("RAW_COPPER"));
		assertEquals(9, copper.unitsFor("COPPER_BLOCK"));
		assertEquals(160, copper.unitsFor("ENCHANTED_COPPER_INGOT"));
		assertEquals(25_600, copper.unitsFor("ENCHANTED_COPPER_BLOCK"));
		assertEquals(0, copper.unitsFor("COPPER"), "the Garden's old Copper is called Brass now and is not mined");
		assertEquals(0.5, copper.npcPerUnit(), 1e-9);
	}

	@Test
	void rawMetalsCountAsTheirIngot() {
		assertEquals(1, mat("IRON").unitsFor("RAW_IRON"));
		assertEquals(1, mat("GOLD").unitsFor("RAW_GOLD"));
		assertEquals("IRON_INGOT", mat("IRON").forms[0].id());
		assertEquals("GOLD_INGOT", mat("GOLD").forms[0].id());
	}

	@Test
	void sackLinesAreRead() {
		long[] added = SackMessages.unitsAdded("  +64 Copper Ingot (Mining Sack)\n  +2 Enchanted Copper Ingot (Enchanted Mining Sack)\n  +12 Raw Iron (Mining Sack)\n  +5 Raw Gold (Mining Sack)");
		assertEquals(64 + 320, added[mat("COPPER").index]);
		assertEquals(12, added[mat("IRON").index]);
		assertEquals(5, added[mat("GOLD").index]);
	}

	@Test
	void nineChambersAreOneGolemheart() {
		assertEquals(1, mat("GOLEMHEART").unitsFor("GOLEMHEART_CHAMBER"));
		assertEquals(9, mat("GOLEMHEART").unitsFor("GOLEMHEART"));
		assertEquals(100, mat("GOLEMHEART").npcPerUnit(), 1e-9);
	}

	@Test
	void npcPricesFrom028() {
		assertEquals(3, npc("IRON", "IRON_INGOT"));
		assertEquals(76_800, npc("IRON", "ENCHANTED_IRON_BLOCK"));
		assertEquals(0.5, npc("LAPIS", "INK_SACK:4"));
		assertEquals(6, npc("EMERALD", "EMERALD"));
		assertEquals(1_120, npc("OBSIDIAN", "ENCHANTED_OBSIDIAN"));
	}

	@Test
	void copperCollectionIsFedByCopper() {
		assertEquals(List.of(mat("COPPER")), CollectionStore.materialsFor("COPPER_INGOT"));
		CollectionCatalog.Entry e = CollectionCatalog.byId("COPPER_INGOT");
		assertNotNull(e);
		assertEquals("Copper Ingot", e.name());
		assertArrayEquals(new long[]{50, 100, 250, 1_000, 2_500, 5_000, 10_000, 25_000, 50_000}, e.tiers());
		assertEquals(9, CollectionCatalog.byId("COAL").tiers().length, "Coal has 9 tiers since 0.28");
	}

	@Test
	void copperBlocksAreKnown() {
		for (String id : List.of("copper_ore", "raw_copper_block", "raw_iron_block", "raw_gold_block")) {
			assertEquals(MiningMethod.OTHER, MiningMethod.ofBlock(id), id);
			assertNotNull(BlockStrength.of(id), id);
		}
		assertEquals(300, BlockStrength.of("raw_copper_block").strength());
	}

	@Test
	void newMaterialsAreAtTheEnd() {
		assertTrue(mat("COPPER").index > mat("ANCIENT_CLAW").index);
		assertTrue(mat("GOLEMHEART").index > mat("COPPER").index);
	}

	/** The website shows labels and prices from its own copy of the list; every material must be in it. */
	@Test
	void websiteListsEveryMaterial() throws Exception {
		Path file = Path.of("website/backend/src/materials.json");
		assertTrue(Files.exists(file), "run from the repository root");
		Map<String, JsonObject> web = new HashMap<>();
		for (JsonElement e : JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray())
			web.put(e.getAsJsonObject().get("key").getAsString(), e.getAsJsonObject());
		for (Material m : MaterialRegistry.ALL) {
			JsonObject w = web.get(m.key);
			assertNotNull(w, m.key + " is missing in " + file);
			assertEquals(m.label, w.get("label").getAsString(), m.key);
			assertEquals(m.npcPerUnit(), w.get("npcPerUnit").getAsDouble(), 1e-6, m.key);
		}
	}
}
