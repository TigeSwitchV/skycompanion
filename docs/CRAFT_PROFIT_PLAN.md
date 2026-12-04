# Craft profit finder (E13): plan

Tige's pick of idea E13 on 2026-11-29. Thread "Add craft profit". Built in mod 3.31.0 (decisions CP1 to CP8).

## Audit (mod 3.30.0)

- The item list (3.21.0, `itemlist`) already holds every NEU recipe as `Recipe.Crafting` (3x3 grid, output count, `crafttext` such as "Requires Coal Collection VII").
- Prices already exist: Bazaar quotes (`BazaarPrices`, instasell + instabuy, no weekly volume yet), AH lowest BIN (`AuctionPrices`, read only when asked, max once an hour), NPC prices (`Sacks.index()`).
- What you own: `itemlist/Prices.owned()` already counts Storage pages + inventory + sacks per profile, as last seen.
- `forge/ForgePrices.rank()` (3.25.0, "What to Forge") already ranks forge recipes by profit with buy-order/instabuy and instasell/sell-offer settings. Craft profit is the same maths for crafting recipes, so it reuses that code instead of new pricing.
- Collection tiers: only from the collection menus the player opens (3.16.0), so "recipe unlocked" can only be known for collections that were read.

## Overlap

- Coflnet's craft flips page (sky.coflnet.com/crafts) already ranks crafts by profit, with sales volume, live, and their mod filters by unlocked collections.
- NEU and Skyblocker show the craft cost of one item in its tooltip. Nobody ranks crafts by what is already in your storage and sacks.

## Proposal

1. Dashboard page "Craft Profit" (General): crafting recipes ranked by profit per craft = output sell value minus ingredient buy cost. Columns: item, cost, sell, profit, margin %, craftable now (from your stock).
2. Switch "From my stock": only recipes you can make from what Storage + Sacks say you own, with how many times, and profit counted against selling the ingredients instead of buying them.
3. Item list tooltip line on craftable items: "Craft cost X · profit Y".
4. Settings: buy = buy order / instabuy, sell = instasell / sell offer / AH BIN after tax; Bazaar-only switch (AH BIN is noisy).
5. Locked recipes: hidden when a read collection tier is too low, shown with "unlock?" when the collection was never read.

Read-only. Nothing crafted, bought or clicked. No new network calls except adding weekly volume from the Bazaar endpoint already fetched (if chosen).

## Open questions

1. Still worth building given Coflnet's page? (Recommended: yes, but only the stock angle + tooltip, small.)
2. Crafting only, or also NPC shop trades? Forge stays on its own page.
3. Hide crafts with low Bazaar weekly volume (needs volume added)?
4. One level only, or price ingredients at the cheaper of buy vs craft?
5. Website page too, or mod only?

## Tige's answers (2026-11-29)

1. Yes, build it. 2. NPC shop trades too. 3. Yes, hide low-volume crafts. 4. Also check whether an ingredient is cheaper to craft than to buy. 5. Mod only.
