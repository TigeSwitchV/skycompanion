package dev.tige.coaltracker.fishing;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Trophy fish collection and fishing luck (3.8.0, ideas S13 + S14). */
class FishingBookTest {
	private static final String P = "prof";

	@Test
	void namesMatchHowChatAndMenusWriteThem() {
		assertEquals("Obfuscated 1", TrophyFish.canonical("Obfuscated-1"));
		assertEquals("Steaming-Hot Flounder", TrophyFish.canonical("Steaming-Hot Flounder"));
		assertEquals("Blobfish", TrophyFish.canonical("blobfish"));
		assertNull(TrophyFish.canonical("Trophy Fish Rewards"));
		assertEquals(18, TrophyFish.ALL.size());
	}

	@Test
	void readsOdgerLore() {
		long[] c = TrophyFish.odgerCounts(List.of("Some text", "Bronze ✔ (1,204)", "Silver ✔ (31)", " Gold ✔ (1)", "Diamond ✖", "Total: 1,236"));
		assertArrayEquals(new long[]{1204, 31, 1, 0}, c);
		assertNull(TrophyFish.odgerCounts(List.of("Click to view rewards!")));
	}

	@Test
	void parsesTrophyChatWithAndWithoutArticle() {
		assertEquals(new FishingText.Trophy("Obfuscated-1", "BRONZE"), FishingText.parse("TROPHY FISH! You caught an Obfuscated-1 BRONZE."));
		assertEquals(new FishingText.Trophy("Karate Fish", "DIAMOND"), FishingText.parse("TROPHY FISH! You caught a Karate Fish DIAMOND!"));
	}

	@Test
	void trophyCountsAndSinceLast() {
		FishingBook b = new FishingBook();
		assertFalse(b.onTrophy(P, "Gusher", TrophyFish.Tier.BRONZE, 1)); // Odger not read: never "new"
		b.onTrophy(P, "Gusher", TrophyFish.Tier.BRONZE, 2);
		b.onTrophy(P, "Gusher", TrophyFish.Tier.GOLD, 3);
		b.onTrophy(P, "Gusher", TrophyFish.Tier.BRONZE, 4);
		FishingBook.TrophyRow g = b.trophies(P).stream().filter(r -> r.fish().equals("Gusher")).findFirst().orElseThrow();
		assertArrayEquals(new long[]{3, 0, 1, 0}, g.counts());
		assertEquals(1, g.since()[2]);
		assertTrue(g.known()[2]);
		assertEquals(4, g.since()[3]);
		assertFalse(g.known()[3]);
		assertEquals(2, b.tiersOwned(P));
	}

	@Test
	void odgerSetsCountsAndThenNewTiersAreAnnounced() {
		FishingBook b = new FishingBook();
		assertTrue(b.onOdger(P, Map.of("Blobfish", new long[]{10, 4, 0, 0}), 5));
		assertFalse(b.onOdger(P, Map.of("Blobfish", new long[]{10, 4, 0, 0}), 6));
		assertTrue(b.onTrophy(P, "Blobfish", TrophyFish.Tier.GOLD, 7));
		assertFalse(b.onTrophy(P, "Blobfish", TrophyFish.Tier.SILVER, 8));
		assertTrue(b.onTrophy(P, "Gusher", TrophyFish.Tier.BRONZE, 9));
		assertEquals(4, b.tiersOwned(P));
	}

	@Test
	void creatureLuck() {
		FishingBook b = new FishingBook();
		for (int i = 0; i < 99; i++) b.onSeaCreature(P, "Lava Leech", 1, i);
		b.onSeaCreature(P, "Thunder", 1, 100);
		for (int i = 0; i < 150; i++) b.onSeaCreature(P, "Lava Leech", 1, 200 + i);
		FishingBook.Luck t = b.creature(P, "Thunder");
		assertEquals(1, t.count());
		assertEquals(150, t.since());
		assertEquals(250.0, t.average(), 1e-9);
		assertEquals("on track", FishingBook.verdict(t));
		FishingBook.Luck j = b.creature(P, "Lord Jawbus");
		assertEquals(0, j.count());
		assertEquals(0, b.creature("other", "Thunder").count());
		assertEquals("none yet", FishingBook.verdict(j));
		b.onSeaCreature(P, "Thunder", 2, 400); // double hook
		assertEquals(3, b.creature(P, "Thunder").count());
		assertEquals(0, b.creature(P, "Thunder").since());
		assertEquals(252, b.seaCreatures(P));
	}

	@Test
	void dropsCountSeaCreaturesSince() {
		FishingBook b = new FishingBook();
		b.onSeaCreature(P, "Thunder", 1, 1);
		b.onDrop(P, "Magma Core", 2);
		for (int i = 0; i < 5; i++) b.onSeaCreature(P, "Lava Leech", 1, 3 + i);
		assertEquals(5, b.drops(P).get(0).since());
	}

	@Test
	void savesLoadsAndKeepsUnknownFields() {
		FishingBook b = new FishingBook();
		b.onOdger(P, Map.of("Vanille", new long[]{1, 0, 0, 0}), 5);
		b.onTrophy(P, "Vanille", TrophyFish.Tier.SILVER, 6);
		b.onSeaCreature(P, "Thunder", 1, 7);
		b.onDrop(P, "Radioactive Vial", 8);
		String json = b.toJson().replace("\"formatVersion\":1", "\"formatVersion\":1,\"future\":true");
		FishingBook c = new FishingBook();
		c.load(json);
		for (int i = 0; i < 18; i++) {
			assertArrayEquals(b.trophies(P).get(i).counts(), c.trophies(P).get(i).counts());
			assertArrayEquals(b.trophies(P).get(i).since(), c.trophies(P).get(i).since());
			assertArrayEquals(b.trophies(P).get(i).known(), c.trophies(P).get(i).known());
		}
		assertEquals(2, c.tiersOwned(P));
		assertEquals(1, c.creature(P, "Thunder").count());
		assertEquals(1, c.drops(P).size());
		assertEquals(5, c.odgerReadAt(P));
		assertTrue(c.toJson().contains("\"future\":true"));
	}

	@Test
	void trackerTellsTheBookAboutCountedCatches() {
		FishingTracker t = new FishingTracker();
		List<FishingText.Event> seen = new java.util.ArrayList<>();
		t.onCatch = seen::add;
		t.onChat("You hear a massive rumble as Thunder emerges.", 1000); // no bobber: not counted
		assertTrue(seen.isEmpty());
		t.tickHook(true, 2000);
		t.onChat("You hear a massive rumble as Thunder emerges.", 3000);
		assertEquals(1, seen.size());
	}
}
