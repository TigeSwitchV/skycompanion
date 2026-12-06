package dev.tige.coaltracker.utilities;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Pages;
import dev.tige.coaltracker.gui.Row;
import dev.tige.coaltracker.hud.HudText;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lines here are copied from Tige's capture of 2026-11-14 17:04. */
class MiningUtilsTest {
	@Test
	void abilityFollowsTheChatLinesFromTheCapture() {
		MiningUtils u = new MiningUtils();
		int[] learned = {0};
		u.onCooldownLearned = () -> learned[0]++;
		long t0 = 1_000_000;
		assertEquals(MiningUtils.Ability.UNKNOWN, u.ability());
		u.onChat("You used your Maniac Miner Pickaxe Ability!", t0);
		assertEquals("Maniac Miner", u.abilityName());
		assertEquals(MiningUtils.Ability.ACTIVE, u.ability());
		assertEquals(-1, u.abilitySecondsLeft(t0)); // no cooldown known yet
		u.onChat("Your Pickaxe ability is on cooldown for 58s.", t0 + 19_500);
		assertEquals(58, u.abilitySecondsLeft(t0 + 19_500));
		assertEquals(MiningUtils.Ability.ACTIVE, u.ability());
		u.onChat("Your Maniac Miner has expired!", t0 + 36_400);
		assertEquals(MiningUtils.Ability.COOLDOWN, u.ability());
		assertEquals(42, u.abilitySecondsLeft(t0 + 36_400));
		u.onChat("Maniac Miner is now available!", t0 + 80_000);
		assertEquals(MiningUtils.Ability.READY, u.ability());
		assertEquals(0, u.abilitySecondsLeft(t0 + 80_000));
		assertEquals(80_000, u.learnedCooldownMs);
		assertEquals(1, learned[0]);
		assertEquals(List.of("Maniac Miner is ready."), u.drainNotices());
		assertTrue(u.drainNotices().isEmpty());

		// Second use: the measured cooldown gives an estimate straight away.
		u.onChat("You used your Maniac Miner Pickaxe Ability!", t0 + 100_000);
		assertEquals(80, u.abilitySecondsLeft(t0 + 100_000));
		assertTrue(u.readyAtEstimated());
		u.tick(t0 + 200_000); // an estimate alone never flips it to ready
		assertEquals(MiningUtils.Ability.ACTIVE, u.ability());
		u.onChat("Your Pickaxe ability is on cooldown for 5s.", t0 + 170_000);
		u.tick(t0 + 176_000); // Hypixel's own number does
		assertEquals(MiningUtils.Ability.READY, u.ability());

		// Unrelated "now available" and "expired" lines are ignored.
		u.onChat("Your Booster Cookie has expired!", t0 + 300_000);
		u.onChat("Some Shop Item is now available!", t0 + 300_000);
		assertEquals(MiningUtils.Ability.READY, u.ability());
		assertEquals("Maniac Miner", u.abilityName());
	}

	@Test
	void fuelCountersAndTabLines() {
		MiningUtils u = new MiningUtils();
		assertEquals(-1, u.fuelFraction(), 1e-9);
		u.onActionBar("97,045/100k Drill Fuel     839");
		assertEquals(97_045, u.fuel(), 1e-9);
		assertEquals(0.97045, u.fuelFraction(), 1e-9);
		u.onActionBar("862     123/123"); // not fuel
		assertEquals(97_045, u.fuel(), 1e-9);
		u.onActionBar("9,000/100k Drill Fuel");
		u.onActionBar("8,990/100k Drill Fuel");
		assertEquals(List.of("Drill fuel is low: 9.0k of 100.0k left."), u.drainNotices()); // warned once

		u.onChat("You uncovered a treasure chest!", 0);
		u.onChat("COMPACT! You found an Enchanted Hard Stone!", 0);
		u.onChat("COMPACT! You found an Enchanted Coal!", 0);
		assertEquals(1, u.treasureChests());
		assertEquals(2, u.compactProcs());
		u.newSession();
		assertEquals(0, u.compactProcs());

		List<String> tab = List.of("Stats:", "7) EMPTY", "Active Effects: (36)", "Maniac Miner: Available", "Players (19)", "Pristine: 5",
				"Mining Fortune: 1708", "Mining Speed: 8174", "1) Refined Diamond: Ready!", "Gems: 990", "Celestial Mason Jar I: 11h",
				"Lushlilac IV: 5d", "Server: mini92AU", "[Lvl 100] Scatha", "Forges:", "Rockfall: in 30m ", "Area: Crystal Hollows", "Pickaxe Ability:");
		u.onTabLines(tab, 0);
		assertEquals("8174", u.tabStats().get("Mining Speed"));
		assertEquals("1708", u.tabStats().get("Mining Fortune"));
		assertEquals("5", u.tabStats().get("Pristine"));
		assertEquals(List.of("Refined Diamond"), u.forgeReady());
		assertEquals(List.of(new MiningUtils.Timer("Celestial Mason Jar I", "11h"), new MiningUtils.Timer("Lushlilac IV", "5d"),
				new MiningUtils.Timer("Rockfall", "in 30m")), u.timers());
		assertEquals(MiningUtils.Ability.READY, u.ability());
		assertEquals("Maniac Miner", u.abilityName());
		assertEquals(List.of("Maniac Miner is ready."), u.drainNotices()); // the forge item was already ready when first seen: no notice

		u.onTabLines(List.of("1) Refined Diamond: Ready!", "2) Fuel Tank: Ready!"), 0);
		assertEquals(List.of("Forge: Fuel Tank is ready to collect."), u.drainNotices());
		u.onTabLines(List.of(), 0); // tab list not loaded: nothing forgotten
		assertEquals(2, u.forgeReady().size());
	}

	@Test
	void hudLineAndPageShowTheSharedState() {
		Mod.cfg = new Config();
		assertTrue(HudText.abilityLine(0).endsWith("not seen yet") || HudText.abilityLine(0).contains(":"));
		List<Row> rows = Pages.build(Pages.Page.UTILITIES, () -> { });
		assertTrue(rows.stream().anyMatch(r -> r instanceof Row.Title t && t.text().equals("Pickaxe ability")));
		// 3.78.0: the notices moved to Settings > Notifications; the page links there.
		assertTrue(rows.stream().anyMatch(r -> r instanceof Row.Buttons b && b.buttons().get(0).label().startsWith("Settings: ")));
		// 3.81.0: one Off / Toast / Toast + chat row per kind, kept in step with the old switch.
		Row.Dropdown first = (Row.Dropdown) dev.tige.coaltracker.gui.SystemPages.settingsNotices().stream()
				.filter(r -> r instanceof Row.Dropdown d && d.label().equals("Pickaxe ability ready")).findFirst().orElseThrow();
		assertEquals("Toast", first.value());
		first.choose().accept(0);
		assertEquals(false, Mod.cfg.notifyAbility);
		assertTrue(Mod.cfg.noticesOff.contains("ABILITY"));
		first.choose().accept(2);
		assertEquals(true, Mod.cfg.notifyAbility);
		assertEquals(true, dev.tige.coaltracker.toasts.Toasts.alsoChat(dev.tige.coaltracker.toasts.ToastKind.ABILITY));
		Mod.cfg = new Config();
	}
}
