package dev.tige.coaltracker.spotify;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpotifyTest {
	static final String TRACK = """
			{"timestamp":1,"progress_ms":83000,"is_playing":true,"currently_playing_type":"track",
			 "item":{"type":"track","id":"abc","name":"Harbour Lights","duration_ms":225000,
			  "artists":[{"name":"Violet Circuit"},{"name":"Guest"}],
			  "album":{"images":[{"url":"https://i.scdn.co/640","width":640,"height":640},
			                     {"url":"https://i.scdn.co/300","width":300,"height":300},
			                     {"url":"https://i.scdn.co/64","width":64,"height":64}]}}}""";

	@Test
	void parsesTrack() {
		NowPlaying np = SpotifyJson.parse(TRACK, 1000);
		assertNotNull(np);
		assertEquals("Harbour Lights", np.title());
		assertEquals("Violet Circuit, Guest", np.artist());
		assertEquals("https://i.scdn.co/64", np.coverUrl());
		assertTrue(np.playing());
		assertEquals("1:23 / 3:45", np.timeLabel(1000));
		assertEquals("1:25 / 3:45", np.timeLabel(3000));
	}

	@Test
	void pausedDoesNotMove() {
		NowPlaying np = SpotifyJson.parse(TRACK.replace("\"is_playing\":true", "\"is_playing\":false"), 0);
		assertEquals(83000, np.progressAt(60_000));
	}

	@Test
	void progressStopsAtEnd() {
		NowPlaying np = SpotifyJson.parse(TRACK, 0);
		assertEquals(225000, np.progressAt(10_000_000));
		assertEquals(1.0, np.fractionAt(10_000_000));
	}

	@Test
	void episodeUsesShowName() {
		String ep = """
				{"progress_ms":5000,"is_playing":true,"item":{"type":"episode","id":"e1","name":"Ep 1","duration_ms":3725000,
				 "images":[{"url":"https://i.scdn.co/e","width":300}],"show":{"name":"Some Show"}}}""";
		NowPlaying np = SpotifyJson.parse(ep, 0);
		assertEquals("Some Show", np.artist());
		assertEquals("https://i.scdn.co/e", np.coverUrl());
		assertEquals("0:05 / 1:02:05", np.timeLabel(0));
	}

	@Test
	void nothingPlaying() {
		assertNull(SpotifyJson.parse("", 0));
		assertNull(SpotifyJson.parse("{\"is_playing\":true,\"item\":null,\"currently_playing_type\":\"ad\"}", 0));
	}

	@Test
	void pkceChallengeMatchesRfcExample() {
		// Checked against Python's hashlib + base64.urlsafe_b64encode
		assertEquals("nODBJUlOt5J5K-_qcA7-ehUkvuXUR6_c9zVgd6kjgMw", Pkce.challenge("dBjftJeZ4CVP-mJ92K9qrSWmUaW7Bh4Gq2zTk1HZW2A"));
	}

	@Test
	void authorizeUrlHasPkce() {
		String u = Pkce.authorizeUrl("0123456789abcdef0123456789abcdef", "v", "s");
		assertTrue(u.startsWith("https://accounts.spotify.com/authorize?client_id=0123456789abcdef0123456789abcdef"));
		assertTrue(u.contains("code_challenge_method=S256"));
		assertTrue(u.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A43219%2Fcallback"));
		assertTrue(u.contains("scope=user-read-currently-playing%20user-read-playback-state"));
		assertEquals("s", Pkce.query("code=a%2Bb&state=s").get("state"));
		assertEquals("a+b", Pkce.query("code=a%2Bb&state=s").get("code"));
	}

	@Test
	void clientIdCheck() {
		assertTrue(Pkce.validClientId(" 0123456789abcdef0123456789ABCDEF "));
		assertFalse(Pkce.validClientId("hello"));
		assertFalse(Pkce.validClientId(null));
	}

	@Test
	void islands() {
		assertTrue(SpotifyIslands.allowed(false, List.of(), false, null));
		assertFalse(SpotifyIslands.allowed(true, List.of(), true, "Hub"));
		assertTrue(SpotifyIslands.allowed(true, List.of("Hub"), true, "Hub"));
		assertFalse(SpotifyIslands.allowed(true, List.of("Hub"), true, "Dungeon Hub"));
		assertTrue(SpotifyIslands.allowed(true, List.of("Catacombs"), true, "Catacombs (F7)"));
		assertFalse(SpotifyIslands.allowed(true, List.of("Hub"), false, null));
		assertTrue(SpotifyIslands.allowed(true, List.of("Outside SkyBlock"), false, null));
		assertFalse(SpotifyIslands.allowed(true, List.of("Hub"), true, null));
	}

	@Test
	void pollsRightAfterTheSongEnds() {
		NowPlaying np = new NowPlaying("a", "t", "a", "", 224_000, 225_000, true, 0);
		assertEquals(1300, Spotify.nextDelay(np));
		assertEquals(2000, Spotify.nextDelay(new NowPlaying("a", "t", "a", "", 0, 225_000, true, 0)));
		assertEquals(6000, Spotify.nextDelay(null));
	}

	@Test
	void roundedCorners() {
		int[] px = new int[16 * 16];
		java.util.Arrays.fill(px, 0xFFFFFFFF);
		SpotifyCover.roundCorners(px, 16, 4);
		assertEquals(0, px[0] >>> 24);
		assertEquals(255, px[8 * 16 + 8] >>> 24);
	}
}
