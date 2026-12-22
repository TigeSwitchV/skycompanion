package dev.tige.coaltracker.fishing;

import dev.tige.coaltracker.fishing.HubChallengeText.Creature;
import dev.tige.coaltracker.fishing.HubChallengeText.MenuItem;
import dev.tige.coaltracker.fishing.HubChallengeText.State;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Hub Fishing Challenge (idea S25). Menu text from the wiki's copy (Angler Marvin/UI, 2026-12-22). */
class HubChallengeTest {
	private static final String P = "profile";
	private static final String RED = "red_stained_glass_pane";

	private static MenuItem item(String name, String item, String last, String... rewards) {
		List<String> lore = new ArrayList<>(List.of("Catch this Hub Sea Creature to", "unlock the following rewards:"));
		for (String r : rewards) lore.add("  " + r);
		lore.add(" ");
		if (last != null) lore.add(last);
		return new MenuItem(name, item, lore);
	}

	private static MenuItem walker(String item, String last) {
		return item("[Lvl 1] Sea Walker (COMMON)", item, last, "[Lvl 1] Dolphin", "Box of Common Bait Recipe", "+100 Fishing Experience", "+1 SkyBlock XP");
	}

	private static MenuItem hydra(String item, String last) {
		return item("[Lvl 124] Water Hydra (MYTHIC)", item, last, "Massive Dolphin Charm", "Box of Mythic Bait Recipe", "+1,500 Fishing Experience", "+6 SkyBlock XP");
	}

	private static State read(MenuItem it) {
		return HubChallengeText.menu(List.of(it)).get(0).state();
	}

	@Test
	void readsTheWikisMenu() {
		List<MenuItem> items = List.of(
				new MenuItem("Hub Sea Creatures", "player_head", List.of("There are 6 different Hub Sea", "Creatures that Angler Marvin wants", "", "COMMON Sea Walker: 50% (5000 Weight)")),
				walker("player_head", "CATCH TO CLAIM REWARDS"), hydra("player_head", "CATCH TO CLAIM REWARDS"),
				walker(RED, "CATCH TO CLAIM REWARDS"), hydra(RED, "CATCH TO CLAIM REWARDS"),
				new MenuItem("Lost Rewards Shop", "chest", List.of("Buy back any rewards you may have", "lost!", "", "Click to view!")),
				new MenuItem("Close", "barrier", List.of()));
		List<Creature> c = HubChallengeText.menu(items);
		assertEquals(List.of("Sea Walker", "Water Hydra"), c.stream().map(Creature::name).toList());
		assertEquals("COMMON", c.get(0).rarity());
		assertEquals(State.MISSING, c.get(0).state());
		assertEquals(List.of("[Lvl 1] Dolphin", "Box of Common Bait Recipe", "+100 Fishing Experience", "+1 SkyBlock XP"), c.get(0).rewards());
		assertEquals("Dolphin Pet", c.get(0).mainReward());
		assertEquals("Massive Dolphin Charm", c.get(1).mainReward());
		assertTrue(HubChallengeText.isMenu("Hub Fishing Challenge"));
		assertFalse(HubChallengeText.isMenu("Lost Rewards Shop"));
		assertFalse(HubChallengeText.isMenu(null));
	}

	@Test
	void caughtWordingAndPaneColours() {
		assertEquals(State.READY, read(walker("player_head", "CLICK TO CLAIM REWARDS")));
		assertEquals(State.READY, read(walker("player_head", "You haven't claimed this reward!")));
		assertEquals(State.CLAIMED, read(walker("player_head", "REWARDS CLAIMED")));
		// No "claim" wording: only the pane's colour can tell, and never whether it was claimed.
		assertEquals(State.CAUGHT, read(walker("lime_stained_glass_pane", "COMPLETE")));
		assertEquals(State.MISSING, read(walker(RED, null)));
		assertEquals(State.UNKNOWN, read(walker("player_head", null)));
		// The head says nothing, the pane under it does.
		assertEquals(State.CAUGHT, HubChallengeText.menu(List.of(walker("player_head", null), walker("lime_stained_glass_pane", null))).get(0).state());
		assertEquals(State.CLAIMED, HubChallengeText.menu(List.of(walker("lime_stained_glass_pane", null), walker("player_head", "REWARDS CLAIMED"))).get(0).state());
		assertEquals(List.of(), HubChallengeText.menu(List.of(new MenuItem("Something else", RED, List.of("CATCH TO CLAIM REWARDS")))));
	}

	@Test
	void readsTheFirstCatchLine() {
		assertEquals("Outpost Protector", HubChallengeText.firstCatch("HUB FISHING CHALLENGE! You caught your first Outpost Protector! Talk to Angler Marvin to claim your Rewards!"));
		assertNull(HubChallengeText.firstCatch("You caught a Sea Walker."));
		assertNull(HubChallengeText.firstCatch("Party > Someone: HUB FISHING CHALLENGE! You caught your first Sea Walker!"));
		assertNull(HubChallengeText.firstCatch(null));
	}

	@Test
	void progressFollowsMenuAndChat() {
		FishingBook b = new FishingBook();
		assertEquals(0, b.hub(P).creatures().size());
		assertFalse(b.hub(P).done());
		assertTrue(b.onHubMenu(P, HubChallengeText.menu(List.of(walker("", "REWARDS CLAIMED"), hydra("", "CATCH TO CLAIM REWARDS"))), 1000));
		assertFalse(b.onHubMenu(P, HubChallengeText.menu(List.of(walker("", "REWARDS CLAIMED"), hydra("", "CATCH TO CLAIM REWARDS"))), 2000));
		FishingBook.HubProgress h = b.hub(P);
		assertEquals(1, h.caught());
		assertEquals(0, h.toClaim());
		assertEquals("Water Hydra", h.next().name());
		assertFalse(h.done());

		assertTrue(b.onHubCatch(P, "Water Hydra", 3000));
		assertFalse(b.onHubCatch(P, "Water Hydra", 4000));
		assertFalse(b.onHubCatch(P, "Sea Walker", 4000)); // already claimed: chat can't undo that
		h = b.hub(P);
		assertEquals(2, h.caught());
		assertEquals(1, h.toClaim());
		assertNull(h.next());
		assertFalse(h.done());
		assertEquals("Massive Dolphin Charm", h.creatures().get(1).mainReward());

		assertTrue(b.onHubMenu(P, HubChallengeText.menu(List.of(walker("", "REWARDS CLAIMED"), hydra("", "REWARDS CLAIMED"))), 5000));
		assertTrue(b.hub(P).done());
		assertEquals(0, b.hub("other profile").creatures().size());
	}

	@Test
	void anUnclearMenuNeverInventsAWaitingReward() {
		assertEquals(State.CLAIMED, FishingBook.merged(State.CLAIMED, State.UNKNOWN));
		assertEquals(State.CLAIMED, FishingBook.merged(State.CLAIMED, State.CAUGHT));
		assertEquals(State.CAUGHT, FishingBook.merged(State.READY, State.UNKNOWN));
		assertEquals(State.CAUGHT, FishingBook.merged(State.READY, State.CAUGHT));
		assertEquals(State.MISSING, FishingBook.merged(State.MISSING, State.UNKNOWN));
		assertEquals(State.MISSING, FishingBook.merged(State.READY, State.MISSING)); // the menu is the truth
		assertEquals(State.UNKNOWN, FishingBook.merged(null, State.UNKNOWN));
	}

	@Test
	void chatAloneKnowsNoTotal() {
		FishingBook b = new FishingBook();
		assertTrue(b.onHubCatch(P, "Sea Leech", 10));
		FishingBook.HubProgress h = b.hub(P);
		assertEquals(0, h.readAt());
		assertEquals(1, h.caught());
		assertFalse(h.done());
		assertEquals("", h.creatures().get(0).mainReward());
	}

	@Test
	void savedAndKeptByOlderAndNewerVersions() {
		FishingBook b = new FishingBook();
		b.onHubMenu(P, HubChallengeText.menu(List.of(walker("", "REWARDS CLAIMED"), hydra("", "CATCH TO CLAIM REWARDS"))), 1000);
		FishingBook c = new FishingBook();
		c.load(b.toJson());
		assertEquals(b.hub(P), c.hub(P));
		// Fields and states a newer version adds survive a load and save here.
		String newer = b.toJson().replace("\"readAt\":1000", "\"readAt\":1000,\"later\":7").replace("\"rarity\":\"MYTHIC\"", "\"rarity\":\"MYTHIC\",\"note\":\"x\"").replace("\"MISSING\"", "\"NEW_STATE\"");
		FishingBook d = new FishingBook();
		d.load(newer);
		assertEquals(State.UNKNOWN, d.hub(P).creatures().get(1).state());
		assertTrue(d.toJson().contains("\"later\":7"));
		assertTrue(d.toJson().contains("\"note\":\"x\""));
		// A profile that never met Marvin writes nothing new.
		FishingBook e = new FishingBook();
		e.onSeaCreature(P, "Thunder", 1, 5);
		assertFalse(e.toJson().contains("hubChallenge"));
	}
}
