package dev.tige.coaltracker.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.SafeFiles;
import dev.tige.coaltracker.data.Activity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * New-data dots (idea NV3, mod 4.0.0-beta.10, decisions ND1 to ND5): a small dot on a sidebar page when a
 * new entry was added to it since the player last had it open. Only the log pages in {@link #PAGES} get one
 * (live pages change every second, menu pages change right after the player saw the menu). History and
 * Rare Drops follow the sidebar skill, so their dots are kept per skill. Dots survive a restart in
 * {@code new-data.json}; opening the page clears its dot.
 */
public final class NewDots {
	private NewDots() {}

	/** Pages that can show a dot (ND1). */
	public static final Set<Pages.Page> PAGES = EnumSet.of(Pages.Page.RARE_DROPS, Pages.Page.HISTORY,
			Pages.Page.DUNGEON_RUNS, Pages.Page.FORGE_LEDGER, Pages.Page.TROPHY_FISH);
	/** Pages whose dot is kept per skill, because the page shows only the skill picked in the sidebar (ND2). */
	public static final Set<Pages.Page> PER_SKILL = EnumSet.of(Pages.Page.RARE_DROPS, Pages.Page.HISTORY);

	public static final Book BOOK = new Book();
	private static Path file;

	/**
	 * The marks: one bit mask per page. Bit 0 is "no skill" (drops outside a skill, and the pages that do not
	 * follow the sidebar skill); bit {@code 1 + ordinal} is that skill. Pure, so it is unit tested.
	 */
	public static final class Book {
		private final int[] marks = new int[Pages.Page.values().length];

		static int bit(Activity a) {
			return a == null ? 1 : 1 << (a.ordinal() + 1);
		}

		/** Adds a dot; true when the marks changed. A per-skill page keeps the skill, other pages ignore it. */
		public synchronized boolean mark(Pages.Page p, Activity a) {
			if (!PAGES.contains(p)) return false;
			int before = marks[p.ordinal()];
			marks[p.ordinal()] = before | bit(PER_SKILL.contains(p) ? a : null);
			return marks[p.ordinal()] != before;
		}

		/** True when the page's sidebar row shows a dot with {@code skill} picked in the sidebar (null = All). */
		public synchronized boolean shows(Pages.Page p, Activity skill) {
			int m = marks[p.ordinal()];
			if (m == 0) return false;
			if (skill == null || !PER_SKILL.contains(p)) return true;
			return (m & bit(skill)) != 0;
		}

		/**
		 * The page is open: clears what it shows. Under All every skill's dot goes; with a skill picked only that
		 * skill's dot goes, since the page showed nothing else. True when the marks changed.
		 */
		public synchronized boolean seen(Pages.Page p, Activity skill) {
			int before = marks[p.ordinal()];
			if (before == 0) return false;
			marks[p.ordinal()] = skill == null || !PER_SKILL.contains(p) ? 0 : before & ~bit(skill);
			return marks[p.ordinal()] != before;
		}

		/** {"RARE_DROPS":["mining","*"]}: skill keys, "*" for no skill. Page and skill names are kept stable. */
		public synchronized String toJson() {
			JsonObject o = new JsonObject();
			for (Pages.Page p : Pages.Page.values()) {
				int m = marks[p.ordinal()];
				if (m == 0) continue;
				JsonArray a = new JsonArray();
				if ((m & 1) != 0) a.add("*");
				for (Activity s : Activity.values()) if ((m & bit(s)) != 0) a.add(s.key);
				o.add(p.name(), a);
			}
			return o.toString();
		}

		/** Adds the saved marks to the ones already set; unknown pages and skills are skipped. */
		public synchronized void load(String json) {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			for (Map.Entry<String, JsonElement> e : o.entrySet()) {
				Pages.Page p;
				try {
					p = Pages.Page.valueOf(e.getKey());
				} catch (IllegalArgumentException ex) {
					continue;
				}
				if (!PAGES.contains(p) || !e.getValue().isJsonArray()) continue;
				for (JsonElement k : e.getValue().getAsJsonArray()) {
					String key = k.getAsString();
					if (key.equals("*")) marks[p.ordinal()] |= 1;
					else {
						Activity s = Activity.find(key);
						if (s != null && PER_SKILL.contains(p)) marks[p.ordinal()] |= bit(s);
					}
				}
			}
		}
	}

	public static void init(Path dataDir) {
		file = dataDir.resolve("new-data.json");
		// The IO thread runs tasks in order, so every save comes after this load.
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) BOOK.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable new-data.json", e);
			}
		});
	}

	/** Something new was added to page {@code p}, for skill {@code a} (null when it belongs to none). Any thread. */
	public static void mark(Pages.Page p, Activity a) {
		if (BOOK.mark(p, a)) save();
	}

	/** Like {@link #mark}, with the skill as its saved key ("mining", "other", null). */
	public static void mark(Pages.Page p, String activityKey) {
		mark(p, Activity.find(activityKey));
	}

	/** The switch in Settings > General > Look (ND4). */
	public static boolean on() {
		return Mod.cfg == null || Mod.cfg.newDataDots;
	}

	/** The page is open (called while the sidebar draws it): clears its dot. No allocation unless a dot goes. */
	public static void seen(Pages.Page p, Activity skill) {
		if (BOOK.seen(p, skill)) save();
	}

	private static void save() {
		if (file == null) return;
		Path f = file;
		IoThread.run(() -> {
			try {
				SafeFiles.write(f, BOOK.toJson());
			} catch (Exception e) {
				Mod.LOG.warn("Could not save new-data.json", e);
			}
		});
	}
}
