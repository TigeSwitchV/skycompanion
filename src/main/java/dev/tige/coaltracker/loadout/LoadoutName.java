package dev.tige.coaltracker.loadout;

import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.gear.GearCheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Decides which loadout the player wears now (idea G35, 3.84.0, Tige's choice "both, loadout name
 * first"). Pure logic, unit tested.
 * <ol>
 * <li>Hypixel's loadout name, when the mod has read it (swap chat line or the /loadout menu) and the
 * armor worn now is still the armor worn when it was read. Changing armor by hand makes it stale.</li>
 * <li>Otherwise the Wrong Gear set saved for this skill that matches what is worn exactly
 * (ignoring the held tool), named "Mining gear 1" and so on.</li>
 * <li>Otherwise unknown (null): nothing is guessed.</li>
 * </ol>
 */
public final class LoadoutName {
	private LoadoutName() {}

	public static final List<String> ARMOR = List.of(GearCheck.HELMET, GearCheck.CHESTPLATE, GearCheck.LEGGINGS, GearCheck.BOOTS);

	/** Where the name came from. */
	public enum Source { HYPIXEL, GEAR }

	public record Pick(String name, Source source) {}

	/** The armor ids of what is worn, in {@link #ARMOR} order ("" for an empty or unknown slot). */
	public static List<String> armorIds(Map<String, GearCheck.Piece> worn) {
		List<String> out = new ArrayList<>();
		for (String slot : ARMOR) {
			GearCheck.Piece p = worn == null ? null : worn.get(slot);
			out.add(p == null || p.id() == null ? "" : p.id());
		}
		return out;
	}

	/** Whether the remembered Hypixel loadout still fits: same armor as when it was read (no armor recorded = fits). */
	public static boolean stillWorn(List<String> armorWhenRead, Map<String, GearCheck.Piece> worn) {
		if (armorWhenRead == null || armorWhenRead.isEmpty()) return true;
		List<String> now = armorIds(worn);
		for (int i = 0; i < ARMOR.size() && i < armorWhenRead.size(); i++)
			if (!armorWhenRead.get(i).equalsIgnoreCase(now.get(i))) return false;
		return true;
	}

	public static String gearName(Activity skill, int index) {
		return skill.label + " gear " + (index + 1);
	}

	/**
	 * The loadout worn now, or null. {@code hypixel} is the last read Hypixel name (null if none),
	 * {@code armorWhenRead} the armor at that moment, {@code saved} the skill's Wrong Gear sets.
	 */
	public static Pick pick(String hypixel, List<String> armorWhenRead, Map<String, GearCheck.Piece> worn,
			Activity skill, List<GearCheck.Saved> saved) {
		if (hypixel != null && !hypixel.isBlank() && stillWorn(armorWhenRead, worn)) return new Pick(hypixel, Source.HYPIXEL);
		if (skill != null && saved != null && worn != null) {
			for (int i = 0; i < saved.size(); i++) {
				if (!coversArmor(saved.get(i), worn)) continue;
				if (GearCheck.check(skill, worn, List.of(saved.get(i)), false).isEmpty()) return new Pick(gearName(skill, i), Source.GEAR);
			}
		}
		return null;
	}

	/** A set only names the gear if it saved the armor and the armor is known now: no match on nothing. */
	private static boolean coversArmor(GearCheck.Saved s, Map<String, GearCheck.Piece> worn) {
		for (String slot : ARMOR) if (s.pieces().get(slot) == null || worn.get(slot) == null) return false;
		return true;
	}
}
