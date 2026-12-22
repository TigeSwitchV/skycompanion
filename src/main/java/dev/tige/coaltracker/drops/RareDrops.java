package dev.tige.coaltracker.drops;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

/**
 * Game glue for the rare drop log (G23, 3.54.0): reads drop lines from chat, keeps the action counters from the
 * activity trackers, saves rare-drops.json, shows a toast on big drops and (only if switched on) saves a normal
 * screenshot. Reads chat only; never sends or clicks anything.
 */
public final class RareDrops {
	private RareDrops() {}

	public static final DropLog LOG = new DropLog();
	/** Worm spawns per Scatha pet (G41, 4.0.0-beta.39); its own file, so older versions never drop it. */
	public static final ScathaLuck SCATHA = new ScathaLuck();
	private static Path file;
	private static Path scathaFile;
	private static Path sessionsDir;
	private static volatile boolean loaded;
	private static int ticks;
	/** Screenshot wanted on the next client tick, so the drop's chat line is already on screen. */
	private static boolean screenshotPending;

	public static void init(Path dataDir) {
		file = dataDir.resolve("rare-drops.json");
		scathaFile = dataDir.resolve("scatha-luck.json");
		sessionsDir = dataDir.resolve("sessions");
		IoThread.run(() -> {
			try {
				if (Files.exists(scathaFile)) SCATHA.load(Files.readString(scathaFile));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable scatha-luck.json", e);
			}
			try {
				if (Files.exists(file)) {
					String json = Files.readString(file);
					synchronized (LOG) {
						LOG.load(json);
					}
				}
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable rare-drops.json", e);
			}
			try {
				if (!LOG.backfilled()) backfill();
			} catch (Exception e) {
				Mod.LOG.warn("Could not read old rare drops from sessions", e);
			}
			loaded = true;
		});
	}

	/**
	 * RD6: rare drops already saved in slayer, fishing and Diana sessions (item names only) go in once, marked
	 * old, at the session's end time. Runs on the IO thread at the first start of 3.54.0.
	 */
	private static void backfill() throws Exception {
		if (sessionsDir != null && Files.isDirectory(sessionsDir)) {
			String legacy = Mod.PROFILE == null ? null : Mod.PROFILE.legacyId();
			try (Stream<Path> s = Files.list(sessionsDir)) {
				for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".json"))::iterator) {
					try {
						JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
						String act = o.has("activity") ? o.get("activity").getAsString() : "mining";
						if (!o.has(act) || !o.get(act).isJsonObject()) continue;
						JsonObject part = o.getAsJsonObject(act);
						if (!part.has("rareDrops") || !part.get("rareDrops").isJsonArray()) continue;
						long at = o.has("endedAt") ? Instant.parse(o.get("endedAt").getAsString()).toEpochMilli() : Files.getLastModifiedTime(p).toMillis();
						String profile = dev.tige.coaltracker.profile.ProfileInfo.idOf(o, legacy);
						for (JsonElement e : part.getAsJsonArray("rareDrops")) {
							String name = e.getAsString().trim();
							int n = 1;
							java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)x (.+)$").matcher(name);
							if (m.matches()) {
								n = Integer.parseInt(m.group(1));
								name = m.group(2);
							}
							synchronized (LOG) {
								LOG.addOld(at, name, n, null, act, -1, profile);
							}
						}
					} catch (Exception ignored) {
						// one unreadable session never stops the rest
					}
				}
			}
		}
		synchronized (LOG) {
			LOG.markBackfilled();
		}
		saveNow();
	}

	private static void saveNow() {
		Path f = file;
		if (f == null) return;
		String json;
		synchronized (LOG) {
			json = LOG.toJson();
		}
		try {
			Files.createDirectories(f.getParent());
			Path tmp = f.resolveSibling("rare-drops.json.tmp");
			Files.writeString(tmp, json);
			Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			try {
				Files.writeString(f, json);
			} catch (Exception e2) {
				Mod.LOG.warn("Could not save rare-drops.json", e2);
			}
		}
	}

	public static void save() {
		if (!loaded) return;
		IoThread.run(RareDrops::saveNow);
	}

	private static void saveScatha() {
		Path f = scathaFile;
		if (f == null) return;
		String json = SCATHA.toJson();
		IoThread.run(() -> {
			try {
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save scatha-luck.json", e);
			}
		});
	}

	/** A chat line in the Crystal Hollows: true if it says a Stoneworm or Scatha is coming (G41). */
	public static boolean onWormLine(String line, long now) {
		if (!ScathaLuck.isSpawn(line) || !Mod.LOCATION.inHollows()) return false;
		SCATHA.onSpawn(profile(), now);
		DebugCapture.log("scatha", "worm spawn, " + SCATHA.luck(profile()).since() + " since the last pet");
		saveScatha();
		return true;
	}

	static String profile() {
		return Mod.PROFILE == null ? null : Mod.PROFILE.currentId();
	}

	/** Reads each tracker's running total so "since last" counts every boss, sea creature, burrow, run, block and log. */
	private static void observeTotals() {
		String p = profile();
		synchronized (LOG) {
			LOG.observeTotal(p, "slayer", Mod.SLAYER.slain());
			LOG.observeTotal(p, "fishing", Mod.FISHING.seaCreatures());
			LOG.observeTotal(p, "diana", Mod.DIANA.burrows());
			LOG.observeTotal(p, "dungeons", Mod.DUNGEONS.sessionRunCount());
			LOG.observeTotal(p, "mining", Mod.BLOCKS.total());
			LOG.observeTotal(p, "foraging", Mod.FORAGING.blocks());
		}
	}

	/** Once a second on SkyBlock. */
	public static void tick(Minecraft mc) {
		if (screenshotPending) {
			screenshotPending = false;
			screenshot(mc);
		}
		if (++ticks % 20 == 0) observeTotals();
	}

	/** The activity a drop belongs to: what the player is doing now, else the running session's activity. */
	private static String activityNow() {
		dev.tige.coaltracker.data.Activity a = Mod.detectedActivity();
		if (a == null && Mod.sessions != null && !Mod.sessions.isStopped() && Mod.shouldRun()) a = Mod.sessions.activity();
		return a == null ? DropLog.OTHER : a.key;
	}

	/** A chat line (colour codes removed). Returns true if it was a drop line. Read after the activity trackers. */
	public static boolean onChat(String line, long now) {
		DropText.Drop d = DropText.parse(line);
		if (d == null) return false;
		observeTotals();
		double price = d.pet() ? dev.tige.coaltracker.pets.PetDrops.value(d.item(), dev.tige.coaltracker.economy.ItemPricer::each)
				: dev.tige.coaltracker.slayer.Slayer.price(DropText.priceName(d));
		DropLog.Entry e;
		synchronized (LOG) {
			e = LOG.onDrop(now, d, activityNow(), price > 0 ? price : -1, profile());
		}
		DebugCapture.log("drops", d.rarity() + " " + d.count() + "x " + d.item() + " mf " + d.magicFind() + " act " + e.activity
				+ " value " + e.value + " since " + e.since + " " + DropLog.unit(e.activity));
		save();
		if (ScathaLuck.isPet(d.item())) {
			SCATHA.onPet(profile(), d.count(), now);
			saveScatha();
		}
		dev.tige.coaltracker.gui.NewDots.mark(dev.tige.coaltracker.gui.Pages.Page.RARE_DROPS, e.activity); // NV3
		notice(e);
		if (Mod.cfg.rareDropScreenshot && e.value >= Mod.cfg.rareDropScreenshotMin) screenshotPending = true;
		return true;
	}

	/** "312 bosses since last", "2h 5m since last", "first one logged". */
	public static String sinceText(DropLog.Entry e) {
		String unit = DropLog.unit(e.activity);
		if (e.old) return "older session";
		if (unit != null && e.since >= 0) return TextUtil.fmt(e.since) + " " + (e.since == 1 ? (unit.equals("bosses") ? "boss" : unit.substring(0, unit.length() - 1)) : unit) + " since last";
		if (e.sinceMs >= 0) return TextUtil.time(e.sinceMs) + " since last";
		return "first one logged";
	}

	public static String rarityColor(String rarity) {
		if (rarity == null) return "§9";
		return switch (rarity) {
			case "PET" -> "§a";
			case "VERY RARE" -> "§9";
			case "CRAZY RARE" -> "§d";
			case "INSANE" -> "§c";
			case "PRAY TO RNGESUS", "RNGESUS INCARNATE" -> "§c";
			default -> "§9";
		};
	}

	private static void notice(DropLog.Entry e) {
		long min = Mod.cfg.rareDropToastMin;
		if (min < 0) return;
		// Every pet gets a toast, and so do unpriced drops unless they are plain RARE drops.
		boolean always = "PET".equals(e.rarity) || e.value < 0 && !"RARE".equals(e.rarity);
		if (min > 0 && e.value < min && !always) return;
		String text = rarityColor(e.rarity) + "§l" + e.rarity + " DROP! " + "§f" + (e.count > 1 ? e.count + "x " : "") + e.item
				+ (e.value > 0 ? " §6" + TextUtil.fmt(e.value) : "") + " §7" + sinceText(e);
		dev.tige.coaltracker.toasts.Toasts.notify(Minecraft.getInstance(), dev.tige.coaltracker.toasts.ToastKind.DROP, text);
	}

	private static void screenshot(Minecraft mc) {
		try {
			net.minecraft.client.Screenshot.grab(mc.gameDirectory, mc.gameRenderer.mainRenderTarget(),
					msg -> mc.execute(() -> { if (mc.player != null) mc.player.sendSystemMessage(msg); }));
		} catch (Exception ex) {
			Mod.LOG.warn("Could not save rare drop screenshot", ex);
		}
	}

	/** Drops between two times, for the session recap. */
	public static List<DropLog.Entry> between(long from, long to) {
		synchronized (LOG) {
			return LOG.between(from, to);
		}
	}
}
