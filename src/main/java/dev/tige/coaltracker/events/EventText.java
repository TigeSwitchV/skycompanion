package dev.tige.coaltracker.events;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mining event banners and Sky Mall text (3.6.0, idea M2). Pure: no game classes.
 *
 * <p>Event banners (captures of 14, 15, 17 and 23 Nov 2026) are framed by "▬" lines:
 * "  2X POWDER STARTED!" then "  Passive Active Event" then a description. Sky Mall says
 * "New day! Your Sky Mall buff changed!" in chat; the buff itself is in the /hotm menu, on the
 * "Sky Mall" item after "Your Current Effect" (" ■ Gain +100 Mining Speed."). Hypixel may also print
 * "New buff: ..." in chat (not seen in Tige's capture, maybe hidden by another mod); both are read.
 */
public final class EventText {
	private EventText() {}

	/** SkyBlock time starts at this moment; one SkyBlock day is 20 real minutes. Matched the capture to 2 s. */
	public static final long SKYBLOCK_EPOCH_MS = 1_560_275_700_000L;
	public static final long DAY_MS = 1_200_000L;

	private static final Pattern BANNER = Pattern.compile("^\\s*([A-Z0-9][A-Z0-9 '&-]{1,40}?) (STARTED|ENDED)!\\s*$");
	private static final Pattern NEW_BUFF = Pattern.compile("^\\s*New buff:\\s*(.+?)\\s*$");

	public record Banner(String name, boolean started) {}

	/** "2X POWDER STARTED!" -> ("2x Powder", true). Null for anything else. */
	public static Banner banner(String line) {
		Matcher m = BANNER.matcher(line);
		if (!m.matches()) return null;
		return new Banner(pretty(m.group(1).trim()), m.group(2).equals("STARTED"));
	}

	/** The line under a banner title: "Passive Active Event" (both words are shown, one highlighted). */
	public static boolean isEventKind(String line) {
		String t = line.trim();
		return t.endsWith("Event") && (t.contains("Passive") || t.contains("Active"));
	}

	public static boolean isNewDay(String line) {
		return line.trim().startsWith("New day! Your Sky Mall buff changed");
	}

	/** "New buff: Gain +100 Mining Speed." -> the buff text, else null. */
	public static String newBuff(String line) {
		Matcher m = NEW_BUFF.matcher(line);
		return m.matches() ? clean(m.group(1)) : null;
	}

	public static boolean isCurrentEffectHeader(String loreLine) {
		return loreLine.trim().equalsIgnoreCase("Your Current Effect");
	}

	/** The Sky Mall buff from the Sky Mall item's lore, or null when it has no current effect. */
	public static String buffFromLore(java.util.List<String> lore) {
		for (int i = 0; i < lore.size() - 1; i++) {
			if (!isCurrentEffectHeader(lore.get(i))) continue;
			StringBuilder b = new StringBuilder(lore.get(i + 1).trim());
			// a long buff wraps onto an indented next line ("10x chance to find Golden and" / "Diamond Goblins.")
			for (int j = i + 2; j < lore.size(); j++) {
				String next = lore.get(j);
				if (next.trim().isEmpty() || next.trim().startsWith("■") || !next.startsWith("  ")) break;
				b.append(' ').append(next.trim());
			}
			String s = clean(b.toString());
			return s.isEmpty() ? null : s;
		}
		return null;
	}

	/** Removes the bullet, "Gain " and the closing full stop: "■ Gain +100 Mining Speed." -> "+100 Mining Speed". */
	static String clean(String s) {
		String t = s.trim();
		while (!t.isEmpty() && !Character.isLetterOrDigit(t.charAt(0)) && t.charAt(0) != '+' && t.charAt(0) != '-') t = t.substring(1).trim();
		if (t.regionMatches(true, 0, "Gain ", 0, 5)) t = t.substring(5).trim();
		while (t.endsWith(".")) t = t.substring(0, t.length() - 1).trim();
		return t;
	}

	/** Short key for a buff, used to group and compare. */
	public static String buffKey(String buff) {
		if (buff == null) return "UNKNOWN";
		String b = buff.toLowerCase(Locale.ROOT);
		if (b.contains("mining speed")) return "SPEED";
		if (b.contains("mining fortune")) return "FORTUNE";
		if (b.contains("powder")) return "POWDER";
		if (b.contains("cooldown")) return "COOLDOWN";
		if (b.contains("goblin")) return "GOBLINS";
		if (b.contains("titanium")) return "TITANIUM";
		return "OTHER";
	}

	/** Short label shown in recaps and tables. */
	public static String buffLabel(String buff) {
		return switch (buffKey(buff)) {
			case "SPEED" -> "+100 Mining Speed";
			case "FORTUNE" -> "+50 Mining Fortune";
			case "POWDER" -> "+15% Powder";
			case "COOLDOWN" -> "-20% Ability cooldown";
			case "GOBLINS" -> "10x Goblin chance";
			case "TITANIUM" -> "5x Titanium";
			case "UNKNOWN" -> "Unknown";
			default -> buff;
		};
	}

	/** Start of the SkyBlock day that contains this moment. */
	public static long dayStart(long wallMs) {
		return SKYBLOCK_EPOCH_MS + Math.floorDiv(wallMs - SKYBLOCK_EPOCH_MS, DAY_MS) * DAY_MS;
	}

	private static final java.util.Set<String> SMALL = java.util.Set.of("the", "with", "of", "and", "a", "in", "on", "to");

	/** "2X POWDER" -> "2x Powder", "GONE WITH THE WIND" -> "Gone with the Wind". */
	static String pretty(String upper) {
		String[] w = upper.toLowerCase(Locale.ROOT).split(" +");
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < w.length; i++) {
			String x = w[i];
			if (i > 0) b.append(' ');
			if (x.isEmpty()) continue;
			if (i > 0 && SMALL.contains(x)) b.append(x);
			else if (Character.isDigit(x.charAt(0))) b.append(x);
			else b.append(Character.toUpperCase(x.charAt(0))).append(x.substring(1));
		}
		return b.toString();
	}
}
