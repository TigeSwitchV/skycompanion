package dev.tige.coaltracker.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Command and key cheat sheet (G25, 3.32.0): the one list of every command and key, with what it does.
 * The chat help ({@code /skycompanion}, {@code /skycompanion help [word]}) prints from it, and
 * {@code CommandDocsTest} fails the build when a command word in {@code Commands} is missing here,
 * so the help cannot go stale again. No Minecraft classes, so tests can read it.
 */
public final class CommandDocs {
	private CommandDocs() {}

	/** One command. {@code usage} is what the player types; {@code <x>} must be filled in, {@code [x]} is optional. */
	public record Cmd(String section, String usage, String help) {
		/** What clicking the line types into chat: the usage up to its first placeholder. */
		public String suggestion() {
			int cut = usage.length();
			for (char ch : new char[]{'<', '['}) {
				int i = usage.indexOf(ch);
				if (i >= 0) cut = Math.min(cut, i);
			}
			int bar = usage.indexOf(" | ");
			if (bar >= 0) cut = Math.min(cut, bar);
			String s = usage.substring(0, cut).trim();
			return cut < usage.length() ? s + " " : s;
		}
	}

	/**
	 * One key. {@code mapping} is the Controls id of a real keybind (its current key is read live and
	 * {@code key} is only the default), or null for a key that only works on one screen.
	 */
	public record Key(String mapping, String key, String where, String help) {}

	public static final String KEYS = "Keys";

	/** Sections in print order. */
	public static final List<String> SECTIONS = List.of("Session", "Mining", "Goals", "Routes", "Economy", "HUD", "Tools", "Setup", KEYS);

	public static final List<Cmd> COMMANDS = List.of(
			// Session
			new Cmd("Session", "/skycompanion", "Open the dashboard (also /skycompanion gui, or the M key)."),
			new Cmd("Session", "/coaltracker", "Old name: every /skycompanion command also works as /coaltracker. Bare, it shows this help."),
			new Cmd("Session", "/miningsuite", "Older name, opens the dashboard."),
			new Cmd("Session", "/skycompanion gui", "Open the dashboard."),
			new Cmd("Session", "/skycompanion start", "Save the current session and start a new one."),
			new Cmd("Session", "/skycompanion stop", "Stop and save the session."),
			new Cmd("Session", "/skycompanion pause", "Pause or unpause the session clock."),
			new Cmd("Session", "/skycompanion resume", "Unpause the session clock."),
			new Cmd("Session", "/skycompanion reset", "Clear the current session (lifetime totals are kept)."),
			new Cmd("Session", "/skycompanion recap [on|off]", "Show your last session's recap; on/off for the automatic one in chat."),
			new Cmd("Session", "/skycompanion now", "What should I do now: jobs waiting for you, then your best skill."),
			new Cmd("Session", "/skycompanion discord", "Discord summary status (the webhook link stays hidden)."),
			new Cmd("Session", "/skycompanion discord set [url]", "Save your Discord webhook; with no link it reads the one you copied."),
			new Cmd("Session", "/skycompanion discord test | clear", "Send a test message, or remove the webhook."),
			new Cmd("Session", "/skycompanion discord on | off", "Post session recaps to Discord, or stop."),
			new Cmd("Session", "/skycompanion discord min <minutes>", "Skip sessions shorter than this (default 5)."),
			new Cmd("Session", "/skycompanion discord weekly on | off | now", "Weekly summary after Monday's reset; now posts last week."),
			new Cmd("Session", "/skycompanion history", "List your recent saved sessions."),
			new Cmd("Session", "/skycompanion view [session|lifetime]", "Switch the HUD between this session and lifetime totals."),
			new Cmd("Session", "/skycompanion lifetime [all|profile]", "Lifetime totals of every profile, or only the current one."),
			new Cmd("Session", "/skycompanion profile", "Which SkyBlock profile is being tracked."),
			new Cmd("Session", "/skycompanion export [csv|json]", "Write your session history to a file."),
			// Mining
			new Cmd("Mining", "/skycompanion sources", "Where this session's gains came from (inventory, sacks, stash)."),
			new Cmd("Mining", "/skycompanion efficiency", "Time breakdown: mining, idle, waiting."),
			new Cmd("Mining", "/skycompanion method [name|auto]", "Show or set this session's mining method label."),
			new Cmd("Mining", "/skycompanion heatmap", "How many blocks and squares the route heatmap holds this session."),
			new Cmd("Mining", "/skycompanion fiesta", "Mining Fiesta bonus for this session."),
			new Cmd("Mining", "/skycompanion fiesta confirm | unconfirm", "Mark Cole's current term as a Fiesta, or undo it."),
			new Cmd("Mining", "/skycompanion fiesta flask on | off", "Mark the Fiesta Flask as running or finished from now."),
			new Cmd("Mining", "/skycompanion fiesta toggle", "Turn the Fiesta profit analyzer on or off."),
			new Cmd("Mining", "/skycompanion cw", "Your Coleweight and CW per hour."),
			new Cmd("Mining", "/skycompanion cw sync", "Read your Coleweight from Coleweight's site."),
			new Cmd("Mining", "/skycompanion cw rates [update]", "Show the Coleweight rates; update downloads them again."),
			new Cmd("Mining", "/skycompanion cw online", "Turn Coleweight downloads on or off."),
			new Cmd("Mining", "/skycompanion mine", "What to mine now: what you have mined, ranked by coins per hour at today's prices."),
			new Cmd("Mining", "/skycompanion upgrade [change]", "What-if: coins per hour after a gear change. Bare for examples."),
			// Goals
			new Cmd("Goals", "/skycompanion goal list", "List your goals (also bare /skycompanion goal)."),
			new Cmd("Goals", "/skycompanion goal add <amount> <material|coins> [lifetime]", "Session or lifetime goal, e.g. goal add 2.5m coal."),
			new Cmd("Goals", "/skycompanion goal add <amount|next|max> <name> collection", "Collection goal, e.g. goal add 1b coal collection."),
			new Cmd("Goals", "/skycompanion goal add <level> <skill> skill", "Skill level goal, e.g. goal add 50 farming skill."),
			new Cmd("Goals", "/skycompanion goal add <xp> <skill> xp", "Skill XP goal."),
			new Cmd("Goals", "/skycompanion goal add <amount> coleweight", "Coleweight goal."),
			new Cmd("Goals", "/skycompanion goal pin <number>", "Pin or unpin a goal on the HUD."),
			new Cmd("Goals", "/skycompanion goal clear", "Remove every goal."),
			new Cmd("Goals", "/skycompanion afford [amount]", "Hours of each skill to afford your wishlist, or a coin amount (e.g. afford 250m)."),
			// Routes
			new Cmd("Routes", "/skycompanion waypoint list", "List saved waypoints."),
			new Cmd("Routes", "/skycompanion waypoint add [name]", "Save the block you look at as a waypoint."),
			new Cmd("Routes", "/skycompanion waypoint remove <name>", "Delete a waypoint."),
			new Cmd("Routes", "/skycompanion route list", "List your routes."),
			new Cmd("Routes", "/skycompanion route new [name]", "Start a new route."),
			new Cmd("Routes", "/skycompanion route add", "Add the block you look at to the route."),
			new Cmd("Routes", "/skycompanion route follow <name>", "Follow a route; earnings count toward its statistics."),
			new Cmd("Routes", "/skycompanion route next | previous", "Step to the next or previous waypoint (also ] and [)."),
			new Cmd("Routes", "/skycompanion route stop", "Stop following the route."),
			new Cmd("Routes", "/skycompanion route import | export", "Import a route from the clipboard (Coleweight format), or copy it there."),
			new Cmd("Routes", "/skycompanion route delete <name>", "Delete a route."),
			// Economy
			new Cmd("Economy", "/skycompanion prices", "Current prices of what you track."),
			new Cmd("Economy", "/skycompanion price <instasell|selloffer|npc> [material]", "Price source for everything, or one material."),
			new Cmd("Economy", "/skycompanion price default <material>", "Let a material follow the general price source again."),
			new Cmd("Economy", "/skycompanion sellas [item]", "List or choose which item a material is valued as (e.g. Silex)."),
			new Cmd("Economy", "/skycompanion sellas any <material>", "Value a material at its best-paying item again."),
			new Cmd("Economy", "/skycompanion tax <percent>", "Bazaar tax used for profit."),
			new Cmd("Economy", "/skycompanion refresh <seconds>", "How often Bazaar prices refresh."),
			new Cmd("Economy", "/skycompanion expense <amount|clear>", "Add coins you spent this session, or clear them."),
			new Cmd("Economy", "/skycompanion alert", "List your price alerts."),
			new Cmd("Economy", "/skycompanion alert [offer] <above|below> <price> <item>", "Alert when any Bazaar price or Auction House lowest BIN crosses a value."),
			new Cmd("Economy", "/skycompanion alert remove <number> | clear", "Remove one price alert, or all."),
			// HUD
			new Cmd("HUD", "/skycompanion edit", "Drag HUD elements with the mouse; pick the activity layout at the top."),
			new Cmd("HUD", "/skycompanion hud layout", "Which HUD layout (mining, fishing, foraging, slayer, dungeons, diana, anywhere) is in use."),
			new Cmd("HUD", "/skycompanion toggle", "Show or hide the HUD."),
			new Cmd("HUD", "/skycompanion hud", "List HUD elements and their state."),
			new Cmd("HUD", "/skycompanion hud <element> show | hide", "Show or hide one HUD element."),
			new Cmd("HUD", "/skycompanion hud <element> scale <percent>", "Resize one HUD element (50 to 300)."),
			new Cmd("HUD", "/skycompanion hud reset", "Reset the HUD layout in use."),
			new Cmd("HUD", "/skycompanion pos <x> <y>", "Move the main tracker to a position."),
			new Cmd("HUD", "/skycompanion buffs", "Your active buffs (cookie, God Potion...)."),
			// Tools
			new Cmd("Tools", "/skycompanion items", "Open the item list (also the O key)."),
			new Cmd("Tools", "/skycompanion kit", "Your kit full screen: your character with a card per armor piece, equipment, tool and pet."),
			new Cmd("Tools", "/skycompanion dailies", "Dailies checklist and time to reset."),
			new Cmd("Tools", "/skycompanion calendar", "Upcoming SkyBlock events."),
			new Cmd("Tools", "/skycompanion mayor", "Mayor and minister perks, and who leads the election."),
			new Cmd("Tools", "/skycompanion spotify", "Spotify widget status."),
			new Cmd("Tools", "/skycompanion spotify clientid <id> | login | logout", "Set up or remove the Spotify connection."),
			new Cmd("Tools", "/skycompanion setup", "The first-run setup again: skills you play, HUD and how items are priced."),
			new Cmd("Tools", "/skycompanion settings [export | import]", "Settings file for your other PC: export writes it, import opens the picker (Backups page)."),
			new Cmd("Tools", "/skycompanion update [on | off | pin <version> | unpin | rollback | token]", "SkyCompanion Loader: show which build runs and the last update check, switch updates, pin or go back a build, or save an optional GitHub token from the clipboard (only raises GitHub's hourly limit)."),
			new Cmd("Tools", "/skycompanion health [export]", "Feature health: which readers work; export writes a report file."),
			new Cmd("Tools", "/skycompanion debug [snapshot]", "Record game text to a local file for troubleshooting."),
			// Setup
			new Cmd("Setup", "/skycompanion area [list]", "Extra areas where tracking runs."),
			new Cmd("Setup", "/skycompanion area here | add <name> | remove <name>", "Add this area or a named one, or remove one."),
			new Cmd("Setup", "/skycompanion hollowsonly", "Mining-areas-only mode on or off."),
			new Cmd("Setup", "/skycompanion miningislands", "Also track on the other mining islands (Dwarven Mines, Glacite, Mineshafts, End, Crimson Isle...) on or off."),
			new Cmd("Setup", "/skycompanion skyblockonly", "SkyBlock-only mode on or off."),
			new Cmd("Setup", "/skycompanion warpreset", "Restart the session on every warp, or not."),
			new Cmd("Setup", "/skycompanion idle <seconds>", "Seconds without mining before the clock pauses."),
			new Cmd("Setup", "/skycompanion help [word]", "This list; a word shows one section or searches."));

	public static final List<Key> KEY_LIST = List.of(
			new Key("key.coaltracker.dashboard", "M", "anywhere", "Open the dashboard."),
			new Key("key.coaltracker.item_list", "O", "anywhere", "Open or hide the item list."),
			new Key("key.coaltracker.waypoint_next", "]", "while following a route", "Next waypoint."),
			new Key("key.coaltracker.waypoint_previous", "[", "while following a route", "Previous waypoint."),
			new Key("key.coaltracker.waypoint_add", "not set", "anywhere", "Save the block you look at as a waypoint."),
			new Key("key.coaltracker.hitboxes", "not set", "anywhere", "Hitbox outlines on or off."),
			new Key("key.coaltracker.fullbright", "not set", "anywhere", "Fullbright on or off."),
			new Key("key.coaltracker.kit", "not set", "anywhere", "Open or close the kit viewer."),
			new Key(null, "Ctrl+F", "dashboard", "Jump to the search box."),
			new Key(null, "Esc", "dashboard search", "Clear the search (press again to close)."),
			new Key(null, "Ctrl+Backspace", "dashboard search", "Clear the whole search."),
			new Key(null, "Alt+Left / Backspace", "dashboard", "Back to the page you were on (also the mouse back button or the arrow by the title)."),
			new Key(null, "Alt+Right", "dashboard", "Forward again (also the mouse forward button)."),
			new Key(null, "Up / Down / Page Up / Page Down / Home / End", "dashboard", "Scroll the page."),
			new Key(null, "Ctrl+Up / Ctrl+Down", "dashboard", "Previous or next page in the sidebar."),
			new Key(null, "1 to 6", "dashboard Settings", "Pick a Settings tab."),
			new Key(null, "P", "item list", "Price alert for the item under the mouse: type a price, Enter saves."),
			new Key(null, "Drag", "HUD editor (/skycompanion edit)", "Move a HUD element."),
			new Key(null, "R", "HUD editor", "Reset the element under the mouse."),
			new Key(null, "Shift+Drag", "HUD editor", "Move without snapping."),
			new Key(null, "Arrows", "HUD editor", "Nudge the last clicked element 1 pixel (Shift: 10)."));

	public static List<Cmd> section(String name) {
		List<Cmd> out = new ArrayList<>();
		for (Cmd c : COMMANDS) if (c.section().equalsIgnoreCase(name)) out.add(c);
		return out;
	}

	/** The section a word names (case-insensitive, "key" works for Keys), or null. */
	public static String sectionNamed(String word) {
		String w = word.trim().toLowerCase(Locale.ROOT);
		if (w.equals("key") || w.equals("keybinds") || w.equals("controls")) return KEYS;
		for (String s : SECTIONS) if (s.toLowerCase(Locale.ROOT).equals(w)) return s;
		return null;
	}

	/** Commands whose usage or help contains every word of the query. */
	public static List<Cmd> search(String query) {
		String[] words = query.trim().toLowerCase(Locale.ROOT).split("\\s+");
		List<Cmd> out = new ArrayList<>();
		for (Cmd c : COMMANDS) {
			String hay = (c.usage() + " " + c.help()).toLowerCase(Locale.ROOT);
			boolean all = true;
			for (String w : words) if (!w.isEmpty() && !hay.contains(w)) all = false;
			if (all) out.add(c);
		}
		return out;
	}

	/** Keys whose key, place or help contains every word of the query. */
	public static List<Key> searchKeys(String query) {
		String[] words = query.trim().toLowerCase(Locale.ROOT).split("\\s+");
		List<Key> out = new ArrayList<>();
		for (Key k : KEY_LIST) {
			String hay = (k.key() + " " + k.where() + " " + k.help()).toLowerCase(Locale.ROOT);
			boolean all = true;
			for (String w : words) if (!w.isEmpty() && !hay.contains(w)) all = false;
			if (all) out.add(k);
		}
		return out;
	}
}
