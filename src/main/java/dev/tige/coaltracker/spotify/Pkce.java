package dev.tige.coaltracker.spotify;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Spotify login with PKCE (no client secret): a random verifier stays in the game, only its
 * SHA-256 goes to Spotify with the login page, and the verifier proves it when the code is
 * swapped for tokens. No game classes, so it is tested directly.
 */
public final class Pkce {
	private Pkce() {}

	public static final int PORT = 43219;
	public static final String REDIRECT_URI = "http://127.0.0.1:" + PORT + "/callback";
	/** Only what the widget reads: the song playing now. */
	public static final String SCOPE = "user-read-currently-playing user-read-playback-state";
	private static final SecureRandom RANDOM = new SecureRandom();

	/** A random URL-safe string of {@code bytes} random bytes. */
	public static String random(int bytes) {
		byte[] b = new byte[bytes];
		RANDOM.nextBytes(b);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
	}

	/** Base64url(SHA-256(verifier)), no padding (RFC 7636 S256). */
	public static String challenge(String verifier) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	public static String authorizeUrl(String clientId, String verifier, String state) {
		Map<String, String> q = new LinkedHashMap<>();
		q.put("client_id", clientId);
		q.put("response_type", "code");
		q.put("redirect_uri", REDIRECT_URI);
		q.put("code_challenge_method", "S256");
		q.put("code_challenge", challenge(verifier));
		q.put("scope", SCOPE);
		q.put("state", state);
		return "https://accounts.spotify.com/authorize?" + form(q);
	}

	public static String form(Map<String, String> fields) {
		return fields.entrySet().stream()
				.map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
				.collect(Collectors.joining("&"));
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
	}

	/** Query parameters of a request path such as "/callback?code=x&state=y". */
	public static Map<String, String> query(String rawQuery) {
		Map<String, String> out = new LinkedHashMap<>();
		if (rawQuery == null || rawQuery.isEmpty()) return out;
		for (String part : rawQuery.split("&")) {
			int eq = part.indexOf('=');
			String k = eq < 0 ? part : part.substring(0, eq);
			String v = eq < 0 ? "" : part.substring(eq + 1);
			out.put(java.net.URLDecoder.decode(k, StandardCharsets.UTF_8), java.net.URLDecoder.decode(v, StandardCharsets.UTF_8));
		}
		return out;
	}

	/** A Spotify client id is 32 hex characters. */
	public static boolean validClientId(String id) {
		return id != null && id.trim().matches("[0-9a-fA-F]{32}");
	}
}
