package dev.tige.coaltracker.analytics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.mayor.Terms;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.tige.coaltracker.analytics.MayorRatesTest.H;
import static dev.tige.coaltracker.analytics.MayorRatesTest.mining;
import static org.junit.jupiter.api.Assertions.*;

/** "Why did my rate change?" (idea A20): the split adds up, and only clear, countable differences are explained. */
class RateChangeTest {
	static final long T0 = 1_797_000_000_000L;

	/** One hour of coal: {@code perBlock} coal from each of {@code ore} coal blocks at {@code price}. */
	static SessionSummary coal(String id, int hour, long blocks, long ore, double perBlock, double price) {
		long units = Math.round(ore * perBlock);
		return mining(id, T0 + hour * H, 1, "COAL", units, units * price, ore, blocks);
	}

	static List<SessionSummary> usual(int n) {
		List<SessionSummary> out = new ArrayList<>();
		for (int i = 0; i < n; i++) out.add(coal("u" + i, i * 2, 12_000, 10_000, 160, 2));
		return out;
	}

	static RateChange.Part part(RateChange.Result r, String id) {
		return r.parts().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
	}

	@Test
	void namesTheOneThingThatChanged() {
		List<SessionSummary> all = usual(5);
		SessionSummary pick = coal("x", 50, 12_000, 10_000, 120, 2);
		all.add(pick);
		RateChange.Result r = RateChange.of(pick, all, s -> Terms.Fiesta.UNKNOWN);
		assertEquals(MiningMethod.COAL, r.method());
		assertEquals(5, r.sessions());
		assertEquals(-0.25, r.change(), 1e-9);
		assertEquals("yield", r.biggest().id());
		assertEquals(120, part(r, "yield").now(), 1e-9);
		assertEquals(160, part(r, "yield").usual(), 1e-9);
		assertEquals(-800_000, part(r, "yield").coinsPerHour(), 1e-3);
		for (String id : List.of("blocks", "share", "price", "other")) assertEquals(0, part(r, id).coinsPerHour(), 1e-3, id);
		assertTrue(r.others().isEmpty());
	}

	@Test
	void thePartsAddUpToTheWholeChange() {
		List<SessionSummary> all = usual(4);
		JsonObject raw = coal("x", 50, 7_000, 6_600, 130, 2.6).raw().deepCopy();
		raw.addProperty("coins", raw.get("coins").getAsDouble() + 250_000); // Hard Stone and drops
		SessionSummary pick = SessionSummary.fromJson(raw);
		RateChange.Result r = RateChange.of(pick, all, s -> Terms.Fiesta.UNKNOWN);
		assertNotNull(r);
		assertEquals(r.now() - r.usual(), r.parts().stream().mapToDouble(RateChange.Part::coinsPerHour).sum(), 1e-3);
		assertEquals(250_000, part(r, "other").coinsPerHour(), 1e-3);
		assertTrue(part(r, "price").coinsPerHour() > 0 && part(r, "blocks").coinsPerHour() < 0 && part(r, "share").coinsPerHour() > 0);
	}

	@Test
	void theBiggestPartGoesTheWayTheRateWent() {
		List<SessionSummary> all = usual(4);
		// Price up a lot, blocks down even more: the rate fell, so the blocks are the reason named.
		RateChange.Result r = RateChange.of(coal("x", 50, 4_800, 4_000, 160, 3), all, s -> Terms.Fiesta.UNKNOWN);
		assertEquals(-0.4, r.change(), 1e-9);
		assertEquals("blocks", r.biggest().id());
	}

	@Test
	void saysNothingWithoutAClearCountedDifference() {
		List<SessionSummary> all = usual(5);
		assertNull(RateChange.of(coal("x", 50, 12_000, 10_000, 145, 2), all, s -> Terms.Fiesta.UNKNOWN), "9% is a normal down");
		SessionSummary low = coal("x", 50, 12_000, 10_000, 100, 2);
		assertNull(RateChange.of(low, usual(2), s -> Terms.Fiesta.UNKNOWN), "too few earlier sessions");
		assertNull(RateChange.of(mining("x", T0 + 50 * H, 1, "COAL", 1_000_000, 2_000_000, 0, 0), all, s -> Terms.Fiesta.UNKNOWN), "blocks not counted");
		assertNull(RateChange.of(mining("x", T0 + 50 * H, 1, "RUBY", 9_000, 9_000_000, 900, 1_000), all, s -> Terms.Fiesta.UNKNOWN), "never compared with coal");
		assertNull(RateChange.of(coal("x", -1, 12_000, 10_000, 100, 2), all, s -> Terms.Fiesta.UNKNOWN), "later sessions are not its usual");
		assertNotNull(RateChange.of(low, all, s -> Terms.Fiesta.UNKNOWN));
	}

	@Test
	void listsWhatElseWasDifferent() {
		List<SessionSummary> all = new ArrayList<>();
		for (SessionSummary s : usual(5)) all.add(with(s, "Scatha", "Crystal Hollows", true));
		SessionSummary pick = with(coal("x", 50, 12_000, 10_000, 120, 2), "Bal", "Crystal Hollows", false);
		RateChange.Result r = RateChange.of(pick, all, s -> s.id().equals("x") ? Terms.Fiesta.OFF : s.id().equals("u0") ? Terms.Fiesta.UNKNOWN : Terms.Fiesta.ON);
		assertEquals(List.of(new RateChange.Other("Mining Fiesta", "off", "on in 4 of 4"), new RateChange.Other("Fiesta Flask", "off", "on in 5 of 5"),
				new RateChange.Other("Pet", "Bal", "Scatha in 5 of 5")), r.others());
	}

	@Test
	void aFewFiestaSessionsBeforeAreWorthNaming() {
		List<SessionSummary> all = usual(8);
		SessionSummary pick = coal("x", 50, 12_000, 10_000, 120, 2);
		RateChange.Result r = RateChange.of(pick, all, s -> List.of("u1", "u2").contains(s.id()) ? Terms.Fiesta.ON : Terms.Fiesta.OFF);
		assertEquals(List.of(new RateChange.Other("Mining Fiesta", "off", "on in 2 of 8")), r.others());
	}

	private static SessionSummary with(SessionSummary s, String pet, String island, boolean flask) {
		JsonObject o = s.raw().deepCopy(), pets = new JsonObject(), by = new JsonObject(), ms = new JsonObject(), fiesta = new JsonObject(), i = new JsonObject();
		ms.addProperty("ms", H);
		by.add(pet, ms);
		pets.add("byPet", by);
		o.add("pets", pets);
		o.addProperty("primaryArea", island);
		JsonArray list = new JsonArray();
		i.addProperty("flask", flask);
		list.add(i);
		fiesta.add("intervals", list);
		o.add("fiesta", fiesta);
		return SessionSummary.fromJson(o);
	}
}
