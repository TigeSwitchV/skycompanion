package dev.tige.coaltracker;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.debug.DebugCapture;
import dev.tige.coaltracker.economy.PriceManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiscTest {
	@Test
	void numberFormatting() {
		assertEquals("0", TextUtil.fmt(0));
		assertEquals("999", TextUtil.fmt(999));
		assertEquals("1.5k", TextUtil.fmt(1_500));
		assertEquals("2.50M", TextUtil.fmt(2_500_000));
		assertEquals("3.00B", TextUtil.fmt(3e9));
	}

	@Test
	void timeFormatting() {
		assertEquals("0:00:00", TextUtil.time(0));
		assertEquals("1:01:01", TextUtil.time(3_661_000));
	}

	@Test
	void colourCodesAreStripped() {
		assertEquals("Coal Tracker", TextUtil.strip("§6§lCoal §rTracker"));
	}

	@Test
	void priceWarnings() {
		assertEquals("not loaded, using NPC", PriceManager.warning(0, 5_000));
		assertEquals("", PriceManager.warning(1_000, 1_000 + PriceManager.STALE_MS));
		assertEquals("stale, 2m old", PriceManager.warning(1_000, 1_000 + 120_000));
		assertEquals("stale, 1h old", PriceManager.warning(1_000, 1_000 + 3_600_000));
		assertEquals("stale, 2d old", PriceManager.warning(1_000, 1_000 + 2 * 86_400_000L));
		assertEquals("", PriceManager.warning(1_000, 1_000 + 120_000, 180_000)); // slower refresh, later warning
	}

	@Test
	void pricesFallBackToNpcBeforeBazaarLoads() {
		PriceManager p = new PriceManager();
		assertEquals(1.0, p.perUnit(MaterialRegistry.byKey("COAL")), 1e-9);
		assertEquals("NPC", p.bestSource(MaterialRegistry.byKey("COAL")));
		assertEquals("not loaded, using NPC", p.warning());
		assertTrue(p.missingFromBazaar(MaterialRegistry.byKey("COAL")));
	}

	@Test
	void amountsCanBeTypedWithSuffixes() {
		assertEquals(250_000, TextUtil.parseAmount("250k"), 1e-9);
		assertEquals(1_500_000, TextUtil.parseAmount("1.5m"), 1e-9);
		assertEquals(2e9, TextUtil.parseAmount("2B"), 1e-9);
		assertEquals(12_345, TextUtil.parseAmount("12,345"), 1e-9);
		assertEquals(-1, TextUtil.parseAmount("abc"), 1e-9);
		assertEquals(-1, TextUtil.parseAmount("-5"), 1e-9);
		assertEquals(-1, TextUtil.parseAmount(""), 1e-9);
	}

	@Test
	void captureLeavesOutPlayerChat() {
		assertTrue(DebugCapture.PLAYER_CHAT.matcher("[MVP+] SomePlayer: hello").find());
		assertTrue(DebugCapture.PLAYER_CHAT.matcher("[312] [VIP] Some_Player: selling coal").find());
		assertTrue(DebugCapture.PLAYER_CHAT.matcher("SomePlayer: hi").find());
		assertTrue(DebugCapture.PLAYER_CHAT.matcher("Party > [MVP] Friend: gg").find());
		assertTrue(DebugCapture.PLAYER_CHAT.matcher("From [VIP] Friend: psst").find());
		assertTrue(DebugCapture.PLAYER_CHAT.matcher("[297] ⚠ [VIP+] SomePlayer ♲: hello there").find());
		assertFalse(DebugCapture.PLAYER_CHAT.matcher("[Sacks] +128 items. (Last 5s.)").find());
		assertFalse(DebugCapture.PLAYER_CHAT.matcher("You picked up 287 items from your material stash!").find());
		assertFalse(DebugCapture.PLAYER_CHAT.matcher("COMPACT! You found an Enchanted Hard Stone!").find());
		assertFalse(DebugCapture.PLAYER_CHAT.matcher("You have 1,234 materials stashed away!").find());
		assertFalse(DebugCapture.PLAYER_CHAT.matcher("MITHRIL POWDER! You received 500 powder").find());
	}

	@Test
	void stashMenuEntryNamesGiveExactAmounts() {
		assertEquals(5_845_134, dev.tige.coaltracker.tracking.StashMenu.amountIn("Hard Stone x5,845,134"));
		assertEquals(68_148, dev.tige.coaltracker.tracking.StashMenu.amountIn("Coal x68,148"));
		assertEquals(-1, dev.tige.coaltracker.tracking.StashMenu.amountIn("Lavahorse BRONZE"));
		assertEquals(-1, dev.tige.coaltracker.tracking.StashMenu.amountIn("Fill Inventory"));
	}

	@Test
	void savedSessionSummaryLine() {
		com.google.gson.JsonObject s = com.google.gson.JsonParser.parseString("""
				{"id":"20261114-125550","activeMs":3600000,"coins":1500000,"inProgress":false,
				 "materials":{"COAL":{"units":83000},"HARD_STONE":{"units":97000},"IRON":{"units":150},"REDSTONE":{"units":160}}}""").getAsJsonObject();
		assertEquals("11/14 12:55  1:00:00  1.50M coins  Hard Stone 97.0k, Coal 83.0k, Redstone 160",
				dev.tige.coaltracker.command.Commands.describe(s));
	}

	@Test
	void extraAreasWidenTheCrystalHollowsRule() {
		dev.tige.coaltracker.core.Mod.cfg = new Config();
		assertFalse(dev.tige.coaltracker.core.Mod.isExtraArea("Dwarven Mines"));
		dev.tige.coaltracker.core.Mod.cfg.extraAreas.add("Dwarven Mines");
		assertTrue(dev.tige.coaltracker.core.Mod.isExtraArea("dwarven mines"));
		assertFalse(dev.tige.coaltracker.core.Mod.isExtraArea(null));
		dev.tige.coaltracker.core.Mod.cfg = new Config();
	}
}
