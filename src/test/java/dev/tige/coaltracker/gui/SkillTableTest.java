package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.SkillCompare;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.discord.DiscordText;
import dev.tige.coaltracker.hud.HudLayouts;
import dev.tige.coaltracker.hud.HudManager;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CH1 (3.100.0): {@link Activity} is the skill table. Adding a skill must reach every list that names the
 * skills; this test fails until it does, so nothing is forgotten (it replaces the "add it in these places"
 * lists that used to be in CLAUDE.md).
 */
class SkillTableTest {
	@Test
	void everySkillIsComplete() {
		Set<String> keys = new HashSet<>(), labels = new HashSet<>();
		for (Activity a : Activity.values()) {
			assertTrue(keys.add(a.key), a + ": key used twice");
			assertTrue(labels.add(a.label), a + ": label used twice");
			assertEquals(a.key, a.key.toLowerCase(java.util.Locale.ROOT), a + ": keys are lower case");
			assertFalse(a.mainLabel.isBlank(), a + ": own rate label");
			assertTrue(a.mainLabel.endsWith("/hr"), a + ": own rate label ends with /hr");
			assertFalse(a.emoji.isBlank(), a + ": Discord emoji");
			assertEquals(0xFF, a.hypixelColor >>> 24, a + ": Hypixel colour must be opaque ARGB");
			assertEquals(0, a.discordColor >>> 24, a + ": Discord colour is RGB");
			assertSame(a, Activity.of(a.key));
			assertSame(a, Activity.find(a.name()));
		}
	}

	@Test
	void everySkillHasItsSidebarSectionAndPages() {
		for (Activity a : Activity.values()) {
			Pages.Group g = Pages.Group.of(a);
			assertTrue(g.skill, a + ": section is a skill section");
			assertEquals(a.name(), g.name(), a + ": Config.menuSkill stores the section name, so it must match the skill");
			assertEquals(a.label, g.title);
			assertSame(a, ProfitPages.activityOf(g));
			Pages.Page h = Pages.historyOf(a), an = Pages.analyticsOf(a);
			assertNotSame(h, an);
			assertEquals(g, h.group, a + ": History page sits in the skill's section");
			assertEquals(g, an.group, a + ": Analytics page sits in the skill's section");
			assertTrue(Pages.MERGED.contains(h) && Pages.MERGED.contains(an), a + ": its pages are reached through History / Analytics");
			assertSame(a, Pages.historySkill(h));
		}
		int skillGroups = 0;
		for (Pages.Group g : Pages.Group.values()) if (g.skill) {
			skillGroups++;
			assertNotNull(g.activity, g + " is a skill section without a skill");
		}
		assertEquals(Activity.values().length, skillGroups, "one skill section per skill");
	}

	@Test
	void everySkillHasHudCardLayoutAndIcon() {
		for (Activity a : Activity.values()) {
			assertTrue(HudLayouts.KEYS.contains(a.key), a + ": HUD layout per activity");
			String card = a == Activity.MINING ? "stats" : a.key; // mining's own card is the stats card
			assertNotNull(HudManager.byId(card), a + ": HUD card '" + card + "'");
			assertEquals(Pages.Group.of(a), Pages.hudSkill(card), a + ": its HUD card is listed under its skill in Settings");
			if (a != Activity.MINING) assertEquals(a.icon, IconBook.hud(a.key, a.label), a + ": HUD card icon");
		}
	}

	@Test
	void everySkillWorksEverywhereItIsShown() {
		for (Activity a : Activity.values()) {
			assertEquals(a.mainLabel, SkillCompare.mainLabel(a));
			assertEquals(a.discordColor, DiscordText.color(a));
			assertEquals(a.emoji, DiscordText.icon(a));
			assertEquals(a.hypixelColor, SkillColors.hypixel(a));
			SkillColors.classic(a, 0xFF000000); // exhaustive switch: a new skill needs a pre-3.87.0 colour too
		}
	}

	/** The website's skill list (Compare Skills) must name every skill with the same rate label. */
	@Test
	void websiteListsEverySkill() throws Exception {
		Path ts = Path.of("website/backend/src/services/skills.ts");
		assertTrue(Files.exists(ts), "run from the repository root");
		String src = Files.readString(ts, StandardCharsets.UTF_8);
		for (Activity a : Activity.values()) {
			assertTrue(src.contains(a.key + ": '" + a.mainLabel + "'"), a + ": MAIN_LABEL in " + ts);
			assertTrue(src.contains("'" + a.key + "', ") || src.contains("'" + a.key + "', ..."), a + ": activity list in " + ts);
		}
	}
}
