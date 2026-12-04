# Missing accessories finder: plan

Tige's request (2026-11-22): list every accessory Tige is missing, including soulbound ones, sorted cheapest to most expensive, with a short "how to get it" line for ones that cannot be bought, and a toggle that sorts soulbound accessories as free. **Built as mod 3.1.0 + app 1.19.0 (decisions AC1 to AC8).** Tige's answers: AH prices yes (craft cost later), coins per MP sort yes, next tier default with a max tier only option, daily download with bundled copy, website page too, capture sent.

## What the research found

| Need | Source | Notes |
| --- | --- | --- |
| Full accessory list, rarity, soulbound flag | Hypixel public items resource `api.hypixel.net/v2/resources/skyblock/items` (no key, no player data, ~4.8 MB) | 432 accessories, 111 soulbound (98 solo, 13 co-op). |
| How to get each one | Same resource, field `obtainment` | Official text for 403 of 432, e.g. "Upgraded by progressing through Romero's quest in The Park". The 29 without text are almost all discontinued. Contains `{npc:..}`, `{zone:..}`, `%%color%%` tokens the mod turns into plain names and colours. |
| Upgrade families (Talisman > Ring > Artifact > Relic) | NEU repo `constants/misc.json` `talisman_upgrades` (MIT licence, read-only) | 312 lower tiers mapped. Owning a higher tier means the lower ones are not "missing". |
| Discontinued / unobtainable accessories | NEU `ignored_talisman` (28 items: Crux, Bingo, Space, Master Skulls 8-10, etc.) | Hidden by default. |
| What Tige owns | The Accessory Bag menu, read when Tige opens it and flips its pages (same idea as the collection menu) | No API, no auto-opening, no clicks. Saved per SkyBlock profile. Needs one debug capture to confirm the menu title and page format. |
| Prices | Auction House lowest BIN, which the mod already reads on demand since 2.19.0 (cached 1 h) | **No accessory is sold on the Bazaar** (0 of 404 active ones are Bazaar products). Buyable ones are on the AH. |

After removing discontinued ones there are 404 active accessories; 158 are the top of a family or standalone.

## Proposed feature

- New dashboard page **Accessories** under the Account group.
- Reads the Accessory Bag pages as Tige flips through them; shows "bag last read <time>, pages 1-3 of 3" so stale data is obvious.
- Missing list, one row per family: the next tier above what Tige owns (or the lowest tier if none), name in rarity colour, price, Magical Power gained, and a tag: AH, Soulbound, No listings, Rift.
- Sort: cheapest first (default), most expensive first, and optionally coins per Magical Power.
- Toggle "Soulbound counts as free": off puts soulbound ones after the priced ones; on sorts them as 0 coins at the top.
- Every row can expand to show the official "how to get it" text; unpriced rows (soulbound, no AH listing) show it by default.
- Filters: hide Rift accessories, hide soulbound, show discontinued.
- Data: the items list and NEU upgrade list are fetched in the background at most once a day, with a copy bundled in the jar so it works offline. Nothing on the client thread.

## Rules check

Read-only: only reads a menu Tige opened. No packets sent or changed, no clicking, no auto-opening menus, no player API. The two web reads are public resource files of the same kind the mod already uses (Bazaar, Auctions, ninjune.dev). Lifetime file untouched; owned list goes in a new per-profile file.

## Questions for Tige

1. Prices from the AH lowest BIN (accessories are not on the Bazaar)? Optional extra: also work out "craft it yourself from Bazaar ingredients" cost and use whichever is cheaper. That needs NEU recipes for ~400 items and is a bigger job; recommended later, not now.
2. Add a "coins per Magical Power" sort next to cheapest first? Most tools sort that way because a cheap Common gives 3 MP and a Legendary gives 16.
3. Families: show only the next tier per family (recommended), or every missing tier?
4. Fetch the item list once a day with a bundled backup (recommended), or bundled only (goes stale when Hypixel adds accessories until the next mod update)?
5. Mod dashboard only (recommended), or a website page too?
6. Please run `/coaltracker debug`, open the Accessory Bag, flip through every page, then stop the capture, so the reader matches the real menu.
