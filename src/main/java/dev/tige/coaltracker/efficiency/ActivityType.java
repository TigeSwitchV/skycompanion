package dev.tige.coaltracker.efficiency;

/**
 * What the player was doing during a stretch of tracked mining time. Every millisecond the
 * efficiency tracker runs belongs to exactly one of these. The one-letter codes are used in saved
 * timelines and must never change.
 */
public enum ActivityType {
	ACTIVE_MINING('M', "Active mining"),
	TRAVELING('T', "Traveling"),
	INVENTORY_MANAGEMENT('I', "Inventory"),
	WAITING('W', "Waiting"),
	IDLE('D', "Idle"),
	OTHER('O', "Other"),
	UNKNOWN('U', "Unknown");

	public final char code;
	public final String label;

	ActivityType(char code, String label) {
		this.code = code;
		this.label = label;
	}

	public static ActivityType byCode(char c) {
		for (ActivityType t : values()) if (t.code == c) return t;
		return UNKNOWN;
	}
}
