package dev.tige.coaltracker.data;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * SkyBlock's islands in one place (idea U1, 4.0.0-beta.42): the name the tab list "Area:" line shows, Hypixel's id for
 * the island, whether mining is tracked there, and the names it had before. A renamed island is changed here only.
 * No game classes, so it is unit tested.
 */
public final class Islands {
	private Islands() {}

	/**
	 * @param name           tab list "Area:" name
	 * @param id             Hypixel's id (item repo, e.g. "mining_1")
	 * @param mining         mining is tracked here when {@code Config.miningIslands} is on; the Crystal Hollows have their own setting
	 * @param oresLeaveBlock a mined ore turns into another block (stone) until it grows back, instead of disappearing
	 * @param oldNames       names from before a rename: saved picks and old sessions may still use them
	 */
	public record Island(String name, String id, boolean mining, boolean oresLeaveBlock, List<String> oldNames) {}

	private static Island of(String name, String id) {
		return new Island(name, id, false, false, List.of());
	}

	private static Island mining(String name, String id) {
		return new Island(name, id, true, false, List.of());
	}

	/**
	 * Every island, in the order lists show them. SkyBlock 0.28 (2026-12-08) turned the Gold Mine into the Golemforge and
	 * rebuilt the Deep Caverns. The wiki says ores on both turn into stone when mined; not yet seen in a capture.
	 */
	public static final List<Island> ALL = List.of(
			of("Private Island", "private_island"), of("Garden", "garden"), of("Hub", "hub"), of("The Farming Islands", "farming_1"),
			of("The Park", "foraging_1"),
			new Island("Golemforge", "mining_1", true, true, List.of("Gold Mine")),
			new Island("Deep Caverns", "mining_2", true, true, List.of()),
			// The Glacite Tunnels are part of the Dwarven Mines.
			mining("Dwarven Mines", "mining_3"), of("Crystal Hollows", "crystal_hollows"), mining("Mineshaft", "mineshaft"),
			of("Spider's Den", "combat_1"), mining("The End", "combat_3"), mining("Crimson Isle", "crimson_isle"), of("Kuudra", "kuudra"),
			of("Dungeon Hub", "dungeon_hub"), of("Catacombs", "dungeon"), of("Jerry's Workshop", "winter"), of("The Rift", "rift"),
			of("Backwater Bayou", "fishing_1"), of("Galatea", "foraging_2"), of("Dark Auction", "dark_auction"));

	/** Names of the islands where mining is tracked besides the Crystal Hollows. */
	public static final List<String> MINING = ALL.stream().filter(Island::mining).map(Island::name).toList();

	/** Every name as written and as {@link #norm} writes it, so a lookup with the tab list's own name builds no strings. */
	private static final Map<String, Island> BY_NAME = new HashMap<>();

	static {
		for (Island i : ALL) {
			for (String n : Stream.concat(Stream.of(i.name()), i.oldNames().stream()).toList()) {
				BY_NAME.put(n, i);
				BY_NAME.put(norm(n), i);
			}
		}
	}

	/** Lower case, without a leading "The". */
	private static String norm(String area) {
		String a = area.trim().toLowerCase(Locale.ROOT);
		return a.startsWith("the ") ? a.substring(4) : a;
	}

	/** The island with this name (now or before a rename; any case, with or without "The"), or null. */
	public static Island find(String area) {
		if (area == null) return null;
		Island i = BY_NAME.get(area);
		return i != null ? i : BY_NAME.get(norm(area));
	}

	/** True if both names mean the same island ("Gold Mine" and "Golemforge" do). Also works for names not in the table. */
	public static boolean same(String a, String b) {
		if (a == null || b == null) return false;
		if (a.trim().equalsIgnoreCase(b.trim())) return true;
		Island i = find(a);
		return i != null && i == find(b);
	}

	/** True if mining is tracked on this island. */
	public static boolean isMining(String area) {
		Island i = find(area);
		return i != null && i.mining();
	}

	/** True if a mined ore turns into another block here instead of disappearing. */
	public static boolean oresLeaveBlock(String area) {
		Island i = find(area);
		return i != null && i.oresLeaveBlock();
	}

	/** The island's name for Hypixel's id, or null when the id is not known. */
	public static String nameOfId(String id) {
		for (Island i : ALL) if (i.id().equals(id)) return i.name();
		return null;
	}
}
