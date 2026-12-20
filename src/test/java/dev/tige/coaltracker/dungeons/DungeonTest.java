package dev.tige.coaltracker.dungeons;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Dungeon run log (3.37.0). No capture of Tige's yet: texts are the wiki's, with Hypixel's centring. */
class DungeonTest {
	static final DungeonText.Floor F7 = new DungeonText.Floor(false, 7), M5 = new DungeonText.Floor(true, 5);

	@Test
	void readsFloorsAndSidebar() {
		assertEquals(F7, DungeonText.floorFromSidebar(List.of("Purse: 1,000", " ⏣ The Catacombs (F7)")));
		assertEquals(M5, DungeonText.floorFromSidebar(List.of("⏣ The Catacombs (M5)")));
		assertEquals("E", DungeonText.floorFromSidebar(List.of("⏣ The Catacombs (E)")).key());
		assertNull(DungeonText.floorFromSidebar(List.of("⏣ Dungeon Hub")));
		assertEquals(5 * 60_000 + 12_000, DungeonText.timeElapsed(List.of("Time Elapsed: 05m 12s")));
		assertEquals(-1, DungeonText.timeElapsed(List.of("Starting in: 0s")));
		assertEquals(M5, DungeonText.Floor.of("m5"));
		assertEquals("Master Mode Floor V", M5.label());
		assertTrue(F7.order() < M5.order());
	}

	@Test
	void readsEndSummary() {
		assertInstanceOf(DungeonText.Started.class, DungeonText.line("[NPC] Mort: Here, I found this map when I first entered the dungeon."));
		assertEquals(new DungeonText.Header(F7), DungeonText.line("                         The Catacombs - Floor VII"));
		assertEquals(new DungeonText.Header(M5), DungeonText.line("  Master Mode The Catacombs - Floor V"));
		assertEquals(new DungeonText.Score(304, "S+"), DungeonText.line("                    Team Score: 304 (S+) (NEW RECORD!)"));
		assertEquals(new DungeonText.Score(232, "A"), DungeonText.line("Team Score: 232 (A)"));
		DungeonText.Defeated d = (DungeonText.Defeated) DungeonText.line("        ☠ Defeated Maxor, Storm, Goldor, and Necron in 05m 12s");
		assertEquals("Maxor, Storm, Goldor, and Necron", d.boss());
		assertEquals(312_000, d.ms());
		assertEquals(new DungeonText.Xp("Catacombs", 250_000), DungeonText.line("   +250,000 Catacombs Experience"));
		assertEquals(new DungeonText.Xp("Mage", 56_000.5), DungeonText.line("+56,000.5 Mage Experience"));
		assertEquals(new DungeonText.Death(true), DungeonText.line(" ☠ You were killed by Livid and became a ghost."));
		assertEquals(new DungeonText.Death(false), DungeonText.line(" ☠ Tige was killed by Lost Adventurer and became a ghost."));
		assertInstanceOf(DungeonText.NotEnough.class, DungeonText.line("You don't have enough coins to open this chest!"));
		assertNull(DungeonText.line("Tige: Team Score lol"));
		assertNull(DungeonText.line("[Sacks] +2 items."));
	}

	/** QA1: deaths and "not enough coins" lines happen all over SkyBlock; only those during a run or a chest buy are dungeon proof. */
	@Test
	void onlyDungeonLinesCountForFeatureHealth() {
		DungeonText.Line death = DungeonText.line(" ☠ You were killed by Goblin.");
		DungeonText.Line broke = DungeonText.line("You don't have enough coins!");
		assertNull(DungeonText.readerId(death, false, false));
		assertEquals("chat.dungeon.death", DungeonText.readerId(death, true, false));
		assertNull(DungeonText.readerId(broke, true, false));
		assertEquals("menu.dungeon.buy", DungeonText.readerId(broke, false, true));
		// Lines only a dungeon prints always count.
		assertEquals("chat.dungeon.start", DungeonText.readerId(new DungeonText.Started(), false, false));
		assertEquals("chat.dungeon.score", DungeonText.readerId(new DungeonText.Score(300, "S+"), false, false));
		assertEquals("chat.dungeon.xp", DungeonText.readerId(new DungeonText.Xp("Mage", 1), false, false));
	}

	@Test
	void readsChestMenus() {
		assertEquals(DungeonText.Chest.BEDROCK, DungeonText.chestMenu("Bedrock Chest"));
		assertEquals(DungeonText.Chest.WOOD, DungeonText.chestMenu("Wood Chest"));
		assertNull(DungeonText.chestMenu("Large Chest"));
		assertEquals(M5, DungeonText.croesusRunMenu("Master Mode The Catacombs - Floor V"));
		assertEquals(F7, DungeonText.croesusRunMenu("The Catacombs - Floor VII"));
		assertEquals(new DungeonText.Cost(4_000_000, true), DungeonText.cost(List.of("Purchase this chest to receive the", "rewards above.", "", "Cost", "4,000,000 Coins", "Dungeon Chest Key", "", "Click to open!")));
		assertEquals(new DungeonText.Cost(0, false), DungeonText.cost(List.of("Cost", "FREE")));
		assertNull(DungeonText.cost(List.of("Already opened!")));
		DungeonText.Reward e = DungeonText.reward("Wither Essence x20", List.of(), "", 1);
		assertEquals("ESSENCE_WITHER", e.id());
		assertEquals(20, e.count());
		DungeonText.Reward b = DungeonText.reward("Enchanted Book", List.of("Ultimate Wise I", "", "Increases..."), "ENCHANTED_BOOK", 1);
		assertEquals("ENCHANTMENT_ULTIMATE_WISE_1", b.id());
		assertEquals("ENCHANTMENT_INFINITE_QUIVER_10", DungeonText.enchantId("Infinite Quiver X"));
		DungeonText.Reward h = DungeonText.reward("Necron's Handle", List.of(), "NECRON_HANDLE", 1);
		assertEquals("NECRON_HANDLE", h.id());
		assertNull(DungeonText.reward("Open Reward Chest", List.of(), "", 1));
		assertNull(DungeonText.reward(" ", List.of(), "", 1));
		assertTrue(DungeonText.rerollButton("Reroll Chest", List.of("Cost", "1x Kismet Feather")));
		assertEquals(Map.of("Ender Pearl", 2L), DungeonText.sackRemoved("Removed items:\n -2 Ender Pearl (Combat Sack)\n +1 Revive Stone (Dungeon Sack)"));
		assertEquals(45.3, DungeonText.secretsPercent(List.of(" Secrets Found: 45.3%")), 1e-9);
		assertEquals(5, DungeonText.crypts(List.of(" Crypts: 5")));
		assertTrue(DungeonText.dungeonHub("Dungeon Hub"));
	}

	private static DungeonRun.ChestBuy buy(DungeonText.Chest c, double value, long cost) {
		DungeonRun.ChestBuy b = new DungeonRun.ChestBuy();
		b.chest = c;
		b.value = value;
		b.coinCost = cost;
		b.items.add(new DungeonRun.Item("Necron's Handle", 1, value));
		return b;
	}

	@Test
	void logsARunWithLootAndCosts() {
		DungeonTracker t = new DungeonTracker();
		double[] coins = {0}, costs = {0};
		t.onLoot = v -> coins[0] += v;
		t.onCost = v -> costs[0] += v;
		long now = 1_000_000;
		t.startSession(now);
		t.observe(null, -1, true, "p1", now);
		assertTrue(t.activeNow(now) == false || !t.isDungeoning(now)); // the hub alone is not dungeons
		t.observe(F7, -1, false, "p1", now += 500);
		assertTrue(t.inDungeon());
		t.onChat("[NPC] Mort: Here, I found this map when I first entered the dungeon.", now += 20_000);
		t.observe(F7, 30_000, false, "p1", now += 30_000);
		t.onChat("☠ You were killed by Livid and became a ghost.", now += 60_000);
		t.onChat("The Catacombs - Floor VII", now += 300_000);
		t.onChat("Team Score: 304 (S+)", now);
		t.onChat("☠ Defeated Maxor, Storm, Goldor, and Necron in 06m 30s", now);
		t.onChat("+250,000 Catacombs Experience", now);
		t.onChat("+56,000 Mage Experience", now);
		t.onChat("☠ Tige was killed by nobody and became a ghost.", now); // after the score: not counted
		DungeonRun r = t.current();
		assertTrue(r.finished);
		assertEquals(390_000, r.runMs());
		assertEquals(1, r.deaths);
		assertEquals(1, r.ownDeaths);
		assertEquals("Mage", r.className);
		t.consumed(Map.of("Ender Pearl", 3L), 30_000);
		t.chestBought(buy(DungeonText.Chest.BEDROCK, 150_000_000, 4_000_000), null, "p1", now += 5_000);
		assertEquals(1, r.chests.size());
		assertEquals(150_000_000 - 4_000_000 - 30_000, r.profit(), 1e-6);
		assertEquals(150_000_000, coins[0], 1e-6);
		assertEquals(4_030_000, costs[0], 1e-6);
		t.observe(null, -1, true, "p1", now += 1_000);
		t.observe(null, -1, true, "p1", now += 5_000); // left
		assertFalse(t.inDungeon());
		assertTrue(t.isDungeoning(now));
		assertTrue(t.activeNow(now)); // in the hub between runs
		assertFalse(t.isDungeoning(now + 6 * 60_000)); // 5 min after the last run
		JsonObject part = t.toJson();
		assertEquals(1, part.get("runs").getAsInt());
		assertEquals(1, part.get("finished").getAsInt());
		assertEquals(1, part.get("sPlus").getAsInt());
		assertEquals("F7", part.get("mainFloor").getAsString());
		assertEquals(150_000_000, part.get("lootValue").getAsLong());
	}

	@Test
	void leftEarlyRunIsNotFinished() {
		DungeonTracker t = new DungeonTracker();
		long now = 5_000_000;
		t.startSession(now);
		t.observe(M5, 10_000, false, "p1", now);
		t.observe(null, -1, false, "p1", now += 10_000);
		DungeonRun r = t.last();
		assertFalse(r.finished);
		assertTrue(r.endedAt > 0);
		assertEquals(0, t.sessionFinished());
		assertEquals(1, t.sessionRunCount());
	}

	@Test
	void croesusClaimsMatchTheirRun() {
		DungeonTracker t = new DungeonTracker();
		long now = 10_000_000;
		// Two finished F7 runs and one M5 run, then a Croesus visit in a later session.
		for (DungeonText.Floor f : List.of(F7, F7, M5)) {
			t.observe(f, 1_000, false, "p1", now += 1_000);
			t.onChat("Team Score: 300 (S+)", now += 300_000);
			t.observe(null, -1, true, "p1", now += 5_000);
			t.observe(null, -1, true, "p1", now += 5_000);
		}
		List<DungeonRun> runs = t.runs();
		t.endSession();
		t.startSession(now += 3_600_000);
		DungeonRun got = t.chestBought(buy(DungeonText.Chest.BEDROCK, 10, 2), F7, "p1", now += 1_000);
		assertSame(runs.get(1), got); // newest F7 run
		DungeonRun got2 = t.chestBought(buy(DungeonText.Chest.BEDROCK, 10, 2), F7, "p1", now += 1_000);
		assertSame(runs.get(0), got2); // the newer one has a Bedrock chest already
		assertNull(t.chestBought(buy(DungeonText.Chest.BEDROCK, 10, 2), F7, "p1", now += 1_000)); // none left
		assertSame(runs.get(2), t.chestBought(buy(DungeonText.Chest.OBSIDIAN, 10, 2), M5, "p1", now += 1_000));
		assertNull(t.runFor(DungeonText.Chest.GOLD, F7, "other-profile", now));
		assertNull(t.runFor(DungeonText.Chest.GOLD, F7, "p1", now + 49L * 3_600_000)); // Croesus keeps 2 days
		JsonObject part = t.toJson();
		assertEquals(0, part.get("runs").getAsInt());
		assertEquals(4, part.getAsJsonArray("croesusLater").size());
		assertEquals(40, part.get("lootValue").getAsLong());
	}

	@Test
	void decreasesAndFloorStats() {
		assertEquals(Map.of("ENDER_PEARL", 3L, "SUPERBOOM_TNT", 2L),
				DungeonTracker.decreases(Map.of("ENDER_PEARL", 16L, "SUPERBOOM_TNT", 2L, "HYPERION", 1L), Map.of("ENDER_PEARL", 13L, "HYPERION", 1L, "DECOY", 4L)));
		DungeonRun a = new DungeonRun(1, F7), b = new DungeonRun(2, F7), c = new DungeonRun(3, M5);
		a.finished = b.finished = true;
		a.grade = "S+";
		a.score = 310;
		b.grade = "S";
		b.score = 280;
		a.bossMs = 300_000;
		a.bossKilled = true;
		b.startedAt = 10;
		b.endedAt = 400_010;
		var f = DungeonTracker.byFloor(List.of(a, b, c));
		assertEquals(List.of("F7", "M5"), List.copyOf(f.keySet()));
		assertEquals(2, f.get("F7").finished);
		assertEquals(50, f.get("F7").sPlusRate(), 1e-9);
		assertEquals(350_000, f.get("F7").avgMs());
		assertEquals(300_000, f.get("F7").bestMs);
		assertEquals(295, f.get("F7").avgScore(), 1e-9);
		assertEquals(1, f.get("M5").runs);
		assertEquals(0, f.get("M5").finished);
	}

	@Test
	void runJsonRoundTrips() {
		DungeonRun r = new DungeonRun(42, M5);
		r.profile = "p1";
		r.finished = r.bossKilled = true;
		r.bossMs = 200_000;
		r.score = 300;
		r.grade = "S+";
		r.className = "Berserk";
		r.cataXp = 100;
		r.consumed.put("Ender Pearl", 2L);
		r.consumedCost = 20;
		DungeonRun.ChestBuy b = buy(DungeonText.Chest.OBSIDIAN, 1000, 100);
		b.kismets = 1;
		b.kismetCost = 50;
		b.croesus = true;
		r.chests.add(b);
		DungeonRun back = DungeonRun.fromJson(r.toJson());
		assertEquals(r.toJson(), back.toJson());
		assertEquals(1000 - 100 - 50 - 20, back.profit(), 1e-9);
		assertTrue(back.hasChest(DungeonText.Chest.OBSIDIAN));
		// The log loads older runs and skips ones already known.
		DungeonTracker t = new DungeonTracker();
		t.load(List.of(back, DungeonRun.fromJson(r.toJson())));
		assertEquals(1, t.runs().size());
	}
}
