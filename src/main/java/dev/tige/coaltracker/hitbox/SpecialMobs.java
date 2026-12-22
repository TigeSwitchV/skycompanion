package dev.tige.coaltracker.hitbox;

import dev.tige.coaltracker.diana.DianaText;
import dev.tige.coaltracker.fishing.FishingText;

import java.util.List;
import java.util.Locale;

/**
 * "Special mobs only" for the hitbox outlines (3.114.0, Tige's choice of 2026-12-06, Diana included).
 * A Hypixel mob's name sits on its nametag ("☠ Revenant Horror 500k❤", "[Lv250] Minos Inquisitor 40M/40M❤").
 * Pure: says which group a nametag (formatting codes already removed) belongs to, or null.
 */
public final class SpecialMobs {
	private SpecialMobs() {}

	public enum Group { SLAYER, SEA, DIANA }

	static final List<String> SLAYER_BOSSES = List.of("Revenant Horror", "Atoned Horror", "Tarantula Broodfather", "Conjoined Brood",
			"Sven Packmaster", "Packmaster Soul", "Voidgloom Seraph", "Inferno Demonlord", "Riftstalker Bloodfiend");
	/** Longest first, so "Night Squid" is found before "Squid" (same group either way). */
	private static final List<String> SEA = FishingText.creatureNames().stream()
			.filter(n -> !n.startsWith("Unknown")).sorted((a, b) -> b.length() - a.length())
			.map(n -> n.toLowerCase(Locale.ROOT)).toList();

	/** A pet's nametag, "[Lv100] Name's Baby Yeti": pets share names with sea creatures (Squid, Yeti). */
	private static final java.util.regex.Pattern OWNED = java.util.regex.Pattern.compile("(?:'s|s') ");

	public static Group of(String name) {
		if (name == null || name.isBlank()) return null;
		String t = name.toLowerCase(Locale.ROOT);
		for (String b : SLAYER_BOSSES) if (t.contains(b.toLowerCase(Locale.ROOT))) return Group.SLAYER;
		if (DianaText.Mob.named(name) != null) return Group.DIANA;
		if (OWNED.matcher(t).find()) return null;
		for (String s : SEA) if (containsWord(t, s)) return Group.SEA;
		return null;
	}

	public static boolean wanted(Group g, boolean slayer, boolean sea, boolean diana) {
		return g == Group.SLAYER ? slayer : g == Group.SEA ? sea : g == Group.DIANA && diana;
	}

	/** Whole words only, so "Thunder" does not match "Thunderstorm Spirit". */
	static boolean containsWord(String text, String word) {
		int at = text.indexOf(word);
		while (at >= 0) {
			int end = at + word.length();
			boolean startOk = at == 0 || !Character.isLetter(text.charAt(at - 1));
			boolean endOk = end >= text.length() || !Character.isLetter(text.charAt(end));
			if (startOk && endOk) return true;
			at = text.indexOf(word, at + 1);
		}
		return false;
	}
}
