package dev.tige.coaltracker.buffs;

import java.util.ArrayList;
import java.util.List;

/**
 * Buff timers and the warnings they raise (3.11.0, idea G6, Tige's answers of 2026-11-26). Pure
 * logic with the clock passed in, so it is unit tested; {@link Buffs} feeds it game text.
 *
 * <ul>
 *   <li>Booster Cookie: chat line every hour once it has {@code cookieChatLeadHours} or less left;
 *       the big on-screen warning while it is not active or has under 1 hour left. No snooze.</li>
 *   <li>God Potion: chat line once when it has {@code godLeadMinutes} left and once when it ends.</li>
 *   <li>Filet O' Fortune: chat warning while mining without it (every 10 minutes), and an
 *       on-screen countdown for its last 5 seconds.</li>
 * </ul>
 * Nothing is guessed as "not active" without text saying so, or a timer that was read running out.
 */
public final class BuffBook {
	public static final long HOUR = 3_600_000, MINUTE = 60_000;
	public static final long COOKIE_POPUP_MS = HOUR;
	public static final long FILET_COUNTDOWN_MS = 5_000;
	public static final long FILET_WARN_EVERY_MS = 10 * MINUTE;
	/** Mining this long before the first "no Filet" warning, so the tab list and menus can be read first. */
	public static final long FILET_WARN_AFTER_MS = 20_000;

	/** An end time known to lie in [min, max] (epoch ms). */
	static final class Timer {
		long min = -1, max = -1;

		boolean known() { return min >= 0; }

		/** A new reading. Kept consistent with earlier ones unless it is a fresh buff (longer than before). */
		void read(BuffText.Left left, long now) {
			long lo = now + left.minMs(), hi = now + left.maxMs();
			if (!known() || lo > max + 2_000 || hi < min - 2_000) {
				min = lo;
				max = hi;
				return;
			}
			min = Math.max(min, lo);
			max = Math.min(max, hi);
			if (min > max) max = min;
		}

		/** Time left, using the earliest end the readings allow (warnings come early, never late). */
		long left(long now) { return min - now; }

		void clear() { min = max = -1; }
	}

	public enum CookieState { UNKNOWN, ACTIVE, NOT_ACTIVE }

	final Timer cookie = new Timer(), god = new Timer(), filet = new Timer();
	private CookieState cookieState = CookieState.UNKNOWN;
	private int notActiveReads = 0;
	private long lastCookieChat = 0;
	private boolean cookieEndSaid = false;
	private boolean godLeadSaid = false, godEndSaid = true;
	/** Filet known to be off (ran out, chat said so, or the Active Effects menu did not list it). */
	private boolean filetOff = false;
	private long miningSince = -1, lastFiletWarn = 0;
	private final List<String> notices = new ArrayList<>();

	// Settings (copied from Config by Buffs each tick).
	public boolean cookieChat = true, godChat = true, filetChat = true;
	public int cookieChatLeadHours = 24, godLeadMinutes = 60;

	// ---- readings ---------------------------------------------------------------------------------

	/** One reading of the footer. A null reading (no Cookie Buff section) changes nothing. */
	public void onCookie(BuffText.CookieReading r, long now) {
		if (r == null) return;
		if (r.state() == BuffText.Cookie.NOT_ACTIVE) {
			// Two readings in a row, so a half-sent footer cannot raise the warning.
			if (++notActiveReads >= 2) {
				if (cookieState == CookieState.ACTIVE) cookieEnded();
				cookieState = CookieState.NOT_ACTIVE;
				cookie.clear();
			}
			return;
		}
		notActiveReads = 0;
		long before = cookie.known() ? cookie.left(now) : -1;
		cookie.read(r.left(), now);
		cookieState = CookieState.ACTIVE;
		long left = cookie.left(now);
		if (before < 0 || left > before + HOUR) {
			// A new cookie (or the first reading): start the reminders afresh.
			cookieEndSaid = false;
			if (left > cookieChatLeadHours * HOUR) lastCookieChat = 0;
		}
	}

	public void onGodPotion(BuffText.Left left, long now) {
		if (left == null) return;
		long before = god.known() ? god.left(now) : -1;
		god.read(left, now);
		long after = god.left(now);
		if (before < 0 || after > before + MINUTE) {
			// A new potion, or the first reading: say the lead warning (once) and the end again.
			godLeadSaid = false;
			godEndSaid = false;
		}
	}

	public void onFilet(BuffText.Left left, long now) {
		if (left == null) return;
		filet.read(left, now);
		filetOff = false;
	}

	/** The player opened the Active Effects menu and it did not list the Filet. */
	public void filetNotListed() {
		filet.clear();
		filetOff = true;
	}

	public void onFiletEnded() {
		filet.clear();
		filetOff = true;
	}

	private void cookieEnded() {
		if (!cookieEndSaid && cookieChat) notices.add("§c§lYour Booster Cookie has run out!");
		cookieEndSaid = true;
	}

	// ---- clock ------------------------------------------------------------------------------------

	/** Called every tick (or so) on SkyBlock. {@code mining} = the mining clock is running now. */
	public void tick(long now, boolean mining) {
		if (cookieState == CookieState.ACTIVE && cookie.known()) {
			long left = cookie.left(now);
			if (left <= 0) {
				cookieEnded();
			} else if (cookieChat && left <= cookieChatLeadHours * HOUR && (lastCookieChat == 0 || now - lastCookieChat >= HOUR)) {
				lastCookieChat = now;
				notices.add("§6Booster Cookie: §f" + BuffText.shortTime(left) + " §6left. Buy a new one soon.");
			}
		}
		if (god.known()) {
			long left = god.left(now);
			if (left <= 0) {
				if (!godEndSaid && godChat) notices.add("§cYour God Potion has run out.");
				godEndSaid = true;
				god.clear();
			} else if (!godLeadSaid && left <= godLeadMinutes * MINUTE) {
				godLeadSaid = true;
				if (godChat) notices.add("§6God Potion: §f" + BuffText.shortTime(left) + " §6left.");
			}
		}
		if (filet.known() && filet.left(now) <= 0) {
			filet.clear();
			filetOff = true;
			if (filetChat) notices.add("§cFilet O' Fortune has run out.");
		}
		if (!mining) {
			miningSince = -1;
			return;
		}
		if (miningSince < 0) miningSince = now;
		if (filetChat && !filetActive(now) && now - miningSince >= FILET_WARN_AFTER_MS
				&& (lastFiletWarn == 0 || now - lastFiletWarn >= FILET_WARN_EVERY_MS)) {
			lastFiletWarn = now;
			notices.add(filetOff
					? "§c§lMining without a Filet O' Fortune! §7(+20 Mining Fortune, Brynmor in the Dwarven Tavern)"
					: "§c§lNo Filet O' Fortune seen. §7Eat one, or open /effects so the mod can see it.");
		}
	}

	// ---- what to show -----------------------------------------------------------------------------

	public CookieState cookieState() { return cookieState; }

	/** Cookie time left in ms, or -1 when not known. */
	public long cookieLeft(long now) {
		return cookieState == CookieState.ACTIVE && cookie.known() ? Math.max(0, cookie.left(now)) : -1;
	}

	public long godLeft(long now) { return god.known() ? Math.max(0, god.left(now)) : -1; }

	public long filetLeft(long now) { return filet.known() ? Math.max(0, filet.left(now)) : -1; }

	public boolean filetKnownOff() { return filetOff; }

	public boolean filetActive(long now) { return filet.known() && filet.left(now) > 0; }

	public boolean filetPrecise() { return filet.known() && filet.max - filet.min <= 2_000; }

	/** The big warning's text, or null when there is nothing to warn about. */
	public String popup(long now) {
		if (cookieState == CookieState.NOT_ACTIVE) return "NO BOOSTER COOKIE ACTIVE";
		if (cookieState == CookieState.ACTIVE && cookie.known()) {
			long left = cookie.left(now);
			if (left <= 0) return "BOOSTER COOKIE RAN OUT";
			if (left <= COOKIE_POPUP_MS) return "BOOSTER COOKIE: " + BuffText.shortTime(left).toUpperCase() + " LEFT";
		}
		return null;
	}

	/** Seconds shown in the Filet countdown (5 to 1), or 0 when it is not in its last 5 seconds. */
	public int filetCountdown(long now) {
		if (!filetActive(now)) return 0;
		long left = filet.left(now);
		return left <= FILET_COUNTDOWN_MS ? (int) Math.ceil(left / 1000.0) : 0;
	}

	public List<String> drainNotices() {
		if (notices.isEmpty()) return List.of();
		List<String> out = new ArrayList<>(notices);
		notices.clear();
		return out;
	}
}
