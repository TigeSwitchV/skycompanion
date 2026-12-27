package dev.tige.coaltracker.dailies;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What is done today, per SkyBlock profile (3.7.0, idea G20). Pure: fed readings with wall-clock
 * times, no game classes. Saved as {@code dailies.json}:
 * <pre>{"formatVersion":1,"profiles":{"&lt;id&gt;":{"marks":{"COMM_CH":{"day":"2026-11-23","done":true,"detail":"","at":0,"manual":false}},
 * "forge":{"readAt":0,"slots":[{"n":1,"item":"Refined Diamond","empty":false,"ready":false,"endAt":0}]}}}}</pre>
 * A mark counts only on the Hypixel day it was made; the next day everything is open again.
 */
public final class DailyBook {
	public static final int FORMAT = 1;
	public static final String NO_PROFILE = "unknown";

	public enum Daily {
		COMM_CH("Crystal Hollows commission", "CH commission"),
		COMM_DM("Dwarven Mines commission", "Dwarven commission"),
		COMM_GT("Glacite Tunnels commission", "Glacite commission"),
		FORGE("Forge slots", "forge"),
		QUESTS("Crimson Isle faction quests", "faction quests"),
		EXPERIMENTS("Experimentation Table", "experiments");

		public final String label, shortLabel;

		Daily(String label, String shortLabel) {
			this.label = label;
			this.shortLabel = shortLabel;
		}

		public static Daily commission(DailyText.Island i) {
			return switch (i) {
				case CRYSTAL_HOLLOWS -> COMM_CH;
				case DWARVEN_MINES -> COMM_DM;
				case GLACITE_TUNNELS -> COMM_GT;
			};
		}

		/** Ticked only by hand until a capture shows Hypixel's text for it. */
		public boolean manualOnly() { return this == EXPERIMENTS; }
	}

	public record Mark(String day, boolean done, String detail, long at, boolean manual) {}

	/** A forge slot as last read: endAt = when it is ready (0 = unknown), for slots still working. */
	public record Slot(int n, String item, boolean empty, boolean ready, long endAt) {}

	/** One line of the checklist, worked out for a moment. */
	public record Status(Daily daily, boolean done, boolean seen, String detail, boolean manual) {}

	private static final class Profile {
		final Map<Daily, Mark> marks = new EnumMap<>(Daily.class);
		List<Slot> forge;
		long forgeReadAt;
	}

	private final Map<String, Profile> profiles = new LinkedHashMap<>();
	private long version;

	private static String p(String profile) {
		return profile == null || profile.isEmpty() ? NO_PROFILE : profile;
	}

	private Profile prof(String profile) {
		return profiles.computeIfAbsent(p(profile), k -> new Profile());
	}

	public synchronized long version() { return version; }

	// ---- readings ------------------------------------------------------------------------------------

	/** Sets a mark for today. Returns true if it changed what is shown (so the file should be saved). */
	public synchronized boolean mark(String profile, Daily d, boolean done, String detail, boolean manual, long now) {
		Profile pr = prof(profile);
		String day = DailyText.day(now).toString();
		Mark old = pr.marks.get(d);
		String det = detail == null ? "" : detail;
		if (old != null && old.day().equals(day) && old.done() == done && old.detail().equals(det) && old.manual() == manual) return false;
		// A hand tick for today is not undone by a reading that has nothing new to say (e.g. a menu read again).
		pr.marks.put(d, new Mark(day, done, det, now, manual));
		version++;
		return true;
	}

	/** The Commissions menu: per island, true = daily bonus still listed (open), false = done today. */
	public synchronized boolean onCommissions(String profile, Map<DailyText.Island, Boolean> bonus, long now) {
		boolean changed = false;
		for (Map.Entry<DailyText.Island, Boolean> e : bonus.entrySet()) {
			boolean open = e.getValue();
			changed |= mark(profile, Daily.commission(e.getKey()), !open, open ? "bonus still listed" : "bonus claimed", false, now);
		}
		return changed;
	}

	public synchronized boolean onQuests(String profile, DailyText.Quests q, long now) {
		boolean done = q.open() == 0;
		String detail = done ? (q.done() > 0 ? "all " + q.done() + " done" : "none open") : q.open() + (q.done() > 0 ? " of " + (q.open() + q.done()) : "") + " left";
		return mark(profile, Daily.QUESTS, done, detail, false, now);
	}

	public synchronized boolean onForge(String profile, List<DailyText.ForgeSlot> slots, long now) {
		List<Slot> next = new ArrayList<>();
		for (DailyText.ForgeSlot s : slots)
			next.add(new Slot(s.number(), s.item(), s.empty(), s.ready(), s.msLeft() > 0 ? now + s.msLeft() : 0));
		Profile pr = prof(profile);
		boolean changed = pr.forge == null || !sameSlots(pr.forge, next);
		// Keep the earlier end time when the slot is the same item: the tab list rounds to minutes.
		if (pr.forge != null) {
			for (int i = 0; i < next.size(); i++) {
				Slot n = next.get(i);
				for (Slot o : pr.forge) {
					if (o.n() == n.n() && !n.empty() && !n.ready() && o.item() != null && o.item().equals(n.item()) && o.endAt() > 0 && n.endAt() > 0
							&& Math.abs(o.endAt() - n.endAt()) < 120_000) next.set(i, o);
				}
			}
		}
		pr.forge = next;
		pr.forgeReadAt = now;
		if (changed) version++;
		return changed;
	}

	private static boolean sameSlots(List<Slot> a, List<Slot> b) {
		if (a.size() != b.size()) return false;
		for (int i = 0; i < a.size(); i++) {
			Slot x = a.get(i), y = b.get(i);
			if (x.n() != y.n() || x.empty() != y.empty() || x.ready() != y.ready() || !java.util.Objects.equals(x.item(), y.item())) return false;
		}
		return true;
	}

	/** Hand tick or untick for today (the dashboard row or the command). */
	public synchronized boolean toggle(String profile, Daily d, long now) {
		Status s = status(profile, d, now);
		return mark(profile, d, !s.done(), s.done() ? "unticked by hand" : "ticked by hand", true, now);
	}

	// ---- the checklist ---------------------------------------------------------------------------

	public synchronized Status status(String profile, Daily d, long now) {
		Profile pr = profiles.get(p(profile));
		if (d == Daily.FORGE) return forgeStatus(pr, now);
		Mark m = pr == null ? null : pr.marks.get(d);
		String today = DailyText.day(now).toString();
		if (m == null || !m.day().equals(today)) return new Status(d, false, false, "not seen today", false);
		return new Status(d, m.done(), true, m.detail(), m.manual());
	}

	private static Status forgeStatus(Profile pr, long now) {
		if (pr != null) {
			Mark m = pr.marks.get(Daily.FORGE);
			// A hand tick on the forge holds until the tab list shows something newer.
			if (m != null && m.manual() && m.day().equals(DailyText.day(now).toString()) && m.at() >= pr.forgeReadAt)
				return new Status(Daily.FORGE, m.done(), true, m.detail(), true);
		}
		if (pr == null || pr.forge == null) return new Status(Daily.FORGE, false, false, "not seen yet (needs the Forges tab widget)", false);
		if (pr.forge.isEmpty()) return new Status(Daily.FORGE, false, true, "no slots listed", false);
		int empty = 0, ready = 0, busy = 0;
		long next = Long.MAX_VALUE;
		for (Slot s : pr.forge) {
			if (s.empty()) empty++;
			else if (s.ready() || (s.endAt() > 0 && s.endAt() <= now)) ready++;
			else {
				busy++;
				if (s.endAt() > 0) next = Math.min(next, s.endAt());
			}
		}
		if (empty == 0 && ready == 0) {
			String when = next == Long.MAX_VALUE ? "" : ", next ready in " + DailyBook.shortTime(next - now);
			return new Status(Daily.FORGE, true, true, "all " + busy + " busy" + when, false);
		}
		List<String> parts = new ArrayList<>();
		if (ready > 0) parts.add(ready + " ready");
		if (empty > 0) parts.add(empty + " empty");
		return new Status(Daily.FORGE, false, true, String.join(", ", parts), false);
	}

	/**
	 * Was any daily other than the forge ticked off in the last {@code days} days, today included? Someone who
	 * stopped doing them is not told to (idea G37). Each daily only keeps its newest day, which is enough here.
	 */
	public synchronized boolean doneWithin(String profile, int days, long now) {
		Profile pr = profiles.get(p(profile));
		if (pr == null) return false;
		String from = DailyText.day(now).minusDays(days - 1L).toString(); // ISO dates sort as text
		for (Map.Entry<Daily, Mark> e : pr.marks.entrySet())
			if (e.getKey() != Daily.FORGE && e.getValue().done() && e.getValue().day().compareTo(from) >= 0) return true;
		return false;
	}

	/** Every item that is switched on, in checklist order. */
	public List<Status> statuses(String profile, Collection<String> off, long now) {
		List<Status> out = new ArrayList<>();
		for (Daily d : Daily.values()) if (off == null || !off.contains(d.name())) out.add(status(profile, d, now));
		return out;
	}

	public static List<Status> open(List<Status> all) {
		List<Status> out = new ArrayList<>();
		for (Status s : all) if (!s.done()) out.add(s);
		return out;
	}

	/** "2h 5m", "14m", "40s". */
	public static String shortTime(long ms) {
		long s = Math.max(0, ms) / 1000;
		long d = s / 86400, h = (s / 3600) % 24, m = (s / 60) % 60;
		if (d > 0) return d + "d " + h + "h";
		if (h > 0) return h + "h " + m + "m";
		if (m > 0) return m + "m";
		return s + "s";
	}

	// ---- file ------------------------------------------------------------------------------------

	public synchronized String toJson() {
		JsonObject root = new JsonObject();
		root.addProperty("formatVersion", FORMAT);
		JsonObject ps = new JsonObject();
		for (Map.Entry<String, Profile> pe : profiles.entrySet()) {
			Profile pr = pe.getValue();
			JsonObject po = new JsonObject();
			JsonObject marks = new JsonObject();
			for (Map.Entry<Daily, Mark> me : pr.marks.entrySet()) {
				Mark m = me.getValue();
				JsonObject o = new JsonObject();
				o.addProperty("day", m.day());
				o.addProperty("done", m.done());
				o.addProperty("detail", m.detail());
				o.addProperty("at", m.at());
				o.addProperty("manual", m.manual());
				marks.add(me.getKey().name(), o);
			}
			po.add("marks", marks);
			if (pr.forge != null) {
				JsonObject f = new JsonObject();
				f.addProperty("readAt", pr.forgeReadAt);
				JsonArray slots = new JsonArray();
				for (Slot s : pr.forge) {
					JsonObject o = new JsonObject();
					o.addProperty("n", s.n());
					if (s.item() != null) o.addProperty("item", s.item());
					o.addProperty("empty", s.empty());
					o.addProperty("ready", s.ready());
					o.addProperty("endAt", s.endAt());
					slots.add(o);
				}
				f.add("slots", slots);
				po.add("forge", f);
			}
			ps.add(pe.getKey(), po);
		}
		root.add("profiles", ps);
		return root.toString();
	}

	public synchronized void load(String json) {
		profiles.clear();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("profiles") || !root.get("profiles").isJsonObject()) return;
		for (Map.Entry<String, JsonElement> pe : root.getAsJsonObject("profiles").entrySet()) {
			if (!pe.getValue().isJsonObject()) continue;
			JsonObject po = pe.getValue().getAsJsonObject();
			Profile pr = new Profile();
			if (po.has("marks") && po.get("marks").isJsonObject()) {
				for (Map.Entry<String, JsonElement> me : po.getAsJsonObject("marks").entrySet()) {
					Daily d;
					try {
						d = Daily.valueOf(me.getKey());
					} catch (IllegalArgumentException ex) {
						continue; // an item from a newer version
					}
					if (!me.getValue().isJsonObject()) continue;
					JsonObject o = me.getValue().getAsJsonObject();
					pr.marks.put(d, new Mark(str(o, "day"), o.has("done") && o.get("done").getAsBoolean(), str(o, "detail"),
							o.has("at") ? o.get("at").getAsLong() : 0, o.has("manual") && o.get("manual").getAsBoolean()));
				}
			}
			if (po.has("forge") && po.get("forge").isJsonObject()) {
				JsonObject f = po.getAsJsonObject("forge");
				pr.forgeReadAt = f.has("readAt") ? f.get("readAt").getAsLong() : 0;
				pr.forge = new ArrayList<>();
				if (f.has("slots") && f.get("slots").isJsonArray()) {
					for (JsonElement e : f.getAsJsonArray("slots")) {
						if (!e.isJsonObject()) continue;
						JsonObject o = e.getAsJsonObject();
						pr.forge.add(new Slot(o.get("n").getAsInt(), o.has("item") ? o.get("item").getAsString() : null,
								o.has("empty") && o.get("empty").getAsBoolean(), o.has("ready") && o.get("ready").getAsBoolean(),
								o.has("endAt") ? o.get("endAt").getAsLong() : 0));
					}
				}
			}
			profiles.put(pe.getKey(), pr);
		}
		version++;
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}
}
