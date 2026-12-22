package dev.tige.coaltracker.fishing;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Fishing lines from Tige's capture of 2026-11-22 (lava fishing on the Crimson Isle), and detection. */
class FishingTest {
	@Test
	void parsesTheCapturedLines() {
		assertEquals(new FishingText.SeaCreature("Lava Leech", false), FishingText.parse("A small but fearsome Lava Leech emerges."));
		assertEquals(new FishingText.SeaCreature("Magma Slug", true), FishingText.parse("DOUBLE HOOK! From beneath the lava appears a Magma Slug."));
		assertEquals(new FishingText.SeaCreature("Moogma", false), FishingText.parse("You hear a faint Moo from the lava... A Moogma appears."));
		assertEquals(new FishingText.SeaCreature("Pyroclastic Worm", false), FishingText.parse("You feel the heat radiating as a Pyroclastic Worm surfaces."));
		assertEquals(new FishingText.SeaCreature("Lava Flame", false), FishingText.parse("A Lava Flame flies out from beneath the lava."));
		assertEquals(new FishingText.SeaCreature("Thunder", false), FishingText.parse("You hear a massive rumble as Thunder emerges."));
		assertEquals(new FishingText.Trophy("Blobfish", "SILVER"), FishingText.parse("TROPHY FISH! You caught Blobfish SILVER!"));
		assertEquals(new FishingText.Treasure("good", "Sulphur", 53), FishingText.parse("GOOD CATCH! You caught a Sulphur x53!"));
		assertEquals(new FishingText.RareDrop("Moogma Leggings"), FishingText.parse("RARE DROP! Moogma Leggings (+135 Magic Find)"));
		assertEquals(new FishingText.RareDrop("Slug Boots"), FishingText.parse("RARE DROP! Slug Boots (+131 Magic Find)"));
	}

	@Test
	void ignoresOtherLines() {
		assertNull(FishingText.parse("+5 Kill Combo +5☯ Combat Wisdom"));
		assertNull(FishingText.parse("CHARM! You charmed the Thunder and received 1 Thunder Shard!"));
		assertNull(FishingText.parse("BESTIARY Thunder 1"));
		assertNull(FishingText.parse("Your Kill Combo has expired! You reached a 9 Kill Combo!"));
	}

	@Test
	void aNewDoubleHookWordingStillCounts() {
		assertEquals(new FishingText.SeaCreature("Unknown sea creature", true), FishingText.parse("DOUBLE HOOK! Something new rises."));
	}

	@Test
	void catchesOnlyCountWithTheBobberOut() {
		FishingTracker f = new FishingTracker();
		long t = 1_000_000;
		assertFalse(f.onChat("A Lava Flame flies out from beneath the lava.", t));
		assertFalse(f.isFishing(t));
		f.tickHook(true, t + 1000);
		assertTrue(f.onChat("A Lava Flame flies out from beneath the lava.", t + 2000));
		assertTrue(f.isFishing(t + 2000));
	}

	@Test
	void fishingEndsAfterTheQuietTime() {
		FishingTracker f = new FishingTracker();
		f.endMinutes = () -> 5;
		long t = 1_000_000;
		f.tickHook(true, t);
		f.onChat("A Lava Flame flies out from beneath the lava.", t + 1000);
		assertTrue(f.isFishing(t + 4 * 60_000));
		assertFalse(f.isFishing(t + 6 * 60_000 + 1000));
	}

	@Test
	void theCatchThatStartedFishingCountsInTheNewSession() {
		FishingTracker f = new FishingTracker();
		long t = 1_000_000;
		f.tickHook(true, t);
		f.onChat("DOUBLE HOOK! From beneath the lava appears a Magma Slug.", t + 1000);
		f.startSession(t + 1500);
		f.onChat("TROPHY FISH! You caught Blobfish SILVER!", t + 3000);
		f.onChat("RARE DROP! Slug Boots (+131 Magic Find)", t + 4000);
		assertEquals(2, f.seaCreatures());
		assertEquals(1, f.doubleHooks());
		assertEquals(1, f.trophyCount());
		JsonObject j = f.toJson();
		assertEquals(2, j.getAsJsonObject("byCreature").get("Magma Slug").getAsLong());
		assertEquals(1, j.getAsJsonObject("trophyFish").getAsJsonObject("Blobfish").get("SILVER").getAsLong());
		assertEquals("Slug Boots", j.getAsJsonArray("rareDrops").get(0).getAsString());
	}

	@Test
	void castsAreCountedOncePerThrow() {
		FishingTracker f = new FishingTracker();
		f.startSession(0);
		f.tickHook(true, 10);
		f.tickHook(true, 60);
		f.tickHook(false, 110);
		f.tickHook(true, 160);
		assertEquals(2, f.casts());
	}

	@Test
	void rareDropsOutsideFishingAreIgnored() {
		FishingTracker f = new FishingTracker();
		f.startSession(0);
		assertFalse(f.onChat("RARE DROP! Slug Boots (+131 Magic Find)", 100));
		assertTrue(f.rareDrops().isEmpty());
	}

	@Test
	void aWarpEndsFishingAtOnce() {
		FishingTracker f = new FishingTracker();
		long t = 1_000_000;
		f.tickHook(true, t);
		f.onChat("A Lava Flame flies out from beneath the lava.", t + 1000);
		assertTrue(f.isFishing(t + 2000));
		f.stopFishing();
		assertFalse(f.isFishing(t + 3000));
		assertFalse(f.castRecently(t + 3000));
	}

	/** The two 0.28 Hub lines (idea U7), and small wording changes that must not lose a catch. */
	@Test
	void readsTheHubPoolAndToleratesCapitalsAndDashes() {
		assertEquals(new FishingText.SeaCreature("Outpost Protector", false), FishingText.parse("You have awoken the Outpost Protector, prepare for a battle!"));
		assertEquals(new FishingText.SeaCreature("Hub Guardian", true), FishingText.parse("DOUBLE HOOK! You've discovered a Hub Guardian of the sea."));
		assertEquals("Hub Guardian", ((FishingText.SeaCreature) FishingText.parse("You've discovered a Hub Guardian of the Sea.")).name());
		assertEquals("Night Squid", ((FishingText.SeaCreature) FishingText.parse("Pitch Darkness reveals a Night Squid.")).name());
		assertEquals("Puddle Jumper", ((FishingText.SeaCreature) FishingText.parse("A Puddle Jumper is preparing for liftoff - cast your rod into it and hold on tight!")).name());
		assertEquals("Yeti", ((FishingText.SeaCreature) FishingText.parse("What is this creature!?")).name());
		assertEquals("Mithril Grubber", ((FishingText.SeaCreature) FishingText.parse("A leech of the mines surfaces... you've caught a Bloated Mithril Grubber.")).name());
		assertNull(FishingText.parse("[MVP+] Someone: You've discovered a Hub Guardian of the sea."));
		assertNull(FishingText.parse("You've discovered a Hub Guardian of the sea. nice"));
	}

	@Test
	void everyCreatureLineIsReadAsItsOwnCreature() {
		assertEquals(89, FishingText.creatureNames().size(), "the wiki's 86 catchable creatures plus 3 old names");
		java.util.Set<String> letters = new java.util.HashSet<>();
		for (String[] sp : FishingText.SPAWNS) {
			assertEquals(new FishingText.SeaCreature(sp[1], false), FishingText.parse(sp[0]), sp[0]);
			if (!letters.add(FishingText.letters(sp[0]))) fail("the same line twice: " + sp[0]);
		}
	}
}
