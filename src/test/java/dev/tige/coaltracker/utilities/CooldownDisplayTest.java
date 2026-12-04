package dev.tige.coaltracker.utilities;

import dev.tige.coaltracker.hud.HudText;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Cooldown display (2.22.0): the share of the cooldown left, from the chat lines in Tige's captures. */
class CooldownDisplayTest {
	@Test
	void fractionUsesTheLearnedCooldown() {
		MiningUtils u = new MiningUtils();
		u.learnedCooldownMs = 100_000;
		int[] held = {0};
		u.onDrillHeld = () -> held[0]++;
		long t0 = 1_000_000;
		assertEquals(0, u.cooldownFraction(t0)); // never seen: nothing to shade
		u.onChat("You used your Maniac Miner Pickaxe Ability!", t0);
		assertEquals(1, held[0]);
		assertEquals(1.0, u.cooldownFraction(t0), 1e-9);
		assertEquals(0.75, u.cooldownFraction(t0 + 25_000), 1e-9);
		u.onChat("Your Pickaxe ability is on cooldown for 50s.", t0 + 50_000);
		assertEquals(2, held[0]);
		assertEquals(0.5, u.cooldownFraction(t0 + 50_000), 1e-9);
		u.onChat("Maniac Miner is now available!", t0 + 100_000);
		assertEquals(0, u.cooldownFraction(t0 + 100_000));
	}

	@Test
	void withoutALearnedCooldownTheLongestNamedTimeIsTheFullLength() {
		MiningUtils u = new MiningUtils();
		long t0 = 1_000_000;
		u.onChat("You used your Maniac Miner Pickaxe Ability!", t0);
		assertEquals(-1, u.cooldownFraction(t0)); // on cooldown, length unknown
		u.onChat("Your Pickaxe ability is on cooldown for 58s.", t0 + 1_000);
		assertEquals(1.0, u.cooldownFraction(t0 + 1_000), 1e-9);
		assertEquals(0.5, u.cooldownFraction(t0 + 30_000), 1e-9);
		u.onChat("Your Pickaxe ability is on cooldown for 10s.", t0 + 49_000);
		assertEquals(10.0 / 58, u.cooldownFraction(t0 + 49_000), 1e-9);
	}

	@Test
	void hudBarEmptiesWithTheCooldown() {
		assertEquals(List.of("A"), HudText.cooldownLines("A", 0));
		assertEquals(List.of("A"), HudText.cooldownLines("A", -1));
		assertEquals(List.of("A", "§a" + "|".repeat(10) + "§8" + "|".repeat(10)), HudText.cooldownLines("A", 0.5));
		assertEquals(List.of("A", "§a§8" + "|".repeat(20)), HudText.cooldownLines("A", 1.0));
	}
}
