package dev.tige.coaltracker.analytics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.mayor.ElectionData;
import dev.tige.coaltracker.mayor.Terms;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Rates by mayor (idea A19) on the built-in terms: 525 Marina + Cole (perk not recorded), 526 Aatrox + Diaz, 527 Diaz + Diana. */
class MayorRatesTest {
	static final long H = 3_600_000L;

	/** A mining session of {@code hours}: units and coins of one material, and its ore blocks out of all blocks (0 = not counted). */
	static SessionSummary mining(String id, long startedAt, double hours, String material, long units, double coins, long ore, long blocks) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		o.addProperty("activity", "mining");
		o.addProperty("startedAt", Instant.ofEpochMilli(startedAt).toString());
		o.addProperty("endedAt", Instant.ofEpochMilli(startedAt + (long) (hours * H)).toString());
		o.addProperty("activeMs", (long) (hours * H));
		o.addProperty("coins", coins);
		JsonObject mats = new JsonObject(), m = new JsonObject();
		m.addProperty("units", units);
		m.addProperty("coins", coins);
		mats.add(material, m);
		o.add("materials", mats);
		if (blocks > 0) {
			JsonObject eff = new JsonObject(), by = new JsonObject();
			eff.addProperty("blocks", blocks);
			by.addProperty(MiningMethod.ofMaterial(material).label, ore);
			eff.add("methodBlocks", by);
			eff.addProperty("blocksSource", "block hook");
			o.add("efficiency", eff);
		}
		return SessionSummary.fromJson(o);
	}

	static long in(int year, int hour) {
		return ElectionData.termStartMs(year) + hour * H;
	}

	@Test
	void groupsByTermNewestFirstAndAddsUpBeforeDividing() {
		List<SessionSummary> all = List.of(
				mining("d", in(527, 5), 1, "COAL", 1_000_000, 2_000_000, 8_000, 10_000),
				mining("c", in(526, 60), 3, "COAL", 3_900_000, 7_800_000, 30_000, 40_000),
				mining("b", in(526, 30), 1, "COAL", 1_300_000, 2_600_000, 10_000, 12_000),
				mining("gem", in(526, 20), 1, "RUBY", 9_000, 9_000_000, 900, 1_000),
				mining("a", in(525, 30), 1, "COAL", 1_670_000, 3_340_000, 10_000, 12_000),
				mining("odd", in(525, 40), 1, "COAL", 90_000_000, 90_000_000, 10_000, 12_000));
		var t = MayorRates.table(all, Activity.MINING, null, s -> s.id().equals("odd"));
		assertEquals(MiningMethod.COAL, t.method(), "the most mined method, gems never mixed in");
		assertEquals(List.of(527, 526, 525), t.terms().stream().map(MayorRates.TermRow::year).toList());
		var aatrox = t.terms().get(1);
		assertEquals("Aatrox", aatrox.term().mayor());
		assertEquals(2, aatrox.sum().sessions().size());
		assertEquals(10_400_000 / 4.0, aatrox.sum().coinsPerHour(), 1e-6);
		assertEquals(130, aatrox.sum().perBlock(), 1e-9);
		assertEquals(167, t.terms().get(2).sum().perBlock(), 1e-9);
		// Cole was minister in 525, but which perk he kept isn't recorded: that session can't stand for either side.
		assertEquals(1, t.fiesta().get(Terms.Fiesta.UNKNOWN).sessions().size());
		assertEquals(3, t.fiesta().get(Terms.Fiesta.OFF).sessions().size());
		assertFalse(t.fiesta().containsKey(Terms.Fiesta.ON));
		assertEquals(1, MayorRates.table(all, Activity.MINING, MiningMethod.GEMSTONES, s -> false).terms().size());
	}

	@Test
	void theSessionsOwnFiestaReadingWins() {
		SessionSummary s = mining("a", in(525, 30), 1, "COAL", 1, 1, 0, 0);
		assertEquals(Terms.Fiesta.UNKNOWN, MayorRates.fiesta(s));
		JsonObject f = new JsonObject();
		JsonArray list = new JsonArray();
		f.add("intervals", list);
		s.raw().add("fiesta", f);
		list.add(state("UNKNOWN"));
		assertEquals(Terms.Fiesta.UNKNOWN, MayorRates.fiesta(s));
		list.add(state("FIESTA"));
		assertEquals(Terms.Fiesta.ON, MayorRates.fiesta(s));
		list.add(state("NOT_FIESTA"));
		assertEquals(Terms.Fiesta.UNKNOWN, MayorRates.fiesta(s), "both in one session");
	}

	private static JsonObject state(String s) {
		JsonObject o = new JsonObject();
		o.addProperty("state", s);
		return o;
	}

	@Test
	void unknownTermsStayUnknownAndUncountedBlocksShowNothing() {
		var t = MayorRates.table(List.of(mining("x", in(540, 5), 1, "COAL", 500, 500, 0, 0)), Activity.MINING, null, s -> false);
		assertNull(t.terms().get(0).term());
		assertEquals(540, t.terms().get(0).year());
		assertTrue(Double.isNaN(t.terms().get(0).sum().perBlock()));
		assertTrue(MayorRates.table(List.of(), Activity.MINING, null, s -> false).terms().isEmpty());
		assertTrue(MayorRates.table(List.of(), Activity.FISHING, null, s -> false).terms().isEmpty());
	}

	@Test
	void hardStoneIsNeverOre() {
		SessionSummary s = mining("a", in(526, 1), 1, "HARD_STONE", 1_000_000, 100, 5_000, 90_000);
		assertEquals(0, OreYield.of(s, MiningMethod.COAL).items());
		assertNull(OreYield.of(s, MiningMethod.MIXED));
		assertTrue(Double.isNaN(OreYield.of(mining("b", in(526, 1), 1, "COAL", 1_000, 100, 150, 900), MiningMethod.COAL).perBlock()), "too few blocks");
	}
}
