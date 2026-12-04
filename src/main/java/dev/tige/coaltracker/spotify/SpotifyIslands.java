package dev.tige.coaltracker.spotify;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Where the Now playing card may show (3.22.0, Tige's answer of 2026-11-27): everywhere, or only
 * on the islands the player switched on. No game classes, so it is tested directly.
 */
public final class SpotifyIslands {
	private SpotifyIslands() {}

	/** Stands for anywhere off SkyBlock (lobbies, other servers, singleplayer). */
	public static final String OFF_SKYBLOCK = "Outside SkyBlock";

	/** Islands offered as switches, by their tab list "Area:" names. Others can be added from where you stand. */
	public static final List<String> KNOWN = List.of(
			"Private Island", "Garden", "Hub", "The Farming Islands", "The Park", "Gold Mine", "Deep Caverns",
			"Dwarven Mines", "Crystal Hollows", "Mineshaft", "Spider's Den", "The End", "Crimson Isle", "Kuudra",
			"Dungeon Hub", "Catacombs", "Jerry's Workshop", "The Rift", "Backwater Bayou", "Galatea", "Dark Auction",
			OFF_SKYBLOCK);

	/**
	 * True when the card may show here. {@code area} is the tab list area (null when not read).
	 * With {@code onlyPicked} off it shows everywhere.
	 */
	public static boolean allowed(boolean onlyPicked, Collection<String> picked, boolean onSkyblock, String area) {
		if (!onlyPicked) return true;
		if (picked == null || picked.isEmpty()) return false;
		if (!onSkyblock) return contains(picked, OFF_SKYBLOCK);
		if (area == null) return false;
		String a = area.trim().toLowerCase(Locale.ROOT);
		for (String p : picked) {
			if (p == null || p.equals(OFF_SKYBLOCK)) continue;
			String q = p.trim().toLowerCase(Locale.ROOT);
			// Dungeons show as "Catacombs (F7)" and the like, so a picked name may be the start of the area
			if (!q.isEmpty() && (a.equals(q) || a.startsWith(q + " ") || a.startsWith(q + "("))) return true;
		}
		return false;
	}

	static boolean contains(Collection<String> picked, String name) {
		for (String p : picked) if (name.equalsIgnoreCase(p)) return true;
		return false;
	}
}
