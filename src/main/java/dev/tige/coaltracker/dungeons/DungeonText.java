package dev.tige.coaltracker.dungeons;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's dungeon text (3.37.0, idea S6). Pure text in, facts out, so it can be unit tested.
 *
 * The line texts come from the SkyBlock wiki and other mods' public patterns; no dungeon capture of
 * Tige's exists yet (2026-11-29), so every reader reports to Feature Health and the patterns are kept
 * loose. Only finished-run results and menus the player opens are read: nothing here helps during a run.
 */
public final class DungeonText {
	private DungeonText() {}

	/** A Catacombs floor: Entrance (0), F1-F7 or M1-M7. {@link #key()} is stored in files: never change it. */
	public record Floor(boolean master, int floor) {
		public String key() {
			return floor == 0 ? "E" : (master ? "M" : "F") + floor;
		}

		public String label() {
			return floor == 0 ? "Entrance" : (master ? "Master Mode Floor " : "Floor ") + roman(floor);
		}

		public static Floor of(String key) {
			if (key == null) return null;
			String k = key.trim().toUpperCase(Locale.ROOT);
			if (k.equals("E")) return new Floor(false, 0);
			if (k.length() == 2 && (k.charAt(0) == 'F' || k.charAt(0) == 'M') && k.charAt(1) >= '1' && k.charAt(1) <= '7')
				return new Floor(k.charAt(0) == 'M', k.charAt(1) - '0');
			return null;
		}

		/** Sort order: Entrance, F1..F7, M1..M7. */
		public int order() {
			return (master ? 10 : 0) + floor;
		}
	}

	/** The five reward chests, cheapest first. {@link #name} is the menu title word. */
	public enum Chest {
		WOOD("Wood"), GOLD("Gold"), DIAMOND("Diamond"), EMERALD("Emerald"), OBSIDIAN("Obsidian"), BEDROCK("Bedrock");

		public final String name;

		Chest(String name) {
			this.name = name;
		}

		public static Chest of(String name) {
			if (name != null) for (Chest c : values()) if (c.name.equalsIgnoreCase(name.trim()) || c.name().equalsIgnoreCase(name.trim())) return c;
			return null;
		}
	}

	/** A dungeon class, from the "+X Mage Experience" line. */
	public static final List<String> CLASSES = List.of("Healer", "Mage", "Berserk", "Archer", "Tank");

	/** What one end-of-run or in-run chat line says. */
	public sealed interface Line permits Started, Header, Score, Defeated, Xp, Death, NotEnough {}
	/** Mort's start line: the run has begun. */
	public record Started() implements Line {}
	/** "The Catacombs - Floor VII" / "Master Mode The Catacombs - Floor V": the end summary has begun. */
	public record Header(Floor floor) implements Line {}
	/** "Team Score: 304 (S+)". */
	public record Score(int score, String grade) implements Line {}
	/** "☠ Defeated Maxor, Storm, Goldor, and Necron in 05m 12s". */
	public record Defeated(String boss, long ms) implements Line {}
	/** "+250,000 Catacombs Experience" (skill = "Catacombs") or "+56,000 Mage Experience". */
	public record Xp(String skill, double xp) implements Line {}
	/** "☠ You were killed by Livid and became a ghost." */
	public record Death(boolean own) implements Line {}
	/** "You don't have enough coins" and similar: a chest buy that did not happen. */
	public record NotEnough() implements Line {}

	private static final Pattern FLOOR_SIDEBAR = Pattern.compile("The Catacombs \\((E|F[1-7]|M[1-7])\\)");
	private static final Pattern TIME_ELAPSED = Pattern.compile("^Time Elapsed:\\s*(?:(\\d+)h\\s*)?(?:(\\d+)m\\s*)?(\\d+)s");
	private static final Pattern HEADER = Pattern.compile("^(Master Mode )?(?:The )?Catacombs - (Entrance|Floor (I|II|III|IV|V|VI|VII))$");
	private static final Pattern SCORE = Pattern.compile("^Team Score: (\\d+) \\((S\\+|S|A|B|C|D)\\)");
	private static final Pattern DEFEATED = Pattern.compile("^☠ Defeated (.+?) in (?:(\\d+)h )?(?:(\\d+)m )?(\\d+)s");
	private static final Pattern XP = Pattern.compile("^\\+([\\d,.]+) (Catacombs|Healer|Mage|Berserk|Archer|Tank) Experience");
	private static final Pattern DEATH = Pattern.compile("^☠ (.+?) (?:was|were) killed by .+|^☠ (.+?) died.*|^☠ (.+?) disconnected.*");
	private static final Pattern MORT = Pattern.compile("^\\[NPC\\] Mort: Here, I found this map when I first entered the dungeon\\.?$");
	private static final Pattern NOT_ENOUGH = Pattern.compile("^(?:You don't have enough coins|You cannot afford|You need a Dungeon Chest Key|You don't have enough Kismet)", Pattern.CASE_INSENSITIVE);
	private static final Pattern CHEST_TITLE = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?$");
	private static final Pattern CROESUS_RUN_TITLE = Pattern.compile("^(Master Mode )?(?:The )?Catacombs - (Entrance|Floor (I|II|III|IV|V|VI|VII))$");
	private static final Pattern COINS = Pattern.compile("^([\\d,]+) Coins$");
	private static final Pattern ESSENCE = Pattern.compile("^(Wither|Undead|Dragon|Spider|Ice|Diamond|Gold|Crimson) Essence(?: x([\\d,]+))?$");
	private static final Pattern COUNT_SUFFIX = Pattern.compile("^(.+?) x([\\d,]+)$");
	private static final Pattern BOOK_NAME = Pattern.compile("^Enchanted Book \\((.+)\\)$");
	private static final Pattern ENCHANT = Pattern.compile("^([A-Za-z' ]+?) (I|II|III|IV|V|VI|VII|VIII|IX|X)$");
	private static final Pattern SACK_REMOVED = Pattern.compile("^\\s*-([\\d,]+) (.+?)(?: \\(.*\\))?\\s*$", Pattern.MULTILINE);
	private static final Pattern TAB_SECRETS = Pattern.compile("^Secrets Found: ([\\d.]+)%");
	private static final Pattern TAB_CRYPTS = Pattern.compile("^Crypts: (\\d+)");

	static String clean(String line) {
		if (line == null) return "";
		return line.replace(' ', ' ').trim();
	}

	/** The floor named in the sidebar while inside a dungeon ("⏣ The Catacombs (F7)"), or null outside one. */
	public static Floor floorFromSidebar(List<String> sidebar) {
		if (sidebar == null) return null;
		for (String l : sidebar) {
			Matcher m = FLOOR_SIDEBAR.matcher(l);
			if (m.find()) return Floor.of(m.group(1));
		}
		return null;
	}

	/** The sidebar "Time Elapsed:" in ms (the run is on), or -1. */
	public static long timeElapsed(List<String> sidebar) {
		if (sidebar == null) return -1;
		for (String l : sidebar) {
			Matcher m = TIME_ELAPSED.matcher(clean(l));
			if (m.find()) return ms(m.group(1), m.group(2), m.group(3));
		}
		return -1;
	}

	/** One chat line, or null when it is not a dungeon line we use. */
	public static Line line(String raw) {
		String t = clean(raw);
		if (t.isEmpty()) return null;
		if (MORT.matcher(t).matches()) return new Started();
		Matcher m;
		if ((m = HEADER.matcher(t)).matches()) return new Header(floorOf(m.group(1) != null, m.group(2)));
		if ((m = SCORE.matcher(t)).find()) return new Score(Integer.parseInt(m.group(1)), m.group(2));
		if ((m = DEFEATED.matcher(t)).find()) return new Defeated(m.group(1), ms(m.group(2), m.group(3), m.group(4)));
		if ((m = XP.matcher(t)).find()) {
			double xp = number(m.group(1));
			return xp > 0 ? new Xp(m.group(2), xp) : null;
		}
		if (t.startsWith("☠ ") && !t.startsWith("☠ Defeated") && (m = DEATH.matcher(t)).matches()) {
			String who = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
			return new Death("You".equals(who));
		}
		if (NOT_ENOUGH.matcher(t).find()) return new NotEnough();
		return null;
	}

	/**
	 * The Feature Health reader a read line counts for, or null when it says nothing about dungeons
	 * (QA1, 4.0.0-beta.34): death lines and "You don't have enough coins" show up all over SkyBlock, so they
	 * count only during a run ({@code inRun}) or while a chest buy is waiting ({@code buyPending}).
	 */
	public static String readerId(Line l, boolean inRun, boolean buyPending) {
		return switch (l) {
			case Started s -> "chat.dungeon.start";
			case Header h -> "chat.dungeon.score";
			case Score s -> "chat.dungeon.score";
			case Defeated d -> "chat.dungeon.defeated";
			case Xp x -> "chat.dungeon.xp";
			case Death d -> inRun ? "chat.dungeon.death" : null;
			case NotEnough n -> buyPending ? "menu.dungeon.buy" : null;
		};
	}

	static Floor floorOf(boolean master, String text) {
		if (text == null) return null;
		if (text.equals("Entrance")) return new Floor(false, 0);
		int n = fromRoman(text.replace("Floor ", "").trim());
		return n < 1 || n > 7 ? null : new Floor(master, n);
	}

	/** The reward chest a menu title names ("Bedrock Chest"), or null. */
	public static Chest chestMenu(String title) {
		Matcher m = CHEST_TITLE.matcher(clean(title));
		return m.matches() ? Chest.of(m.group(1)) : null;
	}

	/** A Croesus run menu ("Master Mode The Catacombs - Floor V"): its floor, or null. */
	public static Floor croesusRunMenu(String title) {
		Matcher m = CROESUS_RUN_TITLE.matcher(clean(title));
		return m.matches() ? floorOf(m.group(1) != null, m.group(2)) : null;
	}

	public static boolean croesusMenu(String title) {
		return clean(title).equals("Croesus");
	}

	/** True for the button that buys the chest. */
	public static boolean openButton(String name) {
		return clean(name).equalsIgnoreCase("Open Reward Chest");
	}

	/** True for the button that rerolls the chest with a Kismet Feather. */
	public static boolean rerollButton(String name, List<String> lore) {
		String n = clean(name);
		if (n.equalsIgnoreCase("Reroll Chest") || n.equalsIgnoreCase("Reroll")) return true;
		if (!n.toLowerCase(Locale.ROOT).contains("reroll")) return false;
		if (lore != null) for (String l : lore) if (l.contains("Kismet Feather")) return true;
		return false;
	}

	/** The price the "Open Reward Chest" button asks for: coins (0 = FREE) and whether a Dungeon Chest Key is needed. */
	public record Cost(long coins, boolean key) {}

	/** Reads the button's lore: "Cost", "1,000,000 Coins" (or "FREE"), maybe "Dungeon Chest Key". Null if no cost is shown. */
	public static Cost cost(List<String> lore) {
		if (lore == null) return null;
		long coins = -1;
		boolean key = false, sawCost = false;
		for (String raw : lore) {
			String l = clean(raw);
			if (l.equalsIgnoreCase("Cost")) sawCost = true;
			Matcher m = COINS.matcher(l);
			if (m.matches() && coins < 0) coins = (long) number(m.group(1));
			if (l.equalsIgnoreCase("FREE") && coins < 0) coins = 0;
			if (l.toLowerCase(Locale.ROOT).contains("dungeon chest key")) key = true;
		}
		if (coins < 0 && !sawCost) return null;
		return new Cost(Math.max(0, coins), key);
	}

	/** One reward in a chest: how we look it up (a SkyBlock / Bazaar id, else the shown name) and how many. */
	public record Reward(String name, String id, long count) {}

	/**
	 * What a chest slot holds. {@code itemId} is the item's own SkyBlock id when it has one. Essence becomes
	 * ESSENCE_WITHER etc.; an enchanted book becomes ENCHANTMENT_NAME_LEVEL (the caller also tries ULTIMATE_).
	 * Null for filler panes and buttons.
	 */
	public static Reward reward(String name, List<String> lore, String itemId, int stackCount) {
		String n = clean(name);
		if (n.isEmpty() || openButton(n) || n.equalsIgnoreCase("Close") || n.equalsIgnoreCase("Go Back") || n.toLowerCase(Locale.ROOT).contains("reroll")) return null;
		if (itemId != null && itemId.contains("STAINED_GLASS")) return null;
		Matcher m;
		if ((m = ESSENCE.matcher(n)).matches()) {
			long c = m.group(2) != null ? (long) number(m.group(2)) : Math.max(1, stackCount);
			return new Reward(n.replaceAll(" x[\\d,]+$", ""), "ESSENCE_" + m.group(1).toUpperCase(Locale.ROOT), c);
		}
		String book = null;
		if ((m = BOOK_NAME.matcher(n)).matches()) book = m.group(1);
		else if (n.equals("Enchanted Book") && lore != null) {
			for (String l : lore) {
				String c = clean(l);
				if (!c.isEmpty()) {
					book = c;
					break;
				}
			}
		}
		if (book != null) {
			String id = enchantId(book);
			return new Reward("Enchanted Book (" + book + ")", id, 1);
		}
		long count = Math.max(1, stackCount);
		if ((m = COUNT_SUFFIX.matcher(n)).matches()) {
			n = m.group(1);
			count = (long) number(m.group(2));
		}
		return new Reward(n, itemId == null || itemId.isEmpty() ? null : itemId, count);
	}

	/** "Ultimate Wise I" -> ENCHANTMENT_ULTIMATE_WISE_1, "Infinite Quiver X" -> ENCHANTMENT_INFINITE_QUIVER_10. Null if not an enchant. */
	public static String enchantId(String book) {
		Matcher m = ENCHANT.matcher(clean(book));
		if (!m.matches()) return null;
		String name = m.group(1).trim().toUpperCase(Locale.ROOT).replace("'", "").replace(' ', '_');
		return "ENCHANTMENT_" + name + "_" + fromRoman(m.group(2));
	}

	/** Items taken out of sacks in one "[Sacks]" hover ("-2 Ender Pearl (Combat Sack)"), by name. */
	public static Map<String, Long> sackRemoved(String hover) {
		Map<String, Long> out = new LinkedHashMap<>();
		if (hover == null) return out;
		Matcher m = SACK_REMOVED.matcher(hover);
		while (m.find()) {
			long c = (long) number(m.group(1));
			if (c > 0) out.merge(m.group(2).trim(), c, Long::sum);
		}
		return out;
	}

	/** Team "Secrets Found: 45.3%" from the tab list, or -1. */
	public static double secretsPercent(List<String> tab) {
		if (tab != null) for (String l : tab) {
			Matcher m = TAB_SECRETS.matcher(clean(l));
			if (m.find()) return number(m.group(1));
		}
		return -1;
	}

	/** "Crypts: 5" from the tab list, or -1. */
	public static int crypts(List<String> tab) {
		if (tab != null) for (String l : tab) {
			Matcher m = TAB_CRYPTS.matcher(clean(l));
			if (m.find()) return Integer.parseInt(m.group(1));
		}
		return -1;
	}

	/** True when the tab list / area is the Dungeon Hub. */
	public static boolean dungeonHub(String area) {
		return area != null && area.trim().equalsIgnoreCase("Dungeon Hub");
	}

	// ---- helpers

	static long ms(String h, String m, String s) {
		long t = 0;
		if (h != null) t += Long.parseLong(h) * 3_600_000L;
		if (m != null) t += Long.parseLong(m) * 60_000L;
		if (s != null) t += Long.parseLong(s) * 1000L;
		return t;
	}

	static double number(String s) {
		try {
			return Double.parseDouble(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	static String roman(int n) {
		return switch (n) {
			case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; case 5 -> "V";
			case 6 -> "VI"; case 7 -> "VII"; case 8 -> "VIII"; case 9 -> "IX"; case 10 -> "X";
			default -> String.valueOf(n);
		};
	}

	static int fromRoman(String r) {
		for (int i = 1; i <= 10; i++) if (roman(i).equals(r)) return i;
		return 0;
	}
}
