package dev.tige.coaltracker.command;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** G25: every command word in Commands must be in the cheat sheet, so the chat help never goes stale. */
class CommandDocsTest {
	private static final Path DIR = Path.of("src/main/java/dev/tige/coaltracker/command");
	/** The command groups split out of Commands in 3.100.0 (CH2); each adds its top-level words in attach(). */
	private static final List<String> GROUPS = List.of("SessionCommands", "HudCommands", "MoneyCommands", "GoalCommands", "FeatureCommands");

	private static String source() throws Exception {
		StringBuilder b = new StringBuilder(Files.readString(DIR.resolve("Commands.java")));
		for (String g : GROUPS) b.append('\n').append(Files.readString(DIR.resolve(g + ".java")));
		return b.toString();
	}

	/** Top-level sub-commands: in Commands at six tabs, in the group files at three (right under "root"). */
	private static String topLevel() throws Exception {
		StringBuilder b = new StringBuilder();
		Matcher core = Pattern.compile("(?m)^\\t{6}\\.then\\(literal\\(\"([a-z_]+)\"\\)").matcher(Files.readString(DIR.resolve("Commands.java")));
		while (core.find()) b.append(core.group(1)).append(' ');
		for (String g : GROUPS) {
			Matcher m = Pattern.compile("(?m)^\\t{3}\\.then\\(literal\\(\"([a-z_]+)\"\\)").matcher(Files.readString(DIR.resolve(g + ".java")));
			while (m.find()) b.append(m.group(1)).append(' ');
		}
		return b.toString();
	}

	private static String allUsage() {
		StringBuilder b = new StringBuilder();
		for (CommandDocs.Cmd c : CommandDocs.COMMANDS) b.append(' ').append(c.usage().replaceAll("[<>\\[\\]|]", " ")).append(' ');
		return b.toString();
	}

	@Test
	void everyTopLevelSubcommandHasAnEntry() throws Exception {
		Matcher m = Pattern.compile("([a-z_]+) ").matcher(topLevel());
		List<String> missing = new ArrayList<>();
		int found = 0;
		while (m.find()) {
			found++;
			String word = m.group(1);
			boolean ok = CommandDocs.COMMANDS.stream().anyMatch(c -> c.usage().startsWith("/skycompanion " + word + " ") || c.usage().equals("/skycompanion " + word));
			if (!ok) missing.add(word);
		}
		assertTrue(found > 30, "the scan found only " + found + " subcommands; did Commands.java change shape?");
		assertTrue(missing.isEmpty(), "add these to CommandDocs: " + missing);
	}

	@Test
	void everyCommandWordAppearsSomewhere() throws Exception {
		String src = source();
		Set<String> words = new HashSet<>();
		Matcher m = Pattern.compile("literal\\(\"([a-z_]+)\"\\)").matcher(src);
		while (m.find()) words.add(m.group(1));
		Matcher pm = Pattern.compile("priceMode\\(\"([a-z_]+)\"").matcher(src);
		while (pm.find()) words.add(pm.group(1));
		words.add("above");
		words.add("below");
		words.remove("coaltracker");
		String usage = allUsage();
		List<String> missing = new ArrayList<>();
		for (String w : words) if (!usage.contains(" " + w + " ") && !usage.contains("/" + w + " ")) missing.add(w);
		assertTrue(missing.isEmpty(), "command words not in CommandDocs: " + missing);
	}

	@Test
	void everySectionIsKnownAndUsed() {
		for (CommandDocs.Cmd c : CommandDocs.COMMANDS) assertTrue(CommandDocs.SECTIONS.contains(c.section()), c.usage());
		for (String s : CommandDocs.SECTIONS) if (!s.equals(CommandDocs.KEYS)) assertFalse(CommandDocs.section(s).isEmpty(), s);
	}

	@Test
	void everyKeybindIsListed() throws Exception {
		String client = Files.readString(Path.of("src/main/java/dev/tige/coaltracker/CoalTrackerClient.java"));
		Matcher m = Pattern.compile("new KeyMapping\\(\"(key\\.coaltracker\\.[a-z_]+)\"").matcher(client);
		int n = 0;
		while (m.find()) {
			n++;
			String id = m.group(1);
			assertTrue(CommandDocs.KEY_LIST.stream().anyMatch(k -> id.equals(k.mapping())), "keybind not in CommandDocs: " + id);
		}
		assertTrue(n >= 5);
	}

	@Test
	void suggestionStopsAtThePlaceholder() {
		assertEquals("/skycompanion goal add ", new CommandDocs.Cmd("x", "/skycompanion goal add <amount> coleweight", "").suggestion());
		assertEquals("/skycompanion route next ", new CommandDocs.Cmd("x", "/skycompanion route next | previous", "").suggestion());
		assertEquals("/skycompanion gui", new CommandDocs.Cmd("x", "/skycompanion gui", "").suggestion());
		assertEquals("/skycompanion", new CommandDocs.Cmd("x", "/skycompanion", "").suggestion());
	}

	@Test
	void sectionWordsAndSearch() {
		assertEquals("Keys", CommandDocs.sectionNamed("keys"));
		assertEquals("Keys", CommandDocs.sectionNamed("key"));
		assertEquals("Economy", CommandDocs.sectionNamed("ECONOMY"));
		assertNull(CommandDocs.sectionNamed("route stuff"));
		assertTrue(CommandDocs.search("route").size() >= 8);
		assertTrue(CommandDocs.search("price alert").stream().anyMatch(c -> c.usage().contains("alert")));
		assertFalse(CommandDocs.searchKeys("waypoint").isEmpty());
	}
}
