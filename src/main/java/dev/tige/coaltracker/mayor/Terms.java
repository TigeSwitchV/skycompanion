package dev.tige.coaltracker.mayor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.calendar.SbEvent;
import dev.tige.coaltracker.calendar.SkyblockClock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Who was in office at a moment in the past (idea A19, Tige's pick of 2026-12-27), so saved sessions can be
 * grouped by mayor without changing a session file. Terms come from {@code election-history.json} (what the
 * mod read itself, {@link Mayors}) plus {@link #BUILT_IN} for the terms before the mod kept that file.
 * A term nobody recorded stays unknown; nothing is guessed. Pure apart from the loaded table.
 */
public final class Terms {
	private Terms() {}

	/** Was the Mining Fiesta on? UNKNOWN when the term, or which perk a minister kept, was never read. */
	public enum Fiesta { ON, OFF, UNKNOWN }

	/** One term. {@code year} is the election year ({@link ElectionData}); a null {@code ministerPerk} was never read. */
	public record Term(int year, String mayor, List<String> perks, String minister, String ministerPerk) {
		public long start() {
			return ElectionData.termStartMs(year);
		}

		public long end() {
			return ElectionData.termStartMs(year + 1);
		}

		/** "Cole, minister Diana". */
		public String names() {
			return mayor + (minister == null ? "" : ", minister " + minister);
		}

		/** The perks in office that help this skill (menu skill key), e.g. "Mining Fiesta" for MINING. */
		public List<String> perksFor(String skill) {
			List<String> out = new ArrayList<>();
			for (String p : perks) if (PerkBook.forSkill(PerkBook.of(p, mayor), skill)) out.add(PerkBook.of(p, mayor).name());
			if (ministerPerk != null && PerkBook.forSkill(PerkBook.of(ministerPerk, minister), skill)) out.add(PerkBook.of(ministerPerk, minister).name());
			return out;
		}
	}

	/**
	 * Terms from before election-history.json existed (mod 3.42.0, 2026-11-30), back to the first saved session
	 * (2026-11-12). Mayors and perks: Hypixel SkyBlock Wiki, Module:Mayor/Elections/ApiData (CC BY-NC-SA 3.0),
	 * the same archive the website bundles. It does not list ministers for these years: they are the runner-up
	 * by votes, which held for all 142 terms where the archive does. Which perk they kept is only known for 527.
	 */
	static final List<Term> BUILT_IN = List.of(
			new Term(524, "Foxy", List.of("Sweet Benevolence", "A Time for Giving", "Chivalrous Carnival", "Extra Event"), "Finnegan", null),
			new Term(525, "Marina", List.of("Fishing XP Buff", "Luck of the Sea 2.0", "Double Trouble"), "Cole", null),
			new Term(526, "Aatrox", List.of("SLASHED Pricing", "Pathfinder"), "Diaz", null),
			new Term(527, "Diaz", List.of("Shopping Spree", "Stock Exchange", "Volume Trading", "Long Term Investment"), "Diana", "Huntress' Intuition"));

	private static volatile Map<Integer, Term> table = read(null);
	private static volatile int stamp = 0;

	/** Goes up when the table changes, for page caches. */
	public static int stamp() {
		return stamp;
	}

	/** Takes over the mod's own election history (called when it is read or grows). */
	static void load(JsonObject history) {
		table = read(history);
		stamp++;
	}

	/** Pure: the built-in terms with the mod's own readings on top. Broken entries are skipped. */
	static Map<Integer, Term> read(JsonObject history) {
		Map<Integer, Term> out = new TreeMap<>();
		for (Term t : BUILT_IN) out.put(t.year(), t);
		if (history == null || !history.has("elections") || !history.get("elections").isJsonObject()) return out;
		for (Map.Entry<String, JsonElement> e : history.getAsJsonObject("elections").entrySet()) {
			try {
				JsonObject o = e.getValue().getAsJsonObject();
				int year = o.get("year").getAsInt();
				String mayor = str(o, "mayor");
				if (mayor == null) continue;
				List<String> perks = new ArrayList<>();
				JsonArray a = o.has("perks") && o.get("perks").isJsonArray() ? o.getAsJsonArray("perks") : new JsonArray();
				for (JsonElement p : a) perks.add(p.getAsString());
				out.put(year, new Term(year, mayor, List.copyOf(perks), str(o, "minister"), str(o, "ministerPerk")));
			} catch (RuntimeException ignored) {
				// one unreadable year: that term stays unknown
			}
		}
		return out;
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
	}

	/** The term with this election year, or null when nobody recorded it. */
	public static Term of(int year) {
		return table.get(year);
	}

	/** The term running at this moment, or null when it is not known. */
	public static Term at(long ms) {
		return ms <= 0 ? null : of(ElectionData.officeYearAt(ms));
	}

	/** Mining Fiesta over a stretch of time: UNKNOWN when it changed on the way (a session across two terms). */
	public static Fiesta fiesta(long from, long to) {
		if (from <= 0) return Fiesta.UNKNOWN;
		long end = Math.max(from, to);
		Fiesta a = fiesta(at(from), from, end);
		return ElectionData.officeYearAt(from) == ElectionData.officeYearAt(end) || a == fiesta(at(end), from, end) ? a : Fiesta.UNKNOWN;
	}

	/**
	 * Cole's Mining Fiesta lasts the whole term (Hypixel 0.27.2). Foxy's Extra Event can also be a Fiesta, for a
	 * week in Late Summer; which event it was is not recorded, so sessions in that week are UNKNOWN.
	 */
	static Fiesta fiesta(Term t, long from, long to) {
		if (t == null) return Fiesta.UNKNOWN;
		boolean extra = false, noPerks = t.perks().isEmpty();
		for (String p : t.perks()) {
			if (PerkBook.key(p).equals("miningfiesta")) return Fiesta.ON;
			extra |= PerkBook.key(p).equals("extraevent");
		}
		if (noPerks && ("Cole".equalsIgnoreCase(t.mayor()) || "Foxy".equalsIgnoreCase(t.mayor()))) return Fiesta.UNKNOWN;
		String mp = t.ministerPerk() == null ? null : PerkBook.key(t.ministerPerk());
		if ("miningfiesta".equals(mp)) return Fiesta.ON;
		if (mp == null && "Cole".equalsIgnoreCase(t.minister())) return Fiesta.UNKNOWN;
		extra |= "extraevent".equals(mp) || (mp == null && "Foxy".equalsIgnoreCase(t.minister()));
		if (extra) for (long d = SkyblockClock.day(from); d <= SkyblockClock.day(to); d++) if (SbEvent.FOXY_FIESTA.matches(d)) return Fiesta.UNKNOWN;
		return Fiesta.OFF;
	}
}
