# Feature Ideas, round 4

Fourth list of possible features (research of 2026-11-28, SkyCompanion mod 3.24.0, app 1.25.0). Pick by code.

## How this list was made

- Checked against `FEATURE_STATUS.md`, `CLAUDE.md` and project memory, so nothing already built is proposed.
- **Removed because built since round 3:** G16 feature health (3.18.0), G3 storage memory and search (3.20.0, /storage preview 3.23.0), G2 event calendar (3.10.0 + app 1.22.0), G6 buff expiry and cookie warning (3.11.0), G20 dailies (3.7.0), G21 wrong gear warning (3.17.0), S5 foraging tracker (3.14.0), S9 goals for any collection (3.16.0), S13 trophy fish and S14 fishing luck (3.8.0), A10 activity comparison (3.15.0). Also built off-list: item list and recipes (3.21.x), Spotify card (3.22.0), skill sections (3.12/3.13), HUD opacity (3.19.0), drop-down menus (3.9.0).
- **In progress, not repeated:** E3 Forge profit ledger (plan sent, `FORGE_LEDGER_PLAN.md`), S8 skill XP per hour (waiting on a mining capture, 3.21.2).
- **Folded away:** A9 "where your time goes" is mostly covered by A10 Compare skills; the leftover (a day timeline) is now A13. E5 item value tooltips is half covered by the item list (prices show on list items and R/U/W works on menu slots); the leftover is listed as E5 below.
- Unbuilt ideas keep **their old code**. New ideas continue the numbering: M22+, E12+, A11+, S15+, G24+.
- Weighted toward what you play: mining, fishing, **slayer**, **foraging**. Features other mods have are allowed; the "Others" column says who has it.

### Rule check used for every idea

Hypixel: no automation, no "significant advantage", no changing how the client talks to the server, no HUD information "normally unavailable to the player", plus the 2021 SkyBlock rules (no invisible entities, no movement changes, no cancelling vanilla actions, no automatic menu clicks). Project rules: read-only, never send or change packets or run commands for you, no X-ray or seeing through blocks (you accepted that), no Hypixel API polling for player data.

**Rule risk:** None = reads text Hypixel already shows you, or maths on your own data. Low = same, new kind of display. Borderline = ask first. Avoid = against the rules.
**Effort:** S = about a day, M = a few days, L = a week or more. Chat or menu based ideas need one capture from you first.

## Top picks

1. **S4 + S10. Slayer tracker with RNG meter.** Slayer is now the only activity you play with no tracker. It sits on the activity framework like fishing and foraging: bosses per hour, quest cost, drops and their value, profit per boss, kill time, slayer XP to next level, and RNG meter progress with an ETA at your bosses per hour. Works with Compare skills and the website for free.
2. **G23. Rare drop log (repeat).** One list of every RARE DROP, PET DROP, CRAZY RARE and RNG meter drop across mining, fishing, slayer and foraging, with date, Magic Find from the message, value at the time and "kills/catches since last". Gets much better once S4 exists.
3. **G26. Save backup and restore (new).** A daily zip of `config/coaltracker` and `coaltracker-lifetime.json`, last 7 kept, restore from the dashboard. You asked that the lifetime file must never break; this protects it against a bad update, a crash mid-write or a wrong file copied between PCs. Cheap and protects everything else.
4. **S12. Hunting and shards tracker (repeat).** Shards caught per hour by type and method, attribute levels from the Attribute menu you open, shards still needed and their Bazaar cost. Pairs with the foraging tracker on Galatea.
5. **G27. HUD layout per activity (new).** Save a HUD layout for mining, fishing, foraging, slayer and "anywhere"; the mod switches layout when the activity changes. Today every card shares one layout, and the list of cards keeps growing.

Quick wins (S effort, little or no capture needed): **G26** backups, **M18** personal bests (partly built), **M5** powder per hour (partly built), **A5** session notes and tags, **G15** coin values on chat lines, **G25** command and key cheat sheet, **E10** hours to afford.

**Challenges before you pick:**
- **E1 Real sales ledger** has been in the top 5 three times and never picked. I've moved it out of the top 5. If you don't want it, say so and I'll drop it from future lists instead of carrying it again.
- **The untested pile is still large.** About 25 versions (2.17.0 to 3.24.0) have not been confirmed in game, and LOLZ is behind kolee-laptop. One session with the Feature Health page open would confirm or break many of them at once, which is cheaper than adding more on top.
- **SkyHanni already has a slayer profit tracker and RNG meter display.** If you use theirs, the value of S4 is the long history, Compare skills and the website, which theirs lacks. Worth it only if you want that history.
- **G28 "What's new" screen** (below) would make every future update easier to test. It's small and could ride along with whatever you pick.

## Mining

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| M1 | Gear and stat change log (repeat) | Each change in Fortune / Speed / Pristine / tool starts a "setup period"; coins/hr before and after. Wrong gear warning (3.17.0) already reads armor, pet and equipment | S to M | None | Nobody over time |
| M5 | Powder per hour (repeat, quick win) 🟡 partly: chest powder/hr 3.5.0, Powders widget 2.15.0 | Powder per hour from all sources on a HUD line and per session | S | None | SkyHanni, Skyblocker live |
| M6 | Scatha and worm counter (repeat) | Spawns, kills, "since last Scatha", live Coleweight category | S | None | SkyHanni partly |
| M7 | Sack-full / inventory-full warning (repeat) | Warn once and log time mined while drops were lost | S | None | SkyHanni partly |
| M8 | Commission history (repeat) | Commissions per hour, rewards, skipped ones. Dailies (3.7.0) already reads the Commissions menu | M | None | SkyHanni, Skyblocker live |
| M9 | Crystal Nucleus run tracker (repeat) | Runs, time per run, parts, loot value | M | None | SkyHanni |
| M10 | Glacite Mineshaft and corpse tracker (repeat) | Shafts, type, corpses, loot value, coins per hour in shafts | M | None | SkyHanni, Skyblocker |
| M12 | Pristine proc log (repeat) | Real proc rate against the Pristine stat | S | None | Nobody over time |
| M13 | HotM perk planner (repeat) 🟡 partly: perks read in Break Ticks 3.2.0 | Powder still needed, cost of next levels, "hours of mining to afford" from your powder/hr | S to M | None | SkyHanni partly |
| M14 | Drill fuel cost in profit (repeat) | Fuel use per hour priced as an automatic expense (fuel is already read from the action bar) | S | None | Nobody |
| M16 | Flowstate tracker (repeat) | Average stacks, resets and why, best | S | None | SkyHanni |
| M18 | Personal bests (repeat, quick win) 🟡 partly: History bests since 2.1.0 | Best hour, best day, longest uptime streak, per material and method; chat line when you beat one | S | None | Nobody across sessions |
| M19 | "What should I mine now?" (repeat) | Ranks what you have actually mined by today's coins/hr: your own past rates times today's prices | S to M | None | Nobody (others use generic rates) |
| M20 | Lobby log (repeat) 🟡 partly: lobby saved per session 2.24.0 | Compare coins/hr in new vs old lobbies (Crystal Hollows lobbies decay) | S | None | Nobody |
| M21 | Fossil excavation profit log (repeat) | Scrap used, fossils and dust found, value per excavation. No solver | S to M | None. Never solve the grid | SkyHanni has the solver |
| M22 | Session coach (new) | After a session, up to three plain tips from your own numbers: "ability ready but unused 14 min", "coal share fell after 40 min, try a new lobby", "uptime dips after warps". Uses analytics already built | S to M | None | Nobody |

## Economy

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| E1 | Real sales ledger (repeat, see challenge) | Read Bazaar sell/claim, NPC sell and your own AH sale messages; actual vs estimated profit per day and week | M | None | Nobody ties sales to profit |
| E4 | Bazaar order watcher (repeat) | Remember your orders from "Manage Orders"; chat note when undercut. Never touches orders | M | None | SkyHanni colours only while open |
| E5 | Prices on every tooltip (repeat, smaller now) 🟡 partly: item list tooltips 3.21.0 | Bazaar, lowest BIN, NPC and craft cost on any item tooltip in any menu, not only list items | S | None | SkyHanni, Skyblocker, NEU |
| E6 | Net worth from what you've opened (repeat, smaller now) | Storage (3.20.0), sacks (3.3.0) and accessories are already valued; add inventory, armor, pets, purse and bank into one total with a history chart | M | None | Skyblocker, SkyHanni |
| E8 | Best form to sell, every material (repeat) | Raw vs enchanted vs block after crafting cost, for all materials | S to M | None | SkyHanni per item |
| E9 | Purse ledger (repeat) | Purse changes from the sidebar, split by source per day | M | None | Nobody keeps history |
| E10 | Hours to afford (repeat, quick win) | For any goal item, hours of your best activity that pay for it at your real coins/hr | S | None | Nobody |
| E11 | Bits shop value (repeat, skipped by Tige 2026-11-29) | Coins per bit for each bits shop item; best buy with your bits balance from the tab list | S | None | SkyHanni |
| E12 | Minion snapshot (new) | When you open a minion, read its type, tier, fuel, storage and time since last collect; Minions page with estimated coins/day per minion and total. Only from menus you open | M | None | SkyHanni partly |
| E13 | Craft profit finder (new) | The item list already has every NEU recipe and price. Rank crafts by profit (ingredient buy cost vs sell price), filterable to things you can craft from what Storage and Sacks say you own | S to M | None | NEU craft cost, nobody ranks with your stock |
| E14 | Price history for any item (new) | Sell-time chart (2.20.0) covers 3 items. Keep a light price history for anything you've looked at or own, chart it in the item list (hover an item, press H) | S to M | None | SkyHanni partly, websites |
| E15 | Spending ledger (new, pairs with E1) | Bazaar buys, AH buys, NPC buys and slayer quest costs from your own chat lines; coins in vs coins out per week | S to M | None | Nobody |

## Analytics and website

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| A3 | Discord summary (repeat) ✅ **Built, mod 3.35.0** | Session recap to your own webhook, off by default | S | None | Some mods |
| A5 | Session notes and tags (repeat, quick win) | Note or tag on a session, filter by tag | S | None | Nobody |
| A6 | Live session page (repeat) | Website page that follows the session in progress, readable on your phone through server mode | S to M | None | Nobody |
| A8 | Monthly and yearly report (repeat) | Weekly page for months and "year in review" | S | None | Nobody |
| A11 | All goals in one place (new) | One page with every goal you've set (collections, Coleweight, coins, skill levels) and each ETA, sorted by soonest | S | None | Nobody |
| A12 | Export to spreadsheet (new) | CSV download of sessions, sales and goals from the website and `/coaltracker export` | S | None | Nobody |
| A13 | Day timeline (new, rest of A9) | A bar per day showing what you did when (mining, fishing, slayer, foraging, idle) with coins/hr per block | S | None | Nobody |

## Other skills and activities

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| S4 | Slayer tracker (repeat, top pick) | Bosses per hour, quest cost, drops, profit per boss, kill time, XP to next level | M | None | SkyHanni (live, no history) |
| S10 | RNG meter progress (repeat, with S4) | Read the meter from chat and the RNG menu you open; ETA to the selected drop | S | None | SkyHanni display |
| S12 | Hunting and shards tracker (repeat, top pick) | Shards per hour by type and method; attribute levels from the Attribute menu; shards still needed and cost | M | None | SkyHanni partly |
| S2 | Farming tracker (repeat) | Crops/hr, coins/hr, pests, visitors, contests | M | None | SkyHanni (very deep) |
| S6 | Dungeon run log (repeat) | Floor, score, time, chest loot value, profit per run. No solvers or map | M | None | Skyblocker |
| S7 | Kuudra profit log (repeat) | Runs, tier, chest value, key cost, profit | M | None | Skyblocker, SkyHanni |
| S15 | Fishing costs in profit (new) | Bait used (inventory count drops while fishing) priced as an expense, so fishing profit/hr is net like mining | S | None | Nobody |
| S16 | Bestiary progress (new) | From the Bestiary menu you open: kills to next tier per mob, and kills/hr for slayer, fishing creatures and hunting mobs during sessions | M | None | SkyHanni partly |
| S17 | Foraging upgrades planner (new) | Like the mining "what-if" calculator (2.19.0) for foraging: what Sweep / Foraging Fortune upgrade adds most logs/hr per coin, from your own rates | M | None | Nobody |

## General quality of life

| ID | Idea | What it does | Effort | Rule risk | Others |
| --- | --- | --- | --- | --- | --- |
| G23 | Rare drop log (repeat, top pick) | All rare drops across activities with value, Magic Find and "since last"; optional local screenshot on big drops | S to M | None | SkyHanni per activity |
| G1 | Chat filter and compactor (repeat) | Hide or stack spammy lines by type | S to M | None | SkyHanni, Skyblocker |
| G7 | Pet tracker (repeat) | Pet XP per hour, time to next level, from the tab Pet widget (already read for wrong gear) | S to M | None | SkyHanni partly |
| G8 | Cooldowns for every item (repeat, rest of it) 🟡 partly: drill only 2.22.0 | Same HUD element for other tools and weapons you use (axes, slayer weapons, Spirit Sceptre etc.) | S | None | SkyHanni, Skyblocker |
| G13 | Settings sync between PCs (repeat) | HUD layout, goals, routes, alerts shared through the Syncthing folder | S to M | None | Nobody |
| G15 | Coin values on chat lines (repeat, quick win) | Value on sack messages and RARE DROP lines | S | None | Skyblocker |
| G18 | Notification history (repeat) | Every alert the mod sent (ability, fuel, prices, goals, events, buffs, wrong gear) in one list with time | S | None | Nobody |
| G24 | Museum donation helper (new) | From the Museum menu you open: which items you own (Storage/Sacks memory) but haven't donated, and which missing ones are cheapest. Like the accessories finder | S to M | None | SkyHanni partly |
| G25 | Command and key cheat sheet (new, quick win) | Searchable dashboard page of every `/coaltracker` command and keybind, with what it does | S | None | Nobody |
| G26 | Save backup and restore (new, top pick) | Daily zip of all mod saves, last 7 kept, restore button; protects `coaltracker-lifetime.json` | S | None | Nobody |
| G27 | HUD layout per activity (new, top pick) | Saved HUD layouts for mining / fishing / foraging / slayer / anywhere, switched automatically by activity | S to M | None | SkyHanni partly (per island) |
| G28 | "What's new" and test list (new) | After an update, one screen listing what changed and what still needs an in-game check, linked to Feature Health | S | None | Nobody |
| G29 | Mayor perks card (new) | The calendar already reads the mayor and minister; show their perks and how they affect your activities (e.g. Cole = mining, Marina = fishing, Aatrox = slayer) | S | None | SkyHanni partly |

## Borderline or avoid (new this round)

| Idea | Verdict | Why |
| --- | --- | --- |
| Shard mob / hunting target highlight, lines to mobs | Avoid | Highlighting entities and drawing to them is the "see through walls" category |
| Minion "collect all" or auto sell buttons | Never | Automation and sends clicks for you |
| Bazaar "flip this" one-click buy/sell | Never | Command or menu actions for you |
| Profile viewer for other players | Never | Needs Hypixel API polling for player data (project rule) |
| Slayer boss spawn alert sound or boss HP bar | Low | Boss HP is already shown by Hypixel; a sound alert on spawn is fine if you want it, ask first |
| Anything X-ray, ESP, automatic, minimaps | Never | Same as earlier rounds |

## Open questions for Tige

1. Slayer: which bosses and tiers do you run, and do you use SkyHanni's slayer tracker today? (asked in round 3, still open)
2. E1 sales ledger: keep it on the list or drop it for good?
3. Hunting/shards: do you do it enough to want a tracker?
4. Would you rather do one test session with Feature Health first, or go straight to a new feature?

## Sources
- SkyHanni changelogs 7.25.0 and 7.26.0 (Jun 2026, no new tracker features): https://modrinth.com/mod/skyhanni/version/7.26.0
- Hypixel SkyBlock wiki changelogs: https://hypixelskyblock.minecraft.wiki/w/Changelog/2026/May_11
- Hypixel Allowed Modifications: https://support.hypixel.net/hc/en-us/articles/6472550754962/
- Earlier rounds: `FEATURE_IDEAS.md`, `FEATURE_IDEAS_2.md`, `FEATURE_IDEAS_3.md`; status from `FEATURE_STATUS.md`

## Log
- 2026-11-28: first version written from research (no code changed).
