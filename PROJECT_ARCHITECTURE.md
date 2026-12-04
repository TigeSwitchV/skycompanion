# Project Architecture

Note: Part 1 describes 1.3.0 as audited. Changes made since then are listed in FEATURE_STATUS.md.

Audit of Coal Tracker 1.3.0 (done 2026-11-14 by reading every source file) and the proposed architecture for the Mining Suite.

## Part 1: Audit of the existing mod

### Build and environment

| Item | Value |
| --- | --- |
| Minecraft | 26.2 |
| Mappings | None needed. 26.2 ships unobfuscated, so the code uses official Mojang names. There are no Yarn mappings in this project |
| Mod loader | Fabric Loader 0.20.1 (requires 0.20.0 or newer) |
| Fabric API | 0.161.0+26.2 (the whole API, not individual modules) |
| Build plugin | `net.fabricmc.fabric-loom` 1.19-SNAPSHOT |
| Gradle | 9.8.2 via wrapper |
| Java | 25 (source, target and `release`) |
| Other dependencies | None. Gson and SLF4J come with Minecraft; HTTP uses the JDK's `java.net.http` |
| Mixins | None. No mixin config, no access widener |
| Packet handling | None |
| Tests | None |
| Version control | None. Source lives in `coaltracker-source.zip` |
| Mod id, environment | `coaltracker`, client only, MIT, entrypoint `dev.tige.coaltracker.CoalTrackerClient` |

The unchanged 1.3.0 source was rebuilt during this audit with Java 25 and compiled cleanly.

### Files (7 classes, about 800 lines)

| Class | Lines | Role |
| --- | --- | --- |
| `CoalTrackerClient` | 318 | Entry point. Registers every event, all commands, SkyBlock and Crystal Hollows detection, HUD text and drawing, number formatting. Holds all state in static fields |
| `Tracker` | 182 | Counts gains from inventory, sacks and stash; idle clock; double-count offsets |
| `Stats` | 113 | Totals for one period, plus the lifetime save file (static load and save) |
| `PriceService` | 97 | Bazaar fetch and best-price lookup |
| `CoalItems` | 95 | `Material` enum (Coal, Hard Stone) with item ids, sack names, unit ratios, NPC prices; item id lookup; sack hover parser |
| `HudEditScreen` | 86 | Drag-to-move screen |
| `Config` | 59 | Settings in `config/coaltracker.json` |

### Event listeners in use

| Fabric event | Used for |
| --- | --- |
| `ClientTickEvents.END_CLIENT_TICK` | 30 s save timer, location check every 20 ticks, tracker tick, price refresh check |
| `ClientReceiveMessageEvents.GAME` | Stash count and `[Sacks]` messages |
| `ClientSendMessageEvents.COMMAND` | Detects `/pickupstash` |
| `ClientPlayConnectionEvents.JOIN` | Resets the session |
| `ClientPlayConnectionEvents.DISCONNECT`, `ClientLifecycleEvents.CLIENT_STOPPING` | Save lifetime totals |
| `HudElementRegistry.attachElementAfter(CHAT, ...)` | Draws the HUD |
| `ClientCommandRegistrationCallback` | `/coaltracker` with edit, reset, view, pause, toggle, hollowsonly, skyblockonly, price, pos, idle |

### How it actually works

**Mined blocks.** They are not detected or counted. "Mining" is only used to keep the clock running: it is true while the client is destroying a block, or while attack is held with the crosshair on a block. There is no blocks-mined number anywhere.

**Collected items.** Three sources feed one counter per material:

1. Inventory. Every tick the whole inventory is scanned, each stack's SkyBlock id is read from its custom data, and the total base units per material are compared with the previous tick. An increase counts as a gain only when no screen is open and a grace period has passed (10 ticks after a screen, 60 after a world change). A decrease is remembered as "outflow" for 45 s.
2. Sacks. A chat line starting with `[Sacks]` has its hover text parsed for lines like `+1,234 Coal`. The amount is reduced by any remembered outflow of the same material, so coal that moved from inventory to sack is not counted twice.
3. Material stash. The line "You have N materials stashed away!" is parsed. If N went up, the increase is credited to whichever material was gained last. After `/pickupstash`, the next gains up to the last known stash size are ignored for 45 s.

**Profit.** Each gain is multiplied by the current price per base unit and added to a running coin total for the session and for lifetime. The price is the highest of every Bazaar form of that material (instant sell or sell offer, per setting) and the NPC price; NPC mode uses NPC only. Bazaar data comes from `api.hypixel.net/v2/skyblock/bazaar` every 20 s (10 s after a failure), asynchronously, with no API key.

**Time.** Active time accumulates each tick while not paused and not idle. Idle means no mining and no gain for `idleSeconds` (30 by default). Rates need about 10 s of active time before they show.

**Location.** Every 20 ticks: on SkyBlock if the sidebar title contains SKYBLOCK; in the Crystal Hollows if the tab list has "Area: Crystal Hollows", or else the sidebar location line matches a hard-coded list of zone names. With `hollowsOnly` on (default), ticking, chat handling, price fetching and the HUD all stop outside the Hollows.

**Persistence.** Config is one JSON file. Lifetime totals are one JSON file in the game folder with `units` (by material name), `coins`, `activeMs`, `formatVersion` 1 and `createdAt`. It is written through a temp file and an atomic move, unknown fields are kept, an unreadable file is copied aside, and deleting the file mid-game resets lifetime totals. It saves every 30 s when changed, on disconnect and on quit.

**HUD.** One block of text lines on a translucent rectangle at a saved x and y. `/coaltracker edit` opens a screen to drag it.

### What already exists, mapped to the brief

| Brief item | State in 1.3.0 |
| --- | --- |
| Coal and Hard Stone collection | Present |
| Other materials | Absent |
| Items per hour | Present |
| Blocks mined, blocks per hour | Absent |
| Mining XP | Absent |
| Session duration, pause, resume, reset | Present. No explicit start or stop |
| Automatic session handling | Partial: reset on join, idle pause |
| Inventory, sack, stash accounting | Present as one merged counter, no per-source record |
| Compacted variants in base units | Present for 7 item forms |
| Confirmed versus estimated, unresolved bucket | Absent |
| Bazaar prices, NPC prices, method choice | Present in simple form |
| Price cache, staleness handling, refresh setting | Partial: in-memory only, fixed 20 s, no stale indicator |
| Profit by material, expenses, price history | Absent. Coins are a single total |
| Analytics, history, personal bests | Absent. Lifetime totals only |
| GUI screens | Absent, apart from the HUD move screen |
| HUD | One fixed element, movable, not resizable |
| Routes, goals, utilities | Absent |

No in-game test results for 1.3.0 are recorded in the project, so "present" above means implemented and compiling.

### Limitations and problems found

Accuracy:

1. Stash growth is credited to the last material gained. In the Crystal Hollows the stash also fills with gemstones, mithril and other drops, so those would be counted as coal or hard stone. This is the largest accuracy risk and conflicts with the "never invent quantities" rule.
2. Stash amounts are added as base units one for one, which is wrong if a compacted item overflows.
3. The 45 s outflow credit is a guess. Selling, dropping or storing coal lowers the inventory, and the next sack gain of that material is then reduced even though it was newly mined. The reverse also happens: anything taken out of sacks with `/gfs` or the sack menu lands in the inventory with no screen open and is counted as newly collected.
4. Any pickup counts: items dropped by another player or picked up off the ground are treated as mined.
5. The sack parser expects "Enchanted Block of Coal". Hypixel's item data names it "Enchanted Coal Block". If the hover text uses that name, the pattern matches the shorter "Enchanted Coal" and counts 160 instead of 25,600. Needs a capture to confirm.
6. Sack removal lines (negative amounts) are ignored.
7. Chat is ignored outside the Hollows, so the remembered stash count can go stale and a later increase is credited on return.
8. Coins use the NPC price silently when Bazaar data has not loaded or failed, and old prices are used with no warning when refreshes fail. Bazaar tax is ignored. The "best form" price assumes the player sells in that form.
9. The session resets on every server join. On Hypixel a lobby swap may count as a join; this needs checking in-game.
10. There is no record of where a unit came from, so nothing can be audited or corrected afterwards.

Performance:

11. The inventory scan runs every tick and copies each stack's custom data tag to read one string. This allocates constantly.
12. The HUD rebuilds and formats all its text twice per frame.
13. Lifetime and config files are written on the client thread. Because the clock marks data as changed every active tick, there is a disk write on the game thread every 30 s.

Structure:

14. `CoalTrackerClient` mixes events, commands, detection, rendering and formatting, all through static state. Nothing can be unit tested as is.
15. Materials are an enum with four parallel arrays. Adding gemstones this way would be error-prone.
16. Location detection knows only one island and a fixed zone list.
17. The HUD position is absolute GUI pixels with no scale or anchor, so it can end up off-screen after a resolution or GUI-scale change.
18. The build uses a snapshot version of Loom, which can change underneath the project.
19. No tests and no version control.

### Reusable code

| Keep | From | Notes |
| --- | --- | --- |
| Lifetime file handling (atomic write, unknown-field preservation, backup of unreadable file, delete-to-reset) | `Stats` | Keep the logic as is, move the write off-thread |
| Base-unit model and `skyblockId` lookup | `CoalItems` | Becomes the material registry; avoid the tag copy |
| Sack hover parser with longest-name-first matching | `CoalItems` | Generalise to all materials, add negatives |
| Inventory delta with screen and world grace periods | `Tracker` | Becomes the inventory source; change-driven instead of every tick if a suitable event exists |
| Idle clock and mining-activity test | `Tracker` | Becomes part of `SessionManager` |
| Async Bazaar fetch with in-flight guard and failure backoff | `PriceService` | Becomes `BazaarPriceProvider` |
| Price-at-time-of-gain valuation | `Tracker.addGain` | Kept as the rule for stored coins |
| SkyBlock and Hollows detection (tab list first, sidebar fallback) | `CoalTrackerClient` | Becomes `LocationService`, extended to other islands |
| Drag logic with clamping | `HudEditScreen` | Seed of the HUD editor |
| Command tree, `fmt`, `time`, `strip` | `CoalTrackerClient` | Commands stay as shortcuts to settings |
| Config load with version migration | `Config` | Extended into sections |
| Gradle setup | build files | Works; add JUnit |

## Structure as of 1.4.0 (Phase 1 done)

The seven original classes were split into packages with no change to what the player sees.

| Package | Classes | Role |
| --- | --- | --- |
| root | `CoalTrackerClient` | Entry point: loads settings and totals, connects Fabric events to services |
| `core` | `Mod`, `EventBus`, `Events`, `IoThread`, `LocationService`, `TextUtil` | Shared services, the background file thread, location detection, text helpers |
| `data` | `MaterialRegistry`, `Material`, `ItemForm`, `coaltracker/materials.json` | Tracked materials loaded from a bundled data file |
| `tracking` | `Tracker`, `Stats`, `SackMessages`, `InventoryScanner` | Counting. `Tracker` reports each gain with its source (inventory, sacks, material stash) |
| `economy` | `PriceService` | Bazaar fetch and price lookup |
| `storage` | `LifetimeStore` | The protected lifetime file, written on the background thread |
| `config` | `Config` | Settings, written on the background thread |
| `hud` | `CoalHud`, `HudModel`, `HudEditScreen` | HUD text rebuilt four times a second into a model; frames only paint it |
| `command` | `Commands` | `/coaltracker` |
| `debug` | `DebugCapture` | Diagnostic capture |

Audit limitations closed so far: 5 (sack name), 11 (item id copies are cached per slot), 12 (HUD text per frame), 13 (disk writes on the game thread), 14 (single class), 15 (materials as an enum), 18 (snapshot build plugin), 19 (no tests; there are now 41). A further bug found from Tige's capture, sack gains counted twice, was fixed in 1.3.2.

### Added in 1.5.0 (Phase 2)

`tracking.StashMenu` reads the View Stash menu when the player opens it. `Tracker` now keeps totals per source in `Stats.bySource`, handles stash pickups and sack removals as transfers, and reports unresolved stash items. `SackMessages.parse` returns added, removed and untracked items. `materials.json` lists 29 materials. The session survives warps.

### Added in 1.6.0 (Phase 3)

`tracking.SessionManager` owns session start, stop, reset, the timeline samples and the saved record. `storage.SessionStorage` writes one file per session under `config/coaltracker/sessions/`. `Stats.coinsByMaterial` keeps coins per material. `Mod.shouldRun()` also accepts areas listed in `Config.extraAreas`.

## Part 2: Proposed architecture

The brief's suggested layout fits well and is adopted with small adjustments: a `core` package for shared services, and a `data` package for the material registry.

```
dev.tige.coaltracker
├─ core/        ModServices (wiring), EventBus, Scheduler (background IO thread), LocationService, TextUtil
├─ data/        MaterialRegistry, Material, ItemForm (id, display name, base units), bundled materials.json
├─ tracking/    InventoryTracker, SackTracker, MaterialStashTracker, BlockTracker, ExperienceTracker,
│               CollectionLedger, Reconciler, SessionManager
├─ economy/     BazaarPriceProvider, NpcPriceProvider, PriceManager, ItemValueRegistry, ProfitCalculator
├─ analytics/   MiningStatistics, EfficiencyCalculator, SessionAnalytics, HistoricalStatistics, TimeSeries
├─ storage/     DataManager, LifetimeStore (the protected file), SessionStorage, StatisticsStorage, PriceCacheStore
├─ config/      ModConfig, TrackingConfig, PricingConfig, HudConfig, GuiConfig
├─ hud/         HudManager, HudElement, HudRenderer, HudEditor, elements/
├─ gui/         MainScreen, screens (Overview, Profit, Collection, Analytics, Routes, Goals, History, Settings),
│               components/ (Panel, Label, Button, Toggle, Slider, List, ScrollArea, Tabs, Graph), Theme
├─ routes/      RouteManager, RouteRecorder, RouteAnalyzer, WaypointManager
└─ command/     Client commands
```

### Data flow

```
Minecraft and Fabric events (tick, chat, screen open, inventory, connection)
        │
   tracking sources ──► CollectionLedger ──► Reconciler ──► SessionManager totals
        │                                                        │
   LocationService                                   economy (prices) and analytics
                                                                 │
                                              immutable snapshot models, rebuilt on change
                                                    │                         │
                                                   HUD                       GUI
                                                                 │
                                              storage (background thread)
```

Rules:

- Sources only report what they observed. They do not decide totals.
- The ledger is the single place where collection is counted. Every entry carries material, base units, source (inventory, sacks, material stash, unresolved) and confidence (confirmed or estimated).
- The reconciler handles transfers between sources and resolves or leaves unresolved amounts. It never fills a gap with a guess.
- Economy and analytics read the ledger and sessions. They do not observe the game.
- HUD and GUI read snapshot models only. They hold no tracking or calculation code.
- Storage runs on a background thread. Network runs asynchronously. The client thread only swaps in finished snapshots.

### What stays fixed

- Mod id `coaltracker`, the config file and the lifetime file keep their names.
- `coaltracker-lifetime.json` keeps `units`, `coins`, `activeMs`, `formatVersion` with their current meaning. New data is added as new fields or new keys.
- Default behaviour: Crystal Hollows only, coal and hard stone, 30 s idle pause, draggable HUD at the saved position.

### Migration approach

In place and incremental. Each existing class is split and moved into the new packages one at a time (Phase 1), with unit tests written first (Phase 0) so the same inputs give the same totals before and after. There is no rewrite from scratch.

## 1.7.0 additions (Phase 4)

- `economy/PriceManager` replaces `PriceService`: `perUnit(Material)`, `bestSource`, `value(Material, PriceMode)`, `bestOfAll`, `modeFor`, `missingFromBazaar`, `warning`.
- `economy/BazaarPrices`: async fetch, `parse`, quotes by item id, cache file `config/coaltracker/prices.json`.
- `economy/PriceHistory`: half-hourly readings in `config/coaltracker/price-history.json`.
- `Stats.expenses` and `profit()`, `Tracker.addExpense`, `TextUtil.parseAmount`.
- Config: `bazaarTaxPercent`, `priceRefreshSeconds`, `priceModeByMaterial`.
- Commands: `price <mode> [material]`, `price default <material>`, `prices`, `tax`, `refresh`, `expense`.

## 1.8.0 additions (Phase 5)

- `hud/HudManager` replaces `CoalHud`: `ELEMENTS`, `SUMMARY`, `placement`, `moveTo`, `reset`, `tick`, `rebuild`, `draw`.
- `hud/HudElement`, `hud/HudText` (`summary`, `collection`, `profit`, `stats_`, `timer`), `hud/HudLayout` (`snap`, `clamp`, `clampScale`), `hud/HudPlacement`.
- `hud/HudEditScreen` rewritten for several elements.
- Config: `hud` map. Commands: `hud`, `hud <element> show|hide|scale <percent>`, `hud reset`.

## 2.0.0 additions (Phase 6)

- `gui/Theme` (colours, sizes, chat colour code to RGB), `gui/Row` (row records), `gui/Pages` (`Page` enum; `overview`, `profit`, `collection`, `settings`, `status`), `gui/DashboardScreen`.
- `assets/coaltracker/lang/en_us.json` for the key name.
- `CoalTrackerClient` registers the key mapping and opens the dashboard; `Commands` adds `gui` and `/miningsuite`.

## 2.1.0 additions (Phase 7)

- `analytics/SessionSummary`, `analytics/History` (`Mod.HISTORY`), `analytics/Analytics` (`rateSeries`, `uptime`, `bests`, `average`).
- `storage/Exporter` (`csv`, `json`, `write`).
- `gui/Pages`: `ANALYTICS` and `HISTORY` pages, `opened`, `export`. `gui/Row`: `Graph`, `Pick`.
- `SessionManager.startedAt()` and `id()`. Command `export [csv|json]`.

## 2.2.0 additions (Phase 8)

- `routes/Projection` (unused since 3.4.0, kept with its tests), `routes/Waypoint`, `routes/Route`, `routes/RouteBook` (`Mod.ROUTES`), `routes/WorldMarkers` (replaced in 3.4.0 by `routes/RouteRenderer`, `ColeweightFormat`, `WaypointColors`; see decisions RW1 to RW8).
- `goals/Goal`, `goals/Goals`. Config: `goals`, `showWaypoints`. `Mod.playerPos`.
- `gui/Pages`: `GOALS` and `ROUTES` pages. Commands: `goal`, `waypoint`, `route`.

## 2.3.0 additions (Phase 9)

- `utilities/MiningUtils` (`Mod.UTILS`): `onChat`, `onActionBar`, `onTabLines`, `tick`, `drainNotices`, `newSession`.
- `LocationService.tabLines`. HUD element `utilities` (`HudText.utilities`, `abilityLine`). `gui/Pages` `UTILITIES` page.
- Config: `notifyAbility`, `notifyFuel`, `notifyForge`, `notifySound`, `abilityCooldownMs`.

## 2.4.0 additions

- `mixin/ClientLevelMixin` and `coaltracker.mixins.json` (the only Mixin), `tracking/BlockWatch` (game side), `tracking/BlockCounter` (`Mod.BLOCKS`, pure).
- Analytics page sections "Blocks mined" and "Fortune estimates"; Mining Stats HUD element shows blocks per hour.

## Part 3: Local analytics system (audit and proposal, 2026-11-15)

Tige's brief of 2026-11-15 asks for a local analytics website that works with Minecraft closed: mod writes JSON session files, a local backend imports them into SQLite, and a React website shows lifetime statistics. This part records what the mod already provides, what it cannot provide, and the architecture options. Nothing here is built yet; it waits for Tige's choice.

### What the mod already provides (2.5.2)

| Brief asks for | Already in the mod | Gap |
| --- | --- | --- |
| One JSON file per session | `storage/SessionStorage` writes `config/coaltracker/sessions/<yyyyMMdd-HHmmss>.json` (local start time) on the IO thread | Folder differs from the brief's `MiningMod/analytics/sessions/`; file name is not a UUID |
| Unique id | `id` = local start time to the second | Not a UUID; two sessions started in the same second would share a file |
| Schema version | `formatVersion: 1` | Needs a version 2 with the new fields (added, never renamed) |
| UTC timestamps, start, end, duration | `startedAt`, `endedAt` as ISO UTC; `activeMs` (mining time) | Wall-clock duration is derivable (`endedAt - startedAt`) but not stored; no time zone recorded, so "Today" in the dashboard has to use the PC's zone |
| Location | `areas`: list of areas visited during the session | Not split per material, so "collection by location" is exact only for single-area sessions |
| Activity type / mining method | Nothing | Needs a definition from Tige (see TECHNICAL_DECISIONS D-A4) |
| Material quantities | `materials.<KEY>.units` plus `inventory`, `sacks`, `stash` per material (29 materials, base units, so compacted items are already converted) | None for counting; see confidence below |
| Profit and prices | `coins`, `expenses`, `materials.<KEY>.coins` valued at the price at the moment of each gain (decision I4), `priceMode` | The per-unit price, Bazaar tax rate and NPC value used are not stored, so the page can show the stored coins but cannot show "Bazaar vs NPC" for old sessions. There is no record of actual sales |
| XP | Nothing | Blocked: Tige is Mining 60 and the game shows no XP (U5) |
| Blocks mined | `blocksMined` when the read-only hook is working | Missing from sessions saved before 2.4.0, or when the hook failed to load |
| Data confidence | `unresolvedStashItems`; everything counted is confirmed | No per-material confidence field; no estimated quantities exist yet |
| Atomic writes | Temp file then atomic move | `REPLACE_EXISTING` is used, so a same-second id collision would overwrite another session |
| Interrupted sessions | Saved every minute with `inProgress: true` while running | After a crash the file stays `inProgress: true` forever, indistinguishable from a running session except by its age |
| Timeline for graphs | `samples` (every 15 s of mining, thinned past 1,500 points) | None |
| Export | CSV and JSON export to `config/coaltracker/exports/` | None |
| Personal bests, goals | In game: `analytics/Analytics.bests`, goals in `coaltracker.json` | Goals live in the mod config, not in session files |

### Limitations the website cannot fix

1. **History starts at 1.6.0.** Session files exist only since 1.6.0 (2026-11-14). Everything before that is only in `coaltracker-lifetime.json`, as single running totals with no dates. Those totals are also inflated before 1.3.2 (double-counted sacks) and miss stash overflow before 1.5.0. The website can show the lifetime file as a separate "lifetime counter" figure, but cannot turn it into sessions.
2. **Material Stash.** Stash overflow is counted only when Tige opens the View Stash menu (third capture). Overflow not yet read sits in `unresolvedStashItems` as an item count without a material. Sessions where the menu was never opened under-count, and the website must show that rather than hide it.
3. **No double counting across inventory, sacks and stash** is already handled in the mod by transfer records (Phase 2). The website must use `units` (the de-duplicated total), never add `inventory + sacks + stash` from somewhere else.
4. **Sales are not observed.** The mod values items when they are collected. Actual sale prices would need Bazaar and NPC sale chat parsing and linking sales back to sessions, which is unreliable because stash and sack items are sold days later. Proposed: show "market value at collection time" only, labelled as such.
5. **Mining XP** cannot be measured on a maxed skill.
6. **2.2.0 to 2.5.2 are not confirmed in a game**, including the block hook. The website will display whatever the mod records, so those numbers should be checked in game before the website is trusted.

### Conflicts with the brief

- **Folder.** The in-game Session History page reads `config/coaltracker/sessions/`. Moving or duplicating files to `MiningMod/analytics/sessions/` would split the history in two. Proposed: keep the existing folder and make the website's folder a setting.
- **File names.** The in-game history sorts by file name to find the newest sessions. Pure `session_<UUID>.json` names would break that sort. Proposed: keep time-first names and add a short UUID suffix (`20261115-140212-3f9c2a1b.json`); the full UUID inside the file is the identity used for de-duplication.
- **Format version 1 readers.** 2.1.0 to 2.5.2 read session files. Version 2 only adds fields, so older mod versions keep reading new files and the new reader accepts old files.
- **Goals and personal bests** exist in game. The website should read the same goals (read-only) and compute bests from the same session files, so there is one set of goals, not two.

### Mod changes needed in every option (proposed session format version 2)

Fields are added; nothing existing is renamed or removed. The lifetime file is not touched.

```
formatVersion: 2
uuid: "3f9c2a1b-..."                     new, random, never reused
status: "completed" | "in_progress" | "interrupted"   new; inProgress kept for old readers
durationMs, utcOffsetMinutes             new
primaryArea                              new: area with the most mining time
method                                   new, definition pending (D-A4)
materials.<KEY>: units, inventory, sacks, stash, coins (existing)
                 + unitsConfirmed, unitsEstimated (estimated is 0 today)
                 + pricePerUnit (average coins per unit actually used), priceSource (instasell, selloffer, npc)
                 + npcValue (what the same units were worth at NPC prices)
pricing: { mode, bazaarTaxPercent, pricesFetchedAt }    new
blocksMined, blocksMinedConfidence: "observed" | "unavailable"
xp: null, xpReason: "skill maxed"         explicit instead of missing
confidence: { unresolvedStashItems, stashMenuReadings, notes[] }
samples (existing)
```

Also in the mod:

- Interrupted-session recovery: when the mod starts (on the IO thread) any file still marked in progress that is not the current session is rewritten with `status: "interrupted"`, numbers unchanged, `endedAt` = its last autosave.
- Overwrite guard: a file is replaced only if the `uuid` inside it is the current session's.
- All of this stays on the background IO thread. No new Mixin, no network, no packets.

### Architecture options

All three options share the mod changes above, read the same session files, keep the files as the source of truth, and never send data anywhere. The website front end (React, TypeScript, Vite, Tailwind, Recharts) is built in the cloud; Tige's PC only ever receives finished files, so Vite, npm and Tailwind are never installed on it.

**Option 1: offline page, no install (recommended).**

```
mod ──► sessions/*.json (source of truth)
    └─► analytics/sessions-index.js  (derived: all sessions in one file, rewritten on the IO thread at session end)
                     ▲
analytics/dashboard.html (React app compiled to one file) loads the index with a <script> tag, double-click to open
```

The page computes every statistic in the browser from the session records; for one player (hundreds to a few thousand sessions) that takes milliseconds, so no database is needed. The index file is rebuilt from the session files whenever it is missing, so deleting it is always safe. The page re-reads the index every 30 s while open, so a finished session appears without a reload. Works in any browser, offline, with Minecraft closed. Settings (default range, graph style) are kept in the browser. Backups are copies of the sessions folder; "rebuild" means deleting the index. Weak points: the page cannot write files (goal editing stays in game), and the index is only refreshed by the mod, so files copied in by hand appear after the next game start. A data-access interface (`SessionSource`) keeps the door open to Option 3 later without rewriting the pages.

**Option 2: small local server, no database.**

A single Node.js script (no npm packages at runtime) serves the same compiled website on `127.0.0.1:3000`, reads the session folder directly, watches it for new files, and keeps everything in memory. Adds automatic import of hand-copied files, an import status panel, and the ability for the website to write (goals, settings files, zip backups of the session folder). Needs Node.js installed and a launcher.

**Option 3: the brief as written.**

Node.js + TypeScript + Fastify on `127.0.0.1:3000`, SQLite with migrations (Node's built-in `node:sqlite`, so no native build tools are needed), import service with UUID de-duplication, validation, import log, backup, restore, rebuild-from-JSON, and the React website served by the same process. Most capable and closest to a future multi-user or sync design, but the largest amount of code and the most parts that can break, and SQLite adds no visible capability over Option 2 at one player's data volume. It becomes worthwhile if the data grows to tens of thousands of sessions or if cloud sync is actually started.

### What Tige installs on Windows

| | Option 1 | Option 2 | Option 3 |
| --- | --- | --- | --- |
| Software to install | Nothing (any browser) | Node.js 24 LTS from nodejs.org, default options | Node.js 24 LTS from nodejs.org, default options |
| Build tools (Visual Studio, Python) | No | No | No (built-in SQLite instead of better-sqlite3) |
| npm install on the PC | No | No | No (backend bundled into one file in the cloud) |
| How to open | Double-click `dashboard.html` (or a desktop shortcut to it) | Double-click `Start Mining Analytics.bat` | Double-click `Start Mining Analytics.bat` |
| How to close | Close the tab | Close the console window, the Stop button in Settings, or `Stop Mining Analytics.bat` | Same as Option 2 |

Launcher for options 2 and 3: the .bat checks `node --version` and, if it is missing, prints "Install Node.js LTS from nodejs.org" and stops; checks port 3000 is free (or that the app is already running, in which case it only opens the browser); starts the server in its own minimised window; waits for `GET /api/health`; opens `http://127.0.0.1:3000`; prints the log file path on any failure. One process serves the API and the website, so there is no separate "website" process to start. Shutdown is `POST /api/shutdown` (local only), which closes the database cleanly before exiting.

## Part 4: Local analytics system as built (2026-11-15)

```
mod 2.6.0 ──► config/coaltracker/sessions/*.json   (source of truth, format 1 or 2)
                         │ fs.watch + rescan every N s
                         ▼
MiningAnalytics/server.mjs  (Node, Fastify, 127.0.0.1:3000)
  import/schema.ts    validation (zod), normalisation, derived uuids
  import/importer.ts  idempotent scan, import_files / import_runs bookkeeping
  db/database.ts      node:sqlite, migrations (schema_migrations)
  services/analytics.ts  every statistic, cached per data version
  services/data.ts    settings, goals, backup/restore/rebuild, exports, lifetime file, in-game goals
  app.ts              routes, local-only guards, static website
                         │ JSON API
                         ▼
MiningAnalytics/web/  (React 19, Vite, Tailwind 4, Recharts; hash routing)
MiningAnalytics/data/ analytics.db, backups/, exports/, logs/server.log, optional config.json (port, sessionsDir)
```

API: `GET /api/health, /api/meta, /api/import/status, /api/overview, /api/profit, /api/collection, /api/performance, /api/records, /api/sessions, /api/sessions/:uuid, /api/compare/{sessions,ranges,groups}, /api/goals, /api/settings, /api/backups, /api/lifetime-file, /api/export/{sessions.json,analytics.csv}`; `POST /api/import/scan, /api/import/files, /api/goals, /api/backups, /api/restore, /api/rebuild, /api/export/save, /api/shutdown`; `PUT /api/settings`; `DELETE /api/goals/:id`. Date filters are `from`/`to` in epoch ms (start time of the session), plus `area`, `method`, `material`.

Source layout (`analytics/mining-analytics-source.zip`): `backend/` (src, test), `web/` (src), `launcher/` (.bat files, README), `scripts/package.mjs`. Build with `npm install && npm test && npm run build`; the app lands in `dist/MiningAnalytics/`.

## Part 5: Efficiency analyzer (2.8.0)

Package `dev.tige.coaltracker.efficiency`. Only `GameSignals` touches game classes; everything else is pure and unit tested.

| Class | Job |
| --- | --- |
| `GameSignals` | Reads one tick: screen (title read once per screen), window focus, position, attack on a block, area, paused, hook status |
| `ScreenClassifier` | Screen class name + title to ScreenKind (inventory, other known, unknown, loading, pause) |
| `ActivityClassifier` | Signals + remembered times to activity + confidence |
| `ActivityTracker` | State machine: running stretches, interval list, debounce, pause rules, movement window, burst detector. `Mod.ACTIVITY` |
| `BurstDetector`, `Burst` | Mining bursts |
| `EfficiencyCalculator`, `EfficiencyStats` | All formulas |
| `EfficiencyText` | Chat text for `/coaltracker efficiency` |
| `EfficiencySettings` | Thresholds, from `Config.efficiency()` (refreshed once a second) |

Wiring: `SessionManager.onBegin/onEnd` start and end the tracker; `BlockWatch` reports counted breaks (`BlockCounter.onMined` now returns whether a break counted); collection gains reach it through the event bus; `CoalTrackerClient` calls `ACTIVITY.tick` every client tick inside a try/catch.

## Efficiency session format (2.9.0)

The optional `efficiency` object: `efficiencyVersion` 1, `settings`, `trackedMs`, `awayMs`, `stretches`, `activityMs` and `activityIntervals` (all 7 types), `confidenceMs`, `metrics` (percentages and rates, null when undefined), `blocks`, `blocksSource`, `items`, `coins`, `inventoryOpens`, `travelDistance`, `bursts` (totals plus `list` rows `[startOffsetMs, durationMs, blocks, items, coins]`, at most 2,000), `timelineStored`, `timelineFolded`, `timeline` rows `[type code, startOffsetMs, durationMs, confidence code, label|null]`, `notes`. Offsets are from the session's `startedAt` (UTC).

## Efficiency in the website (app 1.3.0)

- `backend/src/import/efficiency.ts` parses the session file's `efficiency` object into additive totals (lenient).
- `backend/src/import/efficiency-db.ts` writes `session_efficiency`, `session_activity`, `session_bursts`, and back-fills them in migration 2.
- `backend/src/services/efficiency.ts` holds every efficiency formula (mirrors the mod's EfficiencyCalculator) and the `Efficiency` service behind `/api/efficiency*` and the compare additions. The timeline for one session is read from `raw_json` on request.

## Pickaxe ability usage (mod 2.18.0, app 1.13.0)

- Mod: `utilities/AbilityUsage` (per-session counters, fed each tick by `CoalTrackerClient` with `MiningUtils.ability()` and `ActivityTracker.isRunning()`, by `MiningUtils.onCast`/`onNoMana`, and by `BlockWatch` on each counted block). `utilities/AbilityText` builds the recap line, HUD line and last-10 average. `SessionManager.ability` supplier adds the `ability` object to the session file. Dashboard: `Pages.abilityRows` under the Efficiency section. HUD element id `ability` (off by default).
- App: `backend/src/services/ability.ts` reads `ability` from `sessions.raw_json` at request time (no schema change); routes `/api/ability` and `/api/ability/sessions/:uuid`; web `components/AbilityViews.tsx` (Efficiency page section, session page card).

## Profile awareness (mod 2.21.0, app 1.16.0)

Package `profile`: `ProfileChat` (pure parser of the join lines), `ProfileInfo` (profile + account, session `profile` JSON, `idOf` for saved sessions), `ProfileService` (`Mod.PROFILE`; current profile, legacy profile, goal list swap), `ProfileSlots` (top level = legacy profile, `profiles.<id>` for others). `CoalTrackerClient.onProfileChange` moves everything on a switch: ends/starts the session, saves and loads `Tracker.profileLifetime` (`LifetimeStore.saveAsync/loadProfile`, `byProfile`), swaps goals, `CollectionStore.setProfile`, `CwService.setProfile`. `Mod.lifetimeView()` picks all-profile or profile lifetime totals. Website: `backend/src/profiles.ts` (reads mod configs, `profileSlot`), `Filter.profile`, migration 6, `ProfilePicker` in `App.tsx`.
