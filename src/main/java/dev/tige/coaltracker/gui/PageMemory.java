package dev.tige.coaltracker.gui;

import java.util.HashMap;
import java.util.Map;

/**
 * NV4 (4.0.0-beta.20): each dashboard page remembers how far it was scrolled, and the item pages their search
 * text, so coming back to a page (or reopening the dashboard) lands where you left it. Kept in memory until the
 * game closes. A page whose numbers follow the sidebar skill is remembered per skill, and each Settings tab on its
 * own. Pure, so it is unit tested; the dashboard decides which place it is showing.
 */
public final class PageMemory {

	private final Map<String, Integer> scrolls = new HashMap<>();
	private final Map<String, String> queries = new HashMap<>();

	/**
	 * The key of one place: the page, plus the sidebar skill when the page shows that skill's numbers
	 * ({@code skill} null for All or a skill-neutral page), plus the Settings tab ({@code tab} below 0 for none).
	 */
	public static String key(String page, String skill, int tab) {
		StringBuilder b = new StringBuilder(page);
		if (skill != null) b.append('|').append(skill);
		if (tab >= 0) b.append('#').append(tab);
		return b.toString();
	}

	/** How far the place was scrolled when last seen; 0 for a place never seen. */
	public int scroll(String key) {
		return key == null ? 0 : scrolls.getOrDefault(key, 0);
	}

	public void scroll(String key, int scroll) {
		if (key == null) return;
		if (scroll <= 0) scrolls.remove(key);
		else scrolls.put(key, scroll);
	}

	/** The search text an item page held when last seen; empty for none. */
	public String query(String page) {
		return page == null ? "" : queries.getOrDefault(page, "");
	}

	public void query(String page, String query) {
		if (page == null) return;
		if (query == null || query.isBlank()) queries.remove(page);
		else queries.put(page, query);
	}

	public void clear() {
		scrolls.clear();
		queries.clear();
	}
}
