# Feature Ideas, round 5

Fifth list of possible features, functional and visual (research of 2026-12-01, SkyCompanion mod 3.50.0, app 1.33.0). Pick by code. No code changed.

## How this list was made

- Checked against `CLAUDE.md`, `FEATURE_STATUS.md`, `FEATURE_IDEAS.md` to `_4.md`, `VISUAL_IDEAS.md` and project memory, so nothing built is proposed again.
- **Removed because built since round 4:** A3 Discord summary (3.35.0), S4 + S10 slayer + RNG meter (3.36.0), S6 dungeon run log (3.37.0), G7 pet tracker (3.38.0), E10 hours to afford (3.41.0), G29 mayor perks (3.42.0), M22 coach (3.26.0), G26 backups (3.27.0), E12 minions (3.28.0), A11 all goals (3.29.0), E13 craft profit (3.31.0), G25 cheat sheet (3.32.0, chat only), G27 HUD per activity (3.34.0), E3 forge ledger (3.25.0). Visuals V1, V2, V3, V5, V7, V9 (3.43.0 to 3.49.0). Off-list: all mining islands and drops (3.48.0), Diana tracker (3.50.0).
- **Skipped by you, not repeated:** M6 Scatha counter (Scatha-Pro does it), E11 bits shop, G25 dashboard page. Plans kept in `SCATHA_PLAN.md` / `BITS_SHOP_PLAN.md` if you change your mind.
- Unbuilt ideas keep **their old code** and are listed short. New ideas continue the numbering: M23+, E16+, A14+, S18+, G30+, V17+.
- "Others" says whether SkyHanni or Skyblocker already does it on 26.2.

### Rule check used for every idea

Hypixel allowed modifications + the 2021 SkyBlock rules: no automation, no menu clicks or commands sent for you, no changing what the client sends, nothing hidden shown (no ESP, X-ray, mob/ore highlights through walls), no movement changes, no cancelling vanilla actions. Project rules: read-only, never send or change packets, no Hypixel API polling for player data. Every idea below reads chat, tab, sidebar, menus you open or your own saved data, and only draws on your own screen.

**Rule risk:** None = reads what Hypixel already shows you or maths on your own data. Low = same, new kind of display. **Size:** S = about a day, M = a few days, L = a week or more.

## Top 5

| # | Idea | Kind | Size | Why now | Others |
| --- | --- | --- | --- | --- | --- |
| 1 | **G23 Rare drop log** (repeat) **Built in 3.54.0 (2026-12-02)** | Functional | S to M | Every activity now has a tracker (mining, fishing, foraging, slayer, dungeons, Diana). One list of every RARE / PET / CRAZY RARE / RNG drop with date, Magic Find, value then and "kills/catches since last" finally has data from everywhere. Feeds toasts, Home and the recap | SkyHanni per activity, no shared history |
| 2 | **V4 Session recap card + PNG** (repeat, last open visual top pick) | Visual | M | Recap is still chat text. A card at session end with the hover graph (V3), top drops, efficiency, coach tips and personal-best badges; "Save image" to coaltracker-debug and optional attach to the Discord summary (A3) | None |
| 3 | **G30 Search everything (Ctrl+K)** (new) | Functional + visual | S to M | The dashboard now has 50+ pages and many settings. One search box that jumps to any page, setting, command, goal or item list entry. Settings search is included | None for our pages |
| 4 | **M23 Mining island comparison** (new) | Functional | S | 3.48.0 opened tracking on every mining island. Coins/hr, uptime and top drops per island (Crystal Hollows vs Dwarven/Glacite vs Crimson glowstone vs End) from your own sessions, so you can see which pays best right now at today's prices | None |
| 5 | **V17 HUD sparklines** (new) | Visual | S | A tiny 10 to 30 min coins/hr line inside the tracker cards (and slayer, fishing, foraging, Diana cards) so you see the trend at a glance without opening the dashboard. Follows the accent (V1) and the Animations switch (V5) | None |

**Quick wins** (S, no capture needed): M23, V17, **V22** HUD snap guides, **V23** number format + colour-blind charts, **E16** price alerts for any item, **A5** session notes, **G15** coin values on chat lines, **G28** what's new + test list.

## Challenges before you pick

- **The untested pile is bigger than ever.** About 30 versions since 2.17.0 are not confirmed in game, including slayer, dungeons, Diana, pets and all the visual work. Slayer, dungeons, minions and Diana each still need a capture. One play session with **Feature Health** open would confirm or break many at once. **G28** (what's new + test list) would turn that into a checklist; I'd pair it with whatever you pick.
- **E1 Real sales ledger:** I asked in round 4 whether to keep or drop it and got no answer. It's parked below this time. Say "drop" and it goes for good, or "keep" and it comes back.
- **G30 vs more pages:** the mod keeps growing sideways. Before adding many more pages, search (G30) and a tidy-up of what's rarely used may help more than another tracker.
- **S12 Hunting/shards:** you said you want it later as its own tracker. Still listed, not in the top 5.
- **Old jars on LOLZ:** several older skycompanion jars still need deleting there (memory says 3.42.0 to 3.48.0). Two copies of the mod loading at once would break testing of anything new.

## Mining

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| M23 | Mining island comparison (new, top pick) | Per-island page: coins/hr, uptime, coal/gem share, top 3 drops, best session; "best island today" re-priced with today's prices | S | None | None |
| M24 | Ore spread per session (new) | Pie of what each session's coins came from (ore type, Hard Stone, gems, chests, events) so method changes are clear; uses existing session data | S | None | None |
| M1 | Gear and stat change log (repeat) | Setup periods with coins/hr before and after a gear change | S to M | None | Nobody over time |
| M5 | Powder per hour, all sources (repeat, partly built) | One powder/hr line and per-session total | S | None | SkyHanni, Skyblocker live |
| M7 | Sack/inventory full warning (repeat) | Warn once, log time mined while drops were lost | S | None | SkyHanni partly |
| M8 | Commission history (repeat) | Commissions per hour and rewards; Dailies already reads the menu | M | None | SkyHanni, Skyblocker live |
| M9 / M10 | Nucleus runs, Glacite Mineshaft + corpse log (repeat) | Runs, time, loot value, coins/hr | M | None | SkyHanni, Skyblocker |
| M12 | Pristine proc log (repeat) | Real proc rate vs stat | S | None | Nobody over time |
| M13 | HotM perk planner (repeat, partly) | Powder cost of next levels, hours to afford from your powder/hr | S to M | None | SkyHanni partly |
| M14 | Drill fuel cost in profit (repeat) | Fuel use per hour as an automatic expense | S | None | Nobody |
| M16 | Flowstate tracker (repeat) | Average stacks, resets, best | S | None | SkyHanni |
| M18 | Personal bests (repeat, partly) | Best hour/day/streak per material, island and method; toast when beaten | S | None | Nobody across sessions |
| M19 | What should I mine now (repeat) | Your own past rates times today's prices. M23 covers it per island; M19 adds per material | S to M | None | Generic rates only |
| M20 | Lobby log (repeat, partly) | New vs old lobby coins/hr | S | None | Nobody |
| M21 | Fossil excavation profit log (repeat) | Scrap used vs fossils/dust value. Never a solver | S to M | None | SkyHanni has a solver |

## Economy

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| E16 | Price alerts for any item (new, quick win) **Built 3.52.0 (2026-12-01)** | 2.20.0 alerts cover 3 items. From the item list, press a key on any item to set "tell me when it's above/below X"; shown as a toast | S | None | SkyHanni partly |
| E17 | Unclaimed money reminder (new) | From menus and chat you already see: filled Bazaar orders not claimed, sold/expired AH listings, full minions (E12), ready forge slots (E3). One "money waiting" card on Home and a toast on join. Never claims for you | S to M | None | SkyHanni partly (per menu) |
| E18 | Essence tracker (new) | Essence gained from dungeons, Diana, slayer and salvaging, valued at Bazaar, per session and per day | S | None | SkyHanni partly |
| E5 | Prices on every tooltip (repeat, smaller) | Bazaar, BIN, NPC and craft cost on any tooltip | S | None | SkyHanni, Skyblocker, NEU |
| E6 | Net worth from what you've opened (repeat) | Storage + sacks + accessories + inventory + pets + purse/bank in one total with history | M | None | Skyblocker, SkyHanni |
| E8 | Best form to sell, every material (repeat) | Raw vs enchanted vs block after crafting cost | S to M | None | SkyHanni per item |
| E9 | Purse ledger (repeat) | Purse changes by source per day | M | None | Nobody keeps history |
| E14 | Price history for any item (repeat) | Light history for items you've looked at; chart in the item list | S to M | None | SkyHanni partly |
| E15 | Spending ledger (repeat) | Coins in vs out per week from your own buy lines | S to M | None | Nobody |
| E4 | Bazaar order watcher (repeat) | Remember orders from Manage Orders, toast when undercut. Never touches orders | M | None | SkyHanni while open |

## Analytics and website

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| A14 | Session timeline (new) | A scrubbable strip per session: drops, pauses, warps, ability casts, buffs, events, gear changes, with coins/hr above it. Hover shows what happened | M | None | None |
| A15 | "Play time plan" for goals (new) | Type "2 h a day" and every goal ETA (A11) turns into a calendar date | S | None | None |
| A5 | Session notes and tags (repeat, quick win) | Note or tag a session, filter by tag | S | None | Nobody |
| A6 | Live session page (repeat) | Website page following the current session, phone-friendly via server mode | S to M | None | Nobody |
| A8 | Monthly and yearly report (repeat) | Weekly page for months and "year in review" (pairs with V15) | S | None | Nobody |
| A12 | Export to spreadsheet (repeat) | CSV of sessions, drops and goals | S | None | Nobody |
| A13 | Day timeline (repeat) | A bar per day: what you did when, coins/hr per block | S | None | Nobody |

## Other skills and activities

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| S12 | Hunting and shards tracker (repeat, you want it later) | Shards/hr by type and method, attribute levels from the menu, shards still needed and cost | M | None | SkyHanni partly |
| S18 | Kuudra and slayer HUD layouts (new, small) | G27 layouts cover mining/fishing/foraging; add Slayer, Dungeons and Diana layouts now those trackers exist | S | None | None |
| S2 | Farming tracker (repeat) | Crops/hr, pests, visitors, contests | M | None | SkyHanni (deep) |
| S7 | Kuudra profit log (repeat) | Runs, tier, chest value, key cost | M | None | Skyblocker, SkyHanni |
| S15 | Fishing costs in profit (repeat) | Bait used as an expense so fishing profit is net | S | None | Nobody |
| S16 | Bestiary progress (repeat) | Kills to next tier from the menu, kills/hr in sessions | M | None | SkyHanni partly |
| S17 | Foraging upgrade planner (repeat) | What-if calculator for foraging stats | M | None | Nobody |

## General quality of life

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| G23 | Rare drop log (repeat, top pick) | All rare drops across activities, value, Magic Find, "since last"; optional local screenshot on big drops | S to M | None | SkyHanni per activity |
| G30 | Search everything, Ctrl+K (new, top pick) | One box: pages, settings, commands, goals, items. Arrow keys + Enter | S to M | None | None |
| G31 | Mod performance panel (new) | Feature Health gets a "cost" column: ms per frame used by HUD, readers and renders, with a warning if SkyCompanion goes over budget. Guards against a repeat of the 3.0.0 lag | S | None | None |
| G32 | Settings export / import file (new, **built in mod 3.53.0**) | One file with HUD layouts, theme, goals, routes and alerts to copy between LOLZ and kolee-laptop by hand (smaller than G13 sync) | S | None | Nobody |
| G28 | What's new + test list (repeat, recommended) | After an update: what changed and what still needs an in-game check, linked to Feature Health | S | None | Nobody |
| G1 | Chat filter and compactor (repeat) | Hide or stack spammy lines | S to M | None | SkyHanni, Skyblocker |
| G8 | Cooldowns for every item (repeat, partly) | Drill done; add axes, slayer weapons, wands | S | None | SkyHanni, Skyblocker |
| G13 | Settings sync between PCs (repeat) | Through the Syncthing folder. G32 is the hand-copy version | S to M | None | Nobody |
| G15 | Coin values on chat lines (repeat, quick win) | Value on sack and RARE DROP lines | S | None | Skyblocker |
| G18 | Notification history (repeat) | Every toast/alert in one list; V2 toasts make this more useful | S | None | Nobody |
| G24 | Museum donation helper (repeat) | Owned but not donated, cheapest missing | S to M | None | SkyHanni partly |

## Visual

| ID | Idea | What it does | Size | Risk | Others |
| --- | --- | --- | --- | --- | --- |
| V4 | Session recap card + PNG (repeat, top pick) | Card at session end, save as image, optional Discord attach | M | None | None |
| V17 | HUD sparklines (new, top pick) | Tiny coins/hr trend line in each activity card | S | None | None |
| V18 | Card accent per activity (new) | Mining cards amber, fishing blue, slayer red, foraging green, Diana gold (all editable); the dashboard section colours match | S | None | None |
| V19 | Dashboard density switch (new) | Comfortable / Compact rows and smaller tiles for a small window or GUI scale 2 | S | None | None |
| V20 | Rarity colours in our own lists (new) | Drop lists, rare drops, slayer/Diana loot coloured by item rarity with the rarity dot | S | None | Skyblocker does it in vanilla slots, not in our pages |
| V21 | Friendly empty states (new) | Pages with no data show an icon, one line on how to fill them ("Mine for 5 minutes to see this") instead of blank tables. Helps testing too | S | None | None |
| V22 | HUD editor snap guides (new, quick win) **Built 3.51.0** | Cards snap to screen edges, centre and each other, with alignment lines and arrow-key nudge | S | None | SkyHanni has a basic grid |
| V23 | Number format + colour-blind charts (new) | 1.2M vs 1,200,000 vs 1.2m; a colour-blind safe chart palette option | S | None | None |
| V24 | Progress bar for long jobs (new, **built 3.55.0**) | Price fetches, backups, NEU repo load show a slim bar on the dashboard top edge instead of freezing silently | S | None | None |
| V6 | Compact HUD style (repeat) | Slim bar per element beside Cards and Classic | S to M | None | None |
| V8 | Goal progress rings (repeat) | Ring with % on Goals, Home and pinned HUD goal | S | None | None |
| V10 | HUD peek key (repeat) | Hold a key to expand the card into a big view | M | None | None |
| V11 | Coin pop-ups (repeat) | "+1,240" rising beside the card per pickup, off by default | S | None | SkyHanni names only |
| V12 | Goal celebration (repeat) | Short on-screen confetti + toast on goal/milestone | S | None | None |
| V13 | Crosshair ability ring (repeat) | Ring fills while the ability recharges | S | None | Skyblocker on hotbar |
| V14 | Route line polish (repeat) | Flowing line to next waypoint, gradient, distance label. Your own points only | S to M | None | Static in others |
| V15 | SkyCompanion Wrapped (repeat) | Weekly/monthly story screen, mod + website | M | None | None |
| V16 | Clean screenshot mode (repeat) | One key hides all but chosen cards | S | None | Vanilla F1 |

## Parked (waiting on your answer)

| ID | Idea | Why parked |
| --- | --- | --- |
| E1 | Real sales ledger | Top 5 three times, never picked; keep or drop? |
| S8 | Skill XP per hour | Waiting on a mining action bar capture since 3.21.2 |

## Challenged or skipped (new this round)

| Idea | Verdict | Why |
| --- | --- | --- |
| Diana burrow guess arrows / waypoint to the next burrow | Avoid | Guessing from particles and drawing a line there is a solver; Hypixel's own spade already points. Our Diana tracker stays a profit log |
| Glowing outline on rare sea creatures / slayer minibosses | Never | Entity highlight is ESP |
| "Claim all" for unclaimed money (E17) | Never | Clicks for you. E17 only reminds |
| Auto-switch to the right gear | Never | Automation. Wrong gear warning stays a warning |
| Custom sounds for every notice | Weak | Toasts already cover it; a sound per toast kind can be a setting inside V2 if you want it |
| Light theme | Skip (again) | Same reason as VISUAL_IDEAS: harder to read over dark caves |
| Inventory/slot overlays (rarity backgrounds, slot numbers) | Skip | Skyblocker and SkyHanni do it well |
| Public leaderboard of SkyCompanion users | Skip | Needs a server and other players' data; outside a personal client mod |

## Open questions for Tige

1. Which ideas do you want (codes)? Top 5 or anything else.
2. Do you want a test session with Feature Health (and G28) before more features?
3. E1 sales ledger: keep or drop for good?
4. V18: are you happy with a colour per activity, or should everything keep your one accent?

## Sources

- Hypixel Allowed Modifications: https://support.hypixel.net/hc/en-us/articles/6472550754962/
- Hypixel SkyBlock wiki news and changelogs: https://hypixelskyblock.minecraft.wiki/w/Hypixel_SkyBlock_Wiki:News
- SkyHanni versions on Modrinth: https://modrinth.com/mod/skyhanni/version/7.26.0
- Earlier rounds: `FEATURE_IDEAS.md` to `_4.md`, `VISUAL_IDEAS.md`; status from `FEATURE_STATUS.md`

## Log
- 2026-12-01: first version written (no code changed), against mod 3.50.0 / app 1.33.0.
