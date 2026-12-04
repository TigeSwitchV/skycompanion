package dev.tige.coaltracker.spotify;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.tige.coaltracker.core.Mod;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Spotify "now playing" (3.22.0, Tige's request of 2026-11-27, option B: Spotify Web API).
 *
 * <p>Reads only: the song playing on the player's own Spotify account, through the Web API with
 * a login the player starts (PKCE, no client secret). Nothing here talks to Hypixel or touches
 * the game connection. The client id and refresh token stay in config/coaltracker/spotify.json on
 * this PC; tokens are never logged or shown. All network work runs on one background thread.
 */
public final class Spotify {
	private Spotify() {}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final HttpClient HTTP = dev.tige.coaltracker.core.Net.HTTP;
	private static final ScheduledExecutorService EXEC = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "coaltracker-spotify");
		t.setDaemon(true);
		return t;
	});
	private static final long LOGIN_TIMEOUT_MS = 5 * 60_000L;

	/** What is saved on disk. */
	static final class Saved {
		String clientId = "";
		String refreshToken = "";
		String accountName = "";
	}

	private static Path file;
	private static Saved saved = new Saved();
	private static String accessToken = "";
	private static long accessExpires = 0;
	private static long nextPollAt = 0;
	private static int failures = 0;

	private static volatile NowPlaying current;
	private static volatile String status = "Not connected";
	/** Set every tick by the HUD: true while the widget could show, so Spotify is only asked then. */
	private static volatile boolean wanted = false;
	private static volatile boolean loggingIn = false;
	private static final List<String> messages = new ArrayList<>();

	private static HttpServer server;
	private static String loginVerifier, loginState;
	private static long loginStarted;

	public static void init(Path dataDir) {
		file = dataDir.resolve("spotify.json");
		EXEC.execute(() -> {
			try {
				if (Files.exists(file)) {
					Saved s = GSON.fromJson(Files.readString(file), Saved.class);
					if (s != null) {
						if (s.clientId == null) s.clientId = "";
						if (s.refreshToken == null) s.refreshToken = "";
						if (s.accountName == null) s.accountName = "";
						saved = s;
					}
				}
			} catch (Exception e) {
				Mod.LOG.warn("Could not read spotify.json");
			}
			status = connected() ? "Connected" : saved.clientId.isEmpty() ? "Not connected (no Client ID yet)" : "Not connected";
		});
		EXEC.scheduleWithFixedDelay(Spotify::loop, 1, 500, TimeUnit.MILLISECONDS);
	}

	// ---- read by the game thread --------------------------------------------------------------

	public static NowPlaying current() { return current; }

	public static String status() { return status; }

	public static boolean connected() { return !saved.refreshToken.isEmpty(); }

	public static boolean loggingIn() { return loggingIn; }

	public static String clientId() { return saved.clientId; }

	public static String accountName() { return saved.accountName; }

	public static void setWanted(boolean w) { wanted = w; }

	/** Chat lines waiting for the game thread (login results). */
	public static List<String> drainMessages() {
		synchronized (messages) {
			if (messages.isEmpty()) return List.of();
			List<String> out = new ArrayList<>(messages);
			messages.clear();
			return out;
		}
	}

	private static void tell(String msg) {
		synchronized (messages) {
			messages.add(msg);
		}
	}

	// ---- actions ------------------------------------------------------------------------------

	/** Saves the Client ID from the developer dashboard. Returns false when it does not look like one. */
	public static boolean setClientId(String id) {
		if (!Pkce.validClientId(id)) return false;
		String clean = id.trim().toLowerCase();
		EXEC.execute(() -> {
			if (!clean.equals(saved.clientId)) {
				saved.clientId = clean;
				// A token belongs to the app that made it
				saved.refreshToken = "";
				saved.accountName = "";
				accessToken = "";
				current = null;
			}
			write();
			status = connected() ? "Connected" : "Not connected";
		});
		return true;
	}

	/**
	 * Starts the login: opens a one-off listener on 127.0.0.1 for Spotify's answer and returns the
	 * page to open in the browser, or null with {@link #status} saying why it cannot start.
	 */
	public static String startLogin() {
		if (saved.clientId.isEmpty()) {
			status = "Paste your Client ID first";
			return null;
		}
		synchronized (Spotify.class) {
			stopServer();
			try {
				server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), Pkce.PORT), 0);
			} catch (Exception e) {
				status = "Port " + Pkce.PORT + " is busy, so the login cannot finish. Close whatever uses it and try again.";
				return null;
			}
			loginVerifier = Pkce.random(48);
			loginState = Pkce.random(16);
			loginStarted = System.currentTimeMillis();
			server.createContext("/callback", Spotify::callback);
			server.setExecutor(null);
			server.start();
			loggingIn = true;
			status = "Waiting for you to agree in the browser…";
			EXEC.schedule(() -> {
				synchronized (Spotify.class) {
					if (loggingIn && System.currentTimeMillis() - loginStarted >= LOGIN_TIMEOUT_MS) {
						loggingIn = false;
						stopServer();
						status = "Login timed out. Try again.";
					}
				}
			}, LOGIN_TIMEOUT_MS + 1000, TimeUnit.MILLISECONDS);
			return Pkce.authorizeUrl(saved.clientId, loginVerifier, loginState);
		}
	}

	public static void logout() {
		EXEC.execute(() -> {
			saved.refreshToken = "";
			saved.accountName = "";
			accessToken = "";
			accessExpires = 0;
			current = null;
			write();
			status = "Not connected";
		});
	}

	private static void stopServer() {
		if (server != null) {
			HttpServer s = server;
			server = null;
			EXEC.schedule(() -> s.stop(0), 1, TimeUnit.SECONDS); // let the "you can close this tab" page go out first
		}
	}

	/** Spotify sends the browser back here with ?code=…&state=… (or ?error=…). */
	private static void callback(HttpExchange ex) {
		Map<String, String> q = Pkce.query(ex.getRequestURI().getRawQuery());
		String verifier;
		synchronized (Spotify.class) {
			if (!loggingIn || !q.getOrDefault("state", "").equals(loginState)) {
				page(ex, 400, "This login link is old or not from this game. Start the login again from the mod.");
				return;
			}
			verifier = loginVerifier;
			loggingIn = false;
			stopServer();
		}
		String code = q.get("code");
		if (code == null || code.isEmpty()) {
			String err = q.getOrDefault("error", "unknown");
			status = "access_denied".equals(err) ? "Login cancelled" : "Login failed (" + err + ")";
			page(ex, 200, "Spotify login was not completed (" + err + "). You can close this tab.");
			tell("§cSpotify login was not completed.");
			return;
		}
		page(ex, 200, "Spotify is connected to SkyCompanion. You can close this tab and go back to Minecraft.");
		EXEC.execute(() -> exchange(code, verifier));
	}

	private static void page(HttpExchange ex, int code, String text) {
		try {
			byte[] body = ("<!doctype html><meta charset=utf-8><title>SkyCompanion</title>"
					+ "<body style=\"background:#121212;color:#eee;font-family:sans-serif;display:flex;align-items:center;justify-content:center;height:90vh\">"
					+ "<p style=\"font-size:18px\">" + text + "</p></body>").getBytes(StandardCharsets.UTF_8);
			ex.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
			ex.sendResponseHeaders(code, body.length);
			try (OutputStream os = ex.getResponseBody()) {
				os.write(body);
			}
		} catch (Exception ignored) {
		} finally {
			ex.close();
		}
	}

	// ---- background thread --------------------------------------------------------------------

	private static void exchange(String code, String verifier) {
		Map<String, String> f = new LinkedHashMap<>();
		f.put("grant_type", "authorization_code");
		f.put("code", code);
		f.put("redirect_uri", Pkce.REDIRECT_URI);
		f.put("client_id", saved.clientId);
		f.put("code_verifier", verifier);
		try {
			HttpResponse<String> r = token(f);
			if (r.statusCode() != 200) {
				status = "Login failed (Spotify said " + r.statusCode() + ")";
				tell("§cSpotify login failed (" + r.statusCode() + "). Check the Redirect URI in your Spotify app is exactly " + Pkce.REDIRECT_URI);
				return;
			}
			takeTokens(r.body());
			readAccountName();
			write();
			failures = 0;
			nextPollAt = 0;
			status = "Connected";
			tell("§aSpotify connected" + (saved.accountName.isEmpty() ? "." : " as " + saved.accountName + ".") + " §fThe Now playing card shows while a song plays.");
		} catch (Exception e) {
			status = "Login failed (no connection to Spotify)";
			tell("§cSpotify login failed: could not reach Spotify.");
		}
	}

	private static HttpResponse<String> token(Map<String, String> form) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
				.timeout(Duration.ofSeconds(15))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(Pkce.form(form)))
				.build();
		return HTTP.send(req, HttpResponse.BodyHandlers.ofString());
	}

	private static void takeTokens(String body) {
		JsonObject o = JsonParser.parseString(body).getAsJsonObject();
		accessToken = SpotifyJson.str(o, "access_token");
		long expires = o.has("expires_in") ? o.get("expires_in").getAsLong() : 3600;
		accessExpires = System.currentTimeMillis() + (expires - 60) * 1000;
		String refresh = SpotifyJson.str(o, "refresh_token");
		if (!refresh.isEmpty()) saved.refreshToken = refresh; // Spotify may hand out a new one
	}

	private static void readAccountName() {
		try {
			HttpResponse<String> r = get("https://api.spotify.com/v1/me");
			if (r.statusCode() == 200) {
				String name = SpotifyJson.str(JsonParser.parseString(r.body()).getAsJsonObject(), "display_name");
				saved.accountName = name;
			}
		} catch (Exception ignored) {
		}
	}

	/** Gets a fresh access token from the refresh token. False when the login is gone. */
	private static boolean refresh() throws Exception {
		Map<String, String> f = new LinkedHashMap<>();
		f.put("grant_type", "refresh_token");
		f.put("refresh_token", saved.refreshToken);
		f.put("client_id", saved.clientId);
		HttpResponse<String> r = token(f);
		if (r.statusCode() == 200) {
			String before = saved.refreshToken;
			takeTokens(r.body());
			if (!before.equals(saved.refreshToken)) write();
			return true;
		}
		if (r.statusCode() == 400 || r.statusCode() == 401) {
			saved.refreshToken = "";
			accessToken = "";
			current = null;
			write();
			status = "Login expired. Log in again.";
			tell("§eSpotify login expired. Log in again on the Spotify page (/skycompanion spotify login).");
			return false;
		}
		throw new java.io.IOException("token " + r.statusCode());
	}

	private static HttpResponse<String> get(String url) throws Exception {
		HttpRequest req = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofSeconds(10))
				.header("Authorization", "Bearer " + accessToken)
				.GET().build();
		return HTTP.send(req, HttpResponse.BodyHandlers.ofString());
	}

	private static void loop() {
		try {
			long now = System.currentTimeMillis();
			if (!wanted || !connected() || now < nextPollAt) return;
			poll(now);
		} catch (Throwable t) {
			// Never let the Spotify reader break: wait a little and try again.
			failures++;
			nextPollAt = System.currentTimeMillis() + backoff();
			status = "Cannot reach Spotify, retrying";
		}
	}

	private static long backoff() {
		return Math.min(60_000L, 5_000L * (1L << Math.min(4, Math.max(0, failures - 1))));
	}

	private static void poll(long now) throws Exception {
		if (accessToken.isEmpty() || now >= accessExpires) {
			if (!refresh()) return;
		}
		HttpResponse<String> r = get("https://api.spotify.com/v1/me/player/currently-playing?additional_types=episode");
		long at = System.currentTimeMillis();
		int code = r.statusCode();
		if (code == 401) { // token ended early: get another next time
			accessToken = "";
			nextPollAt = at + 500;
			return;
		}
		if (code == 429) {
			long wait = r.headers().firstValueAsLong("Retry-After").orElse(30);
			nextPollAt = at + Math.max(5, wait) * 1000;
			status = "Spotify asked to slow down, waiting " + Math.max(5, wait) + " s";
			return;
		}
		if (code == 403) {
			current = null;
			nextPollAt = at + 60_000;
			status = "Spotify refused (403). In your Spotify app, add your account under User Management.";
			return;
		}
		if (code == 204) {
			current = null;
			failures = 0;
			nextPollAt = at + 6_000;
			status = "Connected, nothing playing";
			return;
		}
		if (code != 200) {
			failures++;
			nextPollAt = at + backoff();
			status = "Spotify answered " + code + ", retrying";
			return;
		}
		NowPlaying np = SpotifyJson.parse(r.body(), at);
		failures = 0;
		current = np;
		status = np == null ? "Connected, nothing playing" : "Connected";
		if (np != null) SpotifyCover.want(np.coverUrl());
		nextPollAt = at + nextDelay(np);
	}

	/** How long to wait for the next read: every 2 s while playing, and right after the song should end. */
	static long nextDelay(NowPlaying np) {
		if (np == null) return 6_000;
		if (!np.playing()) return 4_000;
		long left = np.durationMs() - np.progressMs();
		long d = 2_000;
		if (left > 0 && left + 300 < d) d = left + 300;
		return Math.max(500, d);
	}

	static void write() {
		if (file == null) return;
		try {
			Files.createDirectories(file.getParent());
			dev.tige.coaltracker.core.SafeFiles.write(file, GSON.toJson(saved));
		} catch (Exception e) {
			Mod.LOG.warn("Could not write spotify.json");
		}
	}

	/** Runs on the Spotify thread (cover downloads). */
	static void runInBackground(Runnable r) {
		EXEC.execute(() -> {
			try {
				r.run();
			} catch (Throwable ignored) {
			}
		});
	}

	static HttpClient http() { return HTTP; }

	/** Development preview only (-Dcoaltracker.preview=SPOTIFY): an example song, nothing is fetched. */
	public static void preview(NowPlaying np) { current = np; }
}
