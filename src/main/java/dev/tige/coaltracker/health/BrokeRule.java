package dev.tige.coaltracker.health;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "A reader broke" alert (3.106.0, idea G33). Pure rules, no Minecraft classes, so they can be unit tested.
 * <p>Two signs that a Hypixel patch broke a reader:
 * <ul>
 * <li><b>Went quiet</b>: a reader that fires by itself whenever its activity runs (watched list below)
 * matched on at least {@link #REGULAR_HITS} of the {@link #REGULAR_WINDOW} active days before, then on
 * none of the last {@link #QUIET_DAYS} finished active days.</li>
 * <li><b>Can't read</b>: on {@link #ODD_DAYS} different days since its last match the reader saw text of its
 * kind it could not read (a menu opened with nothing recognised, say). Any reader except web downloads.</li>
 * </ul>
 * Only finished days count (today is still going), so the alert comes on the next day you play.
 * Menus, held items, web downloads and readers tied to a place, buff or tool you can simply stop using
 * are never watched for going quiet: the player decides whether those fire, so silence means nothing.
 */
public final class BrokeRule {
	private BrokeRule() {}

	public static final int REGULAR_WINDOW = 5;
	public static final int REGULAR_HITS = 3;
	public static final int QUIET_DAYS = 2;
	public static final int ODD_DAYS = 2;
	/** Seconds an activity must run in a day for the day to count. */
	public static final int ACTIVE_SECONDS = 10 * 60;

	/** What has to be going on for a watched reader to fire. Keys are saved in feature-health.json. */
	public enum Watch {
		SKYBLOCK("skyblock", "SkyBlock"), MINING("mining", "mining"), FISHING("fishing", "fishing"),
		FORAGING("foraging", "foraging"), SLAYER("slayer", "slayer"), DUNGEONS("dungeons", "dungeon"),
		DIANA("diana", "Diana");

		public final String key, label;

		Watch(String key, String label) {
			this.key = key;
			this.label = label;
		}

		/** The watch for a tracked activity, or null. */
		public static Watch of(dev.tige.coaltracker.data.Activity a) {
			if (a == null) return null;
			return switch (a) {
				case MINING -> MINING;
				case FISHING -> FISHING;
				case FORAGING -> FORAGING;
				case SLAYER -> SLAYER;
				case DUNGEONS -> DUNGEONS;
				case DIANA -> DIANA;
			};
		}
	}

	/** Readers watched for going quiet, and what must be running for them to fire. */
	static final Map<String, Watch> WATCHED = Map.ofEntries(
			// Any SkyBlock day: these show on every island.
			Map.entry("sidebar.area", Watch.SKYBLOCK),
			Map.entry("chat.profile", Watch.SKYBLOCK),
			Map.entry("sidebar.purse", Watch.SKYBLOCK),
			Map.entry("footer.cookie", Watch.SKYBLOCK),
			Map.entry("tab.stats", Watch.SKYBLOCK),
			Map.entry("tab.mayor", Watch.SKYBLOCK),
			Map.entry("tab.forge", Watch.SKYBLOCK),
			Map.entry("tab.pet", Watch.SKYBLOCK),
			Map.entry("tab.sblevel", Watch.SKYBLOCK),
			// Mining days.
			Map.entry("world.blocks", Watch.MINING),
			Map.entry("chat.sacks", Watch.MINING),
			Map.entry("chat.ability.used", Watch.MINING),
			Map.entry("chat.ability.ready", Watch.MINING),
			Map.entry("tab.ability", Watch.MINING),
			Map.entry("tab.powder", Watch.MINING),
			// Other activities: lines that come every few minutes while it runs.
			Map.entry("chat.fish.creature", Watch.FISHING),
			Map.entry("chat.forage.gift", Watch.FORAGING),
			Map.entry("chat.slayer.start", Watch.SLAYER),
			Map.entry("chat.slayer.slain", Watch.SLAYER),
			Map.entry("chat.slayer.complete", Watch.SLAYER),
			Map.entry("chat.slayer.level", Watch.SLAYER),
			Map.entry("sidebar.slayer", Watch.SLAYER),
			Map.entry("sidebar.dungeon.floor", Watch.DUNGEONS),
			Map.entry("sidebar.dungeon.time", Watch.DUNGEONS),
			Map.entry("chat.dungeon.start", Watch.DUNGEONS),
			Map.entry("chat.dungeon.score", Watch.DUNGEONS),
			Map.entry("chat.diana.burrow", Watch.DIANA),
			Map.entry("chat.diana.mob", Watch.DIANA));

	/** The activity a reader is watched under for going quiet, or null when it is not watched. */
	public static Watch watch(String id) {
		return WATCHED.get(id);
	}

	public enum Why { QUIET, UNREADABLE }

	/** A reader that looks broken. {@code since} is the number of active (or unreadable) days since its last match. */
	public record Broken(String id, Why why, long lastMatch, int since) {}

	/**
	 * Went quiet: {@code hitDays} and {@code activeDays} are "yyyy-MM-dd" lists; only days before {@code today} count.
	 * Returns the number of quiet active days, or 0 when the reader is fine or not regular enough to judge.
	 */
	public static int quietDays(List<String> hitDays, List<String> activeDays, String today) {
		List<String> done = new ArrayList<>();
		for (String d : activeDays) if (d.compareTo(today) < 0) done.add(d);
		done.sort(null);
		// A match after the last finished active day (today, say) means it works again.
		for (String h : hitDays) if (!done.isEmpty() && h.compareTo(done.get(done.size() - 1)) > 0) return 0;
		int quiet = 0;
		int i = done.size() - 1;
		for (; i >= 0 && !hitDays.contains(done.get(i)); i--) quiet++;
		if (quiet < QUIET_DAYS || i < 0) return 0;
		// It matched on day i; was it regular in the window ending there?
		int hits = 0, seen = 0;
		for (int j = i; j >= 0 && seen < REGULAR_WINDOW; j--, seen++) if (hitDays.contains(done.get(j))) hits++;
		return hits >= REGULAR_HITS ? quiet : 0;
	}

	/** Can't read: days it saw unreadable text after its last matching day (a mixed day is not counted). */
	public static int unreadableDays(List<String> hitDays, List<String> oddDays) {
		String lastHit = hitDays.isEmpty() ? "" : hitDays.get(hitDays.size() - 1);
		for (String d : hitDays) if (d.compareTo(lastHit) > 0) lastHit = d;
		int n = 0;
		for (String d : oddDays) if (d.compareTo(lastHit) > 0) n++;
		return n >= ODD_DAYS ? n : 0;
	}

	/** Every reader of the catalog that looks broken today. */
	public static List<Broken> find(HealthBook book, String today) {
		List<Broken> out = new ArrayList<>();
		for (Readers.Reader r : Readers.ALL) {
			HealthBook.Entry e = book.get(r.id());
			Watch w = watch(r.id());
			if (w != null && e.seen()) {
				int q = quietDays(e.days, book.activeDays(w.key), today);
				if (q > 0) {
					out.add(new Broken(r.id(), Why.QUIET, e.last, q));
					continue;
				}
			}
			if (r.kind() != Readers.Kind.WEB) {
				int u = unreadableDays(e.days, e.oddDays);
				if (u > 0) out.add(new Broken(r.id(), Why.UNREADABLE, e.last, u));
			}
		}
		return out;
	}

	/** The ones not reported yet for their current last match. */
	public static List<Broken> fresh(HealthBook book, List<Broken> broken) {
		List<Broken> out = new ArrayList<>();
		for (Broken b : broken) if (book.get(b.id()).alertedFor != b.lastMatch()) out.add(b);
		return out;
	}

	/** Toast texts for the newly broken readers: one each for up to two, one summary past that. */
	public static List<String> toasts(List<Broken> fresh, java.util.function.LongFunction<String> date) {
		List<String> out = new ArrayList<>();
		if (fresh.size() > 2) {
			StringBuilder sb = new StringBuilder("§c" + fresh.size() + " readers stopped working§f: ");
			for (int i = 0; i < 2; i++) sb.append(label(fresh.get(i).id())).append(", ");
			sb.append("+").append(fresh.size() - 2).append(" more. See Feature Health.");
			out.add(sb.toString());
		} else {
			for (Broken b : fresh) out.add(line(b, date));
		}
		return out;
	}

	/** "Accessory Bag reader has not matched since Nov 17" style line. */
	public static String line(Broken b, java.util.function.LongFunction<String> date) {
		Readers.Reader r = Readers.get(b.id());
		String since = b.lastMatch() > 0 ? "since " + date.apply(b.lastMatch()) : "yet";
		String head = "§c" + label(b.id()) + "§f ";
		if (b.why() == Why.UNREADABLE) return head + "could not read its text on " + b.since() + " days, no match " + since + ".";
		String tail = r != null && r.kind() == Readers.Kind.TAB ? " (or that tab widget is off)" : "";
		Watch w = watch(b.id());
		return head + "has not matched " + since + ", " + b.since() + " " + (w == null ? "" : w.label + " ") + "days" + tail + ".";
	}

	static String label(String id) {
		Readers.Reader r = Readers.get(id);
		return r == null ? id : r.label() + " reader";
	}
}
