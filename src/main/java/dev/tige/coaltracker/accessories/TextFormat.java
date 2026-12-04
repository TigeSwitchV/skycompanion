package dev.tige.coaltracker.accessories;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the tokens in Hypixel's {@code obtainment} text into plain words:
 * {@code %%green%%} colour marks are dropped, {@code {npc:romero|'s}} becomes "Romero's",
 * {@code {zone:spiders_den}} "Spiders Den", {@code {item:PLASMA}} the item's name, and so on.
 */
final class TextFormat {
	private TextFormat() {}

	private static final Pattern COLOR = Pattern.compile("%%[a-z_]+%%");
	private static final Pattern TOKEN = Pattern.compile("\\{([a-z_]+)(?::([^}|]*))?(?:\\|([^}]*))?}");
	private static final Set<String> SMALL = Set.of("of", "the", "and", "a", "in", "on", "to");
	private static final Map<String, String> SLAYER = Map.of("zombie", "Revenant", "spider", "Tarantula", "wolf", "Sven",
			"enderman", "Voidgloom", "blaze", "Inferno", "vampire", "Riftstalker");

	static String strip(String s) {
		return COLOR.matcher(s).replaceAll("").replaceAll("§.", "");
	}

	static String render(String text, Map<String, String> names, String selfId) {
		Matcher m = TOKEN.matcher(text);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			String kind = m.group(1), arg = m.group(2) == null ? "" : strip(m.group(2)), suffix = m.group(3) == null ? "" : strip(m.group(3));
			String word = switch (kind) {
				case "item" -> names.getOrDefault(arg, title(arg));
				case "recipe_unlock" -> arg.equals(selfId) ? "a collection, skill or slayer reward" : "the " + names.getOrDefault(arg, title(arg)) + " recipe";
				case "npc" -> title(arg.replaceAll("_(shop|\\d+)$", ""));
				case "zone", "mode", "event" -> title(arg);
				case "location" -> arg;
				case "slayer" -> SLAYER.getOrDefault(arg, title(arg)) + " Slayer";
				case "obfuscated" -> "???";
				default -> title(arg);
			};
			m.appendReplacement(sb, Matcher.quoteReplacement(word + suffix));
		}
		m.appendTail(sb);
		return strip(sb.toString()).replaceAll("\\s+", " ").trim();
	}

	/** "spiders_den" -> "Spiders Den", "year_of_witch" -> "Year of Witch". */
	static String title(String id) {
		if (id == null || id.isEmpty()) return "";
		String[] parts = id.toLowerCase(Locale.ROOT).split("[_ ]+");
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < parts.length; i++) {
			String p = parts[i];
			if (p.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			if (i > 0 && SMALL.contains(p)) sb.append(p);
			else sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
		}
		return sb.toString();
	}
}
