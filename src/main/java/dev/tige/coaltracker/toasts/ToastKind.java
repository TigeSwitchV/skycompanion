package dev.tige.coaltracker.toasts;

/**
 * The kinds of mod notice that show as toasts (V2, 3.44.0). Names are config keys
 * ({@code Config.toastAlsoChat}): keep them stable, add new kinds at the end.
 */
public enum ToastKind {
	ABILITY("Pickaxe ability ready", Tone.GOOD),
	FUEL("Drill fuel low", Tone.WARN),
	FORGE("Forge ready", Tone.ACCENT),
	GOAL("Goal reached", Tone.GOOD),
	BUFF("Cookie and buff expiry", Tone.WARN),
	GEAR("Wrong gear", Tone.BAD),
	PRICE("Price alerts", Tone.ACCENT),
	EVENT("Event reminders", Tone.BLUE),
	DAILIES("Dailies", Tone.ACCENT),
	FISHING("Trophy fish and fishing luck", Tone.BLUE),
	PROFILE("Profile switch", Tone.MUTED),
	DROP("Rare drops", Tone.ACCENT),
	READER("Reader stopped working", Tone.BAD),
	/** A feature paused after repeated errors (3.117.0, RT4). */
	PAUSED("Feature paused after errors", Tone.BAD),
	/** The save doctor moved a broken save file aside at start (DS1, 4.0.0-beta.6). */
	SAVES("Broken save file found", Tone.BAD),
	/** You stepped outside your Will-o'-wisp's range (WS1, 4.0.0-beta.21). */
	WISP("Left Will-o'-wisp range", Tone.WARN),
	/** Hitting blocks for 60 s on a mining island with no block counted (M30, 4.0.0-beta.31). */
	BREAKS("No blocks counted while mining", Tone.WARN),
	/** A Bazaar order claimed into sacks was not counted as collected (AC5, 4.0.0-beta.35). */
	BAZAAR("Bazaar claim not counted", Tone.MUTED),
	/** The pet with Kat is ready to pick up (G40, 4.0.0-beta.36). */
	PET_UPGRADE("Pet upgrade ready", Tone.GOOD);

	/** The colour family of a kind's stripe, icon ring and timer bar. ACCENT follows the theme accent. */
	public enum Tone { ACCENT, GOOD, WARN, BAD, BLUE, MUTED }

	public final String label;
	public final Tone tone;

	ToastKind(String label, Tone tone) {
		this.label = label;
		this.tone = tone;
	}

	/**
	 * Which kind a mining-utilities notice is. Those three notices share one list
	 * ({@code MiningUtils.drainNotices}), so they are told apart by their fixed wording.
	 */
	public static ToastKind ofUtilityNotice(String text) {
		String t = text == null ? "" : text.replaceAll("§.", "");
		if (t.startsWith("Drill fuel")) return FUEL;
		if (t.startsWith("Forge")) return FORGE;
		return ABILITY;
	}
}
