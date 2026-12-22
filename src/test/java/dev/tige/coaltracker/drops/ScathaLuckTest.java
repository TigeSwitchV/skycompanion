package dev.tige.coaltracker.drops;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.fishing.FishingBook;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScathaLuckTest {
	private static final String P = "prof";

	private static ScathaLuck with(int spawns) {
		ScathaLuck l = new ScathaLuck();
		for (int i = 0; i < spawns; i++) l.onSpawn(P, 1000 + i);
		return l;
	}

	@Test
	void readsTheSpawnLineOnly() {
		assertTrue(ScathaLuck.isSpawn("You hear the sound of something approaching..."));
		assertTrue(ScathaLuck.isSpawn("  You hear the sound of something approaching… "));
		assertFalse(ScathaLuck.isSpawn("[MVP+] Someone: You hear the sound of something approaching..."));
		assertFalse(ScathaLuck.isSpawn("You hear a faint Moo from the lava... A Moogma appears."));
		assertFalse(ScathaLuck.isSpawn(null));
	}

	@Test
	void knowsTheScathaPetFromItsDropLine() {
		for (String line : new String[]{"PET DROP! Scatha (+150 ✯ Magic Find)", "PET DROP! COMMON Scatha (+212 ✯ Magic Find)", "RARE DROP! Scatha Pet (+150% Magic Find)", "RARE DROP! [Lvl 1] Scatha"})
			assertTrue(ScathaLuck.isPet(DropText.parse(line).item()), line);
		assertFalse(ScathaLuck.isPet("Albino Scatha Skin"));
		assertFalse(ScathaLuck.isPet("Bal"));
		assertFalse(ScathaLuck.isPet(null));
	}

	@Test
	void nothingKnownBeforeTheFirstSpawn() {
		FishingBook.Luck l = new ScathaLuck().luck(P);
		assertEquals(0, l.count());
		assertEquals(0, l.since());
		assertEquals(0, new ScathaLuck().startedAt(P));
	}

	@Test
	void noAverageUntilAPetDrops() {
		FishingBook.Luck l = with(40).luck(P);
		assertEquals(40, l.since());
		assertEquals(0, l.average());
		assertEquals("none yet", FishingBook.verdict(l));
	}

	@Test
	void comparesTheStreakWithWhatCameBeforeIt() {
		ScathaLuck s = with(600);
		s.onPet(P, 1, 5000);
		assertEquals(0, s.luck(P).since());
		assertEquals(600, s.luck(P).average(), 1e-9);
		for (int i = 0; i < 1500; i++) s.onSpawn(P, 6000 + i);
		FishingBook.Luck l = s.luck(P);
		assertEquals(1500, l.since());
		assertEquals(600, l.average(), 1e-9, "the running streak never raises the average it is compared with");
		assertEquals("dry", FishingBook.verdict(l));
		s.onPet(P, 1, 9000);
		assertEquals(1050, s.luck(P).average(), 1e-9);
		assertEquals(2, s.luck(P).count());
	}

	@Test
	void aPetBeforeAnyCountedSpawnGivesNoAverage() {
		ScathaLuck s = new ScathaLuck();
		s.onPet(P, 1, 10);
		assertEquals(1, s.luck(P).count());
		assertEquals(0, s.luck(P).average());
		assertTrue(Double.isNaN(s.luck(P).dryness()));
	}

	@Test
	void profilesAreSeparateAndTheFileKeepsUnknownFields() {
		ScathaLuck s = with(3);
		s.onPet(P, 1, 77);
		s.onSpawn("other", 5);
		s.onSpawn(null, 6);
		ScathaLuck back = new ScathaLuck();
		back.load(s.toJson());
		assertEquals(3, back.spawns(P));
		assertEquals(77, back.luck(P).lastAt());
		assertEquals(1000, back.startedAt(P));
		assertEquals(1, back.spawns("other"));
		assertEquals(1, back.spawns(null));

		ScathaLuck odd = new ScathaLuck();
		odd.load("{\"formatVersion\":1,\"new\":true,\"profiles\":{\"prof\":{\"spawns\":9,\"kills\":4},\"bad\":3}}");
		odd.onSpawn(P, 1);
		var o = JsonParser.parseString(odd.toJson()).getAsJsonObject();
		assertTrue(o.get("new").getAsBoolean());
		assertEquals(4, o.getAsJsonObject("profiles").getAsJsonObject(P).get("kills").getAsInt());
		assertEquals(10, o.getAsJsonObject("profiles").getAsJsonObject(P).get("spawns").getAsInt());
	}
}
