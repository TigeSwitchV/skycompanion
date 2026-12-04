package dev.tige.coaltracker.jobs;

/**
 * Thread-safe front of {@link JobBoard} (idea V24, 3.55.0). Background threads report their long jobs
 * here; the dashboard reads {@link #view()} each frame. Nothing here touches the disk or network.
 *
 * <pre>
 * Jobs.start("itemrepo", "Downloading item list");
 * Jobs.progress("itemrepo", bytes, totalBytes);
 * Jobs.finish("itemrepo");   // or Jobs.fail("itemrepo", "Item list download failed")
 * </pre>
 */
public final class Jobs {
	private Jobs() {}

	/** Ids, so the same job always replaces its earlier run. */
	public static final String ITEM_REPO = "itemrepo";
	public static final String BAZAAR = "bazaar";
	public static final String AUCTIONS = "auctions";
	public static final String BACKUP = "backup";
	public static final String SETTINGS = "settings";
	public static final String ACCESSORIES = "accessories";
	public static final String ITEM_INDEX = "itemindex";

	private static final JobBoard BOARD = new JobBoard();

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** A job the player started (shows after 0.3 s). */
	public static void start(String id, String label) {
		synchronized (BOARD) { BOARD.start(id, label, now(), false); }
	}

	/** An automatic job (shows only after 1.5 s, and a quick failure stays hidden). */
	public static void startQuiet(String id, String label) {
		synchronized (BOARD) { BOARD.start(id, label, now(), true); }
	}

	public static void progress(String id, long done, long total) {
		synchronized (BOARD) { BOARD.progress(id, done, total); }
	}

	public static void label(String id, String label) {
		synchronized (BOARD) { BOARD.label(id, label); }
	}

	public static void finish(String id) {
		synchronized (BOARD) { BOARD.finish(id, now()); }
	}

	public static void fail(String id, String label) {
		synchronized (BOARD) { BOARD.fail(id, label, now()); }
	}

	public static JobBoard.View view() {
		synchronized (BOARD) { return BOARD.view(now()); }
	}

	/** Same clock as {@link #view()}, for the sliding bar. */
	public static long clock() {
		return now();
	}
}
