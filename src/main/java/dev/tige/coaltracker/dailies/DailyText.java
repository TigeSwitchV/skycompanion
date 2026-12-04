package dev.tige.coaltracker.dailies;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reading Hypixel's text for the dailies checklist (3.7.0, idea G20). Pure: no game classes.
 * Every pattern here comes from Tige's captures:
 * <ul>
 *   <li>Daily reset: the HotM "Daily Grind" lore said "Resets in: 6h 17m" at 16:42:58 Chicago time
 *   (capture-20261123-164226), which is midnight US Eastern.</li>
 *   <li>Commissions menu: each "Commission #N" lists its rewards; the first commission of the day on an
 *   island shows "- 3,200 Gemstone Powder (Daily Bonus)" and "(Daily Grind HOTM Bonus)" lines.</li>
 *   <li>Tab list forge widget: "Forges:", "1) Refined Diamond: Ready!", "2) EMPTY".</li>
 *   <li>Tab list on the Crimson Isle: "Daily Quests:" with one "✖ Sulphur x30" line per open quest.</li>
 * </ul>
 */
public final class DailyText {
	private DailyText() {}

	public static final ZoneId HYPIXEL_ZONE = ZoneId.of("America/New_York");

	public enum Island {
		CRYSTAL_HOLLOWS("Crystal Hollows", "Gemstone"),
		DWARVEN_MINES("Dwarven Mines", "Mithril"),
		GLACITE_TUNNELS("Glacite Tunnels", "Glacite");

		public final String label, powder;

		Island(String label, String powder) {
			this.label = label;
			this.powder = powder;
		}

		public static Island byPowder(String powder) {
			for (Island i : values()) if (i.powder.equalsIgnoreCase(powder)) return i;
			return null;
		}

		/** From the tab list "Area:" name; null when the area is not a mining island. */
		public static Island byArea(String area) {
			if (area == null) return null;
			String a = area.toLowerCase();
			if (a.contains("crystal hollows")) return CRYSTAL_HOLLOWS;
			if (a.contains("glacite") || a.contains("mineshaft")) return GLACITE_TUNNELS;
			if (a.contains("dwarven")) return DWARVEN_MINES;
			return null;
		}
	}

	// ---- the Hypixel day -------------------------------------------------------------------------

	/** The Hypixel day (midnight US Eastern to midnight) that a moment falls in. */
	public static LocalDate day(long wallMs) {
		return Instant.ofEpochMilli(wallMs).atZone(HYPIXEL_ZONE).toLocalDate();
	}

	/** When the current Hypixel day ends. */
	public static long nextReset(long wallMs) {
		ZonedDateTime next = day(wallMs).plusDays(1).atStartOfDay(HYPIXEL_ZONE);
		return next.toInstant().toEpochMilli();
	}

	// ---- commissions menu --------------------------------------------------------------------------

	private static final Pattern REWARD_POWDER = Pattern.compile("^-\\s*[\\d,.]+[kKmM]?\\s+(Gemstone|Mithril|Glacite) Powder(.*)$");
	private static final Pattern DAILY_BONUS = Pattern.compile("\\((?:Daily Bonus|Daily Grind HOTM Bonus)\\)");

	public static boolean isCommissionsTitle(String title) {
		return title != null && title.trim().equals("Commissions");
	}

	public static boolean isCommissionSlot(String name) {
		return name != null && name.trim().startsWith("Commission #");
	}

	/**
	 * Which island's first daily commission is still open, from the lore of the "Commission #N" slots.
	 * True = a daily bonus is still listed (not done today), false = rewards listed without a bonus (done).
	 * Islands whose powder never appears are left out.
	 */
	public static Map<Island, Boolean> commissionBonus(List<List<String>> lores) {
		Map<Island, Boolean> out = new EnumMap<>(Island.class);
		for (List<String> lore : lores) {
			for (String raw : lore) {
				Matcher m = REWARD_POWDER.matcher(raw.trim());
				if (!m.matches()) continue;
				Island i = Island.byPowder(m.group(1));
				if (i == null) continue;
				boolean bonus = DAILY_BONUS.matcher(m.group(2)).find();
				out.merge(i, bonus, Boolean::logicalOr);
			}
		}
		return out;
	}

	// ---- tab list ------------------------------------------------------------------------------------

	/** One forge slot from the tab list. msLeft: time until ready when shown, 0 when ready, -1 when unknown or empty. */
	public record ForgeSlot(int number, String item, boolean empty, boolean ready, long msLeft) {}

	private static final Pattern FORGE_EMPTY = Pattern.compile("^(\\d+)\\) EMPTY$");
	private static final Pattern FORGE_ITEM = Pattern.compile("^(\\d+)\\) (.+?): (.+)$");
	private static final Pattern DURATION_PART = Pattern.compile("(\\d+)\\s*([dhms])");

	public static ForgeSlot forgeSlot(String line) {
		String t = line.trim();
		Matcher m = FORGE_EMPTY.matcher(t);
		if (m.matches()) return new ForgeSlot(Integer.parseInt(m.group(1)), null, true, false, -1);
		m = FORGE_ITEM.matcher(t);
		if (!m.matches()) return null;
		String state = m.group(3).trim();
		if (state.equalsIgnoreCase("Ready!")) return new ForgeSlot(Integer.parseInt(m.group(1)), m.group(2), false, true, 0);
		return new ForgeSlot(Integer.parseInt(m.group(1)), m.group(2), false, false, duration(state));
	}

	/** "1h 20m", "3d 2h", "45s" in ms; -1 when not a duration. */
	public static long duration(String s) {
		Matcher m = DURATION_PART.matcher(s);
		long ms = 0;
		boolean any = false;
		while (m.find()) {
			any = true;
			long n = Long.parseLong(m.group(1));
			ms += switch (m.group(2)) {
				case "d" -> n * 86_400_000L;
				case "h" -> n * 3_600_000L;
				case "m" -> n * 60_000L;
				default -> n * 1000L;
			};
		}
		return any ? ms : -1;
	}

	/** The forge slots on the tab list, or null when the "Forges:" widget is not there. */
	public static List<ForgeSlot> forge(List<String> tab) {
		boolean header = false;
		List<ForgeSlot> slots = new java.util.ArrayList<>();
		for (String l : tab) {
			String t = l.trim();
			if (t.equals("Forges:")) header = true;
			ForgeSlot s = forgeSlot(t);
			if (s != null) slots.add(s);
		}
		if (!header) return null;
		slots.sort((a, b) -> Integer.compare(a.number(), b.number()));
		return slots;
	}

	/** Crimson Isle faction quests from the tab list: open = lines with ✖, done = lines with ✔. */
	public record Quests(int open, int done, List<String> openNames) {}

	/** Null when the "Daily Quests:" widget is not on the tab list (not on the Crimson Isle). */
	public static Quests quests(List<String> tab) {
		boolean header = false;
		int open = 0, done = 0;
		List<String> names = new java.util.ArrayList<>();
		for (String l : tab) {
			String t = l.trim();
			if (t.equals("Daily Quests:") || t.equals("Faction Quests:")) header = true;
			else if (t.startsWith("✖ ")) {
				open++;
				names.add(t.substring(2).trim());
			} else if (t.startsWith("✔ ")) done++;
		}
		return header ? new Quests(open, done, names) : null;
	}
}
