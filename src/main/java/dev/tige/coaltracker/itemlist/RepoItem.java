package dev.tige.coaltracker.itemlist;

import java.util.List;

/**
 * One item from the NotEnoughUpdates repo, trimmed to what the item list needs (3.21.0).
 *
 * @param id        repo id ("ENCHANTED_COAL", "BAL;4" for a Legendary Bal pet, "EFFICIENCY;5" for a book)
 * @param name      display name with § colour codes
 * @param plain     display name without codes
 * @param lore      lore lines with § codes
 * @param search    lower-case plain name + lore, for lore search
 * @param legacyId  the old 1.8 item name the repo uses ("skull", "diamond_pickaxe")
 * @param model     the item_model Hypixel sends ("minecraft:coal", "hypixel_skyblock:item/..."), or null
 * @param texture   base64 player-head texture, or null
 * @param color     leather dye colour, or -1
 * @param glint     enchant glint
 * @param wiki      first wiki link, or null
 * @param craftText requirement text such as "Requires: Coal III", or ""
 * @param rarity    "LEGENDARY" etc., or "" when unknown
 * @param type      item type words from the rarity line ("DRILL", "ACCESSORY"), or ""
 * @param hidden    NPC and mob entries: only used as recipe sources, not listed
 * @param cosmetic  skins, pet skins, dyes and furniture/decorations (can be hidden from the list)
 * @param where     NPC location text ("Hub 12, 70, -40"), or ""
 * @param recipes   recipes stored in this item's file (an NPC's shop and a mob's drops live here too)
 */
public record RepoItem(String id, String name, String plain, List<String> lore, String search, String legacyId, int damage,
					   String model, String texture, int color, boolean glint, String wiki, String craftText,
					   String rarity, String type, Category category, boolean hidden, boolean cosmetic, String where, List<Recipe> recipes) {

	public enum Category {
		WEAPON("Weapons"), ARMOR("Armor"), TOOL("Tools"), ACCESSORY("Accessories"), PET("Pets"), MINION("Minions"),
		BOOK("Books"), OTHER("Other");

		public final String label;

		Category(String label) { this.label = label; }
	}

	/** Rarity order for sorting and filters; unknown is -1. */
	public static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE",
			"SPECIAL", "VERY_SPECIAL", "ULTIMATE", "ADMIN");

	public int rarityRank() { return RARITIES.indexOf(rarity); }

	/** The id the Bazaar and Auction House use: pets "PET:BAL:LEGENDARY", books "ENCHANTMENT_EFFICIENCY_5". */
	public String priceId() {
		int semi = id.indexOf(';');
		if (semi < 0) return id;
		String base = id.substring(0, semi), n = id.substring(semi + 1);
		if (category == Category.PET) {
			try {
				int t = Integer.parseInt(n);
				if (t >= 0 && t <= 5) return "PET:" + base + ":" + RARITIES.get(t);
			} catch (NumberFormatException ignored) {
			}
			return id;
		}
		if (category == Category.BOOK) return "ENCHANTMENT_" + base + "_" + n;
		return id;
	}

	/** Leather/dye colour code of a rarity, for drawing the rarity bar. */
	public static char rarityColor(String rarity) {
		return switch (rarity) {
			case "UNCOMMON" -> 'a';
			case "RARE" -> '9';
			case "EPIC" -> '5';
			case "LEGENDARY" -> '6';
			case "MYTHIC" -> 'd';
			case "DIVINE" -> 'b';
			case "SPECIAL", "VERY_SPECIAL", "ADMIN" -> 'c';
			case "ULTIMATE" -> '4';
			default -> 'f';
		};
	}
}
