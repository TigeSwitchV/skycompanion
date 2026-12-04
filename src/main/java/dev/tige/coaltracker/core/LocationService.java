package dev.tige.coaltracker.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Works out where the player is: on SkyBlock or not, which area, and whether that is the Crystal Hollows. */
public final class LocationService {
	private static final int CHECK_EVERY_TICKS = 20;

	private static final String[] HOLLOWS_ZONES = {
			"Crystal Hollows", "Jungle", "Mithril Deposits", "Precursor Remnants", "Goblin Holdout",
			"Magma Fields", "Crystal Nucleus", "Lost Precursor City", "Khazad-dûm", "Fairy Grotto",
			"Dragon's Lair", "Jungle Temple", "Mines of Divan", "Goblin Queen's Den"};

	private boolean onSkyblock = false;
	private boolean inHollows = false;
	private String area = null;
	private String zone = null, lobby = null;
	private int countdown = 0;

	public boolean onSkyblock() { return onSkyblock; }
	public boolean inHollows() { return inHollows; }
	/** The tab list "Area:" value, or null when the widget is off or not loaded. */
	public String area() { return area; }
	/** The sidebar's zone ("Magma Fields"), or null (2.24.0). */
	public String zone() { return zone; }
	/** The sidebar's lobby name ("m20BC"), or null (2.24.0). */
	public String lobby() { return lobby; }

	public void tick(Minecraft mc) {
		if (--countdown > 0) return;
		countdown = CHECK_EVERY_TICKS;
		boolean sb = detectSkyblock(mc);
		String a = sb ? tabArea(mc) : null;
		boolean hollows = sb && (a != null ? a.contains("Crystal Hollows") : sidebarInHollows(mc));
		if (a == null && hollows) a = "Crystal Hollows"; // found through the sidebar; the tab widget is off
		if (sb) {
			List<String> side = sidebarLines(mc);
			zone = dev.tige.coaltracker.heatmap.SidebarInfo.zone(side);
			lobby = dev.tige.coaltracker.heatmap.SidebarInfo.lobby(side);
			if (a != null) dev.tige.coaltracker.health.Health.hit("sidebar.area");
			if (lobby != null) dev.tige.coaltracker.health.Health.hit("sidebar.lobby");
		} else {
			zone = null;
			lobby = null;
		}
		if (sb != onSkyblock || hollows != inHollows || !Objects.equals(a, area)) {
			onSkyblock = sb;
			inHollows = hollows;
			area = a;
			Mod.BUS.post(new Events.LocationChanged(sb, hollows, a));
		}
	}

	/** Hypixel puts "SKYBLOCK" in the sidebar scoreboard title while you're on SkyBlock. */
	private static boolean detectSkyblock(Minecraft mc) {
		if (mc.level == null) return false;
		Objective obj = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
		if (obj == null) return false;
		String title = TextUtil.strip(obj.getDisplayName().getString()).toUpperCase();
		return title.contains("SKYBLOCK") || title.contains("SKIBLOCK");
	}

	/** Every text line of the tab list, colour codes removed. Order is not meaningful. */
	public static List<String> tabLines(Minecraft mc) {
		// Audit A4 (3.62.0): read once per game tick and shared by every reader that asks in that tick.
		if (mc.getConnection() == null) return List.of();
		long tick = Mod.tick();
		if (tick == tabTick && tabCache != null) return tabCache;
		List<String> out = new ArrayList<>();
		for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
			Component name = info.getTabListDisplayName();
			if (name == null) continue;
			String t = TextUtil.strip(name.getString()).trim();
			if (!t.isEmpty()) out.add(t);
		}
		tabCache = List.copyOf(out);
		tabTick = tick;
		return tabCache;
	}

	private static List<String> tabCache, sideCache;
	private static long tabTick = -1, sideTick = -1;

	/** The value of the tab list's "Area: ..." line, or null if there is none. */
	private static String tabArea(Minecraft mc) {
		for (String t : tabLines(mc)) if (t.startsWith("Area:")) return t.substring(5).trim();
		return null;
	}

	/** Fallback when the tab widget is off: the sidebar's "⏣ location" line names a Crystal Hollows zone. */
	private static boolean sidebarInHollows(Minecraft mc) {
		for (String line : sidebarLines(mc)) {
			if (!line.contains("⏣")) continue;
			String loc = line.substring(line.indexOf('⏣') + 1).replaceAll("[^\\p{L}\\p{N}' -]", "").trim();
			for (String zone : HOLLOWS_ZONES) if (loc.equals(zone)) return true;
			return false;
		}
		return false;
	}

	/** Sidebar lines with colour codes removed, in the order the scoreboard lists them. */
	public static List<String> sidebarLines(Minecraft mc) {
		if (mc.level == null) return List.of();
		long tick = Mod.tick();
		if (tick == sideTick && sideCache != null) return sideCache;
		sideCache = List.copyOf(readSidebar(mc));
		sideTick = tick;
		return sideCache;
	}

	private static List<String> readSidebar(Minecraft mc) {
		List<String> out = new ArrayList<>();
		Scoreboard sb = mc.level.getScoreboard();
		Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (obj == null) return out;
		for (PlayerScoreEntry e : sb.listPlayerScores(obj)) {
			String owner = e.owner();
			PlayerTeam team = sb.getPlayersTeam(owner);
			String line = team == null ? owner
					: team.getPlayerPrefix().getString() + owner + team.getPlayerSuffix().getString();
			out.add(TextUtil.strip(line));
		}
		return out;
	}
}
