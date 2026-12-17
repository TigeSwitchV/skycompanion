package dev.tige.coaltracker.health;

import dev.tige.coaltracker.data.Activity;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** The check list (4.0.0-beta.30, idea QA2): catalog, answers, order and the saved file. */
class CheckListTest {
	private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)(?:-beta\\.(\\d+))?");

	@Test
	void catalogIsWellFormed() {
		Set<String> ids = new HashSet<>();
		assertTrue(Checks.ALL.size() >= 60, "the list covers the unconfirmed pile");
		for (Checks.Check c : Checks.ALL) {
			assertTrue(ids.add(c.id()), "duplicate " + c.id());
			assertTrue(c.id().matches("[a-z]+\\.[a-z]+"), "id shape: " + c.id());
			assertFalse(c.name().isBlank(), c.id());
			assertFalse(c.howTo().isBlank(), c.id());
			assertTrue(c.howTo().length() <= 80, "one short line: " + c.id() + " (" + c.howTo().length() + ")");
			assertTrue(VERSION.matcher(c.since()).matches(), "since is a version: " + c.id());
			for (String r : c.readers()) assertTrue(Readers.known(r), c.id() + " needs unknown reader " + r);
		}
	}

	@Test
	void noCheckIsNewerThanTheMod() throws Exception {
		String props = Files.readString(Path.of("gradle.properties"));
		Matcher m = Pattern.compile("(?m)^version=(.+)$").matcher(props);
		assertTrue(m.find());
		long mod = order(m.group(1).trim());
		for (Checks.Check c : Checks.ALL) assertTrue(order(c.since()) <= mod, c.id() + " since " + c.since() + " is newer than the mod");
	}

	/** Version as one number; a beta sorts before its release. */
	private static long order(String v) {
		Matcher m = VERSION.matcher(v);
		assertTrue(m.matches(), v);
		long beta = m.group(4) == null ? 9999 : Long.parseLong(m.group(4));
		return ((Long.parseLong(m.group(1)) * 1000 + Long.parseLong(m.group(2))) * 1000 + Long.parseLong(m.group(3))) * 10000 + beta;
	}

	@Test
	void answersAndChangedSince() {
		CheckBook b = new CheckBook();
		assertEquals(CheckBook.Status.OPEN, CheckBook.status("3.0.0", b.get("hud.cards")));
		b.answer("hud.cards", CheckBook.Answer.WORKS, "3.0.0", "4.0.0-beta.30", 100);
		assertEquals(CheckBook.Status.WORKS, CheckBook.status("3.0.0", b.get("hud.cards")));
		// The feature changed in a later version: the line is open again.
		CheckBook.Status changed = CheckBook.status("4.0.0-beta.30", b.get("hud.cards"));
		assertEquals(CheckBook.Status.CHANGED, changed);
		assertTrue(changed.open());
		b.undo("hud.cards");
		assertNull(b.get("hud.cards"));
	}

	@Test
	void reasonOnlyForBroken() {
		CheckBook b = new CheckBook();
		b.answer("a.b", CheckBook.Answer.WORKS, "1.0.0", "v", 1);
		b.reason("a.b", "Wrong number");
		assertEquals("", b.get("a.b").reason, "Works has no reason");
		b.answer("a.b", CheckBook.Answer.BROKEN, "1.0.0", "v", 2);
		b.reason("a.b", "Wrong number");
		assertEquals("Wrong number", b.get("a.b").reason);
		b.reason("a.b", CheckBook.REASONS.get(0));
		assertEquals("", b.get("a.b").reason, "Not said clears it");
	}

	@Test
	void jsonRoundTripKeepsOtherVersionsAndThisRunWins() {
		CheckBook a = new CheckBook();
		a.answer("hud.cards", CheckBook.Answer.WORKS, "3.18.1", "4.0.0-beta.30", 100);
		a.answer("hud.opacity", CheckBook.Answer.BROKEN, "3.19.0", "4.0.0-beta.30", 110);
		a.reason("hud.opacity", "Looks wrong");
		a.answer("future.thing", CheckBook.Answer.SKIP, "9.0.0", "9.0.0", 120);
		String json = a.toJson();

		CheckBook b = new CheckBook();
		b.answer("hud.cards", CheckBook.Answer.BROKEN, "3.18.1", "4.0.0-beta.30", 300); // answered before the file finished loading
		b.load(json, id -> !id.startsWith("future."));
		assertEquals(CheckBook.Answer.BROKEN, b.get("hud.cards").answer);
		CheckBook.Entry o = b.get("hud.opacity");
		assertEquals(CheckBook.Answer.BROKEN, o.answer);
		assertEquals("Looks wrong", o.reason);
		assertEquals("3.19.0", o.since);
		assertEquals(110, o.at);
		assertNull(b.get("future.thing"));
		assertTrue(b.toJson().contains("future.thing"), "answers of other versions survive a save");
	}

	@Test
	void loadToleratesOddFiles() {
		CheckBook b = new CheckBook();
		b.load("{\"formatVersion\":1}", id -> true);
		b.load("{\"answers\":{\"x.y\":{\"state\":\"maybe\"},\"bad\":5,\"z.w\":{\"state\":\"works\",\"at\":\"x\"}}}", id -> true);
		assertNull(b.get("x.y"), "an unknown state is kept aside, not read");
		assertTrue(b.toJson().contains("maybe"));
		assertEquals(0, b.get("z.w").at);
	}

	@Test
	void orderPutsChangedThenSeenFirstAndAnsweredLast() {
		Checks.Check seen = new Checks.Check("t.seen", null, "Seen", "how", "1.0.0", List.of("chat.sacks"));
		Checks.Check none = new Checks.Check("t.none", null, "No reader", "how", "1.0.0", List.of());
		Checks.Check never = new Checks.Check("t.never", null, "Never", "how", "1.0.0", List.of("menu.hotm"));
		Checks.Check works = new Checks.Check("t.works", null, "Works", "how", "1.0.0", List.of());
		Checks.Check changed = new Checks.Check("t.changed", null, "Changed", "how", "2.0.0", List.of("menu.hotm"));
		Checks.Check mining = new Checks.Check("t.mining", Activity.MINING, "Mining", "how", "1.0.0", List.of("chat.sacks"));
		CheckBook b = new CheckBook();
		b.answer("t.works", CheckBook.Answer.WORKS, "1.0.0", "v", 1);
		b.answer("t.changed", CheckBook.Answer.WORKS, "1.0.0", "v", 1);
		List<Checks.Line> lines = Checks.lines(List.of(mining, works, never, none, seen, changed), b, "chat.sacks"::equals);
		assertEquals(List.of("t.changed", "t.seen", "t.none", "t.never", "t.works", "t.mining"), lines.stream().map(l -> l.check().id()).toList());
		assertArrayEquals(new int[]{5, 1, 0, 0}, Checks.counts(lines));
		assertEquals(Checks.Ready.SEEN, lines.get(1).ready());
		assertEquals(Checks.Ready.NO_READER, lines.get(2).ready());
	}

	@Test
	void justAnsweredKeepsItsPlace() {
		Checks.Check one = new Checks.Check("t.one", null, "One", "how", "2.0.0", List.of());
		Checks.Check two = new Checks.Check("t.two", null, "Two", "how", "1.0.0", List.of("chat.sacks"));
		CheckBook b = new CheckBook();
		b.answer("t.one", CheckBook.Answer.WORKS, "1.0.0", "v", 1); // changed since: first
		List<Checks.Line> before = Checks.lines(List.of(one, two), b, "chat.sacks"::equals);
		assertEquals("t.one", before.get(0).check().id());
		int rank = Checks.rank(before.get(0));
		b.answer("t.one", CheckBook.Answer.BROKEN, "2.0.0", "v", 2);
		assertEquals("t.two", Checks.lines(List.of(one, two), b, "chat.sacks"::equals).get(0).check().id(), "answered lines go last");
		assertEquals("t.one", Checks.lines(List.of(one, two), b, "chat.sacks"::equals, "t.one", rank).get(0).check().id(), "but not the one just answered");
	}

	@Test
	void partlySeen() {
		Checks.Check c = new Checks.Check("t.two", null, "Two", "how", "1.0.0", List.of("chat.sacks", "menu.hotm"));
		assertEquals(Checks.Ready.PARTLY, Checks.ready(c, "chat.sacks"::equals));
		assertEquals(1, Checks.seenCount(c, "chat.sacks"::equals));
	}

	@Test
	void reportGroupsByAnswer() {
		CheckBook b = new CheckBook();
		b.answer("hud.opacity", CheckBook.Answer.BROKEN, Checks.get("hud.opacity").since(), "4.0.0-beta.30", 1000);
		b.reason("hud.opacity", "Looks wrong");
		b.answer("hud.cards", CheckBook.Answer.WORKS, Checks.get("hud.cards").since(), "4.0.0-beta.30", 1000);
		String r = CheckList.report(Checks.lines(Checks.ALL, b, id -> false));
		assertTrue(r.startsWith("== CHECK LIST =="));
		assertTrue(r.indexOf("-- Broken") < r.indexOf("-- Works"));
		assertTrue(r.contains("hud.opacity | HUD background opacity | broken: Looks wrong on 4.0.0-beta.30"));
		assertTrue(r.contains("mining.gems | Gemstones from sacks | readers seen 0 of 1"));
	}
}
