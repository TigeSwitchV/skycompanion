# CLAUDE.md

Working rules for anyone (human or Claude) changing this project. Read this first.

## What this is

A client-side Fabric mod for Hypixel SkyBlock, shown to players as **SkyCompanion** (since 3.24.0). It started as "SkyBlock Coal Tracker" (v1.3.0), was then the "SkyBlock Mining Suite", and was renamed SkyCompanion on 2026-11-27. Only the display name changed: the mod id `coaltracker`, the Java package, the `/coaltracker` command, the jar name and every save/config file name and folder (including `coaltracker-lifetime.json`) stay the same on purpose, so saves keep working. It is read-only: it observes the game and displays statistics. It has exactly one Mixin (`mixin/ClientLevelMixin`, read-only, approved by Tige on 2026-11-14); do not add another without asking Tige. It must never automate gameplay, send packets the player did not cause, or modify the server.

## Project documents

| File | Purpose |
| --- | --- |
| `PROJECT_ARCHITECTURE.md` | Audit of the current code and the target architecture |
| `IMPLEMENTATION_ROADMAP.md` | Phases, order, dependencies between features |
| `FEATURE_STATUS.md` | Truthful status of every feature |
| `TECHNICAL_DECISIONS.md` | Decisions made, open decisions, technical uncertainties |

The Mining Efficiency Analyzer (Tige's brief of 2026-11-15) is planned in the Claude Doc "Mining Efficiency Analyzer: proposal"; its state is in the efficiency sections of the other documents (decisions E1 to E11). The Mining Fiesta Profit Analyzer (Tige's brief of 2026-11-16, mod 2.10.0 package `fiesta`, app 1.5.0 `services/fiesta.ts`) uses the known fortune multiplier Tige chose; its decisions are F1 to F8 in `TECHNICAL_DECISIONS.md`. Time to goal (Tige's request of 2026-11-16, mod 2.11.0 `goals` package, app 1.6.0 `services/data.ts` `recentRate`/`hoursPerDay`) uses the last 10 sessions that mined the item; decisions G1 to G6. Selling Hard Stone as Concentrated Stone or Silex instead of NPC (Tige's request of 2026-11-16, mod 2.12.0, `Config.sellFromByMaterial`, `Material.sellForms`) is decisions P1 to P5. The Coleweight tracker and goals (Tige's request of 2026-11-18, mod 2.15.0, package `coleweight`) read the cost table and the official total from ninjune.dev, which Tige approved; decisions C1 to C7.
The upgrade what-if calculator (Tige's request of 2026-11-21, option A of `NEXT_UPGRADE_PLAN.md`; mod 2.19.0 package `upgrade`, `economy/AuctionPrices`, app 1.14.0 `services/upgrade.ts`, page `Upgrades.tsx`) is decisions U1 to U8; the mod reads Hypixel's public auctions endpoint only when the player prices an item.
Price alerts and best time to sell (Tige's request of 2026-11-22, idea E2; mod 2.20.0 `economy/PriceAlert(s)`, `PriceHistory.TIMING_IDS`, app 1.15.0 `services/priceHistory.ts`, `web/src/sellTiming.ts`, page `SellTiming.tsx`) is decisions PA1 to PA7; prices and price history now run anywhere on SkyBlock.
Profile awareness (Tige's request of 2026-11-22, idea A2; mod 2.21.0 package `profile`, `LifetimeStore.byProfile`, `ProfileSlots` in collections.json / coleweight.json, app 1.16.0 `profiles.ts`, migration 6) is decisions PR1 to PR8. Every new session is tagged with its SkyBlock profile; anything saved before belongs to the legacy profile (Grapes). Keep new per-profile data add-only and readable by older versions.
The session recap and weekly report (Tige's request of 2026-11-21, mod 2.17.0 `analytics/Recap`, `RecapLive`, app 1.12.0 `services/report.ts`, page `Weekly.tsx`) are decisions R1 to R5.
Activity framework and fishing tracker (Tige's request of 2026-11-22, idea S1 built with fishing first; mod 2.23.0 `data/Activity`, package `fishing`, `Mod.detectedActivity()`, `SessionManager.switchActivity`, lifetime `byActivity`, app 1.17.0 migration 7 and the menu's activity switch) is decisions AF1 to AF10. Every session belongs to one activity; files without one are mining. Mining-only features must check `Mod.miningNow()` / `Mod.miningSession()`, not `shouldRun()`.
Mining heatmap of your routes (Tige's request of 2026-11-22, idea M17; mod 2.24.0 package `heatmap`, session field `heatmap`, app 1.18.0 `services/heatmap.ts`, `components/HeatmapViews.tsx`, page `Zones.tsx`) is decisions HM1 to HM6. Maps are per session because every Crystal Hollows lobby differs.
Route waypoints in the Skyblocker style (Tige's request of 2026-11-22, mod 3.4.0; `routes/RouteRenderer` on Fabric `LevelRenderEvents.BEFORE_GIZMOS` using vanilla `Gizmos` with `setAlwaysOnTop()` for through-walls, `routes/ColeweightFormat`, `routes/WaypointColors`, `gui/CoordsEditScreen`, `Config.waypoint*`, keys `key.coaltracker.waypoint_next|previous|add`) is decisions RW1 to RW8. `routes/WorldMarkers` (flat HUD dots) and walk recording are gone. `-Dcoaltracker.preview=ROUTE3D` makes an example route in a singleplayer world for checking the look.
Pickaxe ability cooldown display (Tige's request of 2026-11-22, idea G8 cut to the drill; mod 2.22.0 `hud/CooldownOverlay`, HUD element `cooldown`, `MiningUtils.cooldownFraction`) is decisions CD1 to CD5.
Pickaxe ability usage analysis (Tige's request of 2026-11-21, mod 2.18.0 `utilities/AbilityUsage`, `AbilityText`, HUD element `ability`, app 1.13.0 `services/ability.ts`, `components/AbilityViews.tsx`) is decisions AU1 to AU7.
Mining method labels (Tige's request of 2026-11-20, mod 2.16.0 `data/MiningMethod`, app 1.10.0 `import/miningMethod.ts`) and the time-based efficiency % are decisions M1 to M7. The local analytics website (Tige's brief of 2026-11-15) is planned in Part 3 of `PROJECT_ARCHITECTURE.md`, the "Local analytics system" sections of the other documents. Tige chose the full stack (Node + SQLite) on 2026-11-15; its source is `analytics/mining-analytics-source.zip` in the shared folder and the built app is `analytics/MiningAnalytics/`.

Spotify now playing card (Tige's request of 2026-11-27, plan `SPOTIFY_PLAN.md`; mod 3.22.0 package `spotify`, HUD element `spotify`, page Spotify, file `config/coaltracker/spotify.json`) is decisions SP1 to SP7. Web API with PKCE; tokens stay on the PC and are never logged.

Missing accessories finder (Tige's request of 2026-11-22, plan `ACCESSORIES_PLAN.md`; mod 3.1.0 package `accessories`, dashboard page Accessories, files `accessory-catalog.json` + `accessories.json`; app 1.19.0 `services/accessories.ts`, page `Accessories.tsx`) is decisions AC1 to AC11. The list comes from Hypixel's public items resource and the NEU repo (MIT), refreshed at most daily; owned accessories only from the Accessory Bag menu the player opens.

Sack value (Tige's pick of idea E7 on 2026-11-23; mod 3.3.0 package `sacks` (`SackText`, `SackStore`, `SackValue`, `ItemIndex`, `Sacks`), dashboard page Sacks, files `sacks.json` + `item-index.json`) is decisions SV1 to SV5. Read only from sack menus the player opens.
Item list and recipes, NEU/JEI style (Tige's request of 2026-11-27; mod 3.21.0 package `itemlist`: `ItemRepo`, `RepoItem`, `Recipe`, `ItemSearch`, `LegacyItems` are pure and tested; `ItemList` download, `ItemStacks`, `ItemPanel` overlay, `RecipeView`, `ItemBrowserScreen`; dashboard page Item List, `/coaltracker items`, key O) is decisions IL1 to IL7. `-Dcoaltracker.preview=ITEMLIST|ITEMLIST_RECIPE|ITEMLIST_BROWSER|ITEMLIST_PAGE -Dcoaltracker.itemRepoDir=<folder of item jsons>` shows it in a singleplayer world.

Storage memory and search (Tige's pick of idea G3 on 2026-11-27; mod 3.20.0 package `backpacks` (`StorageText`, `StorageStore`, `StorageMemory`), dashboard page Storage with `Row.Grid`, search bar on storage menus, file `storage.json`) is decisions ST1 to ST9 (3.23.0 adds `StorageOverlay`, the preview over Hypixel's Storage menu; a click on a page card is passed as one click on its icon, Tige's choice; `STORAGEMENU_W` preview). Read only from menus the player opens; `-Dcoaltracker.preview=STORAGE_W|STORAGEBAR_W` creates a singleplayer world to show it.

Treasure chest loot (Tige's pick of idea M11 on 2026-11-23, for gemstone powder grinding through chests while sludge mining; mod 3.5.0 package `chests` (`ChestText`, `ChestTracker`, `ChestValue`, `ChestLoot`), HUD element `chests`, dashboard page Treasure Chests, session part `chests`) is decisions TC1 to TC6. Read only from the chat block Hypixel prints when a chest opens (format confirmed in capture-20261123-104643). Never highlight chests or help with the lockpick.

Sky Mall and mining event log (Tige's pick of idea M2 on 2026-11-23; mod 3.6.0 package `events` (`EventText`, `EventLog`, `MiningEvents`), session part `events`, sample field `w`; app 1.21.0 `services/events.ts`, `components/EventViews.tsx`, page `Buffs.tsx`) is decisions EV1 to EV8. Log and compare only: never change averages or ETAs with it. Sky Mall buff comes from the /hotm menu (chat only says the day changed); events from chat banners, per lobby.

Dailies checklist (Tige's pick of idea G20 on 2026-11-24; mod 3.7.0 package `dailies` (`DailyText`, `DailyBook`, `Dailies`), HUD element `dailies`, dashboard page Dailies, file `dailies.json`, `/coaltracker dailies`) is decisions DL1 to DL7. Hypixel day = midnight US Eastern. Read only from the tab list and the Commissions menu the player opens; Experimentation Table is a hand tick until captured.

Trophy fish collection and fishing luck (Tige's picks S13 + S14 on 2026-11-25, plan `TROPHY_LUCK_PLAN.md`; mod 3.8.0 `fishing/TrophyFish`, `FishingBook`, `FishingLuck`, file `fishing-book.json`, dashboard pages Trophy Fish + Fishing Luck, HUD element `luck` off by default, `Config.luckCreatures`/`luckChat`) is decisions TF1 to TF6. Counts come from Odger's "Trophy Fish" menu the player opens plus chat catches; luck is compared with the player's own average, never wiki odds.

Event calendar and reminders (Tige's pick of idea G2 on 2026-11-25; mod 3.10.0 package `calendar` (`SkyblockClock`, `SbEvent`, `Schedule`, `Reminders`, `CalendarText`, `JacobBook`, `EventCalendar`), dashboard page Calendar, file `event-calendar.json`, `Config.eventLeads`, `/coaltracker calendar`; app 1.22.0 `services/calendar.ts`, page `Upcoming.tsx`) is decisions EC1 to EC7. Times only from the SkyBlock clock; reminders are chat only; Jacob crops only from the tab list and menus the player opens. Keep `SbEvent` names and order stable (config keys) and keep the website's EVENTS list in step with it.

Buff expiry notices and the Booster Cookie warning (Tige's pick of idea G6 on 2026-11-26; mod 3.11.0 package `buffs` (`BuffText`, `BuffBook`, `Buffs`), HUD element `buffs`, section on the dashboard Utilities page, `Config.cookiePopup`/`cookieChat`/`cookieChatLeadHours`/`godPotionChat`/`godPotionLeadMinutes`/`filetChat`/`filetCountdown`, `/coaltracker buffs`) is decisions BF1 to BF7. The tab list footer is read from the vanilla overlay's private `footer` field by reflection (no Mixin). The big cookie warning has no snooze by Tige's choice: only buying a cookie or the settings switch removes it.

Skill sections (Tige's request of 2026-11-26, mod 3.12.0, plan `SKILL_SEPARATION_PLAN.md`): the dashboard sidebar is grouped General / Mining / Fishing with an All / Mining / Fishing switch (`Config.menuSkill`), decisions SK1 to SK5. Put every new page in the section of its skill; skill-neutral pages go in General. Add a new skill as a `Pages.Group` plus a switch label in `DashboardScreen`.

Real drop-down menus (Tige's request of 2026-11-25, mod 3.9.0): every choice control is `Row.Dropdown` (options + chosen index), drawn and opened by `DashboardScreen` (decisions DD1 to DD4). Add new choice settings as a `Row.Dropdown`, never as a click-to-cycle control. `-Dcoaltracker.previewDrop=<label>` (spaces as _) opens one in the preview.

Break Ticks page (Tige's request of 2026-11-22; mod 3.2.0 package `ticks` (`BreakTicks`, `HotmText`, `TickReader`), dashboard page Break Ticks, file `break-ticks.json`; app 1.20.0 `services/breakTicks.ts`, page `BreakTicks.tsx`) is decisions BT1 to BT8. Block strengths from SkyHanni-REPO; HotM perks only from the menu the player opens; Flow State from the held tool's enchantments, shown at max streak.

Compare skills (Tige's pick of idea A10 on 2026-11-26; mod 3.15.0 `analytics/SkillCompare`, `CompareHistory`, `Mod.COMPARE`, page Compare Skills; app 1.24.0 `services/skills.ts`, `/api/skills`, page `Skills.tsx`) is decisions SC1 to SC7; plan in `ACTIVITY_COMPARISON_PLAN.md`. Add a new skill's own rate to `SkillCompare.mainOf` and `MAIN_LABEL`.

Collection goals for any collection (Tige's pick of idea S9 on 2026-11-26; mod 3.16.0 package `collections` (`CollectionCatalog`, `CollectionCounter`, `CollectionScanner`), resource `collection-catalog.json` built by `tools/genforms.py` + `tools/fetchneu.py`, collections.json "counter", `CollectionMenu.parseOverview`, dashboard "Add a collection goal"; app 1.25.0 `collectionCatalog.ts`, `counterRate`) is decisions CG1 to CG8. Collection ids are Hypixel's (Lapis = INK_SACK:4). Collections a tracked material feeds keep the session rate; all others use the counter.

Forge profit ledger (Tige's pick of idea E3 on 2026-11-28, plan `FORGE_LEDGER_PLAN.md`; mod 3.25.0 package `forge` (`ForgeBook`, `ForgePrices`, `Forge`), sidebar section Forge with pages Forge Ledger + What to Forge, file `forge-ledger.json`, `Config.forge*`; app 1.26.0 `services/forge.ts`, `/api/forge`, page `Forge.tsx`) is decisions FL1 to FL9. Read only from the tab list Forges widget and the HotM menu the player opens; costs and values are priced when they happen and never revalued.

Session coach (Tige's pick of idea M22 on 2026-11-28; mod 3.26.0 `analytics/Coach` + Coach block on Session History; app 1.27.0 `services/coach.ts`, `/api/coach`, `/api/coach/sessions/:uuid`, page `Coach.tsx`, `CoachCard`) is decisions SC-1 to SC-6. The rules exist in both; keep them identical via `coach-golden.json` (regenerate with both tests).

Wrong gear warning (Tige's pick of idea G21 on 2026-11-27; mod 3.17.0 package `gear` (`GearText`, `GearCheck`, `GearStore`, `Gear`), dashboard page Wrong Gear (General), file `gear.json`, `Config.gearWarnMining|Fishing|Foraging|Title`) is decisions WG1 to WG6; plan in `WRONG_GEAR_PLAN.md`. Warning only: never swap gear or open the wardrobe.

Feature health page (Tige's pick of idea G16 on 2026-11-27; mod 3.18.0 package `health` (`Readers`, `HealthBook`, `Health`), dashboard page Feature Health (General), file `feature-health.json`, `/coaltracker health [export]`, report `coaltracker-debug/feature-health-report.txt`) is decisions FH1 to FH6; plan in `FEATURE_HEALTH_PLAN.md`. Every new reader of Hypixel text must call `Health.hit` with an id added to `Readers` (the test enforces it). Read the report from the debug folder to confirm features.

The foraging tracker (Tige's pick of idea S5 on 2026-11-26, mod 3.14.0 package `foraging`, app 1.23.0 `ForagingCard`) is decisions FO1 to FO7; plan in `FORAGING_PLAN.md`. Hunting/shards (S12) is a separate later tracker.

The 3.0.0 look (Tige's request of 2026-11-22: dashboard and HUD revamp, decisions UI1 to UI8): `gui/Paint` (rounded boxes, outlines, shadows, sparklines, pies drawn at screen resolution; since 3.0.1 from small textures the mod paints once in `gui/Baked` (nine-slice corners, outlines, shadows; graphs and pies cached until their numbers change), no shaders, so it runs on OpenGL and Vulkan alike. Never draw shapes as many 1-px fills: the game checks each drawn piece against all earlier ones, so thousands of fills cost tens of ms per frame), `gui/CornerMask`, `gui/Ui` (bundled Inter font in 3 weights x 4 sizes x sharpness 1 to 8 under `assets/coaltracker/font/`, text cached; `Config.smoothFont`), `hud/HudCards` + `hud/CardModel` (card HUD, `Config.hudStyle` CARDS default, CLASSIC = 2.x text), Account page (`profile/AccountReader`, `AccountSnapshot`, `Config.account` by profile id). `debug/Preview` opens the dashboard or example HUD cards at the title screen only when started with `-Dcoaltracker.preview=PAGE|HUD`; the cloud can run the real client under Xvfb (`./gradlew runClient`, DISPLAY with Mesa llvmpipe) and screenshot it with ImageMagick `import`.

Update `FEATURE_STATUS.md` whenever a feature is implemented, partly implemented, blocked or tested. A feature is not "done" because code exists. It needs to compile, pass its unit tests, and be confirmed in-game by Tige.

## Build

- Minecraft 26.2 (unobfuscated, official Mojang names; there are no Yarn mappings)
- Fabric Loader 0.20.1, Fabric API 0.161.0+26.2, Loom 1.19.4 (`net.fabricmc.fabric-loom`)
- Gradle 9.8.2 (wrapper), Java 25
- Build and test: `JAVA_HOME=<jdk25> ./gradlew build` compiles, runs the JUnit tests in `src/test/java` and puts the jar in `build/libs/`
- In the cloud container Java 25 is installed with `apt-get update && apt-get install -y openjdk-25-jdk-headless`
- Maven Central often answers 429 to the cloud container. A Gradle init script in `~/.gradle/init.d/` adding `https://maven-central.storage-download.googleapis.com/maven2/` as a repository fixes it without changing the project
- There is no git repository. The source of truth is `coaltracker-source.zip` in the project's shared folder (`/mnt/project-files/coaltracker/`). Re-zip the source there after every delivered version.

## Delivery

- Every delivered build is copied to the shared folder, attached in the thread, and copied to Tige's PC at `C:\Users\krbat\Downloads` whenever their computer is reachable.
- Mod jars (decided 2026-11-22): install every new build straight into the Prism mods folder on BOTH PCs, replacing the old one. LOLZ: `C:\Users\krbat\AppData\Roaming\PrismLauncher\instances\26.2\minecraft\mods`. kolee-laptop: `C:\Users\krbat\AppData\Roaming\PrismLauncher\instances\TEST\minecraft\mods`. Delete only old `coaltracker-*.jar` files there, never other mods. If a file is locked, ask Tige to close the game. If a PC is offline, install there the next time it is reachable and say which PC is pending. Website zips still go to Downloads.
- No self-updating loader or in-mod downloader: Tige rejected it (looks like a RAT, needs hosting).
- This project is separate from Tige's other work. Do not read or write their Obsidian vault or Roblox Studio for anything here.

## Rules that must not be broken

1. `coaltracker-lifetime.json` (in the Minecraft game folder) keeps its name and stays readable and writable by every version, old and new. It is created only when missing. Only add fields; never rename or change the meaning of `units`, `coins`, `activeMs`, `formatVersion`. Unknown fields are preserved on save.
2. Existing behaviour is kept unless Tige approves a change: HUD only in the Crystal Hollows by default, coal and Hard Stone tracked, clock pauses after 30 s without mining, HUD draggable.
3. Never invent quantities. If something cannot be attributed, it goes into the unresolved bucket and is shown as such. Confirmed and estimated numbers are stored separately.
4. No network or disk work on the client thread.
5. No per-tick work that could be event-driven, and no per-frame string building in HUD rendering. Keep the number of drawn pieces per frame small (see UI9).
6. Inspect existing code before changing it. One logical feature at a time. Compile after each milestone. No large refactors without a stated reason.

## Testing reality

The cloud container can compile the mod and run unit tests on pure logic (parsers, accounting, pricing maths). It cannot log in to Hypixel. Anything that depends on real Hypixel chat, tab list, scoreboard or GUI contents needs a capture from Tige's game (see the diagnostic capture tool in the roadmap) and a confirmation run by Tige.

## Where things are

Package layout and what each class does: see "Structure as of 1.4.0" in `PROJECT_ARCHITECTURE.md`. Shared services are static fields on `core.Mod`. Materials are defined in `src/main/resources/coaltracker/materials.json`; never reorder them or change a `key`. Real Hypixel text samples from Tige's game are in the shared folder under `captures/`.

## Code conventions

- Root package `dev.tige.coaltracker` (kept so the mod id, config and save file stay stable).
- Tabs for indentation, as in the existing source.
- Tracking, calculation, persistence and rendering live in separate packages. GUI and HUD read from shared data models and never track or calculate on their own.

## Local analytics website rules

- Session files in `config/coaltracker/sessions/` are the source of truth. Derived data (index file, SQLite) must be rebuildable from them and safe to delete.
- Session format changes add fields only. Keep `formatVersion` 1 files readable, and keep new files readable by 2.1.0 to 2.5.2.
- Never revalue old sessions at today's prices.
- Nothing goes to the internet: no telemetry, no outside requests from the website. The backend binds to 127.0.0.1 unless server mode is switched on (`"network": true` in data/config.json, app 1.11.0, Tige's choice of 2026-11-20); then other devices may view and make only the changes in `remoteChangeAllowed`, everything else is server-PC only. Server data arrives by Syncthing file sync (decisions S1 to S8); the mod has no networking for this.
- Build the website in the cloud and deliver built files; Tige's PC needs no npm, Vite or build tools.
