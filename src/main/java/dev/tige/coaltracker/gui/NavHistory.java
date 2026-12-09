package dev.tige.coaltracker.gui;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Back and Forward for the dashboard (NV1, 4.0.0-beta.11): like a web browser. Opening a page puts the one you
 * left on the Back list and clears Forward; Back moves the current place to Forward. Pure, so it is unit tested;
 * the dashboard stores which page, sidebar skill, Settings tab and scroll a place was.
 */
public final class NavHistory<T> {

	/** At most this many places are kept each way; the oldest is dropped. */
	public static final int LIMIT = 30;

	private final Deque<T> back = new ArrayDeque<>(), forward = new ArrayDeque<>();

	/** The player left {@code from} for a new place: it goes on the Back list and Forward is cleared. */
	public void visit(T from) {
		if (from == null) return;
		if (back.isEmpty() || !back.peek().equals(from)) push(back, from);
		forward.clear();
	}

	/** Goes back from {@code current}: the place to show, or null when there is none. */
	public T back(T current) {
		if (back.isEmpty()) return null;
		if (current != null) push(forward, current);
		return back.pop();
	}

	/** Goes forward from {@code current}: the place to show, or null when there is none. */
	public T forward(T current) {
		if (forward.isEmpty()) return null;
		if (current != null) push(back, current);
		return forward.pop();
	}

	public boolean canBack() {
		return !back.isEmpty();
	}

	public boolean canForward() {
		return !forward.isEmpty();
	}

	public void clear() {
		back.clear();
		forward.clear();
	}

	private static <T> void push(Deque<T> d, T t) {
		d.push(t);
		while (d.size() > LIMIT) d.removeLast();
	}
}
