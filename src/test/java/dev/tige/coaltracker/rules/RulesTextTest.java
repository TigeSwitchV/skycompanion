package dev.tige.coaltracker.rules;

import dev.tige.coaltracker.core.NetRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The "What SkyCompanion never does" page (RL3) stays in step with what the mod really allows. */
class RulesTextTest {

	@Test
	void everyAllowedHostIsListedOnline() {
		List<RulesText.Line> online = RulesText.online();
		for (NetRules.Host h : NetRules.ALLOWED) {
			assertTrue(online.stream().anyMatch(l -> l.head().contains(h.host()) && l.text().equals(h.why())),
					h.host() + " is on NetRules.ALLOWED but not on the rules page");
		}
		assertTrue(online.contains(RulesText.LOADER), "the loader's GitHub check is listed");
	}

	@Test
	void hostsWithTheSameReasonShareALine() {
		long spotifyCovers = RulesText.online().stream().filter(l -> l.text().equals("Spotify album covers")).count();
		assertEquals(1, spotifyCovers);
	}

	@Test
	void everyApprovedExceptionIsNamed() {
		// RuleGuardTest's named exceptions (ping, storage click, route waypoints, menu cursor), fullbright (FB2), hitboxes (HB3) and the two Mixins.
		List<String> heads = RulesText.EXCEPTIONS.stream().map(RulesText.Line::head).toList();
		assertEquals(List.of("Server card ping", "Storage preview", "Route waypoints", "Menu cursor", "Fullbright", "Hitbox outlines", "Will-o'-wisp range", "Two small game hooks"), heads);
	}

	@Test
	void linesArePlainAndFilled() {
		for (List<RulesText.Line> list : List.of(RulesText.NEVER, RulesText.EXCEPTIONS, RulesText.online())) {
			for (RulesText.Line l : list) {
				assertFalse(l.head().isBlank());
				assertFalse(l.text().isBlank());
				assertFalse(l.text().contains("§"), "no colour codes in the words: " + l.text());
			}
		}
	}
}
