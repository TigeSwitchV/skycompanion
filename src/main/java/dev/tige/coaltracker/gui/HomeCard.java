package dev.tige.coaltracker.gui;

/**
 * The cards the Home page can show (V9, 3.49.0). Names are saved in {@code Config.homeCards}, so
 * never rename one; add new cards at the end. Each card opens its page when clicked. Pure: the
 * values are filled in by {@link Pages#home}.
 */
public enum HomeCard {
	COINS_TODAY("Coins today", Pages.Page.COMPARE, "gold_nugget", "Coins from every skill since midnight, saved sessions plus this one."),
	COINS_HOUR("Coins per hour", Pages.Page.PROFIT, "gold_ingot", "This session's coins per hour, with its graph."),
	GOAL("Pinned goal", Pages.Page.GOALS, "target", "Your pinned goal as a ring, with time left."),
	COOKIE("Booster Cookie", Pages.Page.BUFFS, "cookie", "Time left on your Booster Cookie."),
	NEXT_EVENT("Next event", Pages.Page.CALENDAR, "clock", "The next SkyBlock event with a reminder on, or the next one."),
	DAILIES("Dailies", Pages.Page.DAILIES, "paper", "Daily tasks done today, as a ring."),
	SESSION("Session time", Pages.Page.PROFIT, "recovery_compass", "How long this session has run and what the tracker is doing."),
	LIFETIME("Lifetime coins", Pages.Page.PROFIT, "gold_block", "Every coin tracked, all time."),
	EFFICIENCY("Efficiency", Pages.Page.ANALYTICS, "golden_pickaxe", "This mining session's efficiency and uptime."),
	COLEWEIGHT("Coleweight", Pages.Page.GOALS, "amethyst_cluster", "Your Coleweight and Coleweight per hour."),
	PET("Pet", Pages.Page.PETS, "lead", "The pet you have out, its level and time to the next level."),
	MAYOR("Mayor", Pages.Page.CALENDAR, "bell", "The mayor and minister in office."),
	SACKS("Sacks worth", Pages.Page.SACKS, "bundle", "What your sacks are worth, from the last time you opened each one."),
	MINIONS("Next minion full", Pages.Page.MINIONS, "hopper", "Which minion fills up first, and when."),
	MINE_NOW("Best to mine", Pages.Page.MINE_NOW, "amethyst_shard", "What you have mined that pays most per hour at today's prices."),
	RESETS("Resets", Pages.Page.CALENDAR, "daylight_detector", "The next daily reset, Booster Cookie end and election, soonest first."),
	/** Idea G37 (4.0.0-beta.47). */
	WHAT_NOW("What should I do now?", Pages.Page.WHAT_NOW, "oak_sign", "What is waiting for you, then your best skill right now.");

	public final String title;
	public final Pages.Page page;
	public final String icon;
	public final String description;

	HomeCard(String title, Pages.Page page, String icon, String description) {
		this.title = title;
		this.page = page;
		this.icon = icon;
		this.description = description;
	}
}
