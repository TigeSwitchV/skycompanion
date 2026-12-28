package dev.tige.coaltracker.kit;

import dev.tige.coaltracker.gear.GearCheck;
import dev.tige.coaltracker.gear.GearText;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class KitTextTest {
	private static final List<String> DRILL = List.of("Breaking Power 10", "", "Damage: +75", "Mining Speed: +2,190 (+90) (+300)",
			"Mining Fortune: +285 (+35) (+100)", "Pristine: +5", "", "Ability: Mining Speed Boost  RIGHT CLICK",
			"Grants +250% Mining Speed for 20s.", "", "a MYTHIC DRILL a");

	private static String shown(List<KitText.Stat> stats, int n) {
		return stats.stream().limit(n).map(s -> s.value() + " " + s.name()).collect(Collectors.joining(", "));
	}

	@Test
	void readsTheRarityLineWithAndWithoutARecombobulator() {
		assertEquals(new KitText.Kind("MYTHIC", "DRILL"), KitText.kind(DRILL));
		assertEquals("Dungeon Sword", KitText.kind(List.of("LEGENDARY DUNGEON SWORD")).label());
		assertEquals(new KitText.Kind("VERY SPECIAL", ""), KitText.kind(List.of("VERY SPECIAL")));
		assertEquals("Fishing Rod", KitText.kind(List.of("a EPIC FISHING ROD a")).label());
	}

	@Test
	void findsTheRarityLineAboveAMenusOwnLines() {
		assertEquals("CLOAK", KitText.kind(List.of("Mining Speed: +30", "", "LEGENDARY CLOAK", "", "Click to unequip!")).type());
		assertNull(KitText.kind(List.of("This item is RARE", "Click to open!")));
		assertNull(KitText.kind(List.of()));
	}

	@Test
	void aToolsOwnStatsComeFirst() {
		assertEquals("+2,190 Mining Speed, +285 Mining Fortune, 10 Breaking Power, +5 Pristine", shown(KitText.stats(DRILL), 4));
		assertEquals("+75 Damage", shown(KitText.stats(DRILL).subList(4, 5), 1));
	}

	@Test
	void armorAndWeaponStats() {
		assertEquals("+202 Mining Speed, +100 Mining Fortune, +250 Health, +184 Defense",
				shown(KitText.stats(List.of("Health: +250", "Defense: +184", "Mining Speed: +202 (+60)", "Mining Fortune: +100", "Heat Resistance: +5")), 4));
		List<KitText.Stat> bow = KitText.stats(List.of("Damage: +365", "Strength: +80", "Crit Damage: +300%", "Bonus Attack Speed: +40%"));
		assertEquals("+365 Damage, +80 Strength, +300% Crit Damage, +40% Attack Speed", shown(bow, 4));
		assertTrue(bow.stream().allMatch(KitText.Stat::red));
		assertFalse(KitText.stats(DRILL).getFirst().red());
	}

	@Test
	void abilityTextIsNotAStatAndRepeatsAreIgnored() {
		List<KitText.Stat> s = KitText.stats(List.of("Speed: +10", "Grants +250% Mining Speed for 20s.", "Speed: +400", "Fuel: 97,430/100k", "Gear Score: 1,144"));
		assertEquals("+10 Speed", shown(s, 9));
	}

	@Test
	void onlyToolsAndWeaponsGetAHotbarCard() {
		for (String t : List.of("MYTHIC DRILL", "RARE PICKAXE", "LEGENDARY DUNGEON SWORD", "EPIC BOW", "LEGENDARY FISHING ROD", "RARE AXE", "EPIC FISHING WEAPON"))
			assertTrue(KitText.isToolOrWeapon(KitText.kind(List.of(t))), t);
		for (String t : List.of("COMMON", "RARE ACCESSORY", "EPIC HELMET", "UNCOMMON BLOCK"))
			assertFalse(KitText.isToolOrWeapon(KitText.kind(List.of(t))), t);
		assertFalse(KitText.isToolOrWeapon(null));
	}

	@Test
	void equipmentSlots() {
		assertEquals(GearCheck.NECKLACE, KitText.equipmentSlot(KitText.kind(List.of("a MYTHIC NECKLACE a"))));
		assertEquals(GearCheck.GLOVES, KitText.equipmentSlot(KitText.kind(List.of("EPIC BRACELET"))));
		assertNull(KitText.equipmentSlot(KitText.kind(List.of("EPIC HELMET"))));
		assertNull(KitText.equipmentSlot(null));
	}

	@Test
	void petsAndMenuHints() {
		assertEquals(new KitText.Pet("Scatha", 100), KitText.pet("[Lvl 100] Scatha"));
		assertEquals(new KitText.Pet("Golden Dragon", 187), KitText.pet("⭐ [Lvl 187] Golden Dragon ✦"));
		assertNull(KitText.pet("Pets"));
		assertTrue(KitText.isActivePet(List.of("LEGENDARY", "", "Click to despawn!")));
		assertFalse(KitText.isActivePet(List.of("LEGENDARY", "", "Click to summon!")));
		assertTrue(KitText.isMenuHint("Left-click to summon!"));
		assertTrue(KitText.isMenuHint("Right-click to convert to an item!"));
		assertFalse(KitText.isMenuHint("Ability: Mining Speed Boost  RIGHT CLICK"));
		assertFalse(KitText.isMenuHint("Grants +250% Mining Speed for 20s."));
		List<String> tip = List.of("Mining Pet", "", "Defense: +100", "", "LEGENDARY", "", "Left-click to summon!", "Right-click to convert to an item!");
		assertEquals(List.of(0, 1, 2, 3, 4), KitText.keptLines(tip));
	}

	@Test
	void equipmentSetsMenuIsNotWhatIsWorn() {
		assertTrue(GearText.isEquipmentMenu("Stats & Equipment"));
		assertTrue(GearText.isEquipmentMenu("Your Equipment and Stats"));
		assertFalse(GearText.isEquipmentMenu("(1/2) Equipment Sets"));
		assertFalse(GearText.isEquipmentMenu(null));
	}
}
