package dev.tige.coaltracker.storage;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionStorageTest {
	@TempDir
	Path dir;

	private static String json(String id) {
		JsonObject o = new JsonObject();
		o.addProperty("id", id);
		return o.toString();
	}

	@Test
	void sessionsAreWrittenOnePerFileAndReadNewestFirst() throws Exception {
		SessionStorage s = new SessionStorage(dir.resolve("sessions"));
		assertTrue(s.readRecentNow(5).isEmpty());
		s.writeNow("20261114-100000", json("20261114-100000"));
		s.writeNow("20261114-120000", json("20261114-120000"));
		s.writeNow("20261113-090000", json("20261113-090000"));
		Files.writeString(dir.resolve("sessions").resolve("broken.json"), "{{{");

		List<JsonObject> recent = s.readRecentNow(2);
		assertEquals(1, recent.size()); // "broken.json" sorts first and is skipped
		recent = s.readRecentNow(4);
		assertEquals(3, recent.size());
		assertEquals("20261114-120000", recent.get(0).get("id").getAsString());
		assertEquals("20261113-090000", recent.get(2).get("id").getAsString());
		assertFalse(Files.exists(dir.resolve("sessions").resolve("20261114-100000.json.tmp")));
	}

	@Test
	void sessionFilesNeverGoNearTheLifetimeFile() {
		SessionStorage s = new SessionStorage(dir.resolve("coaltracker").resolve("sessions"));
		assertFalse(s.dir().toString().contains(LifetimeStore.FILE_NAME));
	}

	private static String rec(String uuid, boolean inProgress) {
		JsonObject o = new JsonObject();
		o.addProperty("uuid", uuid);
		o.addProperty("inProgress", inProgress);
		o.addProperty("coins", 123.5);
		return o.toString();
	}

	@Test
	void aDifferentSessionsFileIsNeverOverwritten() throws Exception {
		SessionStorage s = new SessionStorage(dir);
		s.writeNow("20261115-100000-aaaa", rec("A", true), "A");
		s.writeNow("20261115-100000-aaaa", rec("A", false), "A"); // same session: replaced in place
		s.writeNow("20261115-100000-aaaa", rec("B", false), "B"); // another session: new name
		Files.writeString(dir.resolve("old.json"), "{\"id\":\"old\"}"); // format 1, no uuid
		s.writeNow("old", rec("C", false), "C");
		assertEquals(4, s.readRecentNow(10).size());
		assertTrue(Files.readString(dir.resolve("20261115-100000-aaaa.json")).contains("\"A\""));
		assertTrue(Files.readString(dir.resolve("20261115-100000-aaaa-2.json")).contains("\"B\""));
		assertTrue(Files.readString(dir.resolve("old.json")).contains("\"old\""));
	}

	@Test
	void crashedSessionsAreMarkedInterruptedWithNumbersKept() throws Exception {
		SessionStorage s = new SessionStorage(dir);
		s.writeNow("a", rec("A", true), "A");
		s.writeNow("b", rec("B", false), "B");
		assertEquals(1, s.recoverInterruptedNow());
		assertEquals(0, s.recoverInterruptedNow()); // only once
		JsonObject a = com.google.gson.JsonParser.parseString(Files.readString(dir.resolve("a.json"))).getAsJsonObject();
		assertEquals("interrupted", a.get("status").getAsString());
		assertTrue(a.get("inProgress").getAsBoolean());
		assertEquals(123.5, a.get("coins").getAsDouble());
		assertFalse(Files.readString(dir.resolve("b.json")).contains("interrupted"));
	}
}
