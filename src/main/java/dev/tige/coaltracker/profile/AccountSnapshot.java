package dev.tige.coaltracker.profile;

/**
 * What the Account page knows about one SkyBlock profile (3.0.0). Saved in the config so it shows
 * after a restart; -1 means not seen yet. Times are when the value was last read.
 */
public final class AccountSnapshot {
	/** SkyBlock level from the tab list ("SB Level: [375] 42/100 XP"). */
	public int sbLevel = -1;
	/** XP into the next level, out of 100. */
	public int sbLevelXp = -1;
	public long sbLevelAt = 0;
	/** Skill average from the SkyBlock Menu's "Your Skills" item. */
	public double skillAverage = -1;
	public long skillAverageAt = 0;

	// Break Ticks page (3.2.0). -1 = not read yet.
	/** Tab list Mining Speed, read while holding a mining tool with no pickaxe ability running and no Flow State streak. */
	public double tickSpeed = -1;
	public long tickSpeedAt = 0;
	/** Name of the tool held when tickSpeed was read. */
	public String tickSpeedTool = "";
	/** Heart of the Mountain perks, from the menu when the player opens it. */
	public int professionalLevel = -1;
	public double professionalSpeed = -1;
	public int strongArmLevel = -1;
	public double strongArmSpeed = -1;
	public long hotmAt = 0;
	/** Flow State enchantment level on the held mining tool (0 = none), from the item's enchantments. */
	public int flowStateLevel = -1;
	public long flowStateAt = 0;

	public AccountSnapshot() {}
}
