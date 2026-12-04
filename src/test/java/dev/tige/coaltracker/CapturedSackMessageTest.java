package dev.tige.coaltracker;

import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.tracking.SackMessages;
import dev.tige.coaltracker.tracking.Tracker;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Built from a real "[Sacks]" message captured in the Crystal Hollows on 2026-11-14. */
class CapturedSackMessageTest {
	private static final String HOVER = """
			Added items:
			  +79 Enchanted Coal (Enchanted Mining Sack)
			  +35 Enchanted Hard Stone (Enchanted Mining Sack)
			  +5 Enchanted Redstone Dust (Enchanted Mining Sack)
			  +125 Iron Ingot (Mining Sack, Mining Sack)

			This message can be disabled in the settings.

			NPC Sell Price: 33,850.0 Coins
			Bazaar Buy Price: 121,265.9 Coins
			Bazaar Sell Price: 92,463.9 Coins""";

	/** Hypixel attaches the same tooltip to "+244" and to " items". */
	private static Component message() {
		HoverEvent hover = new HoverEvent.ShowText(Component.literal(HOVER));
		MutableComponent msg = Component.literal("§6[Sacks] ");
		msg.append(Component.literal("§a+244").withStyle(s -> s.withHoverEvent(hover)));
		msg.append(Component.literal("§e items").withStyle(s -> s.withHoverEvent(hover)));
		msg.append(Component.literal("§e."));
		msg.append(Component.literal("§8 (Last 30s.)"));
		return msg;
	}

	@Test
	void realHoverTextParses() {
		long[] u = SackMessages.unitsAdded(HOVER);
		assertEquals(79 * 160, u[0]);
		assertEquals(35 * 576, u[1]);
	}

	@Test
	void repeatedTooltipIsReadOnce() {
		Set<String> hovers = TextUtil.distinctHovers(message());
		assertEquals(1, hovers.size());
	}

	@Test
	void sackMessageIsCountedOnceNotTwice() {
		Tracker t = new Tracker();
		for (String hover : TextUtil.distinctHovers(message())) t.onSackGain(SackMessages.unitsAdded(hover));
		assertEquals(79 * 160, t.session.units[0]);
		assertEquals(35 * 576, t.session.units[1]);
	}

	@Test
	void rawItemsCompactedOnTheWayToTheSackAreCountedOnce() {
		// Tige's setup: raw coal lands in the inventory, is compacted and moves to the sack.
		Tracker t = new Tracker();
		long now = 1_000_000;
		long[] inv = new long[MaterialRegistry.size()];
		t.onInventory(inv.clone(), false, now);
		for (int i = 0; i < 79; i++) {            // 79 x 160 coal pass through the inventory
			inv[0] = 160;
			t.onInventory(inv.clone(), false, now += 50);
			inv[0] = 0;
			t.onInventory(inv.clone(), false, now += 50);
		}
		final long sackAt = now + 1_000;
		t.clock = () -> sackAt;
		for (String hover : TextUtil.distinctHovers(message())) t.onSackGain(SackMessages.unitsAdded(hover));
		assertEquals(79 * 160, t.session.units[0]);
	}

	@Test
	void otherMaterialsInTheSameMessageAreNowTrackedToo() {
		SackMessages.Parsed p = SackMessages.parse(HOVER);
		assertEquals(5 * 160, p.added()[MaterialRegistry.byKey("REDSTONE").index]);
		assertEquals(125, p.added()[MaterialRegistry.byKey("IRON").index]);
		assertEquals(0, p.untracked().size());
	}
}
