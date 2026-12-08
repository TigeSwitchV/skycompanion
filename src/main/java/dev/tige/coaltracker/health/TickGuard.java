package dev.tige.coaltracker.health;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.debug.DebugCapture;

import java.util.ArrayList;
import java.util.List;

/**
 * Guards the steps of the client tick (3.117.0, idea RT4): an exception in a client tick would crash
 * the game, so every step of {@code ClientTick} runs through here. {@link #run} is for side features
 * (paused after {@link StepBook#LIMIT} errors in a minute, with one notice); {@link #core} is for the
 * tracking itself, which keeps running and is only counted. Each step logs its first error once.
 * The Hypixel text readers keep their own {@link Health#guard} (they never pause).
 */
public final class TickGuard {
	private TickGuard() {}

	public static final StepBook BOOK = new StepBook();
	private static final java.util.Set<String> logged = java.util.concurrent.ConcurrentHashMap.newKeySet();
	private static final List<String> notices = new ArrayList<>();

	/** A side feature: skipped while paused. */
	public static void run(String id, String label, Runnable step) {
		if (BOOK.paused(id)) return;
		long t0 = Costs.begin();
		try {
			step.run();
		} catch (Throwable t) {
			failed(id, label, false, t);
		} finally {
			Costs.end(t0, id, label, CostBook.Kind.TICK);
		}
	}

	/** Tracking that must keep going: never paused. */
	public static void core(String id, String label, Runnable step) {
		long t0 = Costs.begin();
		try {
			step.run();
		} catch (Throwable t) {
			failed(id, label, true, t);
		} finally {
			Costs.end(t0, id, label, CostBook.Kind.TICK);
		}
	}

	private static void failed(String id, String label, boolean core, Throwable t) {
		if (t instanceof VirtualMachineError vm && !(t instanceof StackOverflowError)) throw vm;
		String text = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
		StepBook.Outcome o = BOOK.failed(id, label, core, text, System.currentTimeMillis());
		if (logged.add(id)) Mod.LOG.warn("Tick step " + id + " (" + label + ") failed; the game keeps running", t);
		DebugCapture.log("health", "tick step " + id + " failed: " + text);
		switch (o) {
			case PAUSED -> {
				Mod.LOG.warn("Paused {} until restart after {} errors in a minute", id, StepBook.LIMIT);
				notice("§c" + label + " §fpaused after repeated errors. The rest of SkyCompanion keeps running. See Feature Health.");
			}
			case CORE_REPEATING -> notice("§c" + label + " §fkeeps hitting an error. It keeps running; see Feature Health.");
			case COUNTED -> {}
		}
	}

	private static synchronized void notice(String text) {
		notices.add(text);
	}

	/** Notices to show (once each), drained on the tick. */
	public static synchronized List<String> drainNotices() {
		if (notices.isEmpty()) return List.of();
		List<String> out = new ArrayList<>(notices);
		notices.clear();
		return out;
	}

	/** Report lines for /skycompanion health export. */
	public static String report() {
		List<StepBook.Step> steps = BOOK.steps();
		if (steps.isEmpty()) return "";
		StringBuilder sb = new StringBuilder("== TICK STEPS WITH ERRORS (this run) ==\n");
		for (StepBook.Step s : steps)
			sb.append(s.id).append(" | ").append(s.label).append(s.core ? " (core, never paused)" : s.paused ? " | PAUSED" : "")
					.append(" | ").append(s.errors).append(s.errors == 1 ? " error, last " : " errors, last ").append(Health.when(s.lastErrorAt))
					.append(": ").append(s.lastError).append('\n');
		return sb.append('\n').toString();
	}
}
