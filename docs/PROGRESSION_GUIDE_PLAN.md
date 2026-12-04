# Progression guide and loadout page: plan

Tige's request of 2026-12-02: a page that shows the best loadout for each stage of the game, what you already have, and what is still missing. Mostly mining, built so other activities can be added later. Visual reference: SkyblockOverhaul's (SBO) Diana guide (stage stepper, armor/equipment/pet/hotbar slots, red "missing" markers, item detail with enchants and upgrades, Buy link, attribute list with Must/Should/Can tags, "Based on the guide by ..." credit bar). Content reference: Mining Cult's Discord progression guides.

**Status: plan only. Nothing is built.** Visual concepts: the artifact "Progression Guide Concepts".

## 1. What the page does

1. **Stage stepper** across the top of the right side (for example: Step 1 Dwarven start, Step 2 Mithril and powder, Step 3 Crystal Hollows gems, Step 4 Endgame). The mod suggests the stage you are on (the first stage with a missing *Must* item) and you can click any stage.
2. **Loadout panel** on the left: Armor (4), Equipment (4), Pets (1 to 3), Tools/hotbar (1 to 4). Every slot shows the guide's item for the selected stage with a state:
   - green tick: you have it, with the right enchants and upgrades;
   - yellow dot: you have it, but enchants, reforge, gems or recomb are missing;
   - red plus (faded icon): missing;
   - blue "in storage": you own it but it is not on you (from Storage memory).
3. **Item detail card** for the clicked slot: name, slot, state pill, what it adds (for example "+45 Mining Fortune"), price (Bazaar / lowest BIN / craft cost), a short why-line from the guide, then **Enchants to apply** and **Upgrades to apply** as chips, each chip ticked or not from the item you own.
4. **Stage checklist** under the stepper: the non-item steps of the stage (HotM tiers and perks, powder targets, Magical Power, collections). Ticked automatically when the mod can read them, by hand otherwise.
5. **Summary box**: Items 6 of 13, Enchants 21 of 38, Upgrades 3 of 20, total cost to finish the stage, and the cheapest next upgrade.
6. **Credit bar** at the bottom, the same way SBO credits worldcraft_uwu: "Based on the <guide> by <author>" plus an Open guide link.
7. **Method switch** (mining only): Coal and Hard Stone / Gemstones / Mineshafts / Powder. The best loadout is different per method, and Tige's main method (coal + Hard Stone in the Crystal Hollows) would otherwise get the gemstone answer.

## 2. What already exists and can be reused

| Need | Existing piece | Notes |
| --- | --- | --- |
| Worn armor, held tool, pet | `gear/Gear` (wrong gear warning, 3.17.0), `pets/Pets` (3.38.0) | SkyBlock ids from custom data, pet from tab list. Confirmed in captures. |
| Equipment (necklace, cloak, belt, gloves) | `gear/Gear` reads the /equipment menu when you open it | Remembered per profile. Menu layout still unconfirmed by a capture. |
| Enchants on an item | `ticks/TickReader` already reads the `enchantments` tag | Same read-only custom data; add reforge (`modifier`), recomb (`rarity_upgrades`), gems (`gems`), hot potato books. |
| Items you own but are not wearing | `storage` (Storage memory, 3.20.0 / 3.23.0) | Ender chest, backpacks, vault, inventory, as last seen. |
| HotM tiers and perks | `ticks/HotmText` (3.2.0) | Needs your HotM capture (still pending from Break Ticks). |
| Magical Power | `accessories` (3.1.x, MP cost estimate 3.30.0) | A stage step like "Reach 1,000 MP" ticks itself and links to the Accessories page. |
| Prices | `economy` Bazaar, `AuctionPrices` (lowest BIN), `crafts` (craft cost) | Same sources as the upgrade calculator. |
| "How much more coins/hr" | `upgrade` what-if calculator (2.19.0) | Only for coal and gems, as you chose. Shown on the detail card when it applies. |
| Item icons and recipes | `itemlist` (3.21.x, NEU repo) | Real item icons on the slots; click "Recipe" to open the recipe view. |
| Saving up for an item | `afford` (hours to afford), All goals page | "Set as goal" on the detail card. |
| Wrong gear sets | `gear/GearStore` | Button "Use this stage as my Mining gear" fills the wrong gear warning set. |

So the new parts are only: the guide file and its loader, the "does my item match" check, and the page itself.

## 3. Where the guide content comes from (the hard part)

The page is easy. Keeping a correct, current guide for every stage and method is the real work, and it never ends (every Hypixel mining update changes it).

| Source | Can we put it in the mod? | Notes |
| --- | --- | --- |
| Mining Cult Discord guides | **Only with their permission.** | Discord cannot be read from here, and copying their guide without asking is not OK. If you ask them and they say yes, we credit them in the bar exactly like SBO does. |
| SkyKings "The Ultimate Mining Guide" (updated 13 Nov 2026) | Reference only (no licence stated) | Gives the stage order (Gold Mine, Deep Caverns, Dwarven Mines, Crystal Hollows, Glacite Tunnels, Mineshafts), upgrade order "tool first, then pet, then armor and equipment", pet per method (Scatha gems/chests, Mithril Golem mithril, Glacite Golem mineshafts, Bal topaz). Its per-stage gear lists load by script and could not be read. |
| Fandom SkyBlock wiki | Yes, with credit (CC BY-SA) | Item stats and requirements. Not a progression order. |
| NotEnoughCoins gemstone guide | Reference only | Says gem setups are very method-specific; no stage list. |
| You | Yes | You know what you actually use. |

**Suggested way:** the guide lives in one JSON file per activity (`progression/mining.json`) shipped in the jar, with a daily update from this project's own file later if you want. We write it together: I draft it from public sources, you correct it (or paste in Mining Cult's lists if they allow it). Each stage, slot and item can carry its own note and source.

File shape (draft):

```json
{
  "activity": "mining", "method": "gemstone",
  "credit": {"guide": "Mining Cult gemstone guide", "author": "...", "url": "..."},
  "stages": [
    {"id": "endgame", "name": "Endgame",
     "goal": "Topaz in 4 ticks with Flow State",
     "slots": {
       "helmet": {"item": "DIVAN_HELMET", "alt": ["GLOSSY_MINERAL_HELMET"], "tag": "must",
                  "enchants": {"PRISTINE": 5, "PROTECTION": 5},
                  "upgrades": ["recomb", "reforge:jaded", "gems:perfect_amber"],
                  "note": "..."}},
     "steps": [{"text": "HotM 10", "check": "hotm.tier>=10"},
               {"text": "1,000 Magical Power", "check": "mp>=1000"}]}
  ]
}
```

## 4. Simpler options (please pick)

| Option | What you get | Effort | Upkeep |
| --- | --- | --- | --- |
| **A. Full page like SBO** (recommended if you will help keep the guide right) | Stepper, slots, detail card with enchants/upgrades, checklist, prices, credit bar | L | Guide file per method, every mining update |
| B. Checklist only | Per stage a list of items and steps that tick themselves. No slot panel, no enchant chips | M | Same guide file, but shorter (no enchant lists) |
| C. My loadout vs. a target | No stages at all: you save a "dream loadout" once (or copy a friend's), and the page shows what is missing with prices | S | None (you choose the target) |
| D. Use an existing mod | "SkyBlock Progression Guide" by Sw1ftz (Fabric, MC 26.1.x, client side) already shows best gear per skill including Mining, next upgrade and missing accessories | none | none |

**Challenge:** option D exists, but it is on 26.1.x (not 26.2), has almost no downloads, does not do stages, and reads your API key. I do not think it replaces this, but you may want to look at it first. Also, option C is much cheaper than A and needs no guide upkeep; A's value is the stage path and the "why" notes, which only matter if the guide stays correct.

## 5. Rules check (Hypixel rules and project rules)

- Read-only: items, enchants, reforges and gems come from item data the game already sent you. HotM and /equipment are read only when you open them. The mod never opens a menu for you.
- No packets sent. The **Buy** button must not run a command for you. Proposal: clicking Buy copies `/ahs Divan's Drill` (or `/bz <item>`) to the clipboard and shows a toast "Copied, paste in chat". A one-click run (like the storage page click, ST9) would need your OK as another exception.
- No automation, no auto-swap of gear, no wardrobe use.
- No Hypixel player API.

## 6. Build order (once you say go)

1. **Owned-item reader**: one `ItemFacts` record (id, enchants, reforge, recomb, gems, potato books, stars) from worn, hotbar, equipment memory, pet, storage memory. Tests on captured items.
2. **Guide format + loader** with tests, plus the mining guide for one method first (your choice).
3. **Matching**: per slot have / partial / missing / in storage, per chip done or not, stage summary and cost.
4. **Page**: new dashboard page "Progression" (Mining section, also in All), stepper, slots, detail card, checklist, credit bar.
5. **Tie-ins**: Set as goal, Use as Mining gear set, Recipe, Copy buy command, upgrade calculator gain.
6. Other methods, then other activities (fishing, foraging, slayer) as separate guide files. Diana is skipped because SBO already does it and you run SBO.

Website page: not planned unless you want it (the mod page covers it).

## 7. Open questions for Tige

1. **Which option** (A full page, B checklist, C dream loadout, D other mod)?
2. **Which mining methods**, and which first? Coal + Hard Stone, Gemstones, Mineshafts, Powder. Or one general "mining progression" path for everyone?
3. **Guide content**: will you ask Mining Cult for permission to use their guides (then we credit them), or should I draft from public sources and you correct it?
4. **Stage**: let the mod suggest your current stage (first stage with a missing Must item) and you can click others, OK?
5. **What counts as owned**: only worn + inventory (like SBO), or also ender chest, backpacks and vault from Storage memory (shown as "in storage")? I recommend including storage.
6. **Buy button**: copy the /ahs or /bz command to the clipboard (sends nothing, recommended), or run it on click (needs an exception)?
7. **Must / Should / Can tags** per item like SBO's attribute page: yes or no?
8. Mod page only, or also a website page?

## Sources

- SkyblockOverhaul Diana guide screenshots (Tige, 2026-12-02)
- SkyKings, The Ultimate Mining Guide: https://skykings.net/guides/mining
- NotEnoughCoins gemstone mining guide: https://notenoughcoins.pages.dev/guides/gemstone-mining-guide
- SkyBlock Progression Guide mod by Sw1ftz: https://www.modpackindex.com/mod/237696/skyblock-progression-guide
- Fandom SkyBlock wiki: https://hypixel-skyblock.fandom.com/wiki/Pickaxes

## Log
- 2026-12-02: plan written. Tige chose A (4x1 columns, gemstone + coal, Mining Cult with full credit, menus not API, storage counts, copy buy command, no tags yet, mod + website). Built mod 3.58.0 + app 1.34.0 with empty guides; waiting for the Mining Cult text.
