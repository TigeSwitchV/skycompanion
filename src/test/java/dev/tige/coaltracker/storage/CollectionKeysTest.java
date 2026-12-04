package dev.tige.coaltracker.storage;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 3.16.0: readings move to Hypixel's collection ids (Lapis was saved as plain INK_SACK). */
class CollectionKeysTest {
	@Test
	void lapisMovesToItsCollectionIdInEveryProfile() {
		JsonObject root = JsonParser.parseString("{\"collections\":{\"INK_SACK\":{\"name\":\"Lapis Lazuli\",\"latest\":{\"readAt\":\"2026-11-20T10:00:00Z\",\"total\":5}},"
				+ "\"COAL\":{\"name\":\"Coal\",\"latest\":{\"readAt\":\"2026-11-20T10:00:00Z\",\"total\":7}}},"
				+ "\"profiles\":{\"p2\":{\"collections\":{\"INK_SACK\":{\"name\":\"Ink Sac\",\"latest\":{\"total\":3}}}}}}").getAsJsonObject();
		assertTrue(CollectionStore.migrateKeys(root));
		JsonObject top = root.getAsJsonObject("collections");
		assertFalse(top.has("INK_SACK"));
		assertEquals(5, top.getAsJsonObject("INK_SACK:4").getAsJsonObject("latest").get("total").getAsLong());
		assertTrue(top.has("COAL"));
		// A real Ink Sac reading keeps its id.
		assertTrue(root.getAsJsonObject("profiles").getAsJsonObject("p2").getAsJsonObject("collections").has("INK_SACK"));
		assertFalse(CollectionStore.migrateKeys(root));
	}
}
