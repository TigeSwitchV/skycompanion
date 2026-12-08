package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.OddSessionFile;
import dev.tige.coaltracker.analytics.OddSessions;
import dev.tige.coaltracker.analytics.SessionSummary;

import java.util.List;

/** Odd session flag (idea DS3) on every skill's History: a mark in the list and a block on the session's details. */
final class OddRows {
	private OddRows() {}

	/** " §e!" after the start time of a session left out of averages. */
	static String mark(SessionSummary s) {
		return OddSessions.left(s.id()) ? " §e!" : "";
	}

	/** Under a session list: how many of its sessions are left out, if any. */
	static void listNote(List<Row> rows, List<SessionSummary> shown) {
		int n = 0;
		for (SessionSummary s : shown) if (OddSessions.left(s.id())) n++;
		if (n == 0) return;
		rows.add(new Row.Note("§e!§r " + n + (n == 1 ? " odd session is" : " odd sessions are") + " left out of averages, records and time to goal."
				+ " Click one to see why.", Theme.WARN));
	}

	/** Under a session's title: why it looks odd and the button to count it again (or leave it out again). */
	static void detail(List<Row> rows, SessionSummary s) {
		String why = OddSessions.reason(s.id());
		if (why == null) return;
		if (!switchOn()) {
			rows.add(new Row.Note("Odd session: " + why + " It counts anyway because the odd session switch is off.", Theme.MUTED));
			return;
		}
		if (OddSessions.left(s.id())) {
			rows.add(new Row.Note("§e! Odd session.§r " + why + " It is left out of averages, records, time to goal, the Coach,"
					+ " What to Mine and Compare Skills. Its coins still count in your totals, and nothing is deleted.", Theme.WARN));
			rows.add(new Row.Buttons(List.of(new Row.Button("It's fine, count it", () -> OddSessionFile.setFine(s.id(), true)))));
		} else {
			rows.add(new Row.Note("You marked this odd session as fine, so it counts. " + why, Theme.MUTED));
			rows.add(new Row.Buttons(List.of(new Row.Button("Leave it out again", () -> OddSessionFile.setFine(s.id(), false)))));
		}
	}

	private static boolean switchOn() {
		return OddSessions.on.getAsBoolean();
	}
}
