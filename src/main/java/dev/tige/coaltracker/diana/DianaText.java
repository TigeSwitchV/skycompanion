package dev.tige.coaltracker.diana;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's Mythological Ritual (Diana) chat lines (3.50.0, Tige's request of 2026-12-01). Pure
 * text in, facts out, so it can be unit tested.
 *
 * The line texts come from the SkyBlock wiki (pre-rework Griffin Burrows page and the October 2025
 * Mythological Ritual rework changelog); no Diana capture of Tige's exists yet (2026-12-01). Every reader
 * reports to Feature Health and the patterns are loose (extra spaces, Magic Find suffix, counts).
 * Confirm against a capture before trusting them.
 */
public final class DianaText {
	private DianaText() {}

	/** Mythological creatures. {@code key} is stored in session files and the config: never rename one. */
	public enum Mob {
		MINOS_HUNTER("hunter", "Minos Hunter", false),
		SIAMESE_LYNXES("lynx", "Siamese Lynxes", false),
		STRANDED_NYMPH("nymph", "Stranded Nymph", false),
		CRETAN_BULL("bull", "Cretan Bull", false),
		HARPY("harpy", "Harpy", false),
		GAIA_CONSTRUCT("gaia", "Gaia Construct", false),
		MINOTAUR("minotaur", "Minotaur", false),
		MINOS_CHAMPION("champion", "Minos Champion", false),
		SPHINX("sphinx", "Sphinx", true),
		MINOS_INQUISITOR("inquisitor", "Minos Inquisitor", true),
		MANTICORE("manticore", "Manticore", true),
		KING_MINOS("kingminos", "King Minos", true);

		public final String key;
		public final String label;
		/** Elusive mobs (the rare ones Tracking helps with): the "mobs since" counters follow these. */
		public final boolean rare;

		Mob(String key, String label, boolean rare) {
			this.key = key;
			this.label = label;
			this.rare = rare;
		}

		public static Mob of(String key) {
			if (key != null) for (Mob m : values()) if (m.key.equalsIgnoreCase(key)) return m;
			return null;
		}

		/** The mob named in this text ("Exalted Minos Inquisitor", "Siamese Lynx"), or null. King Minos is checked before Minos *. */
		public static Mob named(String text) {
			if (text == null) return null;
			String t = text.toLowerCase(Locale.ROOT);
			if (t.contains("king minos")) return KING_MINOS;
			if (t.contains("inquisitor")) return MINOS_INQUISITOR;
			if (t.contains("siamese lynx")) return SIAMESE_LYNXES;
			for (Mob m : values()) if (t.contains(m.label.toLowerCase(Locale.ROOT))) return m;
			return null;
		}
	}

	public enum Kind { BURROW, CHAIN_DONE, COINS, TREASURE, MOB }

	/**
	 * One Diana chat line. {@code chainPos}/{@code chainLen} for burrow lines (0 when not shown), {@code coins}
	 * for coin treasure, {@code item}/{@code count} for treasure items, {@code mob} for creatures dug out.
	 */
	public record Line(Kind kind, int chainPos, int chainLen, long coins, String item, int count, Mob mob) {}

	private static final Pattern BURROW = Pattern.compile("^You dug out a Griffin Burrow!?(?: \\((\\d+)/(\\d+)\\))?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern CHAIN = Pattern.compile("^You finished the Griffin [Bb]urrow chain!?(?: \\((\\d+)/(\\d+)\\))?$");
	private static final Pattern COINS = Pattern.compile("^(?:[A-Za-z ]+! )?You dug out ([\\d,]+) [Cc]oins!?$");
	/** "RARE DROP! You dug out a Griffin Feather!", "Wow! You dug out 2x Mythos Fragment!", "Uh oh! You dug out a Minos Hunter!". */
	private static final Pattern DUG = Pattern.compile("^(?:([A-Za-z ]+)! )?You dug out (?:a |an |the )?(.+?)!?$");
	private static final Pattern MAGIC_FIND = Pattern.compile("\\s*\\(\\+[\\d.,]+%? ?[^\\w\\s()]* ?Magic Find\\)\\s*!?$");
	private static final Pattern COUNT_PREFIX = Pattern.compile("^(\\d+)x (.+)$");
	private static final Pattern COUNT_SUFFIX = Pattern.compile("^(.+?) x(\\d+)$");

	static String clean(String line) {
		if (line == null) return "";
		return line.replaceAll("^[\\s»→>•\\-]+", "").trim();
	}

	/** The Diana line, or null for anything else. */
	public static Line parse(String raw) {
		String t = clean(raw);
		if (!t.contains("dug out") && !t.contains("burrow chain")) return null;
		Matcher m;
		if ((m = BURROW.matcher(t)).matches()) return new Line(Kind.BURROW, num(m.group(1)), num(m.group(2)), 0, null, 0, null);
		if ((m = CHAIN.matcher(t)).matches()) return new Line(Kind.CHAIN_DONE, num(m.group(1)), num(m.group(2)), 0, null, 0, null);
		t = MAGIC_FIND.matcher(t).replaceAll("").trim();
		if ((m = COINS.matcher(t)).matches()) {
			long c = Long.parseLong(m.group(1).replace(",", ""));
			return c > 0 ? new Line(Kind.COINS, 0, 0, c, null, 0, null) : null;
		}
		if (!(m = DUG.matcher(t)).matches()) return null;
		String what = m.group(2).trim();
		if (what.isEmpty() || what.length() > 60 || what.toLowerCase(Locale.ROOT).startsWith("griffin burrow")) return null;
		Mob mob = Mob.named(what);
		// A creature line ("Uh oh! You dug out a Minos Hunter!"); a drop line always starts with "... DROP!".
		String prefix = m.group(1) == null ? "" : m.group(1);
		if (mob != null && !prefix.toUpperCase(Locale.ROOT).contains("DROP")) return new Line(Kind.MOB, 0, 0, 0, null, 0, mob);
		int count = 1;
		Matcher c = COUNT_PREFIX.matcher(what);
		if (c.matches()) {
			count = Integer.parseInt(c.group(1));
			what = c.group(2).trim();
		} else if ((c = COUNT_SUFFIX.matcher(what)).matches()) {
			count = Integer.parseInt(c.group(2));
			what = c.group(1).trim();
		}
		return new Line(Kind.TREASURE, 0, 0, 0, what, Math.max(1, count), null);
	}

	/** A shard gained (3.70.0): its name as Hypixel writes it ("Minotaur", "King Minos") and how many. */
	public record Shard(String name, int count) {}

	// Charm (Hunting) and loot share lines. Confirmed: "CHARM! You charmed the Thunder and received 1 Thunder Shard!"
	// (capture-20261122-110651) and "You caught a Honeybuzz Shard!" (capture-20261126-140024). The "captured its
	// Shard" and "LOOT SHARE" forms come from SkyblockAPI and SBO's public patterns (no capture of Tige's yet).
	private static final Pattern SHARD_RECEIVED = Pattern.compile("^(?:[A-Z]+!? )?You charmed (?:the |an? )?.+? and received (\\d+) (.+?) Shards?[.!]?$");
	private static final Pattern SHARD_CAPTURED = Pattern.compile("^(?:[A-Z]+!? )?You charmed (?:the |an? )?(.+?) and captured (?:its Shard|(\\d+) Shards from it)[.!]?$");
	private static final Pattern SHARD_LOOT_SHARE = Pattern.compile("^(?:LOOT SHARE:? )?You received (\\d+) (.+?) Shards? for assisting .+$");
	private static final Pattern SHARD_CAUGHT = Pattern.compile("^You caught (an?|\\d+) (.+?) Shards?[.!]?$");
	private static final Pattern TRAILING_BONUS = Pattern.compile("\\s*\\([^()]*\\)\\s*[.!]?$");
	private static final Pattern LEVEL_TAG = Pattern.compile("^\\[[^\\]]*\\]\\s*");

	/**
	 * A shard the player got (charmed, captured, loot share or caught), or null for anything else. "You sent
	 * ... to your Hunting Box" is not a gain and gives null.
	 */
	public static Shard shard(String raw) {
		String t = clean(raw).replaceAll("\u00a7.", "");
		if (!t.contains("Shard")) return null;
		t = TRAILING_BONUS.matcher(t).replaceAll("").trim();
		Matcher m;
		String name;
		int count;
		if ((m = SHARD_RECEIVED.matcher(t)).matches()) {
			count = Integer.parseInt(m.group(1));
			name = m.group(2);
		} else if ((m = SHARD_CAPTURED.matcher(t)).matches()) {
			count = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
			name = m.group(1);
		} else if ((m = SHARD_LOOT_SHARE.matcher(t)).matches()) {
			count = Integer.parseInt(m.group(1));
			name = m.group(2);
		} else if ((m = SHARD_CAUGHT.matcher(t)).matches()) {
			count = m.group(1).startsWith("a") ? 1 : Integer.parseInt(m.group(1));
			name = m.group(2);
		} else return null;
		name = LEVEL_TAG.matcher(name.trim()).replaceAll("").trim();
		if (name.isEmpty() || name.length() > 40 || count <= 0) return null;
		return new Shard(name, count);
	}

	/** The Bazaar id of a shard by its name: "King Minos" is SHARD_KING_MINOS. */
	public static String shardId(String name) {
		if (name == null) return "";
		String n = name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
		return n.isEmpty() ? "" : "SHARD_" + n;
	}

	private static int num(String s) {
		return s == null ? 0 : Integer.parseInt(s);
	}
}
