package dev.tige.coaltracker.minions;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MinionTest {
	static MinionCatalog cat() throws Exception {
		try (InputStream in = MinionTest.class.getResourceAsStream("/coaltracker/minion-catalog.json")) {
			return MinionCatalog.load(in);
		}
	}

	/** A menu as the game hands it in: 54 slots, glass filler, storage at the assumed positions. */
	static List<MinionText.Slot> menu(int unlocked, Map<Integer, MinionText.Slot> extra) {
		List<MinionText.Slot> l = new ArrayList<>();
		java.util.Set<Integer> st = new java.util.HashSet<>();
		for (int i : MinionText.STORAGE_SLOTS) st.add(i);
		int seen = 0;
		for (int i = 0; i < 54; i++) {
			if (extra.containsKey(i)) { l.add(extra.get(i)); if (st.contains(i)) seen++; continue; }
			if (st.contains(i)) {
				l.add(seen++ < unlocked ? new MinionText.Slot(i, "", null, 0, List.of(), false)
						: new MinionText.Slot(i, "Storage unlocked at tier XII", null, 1, List.of(), true));
			} else l.add(new MinionText.Slot(i, " ", null, 1, List.of(), true));
		}
		return l;
	}

	@Test
	void catalogHasCommonMinions() throws Exception {
		MinionCatalog c = cat();
		assertTrue(c.size() >= 60);
		MinionCatalog.Entry coal = c.get("Coal");
		assertEquals(12, coal.maxTier());
		assertEquals(6.0, coal.tba(12));
		assertEquals(960, coal.storage(11));
		assertEquals("INK_SACK:4", c.get("Lapis").drops().get(0).id());
		assertEquals(6.0, c.get("Lapis").drops().get(0).avg());
		assertNotNull(c.get("cocoa beans"));
	}

	@Test
	void hopperNamesBeforeAndAfter028() {
		// 0.28 renamed Budget / Enchanted Hopper to Golden / Enchanted Golden Hopper; the ids stayed.
		assertEquals(0.5, MinionText.hopperShare("Golden Hopper", "BUDGET_HOPPER"));
		assertEquals(0.7, MinionText.hopperShare("Enchanted Golden Hopper", "ENCHANTED_HOPPER"));
		assertEquals(0.5, MinionText.hopperShare("Golden Hopper", null));
		assertEquals(0.7, MinionText.hopperShare("Enchanted Golden Hopper", null));
		assertEquals(0.5, MinionText.hopperShare("Budget Hopper", null));
		assertEquals(0.7, MinionText.hopperShare("Enchanted Hopper", null), "70% since 0.23.5, not 90%");
		assertEquals(0.7, MinionText.hopperShare("Some New Name", "ENCHANTED_HOPPER"), "id wins over an unknown name");
		assertEquals(0, MinionText.hopperShare("Super Compactor 3000", "SUPER_COMPACTOR_3000"));
	}

	@Test
	void savedEnchantedHopperAt90PercentLoadsAt70() {
		var o = com.google.gson.JsonParser.parseString("""
				{"type":"Coal","tier":11,"items":{"COAL":10},"unknown":[],"slots":15,"free":14,"upgrades":[],
				 "hopper":{"name":"Enchanted Hopper","share":0.9,"held":50.0}}""").getAsJsonObject();
		MinionText.Reading r = MinionBook.reading(o);
		assertEquals(0.7, r.hopper().sellShare());
		assertEquals(50.0, r.hopper().heldCoins());
	}

	@Test
	void minionsAddedIn028() throws Exception {
		MinionCatalog c = cat();
		assertEquals(69, c.size());
		MinionCatalog.Entry cod = c.get("Cod");
		assertEquals(12, cod.maxTier());
		assertEquals(38.0, cod.tba(1));
		assertEquals(15.0, cod.tba(12));
		assertEquals(List.of(new MinionCatalog.Drop("RAW_FISH", 1.0)), cod.drops());
		assertEquals("RAW_FISH:1", c.get("Salmon").drops().get(0).id());
		assertEquals("RAW_FISH:3", c.get("Pufferfish").drops().get(0).id());
		assertEquals("RAW_FISH:2", c.get("Tropical Fish").drops().get(0).id());
		assertEquals("SPONGE", c.get("Sponge").drops().get(0).id());
		assertEquals(11, c.get("Sponge").maxTier());
		assertEquals("INK_SACK", c.get("Squid").drops().get(0).id());
		assertEquals("COPPER_INGOT", c.get("Copper").drops().get(0).id());
		assertEquals(7.0, c.get("Copper").tba(12));
		// The Fishing Minion is legacy since 0.28: a placed one collects Raw Cod like a Cod Minion (wiki).
		assertEquals(List.of(new MinionCatalog.Drop("RAW_FISH", 1.0)), c.get("Fishing").drops());
		assertEquals(new MinionText.Title("Cod", 3), MinionText.title("Cod Minion III"));
		assertEquals(new MinionText.Title("Tropical Fish", 11), MinionText.title("Tropical Fish Minion XI"));
	}

	@Test
	void titleAndRoman() {
		assertEquals(new MinionText.Title("Coal", 11), MinionText.title("Coal Minion XI"));
		assertEquals(new MinionText.Title("Cocoa Beans", 4), MinionText.title("Cocoa Beans Minion IV"));
		assertEquals(9, MinionText.roman("IX"));
		assertNull(MinionText.title("Crafted Minions"));
		assertNull(MinionText.title("Minion Recipes"));
	}

	@Test
	void readsStorageFuelUpgradesHopper() {
		Map<Integer, MinionText.Slot> x = new java.util.HashMap<>();
		x.put(21, new MinionText.Slot(21, "Coal", "COAL", 64, List.of(), false));
		x.put(22, new MinionText.Slot(22, "Coal", "COAL", 10, List.of(), false));
		x.put(19, new MinionText.Slot(19, "Enchanted Lava Bucket", "ENCHANTED_LAVA_BUCKET", 1,
				List.of("Increases the speed of your minion by 25%.", "Unlimited Duration!"), false));
		x.put(28, new MinionText.Slot(28, "Enchanted Golden Hopper", "ENCHANTED_HOPPER", 1, List.of("Held Coins: 1,234.5"), false));
		x.put(37, new MinionText.Slot(37, "Minion Expander", "MINION_EXPANDER", 1,
				List.of("This item can be used as a minion upgrade.", "This will increase the speed of your minion by 5%."), false));
		x.put(4, new MinionText.Slot(4, "Coal Minion XI", "COAL_GENERATOR_11", 1, List.of("Time Between Actions: 7s", "Max Storage: 960"), false));
		MinionText.Reading r = MinionText.read("Coal Minion XI", menu(15, x));
		assertNotNull(r);
		assertEquals(74, r.count());
		assertEquals(15, r.slots());
		assertEquals(13, r.freeSlots());
		assertEquals(25, r.fuel().speedPercent());
		assertEquals("Unlimited", r.fuel().timeLeft());
		assertEquals(30, r.speedPercent());
		assertEquals(0.7, r.hopper().sellShare());
		assertEquals(1234.5, r.hopper().heldCoins());
		assertEquals(7.0, r.loreTba());
		assertEquals(960, r.loreStorage());
		assertFalse(r.full());
	}

	@Test
	void lockedSlotsCutCapacity() throws Exception {
		MinionText.Reading r = MinionText.read("Coal Minion V", menu(6, Map.of()));
		assertEquals(6, r.slots());
		assertEquals(384, MinionMath.capacity(r, cat().get("Coal")));
	}

	@Test
	void estimateUsesTierSpeedAndDrops() throws Exception {
		MinionText.Reading r = MinionText.read("Lapis Minion XII", menu(15, Map.of()));
		MinionMath.Rate rate = MinionMath.estimate(r, cat().get("Lapis"), id -> 2.0, id -> 1.0);
		// 16 s between actions, 2 actions a harvest, 6 lapis each: 86400 / 32 * 6 = 16,200 lapis a day.
		assertEquals(16_200, rate.items() * 86_400, 1e-6);
		assertEquals(32_400, rate.perDay(), 1e-6);
		assertEquals(0, rate.hopperCoins());
	}

	@Test
	void visitsMakeSamplesAndValueGrowsUntilFull() {
		MinionBook b = new MinionBook();
		Map<Integer, MinionText.Slot> x = new java.util.HashMap<>();
		x.put(21, new MinionText.Slot(21, "Coal", "COAL", 10, List.of(), false));
		MinionText.Reading first = MinionText.read("Coal Minion I", menu(1, x));
		long t = 1_000_000;
		assertEquals(MinionBook.Result.NEW, b.record("p", "1,2,3", first, t));
		x.put(21, new MinionText.Slot(21, "Coal", "COAL", 40, List.of(), false));
		MinionText.Reading later = MinionText.read("Coal Minion I", menu(1, x));
		long t2 = t + 30 * 60_000L;
		assertEquals(MinionBook.Result.SAMPLED, b.record("p", "1,2,3", later, t2));
		MinionBook.Minion m = b.get("p", "1,2,3");
		MinionMath.Rate rate = MinionMath.measured(m, id -> 3.0, id -> 1.0);
		assertEquals(30.0 / 1800, rate.items(), 1e-9);
		// Emptied in the same visit.
		MinionText.Reading empty = MinionText.read("Coal Minion I", menu(1, Map.of()));
		assertEquals(MinionBook.Result.EMPTIED, b.record("p", "1,2,3", empty, t2 + 2000));
		assertEquals(t2 + 2000, m.emptiedAt);
		// 64 capacity at 1 item / 60 s: full after 64 min, worth stops growing without a hopper.
		MinionMath.Rate r = new MinionMath.Rate(3.0 / 60, 1.0 / 60, 0, true);
		MinionMath.Now n = MinionMath.now(empty, 0, 64, r, id -> 3.0, 10 * 3_600_000L);
		assertTrue(n.full());
		assertEquals(64 * 3.0, n.worth(), 1e-6);
		assertEquals(64 * 60_000L, n.fillsAt());
		// Round trip through json keeps everything.
		MinionBook b2 = new MinionBook();
		b2.load(b.toJson());
		assertEquals(1, b2.get("p", "1,2,3").samples.size());
		assertEquals(m.last, b2.get("p", "1,2,3").last);
	}

	@Test
	void takenBetweenVisitsIsNotASample() {
		MinionBook b = new MinionBook();
		Map<Integer, MinionText.Slot> x = new java.util.HashMap<>();
		x.put(21, new MinionText.Slot(21, "Coal", "COAL", 50, List.of(), false));
		b.record("p", "k", MinionText.read("Coal Minion I", menu(1, x)), 0);
		x.put(21, new MinionText.Slot(21, "Coal", "COAL", 5, List.of(), false));
		b.record("p", "k", MinionText.read("Coal Minion I", menu(1, x)), 3_600_000L);
		assertTrue(b.get("p", "k").samples.isEmpty());
		assertEquals(3_600_000L, b.get("p", "k").emptiedAt);
	}
}
