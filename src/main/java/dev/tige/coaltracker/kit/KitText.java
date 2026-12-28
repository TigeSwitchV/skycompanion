package dev.tige.coaltracker.kit;

import dev.tige.coaltracker.gear.GearCheck;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a kit viewer card says about an item (KV1, 4.0.0-beta.48), read from the item's own tooltip lines:
 * its rarity line, what kind of item it is and its headline stats. Nothing is worked out or looked up; a stat
 * the tooltip doesn't show is not on the card. Pure text (colour codes already stripped), so it is unit tested.
 */
public final class KitText {
	private KitText() {}

	/** The rarity line in two parts: "MYTHIC" and "DRILL" ("" for items whose line is only the rarity). */
	public record Kind(String rarity, String type) {
		/** "Drill", "Dungeon Sword", "" when the line names no type. */
		public String label() {
			if (type.isEmpty()) return "";
			StringBuilder sb = new StringBuilder();
			for (String w : type.split(" ")) {
				if (!sb.isEmpty()) sb.append(' ');
				sb.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
			}
			return sb.toString();
		}
	}

	/** One stat as the tooltip shows it: "Mining Speed", "+202". {@code red} for damage stats, which the game draws red. */
	public record Stat(String name, String value, boolean red) {}

	/** An upgraded item has a random letter on both sides of its rarity line; "a MYTHIC DRILL a" reads the same. */
	private static final Pattern RARITY = Pattern.compile(
			"^(?:\\S )?(VERY SPECIAL|COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|SUPREME|ULTIMATE|ADMIN)((?: [A-Z']{2,})*)(?: \\S)?$");

	/** The item's rarity line, looked for from the end of the tooltip up, or null when it has none. */
	public static Kind kind(List<String> lore) {
		if (lore == null) return null;
		for (int i = lore.size() - 1; i >= 0; i--) {
			Matcher m = RARITY.matcher(lore.get(i).trim());
			if (m.matches()) return new Kind(m.group(1), m.group(2).trim());
		}
		return null;
	}

	/** The chat colour of a rarity (RGB), for names that carry no colour of their own; -1 when unknown. */
	public static int rarityColor(String rarity) {
		if (rarity == null) return -1;
		return switch (rarity) {
			case "COMMON" -> 0xFFFFFF;
			case "UNCOMMON" -> 0x55FF55;
			case "RARE" -> 0x5555FF;
			case "EPIC" -> 0xAA00AA;
			case "LEGENDARY" -> 0xFFAA00;
			case "MYTHIC" -> 0xFF55FF;
			case "DIVINE" -> 0x55FFFF;
			case "SPECIAL", "VERY SPECIAL" -> 0xFF5555;
			case "SUPREME", "ULTIMATE", "ADMIN" -> 0xAA0000;
			default -> -1;
		};
	}

	/** The equipment slot an item fills by its rarity line, as in {@link GearCheck}, or null. */
	public static String equipmentSlot(Kind k) {
		if (k == null) return null;
		return switch (lastWord(k.type())) {
			case "NECKLACE" -> GearCheck.NECKLACE;
			case "CLOAK" -> GearCheck.CLOAK;
			case "BELT" -> GearCheck.BELT;
			case "GLOVES", "BRACELET", "GAUNTLET" -> GearCheck.GLOVES;
			default -> null;
		};
	}

	private static final Set<String> TOOLS = Set.of("DRILL", "PICKAXE", "GAUNTLET", "AXE", "HOE", "SHOVEL", "SHEARS", "CHISEL",
			"SWORD", "LONGSWORD", "BOW", "SHORTBOW", "WAND", "ROD", "WEAPON", "NET", "LASSO", "VACUUM");

	/** Whether an item in the hotbar gets a card without being held: a drill, another tool or a weapon. */
	public static boolean isToolOrWeapon(Kind k) {
		return k != null && TOOLS.contains(lastWord(k.type()));
	}

	private static String lastWord(String s) {
		return s.substring(s.lastIndexOf(' ') + 1);
	}

	// ---- stats ----------------------------------------------------------------------------------

	private static final Pattern STAT = Pattern.compile("^[^A-Za-z0-9+-]*([A-Za-z][A-Za-z' ]*?): ?([+-][\\d,]+(?:\\.\\d+)?%?)");
	private static final Pattern BREAKING_POWER = Pattern.compile("^Breaking Power:? (\\d+)$");

	/** Which stats go on the card first. A tool's own stats lead, then damage, then the rest; anything else keeps the tooltip's order. */
	private static final List<String> FIRST = Arrays.asList("mining speed", "mining fortune", "breaking power", "pristine",
			"foraging fortune", "sweep", "farming fortune", "fishing speed", "sea creature chance", "double hook chance",
			"damage", "strength", "crit damage", "crit chance", "bonus attack speed", "attack speed", "ferocity", "ability damage",
			"health", "defense", "intelligence", "speed");
	private static final Set<String> RED = Set.of("damage", "strength", "crit damage", "crit chance", "bonus attack speed",
			"attack speed", "ferocity", "ability damage");

	/** Every stat line of the tooltip, headline stats first. The number is the tooltip's own total, without what it is made of. */
	public static List<Stat> stats(List<String> lore) {
		List<Stat> out = new ArrayList<>();
		if (lore == null) return out;
		for (String line : lore) {
			String t = line.trim();
			Matcher b = BREAKING_POWER.matcher(t);
			if (b.matches()) {
				add(out, "Breaking Power", b.group(1));
				continue;
			}
			Matcher m = STAT.matcher(t);
			if (m.find()) add(out, m.group(1).trim(), m.group(2));
		}
		out.sort(java.util.Comparator.comparingInt(s -> rank(s.name())));
		return out;
	}

	private static void add(List<Stat> out, String name, String value) {
		String key = name.toLowerCase(Locale.ROOT);
		for (Stat s : out) if (s.name().equalsIgnoreCase(name)) return; // the first line is the item's own; later ones belong to an ability
		out.add(new Stat(name.equals("Bonus Attack Speed") ? "Attack Speed" : name, value, RED.contains(key)));
	}

	private static int rank(String name) {
		int i = FIRST.indexOf(name.toLowerCase(Locale.ROOT));
		return i < 0 ? FIRST.size() : i;
	}

	// ---- pets and menu hints ----------------------------------------------------------------------

	private static final Pattern PET = Pattern.compile("\\[Lvl (\\d+)]\\s+(.+)$");

	public record Pet(String name, int level) {}

	/** "[Lvl 100] Scatha ✦" is Scatha, level 100; null when the name is not a pet's. */
	public static Pet pet(String shownName) {
		if (shownName == null) return null;
		Matcher m = PET.matcher(shownName.trim());
		if (!m.find()) return null;
		String n = m.group(2).trim();
		int end = n.length();
		while (end > 0 && !Character.isLetterOrDigit(n.charAt(end - 1)) && n.charAt(end - 1) != ')') end--;
		return end == 0 ? null : new Pet(n.substring(0, end).trim(), Integer.parseInt(m.group(1)));
	}

	/** Whether this pets menu entry is the pet that is out now: its tooltip offers to despawn it. */
	public static boolean isActivePet(List<String> lore) {
		if (lore != null) for (String l : lore) if (l.toLowerCase(Locale.ROOT).contains("click to despawn")) return true;
		return false;
	}

	private static final Pattern MENU_HINT = Pattern.compile("(?i)^(?:(?:shift|left|right|middle|drop)[ -]?)*(?:click|key)\\b.* to .*$");

	/** "Click to summon!", "Right-click to unequip!": lines about the menu the item was in, which a card must not repeat. */
	public static boolean isMenuHint(String line) {
		return line != null && MENU_HINT.matcher(line.trim()).matches();
	}

	/** Which tooltip lines of an item copied from a menu to keep: no menu hints, and no blank lines left doubled or at the end. */
	public static List<Integer> keptLines(List<String> lines) {
		List<Integer> keep = new ArrayList<>();
		boolean blank = true;
		for (int i = 0; i < lines.size(); i++) {
			if (isMenuHint(lines.get(i))) continue;
			boolean b = lines.get(i).isBlank();
			if (b && blank) continue;
			keep.add(i);
			blank = b;
		}
		while (!keep.isEmpty() && lines.get(keep.getLast()).isBlank()) keep.removeLast();
		return keep;
	}
}
