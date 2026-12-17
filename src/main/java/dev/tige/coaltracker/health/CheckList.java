package dev.tige.coaltracker.health;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The check list (4.0.0-beta.30, idea QA2): answers the player gives on the Check list page, saved in
 * {@code config/coaltracker/checks.json} at once (on the IO thread) and added to the Feature Health report.
 * Purely local; nothing is sent anywhere.
 */
public final class CheckList {
	private CheckList() {}

	public static final CheckBook BOOK = new CheckBook();
	private static Path file;
	private static String version = "?";

	public static void init(Path dataDir, String modVersion) {
		file = dataDir.resolve("checks.json");
		version = modVersion == null ? "?" : modVersion;
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) BOOK.load(Files.readString(file), Checks::known);
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable checks.json", e);
			}
		});
	}

	public static void answer(Checks.Check c, CheckBook.Answer a) {
		BOOK.answer(c.id(), a, c.since(), version, System.currentTimeMillis());
		save();
	}

	public static void reason(Checks.Check c, String reason) {
		BOOK.reason(c.id(), reason);
		save();
	}

	public static void undo(Checks.Check c) {
		BOOK.undo(c.id());
		save();
	}

	/** Every check in page order, with what the readers on this PC have seen. */
	public static List<Checks.Line> lines() {
		return lines(null, 0);
	}

	/** Same, keeping the check just answered where it was ({@code keepRank}: its rank before the answer). */
	public static List<Checks.Line> lines(String keepPlace, int keepRank) {
		return Checks.lines(Checks.ALL, BOOK, id -> Health.BOOK.get(id).seen(), keepPlace, keepRank);
	}

	static void save() {
		if (file == null || !BOOK.takeDirty()) return;
		String json = BOOK.toJson();
		IoThread.run(() -> {
			try {
				Files.createDirectories(file.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save checks.json", e);
			}
		});
	}

	/** Plain-text part of the Feature Health report: every check by where it stands. */
	public static String report(List<Checks.Line> lines) {
		int[] c = Checks.counts(lines);
		StringBuilder sb = new StringBuilder();
		sb.append("== CHECK LIST ==\n");
		sb.append(c[0]).append(" to check, ").append(c[1]).append(" works, ").append(c[2]).append(" broken, ").append(c[3]).append(" skipped\n");
		for (CheckBook.Status s : new CheckBook.Status[]{CheckBook.Status.BROKEN, CheckBook.Status.WORKS, CheckBook.Status.CHANGED,
				CheckBook.Status.OPEN, CheckBook.Status.SKIPPED}) {
			boolean head = false;
			for (Checks.Line l : lines) {
				if (l.status() != s) continue;
				if (!head) {
					sb.append("-- ").append(switch (s) {
						case BROKEN -> "Broken";
						case WORKS -> "Works";
						case CHANGED -> "Changed since answered";
						case OPEN -> "To check";
						case SKIPPED -> "Skipped";
					}).append('\n');
					head = true;
				}
				Checks.Check k = l.check();
				sb.append(k.id()).append(" | ").append(k.name());
				CheckBook.Entry a = l.answer();
				if (a != null) {
					sb.append(" | ").append(a.answer.key);
					if (!a.reason.isEmpty()) sb.append(": ").append(a.reason);
					sb.append(" on ").append(a.version).append(", ").append(Health.when(a.at));
					if (s == CheckBook.Status.CHANGED) sb.append(" | changed in ").append(k.since());
				} else if (!k.readers().isEmpty()) {
					sb.append(" | readers seen ").append(l.seenReaders()).append(" of ").append(k.readers().size());
				}
				sb.append('\n');
			}
		}
		return sb.append('\n').toString();
	}
}
