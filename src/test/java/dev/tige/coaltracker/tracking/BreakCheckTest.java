package dev.tige.coaltracker.tracking;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Client-side breaking check (M30). The flow tests copy what 26.2's ClientLevel does, checked against the game code:
 * a predicted break goes through {@code setBlock} (the hook's client side); the server's update arrives through
 * {@code setServerVerifiedBlockState} (the server side); when the server's acknowledgement disagrees with the
 * prediction, {@code syncBlockState} puts the server's block back through {@code setBlock} again.
 */
class BreakCheckTest {
	/** A tiny stand-in for the client world plus BlockWatch's decision, without Minecraft classes. */
	private static final class World {
		final Map<Long, String> blocks = new HashMap<>();
		final BlockCounter counter = new BlockCounter();
		final BreakCheck check = new BreakCheck();
		/** The Golemforge and the Deep Caverns: a mined ore turns into stone. */
		boolean oresLeaveBlock = false;

		void change(long pos, String newId, boolean fromServer, long now) {
			String old = blocks.getOrDefault(pos, "air");
			boolean newAir = newId.equals("air");
			if (!newAir && !newId.equals("bedrock")) {
				if (!fromServer && old.equals("air")) {
					String back = check.onClientPutBack(newId, pos, now);
					if (back != null) counter.unMined(back, pos);
				}
			}
			if (newAir || newId.equals("bedrock") || oresLeaveBlock) {
				BreakCheck.Kind kind = BreakCheck.classify(old, !old.equals("air"), newId, newAir, oresLeaveBlock);
				if (kind == BreakCheck.Kind.LEFT_BEDROCK) check.onLeftBedrock();
				else if (kind == BreakCheck.Kind.BROKEN && counter.onMined(old, pos, now)) check.onCounted(old, pos, fromServer, now);
			}
			blocks.put(pos, newId);
		}
	}

	@Test
	void classifiesBreaksAndPutBacks() {
		assertEquals(BreakCheck.Kind.BROKEN, BreakCheck.classify("stone", true, "air", true));
		assertEquals(BreakCheck.Kind.LEFT_BEDROCK, BreakCheck.classify("polished_diorite", true, "bedrock", false)); // Dwarven Mines
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("air", false, "air", true));
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("bedrock", true, "air", true));
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("air", false, "bedrock", false));
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("water", false, "air", true)); // fluids are not mined
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("stone", true, "cobblestone", false));
		assertEquals(BreakCheck.Kind.PUT_BACK, BreakCheck.classify("air", false, "stone", false));
		assertEquals(BreakCheck.Kind.PUT_BACK, BreakCheck.classify("bedrock", true, "polished_diorite", false)); // regrowing
	}

	@Test
	void serverSideBreakCountsOnce() {
		// Today on Hypixel: the server breaks the block and tells the client.
		World w = new World();
		w.blocks.put(1L, "stone");
		w.change(1L, "air", true, 1_000);
		assertEquals(1, w.counter.total());
		assertEquals(1, w.check.serverBreaks());
		assertEquals(0, w.check.clientBreaks());
	}

	@Test
	void predictedBreakPlusServerAckCountsOnce() {
		// Client-side breaking: the client removes the block, then the server's update and acknowledgement agree.
		World w = new World();
		w.blocks.put(1L, "stone");
		w.change(1L, "air", false, 1_000);   // predicted break
		w.change(1L, "air", true, 1_080);    // server update: already air, nothing new
		assertEquals(1, w.counter.total());
		assertEquals(1, w.check.clientBreaks());
		assertEquals(0, w.check.serverBreaks());
		assertEquals(0, w.check.ghosts());
	}

	@Test
	void refusedPredictionIsTakenBackAndCountsOnceWhenMinedAgain() {
		World w = new World();
		w.blocks.put(1L, "stone");
		w.change(1L, "air", false, 1_000);   // predicted break
		w.change(1L, "stone", false, 1_120); // server refused: the acknowledgement puts the block back
		assertEquals(0, w.counter.total());
		assertEquals(1, w.check.ghosts());
		assertNull(w.counter.byBlock().get("stone"));
		w.change(1L, "air", false, 1_300);   // mined again, this time it sticks
		assertEquals(1, w.counter.total());
		assertEquals(1, w.counter.byBlock().get("stone"));
	}

	@Test
	void onlyTheSameBlockSoonAfterIsAGhost() {
		World w = new World();
		w.blocks.put(1L, "stone");
		w.blocks.put(2L, "coal_ore");
		w.change(1L, "air", false, 1_000);
		w.change(1L, "cobblestone", false, 1_100);         // a different block: not a refused break
		w.change(2L, "air", false, 1_000);
		w.change(2L, "coal_ore", false, 1_000 + BreakCheck.GHOST_MS); // too late: the block grew back
		assertEquals(2, w.counter.total());
		assertEquals(0, w.check.ghosts());
		// The server putting a block back is regrowth, never a ghost.
		w.blocks.put(3L, "stone");
		w.change(3L, "air", false, 5_000);
		w.change(3L, "stone", true, 5_050);
		assertEquals(3, w.counter.total());
	}

	@Test
	void bedrockLeftBehindIsNotCountedButNoted() {
		// Tige, 2026-12-17: blocks that turn into bedrock stay uncounted.
		World w = new World();
		w.blocks.put(1L, "prismarine");
		w.change(1L, "bedrock", true, 1_000);            // Mithril mined, bedrock left behind
		w.change(1L, "prismarine", true, 30_000);        // grows back
		w.change(1L, "bedrock", true, 31_000);           // mined again
		assertEquals(0, w.counter.total());
		assertEquals(2, w.check.bedrockBreaks());
		// Predicted to air, server says bedrock: the predicted break counts once, the bedrock adds nothing.
		w.blocks.put(2L, "polished_diorite");
		w.change(2L, "air", false, 40_000);
		w.change(2L, "bedrock", false, 40_090);
		assertEquals(1, w.counter.total());
	}

	@Test
	void bedrockKeepsTheWarningQuiet() {
		// Mining Mithril for minutes counts nothing, but each bedrock block shows mining works.
		BreakCheck c = new BreakCheck();
		long t = 0;
		for (int i = 0; i < 4_000; i++, t += 50) {
			if (i % 40 == 0) c.onLeftBedrock();
			assertFalse(c.onTick(true, 0, t));
		}
	}

	@Test
	void warnsOnceAfterAMinuteOfHittingWithNothingCounted() {
		BreakCheck c = new BreakCheck();
		long t = 0;
		boolean warned = false;
		for (int i = 0; i < 1_150; i++, t += 50) warned |= c.onTick(true, 0, t); // 57.5 s
		assertFalse(warned);
		for (int i = 0; i < 100; i++, t += 50) {
			if (c.onTick(true, 0, t)) {
				assertFalse(warned, "only once per session");
				warned = true;
			}
		}
		assertTrue(warned);
		assertTrue(c.warnedAt() > 0);
		c.reset();
		assertEquals(0, c.warnedAt());
	}

	@Test
	void countedBlocksIdleTimeAndLagDoNotWarn() {
		BreakCheck c = new BreakCheck();
		long t = 0;
		long total = 0;
		for (int i = 0; i < 4_000; i++, t += 50) {
			if (i % 40 == 0) total++; // a block every 2 s
			assertFalse(c.onTick(true, total, t));
		}
		assertTrue(c.hitWithoutCountMs() <= 2_000);
		// Standing still with the key up adds nothing, however long.
		long before = c.hitWithoutCountMs();
		assertFalse(c.onTick(false, total, t += 600_000));
		assertEquals(before, c.hitWithoutCountMs());
		// One huge lag spike between two hitting ticks adds at most a quarter second.
		c.onTick(true, total, t);
		c.onTick(true, total, t + 120_000);
		assertTrue(c.hitWithoutCountMs() <= before + BreakCheck.MAX_STEP_MS);
	}

	@Test
	void oreTurningIntoStoneCountsOnlyWhereOresDoThat() {
		assertEquals(BreakCheck.Kind.BROKEN, BreakCheck.classify("copper_ore", true, "stone", false, true));
		assertEquals(BreakCheck.Kind.BROKEN, BreakCheck.classify("raw_copper_block", true, "stone", false, true));
		assertEquals(BreakCheck.Kind.BROKEN, BreakCheck.classify("iron_ore", true, "bedrock", false, true));
		assertEquals(BreakCheck.Kind.BROKEN, BreakCheck.classify("copper_ore", true, "air", true, true));
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("copper_ore", true, "stone", false, false)); // any other island
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("stone", true, "copper_ore", false, true)); // growing back
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("stone", true, "cobblestone", false, true)); // not an ore
		assertEquals(BreakCheck.Kind.OTHER, BreakCheck.classify("redstone_ore", true, "redstone_ore", false, true)); // only lights up
		assertEquals(BreakCheck.Kind.LEFT_BEDROCK, BreakCheck.classify("polished_diorite", true, "bedrock", false, true));
	}

	@Test
	void golemforgeOreCountsOncePerBreak() {
		World w = new World();
		w.oresLeaveBlock = true;
		w.blocks.put(1L, "copper_ore");
		w.change(1L, "stone", true, 1_000);        // the server breaks it: stone until it grows back
		assertEquals(1, w.counter.total());
		w.change(1L, "copper_ore", true, 6_000);   // grown back
		assertEquals(1, w.counter.total());
		w.change(1L, "stone", true, 7_000);        // mined again
		assertEquals(2, w.counter.total());
		assertEquals(2, w.counter.byBlock().get("copper_ore"));
		assertEquals(0, w.check.bedrockBreaks());
	}

	@Test
	void golemforgeOreBrokenByTheClientFirstCountsOnce() {
		World w = new World();
		w.oresLeaveBlock = true;
		w.blocks.put(1L, "iron_ore");
		w.change(1L, "air", false, 1_000);         // the client's own break
		w.change(1L, "stone", false, 1_080);       // the server's answer: stone, put in place by the client
		assertEquals(1, w.counter.total());
		assertEquals(0, w.check.ghosts());
		// A refused break still comes off the count.
		w.blocks.put(2L, "iron_ore");
		w.change(2L, "air", false, 2_000);
		w.change(2L, "iron_ore", false, 2_080);
		assertEquals(1, w.counter.total());
		assertEquals(1, w.check.ghosts());
	}
}
