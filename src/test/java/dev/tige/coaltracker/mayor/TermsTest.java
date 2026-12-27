package dev.tige.coaltracker.mayor;

import com.google.gson.JsonParser;
import dev.tige.coaltracker.calendar.SbEvent;
import dev.tige.coaltracker.calendar.SkyblockClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Who was in office when (idea A19). */
class TermsTest {
	static final long H = 3_600_000L;

	@AfterEach
	void reset() {
		Terms.load(null);
	}

	static Terms.Term term(int year, String mayor, List<String> perks, String minister, String ministerPerk) {
		return new Terms.Term(year, mayor, perks, minister, ministerPerk);
	}

	@Test
	void oldSessionsFindTheirMayor() {
		// 2026-11-12, the first day of tracking, and 2026-11-30, when Hypixel's own answer said Diaz with Diana.
		assertEquals("Foxy", Terms.at(Instant.parse("2026-11-12T21:00:00Z").toEpochMilli()).mayor());
		assertEquals("Diaz, minister Diana", Terms.at(Instant.parse("2026-11-30T12:00:00Z").toEpochMilli()).names());
		assertEquals(527, Terms.at(Instant.parse("2026-11-30T12:00:00Z").toEpochMilli()).year());
		assertNull(Terms.at(Instant.parse("2026-12-02T12:00:00Z").toEpochMilli()), "not recorded: never guessed");
		assertNull(Terms.at(0));
	}

	@Test
	void theModsOwnReadingsWinAndBrokenOnesAreSkipped() {
		int before = Terms.stamp();
		Terms.load(JsonParser.parseString("{\"elections\":{"
				+ "\"527\":{\"year\":527,\"mayor\":\"Diaz\",\"perks\":[\"Volume Trading\"],\"minister\":\"Diana\"},"
				+ "\"529\":{\"year\":529,\"mayor\":\"Cole\",\"perks\":[\"Mining Fiesta\",\"Molten Forge\"],\"minister\":\"Paul\",\"ministerPerk\":\"EZPZ\"},"
				+ "\"530\":{\"mayor\":\"NoYear\"},\"531\":7,\"532\":{\"year\":532,\"perks\":[]}}}").getAsJsonObject());
		assertTrue(Terms.stamp() > before);
		assertEquals(List.of("Volume Trading"), Terms.of(527).perks());
		assertEquals(List.of("Mining Fiesta", "Molten Forge"), Terms.of(529).perksFor("MINING"));
		assertEquals(List.of("EZPZ"), Terms.of(529).perksFor("DUNGEONS"));
		assertNull(Terms.of(530));
		assertNull(Terms.of(531));
		assertNull(Terms.of(532));
		assertEquals("Marina", Terms.of(525).mayor(), "terms before the mod kept a history stay");
	}

	@Test
	void fiestaNeedsThePerkNotJustCole() {
		long t = ElectionData.termStartMs(529) + H;
		assertEquals(Terms.Fiesta.ON, Terms.fiesta(term(529, "Cole", List.of("Mining Fiesta"), "Paul", "EZPZ"), t, t));
		assertEquals(Terms.Fiesta.OFF, Terms.fiesta(term(529, "Cole", List.of("Molten Forge"), "Paul", "EZPZ"), t, t));
		assertEquals(Terms.Fiesta.ON, Terms.fiesta(term(529, "Paul", List.of("EZPZ"), "Cole", "Mining Fiesta"), t, t));
		assertEquals(Terms.Fiesta.OFF, Terms.fiesta(term(529, "Paul", List.of("EZPZ"), "Cole", "Prospection"), t, t));
		assertEquals(Terms.Fiesta.UNKNOWN, Terms.fiesta(term(529, "Paul", List.of("EZPZ"), "Cole", null), t, t), "which perk Cole kept was never read");
		assertEquals(Terms.Fiesta.OFF, Terms.fiesta(term(529, "Paul", List.of("EZPZ"), "Diana", null), t, t));
		assertEquals(Terms.Fiesta.UNKNOWN, Terms.fiesta(null, t, t));
	}

	@Test
	void foxysExtraEventIsOnlyUnsureInItsWeek() {
		Terms.Term foxy = Terms.of(524);
		long start = foxy.start() + H;
		assertEquals(Terms.Fiesta.OFF, Terms.fiesta(foxy, start, start + H));
		long day = SkyblockClock.day(foxy.start());
		while (!SbEvent.FOXY_FIESTA.matches(day)) day++;
		long in = SkyblockClock.dayStart(day);
		assertTrue(in < foxy.end());
		assertEquals(Terms.Fiesta.UNKNOWN, Terms.fiesta(foxy, in - H, in + 1000));
	}

	@Test
	void aSessionAcrossTwoTermsCountsOnlyWhenBothAgree() {
		Terms.load(JsonParser.parseString("{\"elections\":{"
				+ "\"528\":{\"year\":528,\"mayor\":\"Paul\",\"perks\":[\"EZPZ\"],\"minister\":\"Diana\",\"ministerPerk\":\"Lucky!\"},"
				+ "\"529\":{\"year\":529,\"mayor\":\"Cole\",\"perks\":[\"Mining Fiesta\"]}}}").getAsJsonObject());
		long change = ElectionData.termStartMs(529), first = ElectionData.termStartMs(528);
		assertEquals(Terms.Fiesta.OFF, Terms.fiesta(change - 2 * H, change - H));
		assertEquals(Terms.Fiesta.ON, Terms.fiesta(change + H, change + 2 * H));
		assertEquals(Terms.Fiesta.UNKNOWN, Terms.fiesta(change - H, change + H));
		assertEquals(Terms.Fiesta.OFF, Terms.fiesta(first - H, first + H), "Diaz to Paul: no Fiesta on either side");
	}
}
