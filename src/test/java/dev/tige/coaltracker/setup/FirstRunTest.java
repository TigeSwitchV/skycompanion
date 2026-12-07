package dev.tige.coaltracker.setup;

import dev.tige.coaltracker.gui.Pages.Group;
import dev.tige.coaltracker.toasts.ToastKind;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FirstRunTest {
	@Test
	void nothingHiddenByDefault() {
		Set<String> none = new LinkedHashSet<>();
		for (Group g : Group.values()) assertFalse(FirstRun.hidden(none, g), g.name());
		assertFalse(FirstRun.hidden(null, Group.MINING));
		assertEquals(FirstRun.skills().size(), FirstRun.shownCount(none));
	}

	@Test
	void hidingASkillHidesOnlyThatSkill() {
		Set<String> h = new LinkedHashSet<>();
		assertTrue(FirstRun.flip(h, Group.FISHING));
		assertTrue(FirstRun.hidden(h, Group.FISHING));
		assertFalse(FirstRun.hidden(h, Group.MINING));
		assertFalse(FirstRun.hidden(h, Group.LIVE));
		assertFalse(FirstRun.hidden(h, Group.SYSTEM));
		assertTrue(FirstRun.flip(h, Group.FISHING));
		assertFalse(FirstRun.hidden(h, Group.FISHING));
	}

	@Test
	void forgeFollowsMining() {
		Set<String> h = new LinkedHashSet<>(Set.of("MINING"));
		assertTrue(FirstRun.hidden(h, Group.FORGE));
		assertFalse(FirstRun.hidden(Set.of("FISHING"), Group.FORGE));
	}

	@Test
	void lastSkillCannotBeHidden() {
		Set<String> h = new LinkedHashSet<>();
		Group last = null;
		for (Group g : FirstRun.skills()) {
			if (FirstRun.shownCount(h) == 1) { last = g; break; }
			assertTrue(FirstRun.flip(h, g));
		}
		Group keep = null;
		for (Group g : FirstRun.skills()) if (!FirstRun.hidden(h, g)) keep = g;
		assertNotNull(keep);
		assertFalse(FirstRun.flip(h, keep));
		assertEquals(1, FirstRun.shownCount(h));
		assertFalse(FirstRun.flip(h, Group.LIVE), "only skills can be hidden");
	}

	@Test
	void noticesFollowTheirSkill() {
		Set<String> noMining = Set.of("MINING");
		assertFalse(FirstRun.noticeShown(noMining, ToastKind.ABILITY));
		assertFalse(FirstRun.noticeShown(noMining, ToastKind.FUEL));
		assertFalse(FirstRun.noticeShown(noMining, ToastKind.FORGE));
		assertTrue(FirstRun.noticeShown(noMining, ToastKind.FISHING));
		assertTrue(FirstRun.noticeShown(noMining, ToastKind.BUFF));
		assertFalse(FirstRun.noticeShown(Set.of("FISHING"), ToastKind.FISHING));
		for (ToastKind k : ToastKind.values()) assertTrue(FirstRun.noticeShown(Set.of(), k));
	}

	@Test
	void steps() {
		assertEquals(1, FirstRun.next(0));
		assertEquals(2, FirstRun.next(1));
		assertEquals(-1, FirstRun.next(2));
		assertArrayEquals(new int[]{0, 1, 2}, FirstRun.stepStates(1));
	}
}
