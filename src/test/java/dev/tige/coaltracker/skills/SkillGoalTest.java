package dev.tige.coaltracker.skills;

import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.tracking.Stats;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SkillGoalTest {
	static final long H = 3_600_000L, D = 86_400_000L, NOW = 1_800_000_000_000L;

	@AfterEach
	void clear() {
		Skills.BOOK.load("{}");
	}

	@Test
	void tables() {
		assertEquals(55_172_425, SkillTable.Skill.FARMING.xpFor(50));
		assertEquals(111_672_425, SkillTable.Skill.MINING.xpFor(60));
		assertEquals(4_300_000, SkillTable.Skill.FARMING.step(51));
		assertEquals(1_600_000, SkillTable.Skill.HUNTING.step(34));
		assertEquals(100, SkillTable.Skill.SOCIAL.step(2));
		assertEquals(94_450, SkillTable.Skill.RUNECRAFTING.xpFor(25));
		assertEquals(25, SkillTable.Skill.SOCIAL.maxLevel());
		assertEquals(50, SkillTable.Skill.FARMING.levelAt(59_000_000));
		assertEquals(60, SkillTable.Skill.MINING.levelAt(491_322_418.9));
		assertEquals(SkillTable.Skill.TAMING, SkillTable.byName("taming"));
	}

	// Lines from capture-20261123-164226 ("Your Skills").
	@Test
	void readsMenuItems() {
		var farming = SkillText.read("Farming 50", List.of("Harvest crops and shear sheep to", "earn Farming EXP!", "",
				"Progress to Level 51: 92.6%", "                          3,979,880.3/4.3M", "", "Level 51 Rewards:"));
		assertNotNull(farming);
		assertEquals(50, farming.level());
		assertEquals(55_172_425 + 3_979_880.3, farming.totalXp(), 0.01);
		assertTrue(farming.exact());
		assertFalse(farming.maxed());

		var mining = SkillText.read("Mining 60", List.of("Mining EXP!", "", "Max Skill level reached!", "                     491,322,418.9", "", "Click to view!"));
		assertEquals(491_322_418.9, mining.totalXp(), 0.01);
		assertTrue(mining.maxed());

		var taming = SkillText.read("Taming 57", List.of("Progress to Level 58: 6,562.1%", "419,977,136.6/6.4M"));
		assertEquals(SkillTable.Skill.TAMING.xpFor(57) + 419_977_136.6, taming.totalXp(), 0.01);
		assertTrue(taming.exact());

		var social = SkillText.read("Social 1", List.of("Progress to Level 2: 53.2%", "53.2/100"));
		assertEquals(50 + 53.2, social.totalXp(), 0.01);

		var roman = SkillText.read("Hunting XXXIII", List.of("Progress to Level 34: 9.2%", "147,365.7/1.6M"));
		assertEquals(33, roman.level());

		var wrong = SkillText.read("Hunting 33", List.of("Progress to Level 34: 9.2%", "147,365.7/9.9M"));
		assertFalse(wrong.exact());

		assertNull(SkillText.read("Your Skills", List.of("54.8 Skill Avg.")));
		assertNull(SkillText.read("Dungeoneering", List.of("Complete Dungeons")));
		assertNull(SkillText.read("Tier 1", List.of("Max Skill level reached!", "1")));
	}

	@Test
	void bookRateAndRoundTrip() {
		SkillBook b = new SkillBook();
		var r = new SkillText.Reading(SkillTable.Skill.FARMING, 50, 59_000_000, false, true);
		assertTrue(b.record("p", r, NOW - 4 * D));
		assertFalse(b.record("p", r, NOW - 4 * D + H)); // same XP soon after: nothing new
		assertNull(b.rate("p", SkillTable.Skill.FARMING, NOW));
		b.record("p", new SkillText.Reading(SkillTable.Skill.FARMING, 51, 61_000_000, false, true), NOW);
		var rate = b.rate("p", SkillTable.Skill.FARMING, NOW);
		assertEquals(500_000, rate.perDay(), 1);
		assertEquals(4, rate.days(), 0.01);

		// short spans count as a whole day
		SkillBook s = new SkillBook();
		s.record(null, new SkillText.Reading(SkillTable.Skill.MINING, 60, 100, true, true), NOW - 2 * H);
		s.record(null, new SkillText.Reading(SkillTable.Skill.MINING, 60, 1_100, true, true), NOW);
		assertEquals(1_000, s.rate(null, SkillTable.Skill.MINING, NOW).perDay(), 0.01);

		SkillBook copy = new SkillBook();
		copy.load(b.toJson());
		assertEquals(2, copy.points("p", SkillTable.Skill.FARMING).size());
		assertEquals(61_000_000, copy.latest("p", SkillTable.Skill.FARMING).xp(), 0.01);

		// XP going down starts the list again
		b.record("p", new SkillText.Reading(SkillTable.Skill.FARMING, 40, 10, false, true), NOW + H);
		assertEquals(1, b.points("p", SkillTable.Skill.FARMING).size());
	}

	@Test
	void skillGoalProgress() {
		Goal level = Goal.skill("FARMING", SkillTable.Skill.FARMING.xpFor(55));
		assertTrue(level.isSkill() && level.isTotal());
		assertEquals("Farming 55", Goals.label(level));
		assertEquals("Farming 55", Goals.title(level));
		Goal xp = Goal.skill("MINING", 600_000_000);
		assertEquals("Mining XP", Goals.label(xp));
		assertEquals("600M Mining XP", Goals.title(xp).replace(".00", ""));

		var ctx = Goals.Context.of(new Stats(), new Stats());
		var unknown = Goals.progress(level, ctx);
		assertFalse(unknown.known());
		assertEquals("open /skills once", Goals.eta(level, unknown));

		Skills.BOOK.record(null, new SkillText.Reading(SkillTable.Skill.FARMING, 50, 59_000_000, false, true), ctx.now() - 10 * D);
		Skills.BOOK.record(null, new SkillText.Reading(SkillTable.Skill.FARMING, 51, 61_000_000, false, true), ctx.now());
		var p = Goals.progress(level, ctx);
		assertTrue(p.known());
		double remaining = SkillTable.Skill.FARMING.xpFor(55) - 61_000_000;
		assertEquals(remaining, p.remaining(), 0.5);
		assertEquals(200_000, p.rate().perDay(), 1);
		assertTrue(p.rate().byDays());
		long expect = ctx.now() + (long) (remaining / 200_000 * D);
		assertEquals(expect, p.dateMs(), 1_000);
		assertTrue(Goals.eta(level, p).startsWith("about "));
		assertTrue(Goals.skillText(level, p).startsWith("Level 51, 1.53M / 4.6"), Goals.skillText(level, p));

		Goal reached = Goal.skill("FARMING", SkillTable.Skill.FARMING.xpFor(40));
		assertTrue(Goals.progress(reached, ctx).done());
	}

	@Test
	void soonestFirst() {
		var ctx = Goals.Context.of(new Stats(), new Stats());
		Skills.BOOK.record(null, new SkillText.Reading(SkillTable.Skill.FARMING, 50, 59_000_000, false, true), ctx.now() - 10 * D);
		Skills.BOOK.record(null, new SkillText.Reading(SkillTable.Skill.FARMING, 51, 61_000_000, false, true), ctx.now());
		List<Goal> goals = List.of(
				Goal.skill("FARMING", SkillTable.Skill.FARMING.xpFor(40)),        // reached
				Goal.skill("HUNTING", SkillTable.Skill.HUNTING.xpFor(40)),        // not read yet
				Goal.skill("FARMING", SkillTable.Skill.FARMING.xpFor(60)),        // later
				Goal.skill("FARMING", SkillTable.Skill.FARMING.xpFor(53)));       // sooner
		var progress = goals.stream().map(g -> Goals.progress(g, ctx)).toList();
		assertEquals(List.of(3, 2, 1, 0), Goals.soonestFirst(goals, progress));
	}
}
