package dev.tige.coaltracker.fishing;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's fishing chat lines (2.23.0). Pure text in, facts out, so it can be unit tested.
 * Lines marked "seen" were in Tige's capture of 2026-11-22 (lava fishing, Crimson Isle); the others
 * are the usual Hypixel wording and still need a capture to confirm.
 */
public final class FishingText {
	private FishingText() {}

	/** What one chat line says about fishing. */
	public sealed interface Event permits SeaCreature, Trophy, Treasure, RareDrop {}

	/** A sea creature was caught. {@code doubleHook}: the line started with "DOUBLE HOOK!". */
	public record SeaCreature(String name, boolean doubleHook) implements Event {}

	/** "TROPHY FISH! You caught Blobfish SILVER!" */
	public record Trophy(String fish, String tier) implements Event {}

	/** "GOOD CATCH! You caught a Sulphur x53!" (GOOD, GREAT or OUTSTANDING). */
	public record Treasure(String grade, String item, long amount) implements Event {}

	/** "RARE DROP! Moogma Leggings (+135 Magic Find)" while fishing. */
	public record RareDrop(String item) implements Event {}

	/** Spawn message (without "DOUBLE HOOK! ") and the creature it names. */
	private static final String[][] SPAWNS = {
			// Lava, seen
			{"A small but fearsome Lava Leech emerges.", "Lava Leech"},
			{"From beneath the lava appears a Magma Slug.", "Magma Slug"},
			{"You hear a faint Moo from the lava... A Moogma appears.", "Moogma"},
			{"You feel the heat radiating as a Pyroclastic Worm surfaces.", "Pyroclastic Worm"},
			{"A Lava Flame flies out from beneath the lava.", "Lava Flame"},
			{"You hear a massive rumble as Thunder emerges.", "Thunder"},
			// Lava, not yet seen
			{"A Fire Eel slithers out from the depths.", "Fire Eel"},
			{"Taurus and his steed emerge.", "Taurus"},
			{"You have angered a legendary creature... Lord Jawbus has arrived.", "Lord Jawbus"},
			{"WOAH! A Plhlegblast appeared.", "Plhlegblast"},
			{"A Fiery Scuttler inconspicuously waddles up to you, friends in tow.", "Fiery Scuttler"},
			{"The sky darkens and the air thickens. The end times are upon us: Ragnarok is here.", "Ragnarok"},
			// Water, not yet seen
			{"A Squid appeared.", "Squid"},
			{"You caught a Sea Walker.", "Sea Walker"},
			{"Pitch darkness reveals a Night Squid.", "Night Squid"},
			{"You stumbled upon a Sea Guardian.", "Sea Guardian"},
			{"It looks like you've disrupted the Sea Witch's brewing session. Watch out, she's furious!", "Sea Witch"},
			{"You reeled in a Sea Archer.", "Sea Archer"},
			{"The Rider of the Deep has emerged.", "Rider of the Deep"},
			{"Huh? A Catfish!", "Catfish"},
			{"Is this even a fish? It's the Carrot King!", "Carrot King"},
			{"Gross! A Sea Leech!", "Sea Leech"},
			{"You've discovered a Guardian Defender of the Sea.", "Guardian Defender"},
			{"You have awoken the Deep Sea Protector, prepare for a battle!", "Deep Sea Protector"},
			{"The Water Hydra has come to test your strength.", "Water Hydra"},
			{"The Sea Emperor arises from the depths.", "Sea Emperor"},
			{"Phew! It's only an Agarimoo.", "Agarimoo"},
	};

	/** Every sea creature name this reader knows (hitbox "special mobs", 3.103.0). */
	public static java.util.List<String> creatureNames() {
		java.util.List<String> out = new java.util.ArrayList<>();
		for (String[] sp : SPAWNS) if (!out.contains(sp[1])) out.add(sp[1]);
		return out;
	}

	private static final Pattern TROPHY = Pattern.compile("^TROPHY FISH! You caught (?:an? )?(.+?) (BRONZE|SILVER|GOLD|DIAMOND)[!.]?$");
	private static final Pattern TREASURE = Pattern.compile("^(GOOD|GREAT|OUTSTANDING) CATCH! You (?:caught|found) (?:an? )?(.+?)(?: x([\\d,]+))?!?$");
	private static final Pattern RARE = Pattern.compile("^(?:RARE|VERY RARE|CRAZY RARE|INSANE|PRAY TO RNGESUS) DROP! (.+?)(?: \\(\\+\\d+(?:\\.\\d+)? ?[^\\w\\s()]* ?Magic Find\\))?$");
	private static final String DOUBLE = "DOUBLE HOOK! ";

	/** The fishing event this (colour-stripped, trimmed) chat line describes, or null. */
	public static Event parse(String line) {
		if (line == null || line.isEmpty()) return null;
		String t = line.trim();
		boolean dbl = t.startsWith(DOUBLE);
		if (dbl) t = t.substring(DOUBLE.length()).trim();
		for (String[] s : SPAWNS) if (t.equals(s[0])) return new SeaCreature(s[1], dbl);
		if (dbl) return new SeaCreature("Unknown sea creature", true); // the line was a catch, the wording is new
		Matcher m;
		if ((m = TROPHY.matcher(t)).matches()) return new Trophy(m.group(1).trim(), m.group(2));
		if ((m = TREASURE.matcher(t)).matches()) {
			long n = m.group(3) == null ? 1 : Long.parseLong(m.group(3).replace(",", ""));
			return new Treasure(m.group(1).toLowerCase(Locale.ROOT), m.group(2).trim(), n);
		}
		if ((m = RARE.matcher(t)).matches()) return new RareDrop(m.group(1).trim());
		return null;
	}
}
