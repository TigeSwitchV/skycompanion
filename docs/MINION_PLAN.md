# Minion snapshot plan (E12)

Plan 2026-11-28. Tige's answers (same day): 1 yes, 2 measured + an estimate from tier and drop prices, 3 storage at Bazaar up to capacity then hopper NPC, 4 skip, 5 build now. Built as mod 3.28.0 (decisions MN1 to MN7).

## Audit
- No minion code in the mod yet. `ItemRepo` already tags minion items (`*_GENERATOR_N`), prices come from the existing Bazaar/NPC/AH services.
- Captures only show the Crafted Minions menu (minion limit 29/32 and 24/32 on two readings). No minion menu has been captured: `DebugCapture.MENU_KEYWORDS` has no "minion".
- Tige runs SkyHanni and Skyblocker. SkyHanni already has: "Last emptied" time over each minion, hopper held coins in the menu, a collect message listing what was taken. Nobody has an overview of every minion with coins/day and "full in".

## Proposal
- Read only from a minion menu the player opens: name + tier (title, e.g. "Coal Minion IX"), storage contents and slots, fuel (item + time left from lore), upgrades, hopper held coins, time between actions if the lore shows it.
- Remember when the storage was emptied (storage goes from items to empty while the menu is open).
- Rate per minion: measured = items gained / time between two visits (counts fuel, upgrades, beacon, pets, everything) when storage was not full and nothing was taken in between. Before a second visit: estimate from time between actions x fuel boost.
- Minions page in the dashboard: one row per minion (island position as key), tier, fuel left, storage fill now (estimated), full in, coins/day, last opened; total coins/day at the top.
- New file `minions.json`. Lifetime file untouched.
- No clicks, no packets, no commands. Same pattern as Sacks/Storage.

## Open questions
1. Still want it, given SkyHanni covers the per-minion bits?
2. Rate: measured with estimate fallback (recommended)?
3. Price: hopper minions at NPC price, others at the normal sell setting (recommended)?
4. Extras: chat reminder when a minion is estimated full? Website page? (recommended: neither for now)
5. Capture: build blind with every reading logged to the capture file and verify on first use (recommended), or a tiny capture build first.
