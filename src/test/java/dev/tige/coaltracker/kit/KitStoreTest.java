package dev.tige.coaltracker.kit;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class KitStoreTest {
	private static KitStore.Saved item(String name, int level) {
		return new KitStore.Saved(name, level, JsonParser.parseString("{\"id\":\"minecraft:stone\",\"count\":1}"));
	}

	@Test
	void savesAndLoadsPerProfile() {
		KitStore a = new KitStore();
		a.setEquipment("p1", Map.of("cloak", item("Sapphire Cloak", 0)), 5000);
		a.putPet("p1", "u1", item("Scatha", 100), true, 6000);
		KitStore b = new KitStore();
		b.load(a.toJson());
		assertEquals(5000, b.equipmentAt("p1"));
		assertEquals("Sapphire Cloak", b.equipment("p1", "cloak").name());
		assertNull(b.equipment("p1", "belt"));
		assertEquals(0, b.equipmentAt("p2"));
		assertEquals("Scatha", b.activePet("p1").pet().name());
		assertEquals(6000, b.activePet("p1").at());
		assertNull(b.activePet("p2"));
		assertEquals(JsonParser.parseString(a.toJson()), JsonParser.parseString(b.toJson()));
	}

	@Test
	void anEmptiedSlotIsForgotten() {
		KitStore s = new KitStore();
		s.setEquipment("p", Map.of("cloak", item("A", 0), "belt", item("B", 0)), 1);
		s.setEquipment("p", Map.of("belt", item("B", 0)), 2);
		assertNull(s.equipment("p", "cloak"));
		assertEquals(2, s.equipmentAt("p"));
	}

	@Test
	void picksThePetThatFitsTheTabList() {
		KitStore s = new KitStore();
		s.putPet("p", "low", item("Scatha", 41), false, 1);
		s.putPet("p", "high", item("Scatha", 100), false, 2);
		s.putPet("p", "bal", item("Bal", 100), true, 3);
		assertEquals(100, s.pet("p", "scatha", 100).pet().level());
		assertEquals(41, s.pet("p", "Scatha", 43).pet().level());
		assertEquals(2, s.pet("p", "Scatha", 0).at()); // level not known: the newest
		s.putPet("p", "low", item("Scatha", 41), true, 1);
		assertEquals(41, s.pet("p", "Scatha", 0).pet().level()); // the one marked as out wins
		assertNull(s.pet("p", "Bee", 1));
	}

	@Test
	void keepsUnknownFieldsAndForgetsTheOldestPets() {
		KitStore s = new KitStore();
		s.load("{\"later\":1,\"profiles\":{\"p\":{\"extra\":\"x\",\"pets\":[{\"key\":\"k\",\"name\":\"Bee\",\"level\":3}]}}}");
		JsonElement out = JsonParser.parseString(s.toJson());
		assertEquals(1, out.getAsJsonObject().get("later").getAsInt());
		assertEquals("x", out.getAsJsonObject().getAsJsonObject("profiles").getAsJsonObject("p").get("extra").getAsString());
		assertNull(s.pet("p", "Bee", 3).pet().item());
		for (int i = 0; i < KitStore.MAX_PETS; i++) s.putPet("p", "n" + i, item("Pet" + i, 1), false, i);
		assertNull(s.pet("p", "Bee", 3));
		assertNotNull(s.pet("p", "Pet0", 1));
	}
}
