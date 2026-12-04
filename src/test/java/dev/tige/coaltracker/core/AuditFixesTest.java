package dev.tige.coaltracker.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Audit fixes (3.62.0). */
class AuditFixesTest {
	@Test
	void stripMatchesTheOldRegex() {
		String[] cases = {"", "plain", "§aGreen §lbold§r end", "§", "end§", "§§a", "a§\nb", "x§ y", "§😀z", "§a§b§c", "Coal §7x§f160"};
		for (String s : cases) assertEquals(s.replaceAll("§.", ""), TextUtil.strip(s), s);
	}
}
