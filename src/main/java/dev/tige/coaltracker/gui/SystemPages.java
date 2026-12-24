package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.config.Config;
import dev.tige.coaltracker.config.Config.PriceMode;
import dev.tige.coaltracker.core.Events;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Islands;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;
import dev.tige.coaltracker.economy.PriceManager;
import dev.tige.coaltracker.goals.Goal;
import dev.tige.coaltracker.goals.Goals;
import dev.tige.coaltracker.hud.HudElement;
import dev.tige.coaltracker.routes.Route;
import dev.tige.coaltracker.routes.Waypoint;
import dev.tige.coaltracker.hud.HudManager;
import dev.tige.coaltracker.hud.HudPlacement;
import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.economy.PriceHistory;
import dev.tige.coaltracker.storage.Exporter;
import dev.tige.coaltracker.storage.SessionStorage;
import dev.tige.coaltracker.tracking.SessionManager;
import dev.tige.coaltracker.tracking.Stats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleConsumer;

import static dev.tige.coaltracker.gui.CombatPages.*;
import static dev.tige.coaltracker.gui.ForgePages.*;
import static dev.tige.coaltracker.gui.GoalPages.*;
import static dev.tige.coaltracker.gui.HistoryPages.*;
import static dev.tige.coaltracker.gui.HomePages.*;
import static dev.tige.coaltracker.gui.InventoryPages.*;
import static dev.tige.coaltracker.gui.LivePages.*;
import static dev.tige.coaltracker.gui.MiningHistoryPages.*;
import static dev.tige.coaltracker.gui.MiningPages.*;
import static dev.tige.coaltracker.gui.MoneyPages.*;
import static dev.tige.coaltracker.gui.Pages.*;
import static dev.tige.coaltracker.gui.RoutePages.*;
import static dev.tige.coaltracker.gui.SkillPages.*;
import static dev.tige.coaltracker.gui.YouPages.*;

/** Settings, feature health, backups, price alerts and Spotify. Split out of {@link Pages} (audit A11); shared helpers stay in Pages. */
public final class SystemPages {
	private SystemPages() {}


	// ---- Feature health (3.18.0, idea G16) ------------------------------------------------------

	static int healthFilter = 0;
	static volatile String healthMessage = "";
	static long healthClearArmedAt = 0;
	static final List<String> HEALTH_FILTERS = List.of("Everything", "Never seen", "Errors or unread", "Seen");

	/** "What SkyCompanion never does" (RL3, 4.0.0-beta.19): words in {@code rules.RulesText}, online list from NetRules. */
	static List<Row> rules() {
		List<Row> rows = new ArrayList<>();
		// The page header already names it, so the words start with the intro.
		rows.add(new Row.Note(dev.tige.coaltracker.rules.RulesText.INTRO, Theme.MUTED));
		rules(rows, "It never", dev.tige.coaltracker.rules.RulesText.NEVER);
		rows.add(new Row.Note(dev.tige.coaltracker.rules.RulesText.READS, Theme.MUTED));
		rules(rows, "The few exceptions", dev.tige.coaltracker.rules.RulesText.EXCEPTIONS);
		rows.add(new Row.Note(dev.tige.coaltracker.rules.RulesText.GUARD, Theme.MUTED));
		rules(rows, "What it contacts online", dev.tige.coaltracker.rules.RulesText.online());
		rows.add(new Row.Note(dev.tige.coaltracker.rules.RulesText.ONLINE_NOTE, Theme.MUTED));
		rows.add(new Row.Buttons(List.of(new Row.Button("Open Feature Health", () -> {
			if (lastActions != null) lastActions.openPage(Page.HEALTH);
		}))));
		rows.add(new Row.Gap());
		rows.add(new Row.Note(dev.tige.coaltracker.rules.RulesText.OWN_RISK, Theme.MUTED)); // V33: read text is MUTED (4.5:1), DIM is for hints
		return rows;
	}

	private static void rules(List<Row> rows, String title, List<dev.tige.coaltracker.rules.RulesText.Line> lines) {
		rows.add(new Row.Title(title));
		for (var l : lines) rows.add(new Row.Note("§l" + l.head() + "§r  ·  " + l.text(), Theme.TEXT));
	}

	static List<Row> health() {
		List<Row> rows = new ArrayList<>();
		List<dev.tige.coaltracker.health.Health.Row> all = dev.tige.coaltracker.health.Health.rows();
		int[] c = dev.tige.coaltracker.health.Health.counts(all);
		int unread = 0;
		for (var r : all) if (r.entry().odd > 0) unread++;
		rows.add(new Row.Title("Feature health"));
		rows.add(new Row.Note("Every part of the mod that reads Hypixel text notes when it matched real text and when it could not read it.", Theme.MUTED));
		rows.add(new Row.Note("Seen means the reader works on real text; it does not prove the numbers are right. Kept on this PC only.", Theme.MUTED));
		rows.add(new Row.Cards(List.of(
				new Row.Card("Seen", c[0] + " of " + all.size(), Theme.GOOD),
				new Row.Card("Never seen", String.valueOf(c[1]), c[1] > 0 ? Theme.TEXT : Theme.MUTED),
				new Row.Card("Errors", String.valueOf(c[2]), c[2] > 0 ? Theme.BAD : Theme.MUTED),
				new Row.Card("Couldn't read", String.valueOf(unread), unread > 0 ? Theme.WARN : Theme.MUTED))));
		// Check list (4.0.0-beta.32, QA2): features still to confirm in game, on their own page.
		int toCheck = dev.tige.coaltracker.health.Checks.counts(shownChecks())[0];
		rows.add(new Row.Buttons(List.of(new Row.Button("Check list: " + toCheck + " to check", () -> {
			if (lastActions != null) lastActions.openPage(Page.CHECKS);
		}))));
		// "A reader broke" alert (3.106.0, idea G33)
		List<dev.tige.coaltracker.health.BrokeRule.Broken> broken = dev.tige.coaltracker.health.Health.broken();
		if (!broken.isEmpty()) {
			rows.add(new Row.Title("Look broken (" + broken.size() + ")"));
			for (var b : broken) {
				rows.add(new Row.Note(dev.tige.coaltracker.health.BrokeRule.line(b, dev.tige.coaltracker.health.Health::shortDate), Theme.BAD));
				var r = dev.tige.coaltracker.health.Readers.get(b.id());
				if (r != null) rows.add(new Row.Note("    Feeds: " + r.feeds() + "  ·  To test: " + r.howTo(), Theme.MUTED));
			}
			rows.add(new Row.Note("Usually a Hypixel update changed the text. It clears by itself once the reader matches again.", Theme.MUTED));
		}
		// Client-side breaking check (M30, 4.0.0-beta.31): who broke the blocks this session, and anything that went wrong.
		var bc = Mod.BREAK_CHECK;
		rows.add(new Row.Title("Block counting this session"));
		rows.add(new Row.Cards(List.of(
				new Row.Card("Broken by the server", String.valueOf(bc.serverBreaks()), Theme.TEXT),
				new Row.Card("Broken by your game", String.valueOf(bc.clientBreaks()), bc.clientBreaks() > 0 ? Theme.ACCENT : Theme.MUTED),
				new Row.Card("Ghost blocks taken back", String.valueOf(bc.ghosts()), bc.ghosts() > 0 ? Theme.WARN : Theme.MUTED),
				new Row.Card("Left bedrock", String.valueOf(bc.bedrockBreaks()), Theme.MUTED))));
		if (bc.stoneBreaks() > 0) rows.add(new Row.Note(bc.stoneBreaks() + (bc.stoneBreaks() == 1 ? " ore" : " ores") + " turned into stone when mined (Golemforge and Deep Caverns). Counted above.", Theme.MUTED));
		if (bc.warnedAt() > 0) rows.add(new Row.Note("You hit blocks for 60 s with none counted (" + dev.tige.coaltracker.health.Health.when(bc.warnedAt())
				+ "). If this keeps happening, Hypixel may have changed how blocks break: save a capture and send it.", Theme.BAD));
		else if (bc.hitWithoutCountMs() >= 10_000) rows.add(new Row.Note("Hitting blocks for " + bc.hitWithoutCountMs() / 1000 + " s with none counted yet.", Theme.WARN));
		rows.add(new Row.Note("\"Broken by your game\" grows once Hypixel's client-side breaking is live where you mine. A ghost block is one your game broke and Hypixel put back; it is taken off the count. Blocks that turn into bedrock (Dwarven Mines) are not counted.", Theme.MUTED));
		// Web hosts this run (4.0.0-beta.9, RL2): everything the mod talked to, and anything it refused.
		List<dev.tige.coaltracker.core.NetLog.Entry> hosts = dev.tige.coaltracker.core.Net.LOG.entries();
		rows.add(new Row.Title("Web hosts this run (" + hosts.size() + ")"));
		if (hosts.isEmpty()) rows.add(new Row.Note("Nothing contacted yet this run.", Theme.MUTED));
		for (var h : hosts) {
			if (h.refused > 0) rows.add(new Row.Note(h.host + "  §crefused " + h.refused + "x§r  ·  " + h.reason + ", last "
					+ dev.tige.coaltracker.health.Health.when(h.lastAt), Theme.BAD));
			else rows.add(new Row.Note(h.host + "  ·  " + h.sent + (h.sent == 1 ? " request" : " requests") + ", last "
					+ dev.tige.coaltracker.health.Health.when(h.lastAt), Theme.TEXT));
		}
		rows.add(new Row.Note("The mod only contacts hosts on its built-in list (Hypixel public data, NEU/SkyHanni repos, Coleweight, Spotify and Discord when set up) and refuses anything else.", Theme.MUTED));
		// Tick steps (3.117.0, RT4): side features paused after repeated errors, core steps that keep failing.
		List<dev.tige.coaltracker.health.StepBook.Step> steps = dev.tige.coaltracker.health.TickGuard.BOOK.steps();
		if (!steps.isEmpty()) {
			int paused = dev.tige.coaltracker.health.TickGuard.BOOK.pausedCount();
			rows.add(new Row.Title("Features with errors this run (" + steps.size() + ")"));
			for (var s : steps) {
				String state = s.paused ? "§cpaused" : s.core ? "§ekeeps running" : "§7running";
				rows.add(new Row.Note(s.label + "  " + state + "§r  ·  " + s.errors + (s.errors == 1 ? " error" : " errors") + ", last "
						+ dev.tige.coaltracker.health.Health.when(s.lastErrorAt), s.paused ? Theme.BAD : Theme.WARN));
				rows.add(new Row.Note("    " + s.lastError, Theme.MUTED));
			}
			rows.add(new Row.Note("A feature that fails 3 times in a minute is paused until you restart, so it can't crash the game. Tracking itself is never paused.", Theme.MUTED));
			if (paused > 0) rows.add(new Row.Buttons(List.of(new Row.Button("Resume paused features", () -> {
				int n = dev.tige.coaltracker.health.TickGuard.BOOK.resumeAll();
				healthMessage = n == 1 ? "1 feature runs again." : n + " features run again.";
			}))));
			rows.add(Pages.settingsLink(TAB_NOTICES, "Feature paused toast"));
		}
		costRows(rows);
		rows.add(Pages.settingsLink(TAB_NOTICES, "Reader stopped working toast"));
		rows.add(new Row.Note("A reader that matched on most days you did its activity, then not on the last 2, or that could not read its text on 2 days. Once per break, a minute after you join SkyBlock.", Theme.MUTED));
		rows.add(new Row.Dropdown("Show", HEALTH_FILTERS, healthFilter, i -> healthFilter = i));
		long now = System.currentTimeMillis();
		boolean armed = now - healthClearArmedAt < 5000;
		rows.add(new Row.Buttons(List.of(
				new Row.Button("Write report file", () -> {
					healthMessage = "Writing the report...";
					dev.tige.coaltracker.health.Health.export(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir(),
							path -> healthMessage = path == null ? "Could not write the report (see the log)." : "Report written: coaltracker-debug/" + path.getFileName());
				}),
				new Row.Button(armed ? "Click again to clear" : "Clear history", () -> {
					if (System.currentTimeMillis() - healthClearArmedAt < 5000) {
						dev.tige.coaltracker.health.Health.clear();
						healthClearArmedAt = 0;
						healthMessage = "Feature health cleared.";
					} else {
						healthClearArmedAt = System.currentTimeMillis();
					}
				}))));
		if (!healthMessage.isEmpty()) rows.add(new Row.Note(healthMessage, Theme.ACCENT));
		rows.add(new Row.Gap());
		float[] cols = {0.58f, 0.74f, 1.0f};
		rows.add(new Row.Table(new String[]{"Reader", "Where", "Count", "Last seen"}, cols, true));
		int shown = 0;
		for (var r : all) {
			var e = r.entry();
			boolean bad = e.errors > 0 || e.odd > 0;
			boolean show = switch (healthFilter) {
				case 1 -> !e.seen();
				case 2 -> bad;
				case 3 -> e.seen();
				default -> true;
			};
			if (!show) continue;
			shown++;
			String color = e.errors > 0 ? "§c" : e.seen() ? "§a" : "§7";
			rows.add(new Row.Table(new String[]{color + r.reader().label(), "§7" + r.reader().kind().label,
					e.seen() ? TextUtil.fmt(e.count) : "§7-", e.seen() ? healthAgo(now - e.last) : "§7never"}, cols, false));
			rows.add(new Row.Note("    Feeds: " + r.reader().feeds() + (e.seen() ? "" : "  ·  To test: " + r.reader().howTo()), Theme.MUTED));
			if (e.errors > 0) rows.add(new Row.Note("    " + e.errors + " error" + (e.errors == 1 ? "" : "s") + ", last " + healthAgo(now - e.lastErrorAt) + ": " + e.lastError + "  ·  on: " + e.lastErrorLine, Theme.BAD));
			if (e.odd > 0) rows.add(new Row.Note("    Couldn't read " + e.odd + "x, last " + healthAgo(now - e.lastOddAt) + ": " + e.lastOddLine, Theme.WARN));
		}
		if (shown == 0) rows.add(new Row.Note("Nothing here.", Theme.MUTED));
		return rows;
	}

	// ---- Check list (4.0.0-beta.32, idea QA2) ----------------------------------------------------

	static int checkFilter = 0;
	/** The check answered last: it stays on "To check" with its Undo (and What's wrong) until the next answer or filter change. */
	static String justAnswered = null;
	/** Its place in the list before the answer ({@code Checks.rank}), so it does not move. */
	static int justAnsweredRank = 0;
	static final List<String> CHECK_FILTERS = List.of("To check", "Broken", "Works", "Skipped", "Everything");

	/** General checks always show; a skill's checks show unless the skill is hidden, and only under All or that skill. */
	static boolean checkShown(dev.tige.coaltracker.health.Checks.Check c, Group filter) {
		if (c.activity() == null) return true;
		Group g = Group.of(c.activity());
		return !Pages.hiddenSkill(g) && (filter == null || filter == g);
	}

	/** The checks this page shows, in page order. */
	static List<dev.tige.coaltracker.health.Checks.Line> shownChecks() {
		Group f = Pages.skillFilter();
		List<dev.tige.coaltracker.health.Checks.Line> out = new ArrayList<>();
		for (var l : dev.tige.coaltracker.health.CheckList.lines(checkFilter == 0 ? justAnswered : null, justAnsweredRank)) if (checkShown(l.check(), f)) out.add(l);
		return out;
	}

	static List<Row> checkList() {
		List<Row> rows = new ArrayList<>();
		List<dev.tige.coaltracker.health.Checks.Line> lines = shownChecks();
		int[] c = dev.tige.coaltracker.health.Checks.counts(lines);
		rows.add(new Row.Note("Every feature not yet confirmed in game, with how to check it. Answer as you play; an update that changes a feature brings its line back.", Theme.MUTED));
		rows.add(new Row.Note("\"Seen in game\" means the text it reads has shown up on this PC, so there is something to look at. Answers stay on this PC (config/coaltracker/checks.json) and go in the Feature Health report.", Theme.MUTED));
		rows.add(new Row.Cards(List.of(
				new Row.Card("To check", String.valueOf(c[0]), c[0] > 0 ? Theme.TEXT : Theme.MUTED),
				new Row.Card("Works", String.valueOf(c[1]), c[1] > 0 ? Theme.GOOD : Theme.MUTED),
				new Row.Card("Broken", String.valueOf(c[2]), c[2] > 0 ? Theme.BAD : Theme.MUTED),
				new Row.Card("Skipped", String.valueOf(c[3]), Theme.MUTED))));
		rows.add(new Row.Dropdown("Show", CHECK_FILTERS, checkFilter, i -> {
			checkFilter = i;
			justAnswered = null;
		}));
		rows.add(new Row.Buttons(List.of(
				new Row.Button("Write report file", () -> {
					healthMessage = "Writing the report...";
					dev.tige.coaltracker.health.Health.export(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir(),
							path -> healthMessage = path == null ? "Could not write the report (see the log)." : "Report written: coaltracker-debug/" + path.getFileName());
				}),
				new Row.Button("Open Feature Health", () -> {
					if (lastActions != null) lastActions.openPage(Page.HEALTH);
				}))));
		if (!healthMessage.isEmpty()) rows.add(new Row.Note(healthMessage, Theme.ACCENT));
		dev.tige.coaltracker.data.Activity group = null;
		boolean first = true;
		int shown = 0;
		for (var l : lines) {
			boolean show = switch (checkFilter) {
				case 0 -> l.status().open() || l.check().id().equals(justAnswered);
				case 1 -> l.status() == dev.tige.coaltracker.health.CheckBook.Status.BROKEN;
				case 2 -> l.status() == dev.tige.coaltracker.health.CheckBook.Status.WORKS;
				case 3 -> l.status() == dev.tige.coaltracker.health.CheckBook.Status.SKIPPED;
				default -> true;
			};
			if (!show) continue;
			var k = l.check();
			if (first || k.activity() != group) {
				group = k.activity();
				first = false;
				rows.add(new Row.Title(group == null ? "General" : group.label));
			}
			shown++;
			checkRows(rows, l);
		}
		if (shown == 0) rows.add(new Row.Note(checkFilter == 0 ? "Nothing left to check here. New features show up after an update." : "Nothing here.", Theme.MUTED));
		return rows;
	}

	private static final float[] CHECK_COLS = {1.0f};

	private static void checkRows(List<Row> rows, dev.tige.coaltracker.health.Checks.Line l) {
		var k = l.check();
		var a = l.answer();
		String color = switch (l.status()) {
			case OPEN -> "§f";
			case CHANGED -> "§e";
			case WORKS -> "§a";
			case BROKEN -> "§c";
			case SKIPPED -> "§7";
		};
		String seen = switch (l.ready()) {
			case SEEN -> "§aseen in game";
			case PARTLY -> "§e" + l.seenReaders() + " of " + k.readers().size() + " seen in game";
			case NOT_SEEN -> "§7not seen in game yet";
			case NO_READER -> "";
		};
		rows.add(new Row.Table(new String[]{color + k.name(), seen}, CHECK_COLS, false));
		String how = "    How: " + k.howTo();
		if (l.status() == dev.tige.coaltracker.health.CheckBook.Status.CHANGED && a != null)
			how += "  ·  §eChanged in " + k.since() + " since you said " + a.answer.key;
		rows.add(new Row.Note(how, Theme.DIM));
		if (a != null && !l.status().open()) {
			String said = switch (a.answer) {
				case WORKS -> "Works";
				case BROKEN -> "Broken" + (a.reason.isEmpty() ? "" : ": " + a.reason);
				case SKIP -> "Skipped";
			};
			rows.add(new Row.Note("    " + said + ", answered on " + a.version.replaceFirst("\\+.*$", "") + ", " + dev.tige.coaltracker.health.Health.shortDate(a.at), Theme.MUTED));
			if (a.answer == dev.tige.coaltracker.health.CheckBook.Answer.BROKEN) {
				int r = Math.max(0, dev.tige.coaltracker.health.CheckBook.REASONS.indexOf(a.reason));
				rows.add(new Row.Dropdown("What's wrong", dev.tige.coaltracker.health.CheckBook.REASONS, r,
						i -> dev.tige.coaltracker.health.CheckList.reason(k, dev.tige.coaltracker.health.CheckBook.REASONS.get(i))));
			}
			rows.add(new Row.Buttons(List.of(new Row.Button("Undo", () -> {
				dev.tige.coaltracker.health.CheckList.undo(k);
				justAnswered = null;
			}))));
		} else {
			rows.add(new Row.Buttons(List.of(
					new Row.Button("Works", () -> answerCheck(l, dev.tige.coaltracker.health.CheckBook.Answer.WORKS)),
					new Row.Button("Broken", () -> answerCheck(l, dev.tige.coaltracker.health.CheckBook.Answer.BROKEN)),
					new Row.Button("Skip", () -> answerCheck(l, dev.tige.coaltracker.health.CheckBook.Answer.SKIP)))));
		}
	}

	private static void answerCheck(dev.tige.coaltracker.health.Checks.Line l, dev.tige.coaltracker.health.CheckBook.Answer a) {
		dev.tige.coaltracker.health.CheckList.answer(l.check(), a);
		justAnswered = l.check().id();
		justAnsweredRank = dev.tige.coaltracker.health.Checks.rank(l);
	}

	static boolean costShowAll = false;

	/** Cost per feature (4.0.0-beta.3, idea PF2): time each tick step, HUD card and drawing took over the last minute. */
	static void costRows(List<Row> rows) {
		List<dev.tige.coaltracker.health.CostBook.Cost> costs = dev.tige.coaltracker.health.Costs.BOOK.snapshot(System.nanoTime());
		rows.add(new Row.Title("Cost per feature (last minute)"));
		if (costs.isEmpty()) {
			rows.add(new Row.Note("Nothing measured yet. Join a world and come back in a few seconds.", Theme.MUTED));
			return;
		}
		double total = dev.tige.coaltracker.health.CostBook.totalMsPerSecond(costs);
		int flagged = 0;
		for (var c : costs) if (c.flagged()) flagged++;
		rows.add(new Row.Cards(List.of(
				new Row.Card("SkyCompanion total", dev.tige.coaltracker.health.CostBook.ms(total) + "/s", total > 50 ? Theme.WARN : Theme.TEXT),
				new Row.Card("Share of time", String.format(java.util.Locale.ROOT, "%.1f%%", total / 10), total > 50 ? Theme.WARN : Theme.TEXT),
				new Row.Card("Over 1 ms a run", String.valueOf(flagged), flagged > 0 ? Theme.BAD : Theme.MUTED))));
		rows.add(new Row.Note("Average and worst time per run, and the time per second of play (a cheap step that runs every frame can still add up). Red: over 1 ms a run on average.", Theme.MUTED));
		// PF6: whether Low-FPS mode is lightening the drawing now
		boolean low = dev.tige.coaltracker.health.LowFps.on();
		rows.add(new Row.Note("Low-FPS mode: " + dev.tige.coaltracker.health.LowFps.status(), low ? Theme.WARN : Theme.MUTED));
		rows.add(Pages.settingsLink(TAB_HUD, "Low-FPS mode"));
		float[] cols = {0.46f, 0.62f, 0.77f, 1.0f};
		rows.add(new Row.Table(new String[]{"Feature", "Kind", "Average", "Worst", "Per second"}, cols, true));
		int limit = costShowAll ? costs.size() : 12, shown = 0;
		for (var c : costs) {
			if (shown >= limit && !c.flagged()) continue;
			shown++;
			String color = c.flagged() ? "§c" : "§f";
			rows.add(new Row.Table(new String[]{color + c.label(), "§7" + c.kind().label, color + dev.tige.coaltracker.health.CostBook.ms(c.avgMs()),
					"§7" + dev.tige.coaltracker.health.CostBook.ms(c.maxMs()), dev.tige.coaltracker.health.CostBook.ms(c.msPerSecond())}, cols, false));
		}
		if (costs.size() > 12) rows.add(new Row.Buttons(List.of(new Row.Button(costShowAll ? "Show top 12" : "Show all " + costs.size(), () -> costShowAll = !costShowAll))));
		rows.add(new Row.Note("Measured only while you play, kept in memory for one minute. Feature times don't include the features they run inside them.", Theme.MUTED));
	}

	static String healthAgo(long ms) {
		if (ms < 60_000) return "just now";
		long m = ms / 60_000;
		if (m < 60) return m + " min ago";
		long h = m / 60;
		if (h < 48) return h + " h ago";
		return (h / 24) + " days ago";
	}

	// ---- Save backups (3.27.0, idea G26) ----------------------------------------------------------

	static String selectedBackup = null;
	static boolean restoreLifetime = false;
	static long restoreArmedAt = 0;
	static volatile String backupMessage = "";

	static String doctorArmed = null;
	static long doctorArmedAt = 0;

	/** Save doctor (DS1, 4.0.0-beta.6): what the start-up check found, with restore and dismiss per file. */
	static void saveDoctorRows(List<Row> rows, long now) {
		var doc = dev.tige.coaltracker.backup.Backups.doctor();
		if (doc == null) return;
		if (doc.findings().isEmpty()) {
			rows.add(new Row.Note("Save doctor: all " + doc.checked() + " save files read fine at this start.", Theme.GOOD));
			return;
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Broken save files"));
		rows.add(new Row.Note("These files could not be read at game start. They were moved to the broken folder, not deleted, and the mod started those saves fresh.", Theme.BAD));
		java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("d MMM HH:mm");
		java.time.ZoneId zone = java.time.ZoneId.systemDefault();
		for (var x : doc.findings()) {
			String name = dev.tige.coaltracker.backup.SaveDoctor.shortName(x.file());
			rows.add(new Row.KeyValue(name.length() > 40 ? name.substring(0, 37) + "..." : name,
					"found " + java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(x.at()), zone).format(f)));
			rows.add(new Row.Note("Problem: " + x.problem(), Theme.MUTED));
			List<Row.Button> b = new ArrayList<>();
			if (x.goodBackup() != null) {
				String when = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(x.goodBackupAt()), zone).format(f);
				boolean lifetime = x.file().equals(dev.tige.coaltracker.backup.BackupCore.LIFETIME);
				rows.add(new Row.Note("A readable copy is in the backup of " + when + "; that backup is kept until you restore or dismiss this. Restoring puts that copy back"
						+ (lifetime ? ", so lifetime totals go back to that backup's numbers (what you gained since is not added)." : " and replaces what was saved since."), Theme.MUTED));
				boolean armed = x.file().equals(doctorArmed) && now - doctorArmedAt < 5000;
				b.add(new Row.Button(armed ? "Click again to confirm" : "Restore from " + when, () -> {
					if (x.file().equals(doctorArmed) && System.currentTimeMillis() - doctorArmedAt < 5000) {
						doctorArmed = null;
						backupMessage = "Setting the restore...";
						dev.tige.coaltracker.backup.Backups.restoreFinding(x, m -> backupMessage = m);
					} else {
						doctorArmed = x.file();
						doctorArmedAt = System.currentTimeMillis();
					}
				}));
			} else {
				rows.add(new Row.Note("No backup has a readable copy of this file.", Theme.MUTED));
			}
			b.add(new Row.Button("Dismiss", () -> dev.tige.coaltracker.backup.Backups.dismissFinding(x, m -> backupMessage = m)));
			rows.add(new Row.Buttons(b));
		}
		java.nio.file.Path folder = dev.tige.coaltracker.backup.Backups.folder();
		if (folder != null) rows.add(new Row.Buttons(List.of(new Row.Button("Open broken folder", () -> {
			java.nio.file.Path broken = folder.resolve(dev.tige.coaltracker.backup.SaveDoctor.BROKEN_DIR);
			try {
				java.nio.file.Files.createDirectories(broken);
				net.minecraft.util.Util.getPlatform().openUri(broken.toUri());
			} catch (Exception e) {
				backupMessage = "Could not open the folder: " + broken;
			}
		}))));
		rows.add(new Row.Gap());
	}

	static List<Row> backups(long now) {
		List<Row> rows = new ArrayList<>();
		List<dev.tige.coaltracker.backup.BackupCore.Entry> all = dev.tige.coaltracker.backup.Backups.entries();
		var pending = dev.tige.coaltracker.backup.Backups.pending();
		var result = dev.tige.coaltracker.backup.Backups.result();
		rows.add(new Row.Title("Backups"));
		rows.add(new Row.Note("A zip of your saves is made on the first game start each day, before a new mod version runs, and before a restore or a settings import.", Theme.MUTED));
		rows.add(new Row.Note("The last " + dev.tige.coaltracker.backup.BackupCore.KEEP_REGULAR + " daily or manual backups are kept, plus the last "
				+ dev.tige.coaltracker.backup.BackupCore.KEEP_SPECIAL + " of each other kind. Price caches and the item list download are left out.", Theme.MUTED));
		long total = 0;
		for (var e : all) total += e.bytes();
		rows.add(new Row.Cards(List.of(
				new Row.Card("Backups", String.valueOf(all.size()), Theme.TEXT),
				new Row.Card("Disk space", backupSize(total), Theme.TEXT),
				new Row.Card("Newest", all.isEmpty() ? "none" : backupAgo(now - all.get(0).createdAt()), all.isEmpty() ? Theme.WARN : Theme.GOOD))));
		saveDoctorRows(rows, now);
		if (result != null) {
			rows.add(new Row.Note((result.ok() ? "Last restore: " : "") + result.message(), result.ok() ? Theme.GOOD : Theme.BAD));
			rows.add(new Row.Buttons(List.of(new Row.Button("Dismiss", dev.tige.coaltracker.backup.Backups::dismissResult))));
		}
		if (pending != null) {
			rows.add(new Row.Note("Restore waiting for the next game start: " + pending.file()
					+ (pending.only() != null ? " (only " + String.join(", ", pending.only().stream().map(dev.tige.coaltracker.backup.SaveDoctor::shortName).toList()) + ")"
					: pending.lifetime() ? " (including lifetime totals)" : " (lifetime totals kept)")
					+ ". Close the game and start it again to apply it.", Theme.WARN));
			rows.add(new Row.Buttons(List.of(new Row.Button("Cancel restore", () -> dev.tige.coaltracker.backup.Backups.cancelRestore(m -> backupMessage = m)))));
		}
		List<Row.Button> top = new ArrayList<>();
		top.add(new Row.Button(dev.tige.coaltracker.backup.Backups.busy() ? "Saving..." : "Back up now", () -> {
			if (dev.tige.coaltracker.backup.Backups.busy()) return;
			backupMessage = "Saving a backup...";
			dev.tige.coaltracker.backup.Backups.backupNow(m -> backupMessage = m);
		}));
		java.nio.file.Path folder = dev.tige.coaltracker.backup.Backups.folder();
		if (folder != null) top.add(new Row.Button("Open folder", () -> {
			try {
				java.nio.file.Files.createDirectories(folder);
				net.minecraft.util.Util.getPlatform().openUri(folder.toUri());
			} catch (Exception e) {
				backupMessage = "Could not open the folder: " + folder;
			}
		}));
		rows.add(new Row.Buttons(top));
		if (!backupMessage.isEmpty()) rows.add(new Row.Note(backupMessage, Theme.ACCENT));
		rows.add(new Row.Gap());
		settingsFileRows(rows, now);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Backups made"));
		if (all.isEmpty()) {
			rows.add(new Row.Note("No backups yet.", Theme.MUTED));
			return rows;
		}
		float[] cols = {0.62f, 0.82f, 1.0f};
		rows.add(new Row.Table(new String[]{"Made", "Kind", "Sessions", "Size"}, cols, true));
		dev.tige.coaltracker.backup.BackupCore.Entry sel = null;
		java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("d MMM HH:mm");
		for (var e : all) {
			boolean on = e.name().equals(selectedBackup);
			if (on) sel = e;
			String when = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(e.createdAt()), java.time.ZoneId.systemDefault()).format(f);
			rows.add(new Row.Pick(new String[]{when, e.reason().label, String.valueOf(e.sessions()), backupSize(e.bytes())}, cols, on, () -> {
				if (!e.name().equals(selectedBackup)) {
					selectedBackup = e.name();
					restoreLifetime = false;
					restoreArmedAt = 0;
				}
			}));
		}
		rows.add(new Row.Gap());
		if (sel == null) {
			rows.add(new Row.Note("Click a backup to see what is in it and restore it.", Theme.MUTED));
			return rows;
		}
		final var chosen = sel;
		rows.add(new Row.Title("Restore this backup"));
		rows.add(new Row.KeyValue("File", chosen.name().length() > 44 ? chosen.name().substring(0, 41) + "..." : chosen.name()));
		rows.add(new Row.KeyValue("Made by", "SkyCompanion " + chosen.version()));
		rows.add(new Row.KeyValue("Holds", chosen.files() + " files, " + chosen.sessions() + " sessions"));
		var cur = dev.tige.coaltracker.backup.Backups.currentLifetime();
		var old = chosen.lifetime();
		float[] lc = {0.75f, 1.0f};
		rows.add(new Row.Table(new String[]{"Lifetime totals", "Now", "In backup"}, lc, true));
		rows.add(new Row.Table(new String[]{"Coal", cur == null ? "-" : TextUtil.fmt(cur.coal()), old == null ? "-" : TextUtil.fmt(old.coal())}, lc, false));
		rows.add(new Row.Table(new String[]{"Hard Stone", cur == null ? "-" : TextUtil.fmt(cur.hardStone()), old == null ? "-" : TextUtil.fmt(old.hardStone())}, lc, false));
		rows.add(new Row.Table(new String[]{"Coins", cur == null ? "-" : TextUtil.fmt(cur.coins()), old == null ? "-" : TextUtil.fmt(old.coins())}, lc, false));
		rows.add(new Row.Table(new String[]{"Mining time", cur == null ? "-" : TextUtil.time(cur.activeMs()), old == null ? "-" : TextUtil.time(old.activeMs())}, lc, false));
		rows.add(new Row.Toggle("Also restore lifetime totals (coaltracker-lifetime.json)", restoreLifetime, () -> {
			restoreLifetime = !restoreLifetime;
			restoreArmedAt = 0;
		}));
		if (restoreLifetime) rows.add(new Row.Note("Your lifetime totals will be replaced with the ones in this backup.", Theme.BAD));
		else rows.add(new Row.Note("Lifetime totals stay as they are now. Everything else goes back to this backup.", Theme.MUTED));
		rows.add(new Row.Note("Sessions made after this backup are kept. A backup of your saves as they are is made first, so a restore can be undone.", Theme.MUTED));
		boolean armed = now - restoreArmedAt < 5000;
		rows.add(new Row.Buttons(List.of(new Row.Button(armed ? "Click again to confirm" : "Restore this backup", () -> {
			if (System.currentTimeMillis() - restoreArmedAt < 5000) {
				restoreArmedAt = 0;
				backupMessage = "Setting the restore...";
				dev.tige.coaltracker.backup.Backups.stageRestore(chosen, restoreLifetime, m -> backupMessage = m);
			} else {
				restoreArmedAt = System.currentTimeMillis();
			}
		}))));
		return rows;
	}

	// ---- Settings file (3.53.0, idea G32) ---------------------------------------------------------

	static final java.util.EnumSet<dev.tige.coaltracker.settingsfile.SettingsFile.Section> settingsPicked =
			java.util.EnumSet.allOf(dev.tige.coaltracker.settingsfile.SettingsFile.Section.class);
	static volatile String settingsMessage = "";
	static long settingsArmedAt = 0, settingsCheckedAt = 0;

	static void settingsFileRows(List<Row> rows, long now) {
		if (now - settingsCheckedAt > 3000) {
			settingsCheckedAt = now;
			dev.tige.coaltracker.settingsfile.SettingsShare.refresh();
		}
		boolean busy = dev.tige.coaltracker.settingsfile.SettingsShare.busy();
		rows.add(new Row.Title("Settings file"));
		rows.add(new Row.Note("Copy your HUD layouts, look, goals, routes and alerts to your other PC: export here, copy the file to the same folder there, and import it.", Theme.MUTED));
		rows.add(new Row.Note("It never holds sessions, lifetime totals, collections, things read from the game, or your Discord link.", Theme.MUTED));
		List<Row.Button> b = new ArrayList<>();
		b.add(new Row.Button(busy ? "Working..." : "Export settings", () -> {
			if (dev.tige.coaltracker.settingsfile.SettingsShare.busy()) return;
			settingsMessage = "Exporting...";
			dev.tige.coaltracker.settingsfile.SettingsShare.export(m -> settingsMessage = m);
		}));
		b.add(new Row.Button("Open folder", () -> {
			java.nio.file.Path folder = dev.tige.coaltracker.settingsfile.SettingsShare.folder();
			try {
				java.nio.file.Files.createDirectories(folder);
				net.minecraft.util.Util.getPlatform().openUri(folder.toUri());
			} catch (Exception e) {
				settingsMessage = "Could not open the folder: " + folder;
			}
		}));
		rows.add(new Row.Buttons(b));
		if (!settingsMessage.isEmpty()) rows.add(new Row.Note(settingsMessage, Theme.ACCENT));
		var read = dev.tige.coaltracker.settingsfile.SettingsShare.lastRead();
		if (read == null) {
			rows.add(new Row.Note("No settings file in the folder yet.", Theme.MUTED));
			return;
		}
		if (!read.ok()) {
			rows.add(new Row.Note(read.error(), Theme.BAD));
			return;
		}
		var pv = read.preview();
		String when = pv.meta().madeAt() <= 0 ? "?" : java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(pv.meta().madeAt()),
				java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM HH:mm"));
		rows.add(new Row.KeyValue("File made", when + (pv.meta().pc() == null ? "" : " on " + pv.meta().pc()) + ", SkyCompanion " + pv.meta().version()));
		for (var sec : dev.tige.coaltracker.settingsfile.SettingsFile.Section.values()) {
			Integer n = pv.counts().get(sec);
			if (n == null) continue;
			String extra = switch (sec) {
				case GOALS -> pv.goals() + " goals";
				case ROUTES -> pv.routes() + " routes, " + pv.waypoints() + " waypoints";
				case ALERTS -> pv.priceAlerts() + " price alerts";
				default -> n + " settings";
			};
			rows.add(new Row.Toggle(sec.label + " (" + extra + ")", settingsPicked.contains(sec), () -> {
				if (!settingsPicked.remove(sec)) settingsPicked.add(sec);
				settingsArmedAt = 0;
			}));
		}
		rows.add(new Row.Note("Each ticked part replaces what this PC has. A backup of your saves is made first (\"Before import\" below), so you can go back.", Theme.MUTED));
		if (settingsPicked.isEmpty()) return;
		boolean armed = now - settingsArmedAt < 5000;
		rows.add(new Row.Buttons(List.of(new Row.Button(busy ? "Working..." : armed ? "Click again to confirm" : "Import ticked parts", () -> {
			if (dev.tige.coaltracker.settingsfile.SettingsShare.busy()) return;
			if (System.currentTimeMillis() - settingsArmedAt < 5000) {
				settingsArmedAt = 0;
				settingsMessage = "Making a backup, then importing...";
				dev.tige.coaltracker.settingsfile.SettingsShare.importPicked(java.util.EnumSet.copyOf(settingsPicked), m -> settingsMessage = m);
			} else {
				settingsArmedAt = System.currentTimeMillis();
			}
		}))));
	}

	/** Development preview only: select the newest backup and tick the lifetime box. */
	public static void previewBackups() {
		var all = dev.tige.coaltracker.backup.BackupCore.list(dev.tige.coaltracker.backup.Backups.folder());
		if (!all.isEmpty()) selectedBackup = all.get(0).name();
		restoreLifetime = true;
	}

	static String backupSize(long bytes) {
		if (bytes < 1024) return bytes + " B";
		if (bytes < 1024 * 1024) return String.format(java.util.Locale.ROOT, "%.0f KB", bytes / 1024.0);
		return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
	}

	static String backupAgo(long ms) {
		return healthAgo(ms);
	}

	// ---- Price alerts (2.20.0) -------------------------------------------------------------------

	static int selectedAlert = -1, draftAlertItem = 0;
	static boolean draftAlertAbove = true, draftAlertOffer = false;
	static double draftAlertPrice = -1;
	static final double[] ALERT_STEPS = {-0.05, -0.01, 0.01, 0.05};

	static void priceAlerts(List<Row> rows) {
		var bazaar = Mod.PRICES.bazaar;
		List<dev.tige.coaltracker.economy.PriceAlert> alerts = Mod.cfg.priceAlerts;
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Price alerts"));
		if (alerts.isEmpty()) rows.add(new Row.Note("No price alerts. Add one below, press P over any item in the item list, or /skycompanion alert below 800m hyperion.", Theme.MUTED));
		float[] cols = {0.62f, 0.82f, 1f};
		if (!alerts.isEmpty()) rows.add(new Row.Table(new String[]{"Alert", "Now", "State"}, cols, true));
		for (int i = 0; i < alerts.size(); i++) {
			dev.tige.coaltracker.economy.PriceAlert a = alerts.get(i);
			double now = dev.tige.coaltracker.economy.PriceAlerts.priceOf(a, bazaar, dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS);
			boolean met = dev.tige.coaltracker.economy.PriceAlerts.met(a, now);
			int index = i;
			rows.add(new Row.Pick(new String[]{dev.tige.coaltracker.economy.PriceAlerts.describe(a),
					now < 0 ? "§7?" : dev.tige.coaltracker.economy.PriceAlerts.coins(now), met ? "§acrossed" : "§7waiting"},
					cols, i == selectedAlert, () -> selectedAlert = selectedAlert == index ? -1 : index));
		}
		if (selectedAlert >= 0 && selectedAlert < alerts.size()) {
			int index = selectedAlert;
			rows.add(new Row.Buttons(List.of(new Row.Button("Remove alert", saving(() -> {
				Mod.cfg.priceAlerts.remove(index);
				selectedAlert = -1;
			})))));
		}
		List<String> ids = dev.tige.coaltracker.economy.PriceHistory.TIMING_IDS;
		draftAlertItem = Math.floorMod(draftAlertItem, ids.size());
		dev.tige.coaltracker.economy.PriceAlert draft = new dev.tige.coaltracker.economy.PriceAlert(ids.get(draftAlertItem), draftAlertAbove, 0, draftAlertOffer);
		double current = dev.tige.coaltracker.economy.PriceAlerts.priceOf(draft, bazaar);
		if (draftAlertPrice <= 0 && current > 0) draftAlertPrice = roundPrice(current);
		List<String> itemNames = new ArrayList<>(ids.size());
		for (String id : ids) itemNames.add(dev.tige.coaltracker.economy.PriceAlerts.name(id));
		rows.add(new Row.Dropdown("Item", itemNames, draftAlertItem, i -> {
			if (i != draftAlertItem) draftAlertPrice = -1;
			draftAlertItem = i;
		}));
		rows.add(new Row.Dropdown("Price", List.of("Instasell", "Sell offer (= instabuy)"), draftAlertOffer ? 1 : 0, i -> {
			if ((i == 1) != draftAlertOffer) draftAlertPrice = -1;
			draftAlertOffer = i == 1;
		}));
		rows.add(new Row.Dropdown("Alert when", List.of("At or above", "At or below"), draftAlertAbove ? 0 : 1, i -> draftAlertAbove = i == 0));
		rows.add(new Row.KeyValue("Alert price", draftAlertPrice > 0 ? dev.tige.coaltracker.economy.PriceAlerts.coins(draftAlertPrice)
				+ (current > 0 ? String.format(" §7(%+.1f%% vs now %s)", (draftAlertPrice / current - 1) * 100, dev.tige.coaltracker.economy.PriceAlerts.coins(current)) : "")
				: "§7waiting for Bazaar prices"));
		List<Row.Button> buttons = new ArrayList<>();
		for (double step : ALERT_STEPS) {
			buttons.add(new Row.Button(String.format("%+d%%", Math.round(step * 100)), () -> {
				if (draftAlertPrice > 0) draftAlertPrice = roundPrice(draftAlertPrice * (1 + step));
			}));
		}
		buttons.add(new Row.Button("Add alert", saving(() -> {
			if (draftAlertPrice <= 0) return;
			Mod.cfg.priceAlerts.add(new dev.tige.coaltracker.economy.PriceAlert(ids.get(draftAlertItem), draftAlertAbove, draftAlertPrice, draftAlertOffer));
		})));
		rows.add(new Row.Buttons(buttons));
		rows.add(new Row.Note("Prices are per item as the Bazaar shows them, before tax. One notice when it crosses;", Theme.MUTED));
		rows.add(new Row.Note("it is ready again once the price goes back. Exact prices: /skycompanion alert above 2.95m silex", Theme.MUTED));
		rows.add(new Row.Note("Any other item: press P over it in the item list (O), or /skycompanion alert below 800m hyperion.", Theme.MUTED));
		rows.add(new Row.Note("Items not on the Bazaar are watched by their lowest BIN on the Auction House.", Theme.MUTED));
		long ahAt = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS.fetchedAt();
		if (dev.tige.coaltracker.economy.PriceAlerts.anyAh(alerts)) rows.add(new Row.KeyValue("Auction House prices", ahAt == 0 ? "§7not read yet"
				: "read " + Math.max(0, (System.currentTimeMillis() - ahAt) / 60_000) + " min ago"));
		rows.add(new Row.Toggle("Read Auction House prices about hourly while an AH alert exists", Mod.cfg.priceAlertsAuctions,
				saving(() -> Mod.cfg.priceAlertsAuctions = !Mod.cfg.priceAlertsAuctions)));
	}

	/** Rounds to three significant figures so stepped prices stay readable. */
	static double roundPrice(double v) {
		if (v <= 0) return v;
		double mag = Math.pow(10, Math.floor(Math.log10(v)) - 2);
		return Math.round(v / mag) * mag;
	}

	// ---- Upgrades (2.19.0) -------------------------------------------------------------------------

	static List<Row> upgrades(long now) {
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Upgrade calculator"));
		rows.add(new Row.Note("Predicts coins/hr after a stat change from your own last 10 sessions of a method.", Theme.MUTED));
		rows.add(new Row.Note("Try one: /skycompanion upgrade gems speed 400 item TOPAZ_DRILL  or  coal fortune 60 cost 12m", Theme.TEXT));
		for (dev.tige.coaltracker.data.MiningMethod m : new dev.tige.coaltracker.data.MiningMethod[]{dev.tige.coaltracker.data.MiningMethod.COAL, dev.tige.coaltracker.data.MiningMethod.GEMSTONES}) {
			upgradeMethodRows(rows, dev.tige.coaltracker.upgrade.Upgrades.baseline(m), m == dev.tige.coaltracker.data.MiningMethod.GEMSTONES);
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Your last checks"));
		List<dev.tige.coaltracker.upgrade.Upgrades.Check> checks = dev.tige.coaltracker.upgrade.Upgrades.recent();
		if (checks.isEmpty()) {
			rows.add(new Row.Note("None yet this game. Results of /skycompanion upgrade show here.", Theme.MUTED));
		} else {
			float[] edges = {0.62f, 0.80f, 1f};
			rows.add(new Row.Table(new String[]{"Change", "Coins/hr", "Pays back"}, edges, true));
			for (dev.tige.coaltracker.upgrade.Upgrades.Check c : checks) {
				dev.tige.coaltracker.upgrade.UpgradeMath.Result r = c.result();
				rows.add(new Row.Table(new String[]{
						c.baseline().method() + ": " + dev.tige.coaltracker.upgrade.Upgrades.describe(c.spec()),
						(r.gainPerHour() >= 0 ? "§a+" : "§c-") + TextUtil.fmt(Math.abs(r.gainPerHour())) + String.format(" §7(%+.1f%%)", r.gainPercent()),
						c.cost() <= 0 ? "§7no cost" : Double.isNaN(r.paybackHours()) ? "§cnever" : dev.tige.coaltracker.upgrade.Upgrades.hours(r.paybackHours())}, edges, false));
			}
		}

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Prices"));
		long bz = Mod.PRICES.bazaar.fetchedAt();
		rows.add(new Row.KeyValue("Bazaar (instant-buy price for items)", bz > 0 ? ago(now - bz) : "§7not loaded"));
		dev.tige.coaltracker.economy.AuctionPrices ah = dev.tige.coaltracker.upgrade.Upgrades.AUCTIONS;
		rows.add(new Row.KeyValue("Auction House (lowest Buy It Now)", ah.running() ? "§ereading " + ah.progress()
				: ah.fetchedAt() > 0 ? ago(now - ah.fetchedAt()) : "§7read when you price an item"));
		rows.add(new Row.Note("The Auction House is only read when you price an item and the last read is over an hour old.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Note("Estimates. Fortune, speed and pristine use the tab list Stats widget; gemstone and ore fortune", Theme.MUTED));
		rows.add(new Row.Note("variants may not show there (use basefortune N to set yours). Block strengths: " + "Hypixel SkyBlock Wiki, CC BY-SA.", Theme.MUTED));
		return rows;
	}

	// ---- Settings, in tabs (3.78.0, Tige's pick of 2026-12-06) ------------------------------------

	/** The Settings tabs. Settings decide what the mod does; feature pages only keep controls for what they show. */
	static final List<String> SETTINGS_TABS = List.of("General", "HUD", "Notifications", "Tracking", "Prices", "Connections");
	static final int TAB_GENERAL = 0, TAB_HUD = 1, TAB_NOTICES = 2, TAB_TRACKING = 3, TAB_PRICES = 4, TAB_CONNECTIONS = 5;
	/** The tab shown; kept while the game runs. */
	public static int settingsTab = TAB_GENERAL;

	static List<Row> settings(Actions actions) {
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Tabs(SETTINGS_TABS, settingsTab, i -> settingsTab = i));
		rows.addAll(settingsTab(settingsTab, actions));
		return rows;
	}

	/** Every tab, one after the other, with "Tab · Section" titles: what the search box looks through. */
	static List<Row> settingsAll(Actions actions) {
		List<Row> out = new ArrayList<>();
		boolean was = advancedOpen;
		advancedOpen = true; // search also finds the folded advanced rows
		try {
		for (int t = 0; t < SETTINGS_TABS.size(); t++) {
			String tab = SETTINGS_TABS.get(t);
			out.add(new Row.Title(tab));
			for (Row r : settingsTab(t, actions)) out.add(r instanceof Row.Title ti ? new Row.Title("Settings · " + tab + " · " + ti.text()) : r);
		}
		} finally {
			advancedOpen = was;
		}
		return out;
	}

	static List<Row> settingsTab(int tab, Actions actions) {
		return switch (tab) {
			case TAB_HUD -> settingsHud(actions);
			case TAB_NOTICES -> settingsNotices();
			case TAB_TRACKING -> settingsTracking();
			case TAB_PRICES -> settingsPrices();
			case TAB_CONNECTIONS -> settingsConnections(actions);
			default -> settingsGeneral(actions);
		};
	}

	static List<Row> settingsGeneral(Actions actions) {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Skills you play"));
		rows.add(new Row.Note(SetupPages.skillsSummary(cfg.hiddenSkills), Theme.MUTED));
		rows.add(new Row.Buttons(List.of(new Row.Button("Run the first-run setup again", () -> SetupPages.open(actions)))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Look"));
		rows.add(new Row.Toggle("Smooth font", cfg.smoothFont, saving(() -> {
			cfg.smoothFont = !cfg.smoothFont;
			Ui.clearCache();
			actions.lookChanged();
		})));
		rows.add(new Row.Note("The bundled Inter font. Off: the Minecraft font everywhere in the mod.", Theme.MUTED));
		rows.add(new Row.Toggle("Animations", cfg.animations, saving(() -> cfg.animations = !cfg.animations)));
		rows.add(new Row.Note("Big numbers count up, pages fade in, switches and drop-downs ease, and coins per hour flashes green or red when it changes. Off: everything appears at once, as before.", Theme.MUTED));
		rows.add(new Row.Toggle("Icons", cfg.icons, saving(() -> {
			cfg.icons = !cfg.icons;
			actions.lookChanged();
		})));
		rows.add(new Row.Note("Small item icons beside every page, section title and HUD card, on a chip in your accent colour. Off: text only, as before.", Theme.MUTED));
		rows.add(new Row.Toggle("Hypixel skill colours", cfg.skillColors, saving(() -> {
			cfg.skillColors = !cfg.skillColors;
			actions.lookChanged();
		})));
		rows.add(new Row.Note("Each skill in the colour Hypixel gives it: Mining gold, Fishing aqua, Foraging dark green, Slayer red (Combat), Dungeons dark red, Diana yellow. With a skill picked in the sidebar the whole dashboard takes its colour; under All skills and on the HUD your own accent colour stays. Off: the old colours, your accent everywhere.", Theme.MUTED));
		rows.add(new Row.Toggle("New-data dots", cfg.newDataDots, saving(() -> cfg.newDataDots = !cfg.newDataDots)));
		rows.add(new Row.Note("A small dot beside Rare Drops, History, Dungeon Runs, Forge Ledger and Trophy Fish in the sidebar when something new was added since you last opened the page. Opening it clears the dot.", Theme.MUTED));
		rows.add(new Row.Toggle("Recent pages in the sidebar", cfg.sidebarRecent, saving(() -> {
			cfg.sidebarRecent = !cfg.sidebarRecent;
			actions.lookChanged();
		})));
		rows.add(new Row.Note("The last three pages you opened, at the top of the sidebar under Pinned. Right-click any page in the sidebar to pin it there; right-click it again to unpin.", Theme.MUTED));
		rows.add(new Row.Toggle("SkyCompanion menus", cfg.customMenus, saving(() -> cfg.customMenus = !cfg.customMenus)));
		rows.add(new Row.Note("The title screen, pause menu, main Options screen and loading screen in SkyCompanion's look, with the crystal background. Every button still does what the game's own does. Off: the game's own menus (from the next time one opens).", Theme.MUTED));
		Theme.Base[] bases = Theme.Base.values();
		List<String> baseNames = new ArrayList<>();
		for (Theme.Base b : bases) baseNames.add(b.label);
		rows.add(new Row.Dropdown("Theme", baseNames, Theme.base().ordinal(), saving(i -> {
			if (i < 0 || i >= bases.length || bases[i] == cfg.themeBase) return;
			cfg.themeBase = bases[i];
			cfg.applyTheme();
			actions.lookChanged();
		})));
		rows.add(new Row.Note("Dark: the standard look. Midnight: deeper and bluer. OLED black: pure black panels. Used by the dashboard and the HUD cards.", Theme.MUTED));
		int preset = Theme.presetIndex(cfg.accentColor);
		rows.add(new Row.Swatches("Accent colour", Theme.ACCENT_PRESETS, preset, saving(i -> {
			cfg.accentColor = Theme.ACCENT_PRESETS[i];
			cfg.applyTheme();
			actions.lookChanged();
		})));
		rows.add(new Row.Note((preset >= 0 ? Theme.ACCENT_NAMES[preset] : "Custom " + Theme.hex(cfg.accentColor))
				+ ". Highlights, toggles, titles, the logo and HUD values. Green and red for up and down stay the same.", Theme.MUTED));
		rows.add(new Row.Buttons(List.of(
				new Row.Button("Custom hex colour", () -> actions.editColour(cfg.accentColor, rgb -> {
					cfg.accentColor = rgb;
					cfg.applyTheme();
					cfg.save();
					actions.lookChanged();
				})),
				new Row.Button("Reset to Dark + Amber", () -> {
					cfg.themeBase = Theme.Base.DARK;
					cfg.accentColor = Theme.DEFAULT_ACCENT;
					cfg.applyTheme();
					cfg.save();
					actions.lookChanged();
				}))));
		cursorRows(cfg, rows);
		fullbrightRows(cfg, rows);
		hitboxRows(cfg, actions, rows);
		wispRows(cfg, actions, rows);
		return rows;
	}

	/** Menu cursor (CU1, 4.0.0-beta.44). */
	private static void cursorRows(Config cfg, List<Row> rows) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Menu cursor"));
		rows.add(new Row.Toggle("Keep the cursor between menus", cfg.keepCursor, saving(() -> cfg.keepCursor = !cfg.keepCursor)));
		rows.add(new Row.Note("When a menu opens within 2 seconds of the last one closing, the cursor stays where you left it instead of jumping to the middle. Off in dungeon runs. Hypixel's rules do not mention this either way.", Theme.MUTED));
	}

	/** Fullbright (FB1, 4.0.0-beta.43). */
	private static void fullbrightRows(Config cfg, List<Row> rows) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Fullbright"));
		rows.add(new Row.Toggle("Fullbright", cfg.fullbright, saving(() -> cfg.fullbright = !cfg.fullbright)));
		rows.add(new Row.Note("Draws caves, tunnels and night as bright as day, everywhere. The game's own Brightness setting is not changed. A toggle key can be set in Controls.", Theme.MUTED));
	}

	/** Hitbox outlines (3.114.0). */
	private static void hitboxRows(Config cfg, Actions actions, List<Row> rows) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Hitboxes"));
		rows.add(new Row.Toggle("Hitbox outlines", cfg.hitboxes, saving(() -> cfg.hitboxes = !cfg.hitboxes)));
		rows.add(new Row.Note("A box around each entity of the kind you pick, drawn like the route waypoints, anywhere. Never through walls: a block hides the part behind it, as with F3+B. Invisible entities and your own box are never drawn. A toggle key can be set in Controls.", Theme.MUTED));
		dev.tige.coaltracker.hitbox.HitboxRules.Show[] shows = dev.tige.coaltracker.hitbox.HitboxRules.Show.values();
		List<String> showNames = new ArrayList<>();
		for (dev.tige.coaltracker.hitbox.HitboxRules.Show sh : shows) showNames.add(sh.label);
		int shown = cfg.hitboxShow == null ? 0 : cfg.hitboxShow.ordinal();
		rows.add(new Row.Dropdown("Box", showNames, shown, saving(i -> {
			if (i >= 0 && i < shows.length) cfg.hitboxShow = shows[i];
		})));
		rows.add(new Row.Toggle("Special mobs only", cfg.hitboxSpecialOnly, saving(() -> cfg.hitboxSpecialOnly = !cfg.hitboxSpecialOnly)));
		if (cfg.hitboxSpecialOnly) {
			rows.add(new Row.Toggle("  Slayer bosses", cfg.hitboxSpecialSlayer, saving(() -> cfg.hitboxSpecialSlayer = !cfg.hitboxSpecialSlayer)));
			rows.add(new Row.Toggle("  Sea creatures", cfg.hitboxSpecialSea, saving(() -> cfg.hitboxSpecialSea = !cfg.hitboxSpecialSea)));
			rows.add(new Row.Toggle("  Diana mobs (Inquisitor, Champion...)", cfg.hitboxSpecialDiana, saving(() -> cfg.hitboxSpecialDiana = !cfg.hitboxSpecialDiana)));
		}
		rows.add(new Row.Note("On: only mobs whose nametag names one of these get a box, and the Box choice above is ignored. Still never through walls.", Theme.MUTED));
		rows.add(slider("Range", cfg.hitboxRange, dev.tige.coaltracker.hitbox.HitboxRules.MIN_RANGE, dev.tige.coaltracker.hitbox.HitboxRules.MAX_RANGE, 4,
				cfg.hitboxRange + " blocks", v -> cfg.hitboxRange = (int) Math.round(v)));
		rows.add(new Row.Note("Hypixel only sends entities within its view distance, so far ones may simply not exist on your side.", Theme.MUTED));
		rows.add(slider("Box fill", cfg.hitboxFillPercent, 0, 60, 5, cfg.hitboxFillPercent == 0 ? "outline only" : cfg.hitboxFillPercent + "%",
				v -> cfg.hitboxFillPercent = (int) Math.round(v)));
		dev.tige.coaltracker.hitbox.HitboxRules.ColorMode[] modes = dev.tige.coaltracker.hitbox.HitboxRules.ColorMode.values();
		List<String> modeNames = new ArrayList<>();
		for (dev.tige.coaltracker.hitbox.HitboxRules.ColorMode m : modes) modeNames.add(m.label);
		int mode = cfg.hitboxColorMode == null ? 0 : cfg.hitboxColorMode.ordinal();
		rows.add(new Row.Dropdown("Outline colour", modeNames, mode, saving(i -> {
			if (i >= 0 && i < modes.length) cfg.hitboxColorMode = modes[i];
		})));
		rows.add(new Row.Buttons(List.of(new Row.Button("Pick custom colour (" + Theme.hex(cfg.hitboxColor) + ")", () -> actions.editColour(cfg.hitboxColor, rgb -> {
			cfg.hitboxColor = rgb & 0xFFFFFF;
			cfg.hitboxColorMode = dev.tige.coaltracker.hitbox.HitboxRules.ColorMode.CUSTOM;
			cfg.save();
			actions.lookChanged();
		})))));
	}

	/** Will-o'-wisp range sphere (WS1, 4.0.0-beta.21). */
	private static void wispRows(Config cfg, Actions actions, List<Row> rows) {
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Will-o'-wisp range"));
		rows.add(new Row.Toggle("Will-o'-wisp range sphere", cfg.wispSphere, saving(() -> cfg.wispSphere = !cfg.wispSphere)));
		rows.add(new Row.Note("A sphere of the wisp's 30-block radius around the Will-o'-wisp you placed, on the mining islands. It turns the outside colour while you stand outside it, with one notice (Settings > Notices). Never through walls. Hidden in Glacite Mineshafts, where the wisp covers the whole shaft. Other players' wisps get no sphere.", Theme.MUTED));
		dev.tige.coaltracker.wisp.WispRules.Look[] looks = dev.tige.coaltracker.wisp.WispRules.Look.values();
		List<String> lookNames = new ArrayList<>();
		for (dev.tige.coaltracker.wisp.WispRules.Look l : looks) lookNames.add(l.label);
		int look = cfg.wispLook == null ? 0 : cfg.wispLook.ordinal();
		rows.add(new Row.Dropdown("Look", lookNames, look, saving(i -> {
			if (i >= 0 && i < looks.length) cfg.wispLook = looks[i];
		})));
		rows.add(slider("Opacity", cfg.wispOpacity, 5, 100, 5, cfg.wispOpacity + "%", v -> cfg.wispOpacity = (int) Math.round(v)));
		rows.add(new Row.Buttons(List.of(
				new Row.Button("Inside colour (" + Theme.hex(cfg.wispInsideColor) + ")", () -> actions.editColour(cfg.wispInsideColor, rgb -> {
					cfg.wispInsideColor = rgb & 0xFFFFFF;
					cfg.save();
					actions.lookChanged();
				})),
				new Row.Button("Outside colour (" + Theme.hex(cfg.wispOutsideColor) + ")", () -> actions.editColour(cfg.wispOutsideColor, rgb -> {
					cfg.wispOutsideColor = rgb & 0xFFFFFF;
					cfg.save();
					actions.lookChanged();
				})))));
	}

	static final List<String> SHOWS_ON = List.of("Private island only", "Everywhere on SkyBlock");

	static List<Row> settingsHud(Actions actions) {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("HUD"));
		rows.add(new Row.Toggle("Show the HUD", cfg.enabled, saving(() -> cfg.enabled = !cfg.enabled)));
		rows.add(new Row.Note("Session, Profile or Lifetime numbers: pick them with the switch at the top of the dashboard. The HUD shows the same.", Theme.MUTED));
		rows.add(new Row.Note("Profile: " + Mod.PROFILE.label(Mod.PROFILE.current()) + (Mod.cfg.knownProfiles.size() > 1 ? " (" + Mod.cfg.knownProfiles.size() + " seen on this PC)" : ""), Theme.MUTED));
		rows.addAll(hudElementRows(skillFilter()));
		rows.add(new Row.Buttons(List.of(
				new Row.Button("Arrange HUD", actions::openHudEditor),
				new Row.Button("Reset layout", saving(() -> {
					for (HudElement e : HudManager.ELEMENTS) HudManager.reset(e);
				})))));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Look of the HUD"));
		rows.add(new Row.Dropdown("HUD style", List.of("Cards", "Classic"), cfg.hudStyle == Config.HudStyle.CARDS ? 0 : 1, saving(i -> {
			Config.HudStyle style = i == 0 ? Config.HudStyle.CARDS : Config.HudStyle.CLASSIC;
			if (style == cfg.hudStyle) return;
			cfg.hudStyle = style;
			actions.lookChanged();
		})));
		rows.add(new Row.Note("Cards: rounded cards with a graph. Classic: the text HUD of 2.x.", Theme.MUTED));
		rows.add(new Row.Toggle("Card sparklines", cfg.cardSparklines, saving(() -> cfg.cardSparklines = !cfg.cardSparklines)));
		rows.add(new Row.Note("A small per-hour line on HUD cards: coins on the Tracker card, sea creatures on Fishing, logs on Foraging, bosses on Slayer, burrows on Diana. Off: no lines.", Theme.MUTED));
		rows.add(new Row.Toggle("Low-FPS mode", cfg.lowFpsMode, saving(() -> cfg.lowFpsMode = !cfg.lowFpsMode)));
		rows.add(new Row.Note("When FPS stays under 30 for 10 seconds, SkyCompanion draws less: the Will-o'-wisp sphere with fewer pieces, hitbox outlines half as far (special mobs keep their range), HUD numbers once a second, and no coins/hr flash or toast slide. Back to normal once FPS stays at 40 or more for 10 seconds. Not while the game itself caps FPS (minimised, AFK, a low frame limit). Off: never.", Theme.MUTED));
		rows.add(slider("HUD background opacity", cfg.hudOpacity, 0, 100, 5, cfg.hudOpacity + "%", v -> cfg.hudOpacity = (int) Math.round(v)));
		rows.add(new Row.Note("How see-through every HUD card's background is. Text always stays solid. Default 85%.", Theme.MUTED));
		rows.add(new Row.Toggle("HUD layout per activity", cfg.hudPerActivity, saving(() -> {
			cfg.hudPerActivity = !cfg.hudPerActivity;
			dev.tige.coaltracker.hud.HudManager.rebuild(net.minecraft.client.Minecraft.getInstance());
		})));
		rows.add(new Row.Note("Mining, fishing, foraging, slayer, dungeons and Diana each keep their own HUD layout; Anywhere is used otherwise. Pick the layout to edit at the top of /skycompanion edit. Off: one layout everywhere.", Theme.MUTED));
		rows.add(new Row.Toggle("Show my loadout on the tracker card", cfg.loadoutChip, saving(() -> cfg.loadoutChip = !cfg.loadoutChip)));
		rows.add(new Row.Note("The loadout you wear (Hypixel's /loadout name, or the saved Wrong Gear set it matches) after the area in the tracker card's subtitle.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Where cards show"));
		rows.add(new Row.Dropdown("Mayor card shows on", SHOWS_ON, cfg.mayorEverywhere ? 1 : 0, saving(i -> cfg.mayorEverywhere = i == 1)));
		rows.add(new Row.Dropdown("Dailies card shows on", SHOWS_ON, cfg.dailiesEverywhere ? 1 : 0, saving(i -> cfg.dailiesEverywhere = i == 1)));
		rows.add(new Row.Dropdown("Ability cooldown shows on", List.of("Mining areas only", "Everywhere on SkyBlock"), cfg.cooldownEverywhere ? 1 : 0, saving(i -> cfg.cooldownEverywhere = i == 1)));
		rows.add(new Row.Note("The Spotify card's islands are set under Connections.", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Pickaxe ability cooldown"));
		rows.add(new Row.Toggle("Shade the drill's hotbar slot while on cooldown", cfg.cooldownHotbar, saving(() -> cfg.cooldownHotbar = !cfg.cooldownHotbar)));
		rows.add(new Row.Note("The \"Ability Cooldown\" HUD element is moved or hidden in the HUD editor. The drill's slot is found the first time you use or right-click it.", Theme.MUTED));
		return rows;
	}

	/**
	 * One switch per HUD element, grouped by skill: General first, then each skill the player did not hide in the
	 * first-run setup (UX1, 3.111.0). {@code only} keeps one skill (the sidebar's pick); null = every shown skill.
	 */
	static List<Row> hudElementRows(Group only) {
		List<Row> rows = new ArrayList<>();
		for (Group g : Group.values()) {
			if (g != Group.GENERAL && only != null && only != g) continue;
			if (hiddenSkill(g)) continue;
			boolean first = true;
			for (HudElement e : HudManager.ELEMENTS) {
				if (hudSkill(e.id) != g) continue;
				if (first) rows.add(new Row.Title(g.title + " HUD elements")); // a title, not a note: a note would become the card above's description (SH1)
				first = false;
				HudPlacement p = HudManager.placement(e);
				rows.add(new Row.Toggle("Element: " + e.title, p.visible, saving(() -> p.visible = !p.visible)));
			}
		}
		return rows;
	}

	public static List<Row> settingsNotices() {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Toast notifications"));
		rows.add(new Row.Toggle("Show notices as toasts", cfg.toasts, saving(() -> cfg.toasts = !cfg.toasts)));
		rows.add(new Row.Note("Ability ready, fuel, goals, cookie, wrong gear, price alerts, events and more slide in as cards instead of chat lines. Off: chat only, as before. Move or hide the \"Toasts\" card in /skycompanion edit.", Theme.MUTED));
		if (cfg.toasts) {
			rows.add(slider("Seconds on screen", cfg.toastSeconds, 2, 15, 1, cfg.toastSeconds + " s", v -> cfg.toastSeconds = (int) Math.round(v)));
			rows.add(slider("Most toasts at once", cfg.toastMax, 1, 5, 1, String.valueOf(cfg.toastMax), v -> cfg.toastMax = (int) Math.round(v)));
			rows.add(new Row.Buttons(List.of(new Row.Button("Show a test toast", () -> dev.tige.coaltracker.toasts.Toasts.test(net.minecraft.client.Minecraft.getInstance())))));
		}
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Which notices"));
		List<String> ways = cfg.toasts ? List.of("Off", "Toast", "Toast + chat") : List.of("Off", "Chat");
		for (dev.tige.coaltracker.toasts.ToastKind k : dev.tige.coaltracker.toasts.ToastKind.values()) {
			if (!dev.tige.coaltracker.setup.FirstRun.noticeShown(cfg.hiddenSkills, k)) continue; // a skill hidden in the setup (UX1)
			int sel = !dev.tige.coaltracker.toasts.Toasts.on(k) ? 0 : cfg.toasts && dev.tige.coaltracker.toasts.Toasts.alsoChat(k) ? 2 : 1;
			rows.add(new Row.Dropdown(k.label, ways, sel, saving(i -> {
				dev.tige.coaltracker.toasts.Toasts.setOn(k, i > 0);
				if (i == 2) cfg.toastAlsoChat.put(k.name(), true);
				else if (i == 1) cfg.toastAlsoChat.remove(k.name());
			})));
		}
		rows.add(new Row.Note("Recaps, command replies and help always stay in chat.", Theme.MUTED));
		rows.add(new Row.Toggle("Forge: chat line with the profit when you collect", cfg.forgeChat, saving(() -> cfg.forgeChat = !cfg.forgeChat)));
		rows.add(new Row.Toggle("Play a sound with a notification", cfg.notifySound, saving(() -> cfg.notifySound = !cfg.notifySound)));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Booster Cookie and buffs"));
		rows.add(new Row.Toggle("Big on-screen warning when no Booster Cookie is active or under 1 hour is left", cfg.cookiePopup, saving(() -> cfg.cookiePopup = !cfg.cookiePopup)));
		rows.add(new Row.Toggle("Hourly chat reminder while the Booster Cookie is running low", cfg.cookieChat, saving(() -> cfg.cookieChat = !cfg.cookieChat)));
		rows.add(slider("Start the cookie reminders with this much left", cfg.cookieChatLeadHours, 1, 72, 1, cfg.cookieChatLeadHours + " h", v -> cfg.cookieChatLeadHours = (int) Math.round(v)));
		rows.add(new Row.Toggle("Chat notice before the God Potion runs out", cfg.godPotionChat, saving(() -> cfg.godPotionChat = !cfg.godPotionChat)));
		rows.add(slider("God Potion notice with this much left", cfg.godPotionLeadMinutes, 5, 240, 5, cfg.godPotionLeadMinutes + " min", v -> cfg.godPotionLeadMinutes = (int) Math.round(v)));
		rows.add(new Row.Toggle("Chat warning while mining without a Filet O' Fortune (every 10 min)", cfg.filetChat, saving(() -> cfg.filetChat = !cfg.filetChat)));
		rows.add(new Row.Toggle("On-screen countdown for the Filet O' Fortune's last 5 seconds", cfg.filetCountdown, saving(() -> cfg.filetCountdown = !cfg.filetCountdown)));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Rare drops"));
		rows.add(new Row.Dropdown("Toast for drops worth", List.of("Every drop", "100k or more", "1M or more", "10M or more", "Never"),
				indexOf(DROP_TOAST, cfg.rareDropToastMin, 2), saving(i -> cfg.rareDropToastMin = DROP_TOAST[i])));
		rows.add(new Row.Toggle("Screenshot on big drops (saved on this PC only)", cfg.rareDropScreenshot,
				saving(() -> cfg.rareDropScreenshot = !cfg.rareDropScreenshot)));
		if (cfg.rareDropScreenshot)
			rows.add(new Row.Dropdown("Screenshot for drops worth", List.of("1M or more", "10M or more", "50M or more", "100M or more"),
					indexOf(DROP_SHOT, cfg.rareDropScreenshotMin, 1), saving(i -> cfg.rareDropScreenshotMin = DROP_SHOT[i])));
		rows.add(new Row.Note("Which sea creatures count is picked on the Fishing Luck page; event reminders on the Calendar page; price alerts on Buffs & Alerts.", Theme.MUTED));
		return rows;
	}

	/** One "end the session after" drop-down for a skill (3.78.0: all in one place). */
	static Row endAfter(String label, int current, int[] vals, java.util.function.IntConsumer set) {
		List<String> names = new ArrayList<>();
		int sel = 0;
		for (int i = 0; i < vals.length; i++) {
			names.add(vals[i] + (vals[i] == 1 ? " minute" : " minutes"));
			if (vals[i] == current) sel = i;
		}
		return new Row.Dropdown(label, names, sel, saving(i -> set.accept(vals[i])));
	}

	static List<Row> settingsTracking() {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Session"));
		if (Mod.sessions != null) {
			rows.add(new Row.Buttons(List.of(
					new Row.Button(Mod.TRACKER.paused ? "Resume" : "Pause", () -> Mod.TRACKER.paused = !Mod.TRACKER.paused),
					new Row.Button("Stop and save", () -> Mod.sessions.stop(System.currentTimeMillis())),
					new Row.Button("Start new", () -> Mod.sessions.start(System.currentTimeMillis())))));
		}
		rows.add(new Row.Toggle("New session on every warp or lobby swap", cfg.resetSessionOnWarp, saving(() -> cfg.resetSessionOnWarp = !cfg.resetSessionOnWarp)));
		rows.add(new Row.Toggle("Mining after a stop starts a new session", cfg.autoStartAfterStop, saving(() -> cfg.autoStartAfterStop = !cfg.autoStartAfterStop)));
		rows.add(slider("End the session after idle for", cfg.sessionIdleEndMinutes, 0, 120, 5,
				cfg.sessionIdleEndMinutes == 0 ? "never" : cfg.sessionIdleEndMinutes + " min", v -> cfg.sessionIdleEndMinutes = (int) Math.round(v)));
		// Idea DS3 (4.0.0-beta.4).
		rows.add(new Row.Toggle("Leave odd sessions out of averages", cfg.oddSessions, saving(() -> cfg.oddSessions = !cfg.oddSessions)));
		int odd = dev.tige.coaltracker.analytics.OddSessions.leftCount();
		rows.add(new Row.Note("A session is odd when its numbers can't be right (active time longer than the session, negative numbers, over 24 hours)"
				+ " or its coins/hr is over 5x your usual for that kind of session. Odd sessions stay saved and count in totals; History marks them with §e!§7"
				+ " and has a button to count one anyway." + (odd > 0 ? " Left out now: " + odd + "." : ""), Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("When a session ends"));
		rows.add(new Row.Note("Mining uses the idle setting above. Every other skill ends its session this long after you stop, or when you disconnect or quit.", Theme.MUTED));
		if (!hiddenSkill(Group.FISHING)) rows.add(endAfter("Fishing: after no casts for", cfg.fishingEndMinutes, new int[]{1, 2, 3, 5, 10}, v -> cfg.fishingEndMinutes = v));
		if (!hiddenSkill(Group.FORAGING)) rows.add(endAfter("Foraging: after no logs for", cfg.foragingEndMinutes, new int[]{1, 2, 3, 5, 10}, v -> cfg.foragingEndMinutes = v));
		if (!hiddenSkill(Group.SLAYER)) rows.add(endAfter("Slayer: after the last boss by", cfg.slayerEndMinutes, new int[]{2, 3, 5, 10, 15}, v -> cfg.slayerEndMinutes = v));
		if (!hiddenSkill(Group.DUNGEONS)) rows.add(endAfter("Dungeons: after the last run by", cfg.dungeonEndMinutes, new int[]{2, 3, 5, 10, 15}, v -> cfg.dungeonEndMinutes = v));
		if (!hiddenSkill(Group.DIANA)) rows.add(endAfter("Diana: after the last burrow by", cfg.dianaEndMinutes, new int[]{2, 3, 5, 10, 15}, v -> cfg.dianaEndMinutes = v));
		rows.add(new Row.Gap());
		for (Row r : miningSettings()) rows.add(r instanceof Row.Title t ? new Row.Title("Mining · " + t.text()) : r);
		return rows;
	}

	static List<Row> settingsPrices() {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Prices"));
		rows.add(new Row.Dropdown("Selling method", labels(PriceMode.values(), Mod::priceLabel), cfg.priceMode.ordinal(), saving(i ->
				cfg.priceMode = PriceMode.values()[i])));
		rows.add(slider("Bazaar tax", cfg.bazaarTaxPercent, 0, 5, 0.125, trim(cfg.bazaarTaxPercent) + "%", v -> cfg.bazaarTaxPercent = v));
		rows.add(new Row.Toggle("Leave Rough and Flawed gemstones out of the best pick", cfg.skipFlawedGems, saving(() -> cfg.skipFlawedGems = !cfg.skipFlawedGems)));
		java.util.Set<String> own = new java.util.TreeSet<>(cfg.sellExactByMaterial.keySet());
		own.addAll(cfg.priceModeByMaterial.keySet());
		if (!own.isEmpty()) {
			rows.add(new Row.Note("Own way to sell set for: " + String.join(", ", own) + ". Change it per item on the Profit Tracker (Mining), \"sells as\".", Theme.MUTED));
		}
		rows.add(new Row.Note("Bazaar prices refresh every 20 seconds.", Theme.MUTED));

		return rows;
	}

	static List<Row> settingsConnections(Actions actions) {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		rows.add(new Row.Title("Discord summary"));
		boolean hook = dev.tige.coaltracker.discord.DiscordText.validWebhook(cfg.discordWebhook);
		rows.add(new Row.Toggle("Post session recaps to Discord", cfg.discordEnabled, saving(() -> {
			cfg.discordEnabled = !cfg.discordEnabled && dev.tige.coaltracker.discord.DiscordText.validWebhook(cfg.discordWebhook);
			if (cfg.discordEnabled) dev.tige.coaltracker.discord.Discord.changed();
		})));
		rows.add(new Row.Note(hook ? "Webhook " + dev.tige.coaltracker.discord.DiscordText.masked(cfg.discordWebhook) + ". " + dev.tige.coaltracker.discord.Discord.lastResult()
				: "No webhook yet. In Discord: channel settings, Integrations, Webhooks, New Webhook, Copy Webhook URL, then press Paste link.", hook ? Theme.MUTED : Theme.WARN));
		rows.add(new Row.Buttons(List.of(
				new Row.Button("Paste link", saving(() -> {
					String u = clipboardIn == null ? "" : clipboardIn.get();
					if (dev.tige.coaltracker.discord.DiscordText.validWebhook(u)) {
						cfg.discordWebhook = u.trim();
						cfg.discordEnabled = true;
						dev.tige.coaltracker.discord.Discord.changed();
					}
				})),
				new Row.Button("Send test", () -> dev.tige.coaltracker.discord.Discord.test(t -> {
					var p = net.minecraft.client.Minecraft.getInstance().player;
					if (p != null) p.sendSystemMessage(net.minecraft.network.chat.Component.literal("§6[SkyCompanion] §f" + t));
				})),
				new Row.Button("Remove link", saving(() -> { cfg.discordWebhook = ""; cfg.discordEnabled = false; })))));
		rows.add(slider("Skip sessions shorter than", cfg.discordMinMinutes, 0, 60, 1, cfg.discordMinMinutes + " min", v -> cfg.discordMinMinutes = (int) Math.round(v)));
		rows.add(new Row.Toggle("Weekly summary after Monday's reset", cfg.discordWeekly, saving(() -> cfg.discordWeekly = !cfg.discordWeekly)));
		rows.add(new Row.Toggle("Charts in posts", cfg.discordCharts, saving(() -> cfg.discordCharts = !cfg.discordCharts)));
		rows.add(new Row.Toggle("Show IGN", cfg.discordShowIgn, saving(() -> cfg.discordShowIgn = !cfg.discordShowIgn)));
		rows.add(new Row.Toggle("Show profile", cfg.discordShowProfile, saving(() -> cfg.discordShowProfile = !cfg.discordShowProfile)));
		rows.add(new Row.Toggle("Show PC name (" + java.util.Objects.requireNonNullElse(dev.tige.coaltracker.discord.Discord.pcName(), "unknown") + ")", cfg.discordShowPc, saving(() -> cfg.discordShowPc = !cfg.discordShowPc)));
		rows.add(new Row.Note("Only goes to your webhook on discord.com, never to Hypixel. Posts never ping anyone. Each PC posts its own sessions and its own weekly summary.", Theme.MUTED));

		rows.add(new Row.Gap());
		rows.add(new Row.Title("Mayor and election"));
		rows.add(new Row.Toggle("Read Hypixel's public election data (hourly, no API key, nothing about you)", cfg.mayorOnline, saving(() -> cfg.mayorOnline = !cfg.mayorOnline)));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Spotify"));
		for (Row r : spotify(actions)) rows.add(r instanceof Row.Title t ? new Row.Title("Spotify · " + t.text()) : r);
		return rows;
	}

	static List<Row> spotify(Actions actions) {
		Config cfg = Mod.cfg;
		List<Row> rows = new ArrayList<>();
		var np = dev.tige.coaltracker.spotify.Spotify.current();
		boolean connected = dev.tige.coaltracker.spotify.Spotify.connected();
		String account = dev.tige.coaltracker.spotify.Spotify.accountName();
		rows.add(new Row.Cards(List.of(
				new Row.Card("Spotify", connected ? (account.isEmpty() ? "Connected" : account) : "Not connected", connected ? Theme.GOOD : Theme.MUTED),
				new Row.Card("Playing", np == null ? "–" : np.title(), Theme.TEXT))));
		rows.add(new Row.KeyValue("Status", dev.tige.coaltracker.spotify.Spotify.status()));
		String id = dev.tige.coaltracker.spotify.Spotify.clientId();
		rows.add(new Row.KeyValue("Client ID", id.isEmpty() ? "not set" : id.substring(0, 6) + "…" + id.substring(id.length() - 4)));
		List<Row.Button> buttons = new ArrayList<>();
		buttons.add(new Row.Button("Paste Client ID", () -> {
			String clip = clipboardIn.get();
			if (clip == null || !dev.tige.coaltracker.spotify.Spotify.setClientId(clip)) spotifyPasteFailed = true;
			else spotifyPasteFailed = false;
		}));
		if (!id.isEmpty() && !dev.tige.coaltracker.spotify.Spotify.loggingIn()) buttons.add(new Row.Button(connected ? "Log in again" : "Log in", InventoryPages::spotifyLogin));
		if (connected) buttons.add(new Row.Button("Log out", dev.tige.coaltracker.spotify.Spotify::logout));
		rows.add(new Row.Buttons(buttons));
		if (spotifyPasteFailed) rows.add(new Row.Note("The clipboard does not hold a Client ID (32 letters and digits). Copy it from your Spotify app's Settings.", Theme.BAD));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Setting up (once)"));
		rows.add(new Row.Note("1. Open developer.spotify.com/dashboard, log in and click Create app.", Theme.MUTED));
		rows.add(new Row.Note("2. Redirect URI: " + dev.tige.coaltracker.spotify.Pkce.REDIRECT_URI + " (click Add). Tick Web API. Save.", Theme.MUTED));
		rows.add(new Row.Note("3. In the app's Settings copy the Client ID (never the secret), click Paste Client ID here, then Log in.", Theme.MUTED));
		rows.add(new Row.Note("Only reads what is playing. Your login stays in config/coaltracker/spotify.json on this PC. Nothing is sent to Hypixel. Play, pause and skip stay with Spotify's own keys.", Theme.MUTED));
		rows.add(new Row.Gap());
		rows.add(new Row.Title("Where the card shows"));
		rows.add(new Row.Toggle("Show the Now playing card", HudManager.placement(HudManager.SPOTIFY).visible, saving(() -> {
			var p = HudManager.placement(HudManager.SPOTIFY);
			p.visible = !p.visible;
		})));
		rows.add(new Row.Dropdown("Show on", List.of("Every island", "Only islands I pick"), cfg.spotifyOnlyPickedIslands ? 1 : 0,
				saving(i -> cfg.spotifyOnlyPickedIslands = i == 1)));
		if (cfg.spotifyOnlyPickedIslands) {
			List<String> names = new ArrayList<>(dev.tige.coaltracker.spotify.SpotifyIslands.KNOWN);
			for (String own : cfg.spotifyIslands) if (names.stream().noneMatch(n -> Islands.same(n, own))) names.add(names.size() - 1, own);
			for (String name : names) {
				boolean on = cfg.spotifyIslands.stream().anyMatch(n -> Islands.same(n, name));
				rows.add(new Row.Toggle(name, on, saving(() -> {
					if (on) cfg.spotifyIslands.removeIf(n -> Islands.same(n, name));
					else cfg.spotifyIslands.add(name);
				})));
			}
			String here = Mod.LOCATION.onSkyblock() ? Mod.LOCATION.area() : null;
			if (here != null && names.stream().noneMatch(n -> Islands.same(n, here))) {
				rows.add(new Row.Buttons(List.of(new Row.Button("Add the island you are on (" + here + ")", saving(() -> cfg.spotifyIslands.add(here))))));
			}
		}
		rows.add(new Row.Note("Move or resize the card in the HUD editor. It follows the HUD background opacity in Settings, and hides when nothing is playing.", Theme.MUTED));
		return rows;
	}


	static boolean spotifyPasteFailed = false;
}
