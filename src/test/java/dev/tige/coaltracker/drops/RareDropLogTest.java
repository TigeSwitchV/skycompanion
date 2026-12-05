package dev.tige.coaltracker.drops;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RareDropLogTest {
	@Test
	void readsCapturedFishingLine() {
		DropText.Drop d = DropText.parse("RARE DROP! Moogma Leggings (+135 Magic Find)");
		assertNotNull(d);
		assertEquals("RARE", d.rarity());
		assertEquals("Moogma Leggings", d.item());
		assertEquals(1, d.count());
		assertEquals(135, d.magicFind(), 1e-9);
	}

	@Test
	void readsSlayerDianaAndPetLines() {
		DropText.Drop s = DropText.parse("CRAZY RARE DROP! (Overflux Capacitor) (+303% ✯ Magic Find)");
		assertEquals("CRAZY RARE", s.rarity());
		assertEquals("Overflux Capacitor", s.item());
		assertEquals(303, s.magicFind(), 1e-9);

		DropText.Drop dug = DropText.parse("RARE DROP! You dug out a Griffin Feather!");
		assertEquals("Griffin Feather", dug.item());
		assertEquals(-1, dug.magicFind(), 1e-9);

		DropText.Drop pet = DropText.parse("PET DROP! Baby Yeti (+150 ✯ Magic Find)");
		assertEquals("PET", pet.rarity());
		assertTrue(pet.pet());
		assertEquals("Baby Yeti", pet.item());

		DropText.Drop count = DropText.parse("  RARE DROP! 2x Enchanted Rotten Flesh (+50% ✯ Magic Find)");
		assertEquals(2, count.count());
		assertEquals("Enchanted Rotten Flesh", count.item());

		DropText.Drop luck = DropText.parse("PET DROP! Rare Bal (+20 ♣ Pet Luck)");
		assertEquals("Rare Bal", luck.item());

		DropText.Drop rng = DropText.parse("PRAY TO RNGESUS DROP! Judgement Core (+400% ✯ Magic Find)");
		assertEquals("PRAY TO RNGESUS", rng.rarity());
		assertEquals("Judgement Core", rng.item());
	}

	@Test
	void ignoresPlayerChatAndOtherLines() {
		assertNull(DropText.parse("[MVP+] Someone: RARE DROP! Necron's Handle"));
		assertNull(DropText.parse("RARE REWARD! Necron's Handle"));
		assertNull(DropText.parse("Wow! You dug out 2,000 coins!"));
		assertNull(DropText.parse(null));
	}

	@Test
	void countsActionsSinceLastSameItem() {
		DropLog log = new DropLog();
		String p = "prof";
		log.observeTotal(p, "slayer", 4); // first reading: not counted
		log.observeTotal(p, "slayer", 10);
		DropLog.Entry first = log.onDrop(1000, DropText.parse("CRAZY RARE DROP! (Overflux Capacitor)"), "slayer", 50_000_000, p);
		assertEquals(-1, first.since);
		assertEquals(50_000_000, first.value, 1e-6);
		log.observeTotal(p, "slayer", 30);
		log.observeTotal(p, "slayer", 2); // new session: counts from zero
		DropLog.Entry other = log.onDrop(2000, DropText.parse("RARE DROP! (Foul Flesh)"), "slayer", -1, p);
		assertEquals(-1, other.since);
		assertEquals(-1, other.value, 1e-6);
		DropLog.Entry second = log.onDrop(5000, DropText.parse("CRAZY RARE DROP! (Overflux Capacitor)"), "slayer", 40_000_000, p);
		assertEquals(22, second.since);
		assertEquals(4000, second.sinceMs);

		DropLog.Entry o1 = log.onDrop(100, DropText.parse("RARE DROP! Enchanted Book"), null, 10, p);
		assertEquals(DropLog.OTHER, o1.activity);
		DropLog.Entry o2 = log.onDrop(700, DropText.parse("RARE DROP! Enchanted Book"), null, 10, p);
		assertEquals(-1, o2.since);
		assertEquals(600, o2.sinceMs);
	}

	@Test
	void savesLoadsFiltersAndRecaps() {
		DropLog log = new DropLog();
		log.observeTotal("a", "fishing", 0);
		log.observeTotal("a", "fishing", 50);
		log.onDrop(10, DropText.parse("RARE DROP! Moogma Leggings (+135 Magic Find)"), "fishing", 2_000_000, "a");
		log.onDrop(20, DropText.parse("RARE DROP! Slug Boots (+131 Magic Find)"), "fishing", 50_000, "a");
		log.addOld(5, "Chimera I", 1, null, "diana", -1, "a");
		log.markBackfilled();

		DropLog back = new DropLog();
		back.load(log.toJson());
		assertTrue(back.backfilled());
		assertEquals(3, back.entries().size());
		assertTrue(back.entries().get(0).old);
		assertEquals(135, back.entries().get(1).magicFind, 1e-9);
		assertEquals(50, back.units("a", "fishing"));
		assertEquals(1, back.view("a", null, 1_000_000).size());
		assertEquals(1, back.view("a", "diana", 0).size());
		assertEquals(0, back.view("b", "fishing", 0).size());

		List<DropLog.Entry> session = back.between(0, 100);
		assertEquals(2, session.size()); // old copies are never in a recap
		String line = DropLog.recapLine(session);
		assertTrue(line.contains("Moogma Leggings"));
		assertTrue(line.startsWith("§fRare drops §d2"));
		assertNull(DropLog.recapLine(List.of()));

		assertEquals("Moogma Leggings", back.byItem("a", null).get(0).item());
	}
	@Test
	void readsMagicFindIconSince0273() {
		// Hypixel draws the Magic Find star as a font icon (U+E01A); seen in Tige's rare-drops.json of 2026-12-05.
		DropText.Drop d = DropText.parse("RARE DROP! You dug out a Hilt of Revelations! (+172\uE01A Magic Find)");
		assertNotNull(d);
		assertEquals("Hilt of Revelations", d.item());
		assertEquals(172, d.magicFind(), 1e-9);

		DropText.Drop s = DropText.parse("RARE DROP! (Foul Flesh) (+109\uE01A Magic Find)");
		assertEquals("Foul Flesh", s.item());
		assertEquals(109, s.magicFind(), 1e-9);

		dev.tige.coaltracker.slayer.SlayerText.Drop sl = dev.tige.coaltracker.slayer.SlayerText.drop("RARE DROP! (Foul Flesh) (+109\uE01A Magic Find)");
		assertEquals("Foul Flesh", sl.item());
	}

	@Test
	void cleansNamesSavedByOlderVersions() {
		assertEquals("Foul Flesh", DropText.cleanName("Foul Flesh) (+109\uE01A Magic Find"));
		assertEquals("Washed-up Souvenir", DropText.cleanName("Washed-up Souvenir (+140\uE01A Magic Find)"));
		assertEquals("Enchanted Book (Chimera 1)", DropText.cleanName("Enchanted Book (Chimera 1)"));
		assertEquals("Griffin Feather", DropText.cleanName("Griffin Feather"));
		assertEquals(140, DropText.magicFindIn("Washed-up Souvenir (+140\uE01A Magic Find)"), 1e-9);
		assertEquals(-1, DropText.magicFindIn("Griffin Feather"), 1e-9);
	}
}
