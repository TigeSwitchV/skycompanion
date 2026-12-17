package dev.tige.coaltracker.minions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a minion menu the player opened (3.28.0, idea E12). Pure: the game side hands in the menu's
 * slots. Layout assumed from Hypixel's 6-row minion menu (not yet confirmed by a capture): storage in
 * columns 3-7 of rows 2-4, fuel at 19, hopper / shipping at 28, upgrades at 37 and 46. Names back the
 * positions up, so a shifted layout still finds the hopper, fuel and upgrades.
 */
public final class MinionText {
	private MinionText() {}

	public static final int[] STORAGE_SLOTS = {21, 22, 23, 24, 25, 30, 31, 32, 33, 34, 39, 40, 41, 42, 43};
	public static final int FUEL_SLOT = 19, SHIPPING_SLOT = 28, UPGRADE_1 = 37, UPGRADE_2 = 46;

	/** One menu slot. {@code id}: SkyBlock id or null; {@code pane}: a glass pane (filler or locked slot). */
	public record Slot(int index, String name, String id, int count, List<String> lore, boolean pane) {}

	public record Title(String type, int tier) {}

	public record Part(String name, double speedPercent, String timeLeft) {}

	public record Hopper(String name, double sellShare, double heldCoins) {}

	/**
	 * What one look at the menu showed. {@code items}: storage by SkyBlock id; {@code unknown}: storage
	 * items with no id; {@code slots}: storage slots that are unlocked; {@code freeSlots}: unlocked and empty.
	 */
	public record Reading(String type, int tier, Map<String, Long> items, List<String> unknown, int slots, int freeSlots,
						  Part fuel, List<Part> upgrades, Hopper hopper, double loreTba, int loreStorage) {
		public long count() {
			long n = 0;
			for (long v : items.values()) n += v;
			return n;
		}
		public double speedPercent() {
			double s = fuel == null ? 0 : fuel.speedPercent();
			for (Part u : upgrades) s += u.speedPercent();
			return s;
		}
		/** No free slot and the stacks are at 64 (one partial stack per extra item type is allowed). */
		public boolean full() { return slots > 0 && freeSlots == 0 && count() >= (long) slots * 64 - Math.max(0, items.size() - 1) * 63L; }
		public boolean compacts() {
			for (Part u : upgrades) if (u.name().toLowerCase(Locale.ROOT).contains("compactor")) return true;
			return false;
		}
		public boolean spreads() {
			for (Part u : upgrades) if (u.name().toLowerCase(Locale.ROOT).contains("diamond spreading")) return true;
			return false;
		}
	}

	private static final Pattern TITLE = Pattern.compile("^(.+?) Minion ([IVXL]+)$");
	private static final Pattern SPEED = Pattern.compile("(?i)(?:speed of (?:your|the) minion(?:s)? by|minion speed by|speed by) \\+?(\\d+(?:\\.\\d+)?)%|\\+(\\d+(?:\\.\\d+)?)% (?:minion )?speed|(\\d+(?:\\.\\d+)?)% faster");
	private static final Pattern HELD = Pattern.compile("(?i)Held Coins: ([\\d,.]+)");
	private static final Pattern TIME_LEFT = Pattern.compile("(?i)Time Remaining: (.+)");
	private static final Pattern TBA = Pattern.compile("(?i)Time Between Actions: ([\\d.]+)s");
	private static final Pattern MAX_STORAGE = Pattern.compile("(?i)Max Storage: ([\\d,]+)");
	/** Menu buttons and empty-slot placeholders that are never storage, fuel or upgrades. */
	private static final Set<String> PLACEHOLDERS = Set.of("minion fuel", "automated shipping", "upgrade slot", "close",
			"collect all", "pickup minion", "ideal layout", "next tier", "minion recipes", "quick-upgrade minion", "storage", "locked");

	public static Title title(String title) {
		if (title == null) return null;
		Matcher m = TITLE.matcher(title.trim());
		if (!m.matches()) return null;
		int tier = roman(m.group(2));
		return tier <= 0 ? null : new Title(m.group(1).trim(), tier);
	}

	public static int roman(String s) {
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (s.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				default -> -1000;
			};
			if (v < 0) return -1;
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}

	static boolean placeholder(Slot s) {
		String n = s.name().toLowerCase(Locale.ROOT).trim();
		if (PLACEHOLDERS.contains(n)) return true;
		for (String l : s.lore()) {
			String low = l.toLowerCase(Locale.ROOT);
			if (low.startsWith("click to") || low.startsWith("left-click") || low.startsWith("right-click")) return true;
		}
		return false;
	}

	public static double speed(List<String> lore) {
		double best = 0;
		for (String l : lore) {
			Matcher m = SPEED.matcher(l);
			while (m.find()) {
				String g = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
				best = Math.max(best, Double.parseDouble(g));
			}
		}
		return best;
	}

	static String timeLeft(List<String> lore) {
		for (String l : lore) {
			Matcher m = TIME_LEFT.matcher(l);
			if (m.find()) return m.group(1).trim();
			if (l.toLowerCase(Locale.ROOT).contains("unlimited")) return "Unlimited";
		}
		return "";
	}

	/** Share of the NPC price a Golden Hopper pays (wiki). */
	public static final double GOLDEN_HOPPER_SHARE = 0.5;
	/** Share of the NPC price an Enchanted Golden Hopper pays: 70% since 0.23.5 (90% before; wiki). */
	public static final double ENCHANTED_HOPPER_SHARE = 0.7;

	/**
	 * Hopper sell share by SkyBlock id, else by name. 0.28 renamed Budget Hopper to Golden Hopper and
	 * Enchanted Hopper to Enchanted Golden Hopper; the ids stayed BUDGET_HOPPER and ENCHANTED_HOPPER.
	 */
	static double hopperShare(String name, String id) {
		if ("ENCHANTED_HOPPER".equals(id)) return ENCHANTED_HOPPER_SHARE;
		if ("BUDGET_HOPPER".equals(id)) return GOLDEN_HOPPER_SHARE;
		return hopperShare(name);
	}

	/** Hopper sell share by name, old (before 0.28) and new names, or 0 when it is not a hopper. */
	static double hopperShare(String name) {
		String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
		if (n.contains("enchanted golden hopper") || n.contains("enchanted hopper")) return ENCHANTED_HOPPER_SHARE;
		if (n.contains("golden hopper") || n.contains("budget hopper")) return GOLDEN_HOPPER_SHARE;
		return 0;
	}

	/** Reads the menu, or null when it is not a minion menu or still loading (no slots in the storage area). */
	public static Reading read(String title, List<Slot> slots) {
		Title t = title(title);
		if (t == null) return null;
		Map<Integer, Slot> at = new LinkedHashMap<>();
		for (Slot s : slots) at.put(s.index(), s);
		if (at.get(STORAGE_SLOTS[STORAGE_SLOTS.length - 1]) == null) return null; // menu still loading
		Set<Integer> storageIdx = new java.util.HashSet<>();
		for (int i : STORAGE_SLOTS) storageIdx.add(i);

		Map<String, Long> items = new LinkedHashMap<>();
		List<String> unknown = new ArrayList<>();
		int unlocked = 0, free = 0;
		for (int i : STORAGE_SLOTS) {
			Slot s = at.get(i);
			if (s.count() <= 0 && s.name().isEmpty()) { unlocked++; free++; continue; }
			if (s.pane() || s.id() == null && placeholder(s)) continue; // locked slot
			unlocked++;
			if (s.id() == null) { unknown.add(s.name()); continue; }
			items.merge(s.id(), (long) s.count(), Long::sum);
		}

		Part fuel = null;
		List<Part> upgrades = new ArrayList<>();
		Hopper hopper = null;
		double loreTba = 0;
		int loreStorage = 0;
		for (Slot s : slots) {
			for (String l : s.lore()) {
				Matcher m = TBA.matcher(l);
				if (m.find() && loreTba == 0) loreTba = Double.parseDouble(m.group(1));
				Matcher ms = MAX_STORAGE.matcher(l);
				if (ms.find() && loreStorage == 0) loreStorage = Integer.parseInt(ms.group(1).replace(",", ""));
			}
			if (storageIdx.contains(s.index()) || s.pane() || placeholder(s)) continue;
			double share = hopperShare(s.name(), s.id());
			if (share > 0 || s.index() == SHIPPING_SLOT && s.id() != null) {
				double held = 0;
				for (String l : s.lore()) {
					Matcher m = HELD.matcher(l);
					if (m.find()) held = Double.parseDouble(m.group(1).replace(",", ""));
				}
				hopper = new Hopper(s.name(), share, held);
			} else if (s.index() == FUEL_SLOT && s.id() != null) {
				fuel = new Part(s.name(), speed(s.lore()), timeLeft(s.lore()));
			} else if ((s.index() == UPGRADE_1 || s.index() == UPGRADE_2) && s.id() != null) {
				upgrades.add(new Part(s.name(), speed(s.lore()), ""));
			}
		}
		return new Reading(t.type(), t.tier(), items, unknown, unlocked, free, fuel, upgrades, hopper, loreTba, loreStorage);
	}
}
