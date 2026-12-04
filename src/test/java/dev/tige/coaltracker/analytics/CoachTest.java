package dev.tige.coaltracker.analytics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The coach must give exactly the tips in coach-golden.json, the file the website's tests also read. */
class CoachTest {
	private static JsonObject golden() throws Exception {
		try (InputStream in = CoachTest.class.getResourceAsStream("/coach-golden.json")) {
			assertNotNull(in, "coach-golden.json missing from test resources");
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@Test
	void goldenCases() throws Exception {
		JsonArray cases = golden().getAsJsonArray("cases");
		assertTrue(cases.size() >= 10);
		for (JsonElement ce : cases) {
			JsonObject c = ce.getAsJsonObject();
			String name = c.get("name").getAsString();
			List<Coach.Facts> base = new ArrayList<>();
			for (JsonElement b : c.getAsJsonArray("base")) base.add(Coach.facts(b.getAsJsonObject()));
			List<Coach.Tip> tips = Coach.tips(Coach.facts(c.getAsJsonObject("session")), base, c.get("method").getAsString());
			JsonArray exp = c.getAsJsonArray("expected");
			assertEquals(exp.size(), tips.size(), name + ": number of tips " + tips);
			for (int i = 0; i < exp.size(); i++) {
				JsonObject e = exp.get(i).getAsJsonObject();
				Coach.Tip t = tips.get(i);
				assertEquals(e.get("id").getAsString(), t.id(), name);
				if (e.get("coinsLost").isJsonNull()) assertNull(t.coinsLost(), name);
				else assertEquals(e.get("coinsLost").getAsLong(), t.coinsLost(), name + " coinsLost");
				JsonObject ev = e.getAsJsonObject("values");
				assertEquals(ev.size(), t.values().size(), name + " values " + t.values());
				for (Map.Entry<String, JsonElement> v : ev.entrySet()) assertEquals(v.getValue().getAsLong(), t.values().get(v.getKey()), name + " " + v.getKey());
				assertTrue(t.text().length() > 10);
			}
		}
	}

	@Test
	void shortCoinsMatchesWebsite() {
		assertEquals("1.2m", Coach.shortCoins(1_234_567));
		assertEquals("1.0m", Coach.shortCoins(999_564));
		assertEquals("850k", Coach.shortCoins(850_400));
		assertEquals("640", Coach.shortCoins(640));
	}

	@Test
	void forSessionUsesEarlierSameMethodSessions() throws Exception {
		JsonObject c = null;
		for (JsonElement e : golden().getAsJsonArray("cases")) if (e.getAsJsonObject().get("name").getAsString().equals("ability unused without baseline")) c = e.getAsJsonObject();
		assertNotNull(c);
		JsonObject raw = c.getAsJsonObject("session").deepCopy();
		raw.addProperty("id", "a");
		raw.addProperty("startedAt", "2026-11-20T10:00:00Z");
		raw.addProperty("miningMethod", "Coal");
		SessionSummary pick = SessionSummary.fromJson(raw);
		List<Coach.Tip> tips = Coach.forSession(pick, List.of(pick));
		assertEquals(1, tips.size());
		assertEquals("ability", tips.get(0).id());
		assertEquals("Ability ready but unused", tips.get(0).title());
	}
}
