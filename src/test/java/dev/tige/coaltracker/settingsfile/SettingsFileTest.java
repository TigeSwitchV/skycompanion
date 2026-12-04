package dev.tige.coaltracker.settingsfile;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.settingsfile.SettingsFile.Section;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SettingsFileTest {
	private static JsonObject json(String s) {
		return JsonParser.parseString(s).getAsJsonObject();
	}

	private static JsonObject lolz() {
		return json("""
				{"hud":{"tracker":{"x":10,"y":20,"scale":1.0,"visible":true}},"hudLayouts":{"MINING":{}},"hudOpacity":60,
				 "themeBase":"LIGHT","accentColor":255,"smoothFont":false,
				 "goals":[{"what":"COLLECTION:COAL","target":1000000000}],"goalsProfile":"p1","legacyProfileId":"p1",
				 "profileGoals":{"p2":[{"what":"COINS","target":5}]},"goalsSoonestFirst":false,
				 "showWaypoints":false,"waypointReach":6.0,
				 "priceAlerts":[{"id":"ENCHANTED_COAL","above":true,"price":200}],"cookieChat":false,"notifySound":false,"gearWarnMining":false,
				 "bazaarTaxPercent":1.0,"idleSeconds":45,
				 "discordWebhook":"https://discord.com/api/webhooks/SECRET","discordPcName":"LOLZ","account":{"p1":{}},
				 "knownProfiles":{"p1":{"id":"p1"}},"lastProfile":{"id":"p1"},"configVersion":4,"abilityCooldownMs":100000,
				 "slayerLevels":{"zombie":"9|0|true"}}
				""");
	}

	private static JsonObject routes() {
		return json("""
				{"waypoints":[{"name":"Home","area":"Crystal Hollows","x":1,"y":2,"z":3}],
				 "routes":[{"name":"Coal 1","area":"Crystal Hollows","points":[[1,2,3],[4,5,6]]}]}
				""");
	}

	private static JsonObject exported() {
		return SettingsFile.export(lolz(), routes(), new SettingsFile.Meta("3.53.0", 1000L, "LOLZ"));
	}

	@Test
	void sectionsOfKeys() {
		assertEquals(Section.HUD, SettingsFile.sectionOf("hudLayouts"));
		assertEquals(Section.LOOK, SettingsFile.sectionOf("accentColor"));
		assertEquals(Section.GOALS, SettingsFile.sectionOf("affordList"));
		assertEquals(Section.ROUTES, SettingsFile.sectionOf("waypointColorNext"));
		assertEquals(Section.ALERTS, SettingsFile.sectionOf("priceAlerts"));
		assertEquals(Section.ALERTS, SettingsFile.sectionOf("godPotionLeadMinutes"));
		assertEquals(Section.OTHER, SettingsFile.sectionOf("bazaarTaxPercent"));
		assertEquals(Section.OTHER, SettingsFile.sectionOf("someSettingAddedLater"));
		assertNull(SettingsFile.sectionOf("discordWebhook"));
		assertNull(SettingsFile.sectionOf("account"));
	}

	@Test
	void exportLeavesOutSecretsAndGameReadState() {
		String text = SettingsFile.toText(exported());
		assertFalse(text.contains("SECRET"), "the Discord webhook must never be exported");
		for (String k : new String[]{"discordPcName", "account", "knownProfiles", "lastProfile", "configVersion", "abilityCooldownMs", "slayerLevels", "legacyProfileId"}) {
			assertFalse(text.contains("\"" + k + "\""), k + " must not be exported");
		}
		assertTrue(text.contains("\"hudOpacity\""));
		assertTrue(text.contains("Coal 1"));
	}

	@Test
	void readGivesPreview() {
		var r = SettingsFile.read(SettingsFile.toText(exported()));
		assertTrue(r.ok(), r.error());
		assertEquals("LOLZ", r.preview().meta().pc());
		assertEquals("3.53.0", r.preview().meta().version());
		assertEquals(1, r.preview().routes());
		assertEquals(1, r.preview().waypoints());
		assertEquals(2, r.preview().goals());
		assertEquals(1, r.preview().priceAlerts());
		assertEquals(6, r.preview().counts().size());
	}

	@Test
	void readRejectsOtherFiles() {
		assertFalse(SettingsFile.read("not json {").ok());
		assertFalse(SettingsFile.read("{\"units\":{}}").ok(), "a lifetime file is not a settings file");
		var newer = exported();
		newer.addProperty("formatVersion", SettingsFile.FORMAT_VERSION + 1);
		var r = SettingsFile.read(SettingsFile.toText(newer));
		assertFalse(r.ok());
		assertTrue(r.error().contains("newer"));
	}

	private static JsonObject laptop() {
		return json("""
				{"hud":{"tracker":{"x":0,"y":0,"scale":1.0,"visible":true}},"hudOpacity":85,"themeBase":"DARK",
				 "goals":[{"what":"COINS","target":1}],"goalsProfile":"p1","legacyProfileId":"p1","profileGoals":{},
				 "priceAlerts":[],"bazaarTaxPercent":1.25,"idleSeconds":30,
				 "discordWebhook":"https://discord.com/api/webhooks/LAPTOP","discordPcName":"kolee-laptop","configVersion":4,
				 "account":{"p1":{"x":1}},"abilityCooldownMs":5}
				""");
	}

	@Test
	void importAllReplacesPickedSectionsAndKeepsThisPcsOwnValues() {
		var a = SettingsFile.apply(laptop(), exported(), SettingsFile.all());
		JsonObject c = a.config();
		assertEquals(60, c.get("hudOpacity").getAsInt());
		assertEquals(10, c.getAsJsonObject("hud").getAsJsonObject("tracker").get("x").getAsInt());
		assertEquals("LIGHT", c.get("themeBase").getAsString());
		assertEquals(1, c.getAsJsonArray("priceAlerts").size());
		assertEquals(45, c.get("idleSeconds").getAsInt());
		// Never imported: this PC keeps its own.
		assertEquals("https://discord.com/api/webhooks/LAPTOP", c.get("discordWebhook").getAsString());
		assertEquals("kolee-laptop", c.get("discordPcName").getAsString());
		assertEquals(5, c.get("abilityCooldownMs").getAsInt());
		assertEquals(1, c.getAsJsonObject("account").getAsJsonObject("p1").get("x").getAsInt());
		// Goals by profile.
		assertEquals("COLLECTION:COAL", c.getAsJsonArray("goals").get(0).getAsJsonObject().get("what").getAsString());
		assertEquals(1, c.getAsJsonObject("profileGoals").getAsJsonArray("p2").size());
		assertNotNull(a.routes());
		assertEquals("Coal 1", a.routes().getAsJsonArray("routes").get(0).getAsJsonObject().get("name").getAsString());
		assertEquals(6, a.changed().size());
	}

	@Test
	void unpickedSectionsStayAsTheyAre() {
		var a = SettingsFile.apply(laptop(), exported(), EnumSet.of(Section.LOOK));
		JsonObject c = a.config();
		assertEquals("LIGHT", c.get("themeBase").getAsString());
		assertEquals(85, c.get("hudOpacity").getAsInt());
		assertEquals("COINS", c.getAsJsonArray("goals").get(0).getAsJsonObject().get("what").getAsString());
		assertEquals(30, c.get("idleSeconds").getAsInt());
		assertNull(a.routes(), "routes.json is only replaced when Routes is picked");
	}

	@Test
	void handEditedFileCannotSmuggleProtectedKeys() {
		JsonObject f = exported();
		JsonObject other = f.getAsJsonObject("sections").getAsJsonObject("other").getAsJsonObject("settings");
		other.addProperty("discordWebhook", "https://evil");
		other.addProperty("hudOpacity", 1); // a HUD key filed under Other is ignored too
		var c = SettingsFile.apply(laptop(), f, EnumSet.of(Section.OTHER)).config();
		assertEquals("https://discord.com/api/webhooks/LAPTOP", c.get("discordWebhook").getAsString());
		assertEquals(85, c.get("hudOpacity").getAsInt());
	}

	@Test
	void goalsOfAnUnknownProfileGoToThisPcsOwner() {
		JsonObject from = lolz();
		from.remove("goalsProfile");
		from.remove("legacyProfileId");
		JsonObject f = SettingsFile.export(from, null, new SettingsFile.Meta("3.53.0", 1, ""));
		var c = SettingsFile.apply(laptop(), f, Set.of(Section.GOALS)).config();
		assertEquals("COLLECTION:COAL", c.getAsJsonArray("goals").get(0).getAsJsonObject().get("what").getAsString());
		assertEquals("p1", c.get("goalsProfile").getAsString());
	}

	@Test
	void freshPcTakesTheFilesGoalOwner() {
		JsonObject fresh = json("{\"goals\":[],\"profileGoals\":{}}");
		var c = SettingsFile.apply(fresh, exported(), Set.of(Section.GOALS)).config();
		assertEquals("p1", c.get("goalsProfile").getAsString());
		assertEquals(1, c.getAsJsonArray("goals").size());
		assertTrue(c.getAsJsonObject("profileGoals").has("p2"));
	}

	@Test
	void goalsOnADifferentOwnerAreKeptPerProfile() {
		JsonObject pc = laptop();
		pc.addProperty("goalsProfile", "p2");
		var c = SettingsFile.apply(pc, exported(), Set.of(Section.GOALS)).config();
		assertEquals("COINS", c.getAsJsonArray("goals").get(0).getAsJsonObject().get("what").getAsString());
		assertEquals(5, c.getAsJsonArray("goals").get(0).getAsJsonObject().get("target").getAsInt());
		assertTrue(c.getAsJsonObject("profileGoals").has("p1"));
		assertFalse(c.getAsJsonObject("profileGoals").has("p2"));
	}

	@Test
	void exportWithoutRoutesFileHasEmptyLists() {
		JsonObject f = SettingsFile.export(lolz(), null, new SettingsFile.Meta("3.53.0", 1, null));
		JsonObject rf = f.getAsJsonObject("sections").getAsJsonObject("routes").getAsJsonObject("file");
		assertEquals(new JsonArray(), rf.getAsJsonArray("routes"));
		assertFalse(f.has("pc"));
	}

	@Test
	void realConfigRoundTrip() {
		var a = new dev.tige.coaltracker.config.Config();
		a.hudOpacity = 40;
		a.accentColor = 0x123456;
		a.idleSeconds = 50;
		a.discordWebhook = "https://secret";
		a.priceAlerts.add(null);
		var b = new dev.tige.coaltracker.config.Config();
		b.discordWebhook = "https://mine";
		JsonObject f = SettingsFile.export(a.toJsonTree(), null, new SettingsFile.Meta("t", 1, "A"));
		var r = SettingsFile.read(SettingsFile.toText(f));
		assertTrue(r.ok());
		var out = dev.tige.coaltracker.config.Config.fromJsonTree(SettingsFile.apply(b.toJsonTree(), r.file(), SettingsFile.all()).config());
		assertEquals(40, out.hudOpacity);
		assertEquals(0x123456, out.accentColor);
		assertEquals(50, out.idleSeconds);
		assertEquals("https://mine", out.discordWebhook);
		assertTrue(out.priceAlerts.stream().noneMatch(java.util.Objects::isNull));
		b.copyFrom(out);
		assertEquals(40, b.hudOpacity);
	}
}
