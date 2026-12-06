package dev.tige.coaltracker.loadout;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's Loadouts (SkyBlock 0.26, /loadout) text (idea G35, 3.84.0). Pure logic, unit tested.
 *
 * <p><b>Unconfirmed:</b> no capture of the /loadout menu or of the chat line after a swap exists yet,
 * so the patterns below are deliberately narrow guesses. A line or menu that does not match is
 * ignored (the gear match is used instead); nothing is ever guessed from a near miss. Replace them
 * with the real text once Tige's capture is in (decision LO2).
 */
public final class LoadoutText {
	private LoadoutText() {}

	private static final Pattern MENU_TITLE = Pattern.compile("^(?:Your )?Loadouts?(?:\\b.*)?$", Pattern.CASE_INSENSITIVE);
	/** A lore line that marks the loadout in use. */
	private static final Pattern SELECTED = Pattern.compile(
			"^(?:This loadout is )?(?:Currently )?(?:selected|equipped|active|in use)(?: loadout)?[.!]?$", Pattern.CASE_INSENSITIVE);
	/** The chat line after a swap, e.g. "Equipped loadout Mining!" or "You switched to the Mining loadout!". */
	private static final Pattern CHAT = Pattern.compile(
			"^(?:You )?(?:equipped|loaded|switched to|applied|selected)(?: the)? (?:loadout:? )?(.+?)(?: loadout)?[.!]?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern NAME_PREFIX = Pattern.compile("^Loadout:?\\s+", Pattern.CASE_INSENSITIVE);

	/** One item of an open menu: its name and lore, colour codes removed. */
	public record MenuItem(String name, List<String> lore) {}

	public static boolean isLoadoutMenu(String title) {
		return title != null && MENU_TITLE.matcher(title.strip()).matches();
	}

	/** The loadout marked as in use in the open /loadout menu, or null unless exactly one is marked. */
	public static String selected(List<MenuItem> items) {
		String found = null;
		for (MenuItem it : items) {
			if (it == null || it.lore() == null) continue;
			boolean marked = false;
			for (String l : it.lore()) if (l != null && SELECTED.matcher(l.strip()).matches()) marked = true;
			if (!marked) continue;
			String n = clean(it.name());
			if (n == null) continue;
			if (found != null && !found.equals(n)) return null; // two marked: do not guess
			found = n;
		}
		return found;
	}

	/** The loadout named by a swap chat line, or null. The line must mention a loadout. */
	public static String fromChat(String line) {
		if (line == null) return null;
		String s = line.strip();
		if (!s.toLowerCase(Locale.ROOT).contains("loadout")) return null;
		Matcher m = CHAT.matcher(s);
		return m.matches() ? clean(m.group(1)) : null;
	}

	static String clean(String name) {
		if (name == null) return null;
		String n = NAME_PREFIX.matcher(name.strip()).replaceFirst("").strip();
		if (n.length() >= 2 && n.startsWith("\"") && n.endsWith("\"")) n = n.substring(1, n.length() - 1).strip();
		return n.isEmpty() || n.length() > 40 ? null : n;
	}
}
