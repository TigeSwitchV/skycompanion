package dev.tige.coaltracker.hud;

import com.google.gson.Gson;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudLayoutsTest {
	@Test
	void liveLayoutFollowsTheRunningActivity() {
		assertEquals("anywhere", HudLayouts.liveKey(true, null));
		assertEquals("mining", HudLayouts.liveKey(true, Activity.MINING));
		assertEquals("fishing", HudLayouts.liveKey(true, Activity.FISHING));
		assertEquals("foraging", HudLayouts.liveKey(true, Activity.FORAGING));
		assertEquals("anywhere", HudLayouts.liveKey(false, Activity.FISHING), "setting off keeps one layout");
	}

	@Test
	void anywhereIsTheOldLayout() {
		Config cfg = new Config();
		assertSame(cfg.hud, HudLayouts.layout(cfg, "anywhere"));
		assertSame(cfg.hud, HudLayouts.layout(cfg, "nonsense"));
	}

	@Test
	void newActivityLayoutIsASeparateCopyOfAnywhere() {
		Config cfg = new Config();
		cfg.hud.put("profit", new HudPlacement(10, 20, 1.5f, true));
		var fishing = HudLayouts.layout(cfg, "fishing");
		assertEquals(10, fishing.get("profit").x);
		assertEquals(1.5f, fishing.get("profit").scale);
		fishing.get("profit").x = 99;
		fishing.get("profit").visible = false;
		assertEquals(10, cfg.hud.get("profit").x, "editing one layout leaves the others alone");
		assertTrue(cfg.hud.get("profit").visible);
		assertSame(fishing, HudLayouts.layout(cfg, "fishing"), "made once");
	}

	@Test
	void copyTakesTheTrackerFromOldSettings() {
		Config cfg = new Config();
		cfg.hudX = 50;
		cfg.hudY = 60;
		var mining = HudLayouts.layout(cfg, "mining");
		assertEquals(50, mining.get("summary").x);
		assertEquals(60, mining.get("summary").y);
	}

	@Test
	void copyFromReplacesTheTarget() {
		Config cfg = new Config();
		HudLayouts.layout(cfg, "mining").put("goal", new HudPlacement(1, 2, 1f, true));
		HudLayouts.layout(cfg, "fishing").put("goal", new HudPlacement(7, 8, 1f, false));
		HudLayouts.copy(cfg, "mining", "fishing");
		assertEquals(1, cfg.hudLayouts.get("fishing").get("goal").x);
		assertTrue(cfg.hudLayouts.get("fishing").get("goal").visible);
		assertNotSame(cfg.hudLayouts.get("mining").get("goal"), cfg.hudLayouts.get("fishing").get("goal"));
		HudLayouts.copy(cfg, "mining", "anywhere");
		assertEquals(1, cfg.hud.get("goal").x);
		assertEquals(cfg.hudLayouts.get("mining").get("summary").x, cfg.hudX, "Anywhere tracker mirrored to old settings");
	}

	@Test
	void oldConfigWithoutLayoutsStillLoads() {
		Config c = new Gson().fromJson("{\"hud\":{\"summary\":{\"x\":5,\"y\":6,\"scale\":1.0,\"visible\":true}}}", Config.class);
		assertNotNull(c.hudLayouts);
		assertTrue(c.hudLayouts.isEmpty());
		assertTrue(c.hudPerActivity, "on by default for old configs");
		assertEquals(5, HudLayouts.layout(c, "mining").get("summary").x, "first activity layout copies the old one");
	}
}
