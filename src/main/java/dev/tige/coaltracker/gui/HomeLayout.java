package dev.tige.coaltracker.gui;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Which cards the Home page shows and in what order (V9, 3.49.0), plus the grid maths for
 * dragging. Pure and tested: the screen and the settings only call these.
 */
public final class HomeLayout {
	private HomeLayout() {}

	/** The cards a new player starts with (Tige's suggested defaults of 2026-12-01). */
	public static final List<HomeCard> DEFAULT = List.of(HomeCard.COINS_TODAY, HomeCard.COINS_HOUR, HomeCard.GOAL,
			HomeCard.COOKIE, HomeCard.NEXT_EVENT, HomeCard.DAILIES);

	/** The saved list as cards: null means the defaults; unknown names and repeats are skipped. */
	public static List<HomeCard> cards(List<String> saved) {
		if (saved == null) return DEFAULT;
		Set<HomeCard> out = new LinkedHashSet<>();
		for (String s : saved) {
			if (s == null) continue;
			try {
				out.add(HomeCard.valueOf(s));
			} catch (IllegalArgumentException ignored) {
				// a card name this version does not know: skipped (and dropped on the next change)
			}
		}
		return List.copyOf(out);
	}

	static List<String> names(List<HomeCard> cards) {
		List<String> out = new ArrayList<>(cards.size());
		for (HomeCard c : cards) out.add(c.name());
		return out;
	}

	/** Cards not on the page yet, in catalog order (the "Add a card" list). */
	public static List<HomeCard> missing(List<String> saved) {
		List<HomeCard> on = cards(saved), out = new ArrayList<>();
		for (HomeCard c : HomeCard.values()) if (!on.contains(c)) out.add(c);
		return out;
	}

	public static List<String> add(List<String> saved, HomeCard c) {
		List<HomeCard> list = new ArrayList<>(cards(saved));
		if (!list.contains(c)) list.add(c);
		return names(list);
	}

	public static List<String> remove(List<String> saved, HomeCard c) {
		List<HomeCard> list = new ArrayList<>(cards(saved));
		list.remove(c);
		return names(list);
	}

	/** The list with {@code c} moved to position {@code to} (clamped). */
	public static List<String> move(List<String> saved, HomeCard c, int to) {
		List<HomeCard> list = new ArrayList<>(cards(saved));
		if (!list.remove(c)) return names(list);
		list.add(Math.max(0, Math.min(to, list.size())), c);
		return names(list);
	}

	/** The order shown while {@code c} is dragged over slot {@code to}: the others make room. */
	public static List<HomeCard> preview(List<HomeCard> cards, HomeCard c, int to) {
		List<HomeCard> list = new ArrayList<>(cards);
		if (!list.remove(c)) return cards;
		list.add(Math.max(0, Math.min(to, list.size())), c);
		return list;
	}

	/** Columns of the grid for a content width: 3 on a normal window, 2 when narrow, 1 when tiny. */
	public static int columns(int width) {
		return width >= 420 ? 3 : width >= 250 ? 2 : 1;
	}

	/**
	 * The slot (0 .. n-1) nearest to a point in grid coordinates, for dropping a dragged card.
	 * Points past the end go to the last slot; above or left of the grid to the first.
	 */
	public static int slotAt(double px, double py, int cols, int tileW, int tileH, int gap, int n) {
		if (n <= 0) return 0;
		int col = (int) Math.floor((px + gap / 2.0) / (tileW + gap));
		int row = (int) Math.floor((py + gap / 2.0) / (tileH + gap));
		col = Math.max(0, Math.min(cols - 1, col));
		row = Math.max(0, row);
		return Math.min(n - 1, row * cols + col);
	}

	/**
	 * Coins earned today: saved sessions that started since local midnight, plus the running
	 * session's coins. The running session is left out of the saved ones so it never counts twice.
	 */
	public static double coinsToday(List<dev.tige.coaltracker.analytics.SkillCompare.Lite> saved, String liveId, double liveCoins, long now, ZoneId zone) {
		long midnight = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();
		double sum = Math.max(0, liveCoins);
		for (var l : saved) if (l.startedAt() >= midnight && (liveId == null || !liveId.equals(l.id()))) sum += l.coins();
		return sum;
	}
}
