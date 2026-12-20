package dev.tige.coaltracker.pets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Pet upgrade timer (G40): Kat's lines from the wiki (unconfirmed) and the per-profile book. */
class KatTest {
	static final long H = 3_600_000L, D = 86_400_000L;

	// ---- KatText

	@Test
	void readsWikiDialogue() {
		KatText.Line s = KatText.parse("[NPC] Kat: I'll get your Scatha upgraded to UNCOMMON in no time!");
		assertEquals(KatText.Kind.STARTED, s.kind());
		assertEquals("Scatha", s.pet());
		assertEquals("UNCOMMON", s.rarity());

		KatText.Line t = KatText.parse("[NPC] Kat: Come back in 1 hour to pick it up!");
		assertEquals(KatText.Kind.TIME, t.kind());
		assertEquals(H, t.ms());
		assertEquals(H, t.unitMs());

		KatText.Line c = KatText.parse("[NPC] Kat: I'm currently taking care of your [Lvl 54] Golden Dragon!");
		assertEquals(KatText.Kind.CARING, c.kind());
		assertEquals("Golden Dragon", c.pet());

		KatText.Line p = KatText.parse("[NPC] Kat: You can pick it up in 6d 23h 59m 12s.");
		assertEquals(KatText.Kind.TIME, p.kind());
		assertEquals(6 * D + 23 * H + 59 * 60_000L + 12_000L, p.ms());
		assertEquals(1_000L, p.unitMs());

		KatText.Line d = KatText.parse("[NPC] Kat: I was able to upgrade your pet Scatha to Uncommon.");
		assertEquals(KatText.Kind.DONE, d.kind());
		assertEquals("UNCOMMON", d.rarity());

		assertEquals(KatText.Kind.FLOWER, KatText.parse("[NPC] Kat: A flower? For me? How sweet!").kind());
		assertEquals(KatText.FLOWER_MS, KatText.parse("[NPC] Kat: A flower? For me? How sweet!").ms());
		assertEquals(KatText.BOUQUET_MS, KatText.parse("[NPC] Kat: A bouquet? For me? How sweet!").ms());
		// The Abiphone puts a phone sign after the name; curly apostrophes are accepted too.
		assertEquals(KatText.Kind.STARTED, KatText.parse("[NPC] Kat: ✆ I’ll get your Bal upgraded to EPIC in no time!").kind());
	}

	@Test
	void ignoresOtherLines() {
		assertNull(KatText.parse("[NPC] Kat: Hey there, I'm Kat the Pet Sitter!"));
		assertNull(KatText.parse("[NPC] Kat: Stop by once it's done, okay?"));
		assertNull(KatText.parse("[NPC] George: Come back in 1 hour to pick it up!"), "only Kat");
		assertNull(KatText.parse("Come back in 1 hour to pick it up!"), "only NPC lines");
		assertNull(KatText.parse("[NPC] Kat: Come back in a bit to pick it up!"), "not a time");
		assertTrue(KatText.isKat("[NPC] Kat: Hey there, I'm Kat the Pet Sitter!"));
		assertFalse(KatText.isKat("[NPC] Kat (Rift): hello"));
	}

	@Test
	void durations() {
		assertArrayEquals(new long[]{6 * H, H}, KatText.duration("6 Hours"));
		assertArrayEquals(new long[]{D, D}, KatText.duration("1 day"));
		assertArrayEquals(new long[]{7 * D, D}, KatText.duration("7 Days"));
		assertArrayEquals(new long[]{2 * D + 3 * H, H}, KatText.duration("2 days and 3 hours"));
		assertArrayEquals(new long[]{2 * D + 3 * H, H}, KatText.duration("2 days, 3 hours"));
		assertArrayEquals(new long[]{H + 59 * 60_000L, 60_000L}, KatText.duration("1h59m"));
		assertArrayEquals(new long[]{H, H}, KatText.duration("an hour"));
		assertArrayEquals(new long[]{30_000L, 1_000L}, KatText.duration("30 seconds"));
		assertArrayEquals(new long[]{150_000L, 60_000L}, KatText.duration("2.5 Minutes"));
		assertNull(KatText.duration("a bit"));
		assertNull(KatText.duration("1 hour or so"));
		assertNull(KatText.duration(""));
	}

	@Test
	void readsMenu() {
		KatText.Menu empty = KatText.menu(List.of(new KatText.MenuItem("Pet Sitter",
				List.of("Place a pet above for Kat to take", "care of!", "", "After some time, your pet Rarity will", "be upgraded!")),
				new KatText.MenuItem("Close", List.of())));
		assertEquals(KatText.MenuState.EMPTY, empty.state(), "the wiki's empty menu");

		KatText.Menu care = KatText.menu(List.of(new KatText.MenuItem("[Lvl 54] Scatha", List.of("Mining Pet")),
				new KatText.MenuItem("Pet Sitter", List.of("Kat is taking care of your pet!", "Time Remaining: 5h 59m"))));
		assertEquals(KatText.MenuState.IN_CARE, care.state());
		assertEquals("Scatha", care.pet());
		assertEquals(5 * H + 59 * 60_000L, care.ms());

		assertEquals(3 * H, KatText.menu(List.of(new KatText.MenuItem("Pet Sitter", List.of("3 hours left")))).ms());
		assertEquals(KatText.MenuState.UNKNOWN, KatText.menu(List.of(new KatText.MenuItem("Pet Sitter", List.of("Left-click to collect")))).state());
		assertTrue(KatText.isMenu("Pet Sitter"));
		assertFalse(KatText.isMenu("Pets"));
	}

	// ---- KatBook

	@Test
	void timerFromChat() {
		KatBook b = new KatBook();
		long now = 1_000_000L;
		assertTrue(b.onLine("p1", KatText.parse("[NPC] Kat: I'll get your Scatha upgraded to UNCOMMON in no time!"), now));
		assertTrue(b.onLine("p1", KatText.parse("[NPC] Kat: Come back in 1 hour to pick it up!"), now));
		KatBook.Care c = b.care("p1");
		assertEquals("Scatha to Uncommon", c.label());
		assertEquals(now + H, c.readyAt);
		assertNull(b.care("p2"), "per profile");
		assertNull(b.dueNotice("p1", now + H - 1));
		String n = b.dueNotice("p1", now + H);
		assertNotNull(n);
		assertTrue(n.contains("Scatha") && n.contains("Uncommon"), n);
		assertNull(b.dueNotice("p1", now + 2 * H), "once");
		assertTrue(b.onLine("p1", KatText.parse("[NPC] Kat: I was able to upgrade your pet Scatha to UNCOMMON."), now + 2 * H));
		assertNull(b.care("p1"), "picked up");
	}

	@Test
	void refreshesAndFlowers() {
		KatBook b = new KatBook();
		long now = 0;
		b.onLine("p", KatText.parse("[NPC] Kat: I'll get your Bal upgraded to LEGENDARY in no time!"), now);
		b.onLine("p", KatText.parse("[NPC] Kat: Come back in 7 days to pick it up!"), now);
		assertTrue(b.onLine("p", KatText.parse("[NPC] Kat: A flower? For me? How sweet!"), now + H));
		KatBook.Care c = b.care("p");
		assertEquals(6 * D, c.readyAt, "one day off");
		assertTrue(c.estimate);
		b.onLine("p", KatText.parse("[NPC] Kat: I'm currently taking care of your Bal!"), now + 2 * H);
		b.onLine("p", KatText.parse("[NPC] Kat: You can pick it up in 5d 20h."), now + 2 * H);
		c = b.care("p");
		assertFalse(c.estimate, "Kat's own time replaces the estimate");
		assertEquals(2 * H + 5 * D + 20 * H, c.readyAt);
		assertEquals("Bal to Legendary", c.label());
		// A bouquet never moves the time into the past.
		b.onLine("p", KatText.parse("[NPC] Kat: A bouquet? For me? How sweet!"), now + 3 * D);
		assertEquals(now + 3 * D, b.care("p").readyAt);
		assertNotNull(b.dueNotice("p", now + 3 * D));
		// Kat later says more time is left (our time was early): one more notice when it is.
		b.onLine("p", KatText.parse("[NPC] Kat: You can pick it up in 2 hours."), now + 3 * D);
		assertNull(b.dueNotice("p", now + 3 * D + H));
		assertNotNull(b.dueNotice("p", now + 3 * D + 2 * H));
	}

	@Test
	void flowerWithoutPetDoesNothing() {
		KatBook b = new KatBook();
		assertFalse(b.onLine("p", KatText.parse("[NPC] Kat: A flower? For me? How sweet!"), 0));
		assertNull(b.care("p"));
		assertFalse(b.onLine("p", null, 0));
	}

	@Test
	void menuSetsAndClears() {
		KatBook b = new KatBook();
		long now = 100 * D;
		KatText.Menu care = new KatText.Menu(KatText.MenuState.IN_CARE, "Scatha", 3 * H, 60_000L);
		assertTrue(b.onMenu("p", care, now));
		assertEquals(now + 3 * H, b.care("p").readyAt);
		assertEquals("Scatha", b.care("p").label(), "target not known from the menu");
		assertEquals("menu", b.care("p").source);
		assertTrue(b.onMenu("p", new KatText.Menu(KatText.MenuState.EMPTY, "", 0, 0), now + H));
		assertNull(b.care("p"), "the menu says Kat has no pet");
		// A pet handed over a moment ago survives the empty slot.
		b.onLine("p", KatText.parse("[NPC] Kat: I'll get your Scatha upgraded to RARE in no time!"), now);
		assertFalse(b.onMenu("p", new KatText.Menu(KatText.MenuState.EMPTY, "", 0, 0), now + 2_000));
		assertNotNull(b.care("p"));
	}

	@Test
	void caringAnotherPetDropsTheOldTarget() {
		KatBook b = new KatBook();
		b.onLine("p", KatText.parse("[NPC] Kat: I'll get your Scatha upgraded to RARE in no time!"), 0);
		b.onLine("p", KatText.parse("[NPC] Kat: I'm currently taking care of your Bal!"), 10);
		assertEquals("Bal", b.care("p").label());
	}

	@Test
	void savesAndKeepsUnknownFields() {
		KatBook b = new KatBook();
		b.load("{\"formatVersion\":1,\"future\":5,\"profiles\":{\"a\":{\"care\":{\"pet\":\"Scatha\",\"target\":\"RARE\",\"readyAt\":5000,\"unitMs\":3600000,"
				+ "\"readAt\":10,\"source\":\"chat\",\"estimate\":false,\"notified\":false,\"newField\":\"x\"},\"other\":1},\"b\":{\"other\":2}}}");
		assertEquals("Scatha to Rare", b.care("a").label());
		assertEquals(5000, b.care("a").readyAt);
		JsonObject out = JsonParser.parseString(b.toJson()).getAsJsonObject();
		assertEquals(5, out.get("future").getAsInt());
		assertEquals(1, out.get("formatVersion").getAsInt());
		JsonObject a = out.getAsJsonObject("profiles").getAsJsonObject("a");
		assertEquals(1, a.get("other").getAsInt());
		assertEquals("x", a.getAsJsonObject("care").get("newField").getAsString());
		assertEquals(2, out.getAsJsonObject("profiles").getAsJsonObject("b").get("other").getAsInt());
		// Picked up: the care goes, the profile's other fields stay.
		b.onLine("a", KatText.parse("[NPC] Kat: I was able to upgrade your pet Scatha to RARE."), 6000);
		JsonObject after = JsonParser.parseString(b.toJson()).getAsJsonObject().getAsJsonObject("profiles").getAsJsonObject("a");
		assertFalse(after.has("care"));
		assertEquals(1, after.get("other").getAsInt());
		// Round trip.
		KatBook c = new KatBook();
		c.load(new KatBook().toJson());
		assertNull(c.care("a"));
	}
}
