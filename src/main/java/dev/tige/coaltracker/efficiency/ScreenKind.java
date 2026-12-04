package dev.tige.coaltracker.efficiency;

/** What sort of screen is open, as far as activity tracking cares. */
public enum ScreenKind {
	/** No screen: the player is in the world. */
	NONE,
	/** World loading, server switch (warps, lobby swaps). */
	LOADING,
	/** The Escape menu. */
	PAUSE,
	/** The player's inventory or a known storage menu (sacks, storage, ender chest, backpacks, stash, chests). */
	INVENTORY,
	/** A menu the mod knows about that is not inventory management (SkyBlock Menu, Commissions, chat...). */
	OTHER_KNOWN,
	/** Anything else. */
	UNKNOWN
}
