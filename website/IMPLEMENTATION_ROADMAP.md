# Implementation Roadmap

Prioritised plan for growing Coal Tracker 1.3.0 into the Mining Suite. Status: approved by Tige on 2026-11-14. Every phase has a build; the latest is 2.4.0 (blocks mined and fortune estimates through a read-only hook Tige approved). Tige said 1.8.0, 2.0.0 and 2.1.0 look good in game; 2.2.0 to 2.4.0 are not confirmed in a game. What is left is listed as Blocked or Planned in FEATURE_STATUS.md.

Each phase ends with a jar delivered to Tige's Downloads folder and a short in-game checklist. A phase is closed only when Tige confirms the checklist. The existing HUD keeps working at the end of every phase.

## Phase 0: Safety net (no behaviour change)

Why first: everything later depends on real Hypixel text formats that cannot be seen from the cloud, and on being able to prove nothing regressed.

1. Add JUnit and unit tests around the logic that already exists (sack hover parsing, base-unit conversion, outflow offset, stash credit, lifetime file load and save, formatting).
2. Add a diagnostic capture command (`/coaltracker debug`), off by default. When on, it writes relevant chat lines with hover text, action bar text, tab list lines, sidebar lines, and the title and item lore of opened containers to a local log file. Nothing is sent anywhere. Tige sends back the file so parsers are built against real data.
3. Fix the two small defects found in the audit that do not change design: the Enchanted Coal Block sack name, and the missing "prices are stale or unavailable" indication.
4. Pin the Loom plugin to a release version if one exists for 26.2.

Built 2026-11-14: 30 unit tests, `/coaltracker debug` and `/coaltracker debug snapshot`, both fixes, Loom pinned to 1.19.4.

Follow-up 1.3.2 (2026-11-14): Tige's first capture showed sack gains were counted twice; fixed with a test built from the real message.

Deliverable: 1.3.1. Tige's check: HUD behaves exactly as 1.3.0; run a capture session while mining and send the file.

## Phase 1: Restructure in place

Split the current seven classes into the target packages without changing what the player sees.

1. Material registry driven by data instead of the hard-coded enum with parallel arrays.
2. `LocationService` (SkyBlock, island, zone) with change events, replacing the two static flags.
3. A small internal event bus: chat line, sack message, stash message, inventory delta, location change, session state change.
4. Move all file writes to a background writer thread. Keep the atomic temp-file-and-move approach.
5. HUD renders from a snapshot model that is rebuilt only when data changes or once per second, not per frame.
6. Split commands, formatting and detection out of `CoalTrackerClient`.

Built 2026-11-14 as 1.4.0 with 41 unit tests, including one that pins the HUD text to the 1.3 layout. Not yet run in a game.

Deliverable: 1.4.0. Tige's check: same numbers and same HUD as before, lifetime totals intact.

## Phase 2: Collection ledger (the core of the project)

1. Ledger of collection events. Each entry has a material, base units, a source (inventory, sacks, material stash, unresolved), a confidence (confirmed or estimated) and a time.
2. Inventory source: keep the existing delta approach, and stop counting known non-mining inflows (`/gfs` and sack withdrawals, stash pickup, trades, chests, Bazaar).
3. Sack source: chat hover parser, extended to negative lines and all registered materials. Optional sack GUI snapshot when the player opens a sack.
4. Material Stash source: stop crediting stash growth to the last material. Stash growth goes to unresolved until it is resolved by a snapshot of the stash contents (GUI or chat listing, whichever the capture shows is available) taken before and after.
5. Cross-source de-duplication with explicit transfer records (inventory to sack, stash to inventory) instead of the current 45 second credit window.
6. Base-item-equivalent conversion for every registered form, with ratios checked against the Hypixel items data.
7. Add materials: Mithril, Titanium, gemstones (all types and tiers), Glacite, Tungsten, Umber, plus anything the registry file lists.
8. Extend the lifetime file by adding fields only.

Built 2026-11-14 as 1.5.0 with 56 unit tests. Decisions and known gaps are in TECHNICAL_DECISIONS.md. Item 3's optional sack menu snapshot was not built.

Deliverable: 1.5.0. Tige's check: mine a counted amount with sacks on, sacks full, and inventory full; compare the mod's totals with the in-game collection menu.

## Phase 3: Sessions and storage

1. `SessionManager`: start, pause, resume, stop, reset; automatic start on first mining gain and automatic pause on idle (existing 30 s rule).
2. Sessions survive server swaps inside SkyBlock instead of resetting on every join.
3. Session history stored one file per session, plus a time series sampled at a fixed interval for graphs.
4. Location-aware tracking: a list of enabled mining areas replaces the single Crystal Hollows switch. Default stays Crystal Hollows only.

Built 2026-11-14 as 1.6.0 with 70 unit tests. The tracked-area rule keeps the Crystal Hollows switch and adds a list of extra areas.

Deliverable: 1.6.0.

## Phase 4: Economy

1. `PriceManager` with Bazaar and NPC providers. NPC prices come from the Hypixel items resource, cached on disk.
2. Selling-method choice per material or "best available", with Bazaar tax as a setting.
3. Cache with age, configurable refresh interval, stale and missing states shown to the player.
4. Profit per material, session profit, profit per hour, expenses entered by the player.
5. Price history sampled locally (there is no official history endpoint).

Built 2026-11-14 as 1.7.0 with 80 unit tests. NPC prices stay bundled in materials.json instead of being fetched. "Best available" is shown by `/coaltracker prices` as advice; the mod never switches method by itself.

Deliverable: 1.7.0.

## Phase 5: HUD system

1. `HudElement` interface, `HudManager`, per-element position, scale, visibility and options saved to config.
2. HUD editor with drag, resize, snapping and reset. The current HUD becomes the first element, at its saved position.
3. Elements: profit, collection, mining statistics, session timer. XP and buffs arrive with phases 7 and 9.

Built 2026-11-14 as 1.8.0 with 84 unit tests. Only the original tracker element is shown by default, at its saved position, so nothing changes until Tige turns other elements on.

Deliverable: 1.8.0.

## Phase 6: GUI framework and first screens

1. Component kit: panels, text styles, buttons, toggles, sliders, lists, scroll areas, tabs, tooltips, a theme object, layout that adapts to GUI scale.
2. Main screen with navigation, opened by a key bind and by command.
3. Overview, Profit Tracker, Collection and Settings screens. Settings covers everything that is a command today.

Built 2026-11-14 as 2.0.0 with 90 unit tests. The mod list name is now "SkyBlock Mining Suite"; the mod id, files and the HUD title are unchanged.

Deliverable: 2.0.0 (renamed display name "SkyBlock Mining Suite").

## Phase 7: Analytics and history

1. Mining XP tracking and blocks mined (both depend on the investigations listed in TECHNICAL_DECISIONS.md).
2. Graph component and the Analytics screen.
3. Session History screen, session comparison, personal bests, export to CSV and JSON.
4. Efficiency and fortune estimates, always labelled as estimates.

Built 2026-11-14 as 2.1.0 with 95 unit tests: items 2 and 3, and uptime from item 4. Item 1 (XP, blocks mined) and fortune estimates are not built; they need a read-only Mixin and data Tige's game does not show (Mining 60, no XP). They move to Phase 9 unless Tige wants them sooner.

## Phase 8: Routes and goals

1. Waypoints and coordinate bookmarks, rendered in world.
2. Route recording, saved routes, route statistics and comparisons.
3. Goals screen (collection and coin targets with time-to-goal).

Built 2026-11-14 as 2.2.0 with 100 unit tests. Markers are drawn on the HUD at the projected screen position rather than as 3D shapes.

## Phase 9: Advanced utilities

Commissions, powder, ability cooldowns, consumable timers, custom notifications, benchmarks, gear comparison, data import and export. Only after phases 2 to 4 are confirmed reliable.

Built 2026-11-14 as 2.3.0 with 103 unit tests: ability cooldown, drill fuel, forge and tab timers, counters, notifications. Not built: commissions and powder (not on Tige's tab list), blocks mined and fortune estimates (need a Mixin), Mining XP (none shown), benchmarks, gear comparison, data import.

## Dependencies between features

| Feature | Needs first |
| --- | --- |
| Any new parser | Diagnostic capture from Tige's game (Phase 0) |
| New materials | Data-driven material registry (Phase 1) |
| Sack, stash and unresolved accounting | Ledger with sources and confidence (Phase 2) |
| Material Stash reconciliation | Capture showing what the stash exposes |
| Profit per material | Ledger, material registry, PriceManager |
| Best selling method | NPC price data and Bazaar cache |
| Session history, comparisons, personal bests | SessionManager and session storage |
| Graphs | Time series storage and the graph component |
| Every GUI screen | Component kit, plus the data model it displays |
| Collection screen | Ledger source split |
| HUD elements | Snapshot data models (Phase 1), HUD system |
| Settings screen | Config split into tracking, HUD, GUI and pricing sections |
| Blocks per hour, fortune estimates | Block-break detection investigation |
| XP per hour | XP source investigation |
| Route statistics | Sessions, location service, waypoints |
| Commissions, powder | Tab list widget parsing in the location service |
| Lifetime file changes | Compatibility tests from Phase 0 |

## Order of priority if time is short

Phases 0 to 2 matter most. Accurate accounting is the foundation, and a polished GUI over wrong numbers is worth less than the current plain HUD over right ones.

# Local analytics system roadmap (Tige chose Option 3 on 2026-11-15; A2 to A6 built the same day)

State: A2 (mod 2.6.0), A3 (backend), A4 and A5 (website), A6 (launcher) and A7 (backup, restore, rebuild, export, format 1 import) are built. Left: Tige runs it on Windows (A8), answers D-A2/D-A4/D-A5, and confirms 2.6.0 in game.

Tige's brief of 2026-11-15. Phase A1 (audit, this document set) is done. Nothing below starts until Tige picks an option (TECHNICAL_DECISIONS D-A1). Version numbers continue the mod's numbering.

| Phase | Option 1 (offline page) | Option 2 (local server) | Option 3 (brief as written) |
| --- | --- | --- | --- |
| A1 Audit and plan | Done | Done | Done |
| A2 Session format v2 in the mod (2.6.0) | uuid, status, interrupted recovery, overwrite guard, price snapshot, confidence fields; unit tests that v1 and v2 files load both ways | Same | Same |
| A3 Data layer | Mod writes `sessions-index.js` on the IO thread at session end and on start if missing; `SessionSource` reader in the page | Node script: folder scan, watch, validation, in-memory store, API | Fastify backend, SQLite, migrations, import service, UUID de-duplication, import log, API, tests |
| A4 Website foundation | React + Vite + Tailwind + Recharts, dark layout, navigation, loading and error states, built into one HTML file | Same, served by the script | Same, served by the backend |
| A5 Pages | Overview, Profit, Collection, Session History with detail, Performance, Comparisons, Records and Goals (goals read-only), Settings | Same, goals editable | Same, goals editable |
| A6 Launch | Mod copies `dashboard.html` next to the index; desktop shortcut | .bat launcher and stop | .bat launcher and stop |
| A7 History and backup | v1 files imported as they are; lifetime file shown separately | Plus zip backup of the session folder | Plus SQLite backup, restore, rebuild from JSON, validation report |
| A8 Testing and docs | Calculation tests against fixed session files; offline check | Plus import tests | Plus import, restart, rebuild and recovery tests |

Rough size: Option 1 is about half the work of Option 3; most of the effort in every option is the pages (A4, A5), which are the same code in all three.

Order rules: A2 first, because every option reads its fields. Each phase ends with a build in Tige's Downloads folder. Statistics on every page come from real session files; any sample data used during development is kept in a separate test folder and never mixed with Tige's.

# Mining Efficiency Analyzer roadmap (approved by Tige 2026-11-16)

1. Stage 0 (done 2026-11-15, block hook works): confirm the block hook ("Blocks mined" on the Analytics page, or the last line of `/coaltracker efficiency`) and run a capture while opening inventory, a sack, storage, ender chest and the SkyBlock Menu.
2. Stage 1, mod 2.8.0 (built): activity tracker, classifier, bursts, calculator, `/coaltracker efficiency`, capture logging.
3. Stage 2, mod 2.9.0 (built 2026-11-16, stage 1 confirmed by Tige and the block hook verified in a capture): `efficiency` object in session files (compact timeline), Efficiency HUD element, settings explained on the Settings page, M dashboard section.
4. Stage 3, app 1.3.0 (built 2026-11-16): SQLite migration 2 (session_efficiency, session_activity, session_bursts, back-filled from raw_json), services/efficiency.ts, /api/efficiency routes, shared example sessions checked by both test suites.
5. Stage 4, app 1.4.0 (built 2026-11-16): Efficiency page, session timeline, Compare additions, opportunity cost (estimate). All five stages are built; what remains is Tige checking 2.9.0 and 1.4.0 with real sessions.

Each stage is checked by Tige in game before the next.

## Pickaxe ability usage analysis (2026-11-21)

Built in mod 2.18.0 and app 1.13.0 (idea M3 in FEATURE_IDEAS.md). Waiting for Tige's in-game check: the false "ready" notice after a cast should be gone, and the recap and Efficiency page should show casts, ready-unused time and estimated loss.

## Profile awareness (2026-11-22)

Idea A2, built as mod 2.21.0 + app 1.16.0 (decisions PR1 to PR8). Next: Tige's first join after updating should be on Grapes; then check `/coaltracker profile`, a session file's `profile` object, and the website's Profile filter once a second profile is used.
