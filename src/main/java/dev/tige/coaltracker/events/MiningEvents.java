package dev.tige.coaltracker.events;

import com.google.gson.JsonObject;
import dev.tige.coaltracker.core.LocationService;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sky Mall and mining event log (3.6.0, idea M2): game glue around {@link EventLog}. Reads only chat
 * Hypixel prints, the sidebar, and the /hotm menu when the player opens it. No HUD: SkyHanni already
 * shows these live; this only keeps them for looking back at a session.
 */
public final class MiningEvents {
	private MiningEvents() {}

	public static final EventLog LOG = new EventLog();

	private static final long NEARBY_EVERY_MS = 10_000;
	private static final Pattern NEARBY = Pattern.compile("Nearby Players:\\s*(\\d+)");
	private static long lastNearbyAt = 0;

	/** One chat message on SkyBlock (formatting removed). */
	public static void onChat(String text, long now) {
		for (String line : text.split("\n")) {
			boolean newDay = EventText.isNewDay(line);
			if (LOG.onLine(line, now)) {
				if (newDay) {
					DebugCapture.log("events", "Sky Mall new day");
					dev.tige.coaltracker.health.Health.hit("chat.skymall.day");
				} else {
					String buff = EventText.newBuff(line);
					dev.tige.coaltracker.health.Health.hit(buff != null ? "chat.skymall.day" : "chat.events");
					DebugCapture.log("events", buff != null ? "Sky Mall buff (chat): " + buff : "line: " + line.trim());
				}
			}
		}
	}

	/** The Sky Mall item's lore, from a /hotm menu the player opened. */
	public static void onSkyMallLore(List<String> lore) {
		String buff = EventText.buffFromLore(lore);
		if (buff == null) {
			dev.tige.coaltracker.health.Health.odd("menu.skymall", String.join(" / ", lore));
			return;
		}
		dev.tige.coaltracker.health.Health.hit("menu.skymall");
		long now = System.currentTimeMillis();
		if (!buff.equals(LOG.skyMallNow(now))) DebugCapture.log("events", "Sky Mall buff (/hotm): " + buff);
		LOG.onSkyMallBuff(buff, "hotm", now);
	}

	/** Every warp joins another lobby, and events belong to a lobby. */
	public static void onJoin(long now) {
		LOG.onLobbyChange(now);
	}

	/** Called every client tick on SkyBlock; reads the sidebar only every 10 s and only while an event runs. */
	public static void tick(Minecraft mc, long now) {
		if (now - lastNearbyAt < NEARBY_EVERY_MS || !LOG.anyOpen()) return;
		lastNearbyAt = now;
		for (String line : LocationService.sidebarLines(mc)) {
			Matcher m = NEARBY.matcher(line);
			if (m.find()) {
				dev.tige.coaltracker.health.Health.hit("sidebar.nearby");
				LOG.onNearbyPlayers(Integer.parseInt(m.group(1)));
				return;
			}
		}
	}

	/** The session file part for a mining session. */
	public static JsonObject toJson(long sessionStart, long now) {
		return LOG.toJson(sessionStart, now);
	}

	/** One recap line from a saved session, or null when it has nothing. */
	public static String recapLine(JsonObject raw) {
		if (raw == null || !raw.has("events") || !raw.get("events").isJsonObject()) return null;
		List<EventLog.Stretch> all = EventLog.fromJson(raw.getAsJsonObject("events"));
		return recapLine(all);
	}

	public static String recapLine(List<EventLog.Stretch> all) {
		Map<String, Long> mall = EventLog.totals(all, "SKY_MALL"), ev = EventLog.totals(all, "EVENT");
		boolean anyKnown = false;
		for (String k : mall.keySet()) if (!k.equals("Unknown")) anyKnown = true;
		if (!anyKnown && ev.isEmpty()) return null;
		StringBuilder b = new StringBuilder("§fBuffs");
		if (anyKnown) {
			b.append(" §7Sky Mall ");
			boolean first = true;
			for (Map.Entry<String, Long> e : mall.entrySet()) {
				if (e.getValue() < 30_000) continue;
				if (!first) b.append("§7, ");
				first = false;
				b.append(e.getKey().equals("Unknown") ? "§8unknown " : "§b" + e.getKey() + " §7").append(TextUtil.time(e.getValue()));
			}
		}
		if (!ev.isEmpty()) {
			b.append(anyKnown ? " §7· " : " §7");
			boolean first = true;
			for (Map.Entry<String, Long> e : ev.entrySet()) {
				if (!first) b.append("§7, ");
				first = false;
				b.append("§d").append(e.getKey()).append(" §7").append(TextUtil.time(e.getValue()));
			}
		}
		return b.toString();
	}
}
