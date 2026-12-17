package dev.tige.coaltracker.toasts;

import java.util.ArrayList;
import java.util.List;

/**
 * The toasts on screen and their timing (V2, 3.44.0). Pure logic with no game classes, so it
 * is unit tested. Times are in milliseconds from any clock; the renderer passes the wall clock.
 *
 * <p>Newest first. A toast slides in for {@link #SLIDE_MS}, stays for the set time, then slides
 * out. When a new toast would make more than {@code max}, the oldest starts leaving at once. The
 * same text again while it is still showing restarts its timer and counts "x2" instead of stacking.
 */
public final class ToastQueue {
	public static final long SLIDE_MS = 250;

	public static final class Toast {
		public final ToastKind kind;
		public final String text;
		long born;
		long leaveAt;
		boolean forced;
		public int count = 1;
		/** The drawn lines and "x2" text, wrapped once by the renderer for {@link #linesCount} (PF6). */
		public java.util.List<String> lines;
		public String countText = "";
		public int linesCount;

		Toast(ToastKind kind, String text, long born, long leaveAt) {
			this.kind = kind;
			this.text = text;
			this.born = born;
			this.leaveAt = leaveAt;
		}

		/** 0..1, how far in the toast is: rises while sliding in, falls while leaving. */
		public double shown(long now) {
			double in = Math.min(1, Math.max(0, (now - born) / (double) SLIDE_MS));
			double out = 1 - Math.min(1, Math.max(0, (now - leaveAt) / (double) SLIDE_MS));
			return Math.min(in, out);
		}

		/** 1..0, the timer bar: full when it arrives, empty when it starts leaving. */
		public double timeLeft(long now) {
			long span = Math.max(1, leaveAt - born);
			return Math.min(1, Math.max(0, (leaveAt - now) / (double) span));
		}

		public boolean leaving(long now) {
			return now >= leaveAt;
		}
	}

	private final List<Toast> toasts = new ArrayList<>();

	public synchronized void add(ToastKind kind, String text, long now, long durationMs, int max) {
		for (Toast t : toasts) {
			if (t.kind == kind && t.text.equals(text) && !t.leaving(now)) {
				t.count++;
				t.leaveAt = now + durationMs;
				t.born = Math.min(t.born, now - SLIDE_MS); // already in: no second slide
				return;
			}
		}
		toasts.add(0, new Toast(kind, text, now, now + durationMs));
		int staying = 0;
		for (Toast t : toasts) {
			if (t.leaving(now)) continue;
			if (++staying > Math.max(1, max)) {
				t.leaveAt = now;
				t.forced = true;
			}
		}
	}

	/** The toasts to draw now, newest first; ones fully gone are dropped. */
	public synchronized List<Toast> visible(long now) {
		toasts.removeIf(t -> now >= t.leaveAt + SLIDE_MS);
		return new ArrayList<>(toasts);
	}

	/** Holds every timer still for {@code ms} (while a menu covers the HUD), so nothing runs out unseen. */
	public synchronized void hold(long ms, long now) {
		for (Toast t : toasts) {
			if (t.leaving(now)) continue;
			t.born += ms;
			t.leaveAt += ms;
		}
	}

	public synchronized boolean isEmpty() {
		return toasts.isEmpty();
	}

	public synchronized void clear() {
		toasts.clear();
	}
}
