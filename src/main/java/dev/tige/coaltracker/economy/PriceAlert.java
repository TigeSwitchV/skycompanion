package dev.tige.coaltracker.economy;

/**
 * A price the player wants to hear about (2.20.0, Tige's E2 request): a chat line when the Bazaar
 * price of an item goes above or below a number. Saved in the config as {@code priceAlerts}.
 * Since 3.52.0 (E16) any Bazaar item, or any Auction House item by lowest BIN, can be watched; the
 * two new fields have defaults so older configs read unchanged.
 */
public class PriceAlert {
	/** Bazaar product id or Auction House item id, for example ENCHANTED_COAL or HYPERION. */
	public String item = "";
	/** True: alert when the price is at or above {@link #price}. False: at or below. */
	public boolean above = true;
	/** Coins per item, as the Bazaar shows it (before tax). */
	public double price = 0;
	/** True: watch the sell offer price (what instant buyers pay). False: the instasell price. */
	public boolean offer = false;
	/** 3.52.0 (E16): true watches the lowest Buy It Now on the Auction House instead of the Bazaar ({@link #offer} is then unused). */
	public boolean ah = false;
	/** 3.52.0 (E16): display name for items the mod does not track (from the item list), or "" to work it out from the id. */
	public String name = "";

	public PriceAlert() {}

	public PriceAlert(String item, boolean above, double price, boolean offer) {
		this.item = item;
		this.above = above;
		this.price = price;
		this.offer = offer;
	}

	/** An alert on any item (3.52.0). */
	public PriceAlert(String item, String name, boolean ah, boolean above, double price, boolean offer) {
		this(item, above, price, offer);
		this.name = name == null ? "" : name;
		this.ah = ah;
	}

	/** Identity used to remember whether the alert has fired. */
	String key() {
		return item + (above ? ">" : "<") + price + (ah ? "a" : offer ? "o" : "i");
	}
}
