package dev.tige.coaltracker.slayer;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MaterialRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Slayer lines (3.36.0). No capture of Tige's yet: texts are the wiki's, with Hypixel's indentation. */
class SlayerTest {
	@Test
	void readsQuestLines() {
		assertEquals(SlayerText.Kind.STARTED, SlayerText.kind("  SLAYER QUEST STARTED!"));
		assertEquals(SlayerText.Kind.SLAIN, SlayerText.kind("  NICE! SLAYER BOSS SLAIN!"));
		assertEquals(SlayerText.Kind.COMPLETE, SlayerText.kind("  SLAYER QUEST COMPLETE!"));
		assertEquals(SlayerText.Kind.FAILED, SlayerText.kind("  SLAYER QUEST FAILED!"));
		assertEquals(SlayerText.Kind.FAILED, SlayerText.kind("Your Slayer Quest has been cancelled!"));
		assertNull(SlayerText.kind("   » Slay 2,400 Combat XP worth of Zombies."));
		assertNull(SlayerText.kind("Tige: SLAYER QUEST STARTED! lol"));
	}

	@Test
	void readsLevelAndMeter() {
		SlayerText.Level l = SlayerText.level("   → Wolf Slayer LVL 7 - Next LVL in 79,750 XP!");
		assertEquals(SlayerText.Type.WOLF, l.type());
		assertEquals(7, l.level());
		assertEquals(79_750, l.xpToNext());
		assertFalse(l.maxed());
		SlayerText.Level m = SlayerText.level("   → Zombie Slayer LVL 9 - LVL MAXED OUT!");
		assertTrue(m.maxed());
		assertEquals(SlayerText.Type.ZOMBIE, m.type());
		assertEquals(1_234_567, SlayerText.rngStored("   RNG Meter - 1,234,567 Stored XP"));
		assertEquals(-1, SlayerText.rngStored("RNG Meter"));
	}

	@Test
	void readsDrops() {
		SlayerText.Drop d = SlayerText.drop("RARE DROP! (Foul Flesh) (+170% ✯ Magic Find)");
		assertEquals("Foul Flesh", d.item());
		assertEquals(1, d.count());
		assertEquals("CRAZY RARE", SlayerText.drop("CRAZY RARE DROP! (Warden Heart) (+212 ✯ Magic Find)").rarity());
		assertEquals("Warden Heart", SlayerText.drop("CRAZY RARE DROP! (Warden Heart) (+212 ✯ Magic Find)").item());
		SlayerText.Drop two = SlayerText.drop("RARE DROP! (2x Revenant Catalyst)");
		assertEquals("Revenant Catalyst", two.item());
		assertEquals(2, two.count());
		assertEquals("Scythe Blade", SlayerText.drop("VERY RARE DROP! Scythe Blade").item());
		assertNull(SlayerText.drop("Your RARE DROP is coming"));
	}

	@Test
	void readsQuestFromSidebarAndTab() {
		SlayerText.Quest q = SlayerText.quest(List.of("Slayer Quest", "Revenant Horror V", "(1,234/2,400) Combat XP"));
		assertEquals(SlayerText.Type.ZOMBIE, q.type());
		assertEquals(5, q.tier());
		assertEquals("zombie5", q.key());
		assertEquals("Revenant Horror V", q.label());
		assertEquals(SlayerText.Type.ENDERMAN, SlayerText.quest("Voidgloom Seraph IV").type());
		assertEquals(SlayerText.Type.BLAZE, SlayerText.quest("Inferno Demonlord II").type());
		assertEquals(SlayerText.Type.VAMPIRE, SlayerText.quest("Riftstalker Bloodfiend III").type());
		assertTrue(SlayerText.bossUp(List.of("Slayer Quest", "Slay the boss!")));
		assertFalse(SlayerText.bossUp(List.of("Slayer Quest", "Boss slain!")));
		assertNull(SlayerText.quest("Zombie Slayer 9"));
	}

	@Test
	void costsAndXp() {
		SlayerText.Quest rev5 = new SlayerText.Quest(SlayerText.Type.ZOMBIE, 5);
		assertEquals(100_000, SlayerText.cost(rev5));
		assertEquals(50_000, SlayerText.cost(rev5, true));
		assertEquals(1500, SlayerText.xp(rev5));
		assertEquals(150_000, SlayerText.cost(new SlayerText.Quest(SlayerText.Type.BLAZE, 4)));
		assertEquals(0, SlayerText.cost(new SlayerText.Quest(SlayerText.Type.VAMPIRE, 3)));
		assertEquals(60, SlayerText.xp(new SlayerText.Quest(SlayerText.Type.VAMPIRE, 3)));
	}

	@Test
	void readsMeterMenu() {
		assertEquals(SlayerText.Type.ZOMBIE, SlayerText.meterMenu("Zombie Slayer RNG Meter"));
		assertNull(SlayerText.meterMenu("Slayer"));
		SlayerText.Meter m = SlayerText.meterItem("Warden Heart", List.of("Zombie Slayer", "", "Progress: 41.2%", "1.2M/3M", "", "SELECTED", "Click to deselect!"));
		assertEquals("Warden Heart", m.drop());
		assertEquals(1_200_000, m.stored());
		assertEquals(3_000_000, m.goal());
		assertEquals(40.0, m.percent(), 1e-9);
		assertNull(SlayerText.meterItem("Snake Rune", List.of("1.2M/3M", "Click to select!")));
		SlayerText.Meter exact = SlayerText.meterItem("Scythe Blade", List.of("123,456/400,000", "SELECTED"));
		assertEquals(123_456, exact.stored());
	}

	/** One full boss: quest start, sidebar tier, boss up, slain, complete, level, meter, drop. */
	@Test
	void tracksABoss() {
		SlayerTracker t = new SlayerTracker();
		t.priceOf = name -> name.equals("Foul Flesh") ? 20_000 : 0;
		double[] coins = {0};
		t.onDropCoins = v -> coins[0] += v;
		t.load(Map.of("zombie", "9|0|true"), Map.of("zombie", "Warden Heart|1000000|3000000"));
		long now = 1_000_000;
		assertFalse(t.isSlaying(now));
		assertTrue(t.onChat("  SLAYER QUEST STARTED!", now));
		assertTrue(t.isSlaying(now));
		t.startSession(now + 50); // the session starts on the next tick
		SlayerText.Quest rev5 = new SlayerText.Quest(SlayerText.Type.ZOMBIE, 5);
		assertEquals(100_000, t.observe(rev5, false, false, now + 500));
		assertEquals(0, t.observe(rev5, false, false, now + 1000), "cost is charged once");
		t.observe(rev5, true, false, now + 60_000);
		assertTrue(t.bossUp());
		t.onChat("  NICE! SLAYER BOSS SLAIN!", now + 90_000);
		t.onChat("  SLAYER QUEST COMPLETE!", now + 90_100);
		t.onChat("   → Zombie Slayer LVL 9 - LVL MAXED OUT!", now + 90_200);
		t.onChat("   RNG Meter - 1,001,500 Stored XP", now + 90_300);
		t.onChat("RARE DROP! (Foul Flesh) (+170% ✯ Magic Find)", now + 91_000);
		assertEquals(1, t.started());
		assertEquals(1, t.slain());
		assertEquals(1, t.completed());
		assertEquals(100_000, t.questCost());
		assertEquals(30_000, t.avgKillMs());
		assertEquals(60_000 - 50, t.byQuest().get("zombie5").avgSpawnMs(), 600);
		assertEquals(20_000, coins[0], 1e-9);
		assertEquals(1500, t.xpGained());
		assertEquals((3_000_000 - 1_001_500 + 1499) / 1500, t.bossesToMeter(rev5));
		assertTrue(t.meterPercent(SlayerText.Type.ZOMBIE) > 33);
		assertEquals("1001500", t.savedMeters().get("zombie").split("\\|")[1]);
		// Still slaying for 5 minutes after the kill, then over.
		assertTrue(t.isSlaying(now + 90_000 + 4 * 60_000));
		assertFalse(t.isSlaying(now + 90_000 + 6 * 60_000));
		JsonObject j = t.toJson();
		assertEquals(1, j.get("bosses").getAsLong());
		assertEquals(100_000, j.get("questCost").getAsLong());
		assertEquals("Revenant Horror V", j.get("mainQuest").getAsString());
		assertEquals(1, j.getAsJsonObject("byQuest").getAsJsonObject("zombie5").get("slain").getAsLong());
		assertEquals("Foul Flesh", j.getAsJsonArray("rareDrops").get(0).getAsString());
	}

	@Test
	void dropOutsideSlayerIsIgnoredAndTrackedItemsAreNotValuedTwice() {
		SlayerTracker t = new SlayerTracker();
		t.priceOf = name -> 1_000;
		t.countedElsewhere = name -> name.equals("Revenant Flesh");
		double[] coins = {0};
		t.onDropCoins = v -> coins[0] += v;
		assertFalse(t.onChat("RARE DROP! (Foul Flesh)", 5_000));
		t.onChat("SLAYER QUEST STARTED!", 10_000);
		t.startSession(10_000);
		t.onChat("RARE DROP! (Revenant Flesh)", 11_000);
		assertEquals(0, coins[0], 1e-9);
		assertEquals(1, t.drops().get("Revenant Flesh"));
		t.onChat("SLAYER QUEST FAILED!", 12_000);
		assertEquals(1, t.failed());
		assertFalse(t.activeNow(12_000));
	}

	@Test
	void questTimesOut() {
		SlayerTracker t = new SlayerTracker();
		t.onChat("SLAYER QUEST STARTED!", 0);
		assertTrue(t.activeNow(60_000));
		assertFalse(t.activeNow(SlayerTracker.QUEST_TIMEOUT_MS + 1));
	}

	@Test
	void slayerMaterialsAndActivity() {
		assertEquals(Activity.SLAYER, Activity.of("slayer"));
		assertEquals(Activity.SLAYER, MaterialRegistry.byKey("REVENANT_FLESH").activity);
		assertTrue(MaterialRegistry.byKey("NULL_SPHERE").countsIn(Activity.SLAYER));
		assertFalse(MaterialRegistry.byKey("NULL_SPHERE").countsIn(Activity.MINING));
	}

	@Test
	void hudMeterLine() {
		SlayerTracker t = new SlayerTracker();
		SlayerText.Quest rev5 = new SlayerText.Quest(SlayerText.Type.ZOMBIE, 5);
		assertNull(SlayerView.meterLine(t, rev5, 20));
		t.load(Map.of(), Map.of("zombie", "Warden Heart|1500000|3000000"));
		String line = SlayerView.meterLine(t, rev5, 20);
		assertTrue(line.contains("50.0%"), line);
		assertTrue(line.contains("1.0k bosses") && line.contains("2.1 days"), line);
		assertEquals("LVL 9 (max)", SlayerView.level(new SlayerText.Level(SlayerText.Type.ZOMBIE, 9, 0, true)));
	}

	@Test
	void bookIdsFromDropNames() {
		assertEquals(java.util.List.of("ENCHANTMENT_CHIMERA_1", "ENCHANTMENT_ULTIMATE_CHIMERA_1"), SlayerText.bookIds("Enchanted Book (Chimera I)"));
		assertEquals(java.util.List.of("ENCHANTMENT_CHIMERA_1", "ENCHANTMENT_ULTIMATE_CHIMERA_1"), SlayerText.bookIds("Chimera 1"));
		assertEquals(java.util.List.of("ENCHANTMENT_LOOTING_7", "ENCHANTMENT_ULTIMATE_LOOTING_7"), SlayerText.bookIds("Enchanted Book (Looting VII)"));
		assertEquals(java.util.List.of("ENCHANTMENT_ULTIMATE_WISE_5"), SlayerText.bookIds("Ultimate Wise V"));
		assertEquals(java.util.List.of("ENCHANTMENT_BANE_OF_ARTHROPODS_6", "ENCHANTMENT_ULTIMATE_BANE_OF_ARTHROPODS_6"), SlayerText.bookIds("Enchanted Book (Bane of Arthropods VI)"));
		assertTrue(SlayerText.bookIds("Enchanted Book").isEmpty());
		assertTrue(SlayerText.bookIds("Daedalus Stick").isEmpty());
		assertTrue(SlayerText.bookIds(null).isEmpty());
	}

	/** Sven Packmaster V (0.28): the sidebar may name the quest or the boss's own name; texts unconfirmed (U7). */
	@Test
	void readsSvenTierFive() {
		SlayerText.Quest sven5 = new SlayerText.Quest(SlayerText.Type.WOLF, 5);
		assertEquals(sven5, SlayerText.quest("Sven Packmaster V"));
		assertEquals(sven5, SlayerText.quest("Packmaster Soul V"));
		assertEquals(sven5, SlayerText.quest(" Packmaster Soul "));
		assertEquals(5, SlayerText.quest("Atoned Horror").tier());
		assertNull(SlayerText.quest("Sven Packmaster"), "tiers I to IV always show their tier");
		assertNull(SlayerText.quest("Bestiary: Packmaster Soul 3"));
		assertEquals("Sven Packmaster V", sven5.label());
		assertEquals(100_000, SlayerText.cost(sven5));
		assertEquals(1500, SlayerText.xp(sven5));
	}

	@Test
	void shardIdsFromDropNames() {
		assertEquals("SHARD_PACKMASTER", SlayerText.shardId("Packmaster Shard"));
		assertEquals("SHARD_PARAGON", SlayerText.shardId(" Paragon Shard "));
		assertNull(SlayerText.shardId("Shard"));
		assertNull(SlayerText.shardId("Overflux Capacitor"));
		assertNull(SlayerText.shardId(null));
	}

	@Test
	void petDropsWhileSlayingCountInTheProfit() {
		SlayerTracker t = new SlayerTracker();
		t.petPriceOf = item -> item.equals("COMMON Hound") ? 27_000 : 0;
		double[] coins = {0};
		t.onDropCoins = v -> coins[0] += v;
		assertFalse(t.onChat("PET DROP! COMMON Hound (+150 ✯ Magic Find)", 5_000), "not slaying");
		t.onChat("SLAYER QUEST STARTED!", 10_000);
		t.startSession(10_000);
		assertTrue(t.onChat("PET DROP! COMMON Hound (+150 ✯ Magic Find)", 11_000));
		assertTrue(t.onChat("PET DROP! Ender Dragon", 12_000));
		assertEquals(27_000, coins[0], 1e-9);
		assertEquals(27_000, t.dropCoins(), 1e-9);
		assertEquals(List.of("COMMON Hound", "Ender Dragon"), t.rareDrops());
		assertEquals(1, t.drops().get("COMMON Hound"));
		assertFalse(t.dropValue().containsKey("Ender Dragon"));
	}
}
