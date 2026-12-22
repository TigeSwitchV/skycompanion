package dev.tige.coaltracker.crafts;

import dev.tige.coaltracker.itemlist.ItemRepo;
import dev.tige.coaltracker.itemlist.RepoItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bait Boxes (idea S27, SkyBlock 0.28): is it cheaper to craft a box or to buy the bait that is in it? Pure:
 * which bait a box holds and how much is read from the box's own lore in the item list ("Open up this handy box
 * to obtain Whale Bait x160."), so a new box or a changed amount needs no mod update. Prices come from
 * {@link CraftPrices}, so they follow the Craft Profit settings.
 */
public final class BaitBoxes {
	private BaitBoxes() {}

	private static final Pattern CONTENTS = Pattern.compile("Open up this handy box to obtain (.+? Bait) x([\\d,]+)\\.");

	/** What a box holds. */
	public record Contents(String bait, int count) {}

	/**
	 * One box: coins to craft it, to buy the same amount of its bait, and to buy the box ready made. NaN: no price
	 * (nobody sells it, or fewer a week than the player's setting).
	 */
	public record Box(String id, String bait, int count, CraftPrices.Unlock unlock, double craft, double buyBait, double buyBox,
					  List<CraftPrices.Line> lines) {
		/** Coins crafting saves against buying the bait, below 0 when buying is cheaper; NaN when it cannot be compared. */
		public double saves() { return unlock == CraftPrices.Unlock.LOCKED ? Double.NaN : buyBait - craft; }
	}

	/** The bait in a box, or null when the item is not a Bait Box. */
	static Contents contents(List<String> lore) {
		Matcher m = CONTENTS.matcher(String.join(" ", lore).replaceAll("§.", "").replaceAll("\\s+", " "));
		return m.find() ? new Contents(m.group(1), Integer.parseInt(m.group(2).replace(",", ""))) : null;
	}

	/** Every craftable Bait Box in the item list, the one crafting saves most on first; boxes without a comparison last. */
	public static List<Box> of(ItemRepo repo, CraftPrices prices) {
		Map<String, Contents> boxes = new HashMap<>();
		Map<String, String> baitIds = new HashMap<>();
		for (RepoItem it : repo.all()) {
			if (it.type().equals("BAIT")) baitIds.put(it.plain(), it.id());
			Contents c = it.search().contains("open up this handy box") ? contents(it.lore()) : null;
			if (c != null) boxes.put(it.id(), c);
		}
		List<Box> out = new ArrayList<>();
		for (Map.Entry<String, Contents> e : boxes.entrySet()) {
			String id = e.getKey();
			Contents c = e.getValue();
			CraftPrices.Cost cost = prices.craftCost(id);
			if (cost == null) continue;
			String bait = baitIds.get(c.bait());
			out.add(new Box(id, c.bait(), c.count(), cost.unlock(), cost.coins(),
					bait == null ? Double.NaN : prices.buyUnit(bait) * c.count(), prices.buyUnit(id), cost.lines()));
		}
		out.sort((a, b) -> {
			boolean na = Double.isNaN(a.saves()), nb = Double.isNaN(b.saves());
			if (na || nb) return na && nb ? a.bait().compareTo(b.bait()) : na ? 1 : -1;
			return Double.compare(b.saves(), a.saves());
		});
		return List.copyOf(out);
	}

	/** How many boxes are cheaper to craft than their bait is to buy. */
	public static long craftWins(List<Box> boxes) {
		return boxes.stream().filter(b -> b.saves() > 0).count();
	}
}
