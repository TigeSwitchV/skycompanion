package dev.tige.coaltracker.hud;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.Mod;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The HUD must read exactly as it did in 1.3.x. */
class HudTextTest {
	@Test
	void sessionHudLinesMatchTheOriginalLayout() {
		Mod.cfg = new Config();
		Mod.cfg.priceMode = Config.PriceMode.NPC;
		Mod.TRACKER.reset();
		Mod.TRACKER.paused = false;
		Mod.TRACKER.session.units[0] = 16_000;
		Mod.TRACKER.session.units[1] = 576;
		Mod.TRACKER.session.coins = 16_576;
		Mod.TRACKER.session.activeMs = 1_800_000;

		List<String> lines = HudText.summary();
		assertEquals(List.of(
				"§6§lCoal Tracker §a[Session] §7(idle)",
				"§7Coal/hr: §f32.0k §8(16.0k)",
				"§7Hard Stone/hr: §71.2k §8(576)",
				"§7Coins/hr: §633.2k",
				"§7Coins: §616.6k §8| §7Time: §f0:30:00",
				"§7Prices: NPC",
				"§7 Coal: 1.00 each (NPC)",
				"§7 Hard Stone: 1.00 each (NPC)"), lines);
		Mod.TRACKER.reset();
	}

	@Test
	void bazaarModeWarnsWhenPricesHaveNotLoaded() {
		Mod.cfg = new Config();
		List<String> lines = HudText.summary();
		assertEquals("§7Prices: Bazaar instasell §c(not loaded, using NPC)", lines.get(5));
	}

	@Test
	void hollowsOnlyIsTheDefaultAndGatesTracking() {
		Mod.cfg = new Config();
		assertTrue(Mod.cfg.hollowsOnly);
		assertEquals(30, Mod.cfg.idleSeconds);
		assertFalse(Mod.shouldRun()); // not in the Crystal Hollows in a test
	}

	@Test
	void onlyTheTopTwoDropsAreNamedAndTheRestIsMisc() {
		Mod.cfg = new Config();
		Mod.cfg.priceMode = Config.PriceMode.NPC;
		Mod.TRACKER.reset();
		Mod.TRACKER.paused = false;
		int coal = dev.tige.coaltracker.data.MaterialRegistry.byKey("COAL").index, stone = dev.tige.coaltracker.data.MaterialRegistry.byKey("HARD_STONE").index;
		int mithril = dev.tige.coaltracker.data.MaterialRegistry.byKey("MITHRIL").index, iron = dev.tige.coaltracker.data.MaterialRegistry.byKey("IRON").index;
		assertEquals(8, HudText.summary().size()); // nothing collected: Coal and Hard Stone, as before

		var s = Mod.TRACKER.session;
		s.activeMs = 3_600_000;
		s.units[coal] = 10_000;   s.coinsByMaterial[coal] = 30_000;
		s.units[stone] = 50_000;  s.coinsByMaterial[stone] = 5_000;
		s.units[mithril] = 2_000; s.coinsByMaterial[mithril] = 16_000;
		s.units[iron] = 300;      s.coinsByMaterial[iron] = 900;
		s.coins = 51_900;
		Mod.TRACKER.onStashTotal(100);
		Mod.TRACKER.onStashTotal(1_600);
		List<String> lines = HudText.summary();
		assertEquals(List.of(
				"§6§lCoal Tracker §a[Session] §7(idle)",
				"§7Coal/hr: §f10.0k §8(10.0k)",
				lines.get(2),
				"§7Misc/hr: §f50.3k §8(50.3k)",
				"§7Stash: §e+1.5k unresolved §8(/viewstash material)",
				"§7Coins/hr: §651.9k",
				"§7Coins: §651.9k §8| §7Time: §f1:00:00",
				"§7Prices: NPC",
				"§7 Coal: 1.00 each (NPC)",
				"§7 Mithril: 8.00 each (NPC)"), lines);
		assertTrue(lines.get(2).startsWith("§7Mithril/hr: ") && lines.get(2).endsWith("2.0k §8(2.0k)"));
		// The collection element follows the same rule, and so does the dashboard (header, two drops, Misc).
		assertEquals(4, HudText.collection().size() - 1);
		assertEquals(4, dev.tige.coaltracker.gui.Pages.build(dev.tige.coaltracker.gui.Pages.Page.OVERVIEW, () -> { }).stream()
				.filter(r -> r instanceof dev.tige.coaltracker.gui.Row.Table).count());
		Mod.TRACKER.reset();
	}

	@Test
	void separateElementsShowTheirOwnSlice() {
		Mod.cfg = new Config();
		Mod.cfg.priceMode = Config.PriceMode.NPC;
		Mod.TRACKER.reset();
		Mod.TRACKER.paused = false;
		Mod.TRACKER.session.units[0] = 16_000;
		Mod.TRACKER.session.units[1] = 4_000;
		Mod.TRACKER.session.coins = 20_000;
		Mod.TRACKER.session.coinsByMaterial[0] = 16_000;
		Mod.TRACKER.session.coinsByMaterial[1] = 4_000;
		Mod.TRACKER.session.activeMs = 1_800_000;
		assertEquals(List.of("§6§lCollection §a[Session]", "§7Coal/hr: §f32.0k §8(16.0k)", "§7Hard Stone/hr: §78.0k §8(4.0k)"),
				HudText.collection());
		assertEquals(List.of("§6§lProfit §a[Session]", "§7Coins/hr: §640.0k", "§7Coins: §620.0k", "§7Prices: NPC"), HudText.profit());
		Mod.TRACKER.addExpense(5_000);
		assertEquals("§7Profit: §615.0k §8(§630.0k/hr§8) §7after §c5.0k §7spent", HudText.profit().get(3));
		assertEquals(List.of("§7Time: §f0:30:00 §7(idle)"), HudText.timer());
		assertEquals(List.of("§6§lMining Stats §a[Session]", "§7Items/hr: §f40.0k §8(20.0k)", "§7Top earner: §fCoal §616.0k §8(80%)"),
				HudText.stats_());
		Mod.TRACKER.reset();
		Mod.TRACKER.lifetime.clear();
	}

	@Test
	void trackerElementKeepsItsOldPositionAndOthersStartHidden() {
		Mod.cfg = new Config();
		Mod.cfg.hudX = 37;
		Mod.cfg.hudY = 51;
		HudPlacement p = HudManager.placement(HudManager.SUMMARY);
		assertEquals(37, p.x);
		assertEquals(51, p.y);
		assertTrue(p.visible);
		for (HudElement e : HudManager.ELEMENTS) {
			if (e == HudManager.SUMMARY || e == HudManager.COOLDOWN || e.id.equals("fishing") || e.id.equals("foraging") || e.id.equals("slayer") || e.id.equals("dungeons") || e.id.equals("diana") || e.id.equals("chests") || e == HudManager.DAILIES || e == HudManager.BUFFS || e == HudManager.SPOTIFY || e == HudManager.MAYOR || e == HudManager.SERVER || e == HudManager.TOASTS) continue;
			assertFalse(HudManager.placement(e).visible);
		}
		assertTrue(HudManager.placement(HudManager.byId("fishing")).visible); // only has lines in a fishing session (2.23.0)
		assertTrue(HudManager.placement(HudManager.byId("foraging")).visible); // only has lines in a foraging session; Tige asked for the card (3.14.0)
		assertTrue(HudManager.placement(HudManager.byId("slayer")).visible); // only has lines in a slayer session; Tige asked for the card (3.36.0)
		assertTrue(HudManager.placement(HudManager.byId("dungeons")).visible); // only in the Dungeon Hub during a dungeons session; Tige asked for the card (3.37.0)
		assertTrue(HudManager.placement(HudManager.byId("diana")).visible); // only has lines in a Diana session (3.50.0)
		assertTrue(HudManager.placement(HudManager.COOLDOWN).visible); // Tige asked for it on (2.22.0)
		assertTrue(HudManager.placement(HudManager.TOASTS).visible); // toasts only draw while a notice shows (V2, 3.44.0)
		assertTrue(HudManager.placement(HudManager.DAILIES).visible); // Tige asked for a HUD card (3.7.0)
		assertTrue(HudManager.placement(HudManager.BUFFS).visible); // part of the G6 plan Tige approved (3.11.0)
		assertTrue(HudManager.placement(HudManager.SPOTIFY).visible); // Tige's widget; empty until a song plays (3.22.0)
		assertTrue(HudManager.placement(HudManager.MAYOR).visible); // Tige kept it on, private island only (3.42.0)
		assertTrue(HudManager.placement(HudManager.SERVER).visible); // Tige asked for it (3.60.0)
		HudManager.moveTo(HudManager.SUMMARY, 10, 20);
		assertEquals(10, Mod.cfg.hudX); // older versions still find the tracker where it was put
		assertEquals(20, Mod.cfg.hudY);
		HudManager.reset(HudManager.SUMMARY);
		assertEquals(4, HudManager.placement(HudManager.SUMMARY).x);
		Mod.cfg = new Config();
	}

	@Test
	void draggingSnapsToEdgesCentreAndOtherElements() {
		int[] none = {};
		assertEquals(2, HudLayout.snap(5, 100, 400, none, 5));          // left edge
		assertEquals(298, HudLayout.snap(301, 100, 400, none, 5));      // right edge
		assertEquals(150, HudLayout.snap(147, 100, 400, none, 5));      // centre
		assertEquals(60, HudLayout.snap(60, 100, 400, none, 5));        // nothing near
		assertEquals(210, HudLayout.snap(207, 100, 400, new int[]{210}, 5)); // start lines up with another element
		assertEquals(110, HudLayout.snap(113, 100, 400, new int[]{210}, 5)); // end meets another element
		assertEquals(207, HudLayout.snap(207, 100, 400, new int[]{210}, 0)); // Shift: no snapping
		assertEquals(298, HudLayout.snap(900, 100, 400, none, 5));      // never off screen
		assertEquals(2, HudLayout.snap(-50, 100, 400, none, 0));
		assertEquals(2, HudLayout.clamp(50, 500, 400));                 // too big to fit: pinned to the start
	}

	@Test
	void snapGuidesSayWhichLineWon() {
		int[] none = {};
		assertEquals(new HudLayout.Snap(2, 2), HudLayout.snapGuided(5, 100, 400, none, none, 5));        // left margin line
		assertEquals(new HudLayout.Snap(298, 398), HudLayout.snapGuided(301, 100, 400, none, none, 5));  // right margin line
		assertEquals(new HudLayout.Snap(150, 200), HudLayout.snapGuided(147, 100, 400, none, none, 5));  // screen centre
		assertEquals(new HudLayout.Snap(110, 210), HudLayout.snapGuided(113, 100, 400, new int[]{210}, none, 5)); // end meets another edge
		assertEquals(new HudLayout.Snap(70, 120), HudLayout.snapGuided(68, 100, 400, none, new int[]{120}, 5));  // centres line up
		assertEquals(new HudLayout.Snap(60, HudLayout.NO_LINE), HudLayout.snapGuided(60, 100, 400, none, none, 5));
		assertEquals(new HudLayout.Snap(207, HudLayout.NO_LINE), HudLayout.snapGuided(207, 100, 400, new int[]{210}, none, 0)); // Shift
		assertEquals(HudLayout.NO_LINE, HudLayout.snapGuided(320, 100, 400, new int[]{420}, none, 5).line()); // guide off screen: clamped, no line
	}

	@Test
	void arrowNudgeStaysOnScreen() {
		assertEquals(51, HudLayout.nudge(50, 1, 100, 400));
		assertEquals(40, HudLayout.nudge(50, -10, 100, 400));
		assertEquals(2, HudLayout.nudge(5, -10, 100, 400));
		assertEquals(298, HudLayout.nudge(295, 10, 100, 400));
	}

	@Test
	void scaleStaysInRange() {
		assertEquals(0.5f, HudLayout.clampScale(0.1f));
		assertEquals(3f, HudLayout.clampScale(9f));
		assertEquals(1.25f, HudLayout.clampScale(1.26f));
		assertEquals(1f, HudLayout.clampScale(Float.NaN));
	}
}
