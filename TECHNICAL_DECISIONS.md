# Technical Decisions

Decisions already embodied in the code, decisions proposed for the suite, decisions that are Tige's to make, and open technical uncertainties.

## Decisions inherited from Coal Tracker 1.0 to 1.3

| # | Decision | Reason |
| --- | --- | --- |
| I1 | Collection is counted in base units (Enchanted Coal = 160 Coal, Enchanted Hard Stone = 576 Hard Stone, Concentrated Stone = 576 x 576) | Compacted drops must count correctly |
| I2 | Inventory gains count only when no screen is open, with a short grace period after a screen closes or the world changes | Ignores chests, Bazaar and trades |
| I3 | Sack gains are read from the hover text of `[Sacks]` chat messages | Drops that go straight to sacks never touch the inventory |
| I4 | Coins are valued at the price at the moment of the gain and stored, not recomputed later | Lifetime coins stay stable when prices move |
| I5 | Default price is Bazaar instant sell, using the best-paying form of each material, never below NPC | Tige did not choose a source, this was the default |
| I6 | Lifetime totals live in `<game dir>/coaltracker-lifetime.json`, created only if missing, unknown fields preserved, written atomically, unreadable files backed up | Tige's compatibility requirement |
| I7 | Session resets on server join; lifetime resets only by deleting the file | Set in 1.3 |
| I8 | Tracking and HUD run only in the Crystal Hollows by default | Tige's requirement in 1.2 |
| I9 | No Mixins, only Fabric API events | Smallest possible footprint |

## Decisions proposed for the suite

| # | Proposal | Reason |
| --- | --- | --- |
| P1 | Keep mod id `coaltracker`, root package, config file name and the `/coaltracker` command; change only the display name, and add a shorter command alias | Renaming the id orphans the config and risks the lifetime file rule |
| P2 | Lifetime file gets new fields only. `units` keeps meaning "total base units credited". New materials are new keys inside `units` (1.3.0 already preserves keys it does not know). Confirmed and estimated splits go in new top-level objects | Old and new versions can share the file |
| P3 | Session history and time series go in a new folder `config/coaltracker/`, separate from the lifetime file | Keeps the protected file small and untouched in shape |
| P4 | A ledger of collection events replaces direct counter increments | Needed for source split, confidence, de-duplication and history |
| P5 | Material stash growth is no longer credited to the last material; it is unresolved until reconciled | The current guess credits gemstone or mithril overflow as coal |
| P6 | Materials, forms, ratios and display names come from a bundled data file, validated against the Hypixel items resource | Adding materials should not need code changes |
| P7 | One background thread for all file writes and one HTTP client for all requests, results handed back as immutable snapshots | No disk or network on the client thread |
| P8 | Prefer Fabric API events; add a Mixin only where no event exists and only to observe | Mixins break more often on Minecraft updates |
| P9 | The GUI is built on a small in-house component kit, not a third-party GUI library | Minecraft 26.2 is new and library availability is uncertain; fewer dependencies for Tige to install |
| P10 | Unit tests cover all pure logic; anything Hypixel-specific is built from captured samples | Hypixel cannot be reached from the build environment |

## Decisions for Tige

1. **Approve the roadmap** as written, or change the order.
2. **Name**: keep the internal id `coaltracker` and show "SkyBlock Mining Suite" as the name (recommended), or rename everything.
3. **Location rule**: the suite is meant to track Mithril, Glacite and Tungsten, which are not in the Crystal Hollows. Recommended: a list of enabled mining areas, with only Crystal Hollows enabled by default so nothing changes until you switch more on.
4. **Session rule**: today a session resets every time the client joins a server. Recommended: a session survives lobby swaps and ends on stop, reset, or leaving SkyBlock for a configurable time.
5. **Bazaar tax**: profit currently ignores the Bazaar sell tax. Recommended: subtract it, with the rate as a setting.

## Findings from Tige's first capture (2026-11-14, Crystal Hollows, 1 min 46 s)

The file is kept at `captures/capture-20261114-112236.log` in the shared folder. Other mods running: SkyHanni and Skyblocker.

1. **Sack messages** look like `[Sacks] +244 items. (Last 30s.)`. The tooltip lists lines such as `+79 Enchanted Coal (Enchanted Mining Sack)` and `+125 Iron Ingot (Mining Sack, Mining Sack)`, then NPC and Bazaar totals. The same tooltip is attached to two parts of the line ("+244" and " items"). Versions up to 1.3.1 counted both, which doubled every sack gain. Fixed in 1.3.2.
2. **Tige's item flow**: raw coal and hard stone land in the inventory, are compacted within a tick or two, and the enchanted items go to the Enchanted Mining Sack. About 350 coal and 530 hard stone per second pass through. The existing "inventory gain plus sack gain minus recent outflow" method gives the right total for this flow once the tooltip is read once.
3. **Compact enchant** drops announce themselves with `COMPACT! You found an Enchanted Hard Stone!` and reach the sack directly.
4. **Material Stash**: the old reminder "You have N materials stashed away!" did not appear. SkyHanni shows its own version with a rounded number (`You have 6M materials in stash, totalling 8 types`). Picking up produces `You picked up 287 items from your material stash!` and `You still have 6,059,692 materials totalling 7 types of materials in there!`, whose click runs `/viewstash material`. Pickup was triggered through SkyHanni's own click command, so the mod's `/pickupstash` hook cannot be relied on; the chat lines can. The contents of `/viewstash material` have not been captured yet.
5. **Block changes** under the crosshair were seen 101 times, almost all `coal_ore -> air`. Only three stone blocks were seen while 55,000 hard stone was collected, so most blocks are broken away from the crosshair. Counting blocks needs all nearby block updates, which means a read-only Mixin on block update handling.
6. **Tab list** exposes `Mining Speed: 8444`, `Mining Fortune: 2217`, `Pristine: 5`, pickaxe ability and its cooldown, forge slots, pet, powder (`Gems: 990`), active effects count and `Area:`. So Mining Fortune can be read when the Stats widget is on.
7. **Action bar** showed only drill fuel. No Mining XP text appeared anywhere, and the tab list says MAX LEVEL, so XP per hour may not be observable for a maxed skill.
8. **Other mods rewrite chat.** Parsers must not assume the vanilla Hypixel line arrives untouched.

Not covered by this capture: lobby swaps, sack and stash menus, removals from sacks, Enchanted Coal Block naming, other islands.

## Findings from Tige's second capture (2026-11-14, mod 1.4.0, with two warps and the stash menu)

Kept at `captures/capture-20261114-114832.log`.

1. **1.4.0 runs in the game.** The capture was written by it.
2. **Warps fire JOIN, not DISCONNECT.** Crystal Hollows to Hub and back logged two JOIN events and no DISCONNECT. Up to 1.4.0 that reset the session on every warp. From 1.5.0 the session starts on the first JOIN after connecting and survives warps (`resetSessionOnWarp` in the config restores the old behaviour).
3. **The "View Stash" menu gives exact amounts.** Entries are named like `Hard Stone x5,845,134` with id `HARD_STONE`; items without an amount (a trophy fish) show no `xN`. Buttons have no SkyBlock id. Tige's stash held 5.8 million hard stone and 68,148 coal, so stash overflow is a large part of their collection.
4. **Mining 60 is MAX** on the tab list's Skills widget in the Hub, and no Mining XP text appears while mining. XP per hour cannot be measured for a maxed skill.
5. **Mining Fortune moves** between readings (2217, 1247, 1757) as abilities and buffs change, so it should be sampled over time, not read once.
6. **Sack item names match Hypixel's item data** (`Enchanted Redstone Dust`, `Iron Ingot`, `Mithril`), so the materials file takes its names from there.
7. The capture's player-chat filter missed a line with an emblem between rank and name. Fixed in 1.5.0; the saved copy has that line removed.

## Findings from Tige's third capture (2026-11-14, mod 1.5.0, two stash readings 64 s apart)

Kept at `captures/capture-20261114-125550.log`. Tige reported that the numbers looked right.

1. Between the two readings the stash gained 54,191 Coal, 41,337 Hard Stone and 1,156 Redstone Dust. In the same minute the sacks gained 182 Enchanted Coal (29,120 coal) and 98 Enchanted Hard Stone (56,448).
2. Only about 23,600 coal passed through the inventory, and nearly all of it left again for the sacks. So the stash coal never touched the inventory and is not double counted.
3. Roughly two thirds of Tige's coal goes to the stash. Before 1.5.0 that was not counted at all, so rates were far too low once the 1.3.2 double-count was fixed.
4. SkyHanni's stash line is rounded ("6.1M", "6.2M") and Hypixel's own reminder is hidden, so the unresolved line cannot update between readings on Tige's setup. The stash menu must be opened to count stash overflow.

Idea noted, not built: estimate stash inflow between readings from the last measured stash-to-sack ratio, shown as an estimate and replaced by the exact figure at the next reading.

## Decisions made in Phase 3 (1.6.0)

| # | Decision | Reason |
| --- | --- | --- |
| S1 | A session starts on connecting, on `/coaltracker start`, or on the first gain after a stop. It ends on disconnect, quit, stop, or start | Matches how the session already behaved, plus manual control |
| S2 | Ended sessions with content are saved one file each in `config/coaltracker/sessions/<yyyyMMdd-HHmmss>.json`. A running session is saved once a minute marked `inProgress` | History for later screens; a crash loses at most a minute |
| S3 | The timeline is sampled every 15 s of active time and thinned by half when it passes 1,500 points | Graph data without unbounded growth |
| S4 | `/coaltracker reset` discards the session without saving it | Reset means throw away |
| S5 | Ending a session after long idle is off by default (`sessionIdleEndMinutes` 0) | Not requested; avoids surprising splits |
| S6 | Crystal Hollows stays the only tracked area by default. `/coaltracker area here` adds others by their tab list name | Tige's original rule is unchanged until they add areas |
| S7 | Coins are now also kept per material, in memory, in session files and in a new `coinsByMaterial` field of the lifetime file | Needed for profit by material |

## Decisions made in Phase 2 (1.5.0)

| # | Decision | Reason |
| --- | --- | --- |
| D1 | Stash collection is the growth between two readings of the View Stash menu, plus what was picked up in between. The first reading of a session is only a starting point | The menu is the only place that says how much of each item the stash holds |
| D2 | The mod never opens the stash menu or sends commands itself. It reads the menu when the player opens it | Display-only rule |
| D3 | Stash growth noticed from chat totals but not yet read from the menu is shown as "unresolved" in items and is not credited to any material or valued in coins | Never invent quantities |
| D4 | After "You picked up N items from your material stash!", inventory gains in the next 2 s, up to N, are treated as that pickup and added back when measuring stash growth | Avoids counting stashed items twice; errors cancel at the next stash reading |
| D5 | A sack removal only undoes an inventory gain when one recent gain is exactly that amount | Items sold or used straight from a sack never reach the inventory, so a looser match would remove real mining |
| D6 | Coal and Hard Stone are pinned on the HUD. Other materials appear once some has been collected | Keeps the HUD as it was for coal mining |
| D7 | Lifetime file gains `bySource` and new keys inside `units`. `units`, `coins`, `activeMs`, `formatVersion` are unchanged | Compatibility rule |

Known gaps, all documented and not guessed at: the wording of sack removal tooltips is unverified; "Insert Into Sacks" from the stash menu would be seen as a new sack gain; a stash with more entries than one menu page is not handled; a compacted item picked up from the stash counts as one item against the pickup allowance; stash growth is only measured between readings taken where tracking is active. Three compaction ratios could not be cross-checked against NPC prices: Enchanted Obsidian (160), Flawless gemstones (80 Fine) and Perfect gemstones (5 Flawless).

## Technical uncertainties to investigate

Each of these is unknown until checked against the real game or the 26.2 code. None is assumed in the plan.

| # | Question | How it gets answered | Blocks |
| --- | --- | --- | --- |
| U1 | Resolved by the second capture: yes, and DISCONNECT does not. Original question: Does `ClientPlayConnectionEvents.JOIN` fire on every Hypixel lobby swap, so the session resets when a Crystal Hollows lobby closes or the player warps? | Capture log with timestamps | Session design |
| U2 | Mostly resolved by the capture (finding 1). Still open: removals and Enchanted Coal Block. Original question: Exact wording and hover format of `[Sacks]` messages in the current Hypixel version, including removals and the item names used (the audit found the code expects "Enchanted Block of Coal" where Hypixel's item data says "Enchanted Coal Block") | Capture | Sack source |
| U3 | Resolved by the second capture: the View Stash menu lists exact amounts. Original question: What the Material Stash exposes client-side: chat reminder wording, whether `/viewstash` or the stash GUI lists per-item amounts, and how pickup is reported | Capture | Stash reconciliation |
| U4 | Partly resolved (finding 5): changes are visible, but only a Mixin sees blocks away from the crosshair. Original question: Whether a broken block can be observed reliably. Hypixel mining is server-driven, so the client's own break events may not match. Candidate: watch block changes at the position being mined | Read 26.2 client code, then capture | Blocks mined, blocks per hour, fortune estimates |
| U5 | Resolved for Tige: Mining is level 60 MAX, so no XP is shown. Unknown for non-maxed skills. Original question: Where Mining XP can be read: action bar skill text, tab list skill widget, or chat. Each depends on the player's SkyBlock settings | Capture | XP per hour |
| U6 | Whether compacted items created by a Personal Compactor, or drops from pets and abilities, produce inventory or sack events that double count | Capture plus ledger tests | Accounting accuracy |
| U7 | Whether the official Hypixel Mod API is available for Fabric on 26.2. It would give location directly instead of reading the tab list | Check its releases | Location service |
| U8 | Done in 1.5.0 for 29 materials; three ratios unverified (see Phase 2 known gaps). Original question: Compaction ratios for every new material. Verified so far from Hypixel's items resource (NPC prices scale with the ratio): Mithril, Titanium, Glacite, Tungsten and Umber enchanted forms at 160, gemstones at 80 per tier. Refined forms and others still need recipes checked | Items resource and recipe data | Material registry |
| U9 | How to draw rounded panels, smooth lines and scissor regions in the 26.2 `GuiGraphicsExtractor` pipeline | Read 26.2 client code, small prototype | GUI kit, graphs |
| U10 | How to render waypoints in the world on 26.2 through Fabric API | Read Fabric API rendering events | Routes |
| U11 | Bazaar endpoint refresh cadence, rate limits and any required headers | Hypixel API documentation and response headers | Price refresh settings |
| U12 | Resolved (finding 6): the tab list Stats widget shows Mining Fortune and Mining Speed. Original question: Whether effective Mining Fortune can be read anywhere client-side (tab list stats widget, item lore). If not, fortune is only ever an estimate from drops per block | Capture | Fortune effectiveness |
| U13 | Resolved 2026-11-14: Loom 1.19.4 is a release, builds 26.2, and is now pinned | Fabric Maven | Reproducible builds |
| U14 | Whether anything in the plan conflicts with Hypixel's rules on client modifications. The plan is display-only, but Hypixel does not pre-approve mods | Hypixel's published rules | All features |

## Phase 4 decisions (1.7.0, 2026-11-14)

- E1. `PriceService` is replaced by `economy/PriceManager` (valuation rules) and `economy/BazaarPrices` (fetch, parse, disk cache). `Mod.PRICES` is the PriceManager; it reads settings through a config supplier so tests can drive it.
- E2. Bazaar tax is a setting (`bazaarTaxPercent`, default 1.25, `/coaltracker tax`). It is taken off Bazaar prices only, before comparing with the NPC price. This lowers coin figures by 1.25% compared with 1.6.0 where the Bazaar is the source. Tige has not confirmed their own tax rate.
- E3. A selling method can be set per material (`priceModeByMaterial`, `/coaltracker price <mode> <material>`, `/coaltracker price default <material>`). The mod never changes method by itself; `/coaltracker prices` shows all three methods and names the best.
- E4. Coins are still valued at the moment of the gain. Changing tax or method affects gains from then on, not past ones.
- E5. Bazaar prices are cached in `config/coaltracker/prices.json` and loaded at startup, so a start without network shows "stale" prices instead of NPC ones. Stale threshold is the larger of 90 s and three refresh intervals. Refresh interval is `priceRefreshSeconds` (10 to 3600, default 20).
- E6. NPC prices stay bundled in `materials.json` (generated from the Hypixel items resource). Fetching them at runtime was judged not worth a second network dependency.
- E7. Expenses are typed in by the player (`/coaltracker expense 250k`, `expense clear`). They are stored in `Stats.expenses`, the lifetime file (new field `expenses`, added only) and each session record. The HUD shows a Profit line only when expenses are above zero.
- E8. Price history: one reading per half hour while tracking, only from fresh Bazaar data, 336 readings kept, in `config/coaltracker/price-history.json`. Nothing displays it yet.

## Phase 5 decisions (1.8.0, 2026-11-14)

- H1. `CoalHud` is replaced by `hud/HudManager` (elements, models, drawing), `hud/HudElement` (id, title, defaults, text supplier), `hud/HudText` (all element text), `hud/HudLayout` (snapping and scale maths, no game classes) and `hud/HudPlacement` (saved x, y, scale, visible).
- H2. Elements: `summary` (the original tracker, text unchanged and pinned by a test), `collection`, `profit`, `stats`, `timer`. Only `summary` is visible by default. Showing `summary` together with the others repeats numbers; that is the player's choice.
- H3. Config gains a `hud` map by element id. `hudX` and `hudY` stay and mirror the tracker element, so an older jar still finds the HUD where it was put. A missing entry is created from defaults; the tracker's default is the old `hudX`, `hudY`.
- H4. Size is a uniform scale from 50% to 300% in 5% steps, applied with the GUI pose matrix. Text is not re-wrapped.
- H5. Editor: drag to move with snapping (screen edges, centre, edges of other elements, 5 px reach, Shift turns it off), drag the corner square or scroll to resize, right-click to show or hide, R resets the element under the mouse, buttons for Reset all and Done. Hidden elements are drawn dimmed in the editor only.
- H6. Only visible elements have their text rebuilt (every 5 ticks); the editor rebuilds all of them.
- H7. Unverified until Tige runs it: `GuiGraphicsExtractor.pose()` scaling for HUD elements, `Screen.mouseScrolled` and `keyPressed` in the editor, and vanilla `Button` widgets on a screen without background.

## Phase 6 decisions (2.0.0, 2026-11-14)

- G1. The dashboard is drawn by the mod itself (fills and text), not with vanilla widgets, so it has one consistent dark theme (`gui/Theme`).
- G2. A page is a plain list of `gui/Row` records (Title, Cards, KeyValue, Table, Bar, Note, Toggle, Cycle, Slider, Buttons, Gap) built by `gui/Pages` from `Mod.TRACKER`, `Mod.PRICES` and `Mod.cfg`. `gui/DashboardScreen` only draws rows and forwards clicks. Pages use no game classes, so their contents are unit tested. New pages (Analytics, History, Goals, Routes) are added as a new enum value and a builder method.
- G3. Rows are rebuilt every 10 ticks and after each click, never per frame.
- G4. The window is at most 560 by 340 GUI pixels and shrinks to fit; content scrolls.
- G5. Opening: key M by default (category "SkyBlock Mining Suite" in Controls), `/miningsuite`, `/coaltracker gui`. The key only acts when no other screen is open.
- G6. The Session / Lifetime switch in the header is the same setting the HUD uses (`showLifetime`).
- G7. No text entry widget yet. Exact expense amounts, area names typed by hand and per-material selling methods stay as commands. The Settings page offers "Track this area" for the area the player is standing in.
- G8. Display name in fabric.mod.json is now "SkyBlock Mining Suite". Mod id `coaltracker`, config and save file names, and the HUD title "Coal Tracker" are unchanged.
- G9. Unverified until Tige runs it: scissor clipping, `centeredText`, the key mapping category name, and whether M clashes with a key in SkyHanni or Skyblocker.

## Phase 7 decisions (2.1.0, 2026-11-14)

- A1. `analytics/SessionSummary` reads a saved session record into numbers; `analytics/History` holds up to 200 of them in memory, loaded on the IO thread when the Analytics or Session History page opens (at most every 5 s, or on Reload). `analytics/Analytics` holds the maths.
- A2. Rates on graphs use mining (active) time, averaged over the last two minutes, so idle gaps do not show as dips. Uptime is mining time divided by time since the session started.
- A3. Rate records need five minutes of mining. The running session is not in the records until saved.
- A4. The Analytics page always shows the current session, whatever the Session / Lifetime switch says.
- A5. Export writes `config/coaltracker/exports/sessions-<time>.csv` or `.json` on the IO thread. CSV is one line per session, oldest first, with a units column for each material seen. JSON is the full saved records, unknown fields included.
- A6. New row kinds: `Graph` (filled line from zero, drawn one pixel column at a time) and `Pick` (clickable table line).
- A7. Not built: Mining XP (Tige is Mining 60 and sees none), blocks mined (needs a read-only Mixin on block updates, U4), fortune estimates (need blocks mined). Left for Tige to decide.

## Phase 8 decisions (2.2.0, 2026-11-14)

- R1. Markers are not 3D world geometry. `routes/Projection` works out where a world point lands on screen from the camera position, yaw, pitch and field of view, and `routes/WorldMarkers` draws a square and label there as a HUD element (added first, so it sits under everything else). This avoids the 26.2 level rendering pipeline, which could not be tested here. Consequences: markers show through walls, have no depth, and ignore view bobbing. Resolves U10 for now.
- R2. Waypoints and routes are saved in `config/coaltracker/routes.json` (`routes/RouteBook`). A waypoint belongs to the area it was saved in and is only shown there. Crystal Hollows layouts differ per lobby, so waypoints there are only meaningful for fixed places.
- R3. Recording stores the player's block position every 4 blocks moved, at most 2000 points. Nothing moves the player; following a route only shows the next eight points and counts laps (a point is reached within 3.5 blocks).
- R4. While a route is followed, the session's gain in mining time, coins and items is added to that route. A session reset is detected (totals drop) and counting restarts from there.
- R5. Goals live in the config (`goals` list): coins or one material, session or lifetime. Time left always uses the current session's rate. A reached goal is announced once in chat (local message only); session goals re-arm when a new session starts.
- R6. No text entry in the dashboard yet, so names typed by hand and exact goal amounts are commands (`waypoint add <name>`, `route save <name>`, `goal add <amount> <what>`); buttons use automatic names and preset amounts.
- R7. Unverified until Tige runs it: that `Camera.getFov()` is the vertical field of view in degrees including sprint changes, and marker positions in third-person view.

## Capture findings 4 (capture-20261114-170452, written by 2.1.0)

- Pickaxe ability chat: "You used your Maniac Miner Pickaxe Ability!", "Your Maniac Miner has expired!", "Maniac Miner is now available!", "Your Pickaxe ability is on cooldown for 58s." Tab list: "Pickaxe Ability:" and "Maniac Miner: Available".
- Action bar: "97,045/100k Drill Fuel".
- Tab list has Mining Speed, Mining Fortune, Pristine, "Forges:" with "1) Refined Diamond: Ready!", and timers such as "Lushlilac IV: 5d", "Celestial Mason Jar I: 11h", "Rockfall: in 30m". No Commissions or Powders widget.
- Chat: "You uncovered a treasure chest!", "COMPACT! You found an Enchanted Hard Stone!".
- Crosshair block changes: 221 in the capture against 602 inventory gain events. Counting blocks at the crosshair would undercount by about two thirds, so blocks mined is not built that way (U4 stays open; needs a read-only Mixin).

## Phase 9 decisions (2.3.0, 2026-11-14)

- U-1. `utilities/MiningUtils` holds all of it, with no game classes; the client feeds it chat lines, action bar text and tab list lines (every 2 s). Patterns come only from capture 4.
- U-2. Ability cooldown is measured from "used" to "is now available" and saved (`abilityCooldownMs`). After the next use the remaining time is shown with "~" as an estimate. Only Hypixel's own "on cooldown for Ns" number or its "now available" line flips the state to ready; the estimate never does.
- U-3. Notices are local chat messages with an optional sound: ability ready, drill fuel below 10% (re-armed above 15%), a forge item newly ready (not for items already ready when first seen). Nothing is sent to the server.
- U-4. Tab list order is not relied on; lines are recognised by their own text. Timers are shown as read, with no expiry notices.
- U-5. Unverified until Tige runs it: `LocalPlayer.playSound`, and that "X is now available!" is only matched for the pickaxe ability (it is checked against the ability name).

## Block hook decisions (2.4.0, 2026-11-14)

- B1. Tige asked whether a read-only hook would break Hypixel's rules, was told it is use-at-your-own-risk like every mod and comparable to what SkyHanni and Skyblocker do, and approved it ("Alright you can add that then").
- B2. The mod's only Mixin is `mixin/ClientLevelMixin`: two HEAD injections on `ClientLevel.setServerVerifiedBlockState` (changes confirmed by the server) and `ClientLevel.setBlock` (changes the client makes itself). They only call `tracking/BlockWatch.onChange`; nothing is cancelled, changed or sent. The config is `required: false` with `require = 0`, and `onChange` catches everything, so a game update can only switch the counter off, not crash the game.
- B3. A change counts as a mined block when a non-air, non-fluid block becomes air within 8 blocks of the player's eyes, the player was breaking blocks in the last 0.6 s, tracking is allowed in this area, and the session is not paused or stopped. The same position within 250 ms counts once. A block another player breaks right beside the mining player is counted too; this is stated on the page.
- B4. `tracking/BlockCounter` keeps the total and a count per vanilla block name for the session, saved in the session record as `blocksMined`. It is not in the lifetime file.
- B5. Fortune estimate = items counted for a material divided by its ore blocks seen (coal ore, iron ore and so on), implied fortune = (that minus 1) times 100, shown with "~" and only after 20 blocks. Hard Stone has none because many block types drop it. Compact procs and other bonuses are inside the figure. Resolves U4 and U12 as far as they can be without Hypixel's own numbers.

## Tracker and chart decisions (2.5.0, 2026-11-14, asked for by Tige)

- T1. The on-screen tracker (Tracker and Collection HUD elements) names only the two drops with the most coins in the shown view (`HudText.topDrops`, `TOP_DROPS = 2`); every other drop is summed into one "Misc/hr" line. Ties and the empty case fall back to pinned materials, so a fresh session still shows Coal and Hard Stone. The price lines under the tracker follow the same two. This replaces the earlier rule of listing every collected material. The dashboard pages still list every drop.
- T2. Profit Tracker and Collection pages have a "Show as" switch between pie chart and bar graph (`Config.chartStyle`, default PIE). Profit: one pie of coins by material. Collection: one pie of items by material and one of items by source; in bar mode the per-material source bars as before. Tables stay in both modes.
- T3. Pie slices use a fixed ten-colour palette by rank, because many materials share a chat colour. The pie is drawn as horizontal pixel runs (`Row.Pie`, `DashboardScreen.drawPie`).

- T4 (2.5.1). Tige found small pie slices hard to see. Pies are now drawn in real screen pixels (the pose is scaled by 1 / GUI scale), radius 48 GUI pixels instead of 36, every non-empty slice is drawn at least 1.5% of the circle wide (`gui/PieMath.drawnShares`; the legend still shows the true percentage), and a thin dark line separates slices (`PieMath.sliceAt`).

- T5 (2.5.2, asked for by Tige). Tige did not like the minimum slice size, so it is removed: slices are in true proportion again. Instead the Overview, Profit Tracker and Collection pages group drops like the on-screen tracker: the two top earners (`HudText.topDrops`) plus one "Misc (N drops)" entry in charts, bars and tables. A switch "List the drops inside Misc" (`Config.showMiscItems`, default off) adds each Misc drop under the Misc line in the tables, a small "Inside Misc" table on the Profit page, and the Misc drops to the selling-methods table; the chart itself stays at three slices. This supersedes the "dashboard lists every drop" part of T1 and T2. The Session History details still list every drop.

## Local analytics system (proposal, 2026-11-15, waiting for Tige)

Proposed decisions (apply to every option):

- A1. Session files in `config/coaltracker/sessions/` remain the single source of truth. Anything derived (index file, SQLite) can be deleted and rebuilt.
- A2. Session format version 2 adds fields only (`uuid`, `status`, `durationMs`, `utcOffsetMinutes`, `primaryArea`, `method`, per-material `pricePerUnit`, `priceSource`, `npcValue`, `unitsConfirmed`, `unitsEstimated`, `pricing`, `confidence`, explicit `xp: null`). Version 1 files stay readable by the new website and version 2 files stay readable by 2.1.0 to 2.5.2.
- A3. File names stay time-first with a short UUID suffix so the in-game history keeps sorting correctly; the UUID inside the file is the identity.
- A4. Old sessions are never revalued at today's prices. Coins stored in a file are what the page shows; "today's value" may be offered as a separate, clearly labelled column.
- A5. The website shows market value at collection time. Actual sale prices are out of scope (not reliably attributable to sessions).
- A6. The website, backend (if any) and mod never send data off the PC. A backend, if built, binds to 127.0.0.1 only and has no outside dependencies at run time. (Relaxed for server mode by S4, 2026-11-20.)
- A7. The website front end is built in the cloud; Tige's PC receives only built files.
- A8. If a backend is built, Node's built-in `node:sqlite` is preferred over `better-sqlite3` so Tige needs no C++ build tools. Java (reusing the mod's own classes, and Tige already runs Java 25 through Prism) was considered and set aside because Prism's Java is not on the PATH and the brief names Node.

Why Option 1 is recommended over the brief's full stack:

- Data volume: one player produces a few sessions a day. Calculating every page in the browser from all records is instant, so SQLite's query speed is not needed.
- Fewer moving parts: no install, no port, no background process, no migrations, no launcher to fail. The brief's own aims (offline, no hosting, nothing transmitted) are met trivially.
- Reversible: the pages talk to a `SessionSource` interface. Moving to Option 2 or 3 later swaps the data source, not the pages.
- What is given up: automatic import of files that did not come from the mod, writing from the website (goals, backups, restore), and the database-specific features (backup and restore of SQLite) which matter less when the JSON files are the data.

Decisions for Tige:

- D-A1. Option 1, 2 or 3.
- D-A2. Keep the existing session folder (recommended) or move to a new `MiningMod/analytics/sessions/` folder.
- D-A3. Confirm 2.5.2 in game (a normal session plus one stash menu opening) before the website is built on its numbers. Recommended.
- D-A4. What "mining method" means. Options: the route being followed (if any), the top material, the held tool, or a label Tige types with a command. Recommended: route name when following a route, otherwise "untagged", plus an optional `/coaltracker tag <text>`; never guessed.
- D-A5. Whether the website should also show the lifetime file's totals, labelled as including pre-1.3.2 inflation. Recommended: yes, as a separate figure, never mixed into session statistics.

Technical uncertainties:

- U-A1. Option 1 relies on a `file://` page loading a sibling `.js` file by `<script>` tag, which works in Chrome, Edge and Firefox; to be confirmed on Tige's PC with the first build.
- U-A2. Date filters by day need a time zone; v1 files have none, so the PC's current zone is used for them.

## Local analytics decisions made while building (2026-11-15)

- Tige chose Option 3 (Node + Fastify + SQLite + React) on the decision card.
- Open questions D-A2 and D-A4 were not answered yet, so the reversible defaults were used: the existing session folder, and method = the route being followed or "untagged".
- L1. One Node process serves the API and the built website; there is no separate website process or Vite server on Tige's PC.
- L2. SQLite through Node's built-in `node:sqlite` (Node 22.13+), so nothing native has to be compiled. The backend is bundled by esbuild into one `server.mjs`; Tige's PC needs no npm install.
- L3. Format 1 files have no uuid; the backend derives a stable one from the file id (SHA-1, UUID v5 layout), so rescans and rebuilds never duplicate them.
- L4. The same uuid in a different file is a duplicate and ignored, unless it is a later state of that session (later end time, or finished vs in progress).
- L5. An in-progress session not saved for 5 minutes is shown as interrupted, even before the mod marks it.
- L6. When the mod deletes an in-progress file (session reset), that session is removed from the database. A completed session whose file is deleted is kept until a rebuild.
- L7. Per-hour rankings, best sessions and the profit-per-hour record ignore sessions under 5 minutes of mining. Totals include them.
- L8. Statistics are computed in the service layer from SQL rows, cached per data version for at most 30 s.
- L9. Safety: bind 127.0.0.1 only, Host header must be 127.0.0.1 or localhost (stops DNS rebinding), every change needs the `X-Mining-Analytics: 1` header (cross-site pages cannot send it), restore and rebuild need an explicit confirm value and always take a backup first.
- L10. Material colours follow the material (Coal blue, Hard Stone orange, and so on), not its rank; Misc is grey. Share charts default to pie with a bar switch, top two plus Misc, as in game.
- L11. Manual "Import session files" copies files into the session folder without replacing anything, then scans.
- Cloud build note: Maven Central rate-limited the cloud container (HTTP 429) during the 2.6.0 build. The jar compiled with Gradle; Gradle could not then fetch the JUnit jars, so the 112 unit tests were run with the JUnit console launcher against the same compiled classes: all pass. (Five tests that touch Fabric Loader need its full classpath; that is a test-runner detail, not a code issue, and they passed once it was supplied.)

## Collection goal decisions (2026-11-15)

- C1. Tige: a collection goal means reaching that Hypixel collection total (for example 1B coal), not an amount mined since tracking began. Tige chose "mod reads the Collection menu" over typing the total in.
- C2. Capture `capture-20261115-114912.log`: the per-item menu's top item has `Total Collected: 255,018,267` (exact, co-op total) and `Co-op Contributions:` lines like `[MVP+] KoleeMC: 253.6M` (rounded). The Mining Collections overview only has rounded shares. Gemstones are one collection, id GEMSTONE_COLLECTION. Lapis shows as id INK_SACK.
- C3. Each reading stores the running session's uuid and its counted units for the matching materials, so the website adds only gains after the reading. Gains after a reading are Tige's own tracked items only (co-op members are not tracked) and are labelled as an estimate until the menu is opened again.
- C4. Basis: only Tige's own collection (Tige decided 2026-11-15; app 1.2.0). Own number = exact "Total Collected" minus the other members' rounded shares (error is only the rounding of the small shares); falls back to Hypixel's rounded own share. The co-op setting was removed.
- C5b. No Hypixel API (Tige decided 2026-11-15 after reading the API policy): read the menu once, add tracked pickups, correct on every later menu open.
- C5 (2026-11-15). Tige asked about reading collections through the Hypixel API. The Public API policy (updated 2026-09-30, pasted by Tige) forbids continuous polling of player data to track stats or offer a history, including session tracking, and asks for a registered application, caching, and keys kept out of code. Automatic API polling will not be built. Tige was asked to choose between menu reading only (recommended) and a manual, hourly-capped "Refresh from Hypixel" button using a Personal application.

## Efficiency analyzer decisions (2026-11-16)

- E1. Tracked time = time mining in a tracked area. Tige decided the tracker runs only while mining: it starts at the first block break of a session (not at session start, so the walk in from the warp is not counted) and pauses when Tige leaves the area, pauses or stops the session.
- E2. Separate efficiency pause of 5 minutes without mining (Tige chose it over reusing the 30 s clock pause, which would hide any downtime longer than 30 s). Idle time right before such a pause is dropped, as it was the start of a break. Changeable (`effPauseMinutes`).
- E3. Leaving the area stops the tracker only after 5 s out of the area, backdated to when Tige left, and a loading screen just before that (the warp out) is dropped. A lobby swap back into the Hollows within 5 s keeps running and its loading screen counts as WAITING.
- E4. WAITING is filled only by loading screens (Tige agreed). No manual annotations.
- E5. Existing activeMs (30 s grace clock) and every existing profit/h are unchanged. New "per active hour" numbers use ACTIVE_MINING time only.
- E6. Mining ends at the last block, not when the 5 s burst timeout runs out; a burst starts when attack began on its first block (if within the timeout). Confirmed signals switch activity at once; estimated ones must last 2 s and are then backdated, so no time is lost or invented.
- E7. Classification order: loading screen, window in background, Escape menu, inventory/storage menus, other known menus, unknown menus, block breaks, movement (3 blocks in 5 s; teleports count as travel but not distance), stillness past 30 s, otherwise UNKNOWN.
- E8. Without the block hook (never confirmed in game), holding attack on a block is used as mining evidence, marked ESTIMATED. With it, holding attack without breaks is UNKNOWN.
- E9. Durations use System.nanoTime (monotonic); saved times will be UTC offsets from the session start (stage 2).
- E10. Above 5,000 intervals the shortest is folded into a neighbour (count kept), so totals stay exact.
- E11. "Classification sensitivity" setting dropped (duplicates the thresholds); raw block timestamps are not saved (bursts are). Agreed by Tige 2026-11-16.
- E12 (2.9.0). The efficiency object goes into the existing format 2 file (no format bump; older mods and website 1.2.0 ignore it). Metrics are saved for reading convenience, but the website recomputes aggregates from the saved times.
- E13 (2.9.0). The Efficiency HUD element is off by default with four lines (current activity, active %, blocks per active minute, profit per active hour); burst and profit per total hour are optional. It reads running totals without copying the interval list.

- E14 (app 1.3.0). Efficiency profit = coins earned, before expenses, in both the mod and the website (the mod's efficiency numbers never had expenses). Labelled as such on the website.
- E15 (app 1.3.0). Aggregates add up times and amounts across sessions, then divide once (time-weighted). Opportunity cost is per session at that session's own active rate, then added up; sessions with under 5 min of active mining or no coins are skipped and counted.
- E16 (app 1.3.0). A malformed efficiency object never blocks the session import: the session imports without efficiency data and the reason is logged. Activity times must add up to trackedMs (within 1 ms) or the object is rejected.
- E17 (app 1.3.0). Consistency check: `efficiency-golden.json` (mod `src/test/resources`, website `backend/test/fixtures`) holds efficiency objects the mod wrote for fixed simulated sessions. Regenerate with `./gradlew test -DupdateGolden=<file>` and copy to both places when the mod's output changes on purpose.

## Mining Fiesta Profit Analyzer decisions (2026-11-16)

Game facts (Hypixel 0.27.2 release candidate notes, 2026-09-30): Mining Fiesta is a perk of Cole and now lasts his whole term; it gives +25% Mining Fortune. Fiesta Flasks are bought from Brynmor (up to 5) and stack another +25% additively. Not on the Bazaar (players quote about 2.5m). Unofficial: flask time shows in /effects and pauses outside Cole's term.

- F1. Tige chose the known fortune multiplier instead of a historical non-Fiesta baseline (2026-11-16). Reason: the bonus is a published fixed number, Tige's history starts 2026-11-12, and fortune swings (1,250 to 2,200 between readings) are larger than the effect a baseline would try to measure.
- F2. Formula (method version 1, mod `FiestaMath`, app `services/fiesta.ts`, must match): base fortune = tab fortune / (1.25, or 1.5 with a flask); drops scale with 1 + fortune/100; Fiesta share = step base -> base x 1.25, flask share = step from there to the tab value. The steps do not overlap, so nothing is counted twice. At 2,217 fortune the Fiesta is about 19% of drops; with a flask about 16% + 16%.
- F3. The mod saves raw observations only (stretches with state, flask, per-material units, coins, units with a fortune reading and the sum units x fortune). The app computes every derived number at request time from `sessions.raw_json`, so a formula change recomputes history. No new SQLite tables or migration were needed.
- F4. Fiesta status per stretch: FIESTA when Cole is mayor or minister and either "Mining Fiesta" appears on the tab list or the player ran `/coaltracker fiesta confirm` for that term (cleared automatically when Cole leaves office); NOT_FIESTA only when both offices were read and neither is Cole; otherwise UNKNOWN. UNKNOWN time is never counted. Session status CONFIRMED/PARTIAL/NOT_FIESTA/UNKNOWN is derived from the stretches.
- F5. Items collected without a fortune reading from the last 30 s get no bonus (shown as "without fortune"). Confidence = share of Fiesta drops with a reading: HIGH 95%+, MEDIUM 70%+, LOW below, INSUFFICIENT none.
- F6. Coins use the price recorded when each item was collected (same as the profit tracker); old sessions are never revalued.
- F7. Flask cost = flask time / flask duration x flask price, both set by Tige on the Settings page (0 = not set, then net and ROI show as unavailable). Cost is only subtracted from the flask bonus.
- F8. Active mining time inside the Fiesta comes from overlapping the efficiency timeline (mod 2.9.0+ with the timeline saved); otherwise it shows as unavailable.

## Time to goal decisions (2026-11-16)

- G1. Tige chose (2026-11-16): average over the last 10 sessions that collected that goal's item, shown on the HUD and the dashboard, in hours of active mining plus a rough calendar date.
- G2. Rate = total collected / total active time over those sessions (weighted by time, not a mean of per-session rates). Sessions under 60 s of mining are skipped. In the mod the live session counts as one of the 10 and its saved in-progress file is skipped so it is not counted twice. Hours goals use one hour per hour.
- G3. Date = now + hours left / hours a day. Hours a day = active hours of sessions started in the last 14 days / days covered (the days since the first saved session when that is less than 14, at least 1). More than a year away shows as "over a year".
- G4. In-game collection goals are stored in `coaltracker.json` as `what: "COLLECTION:<id>"` with `lifetime: true`, so older mod versions see an unknown item with no progress instead of a wrong session goal. `pinned` is a new field; older versions drop it if they save the config.
- G5. The mod computes the collection total the same way as the app: own share (exact co-op total minus the other members' rounded shares when the player is listed) plus gains after the reading, using the session uuid saved with the reading. It loads collections.json once on the IO thread and keeps the latest readings in memory; the history list is reloaded at startup and whenever a new session begins.
- G6. Mod and app goals stay separate lists (the app's goals live in its SQLite file). The app shows the mod's goals read-only, now with their collection/pinned state.

## Sell-as-big-item decisions (2026-11-16/17, mod 2.12.0)

- P1. Tige chose (2026-11-16): value Hard Stone as Concentrated Stone or Silex rather than NPC, although NPC paid slightly more per Hard Stone at the time, because NPC-selling tens of millions takes too long. Stored as `sellFromByMaterial` in `coaltracker.json` (material key → smallest item id); the default is `{"HARD_STONE": "CONCENTRATED_STONE"}`, so existing configs pick it up. Older mod versions drop the field if they save the config.
- P2. With a limit, only items of at least that size are compared, under the material's chosen Bazaar method (instasell or sell offer), after Bazaar tax; NPC is skipped. If the chosen method is NPC, NPC is still used. If none of the allowed items has a Bazaar price, the normal choice (NPC included) is used so coins are never zero.
- P3. Silex (`SIL_EX`, 9 Concentrated Stone = 2,985,984 Hard Stone, no NPC price) is a price-only item in a new `sellForms` list in materials.json. It is not in `forms`, so a Silex in the inventory or sacks is never counted as Hard Stone collected. Recipes confirmed from the NEU item repo.
- P4. The "Best" column and `bestOfAll` compare only instasell vs sell offer for a limited material.
- P5. Coins already earned keep the price they were valued at (rule: never revalue old sessions); the change applies to gains from 2.12.0 on. The analytics app needs no change: it reads coins and `priceSource` from the session files.

### E18. Route quality is coins per block (2026-11-17)
Tige wanted route quality (coal versus Hard Stone) to count in efficiency. Options offered: coins per block (website only), coal share of blocks (mod change, price-independent), both, or one blended 0-100 score. Tige chose coins per block. Coins per block = coins from sessions with a block count ÷ blocks (sessions without the block hook are left out, never estimated). No blended score: it would hide which of uptime, speed or route is weak. Website only; the mod's numbers and the golden file are unchanged.

### E19. Efficiency % = uptime x coal share (2026-11-17)
Tige wanted the efficiency percentage itself to reflect block quality. Offered: uptime x coal share (mod change, price-independent) or uptime x coins per block vs a benchmark (website only, moves with prices). Tige chose coal share. Coal share = coal ore blocks / all counted blocks (coal_ore, deepslate_coal_ore). Aggregates use only sessions that saved coalBlocks and counted blocks: efficiency % = (active ms / tracked ms over those sessions) x coal blocks / blocks. Known bias: counts blocks, not time, so fast-breaking Hard Stone is slightly under-weighted in time terms. Coins per block (E18) stays as route value.

## Sack auto-compaction (mod 2.14.0, 2026-11-17)

- S1. The SkyBlock update of 2026-11-17 lets sacks compact items themselves. A "[Sacks]" message then reads e.g. "+148,433 items, -147,232 items": the "Added items" hover has the raw items plus the compacted higher form (+466 Enchanted Coal), and a separate "Removed items" hover has the raw items used (-73,920 Coal). Up to 2.13.0 both hovers were read separately and every added form was counted, so compacted coal and Hard Stone were counted twice.
- S2. From 2.14.0 all distinct hovers of one message are parsed together. Per material, higher forms added are matched against lower forms removed (highest form first, largest lower form first) and that amount is taken off both sides. What is left of the additions is a pickup; what is left of the removals goes to the existing sack-withdrawal logic. The same form added and removed is never treated as compaction.
- S3. Checked against all six sack messages in capture-20261117-114255: in each one, Enchanted Coal and Enchanted Hard Stone added minus the compacted amount equals the number of "COMPACT! You found ..." chat drops in that window, so Compact enchant drops still count.
- S4. Known small edge: if items are sold straight from a sack in the same 30 s window as a Compact enchant drop of a higher form, that drop can be matched against the sale and not counted. Rare, and it undercounts rather than inventing quantities.
- S5. Sessions and lifetime totals recorded with 2.13.0 or older after the update are inflated. They are left as they are (rule: never invent or silently rewrite quantities); Tige decides whether to correct them.

## Coleweight decisions (mod 2.15.0, 2026-11-18)

- C1. Coleweight = sum of (amount / cost). The costs come from Coleweight's own site, `https://ninjune.dev/api/cwinfo?new=true` (the table the Coleweight ChatTriggers module downloads), and the player's official total and category breakdown from `https://ninjune.dev/api/coleweight?username=<uuid>`. Tige approved both read-only requests on 2026-11-18. No Hypixel API key and no api.hypixel.net player requests.
- C2. Rates are matched to the mod's materials by name. Every gemstone uses the "gemstone" collection cost. Rows the mod does not count live (Netherrack, kills, Mining XP...) are listed by `/coaltracker cw rates` as "from sync only". A new or renamed row lands there instead of being guessed.
- C3. Live total = official total at the last sync + Coleweight of every gain counted since (at the rates of the moment of the gain). A sync replaces the counted part. Gains outside the tracked areas are not counted and come back with the next sync. Coleweight's site may lag behind the game, so a sync can briefly lower the total.
- C4. Per-session Coleweight (CW/hr, goal rates) is re-scored at today's rates, so sessions compare fairly. This is deliberately different from coins, which keep the price they earned.
- C5. Powder gains come from rises of the tab list Powders widget values ("Mithril: 1,234"). Drops are powder spent and are ignored. The first reading after the widget was missing, a disconnect, or time outside tracking only sets the starting point. The exact widget text is not yet confirmed by a capture.
- C6. Coleweight goals (`what: "COLEWEIGHT"`) are totals to reach, like collection goals; they use the same ETA rule (G1-G6).
- C7. Tige skipped the fastest-method helper for now.
- C8 (2.15.1). Checked against the real table Tige copied on 2026-11-18 (`src/test/resources/coleweight/cwinfo-20261118.json`). Rows carry the Hypixel field they read (`"path": ["collection", "GOLD_INGOT"]`), so collections are matched on that id first and by name only as a fallback. 2.15.0 matched by name only and missed Gold Ingot and Iron Ingot. Costs are sometimes strings. Powder rows are total powder earned (spent included), which is what rises of the Powders widget measure. The Powders widget text ("Powders:", "Mithril: 2,531,952", "Gemstone: 11,774,016") is confirmed by capture-20261118-073346.

## Mining method labels (mod 2.16.0, app 1.10.0, 2026-11-20)

- M1. Tige wanted sessions organised by what was mined so one method's data is not mixed with another's. Methods: Coal (Coal, Hard Stone), Gemstones (all 12 gems), Mithril (Mithril, Titanium), Glacite (Glacite, Tungsten, Umber), Other (everything else), plus Mixed and Unlabeled. Tige accepted all proposed defaults.
- M2. Label = the group with the most coins, if it has at least 60% of the session's coins; else Mixed. Hard Stone does not vote unless nothing else dropped (it drops while mining gems and mithril). Units decide only when nothing has a price. Same rule in `data/MiningMethod.java` and the website's `import/miningMethod.ts`; keep them in step.
- M3. The label is derived, so older session files get one without being rewritten. The mod saves `miningMethod` and `miningMethodSource` ("drops" or "manual") in session files from 2.16.0 (fields added only). `/coaltracker method <name|auto>` sets the current session's label by hand. The old route-based `method` field is unchanged; the website now shows it as "route" and uses `sessions.method` for the mining method (migration 4 re-derives every stored session from raw_json).
- M4. Efficiency % (replaces E19 at Tige's request): the share of tracked time spent breaking the session's method's blocks. Breaking them 100% of the time is 100%. Coal counts coal ore (and coal blocks); Gemstones counts stained glass and panes; Mithril counts grey/light blue wool, cyan terracotta, prismarine variants and polished diorite (Titanium); Glacite counts packed ice, clay, terracotta, brown terracotta and smooth red sandstone; Mixed counts every method's blocks. Time per block = time since the previous break in the same burst (or since attack started for a burst's first block), never before the tracker last stopped. Saved per method in `efficiency.methodMs` / `methodBlocks`; `metrics.coalEfficiencyPercentOld` keeps the 2.13.0 number for comparison. The Glacite and Mithril block lists are best knowledge and not yet confirmed by a capture.
- M5. Older sessions on the website: Coal sessions with a coal count use the 2.13.0 estimate (active time x coal share); other old sessions are left out of efficiency % rather than guessed.
- M6. Goal time-left rates average only sessions of the matching method, falling back to every session when there are none: item and collection goals use the item's method (Hard Stone is Coal); coins and Coleweight goals use the live session's method in the mod and the latest session's method on the website.
- M7. Filtering: in-game Session History has a "Mining method" switch and a Method column; the website has one Method filter in the header that applies to every page with the date range (it replaces the separate method boxes on Sessions and Efficiency).
- M8 (3.108.0, Tige's request of 2026-12-06). The tracker card no longer says "Coal Tracker": a mining session's title is its live method (`MiningMethod.sessionTitle`, same M2 rule, so it can change while you mine), the Lifetime view says "Mining Tracker", and the card icon follows the title word (`IconBook.WORDS`).
- M9 (3.108.0). One "Mining method" choice (`MiningHistoryPages.historyMethod`, not saved) filters Session History, the Profit Tracker and Collection when Mining is picked in the sidebar. Session view: the running session if it is that method, else the newest saved one of that method (`ProfitScope.methodSession`). Lifetime view: every saved mining session of that method plus the running one (`ProfitScope.methodLifetime`), because `coaltracker-lifetime.json` has no per-method split; sessions deleted or never saved are not in it.

## Server hosting, several gaming PCs (app 1.11.0, 2026-11-20)

Tige asked to host the website on their own server PC, fed by two gaming PCs, viewable from several devices, with each PC keeping its local session files. Options offered: A Syncthing folder sync (recommended), B scheduled copy to a network share, C the mod uploading to a server API. Tige chose A.
- S1. No mod change. Syncthing shares each PC's game folder Send Only (ignore patterns let through only coaltracker-lifetime.json, config/coaltracker.json, config/coaltracker/collections.json and config/coaltracker/sessions) into its own Receive Only folder on the server. The server can never change a PC's files. The lifetime file is untouched.
- S2. Settings gain `sources` ([{label, dir}]); empty = the classic single `sessionsDir` labelled "This PC". A dir may be a sessions folder, game folder or Prism instance folder (`resolveSessionsDir`).
- S3. Every session stores its `source` (migration 5). The import cache key is "source/file". Migration 5 empties the cache; the next scan matches each file to its existing session by identical raw JSON and only fills in the source, so nothing is imported twice. The same session in two sources (copied game folder) is kept once, under the first source scanned; a later state of it from either source replaces it, as before.
- S4. Server mode: `"network": true` in data/config.json (or MINING_ANALYTICS_NETWORK=1) listens on 0.0.0.0. Host header must be 127.0.0.1/localhost, an IP, a single-word machine name, *.ts.net/.local/.lan/.home.arpa, or a name in `allowedHosts` (DNS rebinding guard). Requests not from the server PC may only POST/DELETE goals, rescan, and PUT display settings; folders, import upload, backups, restore, rebuild, exports-to-disk and stop are server-PC only.
- S5. Remote access recommended: home network plus Tailscale. Not port forwarding: the site has no login.
- S6. Collections use the source whose collections.json was written last; sessions from every PC count after that reading. The mod's own goals come from the newest config/coaltracker.json. The lifetime card shows each PC and the sum.
- S7. Windows service through WinSW 2.12.0 (MiningAnalyticsService.exe + .xml, downloaded by "Server mode - install service.bat"), auto start, restart on failure, env MINING_ANALYTICS_SERVICE=1 hides the stop button. Firewall rule allows port 3000 from LocalSubnet and 100.64.0.0/10 (Tailscale) only.
- S8. Global "PC" filter in the header (shown with two or more sources) applies to every page, including Mining Fiesta. In-game history still shows only that PC's own sessions (open question to Tige).

## Session recap and weekly report (mod 2.17.0, app 1.12.0, 2026-11-21)

- R1. Sessions usually end on disconnect or quit, when chat cannot be seen. So the chat recap is posted at once only for `stop()` (command or idle end, `SessionManager.onFinished` seen=true); a session that ended any other way is shown as "Last session" on the next fresh connection, once (`Config.lastRecapShownId`). Tige agreed ("go") to the plan.
- R2. The weekly report lives on the website only: the website is the only place that sees both gaming PCs, so an in-game week would give wrong totals.
- R3. Weeks run Monday 00:00 to Monday 00:00 local time (Tige's "go" on the plan). A session belongs to the day and week it started.
- R4. "vs your average" compares coins/hr with the time-weighted average of the other sessions with the same mining method (mod: up to the 200 loaded sessions; website: all). Best stretch = highest coins/hr over 2 minutes of mining from the saved samples (same window as the dashboard's rate graphs).
- R5. Goals moved: what the session (or week) added to each goal. The website uses its own goals plus the mod's goals read from `coaltracker.json` (deduplicated by label and target); progress is shown only where it is known. Nothing new is read from Hypixel and nothing is sent; no session or lifetime file format change.

## Pickaxe ability usage analysis (mod 2.18.0, app 1.13.0, 2026-11-21)

- AU1. Tige's choices: show it in the recap, the dashboard Efficiency page and the website; HUD line as an option, off by default; show wasted time, casts and an estimated profit loss; 3 s grace; Tige has one drill.
- AU2. Ready-unused time counts only while the efficiency tracker runs (mining in a tracked area, not paused or idled out). Each stretch of READY loses its first 3 s (reaction time) before anything counts as waste.
- AU3. Blocks lost = wasted time x (blocks per ms with the ability ACTIVE - blocks per ms in READY/COOLDOWN), both from the session's own counted blocks; never negative; null with under 20 s mining on either side. Coins lost = blocks lost x session coins / counted blocks. Both are stored as `blocksLostEstimate` / `coinsLostEstimate`, never mixed with confirmed numbers. A delayed cast pushes every later ability window back, so lost ability time ≈ wasted ready time.
- AU4. Max casts = ceil(mining time / learned cooldown), never below real casts; null until a cooldown has been measured.
- AU5. "Not enough mana! (Costs N mana)" is counted only while the ability is READY and you are mining, so waiting for mana is not read as a late cast. It could also come from another item's ability; the count is shown as-is.
- AU6. Hypixel sends "X is now available!" ~1 s after every cast (capture-20261117-114255, 11:43:16 and 11:44:55) while the ability is really running. `MiningUtils` ignores "available" within 10 s of a cast (the existing MIN_COOLDOWN_MS). Before 2.18.0 this sent a false "ready" notice each cast. Cause unknown (Tige has one drill).
- AU7. Read-only: inputs are chat lines already read, the tab list widget, and the existing block hook. Nothing is sent, nothing is pressed, no new Mixin. Session files only gain the `ability` object.

## Upgrade what-if calculator (mod 2.19.0, app 1.14.0, 2026-11-21)

- U1. Tige's choices (2026-11-21): option A (calculator, no catalogue) first; coal and gemstones only; a public price source; in-game dashboard tab and website page. Mining Cult guides are reference only.
- U2. Baseline = last 10 sessions of the method with at least 1 min of mining (same rule as Goal ETA). Coins/hr = their coins / mining hours.
- U3. Stats come from the session `gear` record (time-weighted tab-list averages while the mining clock runs, ability-active time skipped, gaps over 5 s skipped), then from the Fiesta analyzer's per-drop fortune readings, then (mod only) the tab list now. The player can type their own (basefortune etc.), because the tab list may leave out Gemstone Fortune and Ore Fortune.
- U4. Fortune factor = (100 + F + dF) / (100 + F) applied to all coins (since the 2024 rework fortune also affects stone).
- U5. Speed: ticks = round(30 x strength / speed), at least 4, 1 when speed >= 30 x strength (60 x for ores) (Hypixel SkyBlock Wiki, Fandom, "Block Strength", CC BY-SA, read 2026-11-21; gem strengths marked "needs confirmation"). Time per block = break time of the session's block mix + overhead, overhead = measured mining seconds per counted block - break time now (never negative), kept fixed. Factor = old time / new time. Sessions before 2.19.0 have no block types: coal assumes coal ore, gems the gem that dropped most (flagged as a guess). Finding: Coal Ore (30) and Hard Stone (50) are instant above 1,800 speed, so for Tige's coal mining speed upgrades add nothing.
- U6. Pristine factor = (1 + 0.79 (P + dP)) / (1 + 0.79 P) on the gemstone share of coins (each point = 1% chance of a Flawed gem worth 80 rough).
- U7. Prices: Bazaar instant-buy price (the Bazaar fetch now keeps every product, not only tracked ones). Otherwise lowest Buy It Now on the Auction House from `api.hypixel.net/v2/skyblock/auctions` (public, no key, no player data), all pages (~43 x 2 MB) read on a background thread only when the player prices an item and the last read is over an hour old; item id from the NBT in `item_bytes` (pets as `PET:TYPE:TIER`), price per single item. Saved to `config/coaltracker/ah-prices.json`. Third-party price sites (Moulberry, Coflnet) were not used: they could not be tested from the cloud and add another party.
- U8. The website never fetches prices (local-site rule): it reads the mod's `prices.json` and `ah-prices.json` next to each source's sessions folder, else the cost is typed. Nothing is saved by the website for this feature. Maths in `services/upgrade.ts` must match the mod's `upgrade` package (fixture `upgrade-golden.json`, expected values from an independent Python version).

## Price alerts and best time to sell (mod 2.20.0, app 1.15.0, 2026-11-22)

- PA1. Tige's choices (2026-11-22): holds stock and picks when to sell; option A (only the mod collects prices, the website stays offline) over B (server reads the Bazaar 24/7); items Enchanted Coal, Concentrated Stone, Silex (not Enchanted Block of Coal); alerts in chat only, no sound. Both "above" and "below" alerts exist because they cost nothing extra.
- PA2. Up to 2.19.0 the Bazaar fetch and price history ran only in tracked areas (Crystal Hollows by default), so history covered mining hours only. From 2.20.0 they run anywhere on SkyBlock. Outside tracked areas the refresh is `max(priceRefreshSeconds, 300)` s; a reading counts as fresh for history if it is younger than that interval + 60 s. Same public endpoint (E1), no new kind of request.
- PA3. `price-history.json` keeps 90 days (90 x 48 readings). Each reading adds `quotes` {id: {sell, buy}} (raw Bazaar instasell and buy price per item, before tax) for `PriceHistory.TIMING_IDS`. The old `prices` field is still written. Older mods ignore `quotes` but trim to one week when they save.
- PA4. Alerts (`Config.priceAlerts`, `economy/PriceAlert`, `PriceAlerts`) are checked once per new Bazaar fetch on the game thread (no extra work per tick). An alert fires when its condition is true and was not true at the previous fetch, including the first fetch after the game starts; state is in memory only. Prices are per item as the Bazaar shows them, before tax. "offer" watches the sell offer price (instant-buy price), default is instasell.
- PA5. Website: readings of all source PCs are merged (closer than 10 min = one reading). Deviation of a reading = price / mean of the same item's readings within ±3.5 days - 1, needing at least 4 readings in that window; this removes long trends. Slots are weekday (Mon first) x hour in the viewer's local time; best slot / best hour need 3 readings. "Low confidence" until 14 days span and 84 of 168 slots have readings.
- PA6. The website still makes no outside requests: it reads `price-history.json` next to each source's sessions folder (`services/priceHistory.ts`); the maths is in `web/src/sellTiming.ts`.
- PA7. Read-only: no packets, no menus opened, nothing sent to Hypixel beyond the existing public Bazaar read; alerts are client-side chat lines.


## Profile awareness (mod 2.21.0, app 1.16.0, 2026-11-22)

- PR1. Tige's choices (2026-11-22): build the full version now (only Grapes is mined today, more profiles and accounts are planned); lifetime totals show all profiles and accounts on the PC by default, with a switch to the current profile; the website shows all profiles by default with a profile filter; old sessions go to Grapes automatically; Coleweight follows the current profile.
- PR2. Detection: Hypixel's chat lines on joining SkyBlock, "You are playing on profile: Grapes (Co-op)" then "Profile ID: <uuid>" (capture-20261114-114832). The id is the key, the name is for display; the id line without a name line within 10 s still counts. Only that capture has the lines, so whether they come on every server switch is unknown; the mod keeps the last profile (saved in `coaltracker.json` `lastProfile`) until Hypixel names another, including across restarts. Read only, no API, no packets.
- PR3. Legacy profile: the first profile seen after updating (`Config.legacyProfileId`) owns everything saved before 2.21.0: untagged session files, the top level of `collections.json` and `coleweight.json`, existing goals, and starts its per-profile lifetime totals from the all-profile totals. Nothing old is rewritten. Risk: if the first join after updating is on another profile, that profile gets the old data; Tige mines only on Grapes.
- PR4. Sessions gain an add-only `profile` object {id, name, coop, accountUuid, accountName, source "chat"}, taken when the session begins. A session that began before any profile was known adopts the first one; a different profile ends the session and starts a new one.
- PR5. Lifetime file: the old top-level fields keep the all-profile totals (rule 1 unchanged). Add-only `byProfile` {id: {name, units, bySource, coinsByMaterial, coins, expenses, activeMs}} holds each profile's totals. Older mods keep it (unknown fields are preserved) but do not add to it. Deleting the file still resets everything. `Config.lifetimeScope` ALL (default) or PROFILE decides what the HUD, dashboard and lifetime goals show; `/coaltracker lifetime [all|profile]`.
- PR6. Per-profile JSON files (`profile/ProfileSlots`): the top level stays where older versions read it and belongs to `profileId` (missing = legacy); other profiles are under `profiles.<id>` with the same fields. Used by `collections.json` (readings and player name) and `coleweight.json` (official reading and gains since sync). Goals: `Config.goals` is the list of `goalsProfile` (null = legacy), the others are in `profileGoals`; the lists are swapped on a profile change so the rest of the mod is unchanged. Goal time-left averages use the current profile's sessions only.
- PR7. Coleweight: ninjune.dev looks a player up by UUID or name and has no profile option (checked in the archived Ninjune/coleweight source, `commands/cw.js`). Which profile it reports could not be tested (cloud and the PC sandbox both block the site); it is assumed to be the profile Hypixel lists as selected, which is the one being played. A sync is stored for the profile that asked for it, even if the profile changed while waiting. A new profile shows Coleweight as unknown until its first sync (auto-sync tries straight away).
- PR8. Website: `sessions.profile_id/profile_name/profile_account` (migration 6, NULL = untagged = legacy). Profiles come from each source PC's `config/coaltracker.json` (`legacyProfileId`, `knownProfiles`, `lastProfile`) plus names in session files; before any PC runs 2.21.0 untagged sessions show under a placeholder "Grapes". Filter `profile` on every page (picker shown once two profiles exist); collections, the mod's goals and recap goals use the selected profile, or the mod's current profile when "All profiles" is selected; the lifetime card shows all profiles or the selected one's `byProfile` part.

## Pickaxe ability cooldown display (mod 2.22.0, 2026-11-22)

- CD1. Tige's choices (2026-11-22): drill only (the multi-item version from idea G8 was dropped because the pickaxe ability is the only cooldown item Tige uses), both a hotbar sweep and a HUD element, mining areas only with a toggle for anywhere on SkyBlock, ready notice yes. Skyblocker's cooldown feature is off, so nothing is shown twice.
- CD2. No second tracker: the timer is `MiningUtils` (chat, tab list, learned cooldown) as before. New `MiningUtils.cooldownFraction(now)`: left / max(left, learned cooldown, longest "on cooldown for Ns" since last ready); -1 when on cooldown with no known end (whole slot shaded); 0 when ready or unknown.
- CD3. Finding the drill's slot: when Hypixel answers a right-click with the drill ("You used your X Pickaxe Ability!" or "Your Pickaxe ability is on cooldown for Ns."), the selected hotbar slot and the held item's SkyBlock id are noted; the id is saved in `Config.cooldownItemId` so the slot is found again by id after a restart or when the drill is moved. Checked every 5 ticks; the frame only paints. Read-only, no packets, no mixin (Fabric `HudElementRegistry`, drawn after `VanillaHudElements.HOTBAR`).
- CD4. Visibility: `Config.cooldownHotbar` (default on), `Config.cooldownEverywhere` (default off). With it on, outside the mining areas only the cooldown HUD element and the sweep are drawn; every other element still follows `Mod.shouldRun()`. The new HUD element is the only one that starts visible besides the tracker (Tige asked for it).
- CD5. The ready notice is the existing one (`notifyAbility`, anywhere on SkyBlock), left as it was.


## Activity framework and fishing tracker (mod 2.23.0, app 1.17.0, 2026-11-22)

- AF1. Tige's choices (2026-11-22): besides mining Tige plays fishing, slayer and foraging; build S1 together with the first tracker (fishing); sessions split automatically when the activity changes; track only where an activity is going on. Fishing is detected by what the player does (bobber + catches), not by a list of areas, because fishing spots are everywhere
- AF2. `data/Activity` enum (keys `mining`, `fishing`; never rename). Session files gain an add-only `activity` field and, for other activities, an object named after the activity (`fishing`). Missing = mining, so every older file stays correct and older versions ignore the new fields
- AF3. `Mod.detectedActivity()`: another activity seen happening wins over the mining area (you can fish in the Crystal Hollows); otherwise the old mining rule (`inMiningArea()`, unchanged from `shouldRun()` before). `shouldRun()` is now "some activity is going on"; mining-only features use `Mod.miningNow()` / `Mod.miningSession()`
- AF4. `SessionManager.switchActivity`: a session of another activity with anything in it is saved (as the old activity) and a new one begins; an empty one keeps its id and changes activity (no empty files when walking past a fishing spot). Switching happens on the tick and right after a chat line, so the line's items count in the right session
- AF5. Items: `materials.json` entries get `activity` (default mining) and optional `alsoIn` (Sulphur and Quartz also count in fishing). New fishing materials appended at the end; old keys and order untouched. `Tracker.addGain` ignores items that do not count in the running session's activity
- AF6. Lifetime file (rule 1): the top level and `byProfile` stay mining only and only list mining items. Other activities go into add-only `byActivity.<key>` {units, bySource, coinsByMaterial, coins, expenses, activeMs}, all profiles together. A save without activities leaves the block as it is
- AF7. Fishing detection (`fishing/FishingTracker`, read only): `mc.player.fishing != null` each tick (own bobber), catch chat lines and fishing-only items arriving in sacks. A catch counts only if the bobber was out in the last 30 s; rare drops only while already fishing (they also happen in combat). Fishing ends after `Config.fishingEndMinutes` (5, now 3, see AF12) without a catch or a cast. The clock runs while the bobber is out (30 s idle rule as for mining). Catches of the minute before a fishing session starts are carried into it
- AF8. Catch lines (`fishing/FishingText`): exact sea creature spawn messages (6 lava ones seen in capture-20261122-110651, the rest the usual wording, unconfirmed); any other "DOUBLE HOOK!" line counts as an unknown sea creature; TROPHY FISH, GOOD/GREAT/OUTSTANDING CATCH and RARE DROP by pattern. Casts are counted from the bobber appearing
- AF9. Fishing items' ids, names and NPC prices were checked against Hypixel's public `resources/skyblock/items` and Bazaar endpoints (Raw Cod is `RAW_FISH`, Tropical Fish `RAW_FISH:2`, Thunder Fragment `THUNDER_SHARDS`, Silver/Gold/Diamond Magmafish 80/6,400/512,000 Magmafish by price ratio). Items not on the list (trophy fish, armour drops) are not valued, as before
- AF10. Website: migration 7 adds `sessions.activity` (NULL = mining) and `activity_data` (the activity's own part as JSON). Filter `activity` on every endpoint that takes the shared filter; other activities use their label as the method so they never mix into mining methods or the upgrade baseline. The menu's activity switch defaults to Mining; Efficiency, Mining Fiesta and Upgrades are hidden for other activities. In the mod's own dashboard, history and averages use mining sessions only
- AF11. Mod 2.23.1 (Tige's question of 2026-11-22): a warp or island change (Hypixel's JOIN) ends fishing at once, and inside a mining area fishing only wins while the bobber was out in the last 30 s. Before, fishing lasted up to 5 min after the last catch, so mining right after warping to the Hollows was not counted
- AF12. Mod 2.23.2 (Tige's choice of 2026-11-22): fishing, and the Fishing HUD, end after 3 minutes without a catch or cast (`fishingEndMinutes` default 3; configs saved by 2.23.0/2.23.1 with 5 are moved to 3 once, via configVersion 3)

## Mining heatmap of your routes (mod 2.24.0, app 1.18.0, 2026-11-22)

- HM1. Crystal Hollows lobbies are generated differently, so square maps are per session (and per lobby within a session); only zone and 10-block height bands are compared across sessions. Tige chose this on 2026-11-22.
- HM2. Source is the existing read-only block hook: only blocks `BlockWatch` already counts as the player's own breaks. Nothing is drawn in the world and nothing is sent.
- HM3. Session field `heatmap` (formatVersion 1): `cellSize` 4, `bandSize` 10, `zones` list, `blockTotals`, `lobbies[{lobby, area, cells[[x, z, avgY, zoneIndex, {block: n}]]}]`, `bands[[zoneIndex, bandY, block, n]]`, optional `route{name, points}`. Squares capped at 4,000 per session; extra blocks still count in bands and in `blocksNotMapped`. Add-only; older versions and the lifetime file are untouched.
- HM4. Zone = the sidebar location line (symbol "⏣" or a private-use glyph, then the name); lobby = the date line's server name ("11/14/26 m20BC"). Read every 20 ticks in `LocationService`.
- HM5. Coins per square are estimates (website, `services/heatmap.ts`): each material's session coins divided evenly over the blocks that drop it (`materialOfBlock`, e.g. stone -> Hard Stone, coloured glass -> gemstones). Coins of materials with no seen blocks are reported as not placed, never guessed.
- HM6. Website only (no in-game map), per Tige's defaults. Heat colour is a single-hue blue ramp on a log scale.

## 3.0.0 look (Tige's request of 2026-11-22)

- UI1: Visual style only taken from Tige's references (from a paid macro client); none of its features, names or art. Amber accent kept (colour changer later).
- UI2: No custom shaders or Vulkan-specific code. Mods draw through Mojang's backend-neutral render layer; rounded shapes are flat fills at screen resolution with cached anti-aliased corner masks (`CornerMask`). Tige accepted this pushback.
- UI3: Smooth font on by default everywhere (Tige's choice, against the suggestion of HUD default off); Minecraft font is a setting. The game draws glyphs with nearest filtering, so each weight/size exists at sharpness 1 to 8 and text picks the one matching GUI scale x HUD scale. Fonts must be TrueType (glyf); CFF .otf fails to load.
- UI4: Card HUD default, Classic (2.x text) kept as `hudStyle: CLASSIC`.
- UI5: Sidebar grouped Tracking / Insights / Tools / You. No profile footer; Account page instead (Tige, to be expanded).
- UI6: SB level from the tab list every 5 s on SkyBlock; skill average read when a menu item named "...Skills" shows "N Skill Avg" in its lore. Nothing opened or sent. Stored per profile in config `account`.
- UI7: Search covers settings (label + description) and page names only; more settings are planned.
- UI9 (3.0.1, 2026-11-22, Tige reported 3.0.0 laggy): `GuiRenderState.addGuiElement` checks each new element for overlap with the earlier ones, so the 3.0.0 per-pixel fills (rounded corners, shadows, sparkline columns, pie rows) cost 77 ms per frame in the test client. Shapes now draw as nine-slice textures painted once (`gui/Baked`), graphs and pies as one cached texture each (LRU of 24, repainted only when the data changes, pie shares rounded to 0.1%). Dashboard extract 77 ms -> about 1 ms, HUD about 0.5 ms; visuals unchanged.
- UI10 (3.18.1, 2026-11-27, Tige reported HARD STONE/HR overlapping TIME): the tracker card's stat row measures each column's label (small) and value (normal) and gives each column its own width plus an equal share of the spare room; equal columns are kept when every column fits in one. If the row is wider than the card even at content size, two-word labels first drop to their last word (HARD STONE/HR -> STONE/HR); if still too wide the widest columns are capped and their text cut with "…", never drawn over the next column. Full labels are used whenever they fit.
- UI11 (3.19.0, 2026-11-27, Tige asked for customizable HUD opacity): one global setting `hudOpacity` (percent, default 85 so old configs look the same). Card fill alpha = 255 x opacity; border, editor-hidden cards and the Classic box scale from their designed alphas by opacity/85, clamped to 0..255. Text and divider lines are not faded so a see-through HUD stays readable. Tige chose this global, background-only option over per-card or text-fading on 2026-11-27.
- UI8: Version 3.0.0. Config fields added only (`smoothFont`, `hudStyle`, `account`); lifetime and session files untouched.

## Missing accessories finder (mod 3.1.0, app 1.19.0, 2026-11-22)

Tige's request and answers of 2026-11-22 (plan in `ACCESSORIES_PLAN.md`): AH lowest BIN prices, coins per MP sort, next tier by default with a max tier switch, daily list download with a bundled copy, website page too.

- AC1. Accessory list, rarity, soulbound flag and "how to get it" text come from Hypixel's public `api.hypixel.net/v2/resources/skyblock/items` (no key, no player data). Upgrade families (`talisman_upgrades`) and discontinued accessories (`ignored_talisman`) come from the NotEnoughUpdates repo's `constants/misc.json` (MIT; licence text bundled as `NEU-REPO-MIT.txt`). A trimmed copy is bundled (`coaltracker/accessory-catalog.json`, made by trimming both files to accessories); the mod downloads a fresh one in the background at most once a day, when the Accessories page opens or the bag is read, and saves it as `accessory-catalog.json` in its data folder (with rendered `how` and `mp` per item, for the website).
- AC2. What the player owns: the Accessory Bag menu, read while the player has it open ("(1/6) Accessory Bag", seen in capture-20261122-153438). Every page is stored separately per SkyBlock profile in `accessories.json`; pages beyond the current page count are dropped. Nothing is opened, clicked or sent.
- AC3. Accessories are not Bazaar products (0 of 404 active ones), so the price is the lowest Auction House BIN from the existing on-demand `AuctionPrices` read (re-read when the Accessories page opens and the last read is over an hour old). Soulbound ones have no price; "soulbound counts as free" prices them at 0.
- AC4. An accessory is covered when it or a higher tier of its family is owned. Next tier: per family, the lowest uncovered tier. Max tier only: each family's top tier(s) when not owned. MP gained = row MP minus the best owned tier's MP.
- AC5. Magical Power by rarity: Common/Special 3, Uncommon/Very Special 5, Rare 8, Epic 12, Legendary 16, Mythic/Divine 22; Hegemony Artifact counts twice, Rift Prism 11. Hypixel's list leaves `tier` out for Common items, so a missing tier is Common. Recombobulated rarity is not read (base rarity).
- AC6. Order: priced (by the chosen sort), then no AH listing, then soulbound; with coins per MP, rows without an MP gain come after the priced ones. Ties by name. The website's `services/accessories.ts` mirrors `MissingList`; both are checked against `accessories-golden.json`.
- AC7. Obtainment tokens rendered as plain words (`{npc:x}`, `{zone:x}`, `{item:ID}`, `{slayer:x}`, `%%colour%%`). A recipe token that names the accessory itself reads "a collection, skill or slayer reward"; requirements are added as "Needs Sven Slayer 5".
- AC8. Sidebar: with twelve pages the page list shrinks its rows (to 10 px) on short windows and hides the status pill when it still does not fit.
- AC9 (3.1.1 / app 1.19.1, Tige's request of 2026-11-22): Owned / total count families, so all tiers of one accessory count once (8 owned of 158 families, not of 404 items). "Missing" counts families with a missing row.
- AC10 (3.1.1): Recombobulate rows. The bag reader marks an item recombobulated when its custom data has `rarity_upgrades` > 0, or its lore rarity line ("a LEGENDARY ACCESSORY a") is one step above its normal rarity; saved per page as the add-only `recombed` list. For each family the best owned tier, when not recombobulated and allowed (`can_recombobulate` not false), gets a row "Recomb <name>" priced at the Recombobulator 3000's Bazaar instant-buy price, gaining the MP of one rarity step. A recombobulated owned tier counts at its raised rarity for the MP gain of the next tier. Switch "Recombobulator upgrades" (on by default).
- AC11 (3.1.1): pre-existing `LifetimeStoreTest.switchingBackBeforeTheWriteLandsReadsTheNewestTotals` raced its queued file write against JUnit deleting the temp folder; the test now waits for the IO thread.

## Break Ticks page (mod 3.2.0, app 1.20.0, 2026-11-22)

Tige's request of 2026-11-22: break ticks of every common mining block at the player's speed, with block-specific HotM speed and Flow State. Answers: Flow State at max stacks only, no Mining Speed Boost column, website snapshot plus a speed box, full version with HotM perks.

- BT1. Block strengths from SkyHanni-REPO `constants/Mining.json` (`block_strengths`, read 2026-11-22); they match the wiki values the upgrade calculator already used. Groups: Gemstones, Dwarven Metals, Ores, Pure ores, Stone and others (41 blocks). Pure Quartz is left out (no strength listed).
- BT2. Ticks: instant at 60x strength (30x for plain blocks: Hard Stone, Stone, Cobblestone, End Stone, Netherrack); 4 ticks from ceil(20/3 x strength) (soft cap); otherwise round(30 x strength / speed), never below 4. "Next tick" = lowest speed giving one tick less.
- BT3. Gemstones now count as 60x for instant mining (were 30x in the upgrade calculator), matching SkyHanni's categories. `BlockStrength` / `upgrade.ts` gem rows changed to `ore: true`; `UpgradeMath.ticks` now calls `BreakTicks.ticks` (adds the soft cap). No effect below ~138k speed.
- BT4. Mining Speed comes from the tab list Stats widget only while a tool with "Breaking Power" in its lore has been held for 4 s, no pickaxe ability is running and no counted block broke in the last 10 s. This keeps Flow State streaks and Mining Speed Boost out of the number whether or not the tab list includes them.
- BT5. Professional (+50 + 5/level on gemstones, max +750) and Strong Arm (+5/level on all Dwarven Metals: Mithril, Titanium, Umber, Tungsten, Glacite; max +500) are read from the Heart of the Mountain menu when the player opens it: the "+N Mining Speed" in the lore wins, else the level and these formulas (from SkyHanni's HotmData). A disabled perk counts 0. The lore format is not yet confirmed from a capture; every reading goes to the debug capture.
- BT6. Assumption to confirm: the tab list speed does not already include Professional / Strong Arm (they only apply while breaking those blocks).
- BT7. Flow State: ultimate enchantment `ultimate_flowstate` on the held tool; +1 speed per level per block of the streak up to 200 blocks (streak ends 10 s after the last block), so max = 200 x level. Shown at max only (Tige). Front Loaded, Goblin pet and Mining Speed Boost are not added.
- BT8. Readings are stored per SkyBlock profile in the config (`AccountSnapshot.tickSpeed`, `professional*`, `strongArm*`, `hotmAt`, `flowState*`, add-only) and written to `break-ticks.json` in the mod data folder for the website, which can override any of them with typed numbers.

## Sack value (mod 3.3.0, 2026-11-23)

Tige's pick of idea E7 on 2026-11-23. Plan sent in the thread "Add sack value display"; built on the recommended plan while Tige's answers on gemstone sacks and a website page were pending.

- SV1. Read only while the player has a sack menu open (title ending " Sack", not "Sack of Sacks"; sizes stripped, so "Large Mining Sack" is "Mining Sack"). Format confirmed by capture-20261122-215241: item slots carry their SkyBlock id and a "Stored: 889,683/895.9k" lore line; the Gemstones Sack has one slot per gem type with " Rough: N (..)", " Flawed: N (..)", " Fine: N (..)" lines (the bracket is rough-equivalents, not coins), read per tier as ROUGH_/FLAWED_/FINE_<TYPE>_GEM. Nothing is opened, clicked or sent.
- SV2. The last reading of every sack is stored per SkyBlock profile in `sacks.json` (amounts only, `readAt`). Values are worked out at today's prices whenever shown.
- SV3. Prices: tracked materials use the mod's own valuation and selling setting (so Hard Stone stays Concentrated Stone/Silex). Other items: Bazaar price for the chosen method after tax, or the NPC price, whichever is higher; NPC method = NPC only. Items with neither are listed as "no price" and count 0.
- SV4 (3.110.0, 2026-12-06) Ping no longer comes from our tab-list latency: Hypixel sets it at join and does not update it, so Tige saw a wrong ping. Options offered: time block-action acks (no sending, only while mining) or a vanilla ping request; Tige chose the ping request. Every 5 s, only while the Server card is on and shows on SkyBlock, the mod sends `ServerboundPingRequestPacket` (the packet F3's ping graph sends). Vanilla's `PingDebugMonitor` times the pong into the F3 ping log; the card reads the newest entry, so no mixin is needed. The log is reset on a new connection; "–" until the first answer.
- SV4. NPC prices and a name-to-id fallback come from Hypixel's public items resource, saved trimmed as `item-index.json`, downloaded at most once a day and only after a sack menu is opened.
- SV5. Panel: drawn top-left beside the open sack menu (Fabric `ScreenEvents.afterExtract`), text built on the tick; sack total, top 8 items by value, overall value of all sacks read. Switch `Config.sackPanel` (on). Dashboard page "Sacks" (You group): totals, per-sack table with items on click, Forget button.

## Route waypoints in the Skyblocker style (mod 3.4.0, 2026-11-23)

Tige's request of 2026-11-22 in the thread "Revamp route waypoints". Plan and four questions sent first; Tige's answers: build routes from the looked-at block plus Coleweight clipboard import/export and coordinate editing in the menu; through walls by default; keys `]` / `[`; separate saved waypoints are their own group, not part of a route.

- RW1. A route is an ordered list of blocks. Walk recording (a point every 4 blocks) is removed: its points were foot positions and, with 4-block spacing and a 4-block reach, would skip every step. Old routes keep loading with their statistics (routes.json format unchanged).
- RW2. Drawing uses the game's own gizmos (`Gizmos.cuboid`, `line`, `billboardText`) inside `LevelRenderer.collectPerFrameRenderThreadGizmos()` from Fabric `LevelRenderEvents.BEFORE_GIZMOS`. Through walls = `setAlwaysOnTop()`. No shaders or custom pipelines. Purely visual; nothing is sent, the player and camera are never moved.
- RW3. Shown: current + N before + M after (defaults 1 and 1, Tige's "last, current, next"), each once on short loops. Colours: previous red, current green, next yellow, saved waypoints aqua, line = current colour by default; all cycle through 9 colours.
- RW4. Advance: when the player's eyes are within `waypointReach` (default 4) of the middle of the current block, at most one step per tick. After the last waypoint it goes to the first and counts a lap. Manual next / previous / make current never count a lap and disarm auto-advance until the player has been out of reach once, so stepping back to a waypoint you stand at does not jump on again.
- RW5. Add key (unbound by default) and `/coaltracker route add`: client-side ray up to 30 blocks (`player.pick`, no packets) to the looked-at block; appended to the followed route, or removed if already in it; no route followed = a new route is made and followed. The page's Add waypoint inserts after the selected waypoint, using the looked-at block or else the block under the player.
- RW6. Coleweight format `[{"x","y","z","r","g","b","options":{"name":N}}]`: import sorts by numeric names (else list order), floors coordinates, refuses anything else; export names waypoints 1..n in route order, green.
- RW7. Coordinates (and names of saved waypoints / route names) are typed in `gui/CoordsEditScreen`, a small vanilla form opened from the dashboard that returns to it.
- RW8. Dashboard Buttons rows now wrap onto more lines when wider than the panel (all pages).
- RW9 (3.4.1, Tige 2026-11-23). Beacon beams per waypoint set: `Route.beacon` (off; old files load off) and `Config.waypointBeaconSaved` (on, the saved-waypoints group, which Tige mainly wants it for). Drawn as two see-through gizmo columns in the waypoint colour from the block to y 320, through walls with the rest.


## Treasure chest loot (M11, mod 3.5.0, 2026-11-23)

| ID | Decision | Why |
| --- | --- | --- |
| TC1 | Rewards read from the chat block "▬" / "  CHEST LOCKPICKED" / "  REWARDS" / indented reward lines / "▬", leading spaces kept, for at most 3 s after "CHEST LOCKPICKED" | Format confirmed in capture-20261123-104643 (11 chests); each line is its own message |
| TC2 | Powder stays powder (Gemstone, Mithril, Glacite per hour and per chest), never turned into coins | Tige's choice 2026-11-23 |
| TC3 | Chest items that are tracked mining materials (gemstones) are shown but flagged "in tracker" and not added to chest loot coins | They already reach the tracker through sacks; no double counting |
| TC4 | Chest loot coins are their own line (HUD, Treasure Chests page, Profit page) plus "mining + chest loot per hour"; Stats.coins and the lifetime file are untouched | Keeps lifetime meaning unchanged (rule 1) |
| TC5 | Prices: Sacks.price (tracked materials' setting, else Bazaar after tax or NPC), else cached AH lowest BIN; names to ids via the item index, with fallbacks "X Essence" -> ESSENCE_X, "Rough Ruby Gemstone" -> ROUGH_RUBY_GEM, else NAME_IN_CAPS | Reuses 3.3.0 pricing; no new network sources |
| TC6 | "SERENDIPITOUS! ..." lines are counted as Crystal Serendipity doubles; the listed amounts are taken as what was received | Open: not yet confirmed whether the listed amounts are before or after doubling |

## Sky Mall and mining event log (M2, mod 3.6.0, app 1.21.0, 2026-11-23)

Plan and capture findings: `EVENT_LOG_PLAN.md`. Capture: `captures/capture-20261123-164226.log`.

| ID | Decision | Why |
| --- | --- | --- |
| EV1 | Log and compare only: averages, goal ETAs, recap "vs average" and the Upgrades baseline are unchanged | Tige's choice (option A) 2026-11-23; Sky Mall changes every 20 min so excluding buffed time would drop about half the data |
| EV2 | Events from the chat banner "<NAME> STARTED!/ENDED!" confirmed by the "Passive Active Event" line within 2 s; any name is accepted (Dwarven Mines events too) | Format confirmed in 4 captures |
| EV3 | Events belong to a lobby: JOIN (every warp) closes open events with endSeen=false; an ENDED with no seen start begins at the last JOIN (startSeen=false). No guessing of durations | No tab-list widget shows mining events (capture of 2026-11-23) |
| EV4 | Sky Mall: one buff per SkyBlock day (epoch 1560275700000 ms, 20 min days; matched the capture's "New day!" to 1.7 s). Buff read from "New buff: ..." chat if present, else from the /hotm Sky Mall item lore "Your Current Effect" whenever the menu is open; a reading labels its whole day. Days with no reading are "unknown" | Chat in Tige's capture only said "New day! Your Sky Mall buff changed!" without the buff |
| EV5 | Global log (last 300 events / 300 days) cut to each session's window when saved, as add-only part `events` `{v, skyMall:[{start,end,buff?,key,source}], events:[{name,start,end,startSeen,endSeen,nearbyAvg?}]}` | Covers events that started before the session |
| EV6 | While an event is open the sidebar "Nearby Players" is sampled every 10 s and stored as `nearbyAvg` | Better Together scales with players in the zone |
| EV7 | Session samples get an add-only wall time `w` (when activeMs last moved) so the website can cut coins and mining time out of any wall-time stretch | Samples were keyed by active time only |
| EV8 | No HUD (SkyHanni shows these live). Mod: recap line "Buffs ..." and a "Buffs and events" table on the Overview (live) and in the history recap card. Website: session card with lanes + table, page "Buffs & events" comparing coins/hr per Sky Mall buff (vs other known days) and per event (vs rest of the same sessions), verdict only with 2 h+ mining on both sides | Tige: the goal is looking back at what buffs a session had |
| In-game check by Tige | Waiting |

## Dailies checklist (G20, mod 3.7.0, 2026-11-24)

Tige's picks 2026-11-24: first daily commissions, forge slots, faction quests, Experimentation Table; chat reminder + HUD card; no website page; does not use SkyHanni /shtodos. Package `dailies` (`DailyText`, `DailyBook`, `Dailies`), file `config/coaltracker/dailies.json`, dashboard page Dailies, HUD element `dailies`, command `/coaltracker dailies`.

| ID | Decision | Why |
| --- | --- | --- |
| DL1 | Day = Hypixel day, midnight America/New_York (11 PM Chicago) | HotM "Daily Grind" lore "Resets in: 6h 17m" at 16:42:58 Chicago (capture-20261123-164226) |
| DL2 | First daily commission per island (Crystal Hollows / Dwarven Mines / Glacite Tunnels, from the powder type) read from the "Commissions" menu while open: a reward line with "(Daily Bonus)" or "(Daily Grind HOTM Bonus)" = open, rewards without one = done | Lore confirmed in capture-20261123-164226; the Commissions tab widget is not on Tige's tab list; no chat text for claiming captured |
| DL3 | Forge from the tab list "Forges:" widget: "N) EMPTY", "N) Item: Ready!", "N) Item: <time>" (time format assumed). Done = no empty or ready slot; end times kept so a slot turns ready without a new reading | Empty/Ready confirmed in captures; working-slot text not yet captured |
| DL4 | Faction quests from the Crimson Isle tab list "Daily Quests:" widget: open = lines starting "✖ "; done when the widget shows none (✔ format assumed) | ✖ lines confirmed in capture-20261122-110651 / -215241 |
| DL5 | Experimentation Table ticked by hand (dashboard row click) until a capture shows its text; capture menu filter now includes experiment/superpairs/chronomatron/ultrasequencer/quest | Never invent patterns |
| DL6 | Any row can be ticked/unticked by hand for today; marks per profile, only valid on their day. dailies.json is new and separate (lifetime file untouched) | Simple fallback for missed readings |
| DL7 | HUD card lists open items only (one line when all done), shown anywhere on SkyBlock by default (`Config.dailiesEverywhere`, toggle) because dailies are on other islands; chat reminder 10 s after joining and at the reset (`Config.dailiesReminder`); items can be switched off (`Config.dailiesOff`) | Tige asked for HUD card + chat reminder |
| DL8 | 3.39.0: with "everywhere on SkyBlock" off, the Dailies HUD card shows only on the private island (tab "Area: Private Island"), no longer in mining areas; on still shows it everywhere. Garden does not count. `HudManager.dailiesInScope` | Tige asked 2026-11-30 |
| In-game check by Tige | Waiting |


## Trophy fish and fishing luck (3.8.0, 2026-11-25)

- TF1: Own file `fishing-book.json`, per profile, add-only with unknown fields kept. The lifetime file is untouched.
- TF2: Trophy counts = Odger's menu when opened (absolute), plus chat catches in between (same model as collections). A "new tier" notice only after Odger was read once.
- TF3: Odger lore wording taken from SkyHanni's published patterns (facts only, own code). Unconfirmed until a capture shows it; the capture tool now dumps "Trophy Fish" menus.
- TF4: "Since last" for creatures and drops counts sea creatures (a double hook counts 2), because every sea creature prints a chat line and plain catches do not (Tige agreed).
- TF5: Luck is compared with the player's own lifetime average, not wiki odds, which depend on Sea Creature Chance, bait, area and events (Tige agreed).
- TF6: HUD line off by default (Tige's choice); mod only, no website pages for now.

## Real drop-down menus (3.9.0, 2026-11-25)

| ID | Decision | Why |
| --- | --- | --- |
| DD1 | `Row.Cycle(label, value, next)` replaced by `Row.Dropdown(label, options, selected, choose(index))`; one widget for all 15 choice controls | Tige: controls looked like drop-downs but cycled on click |
| DD2 | Click opens a list under the control (above when there is more room), right-aligned, chosen option ticked in amber, at most 10 rows with wheel scrolling; Esc or any click outside closes it without changing anything | Usual drop-down behaviour; a stray click never changes a setting |
| DD3 | Rows are not rebuilt while a list is open (the twice-a-second refresh waits), so the list and its item stay stable; option text is fitted once when it opens (no per-frame strings) | Rule 5 |
| DD4 | Waypoint colour lists show "Same as current" first where allowed; a hand-typed colour outside the list stays as its own option | Keep config values intact |

## Event calendar and reminders (G2, mod 3.10.0, app 1.22.0, 2026-11-26)

| # | Decision | Why |
| --- | --- | --- |
| EC1 | Every time comes from the SkyBlock clock (epoch 1560275700000, 20 min days, 372-day years; same as EV4); no API, no outside calendar (Skyblocker's hysky.de calendar not used) | Project rule against API polling; the clock is exact |
| EC2 | Event list and dates from the Hypixel SkyBlock Wiki "Events" page (read 2026-11-26): DA every 3 days at real :55 (5 min shown), Jacob every 3 days at :15 (20 min), Cult on the 7th/14th/21st/28th from 00:00 to 06:00, Starlyn every day, yearly events by month and day. Year of the Pig / Seal / Witch skipped (12-year cycle, start year unknown) | Wiki is the usual source; checked in tests |
| EC3 | Mayor events count only for the term the tab list showed that mayor or minister in (term starts Late Spring 27); never into the next term. Unknown mayor = listed with "?" so the player still sees the date. Whole-term events (Fiesta, Mythological Ritual, Carnival) are listed but have no reminder | A perk only exists while that mayor is in office |
| EC4 | Jacob crops: Tige's captures had no Jacob or Calendar text, so readers are loose (a "Jacob's ... Contest" line, then crop names on the next six lines, optional "in 12m 30s"); menu items need a date or a time or they are ignored, so past contests in Jacob's menu cannot be misfiled. Check against a capture | No real text yet |
| EC5 | Reminders: Tige chose chat only (no sound, no title), every event can be switched on with its own time (`Config.eventLeads`, minutes, missing = off); fires once per occurrence, including when joining inside the lead time; only on SkyBlock. Fired list saved in event-calendar.json so a restart does not repeat it | Tige's answers of 2026-11-26 |
| EC6 | event-calendar.json (mod data folder, formatVersion 1): Jacob crops by SkyBlock day, the office reading, the reminder settings and the fired list. The website merges files from all PCs: crops add up, newest office and newest reminders win | Website page Tige asked for; two PCs through Syncthing |
| EC7 | No HUD card yet | Tige did not answer that question |


## Buff expiry notices and Booster Cookie warning (3.11.0, idea G6, Tige 2026-11-26)

| ID | Decision | Why |
| --- | --- | --- |
| BF1 | Booster Cookie and God Potion are read from the tab list footer ("Cookie Buff" section, "You have a God Potion active! ..."), every 2 s on SkyBlock. The footer is the vanilla `PlayerTabOverlay.footer` field, read by reflection: no Mixin, nothing sent | Read-only, no second Mixin (CLAUDE.md rule). Exact footer wording not captured yet: readers are loose and `/coaltracker debug` now logs the footer |
| BF2 | Big red text near the top middle ("NO BOOSTER COOKIE ACTIVE", "BOOSTER COOKIE: 42M 0S LEFT", "BOOSTER COOKIE RAN OUT") while not active or under 1 hour left, everywhere on SkyBlock; hidden while any menu or chat is open; no snooze, no per-profile switch, only `cookiePopup` | Tige's answers 1 to 4 |
| BF3 | "Not active" needs two footer readings in a row; no reading = no warning | No false alarm while the footer loads |
| BF4 | Cookie chat line every hour once it has `cookieChatLeadHours` (24) or less left, plus once when it runs out | Tige's answer 4 |
| BF5 | God Potion: chat once at `godPotionLeadMinutes` (60) left and once when it ends | Tige accepted the suggested 1 hour |
| BF6 | Filet O' Fortune (+20 Mining Fortune, 1 h, Brynmor) read from any tab list / footer line naming it, and from the Active Effects menu the player opens (a one-page menu without it = not active). Chat warning every 10 min while the mining clock runs without it (after 20 s of mining); on-screen countdown for its last 5 s | Tige's answer 5. Timers keep the earliest end the readings allow so warnings come early, never late; "~" marks a minutes-only reading |
| BF7 | Timers are not saved to disk; they are read again after joining | Footer arrives within seconds |


## Skill sections in the dashboard (mod 3.12.0, Tige's request of 2026-11-26)

- SK1: Sidebar groups are skills: General, Mining, Fishing (`Pages.Group`), replacing Tracking / Insights / Tools / You. Page enum order = sidebar order; keep each section's pages together (unit test).
- SK2: A switch under the logo picks All / Mining / Fishing (`Config.menuSkill`, "ALL" default). General pages always show; a skill's pages show under All or that skill. Unknown values read as All.
- SK3: Utilities split: buffs + price alerts moved to the General page "Buffs & Alerts" (`Page.BUFFS`); the rest stays as "Mining Tools" (`Page.UTILITIES`, id unchanged). Settings split: Tracking + Efficiency analyzer moved to "Mining Settings" (`Page.MINING_SETTINGS`). Search covers both settings pages.
- SK4: HUD element switches on Settings are grouped by skill (`Pages.hudSkill`) and follow the switch. HUD behaviour itself unchanged (it already follows the detected activity).
- SK5: Session History and Analytics sit under Mining because they only read mining sessions. Commands and the website (already has an Activity switch) unchanged by Tige's answer ("mostly the mod menu"). The sidebar scrolls with the mouse wheel when the All view is taller than the window.
- SK6 (3.13.0, Tige 2026-11-26): every skill has its own history and analytics (Mining History / Mining Analytics, Fishing History / Fishing Analytics), so a low-earning skill never lowers another skill's coins/hr. `History.sessionsOf(Activity)`; `SessionSummary.fishing(key)` reads the session's "fishing" part. The General page Account History lists every skill side by side, each with its own coins/hr, plus an All skills row shown only there.

## Foraging tracker (S5, mod 3.14.0, app 1.23.0, 2026-11-26)

| # | Decision | Why |
| --- | --- | --- |
| FO1 | Foraging is detected by tree blocks the player breaks (existing read-only block hook, same 8-block reach and attack check as mining), only on the foraging islands; one log starts it, 3 min without one ends it; a warp alone does not | Tige's answers of 2026-11-26 |
| FO2 | Islands are matched on the tab list "Area:" value. The capture shows "Moonglade Marsh" on Galatea and "Torrhus Canyon"; "Galatea" is kept in the default list too. Editable in config (`foragingAreas`) | Capture 2026-11-26 |
| FO3 | In a mining area, foraging wins only while a tree block was broken in the last 30 s (like fishing's 30 s cast window). If fishing and foraging are both "on", the one done most recently wins | Never steal a mining session |
| FO4 | Tree gift items arrive through the sacks ([Sacks] showed +6 Tender Wood for two gifts of x3), so gift rewards are stats only and never added to the item counts. Whispers and Forest Essence are currencies, not coins | No double counting |
| FO5 | Session file gets a "foraging" part (blocks, trees, averagePercent, whispers, byTree, giftRewards, bonusDrops, creatures); lifetime totals go to `byActivity.foraging`; top-level lifetime stays mining | Lifetime rule 1 |
| FO6 | Skill switch labels shortened to All / Mine / Fish / Forage so four fit in the 118 px sidebar | Space |
| FO7 | Older mod versions read the unknown activity "foraging" as mining (`Activity.of`), so old jars must not run alongside | Install replaces the old jar |

## Compare skills (A10, mod 3.15.0, app 1.24.0, 2026-11-26)

| # | Decision | Why |
| --- | --- | --- |
| SC1 | Its own page (mod: General "Compare Skills"; website: "Compare skills"), not an extension of Account History | Tige's answer |
| SC2 | Periods: this week (Monday 00:00 local), this month, this year, all time; a session counts in the period it started in; "Change" is coins/hr against the period before | Tige's answer |
| SC3 | Each skill only uses its own sessions; no blended rate on this page. Under 30 min in the period = grey and never "best"; best session needs 15 min active | Skills never mixed (SK6); stop flukes |
| SC4 | Own rate: mining = coal/hr (COAL units), fishing = sea creatures/hr, foraging = logs/hr (foraging part `blocks`) | One headline number per skill |
| SC5 | Mod reads every session file (History keeps only 200) in `CompareHistory`, on the IO thread, re-reading a file only when its time or size changed | Year / all time need everything; rule 4 |
| SC6 | Coins, not profit (expenses ignored), same as Account History | Consistent with the mod pages |
| SC7 | No XP/hr, no HUD | Tige's answers |

## Collection goals for any collection (S9, mod 3.16.0, app 1.25.0, 2026-11-26)

| # | Decision | Why |
| --- | --- | --- |
| CG1 | Every collection Hypixel lists (public collections resource, 90 in 6 skills) is offered; the list, tiers and item forms are bundled in the jar, not downloaded at run time. Forms come from NEU repo recipes with one ingredient, limited to Bazaar items and 9-blocks, minus a few crafted items (Enchanted Bread, talismans, armour...) | Tige: every collection, any available; no extra network |
| CG2 | Collections fed by tracked materials (coal, gems, fishing/foraging items...) keep the session-based rate (last 10 sessions). Every other collection gets the new pickup counter, so nothing is counted twice and existing goals behave as before | Preserve working behaviour |
| CG3 | The counter runs anywhere on SkyBlock except Catacombs/Kuudra, with the tracker's rules: inventory gains only with no menu open, sack lines, deposit/withdraw matching, compaction cancels | Tige: track items coming in like coal |
| CG4 | Per hour = units / time spent collecting (gains less than 60 s apart) over the last 10 days that collected it; per day = last 14 calendar days (or since counting began). Time left in hours of collecting, date from per day | Tige: per day and hour |
| CG5 | Readings store `counterAt` (counter total at the reading); current = own share + counter now − counterAt. Older readings without it count everything the counter has | No double counting |
| CG6 | Skill overview menus give rounded own shares ("8.6M"): saved as `approx` readings only when the estimate is outside the rounding band; shown with "~" and "open the item's own menu for the exact number" | Tige: yes, with a warning |
| CG7 | Readings and goals use Hypixel's collection ids, matched by the menu title name (the Lapis menu's item id is plain INK_SACK, which is Ink Sac's id). Old Lapis readings/goals move to INK_SACK:4 once | Two collections shared a key |
| CG8 | Website reads the counter from collections.json; collection goals set in game show progress there | Tige: website too |

## Wrong gear warning (G21, 2026-11-27)

- WG1: Tige chose both: saved gear per skill when saved, automatic rule otherwise. "Loadouts" taken as the mod's own saved sets, not Hypixel's Wardrobe menu (reading the wardrobe would need it opened and gives no skill link).
- WG2: Check everything known: armor, pet, equipment (last /equipment reading, per profile), held tool. Unknown slots are never a warning.
- WG3: Warn on the first action of the skill, not on warp. The tool is only checked on the session's first check, so travel items held mid-session do not warn.
- WG4: Chat line + short on-screen title (Config.gearWarnTitle), notify sound if on. Each problem warned once per session and skill; a new wrong piece warns again.
- WG5: Up to 5 saved sets per skill per profile (CH Divan vs Glacite mineral armor); the closest set is compared.
- WG6: Automatic rule only flags items whose lore stats boost another skill and not this one; combat gear and unlisted pets never warn.


## Feature health page (G16, 2026-11-27)

- FH1. One registry (`health/Health`) that readers call on a match (`hit`), on an exception (`error`) and on text of their kind they could not read (`odd`). Ids live in `health/Readers` and are saved: never rename one, only add. `HealthTest.everyReportedIdIsInTheCatalog` fails a build when a call uses an id the catalog lacks.
- FH2. "Seen" proves the reader matched real Hypixel text, not that its numbers are right. Count = number of reads (tab and menu readers count every re-read), not events.
- FH3. Reader calls from `CoalTrackerClient` are wrapped in `Health.guard`, so one throwing reader is recorded and skipped instead of breaking the tick or the chat handler. Errors are attributed to the first id of that call group.
- FH4. Own file `feature-health.json`, saved at most once a minute and on quit; ids an older/newer jar doesn't know are kept as read. Per PC (not synced).
- FH5. Web fetch failures (Bazaar, auctions, Coleweight) count as "couldn't read", not errors, so being offline does not turn the page red. A Bazaar parse exception is an error.
- FH6. Report file goes to `coaltracker-debug/`, which Claude can read on both PCs; nothing is sent anywhere.

## Storage memory and search (G3, mod 3.20.0, 2026-11-27)

Tige's answers 2026-11-27: Ender Chest + backpacks + inventory + Personal Vault; search does not cover sacks or accessories; coin values yes; a search bar at the bottom of open backpack/storage menus instead of a chat command; highlight all matching slots; no website page. The reference image Tige mentioned never arrived.
- ST1. Read-only: copies only menus the player opened. No overlay that opens pages on click (that would be automatic menu interaction).
- ST2. Each slot keeps the game's own item JSON (`ItemStack.CODEC` with the level's registries) plus id/name/count/search text, so it draws and hovers exactly as in game; if that cannot be read back, the plain Minecraft item is drawn. Items only draw inside a world (item components bind on join).
- ST3. A row where every slot is filled and none has a SkyBlock id is menu chrome and is dropped; rows are re-numbered without it.
- ST4. Search = every typed word appears in name, SkyBlock id (as words), or an enchanted book's first lore lines. Case-insensitive.
- ST5. The search bar is drawn by Fabric screen events; slot positions come from `leftPos`/`topPos` by reflection (Minecraft 26.2 keeps names), falling back to the vanilla centring maths. No new Mixin. While focused, every key is held back from the menu (stops hotbar-number swaps), and clicks on the bar are held back (a click outside the chest would drop the cursor item).
- ST6. The dashboard's top search box searches items while the Storage page is open, and settings everywhere else.
- ST7. `storage.json` per profile, written at most every 20 s and on menu close. Values at today's prices: Bazaar/NPC as for sacks, else last Auction House lowest BIN (button on the page reads it).

## Item list and recipes (mod 3.21.0, 2026-11-27)

Tige's answers 2026-11-27: build our own (Firmament is slow to update); recipes and uses; prices on hover and a price sort; every menu, toggleable; search names, lore and filters; Tige accepts Hypixel's resource pack.
- IL1. Data: NotEnoughUpdates-REPO (MIT) `items/*.json`. The mod asks `api.github.com/repos/NotEnoughUpdates/NotEnoughUpdates-REPO/commits/master` (Accept: sha) at most once a day and downloads `github.com/<repo>/archive/<sha>.zip` only when the commit changed; saved as `item-repo/neu-repo.zip` + `repo.json`, read straight from the zip. No bundled copy (size). Nothing about the player is sent.
- IL2. Base item: the `ItemModel:"minecraft:x"` in the repo's nbttag (about 99% have one); else the 1.8 `itemid`+`damage` through `LegacyItems`. Hypixel pack models (`hypixel_skyblock:...`) are set as `item_model` only while `ModelManager` has them (not `MissingItemModel`), so without the pack the base item shows.
- IL3. NPC and mob entries (`_NPC`, `_MONSTER`, ... or "(NPC)" names) are hidden from the list but their shops and drops feed recipes. Old top-level `recipe` grids are used only when `recipes` has no crafting entry.
- IL4. Drawn with Fabric screen events on every `AbstractContainerScreen` (as ST5), no Mixin. Clicks, scrolls and keys on the panel or recipe view are cancelled so they never reach the menu; the recipe view is a card over the menu (no screen change, so no container close).
- IL5. Prices only from data the mod already has (Bazaar, NPC, last AH lowest BIN); pets map to `PET:TYPE:RARITY`, books to `ENCHANTMENT_NAME_LVL`. Price sort: Bazaar instant-buy, else BIN, else NPC; unpriced last; re-sorted every 30 s.
- IL6. The wiki key opens only https links on hypixelskyblock.minecraft.wiki / wiki.hypixel.net, straight in the browser.
- IL7. Shown only on SkyBlock (plus dev previews with `-Dcoaltracker.itemRepoDir`). Search and page carry between menus. Ctrl+F goes to the storage search bar on storage menus (registered first), to the item list elsewhere.
- IL8 (3.21.1). Minecraft 26.2 draws tooltips in `extractDeferredElements` right after `extractRenderState`; Fabric `afterExtract` runs after that, so anything drawn there covers tooltips and tooltips set there never show. The list is drawn in `afterBackground`; only the recipe view uses `afterExtract`, drawing its tooltips directly (`nextStratum` + `GuiGraphicsExtractor.tooltip`).
- IL9 (3.21.3). Cosmetics toggle (`Config.itemListCosmetics`): `RepoItem.cosmetic` = type COSMETIC or DYE, or first lore lines "Furniture" / "... Cosmetic". Pet skins and island skins are COSMETIC; furniture is included because it is decoration only.

## Spotify now playing (mod 3.22.0, 2026-11-27)

Tige's answers 2026-11-27 (plan `SPOTIFY_PLAN.md`): Spotify Web API over the Windows media session; display only; everywhere or only picked islands; Spotify only; state icon; 1:23 / 3:45.
- SP1. Login: Authorization Code with PKCE, Tige's own developer app (Client ID only, never a secret). Redirect `http://127.0.0.1:43219/callback` served by a one-off JDK `HttpServer` on the loopback address, closed after the answer or 5 minutes. Scopes `user-read-currently-playing user-read-playback-state`.
- SP2. Stored: `config/coaltracker/spotify.json` (clientId, refreshToken, accountName), separate from coaltracker.json so the main config can be shared. Access token only in memory. Tokens never logged or shown.
- SP3. Reader: `GET /v1/me/player/currently-playing?additional_types=episode` on the `coaltracker-spotify` thread, only while the card could show (`Spotify.setWanted` from `HudManager.tick`). Every 2 s playing (and 0.3 s after the song should end), 4 s paused, 6 s nothing; 429 honours Retry-After; errors back off 5 s to 60 s; 401 refreshes; refresh 400/401 = logged out with a chat note; 403 = account not in the app's User Management.
- SP4. Progress moves locally between reads (`NowPlaying.progressAt`); the bar is computed at draw time, strings on the tick.
- SP5. Cover: smallest image at least 64 px, downloaded on the Spotify thread, centre-cropped, scaled to 64 x 64 with rounded corners (ImageIO, headless), one `DynamicTexture` reused (UI9).
- SP6. Islands: `Config.spotifyOnlyPickedIslands` + `spotifyIslands` (tab "Area:" names; "Outside SkyBlock" stands for anywhere else). A picked name matches the area exactly or its start before " " or "(". The master switch hides the card too.
- SP7. Nothing goes to Hypixel; no packets. Unrelated to the game connection.
- ST8 (3.23.0; first built as an uninstalled 3.21.0 on a stale tree). Storage preview over the real Storage menu: drawn in the menu's afterExtract on a new stratum with an opaque background; the menu's own slot tooltip is dropped by clearing `GuiGraphicsExtractor.deferredTooltip` (reflection). The menu stays open (replacing the screen would close it and send a close). All input to the menu is held back except Escape and the inventory key. - ST9. Click a page to open it: Tige chose this (NEU style) on 2026-11-27 over the view-only recommendation, knowing it relaxes the no-packets rule for this one case. One player left click on a card = one PICKUP click on that page's icon slot via `gameMode.handleContainerInput`, only on the player's press; nothing else is ever clicked for them. The item list panel hides while the preview covers the menu.
- ST10 (3.113.0, Tige's request of 2026-12-07). Storage pages sit in a fixed grid: the Storage menu preview fills left to right, row by row, in page order, and every card has one size, made for the tallest page shown (smaller backpacks sit at the top of their cell). The dashboard Storage page gives every card in a run of storage grids that same tallest height. Was a shortest-column stack, which left cards out of line.

## Rename to SkyCompanion (mod 3.24.0, 2026-11-27)

- RN1. Display name only. Tige asked to rename the mod; the id `coaltracker`, Java package `dev.tige.coaltracker`, `/coaltracker` command, jar name and every file name stay, because changing the id or file names would orphan saves (`coaltracker-lifetime.json` must stay compatible) and configs. `/skycompanion` added as a dashboard shortcut beside `/miningsuite`.

## Forge profit ledger (mod 3.25.0, app 1.26.0, 2026-11-28)

Tige's answers 2026-11-28 (plan `FORGE_LEDGER_PLAN.md`): forges regularly; ranking yes; buy order and instabuy, switchable; own mod menu section plus a website page.
- FL1. Source: the tab list "Forges:" widget only (already read every 2 s), per slot. EMPTY then an item = start (priced then, `startSeen`); item then EMPTY or another item = collect (priced then). A slot busy when first seen is logged with the start estimated from the recipe time minus the time left. No Forge menu reading, no clicks.
- FL2. Ready time: first "Ready!" reading, or the end time from the timer when that has already passed (so a forge collected hours later keeps its real slot time). Timer estimates move only when they change by over 2 minutes (the tab rounds).
- FL3. Names to ids: NEU repo items that have a forge recipe, by plain name (gemstone glyphs U+E000-U+F8FF stripped, trailing "xN" ignored). Unknown names stay unpriced (shown as "–"), never guessed.
- FL4. Prices: inputs at Bazaar buy order (= quick_status sellPrice) or instabuy (`Config.forgeBuy`), else AH lowest BIN; coins as listed. Output by the existing selling setting (instasell / sell offer / NPC), else lowest BIN, else NPC. An input with no price counts 0 and marks the cost incomplete (*). Costs and values are stored when they happen and never revalued.
- FL5. Time: repo `duration` (seconds) x (1 - Quick Forge %). Quick Forge from the HotM item lore "forge by N%." (capture-20261123-164226: level 20 = 30 %), 0 when DISABLED; `Config.forgeQuickPct`, default 30.
- FL6. Ranking: every repo forge recipe priced on both sides, by profit per slot-hour (or per forge). Recipes under 10 minutes (drill parts, 21 s after Quick Forge) are hidden by default because they rank in the billions per hour but need costly parts and thin AH markets.
- FL7. Storage: `config/coaltracker/forge-ledger.json`, per profile, add-only, history capped at 2,000 per profile, unknown profile fields kept. The ranking (top 200) is written every 10 minutes on SkyBlock for the website.
- FL8. Two PCs: each keeps its own ledger. The website merges them and counts a forge once when profile, slot and item match and ready times are within 30 minutes (keeping the copy that saw the start).
- FL9. Menu: new `Pages.Group.FORGE` (not a skill switch button); its pages show under All and Mining.

## Session coach (mod 3.26.0, app 1.27.0, 2026-11-28)

Tige's answers 2026-11-28 (idea M22): add the Coach page too, mining only for now, keep all 7 tips, and show the tips in the mod on each session in the session history page.
- SC-1. No new mod data. Inputs: `samples` (active ms, coins), efficiency `activityMs`, `blocks`, `coalBlocks`, `timeline` (only when `timelineStored`), the `ability` part, COAL and HARD_STONE coins. Sessions missing a part just skip the tips that need it.
- SC-2. Baseline: up to the 10 latest earlier mining sessions with the same mining method and profile, each at least 10 min. Shares are pooled (sum of parts / sum of wholes). Fewer than 3 usable sessions: fixed limits.
- SC-3. Rules (ids fixed): ability (ready unused >= 5 min and >= 1.25x usual per mining hour; coins = the mod's `coinsLostEstimate`); fade (sharpest drop >= 20 % of coins/hr before minute s vs after, s every 5 min from 10, at least 10 min after, sessions >= 30 min); warps (3 min after each loading screen "W" row, >= 2 screens, mining share >= 15 points lower than the rest); coalShare (Coal method, >= 200 blocks, <= usual - 8 points, fallback 70 %); inventory (>= 5 % and >= usual + 3 points, fallback 4 %); idle (>= 8 % and >= usual + 5 points, fallback 5 %); mana (>= 3 failed casts, no coin estimate).
- SC-4. Coins lost = missing share x time x that session's coins per mining ms (fade: rate gap x time after; coal: share gap x blocks x (coins per coal block - coins per other block)). Rank by coins lost, tips without an estimate last, top 3. Sessions under 10 min or still running get none.
- SC-5. The rules exist twice (website `services/coach.ts`, mod `analytics/Coach.java`); both tests read `coach-golden.json` (website `backend/test/fixtures`, mod `src/test/resources`). Change both and regenerate the file together.
- SC-6. Website: Coach card on mining session pages, Coach page (tips that keep coming back, recent sessions) under the header filters. Mod: "Coach" block under the recap on the Session History page for the clicked (or last) session, cached per session and history version. The mod only sees its own PC's sessions, so its baseline can differ from the website's.


## Save backups (mod 3.27.0, 2026-11-28)

- BK1 Tige's choices: daily zip, keep last 7 (option A, ~1.5 MB now, ~25 MB after a year); restore waits for the next game start; price caches not backed up.
- BK2 Backups live in `config/coaltracker-backups/`, outside the data folder, so a backup never contains backups. The item repo download (23 MB) and `exports/` are left out.
- BK3 Startup backups run on the startup thread before any save is read (the only disk work allowed outside the IO thread), so the zip shows the files exactly as the last run left them. ~45 ms in the dev client. Manual backups run on the IO thread after queued writes.
- BK4 Retention by kind: daily/first/manual share the last 7; pre-update and pre-restore keep 3 each. "Daily" is skipped when any backup was made today.
- BK5 Restore is staged in `restore-pending.json` and applied at the next start, because the running mod would write its in-memory state over restored files. It unpacks to temp files first (a damaged zip changes nothing), takes a pre-restore backup, replaces only files in the backup (newer sessions survive), and writes `restore-result.json` for the page.
- BK6 Lifetime file rule: restore replaces `coaltracker-lifetime.json` only when its own checkbox (default off) is ticked, and then with the backup's exact bytes, so its format is never changed.


## Minion snapshot (mod 3.28.0, 2026-11-28)

- MN1 Tige's choices: build it despite SkyHanni's per-minion features (the new part is one page for all minions); show both an estimate from tier and drop prices and a measured rate; storage valued at the normal (Bazaar) sell price up to capacity, after that only hopper NPC coins; no reminders or website for now; build without a capture and check on first use.
- MN2 Speeds, storage and drops per harvest come from the Hypixel SkyBlock Wiki's Module:Minion/Data (read 2026-11-28 through the built-in browser; fandom and direct fetches were blocked). One harvest = 2 actions. Sunflower and Inferno have no drop data, so only Real/day. A "Time Between Actions" in the menu lore wins over the wiki number.
- MN3 Minion identity is the block position of its armor stand: the one right-clicked in the last 5 s (Fabric UseEntityCallback, always PASS, nothing changed or cancelled), else the nearest armor stand within 6 blocks. Moving a minion starts a new entry; a different type at the same spot resets it.
- MN4 Readings 20 s+ apart are separate visits. A visit makes a sample (item deltas, can be negative with compactors, and hopper coins) when 10 min+ passed, neither reading is full, the tier is the same and the item count did not drop (no compactor). Last 5 samples kept; valued at today's prices.
- MN5 Full = no free storage slot and stacks at 64 (one partial stack per extra item type allowed). Capacity = unlocked slots x 64, else lore Max Storage, else the wiki's number.
- MN6 Waiting now = storage value + rate x time until full, then hopper share x NPC price after full, plus held hopper coins. Full in is unknown with a compactor (shown "compacts").
- MN7 Speed % read from fuel and upgrade lore ("speed of your minion by N%", "+N% speed", "N% faster"). Global boosts (beacon, crystals, Derpy, pets) are not read; they show up only in Real/day.
- MN8 (3.28.1, Tige's request) Panel beside the open minion menu, drawn like the sack panel (top-left, built on the tick, drawn after the screen). It is a menu overlay, not a HUD card, so it never shows outside the menu. `-Dcoaltracker.preview=MINION` shows it.

## All goals in one place (mod 3.29.0, app 1.28.0, 2026-11-28)

- AG1 Tige's choices (plan `ALL_GOALS_PLAN.md`): skill goals for all skills; website and in-game goals in one merged list; HUD keeps one pinned goal; no HotM/pet/trophy/Magic Power targets for now.
- AG2 Skill goals are `Goal.what = "SKILL:<KEY>"` with `target` = total XP, so no new Goal field; a target equal to a level's total XP shows as "Farming 55". Keys are `SkillTable.Skill` names and must never be renamed. Older mod versions show such a goal as 0 % and leave it alone.
- AG3 Totals come only from the "Your Skills" menu the player opens: level + "x/4.3M" in-level XP (table total for the level added), or the total under "Max Skill level reached!". When the menu's XP-needed differs from the table by more than 5 % the reading is kept but flagged (Feature Health `menu.skills` odd line, "may be a little off"). XP tables: normal, Runecrafting and Social from the wiki; Farming 51, Hunting 34 and Social 2 checked against the capture.
- AG4 Rate = XP between the newest reading at or before 14 days ago (else the oldest) and the latest one, per calendar day, span at least one day; readings with the same XP are stored again only after 6 h; XP going down clears the list. No live XP/hr until the S8 action bar capture exists.
- AG5 Order rule is identical in mod (`Goals.soonestFirst`) and website (`goalsAll.soonestFirst`): dated, hours-only, no time, reached; ties keep the order added.
- AG6 Website never writes the mod's config: in-game goals are read only there (no remove button). `skills.json` from all PCs is merged by time.

## Magical Power target (mod 3.30.0, app 1.29.0, 2026-11-28)

Tige's request: enter a target Magical Power (e.g. 1500) and see how many coins it takes. Answers: soulbound free only when that switch is on, include recombs, mod and website. Tige believes the mod already tracks MP; it only had per-row gains, so current MP is added up from the bag.

- MPT1. No separate tool: a section on the Accessories page (mod) and a card on the website's Accessories page. Logic in `accessories/MpPlan` and `services/accessories.ts` `planToTarget`, kept identical by `plans` + `currentMp` in `accessories-golden.json`.
- MPT2. Greedy by coins per MP over every family's moves: any tier above the owned one (so it can jump tiers) and recombobulating the owned one (Recombobulator 3000 Bazaar buy price). A new tier arrives unrecombobulated. Ties: more MP, name, new before recomb, id. Stops at the target or when nothing priced is left. Greedy is an estimate, not a proven optimum (buying a Talisman then its Ring can cost more than the Ring alone).
- MPT3. Uses the list's filters (soulbound free, hide soulbound, hide Rift, show discontinued, recombs); sort and tiers do not apply. Unpriced moves (soulbound when not free, no AH listing) are reported as "not counted" MP, best tier per family.
- MPT4. Current MP = best owned tier per family at its recombobulated rarity. Abicase contacts and the Rift Prism are not in the bag sum, so the player can type their real MP instead ("Type my MP"; 0 clears).
- MPT5. Target and typed MP are saved per profile in `accessories.json` as add-only `mpTarget` / `mpOverride` (only written when set). The website uses them as defaults; its own boxes are kept in the browser and never written to the mod's files.
- MPT6. `gui/NumberEditScreen` (one number, accepts 1,500 and 1.5k) opened through `Pages.Actions.editNumber`. Preview: `-Dcoaltracker.preview=ACCESSORIES -Dcoaltracker.previewBag=<file: owned ids line, recombobulated ids line> -Dcoaltracker.previewMpTarget=1500`.

## Craft profit finder (mod 3.31.0, 2026-11-29)

Tige's pick of idea E13 (plan `CRAFT_PROFIT_PLAN.md`). Answers: build it despite Coflnet's craft flips page; crafting and NPC shop trades; hide crafts that barely sell; check whether an ingredient is cheaper to craft than to buy; mod only.

- CP1. Package `crafts`: `CraftPrices` (pure, tested), `CraftUnlock` (craft text "Requires: Coal III" / "Requires Mithril III"), `Crafts` (game glue, caches). Recipes from the item list's NEU repo; prices from the Bazaar quotes, AH lowest BIN and NPC prices the mod already has. No new endpoint.
- CP2. Ingredient cost = cheapest of buying one (buy order = Bazaar sell price, instabuy = buy price; else lowest BIN), crafting it, or an NPC shop trade, 3 levels deep, cycle-safe (Coal <-> Block of Coal). Switch "Craft ingredients when cheaper", default on.
- CP3. Output value = Bazaar per the global price mode after `bazaarTaxPercent`; not on the Bazaar = lowest BIN after AH fees (1 % / 2 % / 2.5 % listing at 10M / 100M plus 1 % claim from 1M); the NPC price when it pays more.
- CP4. Weekly volume: `BazaarPrices.Volume` (quick_status sellMovingWeek / buyMovingWeek) from the same response, kept add-only in the price cache (`sw`, `bw`). Selling side: instasell = sellMovingWeek, sell offer = buyMovingWeek. Buying side: buy order = sellMovingWeek, instabuy = buyMovingWeek. Under `craftMinWeekly` (default 1,000) an output is hidden and an ingredient is not bought. AH items have no volume and are marked (AH).
- CP5. Unlock: tier reached from collection menus read (`Mod.collections`, co-op total, as Hypixel unlocks). Lower than needed = hidden (switch); never read = shown with "?" (switch to hide). NPC shop trades count as open.
- CP6. From my stock: Storage + inventory + Sacks memory of the current profile; only direct ingredients; coins not limited; gain = output value minus what the ingredients would sell for. Coin-only shop trades are not listed there.
- CP7. One row per item and kind (its best recipe). Ranking cached until prices, settings, collection readings or (from stock) 10 s pass. Tooltip line cached per item until prices change.
- CP8. Read only: nothing is crafted, bought or clicked; no packets.

## Command and key cheat sheet (mod 3.32.0, 2026-11-29)

Tige's pick of idea G25; plan `CHEATSHEET_PLAN.md`. Tige's answers: click to type yes, chat help from the same list yes, skip the dashboard page for now, include screen keys, mod only.
- CH1. One list (`command/CommandDocs`, no Minecraft classes) of commands and keys. The old hand-written `help()` lines are gone.
- CH2. Chat only: section index, `help <section|all|words>`. No dashboard or website page.
- CH3. Click uses `ClickEvent.SuggestCommand` (fills the chat box locally). Not `RunCommand`, so nothing can be sent without the player pressing Enter.
- CH4. Keybind lines read the live binding from `Options.keyMappings`, so rebinds in Controls show.
- CH5. `CommandDocsTest` scans `Commands.java` (top-level `literal` at 6 tabs, every `literal` word, `priceMode` names) and `CoalTrackerClient.java` keybinds; a new command or key without an entry fails the build.
- CH6. (3.33.0) `/skycompanion` is the main command. Commands.register builds the same tree twice, under `skycompanion` and `coaltracker` (not a Brigadier redirect, so bare commands and suggestions work under both). Bare `/skycompanion` opens the dashboard, bare `/coaltracker` shows the help. All user-facing text says `/skycompanion`; ids, files and folders keep `coaltracker`.

## HUD layout per activity (G27, 3.34.0)
- HL1. `Config.hud` stays the "Anywhere" layout (older jars keep reading it; the tracker's Anywhere place still mirrors to `hudX`/`hudY`). Activity layouts live in `Config.hudLayouts` (activity key -> element id -> placement). Config only; the lifetime file is untouched.
- HL2. Live layout = `Mod.sessions.activity()` while `Mod.shouldRun()`, else Anywhere (`HudManager.liveLayout`, `HudLayouts.liveKey`). Checked each tick; a change rebuilds the HUD at once.
- HL3. A missing activity layout is created on first use as a deep copy of Anywhere (Tige's answer 4/6), then fully separate.
- HL4. Editor edits `HudManager.editLayout` (starts at the live one); placement/move/reset read the edited layout in the editor, the live one otherwise.
- HL5. Slayer left out until a slayer tracker exists (Tige 2026-11-29). Add its Activity key to `HudLayouts.KEYS` then.

## Discord summary (A3, 3.35.0)
Tige's pick of idea A3 on 2026-11-29; plan `DISCORD_PLAN.md`. Answers: from the mod, all activities, skip under 5 min, IGN + profile + PC name, weekly summary every weekly reset, "new best" line with no ping.
- DS1. Package `discord`: `DiscordText` pure and tested, `Discord` runtime. The only network call is an HTTPS POST to the webhook on discord.com, on its own daemon thread (`coaltracker-discord`), 10 s timeouts. Nothing to Hypixel, no packets.
- DS2. Hook: `SessionManager.onFinished` (stop, idle end, warp out, activity timeouts, disconnect, game close), whether or not the player saw it.
- DS3. Every message goes into `config/coaltracker/discord-pending.json` first and leaves it when Discord answers 2xx; messages made before this game start get "· sent late" in the footer. Max 25 kept. 401/403/404 = webhook gone (one chat warning, kept); 429 waits `retry_after`; 5xx/network = retry on the next post or start; other 4xx dropped.
- DS4. `allowed_mentions.parse = []` and `@` is broken with a zero-width space, so posts can never ping. A new best is coins/hr above every earlier session of the same activity (mining: same method), active time at least `Analytics.MIN_RECORD_MS`, and at least one session beaten.
- DS5. The webhook link is a secret: only accepted when it matches a discord.com webhook URL, stored in `Config.discordWebhook`, never logged (exceptions log only their type), shown masked. `set` with no argument reads the clipboard so the link need not be typed.
- DS6. Weekly = Monday 00:00 local (same weeks as the Weekly and Compare pages; "weekly reset" read as this). Checked once a minute and on each session end; `Config.discordLastWeekPosted` makes it once per week per PC. Only sessions this PC saved (the mod cannot see the other PC).
- DS7. Footer parts each switchable (`discordShowIgn|Profile|Pc`); PC name = `discordPcName` or `COMPUTERNAME`.
- DS8. Config keys only; the lifetime file and session files are untouched.

## Slayer tracker (S4 + S10, 3.36.0 + app 1.30.0)
Tige's pick of idea S4 on 2026-11-29; plan `SLAYER_PLAN.md`. Answers: build it (history on top of SkyHanni's live tracker), all slayers, end 5 min after the last boss killed, profit = drops minus quest cost only, slayer XP yes, RNG meter on the HUD card too, HUD lines bosses/hr, profit/hr, profit/boss, avg kill, RNG %.
- SL1. Package `slayer`: `SlayerText` (pure: quest lines, level, RNG stored XP, drop lines, sidebar quest, cost/XP tables, RNG menu item) and `SlayerTracker` (pure state, tested) plus `Slayer` (runtime glue: sidebar/tab every 10 ticks, RNG menu, prices) and `SlayerView` (text). Read only, nothing sent.
- SL2. `Activity.SLAYER` ("slayer"); lifetime goes to `byActivity.slayer` through the existing generic code (additive). Older jars read slayer session files as mining (same caveat as foraging).
- SL3. Detection: a running quest (no end line, at most 20 min) always wins; otherwise slayer is on for `Config.slayerEndMinutes` (5) after the last quest end, and the most recent activity wins as before. Active time = while a quest runs (`markActive` each tick).
- SL4. Quest cost is charged once per quest as a session expense when its tier is first known inside a slayer session (the quest that started the session is carried in). Wiki table: 2k/7.5k/20k/50k/100k, Blaze 10k/25k/60k/150k, Vampire 0 (Motes). Aatrox as mayor halves it (`FiestaTracker.mayor()`).
- SL5. Drops: boss tokens are slayer materials in materials.json (sacks/inventory); drop lines are valued only if the item is not a slayer material, via `Tracker.addOtherCoins` (coins only, so coinsByMaterial can sum to less than coins in slayer sessions). Names map to ids through the NEU item list repo; Bazaar by the price setting, else lowest BIN (AH refresh asked once at session start if older than 1 h), else NPC.
- SL6. Slayer levels and RNG meters persist in `Config.slayerLevels` / `slayerMeters` (string maps). RNG menu: title contains "RNG Meter" plus the slayer name; the item whose lore says SELECTED / Click to deselect with a "stored/goal" pair (k/M suffixes ok). Unconfirmed until a capture.
- SL7. Session part "slayer": bosses, quests started/completed/failed, questCost, dropCoins, slayerXp, avgKillMs, avgSpawnMs, mainQuest, byQuest{type+tier}, drops, dropValue, rareDrops, levels, rngMeter.
- SL8. Gear warning for slayer: `Config.gearWarnSlayer` off by default and no automatic stat/pet rule (combat stats are on nearly everything). HUD layout key `slayer` added (closes HL5).

### Dungeon run log (S6), mod 3.37.0 + app 1.31.0 (2026-11-29)
- DG1. Package `dungeons`: `DungeonText` (pure: sidebar floor/timer, end summary lines, chest menus, button cost, rewards, sack refills, tab secrets), `DungeonRun` (one run, JSON add-only), `DungeonTracker` (pure state, tested) and `Dungeons` (runtime glue, dungeon-runs.json). Read only.
- DG2. `Activity.DUNGEONS` ("dungeons"); lifetime goes to `byActivity.dungeons` (additive). Being inside a dungeon always wins activity detection; otherwise dungeons is on for `Config.dungeonEndMinutes` (5, Tige's choice) after the last run or chest bought. Active time = inside a dungeon, plus the Dungeon Hub while the session is on (party finder waits are part of the grind).
- DG3. A run = one dungeon instance (sidebar "The Catacombs (F7)"). Start from Mort's line or the sidebar timer; finished = "Team Score" line; run time = Hypixel's "Defeated ... in mm:ss", else start to score. Leaving without a score = run "not finished". Master Mode floors are separate floors (Tige).
- DG4. Loot = every chest bought (Tige), valued at buy time: Bazaar by the price setting, else lowest BIN, else NPC; essence as ESSENCE_X, books as ENCHANTMENT_X_N (ULTIMATE_ tried too). A buy = a click on "Open Reward Chest" (the click is only noted, never blocked or changed) followed by the menu closing or changing, with no "not enough coins" line within 1.2 s. Cost = the button's coins plus a Dungeon Chest Key when its lore names one.
- DG5. Croesus (Tige: match back to run): a chest menu opened within 60 s of a Croesus run menu ("The Catacombs - Floor VII") outside a dungeon goes to the newest finished run of that floor (same profile, last 48 h) without that chest type. Its loot counts in the session where it is bought; buying one starts or continues a dungeons session. Claims for runs of earlier sessions are listed in `croesusLater`.
- DG6. Costs (Tige: all count): chest price, keys, Kismet Feathers (a reroll click followed by changed chest contents; charged with the chest, or alone if it is then not bought), and items used up during the run: inventory count per SkyBlock id at entry minus at the score line, plus "[Sacks] -N" refills during the run, priced at Bazaar instant buy, else BIN, else NPC. Unpriced (soulbound, dungeon-only) items cost nothing. Potions drunk before entering are not counted.
- DG7. The Dungeons HUD card shows only in the Dungeon Hub, never inside a dungeon (Tige's choice); nothing the mod shows helps during a run. HUD layout key `dungeons`. Gear warning `Config.gearWarnDungeons` off by default.
- DG8. Session part "dungeons": runs, finished, sPlus, avgRunMs, cataXp, chestsBought, lootValue, chestCost, kismetCost, consumedCost, mainFloor, byFloor, runList (full runs), croesusLater. All runs (max 3000) live in `config/coaltracker/dungeon-runs.json`, which the Dungeon Runs and Analytics pages read.

### Pet tracker (G7), mod 3.38.0 (2026-11-29)
- PT-D1 Tige's answers: PT1+PT2+PT3 only (no /pets roster), levelling Golden Dragon, dashboard page + HUD card off by default, HUD card hides at max, no website.
- PT-D2 The mod's tab list has no fixed order, so the XP line is matched by shape and accepted only when its shown need fits the pet's level for some rarity (6 % tolerance for "1.2M" style rounding). That fit also gives the rarity.
- PT-D3 XP gained = change in total XP (table total at level + XP into level) between 2 s readings; jumps over 20M or across a pet swap are ignored. Gaps over 10 s add no time.
- PT-D4 Time per skill uses the running session's activity; without one it is "Other". Stored per profile, add-only file pets.json; lifetime file untouched.


### Skill dropdown, logo, jar name (3.40.0, 2026-11-30)
- SD1: the sidebar skill switch is its own small drop-down in `DashboardScreen` (skillOpen), styled like Row.Dropdown, because six tabs did not fit the 118 px sidebar. It is not a Row.Dropdown since rows live in the page area.
- SD2: logo "H" (Tige picked it from 8 ideas, sheet screenshots/logo-ideas-3.40.0.png) is drawn from pure geometry (`LogoShape`, 4x4 supersampled) into one texture per pixel size, never as many fills (UI9).
- SD3: only the jar file name changed (`base.archivesName = skycompanion`). Mod id, package, commands, save and config names stay coaltracker so `coaltracker-lifetime.json` and all saves keep working.

### Hours to afford (E10), mod 3.41.0 (2026-11-30)
- HA1 Tige's answers (all suggested): item list tooltip line + "Hours to Afford" page (General), no website; rate = each skill's coins per active hour over its last 10 sessions of 15 min+ (`afford/AffordMath.rates`, from `Mod.COMPARE` sessions, all profiles); purse taken off; Bazaar instant-buy else lowest BIN; "Make coin goal" button.
- HA2 Purse is read only from the sidebar "Purse:" / "Piggy:" line every 2 s (reader `sidebar.purse`), stored per profile in `Config.affordPurse`; the bank is never counted (it needs the bank menu).
- HA3 Wishlist is `Config.affordList` (AffordItem: id or null for a typed coin amount, name, coins = typed amount or last seen price). Add-only config fields; the lifetime file is untouched.
- HA4 Adding: hover an item in the item list and press A (toggles), or type an item name / coin amount ("250m") in the dashboard search box on the page (the box searches items there, like Storage). `/skycompanion afford [amount]` answers in chat.
- HA5 "Make coin goal" adds a lifetime coin goal with target = lifetime coins now + still needed, pinned to the HUD, `Goal.note` = item name (label "Coins for X"). Its time left follows coin goal rules (mining sessions), which the page notes.

### Mayor perks card + Mayor predictions (G29), mod 3.42.0 + app 1.32.0 (2026-11-30)
- MP1 Tige's answers 2026-11-30: perks from Hypixel's public election resource (keyless, no player data, same kind as the Bazaar/items fetches; not the player API the C5 policy decision is about), tab list names stay the fallback; HUD card kept, private island only by default; activity tags with the skill switch filter; running election shown; plus a website prediction page.
- MP2 Fetch: at most hourly while on SkyBlock, 10 min retry after a failure, and again 3 min after the term or the running election closes. Switch `Config.mayorOnline`. `election.json` keeps Hypixel's answer as sent; `election-history.json` is add-only (adds a missing minister perk only).
- MP3 Term maths: the mayor of election Y holds office from Late Spring 27 of year Y+1 to Late Spring 27 of Y+2; election Y closes Late Spring 27 of Y+1. Matches the sample read 2026-11-30 (mayor 527 in office during year 529 Spring).
- MP4 Calendar: `Schedule.Office` gains `mayorPerks` / `ministerPerk` keys (names-only constructor kept). `EventCalendar.office()` adds them only when the data is for this term and the tab list shows the same mayor (tab list wins). New `Sure.MINISTER_PERK`. Website `calendar.ts` does the same from election.json.
- MP5 Fiesta: `FiestaTracker.electionSaysFiesta` gives FIESTA / NOT_FIESTA while Cole is in office; a typed confirm or the tab text still win.
- MP6 Tags are a fixed table (`PerkBook`, same list in `services/mayors.ts`); an unknown perk shows as Other. Hunting counts under the Foraging filter.
- MP7 Predictions use the wiki archive (Module:Mayor/Elections/Data and ApiData, CC BY-NC-SA 3.0, years 300-527 bundled) plus the mod's own history. Specials: Scorpius/Derpy/Jerry run in election years with year mod 24 = 0/8/16 (no exception since 304).
- MP8 Candidates: 5 per election (4 + the special one), never last term's mayor (213 of 214), each regular mayor as often as they ran when allowed. Diaz's Long Term Investment puts last term's minister on the ballot.
- MP9 Winner and minister: Plackett-Luce over winner then runner-up with two factors, mayor strength and years since their last win (1-2 / 3-5 / 6-8 / 9-11 / 12+). Strength alone predicted no better than chance (11 of 48); with the rotation factor the favourite won 21 of 48. Perks: each perk as often as the mayor's last 12 wins had it; minister perk as past ministers of that mayor kept.
- MP10 Running election: real candidates, perks and minister perk; final shares drawn from a Dirichlet around current shares, concentration 20 + 800 x progress². Seeded random (3000 runs) so a refresh shows the same numbers for the same data.

### All mining drops, mod 3.48.0 (2026-12-01)

- AD1: Sack item names are compared without leading icons (private-use glyphs and symbols); the gem icon broke every gemstone sack gain since gemstones were added.
- AD2: Mining is tracked on the mining islands by default (Tige's report that glowstone, tungsten/umber and gemstone mining did not track; suggested answers used pending reply). This changes rule 2 of CLAUDE.md from "Crystal Hollows only" to "mining islands"; the old switch still limits it to the Crystal Hollows plus added areas when `miningIslands` is off.
- AD3: New mining collections are added as materials at the end of materials.json; existing keys and order are untouched, so the lifetime file stays compatible.
- AD4: Other drops are valued at the price when picked up, only from [Sacks] messages in mining sessions, never from menus or trades. They are estimates by name and stored apart from materials (`otherDrops`).

### Accent colour + theme presets (V1), mod 3.43.0 (2026-11-30)
- TH1 Tige picked V1 on 2026-11-30. Scope questions (presets + hex, HUD follows, logo follows) were sent with suggested answers and built on those answers while waiting.
- TH2 `Theme` colour fields are no longer `final` (they were compile-time constants inlined everywhere); `Theme.apply(Base, rgb)` swaps them, called at start from `Config.applyTheme()` and on every change. TEXT, KNOB, SHADOW, HUD_LINE and the status colours (GOOD, BAD, WARN, BLUE) stay final so up/down meaning is the same in every theme.
- TH3 Baked shapes are white and tinted at draw time, and chart cache keys include their colours, so no texture cache needs clearing on a theme change (UI9 still holds).
- TH4 Chart category colours (`SLICE_COLORS`, activity colours, inventory/sacks/stash) are data colours and do not follow the accent.
- TH5 Custom accents darker than max(R,G,B) < 90 are refused: accent text on the panels would be unreadable. No light theme (challenged in VISUAL_IDEAS.md).
- TH6 New control `Row.Swatches` (colour dots, searchable like other controls). `ColourEditScreen` for hex. Dev-only `-Dcoaltracker.previewSearch=<text>` types into the search box in the preview client.

### Sidebar and card icons (V7), mod 3.47.0 (2026-12-01)
- IC1 Tige picked V7 on 2026-12-01. Questions sent with suggested answers (real item icons with an accent chip for the open page; sidebar + section titles + HUD card titles; Icons switch on by default). Built on those while waiting.
- IC2 Real vanilla items through `GuiGraphicsExtractor.item` scaled with the pose, not painted symbols: they read as Minecraft and need no new textures. The theme shows through the `Theme.ACCENT_SOFT` chip behind the open page's, section titles' and HUD titles' icons; the item keeps its own colours.
- IC3 Pure `IconBook` maps pages (exhaustive switch), title words (ordered, most specific first) and HUD element ids to vanilla item ids. `IconBookTest` checks every id against `assets/minecraft/items/<id>.json` in the game jar and that no two pages share an icon.
- IC4 `Icons` caches one `ItemStack` per id and the title lookups per fallback, so a frame builds no strings (rule 5). It returns no stack while item components are not bound yet (the loading overlay can draw screens before that; it crashed the preview).
- IC5 Performance: about 0.18 ms per dashboard frame on the cloud software renderer after skipping sidebar rows scrolled out of view (0.4 ms before). HUD adds one item per card.
- IC6 `Config.icons` (add-only, default true). `CardModel.Simple` gained an `icon` field with the old 4-argument constructor kept. Items only draw inside a world, so `-Dcoaltracker.preview=W_<PAGE>` / `W_HUD` creates a singleplayer world first.

### Motion polish (V5), mod 3.46.0 (2026-12-01)
- MO1 Tige picked V5 on 2026-12-01. Questions sent with suggested answers (on by default; dashboard + HUD coins/hr flash; 0.25 s / 0.6 s). Built on those while waiting.
- MO2 Pure `gui/Motion`: easing, `blend`, `parse` (one number with optional k/M/B/T unit, grouping and decimals kept; anything with words before the number, times or more than one number returns null) and `Motion.Count`, which builds text only when the shown digits change and returns the same string once settled.
- MO3 Rows keep finished text: the dashboard keeps a `Count` per tile (item index + tile + label), cleared when a page or skill is opened so tiles count up from zero; a refresh glides from the shown value.
- MO4 Page fade is one `fill` of the window colour over the content with falling alpha plus an 8 px slide, so it adds no per-row work (UI9). Drop-downs unroll with a scissor. Toggle knobs are keyed by label.
- MO5 HUD: only the coins/hr colour flashes (per tracker card, keyed by its sub line). No HUD number glide, which would build strings each frame (rule 5). Classic HUD untouched.
- MO6 `Config.animations` (add-only, default true); off makes every path draw its 3.45.0 values. Dev: `-Dcoaltracker.previewReplay=<ms>` replays the page motion and slides every toggle.

### Interactive graphs (V3), mod 3.45.0 (2026-12-01)
- IG1 Tige picked V3 on 2026-12-01. Scope questions sent with suggested answers (mod dashboard only, not the website; no click-to-hide legend). Built on those while waiting.
- IG2 `Row.Graph` gained optional `wall` (clock ms), `mined` (active ms) and `format`; the old 4-argument constructor still works, `at(...)` / `formatted(...)` add them. Rate graphs drop the first sample to line up with `Analytics.rateSeries`. Saved sessions read clock times from the sample field `w` (3.6.0+); older files show mining time only.
- IG3 Geometry lives in pure `gui/GraphMath` (tested): the same value range as `Paint.sparkline` (which now uses it), nearest point, slice under the mouse ignoring separators, slice middle.
- IG4 Pie lift: the ring is drawn without the hovered slice, then the slice alone offset 4 GUI units along its middle (`PIE_LIFT`). `Paint.pie` skips fully transparent colours for this. Each hover state is one baked texture, so `Baked.MAX_CHARTS` went from 24 to 48 to stop two pies of 10 slices thrashing the cache.
- IG5 Colours come from `Theme` (panel, text, muted, panel hover) and the graph's own colour, so the readout follows the theme and accent. Hover is off while a drop-down is open or a slider is dragged; the box stays inside the graph so nothing drawn later covers it.
- IG6 Dev only: `Pages.previewRows` replaces a page's rows in the preview client; `-Dcoaltracker.preview=GRAPHS` shows an example pie and graphs, and `-Dcoaltracker.previewMouse=x,y` (GUI units) now also places the dashboard's mouse.

### Toast notifications (V2), mod 3.44.0 (2026-11-30)
- TN1 Tige picked V2 on 2026-11-30. Scope questions sent with suggested answers (toast replaces the chat line with an "Also in chat" switch per kind; all short notices; top right, movable; 5 s, 3 stacked; cookie popup and wrong-gear title unchanged). Built on those answers while waiting.
- TN2 Routing: `Toasts.notify` shows a toast when `Config.toasts` is on and the Toasts HUD element is shown in the live layout; otherwise the chat line is sent as before. Kinds: ABILITY, FUEL, FORGE, GOAL, BUFF, GEAR, PRICE, EVENT, DAILIES, FISHING, PROFILE. The three mining-utility notices share one list and are told apart by wording (`ToastKind.ofUtilityNotice`). Upgrade/Spotify/Discord/item-list messages, recaps and command replies stay chat only (they answer something the player just did).
- TN3 Look: fixed 180 wide, HUD card colours (follows theme, accent and HUD opacity, never below 35 % so text stays readable), coloured stripe + ring by kind tone (ACCENT follows the accent; status colours fixed), vanilla item icon per kind, up to 2 wrapped lines, "xN" when the same notice repeats, timer bar. Drawn with `Paint` shapes only (UI9).
- TN4 Motion: 250 ms ease-out slide from the nearer screen edge; newer toasts push older ones away from the anchor (down in the top half, up in the bottom half); over the max the oldest slides out at once. Timers hold while a menu (not chat or the HUD editor) covers the HUD.
- TN5 Placement: HUD element `toasts`, first placed top right (x from the screen width at first use, y 36 under vanilla toasts); the editor shows a sample card of the real size. Hiding it in the editor sends notices to chat.
- TN6 Visual only: nothing is sent to the server, nothing clickable. Dev-only `-Dcoaltracker.preview=TOASTS_W` shows example toasts in a singleplayer world.

### Progress bar for long jobs (V24), mod 3.55.0 (2026-12-02)
Tige's pick of V24 on 2026-12-02. Built on recommended answers while the design questions wait.
- JB1. Package `jobs`: `JobBoard` (pure, tested: start, progress, label, finish, fail, view at a time) and `Jobs` (thread-safe static front with job ids). Any thread reports; the dashboard reads `Jobs.view()` once per frame. No disk or network work, nothing sent.
- JB2. Delay to show: jobs the player starts show after 0.3 s, automatic ones (`startQuiet`: Bazaar 20 s refresh, accessory list, item index) after 1.5 s, so quick fetches never flicker. A quick failure of an automatic job stays hidden (being offline does not flash red every refresh); a player job's failure always shows.
- JB3. Look: 2 px bar on the top edge of the page area (accent colour; green when done and fading out over 0.6 s; red for 4 s on failure), percent when the size is known, a sliding segment when not (static half bar when Animations is off), and a small label right of the page heading ("Reading Auction House prices · 40%", "(+1 more)" when several). Label string rebuilt only when it changes. Two fills and one text per frame.
- JB4. Jobs wired: item list (load saved copy, check, download with byte progress from Content-Length or MB count, reading), Auction House read (page N of M), Bazaar refresh, Back up now, settings export and import, accessory catalog download (2 steps), item index download. Startup backup runs before the dashboard can open, so it is not reported. Mayor, Coleweight, Spotify, Discord are single small requests: not reported.
- JB5. A job never shows longer than 10 min (a forgotten finish). The same id replaces an earlier run.
- JB6. Dashboard only for now (not the HUD, item browser or other screens), pending Tige's answer.

### Rare drop log (G23), mod 3.54.0 (2026-12-02)
Tige's pick of G23 on 2026-12-02. Plan questions sent with recommended answers; built on those while waiting.
- RD1. Package `drops`: `DropText` (pure line reader), `DropLog` (pure state, tested), `RareDrops` (game glue: chat, counters, save, toast, screenshot). Read only, nothing sent.
- RD2. Which lines: any line starting with a drop word (RARE, VERY RARE, CRAZY RARE, INSANE, PRAY TO RNGESUS, RNGESUS INCARNATE, optional DROP; or PET DROP), anywhere on SkyBlock. Player chat never matches because the line must start with the word. Dungeon chest loot stays in the dungeon log (chests, not chat lines). The log reads lines independently of the slayer/fishing/Diana trackers, which keep their own accounting.
- RD3. "Since last" = actions since the last drop of the same item in the same activity and profile, from lifetime counters the log keeps (slayer `slain`, fishing `seaCreatures`, Diana `burrows`, dungeons `sessionRunCount`, mining `BLOCKS.total`, foraging logs), read every second and right before each drop as deltas of the trackers' session totals (a drop in the total = new session). Starts at 3.54.0; first drop of an item says "first one logged". Drops outside a tracked activity are "other" with time since last.
- RD4. Value = price at the time × count via `Slayer.price` (Bazaar by price setting, else lowest BIN, else NPC); stored, never revalued. Pets are usually unpriced.
- RD5. Toast `ToastKind.DROP` (added at the end): drops ≥ `rareDropToastMin` (default 1M; 0 every, -1 never); unpriced drops still toast unless plain RARE. Screenshot: `Screenshot.grab` on the next tick when `rareDropScreenshot` and value ≥ `rareDropScreenshotMin` (10M); vanilla screenshots folder, local only.
- RD6. Backfill once (flag `backfilled` in rare-drops.json): session parts' `rareDrops` (fishing, slayer, Diana) copied in as old entries at the session's end time. Old entries never appear in recaps.
- RD7. Recap: `RecapLive` replaces the part-based "Rare drops" line with `DropLog.recapLine` of the drops between session start and end.
- RD8. No website page yet, no Home card, no HUD card (pending Tige's answer 3).

### Settings export / import file (G32), mod 3.53.0 (2026-12-01)
- SF1 Tige picked G32 on 2026-12-01. One JSON file (`settingsfile/SettingsFile`, pure and tested; `SettingsShare` runtime) at `config/coaltracker/settings-file/skycompanion-settings.json`, format `skycompanion-settings` v1. Copied between PCs by hand; no network.
- SF2 Sections by coaltracker.json key (`SettingsFile.sectionOf`): HUD, LOOK, GOALS, ROUTES (`waypoint*`, `showWaypoints` + routes.json), ALERTS, OTHER = every key not listed, so new settings travel without a change. `SettingsFile.NEVER` keys (secrets, per-PC, read from the game) are never written or read, even from a hand-edited file. Add a new game-read or per-PC Config field to NEVER.
- SF3 Import replaces the ticked sections (makes the PCs the same), key by key; keys missing from the file stay. Goals move per profile (`byProfile`, owner = goalsProfile or legacy profile; "" goes to this PC's owner).
- SF4 Safety: `Backups.backupBeforeImport` zips every save (reason IMPORT "Before import", keep 3; older versions list it as Manual) on the IO thread first; the import is skipped if it fails. Only coaltracker.json and routes.json change; the lifetime file and sessions are never touched.
- SF5 Applied live: `Config.fromJsonTree` (normalize, no migrations) then `Mod.cfg.copyFrom` (field copy so holders of Mod.cfg see it), `applyTheme`, save; `RouteBook.replaceAll`. `Config.normalize()` was split out of `load()` for this.
- SF6 UI on the Backups page (no new page). A newer file format is refused with "update the mod first".

### Price alerts for any item (E16), mod 3.52.0 (2026-12-01)
- PA8 Tige picked E16 on 2026-12-01. Any Bazaar product, or any item by Auction House lowest BIN. Market is automatic: on the Bazaar if it has a quote, else AH. Only the public keyless Bazaar and auctions endpoints the mod already uses; no player data, nothing bought, sold or clicked.
- PA9 `PriceAlert` gains `ah` and `name` (add-only, defaults keep old configs working). `key()` includes the market. `PriceAlerts.check(alerts, bazaar, auctions)` looks at Bazaar alerts after a new Bazaar fetch and AH alerts after a new AH read.
- PA10 AH freshness (Tige chose "hourly while an AH alert exists" on 2026-12-01): while an AH alert exists and `Config.priceAlertsAuctions` is on, the client tick starts `Upgrades.AUCTIONS.refresh` when the listing is over 1 h old (`AuctionPrices.MAX_AGE_MS`), at most once per 10 min after a failure.
- PA11 Item list key P: the search box becomes a price box (keys and chars go only to it, so typing cannot close the menu). `PriceAlerts.fromTarget`: target >= now (or price unknown) = above on instasell; lower = below on the sell offer price (what buying costs). Command keeps explicit above/below/offer.
- PA12 `resolveAny`: tracked form, then exact id, exact item-list name, else the single name starting with the text; ambiguous = null. Bazaar ids also accepted before the item list has downloaded.

### HUD editor snap guides (V22), mod 3.51.0 (2026-12-01)
- SG1 Tige picked V22 on 2026-12-01. Built on suggested defaults (no new setting; Shift = no snapping as before; cyan guide colour so it never reads as the gold drag outline).
- SG2 Pure `HudLayout.snapGuided` returns `Snap(pos, line)`: the same candidates as `snap` (margins, screen centre, other edges) plus other cards' centres; `line` is the screen coordinate of the winning guide, `NO_LINE` when nothing snapped or the clamp moved it. `snap` delegates to it, so old behaviour and tests hold.
- SG3 Drawing: at most two 1-px `fill`s per frame, only while dragging (not resizing), so UI9 holds.
- SG4 Arrow nudge moves the last clicked card (`HudLayout.nudge`, clamped, no snapping), 1 px or 10 with Shift; saved on close or the next drag end. With nothing selected the arrows keep the vanilla button focus behaviour.
- SG5 Hidden cards are not snap targets any more.

### Diana profit tracker, mod 3.50.0 + app 1.33.0 (2026-12-01)

- DI1. Package `diana`: `DianaText` (pure: burrow, chain, coins, treasure, creature lines; `Mob` keys are stored, never rename) and `DianaTracker` (pure state, tested) plus `Diana` (runtime glue: config, prices via `Slayer.price`). Read only, nothing sent, nothing points at burrows.
- DI2. Session starts on the first Diana line, ends `Config.dianaEndMinutes` (5) after the last; lines from the minute before the session started are carried in. Clock runs 2 min after each line.
- DI3. Diana lines are read before slayer lines, so "RARE DROP! You dug out ..." is never also a slayer drop. Generic RARE DROP lines count for Diana only while digging.
- DI4. Griffin Feather and Ancient Claw are materials (activity diana) so pickups and sacks count them; their chat lines are not valued again (same rule as slayer drops).
- DI5. Profit has no cost side (Tige can ask for spade/pet costs later). "Mobs since last" rare creature counts every creature dug, in or out of a session, saved in `Config.dianaSince`.
- DI6. Not built: burrow guessing, waypoints, Inquisitor alerts or party share. They help play, not track (project rule).
- DI7 (3.66.0, Tige's bug report of 2026-12-05). A burrow that gives a creature or treasure has to be dug twice, and the second dig prints the burrow / chain line, so only "You dug out a Griffin Burrow!" and "You finished the Griffin burrow chain!" add to `burrows`. Treasure and creature lines add only to treasures, coins and mobs. Old session files are not rewritten.
- DI9 (4.0.0-beta.15, Tige's bug report of 2026-12-12: "still not tracking rare drops like chimera"). The Chimera drop line was read but valued at 0: the item list has no item named "Enchanted Book (Chimera I)" or "Chimera I", and `Slayer.idOf` refuses enchanted book names. `Slayer.price` now falls back to the book's id when the name gives no price: `SlayerText.bookIds` turns "Enchanted Book (Chimera I)", "Chimera I" or "Chimera 1" into ENCHANTMENT_CHIMERA_1 then ENCHANTMENT_ULTIMATE_CHIMERA_1 (Chimera is an ultimate enchant). Both line forms are used by other Diana mods (SBO: "Enchanted Book (Chimera 1) (+566 ✯ Magic Find)"; Aetheria: "RARE DROP! Chimera I"); no capture of Tige's yet. The same fallback prices book drops in the slayer tracker and the rare drop log. The Diana drop table now says "no price" instead of "counted below" for drop lines nothing else counts.
- DI8 (3.70.0, Tige's request of 2026-12-05: "a good chunk of money comes from charmed shards from rare mobs"). Shards go to the Hunting Box, not the inventory, so only chat sees them. While digging (same 5-minute window as drop lines) the tracker counts `CHARM! You charmed the X and received N X Shard(s)!` (confirmed in capture-20261122-110651 and in Tige's game log of 2026-12-05 for a Diana mob: "CHARM! You charmed the Empyrean Sphinx and received 2 Sphinx Shards!"), `You charmed a X and captured its Shard.` / `captured N Shards from it.` and `LOOT SHARE You received N X Shards for assisting P!` (from SkyblockAPI and SBO patterns, no capture yet) and `You caught a X Shard!` (capture-20261126-140024). `You sent ... to your Hunting Box` is not a gain. Each shard is valued once through `ItemPricer.each("SHARD_" + NAME)` (Bazaar by the player's price mode, then AH lowest BIN), falling back to the item repo name; unpriced shards are counted but add nothing. Session part fields `shards`, `shardValue`, `shardCoins`, `shardsTotal` are add-only. Health reader `chat.diana.shard`. Tige 2026-12-05: Diana only for now.

### Dashboard Home page (V9), mod 3.49.0 (2026-12-01)
- HP1 Tige picked V9 on 2026-12-01. Questions sent with suggested answers (Home at the top, opens first after game start; starting six cards; drag/click/× plus Add and Reset; one card size). Built on those while waiting.
- HP2 Cards are a fixed catalog (`gui/HomeCard`, names saved in `Config.homeCards`, add new ones at the end) rather than reusing HUD elements: HUD lines are long multi-line text, a home card needs one value and one line.
- HP3 Values come from the same shared data the pages use (`Pages.tile`); a card that throws shows "–" instead of breaking the page. Coins today = saved sessions started since local midnight (Compare history) plus the running session's coins, with the running session's autosaved copy left out (`HomeLayout.coinsToday`).
- HP4 Pure `HomeLayout` owns the list operations and the drag maths (`slotAt` from the dragged card's centre); `DashboardScreen` only draws and passes the mouse on. Press + move over 4 px = drag; release without moving = open the card's page.
- HP5 Performance (UI9): each card is one baked panel, an item chip, three cached texts and at most one ring (cached `Paint.pie` texture) or sparkline (cached). Text is fitted in layout, twice a second, never per frame.

## Flawed gems and hand-picked sell method (3.56.0, 2026-12-02)
- FG1 Skip Flawed gems by id pattern (`FLAWED_*_GEM`) behind one global toggle, default on, rather than a per-item skip list: Tige named only Flawed gems, and one switch is easier to find.
- FG2 The hand pick names an exact item and method ("SELL_OFFER:FINE_RUBY_GEM" / "NPC") instead of extending `sellas` ("this item or bigger"), so it says exactly what Tige would do. It may pick a Flawed gem on purpose; the skip only affects automatic picks.
- FG3 Hand pick beats per-material method and `sellFromByMaterial`. If its item has no quote, automatic is used so coins are not lost (same rule as P-series sellas).
- FG4 `PriceManager.chosen(m)` is now the single "how is this valued" call (`perUnit`, `bestSource`, sacks); `modeFor` reports the hand-picked method so session price-source tags stay right.

## What should I mine now? (M19), mod 3.57.0 (2026-12-02)
- MN-1 Rows are per main material by default (the material that earned most coins; Hard Stone only when alone), with a switch to the 2.16.0 mining methods. Per material is what M19 adds over M23 (per island); the usual island is shown on each row instead of building M23 separately.
- MN-2 Last 10 sessions of each row (same as goal ETA, G-series), sessions under 10 minutes left out, current profile only (`Goals.forProfile`). Rate = summed units / summed active time, so long sessions weigh more.
- MN-3 Today's value uses `PriceManager.perUnit` per material so every selling setting applies. Materials with no price today keep the value they had (marked "!"). Other drops (3.48.0) are named items without ids, so they keep their old value. Expenses are subtracted at their old value.
- MN-4 A projection only: session files are never changed (website rule "never revalue old sessions" is about stored values).
- MN-5 Worked out off the frame: `Pages.MineNowCache` keyed on history version, Bazaar fetch time, profile and every price setting, at most once a minute otherwise.
- MN-6 No HUD card (Tige asked whether he wants one); Home card + chat command instead.

## Progression guide and loadout, mod 3.58.0 + app 1.34.0 (2026-12-02)
- PG1 Guides are JSON files shipped in the jar, one per activity and method (`mining-gemstone`, `mining-coal`), each with its own credit block (guide, authors, source, url). The credit line is always shown on the page and the website, as SkyblockOverhaul does. No guide text is invented: stages stay empty until Tige sends the Mining Cult text.
- PG2 Item facts come from the item's own custom data (converted NBT to JSON), the same read-only data `TickReader` uses for enchants. Gems count at the wanted quality or better. Storage memory items are matched through the saved ItemStack JSON, so ender chest, backpacks and vault count as owned ("in storage").
- PG3 States: have, needs upgrades, in storage, missing, not read yet (equipment or pets menu never opened). The guide's main item beats an accepted alternative; worn beats inventory beats storage; then most chips done.
- PG4 The mod matches; the website only shows `views` from progression.json, so the rules live in one place.
- PG5 Buy button copies `/bz <name>` (Bazaar product) or `/ahs <name>` to the clipboard. Nothing is sent (project rule). Recipe opens the item list; Set as goal uses Hours to Afford.
- PG6 Menus are read 10 ticks after they open, never opened by the mod. Pets are merged across pets-menu pages (highest level per type and rarity). HotM tier from the "Heart of the Mountain" item lore or the highest unlocked "Tier N" item; attributes from "Level N" / "Maxed" lore. All unconfirmed until a capture, logged to the debug capture.
- PG7 No Must/Should/Can tags yet (Tige: needs testing which items help most).
- FG5 (3.59.0) Rough gems join the skip under the same toggle; config field name `skipFlawedGems` kept so old files still load.

## Server card: FPS, ping, TPS, day (3.60.0, 2026-12-02)
- SV1 Everything is read, nothing sent (project rule): ping is our own `PlayerInfo.getLatency()` from the player list (no ping command, no ServerboundPingRequest), FPS is `Minecraft.getFps()`, day is the F3 day (`Timelines.OVERWORLD_DAY` period count, fallback overworld clock / 24000).
- SV2 TPS = server game ticks passed / real seconds between the world-time updates the server sends (~1 per second), over the last 15 s, capped at 20, "–" until 2 s of updates. Read through a second inject on `ClientLevel.setTimeFromServer` in the existing `ClientLevelMixin` (HEAD, read only, require 0; no new mixin class). If no update for 2.5 s, the gap counts against TPS so a stalled server shows a drop. New world or clock going back resets.
- SV3 Dot colours (suggested defaults, awaiting Tige): FPS green >= 60, yellow >= 30, red below; ping green < 80 ms, yellow < 150, red above; TPS green >= 19, yellow >= 15, red below; Day uses the accent colour (as in Tige's reference).

## Discord graphs and look (3.61.0)
Tige's request of 2026-12-03, answered "go" to plan v2 in `DISCORD_PLAN.md`.
- DS9. Charts are drawn by `discord/DiscordChart` with Java2D (headless-safe, bundled Inter font, dark cards), 1200x480 PNG. No chart service (QuickChart rejected: it would see the numbers).
- DS10. A post with a chart is multipart/form-data: `payload_json` + `files[0]` named `chart.png`, embed `image.url = attachment://chart.png`, `attachments[0]` declared. Without a chart it stays plain JSON.
- DS11. The PNG is stored base64 in the pending item (`image`), so a late post keeps its chart. A chart that fails to draw only drops the picture.
- DS12. Session embed = inline field grid; colour = gold (new best) > green/red vs average > activity colour. The other recap lines go to "More" unchanged.
- DS13. Author line = IGN with `https://mc-heads.net/avatar/<IGN>/64` (only names matching `[A-Za-z0-9_]{1,16}`); Discord fetches it, the PC does not. With the head shown, the IGN leaves the footer.
- DS14. `Config.discordCharts` (default on). `discord test` sends the last finished session with the real look when there is one.
- DS15 (3.116.0, Tige 2026-12-07). Weekly "Coins per day" legend sits beside the title only when it fits there; otherwise it wraps into rows under the title and the bars move down, so it never covers the title. Diana's Discord colour is pink `0xE45FB4` (was amber `0xE0B040`, too close to Mining), set in `Activity` so embeds and charts agree; `DiscordChartTest.skillColoursAreDistinct` keeps every pair of Discord colours apart.

## Audit fixes, step 1: quick wins (3.62.0)
Tige's request of 2026-12-04 ("begin working on all of these fixes"), report `AUDIT_2026-12-04.md`.
- AU-P1. `StorageMemory`: the inventory page (read every 3 s) only marks storage.json dirty when its slots changed; menu pages still save their new "seen" time. Unchanged inventory stacks reuse their encoded slot (`ItemStack.matches` against the last copy) instead of a full codec encode.
- AU-P2. Session files are written compact (no pretty printing). Old pretty files are untouched and read the same. `SessionStorage.ownedBy` trusts files this run wrote and otherwise reads only the first 2 KB for the uuid; `recoverInterrupted` only parses files whose text says `"inProgress": true`. Autosave still serializes on the game thread (record suppliers not all verified safe to share across threads).
- AU-P3. `History` caches each read file by name + modified time + size, like `CompareHistory`; only new or changed files are parsed.
- AU-P4. `TextUtil.strip` is a char loop with exactly the old `replaceAll("§.", "")` result (tested, incl. line ends and surrogate pairs).
- AU-P5. `core/SafeFiles.write` (temp file + atomic move) for every save that wrote in place (27 call sites). `Config.load` copies an unreadable file to `coaltracker.json.broken-<ms>` before using defaults.
- AU-P6. Bazaar body parsed once for quotes and volumes; prices.json written at most every 5 min plus on quit (`BazaarPrices.flushCache`).
- AU-P7. `Progression.facts` caches by item data identity (unchanged stacks are not copied and converted every second).

## Audit fixes, steps 2-4 part 1 (3.63.0)
- AU-A1. `Mod.tick()` counts client ticks; `Mod.rememberActivity` stores the activity worked out at the end of each tick, and drawing code (HUD draw, cooldown overlay) uses `shouldRunForDraw()` / `miningNowForDraw()` instead of recomputing it every frame. Game logic keeps calling `detectedActivity()` fresh. The full `Feature` interface refactor is not done (large, touches every package).
- AU-A2. `core/Menus.title(screen)` strips a menu title once per screen and title object; the 27 readers that stripped it themselves use it. The readers' own open/recheck timers are unchanged.
- AU-A3. `InventoryScanner.skyblockId` caches ids by item data identity (bounded 2048), so the 22 callers stop deep-copying item data.
- AU-A4. `LocationService.tabLines` / `sidebarLines` are read once per tick and shared (immutable lists); `tabArea` uses the shared tab list.
- AU-A5. The chat handler strips each message once and joins / parses the [Sacks] hover once (`CoalTrackerClient.Hovers`).
- AU-A8. `core/Net.HTTP`: one HttpClient (2 daemon threads, follows redirects) for all nine web readers.
- AU-A9. `IoThread.read` runs saved-session scans (History, Compare, loadRecent) on their own thread after earlier writes finish, so saves never wait behind them. The startup backup zip runs on the IO thread (queued before any save) instead of during game start; a pending restore is still applied first, on the game thread.
- AU-A10. The dashboard rebuilds slow pages (Settings, Storage, history and analytics pages and others in `SLOW_PAGES`) every 2 s instead of every 0.5 s; clicks and typing still rebuild at once.
- AU-U3. Search also lists the switches, lists and sliders on feature pages (titled "<page> · <section>"), except Storage and Hours to Afford where the box searches items. Settings description no longer says changes save on close.
- AU-U4. The Session / Lifetime switch only shows on Home, Overview, Profit and Collection. Search hint says "Search settings and pages…".
- AU-U6. The tracker card footer no longer shows the mod version (price source stays).

## Audit fixes: sidebar, prices, HUD cards (3.64.0)
Tige's picks of 2026-12-04 on the audit cards: "8 sections + merged History" and "One rule everywhere".
- AU-U1. Sidebar sections: Live, History, Money, Inventory, You, the skill sections (Mining, Fishing, Dungeons; Foraging, Slayer and Diana now have no pages of their own), Forge, Tools, System. `Group.skill` marks skill sections; the others always show. `Group.GENERAL` stays only for HUD-element grouping in Settings.
- AU-U2. History and Analytics follow the sidebar's skill switch (`Pages.resolved`): All = Account History / Compare Skills, a skill = that skill's page. The 14 old pages stay as enum values in `Pages.MERGED` (hidden), so links, commands, Home cards and tests still work: opening one picks its skill and shows History / Analytics (`DashboardScreen.normalize`). Page heading shows the resolved page's title. Enum names: the mining pages are now `MINING_HISTORY` / `MINING_ANALYTICS`; `HISTORY` / `ANALYTICS` are the merged pages.
- AU-A7. `economy/ItemPricer`: one sell-value rule (tracked materials by their selling setting; NPC mode = NPC; else Bazaar by price setting minus tax, at least NPC; not on Bazaar = AH lowest BIN if above NPC, else NPC). Sacks, Storage, Treasure Chests, Slayer/Dungeons/Diana/Rare drops (through `Slayer.priceOfId`), Minions and other drops use it. Buy-side prices (Hours to Afford, Dungeons chest cost, item list tooltips, craft/forge costs) are unchanged.
- AU-U5. Simple HUD cards: titles in one colour (" · extra" parts muted); "Label: value" lines (label up to 22 chars) draw a muted label left and the value right in semibold, like the tracker card. `CardModel.Line.label`.

## SkyCompanion Loader: auto-update on launch (mod 3.67.0, loader 1.0.0, 2026-12-05)
Tige's request of 2026-12-05 ("like Polar Client": one jar that updates every launch, no restart), approach chosen on the decision card: in-mod loader with restart fallback. Plan in `docs/AUTO_UPDATE_PLAN.md`.
- UL1. Separate jar and mod id (`skycompanion_loader`, Gradle subproject `loader/`). The real mod jar lives in `config/coaltracker/updater/`, never in mods, so Fabric never sees two copies of `coaltracker`.
- UL2. Same-launch loading: in preLaunch, `loader/Inject` parses the jar's fabric.mod.json with Fabric's own parser, creates a `ModContainerImpl`, adds the jar to the Knot class path, adds the container to `FabricLoaderImpl.mods`/`modMap`, registers its mixin configs (decorated with mod id + compat, like `FabricMixinBootstrap`) and its entrypoints. Checked in a real 26.2 client: client entrypoint runs, `ClientLevelMixin` applies, assets (Inter font) and version load.
- UL3. Fallback: if Inject throws, the jar is copied into mods, a toast asks for one restart, and state.json `injectBrokenFor` = that Fabric Loader version keeps the mods-folder mode (updates swapped in when the game closes) until the Fabric Loader version changes.
- UL4. Source: GitHub Releases of the private repo, read with a fine-grained read-only token (Contents: read, this repo only) per PC, saved by `/skycompanion update token` from the clipboard (never typed). Release built by `.github/workflows/release.yml` on push to main when the version has no release yet.
- UL5. Integrity: the asset's SHA-256 `digest` from the GitHub API must match the download, and the cached jar's hash is rechecked every launch. No separate signing key: Actions secrets cannot be set from the cloud sessions, and a key held by CI adds little over "only this private repo can publish".
- UL6. Wait: at most `maxWaitSeconds` (default 5) for the check; if GitHub is slower the cached build loads and a late download is installed next launch (`pending.json`). Offline = last good build.
- UL7. Rollback: current + previous build kept. `/skycompanion update pin <v> | unpin | rollback | on | off`. Old `coaltracker-*`/`skycompanion-*` jars in mods are seeded into the cache and deleted after the game closes (hidden PowerShell waits for the game process on Windows).
- UL8. Network only to api.github.com and the redirect host for the download; token sent only to api.github.com. Nothing touches Hypixel; it all runs before any server join.
- UL9. (2026-12-05, mod 3.68.0 + loader 1.1.0) Tige made the repo public so friends can use the mod without a token. The loader no longer needs a token: without one it calls the GitHub API anonymously (60 requests an hour per IP, one per launch). A saved token is still sent if present. This replaces the token part of UL4.

## Hypixel update readiness, H pack part 1 (mod 3.69.0, app 1.35.0, 2026-12-05)
Tige's pick of the H pack from `docs/FEATURE_IDEAS_6.md` (round 6), after SkyBlock 0.27.3 (2026-11-17).
- HR1. Gemstone block strengths follow 0.27.3: Ruby 2500, Topaz 3500, Jasper/Onyx/Aquamarine/Citrine/Peridot 4000 (checked against SkyHanni-REPO constants/Mining.json). Changed in `BreakTicks`, `upgrade/BlockStrength` and the website's `breakTicks.ts` / `upgrade.ts`; the shared goldens were recomputed with the independent Python formulas. Old sessions are not revalued.
- HR2. "Magical Power" is shown as "Accessory Power" (AP) everywhere in the UI. Code names, save keys (`mpTarget`, `mpOverride`) and the golden `plans` keep the old names so saves stay readable. Rarity table: Divine 28; the Rift Prism special case (+11) is gone because the Rift now has its own bag.
- HR3. Magic Find: since 0.27.3 Hypixel writes the MF star as a font icon (U+E01A). Every reader accepts any symbol before "Magic Find" (`[^\w\s()]* ?Magic Find`). `DropText.cleanName` strips the MF bracket and bonus from item names; `DropLog` cleans names saved by older versions on load and fills `magicFind` from them.
- HR4. Compactors compacting inside sacks (0.27.3) need no change: sack messages are netted since 2.14.0.
- HR5. Waiting: the Accessory Bag tab widget and the Jacobus slot cost need a capture; Mining Remastered (0.28: fractional ticks, 9-tier collections, Copper Ingot) and Pet Growth are on the Alpha only and wait for release.

## Accessory Power per coin, honest version (mod 3.72.0, app 1.37.0, 2026-12-05)
Tige's pick of idea E20 from `docs/FEATURE_IDEAS_6.md`; answers of 2026-12-05: build all four parts, add a highest-tier-only switch, sell-the-old-tier as a switch, website too, bag at 119/121.
- AP1. An upgrade of `accessories/MpPlan` and the website's `planToTarget`, not a new page. Both stay identical through the golden `plans` (new optional `extras`, `slotsBought`, `freeSlotsLeft`, `dropped`).
- AP2. No double buys, always on: after the greedy run, every step of a family before its last new tier is dropped (recombs of a tier that gets replaced included). The family ends the same, so the end AP is equal and the cost can only fall. Prices, slots and AP are then worked out again in the kept order.
- AP3. "Plan: highest tier only" (`Config.accessoryPlanTopTierOnly`, off): new buys only a family's top tier. On Tige's bag it costs more (top tiers are dearer per AP), so it stays a choice.
- AP4. "Plan: sell the old tier" (`Config.accessoryPlanSellOldTier`, off): a new tier's price minus the replaced tier's lowest BIN after the BIN listing fee (1% / 2% from 10M / 2.5% from 100M) and the 1% collection fee above 1M; never below 0. Soulbound or unlisted old tiers sell for 0.
- AP5. Bag slots: the player types the total (`bagSlots`, add-only in accessories.json per profile; 0 = slots not counted). Used = owned ids the catalog knows. A new accessory needs a free slot; a higher tier or recomb does not. With none free, the step also buys +2 slots at `slotPrice` (add-only, default 10M = the wiki's stated maximum per +2) and the second slot is free for the next one. Ranking counts half the +2 price for a new accessory with no free slot.
- AP6. Stat multiplier 29.97 x ln(0.0019 x AP + 1)^1.2 and Tuning Points (AP / 10) are shown now, at the end and per step ("Stats" = % more than now). Display only.
- AP7. The capture tool now also dumps menus titled "Accessory Bag Upgrades" / "Jacobus" so the slot price can be read in a later version. `NumberEditScreen.parse` and the website's `parseMp` accept "10m".
- AP8 (3.75.0, app 1.38.0). "AP to max" (`MissingList.Result.mpToMax`) = per family, the best tier's AP (recombobulated when recombs are on) minus the owned AP, following the soulbound, Rift and discontinued filters; replaces the misleading "AP to gain" card (which only summed the list rows). Golden `cases` carry `mpToMax`.
- AP9 (3.75.0). Buy-and-recomb move: a tier whose plain AP does not beat the owned recombobulated tier, but does once recombobulated, is one move (price + Recombobulator, gain to the recombobulated AP) that becomes two steps. Golden `plans` may give their own `owned`.
- AP10 (4.0.0-beta.13, app 1.40.0). NEU's `talisman_upgrades` misses newer families (Fish Affinity, Haste Talisman, Wolf Artifact, Bingo) and some indirect links (Pesthunter Artifact to Relic), so tiers looked like separate accessories: Max tier only listed several tiers and lower tiers of owned ones showed as missing (Tige, 2026-12-11). `AccessoryCatalog.complete` / website `completeUpgrades` add links between ids sharing a stem along TALISMAN, RING, ARTIFACT, RELIC, HEIRLOOM only when the rarity rises at every step, then close the links transitively. The saved catalog file is unchanged (filled in on load). Hypixel's `TEST_BUCKET_PLEASE_IGNORE` item is dropped. Golden `ladder` checks both.
- AP11 (4.0.0-beta.14, app 1.41.0, Tige's choice of 2026-12-11). One setting: the missing list's Tiers choice (Next tier / Max tier only) also drives the plan's top-tier-only extra; the separate "Plan: highest tier only" switch (Config `accessoryPlanTopTierOnly`, website toggle) is removed.

## Menu reorganization, part 1: Profit Tracker per skill and a skill switch you can see (mod 3.77.0, 2026-12-06)
Tige's request of 2026-12-06 (switching skills barely changed anything; Profit Tracker only covered mining). Proposals in the Claude Doc "SkyCompanion menu and settings reorganization: proposals"; Tige picked option A for all three proposals and every row of the settings table, kept the Classic HUD style, folded Spotify into Settings, and chose local midnight for "today". Part 2 (settings tabs) and part 3 (setting merges) follow in their own versions.
- MR1. Profit Tracker and Collection follow the sidebar skill and the Session / Lifetime switch (`analytics/ProfitScope`, pure and tested). All + Session = today from local midnight (saved sessions started since then plus the running one); All + Lifetime = the top-level (mining) lifetime plus every `activityLifetime`; one skill + Session = the running session if it is that skill, otherwise its newest saved session, labelled; one skill + Lifetime = that skill's lifetime. Nothing is re-priced and no save format changes.
- MR2. Under All the Profit Tracker shows profit by skill (pie or bar) and a table with each skill's time, coins, coins per hour and profit; each rate uses only that skill's own time. One skill shows profit by item (top 2 + Misc, unchanged) and that skill's extras (Mining: chest loot, buffs and events, stash note).
- MR3. Overview is folded into the Profit Tracker (its coins per hour, items per hour and active time cards). The enum and `overview()` stay so links, Home cards and tests keep working; `visible(OVERVIEW)` is false and links go to the Profit Tracker.
- MR4. Saved session files have no inventory / sacks / stash split, so Collection shows totals and rates only when it counts saved sessions (`ProfitScope.Result.sources`).
- MR5. Goals follow the skill: coin goals always show; material goals under each skill that collects the item (`Material.countsIn`); collection and skill goals under their category's skill (Combat under Slayer, Farming/Rift only under All); Coleweight under Mining. A note says how many goals another skill hides.
- MR6. Rare Drops follows the sidebar skill; its own Skill drop-down (and its "Other" filter) is gone. Under All every drop shows.
- MR7. The page heading shows a chip in the skill's colour (`ProfitPages.skillColor`; Mining accent, Fishing blue, Foraging green, Slayer red, Dungeons purple, Diana gold). Worked out when the page is rebuilt, not per frame.
- MR8. With one skill picked its section comes right after Live (Forge after Mining), with its own History and Analytics pages first; the shared History / Analytics entries step aside. So Foraging, Slayer and Diana now show a section too. `Pages.afterSkillChange` keeps History / Analytics on the matching skill and sends a now-hidden page to the Profit Tracker.

## Menu reorganization, part 2: Settings in tabs (mod 3.78.0, 2026-12-06)
- MR9. Settings is one sidebar page with six tabs (`Row.Tabs`, `SystemPages.SETTINGS_TABS`): General (theme, accent, font, animations, icons), HUD (show, numbers, cards, style, opacity, layout per activity, where cards show, cooldown shading), Notifications (toasts and every notice switch), Tracking (session buttons and rules, every skill's end timer, mining areas, pause and efficiency), Prices, Connections (Discord, election data, Spotify). The picked tab is kept while the game runs.
- MR10. Rule: settings decide what the mod does and live in a Settings tab; a feature page keeps only controls for what it shows (sort, filter, period, chart style) and a "Settings: ..." button (`Pages.settingsLink`) that opens the right tab. Moved off pages: Mining Tools notices and cooldown, Buffs & Alerts cookie/God Potion/Filet warnings, Rare Drops toast and screenshot, Calendar election data and Mayor card, Dailies reminder and card, Fishing Luck chat line, Forge collect chat line, the Foraging/Slayer/Diana/Dungeon end timers.
- MR11. Fishing's end timer (`fishingEndMinutes`, 3 min) gets a control for the first time, next to the other skills'.
- MR12. The Mining Settings and Spotify pages leave the sidebar (contents in Tracking and Connections). Their enum values and builders stay; opening them goes to the right tab. The search box looks through every tab (`SystemPages.settingsAll`) plus the feature pages.
- MR13. (3.81.0, part 3) The dashboard top switch is Session / Profile / Lifetime: Profile = `showLifetime` + `lifetimeScope PROFILE`, Lifetime = `showLifetime` + `ALL`. The "Numbers shown" and "Lifetime totals" settings are gone; no config field changed.
- MR14. One "Track mining in" choice (Crystal Hollows only / All mining islands / Anywhere on SkyBlock / Anywhere) writes the old `hollowsOnly`, `miningIslands`, `skyblockOnly` fields, so saves and `/skycompanion` area commands keep working.
- MR15. Notifications: one Off / Toast / Toast + chat row per `ToastKind` (Off / Chat with toasts off). New add-only `Config.noticesOff` (kind names) is checked in `Toasts.notify`; the five kinds with an older switch (ability, fuel, forge, dailies, fishing) keep it in step through `Toasts.on` / `setOn`. Forge profit line, sound, cookie/God Potion/Filet details and rare-drop thresholds stay as their own rows.
- MR16. One "sells as" row per item on the Profit Tracker: Automatic (Prices tab method), "Best item, <method>" (= `priceModeByMaterial`, also set by `/skycompanion price <method> <item>`), or a hand pick (`sellExactByMaterial`). Choosing one clears the other, and the commands clear the hand pick, so only one applies. `sellFromByMaterial` (Hard Stone as Concentrated Stone) is unchanged.
- MR17. Removed controls whose job is done elsewhere: Rough/Flawed gem switch on the Profit page (stays in Prices), Bazaar refresh slider (20 s kept; `/skycompanion refresh` still sets it). Efficiency timings sit in a not-saved "Show advanced" fold; settings search still finds them. Mayor/Dailies/cooldown "shows on" are drop-downs; accessories soulbound is Listed normally / as free / Hidden; Craft Profit locked recipes is Show / Hide / Hide and unknown. Classic HUD style kept (Tige).

## Loadout awareness, idea G35 (mod 3.84.0, 2026-12-06)

- LO1: Tige chose "both, loadout name first": Hypixel's /loadout name when known, else the Wrong Gear saved set matching what is worn exactly (tool ignored, armor required), else unknown. Nothing guessed (rule 3).
- LO2: No capture of /loadout exists. `LoadoutText` patterns are narrow guesses (menu title "Loadout(s)", one item with a "Currently Equipped/Selected/Active" lore line; chat "equipped/switched to ... loadout" starting the line, so player chat never matches). DebugCapture now logs menus with "loadout" in the title. Fix the patterns from the capture.
- LO3: The Hypixel name is remembered per profile with the armor worn 1.5 s after it was read; it stays valid only while that armor is worn, so a hand swap does not keep a stale name.
- LO4: Sessions are split event-driven: `SessionManager.wearLoadout` is called once a second with Wrong Gear's worn reading, and `LoadoutTally` only closes a part when the name changes. Session part `"loadouts":{name:{activeMs,coins}}` is add-only; "" = before a loadout was known. Coins are the session's own saved values, never revalued.
- LO5: History per skill: coins/hr per loadout over saved sessions, best first, loadouts under 1 min left out, Untagged last and never spread.
- LO6: Wrong Gear checks the name instead of the pieces only when at least one loadout is marked right for that skill and Hypixel's name is known; otherwise the old piece check runs.
- LO7: Defaults taken for the open questions (Tige did not object): all three parts (tagging + History, Wrong Gear by name, V26 loadout on the tracker card + recap), mod only, no website. The "pill" is the tracker card subtitle, not a new drawn pill.

## Hypixel's skill colours, idea V25 (mod 3.87.0, 2026-12-06)

- SKC1: Tige chose "accent follows the sidebar skill" (2026-12-06, over the recommended "beside it"). With a skill picked in the sidebar the whole dashboard accent (buttons, toggles, highlights, logo) is that skill's colour; under All skills it is the player's own accent. `DashboardScreen.syncSkillAccent` sets it each frame with one int compare (`SkillColors.dashboardAccent`, `Theme.useAccent`); `removed()` puts the player's accent back, so the HUD and other screens always keep it. Skill chips, the All-skills split, the skill drop-down names and each skill's live coins/hr line use the skill colours too.
- SKC2: Colours are Minecraft chat codes so they match Hypixel: Mining §6 gold, Fishing §b aqua, Foraging §2 dark green, Slayer §c red (Combat), Dungeons §4 dark red (Dungeoneering), Diana §e yellow (not a skill; yellow is free while Hunting is not tracked). Exact codes kept even where dark green/dark red read less well on dark panels. One table: `gui/SkillColors` (pure, tested); `ProfitPages.skillColor` reads it.
- SKC3: `Config.skillColors` (Settings > General > Look, on by default); off gives the 3.86.0 colours (`SkillColors.classic`). "Coins earned" graphs stay green (money), status colours never change. Mod only: the website has no per-skill colours yet.

## SkyCompanion menus: title, pause, options and loading screens (mod 3.92.0, 2026-12-06)

Tige asked whether the mod could reskin Minecraft "like a client" (a Polar Client screenshot as style reference only; Polar is a macro client, so nothing of its name, logo or features is used). Prototypes first (design canvas "SkyCompanion client look prototypes"); Tige picked direction A, the pause menu, the loading screen as shown, the dark crystal background, and only the main Options screen.

- CM1: Each screen is a subclass of the game's own (`SkyTitleScreen extends TitleScreen`, `SkyPauseScreen extends PauseScreen`, `SkyOptionsScreen extends OptionsScreen`). `super.init()` builds the game's buttons, and other mods' buttons (added in `ScreenEvents.AFTER_INIT`) stay in the widget list, so every action and every `instanceof` check works as before. The screens only move the widgets and draw them (`MenuSkin`); layout reruns whenever the widget count changes.
- CM2: The swap happens in Fabric's `ScreenEvents.AFTER_INIT` (`Menus.swap`): only the exact vanilla classes are replaced, the pause menu only when it shows its buttons (not F3+Esc). No Mixin for this.
- CM3: Styled widgets are text buttons and sliders wider than 24; icon buttons, plain text buttons, the skin preview and anything else draw as the game draws them. Slider positions are read from `AbstractSliderButton.value` by reflection (read only); if that fails the slider is drawn without its fill.
- CM4: Title: Realms is hidden (not used for SkyBlock, as in mockup A); a "SkyCompanion dashboard" button is added; side cards (account with the game's `PlayerSkinWidget`, last finished session from `RecapLive.lastFinished`, next event) only when the screen is wide enough (`MenuLayout.sidesFit`). Pause: adds Dashboard and HUD editor (both return to the pause menu via `returningTo`); cards reuse the Home page tiles (`HomePages.tileFor`), rebuilt once a second; the FPS / ping / TPS pills show on servers only. Options: the game's category buttons as a left list plus "SkyCompanion settings"; on the right the game's FOV / Online / Difficulty buttons and seven of the game's own option widgets (render distance, brightness, max framerate, GUI scale, clouds, VSync, fullscreen) so they apply and save exactly as in Video Settings. The screens behind Options stay vanilla (Tige's pick: Sodium replaces Video Settings, and redrawing about a dozen screens was not worth it).
- CM5: Loading screen: the second Mixin (`LoadingOverlayMixin`, approved by Tige on 2026-12-06, draw only). It wraps the background colour lookup, the two Mojang logo blits (first one draws our logo, second is skipped) and cancels the vanilla progress bar drawing in favour of ours. Loading, timing and fades are untouched. No text, because fonts may still be loading. `require = 0` everywhere: a broken target leaves the game's screen.
- CM6 (replaced by CM8 the same day): the first crystal backdrop was painted in code (`BackdropArt`) at half resolution; Tige found it too low quality.
- CM7: `Config.customMenus` (Settings > General > Look, on by default) off gives the game's own menus from the next time one opens; the loading screen follows it too. Cosmetic only: nothing is sent, clicked or changed in the game. Not done on purpose: account switcher (Microsoft login tokens), proxy manager, version selector.
- CM8 (Tige, 2026-12-06: "everything premium"): the backdrop is a 2560x1440 PNG painted offline by `tools/art/backdrop.py` (nebula, faceted glowing crystals, bloom, rim-lit floor, dithered). `Backdrop` reads it and scales it to the window's exact pixel size (`MenuLayout.cover`, cut from the top on ultrawide so the crystals stay) on the IO thread, uploads it on the render thread and draws it 1:1 with one blit; plain `Theme.NAV` for the few frames before. Fixed colours (no longer follows the theme). The pause menu is only its buttons over the game's blur (no panel, cards or pills, Tige's wish). Buttons and cards are glass: see-through fill, faint white edge and top light, accent glow on hover and under the main button.

## First-run setup, idea UX1 (mod 3.111.0, 2026-12-07)

Tige's top pick of round 7 (`docs/FEATURE_IDEAS_7.md`). Pure logic in `setup/FirstRun`, page in `gui/SetupPages`.

- FR1: `Config.hiddenSkills` (set of `Pages.Group` names) instead of a "played" list: empty means everything shows, so old files and any skill added later show by default. It travels in the settings file (Look). The last shown skill cannot be hidden.
- FR2: Hidden is not off. Trackers, sessions and lifetime totals keep running; only the sidebar, skill switch, HUD cards, notices (`FirstRun.skillOf(ToastKind)`) and that skill's Settings rows are hidden. A hidden skill picked in the switch counts as All. The Forge section follows Mining.
- FR3: `Config.setupDone` loads false from old files, so the setup shows once to existing players too (Tige's choice of 2026-12-07); Skip changes nothing because every switch starts as it is. `setupDone` and `setupHintShown` are PC-only (`SettingsFile.NEVER`).
- FR4: The setup is a dashboard page (`Page.SETUP`, not in the sidebar or settings search) built from existing rows, and every control writes the same setting as its Settings tab, so there is one source of truth.
- FR5: One chat line, once, on the first SkyBlock join while the setup is not done ("Press M or /skycompanion setup"). Help text, so chat, not a toast.
## One skill table, idea CH1 (mod 3.100.0, 2026-12-07)

Tige picked the CH list of round 7 on 2026-12-07. Refactor only: no behaviour, colour, text or save file changes.

- CHS1: `data/Activity` is the skill table. Each entry carries what only describes the skill: key, label, own-rate label (`mainLabel`), Hypixel colour (was `SkillColors.hypixel`), Discord colour and emoji (were `DiscordText.COLOR_*` and `icon`), HUD icon item (was in `IconBook.HUD`). Values copied unchanged.
- CHS2: Lists that named every skill by hand are built from the table: `HudLayouts.KEYS`, the dashboard skill drop-down (`SKILL_LABELS` / `SKILL_VALUES`), `Pages.MERGED`, `Pages.resolved`, the History "By loadout" lookup, `Pages.hudSkill` for skill cards, `ProfitPages.activityOf` (now `Group.activity`).
- CHS3: Tracker behaviour (session parts, "active now", own count, gear switches) stays in each tracker and in exhaustive `switch` expressions, so the compiler lists those places when a skill is added. A shared tracker interface was not added: the trackers differ too much for it to remove code without risk.
- CHS5 (CH2, part 1): the /skycompanion tree is split by topic. `Commands` keeps registration, help and the system commands (gui, health, settings, update, debug) plus shared helpers (`say`, `findMaterial`, `describe`); each group file adds its top-level sub-commands in `attach(root)` with their handlers moved verbatim. Brigadier sorts suggestions, so the order of top-level children does not matter. `CommandDocsTest` scans all group files. `DashboardScreen` and `CoalTrackerClient` are split later, after open PRs 8, 16, 18, 20 and 21 are merged or closed (Tige, 2026-12-07).
- CHS6 (CH2, part 2, mod 3.115.0): `DashboardScreen` (2,150 lines) keeps state, layout, input and the Screen overrides (1,280 lines). Drawing moved out verbatim: `DashboardCharts` (pie and graph hover, static), `DashboardWidgets` (loadout, tabs, stepper, storage grid), `DashboardRows` (cards, controls, list rows), `DashboardChrome` (sidebar, top bar, skill list, job bar), `DashboardHome` (Home grid state and tiles), `DashboardDropdown` (open drop-down state, drawing, clicks). Each helper holds the screen as `s`; the screen's protected `font` / `minecraft` are passed through `font()` / `mc()`. Checked in the cloud client: the graphs page with a hovered pie, an open drop-down and the Home grid are pixel-identical to 3.113.0.
- CHS7 (CH2, part 3, mod 3.115.0): `CoalTrackerClient` (861 lines) keeps start-up and event registration (535 lines); the per-tick work (`onTick` and the `tick*` steps, the collection counter, waypoint keys) and the state only they use moved verbatim to static `ClientTick` (354 lines). The menu readers there (stash, collection, account, collection scanner) are now created when the first tick runs instead of at class load; they have no side effects. Checked in the cloud client: a singleplayer world ticks with no errors.
- CHS4: `SkillTableTest` checks every skill end to end (section, pages, HUD card, layout key, icon, colours) and that the website's `backend/src/services/skills.ts` names it with the same rate label, so mod and website cannot drift.

## "A reader broke" alert (G33, mod 3.106.0, 2026-12-05)

Built on the recommended answers while Tige's answers are pending (thread "Add reader broke alert").
- BR1. Feature Health now keeps, per reader, the last 14 local days it matched (`days`) and saw unreadable text (`oddDays`), plus the days each activity ran 10 minutes or more (`activeDays`, keys skyblock/mining/fishing/foraging/slayer/dungeons/diana). All add-only fields in `feature-health.json`; older jars drop them on save, which only delays an alert.
- BR2. Went quiet: a watched reader (`BrokeRule.WATCHED`, readers that fire by themselves whenever their activity runs) that matched on at least 3 of the 5 active days before, then on none of the last 2 finished active days. Today never counts; a match after the last finished active day clears it.
- BR3. Can't read: unreadable text on 2 different days after the last matching day. Any reader except web downloads (being offline is not a broken reader). This is the only alert for menus, because the player decides when to open them.
- BR4. Menus, held items, web downloads, rare lines (drops, level-ups, deaths) and readers tied to a place, buff or tool you can stop using (God Potion, Filet, faction quests, Jacob, fuel, Compact, chests, pet XP) are never watched for going quiet. Tab widget readers are watched; the toast says "or that tab widget is off".
- BR5. One toast per reader per break (toast kind READER, added at the end), a minute after joining SkyBlock, at most once a day per run; three or more at once become one summary toast. `alertedFor` stores the last-match time it was reported for, so it re-arms only after the reader matches again. The toast is switched off like any notice, in Settings > Notifications ("Reader stopped working", 3.81.0 `Config.noticesOff`); the Feature Health page and the report always list "Look broken".
- BR6. Mod only, no website.


## Sparklines on every card, V28 (mod 3.107.0, 2026-12-05)
Tige's pick of V28 from `docs/FEATURE_IDEAS_6.md`. Built on suggested answers; Tige approved the merge on 2026-12-07 without changing them.
- SPK1. The Tracker card already shows a coins/hr line in every activity, so the activity cards show their own main count per hour instead (Fishing sea creatures, Foraging logs, Slayer bosses, Diana burrows) rather than repeating coins/hr. Dungeons is left out (card only in the Dungeon Hub).
- SPK2. `hud/CountSeries` (pure, tested) keeps (active ms, count) points in memory only, one every 15 s of active time like the session samples, halving past 480 points; a count or time going backwards starts it over (new session). Nothing is saved; the session format is unchanged.
- SPK3. Fed from each card's text builder (`HudText.fishing()` etc., a few times a second, not per frame). The line array only changes when a point is added, so `Paint.sparkline` reuses its cached texture.
- SPK4. `Config.cardSparklines` (Settings > HUD, default on, travels in the settings file's HUD part) hides every card line, the Tracker card's included. Lifetime view shows no activity lines.

## Check every pull request, idea RT1 (CI only, no mod version, 2026-12-07)

Tige's pick from round 7. Workflow `.github/workflows/pr-checks.yml`, script `.github/scripts/version-check.mjs`.
- RT1-1: Three jobs on every PR to `main`: mod (`./gradlew build`, mod + loader + all JUnit tests; jar kept 7 days as an artifact, test report on failure), website (`npm ci`, `npm test`, `npm run build` in `website/`), version check. Runs on `pull_request`, never `pull_request_target`, with a read-only token: PR code never sees a secret, and nothing is written to the repo.
- RT1-2: Version rule. If any mod file changed (everything except `docs/`, `website/`, `.github/`, `tools/` and markdown outside `src/`), `version` must be higher than main's. Docs-only and website-only PRs may keep main's version (nothing is released). A version lower than main's always fails.
- RT1-3: Clash rule. Two open PRs may not claim the same version. The older PR (lower number) keeps it and only gets a warning; the newer one fails. Other PRs' versions are read from their head commit through the public API.
- RT1-4: `loader/` changed without a higher `updater_version` is a warning, not a failure (the loader may change only in build files).
- RT1-5: Checks run on each push to a PR, not when main or another PR moves, so a result can go stale. The workflow rule "rebase onto main before merge" reruns them. Making the checks required before merge is a branch protection setting only Tige can turn on.
- RT1-6: CI-only changes take no mod version: they do not change the jar, and the release workflow skips a version that is already released.

## Safety net for bad releases, ideas RT3 + RT4 (loader 1.2.0, mod 3.117.0, 2026-12-07)

Tige's pick from round 7. Rollback rule chosen by Tige on 2026-12-07 ("crash report or 2 failed starts").
- RT3-1: A start the loader injects is recorded in state.json (`launchVersion`, `launchStartedAt`, `launchReached=false`). The loader's own client entrypoint marks it good on the first tick after loading with any menu open (the title screen, or what replaces it: vanilla's first-launch accessibility screen, the mod's setup, another mod's menu) or on joining a world, on a background thread. The mark is the loader's, not the mod's, so a build that breaks in its own init cannot fake it.
- RT3-2: Next start, if the current build's last start was not marked good it counts as failed. Rollback (`Cache.swap`) when a Minecraft crash report (`crash-reports/crash-*.txt`) or JVM crash file (`hs_err_pid*.log`) was written at or after that start, or after `rollbackAfterStarts` failed starts in a row (default 2). Closing the game during loading once never rolls back.
- RT3-3: The failed build is kept as `badVersion` and the update check skips it until a newer release; a toast says "X didn't start, using Y". A pin to the bad build is cleared at rollback; pinning it again by hand tries it again (pins bypass the skip).
- RT3-4: Only guards builds the loader injects. Copies loaded from the mods folder (old install or the inject fallback) are not guarded and clear the launch mark. With no previous build there is nothing to go back to; a toast says the build may be broken.
- RT3-5: Settings in updater.json (`rollbackAfterStarts`, 0 = off; `rollbackOnCrashReport`). A new loader version: installed by hand once (replace `skycompanion-loader-*.jar`).
- RT4-1: Every step of `ClientTick` runs through `health/TickGuard`, so no exception leaves the client tick. Each top-level group (`tickInput` ... `tickActivity`) is wrapped in `TickGuard.core` as the last net; side features inside are wrapped in `TickGuard.run`.
- RT4-2: A side feature (HUD, ping, Coleweight, Spotify, capture, cooldowns, routes, efficiency, prices, notices ...) that throws 3 times within 60 s is paused until restart (or Resume on Feature Health) with one toast (`ToastKind.PAUSED`, switchable in Settings > Notifications). Pauses are in memory only.
- RT4-3: Core steps (saving, location, tracker, sessions, collection counter) are never paused, only counted, with one toast when they keep failing: a paused tracker would silently lose counts.
- RT4-4: Hypixel text readers keep `Health.guard` (recorded on Feature Health, never paused). Each failing step logs its first stack trace once per run. `OutOfMemoryError` and other VM errors (except stack overflow) are rethrown.

## Hitbox outlines (mod 3.114.0, 2026-12-06)

- HB1: Tige's request of 2026-12-06: hitboxes for visible entities only, never through walls, drawn like the route waypoints. `hitbox/HitboxRenderer` on Fabric `LevelRenderEvents.BEFORE_GIZMOS` with vanilla `Gizmos.cuboid` (same as `RouteRenderer`), but **never** `setAlwaysOnTop()`: boxes are depth tested like F3+B, so a block hides the part of an entity behind it. There is no through-walls setting and none may be added (Hypixel: no seeing through blocks; project rule: no ESP).
- HB2: Invisible entities are never boxed whatever is picked: Hypixel's 2021 SkyBlock ruling bans showing invisible entities (ghosts, Fels), which vanilla F3+B does. This also skips Hypixel's invisible nametag armor stands. The player's own box is never drawn. Rules in `hitbox/HitboxRules` (pure, tested).
- HB3: Tige's answers (2026-12-06): one choice Mobs / Players / Dropped items / All entities (`Config.hitboxShow`, Mobs by default; Players = other players and Hypixel's player-shaped NPCs). "Special mobs only" (Tige's choice on 2026-12-06, "Diana included", knowingly bending the no-highlighting rule and the Diana "no Inquisitor alerts" rule for this switch only; still never through walls): `hitbox/SpecialMobs` (pure, tested) reads nametags for slayer bosses, sea creatures (`FishingText.creatureNames`) and Diana mobs (`DianaText.Mob.named`), each group switchable; `HitboxRenderer.tick` matches every 10 ticks each nametag stand to the nearest living mob under it (reader `world.nametag`). Player-shaped mobs (Inquisitor) count. No sound, chat or toast alert is attached to it.
- HB4: Settings > General > Hitboxes: switch (off by default), range 8 to 128 (8 chunks, Hypixel's view distance; default 24), outline colour Accent (default) / Custom (picked with the colour editor) / Rainbow (4 s hue cycle), optional fill. Key `key.coaltracker.hitboxes` (unbound) toggles it with an action-bar line like F3+B. Works anywhere (Tige), not only on SkyBlock.
- HB5: Boxes are interpolated between ticks (partial tick) so moving entities do not jitter. Reads only entities the client already has; sends nothing. `-Dcoaltracker.preview=HITBOX3D [-Dcoaltracker.previewHitbox=ALL|PLAYERS|ITEMS]` makes a singleplayer world with mobs, an invisible zombie, an armor stand and a dropped item; `previewHitbox=SPECIAL` puts a "Minos Inquisitor" nametag stand over the cow.

## Beta version numbers (mod 4.0.0-beta.1, 2026-12-07)

- BV1: Tige's request of 2026-12-07: the mod is labelled beta because many features are not yet confirmed in game. Version jumps from 3.117.0 to `4.0.0-beta.1` (Tige's pick). Only the display is prettier: `UpdaterInfo.label` turns "4.0.0-beta.1" into "4.0.0 Beta 1" for the dashboard sidebar pill, the title screen and the menu footer (`Ui.versionLabel`). Files, session `modVersion`, settings files, releases and the loader keep the real version string.
- BV2: Bumps from here: every mod PR takes the next beta, `4.0.0-beta.2`, `4.0.0-beta.3`, ... (no leading zeros; beta.10 sorts after beta.9). Leaving beta later means `4.0.0` (newer than every 4.0.0-beta.N). Releases are tagged `v4.0.0-beta.N` and published as normal releases marked Latest (`--latest`), never as GitHub pre-releases, because the loader asks for `releases/latest`, which skips pre-releases. Jar: `skycompanion-4.0.0-beta.N+26.2.jar`; Fabric reads `4.0.0-beta.N+26.2` as a valid SemVer.
- BV3: The PR version check (`.github/scripts/version-check.mjs`) compares the SemVer way (pre-release lower than its release, numeric parts numerically). The loader needed no change: it never compares versions (it takes whatever `releases/latest` is, and the crash guard's bad-build skip is an exact string match), so loader 1.2.0 handles betas as is and nothing has to be installed by hand. Its unused `Versions.compare` stays numbers-only; if a later loader ever compares versions it must handle pre-releases first.

## Art pack, smaller updates, idea PF1 (loader 1.3.0, mod 4.0.0-beta.2, 2026-12-08)

Tige's choice of 2026-12-08: keep the full 2560x1440 picture (he plays at 1440p) and stop downloading an unchanged picture with every update. The loader change and its manual install were approved by Tige.
- PF1-1: The menu backdrop (2.7 MB, more than half the 4.9 MB jar) moved from `src/main/resources/assets/...` to `src/art/menus/backdrop.png`. It ships as its own release asset `skycompanion-art.zip`, built by Gradle `artZip` with stored entries, no timestamps and a fixed order, so unchanged pictures give the same SHA-256 every release. Mod jar: 4.9 MB to 2.2 MB.
- PF1-2: Loader 1.3.0 (`loader/Art`) reads the art asset from the same release JSON it already fetches (no extra API call), compares GitHub's SHA-256 digest with `config/coaltracker/updater/art/current.json`, and downloads only when they differ or a cached file no longer matches its recorded SHA-256. A release without the asset (all releases before 4.0.0-beta.2) changes nothing; those jars still contain the picture.
- PF1-3: The art download runs after the jar on the update thread and does not count against `maxWaitSeconds`: the launch waits for the jar only. If the game moves on first, the pack lands in the background and the menus pick it up within 30 s.
- PF1-4: Safe unpacking: the zip is checked against GitHub's digest first, then unpacked into a new folder `art/<12 hex of its SHA-256>/` (plain relative names only, no `..`, at most 64 files and 64 MB), and `current.json` (folder + each file's SHA-256) is replaced last through a temp file. A file the mod has open is never overwritten (Windows refuses that). Older folders and partial downloads are removed when not in use. A bad or failed download keeps the previous pack.
- PF1-5: The mod (`updater/ArtFiles`) checks a file's SHA-256 against `current.json` before reading it on the IO thread. Missing or damaged: `Backdrop` draws plain `Theme.NAV` (as before the first load) and tries again every 30 s; never a crash. Players without the loader (a jar copied into mods by hand) get the plain colour. The dev client reads `src/art` through `-Dcoaltracker.artDir`. The `updater` folder was already left out of save backups.
- PF1-6: Lossless re-encode of the backdrop with optipng -o7 (2.68 MB to 2.48 MB): every pixel checked identical against the original (RGB, 2560x1440). The fonts (three 25 KB TTFs, 75 KB) stay in the jar: they compress well and are read by Minecraft's font loader, so moving them would save almost nothing.

## Cost per feature, idea PF2 (mod 4.0.0-beta.3, 2026-12-08)

Tige's pick of PF2 (revives G31) on 2026-12-08. Built on the recommended answers to the five scope questions asked in the thread; change here if Tige answers differently.
- PF2-1: Timed: every `ClientTick` step (through `TickGuard.run` / `core`, so every new step is timed automatically), every HUD card (per element in `HudManager.draw`), and the frame drawing registered in `CoalTrackerClient` (HUD outside cards, cooldown overlay, cookie/buff and wrong gear warnings, route lines, hitbox outlines). Hypixel text readers are not timed separately; they run inside the tick steps and chat events.
- PF2-2: Always measuring, no setting: one `System.nanoTime` pair per run, ids and labels are constants (no strings built per frame), memory only, nothing saved. Cleared on restart.
- PF2-3: Each row shows the average and worst run and the time per second of play over the last minute (60 one-second buckets, `health/CostBook`, pure, `CostBookTest`). Times are a feature's own: nested timings (a core group around side steps) are subtracted from the group (`health/Costs`).
- PF2-4: A feature is flagged red when its average run is over 1 ms. Flagged on Feature Health only, no toast.
- PF2-5: Feature Health shows the total ms per second and share of time, the top 12 (all flagged ones always) with a Show all button. The report file (`/skycompanion health export`) adds the full cost table.
- PF2-6: Vanilla's own rendering, other mods and chat events are not measured; this answers "which SkyCompanion feature costs FPS", not total frame time. Spark remains the tool for that.

## Odd session flag, idea DS3 (mod 4.0.0-beta.4, 2026-12-08)

Tige's pick of DS3 on 2026-12-08. Built on the recommended defaults below; change here if Tige answers differently.
- DS3-1: A session is odd on its own when it has negative numbers, ends before it starts, has over 24 h of active time, or more active time than the time between its start and end plus 1 minute. Running and unfinished sessions are never judged.
- DS3-2: Rate rule: coins/hr over 5x the median of the other normal sessions of the same kind (same skill; for mining the same mining method), counting only peers of 10+ minutes, and only when there are 5 or more of them. A median, not the best, so one record does not move the line. A very lucky drop can trip it; the player marks it fine.
- DS3-3: Left out of: averages and records (`Analytics.average`, `bests`, so the recap "vs average", Discord's average and every History/Analytics page), the Coach baseline, goal ETAs and What to Mine (`Goals.forProfile`), Hours to Afford and Compare Skills. Not left out of totals (lifetime, Profit Tracker today/all time, weekly totals): the coins were earned or at least recorded, and rule 3 says never drop quantities.
- DS3-4: Session files never change. "It's fine, count it" adds the id to `session-flags.json` (`{"formatVersion":1,"fine":[...]}`); "Leave it out again" removes it. Backed up with every other save.
- DS3-5: Judged over the newest 200 sessions History holds. Older sessions (only in Compare Skills' all-time view) are not judged.
- DS3-6: Settings > Tracking switch "Leave odd sessions out of averages", on by default; off = every session counts as before.
- DS3-7 (app 1.39.0, Tige 2026-12-08: "the website should leave them out too", 5x confirmed): the website runs the same rules (`services/oddSessions.ts`; both sides pass `odd-golden.json`, in `src/test/resources` and `website/backend/test/fixtures`). It judges every imported session (the mod only its newest 200). Left out of: `aggregate` per-hour rates (totals keep every session; `oddSessions` counts the ones left out), best/worst and records, Performance trend and rankings, goal ETAs (`recentRate`), the Coach baseline, Compare Skills and the weekly report's best session and best rate.
- DS3-8: The website only reads the choice: "fine" ids from each source's `config/coaltracker/session-flags.json` (matched on the file's `id`), and the mod's `oddSessions` switch from `config/coaltracker.json` (off in any source = off). Marking fine is done in the mod; the website's session page says so. Changes show within 30 s (the analytics cache).

## Save doctor, idea DS1 (mod 4.0.0-beta.6, 2026-12-08)

Tige's pick of DS1 on 2026-12-08. Built on the recommended answers below; change here if Tige answers differently.
- DS1-1: Checked at game start only, inside `Backups.startup`, after a staged restore and before any save is read, on the startup thread like the restore (the files must be judged before their owners load them). Not while the game runs: live stores write their files in place, so a check mid-write could see a half file, and the in-memory copy rewrites it anyway.
- DS1-2: What is checked: every `.json` file a backup would hold (`BackupCore.included`, so caches, the item repo, exports and the loader folder are skipped), the settings file and `coaltracker-lifetime.json`. Other file types are skipped.
- DS1-3: Broken means empty, only whitespace or NUL bytes (a crash mid-write), or not valid JSON read leniently like the saves themselves (`JsonReader` with `Strictness.LENIENT`, `skipValue`, then end of document). It is streamed, not built into a tree. Files that read as JSON but hold odd values are left to their own save code.
- DS1-4: A broken file is moved, never deleted or repaired, to `config/coaltracker-backups/broken/<yyyyMMdd-HHmmss>/<entry name>`. Its owner then starts it fresh as if it were missing (for the lifetime file this matches rule 1: created only when missing). The broken folder is never pruned. If a move fails, the file is left where it is and behaves as before.
- DS1-5: Each finding records the newest backup with a readable copy. That backup is pinned: `BackupCore.prune` skips it until the finding is restored or dismissed, so the good copy cannot age out of the 7-day rotation.
- DS1-6: Restore from the Backups page stages a file-only restore (`restore-pending.json` gains `only`; older versions ignore it and would restore the whole backup, with `lifetime` true only when the lifetime file is listed). It applies on the next start with the usual pre-restore backup; the result's `only` closes the finding. Restoring puts that backup's copy back, so lifetime totals return to the backup's numbers (nothing is added; rule 3).
- DS1-7: One toast per start (`ToastKind.SAVES`, at the end of the enum, its own Off / Toast / Toast + chat row) after joining a world, and a log line per file. Findings are kept in `coaltracker-backups/save-doctor.json` (not backed up, not a save).

## Reset clock, idea G36 (mod 4.0.0-beta.7, 2026-12-09)

Tige's pick of G36 on 2026-12-09. Built on the recommended scope; change here if Tige answers differently.
- RC1: Only resets on a known clock time are listed: daily reset (midnight US Eastern, the same `DailyText.nextReset` the Dailies use), Booster Cookie end (`BuffBook.cookieLeft`, only when known) and Election over (the `SbEvent.ELECTION_OVER` day, Late Spring 27). Never an invented time (rule 3).
- RC2: Not listed, unlike the idea text: the Experimentation Table has no 00:00 GMT reset (the wiki, read 2026-12-09, says each of its 3 charges comes back 24 h after use), the free Rift infusion is every 4 h on the player's own timer (up to 3 stored), and Bits payouts also depend on the player. These need a capture of their text before they can be shown; Bits are dropped.
- RC3: Events on the SkyBlock calendar (Starlyn contest, Dark Auction, Jacob) stay on the Next event card and Coming up list; the reset list does not repeat them.
- RC4: `calendar/Resets` is pure (`ResetsTest`). Shown as Home card `RESETS` (not in the default card set; added from the Home card list) and a Resets block on the Calendar page. No HUD card, no reminders, no setting.

## Gem value per block, idea M26 (mod 4.0.0-beta.8, 2026-12-09)

Tige's pick of M26 on 2026-12-09. Built on the recommended scope; change here if Tige answers differently. Facts from the wiki Gemstone, Gemstone Fortune and Mining Fortune pages, read 2026-12-09.
- GV1: Breaking-time value is an estimate (no walking, vein finding or the 5-minute regrowth), so it is never mixed into What to Mine's measured ranking: it is its own table on Break Ticks (all gems) and a separate, labelled top-5 block under What to Mine.
- GV2: NPC prices per form come from Hypixel's public items list the mod already downloads for sacks (`Sacks.index().npc`, no new request), falling back to `materials.json`. Only forms with a table NPC price above 0 can use it, so nothing the table never sells to an NPC starts selling. `PriceManager.npcPerUnit(Material)` is the one place; the session file's `npcValue` uses it too.
- GV3: The table's rough gem NPC prices are corrected to the 2026-10-29 values (Ruby 3; Amber, Amethyst, Jade, Opal, Sapphire 4; Topaz 5; Jasper, Aquamarine, Citrine, Onyx, Peridot 6), Flawed x80 and Fine x6400 as before. The idea text's "4 to 6" was only the Glacite gems.
- GV4: Rough per block = 4 (3 to 5) x (1 + (Mining Fortune + Gemstone Fortune) / 100) x (1 + Pristine% x 79), priced per Rough with `PriceManager.perUnit` (selling methods, sells-as and the Rough/Flawed skip all apply). Missing stats count as 0 and the page says so.
- GV5: Fortune and Pristine scale every gem alike, so they never change the order; the ranking is price per Rough divided by break ticks from `BreakTicks` (tab speed + Professional + full Flow State). Without a speed the gems rank by coins per block; unpriced gems go last.
- GV6: `ticks/GemValue` is pure (`GemValueTest`). No HUD card, no setting, no Home card, no website page in this version.

## Rule guard, ideas RL1 + RL2 (mod 4.0.0-beta.9, 2026-12-09)

Tige's pick of RL1 + RL2 on 2026-12-09. Tige kept route waypoints' "Show through walls" as a named exception (card, 2026-12-09); the rest is on the recommended scope.
- RG1: `rules/RuleGuardTest` scans `src/main/java` and `loader/src/main/java` with comments ignored. It fails on: packets sent to the server (`Serverbound*`, `connection.send`), custom network channels, chat or commands sent, menu slot clicks, block/item/entity actions (`useItemOn`, `attack`, `startDestroyBlock`, `player.drop`, ...), simulated key or mouse input, drawing through walls (`setAlwaysOnTop`, depth test off, glowing outlines), any network client other than `core/Net` and the loader's `GitHub`, and Hypixel player-API paths in strings. It runs in `./gradlew build`, so PR checks show a red X before a merge.
- RG2: Allowed places are named in the test with the reason and approval: the Server card ping in `server/ServerStats` (2026-12-06), the Storage preview's passed-on click in `backpacks/StorageOverlay` (ST9) and route waypoints through walls in `routes/RouteRenderer` (2026-11-22, kept 2026-12-09). A new exception needs Tige first. An exception that stops matching also fails, so the list cannot go stale.
- RG3: Exactly the two approved Mixins: `coaltracker.mixins.json` lists only `ClientLevelMixin` and `LoadingOverlayMixin` (client list only), `fabric.mod.json` names only that config, no other class has `@Mixin`, the loader has none, and there is no access widener.
- RG4: `core/NetRules.ALLOWED` is the one list of web hosts: api.hypixel.net (only `/v2/resources/skyblock/`, `/v2/skyblock/bazaar`, `/v2/skyblock/auctions`), the NEU and SkyHanni repos on raw.githubusercontent.com / api.github.com / github.com (repo paths only), ninjune.dev `/api/`, accounts/api.spotify.com, *.scdn.co and *.spotifycdn.com (covers), discord.com / discordapp.com `/api/`. https only. The test checks every web address in the source against it; link-only addresses the mod never fetches (mc-heads.net avatar in the Discord post, the preview's made-up cover, Spotify's local 127.0.0.1 sign-in return) are named in the test.
- RG5: `Net`'s client is private; every request goes through `Net.send` / `Net.sendAsync`, which refuse an address `NetRules` does not allow (a `Net.Refused` IOException, a log line) before anything is sent. Redirects followed by the client are not re-checked (GitHub archive downloads redirect to codeload.github.com).
- RG6: `core/NetLog` counts requests and refusals per host for this run (memory only, never saved or sent; host names only, never full addresses, since a webhook link is a secret). Feature Health shows "Web hosts this run": refused hosts first in red with the reason, then each host with its request count and last time.


## New-data dots, idea NV3 (mod 4.0.0-beta.10, 2026-12-09)

Tige's pick of NV3 on 2026-12-09; "Log pages only" chosen on the scope card.
- ND1: Only log pages get a dot: Rare Drops (a new drop), History (a session saved as finished), Dungeon Runs (a run started), Forge Ledger (a forge collected), Trophy Fish (a trophy fish caught). Live pages change every second and menu pages (Storage, Sacks, Accessories, Minions) change right after the player saw the menu, so a dot there would say nothing.
- ND2: Rare Drops and History follow the sidebar skill, so their dots are per skill: a fishing drop shows a dot under All and Fishing, not under Mining. Opening the page under a skill clears that skill only; under All it clears every skill. Drops outside a skill ("other") show only under All.
- ND3: The open page clears its own dot (checked while the sidebar draws, int operations only, no allocation); a new entry while the page is open never shows a dot.
- ND4: Dots survive a restart in `config/coaltracker/new-data.json` (page names and skill keys, written on the IO thread only when the marks change). Switch "New-data dots" in Settings > General > Look, on by default.
- ND5: The dot is a 2.5 px circle in `Theme.ACCENT` at the right end of the row. No count, no dot on the skill drop-down or section titles.

## Keyboard and Back, idea NV1 (mod 4.0.0-beta.11, 2026-12-09)

Tige's pick of NV1 on 2026-12-09.
- KB1: Back and Forward work like a web browser: opening a page or switching the sidebar skill records the place you left (page, skill, Settings tab, scroll) and clears Forward. At most 30 places each way, kept in memory until the game closes (not saved). Pages hidden since are skipped. The first-run setup never records and Back is off there.
- KB2: Back is Alt+Left, Backspace (only when no search is typed), the mouse back side button and a small arrow left of the page title that shows only when there is somewhere to go back to. Forward is Alt+Right and the mouse forward button; no Forward arrow, to keep the header clean.
- KB3: Up / Down scroll one wheel notch (18 px), Page Up / Page Down a window less two notches, Home / End to top and bottom. Ctrl+Up / Ctrl+Down open the previous / next page in the sidebar list (wrapping). Keys 1 to 6 pick the Settings tab on the Settings page.
- KB4: Every key is ignored while the search box has focus, and an open drop-down or skill list closes on the key as before. Keys only move the dashboard; nothing reaches the game and no input is simulated.
- KB5: Tab / Shift+Tab focus between controls was left out in this version (recommended on the scope card; it can be added on top later).

## Where does this number come from, idea AC2 (mod 4.0.0-beta.12, 2026-12-10)

Tige's pick of AC2 on 2026-12-10. Scope questions asked in the thread; built on the recommended answers while waiting.
- NS1: Dashboard only. HUD cards can only be hovered with chat open, so they get no tooltip (can be added later).
- NS2: The box shows while Shift is held over a number; a plain hover shows nothing new. Item tooltips keep priority over it.
- NS3: Coin numbers first: Profit Tracker cards and tables (by skill, selling methods), Home "Coins per hour" and "Coins today", Mining Analytics (session rate, best rate, previous, average, personal bests), Mining History (list rows and session cards), What to Mine (top card and ranked rows). Other numbers have no source yet; a page adds one with `.from(...)` on a `Row.Card`, `KeyValue`, `Table`, `Pick` or `Tile`.
- NS4: The lines are text from data the page already has (`analytics/NumberSource`, pure and tested; `gui/Sources` glue). It never calculates a number of its own, so it can only explain, never disagree. Built lazily: a page build adds one lambda per number, the lines are built only while Shift is held and kept until the mouse moves to another number.
- NS5: A coin box lists the page's scope line, the per-hour rule (active time only), that items are valued when picked up and never revalued, today's Bazaar age (yellow past `PriceManager.STALE_MS`, red when never loaded), items by inventory / sacks / stash, unresolved stash items (running session only, rule 3), the top 5 items with earned-each and today-each price and rule, other drops and typed-in expenses. An average lists sessions and active hours behind it and the odd (DS3) and under-10-second sessions left out, counted the same way `Analytics.average` does.
- NS6: Mod only, no website change.

## Setting descriptions behind Shift (mod 4.0.0-beta.16, 2026-12-13)

Tige's request of 2026-12-13: small settings took lots of room because of their description. Scope questions asked in the thread; built on the recommended answers while waiting.
- SH1: Every control card (switch, drop-down, slider, colour picker) on every page shows only its name; the grey explanation shows as a tooltip while Shift is held over the card. One layout for all controls keeps them consistent.
- SH2: Only grey notes (`Theme.MUTED`, `Theme.DIM`) are hidden. Warnings and live status in any other colour (for example "No webhook yet", "Your lifetime totals will be replaced") stay on the card, so nothing that needs attention needs Shift.
- SH3: A small outlined Shift-key arrow after the name marks cards that have more (dim, brighter on hover, accent while Shift is held); cards without a description show none. The Settings page header (and search header) says "Hold Shift over a setting for more."
- SH4: The first-run setup page keeps every description shown, since it is the walkthrough for new players. Search still finds settings by words in the hidden text. Tooltip lines are built at layout, not per frame.

## Player model on the Account page (mod 4.0.0-beta.17, 2026-12-13)

Tige's request of 2026-12-13: a render of their own character, wearing their current armor, on the Account page, if it does not cost too much performance. Scope questions asked in the thread; built on the recommended answers while waiting.
- PM1: Drawn with the game's own inventory preview call (`InventoryScreen.extractEntityInInventoryFollowsMouse`) on the local player, so armor, held item, skin and cape show exactly as worn. One extra entity per frame, only while the Account page is on screen; no tick work, no Mixin, nothing read beyond the local player, no packets.
- PM2: Head and body follow the mouse like the inventory. The figure sits in a panel at the top left of the page; the four account cards (account, profile, SkyBlock level, skill average) move into a 2 x 2 grid beside it (`Row.Avatar`, drawn by `DashboardWidgets.drawAvatar`). Held item shown, as in the inventory.
- PM3: Outside a world (no player) the panel says "Join a world". Account page only; no setting, since it costs nothing anywhere else.
## Dashboard reorganization (mod 4.0.0-beta.18, 2026-12-13)

Tige asked what the skipped "bigger dashboard redesign" (round 8) would mean, then picked option A plus pins and the search jump from option C of the mockups (https://claude.ai/artifact/1H9DP18qSMuKyDStvRRU4w). The look is unchanged.
- DR1: Five kinds of sidebar section instead of eleven: Now (Home, Profit Tracker, Collection, Goals, Dailies, Calendar, Buffs & Alerts), the skill sections (only the picked skill's, or every skill under All), History, Items & Money (Hours to Afford, Craft Profit, Storage, Sacks, Accessories, Minions, Item List) and Me & Settings (Account, Pets, Wrong Gear, Settings, Feature Health, Backups). `Pages.Group` constants LIVE, MONEY, INVENTORY, YOU, TOOLS and SYSTEM became NOW, ITEMS and ME; no page or group name is saved, so nothing on disk changes.
- DR2: The Forge pages (Forge Ledger, What to Forge) sit in the Mining section. `Group.FORGE` stays only so the first-run setup keeps hiding the Forge with Mining.
- DR3: Right-click a sidebar page to pin it; right-click again to unpin. Pinned pages show first, in pin order, and keep their own row in their section too. At most 12. `Config.pinnedPages` (page names) travels with the settings file (Look).
- DR4: A Recent section under Pinned shows the last three pages opened (newest first, pinned pages left out, merged History / Analytics pages count as their sidebar page). `Config.recentPages` keeps six and never travels (`SettingsFile.NEVER`); Settings > General > Look "Recent pages in the sidebar" turns the section off.
- DR5: In the search box, Enter opens the first page whose name starts with (else contains) what was typed. Search already listed pages and settings; items stay on the Storage and Item List searches.
- The sidebar rows are a `Pages.NavEntry` list cached in `DashboardScreen.nav` when the nav is laid out, so drawing and clicks build nothing per frame. Pages with a skill hidden or not picked drop out of Pinned and Recent until they show again.

## Rules page for friends (idea RL3, mod 4.0.0-beta.19, 2026-12-14)

Tige's pick of 2026-12-14 ("add RL3"). A plain "What SkyCompanion never does" page for friends who install the mod. Scope questions asked in the thread; built on the recommended answers.
- RP1: Page `RULES` ("What it never does" in the sidebar, "What SkyCompanion never does" as heading) in Me & Settings after Feature Health; the General section has had no pages since 4.0.0-beta.18. Static, so it is in `DashboardScreen.SLOW_PAGES`.
- RP2: The words live in `rules/RulesText` (pure, `RulesTextTest`): the "never" list from CLAUDE.md's "Never build" and rules, what it reads, and the exceptions Tige approved named openly (Server card ping, storage preview click, route waypoints through walls, hitbox outlines incl. special mobs, the two Mixins). Changing a rule or adding an exception means updating this page too; `RulesTextTest` pins the exception list.
- RP3: "What it contacts online" is built from `core/NetRules.ALLOWED` (the list `Net` refuses everything else with) plus the loader's GitHub check, so it cannot drift; hosts with the same reason share a line. A button opens Feature Health (hosts contacted this run).
- RP4: Linked from the first step of the first-run setup (one line and a button). No chat command. Ends with a line that Hypixel says every mod is used at your own risk.

## Remember scroll and filters per page, idea NV4 (mod 4.0.0-beta.20, 2026-12-14)

Tige asked for NV4 on 2026-12-14. Scope asked on a card; Tige picked "Same, saved across restarts" (2026-12-14).
- PG1: Every dashboard page remembers how far it was scrolled. Coming back to it, by the sidebar, Ctrl+Up / Down, a settings link or reopening the dashboard, lands at the same spot (cut to the page's length if it got shorter). Clicking the page you are already on still goes to the top.
- PG2: Pages whose numbers follow the sidebar skill (`ProfitPages.SKILL_AWARE`, History, Analytics) remember one scroll per skill; other pages one scroll for all skills. Each Settings tab has its own. Settings search results and the first-run setup are not remembered.
- PG3: The item search on Storage and Afford (the pages where the search box searches items) is remembered per page. The settings search still clears when you leave a page.
- PG4: Chart style, Misc and the sort lists were already saved settings and are left as they are.
- PG6: Scroll, item search and the six page filters that are not settings (Feature Health "Show", Dungeon Runs range, Compare period, Trophy "missing only", cost "show all", MP plan) are saved in `config/coaltracker/page-memory.json` (`gui/PageMemory.SAVED`) when the dashboard closes, read on the IO thread at start and put back on the first dashboard open. A saved filter value that no longer fits is ignored. Deleting the file only resets places; it is backed up with the other config files.
- PG5: Back / Forward (NV1) keep their own stored scroll and still restore it.

## Will-o'-wisp range sphere (mod 4.0.0-beta.21, 2026-12-16)

Tige's request of 2026-12-16: a sphere around your own Will-o'-wisp showing its area and when you are outside it, colour and opacity adjustable. Hypixel's allowed-mods list excludes "distance/range indicators" from the HUD category; Tige chose on a card (2026-12-16) to build it anyway ("Build it as asked").
- WS1: Game facts from the Hypixel SkyBlock wiki (2026-12-16): the Will-o'-wisp (item id `WILL_O_WISP`, LEGENDARY support item, 0.24.2) gives up to 10 players within a 30-block radius its mining buffs, or everyone in the Glacite Mineshafts; if lanterns overlap only the higher rarity one counts. Duration and how the placed wisp looks in the world are not on the wiki.
- WS2: Which wisp is yours: `UseItemCallback` and `UseBlockCallback` note a right-click with the Will-o'-wisp in hand (both always return PASS; nothing is changed or sent). The nearest entity named like "Will-o'-wisp" (letters only, so pet names like "Frost Wisp" do not match) that appears within 6 blocks of that spot in the next 5 s, and was not there at the click, is yours. If none appears, the sphere sits where you used it until another wisp use or a world change (no duration is guessed). The name match is unconfirmed until a capture shows the placed wisp (reader `world.wisp`; the capture tool now logs named entities within 8 blocks).
- WS3: Look: a 12 x 24 sphere of see-through quads (`Gizmos.rect`) and every other ring and meridian as lines, Shell only (default, Tige's answer of 2026-12-16: "just a shell with no wireframe") / Shell + lines / Lines only. Never `setAlwaysOnTop()`: blocks hide the parts behind them. Points of the unit sphere are worked out once.
- WS4: Inside colour (cyan) and outside colour (red), each picked with the colour editor; one opacity slider 5 to 100% (default 15%) for the shell, lines drawn stronger (30 + 2 x opacity %).
- WS5: Outside cue: the sphere turns the outside colour, and one `ToastKind.WISP` notice "You left your Will-o'-wisp's range" (Off / Toast / Toast + chat in Settings > Notices). It can fire again only after you come 1.5 blocks back inside, so standing on the edge does not spam.
- WS6: Shown only on SkyBlock in the Crystal Hollows and `Mod.MINING_ISLANDS`, never in the Glacite Mineshafts (the wisp covers the whole shaft). Off by default. Other players' wisps get no sphere.
- WS7: Tige answered the scope questions on 2026-12-16: own wisp only, outside colour + one notice, hidden in Mineshafts, off by default on the mining islands, all as built; plain shell instead of shell + lines.
- WS8 (4.0.0-beta.22): Tige asked for a rounder sphere (2026-12-17). Detail raised from 12 x 24 to 32 x 64 segments (each under 3 blocks wide at 30 blocks), lines every 4th ring and meridian; the points are built once per wisp position instead of every frame.

## Renamed items, minions and recipes after 0.28 (idea U9, mod 4.0.0-beta.24, 2026-12-17)

Tige's pick of U9 from round 9 (2026-12-17). Scope asked on a card: Tige chose "Yes, fix all of it", so the hopper renames, the hopper rate and the new minions are in too. Facts from the 0.28 patch notes (wiki Changelog/2026/December 8), the wiki's item and minion pages and Module:Minion/Data, Hypixel's items resource and the NEU repo, all read 2026-12-17.
- RI1: Enchanted Sponge is 160 Sponge and Enchanted Wet Sponge 160 Enchanted Sponge (was 40 and 40): `materials.json` units 160 / 25,600 and `collection-catalog.json` the same. NPC fallbacks follow Hypixel's items list (Sponge 20, was 50; 3,200; 512,000). Session files keep the units counted when the gain happened, so sessions are never recounted; sponge gains between 2026-12-08 and this version counted 4x too little and stay as saved. Collection goals correct themselves the next time the collection menu is opened.
- RI2: Enchanted Clay Block is now named Enchanted Clay. "Enchanted Clay" was an alias of Enchanted Clay Ball (160) and is now the block's name (25,600); "Enchanted Clay Block" stays as the block's alias so old text still reads. `MaterialsAndSackParsingTest` now fails when an alias equals another form's name or alias.
- RI3: Minion catalog: Cod, Salmon, Pufferfish, Tropical Fish, Sponge, Squid (0.28 fishing minions) and Copper (0.28 mining) added from Module:Minion/Data through `tools/minion-wiki.txt` and `tools/genminions.py` (69 minions). The game names them "Cod Minion" and "Salmon Minion" (Hypixel's items list, NEU, the wiki; "Raw Cod Minion" only in the patch notes), unconfirmed until a capture. The Fishing Minion is legacy: a placed one now collects Raw Cod like a Cod Minion (wiki), so its drops are Raw Cod 1 per harvest at its old speeds.
- RI4: Hoppers: 0.28 renamed Budget Hopper to Golden Hopper and Enchanted Hopper to Enchanted Golden Hopper (ids `BUDGET_HOPPER`, `ENCHANTED_HOPPER` unchanged). `MinionText.hopperShare` reads the id first, then old and new names. The Enchanted Hopper has sold at 70% of the NPC price since 0.23.5 (wiki), not the 90% used since 3.28.0; saved readings with 90% are read back at 70% (`MinionBook.reading`).
- RI5: Accessories: Hunter Talisman / Ring are Ethologist Talisman / Ring (same ids) with a new Ethologist Artifact (EPIC). Matching is by id and the list refreshes daily from Hypixel and NEU, so only the bundled fallback `accessory-catalog.json` was regenerated with `AccessoryCatalog.trim` (453 accessories, fetchedAt 0 so it still refreshes on first use). It also brings 0.28's other new accessories and Copper to Brass Talisman / Ring / Artifact.
- RI6: Craft profit and the item list read recipes from the NEU repo the mod downloads daily, which already has the 160 sponge recipes, Enchanted Clay and the Golden Hoppers; nothing to change there. Not in U9: Pet Luck to Pet Growth and Garden Copper to Brass in readers (U4), Copper material and 9-tier collections (U2).

## Low-FPS mode (idea PF6, mod 4.0.0-beta.27, 2026-12-17)

Tige's pick of PF6 from round 9 (2026-12-17). Before building, the code showed that PF6 as written would save almost nothing: HUD sparklines are cached pictures (one copy a frame, a new picture at most every 15 s of play), and the only HUD animations (coins/hr flash, toast slide) cost next to nothing. Asked on a card; Tige chose "Slow what actually costs".
- PF6-1: On after the frame rate stays under 30 for 10 s, off after it stays at 40 or more for 10 s (the gap stops flicker). One reading a second (`mc.getFps()`, which the game updates once a second). Pure rule in `health/LowFpsRule`.
- PF6-2: A reading while the game caps its own frames at 45 or less (window minimised, AFK, a menu outside a world, or the player's own low limit, from `FramerateLimitTracker.getFramerateLimit()`) and a reading outside a world neither count nor keep a run going: low FPS on purpose is not a heavy game.
- PF6-3: While on: the Will-o'-wisp sphere uses every second point (16 x 32 = 512 pieces instead of 2,048, lines still every 4th ring); hitbox outlines reach half the set range (never under 8 blocks), special mobs keep the full range; HUD text is rebuilt once a second instead of four times; the coins/hr flash and the toast slide pause (toasts appear and leave at once).
- PF6-4: A fixed list, not PF2's per-card cost ranking (the idea's original wording), so both PCs behave the same and the result is predictable. PF2's Feature Health numbers still show what each feature costs.
- PF6-5: Settings > HUD > "Low-FPS mode", on by default; off means never. Travels with the HUD section of the settings file. No notice when it switches: a status line on Feature Health (under Cost per feature, with a link to the setting), a line in the report file, and a log line.
- PF6-6: Always on for everyone, not part of the mode: a sparkline no longer builds its picture name or works out its pixels every frame (the name is found in a small table by values hash and size; pixels only for a new picture; same names as before, so the same cached pictures), and a toast's text is wrapped once per toast and count instead of every frame.
- PF6-7: Expect a small gain: low FPS on SkyBlock usually comes from the world (entities, chunks, particles, shaders, other mods), which no setting here touches. The mode trims what SkyCompanion itself adds to each frame.

## Contrast test for every theme (idea V33, mod 4.0.0-beta.29, 2026-12-17)

Tige's pick of V33 from round 9 (2026-12-17). Scope questions sent the same day with recommended answers; Tige answered the same evening: 1 as recommended, 2 "use a lighter red", 3 "don't refuse custom colors", 4 no problems noticed on grey or white worlds. Ratios are WCAG 2 contrast ratios (`gui/Contrast`).
- CT1: Bars: text the player reads 4.5:1; DIM (search hints, disabled buttons, sidebar section labels, "x of N" scroll hints) and small symbols 3:1. DIM was 2.0 to 3.3:1 and is now lighter in each base (Dark #6F737D, Midnight #697288, OLED #64646A); DIM text that is read rather than skimmed moved to MUTED: Feature Health notes ("Feeds / To test", errors, "Measured only..."), the rules page's own-risk note, HUD card footers (price source).
- CT2: Dungeons' Hypixel colour #AA0000 was 1.9 to 2.4:1 as the dashboard accent. Tige chose a lighter red (2026-12-17). Text and the accent now use `SkillColors.hypixelText`, the colour moved toward white in 1 % steps until it reads on the base's lightest surface (#D17575 on Dark); chips, pie slices and graph lines keep Hypixel's exact colour. Worked out once per base, so the per-frame accent check stays one compare.
- CT3: Typed accent colours are not refused for contrast (Tige, 2026-12-17: "don't refuse custom colors"). The colour box keeps today's rule (refuse only when every channel is under 90), so a custom accent can be hard to read; the test checks the six presets only. Accent text on an accent tint is still made readable (CT6), whatever the accent.
- CT4: HUD cards are tested at the default 85 % opacity over a mid-grey world (#808080). Over a white world (snow) MUTED and BAD fall under 4.5:1 on Dark and Midnight; the HUD opacity slider is the player's fix. Tige has not noticed problems on grey or white worlds (2026-12-17), so the grey-world test stays and the HUD colours are unchanged.
- CT5: Small fixes with no question: BAD #E0605E to #E26B69 (4.1 to 4.2:1 on a hovered row), Midnight's hovered row #1D2944 to #1B2640 (the Red preset was 4.49:1), so no accent preset changes value and saved presets still match.
- CT6: Found by the test while building: accent-coloured text on its own accent tint (selected drop-down row, selected tab, version pill, the item list's active tab, the page heading's skill chip) was 3.6 to 4.4:1 for the Red, Purple and Blue presets and several skill colours. That text now uses `Theme.ACCENT_ON_SOFT` (the accent lightened just enough on a 0x40 tint, set in `useAccent`) or `Theme.onTint` for the chip (worked out when the heading changes, not per frame). The tints themselves are unchanged.
- CT7: Not tested: Hypixel's own colours (item names, rarity colours, §8 grey in tooltips, Minecraft's tooltip style), vanilla menus behind the glass buttons, custom accents (the player's choice, CT3).

## Next Minecraft version canary, idea MV1 (CI only, no mod version, 2026-12-17)

Tige's pick from round 9. Workflow `.github/workflows/mc-canary.yml`, script `.github/scripts/mc-canary.mjs` (`--self-test`), Gradle init script `.github/scripts/mc-canary.gradle`.
- MV1-1: Targets are Minecraft 26.3 and "newest" (the newest stable release Fabric supports, read from meta.fabricmc.net at run time; 26.4.1 on 2026-12-17), as two jobs side by side. Both were already out with Fabric API when MV1 was built, so the canary's job is keeping the move's to-do list current, not waiting for a release. Tige chose "26.3 and the newest" on 2026-12-18 (the move target, 26.3 or 26.4, isn't decided yet); the targets are one matrix line to change.
- MV1-2: Never blocks a merge: every step may fail (`continue-on-error`) and the job ends green, so CLAUDE.md's "no merge on a red X" is unaffected. It only warns (one summary warning plus up to 9 on the PR's diff) when the PR adds errors main doesn't have. A setup failure (Loom/Gradle too old) is reported in the summary, not as a red X.
- MV1-3: The mod's build files are untouched. Versions are passed with `-Pminecraft_version`, `-Pfabric_api_version` and `-Ploom_version`; the init script only lifts javac's 100-error cap and writes the compile classpath for the Mixin check. Fabric API is the newest build for that exact game version; Loom is the newest release in the project's own line (1.19.x), because a new line (1.20) needs a newer Gradle than the wrapper's. Loom 1.19.4 can't set up 26.4.1 ("3-mojang"); 1.19.7 can.
- MV1-4: On a PR the job also builds main (the merge commit's first parent) the same way. Errors are matched by file, message, code line and symbol, not line numbers, so code that moved doesn't count as new.
- MV1-5: Mixin target check with `javap -p -s` on the new Minecraft classes: the target class, every `method = "..."`, every `@Shadow`, and every wrapped call (`target = "L...;name(desc)"`, exact descriptor). All SkyCompanion Mixins use `require = 0`, so a missing target doesn't crash the game: the hook silently stops working, which the compiler can't see. Where inside a method the call sits is not checked.
- MV1-6: Runs on PRs to `main` that touch `src/`, `loader/`, the Gradle files or the canary itself, weekly (Mondays 06:00 UTC, so a new Minecraft release shows up without a PR) and by hand. Reads only Fabric's public version lists; read-only token; logs and the report kept 7 days as an artifact. CI-only, so it takes no mod version (RT1-6).

## Client-side breaking check, idea M30 (mod 4.0.0-beta.31, 2026-12-17)

Tige picked M30 from round 9 on 2026-12-17. Hypixel's Alpha of 2026-12-16 breaks Hard Stone in the Glacite Mineshafts and ores in the Crystal Hollows and mineshafts on the client, with no ping. Tige answered the 3 scope questions on 2026-12-17: ghost blocks and the warning as recommended, bedrock counting skipped for now.
- CB1: Checked against the 26.2 game code: a break the client makes itself goes through `ClientLevel.setBlock` (the hook already watched it); server updates go through `setServerVerifiedBlockState`, which calls `Level.setBlock` directly and so never reaches the `setBlock` hook; when the server's acknowledgement disagrees with a prediction, `syncBlockState` puts the server's block back through `setBlock`. So client-side breaks were already counted, once. No new Mixin, injection or packet; `ClientLevelMixin` only passes which side the change came from.
- CB2: Ghost blocks: a break the client made counts at once. If the client puts the same block back at that spot within 2 s (the server refused the break), it is taken off the block count (`BlockCounter.unMined`) so mining it again counts once (rule 3). The heatmap point and the activity timeline keep it: the player was swinging at it. The server putting a block back is regrowth and never undoes a count.
- CB3: Blocks that turn into bedrock when mined (Dwarven Mines, Glacite Tunnels) are still not counted: only a block turning to air is a break. Tige skipped counting them (2026-12-17: "I dont mine the blocks that turn into bedrock too often"). A nearby block turning into bedrock is only noted (Feature Health "Left bedrock") and resets the warning timer, so mining Mithril does not set off the no-blocks notice.
- CB4: Warning: on a mining island, tracking and not paused, time spent with the attack key down while the crosshair is on a block adds up (at most 250 ms per tick, so a lag spike adds nothing). After 60 s with the block count unchanged, one `ToastKind.BREAKS` notice per session; Feature Health shows when. Fighting mobs or swinging at air does not add up.
- CB5: The first block of a single quick click counted only if the previous tick had seen the key down; `onChange` now also reads the attack key and `isDestroying` itself, so instant breaks count from the first click.
- CB6: Feature Health "Block counting this session": blocks broken by the server, by your game (grows once client-side breaking is live where you mine), ghost blocks taken back, and breaks that left bedrock. This is the evidence for whether the change is live and whether counting still works.

## Check list on Feature Health, idea QA2 (mod 4.0.0-beta.32, 2026-12-17)

Tige's pick of QA2 from round 9 (2026-12-17). Scope questions asked in the thread; Tige kept all five recommended answers ("yes", 2026-12-17). QA1 (proof report) was not built first: `feature-health.json` already holds every reader's hits, so the list reads it directly.
- CK1: One line per feature not yet "Verified in game" in FEATURE_STATUS.md (121 at first: 74 general, 47 for skills; V33 and M30 added one each when they merged), not per reader: HUD cards, pages and settings have no reader. The catalog is `health/Checks` (pure, `CheckListTest`): id (saved, never renamed), skill (null = general), name, one-line "how to check it" (at most 80 characters), `since` (the version the feature last changed) and the `Readers` ids it needs. Website-only and CI-only features are left out (nothing to check in game).
- CK2: Answers are Works / Broken / Skip. Broken adds a "What's wrong" drop-down (Not said, Nothing shows, Wrong number, Looks wrong, Error or crash), saved as text; no free-text box (the dashboard has no text field per row). Undo takes an answer back.
- CK3: Own page `CHECKS` ("Check list") in Me & Settings after Feature Health, with a "Check list: N to check" button on Feature Health; Feature Health was already long. Static page, so it is in `DashboardScreen.SLOW_PAGES`; its Show filter is remembered (NV4).
- CK4: Order inside each section (general, then each skill in `Activity` order): changed since answered, then open lines whose readers matched on this PC, need no reader, partly matched, never matched; then Broken, Works, Skipped. The line answered last stays under "To check" (with Undo and What's wrong) until the next answer or filter change. A skill hidden in the first-run setup is left out; with a skill picked in the sidebar only general lines and that skill's show.
- CK5: Answers are saved at once (IO thread) in `config/coaltracker/checks.json` (`health/CheckBook`: state, reason, `since` and mod version when answered, time; answers for ids this version does not list are kept) and added to the Feature Health report (`CheckList.report`). A thread reads checks.json from Tige's PC, marks the feature "Verified in game" in FEATURE_STATUS.md and removes its line from `Checks`. An answer whose `since` differs from the line's comes back as "changed since you checked".
- CK6: Shown to everyone, friends included (their answers stay on their own PC). No toast or chat line; the page only. Keeping the list current is a rule in CLAUDE.md: a PR that adds or changes a feature adds its line or sets its `since` to that version.

## Proof from play, idea QA1 (sweep 2026-12-20, fixes in mod 4.0.0-beta.34)

Tige asked for QA1 on 2026-12-20. As written in round 9 it was a `/skycompanion proof` command writing a scrubbed file for a thread to read. By then the evidence already existed: `feature-health.json` on Tige's PC holds every reader's count, first and last match and days, a thread can read it straight from the approved `config\coaltracker` folder, and the QA2 Check list already shows "readers seen" per line. So the thread offered a sweep with reader fixes instead (recommended), sweep only, fixes plus island per reader, or the command as planned. Tige picked the sweep with reader fixes (2026-12-20).
- QA1-1: No proof command or file. The evidence is `feature-health.json`, read on Tige's PC; nothing is copied to the shared folder or the repo (it is public, and the file's sample lines are raw chat and menu text).
- QA1-2: New status word "Reader seen in game" in FEATURE_STATUS.md: every reader a `health/Checks` line lists matched after that line's `since` version reached `main`. A reader matching proves the text still reads, not that the number is right, so it never replaces "Verified in game" (Tige's answer only). Lines with no readers can only be confirmed by Tige.
- QA1-3: The first sweep (2026-12-20, LOLZ, Nov 30 to Dec 20): 52 of the 71 check lines with readers are "Reader seen in game", 19 are not yet. Tables in FEATURE_STATUS.md, "Reader evidence from play, QA1".
- QA1-4: To refresh: read `count` / `first` / `last` / `days` only, compare with the `since` dates from `git log --first-parent main -- gradle.properties`, replace the two tables. Never copy `lastErrorLine` / `lastOddLine`.
- QA1-5: Three readers gave wrong evidence and are fixed in 4.0.0-beta.34. `tab.progression` ran inside `Health.guard` but never called `Health.hit`, so it could never show as seen; `HealthTest` now fails on any catalog reader with no `Health.hit` (guard, odd and error no longer count). `chat.dungeon.death` and `menu.dungeon.buy` counted every death line and every "You don't have enough coins" line anywhere on SkyBlock; `DungeonText.readerId` (pure, `DungeonTest`) now counts a death only during a run and that line only while a chest buy is waiting. The dungeon log was never affected. Matches already in a player's file stay until Feature Health's Clear.

## Bazaar-to-sack guard, idea AC5 (mod 4.0.0-beta.35, 2026-12-20)

Tige picked AC5 from round 9 on 2026-12-20. SkyBlock 0.28 (2026-12-08): "You can now Shift-Click a Bazaar order to transfer its contents directly into your Sacks!" The session tracker and the collection counter count every "+N" in a [Sacks] message as collected, so a claim of 70,000 Coal would have counted as 70,000 Coal mined.
- BZ1: Exact, from the claim line, not a time window. Tige's capture-20261217-154009 (a Shift-click on a filled Wheat buy order in "Co-op Bazaar Orders") shows "[Bazaar] Claimed 576x Wheat worth 345.6 coins bought for 0.6 each!", then 5.7 s later "[Sacks] +585 items, -540 items. (Last 5s.)" with "+576 Wheat (Agronomy Sack, Agronomy Sack)" under Added items and nothing that names the Bazaar. The claimed item and amount are known, so they are simply not counted; round 9's open question (unresolved or count) does not arise and nothing goes to the unresolved bucket.
- BZ2: Taken out once, before every reader: `CoalTrackerClient.Hovers.skipClaims` rewrites the hover text before sack health, the collection counter, fishing detection, the dungeon reader, the session tracker and "other drops" read it, so a bought fishing item does not start a fishing session and a bought Starfall is not valued as a drop. Matching is by item name through `SackMessages.cleanName`, oldest claim first. A "+N" line that is all claim is dropped, one that is partly claim keeps the rest (mined items in the same message still count). "-N" lines are left alone, so the sack's own compaction of the claimed items still cancels out (+9 Enchanted Bread against -540 Wheat in the capture).
- BZ3: A claim waits 45 s for its [Sacks] message (one covers at most the last 30 s), then is forgotten. A plain click claims into the inventory, which was never counted (a menu is open); its claim line still waits 45 s and can take up to its own amount of the same item off sack gains in that time. That is a small under-count, never an over-count (rule 3). Only buy-order claims match; sell-offer claims pay coins.
- BZ4: Vanilla's Shift-click prediction puts one stack of the item in the inventory for a moment (64 Wheat in the capture) and the server takes it back. That removal counts as "left the inventory" for 45 s, as it always has, so up to one stack of the same item going into sacks in that time is not counted. Left as it is: small, and on the under-count side.
- BZ5: Display (Tige's pick of 2026-12-20, "Notice and Profit page line"): a notice (`ToastKind.BAZAAR`, "Not counted: 576 Wheat claimed from the Bazaar into your sacks"; its Off / Toast / Toast + chat row is automatic) and a grey line on the Profit Tracker for the running session, any skill, listing what was left out since the session started (kept in memory, last 100; not written to session files, so no format change). Feature Health counts claim lines read (reader `chat.bazaar.claim`); the capture tool logs `bazaar-claim` and `bazaar-skip` lines.
- BZ6: Read-only: the claim line is chat Hypixel sends anyway. No menu is read, nothing is clicked or sent, no new Mixin. Trades, NPC shops and other ways into sacks are not covered (not in 0.28's notes; inventory gains while a menu is open were never counted).

## Pet upgrade timer, idea G40 (mod 4.0.0-beta.36, 2026-12-20)

Tige picked G40 from round 9 on 2026-12-20. Round 9 said George upgrades pets; the wiki (Kat page and the 0.28 patch notes, read 2026-12-20) shows it is Kat the Pet Sitter, who looks after one pet at a time. George only buys pets. Tige answered the 3 scope questions on 2026-12-20: "1. pets page only, 2. sounds good, 3. skip".
- PU1: The ready time is always the last one Kat gave (chat "Come back in <time> to pick it up!" / "You can pick it up in <time>.", or a time-left lore line in her Pet Sitter menu), never the upgrade table: a Kat Flower skips 1 day, a Bouquet 5 days and the Kiwi Shard up to 10%. The "A flower? / A bouquet? For me?" lines move the time forward by the wiki's 1 or 5 days and mark it an estimate until Kat names a time again. A time given only in whole hours or days is shown with "~" / "(about)".
- PU2: All wording is from the wiki's Kat dialogue and is unconfirmed until a capture shows it (readers named "(unconfirmed)"). The menu's "pet in care" shape is not on the wiki at all: the reader takes any lore line with a time after "remaining / left / ready in / pick it up in / come back in", and the wiki's empty-slot lore ("Place a pet above...") as "no pet with Kat". A menu it doesn't understand is only written to the debug capture, never reported as a broken reader (it was never confirmed). The capture now records Pet Sitter menus.
- PU3: One pet per profile (Kat takes one at a time), saved in its own file `config/coaltracker/pet-upgrade.json` (not pets.json, whose loader in older versions drops fields it doesn't know). Unknown fields are kept on save. "I was able to upgrade your pet..." or an empty Pet Sitter menu clears it; a pet handed over in the last 10 s survives an empty slot.
- PU4: One `ToastKind.PET_UPGRADE` notice ("Pet upgrade ready") per ready time, checked in the 2 s tab list block on SkyBlock (no new tick work). A pet that finished while offline is announced on the next SkyBlock join. If Kat later gives a later time (our time was early), it is announced once more when that time comes. Off / Toast / Toast + chat comes from the Notices tab like every kind.
- PU5: Shown on the Pets page only ("Pet upgrade at Kat": pet and target, ready in, ready at, where the time came from), Tige's pick. Not in the Calendar's Resets list or on the Home Resets card, which keep G36's fixed resets (RC1).
- PU6: No upgrade cost or value. The next rarity's cost from the NEU repo's `katgrade` recipes was proposed and Tige skipped it; Kat's own menu shows the cost.
- PU7: Read-only: the mod never opens Kat or her menu, clicks, claims or sends anything. No new Mixin, packet or web host.

## Hub Fishing Challenge progress, idea S25 (mod 4.0.0-beta.37, 2026-12-22)

Tige picked S25 from round 9 on 2026-12-22. SkyBlock 0.28 added Angler Marvin at the Hub's Fishing Outpost: one reward for each of the 6 Hub Sea Creatures you catch (wiki, Angler Marvin and Angler Marvin/UI, read 2026-12-22).
- HF1: Mirrors the menu, no table of our own. Creature names, rarities, order and rewards are read from Marvin's menu while the player has it open (again every second, because claiming changes it in place) and kept per profile. Before the first read the page only says where to find him. "Next reward" is the first creature in the menu's order that is not caught; no advice on what or where to fish (round 9 marked that Skip).
- HF2: The wiki only shows creatures that are not caught yet ("CATCH TO CLAIM REWARDS", red pane). The wording of a caught or claimed one is not known, so: "catch to claim" = not caught, "claimed" = claimed, any other "claim" = waiting at Marvin, else a green or lime pane = caught (claim not known) and a red one = not caught. Anything else shows as "Not read", never as caught. Unconfirmed until a capture shows it; the capture logs the menu and the pane colours.
- HF3: The chat line "HUB FISHING CHALLENGE! You caught your first <creature>! Talk to Angler Marvin to claim your Rewards!" marks it caught with a reward waiting, so the page is right between two visits. The menu wins over chat. A menu that does not say keeps a claimed reward claimed, and turns a waiting one into plain "Caught" (it may have been claimed since).
- HF4: Saved in `fishing-book.json` as `hubChallenge` on the profile, not a new file: 3.8.0 and later keep profile fields they don't know. Written only once the player has met Marvin or caught a first creature.
- HF5: On the Fishing Luck page (Fishing has no single page of its own; this is its sea creature page), between the followed creatures and the full list. When every creature is caught and nothing waits, the block shrinks to one "Complete" line. No HUD line and no notice: Hypixel's own chat line already announces a first catch.
- HF6: Read-only: never talks to Marvin, opens his menu, claims, clicks or sends anything. No new Mixin, packet or web host. The catch lines of the Outpost Protector and Hub Guardian for the fishing tracker are idea U7, not part of this.

## Bait Box value, idea S27 (mod 4.0.0-beta.38, 2026-12-22)

Tige picked S27 from round 9 on 2026-12-22. SkyBlock 0.28 added 12 Bait Boxes (item ids BOX_OF_FISHING_BAIT_*): Enchanted Raw Cod plus an enchanted item or a creature drop makes a box that opens into 160 bait. Contents and recipes checked on 2026-12-22 against the NEU repo and the wiki's Box of Whale Bait page.
- BX1: Contents and amounts come from the box's lore in the item list, recipes from the same repo. Nothing is hard-coded, so a new box or a changed amount shows up with the daily item list refresh.
- BX2: The comparison is craft cost against `count` times the bait's Bazaar price. Both sides follow the Craft Profit settings (buy order or instabuy, craft ingredients when cheaper, weekly minimum, locked recipes). The ready-made box's price is a column of its own and does not decide the verdict, because S27 asks about crafting.
- BX3: The closed line gives the count for buy orders and for instabuy side by side. The answer flips between them: with the prices of 2026-12-22, crafting won for 4 of 12 boxes with buy orders and 10 of 12 with instabuy, because most bait has buy orders of a few coins and sell offers of hundreds.
- BX4: No price, or fewer traded a week than the setting: a dash and no verdict (rule 3). A box whose recipe is locked shows "locked" and never counts as cheaper; a collection the mod has not read is compared and marked "?", as in the ranking (CP5).
- BX5: One line above the ranking that opens on a click, so the page stays the ranking it was. Not shown in "What I can make from my stock", where ingredients count at their selling price (CP6). No new setting.
- BX6: Read only: no new web host, packet, Mixin or click; nothing is crafted, bought or opened.

## Scatha pet luck, idea G41 (mod 4.0.0-beta.39, 2026-12-22)

Tige picked G41 from round 9 on 2026-12-22. It asked for "Scathas killed since your last pet", but the mod has no Scatha kill count: that was M6 (`docs/SCATHA_PLAN.md`), which Tige skipped on 2026-11-29. Facts from the wiki's Scatha and Scatha Pet pages (read 2026-12-22): about 1 in 600 Hard Stone blocks broken in a Crystal Hollows tunnel spawns a worm, 80% Stoneworm and 20% Scatha, 30 s cooldown, one chat line for both ("You hear the sound of something approaching..."), no line for a kill. The pet has been one COMMON drop at 0.75% since 0.28.
- SO1: The unit is worm spawns, not Scatha kills. A spawn is one chat line; a kill would need name tags read and guessed at (missed kills, another player's kill). For luck it is as fair: about 1 spawn in 5 is a Scatha, and that share evens out long before a pet drops (133 Scathas on average, about 667 spawns). Worms left alive count too, on both sides of the comparison.
- SO2: The spawn line counts only in the Crystal Hollows and only when it is the whole line, so player chat never matches. Its wording is from the wiki and unconfirmed: none of the 14 captures up to 2026-11-26 has it. Reader `chat.worm`.
- SO3: Counting starts with this version, after 0.28, so pets from the old odds (and the x2.5 of 2026-10-15) are never in the average. Older Scatha drops in the rare drop log stay there but are not used.
- SO4: Own average only, never the wiki's odds (the luck rule). It is spawns up to the last pet divided by pets, so a dry streak is compared with what came before it and does not raise its own yardstick (Fishing Luck divides all sea creatures by the count, which hides a streak while there are only one or two). Grey and called rough under 3 pets, like Fishing Luck.
- SO5: The pet is a RARE or PET DROP line whose item is Scatha once "[Lvl N]", a rarity word and a trailing "Pet" are taken off ("COMMON Scatha"). The Albino Scatha Skin does not count.
- SO6: Its own file `scatha-luck.json`, per profile, because older versions rewrite `rare-drops.json` without fields they don't know. No HUD card, notice, session field or website part. Read-only: chat only, no Mixin, packet or entity reading, and it never points at a worm.
- Fixed on the same page: both Rare Drops tables had one column position too many, so the drop's name was drawn over the date.

## Fishing, slayer and pets after 0.28, idea U7 (mod 4.0.0-beta.40, 2026-12-22)

Tige picked U7 from round 9 on 2026-12-22. Slayer Fragments, also in U7's text, are idea S26 and built in their own thread. The other 60 sea creatures (FX1) and pet drops in slayer profit (FX7) were not in U7; Tige chose to include both the same day. Facts are from the wiki, the 0.28 patch notes (December 8) and the Bazaar and Auction House prices, read 2026-12-22.
- FX1: Catch lines come from the wiki's "Game Message" of each sea creature and are unconfirmed until a capture; only the six lava ones marked "seen" are confirmed. Added: Outpost Protector and Hub Guardian (0.28's names for Deep Sea Protector and Guardian Defender) and the 60 other creatures the mod did not know, which until now counted only on a double hook. Lines and names from before 0.28 stay, so nothing that worked stops working and old sessions keep their names.
- FX2: A line is matched by its letters only (lower case, everything else one space), as a whole line. A changed capital, dash or dot no longer loses a catch, and chat quoting a line never counts, because the player's name is in front.
- FX3: Sven tier V is quest cost 100,000 and 1,500 XP, which the tier tables already had. Its boss is named Packmaster Soul, so the quest reader takes "Sven Packmaster V", "Packmaster Soul V" and a line that is only "Packmaster Soul" (tier V, like Atoned Horror and Conjoined Brood). Which one the sidebar shows is unconfirmed.
- FX4: An item called "<Name> Shard" with no other price is priced by its Bazaar id SHARD_<NAME>. The item list gives Packmaster and Paragon Shard an id that no price list has, so they were worth 0.
- FX5: A pet drop is worth that pet in that rarity (lowest BIN), and a COMMON one never less than what George pays (0.28 patch notes). The rarity is the word in Hypixel's line. Without one, only the pets the patch notes list as COMMON drops (and Baby Yeti) are taken as COMMON; any other pet stays unpriced. The logged text is unchanged and old drops are not given a value.
- FX6: Every pet drop still gets a toast, also when its value is under the "toast from" setting, because that is how it worked while pets had no price.
- FX7: Pet drops during a slayer session count in its drops, value and profit, by the same rule as other drop lines. Other skills' sessions are not changed: a pet from fishing or mining still shows on Rare Drops only. Sessions saved before this keep their numbers, so new slayer and fishing sessions can read higher than old ones.
- FX8: The pet tracker never took a rarity from a drop (it works it out from the XP line), but two pets with the same name were treated as one. Another rarity, a lower level, or max level straight from below the last step is now another pet: no XP and no level-up is logged for the swap, and a max level pet's rarity stays unknown unless it was seen at that level before.

## Slayer Fragments log, idea S26 (mod 4.0.0-beta.41, 2026-12-22)

Tige picked S26 from round 9 on 2026-12-22 ("Do S25,26, and 27"). Facts read on 2026-12-22 from the wiki (Upgrade Fragments and each fragment's page, the December 8 patch notes), Hypixel's items resource and the item list repo's recipes.
- SF1: Five fragments (Revenant, Tarantula, Sven, Voidgloom, Inferno; ids `<WORD>_FRAGMENT`). Riftstalker has none. They drop from the minibosses of tier IV and V quests while the Packmaster Shard's Fragment Extract attribute is active, so the log stays empty without it and says so. No drop chance is shown.
- SF2: The chat wording of a drop is not documented anywhere and no capture has one. `Fragments.drop` takes any announcement (capital words, "!", then text naming a fragment, with an optional "2x" or "x2"); player chat, trades, Bazaar and NPC lines never count. A line that names a fragment while slaying but is not understood is kept as the reader's odd sample on Feature Health, so the real wording can be added. Nothing is guessed from inventory changes.
- SF3: Costs are the recipes': 4 fragments per armor piece (16 a set), 18 per weapon, 20 for Warden Helmet, The Primordial, Vengeful Monarch Necklace and Annihilation Cloak. All 28 recipes were checked. The wiki's Upgrade Fragments table still lists the Reaper Mask at 12; its own page, the patch notes and the recipe say 4.
- SF4: An upgraded item keeps its name and gets the id prefix `STARRED_`. Only ids on the list count (older `STARRED_` items such as dungeon ones do not).
- SF5: "You have" is what the mod already remembers: the inventory and the storage pages the player opened. The wardrobe is not read, so an upgraded item seen there, worn, or in the inventory when a slayer quest ends is remembered per profile. It stays "upgraded" after it is sold.
- SF6: Per hour is fragments per hour of tier IV and V quests at that boss (quest start to its end). The mod cannot see when the attribute was switched on, so time counts from the profile's first fragment, and that first one is left out of the rate (it started the clock; counting it would show the rate too high). No rate under 10 minutes.
- SF7: Totals live in their own file, not in the session history (the dashboard reads the last 200 sessions) or the rare drop log (capped), so they never shrink. Old sessions are not searched: no fragment existed in them. Session files and the website are unchanged; a fragment is in the session's slayer drops like any other.
- SF8: "Still need" counts each upgrade on its own with all the fragments held; "To upgrade everything" is the sum for all pieces not upgraded yet, minus what is held. Buying fragments (they are on the Bazaar) is not priced here.
- SF9: Shown as a block on Slayer Analytics (Tige's pick of 2026-12-22, over its own Slayer page or an extra HUD line). Read-only: chat, the sidebar and pages the player opened. No new Mixin, packet, web host or setting.

## Golemforge and Deep Caverns after 0.28, ideas U1 and U2 (mod 4.0.0-beta.42, app 1.42.0, 2026-12-23)

Tige asked for Golemforge support on 2026-12-23. Facts were read that day from Hypixel's items and collections resources (0.28.0.15), the Bazaar product list, the item list repo and the wiki. Nothing Hypixel shows on these islands has been captured yet, so names, blocks and sack lines are unconfirmed.
- GF1: Islands live in one table, `data/Islands` (tab list name, Hypixel's id, is mining tracked, do ores leave a block, old names). The tracker, the Spotify card's island picks, the item list and the commands read it, so the next rename is one line. The Golemforge is the old Gold Mine: "Gold Mine" stays its old name, so Spotify picks and added areas saved under it keep working. Old sessions keep the area they were saved with. A leading "The" is ignored.
- GF2: Copper is a new material at the end of `materials.json` (Copper Ingot, Raw Copper, Block of Copper, Enchanted Copper Ingot 160, Enchanted Copper Block 25,600). The Garden's old "Copper" (item id `COPPER`) is called Brass since 0.28 and is not part of it.
- GF3: Raw Iron and Raw Gold count as one Iron or Gold each, on every island: since 0.28 the ores drop them unless the player has a Smelting Talisman, and one smelts into one ingot. They are valued as the ingot (same NPC price; raw metal is not on the Bazaar, so the Bazaar value assumes it gets smelted). Whether they move the ingot's collection is unconfirmed; opening the collection menu corrects the total, as always.
- GF4: Golemheart Chambers are a material too, at Hypixel's NPC price (100; nine make a Reassembled Golemheart, 900). Only what lands in the inventory is counted. The mod never shows, predicts or traces the extraction pattern: that is minigame help.
- GF5: The bundled NPC prices follow 0.28 (Iron 3, Emerald 6, Lapis 0.5, Enchanted Obsidian 1,120). They are only the fallback: Hypixel's items list wins once it is loaded. Saved sessions are never revalued.
- GF6: The collection list has the Copper Ingot collection and 0.28's tier amounts (Coal, Iron, Gold, Lapis, Cobblestone, Sand and others now have nine). Copper was counted by the pickup counter until now and is counted by mining sessions from this version, so its total can sit still until the player opens the Copper Ingot collection once.
- GF7: The wiki says ores on both islands turn into stone until they grow back, so no block would ever have been counted there and the "No blocks counted" notice would have shown. Tige chose on 2026-12-23 to count them on both islands. There, and only there, an ore (or pure ore) turning into any block that is not an ore is a break, bedrock included. Everything else keeps its rule: Dwarven Mines blocks that turn into bedrock stay uncounted (Tige, 2026-12-17). Ore growing back, plain stone and redstone lighting up never count. Same read-only hook, no new Mixin.
- GF8: Copper Ore (strength 30) and Pure Copper (300) are in Break Ticks, the block strength table, efficiency (method Other) and the website's heatmap; so are the raw iron and raw gold blocks. Pure blocks are left out of the fortune estimate, which assumes one item per block.
- GF9: Left for later: fractional break ticks (U3). Nothing was needed for Pet Growth (U4): drop lines are already read with any bonus text.

## Fullbright (mod 4.0.0-beta.43, 2026-12-24)

Tige asked for a fullbright toggle on 2026-12-24.
- FB1: Rules checked the same day on Hypixel's Allowed Modifications page: "Brightness & Gamma Adjustment Modifications" is one of its four allowed categories, named as such, with no limit on the value. `docs/VISUAL_IDEAS.md` had called it a grey area in November; that was too careful. Removing fog, X-ray and highlighting stay out.
- FB2: How: `light/Fullbright` runs on Fabric's `LevelExtractionEvents.END_EXTRACTION`, which sits between the game working out its light colours and drawing the light texture from them, and raises the ambient light to white. So no third Mixin, no fake Night Vision effect (other mods and the mod's own buff reader would see it) and no out-of-range value in the game's Brightness option (which would end up in options.txt). It sends nothing. It is also named on the "What it never does" page.
- FB3: Every light level comes out bright, with the shading of block sides kept. The night sky stays dark. The Darkness effect and a boss bar's darkening still show. A shader pack that computes its own light may ignore it.
- FB4: One switch in Settings > General > Fullbright (off by default) and a key in Controls, `key.coaltracker.fullbright` (unbound, like the hitbox key), with an action bar line. It works everywhere, not only on SkyBlock, like the hitboxes. No strength slider.

## Menu cursor (mod 4.0.0-beta.44, 2026-12-24)

Tige asked on 2026-12-24 that the cursor does not go back to the middle every time a new menu opens.
- CU1: Tige's pick the same day: only when switching menus, not always. The cursor stays where it was when a menu opens within 2 seconds of the last one closing; a menu opened later starts in the middle as before. The game itself leaves the cursor alone when one menu directly replaces another; it only jumps because the server closes the first menu before it opens the next.
- CU2: Rules checked the same day: Hypixel's Allowed Modifications page does not mention the cursor or menus, and says a mod that fits no category should be assumed disallowed. Tige was told this, and that other SkyBlock mods (Skysoft, NoFrills) have the same feature, and chose to build it. Kept as narrow as it can be: only the player's own last spot, never a slot or button the mod picks, no click, nothing sent. It is a named exception in `RuleGuardTest` (new rule "moving the mouse cursor") and on the "What it never does" page, and off by default.
- CU3: Not in dungeon runs, because terminals are menus and nothing may help during a run. It works everywhere else, not only on SkyBlock, like fullbright and the hitboxes.
- CU4: How: no Mixin. Fabric's screen events run just before the game takes the mouse and just after it put the cursor in the middle; the cursor is then moved with the game's own method. The game's two private position fields are set by reflection as well, because it only hears about the move with the next mouse event and would show a tooltip, or take a quick click, in the middle until then. If they are renamed, the cursor still goes back.
- CU5: Chat opens in the middle as always and does not count as a menu in between. A cursor that is not in the exact middle, or a window that changed size, is left alone.

## Rates by mayor (idea A19, mod 4.0.0-beta.45, 2026-12-27)

Tige picked A19 of idea round 10 on 2026-12-27.
- MR1: Tige's pick on the card: the main goal time stays as it is (last 10 sessions, every mayor) on the HUD and the Goals page, and a second time "Without Mining Fiesta" goes under it on the Goals page only. So the rule that event logs never change averages or ETAs still stands. Reason to keep both: Cole was mayor or minister in 11 of the last 48 terms, so a long goal will usually run through some Fiesta time.
- MR2: The second time uses the last 10 sessions without the Fiesta, reaching further back when needed (`Goals.alternative`), for mining goals only (items, mining collections, Coleweight, and coins while the live session has one mining method). It is hidden when it would be within 2% of the main one. An opened goal also shows "With Mining Fiesta".
- MR3: Split by the Mining Fiesta, not by Cole's name. It is the only perk of his that changes what a block gives (+25% Mining Fortune, the whole term since 0.27.2); a Cole who won without it counts as off.
- MR4: Who was in office is looked up from the time a session started, so old sessions count and no session file changes. Source: `election-history.json`, plus four built-in terms (524 to 527, from the wiki archive the website bundles) for the days before the mod kept that file. The archive lists no ministers for those four; they are the runner-up by votes, which held in all 142 terms where it does.
- MR5: Nothing is guessed. A term nobody recorded shows as "not recorded". "Can't tell" covers: Cole as minister with no record of which perk he kept (term 525), a session across two terms that differ, and the week of Foxy's Extra Event, which can be a Fiesta. The Fiesta analyzer's own reading in a session wins over the term.
- MR6: Mining compares one method at a time (the one picked on the page, else the most mined), because coal under one mayor against gems under another says nothing about the mayor. "Coal/block" is that method's items per ore block, so price and speed can't change it; blocks are only known where the block counter ran.
- MR7: The table sits above the session list on Mining History (200 sessions would bury it) and at the end on the other skills, with that skill's own rate. Six newest terms, older ones on a click. Odd sessions are left out, like in the averages.
- MR8: What to Mine only marks rows (F) and says how many sessions had the Fiesta on; its numbers don't change. Hours to Afford and the website are unchanged.

## Why did my rate change? (idea A20, mod 4.0.0-beta.46, 2026-12-27)

Tige picked item 1 of the idea round 10 list (A19 and A20) on 2026-12-27.
- WR1: Mining sessions only, on Mining History under the Coach, for the last finished session or the one clicked. Shown when coins/hr is 15% or more above or below usual; smaller differences are normal ups and downs and show nothing.
- WR2: Usual = the Coach's baseline: up to 10 earlier sessions of the same mining method and profile, 10 minutes or longer, odd ones left out, at least 3. The recap's own percentage compares with every session of that method, so the two can differ by a few points; the title says "the 10 sessions before it".
- WR3: Four measured parts: blocks per hour x share that was ore x items per ore block x price per item, plus Hard Stone and other drops. Each part gets the share its logarithm has of the change (logarithmic mean), so the parts add up exactly and their order doesn't matter.
- WR4: Coins keep the prices they were saved with; nothing is repriced. For gems the price part also holds which gems were mined, and says so.
- WR5: "Also different" lists Fiesta, Fiesta Flask, pet, loadout, island and tool when half or more of the usual sessions had something else (Mining Fiesta: a quarter, because a few Fiesta sessions already lift "usual"). It always says that this doesn't prove the cause. The mod version is not listed: it changes almost daily.
- WR6: Nothing shows for sessions whose blocks were not counted or with fewer than 200 ore blocks, rather than a split with a hole in it.
- WR7: The Coach's "in line with your usual numbers" line changes to "No tips: ..." when the rate was clearly off, so the two blocks don't contradict. The Coach's rules and the website are unchanged.

## What should I do now? (G37, mod 4.0.0-beta.47, 2026-12-27)

Tige's pick on the decision card: waiting jobs first, then the best skill (not a plain coins per hour list).

- WN1: Order: jobs with a coin value, biggest first, then jobs without one (Kat, dailies), then the skill that pays the player most per hour. Every rate comes from the player's own saved sessions, never from a wiki.
- WN2: Each valued job also shows how many minutes of the best skill pay the same. Under 2 minutes it moves to "Can wait", because getting there takes about that long.
- WN3: Jobs are only what the mod has seen: finished forges (tab list or their end time), empty forge slots (only when a forge was collected in the last 14 days; worth = the profit of the last item forged), minions worked out to be full, a pet ready at Kat, open dailies (only when one was done in the last 7 days, so someone who stopped is not nagged). A value that is worked out has a "~"; a job without a price says so.
- WN4: Skill rates: the newest 10 sessions of 10 minutes or longer on this profile, odd ones left out, after costs, at the prices they were saved with. Mining is ranked like What to Mine (today's prices, same settings). Fewer than 3 sessions gets a "*" and a note.
- WN5: Mining uses only sessions whose Mining Fiesta state is the same as today's, so a rate from Cole's term is not promised after he left. With no such session it uses all of them and says to expect more or less. This is this page's own choice of sessions: What to Mine, goal times and every other average are unchanged.
- WN6: Diana is suggested only when the Mythological Ritual is known to be on. Otherwise its row is grey, last, and says why.
- WN7: The time the player has (15 minutes to 4 hours, `Config.whatNowMinutes`) sets what the skills and the pinned goal bring in that time and what is listed under "In the next ...": forges finishing, the Kat pet, resets, and events the player set a reminder for. It does not reorder skills, because a rate per hour is the same for any length.
- WN8: Nothing is opened, claimed, fetched or sent. A click opens the mod's own page for that job. No notice and no HUD card; the Home card is added by the player like any other. Skills hidden in the setup are left out.

## Kit viewer (mod 4.0.0-beta.48, 2026-12-28)

Tige asked for a full screen version of the player view with a card per item, concept art first, and picked layout A, "Cards around you", over a docked tooltip (B) and a showcase with lines to the body (C).

- KV1: Shows only the player's own armor, equipment, tools and pet. Hypixel's rules forbid showing other players' armor or health, so there is no target or player choice. Nothing is opened, swapped, clicked or sent.
- KV2: The game sends equipment and pets only while their menus are open. The mod keeps the whole item, not only its name, from the equipment and pets menus the player opens (`kit.json`, per profile, at most 400 pets, unknown fields kept). The card says how long ago that was. A slot never read says which menu to open; nothing is guessed.
- KV3: Armor on the left, equipment on the right, the character between them, tools, weapons and the pet along the bottom. On a small window or a big GUI scale the cards first lose the big icon, then the kind line, then the lower stats. A stat is left out rather than cut off.
- KV4: A click makes the card grow in place into the item's whole tooltip, built by the game's own tooltip code, so lines other mods add are there too. It uses the mod's font and keeps the game's colours, lightened only where they would be too faint on a panel (V33). Lines such as "Click to unequip!" are left out of equipment and pets, because they belong to the menu the item was in.
- KV5: A card shows up to four stats, the tooltip's own totals: a tool's own stats first (Mining Speed, Mining Fortune, Breaking Power, Pristine, Sweep, Sea Creature Chance), then damage stats, then Health and Defense, then the rest in tooltip order. Nothing is worked out or added up, because buffs, HotM and accessories are not on the items.
- KV6: The bottom row holds the held item, whatever it is, then every drill, other tool and weapon in the hotbar (by the last word of the rarity line), then the pet. What doesn't fit scrolls with the wheel; the pet always stays.
- KV7: Fix found on the way: any menu with "equipment" in its title counted as the worn equipment, and Tige's capture of 2026-11-23 has a menu "(1/2) Equipment Sets". Opening it could make Wrong Gear and the Progression guide take a saved set for the worn one. `GearText.isEquipmentMenu` now leaves that menu out for all three.
- KV8: Opened from a button beside the character on the Account page, `/skycompanion kit`, or a key that is unbound until set in Controls (it also closes the screen). No setting and no HUD card.
- KV9: The pet is the one the tab list or chat names, matched to the saved pet with the same name and the closest level; without a tab list line it is the one the pets menu marked as out ("Click to despawn!"). The marking and the pets menu's title are not confirmed from a capture yet.
