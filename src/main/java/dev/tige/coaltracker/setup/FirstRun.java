package dev.tige.coaltracker.setup;

import dev.tige.coaltracker.gui.Pages.Group;
import dev.tige.coaltracker.toasts.ToastKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * First-run setup (UX1, 3.111.0, Tige's pick of 2026-12-07): which skills the player plays. Pure and
 * tested; the setup page and the code that hides things read it. A hidden skill is only hidden:
 * its trackers keep running and its sessions are still saved.
 */
public final class FirstRun {
	private FirstRun() {}

	/** The setup's steps, in order. */
	public static final List<String> STEPS = List.of("Skills", "HUD", "Prices");

	/** Every skill section the player can pick, in sidebar order. */
	public static List<Group> skills() {
		List<Group> out = new ArrayList<>();
		for (Group g : Group.values()) if (g.skill) out.add(g);
		return out;
	}

	/** True when {@code g} is a skill the player chose not to see. Non-skill groups are never hidden, except the Forge with Mining. */
	public static boolean hidden(Set<String> hiddenSkills, Group g) {
		if (g == null || hiddenSkills == null || hiddenSkills.isEmpty()) return false;
		if (g == Group.FORGE) return hiddenSkills.contains(Group.MINING.name());
		return g.skill && hiddenSkills.contains(g.name());
	}

	/** Ticks or unticks a skill. The last shown skill cannot be hidden (nothing would be left to show); returns false then. */
	public static boolean flip(Set<String> hiddenSkills, Group g) {
		if (!g.skill) return false;
		if (hiddenSkills.remove(g.name())) return true;
		if (shownCount(hiddenSkills) <= 1) return false;
		hiddenSkills.add(g.name());
		return true;
	}

	/** How many skills are still shown. */
	public static int shownCount(Set<String> hiddenSkills) {
		int n = 0;
		for (Group g : skills()) if (!hidden(hiddenSkills, g)) n++;
		return n;
	}

	/** The skill a notice belongs to, or null for notices of no skill (cookie, prices, goals ...). */
	public static Group skillOf(ToastKind kind) {
		return switch (kind) {
			case ABILITY, FUEL, FORGE, BREAKS -> Group.MINING;
			case FISHING -> Group.FISHING;
			default -> null;
		};
	}

	/** False when the notice belongs to a hidden skill. */
	public static boolean noticeShown(Set<String> hiddenSkills, ToastKind kind) {
		return !hidden(hiddenSkills, skillOf(kind));
	}

	/** The step after {@code step}, or -1 when {@code step} was the last one (Finish). */
	public static int next(int step) {
		return step + 1 < STEPS.size() ? step + 1 : -1;
	}

	/** States for {@code Row.Stepper}: 0 finished, 1 the current step, 2 ahead. */
	public static int[] stepStates(int step) {
		int[] s = new int[STEPS.size()];
		for (int i = 0; i < s.length; i++) s[i] = i < step ? 0 : i == step ? 1 : 2;
		return s;
	}
}
