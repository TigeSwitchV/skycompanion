package dev.tige.coaltracker.heatmap;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the zone ("Magma Fields") and the lobby name ("m20BC") from the sidebar scoreboard lines.
 * Pure text, no game classes, so it is unit tested against lines from Tige's captures.
 */
public final class SidebarInfo {
	private SidebarInfo() {}

	/** "11/14/26 m20BC": the date line ends with the server name. */
	private static final Pattern LOBBY = Pattern.compile("^\\s*\\d{1,2}/\\d{1,2}/\\d{2,4}\\s+([A-Za-z0-9]+)\\s*$");

	/** The lobby (server) name, or null when no date line is shown. */
	public static String lobby(List<String> lines) {
		for (String line : lines) {
			if (line == null) continue;
			Matcher m = LOBBY.matcher(line);
			if (m.matches()) return m.group(1);
		}
		return null;
	}

	/**
	 * The zone name from the location line. Hypixel starts that line with a location symbol: "⏣" in
	 * older text, a private-use font glyph since then (seen in the 2026-11-14 captures). Null if none.
	 */
	public static String zone(List<String> lines) {
		for (String line : lines) {
			if (line == null) continue;
			int i = 0, n = line.length();
			while (i < n && line.charAt(i) == ' ') i++;
			if (i >= n) continue;
			char c = line.charAt(i);
			boolean marker = c == '⏣' || c == 'ф' || (c >= '' && c <= '');
			if (!marker) continue;
			String name = line.substring(i + 1).replaceAll("[^\\p{L}\\p{N}' -]", "").trim();
			if (!name.isEmpty()) return name;
		}
		return null;
	}
}
