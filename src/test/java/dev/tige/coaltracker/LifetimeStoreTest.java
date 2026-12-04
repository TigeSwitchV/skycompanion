package dev.tige.coaltracker;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.storage.LifetimeStore;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The lifetime save file must stay compatible across every version. These tests guard that. */
class LifetimeStoreTest {
	@TempDir
	Path dir;
	private Path file;
	private LifetimeStore store;
	private static final int COAL = 0, STONE = 1;

	@BeforeEach
	void setUp() {
		file = dir.resolve("coaltracker-lifetime.json");
		store = new LifetimeStore(file);
	}

	/** What the game does on a save: write, and clear the totals if the file had been deleted. */
	private void save(Stats s) {
		if (store.write(store.snapshot(s))) s.clear();
	}

	private JsonObject read() throws Exception {
		return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
	}

	@Test
	void createsTheFileWhenMissing() throws Exception {
		Stats s = new Stats();
		store.load(s);
		assertTrue(Files.exists(file));
		JsonObject j = read();
		assertEquals(1, j.get("formatVersion").getAsInt());
		assertTrue(j.has("createdAt"));
		assertEquals(0, j.getAsJsonObject("units").get("COAL").getAsLong());
	}

	@Test
	void readsAFileWrittenBy130() throws Exception {
		Files.writeString(file, """
				{
				  "createdAt": "2026-11-12T23:30:00Z",
				  "units": { "COAL": 123456, "HARD_STONE": 789 },
				  "coins": 4567.5,
				  "activeMs": 3600000,
				  "formatVersion": 1
				}""");
		Stats s = new Stats();
		store.load(s);
		assertEquals(123456, s.units[COAL]);
		assertEquals(789, s.units[STONE]);
		assertEquals(4567.5, s.coins, 1e-9);
		assertEquals(3_600_000, s.activeMs);
		assertEquals(1.0, s.hours(), 1e-9);
	}

	@Test
	void savingKeepsFieldsAndMaterialsThisVersionDoesNotKnow() throws Exception {
		Files.writeString(file, """
				{
				  "createdAt": "2026-11-12T23:30:00Z",
				  "units": { "COAL": 10, "HARD_STONE": 20, "MITHRIL": 30 },
				  "coins": 1.0,
				  "activeMs": 1000,
				  "formatVersion": 1,
				  "futureField": { "a": [1, 2, 3] }
				}""");
		Stats s = new Stats();
		store.load(s);
		s.units[COAL] += 5;
		save(s);
		JsonObject j = read();
		assertEquals(15, j.getAsJsonObject("units").get("COAL").getAsLong());
		assertEquals(30, j.getAsJsonObject("units").get("MITHRIL").getAsLong());
		assertEquals(3, j.getAsJsonObject("futureField").getAsJsonArray("a").size());
		assertEquals("2026-11-12T23:30:00Z", j.get("createdAt").getAsString());
	}

	@Test
	void anUnreadableFileIsBackedUpNotLost() throws Exception {
		Files.writeString(file, "this is not json {{{");
		Stats s = new Stats();
		store.load(s);
		assertEquals(0, s.units[COAL]);
		try (var list = Files.list(dir)) {
			Path backup = list.filter(p -> p.getFileName().toString().contains(".unreadable-")).findFirst().orElseThrow();
			assertEquals("this is not json {{{", Files.readString(backup));
		}
		assertEquals(1, read().get("formatVersion").getAsInt());
	}

	@Test
	void deletingTheFileWhileRunningResetsLifetime() throws Exception {
		Stats s = new Stats();
		store.load(s);
		s.units[COAL] = 999;
		s.coins = 50;
		save(s);
		Files.delete(file);
		save(s);
		assertEquals(0, s.units[COAL]);
		assertEquals(0, s.coins, 1e-9);
		assertEquals(0, read().getAsJsonObject("units").get("COAL").getAsLong());
	}

	@Test
	void aSnapshotTakenBeforeADeleteResetCannotBringOldTotalsBack() throws Exception {
		Stats s = new Stats();
		store.load(s);
		s.units[COAL] = 999;
		LifetimeStore.Totals before = store.snapshot(s);
		LifetimeStore.Totals alsoBefore = store.snapshot(s);
		Files.delete(file);
		assertTrue(store.write(before));       // sees the deletion: writes zeros, reports a reset
		assertFalse(store.write(alsoBefore));  // stale snapshot is dropped
		assertEquals(0, read().getAsJsonObject("units").get("COAL").getAsLong());
		assertFalse(store.consumeReset());     // only the background save path raises this flag
	}

	@Test
	void theFileNameNeverChanges() {
		assertEquals("coaltracker-lifetime.json", LifetimeStore.FILE_NAME);
	}

	@Test
	void noTempFileIsLeftBehind() throws Exception {
		Stats s = new Stats();
		store.load(s);
		save(s);
		assertFalse(Files.exists(dir.resolve("coaltracker-lifetime.json.tmp")));
	}

	@Test
	void ratesWaitForTenSecondsOfActiveTime() {
		Stats s = new Stats();
		s.activeMs = 9_000;
		assertEquals(0, s.perHour(100), 1e-9);
		s.activeMs = 1_800_000;
		assertEquals(200, s.perHour(100), 1e-9);
	}

	@Test
	void sourceSplitIsSavedAndLoadedWithoutChangingTheOriginalFields() throws Exception {
		Stats s = new Stats();
		store.load(s);
		s.units[COAL] = 30;
		s.bySource[COAL][dev.tige.coaltracker.core.Events.Source.SACKS.ordinal()] = 20;
		s.bySource[COAL][dev.tige.coaltracker.core.Events.Source.MATERIAL_STASH.ordinal()] = 10;
		save(s);
		JsonObject j = read();
		assertEquals(30, j.getAsJsonObject("units").get("COAL").getAsLong());
		assertEquals(1, j.get("formatVersion").getAsInt());
		assertEquals(20, j.getAsJsonObject("bySource").getAsJsonObject("COAL").get("SACKS").getAsLong());

		Stats again = new Stats();
		new LifetimeStore(file).load(again);
		assertEquals(30, again.units[COAL]);
		assertEquals(20, again.bySource[COAL][dev.tige.coaltracker.core.Events.Source.SACKS.ordinal()]);
		assertEquals(10, again.bySource[COAL][dev.tige.coaltracker.core.Events.Source.MATERIAL_STASH.ordinal()]);
	}

	@Test
	void newMaterialsAreStoredUnderTheirOwnKeys() throws Exception {
		Stats s = new Stats();
		store.load(s);
		int mithril = dev.tige.coaltracker.data.MaterialRegistry.byKey("MITHRIL").index;
		s.units[mithril] = 146;
		save(s);
		assertEquals(146, read().getAsJsonObject("units").get("MITHRIL").getAsLong());
	}

	// ---- profile awareness (2.21.0) --------------------------------------------------------

	@Test
	void perProfileTotalsAreAddedBesideTheOldFieldsAndReadBack() throws Exception {
		Stats all = new Stats(), prof = new Stats();
		store.load(all);
		all.units[COAL] = 500;
		all.coins = 1000;
		prof.units[COAL] = 200;
		prof.activeMs = 60_000;
		store.write(store.snapshot(all, "p1", "Grapes", prof));
		JsonObject j = read();
		assertEquals(500, j.getAsJsonObject("units").get("COAL").getAsLong(), "the old fields keep the all-profile totals");
		JsonObject p = j.getAsJsonObject("byProfile").getAsJsonObject("p1");
		assertEquals("Grapes", p.get("name").getAsString());
		assertEquals(200, p.getAsJsonObject("units").get("COAL").getAsLong());
		LifetimeStore again = new LifetimeStore(file);
		Stats all2 = new Stats(), prof2 = new Stats();
		again.load(all2);
		again.loadProfile("p1", prof2, false, all2);
		assertEquals(200, prof2.units[COAL]);
		assertEquals(60_000, prof2.activeMs);
		// An older version saving the file keeps "byProfile" (unknown fields are preserved): simulated by a plain save.
		save(all2);
		assertTrue(read().getAsJsonObject("byProfile").has("p1"));
	}

	@Test
	void theLegacyProfileStartsFromTheAllProfileTotalsOthersFromZero() {
		Stats all = new Stats(), prof = new Stats();
		store.load(all);
		all.units[COAL] = 12345;
		all.activeMs = 99;
		store.loadProfile("grapes", prof, true, all);
		assertEquals(12345, prof.units[COAL]);
		assertEquals(99, prof.activeMs);
		store.loadProfile("banana", prof, false, all);
		assertEquals(0, prof.units[COAL]);
	}

	@Test
	void switchingBackBeforeTheWriteLandsReadsTheNewestTotals() {
		Stats all = new Stats(), prof = new Stats();
		store.load(all);
		prof.units[COAL] = 77;
		var p = new dev.tige.coaltracker.profile.ProfileInfo("p1", "Grapes", true, null, null, 0);
		store.saveAsync(all, p, prof); // queued on the IO thread
		Stats back = new Stats();
		store.loadProfile("p1", back, false, all);
		assertEquals(77, back.units[COAL]);
		dev.tige.coaltracker.core.IoThread.flush(5000); // let the queued write finish before the temp folder is deleted
	}

	@Test
	void otherActivitiesGoIntoByActivityAndTheOldFieldsStayMining() throws Exception {
		Stats mining = new Stats();
		store.load(mining);
		mining.units[COAL] = 500;
		mining.coins = 1000;
		Stats fishing = new Stats();
		int fish = dev.tige.coaltracker.data.MaterialRegistry.byKey("MAGMAFISH").index;
		int sulphur = dev.tige.coaltracker.data.MaterialRegistry.byKey("SULPHUR").index;
		fishing.units[fish] = 300;
		fishing.units[sulphur] = 53;
		fishing.coins = 9000;
		fishing.activeMs = 60_000;
		java.util.Map<String, LifetimeStore.Totals> acts = new java.util.LinkedHashMap<>();
		acts.put("fishing", store.snapshot(fishing));
		store.write(store.snapshot(mining).withActivities(acts));
		JsonObject j = read();
		assertEquals(1000.0, j.get("coins").getAsDouble());
		assertEquals(500, j.getAsJsonObject("units").get("COAL").getAsLong());
		assertFalse(j.getAsJsonObject("units").has("MAGMAFISH")); // no fishing keys in the mining totals
		JsonObject f = j.getAsJsonObject("byActivity").getAsJsonObject("fishing");
		assertEquals(300, f.getAsJsonObject("units").get("MAGMAFISH").getAsLong());
		assertEquals(53, f.getAsJsonObject("units").get("SULPHUR").getAsLong());
		assertFalse(f.getAsJsonObject("units").has("COAL"));
		assertEquals(9000.0, f.get("coins").getAsDouble());

		LifetimeStore again = new LifetimeStore(file);
		Stats m2 = new Stats();
		again.load(m2);
		java.util.Map<dev.tige.coaltracker.data.Activity, Stats> into = new java.util.EnumMap<>(dev.tige.coaltracker.data.Activity.class);
		again.loadActivities(into);
		assertEquals(500, m2.units[COAL]);
		assertEquals(0, m2.units[fish]);
		assertEquals(300, into.get(dev.tige.coaltracker.data.Activity.FISHING).units[fish]);
		assertEquals(60_000, into.get(dev.tige.coaltracker.data.Activity.FISHING).activeMs);
	}

	@Test
	void aMiningOnlySaveKeepsTheByActivityBlock() throws Exception {
		Stats mining = new Stats();
		store.load(mining);
		Stats fishing = new Stats();
		fishing.coins = 5;
		java.util.Map<String, LifetimeStore.Totals> acts = new java.util.LinkedHashMap<>();
		acts.put("fishing", store.snapshot(fishing));
		store.write(store.snapshot(mining).withActivities(acts));
		mining.units[COAL] = 1;
		store.write(store.snapshot(mining)); // what an older version, or a save without activities, does
		assertEquals(5.0, read().getAsJsonObject("byActivity").getAsJsonObject("fishing").get("coins").getAsDouble());
	}
}
