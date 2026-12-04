package dev.tige.coaltracker.efficiency;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Example sessions shared with the website. This test checks that the mod still writes exactly
 * the {@code efficiency} objects in {@code efficiency-golden.json}; the website's tests read a copy
 * of the same file and must arrive at the same metrics from it. If the mod's output changes on
 * purpose, run the build with {@code -DupdateGolden=<path to file>} and copy the file to
 * {@code backend/test/fixtures/} in the website source.
 */
class EfficiencyGoldenTest {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	static JsonObject cases() {
		JsonObject root = new JsonObject();
		root.addProperty("about", "Efficiency objects written by the mod for fixed example sessions; metrics inside each are the mod's answers");
		JsonArray list = new JsonArray();

		EfficiencyTest.Sim a = new EfficiencyTest.Sim();
		a.coal = true;
		a.mine(30, 400);
		a.coal = false;
		a.speed = 0.25;
		a.step(12_000);
		a.speed = 0;
		a.screen = ScreenKind.INVENTORY;
		a.label = "Mining Sack";
		a.step(7_000);
		a.screen = ScreenKind.OTHER_KNOWN;
		a.label = "SkyBlock Menu";
		a.step(3_000);
		a.screen = ScreenKind.NONE;
		a.mine(50, 300);
		a.step(45_000);
		a.screen = ScreenKind.LOADING;
		a.step(4_000);
		a.screen = ScreenKind.NONE;
		a.mine(25, 500);
		a.screen = ScreenKind.UNKNOWN;
		a.label = "Mod Screen";
		a.step(2_500);
		a.screen = ScreenKind.NONE;
		a.coal = true;
		a.mine(10, 350);
		a.t.endSession(a.now);
		list.add(entry("mixed session", a, 4_200, 98_765.4321));

		EfficiencyTest.Sim b = new EfficiencyTest.Sim();
		b.step(30_000); // never mined
		b.t.endSession(b.now);
		list.add(entry("nothing tracked", b, 0, 0));

		EfficiencyTest.Sim c = new EfficiencyTest.Sim();
		c.coal = true;
		c.mine(40, 450);
		c.coal = false;
		c.step(7 * 60_000); // long break: tracker pauses
		c.mine(40, 450);
		c.t.endSession(c.now);
		list.add(entry("break in the middle", c, 1_600, 25_000));

		EfficiencyTest.Sim d = new EfficiencyTest.Sim();
		d.method = dev.tige.coaltracker.data.MiningMethod.GEMSTONES;
		d.block = "red_stained_glass";
		d.mine(30, 600);
		d.block = "stone";
		d.mine(20, 200);
		d.block = "red_stained_glass_pane";
		d.mine(10, 600);
		d.step(20_000);
		d.t.endSession(d.now);
		list.add(entry("gemstone session", d, 900, 400_000));

		root.add("cases", list);
		return root;
	}

	private static JsonObject entry(String name, EfficiencyTest.Sim s, long items, double coins) {
		JsonObject o = new JsonObject();
		o.addProperty("name", name);
		o.add("efficiency", EfficiencyJson.build(s.t, s.now, items, coins, EfficiencySettings.DEFAULTS, true));
		return o;
	}

	@Test
	void modOutputMatchesTheSharedExamples() throws Exception {
		// Round-trip through the same writer settings as session files (null members are left out).
		JsonObject now = JsonParser.parseString(GSON.toJson(cases())).getAsJsonObject();
		String out = System.getProperty("updateGolden");
		if (out != null && !out.isEmpty()) Files.writeString(Path.of(out), GSON.toJson(now) + "\n");
		try (InputStream in = getClass().getResourceAsStream("/efficiency-golden.json")) {
			assertNotNull(in, "efficiency-golden.json missing from test resources");
			JsonObject saved = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			assertEquals(saved, now, "the mod's efficiency output changed; regenerate the shared examples on purpose (see class comment)");
		}
	}
}
