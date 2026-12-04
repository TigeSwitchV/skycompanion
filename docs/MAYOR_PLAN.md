# Mayor perks card (G29) plan

Show the current mayor's and minister's perks and which of Tige's activities they affect. Status: plan, waiting for Tige's answers (2026-11-30).

## What exists already
- Tab list reader `tab.mayor` (FiestaTracker) reads only the names "Mayor: X" / "Minister: Y".
- Calendar page shows Mayor and Minister name cards. Mayor events (Fishing Festival, Spooky, etc.) are marked uncertain when the mayor is only minister, because the minister has just one perk and the tab does not say which.
- Mining Fiesta analyzer (Cole) and slayer quest cost (Aatrox, Slashed Pricing) already use the mayor name.
- SkyHanni partly covers this (current mayor perks in a tooltip/menu); Tige keeps building our own as with the calendar.

## Key fact
A mayor wins with only some of their perk pool, and the minister keeps one perk. Names alone cannot say which perks are active.
Hypixel's public `api.hypixel.net/v2/resources/skyblock/election` (no key, no player data, same kind as the Bazaar and items fetches already used) gives the exact elected perks, the minister's perk, and the running election's candidates and votes. Checked 2026-11-30: Mayor Diaz (Shopping Spree, Stock Exchange, Volume Trading, Long Term Investment), Minister Diana (Huntress' Intuition).

## Proposal
- MP1 Source: election resource, fetched at most once an hour while on SkyBlock, cached in `config/coaltracker/election.json`. Tab names stay the fallback; with no fetch the card lists the mayor's whole perk pool marked "may have".
- MP2 Where: a "Mayor perks" block at the top of the Calendar page, plus an optional small HUD card (off by default).
- MP3 Activity tags: each perk tagged Mining / Fishing / Foraging / Slayer / Farming / Dungeons / Economy / Other from a bundled table; the skill dropdown filters to that skill; perks the mod already uses (Fiesta, Slashed Pricing) say so.
- MP4 Calendar fix: minister events become sure yes/no from the minister's real perk.
- MP5 Election: candidates with vote share and time left, on the same page.
- MP6 No website page, no chat messages.

Compliance: read only, public resource without a key, no player data, no packets.

## Tige's answers (2026-11-30) and what was built
1. Hypixel's public data. 2. HUD card kept, by default only on the private island. 3. Activity tags: yes. 4. Show the election. 5. Plus a website prediction page: when each special mayor is next, and when a mayor with each perk is likely back, from this data and public archives.

Built mod 3.42.0 + website 1.32.0 (decisions MP1-MP10 in TECHNICAL_DECISIONS.md). Archive: Hypixel SkyBlock Wiki election data modules, years 300-527, in `analytics` source `backend/src/mayorArchive.json` (raw copy in `mayor-data/elections-wiki.txt`).
