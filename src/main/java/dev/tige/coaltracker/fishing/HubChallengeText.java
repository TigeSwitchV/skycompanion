package dev.tige.coaltracker.fishing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reading the Hub Fishing Challenge (idea S25): Angler Marvin's menu at the Fishing Outpost, one reward per
 * Hub Sea Creature caught, and the chat line for a first catch.
 * <p>The menu's wording is the wiki's copy of it (Angler Marvin/UI, read 2026-12-22), which only shows
 * creatures that are not caught yet ("CATCH TO CLAIM REWARDS" over a red pane). What a caught or claimed one
 * says is not on the wiki, so those are read from any "claim" wording or, failing that, a green pane; anything
 * else is {@link State#UNKNOWN} and shown as such. Unconfirmed until a capture shows it. Pure, unit tested.
 */
public final class HubChallengeText {
	private HubChallengeText() {}

	public enum State {
		/** "CATCH TO CLAIM REWARDS". */
		MISSING,
		/** Caught, and the rewards are waiting at Angler Marvin. */
		READY,
		/** Caught; the menu did not say whether the rewards were claimed. */
		CAUGHT,
		/** Caught and claimed. */
		CLAIMED,
		/** Listed, but nothing on it says caught or not. */
		UNKNOWN;

		public boolean caught() {
			return this == READY || this == CAUGHT || this == CLAIMED;
		}
	}

	/** One menu item: name and lore with colour codes removed, {@code item} the vanilla id ("red_stained_glass_pane"). */
	public record MenuItem(String name, String item, List<String> lore) {}

	/** One Hub Sea Creature of the challenge. {@code rarity} is "COMMON" etc. or ""; {@code rewards} as the menu lists them. */
	public record Creature(String name, String rarity, State state, List<String> rewards) {
		public Creature {
			rewards = List.copyOf(rewards);
		}

		/** The reward that is an item ("Small Dolphin Charm", "Dolphin Pet"), or "" when none was read. */
		public String mainReward() {
			for (String r : rewards) {
				if (r.startsWith("+") || r.endsWith(" Recipe")) continue;
				Matcher pet = LVL.matcher(r);
				return pet.lookingAt() ? r.substring(pet.end()).trim() + " Pet" : r;
			}
			return "";
		}
	}

	public static boolean isMenu(String title) {
		return title != null && title.toLowerCase(Locale.ROOT).contains("hub fishing challenge");
	}

	private static final Pattern LVL = Pattern.compile("^\\[L(?:vl|v) ?\\d+\\]\\s*");
	/** "[Lvl 1] Sea Walker (COMMON)". */
	private static final Pattern CREATURE = Pattern.compile("^(?:\\[L(?:vl|v) ?\\d+\\]\\s*)?(.+?) \\((COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL)\\)$");
	private static final Pattern REWARDS = Pattern.compile("\\brewards?:$", Pattern.CASE_INSENSITIVE);
	private static final Pattern NOT_CAUGHT = Pattern.compile("\\bcatch to claim\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern NOT_CLAIMED = Pattern.compile("\\b(?:unclaimed|(?:not|haven['’]t|yet to be)(?: \\w+)? claimed)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern CLAIMED = Pattern.compile("\\bclaimed\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern CLAIM = Pattern.compile("\\bclaim\\b", Pattern.CASE_INSENSITIVE);

	/**
	 * The challenge's creatures in menu order, empty when none was recognised. Each creature has two items (its
	 * head and a coloured pane under it) with the same text; both are read and the clearer one wins.
	 */
	public static List<Creature> menu(List<MenuItem> items) {
		Map<String, Creature> out = new LinkedHashMap<>();
		for (MenuItem it : items) {
			Matcher m = CREATURE.matcher(it.name().trim());
			if (!m.matches()) continue;
			String name = m.group(1).trim();
			Creature c = new Creature(name, m.group(2), state(it), rewards(it.lore()));
			Creature had = out.get(name);
			if (had == null) out.put(name, c);
			else out.put(name, new Creature(name, had.rarity(), clearer(had.state(), c.state()), had.rewards().isEmpty() ? c.rewards() : had.rewards()));
		}
		return new ArrayList<>(out.values());
	}

	private static State clearer(State a, State b) {
		if (a == State.UNKNOWN) return b;
		return a == State.CAUGHT && b != State.UNKNOWN ? b : a;
	}

	static State state(MenuItem it) {
		for (String raw : it.lore()) {
			String l = raw.trim();
			if (NOT_CAUGHT.matcher(l).find()) return State.MISSING;
			if (NOT_CLAIMED.matcher(l).find()) return State.READY;
			if (CLAIMED.matcher(l).find()) return State.CLAIMED;
			if (CLAIM.matcher(l).find()) return State.READY;
		}
		return switch (it.item()) {
			case "red_stained_glass_pane" -> State.MISSING;
			case "lime_stained_glass_pane", "green_stained_glass_pane" -> State.CAUGHT;
			default -> State.UNKNOWN;
		};
	}

	/** The lines between "...the following rewards:" and the next blank line. */
	static List<String> rewards(List<String> lore) {
		List<String> out = new ArrayList<>();
		boolean in = false;
		for (String raw : lore) {
			String l = raw.trim();
			if (!in) in = REWARDS.matcher(l).find();
			else if (l.isEmpty()) break;
			else out.add(l);
		}
		return out;
	}

	/** "HUB FISHING CHALLENGE! You caught your first Sea Walker! Talk to Angler Marvin to claim your Rewards!" */
	private static final Pattern FIRST = Pattern.compile("^HUB FISHING CHALLENGE! You caught your first (.+?)!(?: .*)?$");

	/** The Hub Sea Creature this chat line (colour codes removed) says you caught for the first time, or null. */
	public static String firstCatch(String chat) {
		if (chat == null) return null;
		Matcher m = FIRST.matcher(chat.trim());
		return m.matches() ? m.group(1).trim() : null;
	}
}
