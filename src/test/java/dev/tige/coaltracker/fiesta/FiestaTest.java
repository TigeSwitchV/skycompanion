package dev.tige.coaltracker.fiesta;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FiestaTest {
	static final Material COAL = MaterialRegistry.ALL[0];
	static final List<String> COLE_MAYOR = List.of("Mayor: Cole", "Minister: Marina", "Mining Fortune: 2,217");
	static final List<String> NO_COLE = List.of("Mayor: Marina", "Minister: Aatrox", "Mining Fortune: 1,773.6");

	@Test
	void mathSplitsWithoutOverlap() {
		FiestaMath.Split none = FiestaMath.split(2217, false, true);
		assertEquals(0, none.total());
		FiestaMath.Split f = FiestaMath.split(2217, true, false);
		// base 1773.6 -> drops 18.736 vs 23.17
		assertEquals(1 - 18.736 / 23.17, f.fiestaShare(), 1e-9);
		assertEquals(0, f.flaskShare());
		FiestaMath.Split both = FiestaMath.split(2217, true, true);
		double base = 2217 / 1.5;
		assertEquals(1 - (1 + base / 100) / 23.17, both.total(), 1e-9);
		assertEquals(both.fiestaShare(), both.flaskShare(), 1e-12); // both steps are 25% of base
		assertEquals(0, FiestaMath.split(0, true, true).total());
		assertEquals(0, FiestaMath.split(Double.NaN, true, true).total());
	}

	@Test
	void coleMayorWithoutConfirmationIsUnknown() {
		FiestaTracker t = new FiestaTracker();
		t.startSession(0);
		t.onTab(COLE_MAYOR, 0);
		assertEquals(FiestaTracker.State.UNKNOWN, t.state());
		t.confirmedTerm = "Mayor:Cole";
		assertEquals(FiestaTracker.State.FIESTA, t.state());
		t.confirmedTerm = "Minister:Cole";
		assertEquals(FiestaTracker.State.UNKNOWN, t.state());
	}

	@Test
	void fiestaTextOnTabConfirms() {
		FiestaTracker t = new FiestaTracker();
		t.startSession(0);
		t.onTab(List.of("Minister: Cole", "Mayor: Marina", "Mining Fiesta"), 0);
		assertEquals(FiestaTracker.State.FIESTA, t.state());
		// "Fiesta Flask" alone is not proof of a Fiesta
		t.onTab(List.of("Minister: Cole", "Mayor: Marina", "Fiesta Flask 2h"), 0);
		assertEquals(FiestaTracker.State.UNKNOWN, t.state());
	}

	@Test
	void missingOfficesAreUnknownNotNotFiesta() {
		FiestaTracker t = new FiestaTracker();
		t.startSession(0);
		t.onTab(List.of("Mayor: Marina", "Mining Fortune: 100"), 0);
		assertEquals(FiestaTracker.State.UNKNOWN, t.state());
		t.onTab(NO_COLE, 0);
		assertEquals(FiestaTracker.State.NOT_FIESTA, t.state());
		assertTrue(t.coleGone());
	}

	@Test
	void sessionStartingBeforeFiestaOnlyCountsFiestaPart() {
		FiestaTracker t = new FiestaTracker();
		t.confirmedTerm = "Mayor:Cole";
		t.startSession(0);
		t.onTab(NO_COLE, 0);
		t.onGain(COAL, 1000, 1000, 1_000);
		t.onTab(COLE_MAYOR, 60_000);
		t.onGain(COAL, 1000, 2000, 61_000);
		t.endSession(120_000);
		JsonObject o = t.toJson(120_000, true);
		assertEquals(2, o.getAsJsonArray("intervals").size());
		JsonObject s = o.getAsJsonObject("summary");
		assertEquals(60_000, s.get("fiestaMs").getAsLong());
		double share = FiestaMath.split(2217, true, false).fiestaShare();
		assertEquals(1000 * share, s.get("fiestaBonusUnits").getAsDouble(), 1e-6);
		assertEquals(1000 * share * 2, s.get("fiestaBonusCoins").getAsDouble(), 1e-6);
		assertEquals(0, s.get("flaskBonusCoins").getAsDouble());
	}

	@Test
	void flaskHalfwayIsSeparateInterval() {
		FiestaTracker t = new FiestaTracker();
		t.confirmedTerm = "Mayor:Cole";
		t.startSession(0);
		t.onTab(COLE_MAYOR, 0);
		t.onGain(COAL, 1000, 1000, 1_000);
		t.setFlask(true, 60_000);
		t.onTab(COLE_MAYOR, 60_000);
		t.onGain(COAL, 1000, 1000, 61_000);
		t.setFlask(false, 90_000);
		t.endSession(120_000);
		JsonObject s = t.toJson(120_000, true).getAsJsonObject("summary");
		assertEquals(120_000, s.get("fiestaMs").getAsLong());
		assertEquals(30_000, s.get("flaskMs").getAsLong());
		FiestaMath.Split a = FiestaMath.split(2217, true, false), b = FiestaMath.split(2217, true, true);
		assertEquals(1000 * (a.fiestaShare() + b.fiestaShare()), s.get("fiestaBonusCoins").getAsDouble(), 1e-6);
		assertEquals(1000 * b.flaskShare(), s.get("flaskBonusCoins").getAsDouble(), 1e-6);
	}

	@Test
	void flaskOutsideFiestaCountsNothing() {
		FiestaTracker t = new FiestaTracker();
		t.startSession(0);
		t.onTab(NO_COLE, 0);
		t.setFlask(true, 0);
		t.onGain(COAL, 1000, 1000, 1_000);
		JsonObject s = t.toJson(10_000, true).getAsJsonObject("summary");
		assertEquals(0, s.get("flaskBonusCoins").getAsDouble());
		assertEquals(0, s.get("flaskMs").getAsLong());
	}

	@Test
	void staleFortuneLeavesUnitsUnattributed() {
		FiestaTracker t = new FiestaTracker();
		t.confirmedTerm = "Mayor:Cole";
		t.startSession(0);
		t.onTab(COLE_MAYOR, 0);
		t.onGain(COAL, 500, 500, FiestaTracker.FORTUNE_MAX_AGE_MS + 1);
		JsonObject s = t.toJson(60_000, true).getAsJsonObject("summary");
		assertEquals(500, s.get("unitsWithoutFortune").getAsLong());
		assertEquals(0, s.get("fiestaBonusCoins").getAsDouble());
	}

	@Test
	void analyzerOffKeepsRawDataButNoSummary() {
		FiestaTracker t = new FiestaTracker();
		t.startSession(0);
		t.onTab(NO_COLE, 0);
		JsonObject o = t.toJson(1_000, false);
		assertNotNull(o.get("intervals"));
		assertNull(o.get("summary"));
		assertNull(new FiestaTracker().toJson(0, true));
	}
}
