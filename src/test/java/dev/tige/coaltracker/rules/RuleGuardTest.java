package dev.tige.coaltracker.rules;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.NetRules;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Rule guard (idea RL1, 4.0.0-beta.9, decisions RG1 to RG6). Scans the mod's and the loader's source so
 * the build fails, before anything is merged and released to every PC, when code adds something the
 * project's rules forbid: a packet send, a third Mixin, slot clicks, chat or commands sent, simulated
 * input, drawing through walls, a raw network client, or a web address not on {@link NetRules}.
 * <p>
 * Comments are ignored. Every place the rules already allow is named below with the reason and who
 * approved it; adding a new one means asking Tige first and adding it here. An exception that no
 * longer matches anything also fails, so the list never grows stale.
 */
class RuleGuardTest {

	private static final Path MOD = Path.of("src/main/java");
	private static final Path LOADER = Path.of("loader/src/main/java");

	/** A forbidden pattern and the files (relative to their source root) where it is allowed, with why. */
	private record Rule(String name, Pattern pattern, Map<String, String> allowedIn, boolean inStrings) {
		Rule(String name, Pattern pattern, Map<String, String> allowedIn) { this(name, pattern, allowedIn, false); }
	}

	private static Map<String, String> none() { return Map.of(); }

	private static final List<Rule> RULES = List.of(
			new Rule("packet sent to the server",
					Pattern.compile("\\bServerbound\\w*|\\b(conn|connection|getConnection\\(\\))\\s*\\.\\s*send\\w*\\s*\\("),
					Map.of("dev/tige/coaltracker/server/ServerStats.java",
							"Server card ping: one vanilla ping request every 5 s, the packet F3's ping graph sends (Tige, 2026-12-06, 3.110.0)")),
			new Rule("custom network channel", Pattern.compile("\\bClient(Play|Configuration|Login)Networking\\b|\\bCustomPacketPayload\\b|\\bPayloadTypeRegistry\\b"), none()),
			new Rule("chat message or command sent",
					Pattern.compile("\\bsend(Chat|Command|UnsignedCommand|SignedCommand)\\w*\\s*\\("), none()),
			new Rule("slot click in a menu",
					Pattern.compile("\\bhandle(ContainerInput|InventoryMouseClick|InventoryButtonClick|CreativeModeItemAdd|PickItem\\w*)\\s*\\("),
					Map.of("dev/tige/coaltracker/backpacks/StorageOverlay.java",
							"Storage preview: the player's own click on a page card is passed on as one click on that page's icon (ST9, approved)")),
			new Rule("block, item or entity action",
					Pattern.compile("\\.\\s*(useItemOn|useItem|startDestroyBlock|continueDestroyBlock|stopDestroyBlock|interactAt|releaseUsingItem)\\s*\\("
							+ "|\\b(gameMode|player)\\s*\\.\\s*(attack|interact|swing|drop\\w*)\\s*\\("),
					none()),
			new Rule("simulated key or mouse input",
					Pattern.compile("\\bKeyMapping\\s*\\.\\s*(click|set)\\s*\\(|\\.setDown\\s*\\(|\\bjava\\.awt\\.Robot\\b|\\bnew\\s+Robot\\s*\\("), none()),
			new Rule("moving the mouse cursor", Pattern.compile("\\bglfwSetCursorPos\\b|\\bgrabOrReleaseMouse\\s*\\("),
					Map.of("dev/tige/coaltracker/menus/CursorKeeper.java",
							"Menu cursor: back to the player's own last spot when one menu follows another within 2 s, never a slot or a click (Tige, 2026-12-24, CU2)")),
			new Rule("drawing through walls",
					Pattern.compile("\\bsetAlwaysOnTop\\s*\\(|\\bdisableDepthTest\\b|\\bdepthFunc\\b|\\bNO_DEPTH\\w*|\\bsetGlowingTag\\b|\\bgetOutlineBufferSource\\b|\\bOutlineBufferSource\\b"),
					Map.of("dev/tige/coaltracker/routes/RouteRenderer.java",
							"Route waypoints at the player's own coordinates, 'Show through walls' setting (Tige 2026-11-22, kept 2026-12-09). Never for mobs, chests or players")),
			new Rule("network client outside Net",
					Pattern.compile("\\bHttpClient\\b|\\bHttpURLConnection\\b|\\bURLConnection\\b|\\bopenConnection\\s*\\(|\\bopenStream\\s*\\(|\\bnew\\s+Socket\\s*\\(|\\bSocketChannel\\b|\\bDatagramSocket\\b|\\bWebSocket\\b"),
					Map.of("dev/tige/coaltracker/core/Net.java", "The mod's one HTTP client; refuses hosts not on NetRules",
							"dev/tige/skycompanion/loader/GitHub.java", "The loader's GitHub Releases client (api.github.com only)")),
			new Rule("Hypixel player API", Pattern.compile("/v2/(player|skyblock/profile|skyblock/museum|skyblock/garden|skyblock/bingo|status|recentgames|guild|counts|punishmentstats)\\b|\\bAPI-Key\\b"), none(), true));

	/** The only Mixins Tige approved (CLAUDE.md). */
	private static final Set<String> MIXINS = Set.of("ClientLevelMixin", "LoadingOverlayMixin");

	/**
	 * Web addresses in the source that the mod never contacts itself, so they need not be on NetRules:
	 * host -> file (or folder ending in "/") that may hold it, and why.
	 */
	private static final Map<String, String[]> LINK_ONLY = Map.of(
			"mc-heads.net", new String[] {"dev/tige/coaltracker/discord/DiscordText.java", "avatar link inside the Discord post; Discord fetches it, not the mod"},
			"example", new String[] {"dev/tige/coaltracker/debug/Preview.java", "made-up cover address in the dev-only preview; nothing is fetched"},
			"127.0.0.1", new String[] {"dev/tige/coaltracker/spotify/", "Spotify sign-in returns to the player's own PC (local only)"});

	/** Hosts the loader may name (its own check is in GitHub.java). */
	private static final Set<String> LOADER_HOSTS = Set.of("api.github.com", "github.com");

	private static final Pattern URL = Pattern.compile("https?://([A-Za-z0-9.\\-]+)(:\\d+)?([^\\s\"'?#]*)");

	@Test
	void onlyTheRulesAllowedPatterns() throws IOException {
		Map<String, Code> files = new TreeMap<>();
		files.putAll(load(MOD));
		files.putAll(load(LOADER));
		assertTrue(files.size() > 100, "run from the repository root");
		List<String> problems = new ArrayList<>();
		for (Rule rule : RULES) {
			Map<String, Integer> used = new LinkedHashMap<>();
			for (var f : files.entrySet()) {
				String text = rule.inStrings() ? String.join("\n", f.getValue().strings) : f.getValue().code;
				Matcher m = rule.pattern().matcher(text);
				while (m.find()) {
					if (rule.allowedIn().containsKey(f.getKey())) {
						used.merge(f.getKey(), 1, Integer::sum);
						continue;
					}
					problems.add(rule.name() + ": " + f.getKey() + (rule.inStrings() ? "" : ":" + f.getValue().line(m.start())) + "  \"" + m.group() + "\"");
				}
			}
			for (String allowed : rule.allowedIn().keySet())
				if (!used.containsKey(allowed)) problems.add(rule.name() + ": exception for " + allowed + " no longer matches anything; remove it from RuleGuardTest");
		}
		if (!problems.isEmpty()) fail("Rule guard (see CLAUDE.md, rules that must not be broken). Ask Tige before adding an exception:\n  " + String.join("\n  ", problems));
	}

	@Test
	void exactlyTheTwoApprovedMixins() throws IOException {
		JsonObject cfg = JsonParser.parseString(Files.readString(Path.of("src/main/resources/coaltracker.mixins.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		assertEquals(Set.of("client"), keysWithLists(cfg), "only client Mixins (no \"mixins\" or \"server\" lists)");
		JsonArray client = cfg.getAsJsonArray("client");
		Set<String> listed = new java.util.HashSet<>();
		client.forEach(e -> listed.add(e.getAsString()));
		assertEquals(MIXINS, listed, "coaltracker.mixins.json must list exactly the Mixins Tige approved");
		assertEquals(MIXINS.size(), client.size(), "no Mixin listed twice");

		JsonObject mod = JsonParser.parseString(Files.readString(Path.of("src/main/resources/fabric.mod.json"), StandardCharsets.UTF_8)).getAsJsonObject();
		JsonArray mixins = mod.getAsJsonArray("mixins");
		assertEquals(1, mixins.size(), "fabric.mod.json names one Mixin config");
		assertEquals("coaltracker.mixins.json", mixins.get(0).getAsString());
		Path loaderMod = Path.of("loader/src/main/resources/fabric.mod.json");
		if (Files.exists(loaderMod))
			assertTrue(!JsonParser.parseString(Files.readString(loaderMod, StandardCharsets.UTF_8)).getAsJsonObject().has("mixins"), "the loader has no Mixins");

		Map<String, Code> files = new TreeMap<>();
		files.putAll(load(MOD));
		files.putAll(load(LOADER));
		Pattern at = Pattern.compile("@(org\\.spongepowered\\.asm\\.mixin\\.)?Mixin\\b");
		List<String> found = new ArrayList<>();
		for (var f : files.entrySet()) {
			if (!at.matcher(f.getValue().code).find()) continue;
			String name = f.getKey().substring(f.getKey().lastIndexOf('/') + 1).replace(".java", "");
			if (!f.getKey().startsWith("dev/tige/coaltracker/mixin/") || !MIXINS.contains(name)) found.add(f.getKey());
		}
		assertTrue(found.isEmpty(), "Mixin classes Tige has not approved: " + found);
		Path accessWidener = Path.of("src/main/resources/coaltracker.accesswidener");
		assertTrue(!Files.exists(accessWidener), "no access widener without asking Tige");
	}

	@Test
	void everyWebAddressIsAllowed() throws IOException {
		List<String> problems = new ArrayList<>();
		check(load(MOD), false, problems);
		check(load(LOADER), true, problems);
		if (!problems.isEmpty()) fail("Web addresses not on NetRules.ALLOWED (add a host only after Tige approves it, see CLAUDE.md \"Online\"):\n  " + String.join("\n  ", problems));
	}

	@Test
	void netRulesRefuseWhatTheRulesForbid() {
		assertEquals(null, NetRules.refusal(URI.create("https://api.hypixel.net/v2/skyblock/bazaar")));
		assertEquals(null, NetRules.refusal(URI.create("https://api.hypixel.net/v2/skyblock/auctions?page=3")));
		assertEquals(null, NetRules.refusal(URI.create("https://api.hypixel.net/v2/resources/skyblock/election")));
		assertEquals(null, NetRules.refusal(URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/misc.json")));
		assertEquals(null, NetRules.refusal(URI.create("https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/archive/abc.zip")));
		assertEquals(null, NetRules.refusal(URI.create("https://discord.com/api/webhooks/123456/abcdefghijklmnopqrstuvwxyz")));
		assertEquals(null, NetRules.refusal(URI.create("https://i.scdn.co/image/ab67616d0000b273")));
		assertEquals(null, NetRules.refusal(URI.create("https://ninjune.dev/api/cwinfo?new=true")));
		// Forbidden: the player API, other Hypixel paths, plain http, other hosts, look-alike hosts, other repos.
		assertTrue(NetRules.refusal(URI.create("https://api.hypixel.net/v2/player?uuid=x")) != null);
		assertTrue(NetRules.refusal(URI.create("https://api.hypixel.net/v2/skyblock/profiles?uuid=x")) != null);
		assertTrue(NetRules.refusal(URI.create("https://api.hypixel.net/v2/skyblock/bazaarx")) != null);
		assertTrue(NetRules.refusal(URI.create("https://api.hypixel.net/v2/resources/skyblock/../../player")) != null);
		assertTrue(NetRules.refusal(URI.create("http://api.hypixel.net/v2/skyblock/bazaar")) != null);
		assertTrue(NetRules.refusal(URI.create("https://evil.example/upload")) != null);
		assertTrue(NetRules.refusal(URI.create("https://notdiscord.com/api/webhooks/1/x")) != null);
		assertTrue(NetRules.refusal(URI.create("https://discord.com.evil.example/api/webhooks/1/x")) != null);
		assertTrue(NetRules.refusal(URI.create("https://github.com/someone/stealer/archive/x.zip")) != null);
		assertTrue(NetRules.refusal(URI.create("https://raw.githubusercontent.com/someone/else/main/x.json")) != null);
	}

	private static void check(Map<String, Code> files, boolean loader, List<String> problems) {
		for (var f : files.entrySet()) {
			for (String lit : f.getValue().strings) {
				Matcher m = URL.matcher(lit);
				while (m.find()) {
					String host = m.group(1).toLowerCase(java.util.Locale.ROOT);
					String where = f.getKey() + "  \"" + m.group() + "\"";
					if (loader) {
						if (!LOADER_HOSTS.contains(host)) problems.add(where);
						continue;
					}
					String[] link = LINK_ONLY.get(host);
					if (link != null) {
						if (!(link[0].endsWith("/") ? f.getKey().startsWith(link[0]) : link[0].equals(f.getKey()))) problems.add(where + " (" + host + " is allowed only in " + link[0] + ")");
						continue;
					}
					boolean known = false;
					for (NetRules.Host h : NetRules.ALLOWED) {
						if (h.host().equals(host) || (h.subdomains() && host.endsWith("." + h.host()))) known = true;
					}
					if (!known) problems.add(where);
					// Hypixel: the literal's path must already be one of the allowed public endpoints.
					else if (host.equals("api.hypixel.net") && NetRules.refusal(URI.create("https://" + host + m.group(3))) != null)
						problems.add(where + " (only resources, Bazaar and auctions)");
				}
			}
		}
	}

	private static Set<String> keysWithLists(JsonObject o) {
		Set<String> out = new java.util.HashSet<>();
		for (var e : o.entrySet()) if (e.getValue().isJsonArray()) out.add(e.getKey());
		return out;
	}

	// ---- reading the source ----

	/** A source file: code with comments and string contents blanked (same length), and its string literals. */
	private record Code(String code, List<String> strings, String raw) {
		int line(int pos) {
			int n = 1;
			for (int i = 0; i < pos && i < raw.length(); i++) if (raw.charAt(i) == '\n') n++;
			return n;
		}
	}

	private static Map<String, Code> load(Path root) throws IOException {
		Map<String, Code> out = new TreeMap<>();
		if (!Files.isDirectory(root)) return out;
		try (Stream<Path> s = Files.walk(root)) {
			for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".java"))::iterator) {
				String raw = Files.readString(p, StandardCharsets.UTF_8);
				out.put(root.relativize(p).toString().replace('\\', '/'), strip(raw));
			}
		}
		return out;
	}

	/** Blanks comments and the inside of string, text-block and char literals, keeping positions. */
	static Code strip(String s) {
		StringBuilder code = new StringBuilder(s.length());
		List<String> strings = new ArrayList<>();
		int i = 0, n = s.length();
		while (i < n) {
			char c = s.charAt(i);
			if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
				while (i < n && s.charAt(i) != '\n') { code.append(' '); i++; }
			} else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
				int end = s.indexOf("*/", i + 2);
				end = end < 0 ? n : end + 2;
				for (; i < end; i++) code.append(s.charAt(i) == '\n' ? '\n' : ' ');
			} else if (s.startsWith("\"\"\"", i)) {
				int end = s.indexOf("\"\"\"", i + 3);
				end = end < 0 ? n : end;
				strings.add(s.substring(i + 3, end));
				code.append("\"\"\"");
				for (int j = i + 3; j < end; j++) code.append(s.charAt(j) == '\n' ? '\n' : ' ');
				code.append("\"\"\"");
				i = Math.min(n, end + 3);
				code.setLength(Math.min(code.length(), i));
			} else if (c == '"' || c == '\'') {
				StringBuilder lit = new StringBuilder();
				code.append(c);
				i++;
				while (i < n && s.charAt(i) != c && s.charAt(i) != '\n') {
					if (s.charAt(i) == '\\' && i + 1 < n) { lit.append(s, i, i + 2); code.append("  "); i += 2; continue; }
					lit.append(s.charAt(i));
					code.append(' ');
					i++;
				}
				if (i < n) { code.append(s.charAt(i)); i++; }
				if (c == '"') strings.add(lit.toString());
			} else {
				code.append(c);
				i++;
			}
		}
		return new Code(code.toString(), strings, s);
	}

	@Test
	void stripperIgnoresCommentsAndStrings() {
		Code c = strip("a(); // setAlwaysOnTop()\n/* Serverbound */ String u = \"https://x.y/z\"; char q = '\"'; String t = \"\"\"\n  https://t.b\n\"\"\";");
		assertTrue(!c.code().contains("setAlwaysOnTop") && !c.code().contains("Serverbound"));
		assertTrue(c.strings().contains("https://x.y/z"));
		assertTrue(c.strings().stream().anyMatch(x -> x.contains("https://t.b")));
		assertEquals(c.raw().length(), c.code().length());
	}
}
