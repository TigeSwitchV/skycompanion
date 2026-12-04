package dev.tige.coaltracker;

import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.SackMessages;
import dev.tige.coaltracker.tracking.Tracker;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Built from a real "[Sacks]" message captured on 2026-11-17 (capture-20261117-114255), after the
 * SkyBlock update that lets sacks compact items by themselves. In those 30 s there were 4
 * "COMPACT! You found an Enchanted Coal!" and 21 "... Enchanted Hard Stone!" drops; everything else
 * in the higher forms was compacted inside the sack.
 */
class SackAutoCompactTest {
	private static final int COAL = 0, STONE = 1;

	private static final String ADDED = """
			Added items:
			  +74,591 Coal (Mining Sack, Lava Fishing Sack, Mining Sack)
			  +466 Enchanted Coal (Enchanted Mining Sack)
			  +148 Enchanted Hard Stone (Enchanted Mining Sack)
			  +1 Enchanted Iron Ingot (Enchanted Mining Sack)
			  +73,036 Hard Stone (Mining Sack)
			  +191 Iron Ingot (Mining Sack, Mining Sack)

			This message can be disabled in the settings.

			NPC Sell Price: 308,137.0 Coins""";
	private static final String REMOVED = """
			Removed items:
			  -73,920 Coal (Mining Sack, Lava Fishing Sack, Mining Sack)
			  -73,152 Hard Stone (Mining Sack)
			  -160 Iron Ingot (Mining Sack, Mining Sack)

			This message can be disabled in the settings.

			NPC Sell Price: No data""";

	/** "[Sacks] +148,433 items, -147,232 items." with each tooltip on two parts, as in the capture. */
	private static Component message() {
		HoverEvent add = new HoverEvent.ShowText(Component.literal(ADDED));
		HoverEvent rem = new HoverEvent.ShowText(Component.literal(REMOVED));
		MutableComponent msg = Component.literal("§6[Sacks] ");
		msg.append(Component.literal("§a+148,433").withStyle(s -> s.withHoverEvent(add)));
		msg.append(Component.literal("§e items").withStyle(s -> s.withHoverEvent(add)));
		msg.append(Component.literal("§e, "));
		msg.append(Component.literal("§c-147,232").withStyle(s -> s.withHoverEvent(rem)));
		msg.append(Component.literal("§e items").withStyle(s -> s.withHoverEvent(rem)));
		msg.append(Component.literal("§e.§8 (Last 30s.)"));
		return msg;
	}

	private static SackMessages.Parsed parseMessage() {
		return SackMessages.parse(String.join("\n", TextUtil.distinctHovers(message())));
	}

	@Test
	void compactionInsideTheSackIsNotCountedAgain() {
		SackMessages.Parsed p = parseMessage();
		assertEquals(74_591 + 4 * 160, p.added()[COAL]);           // raw coal + 4 Compact drops
		assertEquals(73_036 + 21 * 576, p.added()[STONE]);         // raw hard stone + 21 Compact drops
		assertEquals(191, p.added()[MaterialRegistry.byKey("IRON").index]);
		assertEquals(0, p.removed()[COAL]);
		assertEquals(0, p.removed()[STONE]);
		assertEquals(73_920, p.compacted()[COAL]);
		assertEquals(73_152, p.compacted()[STONE]);
	}

	@Test
	void trackerCountsTheMessageOnce() {
		Tracker t = new Tracker();
		SackMessages.Parsed p = parseMessage();
		t.onSackGain(p.added());
		t.onSackRemoval(p.removed());
		assertEquals(74_591 + 640, t.session.units[COAL]);
		assertEquals(73_036 + 21 * 576, t.session.units[STONE]);
	}

	@Test
	void compactingCoalAlreadyInTheSackAddsNothing() {
		// Sack had coal from before; this window only compacts it.
		SackMessages.Parsed p = SackMessages.parse("Added items:\n  +2 Enchanted Coal (Enchanted Mining Sack)\n"
				+ "Removed items:\n  -320 Coal (Mining Sack)");
		assertEquals(0, p.added()[COAL]);
		assertEquals(0, p.removed()[COAL]);
	}

	@Test
	void withdrawalBeyondTheCompactionIsStillARemoval() {
		// 160 coal compacted, and 64 more taken out to the inventory.
		SackMessages.Parsed p = SackMessages.parse("+1 Enchanted Coal (Enchanted Mining Sack)\n-224 Coal (Mining Sack)");
		assertEquals(0, p.added()[COAL]);
		assertEquals(64, p.removed()[COAL]);
	}

	@Test
	void sameFormAddedAndRemovedIsNotCompaction() {
		// Coal in and coal out is a pickup plus a withdrawal, handled as before.
		SackMessages.Parsed p = SackMessages.parse("+500 Coal (Mining Sack)\n-64 Coal (Mining Sack)");
		assertEquals(500, p.added()[COAL]);
		assertEquals(64, p.removed()[COAL]);
		assertEquals(0, p.compacted()[COAL]);
	}

	@Test
	void enchantedCoalCompactedIntoABlock() {
		SackMessages.Parsed p = SackMessages.parse("+1 Enchanted Block of Coal\n-160 Enchanted Coal\n+10 Coal");
		assertEquals(10, p.added()[COAL]);
		assertEquals(0, p.removed()[COAL]);
	}
}
