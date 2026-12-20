package dev.tige.coaltracker.health;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class HealthTest {
	@Test
	void hitCountsAndRemembersFirstVersion() {
		HealthBook b = new HealthBook();
		assertTrue(b.hit("chat.sacks", 100, "3.18.0"));
		assertFalse(b.hit("chat.sacks", 200, "3.19.0"));
		HealthBook.Entry e = b.get("chat.sacks");
		assertEquals(2, e.count);
		assertEquals(100, e.first);
		assertEquals(200, e.last);
		assertEquals("3.18.0", e.version);
		assertFalse(b.get("menu.hotm").seen());
	}

	@Test
	void errorsAndOddLinesAreKeptSeparately() {
		HealthBook b = new HealthBook();
		b.error("menu.sacks", 5, "NullPointerException", "menu \"Mining Sack\"");
		b.odd("chat.sacks", 6, "[Sacks] +3 items");
		assertEquals(1, b.get("menu.sacks").errors);
		assertEquals("menu \"Mining Sack\"", b.get("menu.sacks").lastErrorLine);
		assertEquals(0, b.get("chat.sacks").errors);
		assertEquals(1, b.get("chat.sacks").odd);
		assertEquals(Health.State.ERRORS, Health.state(b.get("menu.sacks")));
		assertEquals(Health.State.NEVER, Health.state(b.get("chat.sacks")));
	}

	@Test
	void longLinesAreCut() {
		HealthBook b = new HealthBook();
		b.odd("x", 1, "a".repeat(500) + "\nb");
		assertEquals(HealthBook.MAX_LINE, b.get("x").lastOddLine.length());
	}

	@Test
	void jsonRoundTripKeepsUnknownReadersAndAddsThisRun() {
		HealthBook a = new HealthBook();
		a.hit("chat.sacks", 100, "3.18.0");
		a.hit("future.reader", 150, "4.0.0");
		a.error("menu.hotm", 120, "Boom", "menu");
		String json = a.toJson();

		HealthBook b = new HealthBook();
		b.hit("chat.sacks", 300, "3.18.0"); // counted before the file finished loading
		b.load(json, id -> !id.startsWith("future."));
		HealthBook.Entry s = b.get("chat.sacks");
		assertEquals(2, s.count);
		assertEquals(100, s.first);
		assertEquals(300, s.last);
		assertEquals(1, b.get("menu.hotm").errors);
		assertTrue(b.toJson().contains("future.reader"), "readers of other versions survive a save");
	}

	@Test
	void loadToleratesOddFiles() {
		HealthBook b = new HealthBook();
		b.load("{\"formatVersion\":1}", id -> true);
		b.load("{\"readers\":{\"chat.sacks\":{\"count\":\"x\",\"version\":null},\"bad\":5}}", id -> true);
		assertEquals(0, b.get("chat.sacks").count);
	}

	@Test
	void clearForgetsEverything() {
		HealthBook b = new HealthBook();
		b.hit("chat.sacks", 1, "v");
		b.load("{\"readers\":{\"future\":{\"count\":3}}}", id -> !id.equals("future"));
		b.clear(50);
		assertFalse(b.get("chat.sacks").seen());
		assertEquals(50, b.clearedAt());
		assertFalse(b.toJson().contains("future"));
		assertTrue(b.takeDirty());
		assertFalse(b.takeDirty());
	}

	@Test
	void catalogIdsAreUnique() {
		Set<String> ids = new HashSet<>();
		for (Readers.Reader r : Readers.ALL) assertTrue(ids.add(r.id()), r.id());
		assertTrue(Readers.ALL.size() >= 50);
	}

	/** Every id the code reports must be in the catalog, or the page would never show it. */
	@Test
	void everyReportedIdIsInTheCatalog() throws Exception {
		Pattern call = Pattern.compile("Health\\.(?:hit|odd|error|guard)\\(\"([a-z0-9.]+)\"");
		List<String> missing = new ArrayList<>();
		Set<String> used = new HashSet<>();
		try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
			for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				String src = Files.readString(f);
				// Ids picked by a switch arm ("case X -> \"chat.fish.trophy\"", also "case X -> inRun ? \"a\" : null"), in the hit
				// call or in a helper such as DungeonText.readerId, count as reported.
				Matcher arm = Pattern.compile("case [^\\n]*?->([^;\\n]*)").matcher(src);
				while (arm.find()) {
					Matcher lit = Pattern.compile("\"([a-z0-9.]+)\"").matcher(arm.group(1));
					while (lit.find()) if (Readers.known(lit.group(1))) used.add(lit.group(1));
				}
				// Ids inside a hit call, also when it picks one ("hit(buff != null ? \"a\" : \"b\")").
				Matcher hit = Pattern.compile("Health\\.hit\\(([^;\\n]*)").matcher(src);
				while (hit.find()) {
					Matcher id = Pattern.compile("\"([a-z0-9.]+)\"").matcher(hit.group(1));
					while (id.find()) if (Readers.known(id.group(1))) used.add(id.group(1));
				}
				Matcher m = call.matcher(src);
				while (m.find()) {
					if (!Readers.known(m.group(1))) missing.add(m.group(1) + " in " + f.getFileName());
				}
			}
		}
		assertEquals(List.of(), missing);
		// QA1 (4.0.0-beta.33): a reader that only runs inside Health.guard but never calls Health.hit can never
		// show as seen (tab.progression did that until 4.0.0-beta.33), so guard, odd and error do not count.
		List<String> unused = new ArrayList<>();
		for (Readers.Reader r : Readers.ALL) if (!used.contains(r.id())) unused.add(r.id());
		assertEquals(List.of(), unused, "catalog entries that never report a match with Health.hit");
	}

	@Test
	void reportListsErrorsFirstAndHowToTest() {
		HealthBook.Entry seen = new HealthBook.Entry();
		seen.count = 4; seen.first = 1; seen.last = 2; seen.version = "3.18.0";
		HealthBook.Entry bad = new HealthBook.Entry();
		bad.errors = 1; bad.lastError = "Boom"; bad.lastErrorLine = "menu \"Mining Sack\"";
		List<Health.Row> rows = List.of(
				new Health.Row(Readers.get("chat.sacks"), seen, Health.state(seen)),
				new Health.Row(Readers.get("menu.hotm"), new HealthBook.Entry(), Health.State.NEVER),
				new Health.Row(Readers.get("menu.sacks"), bad, Health.state(bad)));
		String r = Health.report(rows, "3.18.0", 0);
		assertTrue(r.contains("1 seen, 1 never seen, 1 with errors"), r);
		assertTrue(r.indexOf("== ERRORS ==") < r.indexOf("== NEVER SEEN ==") && r.indexOf("== NEVER SEEN ==") < r.indexOf("== SEEN =="), r);
		assertTrue(r.contains("how: Open /hotm"), r);
		assertTrue(r.contains("on: menu \"Mining Sack\""), r);
	}
}
