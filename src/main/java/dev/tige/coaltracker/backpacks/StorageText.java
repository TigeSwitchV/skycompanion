package dev.tige.coaltracker.backpacks;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plain text rules for storage memory (3.20.0, idea G3): which open menu is which storage page,
 * how pages are named and sorted, which menu rows are only buttons and glass, and what a search
 * matches. Touches no game classes, so it is unit tested.
 */
public final class StorageText {
	private StorageText() {}

	public static final String INVENTORY = "inv";
	public static final String VAULT = "vault";

	private static final Pattern ENDER = Pattern.compile("^Ender Chest(?: \\((\\d+)/\\d+\\))?$");
	private static final Pattern BACKPACK = Pattern.compile("^(?:([A-Za-z]+) )?Backpack \\(Slot #(\\d+)\\)$");
	private static final Pattern OVERVIEW_ENDER = Pattern.compile("(?i)ender chest page (\\d+)");
	private static final Pattern OVERVIEW_BACKPACK = Pattern.compile("(?i)backpack slot (\\d+)");

	/** The page key for a menu title ("ec:3", "bp:6", "vault"), or null when the menu is not a storage page. */
	public static String key(String title) {
		if (title == null) return null;
		String t = title.trim();
		Matcher m = ENDER.matcher(t);
		if (m.matches()) return "ec:" + (m.group(1) == null ? 1 : Integer.parseInt(m.group(1)));
		m = BACKPACK.matcher(t);
		if (m.matches()) return "bp:" + Integer.parseInt(m.group(2));
		if (t.equals("Personal Vault")) return VAULT;
		return null;
	}

	/** The "Storage" menu that lists Ender Chest pages and backpack slots. */
	public static boolean isOverview(String title) {
		return title != null && title.trim().equals("Storage");
	}

	/** Which page an icon in the Storage menu stands for, from its name ("Ender Chest Page 2", "Backpack Slot 6"), or null. */
	public static String overviewKey(String itemName) {
		if (itemName == null) return null;
		Matcher m = OVERVIEW_ENDER.matcher(itemName);
		if (m.find()) return "ec:" + Integer.parseInt(m.group(1));
		m = OVERVIEW_BACKPACK.matcher(itemName);
		if (m.find()) return "bp:" + Integer.parseInt(m.group(1));
		return null;
	}

	/** Name shown for a page. */
	public static String label(String key) {
		if (key == null) return "";
		if (key.equals(INVENTORY)) return "Inventory";
		if (key.equals(VAULT)) return "Personal Vault";
		if (key.startsWith("ec:")) return "Ender Chest " + key.substring(3);
		if (key.startsWith("bp:")) return "Backpack " + key.substring(3);
		return key;
	}

	/** Sort order: inventory, vault, Ender Chest pages, then backpacks, each by number. */
	public static int order(String key) {
		if (key == null) return Integer.MAX_VALUE;
		if (key.equals(INVENTORY)) return 0;
		if (key.equals(VAULT)) return 1;
		try {
			if (key.startsWith("ec:")) return 100 + Integer.parseInt(key.substring(3));
			if (key.startsWith("bp:")) return 1000 + Integer.parseInt(key.substring(3));
		} catch (NumberFormatException ignored) {
		}
		return 100_000;
	}

	/** One menu slot as seen for the row check: empty, or a stack with or without a SkyBlock id. */
	public record Cell(boolean empty, boolean hasId) {}

	/**
	 * Rows (of nine) that are only menu buttons and glass: every slot filled and none holds a
	 * SkyBlock item. Hypixel puts one such row on Ender Chest and backpack pages.
	 */
	public static boolean[] chromeRows(List<Cell> cells) {
		int rows = cells.size() / 9;
		boolean[] out = new boolean[rows];
		for (int r = 0; r < rows; r++) {
			boolean chrome = true;
			for (int c = 0; c < 9 && chrome; c++) {
				Cell cell = cells.get(r * 9 + c);
				if (cell.empty() || cell.hasId()) chrome = false;
			}
			out[r] = chrome;
		}
		return out;
	}

	/** Text a search looks through for one item: its name, its SkyBlock id as words, and extra text such as a book's enchants. */
	public static String searchText(String name, String id, List<String> extra) {
		StringBuilder sb = new StringBuilder();
		if (name != null) sb.append(name);
		if (id != null && !id.isEmpty()) sb.append(' ').append(id.replace('_', ' '));
		if (extra != null) for (String e : extra) sb.append(' ').append(e);
		return sb.toString().toLowerCase(Locale.ROOT);
	}

	/** True when every word of the query is in the item's search text (both lower case). Blank queries match nothing. */
	public static boolean matches(String searchText, String query) {
		if (query == null || query.isBlank() || searchText == null) return false;
		for (String w : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!searchText.contains(w)) return false;
		return true;
	}
}
