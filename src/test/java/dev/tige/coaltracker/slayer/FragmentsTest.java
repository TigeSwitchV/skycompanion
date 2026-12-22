package dev.tige.coaltracker.slayer;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.drops.DropText;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Slayer Fragments log (S26). No capture of a fragment drop exists yet, so the drop lines here are guesses at the wording. */
class FragmentsTest {
	private static final SlayerText.Quest WOLF5 = new SlayerText.Quest(SlayerText.Type.WOLF, 5);
	private static final long H = 3_600_000L;

	/** Costs from the item list repo's recipes on 2026-12-20: 4 per armor piece, 18 per weapon, 20 for the chase items. */
	@Test
	void upgradeCosts() {
		assertEquals(5, Fragments.Kind.values().length);
		Set<String> ids = new HashSet<>();
		for (Fragments.Kind k : Fragments.Kind.values()) {
			assertNotEquals(SlayerText.Type.VAMPIRE, k.type);
			assertTrue(k.id.endsWith("_FRAGMENT") && k.item.endsWith(" Fragment"));
			for (Fragments.Upgrade u : k.upgrades) {
				assertEquals(u.ids().size() == 4 ? 16 : u.cost(), u.cost());
				assertTrue(Set.of(16, 18, 20).contains(u.cost()), u.name());
				for (String id : u.ids()) assertTrue(ids.add(id), id + " twice");
			}
		}
		assertEquals(28, ids.size());
		assertEquals("REVENANT_FRAGMENT", Fragments.Kind.REVENANT.id);
		assertEquals(List.of("REAPER_MASK", "REAPER_CHESTPLATE", "REAPER_LEGGINGS", "REAPER_BOOTS"), Fragments.Kind.REVENANT.upgrades.get(0).ids());
		assertTrue(Fragments.isUpgraded("STARRED_TERMINATOR"));
		assertFalse(Fragments.isUpgraded("TERMINATOR"));
		assertFalse(Fragments.isUpgraded("STARRED_SHADOW_FURY"));
	}

	@Test
	void readsAnyAnnouncementThatNamesAFragment() {
		for (String line : List.of("RARE DROP! Sven Fragment", "  RARE DROP! (Sven Fragment)", "VERY RARE DROP! (Sven Fragment) (+170% ✯ Magic Find)",
				"SLAYER DROP! You found a Sven Fragment!", "RARE DROP! You got a Sven Fragment from Sven Alpha!")) {
			Fragments.Found f = Fragments.drop(line);
			assertNotNull(f, line);
			assertEquals(Fragments.Kind.SVEN, f.kind());
			assertEquals(1, f.count());
			assertEquals("Sven Fragment", SlayerText.drop(line).item(), line);
			assertEquals("Sven Fragment", DropText.parse(line).item(), line);
		}
		assertEquals(2, Fragments.drop("RARE DROP! (2x Voidgloom Fragment)").count());
		assertEquals(3, Fragments.drop("RARE DROP! Inferno Fragment x3").count());
		assertEquals("VERY RARE", SlayerText.drop("VERY RARE DROP! (Tarantula Fragment)").rarity());
		assertEquals("VERY RARE", DropText.parse("VERY RARE DROP! (Tarantula Fragment)").rarity());
		assertEquals(170, DropText.parse("RARE DROP! (Sven Fragment) (+170% ✯ Magic Find)").magicFind());
	}

	@Test
	void otherLinesAreNotDrops() {
		for (String line : List.of("Tige: RARE DROP! Sven Fragment", "[MVP+] Tige: RARE DROP! Sven Fragment", "Party > Tige: RARE DROP! Sven Fragment",
				"[Bazaar] Bought 4x Sven Fragment for 800,000 coins!", "[Sacks] +1 item.", "You sold Sven Fragment x4 for 40,000 Coins!", "+ 4x Sven Fragment")) {
			assertNull(Fragments.drop(line), line);
			assertFalse(Fragments.unread(line), line);
		}
		assertNull(Fragments.drop("RARE DROP! (Livid Fragment)"));
		assertNull(Fragments.drop("RARE DROP! (Foul Flesh)"));
		assertNull(Fragments.drop(null));
		assertFalse(Fragments.unread(null));
		// Not understood, but worth a sample for Feature Health.
		assertTrue(Fragments.unread("LOOT SHARE You received a Sven Fragment for assisting Tige"));
		assertFalse(Fragments.unread("RARE DROP! Sven Fragment"));
	}

	@Test
	void stillNeeded() {
		Set<String> ids = Set.of("STARRED_WOLFHOUND_HELMET", "WOLFHOUND_CHESTPLATE", "POOCH_SWORD", "STARRED_VENGEFUL_MONARCH_GLOVES");
		List<Fragments.State> s = Fragments.states(Fragments.Kind.SVEN, ids, 5);
		assertEquals(1, s.get(0).done());
		assertEquals(1, s.get(0).owned());
		assertEquals(12, s.get(0).cost());
		assertEquals(7, s.get(0).need());
		assertEquals(13, s.get(1).need());
		assertTrue(s.get(2).finished());
		assertEquals(0, s.get(2).need());
		assertEquals(12 + 18 - 5, Fragments.needAll(s, 5));
		assertEquals(0, Fragments.needAll(s, 99));
		assertEquals(16 + 18 + 18 + 20, Fragments.needAll(Fragments.states(Fragments.Kind.TARANTULA, Set.of(), 0), 0));
	}

	@Test
	void countsPerProfileAndRatesAfterTheFirstFragment() {
		FragmentBook b = new FragmentBook();
		assertFalse(b.onQuestTime("p", WOLF5, 5 * H, 5 * H), "nothing dropped yet: the attribute may be off");
		assertEquals(-1, b.perHour("p", Fragments.Kind.SVEN));
		b.onDrop("p", Fragments.Kind.SVEN, 1, WOLF5, 10 * H);
		assertTrue(b.onQuestTime("p", WOLF5, H, 10 * H + 60_000), "only the minute since the drop");
		assertEquals(60_000, b.questMs("p", Fragments.Kind.SVEN));
		assertEquals(-1, b.perHour("p", Fragments.Kind.SVEN), "no rate from a few minutes");
		assertTrue(b.onQuestTime("p", new SlayerText.Quest(SlayerText.Type.WOLF, 4), 2 * H - 60_000, 20 * H));
		assertFalse(b.onQuestTime("p", new SlayerText.Quest(SlayerText.Type.WOLF, 3), H, 21 * H), "tier III has no fragments");
		assertFalse(b.onQuestTime("p", new SlayerText.Quest(SlayerText.Type.VAMPIRE, 5), H, 22 * H));
		assertEquals(0, b.perHour("p", Fragments.Kind.SVEN), 1e-9, "the first one started the clock");
		b.onDrop("p", Fragments.Kind.SVEN, 3, WOLF5, 23 * H);
		assertEquals(4, b.dropped("p", Fragments.Kind.SVEN));
		assertEquals(1.5, b.perHour("p", Fragments.Kind.SVEN), 1e-9);
		assertTrue(b.onQuestTime("p", new SlayerText.Quest(SlayerText.Type.BLAZE, 4), 2 * H, 30 * H));
		b.onDrop("p", Fragments.Kind.INFERNO, 1, null, 31 * H);
		assertEquals(0.5, b.perHour("p", Fragments.Kind.INFERNO), 1e-9);
		assertEquals(0, b.dropped("other", Fragments.Kind.SVEN));
		assertEquals(23 * H, b.drops("p", Fragments.Kind.SVEN).get(0).at());
	}

	@Test
	void savesAndKeepsWhatItDoesNotKnow() {
		FragmentBook b = new FragmentBook();
		b.load("""
				{"formatVersion":1,"later":7,"profiles":{"p":{"note":"x","drops":[{"at":5,"item":"SVEN_FRAGMENT","quest":"wolf5"},{"at":6,"item":"GUARDIAN_FRAGMENT"}],
				"questMs":{"wolf":3600000,"guardian":9},"upgraded":["STARRED_STING"]}}}""");
		b.onDrop("p", Fragments.Kind.SVEN, 1, null, 9);
		assertTrue(b.sawItems("p", List.of("STARRED_TERMINATOR", "TERMINATOR", "STARRED_SHADOW_FURY")));
		assertFalse(b.sawItems("p", List.of("STARRED_TERMINATOR")));
		String json = b.toJson();
		FragmentBook c = new FragmentBook();
		c.onDrop("p", Fragments.Kind.SVEN, 1, WOLF5, 10); // dropped before the file was read
		c.load(json);
		assertEquals(3, c.dropped("p", Fragments.Kind.SVEN));
		assertEquals(10, c.drops("p", Fragments.Kind.SVEN).get(0).at());
		assertEquals(3_600_000, c.questMs("p", Fragments.Kind.SVEN));
		assertEquals(Set.of("STARRED_STING", "STARRED_TERMINATOR"), c.upgraded("p"));
		assertTrue(json.contains("GUARDIAN_FRAGMENT") && json.contains("\"guardian\":9") && json.contains("\"note\":\"x\""));
		assertEquals(7, JsonParser.parseString(c.toJson()).getAsJsonObject().get("later").getAsInt());
		assertEquals(json.length(), new String(reload(json)).length());
	}

	private static String reload(String json) {
		FragmentBook b = new FragmentBook();
		b.load(json);
		return b.toJson();
	}

	/** The tracker hands over each fragment once and the whole quest's time, spawning included. */
	@Test
	void trackerFeedsTheBook() {
		FragmentBook b = new FragmentBook();
		SlayerTracker t = new SlayerTracker();
		double[] coins = {0};
		long[] clock = {0};
		t.priceOf = n -> n.equals("Sven Fragment") ? 200_000 : 0;
		t.onDropCoins = v -> coins[0] += v;
		t.onFragment = (k, n) -> b.onDrop("p", k, n, t.currentOrLast(), clock[0]);
		t.onQuestTime = (q, ms) -> b.onQuestTime("p", q, ms, clock[0]);
		long now = clock[0] = 1_000_000;
		t.onChat("  SLAYER QUEST STARTED!", now);
		t.startSession(now);
		t.observe(WOLF5, false, false, now + 1_000);
		clock[0] = now + 2 * 60_000;
		t.onChat("RARE DROP! (Sven Fragment)", clock[0]);
		t.observe(WOLF5, true, false, now + 10 * 60_000);
		clock[0] = now + 12 * 60_000;
		t.onChat("  NICE! SLAYER BOSS SLAIN!", clock[0]);
		clock[0] += 200;
		t.onChat("  SLAYER QUEST COMPLETE!", clock[0]);
		assertEquals(1, b.dropped("p", Fragments.Kind.SVEN));
		assertEquals("wolf5", b.drops("p", Fragments.Kind.SVEN).get(0).quest());
		assertEquals(10 * 60_000 + 200, b.questMs("p", Fragments.Kind.SVEN));
		assertEquals(200_000, coins[0], 1e-9);
		assertEquals(1L, t.drops().get("Sven Fragment"));
		// A second quest that fails counts its time too.
		clock[0] = now + 13 * 60_000;
		t.onChat("  SLAYER QUEST STARTED!", clock[0]);
		t.observe(WOLF5, false, false, clock[0] + 500);
		clock[0] = now + 16 * 60_000;
		t.onChat("  SLAYER QUEST FAILED!", clock[0]);
		assertEquals(13 * 60_000 + 200, b.questMs("p", Fragments.Kind.SVEN));
	}
}
