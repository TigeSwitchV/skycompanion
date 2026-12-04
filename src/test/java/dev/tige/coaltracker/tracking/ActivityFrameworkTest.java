package dev.tige.coaltracker.tracking;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MaterialRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Activity framework (2.23.0): one session per activity, items counted only in their activity. */
class ActivityFrameworkTest {
	private Tracker t;
	private SessionManager sm;
	private long now;
	private final Map<String, JsonObject> saved = new LinkedHashMap<>();
	private final List<String> discarded = new ArrayList<>();
	private static final int COAL = MaterialRegistry.byKey("COAL").index;
	private static final int MAGMAFISH = MaterialRegistry.byKey("MAGMAFISH").index;
	private static final int SULPHUR = MaterialRegistry.byKey("SULPHUR").index;

	@BeforeEach
	void setUp() {
		t = new Tracker();
		now = 1_800_000_000_000L;
		t.clock = () -> now;
		t.price = m -> 2.0;
		sm = new SessionManager(t, new SessionManager.Sink() {
			@Override public void save(String id, JsonObject record) { saved.put(id, record); }
			@Override public void discard(String id) { discarded.add(id); saved.remove(id); }
		}, "test");
		sm.priceMode = () -> "NPC";
		sm.efficiency = () -> new JsonObject();
		sm.blocksMined = () -> 10;
		sm.start(now);
	}

	private static long[] one(int index, long n) {
		long[] u = new long[MaterialRegistry.size()];
		u[index] = n;
		return u;
	}

	@Test
	void everyMaterialHasAnActivityAndOldOnesAreMining() {
		assertEquals(Activity.MINING, MaterialRegistry.byKey("COAL").activity);
		assertEquals(Activity.FISHING, MaterialRegistry.byKey("MAGMAFISH").activity);
		assertTrue(MaterialRegistry.byKey("SULPHUR").countsIn(Activity.FISHING));
		assertTrue(MaterialRegistry.byKey("SULPHUR").countsIn(Activity.MINING));
		assertEquals(28, MaterialRegistry.byKey("SULPHUR").index); // old keys keep their place
		assertEquals(80, MaterialRegistry.byKey("MAGMAFISH").unitsFor("MAGMA_FISH_SILVER"));
	}

	@Test
	void fishingItemsDoNotCountInAMiningSession() {
		t.onSackGain(one(MAGMAFISH, 50));
		t.onSackGain(one(COAL, 5));
		assertEquals(0, t.session.units[MAGMAFISH]);
		assertEquals(5, t.session.units[COAL]);
	}

	@Test
	void changingActivitySavesTheOldSessionAndStartsANewOne() {
		t.onSackGain(one(COAL, 100));
		now += 60_000;
		sm.switchActivity(Activity.FISHING, now);
		assertEquals(1, saved.size());
		JsonObject mining = saved.values().iterator().next();
		assertEquals("mining", mining.get("activity").getAsString());
		assertTrue(mining.has("efficiency"));
		assertEquals(Activity.FISHING, sm.activity());
		assertEquals(0, t.session.units[COAL]);

		t.onSackGain(one(MAGMAFISH, 30));
		t.onSackGain(one(SULPHUR, 53));
		t.onSackGain(one(COAL, 7)); // ignored while fishing
		assertEquals(30, t.session.units[MAGMAFISH]);
		assertEquals(53, t.session.units[SULPHUR]);
		assertEquals(0, t.session.units[COAL]);
		sm.end(now + 1000);
		JsonObject fishing = saved.values().stream().filter(o -> "fishing".equals(o.get("activity").getAsString())).findFirst().orElseThrow();
		assertFalse(fishing.has("efficiency"));
		assertFalse(fishing.has("blocksMined"));
		assertFalse(fishing.has("miningMethod"));
		assertEquals(30, fishing.getAsJsonObject("materials").getAsJsonObject("MAGMAFISH").get("units").getAsLong());
	}

	@Test
	void anEmptySessionJustChangesActivity() {
		String id = sm.id();
		sm.switchActivity(Activity.FISHING, now + 1000);
		assertEquals(id, sm.id());
		assertTrue(saved.isEmpty());
		assertEquals(Activity.FISHING, t.activity);
	}

	@Test
	void otherActivitiesKeepTheirOwnLifetimeTotals() {
		t.onSackGain(one(SULPHUR, 10));
		sm.switchActivity(Activity.FISHING, now + 1000);
		t.onSackGain(one(SULPHUR, 53));
		t.onSackGain(one(MAGMAFISH, 30));
		assertEquals(10, t.lifetime.units[SULPHUR]); // the old totals stay mining only
		assertEquals(20.0, t.lifetime.coins);
		Stats f = t.activityLifetime(Activity.FISHING);
		assertEquals(53, f.units[SULPHUR]);
		assertEquals(30, f.units[MAGMAFISH]);
		assertEquals(166.0, f.coins);
	}

	@Test
	void aFishingRecapNamesTheActivityAndIsNotComparedWithMining() {
		JsonObject fish = com.google.gson.JsonParser.parseString("""
				{"id":"f1","uuid":"u1","activity":"fishing","startedAt":"2026-11-22T17:00:00Z","endedAt":"2026-11-22T18:00:00Z",
				 "activeMs":3600000,"coins":2000000,"materials":{"MAGMAFISH":{"units":5000,"coins":2000000}},
				 "fishing":{"seaCreatures":120,"rareDrops":["Slug Boots"]}}""").getAsJsonObject();
		JsonObject mine = com.google.gson.JsonParser.parseString("""
				{"id":"m1","uuid":"u2","startedAt":"2026-11-21T17:00:00Z","endedAt":"2026-11-21T18:00:00Z",
				 "activeMs":3600000,"coins":1000000,"materials":{"COAL":{"units":100000,"coins":1000000}}}""").getAsJsonObject();
		var f = dev.tige.coaltracker.analytics.SessionSummary.fromJson(fish);
		var m = dev.tige.coaltracker.analytics.SessionSummary.fromJson(mine);
		assertEquals(Activity.FISHING, f.activity());
		assertEquals(Activity.MINING, m.activity());
		List<String> lines = dev.tige.coaltracker.analytics.Recap.lines("Session recap", f, List.of(m), List.of());
		String all = String.join("\n", lines);
		assertTrue(lines.get(0).contains("Fishing"), all);
		assertTrue(all.contains("Sea creatures"), all);
		assertTrue(all.contains("Slug Boots"), all);
		assertFalse(all.contains("vs your"), all); // no fishing average yet; the mining session is not used
	}
}
