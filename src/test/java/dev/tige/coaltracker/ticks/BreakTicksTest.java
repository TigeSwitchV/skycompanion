package dev.tige.coaltracker.ticks;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BreakTicksTest {
	private static BreakTicks.Block block(String key) {
		for (BreakTicks.Block b : BreakTicks.BLOCKS) if (b.key().equals(key)) return b;
		throw new AssertionError(key);
	}

	@Test
	void formulaBasics() {
		assertEquals(-1, BreakTicks.ticks(50, false, 0));
		assertEquals(1, BreakTicks.ticks(50, false, 1500));       // Hard Stone instant at 30x
		assertEquals(4, BreakTicks.ticks(50, false, 1499));
		assertEquals(1, BreakTicks.ticks(30, true, 1800));        // ores 60x
		assertEquals(4, BreakTicks.ticks(30, true, 1799));
		assertEquals(4, BreakTicks.ticks(2300, true, 15334));     // soft cap ceil(20/3*2300)
		assertEquals(5, BreakTicks.ticks(2300, true, 15333));
		assertEquals(Math.round(3000 * 30 / 8444.0), BreakTicks.ticks(3000, true, 8444));
	}

	@Test
	void nextBreakpointLowersTicks() {
		for (BreakTicks.Block b : BreakTicks.BLOCKS) {
			for (double speed = 300; speed < 40000; speed += 137) {
				boolean six = b.category() != BreakTicks.Category.BLOCK;
				int t = BreakTicks.ticks(b.strength(), six, speed);
				double next = BreakTicks.nextBreakpoint(b.strength(), six, speed);
				if (t == 1) { assertEquals(-1, next); continue; }
				assertTrue(next > speed, b.key() + " " + speed);
				assertTrue(BreakTicks.ticks(b.strength(), six, next) < t, b.key() + " " + speed);
				assertEquals(t, BreakTicks.ticks(b.strength(), six, next - 1), b.key() + " at " + speed + " next " + next);
			}
		}
	}

	@Test
	void perkFormulas() {
		assertEquals(750, BreakTicks.professionalSpeed(140));
		assertEquals(0, BreakTicks.professionalSpeed(0));
		assertEquals(500, BreakTicks.strongArmSpeed(100));
		assertEquals(600, BreakTicks.flowStateMax(3));
	}

	@Test
	void bonusOnlyOnItsBlocks() {
		BreakTicks.Bonus b = new BreakTicks.Bonus(750, 500, 600);
		assertEquals(1350, b.on(BreakTicks.Category.GEM));
		assertEquals(1100, b.on(BreakTicks.Category.METAL));
		assertEquals(600, b.on(BreakTicks.Category.ORE));
		assertEquals(600, b.on(BreakTicks.Category.BLOCK));
		assertEquals(0, new BreakTicks.Bonus(Double.NaN, -1, 0).on(BreakTicks.Category.GEM));
	}

	@Test
	void everyGroupHasBlocks() {
		for (String g : BreakTicks.GROUPS) assertFalse(BreakTicks.lines(g, 5000, new BreakTicks.Bonus(0, 0, 0)).isEmpty(), g);
		assertEquals(BreakTicks.BLOCKS.size(), BreakTicks.lines(null, 5000, new BreakTicks.Bonus(0, 0, 0)).size());
	}

	@Test
	void goldenCasesSharedWithWebsite() throws Exception {
		JsonObject root;
		try (var in = getClass().getResourceAsStream("/ticks/ticks-golden.json")) {
			root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		int n = 0;
		for (JsonElement e : root.getAsJsonArray("cases")) {
			JsonObject c = e.getAsJsonObject();
			BreakTicks.Line l = BreakTicks.line(block(c.get("block").getAsString()), c.get("base").getAsDouble(),
					new BreakTicks.Bonus(c.get("professional").getAsDouble(), c.get("strongArm").getAsDouble(), c.get("flow").getAsDouble()));
			assertEquals(c.get("speed").getAsDouble(), l.speed(), 1e-9, c.toString());
			assertEquals(c.get("ticks").getAsInt(), l.ticks(), c.toString());
			n++;
		}
		assertTrue(n > 50);
	}

	@Test
	void hotmProfessionalFromLore() {
		HotmText.Reading r = HotmText.read("Professional", List.of("Level 140/140", "", "Grants +750 ⸕ Mining Speed when", "mining Gemstones.", "", "ENABLED"));
		assertNotNull(r);
		assertEquals(HotmText.Perk.PROFESSIONAL, r.perk());
		assertEquals(140, r.level());
		assertEquals(750, r.speed());
		assertTrue(r.fromLore());
	}

	@Test
	void hotmFromLevelWhenNoNumber() {
		HotmText.Reading r = HotmText.read("Strong Arm", List.of("Level 40/100", "Increases Mining Speed on Dwarven Metals."));
		assertEquals(200, r.speed());
		assertFalse(r.fromLore());
	}

	@Test
	void hotmIgnoresNextLevelValue() {
		HotmText.Reading r = HotmText.read("Professional", List.of("Level 10/140", "Grants +100 ⸕ Mining Speed when mining Gemstones.", "Next Level:", "Grants +105 ⸕ Mining Speed"));
		assertEquals(100, r.speed());
	}

	@Test
	void hotmDisabledAndLockedCountZero() {
		assertEquals(0, HotmText.read("Professional", List.of("Level 140/140", "Grants +750 ⸕ Mining Speed", "DISABLED")).speed());
		HotmText.Reading locked = HotmText.read("Strong Arm", List.of("Requires Tier 8", "LOCKED"));
		assertEquals(0, locked.speed());
		assertNull(HotmText.read("Mining Speed", List.of("Level 50/50")));
		assertNull(HotmText.read("Professional", List.of("Nothing useful")));
		assertEquals(12, HotmText.level("Strong Arm Level XII"));
	}
}
