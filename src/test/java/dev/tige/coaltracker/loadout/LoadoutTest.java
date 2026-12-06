package dev.tige.coaltracker.loadout;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LoadoutTest {
	@Test
	void tallySplitsAtEachSwap() {
		LoadoutTally t = new LoadoutTally();
		t.wear("Coal", 60_000, 1_000);      // first minute before any loadout: unknown
		t.wear("Coal", 90_000, 2_000);      // same loadout again: no new part
		t.wear("Gems", 120_000, 5_000);
		Map<String, double[]> s = t.split(180_000, 11_000);
		assertArrayEquals(new double[] {60_000, 1_000}, s.get(LoadoutTally.UNKNOWN));
		assertArrayEquals(new double[] {60_000, 4_000}, s.get("Coal"));
		assertArrayEquals(new double[] {60_000, 6_000}, s.get("Gems"));
		assertEquals("Gems", t.current());
	}

	@Test
	void nothingSavedWhenNoLoadoutWasEverKnown() {
		LoadoutTally t = new LoadoutTally();
		assertNull(t.toJson(100_000, 500));
		t.wear("Coal", 0, 0);
		JsonObject o = t.toJson(100_000, 500);
		assertEquals(100_000, o.getAsJsonObject("Coal").get("activeMs").getAsLong());
		assertFalse(o.has(LoadoutTally.UNKNOWN));
	}

	@Test
	void splitDoesNotChangeTheTally() {
		LoadoutTally t = new LoadoutTally();
		t.wear("Coal", 0, 0);
		t.split(10_000, 100);
		assertArrayEquals(new double[] {20_000, 300}, t.split(20_000, 300).get("Coal"));
	}

	@Test
	void rankBestFirstUntaggedLastAndShortOnesDropped() {
		JsonObject old = JsonParser.parseString("{\"activeMs\":3600000,\"coins\":9000000}").getAsJsonObject();
		JsonObject a = JsonParser.parseString("{\"activeMs\":7200000,\"coins\":0,\"loadouts\":{"
				+ "\"Coal\":{\"activeMs\":3600000,\"coins\":2000000},"
				+ "\"Gems\":{\"activeMs\":3600000,\"coins\":5000000},"
				+ "\"\":{\"activeMs\":60000,\"coins\":10}}}").getAsJsonObject();
		JsonObject b = JsonParser.parseString("{\"loadouts\":{\"Coal\":{\"activeMs\":3600000,\"coins\":4000000},"
				+ "\"Tiny\":{\"activeMs\":1000,\"coins\":999999}}}").getAsJsonObject();
		List<LoadoutStats.Row> r = LoadoutStats.rank(List.of(old, a, b), 60_000);
		assertEquals(List.of("Gems", "Coal", LoadoutStats.UNTAGGED), r.stream().map(LoadoutStats.Row::name).toList());
		assertEquals(3_000_000, r.get(1).perHour(), 1e-6);
		assertEquals(2, r.get(1).sessions());
		assertEquals(3_660_000, r.get(2).activeMs());
	}
}
