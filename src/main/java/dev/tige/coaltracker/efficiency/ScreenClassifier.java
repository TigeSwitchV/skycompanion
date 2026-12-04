package dev.tige.coaltracker.efficiency;

import java.util.Locale;

/**
 * Sorts an open screen into a {@link ScreenKind} from its class name and title. No game classes,
 * so it is unit tested. Menu titles come from Tige's captures; anything not listed is UNKNOWN
 * rather than being forced into a category.
 */
public final class ScreenClassifier {
	private ScreenClassifier() {}

	/** Titles (lower case, "contains") of chest-style menus that are inventory management. */
	private static final String[] STORAGE = {
			"sack", "storage", "ender chest", "backpack", "view stash", "personal vault", "chest", "trash"};

	/** Titles of chest-style menus the mod knows are something else. */
	private static final String[] KNOWN_OTHER = {
			"skyblock menu", "commission", "heart of the mountain", "bazaar", "collection", "the forge", "forge",
			"drill anvil", "your skills", "profile", "recipe", "craft item", "fast travel", "warp", "settings",
			"pickaxe ability", "auction", "shop", "abiphone", "trades", "upgrade", "powder", "crystal", "museum"};

	public record Result(ScreenKind kind, String label) {}

	public static final Result NONE = new Result(ScreenKind.NONE, null);

	/**
	 * @param className  the screen's simple class name (unobfuscated in Minecraft 26.2)
	 * @param container  true for chest-style menus (they have a title worth reading)
	 * @param title      the screen title with colour codes removed, or null
	 */
	public static Result classify(String className, boolean container, String title) {
		String cls = className == null ? "" : className;
		String t = title == null ? "" : title.trim();
		String lower = t.toLowerCase(Locale.ROOT);
		if (cls.contains("Disconnected")) return new Result(ScreenKind.OTHER_KNOWN, "Disconnected");
		if (cls.contains("Loading") || cls.contains("ReceivingLevel") || cls.contains("Progress") || cls.contains("Connect"))
			return new Result(ScreenKind.LOADING, "Loading screen");
		if (cls.equals("PauseScreen")) return new Result(ScreenKind.PAUSE, "Game menu");
		if (cls.equals("InventoryScreen") || cls.equals("CreativeModeInventoryScreen")) return new Result(ScreenKind.INVENTORY, "Inventory");
		if (cls.equals("ChatScreen") || cls.equals("InBedChatScreen")) return new Result(ScreenKind.OTHER_KNOWN, "Chat");
		if (container) {
			for (String s : KNOWN_OTHER) if (lower.contains(s) && !lower.contains("sack")) return new Result(ScreenKind.OTHER_KNOWN, t);
			for (String s : STORAGE) if (lower.contains(s)) return new Result(ScreenKind.INVENTORY, t);
			return new Result(ScreenKind.UNKNOWN, t.isEmpty() ? "Menu" : t);
		}
		return new Result(ScreenKind.UNKNOWN, cls.isEmpty() ? "Screen" : cls);
	}
}
