package dev.tige.coaltracker.core;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** One background thread for all file writes, so the game thread never touches the disk while playing. */
public final class IoThread {
	private IoThread() {}

	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "coaltracker-io");
		t.setDaemon(true);
		return t;
	});

	/** Runs the task on the IO thread. Tasks run one at a time, in the order submitted. */
	public static void run(Runnable task) {
		EXEC.execute(() -> {
			try {
				task.run();
			} catch (Throwable t) {
				Mod.LOG.warn("Background file task failed", t);
			}
		});
	}

	private static final ExecutorService READ = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "coaltracker-io-read");
		t.setDaemon(true);
		return t;
	});

	/**
	 * Runs a heavy read (saved-session scans and the like) on its own thread (audit A9, 3.62.0), so saves
	 * never queue behind it. It still starts only after every write submitted before it has finished,
	 * so it sees them; writes submitted later do not wait for it.
	 */
	public static void read(Runnable task) {
		run(() -> READ.execute(() -> {
			try {
				task.run();
			} catch (Throwable t) {
				Mod.LOG.warn("Background read failed", t);
			}
		}));
	}

	/** Waits until everything submitted so far has finished (used when the game is closing). */
	public static void flush(long timeoutMs) {
		try {
			EXEC.submit(() -> {}).get(timeoutMs, TimeUnit.MILLISECONDS);
		} catch (Exception e) {
			Mod.LOG.warn("Timed out waiting for file writes to finish", e);
		}
	}
}
