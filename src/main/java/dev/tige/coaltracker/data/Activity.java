package dev.tige.coaltracker.data;

/**
 * What the player is doing in a session (activity framework, 2.23.0). Every session belongs to exactly
 * one activity; changing activity ends the session and starts a new one. Session files store
 * {@link #key}; files without an "activity" field are mining (everything before 2.23.0).
 *
 * <p>Since 3.100.0 (CH1) this enum is also the skill table: each entry carries everything that only
 * describes the skill (name, colours, emoji, icon, what its own rate counts), and the lists that used to
 * name every skill by hand (skill drop-down, HUD layout keys, sidebar sections, History / Analytics pages)
 * are built from it. {@code SkillTableTest} fails the build when a skill is missing from any of them,
 * including the website's list. Tracker behaviour (session parts, "active now") stays with each tracker.
 *
 * Never rename a key: session files, the lifetime file's "byActivity" and the website use them.
 */
public enum Activity {
	//      key         label        own rate             Hypixel colour  Discord   emoji   vanilla icon item
	MINING("mining", "Mining", "Coal/hr", 0xFFFFAA00, 0xF5A524, "⛏️", "diamond_pickaxe"),
	FISHING("fishing", "Fishing", "Sea creatures/hr", 0xFF55FFFF, 0x3B9EFF, "🎣", "fishing_rod"),
	FORAGING("foraging", "Foraging", "Logs/hr", 0xFF00AA00, 0x4CC38A, "🪓", "oak_log"),
	SLAYER("slayer", "Slayer", "Bosses/hr", 0xFFFF5555, 0xD64545, "⚔️", "iron_sword"),
	DUNGEONS("dungeons", "Dungeons", "Runs/hr", 0xFFAA0000, 0x8A5CD6, "🏰", "skeleton_skull"),
	DIANA("diana", "Diana", "Burrows/hr", 0xFFFFFF55, 0xE0B040, "🏺", "golden_shovel");

	public final String key;
	public final String label;
	/** What the skill's own rate counts, as shown on Compare Skills ("Coal/hr"). The website's MAIN_LABEL matches. */
	public final String mainLabel;
	/** Hypixel's colour for the matching skill as ARGB (V25): Slayer takes Combat, Dungeons Dungeoneering, Diana the free yellow. */
	public final int hypixelColor;
	/** The Discord summary's embed colour (RGB). */
	public final int discordColor;
	/** Emoji before the skill name in Discord titles. */
	public final String emoji;
	/** Vanilla item id for the skill's HUD card and icons ({@code IconBookTest} checks it exists). */
	public final String icon;

	Activity(String key, String label, String mainLabel, int hypixelColor, int discordColor, String emoji, String icon) {
		this.key = key;
		this.label = label;
		this.mainLabel = mainLabel;
		this.hypixelColor = hypixelColor;
		this.discordColor = discordColor;
		this.emoji = emoji;
		this.icon = icon;
	}

	/** The activity with this key; null or unknown keys are mining, the only activity before 2.23.0. */
	public static Activity of(String key) {
		if (key != null) for (Activity a : values()) if (a.key.equalsIgnoreCase(key)) return a;
		return MINING;
	}

	/** The activity whose enum name or key is this (case ignored), or null; unlike {@link #of} never falls back to mining. */
	public static Activity find(String nameOrKey) {
		if (nameOrKey != null) for (Activity a : values()) if (a.name().equalsIgnoreCase(nameOrKey) || a.key.equalsIgnoreCase(nameOrKey)) return a;
		return null;
	}
}
