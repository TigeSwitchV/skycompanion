package dev.tige.coaltracker.slayer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Slayer tracker (3.36.0, Tige's request of 2026-11-29, idea S4 + S10). Read-only: it reads the quest
 * chat lines, the quest part of the sidebar, the tab "Slayer:" widget and the RNG meter menu you open.
 * It never starts quests, clicks or sends anything.
 *
 * Detection (Tige's answers of 2026-11-29): a slayer session starts with "SLAYER QUEST STARTED!" and
 * ends {@code endMinutes} (5) after the last boss was killed with no new quest started. All six slayers.
 * Profit = drops minus the quest cost (Aatrox's Slashed Pricing halves it).
 */
public final class SlayerTracker {
	/** A quest with no end line is forgotten after this long (missed chat line, disconnect). */
	static final long QUEST_TIMEOUT_MS = 20 * 60_000L;
	/** A quest started this soon before the session began still belongs to it. */
	static final long CARRY_MS = 60_000;
	static final int MAX_RARE = 200;

	/** Minutes after the last boss kill (with no quest running) after which slayer is over. */
	public java.util.function.IntSupplier endMinutes = () -> 5;
	/** Coins one item is worth now, by its chat name (0 when unknown). */
	public ToDoubleFunction<String> priceOf = name -> 0;
	/** Coins a pet drop is worth now, by the text of its PET DROP line (0 when unknown). */
	public ToDoubleFunction<String> petPriceOf = item -> 0;
	/** True for items the normal sack / inventory reader already counts (their drop lines are not valued twice). */
	public Predicate<String> countedElsewhere = name -> false;

	// ---- the running quest (kept across session changes)
	private boolean questActive = false;
	private long questStartedAt = 0;
	private long bossUpAt = 0;
	private long lastEndAt = 0;
	private SlayerText.Quest quest = null;
	private boolean costCharged = false;
	private SlayerText.Quest lastQuest = null;
	/** Up to when the running quest's time was handed to {@link #onQuestTime}. */
	private long questTimedTo = 0;

	// ---- remembered between sessions (filled from the config by the caller)
	private final Map<SlayerText.Type, SlayerText.Level> levels = new LinkedHashMap<>();
	private final Map<SlayerText.Type, Long> rngStored = new LinkedHashMap<>();
	private final Map<SlayerText.Type, SlayerText.Meter> meters = new LinkedHashMap<>();

	// ---- this session
	private long sessionStart = Long.MAX_VALUE;
	private long started = 0, slain = 0, completed = 0, failed = 0;
	private long questCost = 0;
	private long xpGained = 0;
	private double dropCoins = 0;
	private final Map<String, QuestStats> byQuest = new LinkedHashMap<>();
	private final Map<String, Long> drops = new LinkedHashMap<>();
	private final Map<String, Double> dropValue = new LinkedHashMap<>();
	private final List<String> rareDrops = new ArrayList<>();

	/** Per quest (type + tier) numbers of one session. */
	public static final class QuestStats {
		public final SlayerText.Quest quest;
		public long started, slain, failed, spawnMs, spawns, killMs, kills;

		QuestStats(SlayerText.Quest q) {
			quest = q;
		}

		public long avgSpawnMs() { return spawns == 0 ? 0 : spawnMs / spawns; }
		public long avgKillMs() { return kills == 0 ? 0 : killMs / kills; }
	}

	private boolean inSession(long now) {
		return now >= sessionStart;
	}

	private boolean questRunning(long now) {
		return questActive && now - questStartedAt <= QUEST_TIMEOUT_MS;
	}

	/** True while the player counts as doing slayer. */
	public boolean isSlaying(long now) {
		if (questRunning(now)) return true;
		long end = Math.max(1, endMinutes.getAsInt()) * 60_000L;
		return lastEndAt > 0 && now - lastEndAt <= end;
	}

	/** True while a quest is running: keeps the session clock going. */
	public boolean activeNow(long now) {
		return questRunning(now);
	}

	/** When the player last did something slayer (picks between activities). */
	public long lastActiveAt(long now) {
		return questRunning(now) ? now : Math.max(lastEndAt, questStartedAt);
	}

	/**
	 * A chat line. Returns true if it was a slayer line that was used.
	 */
	public boolean onChat(String line, long now) {
		SlayerText.Kind k = SlayerText.kind(line);
		if (k != null) {
			dev.tige.coaltracker.health.Health.hit(switch (k) {
				case STARTED -> "chat.slayer.start";
				case SLAIN -> "chat.slayer.slain";
				case COMPLETE -> "chat.slayer.complete";
				case FAILED -> "chat.slayer.failed";
			});
			switch (k) {
				case STARTED -> startQuest(now);
				case SLAIN -> bossSlain(now);
				case COMPLETE -> endQuest(now, true);
				case FAILED -> endQuest(now, false);
			}
			return true;
		}
		SlayerText.Level lvl = SlayerText.level(line);
		if (lvl != null) {
			dev.tige.coaltracker.health.Health.hit("chat.slayer.level");
			SlayerText.Level old = levels.get(lvl.type());
			if (old != null && !old.maxed() && inSession(now) && old.level() == lvl.level() && old.xpToNext() > lvl.xpToNext())
				xpGained += old.xpToNext() - lvl.xpToNext();
			else if (inSession(now) && lastQuest != null && lastQuest.type() == lvl.type()) xpGained += SlayerText.xp(lastQuest);
			levels.put(lvl.type(), lvl);
			return true;
		}
		long rng = SlayerText.rngStored(line);
		if (rng >= 0) {
			dev.tige.coaltracker.health.Health.hit("chat.slayer.rng");
			SlayerText.Type t = lastQuest != null ? lastQuest.type() : quest != null ? quest.type() : null;
			if (t != null) {
				rngStored.put(t, rng);
				SlayerText.Meter m = meters.get(t);
				if (m != null) meters.put(t, new SlayerText.Meter(m.drop(), rng, m.goal()));
			}
			return true;
		}
		SlayerText.Drop d = SlayerText.drop(line);
		if (d != null && inSession(now) && isSlaying(now)) {
			dev.tige.coaltracker.health.Health.hit("chat.slayer.drop");
			Fragments.Kind fragment = Fragments.Kind.of(d.item());
			if (fragment != null) {
				dev.tige.coaltracker.health.Health.hit("chat.slayer.fragment");
				onFragment.accept(fragment, d.count());
			}
			addDrop(d.item(), d.count(), countedElsewhere.test(d.item()) ? 0 : priceOf.applyAsDouble(d.item()));
			return true;
		}
		// "PET DROP! COMMON Hound" while slaying: part of this session's profit since U7.
		dev.tige.coaltracker.drops.DropText.Drop pet = dev.tige.coaltracker.drops.DropText.parse(line);
		if (pet != null && pet.pet() && inSession(now) && isSlaying(now)) {
			dev.tige.coaltracker.health.Health.hit("chat.slayer.drop");
			addDrop(pet.item(), pet.count(), petPriceOf.applyAsDouble(pet.item()));
			return true;
		}
		// The fragment wording is not confirmed yet (S26): a line that names one but is not understood is kept as a sample.
		if (d == null && isSlaying(now) && Fragments.unread(line)) dev.tige.coaltracker.health.Health.odd("chat.slayer.fragment", line);
		return false;
	}

	/** Counts a drop line; {@code each} is 0 when it has no price or another reader already values it. */
	private void addDrop(String item, int count, double each) {
		drops.merge(item, (long) count, Long::sum);
		if (rareDrops.size() < MAX_RARE) rareDrops.add(count > 1 ? count + "x " + item : item);
		double v = Math.max(0, each) * count;
		if (v <= 0) return;
		dropValue.merge(item, v, Double::sum);
		dropCoins += v;
		onDropCoins.accept(v);
	}

	/** Called with the coins of a valued drop line, so the session's coins include it. */
	public java.util.function.DoubleConsumer onDropCoins = v -> {};
	/** A Slayer Fragment dropped: which and how many (S26). */
	public java.util.function.ObjIntConsumer<Fragments.Kind> onFragment = (k, n) -> {};
	/** Time spent on a quest, booked when its boss dies or it ends (S26: fragments per hour by boss). */
	public java.util.function.ObjLongConsumer<SlayerText.Quest> onQuestTime = (q, ms) -> {};

	private void startQuest(long now) {
		questActive = true;
		questStartedAt = now;
		questTimedTo = now;
		bossUpAt = 0;
		quest = null;
		costCharged = false;
		if (inSession(now)) started++;
	}

	/** Hands on the running quest's time since the last call (quest start to boss slain, then to the end line). */
	private void timeQuest(long now) {
		if (quest != null && inSession(now) && questRunning(now)) onQuestTime.accept(quest, Math.max(0, now - Math.max(questTimedTo, sessionStart)));
		questTimedTo = now;
	}

	private void bossSlain(long now) {
		if (!questActive) return;
		timeQuest(now);
		if (inSession(now)) {
			slain++;
			QuestStats q = stats();
			if (q != null) {
				q.slain++;
				if (bossUpAt > 0) {
					q.killMs += now - bossUpAt;
					q.kills++;
				}
			}
		}
		lastEndAt = now;
	}

	private void endQuest(long now, boolean ok) {
		if (questActive) timeQuest(now);
		if (inSession(now)) {
			if (ok) completed++;
			else {
				failed++;
				QuestStats q = stats();
				if (q != null) q.failed++;
			}
		}
		lastQuest = quest != null ? quest : lastQuest;
		questActive = false;
		bossUpAt = 0;
		lastEndAt = now;
	}

	private QuestStats stats() {
		if (quest == null) return null;
		return byQuest.computeIfAbsent(quest.key(), k -> new QuestStats(quest));
	}

	/**
	 * Every tick on SkyBlock: the quest named in the sidebar (or tab widget) and whether the boss is up.
	 * Returns the cost to charge now (once per quest, when its tier is first known in a slayer session), or 0.
	 */
	public long observe(SlayerText.Quest seen, boolean bossUp, boolean aatrox, long now) {
		if (questRunning(now)) {
			if (quest == null && seen != null) {
				quest = seen;
				if (inSession(now) && now - questStartedAt <= CARRY_MS + 5_000) {
					QuestStats q = stats();
					if (q != null) q.started++;
				}
			}
			if (bossUp && bossUpAt == 0) {
				bossUpAt = now;
				QuestStats q = stats();
				if (q != null && inSession(now)) {
					q.spawnMs += now - questStartedAt;
					q.spawns++;
				}
			}
			if (!costCharged && quest != null && inSession(now)) {
				costCharged = true;
				long c = SlayerText.cost(quest, aatrox);
				questCost += c;
				return c;
			}
		} else if (questActive) {
			questActive = false; // timed out
		}
		if (seen != null && !questActive) lastQuest = seen;
		return 0;
	}

	/** An RNG meter menu item was read. */
	public void onMeter(SlayerText.Type type, SlayerText.Meter m) {
		if (type == null || m == null) return;
		dev.tige.coaltracker.health.Health.hit("menu.slayer.rng");
		meters.put(type, m);
		rngStored.put(type, m.stored());
	}

	/** A slayer session began. A quest started in the last minute is counted in it. */
	public void startSession(long now) {
		clear();
		sessionStart = now;
		if (questRunning(now) && now - questStartedAt <= CARRY_MS) {
			started++;
			if (quest != null) {
				QuestStats q = stats();
				if (q != null) q.started++;
			}
			// costCharged is still false (observe() charges only inside a session), so it is charged here next tick.
		}
	}

	public void endSession() {
		clear();
		sessionStart = Long.MAX_VALUE;
	}

	private void clear() {
		started = slain = completed = failed = 0;
		questCost = 0;
		xpGained = 0;
		dropCoins = 0;
		byQuest.clear();
		drops.clear();
		dropValue.clear();
		rareDrops.clear();
	}

	// ---- reading

	public SlayerText.Quest quest() { return quest; }
	/** The running quest, else the last one done or seen. */
	public SlayerText.Quest currentOrLast() { return quest != null ? quest : lastQuest; }
	public boolean questActive(long now) { return questRunning(now); }
	public boolean bossUp() { return bossUpAt > 0; }
	public long bossUpAt() { return bossUpAt; }
	public long started() { return started; }
	public long slain() { return slain; }
	public long completed() { return completed; }
	public long failed() { return failed; }
	public long questCost() { return questCost; }
	public long xpGained() { return xpGained; }
	public double dropCoins() { return dropCoins; }
	public Map<String, QuestStats> byQuest() { return byQuest; }
	public Map<String, Long> drops() { return drops; }
	public Map<String, Double> dropValue() { return dropValue; }
	public List<String> rareDrops() { return rareDrops; }
	public Map<SlayerText.Type, SlayerText.Level> levels() { return levels; }
	public Map<SlayerText.Type, Long> rngStored() { return rngStored; }
	public Map<SlayerText.Type, SlayerText.Meter> meters() { return meters; }

	/** Average kill time over this session's bosses (spawn to slain), 0 when none was timed. */
	public long avgKillMs() {
		long ms = 0, n = 0;
		for (QuestStats q : byQuest.values()) {
			ms += q.killMs;
			n += q.kills;
		}
		return n == 0 ? 0 : ms / n;
	}

	public long avgSpawnMs() {
		long ms = 0, n = 0;
		for (QuestStats q : byQuest.values()) {
			ms += q.spawnMs;
			n += q.spawns;
		}
		return n == 0 ? 0 : ms / n;
	}

	/** The quest done most this session ("Revenant Horror V"), or null. */
	public SlayerText.Quest mainQuest() {
		QuestStats best = null;
		for (QuestStats q : byQuest.values()) if (best == null || q.slain > best.slain) best = q;
		return best == null ? currentOrLast() : best.quest;
	}

	/**
	 * Bosses left until the selected RNG meter drop, or -1 when no meter goal is known for this slayer.
	 * Uses the stored XP from the latest quest complete line and the goal from the RNG meter menu.
	 */
	public long bossesToMeter(SlayerText.Quest q) {
		if (q == null) return -1;
		SlayerText.Meter m = meters.get(q.type());
		int xp = SlayerText.xp(q);
		if (m == null || m.goal() <= 0 || xp <= 0) return -1;
		long stored = rngStored.getOrDefault(q.type(), m.stored());
		long left = Math.max(0, m.goal() - stored);
		return (left + xp - 1) / xp;
	}

	public double meterPercent(SlayerText.Type t) {
		SlayerText.Meter m = meters.get(t);
		if (m == null || m.goal() <= 0) return -1;
		long stored = rngStored.getOrDefault(t, m.stored());
		return Math.min(100, stored * 100.0 / m.goal());
	}

	/** The session file's "slayer" part. */
	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("version", 1);
		o.addProperty("detection", "slayer quest chat lines and the quest sidebar");
		o.addProperty("bosses", slain);
		o.addProperty("questsStarted", started);
		o.addProperty("questsCompleted", completed);
		o.addProperty("questsFailed", failed);
		o.addProperty("questCost", questCost);
		o.addProperty("dropCoins", Math.round(dropCoins));
		o.addProperty("slayerXp", xpGained);
		o.addProperty("avgKillMs", avgKillMs());
		o.addProperty("avgSpawnMs", avgSpawnMs());
		SlayerText.Quest main = mainQuest();
		if (main != null) o.addProperty("mainQuest", main.label());
		JsonObject bq = new JsonObject();
		for (var e : byQuest.entrySet()) {
			QuestStats q = e.getValue();
			JsonObject j = new JsonObject();
			j.addProperty("type", q.quest.type().key);
			j.addProperty("tier", q.quest.tier());
			j.addProperty("label", q.quest.label());
			j.addProperty("started", q.started);
			j.addProperty("slain", q.slain);
			j.addProperty("failed", q.failed);
			j.addProperty("avgSpawnMs", q.avgSpawnMs());
			j.addProperty("avgKillMs", q.avgKillMs());
			bq.add(e.getKey(), j);
		}
		o.add("byQuest", bq);
		JsonObject dr = new JsonObject();
		for (var e : drops.entrySet()) dr.addProperty(e.getKey(), e.getValue());
		o.add("drops", dr);
		JsonObject dv = new JsonObject();
		for (var e : dropValue.entrySet()) dv.addProperty(e.getKey(), Math.round(e.getValue()));
		o.add("dropValue", dv);
		JsonArray rd = new JsonArray();
		for (String r : rareDrops) rd.add(r);
		o.add("rareDrops", rd);
		JsonObject lv = new JsonObject();
		for (var e : levels.entrySet()) {
			JsonObject j = new JsonObject();
			j.addProperty("level", e.getValue().level());
			j.addProperty("xpToNext", e.getValue().xpToNext());
			j.addProperty("maxed", e.getValue().maxed());
			lv.add(e.getKey().key, j);
		}
		o.add("levels", lv);
		JsonObject rng = new JsonObject();
		for (SlayerText.Type t : SlayerText.Type.values()) {
			SlayerText.Meter m = meters.get(t);
			Long st = rngStored.get(t);
			if (m == null && st == null) continue;
			JsonObject j = new JsonObject();
			if (st != null) j.addProperty("stored", st);
			if (m != null) {
				j.addProperty("drop", m.drop());
				j.addProperty("goal", m.goal());
			}
			rng.add(t.key, j);
		}
		o.add("rngMeter", rng);
		return o;
	}

	// ---- remembered state (config)

	/** Restores levels and RNG meters saved in the config ("zombie" -> "9|0|true", meters "drop|stored|goal"). */
	public void load(Map<String, String> savedLevels, Map<String, String> savedMeters) {
		if (savedLevels != null) for (var e : savedLevels.entrySet()) {
			SlayerText.Type t = SlayerText.Type.of(e.getKey());
			String[] p = e.getValue() == null ? new String[0] : e.getValue().split("\\|");
			if (t == null || p.length < 3) continue;
			try {
				levels.put(t, new SlayerText.Level(t, Integer.parseInt(p[0]), Long.parseLong(p[1]), Boolean.parseBoolean(p[2])));
			} catch (NumberFormatException ignored) {
				// skip a bad entry
			}
		}
		if (savedMeters != null) for (var e : savedMeters.entrySet()) {
			SlayerText.Type t = SlayerText.Type.of(e.getKey());
			String v = e.getValue();
			if (t == null || v == null) continue;
			int a = v.lastIndexOf('|'), b = a < 0 ? -1 : v.lastIndexOf('|', a - 1);
			if (b < 0) continue;
			try {
				long stored = Long.parseLong(v.substring(b + 1, a)), goal = Long.parseLong(v.substring(a + 1));
				String drop = v.substring(0, b);
				if (!drop.isEmpty() && goal > 0) meters.put(t, new SlayerText.Meter(drop, stored, goal));
				rngStored.put(t, stored);
			} catch (NumberFormatException ignored) {
				// skip a bad entry
			}
		}
	}

	public Map<String, String> savedLevels() {
		Map<String, String> out = new LinkedHashMap<>();
		for (var e : levels.entrySet()) out.put(e.getKey().key, e.getValue().level() + "|" + e.getValue().xpToNext() + "|" + e.getValue().maxed());
		return out;
	}

	public Map<String, String> savedMeters() {
		Map<String, String> out = new LinkedHashMap<>();
		for (var e : meters.entrySet()) {
			long stored = rngStored.getOrDefault(e.getKey(), e.getValue().stored());
			out.put(e.getKey().key, e.getValue().drop() + "|" + stored + "|" + e.getValue().goal());
		}
		return out;
	}
}
