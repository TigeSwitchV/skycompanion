package dev.tige.coaltracker.gear;

import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GearTest {
	static GearCheck.Piece p(String id, String name, Activity... skills) {
		Set<Activity> s = EnumSet.noneOf(Activity.class);
		s.addAll(List.of(skills));
		return new GearCheck.Piece(id, name, s);
	}

	static Map<String, GearCheck.Piece> mining() {
		Map<String, GearCheck.Piece> m = new LinkedHashMap<>();
		m.put(GearCheck.HELMET, p("DIVAN_HELMET", "Divan's Helmet", Activity.MINING));
		m.put(GearCheck.CHESTPLATE, p("DIVAN_CHESTPLATE", "Divan's Chestplate", Activity.MINING));
		m.put(GearCheck.LEGGINGS, p("DIVAN_LEGGINGS", "Divan's Leggings", Activity.MINING));
		m.put(GearCheck.BOOTS, p("DIVAN_BOOTS", "Divan's Boots", Activity.MINING));
		m.put(GearCheck.PET, p("Scatha", "Scatha", Activity.MINING));
		m.put(GearCheck.TOOL, p("DIVAN_DRILL", "Divan's Drill", Activity.MINING));
		return m;
	}

	@Test
	void petFromTabAndChat() {
		assertEquals("Scatha", GearText.petFromTab(List.of("Area: Crystal Hollows", "Pet:", "[Lvl 100] Scatha", "MAX LEVEL")));
		assertEquals("Flying Fish", GearText.petFromTab(List.of("[Lvl 83] Flying Fish ✦")));
		assertNull(GearText.petFromTab(List.of("[310] Tige", "Pet:")));
		assertEquals("Scatha", GearText.petFromChat("You summoned your [Lvl 100] Scatha!"));
		assertEquals("Mithril Golem", GearText.petFromChat("Autopet equipped your [Lvl 100] Mithril Golem! VIEW RULE"));
		assertEquals("", GearText.petFromChat("You despawned your Scatha!"));
		assertNull(GearText.petFromChat("RARE DROP! Slug Boots (+131 Magic Find)"));
	}

	@Test
	void loreSkillsAndEquipment() {
		assertEquals(EnumSet.of(Activity.MINING), GearText.skillsOfLore(List.of("Health: +200", "Mining Speed: +150 (+30)", "Mining Fortune: +50")));
		assertEquals(EnumSet.of(Activity.FISHING), GearText.skillsOfLore(List.of("Sea Creature Chance: +2.5%", "Magic Find: +4")));
		assertTrue(GearText.skillsOfLore(List.of("Strength: +50", "Crit Damage: +20%")).isEmpty());
		assertEquals(Activity.MINING, GearText.skillOfPet("Glacite Golem"));
		assertNull(GearText.skillOfPet("Sloth"));
		assertEquals(GearCheck.NECKLACE, GearText.equipmentSlot(List.of("Mining Speed: +10", "", "LEGENDARY NECKLACE")));
		assertEquals(GearCheck.GLOVES, GearText.equipmentSlot(List.of("EPIC BRACELET")));
		assertNull(GearText.equipmentSlot(List.of("LEGENDARY HELMET")));
	}

	@Test
	void automaticRule() {
		Map<String, GearCheck.Piece> now = mining();
		assertTrue(GearCheck.check(Activity.MINING, now, List.of(), true).isEmpty());
		now.put(GearCheck.BOOTS, p("SLUG_BOOTS", "Slug Boots", Activity.FISHING));
		now.put(GearCheck.PET, p("Flying Fish", "Flying Fish", Activity.FISHING));
		now.put(GearCheck.HELMET, p("WARDEN_HELMET", "Warden Helmet")); // combat: no skill, never a warning
		List<GearCheck.Problem> pr = GearCheck.check(Activity.MINING, now, List.of(), true);
		assertEquals(2, pr.size());
		assertTrue(pr.get(0).text().startsWith("Slug Boots"));
		assertTrue(pr.get(1).text().startsWith("pet Flying Fish"));
		// The same gear is right for fishing except the mining pieces.
		assertEquals(2, GearCheck.check(Activity.FISHING, now, List.of(), false).size()); // chestplate + leggings; tool skipped
	}

	@Test
	void savedSetsUseTheClosest() {
		Map<String, GearCheck.Piece> glossy = mining();
		glossy.put(GearCheck.HELMET, p("GLOSSY_MINERAL_HELMET", "Glossy Mineral Helmet", Activity.MINING));
		List<GearCheck.Saved> saved = List.of(new GearCheck.Saved(mining()), new GearCheck.Saved(glossy));
		assertTrue(GearCheck.check(Activity.MINING, glossy, saved, true).isEmpty());
		Map<String, GearCheck.Piece> now = mining();
		now.put(GearCheck.PET, GearCheck.Piece.empty());
		now.remove(GearCheck.HELMET); // not known: never a warning
		List<GearCheck.Problem> pr = GearCheck.check(Activity.MINING, now, saved, true);
		assertEquals(1, pr.size());
		assertEquals("no pet §7(saved: pet Scatha)", pr.get(0).text());
		// The tool only counts on the first check of a session.
		now.put(GearCheck.TOOL, p("ASPECT_OF_THE_VOID", "Aspect of the Void"));
		assertEquals(2, GearCheck.check(Activity.MINING, now, saved, true).size());
		assertEquals(1, GearCheck.check(Activity.MINING, now, saved, false).size());
	}

	@Test
	void storeRoundTrip() {
		GearStore st = new GearStore();
		assertTrue(st.addSet("abc", Activity.MINING, mining()));
		assertFalse(st.addSet("abc", Activity.MINING, mining()));
		for (int i = 0; i < 6; i++) {
			Map<String, GearCheck.Piece> m = mining();
			m.put(GearCheck.TOOL, p("DRILL_" + i, "Drill " + i));
			st.addSet("abc", Activity.MINING, m);
		}
		assertEquals(GearStore.MAX_SETS, st.sets("abc", Activity.MINING).size());
		st.setEquipment("abc", Map.of(GearCheck.NECKLACE, p("X_NECKLACE", "X Necklace", Activity.MINING)), 5);
		GearStore back = new GearStore();
		back.load(st.toJson());
		assertEquals(GearStore.MAX_SETS, back.sets("abc", Activity.MINING).size());
		assertEquals(EnumSet.of(Activity.MINING), back.equipment("abc").get(GearCheck.NECKLACE).skills());
		assertEquals(5, back.equipmentReadAt("abc"));
		assertTrue(back.sets("abc", Activity.FISHING).isEmpty());
		assertTrue(back.removeSet("abc", Activity.MINING, 0));
	}

	@Test
	void chatLine() {
		String l = GearCheck.chatLine(Activity.MINING, List.of(new GearCheck.Problem("a", "Slug Boots §7(fishing gear)")));
		assertEquals("§cWrong gear for Mining: §fSlug Boots §7(fishing gear)", l);
	}
}
