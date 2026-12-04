package dev.tige.coaltracker.afford;

/**
 * One wishlist entry (3.41.0): an item from the item list (live price), or a typed coin amount
 * ({@link #id} null). Saved in the config; fields are only ever added.
 */
public class AffordItem {
	/** SkyBlock item id, or null for a typed coin amount. */
	public String id;
	/** Shown name (colour codes allowed). */
	public String name;
	/** Typed amount, or the item's last known price (used while no price is loaded). */
	public double coins;
	public long addedAt;

	public AffordItem() {}

	public AffordItem(String id, String name, double coins, long addedAt) {
		this.id = id;
		this.name = name;
		this.coins = coins;
		this.addedAt = addedAt;
	}

	public boolean isAmount() {
		return id == null;
	}
}
