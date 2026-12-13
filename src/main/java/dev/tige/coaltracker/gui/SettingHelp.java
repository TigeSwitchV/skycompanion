package dev.tige.coaltracker.gui;

import java.util.List;

/**
 * Setting descriptions behind Shift (SH1, 4.0.0-beta.16, Tige 2026-12-13). The notes that follow a switch,
 * drop-down, slider or colour picker are its description. Plain explanations (grey: {@link Theme#MUTED} or
 * {@link Theme#DIM}) are hidden from the card and shown as a tooltip while the player holds Shift over it;
 * warnings and live status in any other colour stay visible under the name, so nothing that needs attention
 * is hidden. Pure, so it is unit tested.
 */
public final class SettingHelp {
	private SettingHelp() {}

	/** What a control card shows under its name, and what waits behind Shift. Either may be empty. */
	public record Split(String shown, String hidden) {
		public boolean hasMore() { return !hidden.isEmpty(); }
	}

	/** True for a note that is only an explanation: it goes into the Shift tooltip. */
	public static boolean explains(Row.Note n) {
		return n.color() == Theme.MUTED || n.color() == Theme.DIM;
	}

	/** Sorts a control's notes into the visible part and the Shift part, keeping their order within each. */
	public static Split split(List<Row.Note> notes, boolean showAll) {
		StringBuilder shown = new StringBuilder(), hidden = new StringBuilder();
		for (Row.Note n : notes) {
			StringBuilder to = showAll || !explains(n) ? shown : hidden;
			if (!to.isEmpty()) to.append(' ');
			to.append(n.text());
		}
		return new Split(shown.toString(), hidden.toString());
	}

	/** The one line at the top of Settings that tells the player about it. */
	public static final String HINT = "Hold Shift over a setting for more.";
}
