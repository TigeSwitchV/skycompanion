package dev.tige.coaltracker.calendar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * When each {@link SbEvent} happens next (3.10.0, idea G2). Pure: no game classes, computed from the
 * SkyBlock clock and the mayor last read from the tab list.
 */
public final class Schedule {
	private Schedule() {}

	/** How sure an occurrence is. */
	public enum Sure {
		/** Fixed by the calendar. */
		YES,
		/** Needs a mayor who is in office this term (read from the tab list). */
		MAYOR,
		/** The perk's mayor is only the minister: the minister may hold a different perk. */
		MINISTER,
		/** The perk's mayor is the minister and the election data says the minister kept this perk (3.42.0). */
		MINISTER_PERK,
		/** Needs a mayor, and who is in office this term has not been read yet. */
		UNKNOWN
	}

	public record Occurrence(SbEvent event, long start, long end, Sure sure) {
		public boolean ongoing(long now) {
			return start <= now && now < end;
		}
	}

	/**
	 * Mayor and minister last read from the tab list, and when. A reading from before the current
	 * term began (Late Spring 27) is stale and treated as unknown.
	 */
	public record Office(String mayor, String minister, long readAt, java.util.Set<String> mayorPerks, String ministerPerk) {
		public static final Office NONE = new Office(null, null, 0);

		/** Names only, as the tab list gives them: which perks are on is not known. */
		public Office(String mayor, String minister, long readAt) {
			this(mayor, minister, readAt, null, null);
		}

		/**
		 * The same reading with the perks in office (3.42.0, from Hypixel's public election resource).
		 * {@code mayorPerks} holds {@link #perkKey} keys; Foxy's Extra Event adds "extraevent:mining" or
		 * "extraevent:fishing" when its description says which. Null = not known.
		 */
		public Office withPerks(java.util.Set<String> mayorPerks, String ministerPerk) {
			return new Office(mayor, minister, readAt, mayorPerks, ministerPerk);
		}

		public boolean known(long now) {
			return readAt > 0 && SkyblockClock.day(readAt) >= SkyblockClock.termStartDay(SkyblockClock.day(now));
		}

		/** null = this event never happens this term. */
		Sure sureFor(SbEvent e, long now) {
			if (e.mayor == null) return Sure.YES;
			if (!known(now)) return Sure.UNKNOWN;
			String perk = perkOf(e);
			if (e.mayor.equalsIgnoreCase(mayor)) {
				if (mayorPerks != null && perk != null && !hasPerk(mayorPerks, perk)) return null;
				return Sure.MAYOR;
			}
			if (e.mayor.equalsIgnoreCase(minister)) {
				if (ministerPerk == null || perk == null) return Sure.MINISTER;
				return hasPerk(java.util.Set.of(ministerPerk), perk) ? Sure.MINISTER_PERK : null;
			}
			return null;
		}
	}

	/** Lower case letters and digits only: "Luck of the Sea 2.0" -> "luckofthesea20". */
	public static String perkKey(String name) {
		return name == null ? "" : name.replaceAll("\u00a7.", "").replaceAll("[^A-Za-z0-9]", "").toLowerCase(java.util.Locale.ROOT);
	}

	/** The perk that makes a mayor event, as a {@link #perkKey} ("extraevent:mining" for Foxy's extra Fiesta), or null. */
	public static String perkOf(SbEvent e) {
		return switch (e) {
			case FISHING_FESTIVAL -> "fishingfestival";
			case STOCK_EXCHANGE -> "stockexchange";
			case FOXY_FIESTA -> "extraevent:mining";
			case FOXY_FISHING -> "extraevent:fishing";
			case MINING_FIESTA -> "miningfiesta";
			case MYTHOLOGICAL -> "mythologicalritual";
			case CARNIVAL -> "chivalrouscarnival";
			default -> null;
		};
	}

	/** Extra Event: when the perk says which event it schedules, only that one counts. */
	static boolean hasPerk(java.util.Set<String> held, String perk) {
		if (perk.startsWith("extraevent:")) {
			boolean anyKind = held.stream().anyMatch(k -> k.startsWith("extraevent:"));
			return anyKind ? held.contains(perk) : held.contains("extraevent");
		}
		return held.contains(perk);
	}

	private static final int SCAN_DAYS = 2 * SkyblockClock.DAYS_PER_YEAR + 2;

	/** The first occurrence of {@code e} that has not ended at {@code now}, or null when none is due (mayor not in office). */
	public static Occurrence next(SbEvent e, long now, Office office) {
		Sure sure = office.sureFor(e, now);
		if (sure == null) return null;
		long today = SkyblockClock.day(now);
		long termStart = SkyblockClock.termStartDay(today);
		long termEnd = termStart + SkyblockClock.DAYS_PER_YEAR;
		if (e.wholeTerm()) {
			return new Occurrence(e, SkyblockClock.dayStart(termStart), SkyblockClock.dayStart(termEnd), sure);
		}
		Occurrence o = scan(e, now, today);
		if (o == null) return null;
		// A mayor's perk only lasts their term; a later term may have someone else.
		if (e.mayor != null && o.start >= SkyblockClock.dayStart(termEnd)) return null;
		return o.sure == sure ? o : new Occurrence(e, o.start, o.end, sure);
	}

	private static Occurrence scan(SbEvent e, long now, long today) {
		if (e.singleDays()) {
			for (long d = today; d < today + SCAN_DAYS; d++) {
				if (!e.matches(d)) continue;
				long s = SkyblockClock.dayStart(d);
				long end = s + e.hours * SkyblockClock.HOUR_MS;
				if (end > now) return new Occurrence(e, s, end, Sure.YES);
			}
			return null;
		}
		long d = today;
		if (!e.matches(d)) {
			while (d < today + SCAN_DAYS && !e.matches(d)) d++;
			if (d >= today + SCAN_DAYS) return null;
		} else {
			long back = 0;
			while (back < SkyblockClock.DAYS_PER_YEAR && e.matches(d - 1)) {
				d--;
				back++;
			}
		}
		long last = d;
		while (last - d < SkyblockClock.DAYS_PER_YEAR && e.matches(last + 1)) last++;
		return new Occurrence(e, SkyblockClock.dayStart(d), SkyblockClock.dayStart(last + 1), Sure.YES);
	}

	/** The next occurrence of every event that has one, ongoing ones first, then by start. */
	public static List<Occurrence> upcoming(long now, Office office) {
		List<Occurrence> out = new ArrayList<>();
		for (SbEvent e : SbEvent.values()) {
			Occurrence o = next(e, now, office);
			if (o != null) out.add(o);
		}
		out.sort(Comparator.comparing((Occurrence o) -> !o.ongoing(now)).thenComparingLong(Occurrence::start));
		return out;
	}

	/** The next few starts of one event (for the list of upcoming Jacob contests, for example). */
	public static List<Occurrence> nextN(SbEvent e, long now, Office office, int n) {
		List<Occurrence> out = new ArrayList<>();
		long t = now;
		for (int i = 0; i < n; i++) {
			Occurrence o = next(e, t, office);
			if (o == null || (e.wholeTerm() && !out.isEmpty())) break;
			out.add(o);
			t = o.end;
		}
		return out;
	}
}
