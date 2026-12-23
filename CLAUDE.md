# CLAUDE.md

Working rules for anyone (human or Claude) changing this project. Read this first. Where each feature lives (packages, files, pages, decision codes) is in `docs/FEATURES.md`; look a feature up there before changing it.

## What this is

A client-side Fabric mod for Hypixel SkyBlock, shown to players as **SkyCompanion** (since 3.24.0). It started as "SkyBlock Coal Tracker" (v1.3.0), was then the "SkyBlock Mining Suite", and was renamed SkyCompanion on 2026-11-27. Only the display name changed: the mod id `coaltracker`, the Java package, the `/coaltracker` command and every save/config file name and folder (including `coaltracker-lifetime.json`) stay the same on purpose, so saves keep working. Since 3.40.0 the jar file is named `skycompanion-X+26.2.jar` (file name only); installs must delete every old `coaltracker-*.jar` and `skycompanion-*.jar` because Fabric refuses two copies of mod id `coaltracker`. It is read-only: it observes the game and displays statistics. It has exactly two Mixins: `mixin/ClientLevelMixin` (read-only, approved by Tige on 2026-11-14; since 3.60.0 it also reads the server world time for TPS) and `mixin/LoadingOverlayMixin` (draw only, the SkyCompanion loading screen, approved by Tige on 2026-12-06); do not add another without asking Tige. It must never automate gameplay, send packets the player did not cause, or modify the server. The one exception Tige approved (2026-12-06, 3.110.0) is the Server card's ping: one vanilla ping request (the same packet F3's ping graph sends) every 5 s while the card shows on SkyBlock.

## Project documents

| File | Purpose |
| --- | --- |
| `PROJECT_ARCHITECTURE.md` | Audit of the current code and the target architecture |
| `IMPLEMENTATION_ROADMAP.md` | Phases, order, dependencies between features |
| `FEATURE_STATUS.md` | Truthful status of every feature |
| `TECHNICAL_DECISIONS.md` | Decisions made, open decisions, technical uncertainties |
| `docs/FEATURES.md` | One paragraph per feature: where it lives, its decisions, its preview flags |

Plans and idea lists (`*_PLAN.md`, `FEATURE_IDEAS*.md`, `VISUAL_IDEAS.md`, audits) are in `docs/`. For every new feature: add its paragraph to `docs/FEATURES.md`, its decisions to `TECHNICAL_DECISIONS.md`, and its status to `FEATURE_STATUS.md`. Update `FEATURE_STATUS.md` whenever a feature is implemented, partly implemented, blocked or tested. A feature is not "done" because code exists. It needs to compile, pass its unit tests, and be confirmed in-game by Tige.

## Build

- Minecraft 26.2 (unobfuscated, official Mojang names; there are no Yarn mappings)
- Fabric Loader 0.20.1, Fabric API 0.161.0+26.2, Loom 1.19.4 (`net.fabricmc.fabric-loom`)
- Gradle 9.8.2 (wrapper), Java 25
- Build and test: `JAVA_HOME=<jdk25> ./gradlew build` compiles, runs the JUnit tests in `src/test/java` and puts the jar in `build/libs/`
- In the cloud container Java 25 is installed with `apt-get update && apt-get install -y openjdk-25-jdk-headless`
- Maven Central often answers 429 to the cloud container. A Gradle init script in `~/.gradle/init.d/` adding `https://maven-central.storage-download.googleapis.com/maven2/` as a repository fixes it without changing the project
- **Source of truth is the GitHub repo `TigeSwitchV/skycompanion`** (since 2026-12-04, audit A12; public since 2026-12-05 so Tige's friends can use the loader without a token. Never commit secrets, saves, captures or anything personal: everything pushed is public). The mod is at the root, the analytics website source in `website/`, plans and idea lists in `docs/`. `coaltracker-source.zip` in the shared folder is no longer updated and is out of date after 3.65.0.
- Workflow for every thread: clone the repo, branch from `main`, make the change, take the next free version (check `gradle.properties` on `main` and open PRs first), build and test, open a pull request and merge it once it builds. If `main` moved while you worked, rebase onto it before building the jar you deliver, so no other thread's work is dropped.
- Every push to `main` with a new `version` publishes a release, so **bump the version in every PR that changes the mod**; a merge is a release to Tige's PCs. Docs-only PRs keep the version.
- Since 2026-12-07 the mod is in beta (decisions BV1 to BV3): versions are `4.0.0-beta.N`, so a mod PR takes the next N (`4.0.0-beta.2`, `4.0.0-beta.3`, ...). Leaving beta is `4.0.0`, only when Tige says so. Never mark a GitHub release as a pre-release: the loader reads `releases/latest`.
- Every PR runs `.github/workflows/pr-checks.yml` (idea RT1, decisions RT1-1 to RT1-6): mod build + tests, website tests + build, and a version check (higher than main's when the mod changed, not claimed by an older open PR). Do not merge on a red X; if the version check fails, take the next free version. Docs-only and website-only PRs keep main's version.
- PRs that change the mod also run `.github/workflows/mc-canary.yml` (idea MV1, decisions MV1-1 to MV1-6): a test build on Minecraft 26.3 and the newest release Fabric supports. It never blocks a merge; its job summary is the to-do list for leaving 26.2 (compile errors, Mixin targets that are gone, build settings) and warns when a PR adds to it.
- Never commit `build/`, `run/`, `.gradle/`, `node_modules/`, saves, captures, Spotify tokens or Discord webhook links.

Plan and idea documents named in this file (`*_PLAN.md`, `FEATURE_IDEAS*.md`, `VISUAL_IDEAS.md`, audits) are in `docs/`.

## Delivery

- Every delivered build is copied to the shared folder, attached in the thread, and copied to Tige's PC at `C:\Users\krbat\Downloads` whenever their computer is reachable.
- Since 3.67.0 (Tige, 2026-12-05) both PCs run the SkyCompanion Loader: a merged PR with a new version reaches them on their next game start, so do not copy mod jars into the mods folders any more. Still attach the jar in the thread. Only a new loader version (rare) is installed by hand, replacing `skycompanion-loader-*.jar`. The 2026-11-22 "no self-updating loader" rule is replaced by this.
- This project is separate from Tige's other work. Do not read or write their Obsidian vault or Roblox Studio for anything here.

## Rules that must not be broken

1. `coaltracker-lifetime.json` (in the Minecraft game folder) keeps its name and stays readable and writable by every version, old and new. It is created only when missing. Only add fields; never rename or change the meaning of `units`, `coins`, `activeMs`, `formatVersion`. Unknown fields are preserved on save.
2. Existing behaviour is kept unless Tige approves a change: HUD only in the mining areas by default (Crystal Hollows, plus the mining islands in `data/Islands` since 3.48.0), coal and Hard Stone tracked, clock pauses after 30 s without mining, HUD draggable.
3. Never invent quantities. If something cannot be attributed, it goes into the unresolved bucket and is shown as such. Confirmed and estimated numbers are stored separately.
4. No network or disk work on the client thread. (One exception: the loader's update check in preLaunch, before the game window exists, capped by `maxWaitSeconds`.)
5. No per-tick work that could be event-driven, and no per-frame string building in HUD rendering. Keep the number of drawn pieces per frame small (see UI9).
6. Inspect existing code before changing it. One logical feature at a time. Compile after each milestone. No large refactors without a stated reason.

## Testing reality

The cloud container can compile the mod and run unit tests on pure logic (parsers, accounting, pricing maths). It cannot log in to Hypixel. Anything that depends on real Hypixel chat, tab list, scoreboard or GUI contents needs a capture from Tige's game (see the diagnostic capture tool in the roadmap) and a confirmation run by Tige.

Proof from play (QA1): `feature-health.json` in Tige's approved `config\coaltracker` folder shows which readers matched real Hypixel text and when. A thread may mark features "Reader seen in game" from it (rule and how to refresh: "Reader evidence from play, QA1" in `FEATURE_STATUS.md`), never "Verified in game". Never copy its sample lines anywhere or commit the file.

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

## Never build (Hypixel rules and Tige's limits)

- Nothing that helps during a dungeon run (map, solvers, waypoints, live score); the run log reads only finished-run results and chests the player opens.
- No Diana burrow guessing, waypoints or Inquisitor alerts. No highlighting treasure chests or help with the lockpick.
- Hitbox outlines: never `setAlwaysOnTop()` (never through walls) and never box invisible entities. "Special mobs only" (Diana included) is Tige's one exception to no-highlighting and no-Inquisitor-alerts (2026-12-06): never add an alert, sound or through-walls to it.
- Wrong Gear only warns: never swap gear or open the wardrobe. Loadouts and minions are only read: nothing is opened, swapped or clicked (minion `UseEntityCallback` always returns PASS).
- Menus are cosmetic: keep the game's and other mods' buttons working (move and draw widgets, never rebuild their actions); no account switcher, proxy manager or version selector.
- Read inventories only from menus the player opens (sacks, storage, accessories, minions, HotM, forge, pets, Commissions, Odger, Jacob, Kat, Angler Marvin). Tab list footer by reflection, not a Mixin.
- Online: never call Hypixel's player API or poll for collections. Allowed, keyless: Bazaar, the public auctions endpoint (only when the player prices an item; AH alerts about hourly, lowest BIN only), the election and items resources, the NEU repo and SkyHanni-REPO (at most daily), ninjune.dev for Coleweight, GitHub Releases for the loader, Spotify and Discord only when set up.
- Secrets (Spotify tokens, Discord webhook link, the loader token) are never logged, printed, exported or committed.
- Event and buff logs only compare: never change averages or ETAs with them. Luck is compared with the player's own average, never wiki odds.
- Progression guides keep their credit block filled and shown; never write guide content that did not come from its credited source.

## How to add things

**Adding a skill (CH1, mod 3.100.0, decisions CHS1 to CHS4).** `data/Activity` is the skill table: key, label, own-rate label, Hypixel colour, Discord colour and emoji, icon item. The skill drop-down, HUD layout keys, sidebar sections, merged History / Analytics pages, HUD card grouping and icons are built from it. A new skill needs: its `Activity` entry (at the end; keys are saved), a `Pages.Group` constant with the same name, its History and Analytics `Page`s in `Pages.historyOf` / `analyticsOf`, a HUD card whose id is the key, its tracker's cases in the exhaustive switches the compiler then flags (`SkillCompare.mainOf`, `SkillColors.classic`, `Gear`, session parts in `CoalTrackerClient`, `Mod.detectedActivity`), and the website's `services/skills.ts` list and `MAIN_LABEL`. `SkillTableTest` fails until every list has it.

- **Page:** a `Pages.Page` in its skill's section (skill-neutral pages in General), an item in `IconBook.page` (vanilla ids only, `IconBookTest`). Pages whose numbers follow the sidebar skill go in `ProfitPages.SKILL_AWARE`. Mining-only features check `Mod.miningNow()` / `Mod.miningSession()`, not `shouldRun()`.
- **Setting:** every setting that changes what the mod does goes in a Settings tab (`SystemPages.settings*`), never on a feature page; the page links to it with `Pages.settingsLink`. Choices are `Row.Dropdown`, never click-to-cycle. A Config field that is a secret, PC-specific or read from the game goes in `SettingsFile.NEVER`.
- **Notice:** `Toasts.notify(mc, kind, text)`, never straight to chat (recaps, command replies and help stay in chat). New `ToastKind`s go at the end (names are config keys); its Off / Toast / Toast + chat row is automatic, so add no separate toggle.
- **Command or keybind:** put a sub-command in the group file it belongs to (`SessionCommands`, `HudCommands`, `MoneyCommands`, `GoalCommands`, `FeatureCommands`; system commands stay in `Commands`), and a line in `CommandDocs` (`CommandDocsTest` fails otherwise). User-facing text says `/skycompanion`.
- **Check list line (QA2):** a new feature adds its line to `health/Checks` (one line on how to check it in game, the readers it needs, `since` = this version); a change Tige should look at again sets its `since` to this version. A thread that marks a feature "Verified in game" from Tige's `config/coaltracker/checks.json` removes its line. `CheckListTest` fails on a `since` newer than the mod.
- **Reader of Hypixel text:** call `Health.hit` with an id added to `Readers` (the test enforces it). Texts from the wiki stay marked unconfirmed until a capture confirms them. Compare sack and chat item names through `SackMessages.cleanName`.
- **Home card:** a `HomeCard` at the end, its case in `Pages.tile` and `Pages.previewTile`, a vanilla icon.
- **Client code:** `CoalTrackerClient` registers things at start-up; work done every tick goes in `ClientTick` (its `tick*` steps).
- **Dashboard code:** `DashboardScreen` keeps state, layout and input; draw a new row kind in `DashboardRows` (or `DashboardWidgets` for big ones), the window frame is `DashboardChrome`.
- **Look:** draw every colour from `Theme` fields; skill colours through `ProfitPages.skillColor(activity)` (fills) or `skillTextColor` (text). A new `Theme` colour, or text drawn on a new surface, goes in `ThemeContrastTest` (V33: 4.5:1 for text, 3:1 for DIM hints and symbols); accent text on an accent tint is `Theme.ACCENT_ON_SOFT`. Check `Motion.on()` before animating; never glide HUD text. Never draw shapes as many 1-px fills (use `gui/Paint` / `Baked`). Every `Row.Graph` gets its points' times with `.at(...)`.
- **Long job** (download, multi-page read, slow file work): `Jobs.start` or `Jobs.startQuiet`, then `progress` / `label`, and always `finish` or `fail`.
- **Save file:** files under `config/coaltracker/` are backed up automatically; re-downloadable caches go in `BackupCore.SKIP_FILES` or `SKIP_DIRS`. `Backups.startup` stays first in `onInitializeClient`; a restore never replaces `coaltracker-lifetime.json` unless the player ticks its own box. Per-profile data is add-only and readable by older versions.
- **Big picture or art:** in `src/art/` (the art pack the loader caches, PF1), never in `src/main/resources`; read it with `updater/ArtFiles.find` on the IO thread and draw a plain fallback while it is missing.
- **Island:** `data/Islands` only; a renamed island keeps its old name in `oldNames`.
- **Material:** at the end of `materials.json`; never reorder or change a `key`; also in `website/backend/src/materials.json` (`GolemforgeTest` checks). Collection ids are Hypixel's (Lapis = INK_SACK:4).
- **Time:** game times only from the SkyBlock clock (`calendar/SkyblockClock`); the Hypixel day starts at midnight US Eastern.
- **Activity tracker:** feed its action count to `RareDrops.observeTotals`.
- **Web request or host:** always through `Net.send` / `Net.sendAsync`; a new host or Hypixel path is a `core/NetRules.ALLOWED` entry, only after Tige approves it. `RuleGuardTest` fails on packet sends, extra Mixins, slot clicks, through-walls drawing and unlisted web addresses; an exception goes in it with its reason, only after Tige approves it.
- **Prices:** today's value through `PriceManager.perUnit`; never write re-priced values into session files; forge costs and values are priced when they happen.
- **Mod and website in step:** `PerkBook` with the website's PERKS, `SbEvent` names and order (config keys) with EVENTS, coach rules (`coach-golden.json`), odd session rules (`odd-golden.json`, `OddSessions` with `services/oddSessions.ts`), accessory plans (golden `plans`), XP tables and goal order, `Activity` with `services/skills.ts`. Loader and mod share the updater.json / state.json keys (`loader/UpdaterFiles`, `updater/UpdaterInfo`).
- **Previews:** `-Dcoaltracker.preview=<PAGE|HUD|W_<PAGE>|...>` opens pages and cards in the cloud client (items draw only inside a world); each feature's flags are in `docs/FEATURES.md`. The cloud can run `./gradlew runClient` under Xvfb (Mesa llvmpipe) and screenshot with ImageMagick `import`.
