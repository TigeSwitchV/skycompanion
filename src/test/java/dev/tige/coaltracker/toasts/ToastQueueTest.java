package dev.tige.coaltracker.toasts;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ToastQueueTest {
	@Test
	void slidesInStaysAndLeaves() {
		ToastQueue q = new ToastQueue();
		q.add(ToastKind.ABILITY, "ready", 1000, 5000, 3);
		ToastQueue.Toast t = q.visible(1000).get(0);
		assertEquals(0, t.shown(1000), 1e-9);
		assertEquals(1, t.shown(1000 + ToastQueue.SLIDE_MS), 1e-9);
		assertEquals(0.5, t.timeLeft(3500), 1e-9);
		assertTrue(t.leaving(6000));
		assertEquals(1, q.visible(6000 + ToastQueue.SLIDE_MS - 1).size());
		assertTrue(q.visible(6000 + ToastQueue.SLIDE_MS).isEmpty());
	}

	@Test
	void newestFirstAndOldestLeavesOverMax() {
		ToastQueue q = new ToastQueue();
		q.add(ToastKind.ABILITY, "a", 0, 5000, 3);
		q.add(ToastKind.FUEL, "b", 10, 5000, 3);
		q.add(ToastKind.GOAL, "c", 20, 5000, 3);
		q.add(ToastKind.GEAR, "d", 30, 5000, 3);
		var v = q.visible(30);
		assertEquals("d", v.get(0).text);
		assertTrue(v.get(3).leaving(30), "oldest is pushed out");
		assertFalse(v.get(2).leaving(30));
	}

	@Test
	void sameTextCountsInsteadOfStacking() {
		ToastQueue q = new ToastQueue();
		q.add(ToastKind.PRICE, "Silex up", 0, 5000, 3);
		q.add(ToastKind.PRICE, "Silex up", 2000, 5000, 3);
		var v = q.visible(2000);
		assertEquals(1, v.size());
		assertEquals(2, v.get(0).count);
		assertFalse(v.get(0).leaving(6500), "timer restarted");
	}

	@Test
	void holdKeepsTimerStill() {
		ToastQueue q = new ToastQueue();
		q.add(ToastKind.BUFF, "cookie", 0, 5000, 3);
		q.hold(3000, 1000);
		ToastQueue.Toast t = q.visible(1000).get(0);
		assertFalse(t.leaving(7000));
		assertTrue(t.leaving(8000));
	}

	@Test
	void utilityNoticeKinds() {
		assertEquals(ToastKind.FUEL, ToastKind.ofUtilityNotice("Drill fuel is low: 100 of 3,000 left."));
		assertEquals(ToastKind.FORGE, ToastKind.ofUtilityNotice("Forge: Refined Mithril is ready to collect."));
		assertEquals(ToastKind.ABILITY, ToastKind.ofUtilityNotice("Mining Speed Boost is ready."));
	}
}
