package dev.tige.coaltracker.mayor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.calendar.SkyblockClock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Hypixel's public election resource, {@code api.hypixel.net/v2/resources/skyblock/election}
 * (3.42.0, idea G29): no API key and nothing about the player. Pure: parses the JSON and does the
 * term arithmetic. "Year" is the election year as the resource numbers it: the mayor of election Y
 * holds office from Late Spring 27 of year Y+1 to Late Spring 27 of year Y+2, and the running
 * election Y closes on Late Spring 27 of year Y+1.
 */
public final class ElectionData {
	private ElectionData() {}

	/** One perk as the resource gives it. {@code tags} can be narrower than the book's, e.g. Foxy's Extra Event. */
	public record ActivePerk(String name, String description, boolean minister, PerkBook.Perk perk, List<PerkBook.Tag> tags) {
		public boolean has(PerkBook.Tag t) {
			return tags.contains(t);
		}
	}

	public record Candidate(String name, List<ActivePerk> perks, long votes) {
		public ActivePerk ministerPerk() {
			for (ActivePerk p : perks) if (p.minister()) return p;
			return null;
		}
	}

	/** {@code mayorYear}: the election that made the current mayor. {@code running} is null between elections. */
	public record Election(String mayor, List<ActivePerk> mayorPerks, String minister, ActivePerk ministerPerk, int mayorYear,
			List<Candidate> mayorElection, int runningYear, List<Candidate> running, long lastUpdated) {
		public static final Election NONE = new Election(null, List.of(), null, null, 0, List.of(), 0, List.of(), 0);

		public boolean known() {
			return mayor != null && mayorYear > 0;
		}

		public long termStart() {
			return termStartMs(mayorYear);
		}

		public long termEnd() {
			return termStartMs(mayorYear + 1);
		}

		public long runningEnds() {
			return runningYear > 0 ? termStartMs(runningYear) : 0;
		}

		public long runningVotes() {
			long t = 0;
			for (Candidate c : running) t += c.votes();
			return t;
		}

		/** Running candidates, most votes first. */
		public List<Candidate> runningByVotes() {
			List<Candidate> out = new ArrayList<>(running);
			out.sort(Comparator.comparingLong(Candidate::votes).reversed());
			return out;
		}

		/** Every perk in office: the mayor's and the minister's. */
		public List<ActivePerk> allPerks() {
			List<ActivePerk> out = new ArrayList<>(mayorPerks);
			if (ministerPerk != null) out.add(ministerPerk);
			return out;
		}
	}

	/** Start of the term of the mayor elected in election {@code year}: Late Spring 27 of year+1. */
	public static long termStartMs(int year) {
		return SkyblockClock.dayStart(SkyblockClock.dayOf(year + 1, 3, 27));
	}

	/** The election year whose mayor is in office at {@code ms}. */
	public static int officeYearAt(long ms) {
		long day = SkyblockClock.day(ms);
		return SkyblockClock.year(SkyblockClock.termStartDay(day)) - 1;
	}

	public static Election parse(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (o.has("success") && !o.get("success").getAsBoolean()) return Election.NONE;
		long updated = o.has("lastUpdated") ? o.get("lastUpdated").getAsLong() : 0;
		String mayor = null, minister = null;
		List<ActivePerk> perks = List.of();
		ActivePerk mPerk = null;
		int mayorYear = 0, runYear = 0;
		List<Candidate> mayorElection = List.of(), running = List.of();
		if (o.has("mayor") && o.get("mayor").isJsonObject()) {
			JsonObject m = o.getAsJsonObject("mayor");
			mayor = str(m, "name");
			perks = perks(m.getAsJsonArray("perks"), mayor);
			if (m.has("minister") && m.get("minister").isJsonObject()) {
				JsonObject mi = m.getAsJsonObject("minister");
				minister = str(mi, "name");
				if (mi.has("perk") && mi.get("perk").isJsonObject()) mPerk = perk(mi.getAsJsonObject("perk"), minister);
			}
			if (m.has("election") && m.get("election").isJsonObject()) {
				JsonObject e = m.getAsJsonObject("election");
				mayorYear = e.has("year") ? e.get("year").getAsInt() : 0;
				mayorElection = candidates(e.getAsJsonArray("candidates"));
			}
		}
		if (o.has("current") && o.get("current").isJsonObject()) {
			JsonObject c = o.getAsJsonObject("current");
			runYear = c.has("year") ? c.get("year").getAsInt() : 0;
			running = candidates(c.getAsJsonArray("candidates"));
		}
		return new Election(mayor, perks, minister, mPerk, mayorYear, mayorElection, runYear, running, updated);
	}

	private static List<Candidate> candidates(JsonArray a) {
		List<Candidate> out = new ArrayList<>();
		if (a == null) return out;
		for (JsonElement e : a) {
			if (!e.isJsonObject()) continue;
			JsonObject c = e.getAsJsonObject();
			String name = str(c, "name");
			out.add(new Candidate(name, perks(c.getAsJsonArray("perks"), name), c.has("votes") ? c.get("votes").getAsLong() : 0));
		}
		return out;
	}

	private static List<ActivePerk> perks(JsonArray a, String mayor) {
		List<ActivePerk> out = new ArrayList<>();
		if (a == null) return out;
		for (JsonElement e : a) if (e.isJsonObject()) out.add(perk(e.getAsJsonObject(), mayor));
		return out;
	}

	static ActivePerk perk(JsonObject p, String mayor) {
		String name = str(p, "name");
		String desc = str(p, "description");
		PerkBook.Perk book = PerkBook.of(name, mayor);
		List<PerkBook.Tag> tags = book.tags();
		String plain = desc == null ? "" : desc.replaceAll("§.", "").toLowerCase(Locale.ROOT);
		if (PerkBook.key(name).equals("extraevent")) {
			if (plain.contains("fiesta")) tags = List.of(PerkBook.Tag.MINING, PerkBook.Tag.EVENTS);
			else if (plain.contains("fishing")) tags = List.of(PerkBook.Tag.FISHING, PerkBook.Tag.EVENTS);
		}
		return new ActivePerk(book.name(), desc == null ? "" : desc, p.has("minister") && p.get("minister").getAsBoolean(), book, tags);
	}

	/** Which extra event Foxy's perk schedules ("Mining Fiesta", "Fishing Festival", "Spooky Festival"), or null. */
	public static String extraEvent(ActivePerk p) {
		if (p == null || !PerkBook.key(p.name()).equals("extraevent")) return null;
		String d = p.description().replaceAll("§.", "").toLowerCase(Locale.ROOT);
		if (d.contains("fiesta")) return "Mining Fiesta";
		if (d.contains("fishing")) return "Fishing Festival";
		if (d.contains("spooky")) return "Spooky Festival";
		return null;
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
	}

	/** Description without colour codes and with Hypixel's private-use stat icons dropped. */
	public static String plain(String s) {
		if (s == null) return "";
		return s.replaceAll("§.", "").replaceAll("[\\uE000-\\uF8FF]", "").replaceAll("\\s+", " ").trim();
	}
}
