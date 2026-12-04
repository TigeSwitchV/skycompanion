package dev.tige.coaltracker.core;

import dev.tige.coaltracker.data.Material;

/** Event types posted on the {@link EventBus}. */
public final class Events {
	private Events() {}

	/** Where a collection gain was observed. */
	public enum Source { INVENTORY, SACKS, MATERIAL_STASH }

	/** Base units of a material were credited to the session. */
	public record CollectionGain(Material material, long units, double coins, Source source) {}

	/** SkyBlock, area or Crystal Hollows status changed. */
	public record LocationChanged(boolean onSkyblock, boolean inHollows, String area) {}
}
