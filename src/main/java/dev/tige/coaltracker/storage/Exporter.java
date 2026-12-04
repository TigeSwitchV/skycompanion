package dev.tige.coaltracker.storage;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import dev.tige.coaltracker.analytics.SessionSummary;
import dev.tige.coaltracker.data.Material;
import dev.tige.coaltracker.data.MaterialRegistry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/** Writes the session history out as CSV (for spreadsheets) or JSON (complete records). */
public final class Exporter {
	private Exporter() {}

	/** One line per session, oldest first, with a units column for every material that appears. */
	public static String csv(List<SessionSummary> sessions) {
		boolean[] used = new boolean[MaterialRegistry.size()];
		for (SessionSummary s : sessions) for (Material m : MaterialRegistry.ALL) if (s.units()[m.index] > 0) used[m.index] = true;
		StringBuilder sb = new StringBuilder("session,started_at,ended_at,active_seconds,coins,expenses,profit,coins_per_hour,price_mode");
		for (Material m : MaterialRegistry.ALL) if (used[m.index]) sb.append(',').append(m.key.toLowerCase(Locale.ROOT)).append("_units");
		sb.append('\n');
		for (int i = sessions.size() - 1; i >= 0; i--) {
			SessionSummary s = sessions.get(i);
			sb.append(s.id()).append(',')
					.append(s.startedAt() == 0 ? "" : Instant.ofEpochMilli(s.startedAt()).toString()).append(',')
					.append(s.endedAt() == 0 ? "" : Instant.ofEpochMilli(s.endedAt()).toString()).append(',')
					.append(s.activeMs() / 1000).append(',')
					.append(num(s.coins())).append(',').append(num(s.expenses())).append(',').append(num(s.profit())).append(',')
					.append(num(s.coinsPerHour())).append(',').append(s.priceMode().replace(',', ' '));
			for (Material m : MaterialRegistry.ALL) if (used[m.index]) sb.append(',').append(s.units()[m.index]);
			sb.append('\n');
		}
		return sb.toString();
	}

	private static String num(double v) {
		return String.format(Locale.ROOT, "%.2f", v);
	}

	/** Every session's full saved record, oldest first. */
	public static String json(List<SessionSummary> sessions) {
		JsonArray arr = new JsonArray();
		for (int i = sessions.size() - 1; i >= 0; i--) arr.add(sessions.get(i).raw());
		return new GsonBuilder().setPrettyPrinting().create().toJson(arr);
	}

	/** Writes the export file and returns where it went. Call on the background thread. */
	public static Path write(Path dir, String stamp, boolean asCsv, List<SessionSummary> sessions) throws java.io.IOException {
		Files.createDirectories(dir);
		Path file = dir.resolve("sessions-" + stamp + (asCsv ? ".csv" : ".json"));
		Files.writeString(file, asCsv ? csv(sessions) : json(sessions));
		return file;
	}
}
