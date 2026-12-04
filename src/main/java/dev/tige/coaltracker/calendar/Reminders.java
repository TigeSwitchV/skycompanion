package dev.tige.coaltracker.calendar;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which reminders are due (3.10.0, idea G2). Pure: no game classes. Each event has its own lead time
 * in minutes (absent = no reminder, 0 = when it starts). A reminder fires once per occurrence; the
 * fired list is saved so a restart inside the lead time does not repeat it.
 */
public final class Reminders {
	/** Choices offered on the dashboard, in minutes; -1 = off. */
	public static final int[] LEADS = {-1, 0, 1, 2, 3, 5, 10, 15, 30, 60, 120, 360, 720};
	/** A "has started" reminder is still worth sending this long after the start. */
	static final long LATE_MS = 60_000L;

	public record Due(Schedule.Occurrence occurrence, int leadMinutes) {}

	/** event name + ":" + start -> occurrence end, so old entries can be dropped. */
	private final Map<String, Long> fired = new LinkedHashMap<>();

	public static String leadLabel(int minutes) {
		if (minutes < 0) return "Off";
		if (minutes == 0) return "When it starts";
		if (minutes < 60) return minutes + " min before";
		int h = minutes / 60;
		return h + (h == 1 ? " hour before" : " hours before");
	}

	public static int leadIndex(Integer minutes) {
		int m = minutes == null ? -1 : minutes;
		for (int i = 0; i < LEADS.length; i++) if (LEADS[i] == m) return i;
		return 0;
	}

	/** Reminders due at {@code now}, marked as fired. */
	public synchronized List<Due> due(long now, Map<String, Integer> leads, Schedule.Office office) {
		List<Due> out = new ArrayList<>();
		for (Iterator<Map.Entry<String, Long>> it = fired.entrySet().iterator(); it.hasNext(); )
			if (it.next().getValue() < now) it.remove();
		for (Map.Entry<String, Integer> lead : leads.entrySet()) {
			SbEvent e = SbEvent.byName(lead.getKey());
			Integer min = lead.getValue();
			if (e == null || min == null || min < 0 || e.wholeTerm()) continue;
			Schedule.Occurrence o = Schedule.next(e, now, office);
			if (o == null) continue;
			// Right after one occurrence starts, the reminder for the next one may already be due (Starlyn, 1 h leads on Dark Auctions).
			Schedule.Occurrence check = o;
			for (int i = 0; i < 2 && check != null; i++) {
				if (isDue(check, min, now) && fired.putIfAbsent(key(check), check.end()) == null) out.add(new Due(check, min));
				check = check.end() > now ? Schedule.next(e, check.end(), office) : null;
			}
		}
		out.sort((a, b) -> Long.compare(a.occurrence().start(), b.occurrence().start()));
		return out;
	}

	private static boolean isDue(Schedule.Occurrence o, int min, long now) {
		if (min == 0) return now >= o.start() && now < Math.min(o.end(), o.start() + LATE_MS);
		return now < o.start() && now >= o.start() - min * 60_000L;
	}

	static String key(Schedule.Occurrence o) {
		return o.event().name() + ":" + o.start();
	}

	/** A copy of the fired list, for saving. */
	public synchronized Map<String, Long> fired() {
		return new LinkedHashMap<>(fired);
	}

	public synchronized void restore(String key, long end) {
		fired.put(key, end);
	}
}
