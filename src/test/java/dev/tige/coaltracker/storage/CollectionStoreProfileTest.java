package dev.tige.coaltracker.storage;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.tracking.CollectionMenu;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** collections.json keeps the legacy profile at the top level and other profiles beside it (2.21.0). */
class CollectionStoreProfileTest {
	@TempDir
	Path dir;

	@Test
	void readingsOfAnotherProfileGoBesideTheOldOnes() throws Exception {
		Path file = dir.resolve("collections.json");
		Files.writeString(file, "{\"formatVersion\":1,\"player\":\"KoleeMC\",\"collections\":{\"COAL\":{\"name\":\"Coal\",\"latest\":{\"total\":5}}}}");
		CollectionStore cs = new CollectionStore(file);
		JsonObject reading = new JsonObject();
		reading.addProperty("total", 42);
		cs.addNow(new CollectionMenu.Reading("COAL", "Coal", 42, Map.of("KoleeMC", 42.0)), "KoleeMC", List.of(), reading, "banana", "grapes");
		JsonObject j = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		assertEquals(5, j.getAsJsonObject("collections").getAsJsonObject("COAL").getAsJsonObject("latest").get("total").getAsLong(),
				"the legacy profile's reading is untouched");
		assertEquals("grapes", j.get("profileId").getAsString());
		assertEquals(42, j.getAsJsonObject("profiles").getAsJsonObject("banana").getAsJsonObject("collections")
				.getAsJsonObject("COAL").getAsJsonObject("latest").get("total").getAsLong());
		// The legacy profile keeps writing the top level, as older versions do.
		cs.addNow(new CollectionMenu.Reading("COAL", "Coal", 7, Map.of()), "KoleeMC", List.of(), reading, "grapes", "grapes");
		j = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		assertEquals(42, j.getAsJsonObject("collections").getAsJsonObject("COAL").getAsJsonObject("latest").get("total").getAsLong());
	}
}
