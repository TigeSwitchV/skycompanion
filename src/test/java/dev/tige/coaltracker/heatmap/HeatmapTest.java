package dev.tige.coaltracker.heatmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HeatmapTest {
	@Test
	void readsZoneAndLobbyFromCaptureLines() {
		// Lines as they appear in capture-20261114-112236 (private-use glyph before the zone).
		List<String> lines = List.of("Purse: 19,354,333", "  ", " 5:00pm ", "11/14/26 m20BC", "  Crystal Nucleus", "www.hypixel.net");
		assertEquals("Crystal Nucleus", SidebarInfo.zone(lines));
		assertEquals("m20BC", SidebarInfo.lobby(lines));
		assertEquals("Magma Fields", SidebarInfo.zone(List.of(" ⏣ Magma Fields")));
		assertNull(SidebarInfo.zone(List.of("Purse: 10", "Bits: 3")));
		assertNull(SidebarInfo.lobby(List.of("Spring 5th")));
	}

	@Test
	void groupsBlocksIntoSquaresPerLobby() {
		HeatmapRecorder h = new HeatmapRecorder();
		assertNull(h.toJson());
		h.onBlock("coal_ore", 500, 30, 600, "m20BC", "Crystal Hollows", "Magma Fields");
		h.onBlock("coal_ore", 503, 32, 603, "m20BC", "Crystal Hollows", "Magma Fields");
		h.onBlock("stone", 504, 41, 600, "m20BC", "Crystal Hollows", "Magma Fields");
		h.onBlock("coal_ore", -1, 30, -1, "m12T", "Crystal Hollows", null);
		assertEquals(4, h.blocks());
		assertEquals(3, h.cells());
		JsonObject o = h.toJson();
		assertEquals(4, o.get("cellSize").getAsInt());
		JsonArray lobbies = o.getAsJsonArray("lobbies");
		assertEquals(2, lobbies.size());
		JsonArray first = lobbies.get(0).getAsJsonObject().getAsJsonArray("cells");
		assertEquals(2, first.size());
		JsonArray cell = first.get(0).getAsJsonArray();
		assertEquals(125, cell.get(0).getAsInt());
		assertEquals(150, cell.get(1).getAsInt());
		assertEquals(31, cell.get(2).getAsInt());
		assertEquals(2, cell.get(4).getAsJsonObject().get("coal_ore").getAsInt());
		// Negative coordinates round down into their own square.
		JsonArray neg = lobbies.get(1).getAsJsonObject().getAsJsonArray("cells").get(0).getAsJsonArray();
		assertEquals(-1, neg.get(0).getAsInt());
		// Bands: Magma Fields 30-39 coal 2, 40-49 stone 1; unknown zone 30-39 coal 1.
		assertEquals(3, o.getAsJsonArray("bands").size());
		assertEquals("", o.getAsJsonArray("zones").get(1).getAsString());
		assertEquals(3, o.getAsJsonObject("blockTotals").get("coal_ore").getAsInt());
		h.reset();
		assertNull(h.toJson());
	}

	@Test
	void stopsAddingSquaresAtTheCapButKeepsCounting() {
		HeatmapRecorder h = new HeatmapRecorder();
		for (int i = 0; i < HeatmapRecorder.MAX_CELLS + 10; i++) h.onBlock("coal_ore", i * 4, 30, 0, "m1", "Crystal Hollows", "Jungle");
		assertEquals(HeatmapRecorder.MAX_CELLS, h.cells());
		JsonObject o = h.toJson();
		assertEquals(10, o.get("blocksNotMapped").getAsInt());
		assertEquals(HeatmapRecorder.MAX_CELLS + 10, o.getAsJsonArray("bands").get(0).getAsJsonArray().get(3).getAsInt());
	}

	@Test
	void keepsTheFollowedRoute() {
		HeatmapRecorder h = new HeatmapRecorder();
		h.route("Coal loop", List.of(new int[]{1, 2, 3}, new int[]{4, 5, 6}));
		h.onBlock("coal_ore", 1, 2, 3, null, null, null);
		JsonObject r = h.toJson().getAsJsonObject("route");
		assertEquals("Coal loop", r.get("name").getAsString());
		assertEquals(2, r.getAsJsonArray("points").size());
		assertEquals("", h.toJson().getAsJsonArray("lobbies").get(0).getAsJsonObject().get("lobby").getAsString());
	}
}
