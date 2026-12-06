package dev.tige.coaltracker.gear;

import dev.tige.coaltracker.data.Activity;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Decides whether what the player wears fits a skill (3.17.0, idea G21). Tige's choice of
 * 2026-11-27: the gear saved for that skill when there is some, otherwise the automatic rule
 * (an item whose lore stats only boost another skill, or a pet from another skill's list).
 * Pure logic: no game classes, so it is unit tested.
 */
public final class GearCheck {
	private GearCheck() {}

	public static final String HELMET = "helmet", CHESTPLATE = "chestplate", LEGGINGS = "leggings", BOOTS = "boots",
			PET = "pet", TOOL = "tool", NECKLACE = "necklace", CLOAK = "cloak", BELT = "belt", GLOVES = "gloves";
	/** Every slot, in the order warnings and lists name them. */
	public static final List<String> SLOTS = List.of(HELMET, CHESTPLATE, LEGGINGS, BOOTS, PET, NECKLACE, CLOAK, BELT, GLOVES, TOOL);

	/**
	 * One worn thing. {@code id} is the SkyBlock id (pets: the pet's name), "" for an empty slot.
	 * {@code skills} are the skills its lore stats boost (pets: from the built-in list).
	 */
	public record Piece(String id, String name, Set<Activity> skills) {
		public static Piece empty() { return new Piece("", "nothing", EnumSet.noneOf(Activity.class)); }

		public boolean isEmpty() { return id == null || id.isEmpty(); }
	}

	/** A saved set: slot -> {id, name}. Only slots that were known when it was saved. */
	public record Saved(Map<String, Piece> pieces) {}

	/** One thing that does not fit. {@code key} identifies it so the same problem is only warned about once. */
	public record Problem(String key, String text) {}

	/**
	 * What does not fit skill {@code skill}. With saved sets, compares with the closest one (fewest
	 * differences) and names each differing slot; without, applies the automatic rule.
	 * {@code checkTool} is false after the first check of a session, so swapping to a travel item
	 * while the clock still runs is not a warning.
	 */
	public static List<Problem> check(Activity skill, Map<String, Piece> now, List<Saved> saved, boolean checkTool) {
		if (saved != null && !saved.isEmpty()) return againstSaved(now, closest(now, saved, checkTool), checkTool);
		return automatic(skill, now, checkTool);
	}

	/**
	 * Loadout awareness (idea G35, 3.84.0): with loadouts marked as right for a skill and Hypixel's
	 * loadout name known, the name is checked instead of every piece. Returns no problems when the
	 * name is one of them, one problem when it is not, and null when the name check does not apply
	 * (nothing marked, or the name is not known) so the piece check runs.
	 */
	public static List<Problem> checkLoadout(String hypixelName, List<String> expected) {
		if (hypixelName == null || hypixelName.isBlank() || expected == null || expected.isEmpty()) return null;
		for (String e : expected) if (e.equalsIgnoreCase(hypixelName)) return List.of();
		return List.of(new Problem("loadout:" + hypixelName, "loadout " + hypixelName + " §7(expected: " + String.join(" or ", expected) + ")"));
	}

	static Saved closest(Map<String, Piece> now, List<Saved> saved, boolean checkTool) {
		Saved best = null;
		int bestDiff = Integer.MAX_VALUE;
		for (Saved s : saved) {
			int d = againstSaved(now, s, checkTool).size();
			if (d < bestDiff) {
				bestDiff = d;
				best = s;
			}
		}
		return best;
	}

	static List<Problem> againstSaved(Map<String, Piece> now, Saved set, boolean checkTool) {
		List<Problem> out = new ArrayList<>();
		for (String slot : SLOTS) {
			if (slot.equals(TOOL) && !checkTool) continue;
			Piece want = set.pieces().get(slot);
			Piece have = now.get(slot);
			if (want == null || have == null) continue; // not saved, or not known right now
			if (slot.equals(TOOL) && want.isEmpty()) continue;
			if (sameId(want.id(), have.id())) continue;
			String what = slot.equals(PET) ? (have.isEmpty() ? "no pet" : "pet " + have.name())
					: have.isEmpty() ? "no " + slot : have.name();
			String saved = slot.equals(PET) && !want.isEmpty() ? "pet " + want.name() : want.isEmpty() ? "nothing" : want.name();
			out.add(new Problem(slot + ":" + have.id(), what + " §7(saved: " + saved + ")"));
		}
		return out;
	}

	static List<Problem> automatic(Activity skill, Map<String, Piece> now, boolean checkTool) {
		List<Problem> out = new ArrayList<>();
		for (String slot : SLOTS) {
			if (slot.equals(TOOL) && !checkTool) continue;
			Piece have = now.get(slot);
			if (have == null || have.isEmpty() || have.skills().isEmpty() || have.skills().contains(skill)) continue;
			Activity other = have.skills().iterator().next();
			String what = slot.equals(PET) ? "pet " + have.name() : have.name();
			out.add(new Problem(slot + ":" + have.id(), what + " §7(" + other.label.toLowerCase() + (slot.equals(PET) ? " pet)" : " gear)")));
		}
		return out;
	}

	private static boolean sameId(String a, String b) {
		return (a == null ? "" : a).equalsIgnoreCase(b == null ? "" : b);
	}

	/** The chat warning for these problems. */
	public static String chatLine(Activity skill, List<Problem> problems) {
		StringBuilder sb = new StringBuilder("§cWrong gear for ").append(skill.label).append(": §f");
		for (int i = 0; i < problems.size(); i++) {
			if (i > 0) sb.append("§f, ");
			sb.append(problems.get(i).text());
		}
		return sb.toString();
	}
}
