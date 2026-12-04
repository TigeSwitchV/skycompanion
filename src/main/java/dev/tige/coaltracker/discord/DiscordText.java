package dev.tige.coaltracker.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.tige.coaltracker.analytics.Analytics;
import dev.tige.coaltracker.analytics.Recap;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.data.Activity;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Discord summary (idea A3, 3.35.0, decisions DS1 to DS8): turns the session recap and a weekly
 * summary into Discord webhook messages. Pure: no Minecraft classes, no network, so it is tested.
 * Nothing here goes to Hypixel; the runtime posts the result to the webhook Tige set up.
 */
public final class DiscordText {
	private DiscordText() {}

	/** Only real Discord webhook links are accepted (DS5), so the mod never posts anywhere else. */
	private static final Pattern WEBHOOK = Pattern.compile(
			"^https://(?:(?:canary|ptb)\\.)?(?:discord|discordapp)\\.com/api/(?:v\\d+/)?webhooks/\\d{5,25}/[A-Za-z0-9_\\-]{20,120}$");

	public static final int COLOR_MINING = 0xF5A524;
	public static final int COLOR_FISHING = 0x3B9EFF;
	public static final int COLOR_FORAGING = 0x4CC38A;
	public static final int COLOR_SLAYER = 0xD64545;
	public static final int COLOR_DUNGEONS = 0x8A5CD6;
	public static final int COLOR_DIANA = 0xE0B040;
	public static final int COLOR_WEEK = 0x9B7BFF;
	public static final int COLOR_BEST = 0xFFD54A;

	/** Who posted it: each part may be null (unknown or switched off). */
	public record Footer(String ign, String profile, String pc) {
		String text() {
			List<String> parts = new ArrayList<>();
			if (ign != null && !ign.isBlank() && !validIgn(ign)) parts.add(ign); // a real name is shown with its head instead
			if (profile != null && !profile.isBlank()) parts.add("Profile " + profile);
			if (pc != null && !pc.isBlank()) parts.add("PC " + pc);
			parts.add("SkyCompanion");
			return String.join(" · ", parts);
		}
	}

	public static boolean validWebhook(String url) {
		return url != null && WEBHOOK.matcher(url.trim()).matches();
	}

	/** The link with its secret token hidden, for chat and the settings page. */
	public static String masked(String url) {
		if (url == null || url.isBlank()) return "not set";
		String u = url.trim();
		int slash = u.lastIndexOf('/');
		if (slash < 0 || slash + 1 >= u.length()) return "set";
		String tok = u.substring(slash + 1);
		return "…/webhooks/…/" + tok.substring(0, Math.min(4, tok.length())) + "••••";
	}

	/** Recap text without Minecraft colour codes, with Discord markdown characters escaped. */
	public static String plain(String line) {
		String s = TextUtil.strip(line);
		StringBuilder b = new StringBuilder(s.length());
		for (char c : s.toCharArray()) {
			if ("\\*_~`|>#".indexOf(c) >= 0) b.append('\\');
			b.append(c);
		}
		return b.toString().replace("@", "@​"); // never a mention, even if a name has an @
	}

	public static int color(Activity a) {
		return switch (a) {
			case MINING -> COLOR_MINING;
			case FISHING -> COLOR_FISHING;
			case FORAGING -> COLOR_FORAGING;
			case SLAYER -> COLOR_SLAYER;
			case DUNGEONS -> COLOR_DUNGEONS;
			case DIANA -> COLOR_DIANA;
		};
	}

	/**
	 * Is this session the best coins/hr so far (DS4)? Mining compares with the same mining method, other
	 * activities with the same activity, like the recap's average. Needs a session it beat, and enough
	 * time to count as a record ({@link Analytics#MIN_RECORD_MS}).
	 */
	public static boolean newBest(SessionSummary s, List<SessionSummary> history) {
		if (s.activeMs() < Analytics.MIN_RECORD_MS || s.coinsPerHour() <= 0) return false;
		boolean beatOne = false;
		for (SessionSummary h : history) {
			if (h.id().equals(s.id()) || h.inProgress() || h.activity() != s.activity()) continue;
			if (s.activity() == Activity.MINING && h.method() != s.method()) continue;
			if (h.activeMs() < Analytics.MIN_RECORD_MS) continue;
			if (h.coinsPerHour() >= s.coinsPerHour()) return false;
			beatOne = true;
		}
		return beatOne;
	}

	/** Emoji before the activity name in titles and weekly fields. */
	public static String icon(Activity a) {
		return switch (a) {
			case MINING -> "⛏️";
			case FISHING -> "🎣";
			case FORAGING -> "🪓";
			case SLAYER -> "⚔️";
			case DUNGEONS -> "🏰";
			case DIANA -> "🏺";
		};
	}

	/** Duration as "2h 05m" / "14m". */
	public static String dur(long ms) {
		long m = Math.max(0, ms) / 60_000;
		return m >= 60 ? (m / 60) + "h " + String.format(Locale.ROOT, "%02dm", m % 60) : m + "m";
	}

	/** Ten-step progress bar for a goal: ▰▰▰▰▰▰▱▱▱▱ 62%. */
	public static String bar(double fraction) {
		double f = Math.max(0, Math.min(1, fraction));
		int full = (int) Math.round(f * 10);
		return "▰".repeat(full) + "▱".repeat(10 - full) + String.format(Locale.ROOT, " %.0f%%", f * 100);
	}

	/** Only real Minecraft names get a head picture (it goes into a URL). */
	static boolean validIgn(String ign) {
		return ign != null && ign.matches("[A-Za-z0-9_]{1,16}");
	}

	/** Change in % against the average, or null when there is no average to compare with. */
	public static Double vsAverage(SessionSummary s, double averagePerHour) {
		if (averagePerHour <= 0 || s.activeMs() < 10_000) return null;
		return (s.coinsPerHour() / averagePerHour - 1) * 100;
	}

	/**
	 * The webhook message for one finished session (3.61.0 look, DS9 to DS14): numbers in an inline grid,
	 * colour strip by how it went against your average, goals as bars, the rest of the recap as "More",
	 * and the chart picture ({@code attachment://chart.png}) when {@code withChart}.
	 */
	public static JsonObject sessionMessage(SessionSummary s, List<String> recapLines, double averagePerHour,
			List<Recap.GoalLine> goals, boolean newBest, Footer footer, boolean withChart) {
		Activity a = s.activity();
		String title = icon(a) + " " + a.label + " session" + (a == Activity.MINING ? " · " + plain(s.method().label) : "") + " · " + plain(s.when());
		Double pct = vsAverage(s, averagePerHour);
		int color = newBest ? COLOR_BEST : pct == null ? color(a) : pct >= 0 ? COLOR_UP : COLOR_DOWN;

		JsonArray fields = new JsonArray();
		field(fields, "💰 Coins", TextUtil.fmt(s.coins()), true);
		field(fields, "📈 Coins/hr", s.activeMs() >= 10_000 ? TextUtil.fmt(s.coinsPerHour()) : "–", true);
		field(fields, "📊 vs average", pct == null ? "first one" : String.format(Locale.ROOT, "%s%.0f%%", pct >= 0 ? "+" : "", pct), true);
		field(fields, "🕒 Time", dur(s.activeMs()), true);
		if (a == Activity.MINING) {
			Double eff = Recap.efficiencyPercent(s.raw());
			if (eff != null) field(fields, "⚡ Efficiency", String.format(Locale.ROOT, "%.0f%%", eff), true);
			if (s.endedAt() > s.startedAt()) field(fields, "⏳ Uptime", String.format(Locale.ROOT, "%.0f%%", s.uptime() * 100), true);
			double cw = Recap.coleweightGained(s.raw());
			if (cw > 0) field(fields, "🏋️ Coleweight", String.format(Locale.ROOT, "+%.2f", cw), true);
		}

		List<dev.tige.coaltracker.data.Material> top = Recap.topDrops(s, 3);
		if (!top.isEmpty()) {
			StringBuilder d = new StringBuilder();
			for (var m : top)
				d.append("**").append(plain(m.label)).append("** ").append(TextUtil.fmt(s.units()[m.index]))
						.append(" · ").append(TextUtil.fmt(s.coinsByMaterial()[m.index])).append(" coins\n");
			field(fields, "🎁 Top drops", d.toString().trim(), false);
		}
		double best = Recap.bestStretch(s);
		if (best > 0 && a == Activity.MINING) field(fields, "🔥 Best 2 min", TextUtil.fmt(best) + "/hr", true);

		if (goals != null && !goals.isEmpty()) {
			StringBuilder d = new StringBuilder();
			for (Recap.GoalLine gl : goals) {
				d.append("**").append(TextUtil.fmt(gl.target())).append(' ').append(plain(gl.label())).append("** +").append(TextUtil.fmt(gl.gained()));
				if (gl.fractionNow() != null) d.append('\n').append(bar(gl.fractionNow()));
				d.append('\n');
			}
			field(fields, "🎯 Goals", d.toString().trim(), false);
		}

		// The rest of the recap (ability use, buffs, sea creatures, bosses, luck...) as plain lines.
		StringBuilder more = new StringBuilder();
		for (int i = 1; i < recapLines.size(); i++) {
			String l = TextUtil.strip(recapLines.get(i));
			if (l.startsWith("Coins ") || l.startsWith("Top drops") || l.startsWith("Goal ") || l.startsWith("Best 2 min")) continue;
			if (a == Activity.MINING && l.startsWith("Mining ")) continue; // already in the grid
			more.append(bold(plain(recapLines.get(i)))).append('\n');
		}
		if (more.length() > 0) field(fields, "More", cut(more.toString().trim(), 1000), false);

		String desc = newBest ? "🏆 **New best coins/hr" + (a == Activity.MINING ? " for " + plain(s.method().label) : "") + "!**" : "";
		JsonObject msg = message(title, desc, color, footer, s.endedAt() > 0 ? s.endedAt() : s.startedAt());
		JsonObject embed = msg.getAsJsonArray("embeds").get(0).getAsJsonObject();
		embed.add("fields", fields);
		decorate(embed, footer, withChart);
		return msg;
	}

	/** Player head as the author line (DS13) and the chart picture. */
	private static void decorate(JsonObject embed, Footer footer, boolean withChart) {
		if (footer != null && validIgn(footer.ign())) {
			JsonObject author = new JsonObject();
			author.addProperty("name", footer.ign());
			author.addProperty("icon_url", "https://mc-heads.net/avatar/" + footer.ign() + "/64");
			embed.add("author", author);
		}
		if (withChart) {
			JsonObject img = new JsonObject();
			img.addProperty("url", "attachment://" + CHART_FILE);
			embed.add("image", img);
		}
	}

	private static void field(JsonArray fields, String name, String value, boolean inline) {
		if (fields.size() >= 25) return;
		JsonObject f = new JsonObject();
		f.addProperty("name", cut(name, 250));
		f.addProperty("value", value == null || value.isBlank() ? "–" : cut(value, 1020));
		f.addProperty("inline", inline);
		fields.add(f);
	}

	public static final String CHART_FILE = "chart.png";
	public static final int COLOR_UP = 0x4CC38A;
	public static final int COLOR_DOWN = 0xE0605E;

	/** Pie slices for the session chart: the top 2 drops by coins, the rest as Misc (like the HUD). */
	public static List<DiscordChart.Slice> slices(SessionSummary s) {
		List<DiscordChart.Slice> out = new ArrayList<>();
		List<dev.tige.coaltracker.data.Material> top = Recap.topDrops(s, 2);
		double shown = 0, all = 0;
		for (var m : dev.tige.coaltracker.data.MaterialRegistry.ALL) all += Math.max(0, s.coinsByMaterial()[m.index]);
		java.awt.Color[] cs = {DiscordChart.ACCENT, DiscordChart.BLUE};
		for (int i = 0; i < top.size(); i++) {
			double v = Math.max(0, s.coinsByMaterial()[top.get(i).index]);
			if (v <= 0) continue;
			out.add(new DiscordChart.Slice(top.get(i).label, v, cs[i]));
			shown += v;
		}
		if (all - shown > all * 0.001) out.add(new DiscordChart.Slice("Misc", all - shown, DiscordChart.MISC));
		return out;
	}

	/** The session chart picture, or null when the session has no timeline to draw. */
	public static byte[] sessionChart(SessionSummary s, double averagePerHour) {
		double[] rate = Analytics.downsample(Analytics.rateSeries(s.sampleTimes(), s.sampleCoins()), 240);
		if (rate.length < 2 && slices(s).isEmpty()) return null;
		long span = s.sampleTimes().length > 0 ? s.sampleTimes()[s.sampleTimes().length - 1] : s.activeMs();
		return DiscordChart.session("Coins/hr over the session", rate, span > 0 ? span : s.activeMs(), averagePerHour, slices(s));
	}

	/** Makes the first word of a recap line ("Coins", "Top drops"...) bold, the way the chat recap colours it. */
	static String bold(String line) {
		String[] known = {"Top drops", "Best 2 min", "Bonus drops", "Rare drops", "Coins", "Mining", "Fishing", "Foraging", "Slayer", "Bosses", "Dungeons", "Runs", "Best run", "Profit", "Goal", "Ability", "Buffs", "Events", "Luck", "Fishing luck", "Sky Mall"};
		for (String k : known) {
			if (line.startsWith(k + " ")) return "**" + k + "**" + line.substring(k.length());
		}
		return line;
	}

	/** Monday 00:00 of the week holding {@code t}, in the PC's time zone (weeks start on Monday, like the Weekly page). */
	public static long weekStart(long t, ZoneId zone) {
		return ZonedDateTime.ofInstant(Instant.ofEpochMilli(t), zone).toLocalDate()
				.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli();
	}

	/** The Monday before {@code weekStart} (DST safe). */
	public static long previousWeek(long weekStart, ZoneId zone) {
		return ZonedDateTime.ofInstant(Instant.ofEpochMilli(weekStart), zone).minusWeeks(1).toInstant().toEpochMilli();
	}

	/** Totals for one activity over a week. */
	public record Totals(int sessions, long activeMs, double coins) {
		double perHour() {
			return activeMs <= 0 ? 0 : coins / (activeMs / 3_600_000.0);
		}
	}

	/** Totals per activity for sessions that started in [from, to). In-progress sessions are skipped. */
	public static Map<Activity, Totals> totals(List<SessionSummary> sessions, long from, long to) {
		Map<Activity, Totals> out = new EnumMap<>(Activity.class);
		for (SessionSummary s : sessions) {
			if (s.inProgress() || s.startedAt() < from || s.startedAt() >= to || s.activeMs() < 10_000) continue;
			Totals t = out.getOrDefault(s.activity(), new Totals(0, 0, 0));
			out.put(s.activity(), new Totals(t.sessions() + 1, t.activeMs() + s.activeMs(), t.coins() + s.coins()));
		}
		return out;
	}

	/** Per-day numbers for the weekly chart: coins per activity, and coins/hr per day (NaN = not played). */
	public record WeekDays(Map<Activity, double[]> coins, double[] perHour) {}

	public static WeekDays days(List<SessionSummary> sessions, long weekStart, ZoneId zone) {
		Map<Activity, double[]> coins = new EnumMap<>(Activity.class);
		double[] dayCoins = new double[7];
		long[] dayMs = new long[7];
		ZonedDateTime start = ZonedDateTime.ofInstant(Instant.ofEpochMilli(weekStart), zone);
		long end = start.plusWeeks(1).toInstant().toEpochMilli();
		for (SessionSummary s : sessions) {
			if (s.inProgress() || s.startedAt() < weekStart || s.startedAt() >= end || s.activeMs() < 10_000) continue;
			int day = (int) java.time.temporal.ChronoUnit.DAYS.between(start.toLocalDate(),
					ZonedDateTime.ofInstant(Instant.ofEpochMilli(s.startedAt()), zone).toLocalDate());
			if (day < 0 || day > 6) continue;
			coins.computeIfAbsent(s.activity(), k -> new double[7])[day] += s.coins();
			dayCoins[day] += s.coins();
			dayMs[day] += s.activeMs();
		}
		double[] ph = new double[7];
		for (int i = 0; i < 7; i++) ph[i] = dayMs[i] <= 0 ? Double.NaN : dayCoins[i] / (dayMs[i] / 3_600_000.0);
		return new WeekDays(coins, ph);
	}

	private static java.awt.Color awt(Activity a) {
		return new java.awt.Color(a == Activity.MINING ? 0xFFB02E : color(a));
	}

	/** The weekly chart picture for the week starting {@code weekStart}. */
	public static byte[] weeklyChart(List<SessionSummary> sessions, long weekStart, ZoneId zone) {
		WeekDays now = days(sessions, weekStart, zone);
		WeekDays before = days(sessions, previousWeek(weekStart, zone), zone);
		List<DiscordChart.DayBars> bars = new ArrayList<>();
		for (var e : now.coins().entrySet()) bars.add(new DiscordChart.DayBars(e.getKey().label, e.getValue(), awt(e.getKey())));
		return DiscordChart.weekly(bars, now.perHour(), before.perHour());
	}

	/**
	 * The weekly summary for the week starting {@code weekStart} (DS6, look of 3.61.0), or null when
	 * nothing was played that week on this PC. Compares coins/hr with the week before.
	 */
	public static JsonObject weeklyMessage(List<SessionSummary> sessions, long weekStart, ZoneId zone, Footer footer, boolean withChart) {
		long end = ZonedDateTime.ofInstant(Instant.ofEpochMilli(weekStart), zone).plusWeeks(1).toInstant().toEpochMilli();
		long prev = previousWeek(weekStart, zone);
		Map<Activity, Totals> week = totals(sessions, weekStart, end);
		if (week.isEmpty()) return null;
		Map<Activity, Totals> before = totals(sessions, prev, weekStart);

		DateTimeFormatter day = DateTimeFormatter.ofPattern("MMM d", Locale.ROOT).withZone(zone);
		String title = "📅 Weekly summary · " + day.format(Instant.ofEpochMilli(weekStart)) + " – " + day.format(Instant.ofEpochMilli(end - 1));

		int n = 0;
		long ms = 0;
		double coins = 0, prevCoins = 0;
		for (Totals t : week.values()) {
			n += t.sessions();
			ms += t.activeMs();
			coins += t.coins();
		}
		for (Totals t : before.values()) prevCoins += t.coins();
		JsonArray fields = new JsonArray();
		String vs = prevCoins > 0 ? String.format(Locale.ROOT, "\n%s%.0f%% vs last week", coins >= prevCoins ? "+" : "", (coins / prevCoins - 1) * 100) : "";
		field(fields, "💰 Total coins", TextUtil.fmt(coins) + vs, true);
		field(fields, "🕒 Time played", dur(ms), true);
		field(fields, "🗂️ Sessions", String.valueOf(n), true);
		boolean up = prevCoins <= 0 || coins >= prevCoins;
		for (Activity a : Activity.values()) {
			Totals t = week.get(a);
			if (t == null) continue;
			StringBuilder v = new StringBuilder();
			v.append(TextUtil.fmt(t.coins())).append(" · ").append(dur(t.activeMs())).append('\n').append(TextUtil.fmt(t.perHour())).append("/hr");
			Totals b = before.get(a);
			if (b != null && b.perHour() > 0 && t.activeMs() > 0) {
				double pct = (t.perHour() / b.perHour() - 1) * 100;
				v.append(String.format(Locale.ROOT, " (%s%.0f%%)", pct >= 0 ? "+" : "", pct));
			}
			field(fields, icon(a) + " " + a.label, v.toString(), true);
		}
		SessionSummary best = null;
		for (SessionSummary s : sessions) {
			if (s.inProgress() || s.startedAt() < weekStart || s.startedAt() >= end || s.activeMs() < Analytics.MIN_RECORD_MS) continue;
			if (best == null || s.coinsPerHour() > best.coinsPerHour()) best = s;
		}
		if (best != null) {
			field(fields, "🏆 Best session", plain(best.when()) + " · " + (best.activity() == Activity.MINING ? plain(best.method().label) : best.activity().label)
					+ " · " + TextUtil.fmt(best.coinsPerHour()) + "/hr", false);
		}
		JsonObject msg = message(title, "", up ? COLOR_WEEK : COLOR_DOWN, footer, end - 1);
		JsonObject embed = msg.getAsJsonArray("embeds").get(0).getAsJsonObject();
		embed.add("fields", fields);
		decorate(embed, footer, withChart);
		return msg;
	}

	static JsonObject message(String title, String description, int color, Footer footer, long when) {
		JsonObject embed = new JsonObject();
		embed.addProperty("title", cut(title, 250));
		if (description != null && !description.isBlank()) embed.addProperty("description", cut(description, 4000));
		embed.addProperty("color", color);
		JsonObject f = new JsonObject();
		f.addProperty("text", cut(footer == null ? "SkyCompanion" : footer.text(), 2000));
		embed.add("footer", f);
		if (when > 0) embed.addProperty("timestamp", Instant.ofEpochMilli(when).toString());
		JsonArray embeds = new JsonArray();
		embeds.add(embed);
		JsonObject msg = new JsonObject();
		msg.addProperty("username", "SkyCompanion");
		msg.add("embeds", embeds);
		JsonObject allowed = new JsonObject(); // DS4: never pings anyone
		allowed.add("parse", new JsonArray());
		msg.add("allowed_mentions", allowed);
		return msg;
	}

	/** Adds "· sent late" to the footer of a message that waited for the next game start (DS3). */
	public static JsonObject markedLate(JsonObject msg) {
		JsonObject copy = msg.deepCopy();
		try {
			JsonObject f = copy.getAsJsonArray("embeds").get(0).getAsJsonObject().getAsJsonObject("footer");
			String t = f.get("text").getAsString();
			if (!t.endsWith("sent late")) f.addProperty("text", t + " · sent late");
		} catch (Exception ignored) {
			// leave it as it is
		}
		return copy;
	}

	private static String cut(String s, int max) {
		return s.length() <= max ? s : s.substring(0, max - 1) + "…";
	}
}
