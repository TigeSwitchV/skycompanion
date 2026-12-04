# Wrong gear warning (G21): plan

Tige's pick of 2026-11-27: warn when an activity starts and the armor or pet you are wearing belongs to another skill. One switch per skill (Mining, Fishing, Foraging). Warning only: the mod never swaps gear, opens the wardrobe or sends anything.

## What the mod can already see (no new hooks)

| Thing | Source | Confirmed in captures? |
| --- | --- | --- |
| 4 armor pieces | Your own equipment slots, SkyBlock id from custom data (same reader as `InventoryScanner.skyblockId`) | Yes, ids such as DIVAN_HELMET, GLOSSY_MINERAL_BOOTS, HELIX_ARMOR_CHESTPLATE, SLUG_BOOTS, MOOGMA_LEGGINGS |
| Armor stats | Item lore (Mining Fortune, Sea Creature Chance, Foraging Fortune ...) | Lore lines read elsewhere in the mod |
| Active pet | Tab list Pet widget "[Lvl 100] Scatha" and chat "You summoned your [Lvl 100] Scatha!" | Yes (Scatha, Flying Fish, Slug, Sloth) |
| Equipment (necklace, cloak, belt, gloves) | Only from the /equipment menu when you open it | Not captured |
| Activity start | Existing detectors: mining (mining area + first block), fishing (own bobber + catch), foraging (log pickups) | Yes |

## Options for "what counts as wrong gear"

A. **Saved loadout per skill (recommended).** A "Save what I'm wearing as my Mining gear" button (same for Fishing and Foraging). When that skill starts, any piece or pet that differs is named in the warning. Exact, nothing to maintain, works for any set including future ones. Downside: one click per skill to set up; nothing warns until you save.

B. **Automatic rule.** A piece is wrong if its lore stats only boost another skill (for example Sea Creature Chance while mining). Pets from a small built-in list (Scatha, Mithril Golem, Glacite Golem, Bal ... = mining; Flying Fish, Megalodon, Squid ... = fishing). No setup, but a mixed piece or a pet missing from the list gets it wrong, and the pet list needs updating when Hypixel adds pets.

C. Both: the saved loadout when there is one, the automatic rule otherwise.

## Proposed behaviour (to confirm)

- One chat line when the activity starts, for example: `[CoalTracker] Wrong gear for Mining: Slug Boots, pet Flying Fish (saved: Divan Boots, Scatha)`.
- At most once per session and skill; again only if you swap to another wrong piece.
- Switches on each skill's settings area (Mining Settings, plus a Fishing and Foraging switch), default on.
- No HUD card, no sound.

## Open questions

1. Option A, B or C?
2. Check armor + pet only, or also equipment (only known after you open /equipment) and held tool?
3. Warn on the first block / cast / log (the activity has started), or already when you warp into a mining area (before you start)?
4. Chat line only, or also a short on-screen title?
