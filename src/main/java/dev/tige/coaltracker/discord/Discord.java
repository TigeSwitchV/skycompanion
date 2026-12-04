package dev.tige.coaltracker.discord;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Discord summary runtime (idea A3, 3.35.0). Posts each finished session's recap, and a weekly summary
 * after Monday's reset, to the Discord webhook Tige set up. Off until a webhook is set and it is
 * switched on. The only network call is an HTTPS POST to discord.com (DS1); nothing is sent to Hypixel
 * and no game packet is touched.
 *
 * Messages wait in {@code config/coaltracker/discord-pending.json} until Discord accepts them, so a
 * session that ends because the game closed is posted on the next start, marked "sent late" (DS3).
 * The webhook link is a secret: it is never logged, printed or exported (DS5).
 */
public final class Discord {
	private Discord() {}

	private static final Gson GSON = new GsonBuilder().create();
	private static final int MAX_PENDING = 25;
	private static final long BOOT = System.currentTimeMillis();
	private static final HttpClient HTTP = dev.tige.coaltracker.core.Net.HTTP;
	private static final ExecutorService NET = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "coaltracker-discord");
		t.setDaemon(true);
		return t;
	});

	/** Messages not yet accepted by Discord: {"createdAt": ms, "kind": "session"|"weekly", "msg": {...}}. Guarded by itself. */
	private static final List<JsonObject> PENDING = new ArrayList<>();
	private static volatile String lastResult = "nothing sent yet";
	private static boolean warnedThisRun = false;
	private static int tickTimer = 0;

	public enum Result { OK, RETRY_LATER, WEBHOOK_GONE, REJECTED, NO_NETWORK }

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("coaltracker").resolve("discord-pending.json");
	}

	/** Reads waiting messages and sends them (called once when the mod starts). */
	public static void init() {
		try {
			Path f = file();
			if (Files.exists(f)) {
				JsonElement e = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
				if (e.isJsonArray()) synchronized (PENDING) {
					for (JsonElement x : e.getAsJsonArray()) if (x.isJsonObject() && x.getAsJsonObject().has("msg")) PENDING.add(x.getAsJsonObject());
				}
			}
		} catch (Exception e) {
			Mod.LOG.warn("Could not read discord-pending.json ({})", e.getClass().getSimpleName());
		}
		kick();
	}

	public static String lastResult() {
		return "Last: " + lastResult + ".";
	}

	public static boolean ready() {
		return Mod.cfg.discordEnabled && DiscordText.validWebhook(Mod.cfg.discordWebhook);
	}

	public static String status() {
		String hook = DiscordText.masked(Mod.cfg.discordWebhook);
		int waiting;
		synchronized (PENDING) { waiting = PENDING.size(); }
		return (Mod.cfg.discordEnabled ? "on" : "off") + ", webhook " + hook + ", weekly " + (Mod.cfg.discordWeekly ? "on" : "off")
				+ ", sessions over " + Mod.cfg.discordMinMinutes + " min" + (waiting > 0 ? ", " + waiting + " waiting to send" : "") + ", last: " + lastResult;
	}

	/** Footer naming who posted it (DS7): IGN, profile and PC, each switchable. */
	static DiscordText.Footer footer(JsonObject record) {
		String ign = null, profile = null, pc = null;
		if (Mod.cfg.discordShowIgn) {
			try { ign = Minecraft.getInstance().getUser().getName(); } catch (Exception ignored) {}
		}
		if (Mod.cfg.discordShowProfile) {
			if (record != null && record.has("profile") && record.get("profile").isJsonObject() && record.getAsJsonObject("profile").has("name"))
				profile = record.getAsJsonObject("profile").get("name").getAsString();
			else if (Mod.PROFILE.current() != null) profile = Mod.PROFILE.current().name;
		}
		if (Mod.cfg.discordShowPc) pc = pcName();
		return new DiscordText.Footer(ign, profile, pc);
	}

	public static String pcName() {
		if (Mod.cfg.discordPcName != null && !Mod.cfg.discordPcName.isBlank()) return Mod.cfg.discordPcName.trim();
		String n = System.getenv("COMPUTERNAME");
		if (n == null || n.isBlank()) {
			try { n = java.net.InetAddress.getLocalHost().getHostName(); } catch (Exception e) { n = null; }
		}
		return n;
	}

	/** A session just finished (game thread). Queues its recap if it is long enough (DS2, DS6). */
	public static void onSessionFinished(JsonObject record) {
		if (!ready() || record == null) return;
		try {
			SessionSummary s = SessionSummary.fromJson(record);
			if (s.activeMs() <= 0 || s.activeMs() < Mod.cfg.discordMinMinutes * 60_000L) return;
			List<String> lines = dev.tige.coaltracker.analytics.RecapLive.lines("Session recap", s);
			List<SessionSummary> history = Mod.HISTORY.sessions();
			boolean best = DiscordText.newBest(s, history);
			double avg = average(s, history);
			var goals = dev.tige.coaltracker.goals.Goals.recapLines(Mod.cfg.goals, s, dev.tige.coaltracker.goals.Goals.live(), 3);
			byte[] chart = Mod.cfg.discordCharts ? safeChart(() -> DiscordText.sessionChart(s, avg)) : null;
			enqueue("session", DiscordText.sessionMessage(s, lines, avg, goals, best, footer(record), chart != null), chart);
		} catch (Exception e) {
			Mod.LOG.warn("Could not build the Discord session summary", e);
		}
		checkWeekly(System.currentTimeMillis());
	}

	/** Your average coins/hr to compare with: same mining method, or same activity (like the recap). */
	static double average(SessionSummary s, List<SessionSummary> history) {
		if (s.activity() == dev.tige.coaltracker.data.Activity.MINING)
			return dev.tige.coaltracker.analytics.Recap.methodAverage(s, history, s.method()).coinsPerHour();
		List<SessionSummary> same = new ArrayList<>();
		for (SessionSummary h : history) if (h.activity() == s.activity() && !h.id().equals(s.id()) && !h.inProgress()) same.add(h);
		return dev.tige.coaltracker.analytics.Analytics.average(same).coinsPerHour();
	}

	/** A chart that fails to draw only loses the picture, never the post. */
	static byte[] safeChart(java.util.function.Supplier<byte[]> draw) {
		try {
			byte[] b = draw.get();
			return b == null || b.length == 0 ? null : b;
		} catch (Throwable t) {
			Mod.LOG.warn("Could not draw the Discord chart ({})", t.getClass().getSimpleName());
			return null;
		}
	}

	/** Called every client tick; checks once a minute whether a week ended (DS6). */
	public static void tick() {
		if (++tickTimer < 1200) return;
		tickTimer = 0;
		checkWeekly(System.currentTimeMillis());
	}

	/** After Monday 00:00 (this PC's clock), post last week's summary once. */
	static void checkWeekly(long now) {
		if (!ready() || !Mod.cfg.discordWeekly || !Mod.HISTORY.loaded()) return;
		ZoneId zone = ZoneId.systemDefault();
		long thisWeek = DiscordText.weekStart(now, zone);
		if (Mod.cfg.discordLastWeekPosted >= thisWeek) return;
		Mod.cfg.discordLastWeekPosted = thisWeek;
		Mod.cfg.save();
		postWeek(DiscordText.previousWeek(thisWeek, zone), zone);
	}

	/** Posts last week's summary now (command "weekly now"); false when nothing was played last week. */
	public static boolean weeklyNow() {
		ZoneId zone = ZoneId.systemDefault();
		long lastWeek = DiscordText.previousWeek(DiscordText.weekStart(System.currentTimeMillis(), zone), zone);
		return postWeek(lastWeek, zone);
	}

	private static boolean postWeek(long week, ZoneId zone) {
		List<SessionSummary> all = Mod.HISTORY.sessions();
		byte[] chart = Mod.cfg.discordCharts ? safeChart(() -> DiscordText.weeklyChart(all, week, zone)) : null;
		JsonObject msg = DiscordText.weeklyMessage(all, week, zone, footer(null), chart != null);
		if (msg == null) return false;
		enqueue("weekly", msg, chart);
		return true;
	}

	static void enqueue(String kind, JsonObject msg, byte[] chart) {
		JsonObject item = new JsonObject();
		if (chart != null) item.addProperty("image", java.util.Base64.getEncoder().encodeToString(chart));
		item.addProperty("createdAt", System.currentTimeMillis());
		item.addProperty("kind", kind);
		item.add("msg", msg);
		synchronized (PENDING) {
			PENDING.add(item);
			while (PENDING.size() > MAX_PENDING) PENDING.remove(0);
		}
		save();
		kick();
	}

	private static void save() {
		String json;
		synchronized (PENDING) {
			JsonArray a = new JsonArray();
			for (JsonObject o : PENDING) a.add(o);
			json = GSON.toJson(a);
		}
		IoThread.run(() -> {
			try {
				Path f = file();
				Files.createDirectories(f.getParent());
				Path tmp = f.resolveSibling("discord-pending.json.tmp");
				Files.writeString(tmp, json, StandardCharsets.UTF_8);
				Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save discord-pending.json ({})", e.getClass().getSimpleName());
			}
		});
	}

	/** Sends everything waiting, one at a time, on the Discord thread. */
	private static void kick() {
		NET.execute(Discord::drain);
	}

	private static void drain() {
		int retries = 0;
		while (true) {
			String url = Mod.cfg == null ? null : Mod.cfg.discordWebhook;
			if (Mod.cfg == null || !Mod.cfg.discordEnabled || !DiscordText.validWebhook(url)) return;
			JsonObject item;
			synchronized (PENDING) {
				if (PENDING.isEmpty()) return;
				item = PENDING.get(0);
			}
			JsonObject msg = item.getAsJsonObject("msg");
			if (item.has("createdAt") && item.get("createdAt").getAsLong() < BOOT) msg = DiscordText.markedLate(msg);
			byte[] chart = null;
			try {
				if (item.has("image")) chart = java.util.Base64.getDecoder().decode(item.get("image").getAsString());
			} catch (Exception ignored) {}
			Sent r = post(url, msg, chart);
			switch (r.result()) {
				case OK -> { remove(item); lastResult = "sent"; }
				case REJECTED -> { remove(item); lastResult = "Discord refused one message (HTTP " + r.code() + ")"; }
				case WEBHOOK_GONE -> {
					lastResult = "the webhook no longer works (HTTP " + r.code() + ")";
					warn("Discord: the webhook no longer works (deleted or wrong link). Set a new one with /skycompanion discord set. Waiting summaries are kept.");
					return;
				}
				case RETRY_LATER -> {
					if (++retries > 3) { lastResult = "Discord is rate limiting, will retry later"; return; }
					sleep(Math.min(30_000, Math.max(1_000, r.retryAfterMs())));
				}
				case NO_NETWORK -> { lastResult = "could not reach Discord, will retry"; return; }
			}
		}
	}

	private static void remove(JsonObject item) {
		synchronized (PENDING) { PENDING.remove(item); }
		save();
	}

	record Sent(Result result, int code, long retryAfterMs) {}

	/** Builds a multipart body: the message as payload_json and the chart as files[0] (DS10). */
	static byte[] multipart(String boundary, String json, byte[] png) {
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		String head = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"payload_json\"\r\nContent-Type: application/json\r\n\r\n";
		out.writeBytes(head.getBytes(StandardCharsets.UTF_8));
		out.writeBytes(json.getBytes(StandardCharsets.UTF_8));
		String file = "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"files[0]\"; filename=\"" + DiscordText.CHART_FILE
				+ "\"\r\nContent-Type: image/png\r\n\r\n";
		out.writeBytes(file.getBytes(StandardCharsets.UTF_8));
		out.writeBytes(png);
		out.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return out.toByteArray();
	}

	static Sent post(String url, JsonObject msg, byte[] chart) {
		try {
			HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url.trim()))
					.timeout(Duration.ofSeconds(20))
					.header("User-Agent", "SkyCompanion (Minecraft mod)");
			if (chart != null && chart.length > 0) {
				String boundary = "skycompanion" + Long.toHexString(System.nanoTime());
				msg = msg.deepCopy();
				JsonArray att = new JsonArray();
				JsonObject a0 = new JsonObject();
				a0.addProperty("id", 0);
				a0.addProperty("filename", DiscordText.CHART_FILE);
				att.add(a0);
				msg.add("attachments", att);
				b.header("Content-Type", "multipart/form-data; boundary=" + boundary)
						.POST(HttpRequest.BodyPublishers.ofByteArray(multipart(boundary, GSON.toJson(msg), chart)));
			} else {
				b.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(msg), StandardCharsets.UTF_8));
			}
			HttpRequest req = b.build();
			HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
			int code = res.statusCode();
			if (code >= 200 && code < 300) return new Sent(Result.OK, code, 0);
			if (code == 429) {
				long ms = 2_000;
				try {
					JsonObject body = JsonParser.parseString(res.body()).getAsJsonObject();
					if (body.has("retry_after")) ms = (long) (body.get("retry_after").getAsDouble() * 1000);
				} catch (Exception ignored) {}
				return new Sent(Result.RETRY_LATER, code, ms);
			}
			if (code == 401 || code == 403 || code == 404) return new Sent(Result.WEBHOOK_GONE, code, 0);
			if (code >= 500) return new Sent(Result.NO_NETWORK, code, 0);
			return new Sent(Result.REJECTED, code, 0);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new Sent(Result.NO_NETWORK, 0, 0);
		} catch (Exception e) {
			// Only the exception type: its message could hold the link (DS5).
			Mod.LOG.info("Discord post failed ({})", e.getClass().getSimpleName());
			return new Sent(Result.NO_NETWORK, 0, 0);
		}
	}

	/** Sends a test message now and reports the answer in chat. */
	public static void test(Consumer<String> report) {
		String url = Mod.cfg.discordWebhook;
		if (!DiscordText.validWebhook(url)) {
			report.accept("No webhook set. Copy the link in Discord (channel settings, Integrations, Webhooks) and run /skycompanion discord set.");
			return;
		}
		// 3.61.0: the test shows your last session with the real look and chart, so you see what a post looks like.
		JsonObject preview = null;
		byte[] chart = null;
		try {
			SessionSummary last = dev.tige.coaltracker.analytics.RecapLive.lastFinished();
			if (last != null) {
				List<SessionSummary> history = Mod.HISTORY.sessions();
				double avg = average(last, history);
				chart = Mod.cfg.discordCharts ? safeChart(() -> DiscordText.sessionChart(last, avg)) : null;
				preview = DiscordText.sessionMessage(last, dev.tige.coaltracker.analytics.RecapLive.lines("Session recap", last), avg,
						dev.tige.coaltracker.goals.Goals.recapLines(Mod.cfg.goals, last, dev.tige.coaltracker.goals.Goals.live(), 3),
						false, footer(last.raw()), chart != null);
				JsonObject e = preview.getAsJsonArray("embeds").get(0).getAsJsonObject();
				e.addProperty("title", "Test · " + e.get("title").getAsString());
			}
		} catch (Exception ex) {
			preview = null;
			chart = null;
		}
		final byte[] testChart = preview == null ? null : chart;
		JsonObject msg = preview != null ? preview : DiscordText.message("SkyCompanion test", "Discord summaries will be posted here"
				+ (Mod.cfg.discordWeekly ? ", plus a weekly summary after Monday's reset." : "."), DiscordText.COLOR_WEEK, footer(null), System.currentTimeMillis());
		NET.execute(() -> {
			Sent r = post(url, msg, testChart);
			String text = switch (r.result()) {
				case OK -> "Test message sent. Check your Discord channel." + (Mod.cfg.discordEnabled ? "" : " Summaries are still off: /skycompanion discord on");
				case WEBHOOK_GONE -> "Discord says this webhook does not exist (HTTP " + r.code() + "). Copy the link again.";
				case RETRY_LATER -> "Discord is rate limiting; try again in a minute.";
				case REJECTED -> "Discord refused the message (HTTP " + r.code() + ").";
				case NO_NETWORK -> "Could not reach Discord" + (r.code() > 0 ? " (HTTP " + r.code() + ")" : "") + ".";
			};
			lastResult = r.result() == Result.OK ? "test sent" : text;
			Minecraft.getInstance().execute(() -> report.accept(text));
			if (r.result() == Result.OK) kick();
		});
	}

	/** Turned on or a new link saved: send anything that was waiting. */
	public static void changed() {
		warnedThisRun = false;
		kick();
	}

	private static void warn(String text) {
		if (warnedThisRun) return;
		warnedThisRun = true;
		Minecraft.getInstance().execute(() -> {
			var p = Minecraft.getInstance().player;
			if (p != null) p.sendSystemMessage(Component.literal("§6[SkyCompanion] §c" + text));
		});
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
