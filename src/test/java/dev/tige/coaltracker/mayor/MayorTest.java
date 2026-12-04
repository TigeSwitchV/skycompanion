package dev.tige.coaltracker.mayor;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.calendar.SbEvent;
import dev.tige.coaltracker.calendar.Schedule;
import dev.tige.coaltracker.calendar.SkyblockClock;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MayorTest {
	private static String sample() throws Exception {
		try (var in = MayorTest.class.getResourceAsStream("/mayor/election-528.json")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static long at(int year, int month, int dom) {
		return SkyblockClock.dayStart(SkyblockClock.dayOf(year, month, dom));
	}

	@Test
	void parsesThePublicElectionResource() throws Exception {
		ElectionData.Election e = ElectionData.parse(sample());
		assertTrue(e.known());
		assertEquals("Diaz", e.mayor());
		assertEquals(527, e.mayorYear());
		assertEquals(4, e.mayorPerks().size());
		assertEquals("Shopping Spree", e.mayorPerks().get(0).name());
		assertEquals(PerkBook.Tag.ECONOMY, e.mayorPerks().get(0).tags().get(0));
		assertEquals("Diana", e.minister());
		assertEquals("Huntress' Intuition", e.ministerPerk().name());
		assertEquals(528, e.runningYear());
		assertEquals(5, e.running().size());
		assertEquals(5, e.mayorElection().size());
		assertEquals("Diana", e.runningByVotes().get(0).name());
		// Term arithmetic: mayor of election 527 serves Late Spring 27 of 528 to Late Spring 27 of 529.
		assertEquals(at(528, 3, 27), e.termStart());
		assertEquals(at(529, 3, 27), e.termEnd());
		assertEquals(at(529, 3, 27), e.runningEnds());
		assertEquals(527, ElectionData.officeYearAt(at(529, 2, 1)));
		assertEquals(528, ElectionData.officeYearAt(at(529, 3, 27)));
		assertEquals("Gain +10 Tracking.", ElectionData.plain(e.ministerPerk().description()));
	}

	@Test
	void specialMayorsEveryEightYears() {
		assertEquals("Scorpius", PerkBook.specialFor(528));
		assertEquals("Derpy", PerkBook.specialFor(512));
		assertEquals("Jerry", PerkBook.specialFor(520));
		assertNull(PerkBook.specialFor(527));
		assertTrue(PerkBook.special("jerry"));
		assertFalse(PerkBook.special("Cole"));
	}

	@Test
	void perkTagsAndSkillFilter() {
		PerkBook.Perk fiesta = PerkBook.of("§6Mining Fiesta", "Cole");
		assertTrue(fiesta.has(PerkBook.Tag.MINING));
		assertNotNull(fiesta.usedBy());
		assertTrue(PerkBook.forSkill(fiesta, "MINING"));
		assertFalse(PerkBook.forSkill(fiesta, "FISHING"));
		assertTrue(PerkBook.forSkill(fiesta, "ALL"));
		assertTrue(PerkBook.forSkill(PerkBook.of("MOAR SKILLZ!!!", "Derpy"), "FISHING"));
		assertTrue(PerkBook.forSkill(PerkBook.of("Huntress' Intuition", "Diana"), "FORAGING"));
		PerkBook.Perk unknown = PerkBook.of("Brand New Perk", "Cole");
		assertEquals(PerkBook.Tag.OTHER, unknown.tags().get(0));
		assertEquals(4, PerkBook.pool("Marina").size());
		JsonObject extra = new JsonObject();
		extra.addProperty("name", "Extra Event");
		extra.addProperty("description", "Schedules an extra §bFishing Festival §7event during the year.");
		ElectionData.ActivePerk p = ElectionData.perk(extra, "Foxy");
		assertTrue(p.has(PerkBook.Tag.FISHING));
		assertEquals("Fishing Festival", ElectionData.extraEvent(p));
	}

	@Test
	void calendarUsesThePerksInOffice() {
		long now = at(500, 5, 10);
		long term = at(500, 3, 27);
		// Marina won without Fishing Festival: no festival this term.
		Schedule.Office marina = new Schedule.Office("Marina", "Cole", term + 60_000).withPerks(Set.of("fishingxpbuff", "luckofthesea20"), "moltenforge");
		assertNull(Schedule.next(SbEvent.FISHING_FESTIVAL, now, marina));
		// Minister Cole kept Molten Forge, not Mining Fiesta.
		assertNull(Schedule.next(SbEvent.MINING_FIESTA, now, marina));
		Schedule.Office cole = new Schedule.Office("Marina", "Cole", term + 60_000).withPerks(Set.of("fishingfestival"), "miningfiesta");
		assertEquals(Schedule.Sure.MAYOR, Schedule.next(SbEvent.FISHING_FESTIVAL, now, cole).sure());
		assertEquals(Schedule.Sure.MINISTER_PERK, Schedule.next(SbEvent.MINING_FIESTA, now, cole).sure());
		// Foxy's extra event says which one.
		Schedule.Office foxy = new Schedule.Office("Foxy", null, term + 60_000).withPerks(Set.of("extraevent", "extraevent:fishing"), null);
		assertNull(Schedule.next(SbEvent.FOXY_FIESTA, now, foxy));
		assertNotNull(Schedule.next(SbEvent.FOXY_FISHING, now, foxy));
		// Names only (no election data): as before.
		assertEquals(Schedule.Sure.MINISTER, Schedule.next(SbEvent.MINING_FIESTA, now, new Schedule.Office("Marina", "Cole", term + 60_000)).sure());
	}

	@Test
	void enrichOnlyForTheSameMayorThisTerm() throws Exception {
		ElectionData.Election e = ElectionData.parse(sample());
		Schedule.Office tab = new Schedule.Office("Diaz", "Diana", at(529, 1, 1));
		Schedule.Office rich = Mayors.enrich(tab, e, true);
		assertTrue(rich.mayorPerks().contains("stockexchange"));
		assertEquals("huntressintuition", rich.ministerPerk());
		assertSame(tab, Mayors.enrich(tab, e, false));
		Schedule.Office other = new Schedule.Office("Cole", "Diana", at(529, 1, 1));
		assertSame(other, Mayors.enrich(other, e, true));
	}

	@Test
	void historyIsAddOnly() throws Exception {
		ElectionData.Election e = ElectionData.parse(sample());
		JsonObject h = new JsonObject();
		assertTrue(Mayors.addToHistory(h, e, 1L));
		assertFalse(Mayors.addToHistory(h, e, 2L));
		JsonObject y = h.getAsJsonObject("elections").getAsJsonObject("527");
		assertEquals("Diaz", y.get("mayor").getAsString());
		assertEquals("Huntress' Intuition", y.get("ministerPerk").getAsString());
		assertEquals(5, y.getAsJsonArray("candidates").size());
		assertEquals(1L, y.get("seenAt").getAsLong());
	}

	@Test
	void fetchSchedule() throws Exception {
		ElectionData.Election e = ElectionData.parse(sample());
		long now = at(529, 1, 1);
		assertTrue(Mayors.due(now, e, 0, 0));
		assertFalse(Mayors.due(now, e, now - 60_000, now - 60_000));
		assertTrue(Mayors.due(now, e, now - Mayors.EVERY_MS, now - Mayors.EVERY_MS));
		// Failed a minute ago: wait for the retry gap.
		assertFalse(Mayors.due(now, e, now - Mayors.EVERY_MS * 2, now - 60_000));
		// Election closed: read again soon.
		long after = e.runningEnds() + 5 * 60_000;
		assertTrue(Mayors.due(after, e, after - 10 * 60_000, after - 10 * 60_000));
	}
}
