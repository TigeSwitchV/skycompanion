package dev.tige.coaltracker.backpacks;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StorageTest {
	@Test
	void titlesToKeys() {
		assertEquals("bp:6", StorageText.key("Jumbo Backpack (Slot #6)"));   // seen in capture 2026-11-15
		assertEquals("bp:16", StorageText.key("Jumbo Backpack (Slot #16)")); // seen in capture 2026-11-23
		assertEquals("bp:3", StorageText.key("Small Backpack (Slot #3)"));
		assertEquals("ec:2", StorageText.key("Ender Chest (2/9)"));
		assertEquals("ec:1", StorageText.key("Ender Chest"));
		assertEquals("vault", StorageText.key("Personal Vault"));
		assertNull(StorageText.key("Storage"));
		assertNull(StorageText.key("Mining Sack"));
		assertNull(StorageText.key("Backpack Upgrades"));
		assertTrue(StorageText.isOverview("Storage"));
	}

	@Test
	void overviewIcons() {
		assertEquals("ec:4", StorageText.overviewKey("Ender Chest Page 4"));
		assertEquals("bp:12", StorageText.overviewKey("Backpack Slot 12"));
		assertEquals("bp:2", StorageText.overviewKey("Empty Backpack Slot 2"));
		assertNull(StorageText.overviewKey("Go Back"));
	}

	@Test
	void labelsAndOrder() {
		assertEquals("Backpack 6", StorageText.label("bp:6"));
		assertEquals("Ender Chest 9", StorageText.label("ec:9"));
		List<String> keys = new ArrayList<>(List.of("bp:10", "ec:2", "inv", "bp:2", "vault", "ec:1"));
		keys.sort((a, b) -> Integer.compare(StorageText.order(a), StorageText.order(b)));
		assertEquals(List.of("inv", "vault", "ec:1", "ec:2", "bp:2", "bp:10"), keys);
	}

	@Test
	void glassRowsAreDropped() {
		List<StorageText.Cell> cells = new ArrayList<>();
		for (int i = 0; i < 9; i++) cells.add(new StorageText.Cell(false, false)); // panes and arrows
		for (int i = 0; i < 9; i++) cells.add(new StorageText.Cell(i != 0, i == 0)); // one item
		for (int i = 0; i < 9; i++) cells.add(new StorageText.Cell(true, false)); // empty row stays
		boolean[] chrome = StorageText.chromeRows(cells);
		assertArrayEquals(new boolean[]{true, false, false}, chrome);
	}

	@Test
	void searchNeedsEveryWord() {
		String coal = StorageText.searchText("Enchanted Block of Coal", "ENCHANTED_COAL_BLOCK", List.of());
		assertTrue(StorageText.matches(coal, "coal"));
		assertTrue(StorageText.matches(coal, "ench  BLOCK"));
		assertFalse(StorageText.matches(coal, "coal drill"));
		assertFalse(StorageText.matches(coal, "  "));
		String book = StorageText.searchText("Enchanted Book", "ENCHANTED_BOOK", List.of("Compact X"));
		assertTrue(StorageText.matches(book, "compact"));
	}

	private static StorageStore.Slot slot(int i, String id, String name, int n) {
		return new StorageStore.Slot(i, id, name, n, StorageText.searchText(name, id, List.of()), "minecraft:coal", null);
	}

	@Test
	void storeRecordsSearchesAndSaves() {
		StorageStore st = new StorageStore();
		StorageStore.Page p1 = new StorageStore.Page("bp:6", "Jumbo Backpack (Slot #6)", 1000, 5,
				List.of(slot(0, "COAL", "Coal", 64), slot(4, "DIVAN_DRILL", "Divan's Drill", 1)));
		assertTrue(st.record("prof", p1));
		assertFalse(st.record("prof", new StorageStore.Page("bp:6", "Jumbo Backpack (Slot #6)", 2000, 5, p1.slots())));
		assertEquals(2000, st.get("prof", "bp:6").seen());
		assertTrue(st.record("prof", new StorageStore.Page("bp:6", "x", 3000, 5, List.of(slot(0, "COAL", "Coal", 63)))));
		st.record("prof", new StorageStore.Page("ec:1", "Ender Chest (1/9)", 10, 5, List.of(slot(8, "COAL", "Coal", 10))));
		st.record("other", new StorageStore.Page("ec:1", "Ender Chest (1/9)", 10, 5, List.of(slot(8, "COAL", "Coal", 10))));
		assertEquals(List.of("ec:1", "bp:6"), st.pages("prof").stream().map(StorageStore.Page::key).toList());
		assertEquals(2, st.search("prof", "coal").size());
		assertEquals(0, st.search("prof", "drill").size());

		StorageStore back = new StorageStore();
		back.load(st.toJson());
		assertEquals(st.toJson(), back.toJson());
		assertEquals(63, back.get("prof", "bp:6").slots().get(0).count());
		assertTrue(back.forgetAll("other"));
		assertTrue(back.pages("other").isEmpty());
	}

	@Test
	void fullItemJsonIsKept() {
		StorageStore st = new StorageStore();
		var item = JsonParser.parseString("{\"id\":\"minecraft:player_head\",\"count\":1,\"components\":{\"minecraft:custom_data\":{\"id\":\"ROYAL_PIGEON\"}}}");
		st.record(null, new StorageStore.Page("inv", "Inventory", 5, 4,
				List.of(new StorageStore.Slot(27, "ROYAL_PIGEON", "Royal Pigeon", 1, "royal pigeon", "minecraft:player_head", item))));
		StorageStore back = new StorageStore();
		back.load(st.toJson());
		assertEquals(item, back.get(null, "inv").slots().get(0).item());
	}
}
