package dev.tige.coaltracker.rules;

import dev.tige.coaltracker.core.NetRules;

import java.util.ArrayList;
import java.util.List;

/**
 * The words of the "What SkyCompanion never does" page (idea RL3, decisions RP1 to RP4): CLAUDE.md's
 * "Never build" and "Rules that must not be broken" in plain words for friends who install the mod.
 * The exceptions Tige approved are named, and the online list is built from {@link NetRules#ALLOWED}, the
 * same list {@code core.Net} refuses everything else with, so the page cannot drift from what the mod does.
 * Pure: no game classes, so {@code RulesTextTest} checks it.
 */
public final class RulesText {
	private RulesText() {}

	/** One rule: a short heading and a plain sentence or two. */
	public record Line(String head, String text) {}

	public static final String TITLE = "What SkyCompanion never does";

	public static final String INTRO = "SkyCompanion only watches the game and shows you numbers. "
			+ "This page says what it will never do, the few exceptions, and what it talks to online.";

	public static final List<Line> NEVER = List.of(
			new Line("Play for you", "No macros, auto-clicking, auto-mining or auto-fishing. It never presses keys or moves the mouse for you."),
			new Line("Send things to Hypixel", "No packets, chat messages or commands that you did not cause yourself. There are no buttons that run commands."),
			new Line("Click in menus or swap gear", "Menus you open are only read. Wrong Gear only warns: it never swaps gear or opens your wardrobe. Loadouts and minions are only read."),
			new Line("Show what you could not see", "Nothing through walls, no invisible mobs, no highlighted treasure chests and no lockpick help."),
			new Line("Help in a dungeon run", "No map, puzzle solvers, waypoints or live score. The run log reads only finished results and the chests you open."),
			new Line("Find Diana burrows", "No burrow guessing, burrow waypoints or Inquisitor alerts."),
			new Line("Use Hypixel's player API", "It never asks for an API key and never polls your profile or collections. Collections come from the menu you open."),
			new Line("Change the game or the server", "Menus are only restyled; the game's and other mods' buttons keep working as they were."),
			new Line("Share your data", "No telemetry. Your saves stay on your PC. Spotify tokens and your Discord webhook are never logged, exported or uploaded."));

	public static final String READS = "It reads only what you can already see: chat, the tab list, the scoreboard, "
			+ "and menus you open yourself (sacks, storage, accessories, minions, Heart of the Mountain, the Forge, pets and so on).";

	/** The exceptions Tige approved, each kept as narrow as it is described here (RuleGuardTest names them in code). */
	public static final List<Line> EXCEPTIONS = List.of(
			new Line("Server card ping", "While the Server card shows on SkyBlock, one ping every 5 seconds: the same packet the game's own F3 ping graph sends."),
			new Line("Storage preview", "When you click a page in the storage preview, your click is passed on as one click on that page's icon in the menu you opened."),
			new Line("Route waypoints", "Waypoints you placed yourself can be shown through walls if you turn that on. Never mobs, chests or players."),
			new Line("Menu cursor", "Optional: when one menu follows another within 2 seconds, the cursor goes back to where you left it instead of the middle. Never to a button or slot the mod picks, never a click, and not in dungeon runs. Hypixel's rules do not mention it."),
			new Line("Fullbright", "Optional: dark places are drawn bright on your screen. Hypixel's rules name brightness and gamma mods as allowed. It shows nothing through walls."),
			new Line("Hitbox outlines", "Optional outlines like F3+B on things you can already see (mobs, players, dropped items, or only slayer bosses, sea creatures and Diana mobs). Never through walls, never invisible mobs, no alerts or sounds."),
			new Line("Will-o'-wisp range", "Optional sphere of the 30-block range around the Will-o'-wisp you placed, with one notice when you step outside it. A range indicator, which Hypixel's HUD rules mention; never through walls, only your own wisp."),
			new Line("Two small game hooks", "One reads the server's world time (for TPS) and one draws the SkyCompanion loading screen. Neither changes what the game sends."));

	public static final String GUARD = "Every build runs a test that fails if the code sends packets, clicks in menus, draws through walls, "
			+ "adds another game hook or contacts a web address not on the list below. A new exception needs the owner's OK first.";

	/** The SkyCompanion Loader's own check (a separate jar, not on NetRules). */
	public static final Line LOADER = new Line("api.github.com, github.com", "SkyCompanion Loader: checks for and downloads new SkyCompanion versions when the game starts");

	/** Everything the mod may contact online, in plain words: hosts with the same reason share a line. */
	public static List<Line> online() {
		List<Line> out = new ArrayList<>();
		for (NetRules.Host h : NetRules.ALLOWED) {
			String host = h.subdomains() ? h.host() + " (and its subdomains)" : h.host();
			Line prev = out.isEmpty() ? null : out.get(out.size() - 1);
			if (prev != null && prev.text().equals(h.why())) out.set(out.size() - 1, new Line(prev.head() + ", " + host, h.why()));
			else out.add(new Line(host, h.why()));
		}
		out.add(LOADER);
		return out;
	}

	public static final String ONLINE_NOTE = "Anything else is refused. Feature Health shows every host contacted this run.";

	public static final String OWN_RISK = "Hypixel says every mod is used at your own risk. This page says what SkyCompanion does, not what Hypixel promises.";
}
