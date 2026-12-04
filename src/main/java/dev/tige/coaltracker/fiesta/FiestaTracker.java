package dev.tige.coaltracker.fiesta;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Records, for one session, when Mining Fiesta was on, when a Fiesta Flask was on, and what was collected in
 * each of those stretches together with the Mining Fortune the tab list showed. Raw observations only; the bonus
 * maths ({@link FiestaMath}) is applied when the summary is built, so it can be redone later.
 *
 * Reads the tab list only. Nothing is sent to the server.
 */
public final class FiestaTracker {
	public enum State { FIESTA, NOT_FIESTA, UNKNOWN }

	static final Pattern MAYOR = Pattern.compile("^Mayor:\\s*(.+)$");
	static final Pattern MINISTER = Pattern.compile("^Minister:\\s*(.+)$");
	static final Pattern FORTUNE = Pattern.compile("^Mining Fortune:\\s*([\\d,.]+)$");
	/** A fortune reading older than this is not used for a pickup. */
	static final long FORTUNE_MAX_AGE_MS = 30_000;
	public static final String COLE = "Cole";

	static final class Interval {
		long start, end;
		State state;
		String mayor, minister, confirmedBy;
		boolean flask;
		final long[] units = new long[MaterialRegistry.size()];
		final double[] coins = new double[MaterialRegistry.size()];
		/** Per material: units picked up while a fortune reading was fresh, and the sum of units x fortune. */
		final long[] unitsWithFortune = new long[MaterialRegistry.size()];
		final double[] fortuneSum = new double[MaterialRegistry.size()];
		double fortuneMin = Double.MAX_VALUE, fortuneMax = 0;
	}

	private final List<Interval> intervals = new ArrayList<>();
	private Interval cur;
	private boolean running;
	private String mayor, minister;
	private boolean fiestaTextSeen;
	private double fortune = -1;
	private long fortuneAt = 0;
	private boolean flask;
	/** "Mayor:Cole" or "Minister:Cole" when the player confirmed the Fiesta for the current term, else "". */
	public String confirmedTerm = "";
	/**
	 * What Hypixel's public election data says about Mining Fiesta this term (3.42.0): TRUE / FALSE,
	 * or null while it has not been read for this term. Set by the client; tests leave it unknown.
	 */
	public java.util.function.Supplier<Boolean> electionSaysFiesta = () -> null;

	// ---- inputs ------------------------------------------------------------------------------------

	public void startSession(long now) {
		intervals.clear();
		cur = null;
		running = true;
		open(now);
	}

	public void endSession(long now) {
		if (cur != null) cur.end = now;
		running = false;
	}

	/** The tab list's text lines, any order. Called every couple of seconds. */
	public void onTab(List<String> lines, long now) {
		if (lines.isEmpty()) return;
		String newMayor = null, newMinister = null;
		boolean text = false;
		for (String raw : lines) {
			String line = raw.trim();
			Matcher m;
			if ((m = MAYOR.matcher(line)).matches()) newMayor = m.group(1).trim();
			else if ((m = MINISTER.matcher(line)).matches()) newMinister = m.group(1).trim();
			else if ((m = FORTUNE.matcher(line)).matches()) {
				try {
					fortune = Double.parseDouble(m.group(1).replace(",", ""));
					fortuneAt = now;
				} catch (NumberFormatException ignored) {
				}
			}
			if (line.contains("Mining Fiesta")) text = true;
		}
		if (newMayor != null) dev.tige.coaltracker.health.Health.hit("tab.mayor");
		mayor = newMayor;
		minister = newMinister;
		fiestaTextSeen = text;
		rotateIfChanged(now);
	}

	/** Manual flask switch (until the flask can be read from the game). */
	public void setFlask(boolean on, long now) {
		flask = on;
		rotateIfChanged(now);
	}

	public void onGain(Material m, long units, double coins, long now) {
		if (!running || cur == null || units <= 0) return;
		cur.units[m.index] += units;
		cur.coins[m.index] += coins;
		if (fortune > 0 && now - fortuneAt <= FORTUNE_MAX_AGE_MS) {
			cur.unitsWithFortune[m.index] += units;
			cur.fortuneSum[m.index] += units * fortune;
			cur.fortuneMin = Math.min(cur.fortuneMin, fortune);
			cur.fortuneMax = Math.max(cur.fortuneMax, fortune);
		}
	}

	// ---- state -------------------------------------------------------------------------------------

	/** "Mayor:Cole" / "Minister:Cole" when Cole holds an office right now, else "". */
	public String termKey() {
		if (COLE.equalsIgnoreCase(mayor)) return "Mayor:" + COLE;
		if (COLE.equalsIgnoreCase(minister)) return "Minister:" + COLE;
		return "";
	}

	/** True once both offices have been read and Cole holds neither. */
	public boolean coleGone() {
		return mayor != null && minister != null && termKey().isEmpty();
	}

	public State state() {
		if (!termKey().isEmpty()) {
			if (fiestaTextSeen || termKey().equals(confirmedTerm)) return State.FIESTA;
			Boolean data = electionSaysFiesta.get();
			if (data != null) return data ? State.FIESTA : State.NOT_FIESTA;
			return State.UNKNOWN;
		}
		return coleGone() ? State.NOT_FIESTA : State.UNKNOWN;
	}

	String confirmedBy() {
		if (state() != State.FIESTA) return null;
		if (fiestaTextSeen) return "tab";
		return termKey().equals(confirmedTerm) ? "user" : "election";
	}

	public boolean flask() {
		return flask;
	}

	public String mayor() {
		return mayor;
	}

	public String minister() {
		return minister;
	}

	/** Latest fortune reading, or -1 when there is no fresh one. */
	public double fortune(long now) {
		return fortune > 0 && now - fortuneAt <= FORTUNE_MAX_AGE_MS ? fortune : -1;
	}

	private void rotateIfChanged(long now) {
		if (!running) return;
		if (cur != null && cur.state == state() && cur.flask == flask && eq(cur.mayor, mayor) && eq(cur.minister, minister)) return;
		open(now);
	}

	private void open(long now) {
		if (cur != null) {
			cur.end = now;
			if (empty(cur) && cur.end - cur.start < 1000) intervals.remove(cur);
		}
		cur = new Interval();
		cur.start = now;
		cur.end = now;
		cur.state = state();
		cur.mayor = mayor;
		cur.minister = minister;
		cur.confirmedBy = confirmedBy();
		cur.flask = flask;
		intervals.add(cur);
	}

	private static boolean empty(Interval i) {
		for (long u : i.units) if (u != 0) return false;
		return true;
	}

	private static boolean eq(String a, String b) {
		return a == null ? b == null : a.equals(b);
	}

	// ---- output ------------------------------------------------------------------------------------

	/** The session file's "fiesta" object, or null if nothing was recorded. */
	public JsonObject toJson(long now, boolean withSummary) {
		if (intervals.isEmpty()) return null;
		if (running && cur != null) cur.end = now;
		JsonObject o = new JsonObject();
		o.addProperty("fiestaVersion", 1);
		JsonArray list = new JsonArray();
		double fiestaCoins = 0, flaskCoins = 0, fiestaUnits = 0, flaskUnits = 0;
		long fiestaMs = 0, flaskMs = 0, unknownMs = 0, unitsNoFortune = 0;
		for (Interval i : intervals) {
			JsonObject io = new JsonObject();
			io.addProperty("start", i.start);
			io.addProperty("end", i.end);
			io.addProperty("state", i.state.name());
			if (i.mayor != null) io.addProperty("mayor", i.mayor);
			if (i.minister != null) io.addProperty("minister", i.minister);
			if (i.confirmedBy != null) io.addProperty("confirmedBy", i.confirmedBy);
			io.addProperty("flask", i.flask);
			io.addProperty("flaskSource", "manual");
			if (i.fortuneMax > 0) {
				io.addProperty("fortuneMin", i.fortuneMin);
				io.addProperty("fortuneMax", i.fortuneMax);
			}
			JsonObject mats = new JsonObject();
			for (Material m : MaterialRegistry.ALL) {
				if (i.units[m.index] == 0) continue;
				JsonObject mo = new JsonObject();
				mo.addProperty("units", i.units[m.index]);
				mo.addProperty("coins", i.coins[m.index]);
				mo.addProperty("unitsWithFortune", i.unitsWithFortune[m.index]);
				mo.addProperty("fortuneSum", i.fortuneSum[m.index]);
				mats.add(m.key, mo);
				if (i.state == State.FIESTA) {
					unitsNoFortune += i.units[m.index] - i.unitsWithFortune[m.index];
					if (i.unitsWithFortune[m.index] > 0) {
						FiestaMath.Split s = FiestaMath.split(i.fortuneSum[m.index] / i.unitsWithFortune[m.index], true, i.flask);
						double price = i.coins[m.index] / i.units[m.index];
						fiestaUnits += i.unitsWithFortune[m.index] * s.fiestaShare();
						flaskUnits += i.unitsWithFortune[m.index] * s.flaskShare();
						fiestaCoins += i.unitsWithFortune[m.index] * s.fiestaShare() * price;
						flaskCoins += i.unitsWithFortune[m.index] * s.flaskShare() * price;
					}
				}
			}
			io.add("materials", mats);
			list.add(io);
			long ms = Math.max(0, i.end - i.start);
			if (i.state == State.FIESTA) {
				fiestaMs += ms;
				if (i.flask) flaskMs += ms;
			} else if (i.state == State.UNKNOWN) unknownMs += ms;
		}
		o.add("intervals", list);
		if (withSummary) {
			JsonObject s = new JsonObject();
			s.addProperty("methodVersion", FiestaMath.METHOD_VERSION);
			s.addProperty("method", "known fortune multiplier: Fiesta +25%, flask +25% (additive), from tab-list Mining Fortune");
			s.addProperty("estimated", true);
			s.addProperty("fiestaMs", fiestaMs);
			s.addProperty("flaskMs", flaskMs);
			s.addProperty("unknownMs", unknownMs);
			s.addProperty("fiestaBonusUnits", fiestaUnits);
			s.addProperty("flaskBonusUnits", flaskUnits);
			s.addProperty("fiestaBonusCoins", fiestaCoins);
			s.addProperty("flaskBonusCoins", flaskCoins);
			s.addProperty("unitsWithoutFortune", unitsNoFortune);
			o.add("summary", s);
		}
		return o;
	}

	/** This session's estimated bonus coins so far: {fiesta, flask}. */
	public double[] bonusCoins(long now) {
		JsonObject o = toJson(now, true);
		if (o == null) return new double[]{0, 0};
		JsonObject s = o.getAsJsonObject("summary");
		return new double[]{s.get("fiestaBonusCoins").getAsDouble(), s.get("flaskBonusCoins").getAsDouble()};
	}
}
