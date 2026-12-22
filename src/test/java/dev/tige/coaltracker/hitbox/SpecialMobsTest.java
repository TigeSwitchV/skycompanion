package dev.tige.coaltracker.hitbox;

import org.junit.jupiter.api.Test;

import static dev.tige.coaltracker.hitbox.SpecialMobs.Group.*;
import static org.junit.jupiter.api.Assertions.*;

class SpecialMobsTest {
	@Test
	void slayerBosses() {
		assertEquals(SLAYER, SpecialMobs.of("☠ Revenant Horror 500k❤"));
		assertEquals(SLAYER, SpecialMobs.of("☠ Voidgloom Seraph 12M❤"));
		assertEquals(SLAYER, SpecialMobs.of("Riftstalker Bloodfiend 3❤"));
	}

	@Test
	void dianaMobs() {
		assertEquals(DIANA, SpecialMobs.of("[Lv250] Exalted Minos Inquisitor 40M/40M❤"));
		assertEquals(DIANA, SpecialMobs.of("[Lv210] Minos Champion 2M/2M❤"));
		assertEquals(DIANA, SpecialMobs.of("Siamese Lynx 500k❤"));
		assertEquals(DIANA, SpecialMobs.of("King Minos"));
	}

	@Test
	void seaCreatures() {
		assertEquals(SEA, SpecialMobs.of("[Lv600] Lord Jawbus 100M/100M❤"));
		assertEquals(SEA, SpecialMobs.of("[Lv45] Sea Emperor 800k/800k❤"));
		assertEquals(SEA, SpecialMobs.of("[Lv5] Night Squid 4k/4k❤"));
	}

	@Test
	void ordinaryMobsAndWordsInsideWords() {
		assertNull(SpecialMobs.of("[Lv10] Zombie 100/100❤"));
		assertNull(SpecialMobs.of("Goblin"));
		assertNull(SpecialMobs.of(""));
		assertNull(SpecialMobs.of(null));
		assertFalse(SpecialMobs.containsWord("thunderstorm spirit", "thunder"));
		assertTrue(SpecialMobs.containsWord("[lv400] thunder 35m❤", "thunder"));
	}

	@Test
	void groupSwitches() {
		assertTrue(SpecialMobs.wanted(SLAYER, true, false, false));
		assertFalse(SpecialMobs.wanted(SEA, true, false, true));
		assertTrue(SpecialMobs.wanted(DIANA, false, false, true));
		assertFalse(SpecialMobs.wanted(null, true, true, true));
	}

	@Test
	void specialOnlyIgnoresKindChoice() {
		assertTrue(HitboxRules.shows(HitboxRules.Show.ITEMS, true, true, HitboxRules.Kind.MOB, false, true, false, 1, 24));
		assertTrue(HitboxRules.shows(HitboxRules.Show.MOBS, true, true, HitboxRules.Kind.PLAYER, false, true, false, 1, 24), "Inquisitor is player-shaped");
		assertFalse(HitboxRules.shows(HitboxRules.Show.ALL, true, false, HitboxRules.Kind.MOB, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(HitboxRules.Show.ALL, true, true, HitboxRules.Kind.ITEM, false, true, false, 1, 24));
		assertFalse(HitboxRules.shows(HitboxRules.Show.ALL, true, true, HitboxRules.Kind.MOB, false, true, true, 1, 24), "never invisible");
	}

	@Test
	void theNewBossesAndPetsNamedLikeSeaCreatures() {
		assertEquals(SLAYER, SpecialMobs.of("☠ Packmaster Soul 15M❤"));
		assertEquals(SEA, SpecialMobs.of("[Lv160] Outpost Protector 8M/8M❤"));
		assertEquals(SEA, SpecialMobs.of("[Lv175] Yeti 2M/2M❤"));
		assertNull(SpecialMobs.of("[Lv100] Someone's Baby Yeti"));
		assertNull(SpecialMobs.of("[Lv72] Chris' Squid"));
	}
}
