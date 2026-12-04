package dev.tige.coaltracker.pets;

import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Game glue for the pet tracker (3.38.0, idea G7): feeds {@link PetTracker} from the tab list and chat,
 * saves pets.json, and builds the HUD card. Reads only what the game shows; never clicks or sends anything.
 */
public final class Pets {
	private Pets() {}

	public static final PetTracker TRACKER = new PetTracker();
	private static final long SAVE_EVERY_MS = 60_000;
	private static Path file;
	private static boolean dirty;
	private static long savedAt;

	public static void init(Path dataDir) {
		file = dataDir.resolve("pets.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) TRACKER.load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable pets.json", e);
			}
		});
	}

	public static void save() {
		Path f = file;
		if (f == null) return;
		String json = TRACKER.toJson();
		dirty = false;
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save pets.json", e);
			}
		});
	}

	public static String profile() {
		return Mod.PROFILE.currentId();
	}

	/** The running session's activity key, or null when nothing is tracked right now. */
	static String activityNow() {
		if (Mod.sessions == null || Mod.sessions.isStopped() || !Mod.shouldRun()) return null;
		return Mod.sessions.activity().key;
	}

	/** The tab list, every 2 s on SkyBlock. */
	public static void onTab(List<String> tab, long now) {
		PetText.Reading r = PetText.fromTab(tab);
		if (r != null && r.hasXp()) dev.tige.coaltracker.health.Health.hit("tab.petxp");
		PetText.Reading before = TRACKER.current();
		int ups = TRACKER.levelUps(profile()).size();
		if (TRACKER.onTab(now, r, activityNow(), profile())) dirty = true;
		if (r != null && (before == null || !before.name().equals(r.name()) || before.level() != r.level()))
			DebugCapture.log("pets", r.name() + " lvl " + r.level() + (r.max() ? " max" : r.hasXp() ? " xp " + r.xp() + "/" + r.shownNeed() : " no xp line")
					+ " rarity " + TRACKER.rarity());
		boolean leveled = TRACKER.levelUps(profile()).size() != ups;
		if (dirty && (leveled || now - savedAt > SAVE_EVERY_MS)) {
			savedAt = now;
			save();
		}
	}

	public static void onChat(String line) {
		PetText.LevelUp up = PetText.levelUp(line);
		if (up == null) return;
		dev.tige.coaltracker.health.Health.hit("chat.petlevel");
		DebugCapture.log("pets", "level up from chat: " + up.name() + " " + up.level());
		if (TRACKER.onLevelUp(System.currentTimeMillis(), up, profile())) save();
	}

	public static void newSession() {
		TRACKER.newSession();
	}

	/** "2h 5m", or "–" when unknown. */
	public static String eta(long ms) {
		return ms < 0 ? "–" : dev.tige.coaltracker.dailies.DailyBook.shortTime(ms);
	}

	public static String rate() {
		double r = TRACKER.xpPerHour();
		return r < 0 ? "–" : TextUtil.fmt(r);
	}

	/** HUD card lines. Empty when no pet is out or the pet is maxed (Tige's answer 4). */
	public static List<String> hud() {
		List<String> lines = new ArrayList<>();
		PetText.Reading r = TRACKER.current();
		boolean editing = net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof dev.tige.coaltracker.hud.HudEditScreen;
		if (r == null || TRACKER.currentMax()) {
			if (editing) {
				lines.add("§fPet");
				lines.add("§7Shows while a pet below max level is out");
			}
			return lines;
		}
		PetLevels.Rarity rar = TRACKER.rarity();
		lines.add("§f" + r.name() + " §7Lvl " + r.level() + (rar == null ? "" : " · " + rar.label()));
		double f = TRACKER.levelFraction();
		if (f >= 0) {
			int done = (int) Math.round(f * 20);
			lines.add("§a" + "|".repeat(done) + "§8" + "|".repeat(20 - done));
		}
		if (!r.hasXp()) {
			lines.add("§7No XP line in the tab list");
			return lines;
		}
		lines.add("§7XP/hr §f" + rate());
		lines.add("§7Next level §f" + eta(TRACKER.msFor(TRACKER.xpToNext())) + " §7(" + TextUtil.fmt(TRACKER.xpToNext()) + " XP)");
		lines.add("§7Max (Lvl " + PetLevels.maxLevel(r.name()) + ") §f" + eta(TRACKER.msFor(TRACKER.xpToMax())));
		return lines;
	}
}
