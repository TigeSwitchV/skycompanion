package dev.tige.coaltracker.core;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * The web addresses the mod may contact (idea RL2, 4.0.0-beta.9, decisions RG1 to RG6). Every web read
 * goes through {@link Net}, which asks {@link #refusal} first and refuses anything not listed here.
 * The list matches CLAUDE.md's "Never build / Online" rules: Hypixel's keyless public endpoints only
 * (never the player API), the NEU and SkyHanni repos, ninjune.dev for Coleweight, Spotify and Discord
 * only when the player set them up. GitHub Releases is the loader's, which has its own check.
 * Pure: no game, no network. {@code RuleGuardTest} also checks every web address in the source against it.
 */
public final class NetRules {
	private NetRules() {}

	/** One allowed host. {@code paths}: allowed path starts (empty = any path); {@code subdomains}: also *.host. */
	public record Host(String host, boolean subdomains, List<String> paths, String why) {
		boolean matches(String h) {
			return h.equals(host) || (subdomains && h.endsWith("." + host));
		}
	}

	public static final List<Host> ALLOWED = List.of(
			new Host("api.hypixel.net", false, List.of("/v2/resources/skyblock/", "/v2/skyblock/bazaar", "/v2/skyblock/auctions"),
					"Hypixel public data: Bazaar, auctions, items, election. Never the player API"),
			new Host("raw.githubusercontent.com", false, List.of("/NotEnoughUpdates/NotEnoughUpdates-REPO/", "/hannibal002/SkyHanni-REPO/"),
					"NEU and SkyHanni item data (read-only files)"),
			new Host("api.github.com", false, List.of("/repos/NotEnoughUpdates/NotEnoughUpdates-REPO/", "/repos/hannibal002/SkyHanni-REPO/"),
					"Checks whether the NEU item list changed"),
			new Host("github.com", false, List.of("/NotEnoughUpdates/NotEnoughUpdates-REPO/", "/hannibal002/SkyHanni-REPO/"),
					"Downloads the NEU item list"),
			new Host("ninjune.dev", false, List.of("/api/"), "Coleweight table and your Coleweight (Coleweight tracker on)"),
			new Host("accounts.spotify.com", false, List.of(), "Spotify sign-in (only after you connect Spotify)"),
			new Host("api.spotify.com", false, List.of(), "The song playing now (only after you connect Spotify)"),
			new Host("scdn.co", true, List.of(), "Spotify album covers"),
			new Host("spotifycdn.com", true, List.of(), "Spotify album covers"),
			new Host("discord.com", true, List.of("/api/"), "Your Discord webhook (only when you set one)"),
			new Host("discordapp.com", true, List.of("/api/"), "Your Discord webhook (only when you set one)"));

	/** Null when the mod may contact this address, else a short reason it may not. */
	public static String refusal(URI uri) {
		if (uri == null) return "no address";
		if (!"https".equalsIgnoreCase(uri.getScheme())) return "not https";
		String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
		if (host.isEmpty()) return "no host";
		String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
		if (path.contains("..")) return "odd path";
		for (Host h : ALLOWED) {
			if (!h.matches(host)) continue;
			if (h.paths().isEmpty()) return null;
			for (String p : h.paths()) if (pathOk(path, p)) return null;
			return "path not allowed on " + host;
		}
		return host + " is not on the allowed list";
	}

	/** {@code p} ending in "/" allows everything under it; otherwise the exact path or a sub-path. */
	private static boolean pathOk(String path, String p) {
		if (p.endsWith("/")) return path.startsWith(p);
		return path.equals(p) || path.startsWith(p + "/");
	}

	/** The host to show and count for an address ("?" when there is none). */
	public static String hostOf(URI uri) {
		return uri == null || uri.getHost() == null ? "?" : uri.getHost().toLowerCase(Locale.ROOT);
	}
}
