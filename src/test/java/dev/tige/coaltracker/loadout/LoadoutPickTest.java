package dev.tige.coaltracker.loadout;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.gear.GearCheck;
import dev.tige.coaltracker.gear.GearCheck.Piece;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LoadoutPickTest {
	private static Piece p(String id) {
		return new Piece(id, id, EnumSet.noneOf(Activity.class));
	}

	private static Map<String, Piece> wearing(String h, String c, String l, String b, String pet) {
		Map<String, Piece> m = new LinkedHashMap<>();
		m.put(GearCheck.HELMET, p(h));
		m.put(GearCheck.CHESTPLATE, p(c));
		m.put(GearCheck.LEGGINGS, p(l));
		m.put(GearCheck.BOOTS, p(b));
		if (pet != null) m.put(GearCheck.PET, p(pet));
		m.put(GearCheck.TOOL, p("DRILL"));
		return m;
	}

	@Test
	void textReadsChatAndMenuButIgnoresNearMisses() {
		assertEquals("Mining", LoadoutText.fromChat("Equipped loadout Mining!"));
		assertEquals("Fishing", LoadoutText.fromChat("You switched to the Fishing loadout!"));
		assertNull(LoadoutText.fromChat("Steve: equipped loadout Mining!"));
		assertNull(LoadoutText.fromChat("You equipped Divan's Helmet!"));
		assertTrue(LoadoutText.isLoadoutMenu("Loadouts"));
		assertFalse(LoadoutText.isLoadoutMenu("Your Equipment and Stats"));
		var a = new LoadoutText.MenuItem("Loadout: Mining", List.of("Pet: Scatha", "Currently Equipped"));
		var b = new LoadoutText.MenuItem("Fishing", List.of("Click to equip!"));
		assertEquals("Mining", LoadoutText.selected(List.of(a, b)));
		var c = new LoadoutText.MenuItem("Combat", List.of("SELECTED"));
		assertNull(LoadoutText.selected(List.of(a, c)), "two marked: no guess");
		assertNull(LoadoutText.selected(List.of(b)));
	}

	@Test
	void hypixelNameFirstUntilArmorChangesByHand() {
		var worn = wearing("DIVAN_HELMET", "DIVAN_CHEST", "DIVAN_LEGS", "DIVAN_BOOTS", "Scatha");
		var armor = LoadoutName.armorIds(worn);
		var pick = LoadoutName.pick("Mining", armor, worn, Activity.MINING, List.of());
		assertEquals(new LoadoutName.Pick("Mining", LoadoutName.Source.HYPIXEL), pick);
		var swapped = wearing("GOBLIN_HELMET", "DIVAN_CHEST", "DIVAN_LEGS", "DIVAN_BOOTS", "Scatha");
		assertNull(LoadoutName.pick("Mining", armor, swapped, Activity.MINING, List.of()));
	}

	@Test
	void fallsBackToExactSavedGearIgnoringTheTool() {
		var worn = wearing("DIVAN_HELMET", "DIVAN_CHEST", "DIVAN_LEGS", "DIVAN_BOOTS", "Scatha");
		Map<String, Piece> other = new LinkedHashMap<>(worn);
		other.put(GearCheck.HELMET, p("GOBLIN_HELMET"));
		Map<String, Piece> same = new LinkedHashMap<>(worn);
		same.put(GearCheck.TOOL, p("OTHER_DRILL"));
		var saved = List.of(new GearCheck.Saved(other), new GearCheck.Saved(same));
		assertEquals(new LoadoutName.Pick("Mining gear 2", LoadoutName.Source.GEAR), LoadoutName.pick(null, null, worn, Activity.MINING, saved));
		assertNull(LoadoutName.pick(null, null, worn, Activity.MINING, List.of(new GearCheck.Saved(other))));
		Map<String, Piece> petOnly = new LinkedHashMap<>();
		petOnly.put(GearCheck.PET, p("Scatha"));
		assertNull(LoadoutName.pick(null, null, worn, Activity.MINING, List.of(new GearCheck.Saved(petOnly))), "a set without armor names nothing");
	}

	@Test
	void wrongGearChecksTheNameWhenLoadoutsAreMarked() {
		assertNull(GearCheck.checkLoadout("Mining", List.of()));
		assertNull(GearCheck.checkLoadout(null, List.of("Mining")));
		assertTrue(GearCheck.checkLoadout("mining", List.of("Mining")).isEmpty());
		var p = GearCheck.checkLoadout("Fishing", List.of("Mining", "Gems"));
		assertEquals(1, p.size());
		assertTrue(p.get(0).text().contains("Mining or Gems"));
	}

	@Test
	void storeRoundTripsAndSkipsUnknownSkills() {
		LoadoutStore s = new LoadoutStore();
		assertTrue(s.setCurrent("p1", "Mining", List.of("A", "B", "C", "D"), 5));
		assertFalse(s.setCurrent("p1", "Mining", List.of("A", "B", "C", "D"), 6));
		assertTrue(s.addExpected("p1", Activity.MINING, "Mining"));
		assertFalse(s.addExpected("p1", Activity.MINING, "Mining"));
		LoadoutStore t = new LoadoutStore();
		var o = JsonParser.parseString(s.toJson()).getAsJsonObject();
		o.getAsJsonObject("profiles").getAsJsonObject("p1").getAsJsonObject("expected").add("farming", JsonParser.parseString("[\"X\"]"));
		t.load(o.toString());
		assertEquals("Mining", t.currentName("p1"));
		assertEquals(List.of("A", "B", "C", "D"), t.currentArmor("p1"));
		assertEquals(List.of("Mining"), t.expected("p1", Activity.MINING));
		assertTrue(t.expected("p1", Activity.FISHING).isEmpty());
		assertNull(t.currentName("p2"));
	}

	@Test
	void recapLineNamesOneOrSplitsSeveral() {
		assertNull(LoadoutStats.recapLine(JsonParser.parseString("{}").getAsJsonObject()));
		assertEquals("§fLoadout §dMining", LoadoutStats.recapLine(JsonParser.parseString(
				"{\"loadouts\":{\"\":{\"activeMs\":5},\"Mining\":{\"activeMs\":100}}}").getAsJsonObject()));
		assertEquals("§fLoadouts §dGems §775%§7, §dMining §725%", LoadoutStats.recapLine(JsonParser.parseString(
				"{\"loadouts\":{\"Mining\":{\"activeMs\":100},\"Gems\":{\"activeMs\":300}}}").getAsJsonObject()));
	}
}
