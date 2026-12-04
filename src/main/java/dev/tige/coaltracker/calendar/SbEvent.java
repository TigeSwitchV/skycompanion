package dev.tige.coaltracker.calendar;

/**
 * Every SkyBlock event the calendar knows (3.10.0, idea G2). Schedules come from the SkyBlock clock
 * only (Hypixel SkyBlock Wiki "Events" page, read 2026-11-26); nothing is fetched. Events tied to a
 * mayor perk name that mayor and only count while the tab list showed them in office this term.
 * Never reorder or rename: the names are keys in the config and in event-calendar.json.
 */
public enum SbEvent {
	DARK_AUCTION("Dark Auction", Rule.EVERY_3, 0, 0, 0, 0, 0, 6, null),
	JACOB("Jacob's Farming Contest", Rule.EVERY_3, 1, 0, 0, 0, 0, 24, null),
	CULT("Cult of the Fallen Star", Rule.CULT, 0, 0, 0, 0, 0, 6, null),
	STARLYN("Starlyn Contest", Rule.EVERY_DAY, 0, 0, 0, 0, 0, 24, null),
	HOPPITY("Hoppity's Hunt", Rule.YEARLY, 0, 1, 3, 1, 31, 24, null),
	ELECTION_OVER("Election over (new mayor)", Rule.YEARLY, 0, 3, 3, 27, 27, 24, null),
	ZOO("Traveling Zoo", Rule.ZOO, 0, 0, 0, 1, 3, 24, null),
	ELECTION_BOOTH("Election booth opens", Rule.YEARLY, 0, 6, 6, 27, 27, 24, null),
	HARVEST_FEAST("Harvest Feast", Rule.YEARLY, 0, 7, 9, 1, 31, 24, null),
	SPOOKY("Spooky Festival", Rule.YEARLY, 0, 8, 8, 29, 31, 24, null),
	WINTER_ISLAND("Jerry's Workshop open", Rule.YEARLY, 0, 12, 12, 1, 31, 24, null),
	SEASON_OF_JERRY("Season of Jerry", Rule.YEARLY, 0, 12, 12, 24, 26, 24, null),
	NEW_YEAR("New Year Celebration", Rule.YEARLY, 0, 12, 12, 29, 31, 24, null),
	FISHING_FESTIVAL("Fishing Festival", Rule.MONTHLY, 0, 0, 0, 1, 3, 24, "Marina"),
	STOCK_EXCHANGE("Stock Exchange", Rule.MONTHLY, 0, 0, 0, 27, 31, 24, "Diaz"),
	FOXY_FIESTA("Extra Mining Fiesta", Rule.YEARLY, 0, 6, 6, 22, 28, 24, "Foxy"),
	FOXY_FISHING("Extra Fishing Festival", Rule.YEARLY, 0, 6, 6, 22, 24, 24, "Foxy"),
	MINING_FIESTA("Mining Fiesta", Rule.TERM, 0, 0, 0, 0, 0, 24, "Cole"),
	MYTHOLOGICAL("Mythological Ritual", Rule.TERM, 0, 0, 0, 0, 0, 24, "Diana"),
	CARNIVAL("Carnival", Rule.TERM, 0, 0, 0, 0, 0, 24, "Foxy");

	public enum Rule {
		/** One occurrence every 3 days ({@code offset} = day mod 3); DA at real :55, Jacob at :15. */
		EVERY_3,
		EVERY_DAY,
		/** 7th, 14th, 21st and 28th of every month. */
		CULT,
		/** Days {@code dayFrom}..{@code dayTo} of every month, as one stretch. */
		MONTHLY,
		/** Months {@code monthFrom}..{@code monthTo}, days {@code dayFrom}..{@code dayTo} of each, as one stretch. */
		YEARLY,
		/** Early Summer 1-3 and Early Winter 1-3. */
		ZOO,
		/** The mayor's whole term (Late Spring 27 to the next Late Spring 27). */
		TERM
	}

	public final String label;
	public final Rule rule;
	public final int offset, monthFrom, monthTo, dayFrom, dayTo;
	/** For single-day events: the SkyBlock hours the event covers, from 0 (always 0 here) to this. */
	public final int hours;
	/** Mayor (or minister) whose perk makes the event, or null. */
	public final String mayor;

	SbEvent(String label, Rule rule, int offset, int monthFrom, int monthTo, int dayFrom, int dayTo, int hours, String mayor) {
		this.label = label;
		this.rule = rule;
		this.offset = offset;
		this.monthFrom = monthFrom;
		this.monthTo = monthTo;
		this.dayFrom = dayFrom;
		this.dayTo = dayTo;
		this.hours = hours;
		this.mayor = mayor;
	}

	/** Each matching day is its own occurrence (Dark Auction, Jacob, Cult, Starlyn). */
	public boolean singleDays() {
		return rule == Rule.EVERY_3 || rule == Rule.EVERY_DAY || rule == Rule.CULT;
	}

	/** Runs the whole mayor term: shown, but nothing to remind about. */
	public boolean wholeTerm() {
		return rule == Rule.TERM;
	}

	/** Does SkyBlock day {@code d} belong to this event? (Not for {@link Rule#TERM}.) */
	public boolean matches(long d) {
		int m = SkyblockClock.month(d), dom = SkyblockClock.dayOfMonth(d);
		return switch (rule) {
			case EVERY_3 -> Math.floorMod(d, 3) == offset;
			case EVERY_DAY -> true;
			case CULT -> dom % 7 == 0;
			case MONTHLY -> dom >= dayFrom && dom <= dayTo;
			case YEARLY -> m >= monthFrom && m <= monthTo && dom >= dayFrom && dom <= dayTo;
			case ZOO -> (m == 4 || m == 10) && dom >= dayFrom && dom <= dayTo;
			case TERM -> false;
		};
	}

	/** Display name with the mayor it needs: "Fishing Festival (Marina)". */
	public String fullLabel() {
		return mayor == null ? label : label + " (" + mayor + ")";
	}

	public static SbEvent byName(String name) {
		for (SbEvent e : values()) if (e.name().equalsIgnoreCase(name)) return e;
		return null;
	}
}
