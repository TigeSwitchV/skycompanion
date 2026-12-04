package dev.tige.coaltracker.progression;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProgressionTest {
	static Guide guide() throws Exception {
		return Guide.parse(Files.readString(Path.of("src/test/resources/progression/sample-guide.json")));
	}

	static ItemFacts facts(String json, String name, String where) {
		return ItemFacts.fromCustomData(JsonParser.parseString(json).getAsJsonObject(), name, where);
	}

	static Map<String, Double> PRICES = Map.of("DIVAN_PENDANT", 50e6, "ENCHANTMENT_PRISTINE_5", 38e6, "RECOMBOBULATOR_3000", 8e6,
			"PERFECT_AMBER_GEM", 15e6, "ENCHANTMENT_GROWTH_7", 2e6);

	static Match.Context cx(Owned o, List<ItemFacts> storage, int mp) {
		return new Match.Context(o, storage, mp, id -> PRICES.getOrDefault(id, Double.NaN));
	}

	@Test
	void readsCustomData() {
		ItemFacts f = facts("{id:'DIVAN_DRILL',modifier:'auspicious',rarity_upgrades:1,enchantments:{pristine:4,compact:10,ultimate_flowstate:3},"
				+ "gems:{AMBER_0:'PERFECT',AMBER_1:'FLAWLESS',MINING_0:'PERFECT',MINING_0_gem:'TOPAZ',unlocked_slots:['AMBER_0']},"
				+ "drill_part_upgrade_module:'goblin_omelette_blue_cheese',hot_potato_count:10,upgrade_level:5}", "Divan's Drill", ItemFacts.WORN);
		assertEquals("DIVAN_DRILL", f.id());
		assertEquals(4, f.enchants().get("pristine"));
		assertEquals("auspicious", f.reforge());
		assertTrue(f.recomb());
		assertEquals(List.of("PERFECT_AMBER", "FLAWLESS_AMBER", "PERFECT_TOPAZ"), f.gems());
		assertEquals(1, f.gemsAtLeast("PERFECT_AMBER"));
		assertEquals(2, f.gemsAtLeast("FLAWLESS_AMBER"));
		assertEquals(List.of("GOBLIN_OMELETTE_BLUE_CHEESE"), f.parts());
		assertEquals(10, f.potatoBooks());
		assertEquals(5, f.stars());
		ItemFacts back = ItemFacts.fromJson(f.toJson());
		assertEquals(f, back);
	}

	@Test
	void readsPetInfo() {
		ItemFacts p = facts("{id:'PET',petInfo:'{\"type\":\"SCATHA\",\"tier\":\"LEGENDARY\",\"heldItem\":\"MINING_EXP_BOOST\"}'}", "[Lvl 87] Scatha", ItemFacts.PETS);
		assertEquals("SCATHA", p.petType());
		assertEquals("LEGENDARY", p.petTier());
		assertEquals(87, p.petLevel());
		assertNull(ItemFacts.fromCustomData(new JsonObject(), "x", ItemFacts.WORN));
	}

	@Test
	void parsesGuideAndCredit() throws Exception {
		Guide g = guide();
		assertEquals(2, g.stages().size());
		assertEquals("Based on the Sample Guide by Alice, Bob and Cara (Mining Cult)", g.credit().line());
		Guide.Pick helm = g.stages().get(0).picks().get(0);
		assertEquals("enchant", helm.enchants().get(0).type());
		assertEquals("Growth VII", helm.enchants().get(0).label());
		assertEquals("2x Perfect Amber", helm.upgrades().get(1).label());
	}

	@Test
	void matchesStates() throws Exception {
		Guide g = guide();
		Owned o = new Owned();
		o.armor.put("helmet", facts("{id:'GLOSSY_MINERAL_HELMET',enchantments:{growth:7}}", "Glossy Mineral Helmet", ItemFacts.WORN));
		o.inventory.add(facts("{id:'DIVAN_DRILL',enchantments:{pristine:4,compact:10}}", "Divan's Drill", ItemFacts.INVENTORY));
		Match.StageView v = Match.stage(g, 0, cx(o, List.of(), -1));
		Match.SlotView helm = v.slots().get(0);
		assertEquals(Match.State.PARTIAL, helm.state());
		assertTrue(helm.alt());
		assertTrue(helm.enchants().get(0).done());
		assertEquals(Match.State.UNKNOWN, v.slots().get(1).state()); // /equipment never opened
		assertEquals(Match.State.UNKNOWN, v.slots().get(2).state()); // pets never read
		Match.SlotView drill = v.slots().get(3);
		assertEquals(Match.State.PARTIAL, drill.state());
		assertEquals("Pristine IV now", drill.enchants().get(0).now());
		assertFalse(v.complete());
		// cost: pendant 50M + pristine 38M + recomb 8M + 2 perfect amber 30M; reforge, pet level, part unpriced
		assertEquals(126e6, v.cost(), 1);
		assertEquals("Recombobulated on Divan's Helmet", v.cheapest());
		assertNull(v.steps().get(0).done());
		assertTrue(v.steps().get(2).manual());
	}

	@Test
	void mainItemBeatsAltAndStorageCounts() throws Exception {
		Guide g = guide();
		Owned o = new Owned();
		o.equipmentAt = 1;
		o.petsAt = 1;
		o.armor.put("helmet", facts("{id:'GLOSSY_MINERAL_HELMET'}", "Glossy", ItemFacts.WORN));
		o.pets.add(facts("{id:'PET',petInfo:'{\"type\":\"SCATHA\",\"tier\":\"LEGENDARY\"}'}", "[Lvl 100] Scatha", ItemFacts.PETS));
		ItemFacts stored = facts("{id:'DIVAN_HELMET',enchantments:{growth:7},rarity_upgrades:1,modifier:'jaded',gems:{AMBER_0:'PERFECT',AMBER_1:'PERFECT'}}", "Divan's Helmet", ItemFacts.STORAGE);
		ItemFacts pendant = facts("{id:'DIVAN_PENDANT'}", "Pendant", ItemFacts.EQUIPMENT);
		o.equipment.put("necklace", pendant);
		o.hotmTier = 9;
		o.powder.put("gemstone", 2_000_000L);
		Match.StageView v = Match.stage(g, 0, cx(o, List.of(stored), 1100));
		assertEquals(Match.State.STORAGE, v.slots().get(0).state());
		assertFalse(v.slots().get(0).alt());
		assertEquals(Match.State.HAVE, v.slots().get(1).state());
		assertEquals(Match.State.HAVE, v.slots().get(2).state());
		assertEquals(Match.State.MISSING, v.slots().get(3).state());
		assertTrue(v.steps().get(0).done());
		assertTrue(v.steps().get(1).done());
		assertTrue(v.steps().get(3).done());
		assertEquals(0, Match.suggested(g, cx(o, List.of(stored), 1100)));
	}

	@Test
	void ownedRoundTrip() {
		Owned o = new Owned();
		o.hotmTier = 10;
		o.powder.put("mithril", 5L);
		o.attributes.put("Mining Speed", 3);
		o.manual.add("a|b|0");
		o.armor.put("boots", ItemFacts.of("X", "X", ItemFacts.WORN));
		Owned b = Owned.fromJson(o.toJson());
		assertEquals(10, b.hotmTier);
		assertEquals(5L, b.powder.get("mithril"));
		assertEquals(3, b.attributes.get("Mining Speed"));
		assertTrue(b.manual.contains("a|b|0"));
		assertEquals("X", b.armor.get("boots").id());
	}
}
