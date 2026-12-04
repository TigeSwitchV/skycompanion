package dev.tige.coaltracker.sacks;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SackTest {
	@Test
	void titles() {
		assertTrue(SackText.isSackTitle("Mining Sack"));
		assertTrue(SackText.isSackTitle("Large Gemstone Sack"));
		assertFalse(SackText.isSackTitle("Sack of Sacks"));
		assertFalse(SackText.isSackTitle("Your Bags"));
		assertEquals("Mining Sack", SackText.sackKey("Large Mining Sack"));
		assertEquals("Enchanted Mining Sack", SackText.sackKey("Large Enchanted Mining Sack"));
	}

	@Test
	void amounts() {
		assertEquals(12345, SackText.amount("12,345"));
		assertEquals(60400, SackText.amount("60.4k"));
		assertEquals(1_200_000, SackText.amount("1.2M"));
		assertEquals(-1, SackText.amount("abc"));
		assertEquals(5845, SackText.stored(List.of("Item", "Stored: 5,845/60.4k", "", "Click to pickup!")));
		assertEquals(0, SackText.stored(List.of("Stored: 0/20.1k")));
		assertEquals(-1, SackText.stored(List.of("Close")));
	}

	@Test
	void gems() {
		assertEquals("RUBY", SackText.gemType("Ruby Gemstones"));
		assertEquals("JASPER", SackText.gemType("Jasper Gemstone"));
		assertNull(SackText.gemType("Coal"));
		Map<String, Long> g = SackText.gems("RUBY", List.of("Rough: 1,234 (3.7k coins)", "Flawed: 56", "Fine: 0"));
		assertEquals(1234L, g.get("ROUGH_RUBY_GEM"));
		assertEquals(56L, g.get("FLAWED_RUBY_GEM"));
		assertEquals(0L, g.get("FINE_RUBY_GEM"));
	}

	@Test
	void readsAMenu() {
		List<SackText.Slot> slots = List.of(
				new SackText.Slot("Coal", "", List.of("Stored: 68,148/240k")),
				new SackText.Slot("Enchanted Coal", "ENCHANTED_COAL", List.of("Stored: 12/240k")),
				new SackText.Slot("Hard Stone", "", List.of("Stored: 0/240k")),
				new SackText.Slot("Mystery Thing", "", List.of("Stored: 3/240k")),
				new SackText.Slot("Ruby Gemstones", "", List.of("Rough: 10", "Flawed: 2", "Fine: 0")),
				new SackText.Slot("Go Back", "", List.of("To Sack of Sacks")));
		SackText.Contents c = SackText.read(slots, n -> n.equals("Coal") ? "COAL" : null);
		assertEquals(68148L, c.items().get("COAL"));
		assertEquals(12L, c.items().get("ENCHANTED_COAL"));
		assertFalse(c.items().containsKey("HARD_STONE"));
		assertEquals(10L, c.items().get("ROUGH_RUBY_GEM"));
		assertEquals(2L, c.items().get("FLAWED_RUBY_GEM"));
		assertFalse(c.items().containsKey("FINE_RUBY_GEM"));
		assertEquals(List.of("Mystery Thing x3"), c.unknown());
	}

	@Test
	void values() {
		Map<String, Long> items = new LinkedHashMap<>();
		items.put("COAL", 1000L);
		items.put("ENCHANTED_COAL", 10L);
		items.put("JUNK", 5L);
		SackValue.Result r = SackValue.of(items, id -> switch (id) {
			case "COAL" -> new SackValue.Price(2, "NPC");
			case "ENCHANTED_COAL" -> new SackValue.Price(400, "Bazaar");
			default -> null;
		});
		assertEquals(6000, r.total(), 1e-9);
		assertEquals("ENCHANTED_COAL", r.lines().get(0).id());
		assertEquals(1, r.unpriced().size());
		assertEquals(1015, r.items());
	}

	@Test
	void priceRule() {
		assertEquals("Bazaar", SackValue.pick(10, 3, false).source());
		assertEquals("NPC", SackValue.pick(2, 3, false).source());
		assertEquals(3, SackValue.pick(10, 3, true).each());
		assertNull(SackValue.pick(10, 0, true));
		assertNull(SackValue.pick(0, 0, false));
	}

	@Test
	void storeRoundTrip() {
		SackStore s = new SackStore();
		SackText.Contents c = new SackText.Contents(Map.of("COAL", 5L), List.of("X x1"));
		assertTrue(s.record("p1", "Mining Sack", c, 100));
		assertFalse(s.record("p1", "Mining Sack", c, 200));
		SackStore back = new SackStore();
		back.load(s.toJson());
		SackStore.Reading r = back.get("p1", "Mining Sack");
		assertEquals(200, r.readAt());
		assertEquals(5L, r.items().get("COAL"));
		assertEquals(List.of("X x1"), r.unknown());
		assertTrue(back.sacks("p2").isEmpty());
		assertTrue(back.forget("p1", "Mining Sack"));
	}

	@Test
	void itemIndex() {
		String body = "{\"success\":true,\"items\":[{\"id\":\"COAL\",\"name\":\"Coal\",\"npc_sell_price\":2},"
				+ "{\"id\":\"ROUGH_RUBY_GEM\",\"name\":\"§fRough Ruby Gemstone\",\"npc_sell_price\":3},{\"id\":\"NO_NPC\",\"name\":\"No Npc\"}]}";
		ItemIndex idx = ItemIndex.fromHypixel(body, 5);
		assertEquals("COAL", idx.idFor("coal"));
		assertEquals("ROUGH_RUBY_GEM", idx.idFor("Rough Ruby Gemstone"));
		assertEquals(3, idx.npc("ROUGH_RUBY_GEM"));
		assertEquals(0, idx.npc("NO_NPC"));
		ItemIndex back = ItemIndex.parse(idx.toJson());
		assertEquals(5, back.fetchedAt);
		assertEquals(2, back.npc("COAL"));
		assertEquals("Rough Ruby Gemstone", back.nameOf("ROUGH_RUBY_GEM"));
		assertEquals("Enchanted Coal Block", ItemIndex.empty().nameOf("ENCHANTED_COAL_BLOCK"));
	}

	/** Exact text from Tige's capture of 2026-11-22 21:52 (Gemstones Sack, Enchanted Mining Sack). */
	@Test
	void capturedMenus() {
		assertTrue(SackText.isSackTitle("Gemstones Sack"));
		assertTrue(SackText.isSackTitle("Enchanted Mining Sack"));
		assertFalse(SackText.isSackTitle("Sack of Sacks"));
		List<SackText.Slot> gems = List.of(
				new SackText.Slot("Jade Gemstones", "ROUGH_JADE_GEM", List.of("Gemstones", "", " Rough: 141,293 (141,293)", " Flawed: 24,661 (1,972,880)",
						" Fine: 0 (0)", "", "Stored: 2,114,173/77.6M", "", "Right-Click to pick up a stack.", "Click to pickup!")),
				new SackText.Slot("Ruby Gemstones", "ROUGH_RUBY_GEM", List.of("Gemstones", "", " Rough: 6,241 (6,241)", " Flawed: 444 (35,520)",
						" Fine: 7 (44,800)", "", "Stored: 86,561/77.6M")),
				new SackText.Slot("Go Back", "", List.of("To Sack of Sacks")),
				new SackText.Slot("Filter", "", List.of("▶ None", "  Rough", "  Flawed", "  Fine", "Click to switch filter!")));
		SackText.Contents g = SackText.read(gems, n -> null);
		assertEquals(141_293L, g.items().get("ROUGH_JADE_GEM"));
		assertEquals(24_661L, g.items().get("FLAWED_JADE_GEM"));
		assertEquals(7L, g.items().get("FINE_RUBY_GEM"));
		assertEquals(5, g.items().size());
		assertTrue(g.unknown().isEmpty());

		List<SackText.Slot> ench = List.of(
				new SackText.Slot("Enchanted Coal", "ENCHANTED_COAL", List.of("Enchanted Mining Sack", "", "Stored: 889,683/895.9k", "", "Click to pickup!")),
				new SackText.Slot("Enchanted Coal Block", "ENCHANTED_COAL_BLOCK", List.of("Enchanted Mining Sack", "", "Stored: 0/895.9k", "", "Empty sack!")),
				new SackText.Slot("Enchanted Hard Stone", "ENCHANTED_HARD_STONE", List.of("Enchanted Mining Sack", "", "Stored: 63,177/895.9k")),
				new SackText.Slot("Close", "", List.of()));
		SackText.Contents e = SackText.read(ench, n -> null);
		assertEquals(Map.of("ENCHANTED_COAL", 889_683L, "ENCHANTED_HARD_STONE", 63_177L), e.items());
	}
}
