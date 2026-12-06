package dev.tige.coaltracker.accessories;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.gui.NumberEditScreen;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Magical Power plan, checked against the "plans" in accessories-golden.json (the website's tests read them too). */
class MpPlanTest {
	private static JsonObject golden() throws Exception {
		try (InputStream in = MpPlanTest.class.getResourceAsStream("/accessories-golden.json")) {
			return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static Set<String> set(JsonElement arr) {
		Set<String> s = new HashSet<>();
		for (JsonElement e : arr.getAsJsonArray()) s.add(e.getAsString());
		return s;
	}

	@Test
	void matchesTheGoldenPlans() throws Exception {
		JsonObject g = golden();
		AccessoryCatalog cat = AccessoryCatalog.parse(g.getAsJsonObject("catalog"));
		Set<String> owned = set(g.get("owned"));
		Map<String, Double> bin = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : g.getAsJsonObject("lowestBin").entrySet()) bin.put(e.getKey(), e.getValue().getAsDouble());
		for (JsonElement ce : g.getAsJsonArray("currentMp")) {
			JsonObject c = ce.getAsJsonObject();
			assertEquals(c.get("mp").getAsInt(), MpPlan.currentMp(cat, owned, set(c.get("recombed"))));
		}
		for (JsonElement pe : g.getAsJsonArray("plans")) {
			JsonObject c = pe.getAsJsonObject();
			String name = c.get("name").getAsString();
			JsonObject o = c.getAsJsonObject("options");
			MissingList.Options opt = new MissingList.Options(MissingList.Sort.valueOf(o.get("sort").getAsString()), o.get("maxTierOnly").getAsBoolean(),
					o.get("soulboundFree").getAsBoolean(), o.get("hideSoulbound").getAsBoolean(), o.get("hideRift").getAsBoolean(), o.get("showDiscontinued").getAsBoolean(), o.get("showRecombs").getAsBoolean());
			Set<String> recombed = set(c.get("recombed"));
			Set<String> own = c.has("owned") ? set(c.get("owned")) : owned;
			int start = c.get("startMp").isJsonNull() ? MpPlan.currentMp(cat, own, recombed) : c.get("startMp").getAsInt();
			MpPlan.Extras ex = MpPlan.Extras.NONE;
			if (c.has("extras")) {
				JsonObject e = c.getAsJsonObject("extras");
				ex = new MpPlan.Extras(e.get("topTierOnly").getAsBoolean(), e.get("sellOldTier").getAsBoolean(), e.get("bagSlots").getAsInt(), e.get("slotPrice").getAsDouble());
			}
			MpPlan.Plan p = MpPlan.plan(cat, own, recombed, bin::get, g.get("recombPrice").getAsDouble(), opt, start, c.get("target").getAsInt(), ex);
			List<JsonElement> exp = c.getAsJsonArray("expect").asList();
			assertEquals(exp.size(), p.steps().size(), name + ": " + p.steps().stream().map(s -> s.acc().id() + (s.recomb() ? "(R)" : "")).toList());
			for (int i = 0; i < exp.size(); i++) {
				JsonObject x = exp.get(i).getAsJsonObject();
				MpPlan.Step s = p.steps().get(i);
				String at = name + " step " + i;
				assertEquals(x.get("id").getAsString(), s.acc().id(), at);
				assertEquals(x.get("recomb").getAsBoolean(), s.recomb(), at);
				assertEquals(x.get("mpGain").getAsInt(), s.mpGain(), at);
				assertEquals(x.get("price").getAsDouble(), s.price(), 1e-6, at);
				assertEquals(x.get("mpAfter").getAsInt(), s.mpAfter(), at);
				assertEquals(x.get("coinsAfter").getAsDouble(), s.coinsAfter(), 1e-6, at);
				if (x.get("upgradeFrom").isJsonNull()) assertNull(s.upgradeFrom(), at);
				else assertEquals(x.get("upgradeFrom").getAsString(), s.upgradeFrom(), at);
			}
			assertEquals(c.get("reached").getAsBoolean(), p.reached(), name);
			assertEquals(c.get("endMp").getAsInt(), p.endMp(), name);
			assertEquals(c.get("cost").getAsDouble(), p.cost(), 1e-6, name);
			assertEquals(c.get("notCountedMp").getAsInt(), p.notCountedMp(), name);
			assertEquals(c.get("notCountedCount").getAsInt(), p.notCountedCount(), name);
			if (c.has("slotsBought")) assertEquals(c.get("slotsBought").getAsInt(), p.slotsBought(), name);
			if (c.has("freeSlotsLeft")) assertEquals(c.get("freeSlotsLeft").getAsInt(), p.freeSlotsLeft(), name);
			if (c.has("dropped")) assertEquals(c.get("dropped").getAsInt(), p.dropped(), name);
		}
	}

	@Test
	void statMultiplierTuningAndResale() {
		assertEquals(0, MpPlan.statMultiplier(0), 1e-9);
		assertEquals(34.65, MpPlan.statMultiplier(1101), 0.05);
		assertEquals(42.89, MpPlan.statMultiplier(1500), 0.05);
		assertEquals(110, MpPlan.tuningPoints(1109));
		assertEquals(396, MpPlan.resale(400), 1e-6);
		assertEquals(4_900_000, MpPlan.resale(5_000_000), 1e-6);
		assertEquals(48_500_000, MpPlan.resale(50_000_000), 1e-6);
		assertEquals(193_000_000, MpPlan.resale(200_000_000), 1e-6);
		assertEquals(0, MpPlan.resale(-1), 1e-9);
	}

	@Test
	void slotSettingsAreSavedPerProfile() {
		AccessoryStore s = new AccessoryStore();
		s.bagOrNew("p1").bagSlots = 121;
		s.bagOrNew("p1").slotPrice = 8_000_000;
		AccessoryStore t = new AccessoryStore();
		t.load(s.toJson());
		assertEquals(121, t.bag("p1").bagSlots);
		assertEquals(8_000_000, t.bag("p1").slotPrice, 1e-6);
		AccessoryStore u = new AccessoryStore();
		u.load(new AccessoryStore().toJson());
		assertNull(u.bag("p1"));
	}

	@Test
	void targetAndTypedMpAreSavedPerProfile() {
		AccessoryStore s = new AccessoryStore();
		s.recordPage("p1", 1, 1, List.of("WOLF_RING"), 1000);
		s.bag("p1").mpTarget = 1500;
		s.bagOrNew("p2").mpOverride = 1234;
		AccessoryStore t = new AccessoryStore();
		t.load(s.toJson());
		assertEquals(1500, t.bag("p1").mpTarget);
		assertEquals(0, t.bag("p1").mpOverride);
		assertEquals(1234, t.bag("p2").mpOverride);
		assertEquals(Set.of("WOLF_RING"), t.owned("p1"));
		assertFalse(s.toJson().contains("\"mpOverride\":0"));
	}

	@Test
	void parsesTypedNumbers() {
		assertEquals(1500, NumberEditScreen.parse("1500"));
		assertEquals(1500, NumberEditScreen.parse(" 1,500 "));
		assertEquals(1500, NumberEditScreen.parse("1.5k"));
		assertEquals(0, NumberEditScreen.parse(""));
		assertNull(NumberEditScreen.parse("abc"));
		assertNull(NumberEditScreen.parse("-5"));
	}
}
