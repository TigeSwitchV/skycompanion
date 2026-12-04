# Forge profit ledger (E3) plan
Plan for a read-only Forge profit ledger in SkyCompanion, built on mod 3.24.0.

## What already exists (audit 2026-11-28)
- Tab list "Forges:" widget is read already (MiningUtils, DailyText): "N) EMPTY" and "N) Item: Ready!" confirmed in captures. Working-slot text ("N) Item: <time>") not captured yet.
- NEU repo recipes are loaded for the item list (ItemRepo, Recipe.Forge: inputs, output, count, duration).
- Bazaar quotes (sell + buy) and AH lowest BIN (accessories) are fetched already.
- HotM lore read shows Quick Forge level 20 (30 % faster).
- Captures show Tige with 5 forge slots, mostly EMPTY.

## Proposed design
- F1. Start: a slot goes EMPTY to "Item: <time>" on the tab list. Logged with recipe inputs at the price of that moment.
- F2. Collect: a Ready (or working) slot goes EMPTY. Logged with the output value at that moment. Inventory pickup confirms when no menu blocks it.
- F3. Cost = recipe inputs (Bazaar buy or AH BIN) + coin cost. Value = output (Bazaar sell per price setting, or AH BIN). Profit per forge and per slot-hour (real start-to-ready time, else recipe time minus Quick Forge).
- F4. "What to forge" table: every repo forge recipe ranked by profit per slot-hour at current prices.
- F5. Dashboard page "Forge" (Economy group): live slots, history, totals per week, ranking. forge-ledger.json per profile, additive.
- F6. Nothing sent, no clicks, no menu automation. Only tab list, menus Tige opens, chat, public prices.

## Tige's answers (2026-11-28)
1. Forges regularly, anything. 2. Ranking: yes. 3. Buy order and instabuy, switchable. 4. Its own section in the mod menu plus a website page. 5. Capture made (to be read).

Built as mod 3.25.0 + app 1.26.0; decisions FL1 to FL9 in TECHNICAL_DECISIONS.md.

## Log
- 2026-11-28: plan written after audit, no code changed.
- 2026-11-28: built mod 3.25.0 + app 1.26.0 from Tige's answers.
