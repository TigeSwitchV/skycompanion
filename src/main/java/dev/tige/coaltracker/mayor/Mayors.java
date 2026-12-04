package dev.tige.coaltracker.mayor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.calendar.Schedule;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.debug.DebugCapture;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Mayor perks card (3.42.0, Tige's pick of idea G29 on 2026-11-30). Reads Hypixel's public election
 * resource (no API key, nothing about the player, the same kind of request as the Bazaar prices) at most
 * once an hour while on SkyBlock, and soon after a term or an election ends. Keeps:
 * <ul>
 *   <li>{@code election.json}: the last answer, as Hypixel sent it, plus when it was read;</li>
 *   <li>{@code election-history.json}: one entry per election seen (mayor, perks, minister, every
 *   candidate with perks and final votes), add-only, for the website's predictions.</li>
 * </ul>
 * The tab list names stay the fallback when nothing has been read. Never sends anything else.
 */
public final class Mayors {
	private Mayors() {}

	public static final String URL = "https://api.hypixel.net/v2/resources/skyblock/election";
	static final long EVERY_MS = 3_600_000L;
	static final long RETRY_MS = 10 * 60_000L;
	/** After a term or election ends, read again this soon (Hypixel updates the resource within minutes). */
	static final long AFTER_CHANGE_MS = 3 * 60_000L;

	private static final HttpClient HTTP = dev.tige.coaltracker.core.Net.HTTP;
	private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);
	private static volatile ElectionData.Election election = ElectionData.Election.NONE;
	private static volatile long fetchedAt = 0, attemptAt = 0;
	private static volatile String lastError = "";
	private static Path file, historyFile;
	private static JsonObject history = new JsonObject();

	public static void init(Path dataDir) {
		file = dataDir.resolve("election.json");
		historyFile = dataDir.resolve("election-history.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) {
					JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
					fetchedAt = o.has("fetchedAt") ? o.get("fetchedAt").getAsLong() : 0;
					if (o.has("response")) election = ElectionData.parse(o.get("response").toString());
				}
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable election.json", e);
			}
			try {
				if (Files.exists(historyFile)) history = JsonParser.parseString(Files.readString(historyFile)).getAsJsonObject();
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable election-history.json", e);
			}
		});
	}

	public static ElectionData.Election election() {
		return election;
	}

	public static long fetchedAt() {
		return fetchedAt;
	}

	public static String lastError() {
		return lastError;
	}

	/** The reading is about the term running now (not from before the last Late Spring 27). */
	public static boolean current(long now) {
		ElectionData.Election e = election;
		return e.known() && e.mayorYear() == ElectionData.officeYearAt(now);
	}

	/** Development preview only (debug/Preview). */
	public static void preview(String json, long now) {
		election = ElectionData.parse(json);
		fetchedAt = now;
	}

	/** Game tick. Fetches when due; {@code onSkyblock} gates it so nothing is read off SkyBlock. */
	public static void tick(boolean onSkyblock) {
		if (!onSkyblock || !Mod.cfg.mayorOnline) return;
		long now = System.currentTimeMillis();
		if (!due(now, election, fetchedAt, attemptAt)) return;
		fetch(now);
	}

	/** Pure: is a new read due? Hourly, after a failure every 10 min, and again soon after a term or election closed. */
	static boolean due(long now, ElectionData.Election e, long fetchedAt, long attemptAt) {
		if (now - attemptAt < RETRY_MS && attemptAt > fetchedAt) return false;
		if (fetchedAt == 0 || now - fetchedAt >= EVERY_MS) return true;
		if (now - attemptAt < AFTER_CHANGE_MS) return false;
		boolean termOver = e.known() && now >= e.termEnd();
		boolean electionOver = e.runningYear() > 0 && now >= e.runningEnds();
		return termOver || electionOver;
	}

	private static void fetch(long now) {
		if (!IN_FLIGHT.compareAndSet(false, true)) return;
		attemptAt = now;
		HttpRequest req = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(20)).header("User-Agent", "coaltracker-mod").GET().build();
		HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((resp, err) -> {
			try {
				if (err != null || resp.statusCode() != 200) {
					lastError = err != null ? String.valueOf(err.getMessage()) : "HTTP " + resp.statusCode();
					dev.tige.coaltracker.health.Health.odd("web.election", lastError);
					return;
				}
				ElectionData.Election e = ElectionData.parse(resp.body());
				if (!e.known()) {
					lastError = "no mayor in the answer";
					return;
				}
				long at = System.currentTimeMillis();
				election = e;
				fetchedAt = at;
				lastError = "";
				dev.tige.coaltracker.health.Health.hit("web.election");
				DebugCapture.log("mayor", "election data: mayor " + e.mayor() + " (" + e.mayorPerks().size() + " perks), minister " + e.minister()
						+ ", running election " + e.runningYear() + " with " + e.running().size() + " candidates");
				save(resp.body(), at, e);
			} catch (Exception ex) {
				lastError = String.valueOf(ex.getMessage());
				dev.tige.coaltracker.health.Health.error("web.election", ex, "election resource");
			} finally {
				IN_FLIGHT.set(false);
			}
		});
	}

	private static void save(String body, long at, ElectionData.Election e) {
		Path f = file, h = historyFile;
		if (f == null) return;
		IoThread.run(() -> {
			try {
				JsonObject o = new JsonObject();
				o.addProperty("formatVersion", 1);
				o.addProperty("fetchedAt", at);
				o.addProperty("source", URL);
				o.add("response", JsonParser.parseString(body));
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, o.toString());
				if (addToHistory(history, e, at)) dev.tige.coaltracker.core.SafeFiles.write(h, history.toString());
			} catch (Exception ex) {
				Mod.LOG.warn("Could not save election.json", ex);
			}
		});
	}

	/**
	 * Pure on the given object: adds the election that made the current mayor (final votes, all perks,
	 * minister and the minister's perk) under its year. A year already there only gets a minister perk
	 * it lacked. Returns whether anything changed.
	 */
	static boolean addToHistory(JsonObject hist, ElectionData.Election e, long at) {
		if (!e.known()) return false;
		if (!hist.has("formatVersion")) hist.addProperty("formatVersion", 1);
		if (!hist.has("elections") || !hist.get("elections").isJsonObject()) hist.add("elections", new JsonObject());
		JsonObject all = hist.getAsJsonObject("elections");
		String key = String.valueOf(e.mayorYear());
		if (all.has(key)) {
			JsonObject old = all.getAsJsonObject(key);
			if (!old.has("ministerPerk") && e.ministerPerk() != null) {
				old.addProperty("minister", e.minister());
				old.addProperty("ministerPerk", e.ministerPerk().name());
				return true;
			}
			return false;
		}
		JsonObject y = new JsonObject();
		y.addProperty("year", e.mayorYear());
		y.addProperty("seenAt", at);
		y.addProperty("mayor", e.mayor());
		y.add("perks", names(e.mayorPerks()));
		if (e.minister() != null) y.addProperty("minister", e.minister());
		if (e.ministerPerk() != null) y.addProperty("ministerPerk", e.ministerPerk().name());
		JsonArray cands = new JsonArray();
		for (ElectionData.Candidate c : e.mayorElection()) {
			JsonObject co = new JsonObject();
			co.addProperty("name", c.name());
			co.addProperty("votes", c.votes());
			co.add("perks", names(c.perks()));
			ElectionData.ActivePerk mp = c.ministerPerk();
			if (mp != null) co.addProperty("ministerPerk", mp.name());
			cands.add(co);
		}
		y.add("candidates", cands);
		all.add(key, y);
		return true;
	}

	private static JsonArray names(List<ElectionData.ActivePerk> perks) {
		JsonArray a = new JsonArray();
		for (ElectionData.ActivePerk p : perks) a.add(p.name());
		return a;
	}

	/** Years in election-history.json, for the page note. */
	public static int historyCount() {
		JsonObject h = history;
		return h.has("elections") && h.get("elections").isJsonObject() ? h.getAsJsonObject("elections").size() : 0;
	}

	// ---- the calendar ---------------------------------------------------------------------------

	/** Adds the perks in office to a tab list reading when the election data is for this term and the same mayor. */
	public static Schedule.Office enrich(Schedule.Office o, long now) {
		return enrich(o, election, current(now));
	}

	static Schedule.Office enrich(Schedule.Office o, ElectionData.Election e, boolean current) {
		if (!current || !e.known()) return o;
		if (o.mayor() != null && !o.mayor().equalsIgnoreCase(e.mayor())) return o; // tab list says otherwise: trust it
		Set<String> keys = new HashSet<>();
		for (ElectionData.ActivePerk p : e.mayorPerks()) {
			keys.add(Schedule.perkKey(p.name()));
			String extra = ElectionData.extraEvent(p);
			if ("Mining Fiesta".equals(extra)) keys.add("extraevent:mining");
			if ("Fishing Festival".equals(extra)) keys.add("extraevent:fishing");
		}
		String mk = e.ministerPerk() == null ? null : Schedule.perkKey(e.ministerPerk().name());
		String mayor = o.mayor() != null ? o.mayor() : e.mayor();
		String minister = o.minister() != null ? o.minister() : e.minister();
		long readAt = o.readAt() > 0 ? o.readAt() : fetchedAt;
		if (e.minister() != null && minister != null && !minister.equalsIgnoreCase(e.minister())) mk = null;
		return new Schedule.Office(mayor, minister, readAt, keys, mk);
	}

	/** Mining Fiesta this term from the election data: Cole as mayor with the perk, or as minister keeping it; null = not read for this term. */
	public static Boolean fiestaThisTerm(long now) {
		ElectionData.Election e = election;
		if (!current(now)) return null;
		if ("Cole".equalsIgnoreCase(e.mayor())) {
			for (ElectionData.ActivePerk p : e.mayorPerks()) if (Schedule.perkKey(p.name()).equals("miningfiesta")) return true;
			return false;
		}
		if ("Cole".equalsIgnoreCase(e.minister())) return e.ministerPerk() != null && Schedule.perkKey(e.ministerPerk().name()).equals("miningfiesta");
		return false;
	}

	// ---- display --------------------------------------------------------------------------------

	/** Perks in office for the card: the election data when it is for this term, else the tab names with each mayor's whole pool. */
	public record Shown(String mayor, String minister, List<ElectionData.ActivePerk> mayorPerks, ElectionData.ActivePerk ministerPerk, boolean exact) {}

	public static Shown shown(long now) {
		ElectionData.Election e = election;
		if (current(now)) return new Shown(e.mayor(), e.minister(), e.mayorPerks(), e.ministerPerk(), true);
		Schedule.Office o = dev.tige.coaltracker.calendar.EventCalendar.office();
		if (!o.known(now)) return new Shown(null, null, List.of(), null, false);
		List<ElectionData.ActivePerk> pool = new ArrayList<>();
		for (PerkBook.Perk p : PerkBook.pool(o.mayor())) pool.add(new ElectionData.ActivePerk(p.name(), "", false, p, p.tags()));
		return new Shown(o.mayor(), o.minister(), pool, null, false);
	}

	/** HUD card lines (shown only on the private island unless "everywhere" is on). */
	public static List<String> hud() {
		long now = System.currentTimeMillis();
		Shown s = shown(now);
		List<String> lines = new ArrayList<>();
		if (s.mayor() == null) return lines;
		String skill = Mod.cfg.menuSkill;
		lines.add("§fMayor §e" + s.mayor() + (s.exact() ? "" : " §8(perks: maybe)"));
		int hidden = 0;
		for (ElectionData.ActivePerk p : s.mayorPerks()) {
			if (!PerkBook.forSkill(withTags(p), skill)) {
				hidden++;
				continue;
			}
			lines.add(" §7• §f" + p.name() + " §8" + tagText(p));
		}
		if (s.minister() != null) {
			ElectionData.ActivePerk mp = s.ministerPerk();
			lines.add("§fMinister §b" + s.minister() + (mp != null ? " §7• §f" + mp.name() : ""));
		}
		ElectionData.Election e = election;
		if (e.runningYear() > 0 && !e.running().isEmpty() && now < e.runningEnds()) {
			ElectionData.Candidate lead = e.runningByVotes().get(0);
			long total = Math.max(1, e.runningVotes());
			lines.add("§7Election: §f" + lead.name() + " §7leads " + Math.round(lead.votes() * 100.0 / total) + "% · ends "
					+ dev.tige.coaltracker.calendar.EventCalendar.shortTime(e.runningEnds() - now));
		}
		if (hidden > 0) lines.add("§8+" + hidden + " perk" + (hidden == 1 ? "" : "s") + " for other skills");
		return lines;
	}

	/** A perk with its own (maybe narrowed) tags, for the skill filter. */
	public static PerkBook.Perk withTags(ElectionData.ActivePerk p) {
		return new PerkBook.Perk(p.name(), p.perk().mayor(), p.tags(), p.perk().usedBy());
	}

	public static String tagText(ElectionData.ActivePerk p) {
		return PerkBook.tagText(withTags(p));
	}
}
