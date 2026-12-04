package dev.tige.coaltracker.data;

/**
 * What the player is doing in a session (activity framework, 2.23.0). Every session belongs to exactly
 * one activity; changing activity ends the session and starts a new one. Session files store
 * {@link #key}; files without an "activity" field are mining (everything before 2.23.0).
 *
 * Never rename a key: session files, the lifetime file's "byActivity" and the website use them.
 */
public enum Activity {
	MINING("mining", "Mining"),
	FISHING("fishing", "Fishing"),
	FORAGING("foraging", "Foraging"),
	SLAYER("slayer", "Slayer"),
	DUNGEONS("dungeons", "Dungeons"),
	DIANA("diana", "Diana");

	public final String key;
	public final String label;

	Activity(String key, String label) {
		this.key = key;
		this.label = label;
	}

	/** The activity with this key; null or unknown keys are mining, the only activity before 2.23.0. */
	public static Activity of(String key) {
		if (key != null) for (Activity a : values()) if (a.key.equalsIgnoreCase(key)) return a;
		return MINING;
	}
}
