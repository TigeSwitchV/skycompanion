package dev.tige.coaltracker.fishing;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads Hypixel's fishing chat lines (2.23.0). Pure text in, facts out, so it can be unit tested.
 * Lines marked "seen" were in Tige's capture of 2026-11-22 (lava fishing, Crimson Isle); the others
 * are the wiki's "Game Message" texts (read 2026-12-22, after 0.28) and still need a capture to confirm.
 * Older wordings stay in the list next to the new ones, since a line that never comes costs nothing.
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
	static final String[][] SPAWNS = {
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
			{"A Magma Pillar rises from the lava.", "Magma Pillar"},
			{"You feel a burning sensation as you reel in a Volcanic Snail!", "Volcanic Snail"},
			{"Trouble's brewing, it's a Fireproof Witch!", "Fireproof Witch"},
			{"Smells of burning. Must be a Fried Chicken.", "Fried Chicken"},
			{"You caught a Stridersurfer.", "Stridersurfer"},
			// Hub pool (0.28 Fishing Outpost), not yet seen. 0.28 renamed Deep Sea Protector and Guardian Defender.
			{"You caught a Sea Walker.", "Sea Walker"},
			{"You reeled in a Sea Archer.", "Sea Archer"},
			{"Gross! A Sea Leech!", "Sea Leech"},
			{"You have awoken the Outpost Protector, prepare for a battle!", "Outpost Protector"},
			{"You've discovered a Hub Guardian of the sea.", "Hub Guardian"},
			{"The Water Hydra has come to test your strength.", "Water Hydra"},
			{"You have awoken the Deep Sea Protector, prepare for a battle!", "Deep Sea Protector"},
			{"You've discovered a Guardian Defender of the Sea.", "Guardian Defender"},
			// Any water, not yet seen
			{"A Squid appeared.", "Squid"},
			{"Pitch darkness reveals a Night Squid.", "Night Squid"},
			{"You've stumbled upon a Sea Guardian.", "Sea Guardian"},
			{"You stumbled upon a Sea Guardian.", "Sea Guardian"},
			{"It looks like you've disrupted the Sea Witch's brewing session. Watch out, she's furious!", "Sea Witch"},
			{"The Rider of the Deep has emerged.", "Rider of the Deep"},
			{"Huh? A Catfish!", "Catfish"},
			{"Is that even a fish? It's the Carrot King!", "Carrot King"},
			{"Is this even a fish? It's the Carrot King!", "Carrot King"},
			{"The Sea Emperor arises from the depths.", "Sea Emperor"},
			{"Your Chumcap Bucket trembles, it's an Agarimoo.", "Agarimoo"},
			{"Phew! It's only an Agarimoo.", "Agarimoo"},
			// Hotspots, not yet seen
			{"Is it a frog? Is it a man? Well, yes, sorta, IT'S FROG MAN!!!!!!", "Frog Man"},
			{"A Snapping Turtle is coming your way, and it's ANGRY!", "Snapping Turtle"},
			{"A garish set of tentacles arise. It's a Blue Ringed Octopus!", "Blue Ringed Octopus"},
			{"The water bubbles and froths. A massive form emerges- you have disturbed the Wiki Tiki! You shall pay the price.", "Wiki Tiki"},
			// Backwater Bayou, not yet seen
			{"The Trash Gobbler is hungry for you!", "Trash Gobbler"},
			{"A Dumpster Diver has emerged from the swamp!", "Dumpster Diver"},
			{"The desolate wail of a Banshee breaks the silence.", "Banshee"},
			{"A swampy mass of slime emerges, the Bayou Sludge!", "Bayou Sludge"},
			{"A long snout breaks the surface of the water. It's an Alligator!", "Alligator"},
			{"A massive Titanoboa surfaces. Its body stretches as far as the eye can see.", "Titanoboa"},
			// Lotus Atoll, not yet seen
			{"An inquisitive Atoll Croaker takes the bait!", "Atoll Croaker"},
			{"What even is that?! A... gorF?", "GorF"},
			{"A Puddle Jumper is preparing for liftoff\u2014cast your rod into it and hold on tight!", "Puddle Jumper"},
			{"A Drowned Captain takes hold of your bobber!", "Drowned Captain"},
			{"A Lotus Guardian emerges, ready to protect the Atoll.", "Lotus Guardian"},
			{"Bow down before the Frog Prince... or pay the hefty price!", "Frog Prince"},
			// Galatea (Moonglade Marsh, Torrhus Canyon), not yet seen
			{"You've hooked a Bogged!", "Bogged"},
			{"Look! A Wetwing emerges!", "Wetwing"},
			{"A gang of Liltads!", "Tadgang"},
			{"You've hooked an Ent, as ancient as the forest itself.", "Ent"},
			{"The Loch Emperor arises from the depths.", "The Loch Emperor"},
			{"You've caused a disturbance in the loch. Could it be... Nessie?", "Nessie"},
			{"A Brineling interrupts you with a stream of bubbles!", "Brineling"},
			{"A Giant Isopod was dredged up from the depths!", "Giant Isopod"},
			{"A Haggard stumbles to the shore, ready for a fight!", "Haggard"},
			{"Something zips through the air - it's a Silkbreeze!", "Silkbreeze"},
			{"A Sprawl emerges from the blue, and it's looking for you!", "Sprawl"},
			{"The laughter of a Torrid echoes through the air.", "Torrid"},
			// Mining islands (Crystal Hollows, Dwarven Mines), not yet seen
			{"A Water Worm surfaces!", "Water Worm"},
			{"A Poisoned Water Worm surfaces!", "Poisoned Water Worm"},
			{"A Flaming Worm surfaces from the depths!", "Flaming Worm"},
			{"A Lava Blaze has surfaced from the depths!", "Lava Blaze"},
			{"A Lava Pigman arose from the depths!", "Lava Pigman"},
			{"An Abyssal Miner breaks out of the water!", "Abyssal Miner"},
			{"A leech of the mines surfaces... you've caught a Mithril Grubber.", "Mithril Grubber"},
			{"A leech of the mines surfaces... you've caught a Medium Mithril Grubber.", "Mithril Grubber"},
			{"A leech of the mines surfaces... you've caught a Large Mithril Grubber.", "Mithril Grubber"},
			{"A leech of the mines surfaces... you've caught a Bloated Mithril Grubber.", "Mithril Grubber"},
			// The Farming Islands' oasis, not yet seen
			{"An Oasis Rabbit appears from the water.", "Oasis Rabbit"},
			{"An Oasis Sheep appears from the water.", "Oasis Sheep"},
			// Jerry's Workshop, not yet seen
			{"Frozen Steve fell into the pond long ago, never to resurface...until now!", "Frozen Steve"},
			{"It's a snowman! He looks harmless.", "Frosty"},
			{"The Grinch stole Jerry's gifts... Get them back!", "Grinch"},
			{"You found a forgotten Nutcracker laying beneath the ice.", "Nutcracker"},
			{"What is this creature!?", "Yeti"},
			{"A Reindrake forms from the depths.", "Reindrake"},
			// Spooky Festival, not yet seen
			{"Phew! It's only a Scarecrow.", "Scarecrow"},
			{"You hear trotting from beneath the waves, you caught a Nightmare.", "Nightmare"},
			{"It must be a full moon, a Werewolf appears.", "Werewolf"},
			{"The spirit of a long lost Phantom Fisher has come to haunt you.", "Phantom Fisher"},
			{"This can't be! The manifestation of death himself!", "Grim Reaper"},
			{"Watch out! It's Jumpin' Jack.", "Jumpin' Jack"},
			{"You get an inkling that you've caught... an Inkling!", "Inkling"},
			// Fishing Festival, not yet seen
			{"A tiny fin emerges from the water, you've caught a Nurse Shark.", "Nurse Shark"},
			{"You spot a fin as blue as the water it came from, it's a Blue Shark.", "Blue Shark"},
			{"A striped beast bounds from the depths, the wild Tiger Shark!", "Tiger Shark"},
			{"Hide no longer, a Great White Shark has tracked your scent and thirsts for your blood!", "Great White Shark"},
			{"A majestic creature rises from the water. It's a Manta Ray.", "Manta Ray"},
	};

	/** Creature by its line's letters only, so a changed capital, dash or dot does not lose the catch. */
	private static final Map<String, String> BY_LINE = new HashMap<>();
	private static final Pattern NOT_LETTERS = Pattern.compile("[^a-z]+");
	static {
		for (String[] sp : SPAWNS) BY_LINE.put(letters(sp[0]), sp[1]);
	}

	/** The line's letters in lower case with one space between words; whole lines only, so chat quoting one never matches. */
	static String letters(String line) {
		return NOT_LETTERS.matcher(line.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
	}

	/** Every sea creature name this reader knows (hitbox "special mobs", 3.114.0). */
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
		String creature = BY_LINE.get(letters(t));
		if (creature != null) return new SeaCreature(creature, dbl);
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
