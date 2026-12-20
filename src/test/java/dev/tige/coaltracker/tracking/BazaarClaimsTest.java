package dev.tige.coaltracker.tracking;

import dev.tige.coaltracker.collections.CollectionCounter;
import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bazaar-to-sack guard (AC5). The claim line and [Sacks] hover are word for word from Tige's
 * capture-20261217-154009 (a Shift-click on a filled Wheat buy order in "Co-op Bazaar Orders").
 */
class BazaarClaimsTest {
	static final long NOW = 1_797_543_658_000L;
	static final String CLAIM = "[Bazaar] Claimed 576x Wheat worth 345.6 coins bought for 0.6 each!";
	/** Both hovers of "[Sacks] +585 items, -540 items. (Last 5s.)", joined the way the client joins them. */
	static final String WHEAT_HOVER = """
			Added items:
			  +9 Enchanted Bread (Enchanted Agronomy Sack)
			  +576 Wheat (Agronomy Sack, Agronomy Sack)

			This message can be disabled in the settings.
			                   \s
			NPC Sell Price: 1,980.0 Coins
			Bazaar Buy Price: 1,555.3 Coins
			Bazaar Sell Price: 378.9 Coins
			Removed items:
			  -540 Wheat (Agronomy Sack, Agronomy Sack)

			This message can be disabled in the settings.
			                   \s
			NPC Sell Price: No data
			Bazaar Buy Price: No data
			Bazaar Sell Price: No data""";

	static final int COAL = 0;

	@Test
	void readsTheCapturedClaimLine() {
		BazaarClaims b = new BazaarClaims();
		assertTrue(b.onChat(CLAIM, NOW));
		assertEquals(1, b.waiting(NOW));
		assertTrue(b.onChat("[Bazaar] Claimed 70,000x Coal worth 287,000 coins bought for 4.1 each!", NOW));
		assertEquals(2, b.waiting(NOW));
	}

	@Test
	void otherBazaarLinesAreNotClaims() {
		BazaarClaims b = new BazaarClaims();
		assertFalse(b.onChat("[Bazaar] Claiming order...", NOW));
		assertFalse(b.onChat("[Bazaar] Buy Order Setup! 70,000x Coal for 287,000 coins.", NOW));
		assertFalse(b.onChat("[Bazaar] Claimed 1,234,567 coins from selling 100x Coal at 12.3 each!", NOW));
		assertFalse(b.onChat("[Sacks] +585 items, -540 items. (Last 5s.)", NOW));
		assertEquals(0, b.waiting(NOW));
	}

	@Test
	void capturedClaimIsNotCountedAsCollected() {
		// Before the guard: the collection counter took the 576 bought Wheat as farmed.
		CollectionCounter before = counter();
		before.onSackMessage(WHEAT_HOVER, NOW + 5_700);
		assertEquals(576, before.units("WHEAT"));

		BazaarClaims b = new BazaarClaims();
		b.onChat(CLAIM, NOW);
		BazaarClaims.Result r = b.strip(WHEAT_HOVER, NOW + 5_700);
		assertEquals(Map.of("Wheat", 576L), r.skipped());
		assertFalse(r.text().contains("+576 Wheat"));
		// The compaction lines stay, and still cancel out: nothing is counted.
		assertTrue(r.text().contains("+9 Enchanted Bread (Enchanted Agronomy Sack)"));
		assertTrue(r.text().contains("-540 Wheat (Agronomy Sack, Agronomy Sack)"));
		CollectionCounter after = counter();
		after.onSackMessage(r.text(), NOW + 5_700);
		assertEquals(0, after.units("WHEAT"));
		assertEquals(0, b.waiting(NOW + 5_700));
	}

	@Test
	void coalClaimIntoSacksIsNotMined() {
		BazaarClaims b = new BazaarClaims();
		b.onChat("[Bazaar] Claimed 70,000x Coal worth 287,000 coins bought for 4.1 each!", NOW);
		String hover = """
				Added items:
				  +437 Enchanted Coal (Enchanted Mining Sack)
				  +70,200 Coal (Mining Sack)
				Removed items:
				  -69,920 Coal (Mining Sack)""";
		BazaarClaims.Result r = b.strip(hover, NOW + 8_000);
		assertEquals(Map.of("Coal", 70_000L), r.skipped());
		// 200 Coal in the same message were mined: they keep counting, with the sack names.
		assertTrue(r.text().contains("  +200 Coal (Mining Sack)"));
		Tracker t = new Tracker();
		SackMessages.Parsed p = SackMessages.parse(r.text());
		t.onSackGain(p.added());
		t.onSackRemoval(p.removed());
		assertEquals(200, t.session.units[COAL]);
	}

	@Test
	void claimWaitsForALaterMessageAndOnlyFor45Seconds() {
		BazaarClaims b = new BazaarClaims();
		b.onChat("[Bazaar] Claimed 100x Coal worth 410 coins bought for 4.1 each!", NOW);
		// A message with something else first: the claim keeps waiting.
		BazaarClaims.Result other = b.strip("  +50 Hard Stone (Mining Sack)", NOW + 1_000);
		assertFalse(other.any());
		assertEquals("  +50 Hard Stone (Mining Sack)", other.text());
		assertEquals(1, b.waiting(NOW + 1_000));
		// Too late: a sack message covers at most the last 30 s, so this Coal was mined.
		BazaarClaims.Result late = b.strip("  +100 Coal (Mining Sack)", NOW + BazaarClaims.TTL_MS + 1);
		assertFalse(late.any());
		assertEquals(0, b.waiting(NOW + BazaarClaims.TTL_MS + 1));
	}

	@Test
	void claimSplitOverTwoMessagesAndTwoClaimsAddUp() {
		BazaarClaims b = new BazaarClaims();
		b.onChat("[Bazaar] Claimed 300x Coal worth 1,230 coins bought for 4.1 each!", NOW);
		b.onChat("[Bazaar] Claimed 200x Coal worth 820 coins bought for 4.1 each!", NOW + 500);
		BazaarClaims.Result first = b.strip("  +400 Coal (Mining Sack)", NOW + 2_000);
		assertEquals(Map.of("Coal", 400L), first.skipped());
		assertEquals("", first.text());
		BazaarClaims.Result second = b.strip("  +150 Coal (Mining Sack)", NOW + 9_000);
		assertEquals(Map.of("Coal", 100L), second.skipped());
		assertEquals("  +50 Coal (Mining Sack)", second.text());
		assertEquals(0, b.waiting(NOW + 9_000));
	}

	@Test
	void removedLinesAndOtherItemsAreLeftAlone() {
		BazaarClaims b = new BazaarClaims();
		b.onChat("[Bazaar] Claimed 64x Coal worth 262 coins bought for 4.1 each!", NOW);
		String hover = "  -64 Coal (Mining Sack)\n  +64 Enchanted Coal (Enchanted Mining Sack)";
		BazaarClaims.Result r = b.strip(hover, NOW + 1_000);
		assertFalse(r.any());
		assertEquals(hover, r.text());
	}

	@Test
	void gemstoneIconsDoNotStopTheMatch() {
		BazaarClaims b = new BazaarClaims();
		b.onChat("[Bazaar] Claimed 3x Fine Ruby Gemstone worth 1,200,000 coins bought for 400,000 each!", NOW);
		BazaarClaims.Result r = b.strip("  +3 \uE01C Fine Ruby Gemstone (Gemstones Sack)", NOW + 1_000);
		assertEquals(Map.of("Fine Ruby Gemstone", 3L), r.skipped());
		assertEquals("", r.text());
	}

	@Test
	void sessionListAndWording() {
		BazaarClaims b = new BazaarClaims();
		b.onChat(CLAIM, NOW);
		b.strip(WHEAT_HOVER, NOW + 5_000);
		b.onChat("[Bazaar] Claimed 70,000x Coal worth 287,000 coins bought for 4.1 each!", NOW + 60_000);
		b.strip("  +70,000 Coal (Mining Sack)", NOW + 65_000);
		Map<String, Long> all = b.skippedSince(NOW);
		assertEquals("576 Wheat, 70,000 Coal", BazaarClaims.describe(all));
		assertEquals("70,000 Coal", BazaarClaims.describe(b.skippedSince(NOW + 30_000)));
		assertTrue(b.skippedSince(NOW + 100_000).isEmpty());
	}

	@Test
	void noClaimsMeansTheTextIsUntouched() {
		BazaarClaims b = new BazaarClaims();
		BazaarClaims.Result r = b.strip(WHEAT_HOVER, NOW);
		assertFalse(r.any());
		assertEquals(WHEAT_HOVER, r.text());
	}

	private static CollectionCounter counter() {
		CollectionCounter c = new CollectionCounter();
		c.zone = ZoneOffset.UTC;
		return c;
	}
}
