package dev.tige.coaltracker.itemlist;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/**
 * Search, filters and sorting for the item list (3.21.0). Pure, unit tested.
 * <p>
 * Words match the item name or id first; items whose lore matches but whose name does not come
 * after them. Filters: {@code r:legendary} / {@code rarity:leg} (rarity starts with),
 * {@code t:drill} / {@code type:} (type text contains), {@code id:} (id contains), and
 * {@code -word} leaves out names with that word. Words in quotes stay together.
 */
public final class ItemSearch {
	private ItemSearch() {}

	public enum Sort {
		NAME("Name"), RARITY("Rarity"), PRICE("Price");

		public final String label;

		Sort(String label) { this.label = label; }
	}

	public record Query(List<String> words, List<String> not, String rarity, String type, String id) {
		public boolean blank() { return words.isEmpty() && not.isEmpty() && rarity == null && type == null && id == null; }
	}

	public static Query parse(String text) {
		List<String> words = new ArrayList<>(), not = new ArrayList<>();
		String rarity = null, type = null, id = null;
		for (String tok : tokens(text == null ? "" : text.toLowerCase(Locale.ROOT))) {
			int c = tok.indexOf(':');
			if (c > 0 && c < tok.length() - 1) {
				String k = tok.substring(0, c), v = tok.substring(c + 1);
				switch (k) {
					case "r", "rarity" -> { rarity = v.replace(' ', '_'); continue; }
					case "t", "type" -> { type = v; continue; }
					case "id" -> { id = v; continue; }
					default -> {}
				}
			}
			if (tok.startsWith("-") && tok.length() > 1) not.add(tok.substring(1));
			else if (!tok.isEmpty()) words.add(tok);
		}
		return new Query(words, not, rarity, type, id);
	}

	private static List<String> tokens(String s) {
		List<String> out = new ArrayList<>();
		StringBuilder cur = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < s.length(); i++) {
			char ch = s.charAt(i);
			if (ch == '"') {
				quoted = !quoted;
				continue;
			}
			if (Character.isWhitespace(ch) && !quoted) {
				if (cur.length() > 0) out.add(cur.toString());
				cur.setLength(0);
			} else cur.append(ch);
		}
		if (cur.length() > 0) out.add(cur.toString());
		return out;
	}

	/**
	 * The items to show, in order.
	 *
	 * @param category null for all
	 * @param rarity   null for any
	 * @param price    each item's price (0 = unknown); only used when sorting by price
	 */
	public static List<RepoItem> filter(List<RepoItem> items, String text, RepoItem.Category category, String rarity, Sort sort,
										ToDoubleFunction<RepoItem> price) {
		return filter(items, text, category, rarity, sort, price, true);
	}

	/** {@code cosmetics} false leaves out skins, dyes and furniture (3.21.3). */
	public static List<RepoItem> filter(List<RepoItem> items, String text, RepoItem.Category category, String rarity, Sort sort,
										ToDoubleFunction<RepoItem> price, boolean cosmetics) {
		Query q = parse(text);
		List<RepoItem> byName = new ArrayList<>(), byLore = new ArrayList<>();
		for (RepoItem it : items) {
			if (!cosmetics && it.cosmetic()) continue;
			if (category != null && it.category() != category) continue;
			if (rarity != null && !rarity.equals(it.rarity())) continue;
			if (q.rarity() != null && !it.rarity().toLowerCase(Locale.ROOT).startsWith(q.rarity())) continue;
			if (q.type() != null && !it.type().toLowerCase(Locale.ROOT).contains(q.type())) continue;
			if (q.id() != null && !it.id().toLowerCase(Locale.ROOT).contains(q.id())) continue;
			String name = it.plain().toLowerCase(Locale.ROOT), id = it.id().toLowerCase(Locale.ROOT);
			boolean excluded = false;
			for (String n : q.not()) if (name.contains(n)) excluded = true;
			if (excluded) continue;
			boolean inName = true, inLore = true;
			for (String w : q.words()) {
				if (!name.contains(w) && !id.contains(w.replace(' ', '_'))) inName = false;
				if (!it.search().contains(w)) inLore = false;
			}
			if (inName) byName.add(it);
			else if (inLore) byLore.add(it);
		}
		Comparator<RepoItem> cmp = comparator(sort, price);
		byName.sort(cmp);
		byLore.sort(cmp);
		byName.addAll(byLore);
		return byName;
	}

	static Comparator<RepoItem> comparator(Sort sort, ToDoubleFunction<RepoItem> price) {
		Comparator<RepoItem> byName = (a, b) -> a.plain().compareToIgnoreCase(b.plain());
		if (sort == Sort.RARITY) return Comparator.<RepoItem>comparingInt(RepoItem::rarityRank).reversed().thenComparing(byName);
		if (sort == Sort.PRICE && price != null) {
			return (a, b) -> {
				double pa = price.applyAsDouble(a), pb = price.applyAsDouble(b);
				boolean ha = pa > 0, hb = pb > 0;
				if (ha != hb) return ha ? -1 : 1;
				int c = Double.compare(pb, pa);
				return c != 0 ? c : byName.compare(a, b);
			};
		}
		return byName;
	}
}
