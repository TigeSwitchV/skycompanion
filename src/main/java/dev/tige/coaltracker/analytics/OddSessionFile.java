package dev.tige.coaltracker.analytics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * config/coaltracker/session-flags.json (idea DS3): the odd sessions the player said are fine, so
 * they count again. Session files are never changed. <pre>{"formatVersion":1,"fine":["id",...]}</pre>
 */
public final class OddSessionFile {
	private static Path file;

	private OddSessionFile() {}

	public static void init(Path dataDir) {
		file = dataDir.resolve("session-flags.json");
		OddSessions.on = () -> Mod.cfg == null || Mod.cfg.oddSessions;
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) OddSessions.setFine(parse(Files.readString(file)));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable session-flags.json", e);
			}
		});
	}

	/** Marks a session as fine (counts again) or not (left out again), and saves. */
	public static void setFine(String id, boolean fine) {
		Set<String> s = new LinkedHashSet<>(OddSessions.fine());
		if (fine ? !s.add(id) : !s.remove(id)) return;
		OddSessions.setFine(s);
		if (file == null) return;
		String json = toJson(s);
		IoThread.run(() -> {
			try {
				dev.tige.coaltracker.core.SafeFiles.write(file, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save session-flags.json", e);
			}
		});
	}

	static Set<String> parse(String json) {
		Set<String> out = new LinkedHashSet<>();
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (o.has("fine") && o.get("fine").isJsonArray())
			for (JsonElement e : o.getAsJsonArray("fine")) if (e.isJsonPrimitive()) out.add(e.getAsString());
		return out;
	}

	static String toJson(Set<String> fine) {
		JsonObject o = new JsonObject();
		o.addProperty("formatVersion", 1);
		JsonArray a = new JsonArray();
		for (String id : fine) a.add(id);
		o.add("fine", a);
		return o.toString();
	}
}
