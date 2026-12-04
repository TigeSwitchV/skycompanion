package dev.tige.coaltracker.analytics;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.goals.Goals;

import java.util.List;

/** Builds recap lines from the game's live state (saved sessions, goals, collection readings). */
public final class RecapLive {
	private RecapLive() {}

	public static final int MAX_GOALS = 2;

	public static List<String> lines(String heading, SessionSummary s) {
		Goals.Context c = Goals.live();
		List<String> out = Recap.lines(heading, s, Mod.HISTORY.sessions(), Goals.recapLines(Mod.cfg.goals, s, c, MAX_GOALS));
		if (s.activity() == dev.tige.coaltracker.data.Activity.FISHING) {
			String luck = dev.tige.coaltracker.fishing.FishingLuck.recapLine();
			if (luck != null) {
				out = new java.util.ArrayList<>(out);
				out.add(luck);
			}
		}
		// Rare drop log (3.54.0): one line with every drop of the session and its value; replaces the plain list.
		if (s.endedAt() > s.startedAt()) {
			String drops = dev.tige.coaltracker.drops.DropLog.recapLine(dev.tige.coaltracker.drops.RareDrops.between(s.startedAt(), s.endedAt() + 5_000));
			if (drops != null) {
				out = new java.util.ArrayList<>(out);
				out.removeIf(l -> l.startsWith("§fRare drops"));
				out.add(drops);
			}
		}
		return out;
	}

	/** The newest finished session in the loaded history, or null. */
	public static SessionSummary lastFinished() {
		return Recap.lastFinished(Mod.HISTORY.sessions(), Mod.sessions == null ? null : Mod.sessions.id());
	}
}
