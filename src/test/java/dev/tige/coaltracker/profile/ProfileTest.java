package dev.tige.coaltracker.profile;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.goals.Goal;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Profile awareness (2.21.0): reading the profile from chat, switching, and per-profile file parts. */
class ProfileTest {
	static final String GRAPES = "09c95b5e-bd8b-49e6-bf3d-19839fed6606";
	static final String BANANA = "11111111-2222-3333-4444-555555555555";

	@Test
	void readsTheJoinLinesFromTigesCapture() {
		ProfileChat c = new ProfileChat();
		assertNull(c.onChat("You are playing on profile: Grapes (Co-op)", 1000));
		ProfileChat.Seen s = c.onChat("Profile ID: 09c95b5e-bd8b-49e6-bf3d-19839fed6606", 1001);
		assertEquals(GRAPES, s.id());
		assertEquals("Grapes", s.name());
		assertTrue(s.coop());
	}

	@Test
	void soloProfileAndIdWithoutNameLine() {
		ProfileChat c = new ProfileChat();
		c.onChat("You are playing on profile: Banana", 0);
		ProfileChat.Seen s = c.onChat("Profile ID: " + BANANA.toUpperCase(), 10);
		assertEquals("Banana", s.name());
		assertFalse(s.coop());
		assertEquals(BANANA, s.id());
		// A lone id line long after the name line keeps the id but not the stale name.
		c.onChat("You are playing on profile: Apple", 0);
		ProfileChat.Seen late = c.onChat("Profile ID: " + GRAPES, 60_000);
		assertNull(late.name());
		assertNull(c.onChat("[NPC] Somebody: You are playing on profile: Grapes", 0));
		assertNull(c.onChat("Profile ID: not-a-uuid", 0));
	}

	private static ProfileService service(Config cfg) {
		ProfileService p = new ProfileService();
		p.load(cfg);
		return p;
	}

	@Test
	void firstProfileSeenBecomesTheLegacyProfileAndSwitchesAreReported() {
		Config cfg = new Config();
		ProfileService p = service(cfg);
		assertNull(p.current());
		var first = p.apply(new ProfileChat.Seen(GRAPES, "Grapes", true), "acc1", "KoleeMC", 100);
		assertTrue(first.adopted());
		assertEquals(GRAPES, cfg.legacyProfileId);
		assertEquals(GRAPES, cfg.lastProfile.id);
		assertNull(p.apply(new ProfileChat.Seen(GRAPES, "Grapes", true), "acc1", "KoleeMC", 200), "same profile again is no change");
		var sw = p.apply(new ProfileChat.Seen(BANANA, "Banana", false), "acc1", "KoleeMC", 300);
		assertEquals(GRAPES, sw.before().id);
		assertEquals(BANANA, sw.after().id);
		assertEquals(GRAPES, cfg.legacyProfileId, "legacy profile never moves");
		assertEquals(2, cfg.knownProfiles.size());
		assertFalse(p.severalAccounts());
		p.apply(new ProfileChat.Seen("aaaaaaaa-2222-3333-4444-555555555555", "Kiwi", false), "acc2", "Alt", 400);
		assertTrue(p.severalAccounts());
		assertEquals("Kiwi (Alt)", p.label(p.current()));
		// After a restart the last profile is used until Hypixel names one again.
		assertEquals("Kiwi", service(cfg).current().name);
	}

	@Test
	void goalsFollowTheProfileAndOldGoalsStayWithTheLegacyProfile() {
		Config cfg = new Config();
		cfg.goals.add(new Goal("COAL", 1_000_000, true));
		cfg.legacyProfileId = GRAPES;
		ProfileService.switchGoals(cfg, GRAPES);
		assertEquals(1, cfg.goals.size());
		assertEquals(GRAPES, cfg.goalsProfile);
		ProfileService.switchGoals(cfg, BANANA);
		assertTrue(cfg.goals.isEmpty());
		cfg.goals.add(new Goal("COINS", 5, false));
		ProfileService.switchGoals(cfg, GRAPES);
		assertEquals("COAL", cfg.goals.get(0).what);
		assertEquals("COINS", cfg.profileGoals.get(BANANA).get(0).what);
		assertFalse(cfg.profileGoals.containsKey(GRAPES));
	}

	@Test
	void slotsKeepTheTopLevelForTheLegacyProfile() {
		JsonObject root = JsonParser.parseString("{\"player\":\"KoleeMC\",\"collections\":{\"COAL\":{}}}").getAsJsonObject();
		// Before any profile is known everything is the top level.
		assertSame(root, ProfileSlots.read(root, null, null));
		assertSame(root, ProfileSlots.read(root, GRAPES, GRAPES));
		assertNull(ProfileSlots.read(root, BANANA, GRAPES));
		JsonObject b = ProfileSlots.write(root, BANANA, GRAPES);
		b.addProperty("player", "KoleeMC");
		assertEquals(GRAPES, root.get("profileId").getAsString(), "the top level is claimed for its owner");
		assertSame(b, ProfileSlots.read(root, BANANA, GRAPES));
		assertTrue(root.has("collections"), "old readers still find the legacy profile's data where it was");
		// Written before any profile was known: claimed later by the legacy profile.
		JsonObject fresh = new JsonObject();
		assertSame(fresh, ProfileSlots.write(fresh, null, null));
		assertFalse(fresh.has("profileId"));
	}

	@Test
	void sessionsSavedBeforeProfilesBelongToTheLegacyProfile() {
		JsonObject old = new JsonObject();
		assertEquals(GRAPES, ProfileInfo.idOf(old, GRAPES));
		JsonObject tagged = new JsonObject();
		tagged.add("profile", new ProfileInfo(BANANA, "Banana", false, null, null, 0).toJson());
		assertEquals(BANANA, ProfileInfo.idOf(tagged, GRAPES));
	}
}
