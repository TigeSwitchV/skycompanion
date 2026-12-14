package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Pages.Actions;
import dev.tige.coaltracker.gui.Pages.Group;
import dev.tige.coaltracker.gui.Pages.Page;
import dev.tige.coaltracker.setup.FirstRun;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static dev.tige.coaltracker.gui.Pages.labels;
import static dev.tige.coaltracker.gui.Pages.saving;

/**
 * The first-run setup page (UX1, 3.111.0, Tige's pick of 2026-12-07): three short steps, skills you play,
 * your HUD and how items are priced. Every choice saves at once and is the same setting as in the
 * Settings tabs, so Skip leaves everything as it was. The dashboard opens here until it is finished
 * or skipped; Settings > General and /skycompanion setup open it again.
 */
final class SetupPages {
	private SetupPages() {}

	/** The step on screen (0 skills, 1 HUD, 2 prices). Kept while the HUD editor is open in between. */
	static int step = 0;
	/** Shown under the skill switches after trying to hide the last shown skill. */
	private static String skillWarning = "";

	/** Opens the setup on its first step. */
	static void open(Actions actions) {
		step = 0;
		skillWarning = "";
		actions.openPage(Page.SETUP);
	}

	static List<Row> setup(Actions actions) {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Stepper(FirstRun.STEPS, FirstRun.stepStates(step), step, i -> go(actions, i)));
		List<Row.Button> nav = new ArrayList<>();
		if (step > 0) nav.add(new Row.Button("Back", () -> go(actions, step - 1)));
		int next = FirstRun.next(step);
		nav.add(next < 0 ? new Row.Button("Finish", () -> finish(actions)) : new Row.Button("Next", () -> go(actions, next)));
		if (!cfg.setupDone) nav.add(new Row.Button("Skip for now", () -> finish(actions)));
		rows.add(new Row.Buttons(nav));
		switch (step) {
			case 1 -> hud(rows, actions);
			case 2 -> prices(rows, cfg);
			default -> skills(rows, cfg, actions);
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Note("Every choice saves right away and is the same setting as in Settings. Run this again any time from Settings > General or /skycompanion setup.", Theme.MUTED));
		return rows;
	}

	/** Shows another step from its top (opening the page again resets the scroll). */
	private static void go(Actions actions, int to) {
		step = Math.max(0, Math.min(FirstRun.STEPS.size() - 1, to));
		actions.openPage(Page.SETUP);
	}

	private static void skills(List<Row> rows, Config cfg, Actions actions) {
		rows.add(new Row.Title("Which skills do you play?"));
		rows.add(new Row.Note("Untick the ones you don't. Their pages, HUD cards and notices are hidden. They are still tracked, so nothing is missing if you tick one again later.", Theme.MUTED));
		for (Group g : FirstRun.skills()) {
			boolean on = !FirstRun.hidden(cfg.hiddenSkills, g);
			rows.add(new Row.Toggle(g.title, on, saving(() -> {
				skillWarning = FirstRun.flip(cfg.hiddenSkills, g) ? "" : "Keep at least one skill.";
				Group picked = Pages.skillFilter();
				if (picked == null && !"ALL".equalsIgnoreCase(cfg.menuSkill)) cfg.menuSkill = "ALL"; // the picked skill was hidden
				actions.lookChanged();
			})));
		}
		rows.add(new Row.Note(skillWarning.isEmpty() ? "The Forge pages show with Mining." : skillWarning, skillWarning.isEmpty() ? Theme.MUTED : Theme.BAD));
		// RL3 (4.0.0-beta.19): friends decide whether to trust the mod before they set it up.
		rows.add(new Row.Gap());
		rows.add(new Row.Note("SkyCompanion only watches the game: it never plays for you, clicks in menus or sends things to Hypixel for you.", Theme.MUTED));
		rows.add(new Row.Buttons(List.of(new Row.Button("What SkyCompanion never does", () -> actions.openPage(Page.RULES)))));
	}

	private static void hud(List<Row> rows, Actions actions) {
		Config cfg = Mod.cfg;
		rows.add(new Row.Title("Your HUD"));
		rows.add(new Row.Dropdown("HUD style", List.of("Cards", "Classic"), cfg.hudStyle == Config.HudStyle.CARDS ? 0 : 1, saving(i -> {
			Config.HudStyle style = i == 0 ? Config.HudStyle.CARDS : Config.HudStyle.CLASSIC;
			if (style == cfg.hudStyle) return;
			cfg.hudStyle = style;
			actions.lookChanged();
		})));
		rows.add(new Row.Note("Cards: rounded cards with a graph. Classic: plain text lines.", Theme.MUTED));
		rows.add(new Row.Note("Which cards are on. A skill's card only shows while you do that skill.", Theme.MUTED));
		rows.addAll(SystemPages.hudElementRows(null));
		rows.add(new Row.Buttons(List.of(new Row.Button("Move cards (HUD editor)", actions::openHudEditor))));
		rows.add(new Row.Note("Drag cards where you want them, then press M to come back to this setup.", Theme.MUTED));
	}

	private static void prices(List<Row> rows, Config cfg) {
		rows.add(new Row.Title("How are items priced?"));
		rows.add(new Row.Dropdown("Selling method", labels(PriceMode.values(), Mod::priceLabel), cfg.priceMode.ordinal(), saving(i ->
				cfg.priceMode = PriceMode.values()[i])));
		rows.add(new Row.Note("Bazaar instasell: what you get selling at once (safe, a bit lower). Bazaar sell offer: what you get if you list and wait (higher, slower). NPC: the fixed NPC price.", Theme.MUTED));
		rows.add(new Row.Note("Coins per hour, profit and goals all use this. Bazaar tax and per-item choices are under Settings > Prices.", Theme.MUTED));
	}

	private static void finish(Actions actions) {
		Mod.cfg.setupDone = true;
		Mod.cfg.save();
		step = 0;
		skillWarning = "";
		actions.openPage(Page.HOME);
	}

	/** One line for Settings > General: which skills are shown. */
	static String skillsSummary(Set<String> hidden) {
		List<String> shown = new ArrayList<>(), off = new ArrayList<>();
		for (Group g : FirstRun.skills()) (FirstRun.hidden(hidden, g) ? off : shown).add(g.title);
		if (off.isEmpty()) return "Every skill is shown. The setup can hide the ones you don't play.";
		return "Shown: " + String.join(", ", shown) + ". Hidden (still tracked): " + String.join(", ", off) + ".";
	}
}
