package dev.tige.coaltracker.calendar;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.tige.coaltracker.core.IoThread;
import dev.tige.coaltracker.core.Mod;
import dev.tige.coaltracker.core.TextUtil;
import dev.tige.coaltracker.debug.DebugCapture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Event calendar and reminders (3.10.0, Tige's pick of idea G2 on 2026-11-25). Game glue around
 * {@link Schedule}, {@link Reminders} and {@link JacobBook}: reads the mayor and Jacob's crops from the
 * tab list, Jacob's crops from menus the player opens, and posts chat reminders. Never opens a menu,
 * clicks or sends anything. Writes event-calendar.json for the website's Upcoming events page.
 */
public final class EventCalendar {
	private EventCalendar() {}

	public static final JacobBook JACOB = new JacobBook();
	static final Reminders REMINDERS = new Reminders();
	private static final int LOAD_TICKS = 10;
	private static final int RECHECK_TICKS = 20;
	private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
	private static final DateTimeFormatter LOCAL_DAY = DateTimeFormatter.ofPattern("EEE h:mm a", Locale.US);

	private static Path file;
	private static volatile Schedule.Office office = Schedule.Office.NONE;
	private static Screen lastScreen;
	private static int ticksOpen, reminderTimer;
	private static final List<String> notices = new ArrayList<>();
	private static boolean dirty;

	public static void init(Path dataDir) {
		file = dataDir.resolve("event-calendar.json");
		IoThread.run(() -> {
			try {
				if (Files.exists(file)) load(Files.readString(file));
			} catch (Exception e) {
				Mod.LOG.warn("Ignoring unreadable event-calendar.json", e);
			}
		});
	}

	static synchronized void load(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (o.has("jacob")) JACOB.load(o.getAsJsonArray("jacob"));
		if (o.has("office") && o.get("office").isJsonObject()) {
			JsonObject f = o.getAsJsonObject("office");
			office = new Schedule.Office(str(f, "mayor"), str(f, "minister"), f.has("readAt") ? f.get("readAt").getAsLong() : 0);
		}
		if (o.has("fired") && o.get("fired").isJsonObject())
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("fired").entrySet()) REMINDERS.restore(e.getKey(), e.getValue().getAsLong());
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
	}

	/** The file the website reads; everything it needs to list events is here or computable from the clock. */
	static synchronized String toJson(long now) {
		JsonObject o = new JsonObject();
		o.addProperty("formatVersion", 1);
		o.addProperty("writtenAt", now);
		o.add("jacob", JACOB.toJson());
		JsonObject f = new JsonObject();
		f.addProperty("mayor", office.mayor());
		f.addProperty("minister", office.minister());
		f.addProperty("readAt", office.readAt());
		o.add("office", f);
		JsonObject leads = new JsonObject();
		for (Map.Entry<String, Integer> e : Mod.cfg.eventLeads.entrySet()) leads.addProperty(e.getKey(), e.getValue());
		o.add("reminders", leads);
		JsonObject fired = new JsonObject();
		for (Map.Entry<String, Long> e : REMINDERS.fired().entrySet()) fired.addProperty(e.getKey(), e.getValue());
		o.add("fired", fired);
		return o.toString();
	}

	public static void save() {
		Path f = file;
		if (f == null) return;
		String json = toJson(System.currentTimeMillis());
		IoThread.run(() -> {
			try {
				Files.createDirectories(f.getParent());
				dev.tige.coaltracker.core.SafeFiles.write(f, json);
			} catch (Exception e) {
				Mod.LOG.warn("Could not save event-calendar.json", e);
			}
		});
	}

	/** Development preview only (debug/Preview). */
	public static void previewOffice(Schedule.Office o) {
		office = o;
	}

	/** The tab list reading, with the perks in office added when the election data is for the same term (3.42.0). */
	public static Schedule.Office office() {
		return dev.tige.coaltracker.mayor.Mayors.enrich(office, System.currentTimeMillis());
	}

	// ---- readings ------------------------------------------------------------------------------------

	/** The tab list (every 2 s on SkyBlock), after the Fiesta tracker read the mayor lines. */
	public static void onTab(List<String> tab, String mayor, String minister, long now) {
		if (tab.isEmpty()) return;
		boolean changed = false;
		if (mayor != null || minister != null) {
			Schedule.Office o = office;
			boolean same = java.util.Objects.equals(o.mayor(), mayor) && java.util.Objects.equals(o.minister(), minister);
			// Refresh the reading once per SkyBlock day so it stays "known" for the new term check.
			if (!same || SkyblockClock.day(o.readAt()) != SkyblockClock.day(now)) {
				office = new Schedule.Office(mayor, minister, now);
				changed = true;
			}
		}
		CalendarText.Contest c = CalendarText.contest(tab);
		if (c != null) {
			dev.tige.coaltracker.health.Health.hit("tab.jacob");
			long day = CalendarText.jacobDay(now, c.inMs(), c.running());
			if (JACOB.put(day, c.crops())) {
				changed = true;
				DebugCapture.log("calendar", "tab list: Jacob contest " + SkyblockClock.date(day) + " crops " + c.crops());
			}
		}
		if (changed) dirty = true;
	}

	/** Every client tick: reads open menus for Jacob crops, and once a second checks reminders. */
	public static void tick(Minecraft mc, boolean onSkyblock) {
		long now = System.currentTimeMillis();
		if (++reminderTimer >= 20) {
			reminderTimer = 0;
			if (onSkyblock) {
				List<Reminders.Due> due = REMINDERS.due(now, Mod.cfg.eventLeads, office);
				for (Reminders.Due d : due) notices.add(message(d, now));
				if (!due.isEmpty()) dirty = true;
			}
			if (dirty) {
				dirty = false;
				JACOB.prune(SkyblockClock.day(now));
				save();
			}
		}
		Screen screen = mc.gui.screen();
		if (screen != lastScreen) {
			lastScreen = screen;
			ticksOpen = 0;
			return;
		}
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null || !onSkyblock) return;
		ticksOpen++;
		if (ticksOpen < LOAD_TICKS || (ticksOpen - LOAD_TICKS) % RECHECK_TICKS != 0 || ticksOpen > LOAD_TICKS + 10 * RECHECK_TICKS) return;
		String title = dev.tige.coaltracker.core.Menus.title(screen);
		int[] titleMonth = CalendarText.titleMonth(title);
		boolean changed = false;
		for (Slot slot : acs.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			ItemLore il = stack.get(DataComponents.LORE);
			if (il == null) continue;
			List<String> lore = new ArrayList<>();
			for (Component l : il.lines()) lore.add(TextUtil.strip(l.getString()));
			CalendarText.Contest c = CalendarText.contest(lore);
			if (c == null) continue;
			long day = menuDay(TextUtil.strip(stack.getHoverName().getString()), lore, titleMonth, c, now);
			if (day == Long.MIN_VALUE) continue;
			dev.tige.coaltracker.health.Health.hit("menu.calendar");
			if (JACOB.put(day, c.crops())) {
				changed = true;
				DebugCapture.log("calendar", "menu \"" + title + "\": Jacob contest " + SkyblockClock.date(day) + " crops " + c.crops());
			}
		}
		if (changed) dirty = true;
	}

	/** Which SkyBlock day a menu item's contest is on, or Long.MIN_VALUE when the item does not say. */
	static long menuDay(String name, List<String> lore, int[] titleMonth, CalendarText.Contest c, long now) {
		if (c.running()) return CalendarText.jacobDay(now, -1, true);
		if (c.inMs() >= 0) return CalendarText.jacobDay(now, c.inMs(), false);
		int[] dm = CalendarText.itemDay(name);
		int year = titleMonth != null ? titleMonth[1] : 0;
		if (dm == null) {
			for (String l : lore) {
				dm = CalendarText.itemDay(l);
				if (dm != null && dm[1] != 0) {
					int[] ty = CalendarText.titleMonth(l);
					if (ty != null && ty[1] > 0) year = ty[1];
					break;
				}
				dm = null;
			}
		}
		if (dm == null) return Long.MIN_VALUE;
		int month = dm[1] != 0 ? dm[1] : titleMonth != null ? titleMonth[0] : 0;
		if (month == 0 || dm[0] < 1 || dm[0] > 31) return Long.MIN_VALUE;
		long today = SkyblockClock.day(now);
		if (year <= 0) {
			// No year shown: the next time that date comes round (or today).
			year = SkyblockClock.year(today);
			if (SkyblockClock.dayOf(year, month, dm[0]) < today) year++;
		}
		return SkyblockClock.dayOf(year, month, dm[0]);
	}

	// ---- text ------------------------------------------------------------------------------------

	public static List<String> drainNotices() {
		if (notices.isEmpty()) return List.of();
		List<String> out = new ArrayList<>(notices);
		notices.clear();
		return out;
	}

	static String message(Reminders.Due d, long now) {
		Schedule.Occurrence o = d.occurrence();
		StringBuilder b = new StringBuilder("§f").append(o.event().fullLabel());
		if (o.start() <= now) b.append(" §ahas started§7");
		else b.append(" §7starts in §e").append(shortTime(o.start() - now)).append(" §7(").append(localTime(o.start(), now)).append(")");
		if (o.event() == SbEvent.JACOB) {
			List<String> crops = JACOB.crops(SkyblockClock.day(o.start()));
			b.append(crops.isEmpty() ? " §7· crops not known yet (Garden tab list or the Calendar shows them)" : " §7· §e" + String.join(", ", crops));
		}
		if (o.sure() == Schedule.Sure.MINISTER) b.append(" §8(if the minister's perk)");
		return b.append("§7.").toString();
	}

	/** "7:55 PM" today, "Fri 7:55 PM" on another day. */
	public static String localTime(long ms, long now) {
		ZoneId z = ZoneId.systemDefault();
		boolean sameDay = Instant.ofEpochMilli(ms).atZone(z).toLocalDate().equals(Instant.ofEpochMilli(now).atZone(z).toLocalDate());
		return (sameDay ? LOCAL : LOCAL_DAY).format(Instant.ofEpochMilli(ms).atZone(z));
	}

	public static String shortTime(long ms) {
		long s = Math.max(0, ms) / 1000;
		long d = s / 86400, h = (s / 3600) % 24, m = (s / 60) % 60;
		if (d > 0) return d + "d " + h + "h";
		if (h > 0) return h + "h " + m + "m";
		if (m > 0) return m + "m";
		return (s % 60) + "s";
	}

	/** Event name for lists: Jacob with its crops, mayor events with "?" while the mayor is not known. */
	public static String describe(Schedule.Occurrence o, long now) {
		if (o.event() == SbEvent.JACOB) {
			List<String> crops = JACOB.crops(SkyblockClock.day(o.start()));
			return crops.isEmpty() ? "Jacob's Contest" : "Jacob: " + String.join(", ", crops);
		}
		String name = o.event().fullLabel();
		if (o.sure() == Schedule.Sure.UNKNOWN) return "§7" + name.substring(0, name.length() - 1) + "?)";
		if (o.sure() == Schedule.Sure.MINISTER || o.sure() == Schedule.Sure.MINISTER_PERK) return name.substring(0, name.length() - 1) + ", minister)";
		return name;
	}

	public static String when(Schedule.Occurrence o, long now) {
		if (o.event().wholeTerm()) return o.sure() == Schedule.Sure.UNKNOWN ? "all term" : "all term, " + shortTime(o.end() - now) + " left";
		if (o.ongoing(now)) return "§anow§7, ends in " + shortTime(o.end() - now);
		return "in " + shortTime(o.start() - now) + " §8" + localTime(o.start(), now);
	}
}
