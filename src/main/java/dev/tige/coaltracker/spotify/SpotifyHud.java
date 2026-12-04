package dev.tige.coaltracker.spotify;

import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.gui.Ui;
import dev.tige.coaltracker.hud.CardModel;

import java.util.List;

/** Builds the Now playing card (3.22.0) from what the Spotify reader last saw. */
public final class SpotifyHud {
	private SpotifyHud() {}

	public static final int WIDTH = 160, HEIGHT = 44;
	public static final int COVER = 32, PAD = 6;
	public static final int GREEN = 0xFF1DB954;

	/** True where the card may show now (the island setting); the master switch hides it too. */
	public static boolean inScope() {
		if (Mod.cfg == null || !Mod.cfg.enabled) return false;
		return SpotifyIslands.allowed(Mod.cfg.spotifyOnlyPickedIslands, Mod.cfg.spotifyIslands,
				Mod.LOCATION.onSkyblock(), Mod.LOCATION.area());
	}

	private static String clean(String s) {
		return s == null ? "" : s.replace('§', '?');
	}

	/** The card, or null when nothing is playing. {@code sample}: show an example (HUD editor). */
	public static CardModel.Music card(boolean sample) {
		NowPlaying np = Spotify.current();
		if (np == null) {
			if (!sample) return null;
			np = new NowPlaying("sample", "Song title", Spotify.connected() ? "Nothing playing right now" : "Connect Spotify in the menu", "",
					83_000, 225_000, true, System.currentTimeMillis());
		}
		int textRoom = WIDTH - (PAD + COVER + 6) - PAD - 12;
		String title = Ui.fit(clean(np.title()), Ui.Weight.SEMIBOLD, textRoom);
		String artist = Ui.fit(clean(np.artist()), Ui.Weight.REGULAR, textRoom + 10);
		return new CardModel.Music(title, artist, np.coverUrl(), np.timeLabel(System.currentTimeMillis()), np.playing(), WIDTH, HEIGHT);
	}

	/** Text for the Classic HUD style. */
	public static List<String> lines() {
		NowPlaying np = Spotify.current();
		if (np == null) return List.of();
		long now = System.currentTimeMillis();
		return List.of("§a" + (np.playing() ? "▶ " : "❚❚ ") + "§f" + clean(np.title()),
				"§7" + clean(np.artist()),
				"§7" + np.timeLabel(now));
	}
}
