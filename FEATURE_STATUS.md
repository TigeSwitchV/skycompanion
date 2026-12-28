# Feature Status

Truthful status of every feature. Last updated 2026-11-14 (2.5.2 built: dashboard pages also show the top two drops plus Misc with an option to list what is inside, and pie slices are back in true proportion, both asked for by Tige. Tige has run 2.5.0/2.5.1 and seen the pies; other 2.2.0 to 2.5.2 features are not confirmed in a game).

Status words:

- **Planned**: not started.
- **Implemented**: code written and compiles.
- **Unit tested**: automated tests pass.
- **Reader seen in game**: every piece of Hypixel text the feature reads matched in Tige's real play after the feature last changed (from `feature-health.json`; see "Reader evidence from play, QA1" at the end). It shows the text still reads, not that the numbers are right, so it is not complete.
- **Verified in game**: Tige confirmed it on Hypixel. Only this counts as complete.
- **Partial** or **Blocked**: with a note saying why.

## Existing in 1.3.0

No in-game test results are recorded in the project, so nothing here is marked verified yet. "Unit tested" means the counting logic is covered by the 30 automated tests added in 1.3.1; the parts that read the live game (inventory scan, chat hook, location, HUD drawing) are not. Tige, if you have been using 1.3.0 and these work, say so and they will be marked.

| Feature | Status | Notes |
| --- | --- | --- |
| Coal collection per hour | Unit tested | Inventory, sacks and stash merged into one counter |
| Hard Stone collection per hour | Unit tested | |
| Compacted forms counted in base units | Unit tested | 1.3.1 accepts both "Enchanted Coal Block" and "Enchanted Block of Coal"; real wording still to be confirmed from a capture |
| Sack gains from chat hover | Unit tested | 1.3.2 fixes every sack gain being counted twice (found in Tige's capture, covered by a test built from the real message). Removals ignored |
| Material stash overflow | Replaced in 1.5.0 by stash menu readings, see below. Old note: Partial | Credited to last material gained, which is a guess. The capture shows the message this relies on does not reach the mod when SkyHanni is installed, so it is likely inactive for Tige |
| Coins and coins per hour | Implemented | Single total, no tax, silent NPC fallback when prices are missing |
| Price source choice (instant sell, sell offer, NPC) | Implemented | |
| Bazaar price refresh every 20 s | Implemented | 1.3.1 shows "not loaded, using NPC" or "stale" on the HUD (label logic unit tested) |
| Session and lifetime views | Implemented | |
| Lifetime save file, compatible across versions | Unit tested | Load, unknown-field preservation, backup and delete-to-reset covered |
| Idle pause after 30 s | Unit tested | |
| Manual pause, reset | Unit tested | |
| Crystal Hollows only mode | Implemented | |
| Draggable HUD | Implemented | |
| Commands | Implemented | |

## Suite features

| Area | Feature | Status |
| --- | --- | --- |
| Foundations | Unit test harness | Unit tested (108 tests pass in the build) |
| Foundations | Diagnostic capture tool | Verified in game 2026-11-14 for chat, tab list, sidebar, inventory and block changes. Menu capture and the snapshot command have not been exercised yet |
| Foundations | Package restructure, event bus, background storage, HUD model | Unit tested. 1.4.0 ran in Tige's game and wrote the second capture; Tige has not yet said whether the HUD, commands and lifetime totals looked right |
| Tracking | Data-driven material registry | Unit tested (29 materials in 1.5.0) |
| Tracking | Mithril, Titanium, 12 gemstones, Glacite, Tungsten, Umber, Iron, Gold, Redstone, Lapis, Diamond, Emerald, Quartz, Cobblestone, Obsidian, Sulphur | Unit tested in 1.5.0. Not yet seen in a game. Still limited to the Crystal Hollows by the location rule |
| Tracking | Mining XP | Planned, needs investigation U5 |
| Tracking | Session survives warps and lobby swaps | Implemented in 1.5.0. Tige's 1.5.0 test did not include a warp |
| Tracking | Session start, pause, resume, stop, reset, auto-start after stop, optional idle end | Unit tested in 1.6.0, not yet run in a game |
| Tracking | Extra tracked areas (`/coaltracker area`) | Unit tested in 1.6.0 for the rule itself; area names other than Crystal Hollows are unverified |
| Storage | Session history files and timeline, `/coaltracker history` | Unit tested in 1.6.0, not yet run in a game |
| Accounting | Per-source quantities (inventory, sacks, material stash), `/coaltracker sources` | Verified in game by Tige on 2026-11-14 with 1.5.0. Totals are kept per source; a full event history comes with session storage in Phase 3 |
| Accounting | Confirmed versus estimated | Partial: everything counted is confirmed; nothing is estimated yet, so there is no separate estimated figure |
| Accounting | Unresolved bucket | Unit tested in 1.5.0 for stash growth not yet read from the menu; shown on the HUD |
| Accounting | Material Stash snapshots and reconciliation | Verified in game by Tige on 2026-11-14 with 1.5.0 ("numbers look right"); the third capture shows the two readings it used |
| Accounting | De-duplication across sources | Unit tested: inventory to sack, stash to inventory, sack to inventory (exact match only). Sack removal wording unverified |
| Economy | PriceManager with Bazaar provider and bundled NPC prices | Unit tested in 1.7.0, not yet run in a game |
| Economy | Bazaar tax (default 1.25%), selling method per material, `/coaltracker prices` comparison, refresh interval, price cache on disk | Unit tested in 1.7.0 for the pricing rules and cache loading; the commands and the live fetch are not yet run in a game |
| Economy | Expenses and profit (`/coaltracker expense`), coins per material | Unit tested in 1.7.0, not yet run in a game |
| Economy | Local price history (one reading per half hour; 90 days and raw quotes since 2.20.0, anywhere on SkyBlock) | Unit tested; shown on the dashboard Analytics page and the website Sell timing page (app 1.15.0) |
| Analytics | Analytics page: recent and session coins per hour, uptime, graphs of rate and coins over the session, comparison with the previous session and the average of the last ten | Unit tested in 2.1.0 for the numbers. Tige ran 2.1.0 and said it looks good (2026-11-14) |
| Analytics | Local price graph for the top material | Implemented in 2.1.0; needs at least two half-hourly readings to appear |
| Analytics | Session History page (list, details of a picked session, comparison with the current one), personal bests | Unit tested in 2.1.0 for contents. Tige ran 2.1.0 and said it looks good (2026-11-14) |
| Analytics | Export to CSV and JSON (History page buttons, `/coaltracker export`) | Unit tested in 2.1.0 for file contents. Not recorded whether Tige tried an export |
| HUD | Separate elements (tracker, collection, profit, mining stats, session timer) with saved position, size and visibility; `/coaltracker hud` | Unit tested in 1.8.0 for the text, defaults and old-position carry-over. Tige ran 1.8.0 and said it looks good (2026-11-14); which elements were turned on is not recorded |
| HUD | Editor: drag, corner or scroll resize, snapping, right-click show or hide, reset | Implemented in 1.8.0. Snapping and scale limits are unit tested. Tige ran 1.8.0 and said it looks good; not recorded whether resize and snapping were tried |
| HUD | Tracker and Collection elements name only the two drops earning the most coins; the rest are one "Misc" line (Tige's request, 2026-11-14) | Unit tested in 2.5.0. Not yet run in a game |
| GUI | Pie chart (default) or bar graph switch on the Profit Tracker and Collection pages; in 2.5.2 the pages show the top two drops plus Misc, with a "List the drops inside Misc" switch | Tige ran 2.5.0 and saw the pies (small slices were hard to see). 2.5.1 draws them at full screen resolution, larger, with lines between slices (the minimum slice size was removed in 2.5.2 at Tige's request); unit tested, not yet run in a game |
| HUD | XP and buff elements | Planned, with phases 7 and 9 |
| GUI | Dashboard window, dark theme, row kit (cards, tables, bars, toggles, sliders, cycles, buttons), scrolling, adapts to screen size | Tige ran 2.0.0 and said it looks good (2026-11-14) |
| GUI | Opening: M key (rebindable), `/miningsuite`, `/coaltracker gui` | Tige ran 2.0.0 and said it looks good (2026-11-14) |
| GUI | Overview, Profit Tracker, Collection, Settings pages | Unit tested in 2.0.0 for the page contents and that settings rows change the real settings. Tige ran 2.0.0 and said it looks good (2026-11-14) |
| GUI | Text entry (exact expense amount, area names), per-material selling method in Settings | Planned; commands cover these for now |
| GUI | Analytics, Session History, Goals, Routes | Planned |
| Goals | Goals page, `/coaltracker goal`, progress, time to goal, chat message when reached | Unit tested in 2.2.0 for the maths and page. Not yet run in a game |
| Routes | Waypoints (`/coaltracker waypoint`, Routes page) shown as markers over the world | Unit tested in 2.2.0 for the screen-position maths and storage. Marker drawing not yet run in a game; markers show through walls and ignore view bobbing |
| Routes | Route recording, following with next-point markers, laps, per-route coins per hour and comparison | Unit tested in 2.2.0 for recording, laps and earnings. Not yet run in a game |
| Utilities | Pickaxe ability state and cooldown (measured in game, then estimated), Utilities page and HUD element | Unit tested in 2.3.0 against the chat lines in Tige's fourth capture. Not yet run in a game |
| Utilities | Drill fuel from the action bar, low-fuel notice | Unit tested in 2.3.0 against the captured action bar. Not yet run in a game |
| Utilities | Forge ready notice, tab list timers, Mining Speed / Fortune / Pristine read-out, treasure chest and Compact counters | Unit tested in 2.3.0 against the captured tab list. Not yet run in a game |
| Utilities | Notifications (ability, fuel, forge, goals) with optional sound | Implemented in 2.3.0. Sound and chat delivery not yet run in a game |
| Utilities | Commissions, powder | Blocked: neither widget is on Tige's tab list, so there is nothing to read. Needs the Commissions and Powders widgets turned on in /tablist and a new capture |
| Utilities | Consumable timers | Partial: timers Hypixel shows on the tab list are displayed as read; no expiry notices |
| Tracking | Blocks mined and blocks per hour, through the read-only block hook (Tige approved it on 2026-11-14) | Unit tested in 2.4.0 for the counting. The hook itself has never run in a game: if it fails to load the Analytics page says so and nothing else is affected |
| Analytics | Fortune estimates (items per ore block, implied fortune), labelled as estimates | Unit tested in 2.4.0 for the maths. Not yet run in a game. No estimate for Hard Stone |
| Utilities | Mining XP | Blocked: Tige is Mining 60 and the game shows no XP |
| Utilities | Benchmarks, gear comparison, data import | Planned, not started |

## Local analytics system (built 2026-11-15, Tige chose the full stack: Node + SQLite)

Source: `/mnt/project-files/coaltracker/analytics/mining-analytics-source.zip`. Built app: `analytics/MiningAnalytics/` (also copied to `C:\Users\krbat\Downloads\MiningAnalytics`). Nothing below has been run on Tige's Windows PC yet.

| Area | Feature | Status | Notes |
| --- | --- | --- | --- |
| Mod 2.6.0 | Session format 2: uuid, status, durationMs, utcOffsetMinutes, primaryArea, areaActiveMs, method, pricing, per-material pricePerUnit / priceSource / npcValue / unitsConfirmed / unitsEstimated, confidence, explicit xp null | Unit tested (112 mod tests pass) | Additive; format 1 readers keep working |
| Mod 2.6.0 | File names `<time>-<uuid8>.json`; never overwrites another session's file | Implemented, unit tested in SessionStorageTest | |
| Mod 2.6.0 | Crash recovery: leftover in-progress files marked `status: interrupted` at startup, numbers unchanged | Implemented, unit tested | |
| Mod 2.6.0 | Method = followed route name, else "untagged" | Implemented | Waiting on Tige's answer to D-A4 |
| Backend | Fastify on 127.0.0.1:3000, Host check, custom header on changes, no outside requests | Unit tested | |
| Backend | SQLite (node:sqlite) with migrations, schema 1 | Unit tested | |
| Backend | Import: watch + interval scan, validation, UUID de-duplication, update of autosaved sessions, removal of discarded in-progress sessions, bad files logged and skipped | Unit tested (13 backend tests) | |
| Backend | Format 1 files imported with a stable derived UUID | Unit tested | |
| Backend | Backup (VACUUM INTO), restore with safety backup, rebuild from JSON, JSON and CSV export, manual file import | Unit tested | |
| Website | Overview, Profit, Collection, Sessions (search/sort/filter, detail), Performance, Compare (ranges, sessions, areas, methods, materials), Records and Goals, Settings and Data | Checked in a headless browser against 70 generated sample sessions (desktop and phone width, no console errors); 6 web unit tests | Not yet seen with Tige's real data |
| Website | Top two drops + Misc with "List the drops inside Misc", pie default with bar switch | Implemented | Tige's in-game rule carried over |
| Website | Lifetime counter file shown separately, in-game goals shown read-only | Implemented | |
| Launcher | Start / Stop / Create desktop shortcut .bat | Written, not run on Windows | Needs Node.js 22.13+ (LTS 24 recommended) |
| Website | Actual sale value | Not planned | Sales are not observed (A5) |
| Website | Mining XP | Blocked | Mining 60, no XP shown |
| Website | History before 1.6.0 | Not possible | Only the lifetime file's undated totals exist |

## Efficiency analyzer (app 1.3.0, 2026-11-16)

Backend only (the Efficiency page comes in 1.4.0): migration 2 with efficiency tables, `/api/efficiency`, `/api/efficiency/trend`, `/api/efficiency/sessions/:uuid`, efficiency blocks on the compare routes. Unit tested, including against efficiency objects written by the mod. Details in the mod's docs (efficiency sections, decisions E1 to E17).

## Efficiency page (app 1.4.0, 2026-11-16)

New Efficiency page (`web/src/pages/Efficiency.tsx`), activity timeline on Session detail (`components/ActivityTimeline.tsx`), efficiency rows in Compare. Helpers in `web/src/efficiency.ts` (the API sends percentages 0-100; `frac()` converts for `pct()`). Checked in a headless browser with generated sessions. Also fixed the hash router ignoring `?a=` (the "Compare with another session" link opened Overview). Known, not fixed: the Performance page scrolls sideways at phone width (its two-column grid lets wide tables stretch it).

## Collection goals from the real Hypixel collection (2026-11-15, Tige's request)

| Area | Feature | Status | Notes |
| --- | --- | --- | --- |
| Mod 2.7.0 | Reads "Total Collected" and the co-op shares from a single collection menu (e.g. "Coal Collection") when Tige opens it; saves `config/coaltracker/collections.json` | Unit tested against Tige's capture of 2026-11-15 (115 mod tests pass). Not yet run in a game | Read only; the mod never opens menus. Gemstones are one collection (GEMSTONE_COLLECTION) |
| App 1.2.0 | Collection goals: target is your own Hypixel collection; progress = your number from the last menu reading + tracked gains since | Unit tested (14 backend tests) | Own number = co-op total minus the other members' shares; co-op total shown only for reference |
| App 1.1.0 | "Your Hypixel collections" table on the Collection page | Checked in a browser on sample data | |

## Mining Efficiency Analyzer (Tige's brief of 2026-11-15, approved 2026-11-16)

Stage 1 is mod 2.8.0. Proposal: Claude Doc "Mining Efficiency Analyzer: proposal".

| Part | Feature | Status | Notes |
| --- | --- | --- | --- |
| Mod 2.8.0 | Activity tracker: tracked time split into ACTIVE_MINING, TRAVELING, INVENTORY_MANAGEMENT, WAITING, IDLE, OTHER, UNKNOWN intervals with confidence (confirmed / estimated / unknown) | Ran in game 2026-11-15 (Tige: "looks good"; capture-20261115-183119 shows mining, menu and chat transitions). Traveling, idle and alt-tab not yet exercised in a capture | Package `efficiency`. Invariants checked in every test: no overlap, no gaps, sum = tracked time |
| Mod 2.8.0 | Runs only while mining: starts at the first block, pauses on leaving the area (after 5 s, warp-out loading screen not counted), on /coaltracker pause or stop, and after 5 min without mining (idle tail dropped) | Unit tested | Tige's decision 2026-11-16 |
| Mod 2.8.0 | Mining bursts (5 s timeout, start backdated to when attack began on the first block), burst drops (estimate) | Unit tested | Lone blocks are not bursts |
| Mod 2.8.0 | Efficiency calculator: time split, %, downtime, coverage, blocks/items/profit per active and per total time, burst stats, travel distance and speed | Unit tested | Rates are null with no time to divide by |
| Mod 2.8.0 | `/coaltracker efficiency` chat report; activity changes written to debug captures | Compiles. Not yet run in a game | |
| Mod 2.8.0 | Menu classification by title (inventory/storage vs known other vs unknown) | Verified in the 2026-11-15 capture for SkyBlock Menu (other), Storage, Jumbo Backpack, View Stash (inventory), Collections (other) | Sack and ender chest titles not yet seen |
| Mod 2.8.0 | Block hook | Verified working in game 2026-11-15 (89 block breaks logged in capture-20261115-183119: coal, gold, emerald, redstone, iron ore and stone) | Also confirms Blocks mined (2.4.0) runs |
| Mod 2.9.0 | `efficiency` object in session files: totals, metrics, bursts, compact timeline (offsets from startedAt), settings used | Unit tested (141 mod tests). Not yet run in a game | Format stays 2; website 1.2.0 ignores the new object |
| Mod 2.9.0 | Efficiency HUD element (off by default, movable, scalable), lines chosen in Settings | Unit tested for text. Not yet run in a game | Uses running totals, no copying, rebuilt 4 times a second like the others |
| Mod 2.9.0 | Efficiency settings on the M Settings page with explanations; Efficiency section on the Analytics page | Compiles, settings row test. Not yet seen in a game | |
| App 1.3.0 | SQLite migration 2 (session_efficiency, session_activity, session_bursts), back-filled from stored raw_json; old sessions get no rows | Unit tested (13 efficiency backend tests, 27 backend tests in all) | Runs by itself the first time 1.3.0 starts |
| App 1.3.0 | `/api/efficiency` (overview, allocation, opportunity cost, per session), `/api/efficiency/trend` (per session or day), `/api/efficiency/sessions/:uuid` (timeline in UTC, bursts), efficiency blocks on `/api/compare/sessions`, `/ranges`, `/groups` | Unit tested | All with the existing date, area and method filters |
| App 1.3.0 | Same numbers as the mod | Unit tested: the backend reproduces the metrics in three efficiency objects written by the mod (`efficiency-golden.json`, kept in both test suites; the mod's test fails if its output changes) | |
| App 1.4.0 | Efficiency page: 8 overview cards, time split (pie with bar switch, every category shown), cost of not mining (labelled Estimate, assumption shown), trends per session or per day (active %, blocks per active minute, profit per active hour, travel %, inventory %, average burst), bursts, moving and menus, per-session table; area and method filters plus the global date range; warning for sessions without efficiency data | Checked in a headless browser with 8 generated sessions (desktop and phone width, no console errors); 4 new web unit tests (10 in all) | Not yet seen with Tige's real data |
| App 1.4.0 | Session detail: Efficiency card with activity timeline strip (pauses squeezed out and marked, estimated time striped, unknown faded, hover shows times and the reason) | Checked in a headless browser | |
| App 1.4.0 | Compare: efficiency rows for two sessions and date ranges (travel and inventory turning down count as better), efficiency table for areas and methods | Checked in a headless browser | Sides without data show a dash, never zero |
| App 1.4.0 | Fix: "Compare with another session" link opened the Overview instead of Compare | Fixed | Hash route ignored the `?a=` part |

## Mining Fiesta Profit Analyzer (Tige's brief of 2026-11-16, method chosen 2026-11-16)

Method: known fortune multiplier (Tige picked it over the historical baseline). See decisions F1 to F8 in TECHNICAL_DECISIONS.md.

| Part | Status |
| --- | --- |
| Mod 2.10.0: `fiesta` object in session files (Fiesta/flask stretches, mayor/minister, per-material units, coins, tab-list fortune) | Built, 9 unit tests (151 total pass). Not yet run in game |
| Mod: Fiesta status from tab list (`Mayor:`/`Minister:` lines, "Mining Fiesta" text) plus `/coaltracker fiesta confirm` | Built. Hypixel's real text for an active Fiesta never captured; Cole as minister may or may not give the Fiesta |
| Mod: `/coaltracker fiesta` status, `fiesta flask on/off` (manual), `fiesta toggle` (analyzer on/off) | Built, not yet run in game |
| Automatic Fiesta Flask detection | Blocked: needs a capture with a flask active (tab list, /effects) |
| Mod: whether Hypixel's "+25%" multiplies fortune (assumed) or adds 25 flat | Unverified: needs tab-list Mining Fortune before and after drinking a flask |
| App 1.5.0: `/api/fiesta`, `/api/fiesta/sessions/:uuid`, settings fiestaEnabled / flaskPrice / flaskHours | Built, 11 backend tests (38 total pass) |
| App 1.5.0: Mining Fiesta page (overview, profit split, flask cost/net/ROI, session table with breakdown, material table) | Built, checked in a headless browser with sample data (wide and phone width). Not yet seen by Tige |

## Time to goal (Tige's request of 2026-11-16, settings chosen 2026-11-16)

Before this, the dashboard already showed "about X of mining to go" at the all-time average (all sessions, so a coal goal counted gemstone hours as zero coal), and the in-game Goals page used the current session's rate only. See decisions G1 to G6 in TECHNICAL_DECISIONS.md.

| Part | Status |
| --- | --- |
| Mod 2.11.0: time left at the average of the last 10 sessions that mined it (live session counts as one), per active hour; rough date from hours mined a day over the last 14 days | Built, 7 unit tests (158 total pass). Not yet run in game |
| Mod 2.11.0: collection goals in game (`/coaltracker goal add 1b coal collection`, "Counted as: Collection total" on the Goals page), own share from the collection menu reading plus later gains | Built, unit tested. Needs Tige to open /collection → Coal once with 2.11.0 or older readings |
| Mod 2.11.0: pinned goal on the HUD (line at the bottom of the Tracker, and a "Pinned Goal" element, hidden by default) and `/coaltracker goal pin <n>`; the first goal added is pinned | Built, not yet seen in game |
| App 1.6.0: same average and date on Records & Goals, with the rate and hours a day shown; in-game collection goals listed as "collection total · on HUD" | Built, 2 new backend tests (40 + 10 pass). Not yet seen by Tige |

## Sell Hard Stone as big items (Tige's request of 2026-11-16, mod 2.12.0)

The pricing already compared every Hard Stone item per raw unit and picked NPC (1 coin), which really pays most (2026-11-17: Enchanted Hard Stone 0.87 instasell / 0.975 sell offer, Concentrated Stone 0.83 / 0.91, Silex 0.82 / 0.99 per Hard Stone after tax). Tige still wants Hard Stone valued as Concentrated Stone or Silex, because NPC-selling tens of millions of Hard Stone takes far too long. See decisions P1 to P5 in TECHNICAL_DECISIONS.md.

| Part | Status |
| --- | --- |
| Mod 2.12.0: Hard Stone valued at the best of Concentrated Stone and Silex on the Bazaar (never NPC) under the chosen Bazaar method; falls back to the normal choice if neither has a price | Built, 4 new unit tests (162 total pass). Not yet seen in game |
| Mod 2.12.0: Silex added as a price-only item (`sellForms` in materials.json); never counted as collected | Built, unit tested |
| Mod 2.12.0: `/coaltracker sellas` (list), `sellas <item>` (limit that item's material), `sellas any <material>` (undo); `/coaltracker prices` names the item behind each number; dashboard Profit page notes the limit | Built, not yet seen in game |

| App 1.7.0 | Route quality: coins per block (coins from sessions that counted blocks ÷ blocks, Hard Stone included) on the Efficiency page, in trends, the session table, session detail and Compare; "What makes up your profit" breakdown (uptime × blocks per active minute × coins per block = profit per tracked hour) | Unit tested (1 new backend test, 41 in all); checked in a headless browser with generated sessions | Chosen by Tige 2026-11-17 over coal share of blocks and a blended score. Follows market prices |
| Mod 2.13.0 | Efficiency tracker counts coal ore blocks (coal_ore, deepslate_coal_ore) from the existing read-only block hook; session files gain `coalBlocks` and metrics `coalSharePercent`, `efficiencyPercent`; new HUD line "Efficiency % (uptime x coal share)" (on by default for new configs), "Active mining %" HUD line renamed Uptime; Analytics page and /coaltracker efficiency show it | Unit tested (163 mod tests; golden file regenerated) | Not yet run in game |
| App 1.8.0 | Efficiency % = uptime × coal share is the headline on the Efficiency page, trends (default), session table, session detail and Compare; old "Active mining %" shown as Uptime; migration 3 adds `coal_blocks` (back-filled from raw_json; null for sessions before 2.13.0, which are left out of efficiency % and coal share) | Unit tested (43 backend tests); checked in a headless browser | |

## Sack auto-compaction fix (mod 2.14.0, 2026-11-17)

| Feature | Status |
| --- | --- |
| Items compacted inside sacks are not counted twice | Built, 6 new unit tests from Tige's 2026-11-17 capture (169 tests pass). Waiting for Tige's in-game check. |

## Coleweight tracker and goals (Tige's request of 2026-11-18, mod 2.15.0)

| Feature | Status |
| --- | --- |
| Cost table from ninjune.dev, cached in `config/coaltracker/coleweight-rates.json`, refreshed daily | Built, matching tested against the real table (2.15.1) |
| Official Coleweight from ninjune.dev (`/coaltracker cw sync`, automatic every 6 h on SkyBlock), kept in `coleweight.json` | Built, unit tested, not confirmed in game |
| Live total = official total + Coleweight of counted gains since the sync | Built, unit tested |
| CW/hr this session, "Coleweight" HUD element (off by default), `/coaltracker cw`, `cw rates [update]`, `cw online` | Built, not confirmed in game |
| Powder gains from the Powders tab widget | Built; widget text confirmed by capture-20261118-073346 (2.15.1), not yet confirmed counting in game |
| Mining XP, Scatha/Worm kills, Nucleus runs | Not counted live (not shown in game); only change with a sync |
| Coleweight goals (`goal add 5000 coleweight`), pin and ETA from the last 10 sessions | Built, unit tested, not confirmed in game |
| `coleweight` object in session files (add-only) | Built. The website ignores it for now |
| Fastest-method helper | Skipped for now (Tige, 2026-11-18) |

## Mining method labels (Tige's request of 2026-11-20, mod 2.16.0 + app 1.10.0)

| Feature | Status |
| --- | --- |
| Auto label per session from drops (Coal, Gemstones, Mithril, Glacite, Other, Mixed, Unlabeled) | Built, unit tested (mod + website). Not yet checked in game |
| `/coaltracker method <name|auto>` manual label | Built. Not yet checked in game |
| Efficiency % = time breaking the method's blocks | Built, unit tested, golden file shared with the website. Glacite/Mithril block ids unconfirmed |
| Goal time-left uses same-method sessions | Built, existing goal tests pass |
| In-game history method filter + column | Built. Not yet checked in game |
| 3.108.0: tracker card title names the session's method live ("Gemstone Session", "Coal Session", "Mixed Mining Session"; Lifetime = "Mining Tracker"), icon follows it | Built, unit tested. Not yet checked in game |
| 3.108.0: "Mining method" drop-down (All mining sessions / one method) on Profit Tracker and Collection with Mining picked, shared with Session History; Session = running or last of that method, Lifetime = saved sessions of that method added up | Built, unit tested (`ProfitScopeTest`). Not yet checked in game |
| Website: header Method filter on every page, migration 4 relabels old sessions | Built, 63 tests pass, checked in a headless browser |

## Server hosting, several gaming PCs (app 1.11.0, 2026-11-20)

| Feature | Status |
| --- | --- |
| Several session sources, one per PC, session labelled by PC (migration 5) | Built, 61 backend + 10 web tests pass, checked in a headless browser |
| PC filter in the header, PC column in session lists and detail | Built, checked in a headless browser |
| Lifetime per PC + total; newest collection reading wins | Built, unit tested |
| Server mode (network listening, remote-safe changes only) | Built, unit tested. Not yet run on Tige's server |
| Windows service install/uninstall .bat (WinSW) + firewall rule | Written, not yet run on Windows |
| Syncthing setup (SERVER-SETUP.txt) | Written, not yet tried by Tige |

## Session recap and weekly report (Tige's request of 2026-11-21, mod 2.17.0 + app 1.12.0)

| Feature | Status |
| --- | --- |
| Recap in chat when a session is stopped (`/coaltracker stop`) or ends by idling while you are there | Built, unit tested (193 tests). Not yet run in game. |
| "Last session" recap in chat about 5 s after you next join SkyBlock, for a session ended by disconnect, quit or crash (shown once, sessions under 1 min of mining or older than 7 days skipped) | Built. Not yet run in game. |
| `/coaltracker recap` (last finished session), `/coaltracker recap on|off` (config `recapInChat`, default on) | Built. Not yet run in game. |
| Recap card at the top of the dashboard's Session History page (clicked session, else the last finished one) | Built, unit tested. Not yet run in game. |
| Recap content: coins and coins/hr vs the same mining method's time-weighted average, mining time, efficiency %, uptime, Coleweight gained, top 2 drops by coins, best 2-minute coins/hr, up to 2 goals moved (pinned first) | Built, unit tested. |
| Website Recap card on each session page (`/api/sessions/:uuid/recap`) | Built, tested (backend), checked in a browser with sample data. |
| Website Weekly report page (`/api/weekly`): Monday-Sunday week, profit, time, profit/h, coal, Hard Stone, Coleweight, efficiency, sessions, change vs last week, profit per day, best day, best session per hour (5 min minimum) and biggest session, goals moved (website + mod goals), profit by drop, by mining method, week picker; header Method/PC filters apply | Built, tested (backend), checked in a browser with sample data. |

## Pickaxe ability usage analysis (Tige's request of 2026-11-21, mod 2.18.0 + app 1.13.0)

| Feature | Status |
| --- | --- |
| Fix: Hypixel's "X is now available!" about 1 s after every cast (capture 2026-11-17) is ignored for 10 s after a cast, so no false "ready" notice and no false READY state | Built, unit tested with the capture lines. Not yet run in game. |
| Per session (`utilities/AbilityUsage`): casts, max possible casts (mining time / measured cooldown, rounded up), ready-unused time while the efficiency tracker runs (3 s grace per ready stretch), longest wait, "Not enough mana" while ready, blocks/min with the ability on vs off | Built, unit tested (205 tests). Not yet run in game. |
| Estimated blocks lost (wasted time x rate difference) and coins lost (x session coins per block), saved as estimates; null with under 20 s on either side | Built, unit tested. |
| Session file `ability` object (add-only) | Built, unit tested. |
| Recap line ("Ability 18/22 casts · ready unused 3m 10s · ~140 blocks, ~45.0k coins lost"), `/coaltracker efficiency` line | Built, unit tested. |
| Dashboard Efficiency page "Pickaxe ability" section with last-10-sessions averages | Built. Not yet run in game. |
| HUD element "Ability Usage", off by default (turn on in the HUD editor) | Built. Not yet run in game. |
| Website: "Pickaxe ability" section on the Efficiency page (totals + per-session trend) and a session card (`/api/ability`, `/api/ability/sessions/:uuid`) | Built, tested (backend 68 tests), checked in a browser with sample data. |

## Upgrade what-if calculator (Tige's request of 2026-11-21, mod 2.19.0 + app 1.14.0)

Option A of `NEXT_UPGRADE_PLAN.md`: no upgrade catalogue. You enter what an upgrade adds; the calculator scales your own coins/hr. Decisions U1 to U8 in TECHNICAL_DECISIONS.md.

| Feature | Status |
| --- | --- |
| Session file `gear` object (add-only): tab-list Mining Fortune / Speed / Pristine averaged over mining time with pickaxe-ability time left out, held tool name, block types mined | Built, unit tested (214 tests). Not yet run in game |
| Baseline per method (Coal, Gemstones): last 10 sessions of 1 min+; stats from `gear`, else Fiesta fortune readings, else the tab list now | Built, unit tested |
| Maths: fortune (100+F)/100, speed via block strength ticks (min 4, instant at 30x / 60x for ores) plus your own measured overhead per block, pristine 1 + 0.79 x P on gem coins; payback time | Built, golden fixture shared by mod and website tests |
| `/coaltracker upgrade` (baselines) and `/coaltracker upgrade <coal|gems> [fortune N] [speed N] [pristine N] [cost 12m | item ID [x2]] [basefortune N] ...` | Built, parser unit tested. Not yet run in game |
| Item prices: Bazaar instant-buy (all Bazaar products now kept), else lowest Auction House BIN from Hypixel's public auctions endpoint, read only when you price an item and the last read is over 1 h old; saved to `ah-prices.json` | Built, page parser tested with real auction data. Live read not yet run in game |
| Dashboard "Upgrades" page: baselines, speed breakpoint table, "+10 Fortune" / "+1 Pristine" / next speed step gains, last checks this game, price status | Built. Not yet run in game |
| Website "Upgrades" page (`/api/upgrade/baseline`, `/api/upgrade/check`): same maths, prices read from the mod's price files only | Built, tested (backend 73 tests), checked in a headless browser with sample data |
| Not built (option B/C): reading equipment / HOTM menus, an upgrade catalogue, "next best upgrade" ranking | Not started, by Tige's choice of option A |

## Price alerts and best time to sell (Tige's request of 2026-11-22, mod 2.20.0 + app 1.15.0)

Idea E2 of `FEATURE_IDEAS.md`. Tige holds stock and chooses when to sell; chose option A (mod-only data, no outside requests from the website), items Enchanted Coal, Concentrated Stone and Silex, chat-only alerts. Decisions PA1 to PA7 in TECHNICAL_DECISIONS.md.

| Feature | Status |
| --- | --- |
| Price history keeps 90 days (4,320 readings) and adds raw instasell and sell offer prices of Enchanted Coal, Concentrated Stone and Silex (`quotes`, add-only; 2.19.0 files still load) | Built, unit tested (220 tests). Not yet run in game |
| Bazaar prices, price history and alerts run anywhere on SkyBlock, not only in tracked areas; outside them the Bazaar is read every 5 min (the setting if slower) | Built, unit tested. Not yet run in game |
| Chat price alerts: `/coaltracker alert [offer] <above|below> <price> <item>`, `alert`, `alert remove <n>`, `alert clear`; one line per crossing, ready again once the price goes back | Built, unit tested. Not yet run in game |
| Dashboard Utilities page "Price alerts": list with current price and state, remove, add with item / instasell or sell offer / above or below / price steps of ±1% and ±5% from the current price | Built. Not yet run in game |
| Website "Sell timing" page (`/api/prices/history`): weekday x hour grid vs the 7-day average, hour-of-day bars, price history line, best slot and best hour, low-data warning, grid or table view; merges readings from every source PC | Built, tested (backend 75, web 13 tests), checked in a headless browser with sample data |

## Profile awareness (Tige's request of 2026-11-22, mod 2.21.0 + app 1.16.0)

Idea A2 of `FEATURE_IDEAS.md`. Decisions PR1 to PR8 in TECHNICAL_DECISIONS.md.

| Feature | Status |
| --- | --- |
| Profile read from the join chat ("You are playing on profile" + "Profile ID"), remembered across restarts; `/coaltracker profile`; chat notice on the first profile and on switches | Built, unit tested (231 tests). Not yet run in game |
| Sessions saved with a `profile` object; a profile switch ends the session and starts a new one | Built, unit tested. Not yet run in game |
| Lifetime totals per profile (`byProfile` in the lifetime file, add-only); HUD / dashboard / lifetime goals show all profiles by default, `/coaltracker lifetime profile` or the dashboard setting for the current one | Built, unit tested. Not yet run in game |
| Goals, collection readings and Coleweight kept per profile; old ones belong to the first profile seen (Grapes) | Built, unit tested. Not yet run in game. Which profile ninjune.dev reports is unverified |
| Website: profile filter on every page, old sessions counted as Grapes, per-profile collections, mod goals and lifetime card, profile on the session page | Built, tested (backend 78, web 13 tests), checked in a headless browser with sample data |

## Pickaxe ability cooldown display (Tige's request of 2026-11-22, mod 2.22.0)

Idea G8 of `FEATURE_IDEAS_2.md`, cut down to the drill by Tige's choice (the pickaxe ability is the only cooldown item used). Decisions CD1 to CD5 in TECHNICAL_DECISIONS.md.

| Feature | Status |
| --- | --- |
| Grey sweep with seconds left over the drill's hotbar slot while the ability is on cooldown (`hud/CooldownOverlay`) | Built, unit tested (234 tests). Not yet run in game; the hotbar position is vanilla's layout, unchecked on screen |
| "Ability Cooldown" HUD element (ability line + bar), on by default | Built, unit tested. Not yet run in game |
| Mining areas only, with a setting to show it anywhere on SkyBlock | Built. Not yet run in game |
| Ready notice | Already existed (2.4.0 utilities, "Pickaxe ability is ready" toggle); unchanged |


## Activity framework and fishing tracker (Tige's request of 2026-11-22, mod 2.23.0 + app 1.17.0)

Idea S1 of `FEATURE_IDEAS_2.md`, built together with the first non-mining tracker (fishing, Tige's pick). Plan: `ACTIVITY_FRAMEWORK_PLAN.md`. Decisions AF1 to AF10 in TECHNICAL_DECISIONS.md.

| Feature | Status |
| --- | --- |
| Every session has an activity (`activity` field; files without it are mining) | Built, unit tested (250 mod tests). Not yet run in game |
| Changing activity saves the session and starts a new one (an empty session just changes activity) | Built, unit tested. Not yet run in game |
| Items belong to an activity (`materials.json` `activity` / `alsoIn`); only that activity's items count | Built, unit tested |
| Other activities' all-time totals in the lifetime file's `byActivity`; top-level totals stay mining only | Built, unit tested (round trip + older-save keeps the block) |
| Mining-only parts (efficiency, Fiesta, Coleweight, ability, gear, blocks mined, mining method, HUD elements Mining Stats / Utilities / Efficiency / Coleweight / Ability Usage) left out of other activities | Built, unit tested for the session file. HUD not yet seen in game |
| Fishing detection: a catch while your own bobber was out in the last 30 s, any area; ends after 3 min (`fishingEndMinutes`, 2.23.2) without catching or casting | Built, unit tested. Not yet run in game |
| Fishing catch lines: sea creatures (6 lava creatures confirmed from capture-20261122-110651, 21 others from usual wording, unconfirmed), DOUBLE HOOK, TROPHY FISH, GOOD/GREAT/OUTSTANDING CATCH, RARE DROP | Built, unit tested on the captured lines. Water fishing lines need a capture |
| 26 fishing items (water fish, prismarine, sponge, ink, lily pad, clay, shark teeth, magmafish, lava creature drops); Sulphur and Quartz count in both mining and fishing. Ids and NPC prices checked against Hypixel's public item list | Built, unit tested |
| "Fishing" HUD element (sea creatures/hr, double hooks, trophy fish, treasure, rare drops), on by default, empty outside fishing; tracker titled "Fishing Tracker" in fishing sessions | Built. Not yet run in game |
| Fishing session recap in chat (compared only with fishing sessions) | Built, unit tested |
| In-game dashboard history and averages use mining sessions only; other activities are on the website | Built |
| Website: activity switch in the menu (Mining default, Fishing, All), every page filtered; Efficiency, Mining Fiesta and Upgrades hidden for other activities; fishing card on the session page; migration 7 | Built, 94 tests pass, checked in a browser with sample data. Not yet seen on Tige's data |
| `/coaltracker activity` override from the plan | Not built: detection is by what you do, so it was not needed. Easy to add if wanted |
| Fishing ends on a warp or island change; mining in a mining area wins unless the bobber is in use (2.23.1) | Built, unit tested (251 tests). Not yet run in game |

## Mining heatmap of your routes (Tige's request of 2026-11-22, idea M17, mod 2.24.0 + app 1.18.0)

Tige chose a map per session plus a cross-session zone and height chart (Crystal Hollows lobbies are generated differently, so exact spots do not carry over). Defaults kept: 4×4 squares, website only, coins marked estimated. Decisions HM1 to HM6.

| Feature | Status |
| --- | --- |
| Mod: own broken blocks (from `BlockWatch`) in 4×4 squares per lobby, with average height, zone and counts by block (`heatmap/HeatmapRecorder`, session field `heatmap`, mining sessions only, max 4,000 squares) | Built, unit tested (255 mod tests). Not yet run in game |
| Mod: zone and lobby read from the sidebar (`heatmap/SidebarInfo`, `LocationService.zone()/lobby()`), tested on capture-20261114-112236 lines | Built, unit tested. Not yet run in game |
| Mod: followed route saved with the map; `/coaltracker heatmap` shows blocks, squares, zone and lobby | Built. Not yet run in game |
| Website: session page "Mining heatmap" card (blocks / estimated coins, block filter, lobby picker, hover details, route line, best squares table) | Built, backend tested, checked in a browser with generated data |
| Website: "Zones & heights" page (coins and coins per block by zone, height bands per zone) | Built, backend tested, checked in a browser with generated data |

## 3.0.1 lag fix (2026-11-22)
- Built: dashboard and card HUD draw shapes from cached textures (UI9). Dashboard frame building 77 ms -> about 1 ms in the test client. Awaiting Tige's in-game check.

## 3.0.0 dashboard and HUD revamp (2026-11-22)

| Feature | Status |
| --- | --- |
| Dashboard: grouped sidebar, logo with version, search (settings + page names, Ctrl+F), Session/Lifetime switch, Edit HUD, close, blurred background | Built, compiles, rendered in a real 26.2 client in the cloud; awaiting Tige's in-game check |
| Settings as two-column cards with descriptions; Look section (Smooth font, HUD style) | Built; awaiting in-game check |
| Stats pages restyled (tiles, list panels, smooth graph, anti-aliased ring pie) | Built; only checked with empty data in the cloud |
| Account page: Minecraft name/UUID, SkyBlock profile, SB level (tab list), skill average (SkyBlock Menu "Your Skills" lore) | Built. SB level format from a real capture; skill average text confirmed by capture-20261122-144315 ("52.7 Skill Avg. (non-cosmetic)" on the "Your Skills" item, slot 4 of the Your Skills menu) |
| Card HUD (tracker card with coins/hr, trend vs last 10 min, sparkline, stat row, top 2 + Misc, profit, goal bar, version) and card frame for every other element; Classic kept | Built; checked with example data in the cloud; awaiting in-game check |
| Smooth font (Inter, OFL, subset to Latin) default, Minecraft font switch | Built |

## Missing accessories finder (Tige's request of 2026-11-22, mod 3.1.0 + app 1.19.0)

| Feature | Status |
| --- | --- |
| Accessory list (bundled + daily download, how-to-get text, families) | Built, unit tested (bundled list loads, real Hypixel list trimmed in the cloud: 432 accessories) |
| Accessory Bag reader (per page, per profile, `accessories.json`) | Built; title format from Tige's capture. Item reading not yet confirmed in game |
| Missing list: next tier / max tier, MP gain, AH price, soulbound free, filters, three sorts | Built, golden-tested in mod and website |
| Dashboard page Accessories (You group) | Built, checked in the test client with real AH prices |
| Website page Accessories | Built, tested, checked in a browser |
| Family-based Owned / total, Recombobulate rows (3.1.1 / 1.19.1) | Built, golden-tested, checked in the test client; bag reading and recombobulated detection confirmed by Tige's capture-20261128-111146 (6 pages, 119 accessories, 38 recombobulated) |
| Magical Power target (3.30.0 / 1.29.0): target box, typed MP, cheapest coins-per-MP path with recombs and tier jumps, not-counted line | Built, golden-tested in mod and website (`plans` in accessories-golden.json), checked in the test client with Tige's real bag. Not yet run in game |
| Gaps in NEU's upgrade list filled (4.0.0-beta.13 / 1.40.0, AP10): Max tier only shows one tier per family, lower tiers of owned ones no longer listed | Built, golden-tested in mod and website, checked against Tige's real bag and catalog (capture-20261210-234718): duplicate Fish Affinity / Haste / Pesthunter / Bingo rows gone. Awaiting in-game check |
| Plan follows the Tiers choice, own switch removed (4.0.0-beta.14 / 1.41.0, AP11) | Built, tests pass. Awaiting in-game check |
| In-game check by Tige | Waiting |

## Break Ticks page (Tige's request of 2026-11-22, mod 3.2.0 + app 1.20.0)

| Feature | Status |
| --- | --- |
| Block table (41 blocks in 5 groups) and tick formula with soft cap and instant mining | Built, unit tested, golden-tested in mod and website (`ticks-golden.json`) |
| Mining Speed from the tab list (drill held 4 s, no ability, no block for 10 s) | Built; tab Stats line format already confirmed. Not yet checked in game |
| Professional / Strong Arm from the HotM menu | Built with loose patterns; lore text NOT yet confirmed (needs a capture of the HotM menu) |
| Flow State level from the held tool's enchantments (`ultimate_flowstate`), max streak 200 x level | Built; not yet checked in game |
| Dashboard page Break Ticks (Tools group) | Built, checked in the test client with example readings |
| Website page Break ticks with typed speed / perks / Flow State boxes, `break-ticks.json` | Built, tested, checked in a browser (desktop and phone width) |
| In-game check by Tige | Waiting |

## Sack value (Tige's pick of idea E7, 2026-11-23, mod 3.3.0)

- Reading sack menus (items + Gemstones Sack tiers): built, unit tested against Tige's capture of 2026-11-22 21:52. Not yet run in a game.
- Value panel beside the open sack: built, checked in the cloud test client with example data. Not yet run in a game.
- Dashboard page "Sacks" (overall total, per-sack values, Forget): built, screenshot checked. Not yet run in a game.
- Website page: not built (waiting on Tige).

## Route waypoints in the Skyblocker style (Tige's request of 2026-11-22, mod 3.4.0)

| Feature | Status |
| --- | --- |
| Routes are ordered lists of blocks; add key / `/coaltracker route add` adds the looked-at block (or removes it if already in the route), new route if none followed | Built, unit tested, checked in the cloud test client |
| 3D box on each shown waypoint, line from the crosshair to the current one, number + distance label, through walls by default | Built, checked in the cloud test client (singleplayer). Not yet run on Hypixel |
| Only previous, current and next shown (counts adjustable 0 to 5 each) | Built, unit tested, checked in the test client |
| Move on within 4 blocks (adjustable), wrap to the first and count a lap; skipping does not count a lap | Built, unit tested |
| Keys: `]` next, `[` previous, add/remove looked-at block (unbound) | Built; `]` and the add command checked in the test client |
| Routes page: new route, rename, follow, waypoint table, add after, edit X/Y/Z in a form, move up/down, make current, remove; look settings (colours, fill, outline, line, width, labels, reach) | Built, checked in the test client (coordinate edit saved to routes.json) |
| Coleweight clipboard import / export (page buttons, `/coaltracker route import|export`) | Built, unit tested (numbered order, round trip, bad text). Not yet tried with a real shared route |
| Saved waypoints (not in a route) drawn as boxes with their name, no line; added at the looked-at block, editable | Built, checked in the test client |
| Old walked routes from before 3.4.0 | Load with their statistics; their points are foot positions, so boxes sit where you stood |
| Beacon beam switch per route (Routes page, off by default) and for saved waypoints (on by default), 3.4.1 | Built, checked in the test client |
| In-game check by Tige | Waiting |


## Treasure chest loot (M11, mod 3.5.0)

| Feature | Status |
| --- | --- |
| Chest reward parser (powder, items, Serendipity) | Built; unit tested against Tige's real capture of 2026-11-23. Not yet confirmed in game |
| HUD element "Treasure Chests" (shows once a chest is opened this session) | Built. Not yet run in game |
| Dashboard page Treasure Chests, Profit page chest loot line | Built; page previewed in the cloud client |
| Session file part `chests` (add-only) | Built. Website does not show it yet |
| Whether Serendipity-doubled amounts are listed before or after doubling | Open |

## Sky Mall and mining event log (M2, mod 3.6.0, app 1.21.0)

| Feature | Status |
| --- | --- |
| Event banner parser and lobby handling | Built; unit tested with lines from Tige's captures. Not yet confirmed in game |
| Sky Mall from /hotm lore (and "New buff:" chat if it shows) | Built; lore format from capture-20261123-164226. Not yet confirmed in game. Whether Hypixel or SkyHanni drops the "New buff" chat line is open |
| Nearby Players during events | Built. Not yet run in game |
| Recap line, Overview and history tables in the mod dashboard | Built. Not yet run in game |
| Session part `events`, sample wall time `w` | Built (add-only) |
| Website session card and "Buffs & events" page | Built; checked with generated sessions in the cloud |

## Dailies checklist (G20, mod 3.7.0, 2026-11-24)

| Part | Status |
| --- | --- |
| Dashboard Dailies page (checklist, hand ticks, settings, per-item on/off) | Built, compiles, unit tests pass, screenshot `screenshots/dailies-3.7.0.png`; in-game check waiting |
| HUD card `dailies` (open items, reset countdown; everywhere on SkyBlock by default) | Built; screenshot `screenshots/dailies-hud-3.7.0.png`; in-game check waiting |
| Chat reminder on join and at the daily reset; `/coaltracker dailies` | Built; in-game check waiting |
| 3.39.0: "everywhere" off now means private island only (was mining areas), DL8 | Built, 503 unit tests pass (DailiesScopeTest); in-game check waiting |
| Commissions (per island) from the Commissions menu | Built from captured lore; done state (no bonus) not yet seen in game |
| Forge slots from the tab list | Built; "working slot" text format not yet captured |
| Faction quests from the Crimson Isle tab list | Built; ✖ confirmed, done (✔) state not yet captured |
| Experimentation Table | Hand tick only; needs a capture of the table and its experiments |


## Trophy fish collection and fishing luck (Tige's picks S13 + S14 of 2026-11-25, mod 3.8.0)

Plan: `TROPHY_LUCK_PLAN.md`. Decisions TF1 to TF6. No website part (Tige's choice).

| Feature | Status |
| --- | --- |
| `fishing-book.json` per profile (trophy counts, since-last per tier, creature and drop tallies), unknown fields kept | Built, unit tested |
| Odger's "Trophy Fish" menu read (lore "Gold ✔ (12)" / "Diamond ✖", wording from SkyHanni's patterns; title confirmed in capture-20261125-093931, lore not captured) | Built, unit tested. Needs in-game check |
| TROPHY FISH chat lines add to counts and since-last (Gold, Diamond); chat notice for a new tier once Odger was read | Built, unit tested. Not yet run in game |
| Dashboard page Trophy Fish (18 fish x 4 tiers, missing-only switch) | Built, checked in preview screenshot |
| Fishing luck: sea creatures since last per creature, your lifetime average (1 in N), rare drops since last; followed creatures default Jawbus, Thunder, Plhlegblast, Ragnarok, Fiery Scuttler | Built, unit tested |
| Dashboard page Fishing Luck, chat line on a followed creature, recap "Luck" line in fishing recaps | Built, page checked in preview screenshot. Not yet run in game |
| HUD element "Fishing Luck" (off by default, fishing sessions only) | Built. Not yet run in game |
| Capture tool now dumps menus with "trophy" in the title | Built |

## Real drop-down menus (Tige's request of 2026-11-25, mod 3.9.0)

| Feature | Status |
| --- | --- |
| Every choice control in the dashboard (`Row.Dropdown`, was `Row.Cycle`) opens a list of all options instead of stepping to the next one: Goals What / How much / Counted as, History mining method, Show as (pie/bar), waypoint colours, price alert Item / Price / Alert when, HUD style, Selling method, Numbers shown, Lifetime totals, Accessories Sort / Tiers | Built, unit tested (322 tests), list checked in preview screenshot (`screenshots/dropdown-3.9.0.png`). Not yet run in game |

## Event calendar and reminders (Tige's pick of idea G2 on 2026-11-25, mod 3.10.0 + app 1.22.0)

| Feature | Status |
| --- | --- |
| Schedule of 20 events from the SkyBlock clock (`calendar/SkyblockClock`, `SbEvent`, `Schedule`): Dark Auction, Jacob's contests, Cult of the Fallen Star, Starlyn contests, Hoppity's Hunt, election over / booth opens, Traveling Zoo, Harvest Feast, Spooky Festival, Jerry's Workshop, Season of Jerry, New Year, and the mayor events (Fishing Festival, Stock Exchange, Foxy's extra Fiesta / Fishing Festival, Mining Fiesta, Mythological Ritual, Carnival) | Built, unit tested (DA at real :55 and Jacob at :15 checked). Dates from the wiki Events page, read 2026-11-26. Not yet run in game |
| Mayor and minister from the tab list (via the Fiesta tracker's reading), saved so it holds until the next term (Late Spring 27); mayor events show "?" until read | Built, unit tested. Not yet run in game |
| Chat reminders per event, each with its own time (Off, when it starts, 1 min to 12 hours before), once per occurrence, also when joining inside the lead time; fired list saved | Built, unit tested. Not yet run in game |
| Jacob's contest crops in the reminder and lists, from the tab list "Jacob's Contest" lines and from menus the player opens (Calendar, Jacob) | Built with loose readers and unit tested on made-up text; Hypixel's real tab list / Calendar text NOT captured yet (EC4) |
| Dashboard page Calendar (Tools): SkyBlock date and time, mayor, minister, next reminder, coming up list, next 6 Jacob contests, a reminder drop-down per event; `/coaltracker calendar` | Built, preview screenshot `screenshots/calendar-3.10.0.png`. Not yet run in game |
| Website page Upcoming events (app 1.22.0, `services/calendar.ts`, `pages/Upcoming.tsx`, `/api/calendar`): same schedule, live countdowns, crops, mayor, reminders set in game, from event-calendar.json | Built, tests pass (98 + 13), screenshot `screenshots/upcoming-website-1.22.0.png` |
| HUD card with the next events | Not built: Tige skipped the question; asked 2026-11-26 |


## Buff expiry notices and Booster Cookie warning (3.11.0, idea G6)

| Part | Status |
| --- | --- |
| Tab list footer reader (reflection, read-only) + footer in `/coaltracker debug` | Built. Not yet run in game; footer wording never captured |
| Big on-screen "no Booster Cookie" warning (not active or under 1 h), hourly chat with 1 day or less, chat when it runs out | Built, unit tested on made-up footer text. Needs Tige's in-game check |
| God Potion notice at 1 h left and at the end | Built, unit tested. Footer wording assumed |
| Filet O' Fortune: chat warning while mining without it, 5 s on-screen countdown, from tab list / footer / Active Effects menu | Built, unit tested. Where Hypixel shows the Filet and in what format NOT captured yet |
| Buffs HUD element (cookie, God Potion, Filet) and dashboard Utilities section with switches | Built |


## Skill sections in the dashboard (mod 3.12.0, 2026-11-26)

Built: General / Mining / Fishing sidebar sections, All / Mining / Fishing switch, Buffs & Alerts and Mining Settings pages split off, HUD switches grouped by skill, scrolling sidebar. Compiles, 346 unit tests pass, checked in the cloud client (screenshots/skills-*-3.12.0.png). Installed on kolee-laptop (TEST); LOLZ pending. Awaiting Tige's in-game check.

## History and analytics per skill (mod 3.13.0, 2026-11-26)

Built: Account History (General), Fishing History + Fishing Analytics (Fishing), mining pages renamed Mining History / Mining Analytics and stay mining-only. 347 unit tests pass. Installed on kolee-laptop; LOLZ pending. Awaiting Tige's in-game check.

## Foraging tracker (Tige's pick of idea S5, mod 3.14.0 + app 1.23.0, 2026-11-26)

| Feature | Status |
| --- | --- |
| Foraging activity (`Activity.FORAGING`), detected by tree blocks (log / wood / stem) the player breaks within reach on the foraging islands (tab "Area:" Galatea, Moonglade Marsh, Torrhus Canyon; `Config.foragingAreas`); session ends after `Config.foragingEndMinutes` (3) without breaking one; warping does not end it | Built, unit tested. Block ids, areas and lines from capture-20261126-140024. Not yet run in game |
| Items: Fig, Mangrove, Helix logs (+ enchanted), Tender Wood (+ enchanted), Stretching Sticks, Honeycomb (+ enchanted), counted from sacks / inventory like every other item; sack auto-compact handled | Built, unit tested on the two captured [Sacks] messages |
| Tree gifts: trees per type, your % per tree, gift rewards (Forest Essence, Foraging XP, Tender Wood, Forest / Desert Whispers), bonus drop and creature line after a gift | Built, unit tested on captured lines |
| Dashboard: Foraging sidebar section with Foraging History + Foraging Analytics (rates, comparison, bests, end-time setting); All / Mine / Fish / Forage switch; Account History lists Foraging | Built, preview screenshot `screenshots/foraging-analytics-3.14.0.png`. Not yet run in game |
| HUD Foraging card (logs/hr, trees/hr, last tree, whispers/hr, bonus drops), shown only in a foraging session, on by default | Built, unit tested. Not yet run in game |
| Chat recap for foraging sessions (trees, bonus drops) | Built |
| Website (app 1.23.0): Foraging in the Activity switch (automatic), foraging items in materials, Foraging card on the session page | Built, 100 + 13 tests pass |
| Hunting / shards (S12) | Not built: Tige wants it as its own tracker later |

## Compare skills (Tige's pick of idea A10, mod 3.15.0 + app 1.24.0, 2026-11-26)

| Feature | Status |
| --- | --- |
| Dashboard page Compare Skills (General): period drop-down This week (from Monday) / This month / This year / All time; "best" card (needs 30 min in the period); table Time, Coins/hr, Change vs the period before, Last 10/hr; own numbers (coins, sessions, coal / sea creatures / logs per hour); best session (15 min+). Reads every saved session (not just the newest 200) through `analytics/CompareHistory`, cached per file | Built, 3 unit tests (`SkillCompareTest`), 361 total pass, preview screenshot `screenshots/compare-3.15.0.png`. Not yet run in game |
| Website page Compare skills (`/api/skills`, `services/skills.ts`, `pages/Skills.tsx`): same periods and rules, bars per skill, links to the best session; ignores the Activity switch, honours PC and profile | Built, 3 tests (`skills.test.ts`), 103 + 13 pass, screenshot `screenshots/compare-skills-website-1.24.0.png` |
| XP per hour | Skipped by Tige's choice (no skill XP is tracked; would need an action bar reader + capture) |
| HUD | None, by Tige's choice |

## Collection goals for any collection (Tige's pick of idea S9, mod 3.16.0 + app 1.25.0, 2026-11-26)

| Feature | Status |
| --- | --- |
| Bundled list of all 90 Hypixel collections in 6 skills (Farming, Mining, Combat, Foraging, Fishing, Rift) with tier amounts and item forms (`collections/CollectionCatalog`, `collection-catalog.json`, built by `tools/genforms.py`) | Built, unit tested. Boss collections are not in Hypixel's public list, so not offered |
| Pickup counter for every collection the session tracker does not feed (crops, mob drops, logs...), anywhere on SkyBlock except dungeons/Kuudra: inventory gains with no menu open, sack lines, deposit/withdraw matching, auto-compaction (`collections/CollectionCounter`, saved per profile in collections.json "counter") | Built, unit tested. Not yet run in game |
| Per hour (time spent collecting, last 10 days that collected it) and per day (last 14 days) averages for those collections; time left in hours of collecting and a date | Built, unit tested |
| Skill overview menus ("Farming Collections") read as rounded own shares for every collection at once, flagged "~" with a warning to open the item's own menu; kept only when the estimate is outside the rounding | Built, unit tested from capture-20261115-114912. Solo-profile overview lore not seen yet |
| Dashboard Goals: new "Add a collection goal" section (Skill, Collection, Target with Next tier / Max tier / amounts); tier line and "~" warning on selected goals; "Counted as" no longer offers Collection total (moved there) | Built, unit tested |
| `/coaltracker goal add <amount or next or max> <any collection name> collection` | Built |
| Readings keyed by Hypixel's collection id; Lapis moves from INK_SACK to INK_SACK:4 (file and goals migrated once, config version 4) | Built, unit tested |
| Website: every collection with skill, tier, "~" warning; goals for any collection (grouped picker) with per hour/day time left; in-game collection goals show progress | Built, 104 + 13 tests pass |
| Not counted live: items taken from minions (menu open), Material Stash for these collections, dungeon drops. Reopening the collection menu corrects the total | Known limit |

## Spotify now playing card, mod 3.22.0 (2026-11-27)

- Tige's request and answers (2026-11-27): Spotify Web API (option B), display only (Spotify's own keys for play/pause/skip), shows everywhere with an option for only picked islands, Spotify only, play/pause icon shows the state, time as 1:23 / 3:45.
- Built: HUD element `spotify` (card: cover 32 px, title, artist, state icon, green bar moved every frame, time), Classic text style too; dashboard page Spotify (connect, status, island filter); `/coaltracker spotify [clientid <id>|login|logout]`. 420 tests pass. Not yet checked against a real Spotify account (needs Tige's Client ID).

## Item list cosmetics toggle, mod 3.21.3 (2026-11-27)

- Tige's request: a toggle to hide cosmetics. Dashboard Item List page, "Show cosmetics" (on by default). Cosmetic = rarity line type COSMETIC (skins, pet skins) or DYE, or "Furniture" / "... Cosmetic" in the first two lore lines. Recipes that use them still show them. 409 tests pass.

## Item list tooltip fix, mod 3.21.1 (2026-11-27)

- Tige's report: menu item tooltips were drawn under the item list, and hovering a list item showed no tooltip. The list now draws right after the screen background (Fabric afterBackground), before Minecraft's tooltip pass; the recipe view stays on top and draws its own tooltips at once. Checked in the dev client with the cursor on a list item and on a menu item (itemlist-tooltips-3.21.1.png).

## Item list and recipes (NEU/JEI style), mod 3.21.0 (2026-11-27)

- Built: package `itemlist`. Every SkyBlock item from the NotEnoughUpdates repo (MIT), downloaded on the player's PC (GitHub zip, checked at most daily, kept in `config/coaltracker/item-repo/`). Display stacks use the item's modern model id, head textures, leather colour, glint, and Hypixel's own pack model when the pack is loaded.
- Panel right of every menu and the inventory (toggle key O, dashboard toggles): pages, scroll, search (names first, then lore; `r:` rarity, `t:` type, `id:`, `-word`, quotes), category / rarity / sort (name, rarity, price) buttons. Tooltips add Bazaar buy/sell, lowest BIN (last read), NPC sell and "You have" (Storage + Sacks memory).
- Recipe view over the menu: Recipes / Uses tabs; crafting, Forge (time), NPC shop (seller + location), trades, mob drops (chance, scroll), Kat upgrades. Click ingredient = its recipes, right-click = uses, Backspace/Esc back. R / U / W on any hovered item, also menu slots. W opens the wiki (only repo wiki hosts, https).
- Stand-alone browser: `/coaltracker items` and dashboard page Item List.
- Checked: reader on 5,271 real repo files (cloud copy), new unit tests; previews in a dev client world. Unconfirmed: the GitHub download on Tige's PC (the cloud blocks GitHub zips), Hypixel pack models (no pack in the dev client); pet lore placeholders like {STRENGTH} show unfilled.

## Forge profit ledger (E3), mod 3.25.0 + app 1.26.0 (2026-11-28)

- Tige's answers 2026-11-28: forges regularly (anything); wants the "What to forge" ranking; input price switchable between Bazaar buy order and instabuy; its own section in the mod menu plus a website page. Plan in `FORGE_LEDGER_PLAN.md`.
- Mod: package `forge` (`ForgeBook` pure ledger, `ForgePrices` pure pricing and ranking, `Forge` glue), file `forge-ledger.json` per profile, sidebar section Forge (shown under All and Mining) with pages Forge Ledger (cards, live slots, history with details and Remove, by week, settings) and What to Forge (ranking, sort per slot-hour or per forge, Bazaar-only, hide recipes under 10 min on by default, inputs on click). Chat line with profit on collect (toggle). Quick Forge read from /hotm (default 30 %).
- Website: page Forge (`services/forge.ts`, `/api/forge`, `pages/Forge.tsx`): cards, slots, history, by week, by item, ranking from the mod's last snapshot. Forges seen by both PCs count once.
- Checked: unit tests (mod 425 pass, website 112 pass); dev client previews of both pages with live Bazaar and AH prices and real NEU recipes; website screenshot with a sample file.
- Unconfirmed: the tab text of a working slot ("N) Item: <time>") was never captured, so start detection is unconfirmed; tab item names are assumed to match NEU names. Awaiting Tige's capture and in-game check.

## Renamed to SkyCompanion, mod 3.24.0 (2026-11-27)

- Tige asked to rename the mod to SkyCompanion. Changed what players see: mod name in the mod list, dashboard window and sidebar logo, HUD footer, HUD editor title, chat prefix `[SkyCompanion]` (was `[Mining Suite]` / `[Coal Tracker]`), keybind category and "Open SkyCompanion" key, feature health report header, Spotify login page, log line. New command `/skycompanion` opens the dashboard (`/miningsuite` and `/coaltracker gui` still work).
- Kept on purpose: mod id `coaltracker`, `/coaltracker` command, jar name, all save and config files and folders (`coaltracker-lifetime.json`, `config/coaltracker/`, `coaltracker-debug/`). The mining HUD card is still titled "Coal Tracker" (it is the coal tracker feature, next to "Fishing Tracker" / "Foraging Tracker").
- Built on 3.23.0; all unit tests pass. Awaiting Tige's in-game check.

## Storage pages in a fixed grid, mod 3.113.0 (2026-12-07)

- Tige asked for the backpacks in the Storage preview to line up in a grid. Pages now fill left to right, row by row, in page order, and every card is the same size (made for the tallest page shown); a small backpack sits at the top of its cell. The dashboard Storage page gives its cards the same tallest height too. Decision ST10.
- Built and unit tests pass; checked in a dev world (screenshots/storage-grid-3.99.0.png). Awaiting Tige's in-game check.

## Storage preview in the /storage menu, mod 3.23.0 (2026-11-27)

- Tige asked for the preview inside the real Storage menu, NEU style. While Hypixel's "Storage" menu is open, a full-screen preview covers it: every Ender Chest page and backpack (remembered ones plus ones the menu lists but were never opened, "Not seen yet"), items with tooltips, worth, last seen, search (non-matching pages hidden, matches highlighted), total worth.
- Clicking a page card opens it (Tige chose the NEU way 2026-11-27): the left click is passed as one normal click on that page's icon. "Hypixel menu" button shows the real menu for that visit; "Storage preview" button brings it back. Clicks, drags, scrolls and keys are held back from the menu while it shows; Escape and the inventory key close it. Setting: Storage page > "Storage preview in the /storage menu".
- Built on 3.22.0 (item list panel hides while the preview covers the menu). Checked in a dev world (screenshots/storage-preview-3.21.0.png); 420 tests pass. Unconfirmed in game: icon names "Ender Chest Page N" / "Backpack Slot N".

## Storage memory and search (G3), mod 3.20.0 (2026-11-27)

- Built: Ender Chest pages ("Ender Chest (N/9)"), backpacks ("<Size> Backpack (Slot #N)") and the Personal Vault are copied while open (twice a second and on close), the inventory every 3 s on SkyBlock. Full items saved per profile in `storage.json`; glass/button rows dropped.
- Dashboard page Storage (General): every page as a chest grid with hover tooltips, worth (Bazaar/NPC, else last AH read), last seen; top search box searches items on this page and shows only pages with matches, highlighted.
- Search bar under open storage menus and the Storage menu: highlights matching slots (others dimmed), "N here", "Also in: ..." other pages. Keys and clicks on the focused bar never reach the menu.
- Unconfirmed in game: Ender Chest and Personal Vault titles, Storage-menu icon names ("Ender Chest Page N", "Backpack Slot N"), which row is the glass row. Feature Health reader `menu.storage`.
- Checked in a dev client world (screenshots storage-page-3.20.0.png, storage-search-bar-3.20.0.png); 401 tests pass.

## HUD background opacity, mod 3.19.0 (2026-11-27)

- Tige's request: HUD opacity customizable. Tige chose (2026-11-27) one slider "HUD background opacity" (0 to 100 %, steps of 5, default 85 % = the 3.0.0 look) on Settings > Look. Fades every card's background and border, and the Classic HUD's box (50 % at default); text is never faded. `Config.hudOpacity`, `HudCards.cardFill/cardBorder/classicFill` (decision UI11). The sack value panel beside menus is not a HUD card and is unchanged.
- Built, 394 unit tests pass (new `HudOpacityTest`); checked at 35 % in the dev client (`screenshots/hud-opacity-35-3.19.0.png`). Awaiting Tige's in-game check.

## HUD stat row overlap fix, mod 3.18.1 (2026-11-27)

- Bug (Tige's screenshot): on the card HUD the middle stat row (COAL/HR, HARD STONE/HR, TIME) used equal columns, so "HARD STONE/HR" ran into "TIME". Columns now size to their widest label or value (`HudCards.statColumns`, decision UI10); equal columns kept when everything fits; if the row still cannot fit, two-word labels drop to their last word (HARD STONE/HR -> STONE/HR), and only then is text cut with "…". The HUD preview now shows HARD STONE/HR.
- Built, all unit tests pass (new `StatColumnsTest`). Awaiting Tige's in-game check.

## Feature health page (G16), mod 3.18.0 (2026-11-27)

- Built, compiled, 388 unit tests pass (new `HealthTest`: book counts, errors/unread kept apart, JSON round trip keeps other versions' readers, every reported id is in the catalog). Screenshot of the dev client: `screenshots/feature-health-3.18.0.png`. Report export tested in the dev client.
- 54 readers (package `health`: `Readers` catalog, `HealthBook` state, `Health` facade) report matches, errors (exception, now caught per reader) and "couldn't read" lines. Dashboard page Feature Health (General), `/coaltracker health`, `/coaltracker health export` → `coaltracker-debug/feature-health-report.txt`. Saved in `config/coaltracker/feature-health.json`; lifetime file untouched.
- Built with Claude's recommended answers while Tige's are pending: mod only, kept forever with a Clear button, feeds shown per reader, page only (no chat notice on errors).
- Installed kolee-laptop (3.17.0 removed); LOLZ pending. Not yet run in a game.

## Wrong gear warning (G21), mod 3.17.0 (2026-11-27)

Status: built, compiles, 379 unit tests pass (GearTest). Installed on kolee-laptop TEST (3.16.0 removed); LOLZ pending. Not yet confirmed in game.

- Checks armor (own equipment slots), pet (tab Pet widget "[Lvl N] Name", or summon/despawn chat), equipment (necklace/cloak/belt/gloves, only from the /equipment menu once opened) and the held tool (first check of a session only).
- Saved gear per skill (up to 5 sets, closest set used) from the Wrong Gear page; skills without saved gear use the automatic rule (lore stats boost only another skill; small built-in pet list).
- On the skill's first action (mining clock running, a cast, a log broken): one chat line + 4 s on-screen title (switchable). Each problem once per session.
- Unconfirmed: /equipment menu title and item layout (rarity line "... NECKLACE" etc.), Autopet chat wording, tab Pet line with no pet.

## Skill XP check (3.21.2, idea S8 groundwork)
- Capture now also logs the action bar as the server sent it ("actionbar-raw"), read in an early Fabric ALLOW_GAME phase before other mods (SkyblockAddons, SkyHanni, Skyblocker) can rewrite or hide it. Always allows the message; changes nothing. Skill gains ("+X Mining") logged once a second. No Mixin.
- Reason: Tige sees "+X Mining" XP on block breaks while maxed, but 14 captures never saw it in the action bar text. Waiting for a 1 to 2 minute mining capture.

## Session coach (M22), mod 3.26.0 + app 1.27.0 (2026-11-28)

Status: built, compiles, mod 428 unit tests pass (CoachTest golden), app 124 + 13 tests pass (coach.test.ts). Not yet confirmed in game or on Tige's real sessions.
- Up to 3 tips per finished mining session (ability unused, coins/hr fade with lobby hint, slow restart after warps, coal share, inventory time, idle time, low mana), ranked by estimated coins lost, against the last 10 same-method sessions.
- Website: Coach card on session pages, Coach page. Mod: Coach block under the recap on Session History.


## Save backup and restore (G26), mod 3.27.0 (2026-11-28)

Status: built, compiles, 434 unit tests pass (new `BackupCoreTest`: contents, retention, startup reason, restore with and without lifetime, damaged backup changes nothing, path escapes). Page checked in the dev client (`screenshots/backups-3.27.0.png`, `backups-restore-3.27.0.png`); startup backup took 45 ms there. Not yet confirmed in game.
- Zip of `config/coaltracker/` (minus `item-repo/`, `exports/`, prices.json, ah-prices.json, item-index.json, accessory-catalog.json), `config/coaltracker.json` and `coaltracker-lifetime.json`, into `config/coaltracker-backups/`. About 220 KB each on Tige's data.
- Made on the first game start each day, before a new mod version first runs, before a restore, and with "Back up now". Keeps the last 7 daily/manual plus last 3 pre-update and 3 pre-restore.
- Restore: pick a backup, compare lifetime totals now vs in backup, optional lifetime checkbox (off), click twice; applied at the next game start before anything loads. Files in the backup replace current ones; newer sessions are kept.


## Minion snapshot (E12), mod 3.28.0 (2026-11-28)

Status: built, compiles, 441 unit tests pass (new `MinionTest`: catalog, title, menu reading, locked slots, estimate maths, visits/samples/emptied, json round trip). Page checked in the dev client (`screenshots/minions-3.28.0.png`). Menu layout NOT yet confirmed from a capture; every reading goes to the capture file ("minions") and Feature Health (`menu.minions`).
- Reads a minion menu the player opens: type + tier from the title, storage (columns 3-7 of rows 2-4, glass panes = locked), fuel (slot 19), hopper (28, "Held Coins"), upgrades (37, 46), "Time Between Actions"/"Max Storage" from any lore.
- Minions page: coins per day (Real/day when measured, else Est./day), waiting now, fills next; per minion Est./day, Real/day, full in, details (storage, fuel, upgrades, hopper, speed source, emptied, forget).
- Est./day: wiki speed per tier and drops per harvest (62 minions) + fuel/upgrade % + Diamond Spreading. Real/day: gain between two visits (not full, nothing taken, 10 min+), last 5 visits.
- Pricing (Tige): storage at the normal sell price (Bazaar or NPC whichever is more; tracked materials their own setting); after full only the hopper earns at 50 % / 90 % of NPC (70 % for the Enchanted Golden Hopper since 4.0.0-beta.24, U9).
- Not built (Tige: skip for now): full reminders, website page.
- 3.28.1 (Tige's request): panel top-left beside an open minion menu with the same data (coins/day, Est./day, Real/day, storage, stored value, full in, fuel, speed bonus, hopper, emptied). Toggle on the Minions page (`Config.minionPanel`, default on). Checked in the dev client (`screenshots/minion-panel-3.28.1.png`).


## /skycompanion as the main command, mod 3.33.0 (2026-11-29)

Status: built, compiles, 462 unit tests pass. Awaiting in-game check.
- Every command works as `/skycompanion <word>`; `/coaltracker <word>` is the same command tree under its old name (Tige's choice: keep it as an alias). `/miningsuite` still opens the dashboard.
- Bare `/skycompanion` opens the dashboard (as since 3.24.0); bare `/coaltracker` shows the help.
- All chat messages, hints and the help list now say `/skycompanion`. Mod id, files and folders stay `coaltracker`.

## Command and key cheat sheet (G25), mod 3.32.0 (2026-11-29)

Status: built, compiles, 462 unit tests pass (new `CommandDocsTest`: every `/coaltracker` subcommand and command word has an entry, every keybind is listed, click suggestion, section names and search). Awaiting in-game check.
- `command/CommandDocs`: one list of every command (9 sections) and key (5 keybinds + screen keys). The chat help prints from it; the test fails the build if a command or keybind is added without an entry.
- Bare `/coaltracker` and `/coaltracker help`: one line per section with a count. `/coaltracker help <section>` (session, mining, goals, routes, economy, hud, tools, setup, keys), `help all`, or `help <words>` searches commands and keys.
- Clicking a line types the command into chat (up to its first placeholder); nothing is sent until the player presses Enter. Keybinds show the key they are bound to right now.
- Not built (Tige: skip for now): dashboard page, website page.

## Craft profit finder (E13), mod 3.31.0 (2026-11-29)

Status: built, compiles, 456 unit tests pass (new `CraftPricesTest`: cheaper-to-craft / NPC shop ingredients, buy-only, locked and unknown recipes, volume and kind filters, from-stock maths, AH fees, unlock text; plus a check on the real NEU repo with the live Bazaar: 336 ranked in about 50 ms). Not yet confirmed in game.
- Dashboard page Craft Profit (General): crafting recipes and NPC shop trades ranked by profit per craft (cost, sells for, profit, margin, sold per week). Click a row for its ingredients and how each is got.
- Ingredients at the cheapest of buying (Bazaar buy order or instabuy, else AH lowest BIN), crafting it, or an NPC shop, up to 3 levels deep (switchable).
- Output after Bazaar tax, or lowest BIN after AH fees, or NPC when that pays more.
- "What I can make from my stock": recipes you can make from Storage + Sacks memory, how many times, and the gain against selling those ingredients.
- Filters: crafting / NPC shops, Bazaar weekly volume (default 1,000; also applies to ingredients bought), Bazaar only, hide recipes your read collection tier has not unlocked (default on), hide recipes whose collection was never read.
- Item list tooltips: "Craft cost · profit" line (switchable).
- Unconfirmed: real collection unlock for collections never opened (shown with "?").

## All goals in one place (A11), mod 3.29.0 + app 1.28.0 (2026-11-28)

Status: built, compiles, mod 446 unit tests pass (new `SkillGoalTest`: XP tables, Skills menu lines from capture-20261123-164226, readings/rate/json, skill goal progress, soonest-first order), app 128 + 13 tests pass (new `goalsAll.test.ts`). Website page checked (`screenshots/all-goals-website-1.28.0.png`). Not yet confirmed in game.
- Mod Goals page: "Order" dropdown, soonest first by default (dated goals by date, then hours-only, then no time yet, then reached), or the order added.
- Skill goals for all 12 skills: a level ("Farming 55") or an XP total for maxed skills ("600M Mining XP"). Read from the "Your Skills" menu (/skills) when opened; `skills.json` per profile. Time left = XP gained per day between menu reads (last 14 days, at least one day span); shown as days and a date, no hours (skill XP is not tracked live). "Add a skill goal" on the Goals page; `/coaltracker goal add 55 farming skill`, `next`/`max`, `/coaltracker goal add 600m mining xp`. Works on the pinned HUD goal.
- Website Records & Goals: one list of website and in-game goals, soonest first, "in game" tag (+ "on HUD"). In-game collection goals use the website's maths, lifetime goals the PCs' lifetime counters, skill goals every PC's skills.json; per-session and Coleweight goals show a note (progress in game). In-game goals are changed in game only.
- Not built (Tige: leave out): HotM level, pet level, trophy fish, Magic Power targets. HUD keeps one pinned goal.

## HUD layout per activity (G27), mod 3.34.0 (2026-11-29)
Status: built, compiles, mod 468 unit tests pass (new `HudLayoutsTest`). Not yet confirmed in game.
- One HUD layout each for Anywhere, Mining, Fishing, Foraging: position, size and on/off per card. Live layout = the running session's activity while one is tracked here, else Anywhere.
- New layouts start as a copy of Anywhere (your old layout), then are separate.
- `/skycompanion edit` opens the live layout; "Layout: X >" at the top switches the one being edited, "Copy from..." copies another layout in. Reset all / R / `/skycompanion hud ...` act on the layout in use (or being edited).
- Settings > Look: "HUD layout per activity" (on by default; off = Anywhere everywhere). `/skycompanion hud layout` says which layout is live and why.
- Not built (Tige: wait for the slayer tracker): Slayer layout.

## Discord summary (A3), mod 3.35.0 (2026-11-29)
Status: built, compiles, all mod unit tests pass (new `DiscordTextTest`). Not yet confirmed with a real webhook.
- 3.116.0 (2026-12-07): weekly chart legend no longer covers the "Coins per day" title (wraps under it), Diana's colour is pink instead of near-Mining amber (DS15). Compiles, tests pass, preview checked; awaiting Tige's next weekly post.
- Off by default. `/skycompanion discord set` (reads the copied link, or `set <url>`), `test`, `clear`, `on|off`, `min <minutes>`, `weekly on|off|now`; Settings > Discord summary has the same switches, Paste link / Send test / Remove link.
- Each finished session of any activity with at least 5 min active time (setting) posts its recap as one embed (same lines as the chat recap). "New best coins/hr" line when it beats every earlier session of the same activity (mining: same method). No pings.
- Weekly summary: after Monday 00:00 on this PC's clock, last week's totals per activity, coins/hr vs the week before, best session. Each PC posts its own.
- Footer: IGN, profile, PC name (each switchable; PC = Windows computer name).
- Game closed before a post went out: kept in `discord-pending.json`, sent on next start with "sent late".

## Slayer tracker with RNG meter (S4 + S10), mod 3.36.0 + app 1.30.0 (2026-11-29)
Status: built, compiles, all mod unit tests pass (new `SlayerTest`, 11 tests) and all website tests pass (new `slayer.test.ts`). **No slayer capture yet**: every line text is from the wiki, so it is unconfirmed in game. Feature Health lists 10 slayer readers.
- New activity Slayer (`slayer`): a session starts with "SLAYER QUEST STARTED!" and ends 5 min after the last boss kill with no new quest (setting on Slayer Analytics). A running quest always wins activity detection.
- All six slayers and tiers I-V from the quest sidebar ("Revenant Horror V"), tab Slayer widget as fallback. Spawn time (quest start to "Slay the boss!"), kill time (boss up to SLAYER BOSS SLAIN), failed/cancelled quests.
- Profit = drops minus quest cost. Quest cost from the tier table (half while Aatrox is mayor; Vampire costs Motes, counted as 0), charged as a session expense. Boss tokens (Revenant Flesh, Tarantula Web, Wolf Tooth, Null Sphere, Derelict Ashe) are slayer materials counted from sacks/inventory; RARE/VERY RARE/CRAZY RARE drop lines are valued at Bazaar (price setting) or lowest BIN, else NPC, from the item list repo names.
- Slayer XP gained and level / XP to next level from the quest complete lines (MAX for maxed slayers). Remembered in the config.
- RNG meter: stored XP from the complete message, the picked drop and its goal from the RNG Meter menu you open; %, bosses left and ETA at your bosses/hr.
- Dashboard section Slayer (History, Analytics with RNG meter and levels table, personal bests, end setting); skill switch "Slay". HUD Slayer card (bosses/hr, profit/hr, profit/boss, avg kill, RNG line) and a Slayer HUD layout. Compare Skills main rate Bosses/hr. Chat recap and Discord summary add Bosses and Profit lines. Website: activity switch "Slayer", session Slayer card, Compare Skills Bosses/hr.
- Wrong gear warning for slayer exists but is off by default and uses saved gear only (no automatic rule).

## Dungeon run log (S6), mod 3.37.0 + app 1.31.0 (2026-11-29)
Status: built, compiles, all mod unit tests pass (new `DungeonTest`, 8 tests; 495 in all) and all website tests pass (new `dungeons.test.ts`). **No dungeon capture yet**: every line text and the chest menu layout are from the wiki and other mods, so it is unconfirmed in game. Feature Health lists 11 dungeon readers.
- New activity Dungeons (`dungeons`): starts when you enter a dungeon, ends 5 min after the last run (setting on Dungeon Analytics).
- Per run: floor (E, F1-F7, M1-M7), score and grade, run time, deaths (team and own), Catacombs and class XP, team secrets % and crypts from the tab list.
- Chests bought in the end room and at Croesus (matched back to their run), with every item's value, chest price, keys and Kismet Feathers; items used up in the run (inventory and sack refills) as costs.
- Pages: Dungeon Runs (every run, click for chests), Dungeon History (sessions), Dungeon Analytics (live cards, per floor over 7 days / 30 days / all time, bests, settings). Sidebar section Dungeons with the "Dung" switch.
- HUD card Dungeons (runs, runs/hr, average run, profit/hr, last run) only in the Dungeon Hub. Dungeons HUD layout. Compare Skills main rate Runs/hr. Chat recap and Discord summary lines (Runs, Profit, Best run).
- Website: Dungeons in the activity switch, session page Dungeons card (per floor, run list with chests).
- Needs from Tige: a capture of 2 runs with debug on, buying a chest, and one Croesus claim.

## Pet tracker (G7, PT1-PT3), mod 3.38.0 (2026-11-29)
Status: built, compiles, all mod unit tests pass (new `PetsTest`, 7 tests; 502 in all). Tab Pet widget lines confirmed from capture-20261129-171135 ("[Lvl 93] Flying Fish", "1,107,190.9/1.2M XP (92.9%)"). Level-up chat line ("Your X leveled up to level N!") is from the wiki, unconfirmed; level-ups are also caught from the tab level changing.
- PT1: pet out now, level, rarity (worked out from the XP needed shown in the tab), XP/hr over the last 10 min, time and XP to next level and to max. Golden/Jade/Rose Dragon go to 200. XP table from the NEU repo constants/pets.json.
- PT2: time per pet per skill (session running) and Other (on SkyBlock, no session), XP gained per pet; per SkyBlock profile in `config/coaltracker/pets.json`. Session files get an add-only `pets` part (`byPet: {name: {ms, xp}}`) for every activity.
- PT3: level-up log (last 500), newest first.
- Dashboard page Pets (General). HUD card "Pet": off by default, anywhere on SkyBlock, hidden while the pet is max. No website (Tige's choice). Feature Health: `tab.petxp`, `chat.petlevel`.
- Not built: PT4 /pets menu roster (Tige skipped it).


## Skill dropdown, logo H, jar rename (3.40.0, 2026-11-30)
- Done: sidebar skill switch is a drop-down (Skill: All skills / Mining / Fishing / Foraging / Slayer / Dungeons) instead of six overlapping tabs. Preview: `-Dcoaltracker.previewSkill=true`.
- Done: logo is Tige's pick "H", an amber hexagon with a pickaxe cut out (`gui/LogoShape`, painted once per size by `Baked.logo`); same art as the Mod Menu icon `assets/coaltracker/icon.png`.
- Done: jar renamed `skycompanion-X+26.2.jar`; mod id and all files stay coaltracker.
- Awaiting Tige's in-game check.

## Hours to afford (E10), mod 3.41.0 (2026-11-30)
- Done: "Afford: 3h 24m Mining · 6h Fishing" line in item list tooltips (fastest first, up to 3 skills, after your purse; switch on the page), A key adds/removes the item.
- Done: dashboard page Hours to Afford (General): purse, fastest skill, wishlist with price / still need / fastest, click for every skill's hours, Make coin goal, Remove; add by typing an item or a coin amount in the search box.
- Done: `/skycompanion afford` (list) and `/skycompanion afford <amount>`.
- Done: purse reader from the sidebar (Feature Health `sidebar.purse`). 5 new tests (AffordMathTest); 512 tests pass.
- Awaiting Tige's in-game check.

## Mayor perks card + Mayor predictions (G29), mod 3.42.0 + app 1.32.0 (2026-11-30)
- Done: package `mayor` (`PerkBook` perk table with activity tags, `ElectionData` parser and term maths, `Mayors` fetch/save/HUD). Reads Hypixel's public `v2/resources/skyblock/election` (no key, no player data) at most hourly on SkyBlock and soon after a term or election closes; files `election.json` (last answer) and `election-history.json` (add-only, one entry per election seen). Feature Health `web.election`.
- Done: Calendar page starts with a Mayor perks block (mayor + minister perks, what each helps, which SkyCompanion features use it, skill switch filters), the running election (votes, share, perks, minister perk in blue) and two switches (HUD everywhere, election data on/off).
- Done: HUD card `mayor`, on by default, private island only unless "everywhere" is on (Tige's answer).
- Done: calendar mayor events use the real perks: no Fishing Festival when Marina won without it, minister events are sure (MINISTER_PERK) or dropped, Foxy's Extra Event picks Fiesta or Fishing Festival from its text. Mining Fiesta analyzer state comes from the election data when Cole is in office.
- Done: `/skycompanion mayor`.
- Done (website 1.32.0): page Mayor predictions (`services/mayors.ts`, `/api/mayors`, `Mayors.tsx`): running election chances, special mayor schedule (Scorpius/Derpy/Jerry every 8 years), when each perk and each mayor is likely back (simulation over the next 31 elections), recent terms. Archive of years 300-527 bundled from the wiki (`mayorArchive.json`). Calendar page uses the perks too.
- Tests: MayorTest (7) + HudTextTest update; website mayors.test.ts (6). Model check: its favourite won 21 of the last 48 normal elections (chance 1 in 5).
- Awaiting Tige's in-game check.

## All mining drops (Tige's request of 2026-12-01), mod 3.48.0

- Fixed: gemstones in [Sacks] messages were never counted. Hypixel writes a private-use font icon before every gem name; `SackMessages.cleanName` strips icons (also old symbols such as ❤ and α). Evidence: session 20261130-191044 broke ~10,100 ruby glass blocks with 0 gemstones credited.
- Fixed: mining only tracked in the Crystal Hollows. New `Config.miningIslands` (default on) adds `Mod.MINING_ISLANDS`: Dwarven Mines (incl. Glacite Tunnels), Mineshaft, Gold Mine, Deep Caverns, The End, Crimson Isle. `/skycompanion miningislands` and a Mining settings toggle switch it.
- Added materials (at the end, keys never reused): GLOWSTONE, END_STONE, NETHERRACK, MYCELIUM, SAND, RED_SAND, ICE, GRAVEL, FLINT, plus Block of Iron/Gold/Redstone/Lapis/Diamond/Emerald forms. NPC prices from Hypixel's items resource. Coleweight now counts the matching table rows; End Stone etc. collection goals use the session rate.
- Other drops: untracked items in [Sacks] messages during a mining session are valued by name (item index, else item repo) at the Bazaar/NPC price and added to coins (`Tracker.addOtherDrop`, `Stats.other`, session field `otherDrops`, HUD Misc, Overview/Profit "Other drops" line). Lifetime keeps only the coins.
- Tests: AllMiningDropsTest (5); ColeweightTest, CollectionMenuTest, PagesTest updated.
- Not confirmed: the exact tab-list "Area:" names for Mineshaft/Gold Mine/Deep Caverns/The End (from SkyHanni island names), and glowstone location. Awaiting Tige's in-game check.

## Progress bar for long jobs (V24), mod 3.55.0 (2026-12-02)
- Done: a slim bar along the top edge of the dashboard page area plus a short label at the right of the page heading while a long job runs: item list load/download/reading (real % when GitHub sends the size), Auction House price read (page by page %), Bazaar refresh (only if it takes over 1.5 s), Back up now, settings export/import, accessory list and item index downloads.
- Green and fading when done, red with the reason for 4 s when it fails; quick jobs never show.
- Tests: JobBoardTest (7). Preview: `-Dcoaltracker.preview=HOME -Dcoaltracker.previewJob=40|-1|fail` (screenshot `screenshots/v24-job-bar.png`).
- Awaiting Tige's in-game check and answers (where else to show it).

## Rare drop log (G23), mod 3.54.0 (2026-12-02)
- Done: every RARE / VERY RARE / CRAZY RARE / INSANE / PRAY TO RNGESUS / RNGESUS INCARNATE / PET DROP chat line anywhere on SkyBlock (Diana "You dug out" drops included) goes into one log, `config/coaltracker/rare-drops.json`, kept per profile (newest 3000).
- Each drop: time, item, count, Magic Find from the message, skill it happened in (or Other), value at the time (Bazaar by the price setting, else lowest BIN, else NPC; unpriced = –), and "since last": bosses (slayer), sea creatures (fishing), burrows (Diana), runs (dungeons), blocks (mining) or logs (foraging) since the last drop of the same item; Other drops get time since last.
- Dashboard General > Rare Drops: cards (drops, worth, today), best drop, skill filter, "Hide drops under" (all/100k/1M/10M), Every drop table (newest 200), By item table (drops, worth, average since last), Notices settings.
- Toast kind "Rare drops" for drops worth 1M or more by default (Every/100k/1M/10M/Never); unpriced non-plain-RARE drops (pets, CRAZY RARE) still toast.
- Screenshot on big drops: off by default; when on, a normal vanilla screenshot (screenshots folder) for drops worth 10M or more (1M/10M/50M/100M).
- Session recap: one "Rare drops N worth X: top 3" line replaces the old plain list.
- Old drops: at first start, rareDrops lists saved in fishing, slayer and Diana sessions are copied in once (marked ~, session end time, no Magic Find or value).
- Feature Health reader `chat.drop`. Config `rareDropToastMin`, `rareDropScreenshot`, `rareDropScreenshotMin` (Alerts section of the settings file), `rareDropHideUnder` (add-only). Lifetime file untouched.
- Tests: RareDropLogTest (5). Line formats confirmed: fishing RARE DROP (capture-20261122-110651); slayer, Diana, PET DROP wording from the existing readers and usual wording, unconfirmed.
- Awaiting Tige's answers to the 5 plan questions (recommended answers built) and in-game check.

## Settings export / import file (G32), mod 3.53.0 (2026-12-01)
- Done: Backups page > Settings file: Export settings writes `config/coaltracker/settings-file/skycompanion-settings.json`; Open folder; on the other PC put the file in the same folder, tick the parts to import (HUD layouts, Look, Goals, Routes and waypoints, Alerts and reminders, Other settings; all ticked by default), click Import twice.
- Done: a "Before import" backup zip of every save is made first (kept 3, like other special backups); nothing changes if it fails. Each ticked part replaces this PC's values; routes.json is replaced only when Routes is ticked (following a route stops).
- Done: never exported or imported: sessions, lifetime file, collections and other save files, Discord webhook + PC name, profiles/account snapshots, purse, slayer levels/meters, Diana counters, measured ability cooldown, Quick Forge %. Goals move per profile.
- Done: `/skycompanion settings` (opens the page), `settings export`, `settings import`.
- Settings added in later versions travel automatically (unlisted keys go to Other settings).
- Not done: wrong gear saved sets (gear.json) and Spotify setup are not in the file.
- Tests: SettingsFileTest 12 (583 tests pass). Not checked in the preview client. Awaiting Tige's in-game check.

## Price alerts for any item (E16), mod 3.52.0 (2026-12-01)
- Done: price alerts work for every item, not only Enchanted Coal, Concentrated Stone and Silex. Bazaar items use the Bazaar (instasell or sell offer, as before); items not on the Bazaar use the Auction House lowest BIN.
- Done: item list key P over any item (list, recipe view or menu slot) turns the search box into a price box: type 520 / 1.2k / 2.9m, Enter saves, Esc cancels. Higher than now = "rises to" (Bazaar instasell), lower = "drops to" (Bazaar sell offer = what you pay). Tooltips show the item's alerts and "P: price alert".
- Done: `/skycompanion alert [offer] <above|below> <price> <item>` takes any item name or id (exact name, id, or the only name starting with what you typed).
- Done: notices go through toasts (kind PRICE) as since 3.44.0. AH alerts are checked after each new AH read; the mod reads the public AH listing about hourly while an AH alert exists (`Config.priceAlertsAuctions`, dashboard Utilities > Price alerts toggle; failed read waits 10 min).
- Old alerts keep working (two new fields with defaults).
- Not done: the dashboard add form still offers only the 3 tracked items (any item via P or the command); no alert editing (remove and add again).
- Tests: PriceAlertsTest +5 (571 tests pass). Not checked in the preview client. Awaiting Tige's in-game check.

## HUD editor snap guides (V22), mod 3.51.0 (2026-12-01)
- Done: while dragging in `/skycompanion edit`, a thin cyan line across the screen shows what the element snapped to: screen margin, screen centre, another card's edge, or (new) another card's centre. At most one vertical and one horizontal line. Shift still places freely (no line).
- Done: click a card to select it (light gold outline, label shows its x, y); arrow keys nudge it 1 px, Shift+arrow 10 px, kept on screen. Click empty space to deselect. Hint text is now two lines.
- Changed: hidden cards are no longer snap targets (a line to an invisible card would be confusing).
- Not done: snapping or guides while resizing; a settings switch (Shift already turns snapping off).
- Tests: HudTextTest `snapGuidesSayWhichLineWon`, `arrowNudgeStaysOnScreen` (566 tests pass). Not checked in the preview client.
- Awaiting Tige's in-game check.

## Diana profit tracker (Tige's request of 2026-12-01), mod 3.50.0 + app 1.33.0
Status: built, compiles, all mod unit tests pass (new `DianaTest`, 7 tests). **No Diana capture yet**: every line text is from the wiki (pre-rework Griffin Burrows page + Oct 2025 rework changelog), so it is unconfirmed in game. Feature Health lists 4 Diana readers. Built on the recommended plan (`DIANA_PLAN.md`) while Tige's answer was pending.
- New activity Diana (`diana`): a session starts on the first Griffin burrow / treasure / creature line and ends 5 min after the last one (setting on Diana Analytics). The clock runs for 2 min after each Diana line.
- Counts burrows, chains finished, treasure burrows, coins dug ("Wow! You dug out N coins!"), treasure items ("RARE DROP! You dug out a ..."), creatures by type (12 incl. rework mobs) and RARE DROP lines while digging (Chimera, Minos Relic, ...), priced at Bazaar or lowest BIN when found.
- Griffin Feather and Ancient Claw (+ Enchanted Ancient Claw) are new materials (end of materials.json, activity diana): counted from inventory and sacks, so their chat lines are not valued twice.
- "Mobs since last" Sphinx / Inquisitor / Manticore / King Minos, kept across sessions in `Config.dianaSince`.
- Profit = coins dug + drops, no cost side. HUD card Diana (profit/hr, burrows/hr, profit/burrow, mobs, Inquisitors, since Inquisitor, coins dug) and a Diana HUD layout. Dashboard section Diana: Diana History, Diana Analytics. Recap, Compare Skills (Burrows/hr), Discord colour, Mayor perks filter (Mythological Ritual, Huntress' Intuition). Wrong gear warning for Diana off by default.
- Website 1.33.0: Activity switch shows Diana once a session exists; session page Diana card (burrows, coins dug, creatures, drops); Compare Skills Burrows/hr.
- Not built on purpose: burrow guessing, waypoints, arrow solving, Inquisitor alerts or party share (gameplay help, not tracking).
- Needs: a capture of a few chains with `/skycompanion debug` on, and Tige's in-game check.
- 3.66.0 (2026-12-05): Tige reported every burrow counted twice. A burrow that gives a creature or treasure is dug twice, so burrows now count only from the "You dug out a Griffin Burrow!" and "chain finished" lines (DI7). Sessions saved before 3.66.0 keep their inflated burrow counts. Awaiting Tige's in-game check.
- 4.0.0-beta.15 (2026-12-12): Chimera and other enchanted book drops were counted at 0 coins (no price for the chat name), so they never showed in profit. Book drops are now priced by their book id, normal then ULTIMATE_ (DI9); the slayer tracker and rare drop log get the same fix. Unit tests pass; awaiting Tige's next Chimera.
- 3.70.0 (2026-12-05) + app 1.36.0: shards charmed, captured, loot-shared or caught while digging are counted and valued (DI8): HUD line, a Shard table on the Diana pages and the website Diana card. Charm line confirmed for a Diana mob from Tige's game log (Empyrean Sphinx, 2 Sphinx Shards); Diana only by Tige's choice; captured / loot share forms unconfirmed. Awaiting Tige's in-game check.

## Dashboard Home page (V9), mod 3.49.0 (2026-12-01)
- Done: new first page "Home" (top of General). The dashboard opens on Home the first time after the game starts, then remembers the last page as before.
- Done: a grid of cards the player picks (3 across, 2 on narrow windows), each with an item icon, a title, one big value and a line under it. Progress cards show a ring (pinned goal, dailies, pet level); Coins per hour shows its graph.
- Done: 14 cards: Coins today (saved sessions since local midnight plus the running one, counted once), Coins per hour, Pinned goal, Booster Cookie, Next event (next with a reminder on, else the next one), Dailies, Session time, Lifetime coins, Efficiency, Coleweight, Pet, Mayor, Sacks worth, Next minion full. Starting six: Coins today, Coins per hour, Pinned goal, Booster Cookie, Next event, Dailies (suggested answer).
- Done: drag a card to move it (the others make room, an outline shows where it lands), click to open its page, hover for the × that removes it, "Add a card" drop-down and "Reset cards" under the grid. Saved in `Config.homeCards` (add-only, null = starting six).
- Not done: wide/tall card sizes (all one size for now).
- Tests: HomeLayoutTest (10, including every card building without a game); IconBookTest checks the card icons. Preview `-Dcoaltracker.preview=W_HOME` (made-up values).
- Awaiting Tige's answers and in-game check.

## Sidebar and card icons (V7), mod 3.47.0 (2026-12-01)
- Done: a small vanilla item icon beside every sidebar page (coal ore, pickaxes, fishing rod, cod, oak log, axe, sword, skulls, chest, cookie, clock and so on), drawn with the game's own item renderer. The open page's icon sits on a chip in the accent's soft colour, so it follows the theme. Icons are skipped for rows scrolled out of view.
- Done: every section title inside the dashboard pages gets an icon on an accent chip, picked from words in the title (cookie for buffs, compass for waypoints, gold for prices, ...), the page's own icon when no word matches.
- Done: HUD card titles (Cards style) get an icon chip: the tracker card by its skill (coal ore for mining), every other card by its element. Long tracker titles are shortened so they never run into the status pill. Classic HUD untouched.
- Done: Settings > Look "Icons" switch, on by default (suggested answer); off gives the 3.46.0 look.
- Not done: SkyBlock-specific textures (drills, gemstones) since only vanilla items exist without a resource pack; control cards in Settings have no icons (too many).
- Cost (preview client, software renderer): about 0.18 ms more per dashboard frame with icons on (0.36-0.40 ms off, 0.54-0.60 ms on).
- Tests: IconBookTest (4, including every icon id checked against the game jar). Preview `-Dcoaltracker.preview=W_<PAGE>|W_HUD`, screenshots/icons-3.47.0-*.png.
- Awaiting Tige's scope answers and in-game check.

## Motion polish (V5), mod 3.46.0 (2026-12-01)
- Done: Settings > Look "Animations" switch (on by default, suggested answer). Off draws exactly the 3.45.0 look.
- Done: dashboard number tiles count up from zero when a page opens (0.6 s) and glide to new values on each refresh or Session/Lifetime switch. Text that is not a single number (times, dates, words) just changes.
- Done: pages fade and slide in (0.22 s, one fill over the content); toggle knobs slide and their colour eases; drop-down lists and the skill list unroll from their control.
- Done: coins/hr flashes green when it rises and red when it drops, fading back over 1.2 s: the HUD tracker card headline (colour only, no text built while drawing) and dashboard tiles labelled coins or profit per hour. No flash when starting from 0.
- Not done: Classic (2.x text) HUD, HUD numbers gliding (would build text every frame; HUD keeps finished text, rule 5).
- Cost measured in the preview client (COMPARE page, replaying the animation every 1.5 s): about 0.15 ms more per dashboard frame while animating (0.52-0.6 ms off, 0.66-0.8 ms on), nothing once settled.
- Tests: MotionTest (5). Preview `-Dcoaltracker.preview=<PAGE> -Dcoaltracker.previewReplay=<ms>`.
- Awaiting Tige's scope answers and in-game check.

## Interactive graphs (V3), mod 3.45.0 (2026-12-01)
- Done: hovering any dashboard line graph shows a guide line at the nearest point, a dot on the line and a small box with the exact value and when it was: clock time (with the date when not today) plus time into the session ("after 1h 05m"). Graphs: live coins/hr and coins earned (mining, fishing, foraging), saved session coins graphs (History pages), the price history graph (value as "x.xx each", reading time).
- Done: hovering a pie slice or its legend line lifts that slice 4 px out from the centre, highlights its legend line and shows its % share and name in the middle of the ring. Long legend names are cut so they no longer run into the value.
- Not done (suggested answers): website charts (already have hover tooltips), click-to-hide legend entries, bar graphs (values already written beside each bar).
- Sessions saved before 3.6.0 have no clock times; their hover says "after 22m of activity".
- Tests: GraphMathTest (5). Preview client checked (`-Dcoaltracker.preview=GRAPHS -Dcoaltracker.previewMouse=x,y`, screenshots/graphs-3.45.0-*.png).
- Awaiting Tige's scope answers and in-game check.

## Toast notifications (V2), mod 3.44.0 (2026-11-30)
- Done: short mod notices show as cards top right instead of chat lines: pickaxe ability ready, drill fuel low, forge ready, goal reached, cookie / God Potion / Filet notices, wrong gear, price alerts, event reminders, dailies, trophy fish and fishing luck, profile switch. Icon, up to 2 lines, timer bar, "x2" for repeats, at most 3 stacked, slide in and out.
- Done: Settings > Toast notifications: on/off (off = chat as before), seconds on screen, most at once, test toast, and an "Also send to chat" switch per notice kind (all off by default). Move or hide the "Toasts" card in /skycompanion edit.
- Unchanged: Booster Cookie popup, wrong-gear title, session recaps and command replies.
- Config: `toasts`, `toastSeconds`, `toastMax`, `toastAlsoChat` (add-only). Lifetime file untouched.
- Tests: ToastQueueTest (5) + HudTextTest update. Preview client checked (screenshots/toasts-3.44.0.png).
- Awaiting Tige's scope answers and in-game check.

## Accent colour + theme presets (V1), mod 3.43.0 (2026-11-30)
- Done: Settings > Look gets "Theme" (Dark = the 3.0.0 look, Midnight = deeper and bluer, OLED black = pure black panels) and "Accent colour" (6 dots: amber, blue, green, purple, red, pink), plus buttons "Custom hex colour" (typed #RRGGBB or #RGB, live preview dot, too-dark colours refused) and "Reset to Dark + Amber".
- Done: everything drawn from `Theme` follows: dashboard window, sidebar, cards, toggles, sliders, drop-downs, titles, the logo, and the HUD cards (background, border, values, graph). The HUD opacity slider still applies on top. Good/bad/warning/blue status colours and chart category colours never change.
- Config: `themeBase` + `accentColor` (add-only, old files get Dark + amber). Lifetime file untouched.
- Tests: ThemeTest (4). Preview client checked: Midnight settings page, OLED + blue accent picker, Midnight + purple HUD cards.
- Awaiting Tige's in-game check.


## Flawed gems out of the best pick + hand-picked sell method (3.56.0, 2026-12-02)
- Tige: Ruby was valued as a sell offer of Flawed Ruby, which takes far too long to sell. Asked to leave Flawed gems out and for a manual setting.
- Done: `Config.skipFlawedGems` (default on) skips every `FLAWED_*_GEM` item in automatic Bazaar picks (all methods, Best column, sacks, HUD source). Toggle on the Profit page (shown when a gem is in the table) and in Settings, Prices.
- Done: per-material "<Material> sells as" drop-down under Selling methods on the Profit page: Automatic, any Bazaar item with instasell or sell offer (coins per item shown), or NPC. Saved in `Config.sellExactByMaterial`; wins over the method and `sellas` settings; falls back to automatic if that item has no Bazaar price.
- Config: two add-only fields. Lifetime file untouched. Coins already counted keep their old value.
- Tests: PricingTest.flawedGemsAreLeftOutUnlessPickedByHand (596 pass).
- Awaiting Tige's in-game check.

## What should I mine now? (M19), mod 3.57.0 (2026-12-02)
- Tige picked M19 on 2026-12-02. Ranks what Tige has actually mined by coins per hour today: own units per hour from saved sessions x today's prices (`PriceManager.perUnit`, so selling methods, Flawed skip and "sells as" picks apply).
- Done: pure `analytics/MineNow` (group by main material or mining method, newest N sessions per group, minimum length, other drops at their old value, expenses subtracted, usual island, per-material parts, unpriced flag). Page Mining > What to Mine (drop-downs Rows / Sessions per row / Leave out sessions under, click a row for its drops), Home card "Best to mine", `/skycompanion mine` (top 5 in chat). Current profile only.
- Config: add-only `mineNowSessions` (10), `mineNowMinMinutes` (10), `mineNowByMethod` (false). Session files and lifetime untouched; nothing is revalued on disk.
- Tests: MineNowTest (6), 602 pass.
- Awaiting Tige's answers (defaults used) and in-game check.

## Progression guide and loadout, mod 3.58.0 + app 1.34.0 (2026-12-02)
- Tige's request of 2026-12-02 (plan docs/PROGRESSION_GUIDE_PLAN.md, option A, SkyblockOverhaul Diana guide style). Tige's answers: armor and equipment as two upright columns of 4; gemstone and coal mining first; content from Mining Cult with full credit to the authors (Tige says Mining Cult allows that); read inventory, pets, armor, equipment, powder, HotM level and attributes from menus the player opens (API maybe later); storage counts as owned; buy button copies the command; no Must/Should/Can tags for now; mod and website.
- Done: package `progression`: pure `ItemFacts` (custom data: enchants, reforge, recomb, gems with quality, potato books, stars, drill parts, pet info), `Guide` (JSON format, credit line), `Owned` (per profile snapshot), `Match` (have / needs upgrades / in storage / missing / not read yet, chips, steps, cost, cheapest next, suggested stage), `MenuText` (pets, HotM, attributes menus), `Export` (matched views for the website); glue `Progression` (reads worn armor and inventory every second, tab pet + Powders widget, /equipment, pets, HotM and attributes menus when open; Storage memory items; MP from Accessories; progression.json). Page Mining > Progression: guide drop-down, stage stepper, `Row.Loadout` (armor and equipment 4x1 columns, pets, tools, summary, item card with enchant and upgrade chips, Copy buy command / Recipe / Set as goal) and `Row.Stepper`, step list (manual steps tick by click), credit, "What the mod has read". Website page Progression (`/api/progression`, reads the mod's matched views).
- Guides: `assets/coaltracker/progression/mining-gemstone.json` and `mining-coal.json` ship with credit and no stages: **waiting for Tige to send the Mining Cult guide text and author names**.
- Unconfirmed (need a capture): pets menu title and pet items, HotM tier text, attributes menu layout. Health readers `tab.progression`, `menu.progression`.
- Tests: ProgressionTest (6), 608 pass; app progression.test.ts (2), 155 pass. Checked in the dev client with `-Dcoaltracker.preview=W_PROGRESSION` (made-up sample guide).

## Rough gems out of the best pick too (3.59.0, 2026-12-02)
- Tige: also leave Rough gemstones out. `PriceManager.isFlawedGem` now matches `ROUGH_*_GEM` and `FLAWED_*_GEM`; same `skipFlawedGems` toggle (field name kept for old config files), label now "Rough and Flawed". Rough stays choosable in the "sells as" drop-down. 608 tests pass. Awaiting in-game check.

## Server card: FPS, ping, TPS, day (3.60.0, 2026-12-02)
- Built: HUD element `server` (on by default, anywhere on SkyBlock, top centre), one pill row with a status dot per item, dividers, Classic style one line. Package `server` (`ServerStats`, `ServerHud`), `CardModel.Pills`, `HudCards.drawPills`, preview `-Dcoaltracker.preview=SERVER` (screenshots/server-card-3.60.0.png). ServerStatsTest 7 tests; 615 tests pass.
- Not yet checked on Hypixel: whether Hypixel keeps our own player-list latency updated (ping shows "–" if it never sends one) and how TPS reads in a real lobby.

## Discord graphs and better look (3.61.0, 2026-12-04)
Status: built, compiles, all unit tests pass (new `DiscordChartTest`, updated `DiscordTextTest`). Not yet seen in a real Discord channel.
- Session post: title with activity emoji, method and time; inline grid (Coins, Coins/hr, vs average, Time, Efficiency, Uptime, Coleweight), Top drops, Best 2 min, Goals with ▰▱ progress bars, "More" with the rest of the recap. Colour strip green above average, red below, gold on a new best. Player head (mc-heads.net) next to your IGN.
- Chart picture drawn by the mod: coins/hr over the session with your average dashed, and a donut of drops by coins (top 2 + Misc). Uploaded with the post (no chart service).
- Weekly post: Total coins (vs last week), Time played, Sessions, one field per activity, Best session; chart of coins per day by activity and coins/hr per day vs last week.
- `/skycompanion discord test` now posts your last session with the real look (titled "Test"). Settings > Discord summary: "Charts in posts" switch.

## SkyCompanion Loader: auto-update on launch (mod 3.67.0 + loader 1.0.0, 2026-12-05)
Status: built, compiles, unit tests pass (loader `LoaderLogicTest`, mod `UpdaterInfoTest`). Checked in the cloud in a real 26.2 client: the loader loads 3.67.0 from its cache in the same launch (client entrypoint, mixin applied to ClientLevel, font + assets, version shown), and the fallback copies the jar to mods and shows the restart toast. Not yet checked: a real download from a GitHub release on Tige's PCs, the Windows exit swap, and the first switch from the old mods-folder jar.
- Loader jar `skycompanion-loader-1.0.0+26.2.jar`, settings `config/coaltracker/updater/updater.json`, state `state.json`, builds cached there (current + previous; left out of backups).
- `/skycompanion update` shows the running build and last check; `on`, `off`, `pin <version>`, `unpin`, `rollback`, `token` (from clipboard).
- Releases published by GitHub Actions on every push to main with a new version.
- 3.68.0 + loader 1.1.0 (2026-12-05): repo public, no token needed; `/skycompanion update` only mentions a token if one is saved. Loader 1.0.0 still needs a token, so install loader 1.1.0 by hand once.

## Hypixel update readiness, H pack part 1 (mod 3.69.0 + app 1.35.0, 2026-12-05)
Status: built, compiles, unit tests pass (mod and website, shared goldens recomputed). Not yet checked in game. Decisions HR1 to HR5.
- H1 Accessory Bag revamp: the reader still matched on 2026-12-04 (24 and 21 ids per page), so no reader change. UI renamed to Accessory Power (AP); Divine rarity 28; Rift Prism case removed. Still open: tab widget reader and Jacobus slot cost (need a capture).
- H2 Break Ticks + upgrade calculator use the 0.27.3 gemstone strengths. Fractional ticks (0.28) wait for release.
- H3 Mining Remastered and H5 Pet Growth: Alpha only, waiting for release.
- H4 compactors in sacks: already handled since 2.14.0.
- H6 Magic Find: the new MF icon is read by the rare drop, slayer, Diana and fishing readers; older rare-drop entries with names like "Foul Flesh) (+109 Magic Find" are cleaned on load and their MF filled in.

## Accessory Power per coin, honest version (mod 3.72.0 + app 1.37.0, 2026-12-05)
Status: built, compiles, unit tests pass (mod and website share the golden `plans`; the website's own planner matched the plans the mod produced). Not yet checked in game. Decisions AP1 to AP7.
- Upgrade of the Accessory Power target planner (idea E20, Tige's answers of 2026-12-05): no double buys (a lower tier later replaced is skipped), "Plan: highest tier only", "Plan: sell the old tier" (off by default), bag slots with Jacobus +2 slot price, stat multiplier and Tuning Points per step and in total. Same on the website Accessories page.
- Bag reader re-checked with Tige's capture of 2026-12-05 (capture-20261205-170037): 119 ids over 6 pages, matching the game's 119/121.
- Jacobus prices per step are not on the wiki; the player types the price (default 10M, the stated maximum). The capture tool now dumps the "Accessory Bag Upgrades" menu so a later version can read it.
- Run on Tige's real files (1101 AP to 1500): about 1.36B without slots, 1.42B with 121 slots (6 × +2 slots at 10M), 1.61B with highest tier only.
- 3.75.0 + app 1.38.0 (2026-12-06): Tige found "AP to gain" (583) far below what was left. It only added the next tier of each missing accessory plus recombs of owned ones. The card is now "AP to max": every accessory at its best tier, recombobulated when recombs are on (982 on Tige's bag), with the list's own total in a note. The planner can now buy a tier and recombobulate it in one move when the plain tier gives no more AP than the owned recombobulated one (Candy, Speed, Tarantula, Soulflow, Blood God families on Tige's bag). Known: the catalog's upgrade data puts Powder of the People below Few/Many, so the planner stops at Many (to fix separately).

## Menu reorganization, part 1 (mod 3.77.0, 2026-12-06)
Status: built, compiles, unit tests pass. Not yet checked in game. Decisions MR1 to MR8.
- Profit Tracker: All skills = today since local midnight (or all time), with profit by skill; one skill = its running or last session (or all time), item by item. Overview folded in.
- Collection, Goals and Rare Drops follow the sidebar skill; the heading shows a chip in the skill's colour.
- Picking a skill moves its section to the top and shows its own History and Analytics there.

## Menu reorganization, part 2 (mod 3.78.0, 2026-12-06)
Status: built, compiles, unit tests pass. Not yet checked in game. Decisions MR9 to MR12.
- Settings has six tabs: General, HUD, Notifications, Tracking, Prices, Connections. Feature pages link to the tab holding their settings.
- Mining Settings and Spotify pages folded into the Tracking and Connections tabs. Fishing's session end timer can now be changed.

## Menu reorganization, part 3 (mod 3.81.0, 2026-12-06)
Status: built, compiles, unit tests pass. Not yet checked in game. Decisions MR13 to MR17.
- Top switch Session / Profile / Lifetime; "Numbers shown" and "Lifetime totals" settings removed.
- One "Track mining in" choice; efficiency timings folded under "Show advanced"; Bazaar refresh slider removed.
- Notifications: one Off / Toast / Toast + chat row per notice kind.
- One "sells as" row per item; mayor/dailies/cooldown "shows on", soulbound and locked-recipe choices are drop-downs.

## Hypixel's skill colours, idea V25 (mod 3.87.0, 2026-12-06)
Status: built, compiles, unit tests pass. Not yet checked in game. Decisions SKC1 to SKC3.
- Each skill in Hypixel's colour (Mining gold, Fishing aqua, Foraging dark green, Slayer red, Dungeons dark red, Diana yellow) on the heading chip, the All-skills split, the skill drop-down and the live coins/hr line. With a skill picked in the sidebar the whole dashboard accent becomes its colour; All skills and the HUD keep the player's accent.
- Settings > General > Look "Hypixel skill colours" switch; off = old colours.

## Loadout awareness, idea G35 (mod 3.84.0, 2026-12-06)
Status: built, compiles, unit tests pass. Not yet checked in game. **The /loadout menu and swap chat text are guesses until Tige's capture** (readers `menu.loadout`, `chat.loadout` on Feature Health). Decisions LO1 to LO7.
- Loadout worn now: Hypixel's loadout name first (swap chat line or the /loadout menu, remembered per profile in `loadouts.json` with the armor worn then; changing armor by hand makes it stale), else the Wrong Gear set it matches exactly ("Mining gear 1"), else unknown.
- Sessions split time and coins at each loadout change (add-only session part `loadouts`). Every skill's History ends with a "By loadout" coins/hr table; Untagged shown apart.
- Wrong Gear: loadouts can be marked as right per skill; with one marked and Hypixel's name known, the name is checked instead of every piece.
- Tracker card subtitle shows the loadout (Settings > HUD switch), recap has a Loadout line. Never opens, swaps or clicks anything.

## SkyCompanion menus: title, pause, options, loading (mod 3.92.0, 2026-12-06)
Status: built, compiles, unit tests pass, checked in the cloud client (title, pause, options and loading screens draw; buttons placed). Not yet checked in game by Tige. Decisions CM1 to CM7.
- Title screen (direction A): crystal backdrop, logo, Singleplayer / Multiplayer / SkyCompanion dashboard, Options / Mods / Quit row, icon row; account + skin card and last session card on wide screens. Realms hidden.
- Pause menu: just the buttons (Back to Game, Dashboard, HUD editor, Advancements, Statistics, Options, Disconnect and any other mod's) over the game's blur, no panel or cards (CM8).
- Backdrop: pre-painted 2560x1440 crystal cavern, scaled to the window off the game thread (CM8).
- Options: category list + quick video settings; screens behind it unchanged.
- Loading screen: SkyCompanion logo and accent bar (second Mixin).
- Settings > General > Look "SkyCompanion menus" switch. Previews: `-Dcoaltracker.preview=MENU_TITLE|MENU_OPTIONS|W_PAUSE`.

## First-run setup, idea UX1 (mod 3.111.0, 2026-12-07)

Status: **Unit tested** (`FirstRunTest`, `PagesTest.skillsHiddenInTheSetupLeaveTheSidebar`), setup page seen in the preview client. Not yet confirmed in game by Tige.
- Three steps on a dashboard page that is never in the sidebar: skills you play, HUD (style, which cards, HUD editor button), selling method.
- Shown once to everyone (Tige's choice, 2026-12-07): every dashboard open goes to it until Finish or Skip. Again from Settings > General or `/skycompanion setup`.
- Unticked skills: pages, skill switch entry, HUD cards (also in the HUD editor), notices and their Settings rows are hidden; still tracked. Forge follows Mining. Home cards are not filtered.
- One chat line on the first SkyBlock join until the setup is done. Preview: `-Dcoaltracker.preview=SETUP`.

## One skill table, idea CH1 (mod 3.100.0, 2026-12-07)
Status: built, compiles, unit tests pass. Refactor only, nothing to see in game. Decisions CHS1 to CHS4.
- `Activity` holds each skill's name, colours, emoji, icon and rate label; skill lists are built from it; `SkillTableTest` fails the build if a new skill is missing anywhere (mod and website).
- CH2 part 1: `/skycompanion` commands split from one 1,290-line file into `Commands` + five group files, code moved verbatim. CH3: CLAUDE.md slimmed to rules and checklists; feature map in `docs/FEATURES.md`. CH2 part 2 (3.115.0): DashboardScreen drawing split into six helper classes, screenshots identical to 3.113.0. CH2 part 3 (3.115.0): CoalTrackerClient split into registration + `ClientTick`.

## "A reader broke" alert (G33), mod 3.106.0 (2026-12-05)
Status: built, compiles, unit tests pass (`BrokeRuleTest`). Not yet checked in game; needs about a week of play before it can fire. Decisions BR1 to BR6.
- Feature Health keeps the days each reader matched and the days each activity ran 10+ minutes; a regular reader that goes quiet for 2 active days, or any reader that cannot read its text on 2 days, shows under "Look broken" on the Feature Health page and in the report, with one toast per break.

## Sparklines on every card, V28 (mod 3.107.0, 2026-12-05)
Built on the suggested answers while Tige's answers are pending; compiles, 637 unit tests pass (`CountSeriesTest` new). Not confirmed in game.
- Fishing, Foraging, Slayer and Diana HUD cards draw a per-hour line under their text: sea creatures, logs, bosses, burrows. The Tracker card keeps its coins/hr line.
- Settings > HUD > Look of the HUD > "Card sparklines" (on by default) turns all of them off, the Tracker card's line included.
- Checked in the cloud client with `-Dcoaltracker.preview=HUD` (example Fishing card).

## Check every pull request, idea RT1 (CI only, 2026-12-07)

- Status: built. Version rule self-tested and dry-run against the 8 open PRs (flags #15 and #16 for re-using #8's 3.93.0). Website tests (143 backend + 13 web) and build pass locally; mod build is confirmed by the workflow's first run on its own PR. Decisions RT1-1 to RT1-6.

## Next Minecraft version canary, idea MV1 (CI only, 2026-12-17)

- Status: built. Script self-test passes; the whole flow (pick versions, build on the new version, build main, report, Mixin check) was run in the cloud against Minecraft 26.3 and 26.4.1. Confirmed by the workflow's first run on its own PR. Decisions MV1-1 to MV1-6.
- First results (main at 4.0.0-beta.22): 26.3 has 15 compile errors in 9 files; 26.4.1 has 87 in 30 files, mostly drawing code (screen render methods, `DynamicTexture`, `RenderPipelines`, Fabric's `LevelRenderContext`). On both, the loading screen Mixin's wrapped `blit` call is gone. Both need Loom 1.19.7 (1.19.4 can't set up 26.4.1).

## Safety net for bad releases, RT3 + RT4 (loader 1.2.0, mod 3.117.0, 2026-12-07)
Status: built, compiles, unit tests pass (`CrashGuardTest`, `StepBookTest`, `UpdaterInfoTest`). Not yet checked in game. Decisions RT3-1 to RT3-5, RT4-1 to RT4-4.
- Loader 1.2.0 crash guard: a build that doesn't reach the title screen is replaced by the previous one at once after a crash report, else after 2 failed starts; skipped until a newer build. Needs the new loader jar installed by hand on each PC.
- Mod: every client tick step guarded; a side feature failing 3 times in a minute is paused with one toast and shown on Feature Health (Resume button); tracking itself never paused.

## Hitbox outlines (mod 3.114.0, 2026-12-06)
Status: built, compiles, unit tests pass, checked in the cloud test client (preview HITBOX3D: mobs boxed, armor stand only under All, boxes hidden behind leaves). Not yet checked in game. Special mobs only checked in preview (only the cow under an "Inquisitor" nametag boxed); real Hypixel nametags unconfirmed until Tige tries it. Decisions HB1 to HB5.
- Box around each visible entity of the chosen kind (Mobs / Players / Dropped items / All) within range, anywhere, vanilla gizmos like the waypoints, never through walls. Invisible entities never boxed.
- "Special mobs only" switch: slayer bosses / sea creatures / Diana mobs by nametag, each group switchable.
- Settings > General > Hitboxes (off by default): range up to 128, Accent / Custom / Rainbow colour, fill; toggle key unbound in Controls.

## Beta version numbers (mod 4.0.0-beta.1, 2026-12-07)

Status: built, compiles, unit tests and version-check self-test pass, checked in the cloud test client (dashboard pill "v4.0.0 Beta 1", title screen and footer). Not yet seen on Tige's PCs. Decisions BV1 to BV3.
- Version 4.0.0-beta.1; next mod PRs take beta.2, beta.3, ...
- PR version check understands pre-releases; releases stay marked Latest so loader 1.2.0 picks them up.

## Art pack, smaller updates, PF1 (loader 1.3.0, mod 4.0.0-beta.2, 2026-12-08)

Status: built, compiles, unit tests pass (`ArtTest`, `ArtFilesTest`). Backdrop re-encoded losslessly, every pixel checked identical. Not yet checked on Tige's PCs: needs loader 1.3.0 installed by hand on both PCs. Decisions PF1-1 to PF1-6.
- Mod jar 4.9 MB to 2.2 MB; the menu picture ships once as `skycompanion-art.zip` and is downloaded again only when it changes.
- Without loader 1.3.0 (or with the jar copied into mods by hand) the title and Options screens show the plain background colour.

## Cost per feature, PF2 (mod 4.0.0-beta.3, 2026-12-08)

Status: built, compiles, unit tests pass (`CostBookTest`). Not yet checked in game. Decisions PF2-1 to PF2-6.
- Feature Health > "Cost per feature (last minute)": average, worst and per-second time of every tick step, HUD card and frame drawing; red over 1 ms a run. Also in the report file.

## Odd session flag, DS3 (mod 4.0.0-beta.4, 2026-12-08)

Status: built, compiles, unit tests pass (`OddSessionsTest`, 730 tests in all). Not yet checked in game. Decisions DS3-1 to DS3-6.
- Sessions with impossible numbers, or coins/hr over 5x your usual for that kind of session, are marked "!" on every skill's History and left out of averages, records, goal ETAs, the Coach, What to Mine, Hours to Afford and Compare Skills. Totals still count them; nothing is deleted.
- The session's details say why and have "It's fine, count it" (and "Leave it out again"). Settings > Tracking has the on/off switch.
- Website (app 1.39.0, decisions DS3-7, DS3-8): same rules from the shared golden file; odd sessions marked ! in Sessions, explained on the session page, left out of rates, records, goal ETAs, the Coach and Compare Skills; Overview says how many. Marking fine stays in the mod. Mod 4.0.0-beta.5 only adds the golden test.

## Save doctor, DS1 (mod 4.0.0-beta.6, 2026-12-08)

Status: built, compiles, unit tests pass (`SaveDoctorTest`, 738 tests in all). Not yet checked in game. Decisions DS1-1 to DS1-7.
- At start, before saves load: empty or invalid save files are moved to `coaltracker-backups/broken/`, the newest backup with a good copy is kept from pruning, a toast says so, and the Backups page offers a one-file restore or Dismiss.
- In-game check: put `{"broken` in a copy of a small save (for example `dailies.json`), start the game, and look for the toast and the Backups page entry; restore it and restart.

## Reset clock, G36 (mod 4.0.0-beta.7, 2026-12-09)

Status: built, compiles, unit tests pass (`ResetsTest`). Not yet checked in game. Decisions RC1 to RC4.
- Home card "Resets" (add it from the Home page's card list) and a Resets block on the Calendar page: daily reset (midnight US Eastern), Booster Cookie end (when the tab list gives its time), election over (Late Spring 27), soonest first.
- Not included: free Rift infusion and Experimentation Table charges (per-player timers, need a capture), Bits payouts (dropped).
- In-game check: add the Resets card on Home, compare the daily reset with the Dailies card and the cookie time with the Cookie card.

## Gem value per block, M26 (mod 4.0.0-beta.8, 2026-12-09)

Status: built, compiles, unit tests pass (`GemValueTest`, new `PricingTest` case, 749 tests in all). Checked in the preview client (Break Ticks, What to Mine). Not yet checked in game. Decisions GV1 to GV6.
- Break Ticks page: new "Gem value per block" table, all 12 gems ranked by coins per hour of pure breaking (price per Rough, coins per block, break time). What to Mine: the top 5 under "Gems by breaking speed (estimate, not your sessions)", below the measured ranking.
- Fix: rough gem NPC prices in `materials.json` were from before Hypixel's 2026-10-29 raise; now Ruby 3, Amber/Amethyst/Jade/Opal/Sapphire 4, Topaz 5, Jasper and the Glacite gems 6. NPC prices now follow Hypixel's items list when it is downloaded.
- Reader: the tab list Stats widget's "Gemstone Fortune" line is read (text unconfirmed; same format as Mining Fortune assumed).
- In-game check: add Gemstone Fortune to the tab list Stats widget, hold the drill a few seconds, open Break Ticks and compare the fortune line with your stats; set Ruby to NPC and check the Profit Tracker value of a Rough Topaz is 5.

## Rule guard, RL1 + RL2 (mod 4.0.0-beta.9, 2026-12-09)

Status: built, compiles, unit tests pass (`RuleGuardTest`, checked by adding forbidden code and seeing it fail). Decisions RG1 to RG6.
- Build check: a packet send, a third Mixin, slot clicks, chat/commands sent, simulated input, through-walls drawing, a new network client or a web host not on the list now fails the build and the PR checks. Existing approved exceptions (Server card ping, Storage page click, route waypoints through walls) are named in the test.
- At run time: every web request goes through `Net`, which refuses hosts and Hypixel paths not on the list. Feature Health lists every host contacted this run and how often, and any refused.
- In-game check: open Feature Health after a few minutes on SkyBlock; "Web hosts this run" should show api.hypixel.net (and others you use, such as ninjune.dev, Spotify, Discord) and nothing refused.


## New-data dots, NV3 (mod 4.0.0-beta.10, 2026-12-09)

Status: built, compiles, unit tests pass (`NewDotsTest`, 6 tests). Decisions ND1 to ND5. Not yet seen in game.
- In-game check: get a rare drop, finish a session, collect a forge or catch a trophy fish with the dashboard closed; open the dashboard and the page's sidebar row should have a small accent dot that goes when you open the page. Restart the game in between to check the dot stays.

## Keyboard and Back, NV1 (mod 4.0.0-beta.11, 2026-12-09)

Status: built, compiles, unit tests pass (`NavHistoryTest`, 4 tests). Decisions KB1 to KB5. Not yet seen in game.
- In-game check: open two or three pages, then Alt+Left, Backspace and the mouse back button should step back (with the skill and scroll you had), Alt+Right / mouse forward step forward again, the arrow left of the page title goes back. Arrows, Page Up / Down, Home / End scroll; Ctrl+Up / Down change page; 1 to 6 change Settings tabs. Typing in search must not trigger any of it.

## Where does this number come from, AC2 (mod 4.0.0-beta.12, 2026-12-10)

Status: built, compiles, unit tests pass (`NumberSourceTest`, 8 tests; `PagesTest.coinNumbersExplainWhereTheyComeFrom`). Decisions NS1 to NS6. Built on the recommended scope answers; not yet seen in game.
- In-game check: on the Profit Tracker, hold Shift over "Coins earned", "Coins per hour" and a row of the by-skill or selling-methods table: a tooltip should list what is counted, the price age, items by inventory / sacks / stash and the top 5 items with earned-each and today-each prices. Also try Home "Coins per hour" and "Coins today", Mining Analytics "Average of last N" and a History row, and a What to Mine row. Without Shift nothing new should appear.

## Setting descriptions behind Shift (mod 4.0.0-beta.16, 2026-12-13)

Status: built, compiles, unit tests pass (`SettingHelpTest`, 4 tests). Decisions SH1 to SH4. Built on the recommended scope answers; not yet seen in game.
- In-game check: open Settings > General. "Smooth font", "Animations" and the others should be short cards with only the name and a small arrow after it. Hold Shift over one: a tooltip with the description. Settings > Connections with no Discord webhook: the yellow "No webhook yet" line should still show on the card. The first-run setup (Settings > General > Run the first-run setup again) should still show its descriptions.

## Player model on the Account page (mod 4.0.0-beta.17, 2026-12-13)

Status: built, compiles, checked in a cloud preview (`-Dcoaltracker.preview=W_ACCOUNT`, example diamond armor). Decisions PM1 to PM3. Not yet seen in game.
- In-game check: open the dashboard's Account page while on SkyBlock. Your character should stand in the top-left panel wearing your current armor and holding your held item, turning to follow the mouse; the four account cards sit beside it.
## Dashboard reorganization (mod 4.0.0-beta.18, 2026-12-13)

Status: built, compiles, unit tests pass (`SidebarNavTest`, 10 tests; `PagesTest`, `LookTest`, `FirstRunTest` updated). Decisions DR1 to DR5. Checked in the cloud client (sidebar with Pinned, Recent and Now); not yet seen in game.
- In-game check: open the dashboard. The sidebar should read Now, then Mining / Fishing / Dungeons (or only the picked skill), History, Items & Money, Me & Settings. Right-click a page: it appears under Pinned at the top; right-click again removes it. Open a few pages: they show under Recent. Type "sac" in the search box and press Enter: Sacks opens.

## Rules page for friends (mod 4.0.0-beta.19, 2026-12-14)

Status: built, compiles, unit tests pass (`RulesTextTest`, 4 tests). Decisions RP1 to RP4. Checked in the cloud client preview.
- In-game check: open the dashboard, Me & Settings > What it never does. Run `/skycompanion setup`: the first step has a "What SkyCompanion never does" button.

## Remember scroll and filters per page, NV4 (mod 4.0.0-beta.20, 2026-12-14)

Status: built, compiles, unit tests pass (`PageMemoryTest`, 7 tests). Decisions PG1 to PG6. Not yet seen in game.
- In-game check: scroll down on History, open another page, come back: History is where you left it. Close and reopen the dashboard: same. Switch the sidebar skill on History: each skill keeps its own spot. Each Settings tab keeps its own scroll. Type a search on Storage, leave and come back: the search is still there. Set Feature Health "Show" or the Dungeon Runs range, restart the game: scroll, search and those filters are back.

## Will-o'-wisp range sphere (mod 4.0.0-beta.21, 2026-12-16)

Status: built, compiles, unit tests pass (`WispRulesTest`, 6 tests), seen in the cloud preview (inside and outside colours, hidden behind trees). Decisions WS1 to WS6. Not yet seen in game; which entity is the placed wisp is unconfirmed.
- In-game check: turn on Settings > General > Will-o'-wisp range sphere, place your Will-o'-wisp on a mining island: a cyan sphere appears around it; walk more than 30 blocks away: it turns red and one notice shows. If no sphere follows the wisp (it stays where you clicked), run `/skycompanion debug`, place a wisp, and send the capture so the name match can be fixed.

## Renamed items, minions and recipes after 0.28, U9 (mod 4.0.0-beta.24, 2026-12-17)

Status: built, compiles, unit tests pass (`MinionTest` +3, `MaterialsAndSackParsingTest` +1, `AnyCollectionTest`, `MissingListTest` updated). Decisions RI1 to RI6. Not yet seen in game; the new minion menu titles ("Cod Minion") are unconfirmed until a capture.
- In-game check: open a minion with a Golden or Enchanted Golden Hopper: the Minions page shows the hopper and "Hopper when full" (Enchanted at 70%). Open a Cod, Salmon, Sponge, Squid or Copper Minion: it gets an Est./day. Put Enchanted Sponge or Enchanted Clay into a sack while tracking: 160 and 25,600 per item.

## Low-FPS mode, PF6 (mod 4.0.0-beta.27, 2026-12-17)

Status: built, compiles, unit tests pass (`LowFpsRuleTest`, 8 tests; `SparkKeysTest`, 3 tests; `HitboxRulesTest` +1). Decisions PF6-1 to PF6-7. Not yet seen in game.
- In-game check: play somewhere heavy enough that FPS stays under 30 for 10 s (or set a high render distance). Feature Health > Cost per feature says "Low-FPS mode: on since ...", the log says "Low-FPS mode on". With the Will-o'-wisp sphere on it looks blockier; far mobs lose their outlines; the HUD numbers tick once a second. Once FPS stays at 40+ for 10 s it says "off" again. Minimising the window or going AFK must not switch it on.

## Contrast test for every theme, V33 (mod 4.0.0-beta.29, 2026-12-17)

Status: built, compiles, unit tests pass (`ThemeContrastTest`, 9 tests, fails with a list of every faint pair; `ThemeTest` updated). Decisions CT1 to CT7. Colours changed slightly (DIM, BAD, Midnight hover, Dungeons accent, accent text on tints); not yet seen in game. Scope answered by Tige 2026-12-17.
- In-game check: open the dashboard in Dark, Midnight and OLED: sidebar section labels and search hints are a little lighter, Feature Health's "Feeds" lines are normal grey. Pick Dungeons in the sidebar with Hypixel skill colours on: headings and the selected page are a readable dusty red.

## Client-side breaking check, M30 (mod 4.0.0-beta.31, 2026-12-17)

Status: built, compiles, unit tests pass (`BreakCheckTest`, 9 tests, including predicted break plus server acknowledgement, refused break, bedrock not counted). Decisions CB1 to CB6. Not yet seen in game; Hypixel's client-side breaking is still Alpha only, so the "broken by your game" path can only be confirmed once it is live.
- In-game check: mine coal or Hard Stone in the Crystal Hollows, then open Feature Health: "Broken by the server" grows with the blocks you mine. Mine Mithril in the Dwarven Mines: blocks mined stays the same (not counted, Tige's choice), "Left bedrock" grows, and no notice shows. Hit a block you can't break (too strong for your pickaxe) for a minute: one "No blocks counted" notice. Once Hypixel's client-side breaking is live, "Broken by your game" grows instead and the blocks mined count stays right.

## Check list on Feature Health, QA2 (mod 4.0.0-beta.32, 2026-12-17)

Status: built, compiles, unit tests pass (`CheckListTest`, 10 tests; 851 in all). Decisions CK1 to CK6. Scope: Tige kept the recommended answers (2026-12-17). Not yet seen in game.
- Me & Settings > Check list: 121 features not yet confirmed in game, each with one line on how to check it and whether the text it reads has shown up on this PC ("seen in game"). Works / Broken (with What's wrong) / Skip and Undo. Feature Health has a "Check list: N to check" button.
- Answers are kept in `config/coaltracker/checks.json` and in the Feature Health report file. A thread reads that file to mark features "Verified in game" here.
- In-game check: open the Check list, press Works on one line and Broken on another (pick a reason), restart the game: both answers are still there and in Feature Health > Write report file.

## Reader evidence from play, QA1 (2026-12-20, fixes in mod 4.0.0-beta.34)

Status: sweep done from Tige's real play; reader fixes built, compile, unit tests pass (`DungeonTest` +1, `HealthTest` tightened). Decisions QA1-1 to QA1-5. Scope: Tige's pick on 2026-12-20 (see `TECHNICAL_DECISIONS.md`).

Source: `config/coaltracker/feature-health.json` on LOLZ (Prism instance 26.2), read 2026-12-20 with mod 4.0.0-beta.32 installed. The file was never cleared and starts on Nov 30, so it covers Nov 30 to Dec 20. 74 of the 96 readers in `health/Readers` matched real Hypixel text in that time; none ever threw an error. Active days are kept only since Dec 7 (3.106.0): mining on all 14 days since, Diana on 1, no fishing, foraging, slayer or dungeon day. kolee-laptop's file was not read.

Rule (QA1-2): a feature from `health/Checks` gets **Reader seen in game** when every reader its line lists matched after its `since` version reached `main`. 71 of the 121 check lines name readers; the other 50 (dashboard, look, HUD, saves, settings) read no Hypixel text, so play alone can never show them and they need the Check list. Nothing here is "Verified in game": that is Tige's answer only.

How to refresh it (QA1-4): read `feature-health.json` from Tige's approved `config\coaltracker` folder (only `count`, `first`, `last` and `days` per reader; never copy its `lastErrorLine` / `lastOddLine` samples anywhere, they are raw chat and menu text), compare each reader's `last` with the date its line's `since` version reached `main` (`git log --first-parent main -- gradle.properties`), and replace the two tables below. Never commit the file itself: the repo is public.

### Reader seen in game (52 features)

| Skill | Feature (check id) | Since | Readers |
| --- | --- | --- | --- |
| General | New-data dots (`dash.dots`) | 4.0.0-beta.10 | `chat.drop` 2,165x, last Dec 12 |
| General | Account page (`account.page`) | 4.0.0-beta.17 | `tab.sblevel` 10,150x, last Dec 20; `menu.sbmenu` 1,633x, last Dec 20 |
| General | Web hosts on Feature Health (`health.hosts`) | 4.0.0-beta.9 | `web.bazaar` 15,311x, last Dec 20 |
| General | Per-profile totals (`profile.switch`) | 2.21.0 | `chat.profile` 651x, last Dec 20 |
| General | Collection goals (`goals.collection`) | 3.16.0 | `menu.collection` 138x, last Dec 20 |
| General | Every collection at once (`goals.overview`) | 3.16.0 | `menu.collection.overview` 451x, last Dec 20 |
| General | Skill goals (`goals.skills`) | 3.29.0 | `menu.skills` 365x, last Dec 18 |
| General | Item list and recipes (`items.list`) | 3.21.0 | `web.itemrepo` 11x, last Dec 20 |
| General | Hours to Afford (`items.afford`) | 3.41.0 | `sidebar.purse` 126,728x, last Dec 20 |
| General | Price alerts for any item (`items.alerts`) | 3.52.0 | `web.bazaar` 15,311x, last Dec 20 |
| General | Craft Profit (`items.craft`) | 3.31.0 | `web.bazaar` 15,311x, last Dec 20 |
| General | Storage memory (`items.storage`) | 3.20.0 | `menu.storage` 3,693x, last Dec 20 |
| General | Storage preview in /storage (`items.storagegrid`) | 3.113.0 | `menu.storage` 3,693x, last Dec 20 |
| General | Sack value (`items.sacks`) | 3.3.0 | `menu.sacks` 261x, last Dec 19 |
| General | Minions (`items.minions`) | 3.28.1 | `menu.minions` 97x, last Dec 7 |
| General | Accessory Power plan (`items.accessories`) | 4.0.0-beta.14 | `menu.accessories` 510x, last Dec 18; `web.auctions` 42x, last Dec 20 |
| General | Dailies (`now.dailies`) | 3.39.0 | `menu.commissions` 47x, last Dec 12; `tab.forge` 148,019x, last Dec 20 |
| General | Event calendar and reminders (`now.calendar`) | 3.10.0 | `tab.mayor` 14,910x, last Dec 17 |
| General | Jacob's contest crops (`now.jacob`) | 3.10.0 | `menu.calendar` 120x, last Dec 19 |
| General | Mayor perks card (`now.mayor`) | 3.42.0 | `web.election` 146x, last Dec 20 |
| General | Booster Cookie warning (`buffs.cookie`) | 3.11.0 | `footer.cookie` 62,291x, last Dec 20 |
| General | God Potion notice (`buffs.god`) | 3.11.0 | `footer.god` 62,861x, last Dec 20 |
| General | Pet XP tracker (`pets.tracker`) | 3.38.0 | `tab.petxp` 1,623x, last Dec 11 |
| General | Pet level-up log (`pets.levelup`) | 3.38.0 | `chat.petlevel` 139x, last Dec 19 |
| General | Wrong gear warning (`gear.wrong`) | 3.17.0 | `tab.pet` 167,411x, last Dec 20; `menu.equipment` 60x, last Dec 11 |
| General | Loadout awareness (`gear.loadout`) | 3.84.0 | `chat.loadout` 25x, last Dec 12 |
| Mining | Tracking on every mining island (`mining.islands`) | 3.48.0 | `sidebar.area` 344,696x, last Dec 20; `chat.sacks` 11,677x, last Dec 20 |
| Mining | Gemstones from sacks (`mining.gems`) | 3.48.0 | `chat.sacks` 11,677x, last Dec 20 |
| Mining | Other drops valued (`mining.other`) | 3.48.0 | `chat.sacks` 11,677x, last Dec 20 |
| Mining | Compactor in sacks (`mining.compact`) | 2.14.0 | `chat.sacks` 11,677x, last Dec 20 |
| Mining | Efficiency and blocks mined (`mining.efficiency`) | 2.16.0 | `world.blocks` 9,091,494x, last Dec 20 |
| Mining | Client-side breaking check (`mining.breakcheck`) | 4.0.0-beta.31 | `world.blocks` 9,091,494x, last Dec 20 |
| Mining | Ability cooldown (`mining.cooldown`) | 2.22.0 | `chat.ability.used` 2,111x, last Dec 20; `chat.ability.ready` 2,047x, last Dec 20 |
| Mining | Ability usage (`mining.ability`) | 2.18.0 | `chat.ability.used` 2,111x, last Dec 20 |
| Mining | HotM perks in Break Ticks (`mining.hotm`) | 3.2.0 | `menu.hotm` 812x, last Dec 12 |
| Mining | Coleweight (`mining.coleweight`) | 2.15.0 | `web.coleweight` 12x, last Dec 12; `tab.powder` 109,224x, last Dec 20 |
| Mining | Mining Fiesta analyzer (`mining.fiesta`) | 2.10.0 | `tab.mayor` 14,910x, last Dec 17 |
| Mining | Sky Mall log (`mining.skymall`) | 3.6.0 | `menu.skymall` 225x, last Dec 12; `chat.skymall.day` 726x, last Dec 20 |
| Mining | Mining event log (`mining.events`) | 3.6.0 | `chat.events` 783x, last Dec 20; `sidebar.nearby` 9,984x, last Dec 20 |
| Mining | Treasure chest loot (`mining.chests`) | 3.5.0 | `chat.chest` 42,208x, last Dec 20 |
| Mining | Compact procs (`mining.compactprocs`) | 3.0.0 | `chat.compact` 49,733x, last Dec 20 |
| Mining | Forge Ledger (`mining.forge`) | 3.25.0 | `tab.forge` 148,019x, last Dec 20; `menu.quickforge` 57x, last Dec 12 |
| Mining | Upgrade calculator (`mining.upgrades`) | 2.19.0 | `web.auctions` 42x, last Dec 20 |
| Mining | Will-o'-wisp range sphere (`mining.wisp`) | 4.0.0-beta.22 | `world.wisp` 1,698x, last Dec 20 |
| Foraging | Foraging tracker (`foraging.tracker`) | 3.14.0 | `chat.forage.gift` 18x, last Dec 8; `world.blocks` 9,091,494x, last Dec 20 |
| Foraging | Tree bonus drops (`foraging.bonus`) | 3.14.0 | `chat.forage.extra` 11x, last Dec 8 |
| Slayer | Slayer tracker (`slayer.tracker`) | 3.36.0 | `chat.slayer.start` 3x, last Dec 6; `chat.slayer.slain` 2x, last Dec 6; `sidebar.slayer` 38,978x, last Dec 6 |
| Slayer | Slayer XP to next level (`slayer.level`) | 3.36.0 | `chat.slayer.level` 2x, last Dec 6 |
| Diana | Diana tracker (`diana.tracker`) | 3.66.0 | `chat.diana.burrow` 9,905x, last Dec 12 |
| Diana | Burrow coins and treasure (`diana.treasure`) | 3.50.0 | `chat.diana.treasure` 2,354x, last Dec 12 |
| Diana | Mobs since Inquisitor (`diana.mobs`) | 3.50.0 | `chat.diana.mob` 6,744x, last Dec 12 |
| Diana | Diana shards (`diana.shards`) | 3.70.0 | `chat.diana.shard` 108x, last Dec 12 |

### Not yet (19 features)

| Skill | Feature (check id) | Since | Where it stands | Readers |
| --- | --- | --- | --- | --- |
| General | Minions renamed in 0.28 (`items.newminions`) | 4.0.0-beta.24 | Matched, but only before the feature last changed | `menu.minions` 97x, last Dec 7 |
| General | Golden hoppers (`items.hoppers`) | 4.0.0-beta.24 | Matched, but only before the feature last changed | `menu.minions` 97x, last Dec 7 |
| General | Rare drop log (`drops.log`) | 4.0.0-beta.15 | Matched, but only before the feature last changed | `chat.drop` 2,165x, last Dec 12 |
| Slayer | Slayer drops in profit (`slayer.drops`) | 4.0.0-beta.15 | Matched, but only before the feature last changed | `chat.slayer.drop` 6x, last Dec 6 |
| Diana | Diana drops in profit (`diana.drops`) | 4.0.0-beta.15 | Matched, but only before the feature last changed | `chat.diana.drop` 482x, last Dec 12 |
| Mining | Break Ticks from your stats (`mining.breakticks`) | 3.2.0 | Some readers never matched | `tab.stats` never; `item.flowstate` 205,071x, last Dec 20 |
| Mining | Progression guide (`mining.progression`) | 3.58.0 | Some readers never matched | `menu.progression` 188x, last Dec 12; `tab.progression` never |
| Mining | Filet O' Fortune warning (`mining.filet`) | 3.11.0 | Some readers never matched | `footer.filet` 98,239x, last Dec 20; `menu.effects` never |
| Fishing | Trophy Fish page (`fishing.trophy`) | 3.8.0 | Some readers never matched | `menu.trophy` 11x, last Dec 2; `chat.fish.trophy` never |
| Slayer | RNG meter (`slayer.rng`) | 3.36.0 | Some readers never matched | `menu.slayer.rng` never; `chat.slayer.rng` 1x, last Dec 2 |
| Dungeons | Dungeon chests (`dungeons.chests`) | 3.37.0 | Some readers never matched | `menu.dungeon.chest` never; `menu.dungeon.buy` 3x, last Dec 5 |
| General | Hitboxes on special mobs only (`world.special`) | 3.114.0 | No reader matched | `world.nametag` never |
| Mining | Low drill fuel notice (`mining.fuel`) | 2.22.0 | No reader matched | `bar.fuel` never |
| Mining | Gem value per block (`mining.gemvalue`) | 4.0.0-beta.8 | No reader matched | `tab.stats` never |
| Fishing | Fishing tracker (`fishing.tracker`) | 2.23.0 | No reader matched | `chat.fish.creature` never |
| Fishing | Fishing treasure (`fishing.treasure`) | 2.23.0 | No reader matched | `chat.fish.treasure` never |
| Fishing | Fishing luck (`fishing.luck`) | 3.8.0 | No reader matched | `chat.fish.creature` never |
| Dungeons | Dungeon run log (`dungeons.runs`) | 3.37.0 | No reader matched | `chat.dungeon.start` never; `chat.dungeon.score` never; `sidebar.dungeon.floor` never |
| Dungeons | Croesus claims (`dungeons.croesus`) | 3.37.0 | No reader matched | `menu.dungeon.croesus` never |

### Readers that never matched (22)

- **Nothing in the file shows this played since Nov 30**: fishing (`chat.fish.creature`, `chat.fish.treasure`, `chat.fish.trophy`) and dungeons (`chat.dungeon.start`, `chat.dungeon.score`, `chat.dungeon.xp`, `chat.dungeon.defeated`, `sidebar.dungeon.floor`, `sidebar.dungeon.time`, `tab.dungeon.secrets`, `menu.dungeon.chest`, `menu.dungeon.croesus`).
- **Need a step that may not have happened**: `menu.effects` (open /effects), `menu.loadout` (open /loadout; its wording is still unconfirmed), `menu.slayer.rng` (open a slayer's RNG Meter), `tab.slayer` (Slayer tab widget on), `chat.filet.end` (let Filet O' Fortune run out), `chat.stash` (pick up from the stash), `world.nametag` (only runs with hitbox outlines set to special mobs).
- **Worth a look, because Tige mined on all 14 days**: `bar.fuel` (drill fuel on the action bar: never matched and never saw a fuel line it could not read, so either no drill was held or Hypixel changed the text), `tab.stats` (needs the Stats tab widget; Break Ticks and Gem value per block use it). The "a reader broke" alert cannot catch these, because it only watches readers that matched at least once.
- **Fixed in 4.0.0-beta.34**: `tab.progression` read the Pet and Powders tab lines fine (`tab.pet` and `tab.powder`, which read the same lines, matched over 100,000 times) but never called `Health.hit`, so the Progression guide could never show as seen. `HealthTest` now fails on any catalog reader that never reports a match.

### Evidence that was wrong (fixed in 4.0.0-beta.34)

`chat.dungeon.death` (1,011 matches) and `menu.dungeon.buy` (3 matches) matched with no dungeon run in the file: any "☠ You were killed by ..." line and any "You don't have enough coins" line counted, wherever it showed up. The dungeon log itself was not affected (deaths only count during a run, and the coins line only cancels a pending chest buy). From 4.0.0-beta.34 they count for Feature Health only during a run or while a chest buy is waiting (`DungeonText.readerId`). The old matches stay in Tige's file until Feature Health's Clear button is used, so `dungeons.chests` above is not real evidence yet.

## Bazaar-to-sack guard, AC5 (mod 4.0.0-beta.35, 2026-12-20)

Status: built, compiles, unit tests pass (`BazaarClaimsTest`, 10 tests, built from Tige's capture of 2026-12-17). Decisions BZ1 to BZ6. Not yet seen in game.
- Items from a Bazaar buy order Shift-clicked into sacks are not counted as collected: not on the tracker card, coins/hr, collection goals, fishing detection or other drops. A notice says what was left out, and the Profit Tracker lists it for the running session.
- In-game check: mine with sacks on, then Shift-click a filled Coal buy order in Manage Orders: a "Not counted" notice shows, and the Coal on the tracker card and coins/hr do not jump.

## Pet upgrade timer, G40 (mod 4.0.0-beta.36, 2026-12-20)

Status: built, compiles, unit tests pass (`KatTest`, 10 tests). Decisions PU1 to PU7. Scope answered by Tige 2026-12-20 (Pets page only, notice as proposed, no cost part). Kat's chat lines and menu are from the wiki and unconfirmed; no capture has Kat in it yet. Not yet seen in game.
- Pets page: "Pet upgrade at Kat" block (pet and target rarity, ready in, ready at, where the time came from).
- Notice: "Pet upgrade ready" toast once when the time comes (Settings > Notices).
- In-game check: with `/skycompanion debug` running, give Kat a pet (or talk to her while she has one), then open her menu once. The Pets page shows the pet and its ready time; send the capture so the wording can be confirmed.

## Hub Fishing Challenge progress, S25 (mod 4.0.0-beta.37, 2026-12-22)

Status: built, compiles, unit tests pass (`HubChallengeTest`, 7 tests), page checked in a preview screenshot. Decisions HF1 to HF6. The menu and chat wording are from the wiki and unconfirmed; the wiki does not show what a caught or claimed creature says. Not yet seen in game.
- Fishing Luck page: "Hub Fishing Challenge" block (caught of 6, rewards to claim, next reward, each creature with its reward and status), one line once complete.
- In-game check: with `/skycompanion debug` running, talk to Angler Marvin at the Hub's Fishing Outpost, then open Fishing Luck: it shows the same creatures as his menu. Send the capture, best with at least one creature caught, so the wording can be confirmed.

## Bait Box value, S27 (mod 4.0.0-beta.38, 2026-12-22)

Status: built, compiles, unit tests pass (`BaitBoxesTest`), checked against the live Bazaar and the real item list in the cloud preview. Decisions BX1 to BX6. Not yet seen in game.
- Craft Profit page: a Bait Boxes line says for how many boxes crafting beats buying the 160 bait, with buy orders and with instabuy. A click lists every box: craft cost, cost of the bait, what crafting saves, and the ready-made box; a click on a box lists its ingredients.
- In-game check: open Craft Profit, click the Bait Boxes line, and compare one bait's price with the Bazaar (times 160).

## Scatha pet luck, G41 (mod 4.0.0-beta.39, 2026-12-22)

Status: built, compiles, unit tests pass (`ScathaLuckTest`, 7 tests), page checked in the cloud client with example data. Decisions SO1 to SO6. The worm spawn line is from the wiki and unconfirmed. Not yet seen in game.
- Rare Drops (All or Mining): "Scatha pet luck" block with worm spawns since your last pet, your own average and your pets. Hidden until the first worm.
- Rare Drops tables: the drop's name no longer covers the date.
- In-game check: mine Hard Stone in a Crystal Hollows tunnel until a worm spawns, then open Rare Drops: the block shows 1 spawn.

## Fishing, slayer and pets after 0.28, U7 (mod 4.0.0-beta.40, 2026-12-22)

Status: built, compiles, unit tests pass (`PetDropsTest` new; `FishingTest`, `SlayerTest`, `SpecialMobsTest`, `PetsTest` extended). Decisions FX1 to FX8. The new texts are from the wiki and unconfirmed: no capture has a Hub, Bayou, Galatea or festival catch, a Sven tier V quest or a pet drop from after 0.28. Not yet seen in game.
- Fishing: 62 more sea creatures count, among them the Hub's Outpost Protector and Hub Guardian. The special-mob hitboxes know them too; pets with a sea creature's name are no longer mixed up with one.
- Slayer: Sven Packmaster V is read under either of its names, Packmaster and Paragon Shard have a value, and pet drops count in slayer profit.
- Pets: pet drops have a value by rarity on Rare Drops; swapping between two pets of one name no longer logs XP or a level-up.
- In-game check: with `/skycompanion debug` running, fish in the Hub pool, do one Sven tier V quest, and send the capture. The Fishing card adds one per catch, the Slayer card says Sven Packmaster V, and a pet drop shows a value on Rare Drops.

## Slayer Fragments log, S26 (mod 4.0.0-beta.41, 2026-12-22)

Status: built, compiles, unit tests pass (`FragmentsTest`, 7 tests), page checked in the preview client with made-up data. Decisions SF1 to SF9. **The drop line's wording is unconfirmed**: no capture has a fragment in it. Not yet seen in game.
- Slayer Analytics: "Slayer Fragments" block with dropped, per hour, how many you have and how many more upgrade everything, per boss. Clicking a boss lists its upgrades with cost, what is upgraded, what is still needed and the time at your own rate.
- A fragment is also a slayer drop (session drops and profit) and on Rare Drops.
- In-game check: with the Packmaster Shard's Fragment Extract active and `/skycompanion debug` running, get a fragment from a tier IV or V miniboss. It is counted on Slayer Analytics; send the capture so the wording can be confirmed. If it is not counted, Feature Health shows the line it could not read.

## Golemforge and Deep Caverns, U1 and U2 (mod 4.0.0-beta.42, app 1.42.0, 2026-12-23)

Status: built, compiles, unit tests pass (`IslandsTest`, `GolemforgeTest`, 3 new cases in `BreakCheckTest`; website tests). Decisions GF1 to GF9. **Nothing from these islands has been captured yet**: the tab list name "Golemforge", what a mined ore turns into, and the sack and pickup lines for Copper and Raw Iron / Gold come from the wiki and Hypixel's item list. Not yet seen in game.
- Tracker, HUD, efficiency and blocks mined work on the Golemforge; ores that turn into stone count there and in the Deep Caverns.
- Copper, Golemheart Chambers, Raw Iron and Raw Gold are counted and valued; Copper Ingot is a collection goal with its 9 tiers; bundled NPC prices and collection tiers follow 0.28.
- Copper Ore and Pure Copper on Break Ticks (43 blocks now). Website: Copper on the heatmap, Collections, Break Ticks and labels; the nine mining drops added in 3.48.0 (Glowstone Dust, End Stone and so on) also get their labels and collection totals there, which were missing.
- In-game check: with `/skycompanion debug` running, mine Copper, Iron and Gold on the Golemforge for ten minutes. The tracker card shows with Copper on it, and Feature Health > Block counting grows and says how many ores turned into stone. Open the Copper Ingot collection once. If the card stays hidden or blocks stay 0, send the capture.

## Fullbright (mod 4.0.0-beta.43, 2026-12-24)

Status: built, compiles, unit tests pass (`FullbrightTest`), checked in the cloud test client (preview FULLBRIGHT3D: a sealed, unlit room is bright with it on and near black with it off, the key flips it, the Brightness option stays as it was, and the Darkness effect still pulses). Decisions FB1 to FB4. Not yet seen in game.
- Settings > General > Fullbright (off by default), and a key in Controls (not set by default). Works everywhere.
- In-game check: turn it on in a dark tunnel in the Crystal Hollows: the tunnel is bright. Turn it off: dark again. With a shader pack on, say whether it still works.

## Menu cursor (mod 4.0.0-beta.44, 2026-12-24)

Status: built, compiles, unit tests pass (`CursorKeeperTest`), checked in the cloud test client with a real pointer (preview CURSOR3D: the server closes a chest and opens the next; with it on the cursor stays, with it off it jumps to the middle; closing with Esc and opening the inventory 0.7 s later keeps it, 3 s later does not). Decisions CU1 to CU5. Not yet seen in game.
- Settings > General > Keep the cursor between menus (off by default). Off in dungeon runs.
- In-game check: turn it on and click through SkyBlock Menu pages, then open a storage page from the Storage menu: the cursor stays where you clicked. If it still jumps on a slow menu, say which one: the limit is 2 seconds.

## Rates by mayor (A19, mod 4.0.0-beta.45, 2026-12-27)

Status: built, compiles, unit tests pass (`TermsTest`, `MayorRatesTest`, new cases in `GoalEtaTest` and `MineNowTest`), checked in the cloud test client with made-up sessions. Decisions MR1 to MR8. Not yet seen in game.
- History of every skill: "By mayor", one row per term with the mayor, the minister, the perks that help that skill, time, coins/hr and the skill's own rate. Mining also compares Mining Fiesta on and off, with items per ore block.
- Goals: "Without Mining Fiesta" time under a mining goal when some of its last 10 sessions had it on. The main time and the HUD are unchanged.
- What to Mine: F marks a row with Fiesta sessions; click it for how many.
- In-game check: Mining > History: do the mayors and dates match what you remember? Goals: the 1B coal goal shows two times.

## Why did my rate change? (A20, mod 4.0.0-beta.46, 2026-12-27)

Status: built, compiles, unit tests pass (`RateChangeTest`), checked in the cloud test client with made-up sessions. Decisions WR1 to WR7. Not yet seen in game.
- Mining History, under the Coach: "Why 22% below the 10 sessions before it?" with blocks per hour, share that was ore, items per ore block, price per item and other drops, each with what it changed coins/hr by. Below it what else was different (Fiesta, pet, loadout...).
- In-game check: click a clearly good or bad session in Mining > History and see whether the reason fits what you remember.

## What should I do now? (G37, mod 4.0.0-beta.47, 2026-12-27)

Status: built, compiles, unit tests pass (`WhatNowTest`, new case in `DailiesTest`), page and Home card checked in the cloud test client with made-up sessions, forges, dailies, minions and Kat pet. Decisions WN1 to WN8. Not yet seen in game; `/skycompanion now` was not run in the cloud (its chat lines come from the same plan). Kat's text is still unconfirmed (G40), so the pet job is too.
- Now > What Now: "I have" (15 minutes to 4 hours), then what is waiting for you, your best skill right now, and what happens in that time. Home > Add a card has "What should I do now?".
- In-game check: leave a finished forge, open What Now: is it first, with a worth that fits, and is the best skill the one you would pick?

## Kit viewer (mod 4.0.0-beta.48, 2026-12-28)

Status: built, compiles, unit tests pass (`KitTextTest`, `KitStoreTest`, `KitLayoutTest`, `ThemeContrastTest`), checked in the cloud test client with a made-up kit at four window sizes: cards, an opened tooltip with scrolling, a full hotbar, empty slots, the Account page button, the command, and made-up equipment and pets menus read, saved and loaded again after a restart. Decisions KV1 to KV9. Not yet seen in game: the equipment and pets menus were not opened for real, so reader `menu.kit` is unconfirmed.
- Account page: "Open your kit" beside your character. Also `/skycompanion kit` and a key you can set in Controls ("Kit viewer").
- In-game check: open /equipment and your pets menu once each, then the kit viewer: are the four equipment pieces and the pet right, and does a click on a card show the same tooltip as the game?
