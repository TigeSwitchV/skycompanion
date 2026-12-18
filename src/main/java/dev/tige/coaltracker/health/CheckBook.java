package dev.tige.coaltracker.health;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The player's answers on the check list (4.0.0-beta.32, idea QA2). Pure state, no Minecraft classes, so it
 * can be unit tested. Saved as {@code config/coaltracker/checks.json}, which a thread reads from Tige's PC
 * to mark features "Verified in game" in FEATURE_STATUS.md:
 * <pre>{"formatVersion":1,"answers":{"&lt;check id&gt;":{"state":"works|broken|skip","reason":"Wrong number",
 *   "since":"&lt;the check's since when answered&gt;","version":"&lt;mod version when answered&gt;","at":ms}}}</pre>
 * Answers for checks this version does not list are kept as read, so an older or newer jar loses nothing.
 */
public final class CheckBook {
	public static final int FORMAT = 1;
	/** What can be wrong, picked after Broken. Saved as text; index 0 means not said. */
	public static final List<String> REASONS = List.of("Not said", "Nothing shows", "Wrong number", "Looks wrong", "Error or crash");

	public enum Answer {
		WORKS("works"), BROKEN("broken"), SKIP("skip");

		/** Saved in checks.json; never rename. */
		public final String key;

		Answer(String key) {
			this.key = key;
		}

		static Answer of(String key) {
			for (Answer a : values()) if (a.key.equals(key)) return a;
			return null;
		}
	}

	/** One answer. A copy is handed out; the book's own is only changed inside its lock. */
	public static final class Entry {
		public Answer answer;
		public String reason = "";
		/** The check's {@code since} when it was answered: a newer one means the feature changed since. */
		public String since = "";
		/** The mod version the player answered on. */
		public String version = "";
		public long at;

		Entry copy() {
			Entry e = new Entry();
			e.answer = answer; e.reason = reason; e.since = since; e.version = version; e.at = at;
			return e;
		}
	}

	/** Where a check stands for this player. */
	public enum Status {
		/** Never answered. */
		OPEN,
		/** Answered, but the feature changed since; counts as open. */
		CHANGED,
		WORKS, BROKEN, SKIPPED;

		/** Still to be checked (shown under "To check"). */
		public boolean open() {
			return this == OPEN || this == CHANGED;
		}
	}

	private final Map<String, Entry> entries = new LinkedHashMap<>();
	/** Answers for checks this version has no line for, kept untouched for other versions. */
	private final Map<String, JsonObject> foreign = new LinkedHashMap<>();
	private boolean dirty;

	/** Records an answer for the check as it is now ({@code since}); a new answer replaces the old one. */
	public synchronized void answer(String id, Answer answer, String since, String version, long now) {
		Entry e = new Entry();
		e.answer = answer;
		e.since = since == null ? "" : since;
		e.version = version == null ? "" : version;
		e.at = now;
		entries.put(id, e);
		foreign.remove(id);
		dirty = true;
	}

	/** What is wrong with a check answered Broken (one of {@link #REASONS}). Ignored for other answers. */
	public synchronized void reason(String id, String reason) {
		Entry e = entries.get(id);
		if (e == null || e.answer != Answer.BROKEN) return;
		String r = reason == null || reason.equals(REASONS.get(0)) ? "" : reason;
		if (r.equals(e.reason)) return;
		e.reason = r;
		dirty = true;
	}

	/** Takes the answer back, so the check is open again. */
	public synchronized void undo(String id) {
		if (entries.remove(id) != null | foreign.remove(id) != null) dirty = true;
	}

	/** A copy of the answer for a check, or null when it has none. */
	public synchronized Entry get(String id) {
		Entry e = entries.get(id);
		return e == null ? null : e.copy();
	}

	/** Where a check stands: open, changed since answered, or the answer. */
	public static Status status(String checkSince, Entry e) {
		if (e == null || e.answer == null) return Status.OPEN;
		if (!e.since.equals(checkSince)) return Status.CHANGED;
		return switch (e.answer) {
			case WORKS -> Status.WORKS;
			case BROKEN -> Status.BROKEN;
			case SKIP -> Status.SKIPPED;
		};
	}

	public synchronized Status status(Checks.Check c) {
		return status(c.since(), entries.get(c.id()));
	}

	/** True once after something changed, so the caller saves. */
	public synchronized boolean takeDirty() {
		boolean d = dirty;
		dirty = false;
		return d;
	}

	// ---- JSON ---------------------------------------------------------------------------------

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject as = new JsonObject();
		for (Map.Entry<String, JsonObject> f : foreign.entrySet()) as.add(f.getKey(), f.getValue());
		for (Map.Entry<String, Entry> me : entries.entrySet()) {
			Entry e = me.getValue();
			JsonObject o = new JsonObject();
			o.addProperty("state", e.answer.key);
			o.addProperty("reason", e.reason);
			o.addProperty("since", e.since);
			o.addProperty("version", e.version);
			o.addProperty("at", e.at);
			as.add(me.getKey(), o);
		}
		root.add("answers", as);
		return root.toString();
	}

	/**
	 * Reads saved answers. {@code known} says which check ids this version lists; the others are kept as
	 * they are. An answer given in this run before the file finished loading wins over the saved one.
	 */
	public synchronized void load(String json, Predicate<String> known) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		JsonElement asEl = root.get("answers");
		if (asEl == null || !asEl.isJsonObject()) return;
		for (Map.Entry<String, JsonElement> me : asEl.getAsJsonObject().entrySet()) {
			if (!me.getValue().isJsonObject()) continue;
			String id = me.getKey();
			JsonObject o = me.getValue().getAsJsonObject();
			if (!known.test(id)) {
				if (!entries.containsKey(id)) foreign.put(id, o);
				continue;
			}
			if (entries.containsKey(id)) continue;
			Answer a = Answer.of(str(o, "state"));
			if (a == null) {
				foreign.put(id, o); // a state a newer version added: keep it as it is
				continue;
			}
			Entry e = new Entry();
			e.answer = a;
			e.reason = str(o, "reason");
			e.since = str(o, "since");
			e.version = str(o, "version");
			e.at = num(o, "at");
			entries.put(id, e);
		}
	}

	private static long num(JsonObject o, String k) {
		JsonElement e = o.get(k);
		try {
			return e == null || e.isJsonNull() ? 0 : e.getAsLong();
		} catch (Exception x) {
			return 0;
		}
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? "" : e.getAsString();
	}
}
