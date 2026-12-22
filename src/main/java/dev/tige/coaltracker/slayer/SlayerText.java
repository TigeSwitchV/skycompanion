package dev.tige.coaltracker.slayer;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's slayer text (3.36.0, idea S4 + S10). Pure text in, facts out, so it can be unit tested.
 *
 * The line texts come from the SkyBlock wiki and other mods' public patterns; no slayer capture of
 * Tige's exists yet (2026-11-29), so every reader reports to Feature Health and the patterns are kept
 * loose (extra spaces, arrows and colours are ignored). Confirm against a capture before trusting them.
 */
public final class SlayerText {
	private SlayerText() {}

	/** The six slayers. {@code key} is stored in session files: never rename one. */
	public enum Type {
		ZOMBIE("zombie", "Revenant Horror", "Zombie", new String[]{"Revenant Horror", "Atoned Horror"}),
		SPIDER("spider", "Tarantula Broodfather", "Spider", new String[]{"Tarantula Broodfather", "Conjoined Brood"}),
		WOLF("wolf", "Sven Packmaster", "Wolf", new String[]{"Sven Packmaster", "Packmaster Soul"}),
		ENDERMAN("enderman", "Voidgloom Seraph", "Enderman", new String[]{"Voidgloom Seraph"}),
		BLAZE("blaze", "Inferno Demonlord", "Blaze", new String[]{"Inferno Demonlord"}),
		VAMPIRE("vampire", "Riftstalker Bloodfiend", "Vampire", new String[]{"Riftstalker Bloodfiend", "Bloodfiend"});

		public final String key;
		/** The boss name in the quest sidebar and the tab "Slayer:" widget. */
		public final String boss;
		/** The word in "Zombie Slayer LVL 9". */
		public final String skill;
		final String[] names;

		Type(String key, String boss, String skill, String[] names) {
			this.key = key;
			this.boss = boss;
			this.skill = skill;
			this.names = names;
		}

		public static Type of(String key) {
			if (key != null) for (Type t : values()) if (t.key.equalsIgnoreCase(key) || t.skill.equalsIgnoreCase(key)) return t;
			return null;
		}
	}

	/** One slayer quest: which boss and tier (1 to 5). */
	public record Quest(Type type, int tier) {
		public String label() {
			return type.boss + " " + roman(tier);
		}

		/** Stable key for maps and session files, e.g. "zombie5". */
		public String key() {
			return type.key + tier;
		}
	}

	public enum Kind { STARTED, SLAIN, COMPLETE, FAILED }

	/** "→ Zombie Slayer LVL 9 - Next LVL in 1,234 XP!" or "... - LVL MAXED OUT!". */
	public record Level(Type type, int level, long xpToNext, boolean maxed) {}

	/** A drop line: "RARE DROP! (Foul Flesh) (+123% ✯ Magic Find)". */
	public record Drop(String item, int count, String rarity) {}

	private static final Pattern STARTED = Pattern.compile("^SLAYER QUEST STARTED!?$");
	private static final Pattern SLAIN = Pattern.compile("^(?:NICE! )?SLAYER BOSS SLAIN!?$");
	private static final Pattern COMPLETE = Pattern.compile("^SLAYER QUEST COMPLETE!?$");
	private static final Pattern FAILED = Pattern.compile("^(?:SLAYER QUEST FAILED!?|Your Slayer Quest has been cancelled!?)$");
	private static final Pattern LEVEL = Pattern.compile("(Zombie|Spider|Wolf|Enderman|Blaze|Vampire) Slayer LVL (\\d+) - (?:Next LVL in ([\\d,]+) XP!?|LVL MAXED OUT!?)", Pattern.CASE_INSENSITIVE);
	private static final Pattern RNG = Pattern.compile("RNG Meter - ([\\d,]+) Stored XP", Pattern.CASE_INSENSITIVE);
	private static final Pattern DROP = Pattern.compile("^(RARE|VERY RARE|CRAZY RARE|INSANE|PRAY TO RNGESUS|RNGESUS INCARNATE)(?: DROP)?! (.+)$");
	private static final Pattern MAGIC_FIND = Pattern.compile("\\s*\\(\\+[\\d.,]+%? ?[^\\w\\s()]* ?Magic Find\\)\\s*$");
	private static final Pattern COUNT_PREFIX = Pattern.compile("^(\\d+)x (.+)$");
	private static final Pattern COUNT_SUFFIX = Pattern.compile("^(.+?) x(\\d+)$");
	/** A book drop: "Enchanted Book (Chimera I)", "Chimera I" or "Chimera 1" (beta.15). */
	private static final Pattern BOOK = Pattern.compile("^(?:Enchanted Book \\()?([A-Za-z' ]+?) (\\d{1,2}|[IVX]{1,4})\\)?$");
	private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
	private static final Pattern QUEST = Pattern.compile("(Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster|Packmaster Soul|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend) (I|II|III|IV|V)\\b");
	/** Tier V bosses with a name of their own, on a line without a tier (Packmaster Soul: Sven V since 0.28). */
	private static final Pattern TIER_FIVE = Pattern.compile("^\\W*(Atoned Horror|Conjoined Brood|Packmaster Soul)\\W*$");

	/** Leading spaces, arrows and bullets removed; Hypixel indents most slayer lines. */
	static String clean(String line) {
		if (line == null) return "";
		return line.replaceAll("^[\\s»→>•\\-]+", "").trim();
	}

	/** The quest start, boss slain, quest complete or failed line, or null. */
	public static Kind kind(String line) {
		String t = clean(line);
		if (STARTED.matcher(t).matches()) return Kind.STARTED;
		if (SLAIN.matcher(t).matches()) return Kind.SLAIN;
		if (COMPLETE.matcher(t).matches()) return Kind.COMPLETE;
		if (FAILED.matcher(t).matches()) return Kind.FAILED;
		return null;
	}

	public static Level level(String line) {
		Matcher m = LEVEL.matcher(clean(line));
		if (!m.find()) return null;
		Type type = Type.of(m.group(1));
		int lvl = Integer.parseInt(m.group(2));
		if (m.group(3) == null) return new Level(type, lvl, 0, true);
		return new Level(type, lvl, Long.parseLong(m.group(3).replace(",", "")), false);
	}

	/** Stored RNG meter XP from "RNG Meter - 123,456 Stored XP", or -1. */
	public static long rngStored(String line) {
		Matcher m = RNG.matcher(clean(line));
		return m.find() ? Long.parseLong(m.group(1).replace(",", "")) : -1;
	}

	public static Drop drop(String line) {
		Matcher m = DROP.matcher(clean(line));
		// Slayer Fragments (S26): any announcement that names one, whatever words stand around it.
		Fragments.Found f = Fragments.drop(line);
		if (f != null) return new Drop(f.kind().item, f.count(), m.matches() ? m.group(1) : "RARE");
		if (!m.matches()) return null;
		String item = MAGIC_FIND.matcher(m.group(2)).replaceAll("").trim();
		if (item.startsWith("(") && item.endsWith(")")) item = item.substring(1, item.length() - 1).trim();
		int count = 1;
		Matcher c = COUNT_PREFIX.matcher(item);
		if (c.matches()) {
			count = Integer.parseInt(c.group(1));
			item = c.group(2).trim();
		} else if ((c = COUNT_SUFFIX.matcher(item)).matches()) {
			count = Integer.parseInt(c.group(2));
			item = c.group(1).trim();
		}
		if (item.isEmpty() || item.length() > 60) return null;
		return new Drop(item, Math.max(1, count), m.group(1));
	}

	/**
	 * The Bazaar / Auction House ids an enchanted book drop line may mean, normal id first, then the
	 * ULTIMATE_ one: "Enchanted Book (Chimera I)" gives ENCHANTMENT_CHIMERA_1 and ENCHANTMENT_ULTIMATE_CHIMERA_1
	 * (beta.15: Diana's Chimera was valued at 0 because the item list has no book by that name). Empty when the
	 * text is not a book with a level.
	 */
	public static java.util.List<String> bookIds(String name) {
		if (name == null) return java.util.List.of();
		Matcher m = BOOK.matcher(name.trim());
		if (!m.matches()) return java.util.List.of();
		String lvl = m.group(2);
		int n = 0;
		if (Character.isDigit(lvl.charAt(0))) n = Integer.parseInt(lvl);
		else for (int i = 0; i < ROMAN.length; i++) if (ROMAN[i].equals(lvl)) n = i + 1;
		if (n < 1 || n > 10) return java.util.List.of();
		String base = m.group(1).trim().toUpperCase(java.util.Locale.ROOT).replace("'", "").replace(' ', '_');
		if (base.isEmpty() || base.startsWith("ENCHANTMENT")) return java.util.List.of();
		if (base.startsWith("ULTIMATE_")) return java.util.List.of("ENCHANTMENT_" + base + "_" + n);
		return java.util.List.of("ENCHANTMENT_" + base + "_" + n, "ENCHANTMENT_ULTIMATE_" + base + "_" + n);
	}

	/**
	 * The Bazaar id of an attribute shard drop ("Packmaster Shard" gives SHARD_PACKMASTER), or null for other
	 * names. The item list knows these only by an id no price list has (idea U7).
	 */
	public static String shardId(String name) {
		if (name == null) return null;
		String t = name.trim();
		return t.length() > 6 && t.endsWith(" Shard") ? dev.tige.coaltracker.diana.DianaText.shardId(t.substring(0, t.length() - 6)) : null;
	}

	/** A quest named in a sidebar or tab line ("Revenant Horror V"), or null. */
	public static Quest quest(String line) {
		if (line == null) return null;
		Matcher m = QUEST.matcher(line);
		int tier;
		if (m.find()) tier = tierOf(m.group(2));
		else if ((m = TIER_FIVE.matcher(line)).matches()) tier = 5;
		else return null;
		Type type = null;
		for (Type t : Type.values()) for (String n : t.names) if (n.equals(m.group(1))) type = t;
		return type == null ? null : new Quest(type, tier);
	}

	/** The first quest named in any of these lines. */
	public static Quest quest(List<String> lines) {
		if (lines == null) return null;
		for (String l : lines) {
			Quest q = quest(l);
			if (q != null) return q;
		}
		return null;
	}

	/** True when the sidebar says the boss is up ("Slay the boss!"). */
	public static boolean bossUp(List<String> sidebar) {
		if (sidebar == null) return false;
		for (String l : sidebar) if (l != null && l.trim().toLowerCase(Locale.ROOT).startsWith("slay the boss")) return true;
		return false;
	}

	/** True when the sidebar shows a slayer quest at all ("Slayer Quest"). */
	public static boolean questShown(List<String> sidebar) {
		if (sidebar == null) return false;
		for (String l : sidebar) if (l != null && l.trim().equalsIgnoreCase("Slayer Quest")) return true;
		return false;
	}

	public static int tierOf(String roman) {
		return switch (roman) {
			case "I" -> 1;
			case "II" -> 2;
			case "III" -> 3;
			case "IV" -> 4;
			case "V" -> 5;
			default -> 0;
		};
	}

	public static String roman(int tier) {
		return switch (tier) {
			case 1 -> "I";
			case 2 -> "II";
			case 3 -> "III";
			case 4 -> "IV";
			case 5 -> "V";
			default -> "?";
		};
	}

	/** Slayer XP (and RNG meter XP) one boss of this quest gives, from the wiki. */
	public static int xp(Quest q) {
		if (q == null) return 0;
		if (q.type() == Type.VAMPIRE) return switch (q.tier()) {
			case 1 -> 10;
			case 2 -> 25;
			case 3 -> 60;
			case 4 -> 120;
			case 5 -> 150;
			default -> 0;
		};
		return switch (q.tier()) {
			case 1 -> 5;
			case 2 -> 25;
			case 3 -> 100;
			case 4 -> 500;
			case 5 -> 1500;
			default -> 0;
		};
	}

	/**
	 * Coins Maddox charges to start this quest, from the wiki, before Aatrox's Slashed Pricing. Vampire
	 * quests are paid in Motes, not coins, so they cost 0 here.
	 */
	public static long cost(Quest q) {
		if (q == null) return 0;
		return switch (q.type()) {
			case VAMPIRE -> 0;
			case BLAZE -> switch (q.tier()) {
				case 1 -> 10_000;
				case 2 -> 25_000;
				case 3 -> 60_000;
				case 4 -> 150_000;
				default -> 0;
			};
			default -> switch (q.tier()) {
				case 1 -> 2_000;
				case 2 -> 7_500;
				case 3 -> 20_000;
				case 4 -> 50_000;
				case 5 -> 100_000;
				default -> 0;
			};
		};
	}

	/** Aatrox's "Slashed Pricing" perk halves the quest cost while he is mayor. */
	public static long cost(Quest q, boolean aatrox) {
		long c = cost(q);
		return aatrox ? c / 2 : c;
	}

	/** RNG meter menu reading: the drop picked and its progress. */
	public record Meter(String drop, long stored, long goal) {
		public double percent() {
			return goal <= 0 ? 0 : Math.min(100, stored * 100.0 / goal);
		}
	}

	private static final Pattern PAIR = Pattern.compile("([\\d,.]+)\\s*([kKmM]?)\\s*/\\s*([\\d,.]+)\\s*([kKmM]?)");

	/**
	 * Reads one item of an RNG meter menu. A selected drop says "SELECTED" (or "Selected") in its lore and
	 * shows its progress as "stored/goal" (e.g. "1.2M/3M" or "123,456/3,000,000"). Returns null for any
	 * other item.
	 */
	public static Meter meterItem(String name, List<String> lore) {
		if (name == null || lore == null) return null;
		boolean selected = false;
		long[] pair = null;
		for (String l : lore) {
			if (l == null) continue;
			String t = l.trim();
			if (t.equalsIgnoreCase("SELECTED") || t.toLowerCase(Locale.ROOT).startsWith("selected!") || t.equalsIgnoreCase("Click to deselect!")
					|| t.equalsIgnoreCase("Click to deselect")) selected = true;
			if (pair == null) {
				Matcher m = PAIR.matcher(t);
				if (m.find()) {
					long a = number(m.group(1), m.group(2)), b = number(m.group(3), m.group(4));
					if (b > 0 && a >= 0) pair = new long[]{a, b};
				}
			}
		}
		if (!selected || pair == null) return null;
		return new Meter(name.trim(), pair[0], pair[1]);
	}

	static long number(String digits, String suffix) {
		try {
			double v = Double.parseDouble(digits.replace(",", ""));
			if ("k".equalsIgnoreCase(suffix)) v *= 1_000;
			if ("m".equalsIgnoreCase(suffix)) v *= 1_000_000;
			return Math.round(v);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** The slayer an RNG meter menu title is about ("Zombie Slayer RNG Meter"), or null. */
	public static Type meterMenu(String title) {
		if (title == null || !title.toLowerCase(Locale.ROOT).contains("rng meter")) return null;
		for (Type t : Type.values()) if (title.contains(t.skill) || title.contains(t.boss)) return t;
		return null;
	}
}
