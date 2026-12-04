package dev.tige.coaltracker.tracking;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.MaterialRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionManagerTest {
	private static final int COAL = 0, STONE = 1;
	private Tracker t;
	private SessionManager sm;
	private long now;
	private final Map<String, JsonObject> saved = new LinkedHashMap<>();
	private final List<String> discarded = new ArrayList<>();
	private boolean autoStart = true;
	private int idleEnd = 0;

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
		sm.autoStartAfterStop = () -> autoStart;
		sm.idleEndMinutes = () -> idleEnd;
		sm.start(now);
	}

	private static long[] units(long coal, long stone) {
		long[] u = new long[MaterialRegistry.size()];
		u[COAL] = coal;
		u[STONE] = stone;
		return u;
	}

	private JsonObject only() {
		assertEquals(1, saved.size());
		return saved.values().iterator().next();
	}

	@Test
	void anEmptySessionIsNotSaved() {
		sm.end(now + 5_000);
		assertTrue(saved.isEmpty());
	}

	@Test
	void endingASessionSavesTotalsSourcesAndCoinsPerMaterial() {
		t.onSackGain(units(320, 576));
		t.onStashSnapshot(units(0, 0), 0);
		t.onStashSnapshot(units(100, 0), 100);
		t.session.activeMs = 600_000;
		sm.tick(now, "Crystal Hollows");
		now += 600_000;
		sm.end(now);

		JsonObject r = only();
		assertEquals(2, r.get("formatVersion").getAsInt());
		assertFalse(r.get("inProgress").getAsBoolean());
		assertEquals(600_000, r.get("activeMs").getAsLong());
		assertEquals((420 + 576) * 2.0, r.get("coins").getAsDouble(), 1e-9);
		assertEquals("NPC", r.get("priceMode").getAsString());
		assertEquals("Crystal Hollows", r.getAsJsonArray("areas").get(0).getAsString());
		JsonObject coal = r.getAsJsonObject("materials").getAsJsonObject("COAL");
		assertEquals(420, coal.get("units").getAsLong());
		assertEquals(320, coal.get("sacks").getAsLong());
		assertEquals(100, coal.get("stash").getAsLong());
		assertEquals(0, coal.get("inventory").getAsLong());
		assertEquals(840.0, coal.get("coins").getAsDouble(), 1e-9);
		assertFalse(r.getAsJsonObject("materials").has("MITHRIL"));
		assertTrue(r.getAsJsonArray("samples").size() >= 1);
	}

	@Test
	void startSavesTheOldSessionAndClearsTheNumbers() {
		t.onSackGain(units(160, 0));
		now += 1_000;
		sm.start(now);
		assertEquals(1, saved.size());
		assertEquals(0, t.session.units[COAL]);
		assertEquals(160, t.lifetime.units[COAL]);
	}

	@Test
	void stopSavesAndThenIgnoresGainsWhenAutoStartIsOff() {
		autoStart = false;
		t.onSackGain(units(160, 0));
		sm.stop(now);
		assertTrue(sm.isStopped());
		t.onSackGain(units(999, 0));
		assertEquals(160, t.session.units[COAL]);
		assertEquals(160, t.lifetime.units[COAL]);
		assertEquals(1, saved.size());
	}

	@Test
	void miningAfterAStopStartsANewSessionByItself() {
		t.onSackGain(units(160, 0));
		sm.stop(now);
		now += 5_000;
		t.onSackGain(units(40, 0));
		assertFalse(sm.isStopped());
		assertEquals(40, t.session.units[COAL]);
		assertEquals(200, t.lifetime.units[COAL]);
		now += 1_000;
		sm.end(now);
		assertEquals(2, saved.size());
	}

	@Test
	void resetThrowsTheSessionAwayIncludingItsInProgressFile() {
		t.onSackGain(units(160, 0));
		now += SessionManager.AUTOSAVE_EVERY_MS;
		sm.tick(now, null);
		assertTrue(only().get("inProgress").getAsBoolean());
		sm.reset(now);
		assertTrue(saved.isEmpty());
		assertEquals(1, discarded.size());
		assertEquals(0, t.session.units[COAL]);
	}

	@Test
	void timelineSamplesFollowActiveTime() {
		for (int i = 1; i <= 4; i++) {
			t.onSackGain(units(100, 0));
			t.session.activeMs = i * SessionManager.SAMPLE_EVERY_ACTIVE_MS;
			sm.tick(now += 15_000, null);
		}
		assertEquals(4, sm.samples().size());
		assertEquals(400, sm.samples().get(3).units()[COAL]);
		assertEquals(800.0, sm.samples().get(3).coins(), 1e-9);
		t.session.activeMs += 100; // not enough active time for another point
		sm.tick(now += 60_000, null);
		assertEquals(4, sm.samples().size());
	}

	@Test
	void timelineIsThinnedInsteadOfGrowingForever() {
		for (int i = 1; i <= SessionManager.MAX_SAMPLES + 10; i++) {
			t.session.activeMs = i * SessionManager.SAMPLE_EVERY_ACTIVE_MS * 4;
			sm.tick(now += 1_000, null);
		}
		assertTrue(sm.samples().size() <= SessionManager.MAX_SAMPLES);
		assertTrue(sm.samples().size() > SessionManager.MAX_SAMPLES / 3);
	}

	@Test
	void finishedSessionsAreReportedForTheRecapWithWhetherThePlayerSawTheEnd() {
		List<Boolean> seen = new ArrayList<>();
		sm.onFinished = (record, wasSeen) -> {
			assertFalse(record.get("inProgress").getAsBoolean());
			seen.add(wasSeen);
		};
		t.onSackGain(units(160, 0));
		sm.stop(now += 60_000); // stopped by command (or idle end): shown at once
		t.onSackGain(units(40, 0));
		sm.end(now += 60_000); // disconnect or quit: shown on the next join
		sm.end(now += 60_000); // nothing left: not reported again
		assertEquals(List.of(true, false), seen);
	}

	@Test
	void longIdleEndsTheSessionWhenThatSettingIsOn() {
		idleEnd = 10;
		t.onSackGain(units(160, 0));
		sm.tick(now, null);
		sm.tick(now += 9 * 60_000, null);
		assertFalse(sm.isStopped());
		sm.tick(now += 2 * 60_000, null);
		assertTrue(sm.isStopped());
		assertFalse(only().get("inProgress").getAsBoolean());
	}

	@Test
	void stoppedSessionsDoNotAccumulateUntrackedItems() {
		autoStart = false;
		sm.stop(now);
		t.onUntrackedSackItems(Map.of("Magmafish", 3L));
		assertTrue(t.untrackedSackItems().isEmpty());
	}

	@Test
	void formatTwoRecordHasIdentityPricingAndConfidence() {
		sm.priceSourceOf = m -> "NPC";
		sm.bazaarTaxPercent = () -> 1.25;
		sm.followingRoute = () -> "Coal loop";
		sm.start(now); // new session with the suppliers above
		t.session.units[COAL] = 100;
		t.session.coinsByMaterial[COAL] = 250;
		t.session.coins = 250;
		t.session.activeMs = 60_000;
		sm.tick(now + 60_000, "Crystal Hollows");
		sm.end(now + 120_000);
		JsonObject o = only();
		assertEquals(2, o.get("formatVersion").getAsInt());
		String uuid = o.get("uuid").getAsString();
		assertEquals(36, uuid.length());
		assertTrue(o.get("id").getAsString().endsWith("-" + uuid.substring(0, 8)));
		assertEquals("completed", o.get("status").getAsString());
		assertFalse(o.get("inProgress").getAsBoolean());
		assertEquals(120_000, o.get("durationMs").getAsLong());
		assertEquals("Crystal Hollows", o.get("primaryArea").getAsString());
		assertEquals("Coal loop", o.get("method").getAsString());
		JsonObject coal = o.getAsJsonObject("materials").getAsJsonObject(MaterialRegistry.ALL[COAL].key);
		assertEquals(2.5, coal.get("pricePerUnit").getAsDouble(), 1e-9);
		assertEquals(100, coal.get("unitsConfirmed").getAsLong());
		assertEquals(0, coal.get("unitsEstimated").getAsLong());
		assertEquals("NPC", coal.get("priceSource").getAsString());
		assertEquals(100 * MaterialRegistry.ALL[COAL].npcPerUnit(), coal.get("npcValue").getAsDouble(), 1e-9);
		assertEquals(1.25, o.getAsJsonObject("pricing").get("bazaarTaxPercent").getAsDouble());
		assertTrue(o.get("xp").isJsonNull());
		assertEquals("confirmed", o.getAsJsonObject("confidence").get("quantities").getAsString());
		// The in-game history still reads it
		var summary = dev.tige.coaltracker.analytics.SessionSummary.fromJson(o);
		assertEquals(250, summary.coins(), 1e-9);
		assertEquals(100, summary.units()[COAL]);
	}

	@Test
	void sessionsGetDifferentIdsEvenInTheSameSecond() {
		String first = sm.id();
		sm.start(now);
		assertFalse(first.equals(sm.id()));
	}

	@Test
	void theProfileIsSavedWithTheSessionAndAdoptedWhenLearnedLate() {
		// Began with no profile known: the first one Hypixel names is adopted.
		t.onSackGain(units(10, 0));
		JsonObject p = new JsonObject();
		p.addProperty("id", "p1");
		p.addProperty("name", "Grapes");
		sm.adoptProfile(p);
		assertEquals("p1", sm.profileId());
		JsonObject other = new JsonObject();
		other.addProperty("id", "p2");
		sm.adoptProfile(other);
		assertEquals("p1", sm.profileId(), "a session never changes profile");
		sm.end(now + 1000);
		assertEquals("Grapes", only().getAsJsonObject("profile").get("name").getAsString());
		// A new session takes the current profile when it begins.
		sm.currentProfile = () -> other;
		sm.start(now + 2000);
		assertEquals("p2", sm.profileId());
	}
}
