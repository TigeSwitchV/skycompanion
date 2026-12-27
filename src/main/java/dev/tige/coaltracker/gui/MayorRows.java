package dev.tige.coaltracker.gui;

import dev.tige.coaltracker.analytics.MayorRates;
import dev.tige.coaltracker.analytics.OddSessions;
import dev.tige.coaltracker.analytics.OreYield;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.analytics.SkillCompare;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;
import dev.tige.coaltracker.data.MiningMethod;
import dev.tige.coaltracker.mayor.Terms;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** "By mayor" on every skill's History page (idea A19). Draws {@link MayorRates}; calculates nothing itself. */
final class MayorRows {
	private MayorRows() {}

	/** Terms shown before "Show older terms" is clicked. */
	static final int SHORT = 6;
	/** Characters of names and perks that fit in the first column. */
	private static final int WHO_CHARS = 58;
	static boolean showAll = false;

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

	private static String stamp() {
		return Mod.HISTORY.version() + "#" + OddSessions.stamp() + "#" + Terms.stamp();
	}

	private static String fiestaKey = "";
	private static final Map<String, Terms.Fiesta> FIESTA = new HashMap<>();

	/** {@link MayorRates#fiesta} per saved session, kept until the history or the terms change (pages rebuild often). */
	static synchronized Terms.Fiesta fiesta(SessionSummary s) {
		String k = stamp();
		if (!k.equals(fiestaKey)) {
			FIESTA.clear();
			fiestaKey = k;
		}
		return FIESTA.computeIfAbsent(s.id(), id -> MayorRates.fiesta(s));
	}

	private static String tableKey = "";
	private static MayorRates.Table table;

	private static MayorRates.Table table(Activity a, MiningMethod method) {
		String k = stamp() + "#" + a + "#" + method;
		if (table == null || !k.equals(tableKey)) {
			table = MayorRates.table(Mod.HISTORY.sessionsOf(a), a, method, s -> OddSessions.left(s.id()));
			tableKey = k;
		}
		return table;
	}

	/** The block for one skill; {@code method} is the mining method picked on the page, null = all. */
	static List<Row> block(Activity a, MiningMethod method) {
		List<Row> rows = new ArrayList<>();
		MayorRates.Table t = table(a, method);
		if (t.terms().isEmpty()) return rows;
		boolean mining = a == Activity.MINING;
		String own = mining ? OreYield.itemName(t.method()) + "/block" : SkillCompare.mainLabel(a);
		rows.add(new Row.Gap());
		rows.add(new Row.Title("By mayor" + (mining ? " (" + t.method().label + " sessions)" : "")));
		float[] cols = {0.65f, 0.75f, 0.87f, 1f};
		rows.add(new Row.Table(new String[]{"In office", "Sessions", "Time", "Coins/hr", own}, cols, true));
		List<MayorRates.TermRow> terms = t.terms();
		int n = showAll ? terms.size() : Math.min(SHORT, terms.size());
		boolean unknown = false;
		for (int i = 0; i < n; i++) {
			MayorRates.TermRow r = terms.get(i);
			unknown |= r.term() == null;
			String day = Instant.ofEpochMilli(r.start()).atZone(ZoneId.systemDefault()).format(DAY);
			List<String> perks = r.term() == null ? List.of() : r.term().perksFor(a.name());
			String names = r.term() == null ? "not recorded" : r.term().names();
			String who = "§7" + day + "  " + (r.term() == null ? "§7" : "§f") + names + perkText(perks, WHO_CHARS - names.length());
			rows.add(line(who, r.sum(), a, cols));
		}
		if (terms.size() > SHORT) rows.add(new Row.Pick(new String[]{showAll ? "§7Show only the newest " + SHORT + " terms" : "§7Show " + (terms.size() - SHORT) + " older terms", "", "", "", ""},
				cols, false, () -> showAll = !showAll));
		if (mining && t.fiesta().containsKey(Terms.Fiesta.ON)) {
			rows.add(new Row.Table(new String[]{"Mining Fiesta", "Sessions", "Time", "Coins/hr", own}, cols, true));
			String[] names = {"On", "Off", "§7Can't tell"};
			for (Terms.Fiesta f : Terms.Fiesta.values()) {
				MayorRates.Sum s = t.fiesta().get(f);
				if (s != null) rows.add(line(names[f.ordinal()], s, a, cols));
			}
		}
		rows.add(new Row.Note("Green = a perk in office that helps this skill. A session counts for the term it started in, at the prices of its day. Odd sessions are left out."
				+ (unknown ? " Not recorded: the mod wasn't running on SkyBlock that term." : ""), Theme.MUTED));
		if (mining) rows.add(new Row.Note(own + " is what one ore block gave you, so price and speed don't change it. Your averages and goal times still use every mayor.", Theme.MUTED));
		return rows;
	}

	/** As many of the perks as fit before the Sessions column, then "+2" for the rest. */
	static String perkText(List<String> perks, int chars) {
		StringBuilder b = new StringBuilder();
		int n = 0;
		for (String p : perks) {
			if (n > 0 && b.length() + p.length() + 2 > chars) break;
			b.append(n == 0 ? " §a" : ", ").append(p);
			n++;
		}
		return n < perks.size() ? b + " +" + (perks.size() - n) : b.toString();
	}

	private static Row line(String who, MayorRates.Sum s, Activity a, float[] cols) {
		String own = a != Activity.MINING ? "§b" + TextUtil.fmt(s.mainPerHour()) : Double.isNaN(s.perBlock()) ? "§7-" : "§b" + perBlock(s.perBlock());
		return new Row.Table(new String[]{who, String.valueOf(s.sessions().size()), TextUtil.time(s.activeMs()), "§6" + TextUtil.fmt(s.coinsPerHour()), own}, cols, false)
				.from(Sources.average("Coins/hr: all coins ÷ all active time of these sessions.", s.sessions()));
	}

	static String perBlock(double v) {
		return v >= 100 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
	}
}
