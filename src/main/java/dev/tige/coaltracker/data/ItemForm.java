package dev.tige.coaltracker.data;

/**
 * One SkyBlock item that counts toward a material.
 *
 * @param id      SkyBlock item id (custom_data "id")
 * @param name    item name as shown in sack messages
 * @param aliases other spellings of the name to accept
 * @param units   base items one of this form is worth
 * @param npc     NPC sell price of one item of this form
 */
public record ItemForm(String id, String name, String[] aliases, long units, double npc) {
	/** Coins per base unit when sold to an NPC. */
	public double npcPerUnit() {
		return npc / units;
	}
}
